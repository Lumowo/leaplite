package cn.imartin.leaplite.vm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.ChargePlan
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.PoiSpot
import cn.imartin.leaplite.data.PreparePreset
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.data.Sample
import cn.imartin.leaplite.data.Scene
import cn.imartin.leaplite.data.TrendInfo
import cn.imartin.leaplite.data.UpdateChecker
import cn.imartin.leaplite.data.VehicleInfo
import cn.imartin.leaplite.svc.RemindEval
import cn.imartin.leaplite.svc.WidgetUpdate
import cn.imartin.leaplite.ui.hhmm
import cn.imartin.leaplite.ui.resolveDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Ui(
    val loggedIn: Boolean = false,
    val loading: Boolean = false,
    /** 有一条车控指令正在路上：界面立刻显示「正在下发」，不让人以为点了没反应 */
    val busy: Boolean = false,
    val state: CarState? = null,
    val updatedAt: Long = 0L,
    val msg: String? = null,
    val msgId: Long = 0L,
    val err: String? = null,
    val vehicles: List<VehicleInfo> = emptyList(),
    val plan: ChargePlan? = null,
    val trend: TrendInfo? = null,
    val photo: ByteArray? = null,
    val pinSet: Boolean = false,
    val watching: Boolean = false,
    val scenes: List<Scene> = emptyList(),
    val quick: List<String> = emptyList(),
    val history: List<Sample> = emptyList(),
    val themeMode: Int = 0,
    val dark: Boolean = false,
    /** 配色下标，见 ui/Palettes.all */
    val palette: Int = 0,
    /** 桌面图标是否跟随配色 */
    val iconFollowPalette: Boolean = false,
    /** 电池预热：现在跟着车端真实加热状态走（有功率或车端标记加热中就是开） */
    val ptcOn: Boolean = false,
    /** 刚发过"停止预热"，但车端还在加热：用来提示关不掉 */
    val ptcOffTried: Boolean = false,
    /** "读计划"正在请求：按钮要变成读取中，避免点了没反应 */
    val planBusy: Boolean = false,
    /** "更新"记录正在请求 */
    val trendBusy: Boolean = false,
    /** 本机账本：近 6 个月里程 / 充电估算 */
    val ledger: List<cn.imartin.leaplite.data.PeriodStat> = emptyList(),
    /** 今年累计 */
    val ledgerYear: cn.imartin.leaplite.data.PeriodStat? = null,
    /** 账本里攒了多少天快照 */
    val ledgerDays: Int = 0,
    /** 充电历史（本机快照合并出来的） */
    val sessions: List<cn.imartin.leaplite.data.ChargeSession> = emptyList(),
    /** 耗电历史（日快照和充电段合并估算） */
    val consumptions: List<cn.imartin.leaplite.data.ConsumptionDay> = emptyList(),
    /** 账本口径：电池容量（kWh） */
    val packKwh: Double = 70.0,
    /** 账本口径：电费单价（元/度） */
    val priceYuan: Double = 0.6,
    /** 离车值守轮询间隔（秒） */
    val pollSec: Int = 60,
    /** 驻车后等待多少秒才认定离车（秒） */
    val awayDelaySec: Int = 90,
    /** 位置场景最近几次触发（本机记录，新的在前） */
    val sceneLogs: List<String> = emptyList(),
    /** 本机操作记录：车控、设置、导入导出、登录，新的在前 */
    val ops: List<cn.imartin.leaplite.data.OpLog> = emptyList(),
    /** 全局二次确认弹窗（危险车控、清空数据共用） */
    val confirmTitle: String? = null,
    val confirmBody: String = "",
    val confirmLabel: String = "确认执行",
    val tireUnitKpa: Boolean = false,
    val preferDynamicRange: Boolean = false,
    val mapPreference: String = "auto",
    val unlockConfirm: Boolean = false,
    val trunkConfirm: Boolean = false,
    val windowConfirm: Boolean = false,
    val chargerConfirm: Boolean = false,
    val widgetConfirm: Boolean = false,
    val tileConfirm: Boolean = false,
    val appLockEnabled: Boolean = false,
    val autoCheckUpdate: Boolean = false,
    val updateChecking: Boolean = false,
    val updateStatus: String? = null,
    val latestRelease: UpdateChecker.ReleaseInfo? = null,
    val updateDownloading: Boolean = false,
    val updateProgress: Int = 0,
    val updateHasApk: Boolean = false,
    val recentErrors: List<String> = emptyList(),
    val carAlias: String = "",
    /** 行程加速采样 Boost 截止时刻（毫秒），0 表示未开启 */
    val boostUntil: Long = 0L
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val repo = Repo.get(app)

    /** 带缓存的静默刷新连续失败轮数：第一次后台失败不打扰，连续失败再提示。 */
    private var stateFailStreak = 0

    private val _st = MutableStateFlow(
        Ui(
            loggedIn = repo.loggedIn(),
            pinSet = repo.hasPin(),
            watching = repo.store.remindEnabled,
            scenes = repo.scenes(),
            quick = repo.store.quickActions.split(",").filter { it.isNotEmpty() },
            history = repo.history(),
            ptcOn = repo.store.ptcOn,
            packKwh = repo.store.packKwh,
            priceYuan = repo.store.priceYuan,
            pollSec = repo.store.pollSec,
            awayDelaySec = repo.store.awayDelaySec,
            tireUnitKpa = repo.store.tireUnitKpa,
            preferDynamicRange = repo.store.preferDynamicRange,
            mapPreference = repo.store.mapPreference,
            unlockConfirm = repo.store.unlockConfirm,
            trunkConfirm = repo.store.trunkConfirm,
            windowConfirm = repo.store.windowConfirm,
            chargerConfirm = repo.store.chargerConfirm,
            widgetConfirm = repo.store.widgetConfirm,
            tileConfirm = repo.store.tileConfirm,
            appLockEnabled = repo.store.appLockEnabled,
            autoCheckUpdate = repo.store.autoCheckUpdate,
            recentErrors = parseRecentErrors(repo.store.recentErrors),
            carAlias = repo.store.carAlias(repo.vin()),
            boostUntil = repo.store.boostUntil,
            palette = cn.imartin.leaplite.ui.Palettes.clamp(repo.store.palette),
            iconFollowPalette = repo.store.iconFollowPalette
        )
    )
    val st = _st.asStateFlow()

    init {
        applyTheme(repo.store.themeMode, notify = false)
    }

    /** 0 跟随系统 / 1 白天 / 2 黑夜 */
    fun setTheme(mode: Int) = applyTheme(mode, notify = true)

    /** 换配色：只动强调色与中性色族，不动明暗 */
    fun setPalette(index: Int) {
        val i = cn.imartin.leaplite.ui.Palettes.clamp(index)
        repo.store.palette = i
        applyTheme(repo.store.themeMode, notify = false)
        _st.update { it.copy(palette = i) }
        say("配色 → " + cn.imartin.leaplite.ui.Palettes.of(i).label)
        op("setting", "配色 → " + cn.imartin.leaplite.ui.Palettes.of(i).label, 1)
        cn.imartin.leaplite.svc.WidgetUpdate.push(getApplication())
        if (repo.store.iconFollowPalette) {
            runCatching { cn.imartin.leaplite.svc.IconSwitcher.apply(getApplication(), i) }
        }
    }

    /** 桌面图标是否跟随配色：默认关，开了才去切 activity-alias */
    fun setIconFollowPalette(on: Boolean) {
        repo.store.iconFollowPalette = on
        _st.update { it.copy(iconFollowPalette = on) }
        if (on) {
            runCatching { cn.imartin.leaplite.svc.IconSwitcher.apply(getApplication(), repo.store.palette) }
            say("桌面图标会跟随配色；切换后如果桌面图标不见了，从应用抽屉重新拖一个")
        } else {
            // 关掉就把图标收回到默认那套：否则它会停在最后选中的配色上，开关和桌面图标对不上
            runCatching { cn.imartin.leaplite.svc.IconSwitcher.resetToDefault(getApplication()) }
            say("桌面图标已固定为默认图标，不再跟随配色")
        }
        op("setting", "图标跟随配色 → " + if (on) "开" else "关", 1)
    }

    private fun applyTheme(mode: Int, notify: Boolean) {
        val m = mode.coerceIn(0, 2)
        repo.store.themeMode = m
        val dark = resolveDark(getApplication(), m)
        cn.imartin.leaplite.ui.D.apply(dark, repo.store.palette)
        _st.update { it.copy(themeMode = m, dark = dark, palette = cn.imartin.leaplite.ui.Palettes.clamp(repo.store.palette)) }
        if (notify) {
            say(if (m == 2) "已切到黑夜" else if (m == 1) "已切到白天" else "跟随系统明暗")
            op("setting", "主题 → " + if (m == 2) "黑夜" else if (m == 1) "白天" else "跟随系统", 1)
        }
        cn.imartin.leaplite.svc.WidgetUpdate.push(getApplication())
    }

    fun clearMsg() {
        _st.update { it.copy(msg = null, err = null) }
    }

    private fun say(text: String) {
        _st.update { it.copy(msg = text, msgId = it.msgId + 1) }
    }

    private fun fail(text: String) {
        recordError(text)
        _st.update { it.copy(err = text, msgId = it.msgId + 1) }
    }

    /** 最近 20 条错误摘要留本机，用于「复制诊断信息」排查；手机号与长串凭证自动打码。 */
    private fun recordError(raw: String) {
        val safe = raw
            .replace(Regex("\\b1\\d{10}\\b"), "1**********")
            .replace(Regex("[A-Za-z0-9_\\-]{32,}"), "[长串已隐藏]")
            .replace("\n", " ")
            .take(140)
        val stamp = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date())
        val next = (listOf("$stamp  $safe") + parseRecentErrors(repo.store.recentErrors)).take(20)
        repo.store.recentErrors = next.joinToString("\n")
        _st.update { it.copy(recentErrors = next) }
    }

    // parseRecentErrors 已移到 Messages.kt（纯函数，同包直接调用）

    // ---------- 通用二次确认弹窗 ----------

    private var confirmRun: (() -> Unit)? = null

    fun askConfirm(title: String, body: String, label: String = "确认执行", action: () -> Unit) {
        confirmRun = action
        _st.update { it.copy(confirmTitle = title, confirmBody = body, confirmLabel = label) }
    }

    fun confirmNow() {
        val action = confirmRun
        confirmRun = null
        _st.update { it.copy(confirmTitle = null) }
        action?.invoke()
    }

    fun cancelConfirm() {
        confirmRun = null
        _st.update { it.copy(confirmTitle = null) }
    }

    // ---------- 操作记录 ----------

    /** 已经提示过一次"写不进库"，避免每条操作都弹同一句话 */
    private var opWarned = false

    /** ok：1 成功 / 0 失败 / 2 云端受理但车况没变（未确认） */
    private fun op(kind: String, label: String, ok: Int, detail: String? = null) {
        val written = Ledger.op(getApplication(), repo.vin(), kind, label, ok, detail)
        _st.update { it.copy(ops = Ledger.ops(getApplication(), repo.vin(), 200)) }
        // 写不进库只提示一次，别把同一句话糊满屏
        if (!written && !opWarned) {
            opWarned = true
            fail("操作记录写不进本机数据库，记录页会一直是空的（可能存储空间不足）")
        }
    }

    fun reloadOps() {
        _st.update { it.copy(ops = Ledger.ops(getApplication(), repo.vin(), 200)) }
    }

    fun clearOps() {
        Ledger.clearOps(getApplication(), repo.vin())
        _st.update { it.copy(ops = emptyList()) }
        say("操作记录已清空")
    }

    // ---------- 账号 token ----------

    /**
     * token 到点就主动续一次。续不上必须让人当场看见——
     * 以前续期失败是哑的，界面照样显示上一次的车况，看着一切正常其实全是旧的。
     *
     * 续上了也得说：曾经的表现是「先弹一句登录已过期，随后又悄悄续上」，
     * 人只记住失败，回头翻设置才发现早就好了。现在成功一样落提示 + 操作记录。
     */
    private suspend fun renewWait(force: Boolean, by: String): Boolean {
        if (!_st.value.loggedIn) {
            if (force) fail("还没有登录，去登录页扫码登录")
            return false
        }
        if (!force && !repo.tokenDue()) return true
        val why = repo.renewToken(by)
        if (why == null) {
            val until = hhmm(repo.s.tokenAt + 6 * 60 * 60_000L)
            val who = when (by) {
                "manual" -> "已手动续期"
                "watch" -> "后台值守已续期"
                else -> "已自动续期"
            }
            op("auth", "账号续期", 1, "$who，有效期到 $until")
            // 续上了就把之前那条「登录已过期」的横幅收掉，别让旧错误压着新结果
            _st.update { st ->
                st.copy(
                    err = if (st.err?.contains("登录已过期") == true) null else st.err,
                    msg = "$who，有效期到 $until",
                    msgId = st.msgId + 1
                )
            }
            return true
        }
        fail("登录已过期：$why。车控和车况都可能读不到，去「更多 › 设置」点「续期」或重新登录")
        op("auth", "账号续期", 0, why)
        return false
    }

    /** 设置页手动续期：不管到没到点都换一次，点了必须有回应 */
    fun renewNow() {
        viewModelScope.launch { renewWait(force = true, by = "manual") }
    }

    /** 上次续期是谁干的、什么时候：设置页直接读，不用再猜"到底续没续" */
    fun lastRenewText(): String = renewTextOf(repo.store.lastRenewAt, repo.store.lastRenewBy)

    /** 设置页显示剩余有效期，-1 表示没登录 */
    fun tokenLeftText(): String = tokenLeftTextOf(repo.s.tokenAt, repo.loggedIn())

    fun boot() {
        _st.update {
            it.copy(
                loggedIn = repo.loggedIn(),
                pinSet = repo.hasPin(),
                watching = repo.store.remindEnabled,
                scenes = repo.scenes(),
                quick = repo.store.quickActions.split(",").filter { q -> q.isNotEmpty() },
                sceneLogs = repo.sceneLogs(),
                ops = Ledger.ops(getApplication(), repo.vin(), 200),
                history = repo.history(),
                ledger = Ledger.months(getApplication(), repo.vin()),
                ledgerYear = Ledger.year(getApplication(), repo.vin()),
                ledgerDays = Ledger.dayCount(getApplication(), repo.vin()),
                sessions = Ledger.sessions(getApplication(), repo.vin()),
                consumptions = Ledger.consumptionDays(getApplication(), repo.vin()),
                packKwh = repo.store.packKwh,
                priceYuan = repo.store.priceYuan,
                pollSec = repo.store.pollSec,
            awayDelaySec = repo.store.awayDelaySec
            )
        }
        repo.cachedState()?.let { (cached, at) ->
            _st.update { it.copy(state = cached, updatedAt = at) }
        }
        if (repo.loggedIn()) {
            // 后台值守在人没开 App 的时候续过，回来一句话都看不到，容易以为"到底续没续"
            runCatching {
                val at = repo.store.lastRenewAt
                if (repo.store.lastRenewBy == "watch" && at > repo.store.renewSeenAt) {
                    repo.store.renewSeenAt = at
                    say("后台值守已自动续期（${hhmm(at)}），不用重新登录")
                }
            }
            viewModelScope.launch {
                // 先续期、再刷新。以前顺序反了：token 过期时先读车况，弹一句「登录已过期」，
                // 紧接着又悄悄续上——人看到的是失败，实际上早就好了。
                if (repo.tokenDue()) renewWait(force = false, by = "auto")
                loadVehicles()
                refresh()
            }
            // 前台挂着的时候每 10 分钟看一眼：到点续，免得用到第 6 小时才发现被踢
            viewModelScope.launch {
                while (true) {
                    delay(10 * 60_000L)
                    renewWait(force = false, by = "auto")
                }
            }
        }
    }

    /**
     * 刷新车况。spinner 控制顶部转圈/读取态；report 控制成功后要不要给一句结果。
     * 只有人主动下拉、点底部标签重读时 report=true；启动、回前台、指令后的静默重读不弹。
     */
    fun refresh(spinner: Boolean = true, report: Boolean = false) {
        if (!repo.loggedIn()) return
        if (_st.value.busy) {
            if (spinner) say("上一条指令还在路上，稍等一下")
            return
        }
        // 正在读就不再叠一次：下拉动效已经在转，不用再出文字
        if (spinner && _st.value.loading) return
        viewModelScope.launch {
            if (spinner) _st.update { it.copy(loading = true) }
            val result = loadStateWithRetry()
            val s = result.getOrNull()
            // 手动刷成功留痕；失败按是否有旧缓存、是否连续失败决定提示强度
            if (spinner && s != null) op("read", "刷新车况", 1)
            if (s == null) handleRefreshFailure(result.exceptionOrNull(), manual = spinner)
            if (spinner) _st.update { it.copy(loading = false) }
            if (report && s != null) say("车况已更新")
        }
    }

    /** 弱网、云端限流或 T-BOX 休眠时，给车况读取两次短退避重试；登录/参数类错误不重试。 */
    private suspend fun loadStateWithRetry(): Result<CarState> {
        var result = loadStateResult()
        val backoffMs = longArrayOf(900L, 2200L)
        var attempt = 0
        while (
            attempt < backoffMs.size &&
            result.isFailure &&
            isTransientStateError(result.exceptionOrNull())
        ) {
            delay(backoffMs[attempt])
            result = loadStateResult()
            attempt++
        }
        return result
    }

    /** 指令后的即时核对仍走单次读取，避免和指令自身的等待/重试叠加成更长卡顿。 */
    private suspend fun loadState(): CarState? {
        val result = loadStateResult()
        result.exceptionOrNull()?.let(::reportStateFailure)
        return result.getOrNull()
    }

    /** 真读一次车况并落库、落缓存；成功后更新内存状态和本机账本。 */
    private suspend fun loadStateResult(): Result<CarState> {
        val out = runCatching { repo.state() }
        out.onSuccess { s ->
            stateFailStreak = 0
            // 每次读到车况就写一条当天快照，月度账本靠它算里程与充电量
            Ledger.record(getApplication(), repo.vin(), s.odometer, s.soc, s.charging, s.chargeKw)
            // 预热开关=车端真实加热状态；加热停了，上次"关不掉"的记录也跟着清掉
            val heating = s.batteryHeat || (s.ptcKw ?: 0.0) > 0
            if (repo.store.ptcOn != heating) repo.store.ptcOn = heating
            _st.update {
                it.copy(
                    state = s,
                    updatedAt = System.currentTimeMillis(),
                    loggedIn = true,
                    ptcOn = heating,
                    ptcOffTried = heating && it.ptcOffTried,
                    history = repo.history(),
                    ledger = Ledger.months(getApplication(), repo.vin()),
                    ledgerYear = Ledger.year(getApplication(), repo.vin()),
                    ledgerDays = Ledger.dayCount(getApplication(), repo.vin()),
                    sessions = Ledger.sessions(getApplication(), repo.vin()),
                    consumptions = Ledger.consumptionDays(getApplication(), repo.vin())
                )
            }
        }
        return out
    }

    private fun handleRefreshFailure(e: Throwable?, manual: Boolean) {
        val message = e?.message ?: "读取失败"
        val hasCache = _st.value.state != null
        val transient = isTransientStateError(e)
        stateFailStreak += 1

        when {
            // 没有旧数据可展示，或登录/签名/参数类错误：保留明确红条和操作记录。
            !hasCache || !transient -> reportStateFailure(e)
            manual -> {
                say("暂时连不上车辆，仍显示上次车况")
                op("read", "读取车况", 0, message)
            }
            // 后台静默刷新第一次失败不弹条，避免 T-BOX 休眠时反复覆盖其他提示。
            stateFailStreak >= 2 -> {
                say("车辆云端暂时无响应，仍显示上次车况")
                op("read", "读取车况", 0, message)
            }
        }
    }

    private fun reportStateFailure(e: Throwable?) {
        val message = friendlyAuthMessage(e?.message ?: "读取失败")
        fail(message)
        op("read", "读取车况", 0, message)
    }

    // friendlyAuthMessage / isTransientStateError 已移到 Messages.kt

    /** 回到前台时用：车况比 maxAgeMs 旧才去读，避免每次切回都打云端。 */
    fun refreshIfStale(maxAgeMs: Long = 45_000) {
        if (!repo.loggedIn()) return
        val at = _st.value.updatedAt
        if (at == 0L || System.currentTimeMillis() - at > maxAgeMs) refresh(false)
    }

    /**
     * 离车页「现在检查一次」：立刻读车况并按勾选项目全量判定，不受驻车等待时长限制。
     * 人就在 App 里，结果只走顶部提示和操作记录，不发系统通知；失败由 loadState 统一报错留痕。
     */
    fun checkAwayNow() {
        if (_st.value.busy) {
            say("上一条指令还在路上，稍等一下")
            return
        }
        if (_st.value.loading) {
            say("正在检查，稍等")
            return
        }
        viewModelScope.launch {
            _st.update { it.copy(loading = true) }
            val s = loadState()
            _st.update { it.copy(loading = false) }
            if (s == null) return@launch
            val issues = RemindEval.issues(s, repo.store, cabin = true)
            if (issues.isEmpty()) {
                val parts = RemindEval.okParts(s, repo.store, cabin = true)
                val text = if (parts.isEmpty()) "检查完成，当前没有异常" else "检查通过 · " + parts.joinToString(" · ")
                say(text)
                op("read", "立即检查", 1, text)
            } else {
                val text = issues.joinToString(" · ")
                fail("检查到问题：$text")
                op("read", "立即检查", 0, text)
            }
        }
    }

    // ---------- 账本口径 / 值守间隔 ----------

    /** 改后台刷新频率：服务每轮都重读设置，下一轮就生效。 */
    fun setPoll(sec: Int) {
        val v = sec.coerceIn(30, 900)
        repo.store.pollSec = v
        _st.update { it.copy(pollSec = v) }
        say(if (repo.store.remindEnabled) "后台刷新频率改成 $v 秒" else "值守没开，开了以后按 $v 秒刷新")
        op("setting", "后台刷新间隔 → $v 秒", 1)
    }

    /** 改离车等待时间：驻车满该秒数后才判定门/窗/尾门，后台每轮重读，下一轮生效。 */
    fun setAwayDelay(sec: Int) {
        val v = sec.coerceIn(10, 600)
        repo.store.awayDelaySec = v
        _st.update { it.copy(awayDelaySec = v) }
        say("驻车 $v 秒后开始离车判定")
        op("setting", "离车等待 → $v 秒", 1)
    }

    fun loadVehicles() {
        viewModelScope.launch {
            runCatching { repo.vehicles() }
                .onSuccess { list -> _st.update { it.copy(vehicles = list, pinSet = repo.hasPin()) } }
        }
    }

    fun pickVehicle(v: VehicleInfo) {
        if (v.vin == repo.vin()) return
        repo.useVehicle(v)
        _st.update {
            it.copy(
                state = null, updatedAt = 0L, trend = null, photo = null,
                ledger = Ledger.months(getApplication(), repo.vin()),
                ledgerYear = Ledger.year(getApplication(), repo.vin()),
                ledgerDays = Ledger.dayCount(getApplication(), repo.vin()),
                sessions = Ledger.sessions(getApplication(), repo.vin()),
                consumptions = Ledger.consumptionDays(getApplication(), repo.vin()),
                carAlias = repo.store.carAlias(repo.vin())
            )
        }
        repo.cachedState()?.let { (cached, at) ->
            _st.update { it.copy(state = cached, updatedAt = at) }
        }
        say("已切换到 ${v.name}")
        op("setting", "切换车辆 → ${v.name}", 1)
        refresh()
    }

    /** 给界面用的轻提示（导入前读文件失败之类） */
    fun note(text: String) = say(text)

    // ---------- 借鉴开源方案新增的轻驭能力：导航发车、一键备车、充电枪解锁、行程 Boost、车端计划 ----------

    fun sendPoiToCar(spot: PoiSpot) {
        act("导航已发到车") { repo.sendNavigation(spot) }
    }

    fun prepareNow(preset: PreparePreset) {
        act("「${preset.name}」已下发") { repo.sendPrepareCar(preset) }
    }

    fun unlockCharger() {
        act("已下发解锁充电枪") { repo.unlockCharger() }
    }

    /** 开启 30 分钟行程加速记录：后台值守按 20 秒读取云端缓存，不主动唤醒车辆。 */
    fun boostTrips(minutes: Int = 30) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        repo.store.boostUntil = until
        _st.update { it.copy(boostUntil = until) }
        say("已开启行程加速记录 ${minutes} 分钟：后台每 20 秒读一次云端缓存（不唤醒车辆）")
        op("setting", "开启行程加速记录 ${minutes} 分钟", 1)
        refresh(spinner = false)
        cn.imartin.leaplite.svc.WatchService.start(getApplication())
    }

    fun stopBoost() {
        repo.store.boostUntil = 0L
        _st.update { it.copy(boostUntil = 0L) }
        say("已停止行程加速记录，恢复常规轮询间隔")
        op("setting", "停止行程加速记录", 1)
    }

    fun sendSms(phone: String) {
        viewModelScope.launch {
            _st.update { it.copy(loading = true) }
            runCatching { repo.sendSms(phone) }
                .onSuccess { say(it) }
                .onFailure { fail(it.message ?: "发送失败") }
            _st.update { it.copy(loading = false) }
        }
    }

    fun login(phone: String, code: String) {
        viewModelScope.launch {
            _st.update { it.copy(loading = true) }
            runCatching { repo.login(phone, code) }
                .onSuccess {
                    _st.update { s -> s.copy(loggedIn = true, pinSet = repo.hasPin()) }
                    say("登录成功")
                    op("auth", "登录", 1, phone)
                    refresh()
                    loadVehicles()
                }
                .onFailure {
                    fail(it.message ?: "登录失败")
                    op("auth", "登录", 0, it.message)
                }
            _st.update { it.copy(loading = false) }
        }
    }

    fun logout() {
        // 先留痕再清状态：清完就不知道该记给哪辆车了
        op("auth", "退出登录", 1)
        repo.logout()
        _st.value = Ui(loggedIn = false)
    }

    fun setPin(pin: String) {
        repo.setPin(pin)
        _st.update { it.copy(pinSet = true) }
        op("setting", "设置操作密码", 1)
        say("操作密码已保存")
    }

    /**
     * 发一条指令并回收结果。
     * 传了 verify 的，会在 3.5 秒后再读一次车况核对：云端受理了但车没动，就明确说"还没变化"，
     * 不再让"已上锁"这种文案骗人。
     */
    private fun act(
        label: String,
        verify: (suspend (CarState) -> Boolean)? = null,
        block: suspend () -> String? = { null }
    ) {
        // 点下去立刻亮「正在下发」，不等网络回来——所有车控点击都先有回应
        _st.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val out = runCatching { block() }
                out.onSuccess { extra -> say(extra ?: label) }
                    .onFailure {
                        val m = it.message ?: "操作失败"
                        fail(m)
                        op("cmd", label, 0, m)
                    }
                if (out.isFailure) {
                    // 失败时也读一次，但不要再把错误条清掉
                    loadState()
                    return@launch
                }
                loadState()
                // 云端车况有延迟：指令下发后 3.5s 再读一次，开关和状态条跟真车对齐
                delay(3500)
                loadState()
                if (verify == null) {
                    op("cmd", label, 1)
                    return@launch
                }
                // 车端动作本来就要几秒（关窗、抬尾门），再给两次机会才判定没执行
                for (attempt in 0 until 2) {
                    val s1 = loadState()
                    if (s1 != null && runCatching { verify.invoke(s1) }.getOrDefault(true)) {
                        op("cmd", label, 1)
                        return@launch
                    }
                    if (attempt == 0) delay(2500)
                }
                // 读不到车况（登录过期、断网）和"车端真没动"是两回事，不能混成一句话
                val why = _st.value.err
                if (why != null) {
                    fail("$label：指令已下发，但读不到车况，是否生效无法确认（$why）")
                    op("cmd", label, 2, "读不到车况：$why")
                } else {
                    fail("$label：云端受理了，但车端状态没变，可能没执行，过一会儿下拉再刷一次")
                    op("cmd", label, 2, "车端状态未变化")
                }
            } finally {
                _st.update { it.copy(busy = false) }
            }
        }
    }

    // ---------- 车门 / 车身 ----------
    fun lock() = act("已上锁", { s -> s.locked == true }) {
        repo.cmd(110, mapOf("value" to "lock"), "已上锁")
    }

    fun unlock(force: Boolean = false) {
        if (!force && repo.store.unlockConfirm) {
            askConfirm("解锁车门？", "车辆解锁后任何人都可以拉门进入，请确认车辆在你的视线范围内。", "确认解锁") { unlock(true) }
            return
        }
        act("已解锁", { s -> s.locked == false }) {
            repo.cmd(110, mapOf("value" to "unlock"), "已解锁")
        }
    }

    /** 一次收尾：先锁车再关窗，串行下发，只有一条结果。 */
    fun lockAndCloseWindows() = act(
        "已上锁 · 车窗已全关",
        { s -> s.locked == true && s.windowsOpen == 0 }
    ) {
        repo.cmd(110, mapOf("value" to "lock"), "已上锁")
        repo.cmd(230, mapOf("value" to "0"), "车窗已全关")
        "已上锁 · 车窗已全关"
    }

    fun trunk(on: Boolean, force: Boolean = false) {
        if (on && !force && repo.store.trunkConfirm) {
            askConfirm("打开后备箱？", "后备箱即将开启，请确认车尾附近没有人和障碍物。", "确认打开") { trunk(true, true) }
            return
        }
        act(if (on) "后备箱已打开" else "后备箱已关闭", { s -> s.trunkOpen == on }) {
            repo.cmd(130, mapOf("value" to if (on) "true" else "false"), if (on) "后备箱已打开" else "后备箱已关闭")
        }
    }

    fun findCar() = act("已鸣笛寻车") { repo.cmd(120, mapOf("value" to "true"), "已鸣笛寻车") }

    fun windows(v: String, force: Boolean = false) {
        val name = when (v) {
            "0" -> "车窗已全关"
            "2" -> "车窗已微开"
            "5" -> "车窗已半开"
            else -> "车窗已全开"
        }
        // 关窗是安全动作直接执行；开窗、微开和半开按防误触设置确认
        if (v != "0" && !force && repo.store.windowConfirm) {
            askConfirm("降下车窗？", "车窗打开后会改变车内防盗与防雨状态，确认现在执行「$name」？", "确认执行") { windows(v, true) }
            return
        }
        act(name, { s -> if (v == "0") s.windowsOpen == 0 else s.windowsOpen > 0 }) {
            repo.cmd(230, mapOf("value" to v), name)
        }
    }

    fun sunshade(on: Boolean) =
        act(if (on) "遮阳帘已打开" else "遮阳帘已关闭") {
            repo.cmd(240, mapOf("value" to if (on) "10" else "0"), if (on) "遮阳帘已打开" else "遮阳帘已关闭")
        }

    // ---------- 空调 ----------
    fun acOff() = act("空调已关闭") {
        repo.cmd(
            170,
            linkedMapOf(
                "circle" to "out", "mode" to "nohotcold", "operate" to "off", "position" to "all",
                "temperature" to "26", "windlevel" to 4, "wshld" to "1"
            ),
            "空调已关闭"
        )
    }

    fun acOn(temp: Int, fan: Int, mode: String = "wind", circle: String = "out", auto: Boolean = false) =
        act("空调已开启") {
            repo.cmd(
                170,
                linkedMapOf(
                    "circle" to circle,
                    "mode" to mode,
                    "operate" to if (auto) "auto" else "manual",
                    "position" to "all",
                    "temperature" to temp.toString(),
                    "windlevel" to fan,
                    "wshld" to "0"
                ),
                "空调已开启 $temp℃"
            )
        }

    fun acPreset(kind: String) {        val body = when (kind) {
            "cool" -> linkedMapOf<String, Any?>(
                "circle" to "in", "mode" to "cold", "operate" to "manual", "position" to "all",
                "temperature" to "18", "windlevel" to 7, "wshld" to "1"
            )
            "heat" -> linkedMapOf<String, Any?>(
                "circle" to "in", "mode" to "hot", "operate" to "manual", "position" to "all",
                "temperature" to "32", "windlevel" to 7, "wshld" to "1"
            )
            "odor" -> linkedMapOf<String, Any?>(
                "circle" to "out", "mode" to "nohotcold", "operate" to "manual", "position" to "all",
                "temperature" to "24", "windlevel" to 4, "wshld" to "1"
            )
            else -> linkedMapOf<String, Any?>(
                "circle" to "in", "mode" to "nohotcold", "operate" to "auto", "position" to "all",
                "temperature" to "24", "windlevel" to 7, "wshld" to "2"
            )
        }
        val name = when (kind) {
            "cool" -> "极速降温"
            "heat" -> "极速升温"
            "odor" -> "快速除味"
            else -> "前挡除霜"
        }
        act(name) { repo.cmd(170, body, "$name 已下发") }
    }

    /** 前挡除霜开关：开走 170 除霜预设（wshld=2），关则同一路指令把 wshld 归 0。 */
    fun defrost(on: Boolean) = act(if (on) "前挡除霜已开" else "前挡除霜已关") {
        val body = linkedMapOf<String, Any?>(
            "circle" to "in",
            "mode" to "nohotcold",
            "operate" to if (on) "auto" else "manual",
            "position" to "all",
            "temperature" to "24",
            "windlevel" to if (on) 7 else 3,
            "wshld" to if (on) "2" else "0"
        )
        repo.cmd(170, body, if (on) "前挡除霜已开" else "前挡除霜已关")
    }

    // ---------- 舒适 ----------
    fun seat(pos: String, level: Int, heat: Boolean) {
        val name = (if (heat) "座椅加热" else "座椅通风") + (if (level == 0) "已关" else " 第 $level 档")
        act(name) {
            repo.cmd(
                if (heat) 301 else 370,
                linkedMapOf("position" to pos, "level" to level.toString()),
                name
            )
        }
    }

    fun steeringHeat(on: Boolean) =
        act(if (on) "方向盘加热已开" else "方向盘加热已关") {
            repo.cmd(320, mapOf("level" to if (on) "2" else "1"), if (on) "方向盘加热已开" else "方向盘加热已关")
        }

    fun mirrorHeat(on: Boolean) =
        act(if (on) "后视镜加热已开" else "后视镜加热已关") {
            repo.cmd(440, mapOf("value" to if (on) "2" else "1"), if (on) "后视镜加热已开" else "后视镜加热已关")
        }

    // ---------- 安全 / 充电 ----------
    fun sentry(on: Boolean) =
        act(if (on) "哨兵模式已开启" else "哨兵模式已关闭", { s -> s.sentry == on }) {
            repo.cmd(400, mapOf("value" to if (on) "on" else "off"), if (on) "哨兵模式已开启" else "哨兵模式已关闭")
        }

    fun chargeSwitch(on: Boolean) =
        act(if (on) "已开始充电" else "已停止充电", { s -> s.charging == on }) {
            repo.cmd(193, mapOf("value" to if (on) "start" else "stop"), if (on) "已开始充电" else "已停止充电")
        }

    /** 空调开着时改温度/风量/模式：静默下发，不刷屏、不弹 loading，失败才报错。 */
    fun acLive(temp: Int, fan: Int, mode: String, circle: String, auto: Boolean) {
        viewModelScope.launch {
            runCatching {
                repo.cmd(
                    170,
                    linkedMapOf(
                        "circle" to circle,
                        "mode" to mode,
                        "operate" to if (auto) "auto" else "manual",
                        "position" to "all",
                        "temperature" to temp.toString(),
                        "windlevel" to fan,
                        "wshld" to "0"
                    ),
                    "空调"
                )
            }.onFailure { fail("空调没调成功：${it.message}") }
            refresh(false)
        }
    }

    fun ptc(on: Boolean) {
        repo.store.ptcOn = on
        // 关闭时先记下"我按的是关"，等下刷新如果车端还在加热，界面要提这句
        _st.update { it.copy(ptcOn = on, ptcOffTried = !on) }
        act(if (on) "电池预热已开" else "电池预热已关") {
            repo.cmd(160, mapOf("value" to if (on) "ptcon" else "ptcoff"), if (on) "电池预热已开" else "电池预热已关")
        }
    }

    fun healthy(on: Boolean) = act("健康充电") { repo.healthy(on) }

    /**
     * report = 读到结果后要不要在顶部说一声；进页面自动读、改完设置顺手重读时不说，只有结果展示。
     * 已有旧计划时的后台重读连转圈也不亮（silent），避免每次切进页面顶部都闪一下；
     * 第一次还没数据时仍置 busy，让页面顶部给出加载指示。
     */
    /** 充电计划是否真的在请求：静默重读不亮 planBusy，但去重不能失效。 */
    private var planRunning = false

    fun loadPlan(report: Boolean = true) {
        if (planRunning) return
        val silent = !report && _st.value.plan != null
        planRunning = true
        viewModelScope.launch {
            if (!silent) _st.update { it.copy(planBusy = true) }
            val out = runCatching { repo.plan() }
            planRunning = false
            if (!silent) _st.update { it.copy(planBusy = false) }
            out.onSuccess { p ->
                _st.update { it.copy(plan = p) }
                if (report) {
                    say("充电计划已读取 · 上限 " + p.percent + "%")
                }
                op("read", "读取充电计划", 1)
            }.onFailure { e ->
                fail(e.message ?: "读取充电计划失败")
                op("read", "读取充电计划", 0, e.message)
            }
        }
    }

    fun setSoc(percent: Int) = act("充电上限已设为 $percent%") {
        repo.setPlan(percent = percent).also { loadPlan(report = false) }
    }

    fun setPlan(enable: Boolean) =
        act(if (enable) "预约充电已开" else "预约充电已关") {
            repo.setPlan(enable = enable).also { loadPlan(report = false) }
        }

    fun setPlanWindow(begin: String, end: String) =
        act("预约时段 $begin – $end") {
            repo.setPlan(begin = begin, end = end).also { loadPlan(report = false) }
        }

    /** 同 loadPlan：有旧记录时的自动重读静默，第一次没数据才亮顶部转圈。 */
    private var trendRunning = false

    fun loadTrend(report: Boolean = true) {
        if (trendRunning) return
        val silent = !report && _st.value.trend != null
        trendRunning = true
        viewModelScope.launch {
            if (!silent) _st.update { it.copy(trendBusy = true) }
            val out = runCatching { repo.trend() }
            trendRunning = false
            if (!silent) _st.update { it.copy(trendBusy = false) }
            out.onSuccess { t ->
                _st.update { it.copy(trend = t) }
                if (report) {
                    say("记录已更新 · 总里程 ${t.totalMileage} km")
                }
                op("read", "读取记录", 1)
            }.onFailure { e ->
                fail(e.message ?: "读取记录失败")
                op("read", "读取记录", 0, e.message)
            }
        }
    }

    fun loadPhoto() {
        if (_st.value.loading) {
            say("正在获取照片，稍等")
            return
        }
        viewModelScope.launch {
            _st.update { it.copy(loading = true) }
            runCatching { repo.parkingPhoto() }
                .onSuccess { b ->
                    _st.update { it.copy(photo = b) }
                    // 返回空表示车里这次没上报，得说一句，不然点完像没反应
                    say(if (b.isEmpty()) "车里这次没上报驻车照片" else "驻车照片已更新")
                }
                .onFailure { e ->
                    fail(e.message ?: "读取驻车照片失败")
                    op("read", "读取驻车照片", 0, e.message)
                }
            _st.update { it.copy(loading = false) }
        }
    }

    fun setWatching(on: Boolean) {
        val ctx = getApplication<Application>()
        // 系统接了才落开关；被拦了就把开关拨回去并说清楚，不留假亮着的开关
        val ok = runCatching {
            if (on) cn.imartin.leaplite.svc.WatchService.start(ctx)
            else { cn.imartin.leaplite.svc.WatchService.stop(ctx); true }
        }.getOrDefault(false)
        if (!ok) {
            if (on) runCatching { cn.imartin.leaplite.svc.WatchService.stop(ctx) }
            fail("离车值守没开起来：系统拦了后台服务，检查一下通知权限和电池优化")
            op("setting", "开启离车值守", 0, "系统拦了前台服务")
            _st.update { it.copy(watching = repo.store.remindEnabled) }
            return
        }
        repo.store.remindEnabled = on
        _st.update { it.copy(watching = on) }
        say(
            if (on) "值守已开 · 驻车 ${repo.store.awayDelaySec} 秒后判定，每 ${repo.store.pollSec} 秒刷新"
            else "离车值守已关"
        )
        op(
            "setting",
            if (on) "开启离车值守" else "关闭离车值守",
            1,
            if (on) "等待 ${repo.store.awayDelaySec}s · 刷新 ${repo.store.pollSec}s" else null
        )
    }

    fun setRemindFlag(name: String, on: Boolean) {
        when (name) {
            "lock" -> repo.store.remindLock = on
            "window" -> repo.store.remindWindow = on
            "trunk" -> repo.store.remindTrunk = on
            "tire" -> repo.store.remindTire = on
            "soc" -> repo.store.remindSoc = on
            "charge" -> repo.store.remindCharge = on
        }
        val label = when (name) {
            "lock" -> "没锁车提醒"
            "window" -> "车窗没关提醒"
            "trunk" -> "后备箱没关提醒"
            "tire" -> "胎压异常提醒"
            "soc" -> "低电提醒"
            else -> "充电状态提醒"
        }
        say(
            if (on) "已开 · $label"
            else "已关 · $label"
        )
        op("setting", (if (on) "开启 " else "关闭 ") + label, 1)
    }

    fun remindFlags(): Map<String, Boolean> = mapOf(
        "lock" to repo.store.remindLock,
        "window" to repo.store.remindWindow,
        "trunk" to repo.store.remindTrunk,
        "tire" to repo.store.remindTire,
        "soc" to repo.store.remindSoc,
        "charge" to repo.store.remindCharge
    )

    // ---------- 位置场景：实现整体在 SceneStore.kt ----------

    private val sceneStore by lazy { SceneStore(_st, repo, ::say, ::fail, ::op) }

    fun reloadSceneLogs() = sceneStore.reloadLogs()

    fun addScene(name: String, radius: Int, action: String) = sceneStore.add(name, radius, action)

    fun deleteScene(id: String) = sceneStore.delete(id)

    fun toggleScene(id: String, on: Boolean) = sceneStore.toggle(id, on)

    fun updateScene(id: String, action: String, radius: Int) = sceneStore.update(id, action, radius)
    // ---------- 首页快捷按钮 ----------

    fun setQuick(index: Int, id: String) {
        val cur = _st.value.quick.toMutableList()
        while (cur.size <= index) cur.add("find")
        cur[index] = id
        repo.store.quickActions = cur.joinToString(",")
        _st.update { it.copy(quick = cur) }
        say("第 ${index + 1} 个快捷按钮已换")
        op("setting", "首页快捷 ${index + 1} → $id", 1)
    }

    // ---------- 安全、偏好、数据管理与在线更新 ----------

    /** kind: unlock / trunk / window / charger / widget / tile，六个确认开关各自独立。 */
    fun setConfirm(kind: String, on: Boolean) {
        val s = repo.store
        val label = when (kind) {
            "unlock" -> { s.unlockConfirm = on; "解锁车门" }
            "trunk" -> { s.trunkConfirm = on; "开后备箱" }
            "window" -> { s.windowConfirm = on; "降下车窗" }
            "charger" -> { s.chargerConfirm = on; "解锁充电枪" }
            "widget" -> { s.widgetConfirm = on; "桌面小组件" }
            "tile" -> { s.tileConfirm = on; "控制中心磁贴" }
            else -> return
        }
        _st.update {
            it.copy(
                unlockConfirm = s.unlockConfirm,
                trunkConfirm = s.trunkConfirm,
                windowConfirm = s.windowConfirm,
                chargerConfirm = s.chargerConfirm,
                widgetConfirm = s.widgetConfirm,
                tileConfirm = s.tileConfirm
            )
        }
        op("setting", if (on) "开启${label}确认" else "关闭${label}确认", 1)
    }

    /** 返回 true 表示开关已生效；设备没有安全锁屏时提示先设置锁屏密码。 */
    fun setAppLock(on: Boolean): Boolean {
        if (on) {
            val km = getApplication<Application>().getSystemService(android.app.KeyguardManager::class.java)
            if (km == null || !km.isKeyguardSecure) {
                fail("开启应用锁需要先在手机系统设置里设置锁屏密码、指纹或人脸")
                return false
            }
        }
        repo.store.appLockEnabled = on
        _st.update { it.copy(appLockEnabled = on) }
        say(if (on) "应用锁已开启，下次进入轻驭需验证锁屏" else "应用锁已关闭")
        op("setting", if (on) "开启应用锁" else "关闭应用锁", 1)
        return true
    }

    fun setTireUnitKpa(on: Boolean) {
        repo.store.tireUnitKpa = on
        _st.update { it.copy(tireUnitKpa = on) }
        op("setting", "胎压单位 → " + if (on) "kPa" else "bar", 1)
    }

    fun setPreferDynamicRange(on: Boolean) {
        repo.store.preferDynamicRange = on
        _st.update { it.copy(preferDynamicRange = on) }
        op("setting", "续航口径 → " + if (on) "动态优先" else "标准优先", 1)
        refresh(spinner = false)
    }

    fun setMapPreference(pref: String) {
        repo.store.mapPreference = pref
        _st.update { it.copy(mapPreference = pref) }
        op("setting", "地图偏好 → $pref", 1)
    }

    fun setAutoCheckUpdate(on: Boolean) {
        repo.store.autoCheckUpdate = on
        _st.update { it.copy(autoCheckUpdate = on) }
        if (on) checkUpdate(manual = false)
    }

    fun silentCheckUpdateOnBoot() {
        if (repo.store.autoCheckUpdate) checkUpdate(manual = false)
    }

    fun saveCarAlias(text: String) {
        val vin = repo.vin() ?: return
        repo.store.setCarAlias(vin, text)
        val saved = repo.store.carAlias(vin)
        _st.update { it.copy(carAlias = saved) }
        say(if (saved.isEmpty()) "车辆备注已清除" else "车辆备注已保存")
    }

    fun resetSettingsDefaults() {
        repo.store.resetPrefsToDefaults()
        applyTheme(0, notify = false)
        repo.store.quickActions = "find,trunk,window,remind"
        _st.update {
            it.copy(
                themeMode = 0,
                packKwh = repo.store.packKwh,
                priceYuan = repo.store.priceYuan,
                quick = listOf("find", "trunk", "window", "remind"),
                tireUnitKpa = false,
                preferDynamicRange = false,
                mapPreference = "auto",
                unlockConfirm = false,
                trunkConfirm = false,
                windowConfirm = false,
                chargerConfirm = false,
                widgetConfirm = false,
                tileConfirm = false,
                appLockEnabled = false,
                autoCheckUpdate = false
            )
        }
        cn.imartin.leaplite.svc.WidgetUpdate.push(getApplication())
        op("setting", "恢复默认设置（保留登录和账本）", 1)
        say("已恢复默认设置，登录、密码和账本未动")
        refresh(spinner = false)
    }

    fun clearOpsWithNotice() {
        clearOps()
        op("setting", "清空操作记录", 1)
    }

    // ---------- 本机账本：实现整体在 LedgerIO.kt ----------

    private val ledgerIO by lazy {
        LedgerIO(getApplication(), _st, viewModelScope, repo, ::say, ::fail, ::op)
    }

    fun setPack(kwh: Double) = ledgerIO.setPack(kwh)

    fun setPrice(yuan: Double) = ledgerIO.setPrice(yuan)

    fun exportLedger() = ledgerIO.export()

    fun importLedger(text: String) = ledgerIO.importCsv(text)

    fun clearLedgerData() = ledgerIO.clear()

    // ---------- 设置备份：实现整体在 SettingsIO.kt ----------

    private val settingsIO by lazy {
        SettingsIO(getApplication(), viewModelScope, repo, ::say, ::fail, ::op) { afterSettingsImport() }
    }

    fun exportSettings(groups: Set<String>) = settingsIO.export(groups)

    fun importSettings(text: String) = settingsIO.import(text)

    /** 导入后把偏好、主题和桌面图标重新对齐一次，界面立刻变过来。 */
    private fun afterSettingsImport() {
        val s = repo.store
        applyTheme(s.themeMode, notify = false)
        _st.update {
            it.copy(
                packKwh = s.packKwh,
                priceYuan = s.priceYuan,
                pollSec = s.pollSec,
                awayDelaySec = s.awayDelaySec,
                tireUnitKpa = s.tireUnitKpa,
                preferDynamicRange = s.preferDynamicRange,
                mapPreference = s.mapPreference,
                autoCheckUpdate = s.autoCheckUpdate,
                quick = s.quickActions.split(",").filter { q -> q.isNotBlank() },
                iconFollowPalette = s.iconFollowPalette,
                unlockConfirm = s.unlockConfirm,
                trunkConfirm = s.trunkConfirm,
                windowConfirm = s.windowConfirm,
                chargerConfirm = s.chargerConfirm,
                widgetConfirm = s.widgetConfirm,
                tileConfirm = s.tileConfirm
            )
        }
        if (s.iconFollowPalette) {
            runCatching { cn.imartin.leaplite.svc.IconSwitcher.apply(getApplication(), s.palette) }
        }
    }

    // ---------- 应用更新：实现整体在 UpdateCenter.kt ----------

    private val updates by lazy {
        UpdateCenter(getApplication(), _st, viewModelScope, ::note, ::say, ::fail)
    }

    fun checkUpdate(manual: Boolean = true) = updates.check(manual)

    fun downloadOrInstallUpdate() = updates.downloadOrInstall()

    fun openReleasePage(url: String? = null) = updates.openReleasePage(url)

    fun openUrl(url: String) = updates.openUrl(url)
}

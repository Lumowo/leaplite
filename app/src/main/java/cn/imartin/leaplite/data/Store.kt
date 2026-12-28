package cn.imartin.leaplite.data

import android.content.Context
import java.util.UUID

class Store(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("leaplite", Context.MODE_PRIVATE)

    init {
        // 防误触开关自本版起默认关闭。旧版已把 true 写进本地，一次性改为关，
        // 之后用户手动开启的值不再被覆盖。全新安装时本就为 false，此步无副作用。
        if (!sp.getBoolean("confirmDefaultOffApplied", false)) {
            sp.edit()
                .putBoolean("confirmRisky", false)
                .putBoolean("widgetConfirm", false)
                .putBoolean("confirmDefaultOffApplied", true)
                .apply()
        }
        // 确认开关按动作与入口拆开：旧的一把总开关按原值分给四个子开关，
        // 旧的小组件开关分给小组件与磁贴，随后删掉旧键，避免再被误读。
        if (!sp.getBoolean("confirmSplitApplied", false)) {
            val risky = sp.getBoolean("confirmRisky", false)
            val widget = sp.getBoolean("widgetConfirm", false)
            sp.edit()
                .putBoolean("unlockConfirm", risky)
                .putBoolean("trunkConfirm", risky)
                .putBoolean("windowConfirm", risky)
                .putBoolean("chargerConfirm", risky)
                .putBoolean("tileConfirm", widget)
                .putBoolean("confirmSplitApplied", true)
                .remove("confirmRisky")
                .apply()
        }
    }

    fun load(s: Sess) {
        s.deviceId = sp.getString("deviceId", null) ?: UUID.randomUUID().toString().replace("-", "")
        s.phone = sp.getString("phone", null)
        s.token = Crypto.decrypt(sp.getString("token", null))
        s.tokenAt = sp.getLong("tokenAt", 0L)
        s.refreshToken = Crypto.decrypt(sp.getString("refreshToken", null))
        s.accountId = sp.getString("accountId", null)
        s.carToken = Crypto.decrypt(sp.getString("carToken", null))
        s.carTokenAt = sp.getLong("carTokenAt", 0L)
        s.r2 = Crypto.decrypt(sp.getString("r2", null))
        s.r3 = Crypto.decrypt(sp.getString("r3", null))
        s.vin = sp.getString("vin", null)
        s.carType = sp.getString("carType", null)
        s.carName = sp.getString("carName", null)
        s.pin = Crypto.decrypt(sp.getString("pin", null))
        // 旧版明文凭证自动迁移为 Keystore 密文
        val ed = sp.edit()
        var dirty = false
        listOf("token", "refreshToken", "carToken", "r2", "r3", "pin").forEach { k ->
            val raw = sp.getString(k, null)
            if (Crypto.needsMigration(raw)) {
                val enc = Crypto.encrypt(Crypto.decrypt(raw))
                if (enc != null && enc != raw) {
                    ed.putString(k, enc)
                    dirty = true
                }
            }
        }
        if (dirty) ed.apply()
    }

    fun save(s: Sess) {
        sp.edit()
            .putString("deviceId", s.deviceId)
            .putString("phone", s.phone)
            .putString("token", Crypto.encrypt(s.token))
            .putLong("tokenAt", s.tokenAt)
            .putString("refreshToken", Crypto.encrypt(s.refreshToken))
            .putString("accountId", s.accountId)
            .putString("carToken", Crypto.encrypt(s.carToken))
            .putLong("carTokenAt", s.carTokenAt)
            .putString("r2", Crypto.encrypt(s.r2))
            .putString("r3", Crypto.encrypt(s.r3))
            .putString("vin", s.vin)
            .putString("carType", s.carType)
            .putString("carName", s.carName)
            .putString("pin", Crypto.encrypt(s.pin))
            .apply()
    }

    fun clearSession() {
        val vin = sp.getString("vin", null)
        sp.edit()
            .remove("phone").remove("token").remove("tokenAt").remove("refreshToken").remove("accountId")
            .remove("carToken").remove("carTokenAt").remove("r2").remove("r3")
            .remove("vin").remove("carType").remove("carName").remove("pin")
            .also { ed ->
                if (!vin.isNullOrBlank()) {
                    ed.remove(stateJsonKey(vin)).remove(stateAtKey(vin))
                }
            }
            .apply()
    }

    // ---- 最近一次成功车况：弱网/T-BOX 休眠时先展示旧值 ----

    fun cachedCarState(vin: String?): Pair<String, Long>? {
        val id = vin?.takeIf { it.isNotBlank() } ?: return null
        val json = sp.getString(stateJsonKey(id), null) ?: return null
        val at = sp.getLong(stateAtKey(id), 0L)
        return json to at
    }

    fun saveCarStateCache(vin: String, json: String, at: Long) {
        if (vin.isBlank()) return
        sp.edit()
            .putString(stateJsonKey(vin), json)
            .putLong(stateAtKey(vin), at)
            .apply()
    }

    private fun stateJsonKey(vin: String) = "stateJson_$vin"
    private fun stateAtKey(vin: String) = "stateAt_$vin"

    var remindEnabled: Boolean
        get() = sp.getBoolean("remindEnabled", false)
        set(v) = sp.edit().putBoolean("remindEnabled", v).apply()

    var remindLock: Boolean
        get() = sp.getBoolean("remindLock", true)
        set(v) = sp.edit().putBoolean("remindLock", v).apply()

    var remindWindow: Boolean
        get() = sp.getBoolean("remindWindow", true)
        set(v) = sp.edit().putBoolean("remindWindow", v).apply()

    var remindTrunk: Boolean
        get() = sp.getBoolean("remindTrunk", true)
        set(v) = sp.edit().putBoolean("remindTrunk", v).apply()

    var remindTire: Boolean
        get() = sp.getBoolean("remindTire", true)
        set(v) = sp.edit().putBoolean("remindTire", v).apply()

    var remindSoc: Boolean
        get() = sp.getBoolean("remindSoc", true)
        set(v) = sp.edit().putBoolean("remindSoc", v).apply()

    var remindCharge: Boolean
        get() = sp.getBoolean("remindCharge", true)
        set(v) = sp.edit().putBoolean("remindCharge", v).apply()

    var pollSec: Int
        get() = sp.getInt("pollSec", 60)
        set(v) = sp.edit().putInt("pollSec", v).apply()

    /** 驻车后等多少秒才认定「离车」并判定门/窗/尾门，可选 30/60/90。 */
    var awayDelaySec: Int
        get() = sp.getInt("awayDelaySec", 90)
        set(v) = sp.edit().putInt("awayDelaySec", v).apply()

    /** 电池容量（kWh）：账本把 SOC 涨幅换成度数时用，默认按 C10 的 70 算。 */
    var packKwh: Double
        get() = sp.getFloat("packKwh", 70f).toDouble()
        set(v) = sp.edit().putFloat("packKwh", v.toFloat()).apply()

    /** 电费单价（元/度）：账本里的估算电费用它乘度数。 */
    var priceYuan: Double
        get() = sp.getFloat("priceYuan", 0.6f).toDouble()
        set(v) = sp.edit().putFloat("priceYuan", v.toFloat()).apply()

    /** 0 = 跟随系统，1 = 白天，2 = 黑夜 */
    var themeMode: Int
        get() = sp.getInt("themeMode", 0)
        set(v) = sp.edit().putInt("themeMode", v).apply()

    /** 配色下标，见 ui/Palettes.all；默认石墨 */
    var palette: Int
        get() = sp.getInt("palette", cn.imartin.leaplite.ui.Palettes.DEFAULT)
        set(v) = sp.edit().putInt("palette", v).apply()

    /** 桌面图标是否跟随配色（activity-alias 切换，默认不跟随） */
    var iconFollowPalette: Boolean
        get() = sp.getBoolean("iconFollowPalette", false)
        set(v) = sp.edit().putBoolean("iconFollowPalette", v).apply()

    var chargeTarget: Int
        get() = sp.getInt("chargeTarget", 80)
        set(v) = sp.edit().putInt("chargeTarget", v).apply()

    var hiddenSignals: Set<String>
        get() = sp.getStringSet("hiddenSignals", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("hiddenSignals", v).apply()

    var lastAlertAt: Long
        get() = sp.getLong("lastAlertAt", 0L)
        set(v) = sp.edit().putLong("lastAlertAt", v).apply()

    /** 电池预热：车端没有"预热开关"状态位，只能记住最后一次下发的指令。 */
    var ptcOn: Boolean
        get() = sp.getBoolean("ptcOn", false)
        set(v) = sp.edit().putBoolean("ptcOn", v).apply()

    // ---- 账号续期记录 ----

    /**
     * 上次续期的时间与来源：auto（前台自动）/ manual（设置页手动点）/ watch（后台值守）。
     *
     * 以前续完不留痕：人只看到「登录已过期」，打开设置才发现早就顺延了，
     * 分不清到底续没续、什么时候续的。这里把结果落成一条可查的事实。
     */
    var lastRenewAt: Long
        get() = sp.getLong("lastRenewAt", 0L)
        set(v) = sp.edit().putLong("lastRenewAt", v).apply()

    var lastRenewBy: String
        get() = sp.getString("lastRenewBy", "") ?: ""
        set(v) = sp.edit().putString("lastRenewBy", v).apply()

    /** 已经跟人说过的那次续期：只在"后台值守替你续过"时补一句，同一件事不重复播报 */
    var renewSeenAt: Long
        get() = sp.getLong("renewSeenAt", 0L)
        set(v) = sp.edit().putLong("renewSeenAt", v).apply()

    // ---- 桌面小组件缓存 ----

    var wSoc: Int
        get() = sp.getInt("wSoc", -1)
        set(v) = sp.edit().putInt("wSoc", v).apply()

    var wRange: Int
        get() = sp.getInt("wRange", -1)
        set(v) = sp.edit().putInt("wRange", v).apply()

    var wLocked: Boolean
        get() = sp.getBoolean("wLocked", false)
        set(v) = sp.edit().putBoolean("wLocked", v).apply()

    var wWindows: Int
        get() = sp.getInt("wWindows", 0)
        set(v) = sp.edit().putInt("wWindows", v).apply()

    var wCharging: Boolean
        get() = sp.getBoolean("wCharging", false)
        set(v) = sp.edit().putBoolean("wCharging", v).apply()

    /** 充电功率（kW）：小于等于 0 就没在充，小组件不显示这一行 */
    var wKw: Float
        get() = sp.getFloat("wKw", 0f)
        set(v) = sp.edit().putFloat("wKw", v).apply()

    /** 小组件后备箱按键要能开也能关，得记住车端上次报的尾门状态 */
    var wTrunk: Boolean
        get() = sp.getBoolean("wTrunk", false)
        set(v) = sp.edit().putBoolean("wTrunk", v).apply()

    var wUpdated: Long
        get() = sp.getLong("wUpdated", 0L)
        set(v) = sp.edit().putLong("wUpdated", v).apply()

    /** 小组件按了按钮之后那行字的回执：发送中 / 已上锁 / 没成功，过一会儿自动退回更新时间 */
    var wMsg: String
        get() = sp.getString("wMsg", "") ?: ""
        set(v) = sp.edit().putString("wMsg", v).apply()

    var wMsgAt: Long
        get() = sp.getLong("wMsgAt", 0L)
        set(v) = sp.edit().putLong("wMsgAt", v).apply()

    var wMsgBad: Boolean
        get() = sp.getBoolean("wMsgBad", false)
        set(v) = sp.edit().putBoolean("wMsgBad", v).apply()

    // ---- 场景与快捷按钮 ----
    var scenesJson: String
        get() = sp.getString("scenes", "[]") ?: "[]"
        set(v) = sp.edit().putString("scenes", v).apply()

    var quickActions: String
        get() = sp.getString("quickActions", "find,climate,remind") ?: "find,climate,remind"
        set(v) = sp.edit().putString("quickActions", v).apply()

    /** 位置场景最近触发的本地记录，一行一条，新的在前 */
    var sceneLog: String
        get() = sp.getString("sceneLog", "") ?: ""
        set(v) = sp.edit().putString("sceneLog", v).apply()

    var socHistory: String
        get() = sp.getString("socHistory", "[]") ?: "[]"
        set(v) = sp.edit().putString("socHistory", v).apply()

    // ---- 安全、显示偏好与更新 ----

    /** App 内解锁车门是否弹二次确认。默认关闭，一步直达。 */
    var unlockConfirm: Boolean
        get() = sp.getBoolean("unlockConfirm", false)
        set(v) = sp.edit().putBoolean("unlockConfirm", v).apply()

    /** App 内打开后备箱是否弹二次确认（关闭后备箱始终一步直达）。 */
    var trunkConfirm: Boolean
        get() = sp.getBoolean("trunkConfirm", false)
        set(v) = sp.edit().putBoolean("trunkConfirm", v).apply()

    /** App 内降下车窗是否弹二次确认（关窗始终一步直达）。 */
    var windowConfirm: Boolean
        get() = sp.getBoolean("windowConfirm", false)
        set(v) = sp.edit().putBoolean("windowConfirm", v).apply()

    /** App 内解锁充电枪是否弹二次确认。 */
    var chargerConfirm: Boolean
        get() = sp.getBoolean("chargerConfirm", false)
        set(v) = sp.edit().putBoolean("chargerConfirm", v).apply()

    /** 桌面小组件点解锁、从关闭态开后备箱前是否弹二次确认。默认关闭，一步直达。 */
    var widgetConfirm: Boolean
        get() = sp.getBoolean("widgetConfirm", false)
        set(v) = sp.edit().putBoolean("widgetConfirm", v).apply()

    /** 控制中心「轻驭车锁」磁贴解锁前是否弹二次确认（上锁始终一步直达）。 */
    var tileConfirm: Boolean
        get() = sp.getBoolean("tileConfirm", false)
        set(v) = sp.edit().putBoolean("tileConfirm", v).apply()

    /** 进入 App 应用锁（走系统锁屏密码/指纹验证）。 */
    var appLockEnabled: Boolean
        get() = sp.getBoolean("appLockEnabled", false)
        set(v) = sp.edit().putBoolean("appLockEnabled", v).apply()

    /** 胎压显示单位：false 用 bar（默认），true 用 kPa。 */
    var tireUnitKpa: Boolean
        get() = sp.getBoolean("tireUnitKpa", false)
        set(v) = sp.edit().putBoolean("tireUnitKpa", v).apply()

    /** 续航口径：false 优先标准续航 2188，true 优先动态/高速续航 3260（无信号时自动回退）。 */
    var preferDynamicRange: Boolean
        get() = sp.getBoolean("preferDynamicRange", false)
        set(v) = sp.edit().putBoolean("preferDynamicRange", v).apply()

    /** 打开地图偏好：auto / amap / geo。 */
    var mapPreference: String
        get() = sp.getString("mapPreference", "auto") ?: "auto"
        set(v) = sp.edit().putString("mapPreference", v).apply()

    /** 启动 App 时静默检查 GitHub 新版本（只提示，不自动下载）。 */
    var autoCheckUpdate: Boolean
        get() = sp.getBoolean("autoCheckUpdate", false)
        set(v) = sp.edit().putBoolean("autoCheckUpdate", v).apply()

    /** 最近错误摘要（本机留存，最多 20 条，换行分隔），用于反馈时复制诊断信息。 */
    var recentErrors: String
        get() = sp.getString("recentErrors", "") ?: ""
        set(v) = sp.edit().putString("recentErrors", v).apply()

    /** 离车提醒值守服务的最近心跳时刻（每轮轮询更新一次），用于判断后台是否还在真跑。 */
    var lastWatchBeatAt: Long
        get() = sp.getLong("lastWatchBeatAt", 0L)
        set(v) = sp.edit().putLong("lastWatchBeatAt", v).apply()

    /** 手动标记的停车位置（按车辆 VIN 隔离，经纬度存字符串避免 Float 精度损失），Triple: lat, lon, 标记时间戳。 */
    fun parkSpot(vin: String?): Triple<Double, Double, Long>? {
        if (vin.isNullOrBlank()) return null
        val la = sp.getString("parkLat_$vin", null)?.toDoubleOrNull() ?: return null
        val lo = sp.getString("parkLon_$vin", null)?.toDoubleOrNull() ?: return null
        val at = sp.getLong("parkAt_$vin", 0L)
        return Triple(la, lo, at)
    }

    fun setParkSpot(vin: String?, lat: Double, lon: Double) {
        if (vin.isNullOrBlank()) return
        sp.edit()
            .putString("parkLat_$vin", lat.toString())
            .putString("parkLon_$vin", lon.toString())
            .putLong("parkAt_$vin", System.currentTimeMillis())
            .apply()
    }

    fun clearParkSpot(vin: String?) {
        if (vin.isNullOrBlank()) return
        sp.edit().remove("parkLat_$vin").remove("parkLon_$vin").remove("parkAt_$vin").apply()
    }

    fun carAlias(vin: String?): String =
        if (vin.isNullOrBlank()) "" else sp.getString("alias_$vin", "") ?: ""

    fun setCarAlias(vin: String?, text: String) {
        if (vin.isNullOrBlank()) return
        sp.edit().putString("alias_$vin", text.trim().take(20)).apply()
    }

    /** 恢复显示、账本口径与操作偏好默认值；不动登录态、操作密码、车辆绑定和账本数据。 */
    fun resetPrefsToDefaults() {
        sp.edit()
            .putInt("themeMode", 0)
            .putInt("palette", cn.imartin.leaplite.ui.Palettes.DEFAULT)
            .putFloat("packKwh", 70f)
            .putFloat("priceYuan", 0.6f)
            .putString("quickActions", "find,climate,remind")
            .putBoolean("unlockConfirm", false)
            .putBoolean("trunkConfirm", false)
            .putBoolean("windowConfirm", false)
            .putBoolean("chargerConfirm", false)
            .putBoolean("widgetConfirm", false)
            .putBoolean("tileConfirm", false)
            .putBoolean("appLockEnabled", false)
            .putBoolean("tireUnitKpa", false)
            .putBoolean("preferDynamicRange", false)
            .putString("mapPreference", "auto")
            .putBoolean("autoCheckUpdate", false)
            .apply()
    }

    // ---- 行程加速采集（Boost）、一键备车方案、常用目的地收藏 ----

    var boostUntil: Long
        get() = sp.getLong("boostUntil", 0L)
        set(v) { sp.edit().putLong("boostUntil", v).apply() }

    /** 一键备车方案：null 表示从未初始化过（由上层提供默认方案），空串表示用户已删光。 */
    fun preparePresets(): List<PreparePreset> =
        PreparePreset.parseList(sp.getString("preparePresets", null)) ?: PreparePreset.defaults()

    fun savePreparePresets(list: List<PreparePreset>) {
        sp.edit().putString("preparePresets", PreparePreset.encodeList(list)).apply()
    }

    fun savedPois(): List<PoiSpot> = PoiSpot.parseList(sp.getString("savedPois", null))

    fun addSavedPoi(spot: PoiSpot) {
        val cur = savedPois().filterNot { kotlin.math.abs(it.lat - spot.lat) < 0.0001 && kotlin.math.abs(it.lon - spot.lon) < 0.0001 }.toMutableList()
        cur.add(0, spot.copy(name = spot.name.take(24)))
        sp.edit().putString("savedPois", PoiSpot.encodeList(cur.take(20))).apply()
    }

    fun removeSavedPoi(index: Int) {
        val cur = savedPois().toMutableList()
        if (index in cur.indices) {
            cur.removeAt(index)
            sp.edit().putString("savedPois", PoiSpot.encodeList(cur)).apply()
        }
    }


    /** 最近一次 commonConfig 的 config 各 key 摘要（脱敏后），便于确认车端定时计划存储位置。 */
    var configDebug: String
        get() = sp.getString("configDebug", "") ?: ""
        set(v) { sp.edit().putString("configDebug", v.take(900)).apply() }
    /** 车机 OTA / 固件升级官方推送通知（默认开启）。 */
    var msgNotifyOta: Boolean
        get() = sp.getBoolean("msgNotifyOta", true)
        set(v) { sp.edit().putBoolean("msgNotifyOta", v).apply() }

    /** 其它官方新消息通知（默认关闭，避免活动营销消息打扰）。 */
    var msgNotifyAll: Boolean
        get() = sp.getBoolean("msgNotifyAll", false)
        set(v) { sp.edit().putBoolean("msgNotifyAll", v).apply() }

    var msgNotifyLastTs: Long
        get() = sp.getLong("msgNotifyLastTs", 0L)
        set(v) { sp.edit().putLong("msgNotifyLastTs", v).apply() }

    /** 已探测连通的国内官方消息接口路径标识。 */
    var msgListPath: String
        get() = sp.getString("msgListPath", "") ?: ""
        set(v) { sp.edit().putString("msgListPath", v.take(200)).apply() }
}
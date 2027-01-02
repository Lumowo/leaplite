package cn.imartin.leaplite.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.UUID
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

class Store(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("leaplite", Context.MODE_PRIVATE)

    // 始终从 SharedPreferences 读最新值，备份恢复及其他组件写入后无需同步副本。
    // 显式保留存储键，避免属性改名或混淆改变老用户的数据。
    private inline fun <T> preference(
        crossinline read: () -> T,
        crossinline write: SharedPreferences.Editor.(T) -> Unit
    ) = object : ReadWriteProperty<Store, T> {
        override fun getValue(thisRef: Store, property: KProperty<*>): T = read()
        override fun setValue(thisRef: Store, property: KProperty<*>, value: T) {
            sp.edit { write(value) }
        }
    }

    private fun flag(key: String, default: Boolean) =
        preference({ sp.getBoolean(key, default) }) { putBoolean(key, it) }

    private fun number(key: String, default: Int) =
        preference({ sp.getInt(key, default) }) { putInt(key, it) }

    private fun timestamp(key: String) =
        preference({ sp.getLong(key, 0L) }) { putLong(key, it) }

    private fun text(key: String, default: String) =
        preference({ sp.getString(key, default) ?: default }) { putString(key, it) }

    init {
        // 防误触开关自本版起默认关闭。旧版已把 true 写进本地，一次性改为关，
        // 之后用户手动开启的值不再被覆盖。全新安装时本就为 false，此步无副作用。
        if (!sp.getBoolean("confirmDefaultOffApplied", false)) {
            sp.edit {
                putBoolean("confirmRisky", false)
                putBoolean("widgetConfirm", false)
                putBoolean("confirmDefaultOffApplied", true)
            }
        }
        // 确认开关按动作与入口拆开：旧的一把总开关按原值分给四个子开关，
        // 旧的小组件开关分给小组件与磁贴，随后删掉旧键，避免再被误读。
        if (!sp.getBoolean("confirmSplitApplied", false)) {
            val risky = sp.getBoolean("confirmRisky", false)
            val widget = sp.getBoolean("widgetConfirm", false)
            sp.edit {
                putBoolean("unlockConfirm", risky)
                putBoolean("trunkConfirm", risky)
                putBoolean("windowConfirm", risky)
                putBoolean("chargerConfirm", risky)
                putBoolean("tileConfirm", widget)
                putBoolean("confirmSplitApplied", true)
                remove("confirmRisky")
            }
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
        sp.edit {
            putString("deviceId", s.deviceId)
            putString("phone", s.phone)
            putString("token", Crypto.encrypt(s.token))
            putLong("tokenAt", s.tokenAt)
            putString("refreshToken", Crypto.encrypt(s.refreshToken))
            putString("accountId", s.accountId)
            putString("carToken", Crypto.encrypt(s.carToken))
            putLong("carTokenAt", s.carTokenAt)
            putString("r2", Crypto.encrypt(s.r2))
            putString("r3", Crypto.encrypt(s.r3))
            putString("vin", s.vin)
            putString("carType", s.carType)
            putString("carName", s.carName)
            putString("pin", Crypto.encrypt(s.pin))
        }
    }

    fun clearSession() {
        val vin = sp.getString("vin", null)
        sp.edit {
            remove("phone").remove("token").remove("tokenAt").remove("refreshToken").remove("accountId")
            remove("carToken").remove("carTokenAt").remove("r2").remove("r3")
            remove("vin").remove("carType").remove("carName").remove("pin")
            if (!vin.isNullOrBlank()) {
                remove(stateJsonKey(vin)).remove(stateAtKey(vin))
            }
        }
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
        sp.edit {
            putString(stateJsonKey(vin), json)
            putLong(stateAtKey(vin), at)
        }
    }

    private fun stateJsonKey(vin: String) = "stateJson_$vin"
    private fun stateAtKey(vin: String) = "stateAt_$vin"

    var remindEnabled by flag("remindEnabled", false)
    var remindLock by flag("remindLock", true)
    var remindWindow by flag("remindWindow", true)
    var remindTrunk by flag("remindTrunk", true)
    var remindTire by flag("remindTire", true)
    var remindSoc by flag("remindSoc", true)
    var remindCharge by flag("remindCharge", true)
    var pollSec by number("pollSec", 60)

    /** 驻车后等多少秒才认定「离车」并判定门/窗/尾门，可选 30/60/90。 */
    var awayDelaySec by number("awayDelaySec", 90)

    /** 电池容量（kWh）：账本把 SOC 涨幅换成度数时用，默认按 C10 的 70 算。 */
    var packKwh: Double
        get() = sp.getFloat("packKwh", 70f).toDouble()
        set(v) = sp.edit { putFloat("packKwh", v.toFloat()) }

    /** 电费单价（元/度）：账本里的估算电费用它乘度数。 */
    var priceYuan: Double
        get() = sp.getFloat("priceYuan", 0.6f).toDouble()
        set(v) = sp.edit { putFloat("priceYuan", v.toFloat()) }

    /** 0 = 跟随系统，1 = 白天，2 = 黑夜 */
    var themeMode by number("themeMode", 0)

    /** 配色下标，见 ui/Palettes.all；默认石墨 */
    var palette by number("palette", cn.imartin.leaplite.ui.Palettes.DEFAULT)

    /** 桌面图标是否跟随配色（activity-alias 切换，默认不跟随） */
    var iconFollowPalette by flag("iconFollowPalette", false)
    var chargeTarget by number("chargeTarget", 80)

    var hiddenSignals: Set<String>
        get() = sp.getStringSet("hiddenSignals", emptySet()) ?: emptySet()
        set(v) = sp.edit { putStringSet("hiddenSignals", v) }

    var lastAlertAt by timestamp("lastAlertAt")

    /** 电池预热：车端没有"预热开关"状态位，只能记住最后一次下发的指令。 */
    var ptcOn by flag("ptcOn", false)

    // ---- 账号续期记录 ----

    /**
     * 上次续期的时间与来源：auto（前台自动）/ manual（设置页手动点）/ watch（后台值守）。
     *
     * 以前续完不留痕：人只看到「登录已过期」，打开设置才发现早就顺延了，
     * 分不清到底续没续、什么时候续的。这里把结果落成一条可查的事实。
     */
    var lastRenewAt by timestamp("lastRenewAt")
    var lastRenewBy by text("lastRenewBy", "")

    /** 已经跟人说过的那次续期：只在"后台值守替你续过"时补一句，同一件事不重复播报 */
    var renewSeenAt by timestamp("renewSeenAt")

    // ---- 桌面小组件缓存 ----

    var wSoc by number("wSoc", -1)
    var wRange by number("wRange", -1)
    var wLocked by flag("wLocked", false)
    var wWindows by number("wWindows", 0)
    var wCharging by flag("wCharging", false)

    /** 充电功率（kW）：小于等于 0 就没在充，小组件不显示这一行 */
    var wKw: Float
        get() = sp.getFloat("wKw", 0f)
        set(v) = sp.edit { putFloat("wKw", v) }

    /** 小组件后备箱按键要能开也能关，得记住车端上次报的尾门状态 */
    var wTrunk by flag("wTrunk", false)
    var wUpdated by timestamp("wUpdated")

    /** 小组件按了按钮之后那行字的回执：发送中 / 已上锁 / 没成功，过一会儿自动退回更新时间 */
    var wMsg by text("wMsg", "")
    var wMsgAt by timestamp("wMsgAt")
    var wMsgBad by flag("wMsgBad", false)

    // ---- 场景与快捷按钮 ----
    var scenesJson by text("scenes", "[]")
    var quickActions by text("quickActions", QuickAction.defaultIds)

    /** 位置场景最近触发的本地记录，一行一条，新的在前 */
    var sceneLog by text("sceneLog", "")
    var socHistory by text("socHistory", "[]")

    // ---- 安全、显示偏好与更新 ----

    /** App 内解锁车门是否弹二次确认。默认关闭，一步直达。 */
    var unlockConfirm by flag("unlockConfirm", false)

    /** App 内打开后备箱是否弹二次确认（关闭后备箱始终一步直达）。 */
    var trunkConfirm by flag("trunkConfirm", false)

    /** App 内降下车窗是否弹二次确认（关窗始终一步直达）。 */
    var windowConfirm by flag("windowConfirm", false)

    /** App 内解锁充电枪是否弹二次确认。 */
    var chargerConfirm by flag("chargerConfirm", false)

    /** 桌面小组件点解锁、从关闭态开后备箱前是否弹二次确认。默认关闭，一步直达。 */
    var widgetConfirm by flag("widgetConfirm", false)

    /** 控制中心「轻驭车锁」磁贴解锁前是否弹二次确认（上锁始终一步直达）。 */
    var tileConfirm by flag("tileConfirm", false)

    /** 进入 App 应用锁（走系统锁屏密码/指纹验证）。 */
    var appLockEnabled by flag("appLockEnabled", false)

    /** 胎压显示单位：false 用 bar（默认），true 用 kPa。 */
    var tireUnitKpa by flag("tireUnitKpa", false)

    /** 续航口径：false 优先标准续航 2188，true 优先动态/高速续航 3260（无信号时自动回退）。 */
    var preferDynamicRange by flag("preferDynamicRange", false)

    /** 打开地图偏好：auto / amap / geo。 */
    var mapPreference by text("mapPreference", "auto")

    /** 手填的所在城市（充电活动按它检索）；留空则由车辆坐标自动识别。 */
    var city by text("city", "")

    /** 由车辆坐标自动识别出的城市（只读缓存，供展示与手填兜底）。 */
    var cityAuto by text("cityAuto", "")

    /** 启动 App 时静默检查 GitHub 新版本（只提示，不自动下载）。 */
    var autoCheckUpdate by flag("autoCheckUpdate", false)

    /** 最近错误摘要（本机留存，最多 20 条，换行分隔），用于反馈时复制诊断信息。 */
    var recentErrors by text("recentErrors", "")

    /** 离车提醒值守服务的最近心跳时刻（每轮轮询更新一次），用于判断后台是否还在真跑。 */
    var lastWatchBeatAt by timestamp("lastWatchBeatAt")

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
        sp.edit {
            putString("parkLat_$vin", lat.toString())
            putString("parkLon_$vin", lon.toString())
            putLong("parkAt_$vin", System.currentTimeMillis())
        }
    }

    fun clearParkSpot(vin: String?) {
        if (vin.isNullOrBlank()) return
        sp.edit { remove("parkLat_$vin").remove("parkLon_$vin").remove("parkAt_$vin") }
    }

    fun carAlias(vin: String?): String =
        if (vin.isNullOrBlank()) "" else sp.getString("alias_$vin", "") ?: ""

    fun setCarAlias(vin: String?, text: String) {
        if (vin.isNullOrBlank()) return
        sp.edit { putString("alias_$vin", text.trim().take(20)) }
    }

    /** 恢复显示、账本口径与操作偏好默认值；不动登录态、操作密码、车辆绑定和账本数据。 */
    fun resetPrefsToDefaults() {
        sp.edit {
            putInt("themeMode", 0)
            putInt("palette", cn.imartin.leaplite.ui.Palettes.DEFAULT)
            putFloat("packKwh", 70f)
            putFloat("priceYuan", 0.6f)
            putString("quickActions", QuickAction.defaultIds)
            putBoolean("unlockConfirm", false)
            putBoolean("trunkConfirm", false)
            putBoolean("windowConfirm", false)
            putBoolean("chargerConfirm", false)
            putBoolean("widgetConfirm", false)
            putBoolean("tileConfirm", false)
            putBoolean("appLockEnabled", false)
            putBoolean("tireUnitKpa", false)
            putBoolean("preferDynamicRange", false)
            putString("mapPreference", "auto")
            putString("city", "")
            putString("cityAuto", "")
            putBoolean("autoCheckUpdate", false)
        }
    }

    // ---- 行程加速采集（Boost）、一键备车方案、常用目的地收藏 ----

    var boostUntil by timestamp("boostUntil")

    /** 一键备车方案：null 表示从未初始化过（由上层提供默认方案），空串表示用户已删光。 */
    fun preparePresets(): List<PreparePreset> =
        PreparePreset.parseList(sp.getString("preparePresets", null)) ?: PreparePreset.defaults()

    fun savePreparePresets(list: List<PreparePreset>) {
        sp.edit { putString("preparePresets", PreparePreset.encodeList(list)) }
    }

    fun savedPois(): List<PoiSpot> = PoiSpot.parseList(sp.getString("savedPois", null))

    fun addSavedPoi(spot: PoiSpot) {
        val cur = savedPois().filterNot { kotlin.math.abs(it.lat - spot.lat) < 0.0001 && kotlin.math.abs(it.lon - spot.lon) < 0.0001 }.toMutableList()
        cur.add(0, spot.copy(name = spot.name.take(24)))
        sp.edit { putString("savedPois", PoiSpot.encodeList(cur.take(20))) }
    }

    fun removeSavedPoi(index: Int) {
        val cur = savedPois().toMutableList()
        if (index in cur.indices) {
            cur.removeAt(index)
            sp.edit { putString("savedPois", PoiSpot.encodeList(cur)) }
        }
    }


    /** 最近一次 commonConfig 的 config 各 key 摘要（脱敏后），便于确认车端定时计划存储位置。 */
    var configDebug: String
        get() = sp.getString("configDebug", "") ?: ""
        set(v) = sp.edit { putString("configDebug", v.take(900)) }
    /** 车机 OTA / 固件升级官方推送通知（默认开启）。 */
    var msgNotifyOta by flag("msgNotifyOta", true)

    /** 其它官方新消息通知（默认关闭，避免活动营销消息打扰）。 */
    var msgNotifyAll by flag("msgNotifyAll", false)
    var msgNotifyLastTs by timestamp("msgNotifyLastTs")

    /** 已探测连通的国内官方消息接口路径标识。 */
    var msgListPath: String
        get() = sp.getString("msgListPath", "") ?: ""
        set(v) = sp.edit { putString("msgListPath", v.take(200)) }
}

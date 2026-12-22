package cn.imartin.leaplite.data

import android.content.Context
import java.util.UUID

class Store(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("leaplite", Context.MODE_PRIVATE)

    fun load(s: Sess) {
        s.deviceId = sp.getString("deviceId", null) ?: UUID.randomUUID().toString().replace("-", "")
        s.phone = sp.getString("phone", null)
        s.token = sp.getString("token", null)
        s.tokenAt = sp.getLong("tokenAt", 0L)
        s.refreshToken = sp.getString("refreshToken", null)
        s.accountId = sp.getString("accountId", null)
        s.carToken = sp.getString("carToken", null)
        s.carTokenAt = sp.getLong("carTokenAt", 0L)
        s.r2 = sp.getString("r2", null)
        s.r3 = sp.getString("r3", null)
        s.vin = sp.getString("vin", null)
        s.carType = sp.getString("carType", null)
        s.carName = sp.getString("carName", null)
        s.pin = sp.getString("pin", null)
    }

    fun save(s: Sess) {
        sp.edit()
            .putString("deviceId", s.deviceId)
            .putString("phone", s.phone)
            .putString("token", s.token)
            .putLong("tokenAt", s.tokenAt)
            .putString("refreshToken", s.refreshToken)
            .putString("accountId", s.accountId)
            .putString("carToken", s.carToken)
            .putLong("carTokenAt", s.carTokenAt)
            .putString("r2", s.r2)
            .putString("r3", s.r3)
            .putString("vin", s.vin)
            .putString("carType", s.carType)
            .putString("carName", s.carName)
            .putString("pin", s.pin)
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

    var prepJson: String
        get() = sp.getString("prep", "[]") ?: "[]"
        set(v) = sp.edit().putString("prep", v).apply()

    /** 位置场景最近触发的本地记录，一行一条，新的在前 */
    var sceneLog: String
        get() = sp.getString("sceneLog", "") ?: ""
        set(v) = sp.edit().putString("sceneLog", v).apply()

    var socHistory: String
        get() = sp.getString("socHistory", "[]") ?: "[]"
        set(v) = sp.edit().putString("socHistory", v).apply()
}

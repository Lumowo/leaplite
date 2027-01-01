package cn.imartin.leaplite.data

import org.json.JSONObject

data class CarState(
    val collectTime: Long = 0L,
    val sts: Double? = null,
    val soc: Double? = null,
    val range: Double? = null,
    val odometer: Double? = null,
    val speed: Double? = null,
    val gear: Int? = null,
    val locked: Boolean? = null,
    val doorsOpen: Boolean = false,
    val windowsOpen: Int = 0,
    val trunkOpen: Boolean = false,
    val sunshade: Int? = null,
    val tires: List<Double?> = emptyList(),
    val tireAlarm: Boolean = false,
    val chargeConn: Int? = null,
    val charging: Boolean = false,
    val chargeMin: Int? = null,
    val chargeKw: Double? = null,
    val batteryTemp: Double? = null,
    val acOn: Boolean = false,
    val acMode: Int? = null,
    val acTemp: Double? = null,
    val inTemp: Double? = null,
    val fan: Int? = null,
    val recirc: Boolean? = null,
    val seatHeatDriver: Int = 0,
    val seatVentDriver: Int = 0,
    val seatHeatPass: Int = 0,
    val seatVentPass: Int = 0,
    val steeringHeat: Boolean = false,
    val mirrorHeat: Boolean = false,
    val sentry: Boolean = false,
    val healthyCharge: Boolean = false,
    /** 1945 前挡除霜 */
    val defrost: Boolean = false,
    /** 1946 后风挡加热 */
    val rearHeat: Boolean = false,
    /** 1186 电池加热中 */
    val batteryHeat: Boolean = false,
    /** 1348 PTC 功率（车端给的是 W 还是 kW 不确定，统一折成 kW） */
    val ptcKw: Double? = null,
    /** 1197 直流快充枪已连接 */
    val dcFast: Boolean = false,
    /** 1480 电子手刹（true=已拉起） */
    val epb: Boolean? = null,
    /** 2669 / 2681 极速降温 / 极速升温（车端有时不回） */
    val fastCool: Boolean = false,
    val fastHeat: Boolean = false,
    /** 2184 副驾设定温度（双温区） */
    val acTempPass: Double? = null,
    /** 3235 油量百分比，只有增程版才回报，纯电恒空 */
    val fuelPct: Double? = null,
    /** 3259 / 3256 燃油续航（WLTC 优先） */
    val fuelRange: Double? = null,
    /** 3261 综合续航（油 + 电，增程版才有） */
    val totalRange: Double? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val raw: Map<String, Double> = emptyMap()
) {
    val parked: Boolean get() = (speed ?: 0.0) < 1.5 && (gear == null || gear == 0 || gear == 2)
    val gearText: String
        get() = when (gear) {
            0, 2 -> "P"
            1, 3 -> "D"
            else -> "—"
        }

    // 车窗信号只代表是否开启；没有四扇窗的完整回报时不能断言全部已关。
    val windowCount: Int?
        get() = windowsOpen.takeIf { WINDOW_KEYS.all(raw::containsKey) }

    val windowsClosed: Boolean?
        get() = if (windowsOpen > 0) false else windowCount?.let { it == 0 }

    val doorsClosed: Boolean?
        get() = when {
            doorsOpen -> false
            DOOR_KEYS.all(raw::containsKey) -> true
            else -> null
        }

    val trunkClosed: Boolean?
        get() = if ("1281" in raw || trunkOpen) !trunkOpen else null

    /** 离车提醒按原阈值判断。缺少任一轮读数时，不能给出全部正常的结论。 */
    val tiresOkForReminder: Boolean?
        get() = when {
            tireAlarm || tires.any { it != null && it in 0.1..1.99 } -> false
            tires.count { it != null } == 4 -> true
            else -> null
        }

    companion object {
        private val DOOR_KEYS = listOf("1277", "1278", "1279", "1280")
        private val WINDOW_KEYS = listOf("1693", "1694", "1695", "1696")
        fun parse(o: JSONObject, preferDynamic: Boolean = false): CarState {
            val data = o.optJSONObject("data") ?: return CarState()
            val sm = data.optJSONObject("signalMap") ?: JSONObject()
            val raw = LinkedHashMap<String, Double>()
            val keys = sm.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val dv = sm.optDouble(k, Double.NaN)
                if (!dv.isNaN()) raw[k] = dv
            }
            fun v(k: String): Double? = raw[k]?.takeIf { !it.isNaN() }
            fun i(k: String): Int? = v(k)?.toInt()
            fun b(k: String): Boolean = (v(k) ?: 0.0) != 0.0

            val conn = i("1149")
            // 1178 电流在充电时是负的（车端按放电正、充电负上报），乘之前取绝对值，否则功率算成负数被当成"没有"
            val chargeVolt = v("1177")
            val chargeAmp = v("1178")
            val chargeKwNow =
                if (chargeVolt == null || chargeAmp == null) null
                else chargeVolt * kotlin.math.abs(chargeAmp) / 1000.0
            val moving = (v("1319") ?: 0.0) > 0.0
            val windowsOpen = WINDOW_KEYS.count { b(it) }
            // 固定左前、右前、左后、右后四个位置，缺少读数时保留空位。
            val tires = listOf("2646", "2653", "2660", "2667").map { key ->
                v(key)?.takeIf { it > 0.0 }?.div(100.0)
            }
            val alarms = listOf("2641", "2648", "2655", "2662").any { (v(it) ?: 0.0) != 0.0 }
            val doors = DOOR_KEYS.any { b(it) }

            return CarState(
                collectTime = data.optLong("collectTime"),
                sts = v("sts"),
                soc = v("100003") ?: v("1204"),
                range = if (preferDynamic) v("3260") ?: v("2188") else v("2188") ?: v("3260"),
                odometer = v("1318"),
                speed = v("1319"),
                gear = i("1010"),
                locked = v("1298")?.let { it != 0.0 },
                doorsOpen = doors,
                windowsOpen = windowsOpen,
                trunkOpen = b("1281"),
                sunshade = i("1724"),
                tires = tires,
                tireAlarm = alarms,
                chargeConn = conn,
                // 官方口径：只有 1149=1 算充电中；行驶中车端会瞬时误报 1，加一道行驶护栏
                charging = conn == 1 && !moving,
                chargeMin = i("1200"),
                chargeKw = chargeKwNow?.takeIf { it > 0.0 },
                batteryTemp = v("1182"),
                acOn = b("1938"),
                acMode = i("3713"),
                acTemp = v("2183"),
                inTemp = v("1349"),
                fan = i("1941"),
                recirc = v("1943")?.let { it != 0.0 },
                seatHeatDriver = i("2100") ?: 0,
                seatVentDriver = i("2101") ?: 0,
                seatHeatPass = i("2118") ?: 0,
                seatVentPass = i("2119") ?: 0,
                steeringHeat = (v("1816") ?: 0.0) > 0 || (v("1624") ?: 0.0) > 0,
                mirrorHeat = b("49") || b("50"),
                sentry = b("3636"),
                healthyCharge = b("48"),
                defrost = b("1945"),
                rearHeat = b("1946"),
                batteryHeat = b("1186"),
                ptcKw = (v("1348") ?: 0.0).takeIf { it > 0 }?.let { if (it > 50) it / 1000.0 else it },
                dcFast = b("1197"),
                epb = v("1480")?.let { it != 0.0 },
                fastCool = b("2669"),
                fastHeat = b("2681"),
                acTempPass = v("2184"),
                fuelPct = v("3235"),
                fuelRange = v("3259") ?: v("3256"),
                totalRange = v("3261"),
                lat = v("3") ?: v("3725"),
                lon = v("2") ?: v("3724"),
                raw = raw
            )
        }
    }
}

data class VehicleInfo(
    val vin: String,
    val name: String,
    val plate: String,
    val carType: String,
    val rights: Set<String> = emptySet(),
    /** 云端车辆硬件/年款能力标记；不同接口可能给字符串或对象，统一拍平成 code。 */
    val abilities: Set<String> = emptySet(),
    /** 共享模块权限（基础车控、定位、能耗等大类）。 */
    val moduleRights: Set<String> = emptySet()
)

data class ChargePlan(
    val percent: Int = 80,
    val enable: Boolean = false,
    val begin: String = "00:00",
    val end: String = "08:00",
    val cycles: String = "1,1,1,1,1,1,1",
    val circulation: Int = 1,
    val recharge: Int = 1
)

data class TrendInfo(
    val totalMileage: Int = 0,
    val deliveryDays: Int = 0,
    val hundredKmEc: Double? = null,
    val rank: String? = null,
    val driverEc: Double? = null,
    val acEc: Double? = null,
    val otherEc: Double? = null,
    val weekly: List<Pair<String, Double>> = emptyList()
)

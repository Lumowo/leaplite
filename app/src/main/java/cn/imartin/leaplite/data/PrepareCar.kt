package cn.imartin.leaplite.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/**
 * 一键备车与云端/车端定时备车参数。
 * cmd 360/361 的 datacontent 结构与官方 App 抓包一致：只放本次要开启的维度，
 * 座椅编码：0 关、1..3 加热档、11..13 通风档；星期 0=周日 .. 6=周六。
 */
data class PreparePreset(
    val id: String = "",
    val name: String,
    val mode: String = "nohotcold",
    val temp: Int = 24,
    val fan: Int = 3,
    val recirc: Boolean = true,
    val defrost: Boolean = false,
    val seatDriver: Int = 0,
    val seatPass: Int = 0,
    val steerHeat: Boolean = false,
    val mirrorHeat: Boolean = false
) {
    val modeLabel: String get() = when (mode) { "cold" -> "制冷"; "hot" -> "制热"; else -> "通风" }

    fun summary(): String {
        val parts = ArrayList<String>()
        parts.add(if (mode == "nohotcold" && defrost) "除雾" else "$temp℃ $modeLabel")
        parts.add("风量 $fan")
        if (recirc) parts.add("内循环")
        if (defrost) parts.add("前挡除雾")
        seatText(seatDriver)?.let { parts.add("主驾$it") }
        seatText(seatPass)?.let { parts.add("副驾$it") }
        if (steerHeat) parts.add("方向盘热")
        if (mirrorHeat) parts.add("后视镜热")
        return parts.joinToString(" · ")
    }

    fun toAirCondition(): JSONObject = JSONObject().apply {
        put("mode", mode)
        put("temperature", temp.coerceIn(18, 32).toString())
        put("circle", if (recirc) "in" else "out")
        put("windlevel", fan.coerceIn(1, 7).toString())
        put("wshld", if (defrost) "2" else "1")
        put("operate", "manual")
        put("position", "all")
        put("enable", true)
    }

    fun toDatacontent(): JSONObject {
        val o = JSONObject()
        o.put("air_condition", toAirCondition())
        val sd = seatDriver.coerceIn(0, 13)
        val sp = seatPass.coerceIn(0, 13)
        if (sd != 0 || sp != 0) {
            o.put("seat_setting", JSONObject().apply {
                put("driver", sd.toString())
                put("copilot", sp.toString())
                put("left_rear", "0")
                put("right_rear", "0")
                put("enable", true)
            })
        }
        if (steerHeat) o.put("steeringWheelHeatCtrl", JSONObject().apply { put("enable", true); put("level", "2") })
        if (mirrorHeat) o.put("rearMirrorHeating", JSONObject().apply { put("enable", true); put("value", "2") })
        return o
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("mode", mode); put("temp", temp)
        put("fan", fan); put("recirc", recirc); put("defrost", defrost)
        put("seatDriver", seatDriver); put("seatPass", seatPass)
        put("steerHeat", steerHeat); put("mirrorHeat", mirrorHeat)
    }

    companion object {
        fun seatText(code: Int): String? = when {
            code in 1..3 -> "加热${code}档"
            code in 11..13 -> "通风${code - 10}档"
            else -> null
        }

        fun seatOptions(): List<Pair<Int, String>> = listOf(
            0 to "关", 1 to "加热1档", 2 to "加热2档", 3 to "加热3档",
            11 to "通风1档", 12 to "通风2档", 13 to "通风3档"
        )

        fun defaults(): List<PreparePreset> = listOf(
            PreparePreset(
                id = "builtin_cool", name = "夏日速冷", mode = "cold", temp = 24, fan = 4,
                recirc = true, seatDriver = 12
            ),
            PreparePreset(
                id = "builtin_warm", name = "冬日暖车", mode = "hot", temp = 26, fan = 3,
                recirc = true, seatDriver = 2, steerHeat = true
            )
        )

        fun fromJson(o: JSONObject): PreparePreset = PreparePreset(
            id = o.optString("id"),
            name = o.optString("name", "备车方案"),
            mode = o.optString("mode", "nohotcold"),
            temp = o.optInt("temp", 24).coerceIn(18, 32),
            fan = o.optInt("fan", 3).coerceIn(1, 7),
            recirc = o.optBoolean("recirc", true),
            defrost = o.optBoolean("defrost", false),
            seatDriver = o.optInt("seatDriver", 0),
            seatPass = o.optInt("seatPass", 0),
            steerHeat = o.optBoolean("steerHeat", false),
            mirrorHeat = o.optBoolean("mirrorHeat", false)
        )

        fun parseList(raw: String?): List<PreparePreset>? {
            if (raw == null) return null
            val out = ArrayList<PreparePreset>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) out.add(fromJson(arr.getJSONObject(i)))
            }
            return out
        }

        fun encodeList(list: List<PreparePreset>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

    }
}

/** 导航目的地（GCJ-02 坐标，与高德/车机高德一致）。 */
data class PoiSpot(val name: String, val address: String, val lat: Double, val lon: Double) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name); put("address", address); put("lat", lat); put("lon", lon)
    }
    companion object {
        fun fromJson(o: JSONObject) = PoiSpot(
            o.optString("name"), o.optString("address"), o.optDouble("lat"), o.optDouble("lon")
        )
        fun parseList(raw: String?): List<PoiSpot> {
            val out = ArrayList<PoiSpot>()
            if (raw.isNullOrBlank()) return out
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) out.add(fromJson(arr.getJSONObject(i)))
            }
            return out
        }
        fun encodeList(list: List<PoiSpot>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

/**
 * 解析高德分享文案/链接或坐标文本。
 * 支持整段分享文字里的 https 链接、【POI 名称】、position=lon,lat 参数、或直接的 "经度,纬度"。
 */
object PoiParser {
    private val urlRe = Regex("""https?://[^\s，。；;（）()<>"]+""")
    private val titleRe = Regex("""【([^】]+)】""")
    private const val LON_MIN = 73.0
    private const val LON_MAX = 136.0
    private const val LAT_MIN = 3.0
    private const val LAT_MAX = 54.0

    private fun validLon(v: Double) = v in LON_MIN..LON_MAX
    private fun validLat(v: Double) = v in LAT_MIN..LAT_MAX

    /** 中国经度(73..136)与纬度(3..54)数值区间互不重叠，自动判别经纬度前后顺序，返回 Pair(lon, lat)。 */
    private fun matchLonLat(nums: List<Double>): Pair<Double, Double>? {
        if (nums.size < 2) return null
        val a = nums[0]
        val b = nums[1]
        if (validLon(a) && validLat(b)) return Pair(a, b)
        if (validLat(a) && validLon(b)) return Pair(b, a)
        val lon = nums.firstOrNull { validLon(it) } ?: return null
        val lat = nums.firstOrNull { validLat(it) } ?: return null
        return Pair(lon, lat)
    }

    private fun decodeOnce(s: String): String =
        runCatching { URLDecoder.decode(s.replace("+", "%20"), "UTF-8") }.getOrDefault(s)

    private fun decodeDeep(s: String, rounds: Int = 3): String {
        var cur = s
        repeat(rounds) {
            val next = decodeOnce(cur)
            if (next == cur) return cur
            cur = next
        }
        return cur
    }

    /**
     * 解析坐标参数值，兼容：
     * - position=lon,lat
     * - 高德分享 p=POIID,纬度,经度,名称,地址 或 p=纬度,经度,名称
     * - q=纬度,经度,名称,...（跳转地址中偶发）
     */
    private fun fromCoordParam(rawVal: String): PoiSpot? {
        val decoded = decodeDeep(rawVal)
        val clean = decoded.substringBefore("&").trim()
        val segs = clean.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() }
        val nums = segs.mapNotNull { it.toDoubleOrNull() }
        val pair = matchLonLat(nums) ?: return null
        val numIndices = segs.mapIndexedNotNull { idx, s -> if (s.toDoubleOrNull() != null) idx else null }
        val maxNumIdx = numIndices.maxOrNull() ?: 0
        val firstNumIdx = numIndices.firstOrNull() ?: 0
        val tailTexts = segs.drop(maxNumIdx + 1).filter { it.toDoubleOrNull() == null }
        val name = tailTexts.getOrElse(0) {
            segs.take(firstNumIdx).lastOrNull { it.toDoubleOrNull() == null && it.contains(Regex("[\\u4e00-\\u9fa5]")) }.orEmpty()
        }
        val addr = tailTexts.getOrElse(1) { name }
        return PoiSpot(name.take(40), addr.take(80), pair.second, pair.first)
    }

    fun parseText(text: String): PoiSpot? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val pair = Regex("""^\s*([0-9]{2,3}(?:\.[0-9]+)?)\s*[,，\s]\s*([0-9]{1,2}(?:\.[0-9]+)?)\s*$""").find(t)
        if (pair != null) {
            val a = pair.groupValues[1].toDoubleOrNull()
            val b = pair.groupValues[2].toDoubleOrNull()
            val ll = matchLonLat(listOfNotNull(a, b))
            if (ll != null) return PoiSpot("", "", ll.second, ll.first)
        }
        val url = urlRe.find(t)?.value?.trimEnd(',', '，', '.', '。')
        val titleName = titleRe.find(t)?.groupValues?.get(1).orEmpty()
        val prefixName = url?.let { t.substringBefore(it).trim().take(20) }.orEmpty()
            .takeIf { it.contains(Regex("[\\u4e00-\\u9fa5]")) && !it.contains("http") }.orEmpty()
        val fromUrl = url?.let { parseUrl(it) }
        if (fromUrl != null) {
            val name = fromUrl.name.ifBlank { titleName.ifBlank { prefixName } }
            return fromUrl.copy(name = name)
        }
        parseUrl(t)?.let { return if (titleName.isNotBlank() && it.name.isBlank()) it.copy(name = titleName) else it }
        // 支持带名称/说明的整段文字（如 "南京南站\n118.798035,31.968763" 或 "经度:118.79 纬度:31.96"）
        val pairRe = Regex("""(?<![\d.])([0-9]{2,3}\.[0-9]{3,})\s*[,，\s]\s*([0-9]{1,2}\.[0-9]{3,})(?![\d.])""")
        for (m in pairRe.findAll(t)) {
            val ll = matchLonLat(listOfNotNull(m.groupValues[1].toDoubleOrNull(), m.groupValues[2].toDoubleOrNull()))
            if (ll != null) {
                val textName = titleName.ifBlank {
                    val cleaned = t.replace(urlRe, " ").replace(pairRe, " ")
                    cleaned.lineSequence().map { ln -> ln.trim().trim('：', ':', '，', ',', ' ') }
                        .firstOrNull { ln -> ln.length in 1..24 && ln.contains(Regex("[\\u4e00-\\u9fa5]")) && ln !in listOf("经度", "纬度", "经纬度", "坐标", "高德坐标") }.orEmpty()
                }
                return PoiSpot(textName.take(40), "", ll.second, ll.first)
            }
        }
        return null
    }

    fun parseUrl(rawUrl: String): PoiSpot? {
        return runCatching {
            val u = URL(rawUrl)
            val query = u.query.orEmpty()
            val params = HashMap<String, String>()
            query.split("&").forEach { kv ->
                val idx = kv.indexOf('=')
                if (idx > 0) {
                    params[kv.substring(0, idx)] = decodeOnce(kv.substring(idx + 1))
                }
            }
            var spot: PoiSpot? = null
            for (key in listOf("position", "p", "q", "dest")) {
                val v = params[key]
                if (!v.isNullOrBlank()) {
                    spot = fromCoordParam(v)
                    if (spot != null) break
                }
            }
            if (spot == null) {
                val lo = params["lon"]?.toDoubleOrNull() ?: params["longitude"]?.toDoubleOrNull()
                val la = params["lat"]?.toDoubleOrNull() ?: params["latitude"]?.toDoubleOrNull()
                val ll = matchLonLat(listOfNotNull(lo, la))
                if (ll != null) spot = PoiSpot("", "", ll.second, ll.first)
            }
            // 穿透多层编码，解析嵌套在 mo= / android= 等参数里的 p= / position= 坐标
            if (spot == null) {
                val deep = decodeDeep(rawUrl)
                val re = Regex("""[?&](?:position|p|q|dest)=([^&\s"']+)""")
                for (m in re.findAll(deep)) {
                    val s = fromCoordParam(m.groupValues[1])
                    if (s != null) { spot = s; break }
                }
            }
            val base = spot ?: run {
                val m = Regex("""(7[3-9]\.\d{3,}|1[01]\d\.\d{3,}|12\d\.\d{3,}|13[0-5]\.\d{3,})[,，]([3-5]\d\.\d{3,})""").find(decodeDeep(rawUrl))
                if (m != null) {
                    val ll = matchLonLat(listOfNotNull(m.groupValues[1].toDoubleOrNull(), m.groupValues[2].toDoubleOrNull()))
                    if (ll != null) PoiSpot("", "", ll.second, ll.first) else null
                } else null
            } ?: return@runCatching null

            val explicitName = (params["name"] ?: params["poiname"]).orEmpty().trim()
            val explicitAddr = (params["address"] ?: params["addr"]).orEmpty().trim()
            val finalName = explicitName.ifBlank { base.name }.take(40)
            val finalAddr = (explicitAddr.ifBlank { base.address }).ifBlank { finalName }.take(80)
            if (!validLon(base.lon) || !validLat(base.lat)) return@runCatching null
            PoiSpot(finalName, finalAddr, base.lat, base.lon)
        }.getOrNull()
    }

    private fun extractFromBody(body: String): PoiSpot? {
        val m1 = Regex("""position=([0-9.]+),([0-9.]+)""").find(body)
        if (m1 != null) {
            val ll = matchLonLat(listOfNotNull(m1.groupValues[1].toDoubleOrNull(), m1.groupValues[2].toDoubleOrNull()))
            if (ll != null) return PoiSpot("", "", ll.second, ll.first)
        }
        val m2 = Regex("""[?&]p=([^&\s"']+)""").find(body)
        if (m2 != null) fromCoordParam(m2.groupValues[1])?.let { return it }
        val m3 = Regex("""(7[3-9]\.\d{3,}|1[01]\d\.\d{3,}|12\d\.\d{3,}|13[0-5]\.\d{3,})[,，]([3-5]\d\.\d{3,})""").find(body)
        if (m3 != null) {
            val ll = matchLonLat(listOfNotNull(m3.groupValues[1].toDoubleOrNull(), m3.groupValues[2].toDoubleOrNull()))
            if (ll != null) return PoiSpot("", "", ll.second, ll.first)
        }
        return null
    }

    /** 统一识别入口：先本地直接解析，失败后跟随短链跳转（每跳先解析跳转地址，命中即返回，绝不抛异常）。 */
    fun resolve(input: String): PoiSpot? {
        runCatching { parseText(input) }.getOrNull()?.let { return it }
        val url = urlRe.find(input.trim())?.value?.trimEnd(',', '，', '.', '。') ?: return null
        var cur = url
        val deadline = System.currentTimeMillis() + 14000L
        for (hop in 0 until 8) {
            runCatching { parseUrl(cur) }.getOrNull()?.let { return it }
            val remain = deadline - System.currentTimeMillis()
            if (remain < 800L) break
            var conn: HttpURLConnection? = null
            try {
                conn = URL(cur).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = minOf(5000L, remain).toInt()
                conn.readTimeout = minOf(5000L, remain).toInt()
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36")
                val code = conn.responseCode
                val loc = conn.getHeaderField("Location")
                if (code in 300..399 && !loc.isNullOrBlank()) {
                    val next = runCatching { URL(URL(cur), loc).toString() }.getOrNull() ?: loc.trim()
                    cur = next.take(32768)
                    runCatching { parseUrl(cur) }.getOrNull()?.let { return it }
                    continue
                }
                if (code in 200..299) {
                    val body = runCatching { conn.inputStream.bufferedReader().use { it.readText().take(60000) } }.getOrDefault("")
                    return extractFromBody(body) ?: runCatching { parseUrl(cur) }.getOrNull()
                }
                return runCatching { parseUrl(cur) }.getOrNull()
            } catch (_: Exception) {
                return runCatching { parseUrl(cur) }.getOrNull()
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        return runCatching { parseUrl(cur) }.getOrNull()
    }
}
/** 云端/车端定时计划条目（171 平铺 / 361 含 datacontent）。保留 raw 以便局部修改不丢未知字段。 */
data class CloudSchedule(
    val cmdId: Int,
    val setId: String,
    val hh: Int,
    val mm: Int,
    val days: List<Int>,
    val enabled: Boolean,
    val summary: String,
    val raw: JSONObject
) {
    val daysLabel: String get() {
        val sorted = days.toSortedSet()
        if (sorted.size == 7) return "每天"
        if (sorted.toSet() == setOf(1, 2, 3, 4, 5)) return "工作日"
        if (sorted.toSet() == setOf(6, 0)) return "周末"
        if (sorted.isEmpty()) return "仅单次/未指定"
        val names = listOf("日", "一", "二", "三", "四", "五", "六")
        return sorted.filter { it in 0..6 }.sortedBy { if (it == 0) 7 else it }.joinToString(" ") { "周${names[it]}" }
    }

    val timeLabel: String get() = String.format(Locale.CHINA, "%02d:%02d", hh, mm)

    fun nextRunLabel(): String {
        val next = nextStartTime(hh, mm, days)
        return next?.let { String.format(Locale.CHINA, "%tm-%td %02d:%02d", it, it, hh, mm) } ?: "—"
    }

    companion object {
        val WEEK_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")
        /** 将本地周一..周日 (1..7) 与云端 0=周日..6=周六 互转 */
        fun toCloudDay(localDow: Int): Int = if (localDow == 7) 0 else localDow

        fun nextStartTime(hh: Int, mm: Int, days: List<Int>): Calendar? {
            val want = days.toSet()
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hh); set(Calendar.MINUTE, mm); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (want.isEmpty()) return if (cal.timeInMillis > System.currentTimeMillis()) cal else null
            for (i in 0..7) {
                val cand = cal.clone() as Calendar
                cand.add(Calendar.DAY_OF_YEAR, i)
                val dow = when (cand.get(Calendar.DAY_OF_WEEK)) {
                    Calendar.SUNDAY -> 0; Calendar.MONDAY -> 1; Calendar.TUESDAY -> 2; Calendar.WEDNESDAY -> 3
                    Calendar.THURSDAY -> 4; Calendar.FRIDAY -> 5; else -> 6
                }
                if (dow in want && cand.timeInMillis > System.currentTimeMillis()) return cand
            }
            return null
        }

        fun formatStartTime(hh: Int, mm: Int, days: List<Int>): String {
            val cal = nextStartTime(hh, mm, days) ?: return SimpleDateFormat("yyyy-MM-dd HH:mm:00", Locale.CHINA).format(System.currentTimeMillis() + 3600_000L)
            return SimpleDateFormat("yyyy-MM-dd HH:mm:00", Locale.CHINA).format(cal.time)
        }

        fun parseControls(arr: JSONArray, cmdId: Int): List<CloudSchedule> {
            val out = ArrayList<CloudSchedule>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val st = o.optString("start_time", "")
                if (st.length < 16) continue
                val hh = st.substring(11, 13).toIntOrNull() ?: continue
                val mm = st.substring(14, 16).toIntOrNull() ?: continue
                val daysArr = o.optJSONArray("days")
                val days = ArrayList<Int>()
                if (daysArr != null) for (k in 0 until daysArr.length()) days.add(daysArr.optInt(k, -1))
                val enabled = if (cmdId == 361) o.optBoolean("enable", true) else o.optString("on", "1") != "0"
                val sum = if (cmdId == 161) {
                    "电池预热"
                } else if (cmdId == 361) {
                    val ac = o.optJSONObject("datacontent")?.optJSONObject("air_condition")
                    val seat = o.optJSONObject("datacontent")?.optJSONObject("seat_setting")?.optString("driver", "0")
                    buildString {
                        if (ac != null) append("${ac.optString("temperature", "24")}℃") else append("备车")
                        if (seat != null && seat != "0") append(" · 主驾${seatText(seat) ?: seat}")
                    }
                } else {
                    val temp = o.optString("temperature", "24")
                    val m = o.optString("mode", "nohotcold")
                    "${temp}℃ " + (when (m) { "cold" -> "制冷"; "hot" -> "制热"; else -> "通风" })
                }
                out.add(CloudSchedule(cmdId, o.optString("set_id"), hh, mm, days.filter { it in 0..6 }, enabled, sum, JSONObject(o.toString())))
            }
            return out.sortedWith(compareBy({ it.hh }, { it.mm }))
        }

        private fun seatText(code: String): String? {
            val v = code.toIntOrNull() ?: return null
            return PreparePreset.seatText(v)
        }

        private fun newSetId(): String =
            "ios_" + UUID.randomUUID().toString().replace("-", "") + (System.currentTimeMillis() / 1000L)

        /** 新建 171 空调计划条目（平铺格式）。 */
        fun build171(preset: PreparePreset, hh: Int, mm: Int, days0: List<Int>, enabled: Boolean = true, setId: String? = null): JSONObject {
            val now = System.currentTimeMillis()
            return JSONObject().apply {
                put("mode", preset.mode)
                put("operate", "manual")
                put("temperature", preset.temp.coerceIn(18, 32).toString())
                put("circle", if (preset.recirc) "in" else "out")
                put("windlevel", preset.fan.coerceIn(1, 7).toString())
                put("wshld", if (preset.defrost) "2" else "1")
                put("days", JSONArray(days0.sorted()))
                put("on", if (enabled) "1" else "0")
                put("position", "all")
                put("start_time", formatStartTime(hh, mm, days0))
                put("set_id", setId?.ifBlank { null } ?: newSetId())
                put("update_time", now.toString())
            }
        }

        /** 新建 361 备车计划条目（datacontent 嵌套格式）。 */
        fun build361(preset: PreparePreset, hh: Int, mm: Int, days0: List<Int>, enabled: Boolean = true, setId: String? = null): JSONObject {
            return JSONObject().apply {
                put("datacontent", preset.toDatacontent())
                put("days", JSONArray(days0.sorted()))
                put("enable", enabled)
                put("set_id", setId?.ifBlank { null } ?: newSetId())
                put("start_time", formatStartTime(hh, mm, days0))
            }
        }

        /** 新建 161 预约电池预热条目（官方 PTC 预热精简平铺结构，无温度/风量参数）。 */
        fun build161(hh: Int, mm: Int, days0: List<Int>, enabled: Boolean = true, setId: String? = null): JSONObject {
            val now = System.currentTimeMillis()
            return JSONObject().apply {
                put("days", JSONArray(days0.sorted()))
                put("on", if (enabled) "1" else "0")
                put("start_time", formatStartTime(hh, mm, days0))
                put("set_id", setId?.ifBlank { null } ?: newSetId())
                put("update_time", now.toString())
            }
        }
    }
}
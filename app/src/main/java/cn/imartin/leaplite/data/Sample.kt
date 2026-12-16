package cn.imartin.leaplite.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/**
 * 本地车况采样。云端按段行程接口已因法规下线，历史只能自己攒。
 * 只在刷新车况时记录，10 分钟内重复刷新不会重复落点。
 */
data class Sample(
    val t: Long = 0,
    val soc: Int = 0,
    val range: Int = 0,
    val charging: Boolean = false,
    val odo: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("t", t)
        put("soc", soc)
        put("r", range)
        put("c", charging)
        put("o", odo)
    }

    companion object {
        /** 约 720 个点 × 15 分钟 ≈ 7.5 天，够画一周。 */
        const val CAP = 720
        const val MIN_GAP = 15 * 60_000L

        fun parse(raw: String): List<Sample> {
            val out = ArrayList<Sample>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    out.add(
                        Sample(
                            t = o.optLong("t", 0L),
                            soc = o.optInt("soc", 0),
                            range = o.optInt("r", 0),
                            charging = o.optBoolean("c", false),
                            odo = o.optInt("o", 0)
                        )
                    )
                }
            }
            return out
        }

        fun append(existing: List<Sample>, s: Sample): List<Sample> {
            if (s.t <= 0) return existing
            val last = existing.lastOrNull()
            if (last != null && s.t - last.t < MIN_GAP) {
                // 更新末点而不是新增，保持曲线末端新鲜
                val merged = existing.toMutableList()
                merged[merged.size - 1] = last.copy(
                    soc = s.soc,
                    range = s.range,
                    charging = s.charging,
                    odo = if (s.odo > 0) s.odo else last.odo
                )
                return merged
            }
            val next = existing + s
            return if (next.size > CAP) next.takeLast(CAP) else next
        }

        fun encodeList(list: List<Sample>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun within(list: List<Sample>, days: Int, now: Long): List<Sample> {
            val from = now - days * 24L * 60 * 60_000L
            return list.filter { it.t >= from }
        }

        /** 区间内的充电次数（未充 → 充电 的跳变次数）。 */
        fun chargeCount(list: List<Sample>): Int {
            var n = 0
            var prev = list.firstOrNull()?.charging ?: false
            list.forEach { s ->
                if (s.charging && !prev) n++
                prev = s.charging
            }
            return n
        }

        fun dayLabel(t: Long): String =
            Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
                .let { "${it.monthValue}/${it.dayOfMonth}" }

        /**
         * 每天取最后一条电量，最近 days 天；没采样的一天沿用前一天的值。
         * 返回的 label 与数据点严格一一对应，横轴就不会和曲线错位。
         */
        fun dailySoc(list: List<Sample>, days: Int, now: Long): List<Pair<String, Float>> {
            val zone = ZoneId.systemDefault()
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val lastOfDay = HashMap<Long, Int>()
            list.forEach { s ->
                val d = Instant.ofEpochMilli(s.t).atZone(zone).toLocalDate().toEpochDay()
                lastOfDay[d] = s.soc
            }
            val names = listOf("一", "二", "三", "四", "五", "六", "日")
            val out = ArrayList<Pair<String, Float>>()
            var carry: Int? = null
            for (back in days - 1 downTo 0) {
                val date = today.minusDays(back.toLong())
                val v = lastOfDay[date.toEpochDay()] ?: carry
                if (v != null) {
                    carry = v
                    val label = if (back == 0) "今" else names[date.dayOfWeek.value - 1]
                    out.add(label to v.toFloat())
                }
            }
            return out
        }

        /**
         * 按天汇总最近 days 天的里程（当天末点里程 - 首点里程）。
         * 没有采样或一天只有 1 个点的日子补 0，最后一天标「今」。
         */
        fun dailyKm(list: List<Sample>, days: Int, now: Long): List<Pair<String, Float>> {
            val zone = ZoneId.systemDefault()
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val buckets = LinkedHashMap<Long, MutableList<Sample>>()
            list.forEach { s ->
                val d = Instant.ofEpochMilli(s.t).atZone(zone).toLocalDate().toEpochDay()
                buckets.getOrPut(d) { ArrayList() }.add(s)
            }
            val names = listOf("一", "二", "三", "四", "五", "六", "日")
            return (days - 1 downTo 0).map { back ->
                val date = today.minusDays(back.toLong())
                val rows = buckets[date.toEpochDay()]
                val withOdo = rows?.filter { it.odo > 0 } ?: emptyList()
                val km = if (withOdo.size < 2) 0f
                else (withOdo.maxOf { it.odo } - withOdo.minOf { it.odo }).toFloat()
                val label = if (back == 0) "今" else names[date.dayOfWeek.value - 1]
                label to km
            }
        }
    }
}


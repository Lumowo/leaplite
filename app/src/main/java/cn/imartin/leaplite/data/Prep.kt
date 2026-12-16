package cn.imartin.leaplite.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/**
 * 定时备车：纯本地定时，不依赖云端计划接口。
 * days 用 1..7 表示周一..周日，逗号分隔。
 */
data class Prep(
    val id: String = "",
    val hh: Int = 7,
    val mm: Int = 30,
    val days: String = "1,2,3,4,5",
    val temp: Int = 24,
    val heat: Int = 0,
    val enabled: Boolean = true,
    val lastRunDay: Long = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("hh", hh)
        put("mm", mm)
        put("days", days)
        put("temp", temp)
        put("heat", heat)
        put("enabled", enabled)
        put("lastRunDay", lastRunDay)
    }

    companion object {
        val DAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")

        fun time(p: Prep): String = String.format("%02d:%02d", p.hh, p.mm)

        fun daysText(days: String): String {
            val set = days.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
            if (set.size == 7) return "每天"
            if (set == setOf(1, 2, 3, 4, 5)) return "工作日"
            if (set == setOf(6, 7)) return "周末"
            if (set.isEmpty()) return "未选日期"
            return (1..7).filter { it in set }.joinToString(" ") { "周" + DAY_LABELS[it - 1] }
        }

        fun parse(raw: String): List<Prep> {
            val out = ArrayList<Prep>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    out.add(
                        Prep(
                            id = o.optString("id"),
                            hh = o.optInt("hh", 7),
                            mm = o.optInt("mm", 30),
                            days = o.optString("days", "1,2,3,4,5"),
                            temp = o.optInt("temp", 24),
                            heat = o.optInt("heat", 0),
                            enabled = o.optBoolean("enabled", true),
                            lastRunDay = o.optLong("lastRunDay", 0L)
                        )
                    )
                }
            }
            return out
        }

        fun encode(list: List<Prep>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        /** 下一次触发时刻（毫秒），没有可选日期时返回 null。 */
        fun nextRun(p: Prep, from: Long): Long? {
            val zone = ZoneId.systemDefault()
            val base = Instant.ofEpochMilli(from).atZone(zone).withSecond(0).withNano(0)
            val want = p.days.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
            if (want.isEmpty()) return null
            for (i in 0..7L) {
                val cand = base.plusDays(i).withHour(p.hh).withMinute(p.mm)
                if (cand.toInstant().toEpochMilli() <= from) continue
                if (cand.dayOfWeek.value in want) return cand.toInstant().toEpochMilli()
            }
            return null
        }

        /** 当天的日期键，用来保证一条计划一天只跑一次。 */
        fun dayKey(now: Long): Long =
            Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

        /**
         * 闹钟被系统推迟是常态（省电策略、Doze），所以判定不用「等于计划时刻」，
         * 而是：今天该跑、已经过了计划时刻、且今天还没跑过。
         * 超过 3 小时视为错过，不再补发——早上 7:30 的备车晚上才执行没有意义。
         */
        fun isDue(p: Prep, now: Long, graceMs: Long = 3 * 60 * 60_000L): Boolean {
            if (!p.enabled) return false
            val zone = ZoneId.systemDefault()
            val cur = Instant.ofEpochMilli(now).atZone(zone)
            val want = p.days.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
            if (cur.dayOfWeek.value !in want) return false
            if (p.lastRunDay == cur.toLocalDate().toEpochDay()) return false
            val sched = cur.withHour(p.hh).withMinute(p.mm).withSecond(0).withNano(0)
                .toInstant().toEpochMilli()
            return now >= sched && now - sched <= graceMs
        }
    }
}

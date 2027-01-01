package cn.imartin.leaplite.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject
import kotlin.math.roundToInt

/** 一趟行程的官方云端能耗拆分（单位 kWh）：驱动、空调、其它电器。 */
data class TripEc(val driver: Double, val ac: Double, val other: Double) {
    val total: Double get() = driver + ac + other

    fun toJson(): JSONObject = JSONObject().put("d", driver).put("a", ac).put("o", other)

    companion object {
        fun fromJson(o: JSONObject?): TripEc? {
            if (o == null) return null
            val d = o.optDouble("d", Double.NaN)
            val a = o.optDouble("a", Double.NaN)
            val ot = o.optDouble("o", Double.NaN)
            if (d.isNaN() || a.isNaN() || ot.isNaN()) return null
            return TripEc(d, a, ot)
        }
    }
}

/** 电池健康度（SoH）统计估算结果。 */
data class SohEst(val percent: Double, val capKwh: Double, val sampleCount: Int, val nominalKwh: Double)

/**
 * 单次行程官方能耗分项与行程合并撤销的本地存储。
 * 独立存 SharedPreferences，不改动 ledger.db 表结构与版本号，规避升级丢数据风险。
 */
object TripEnergyStore {
    private const val MAX_ITEMS = 300

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("leaplite_trip_ec", Context.MODE_PRIVATE)

    /**
     * 合理性校验：防止云端 getLastweekEC 忽略自定义 begin/end 而回传整周汇总。
     * 掉电达到 3% 以上时，按「能耗 / 掉电比例」反推的电池容量必须落在 12~125 kWh 合理区间。
     */
    fun isPlausible(ec: TripEc, socDrop: Double): Boolean {
        if (ec.driver < 0 || ec.ac < 0 || ec.other < 0) return false
        if (ec.total <= 0.01 || ec.total > 120.0) return false
        if (socDrop >= 3.0) {
            val cap = ec.total / (socDrop / 100.0)
            if (cap !in 12.0..125.0) return false
        }
        return true
    }

    private fun mapKey(vin: String) = "ec_$vin"
    private fun undoKey(vin: String) = "undo_$vin"

    private fun readMap(ctx: Context, vin: String): JSONObject =
        runCatching { JSONObject(sp(ctx).getString(mapKey(vin), "{}") ?: "{}") }.getOrDefault(JSONObject())

    private fun writeMap(ctx: Context, vin: String, m: JSONObject) {
        if (m.length() > MAX_ITEMS) {
            val keys = ArrayList<Long>()
            val it = m.keys()
            while (it.hasNext()) keys.add(it.next().toLongOrNull() ?: 0L)
            keys.sort()
            val next = JSONObject()
            for (i in (keys.size - MAX_ITEMS) until keys.size) {
                val ks = keys[i].toString()
                val v = m.opt(ks)
                if (v != null) next.put(ks, v)
            }
            sp(ctx).edit { putString(mapKey(vin), next.toString()) }
        } else {
            sp(ctx).edit { putString(mapKey(vin), m.toString()) }
        }
    }

    fun getEc(ctx: Context, vin: String?, startTs: Long): TripEc? {
        if (vin.isNullOrBlank()) return null
        return TripEc.fromJson(readMap(ctx, vin).optJSONObject(startTs.toString()))
    }

    fun putEc(ctx: Context, vin: String?, startTs: Long, ec: TripEc) {
        if (vin.isNullOrBlank()) return
        val m = readMap(ctx, vin)
        m.put(startTs.toString(), ec.toJson())
        writeMap(ctx, vin, m)
    }

    private fun removeEc(ctx: Context, vin: String?, startTs: Long) {
        if (vin.isNullOrBlank()) return
        val m = readMap(ctx, vin)
        m.remove(startTs.toString())
        writeMap(ctx, vin, m)
    }

    private fun tripToJson(r: TripRecord): JSONObject = JSONObject().apply {
        put("startTs", r.startTs); put("endTs", r.endTs)
        put("startOdo", r.startOdo); put("endOdo", r.endOdo)
        put("startSoc", r.startSoc); put("endSoc", r.endSoc)
        put("trackKm", r.trackKm); put("pts", TripRecord.encodePts(r.pts))
    }

    private fun tripFromJson(o: JSONObject): TripRecord = TripRecord(
        o.getLong("startTs"), o.getLong("endTs"),
        o.optDouble("startOdo", 0.0), o.optDouble("endOdo", 0.0),
        o.optDouble("startSoc", 0.0), o.optDouble("endSoc", 0.0),
        o.optDouble("trackKm", 0.0),
        TripRecord.decodePts(o.optString("pts", ""))
    )

    /**
     * 把后一趟 cur 并入前一趟 prev：里程/轨迹拼接、结束时间取后一趟。
     * 双方都有官方分项则相加，只有一方有则保留该方官方分项。合并前先落一份撤销备份。
     */
    fun mergeIntoPrev(ctx: Context, vin: String, prev: TripRecord, cur: TripRecord): TripRecord {
        require(prev.startTs < cur.startTs) { "行程时间顺序不正确，无法合并" }
        val ecPrev = getEc(ctx, vin, prev.startTs)
        val ecCur = getEc(ctx, vin, cur.startTs)
        val backup = JSONObject().apply {
            put("prev", tripToJson(prev))
            put("cur", tripToJson(cur))
            if (ecPrev != null) put("ecPrev", ecPrev.toJson())
            if (ecCur != null) put("ecCur", ecCur.toJson())
        }
        sp(ctx).edit { putString(undoKey(vin), backup.toString()) }

        var pts = prev.pts + cur.pts
        if (pts.size > 600) {
            val reduced = ArrayList<Pair<Double, Double>>()
            for (i in pts.indices step 2) reduced.add(pts[i])
            if (reduced.last() != pts.last()) reduced.add(pts.last())
            pts = reduced
        }
        val merged = TripRecord(
            startTs = prev.startTs,
            endTs = maxOf(prev.endTs, cur.endTs),
            startOdo = prev.startOdo,
            endOdo = maxOf(prev.endOdo, cur.endOdo),
            startSoc = prev.startSoc,
            endSoc = cur.endSoc,
            trackKm = prev.trackKm + cur.trackKm,
            pts = pts
        )
        Ledger.saveTrip(ctx, vin, merged)
        Ledger.deleteTrip(ctx, vin, cur.startTs)

        removeEc(ctx, vin, prev.startTs)
        if (ecPrev != null && ecCur != null) {
            putEc(ctx, vin, merged.startTs, TripEc(ecPrev.driver + ecCur.driver, ecPrev.ac + ecCur.ac, ecPrev.other + ecCur.other))
        } else {
            (ecPrev ?: ecCur)?.let { putEc(ctx, vin, merged.startTs, it) }
        }
        return merged
    }

    fun hasUndo(ctx: Context, vin: String?): Boolean =
        !vin.isNullOrBlank() && !sp(ctx).getString(undoKey(vin), null).isNullOrBlank()

    /** 撤销上一次合并：恢复两条原始行程与各自官方能耗。 */
    fun undoLastMerge(ctx: Context, vin: String?): Boolean {
        if (vin.isNullOrBlank()) return false
        val raw = sp(ctx).getString(undoKey(vin), null) ?: return false
        return runCatching {
            val o = JSONObject(raw)
            val prev = tripFromJson(o.getJSONObject("prev"))
            val cur = tripFromJson(o.getJSONObject("cur"))
            Ledger.saveTrip(ctx, vin, prev)
            Ledger.saveTrip(ctx, vin, cur)
            removeEc(ctx, vin, prev.startTs)
            removeEc(ctx, vin, cur.startTs)
            TripEc.fromJson(o.optJSONObject("ecPrev"))?.let { putEc(ctx, vin, prev.startTs, it) }
            TripEc.fromJson(o.optJSONObject("ecCur"))?.let { putEc(ctx, vin, cur.startTs, it) }
            sp(ctx).edit { remove(undoKey(vin)) }
            true
        }.getOrDefault(false)
    }

    /**
     * SoH 统计估算：只取单趟电量下降 >= 5% 且有官方能耗分项的行程，反推可用容量，取最近 30 个中位数。
     * 返回 Pair(估算结果<满3个样本才有>, 当前累计有效样本总数)。
     */
    fun calcSoh(ctx: Context, vin: String?, packKwh: Double, trips: List<TripRecord>): Pair<SohEst?, Int> {
        if (vin.isNullOrBlank()) return Pair(null, 0)
        val caps = ArrayList<Double>()
        val sorted = trips.sortedByDescending { it.startTs }
        for (t in sorted) {
            val drop = t.startSoc - t.endSoc
            if (drop < 5.0) continue
            val ec = getEc(ctx, vin, t.startTs) ?: continue
            val cap = ec.total / (drop / 100.0)
            if (cap in 12.0..125.0) caps.add(cap)
        }
        if (caps.size < 3) return Pair(null, caps.size)
        val recent = caps.take(30).sorted()
        val median = if (recent.size % 2 == 1) recent[recent.size / 2]
            else (recent[recent.size / 2 - 1] + recent[recent.size / 2]) / 2.0
        val pct = ((median / packKwh.coerceIn(10.0, 200.0)) * 1000.0).roundToInt() / 10.0
        return Pair(SohEst(pct.coerceIn(50.0, 105.0), (median * 10.0).roundToInt() / 10.0, recent.size, packKwh), caps.size)
    }
}

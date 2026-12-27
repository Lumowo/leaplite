package cn.imartin.leaplite.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

/** 一趟识别完成的行程：起止时间、里程（表显差与轨迹长度取大者）、SOC 变化与轨迹点。 */
data class TripRecord(
    val startTs: Long,
    val endTs: Long,
    val startOdo: Double,
    val endOdo: Double,
    val startSoc: Double,
    val endSoc: Double,
    val trackKm: Double,
    val pts: List<Pair<Double, Double>>
) {
    val odoKm: Double get() = (endOdo - startOdo).coerceAtLeast(0.0)
    val km: Double get() = maxOf(odoKm, trackKm)
    val minutes: Long get() = ((endTs - startTs) / 60_000L).coerceAtLeast(0L)
    fun usedKwh(packKwh: Double): Double = ((startSoc - endSoc).coerceAtLeast(0.0) / 100.0) * packKwh

    fun startLatLon(): Pair<Double, Double>? = pts.firstOrNull()
    fun endLatLon(): Pair<Double, Double>? = pts.lastOrNull()

    companion object {
        fun encodePts(pts: List<Pair<Double, Double>>): String =
            pts.joinToString(";") { "${it.first},${it.second}" }

        fun decodePts(s: String): List<Pair<Double, Double>> {
            if (s.isBlank()) return emptyList()
            val out = ArrayList<Pair<Double, Double>>()
            s.split(";").forEach { seg ->
                val p = seg.split(",")
                if (p.size == 2) {
                    val a = p[0].toDoubleOrNull(); val b = p[1].toDoubleOrNull()
                    if (a != null && b != null) out.add(a to b)
                }
            }
            return out
        }
    }
}

/**
 * 单次行程自动识别（本机采样攒，不依赖官方已下线的逐条行程接口）：
 * - 非驻车（车速 >= 2 或 R/D 档）开启一趟行程；
 * - 中途停车 5 分钟以内再出发自动合并成同一趟，不拆碎；
 * - 停稳超过 5 分钟正式落库，里程不足 0.3 km 的原地挪车自动过滤；
 * - 全程只处理已经读回的车况，绝不为了采样去唤醒深睡车辆。
 */
object TripTracker {
    private const val MERGE_IDLE_MS = 5 * 60_000L
    private const val MIN_TRIP_KM = 0.3
    private const val MIN_POINT_DIST_M = 30.0
    private const val MAX_POINTS = 320

    private class Active(
        var startTs: Long,
        var lastMoveTs: Long,
        var startOdo: Double,
        var endOdo: Double,
        var startSoc: Double,
        var endSoc: Double,
        val pts: ArrayList<Pair<Double, Double>>
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("startTs", startTs); put("lastMoveTs", lastMoveTs)
            put("startOdo", startOdo); put("endOdo", endOdo)
            put("startSoc", startSoc); put("endSoc", endSoc)
            put("pts", TripRecord.encodePts(pts))
        }
        companion object {
            fun fromJson(o: JSONObject): Active = Active(
                o.optLong("startTs"), o.optLong("lastMoveTs"),
                o.optDouble("startOdo", 0.0), o.optDouble("endOdo", 0.0),
                o.optDouble("startSoc", 0.0), o.optDouble("endSoc", 0.0),
                ArrayList(TripRecord.decodePts(o.optString("pts", "")))
            )
        }
    }

    private fun pref(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("leaplite_trip", Context.MODE_PRIVATE)

    private fun activeKey(vin: String) = "active_$vin"

    @Synchronized
    fun feed(ctx: Context, vin: String?, s: CarState): TripRecord? {
        if (vin.isNullOrBlank()) return null
        val now = System.currentTimeMillis()
        val moving = (s.speed ?: 0.0) >= 2.0 || s.gear == 1 || s.gear == 3
        val sp = pref(ctx)
        val raw = sp.getString(activeKey(vin), null)
        var act: Active? = raw?.let { r -> runCatching { Active.fromJson(JSONObject(r)) }.getOrNull() }

        if (act == null && moving) {
            act = Active(
                startTs = now - 15_000L,
                lastMoveTs = now,
                startOdo = s.odometer ?: 0.0,
                endOdo = s.odometer ?: 0.0,
                startSoc = s.soc ?: 0.0,
                endSoc = s.soc ?: 0.0,
                pts = ArrayList()
            )
            s.lat?.let { la -> s.lon?.let { lo -> act.pts.add(la to lo) } }
        }

        val cur = act ?: return null
        if (s.odometer != null && s.odometer > cur.endOdo) cur.endOdo = s.odometer
        if (s.soc != null) cur.endSoc = s.soc
        if (cur.startOdo == 0.0 && s.odometer != null) cur.startOdo = s.odometer
        if (cur.startSoc == 0.0 && s.soc != null) cur.startSoc = s.soc

        if (moving) {
            cur.lastMoveTs = now
            val la = s.lat; val lo = s.lon
            if (la != null && lo != null && la != 0.0) {
                val last = cur.pts.lastOrNull()
                val dist = if (last == null) Double.MAX_VALUE else Scene.distance(last.first, last.second, la, lo)
                if (dist >= MIN_POINT_DIST_M || cur.pts.isEmpty()) {
                    cur.pts.add(la to lo)
                    if (cur.pts.size > MAX_POINTS) {
                        // 抽稀一半，保留首尾轨迹连续性
                        val reduced = ArrayList<Pair<Double, Double>>()
                        for (i in cur.pts.indices step 2) reduced.add(cur.pts[i])
                        if (reduced.last() != cur.pts.last()) reduced.add(cur.pts.last())
                        cur.pts.clear(); cur.pts.addAll(reduced)
                    }
                }
            }
        }

        if (now - cur.lastMoveTs >= MERGE_IDLE_MS) {
            // 到期结算：结束时间取最后一次移动时刻，而不是现在落库的时刻
            var saved: TripRecord? = null
            if (distancePolylineKm(cur.pts) >= MIN_TRIP_KM ||
                (cur.endOdo - cur.startOdo) >= MIN_TRIP_KM
            ) {
                val trackKm = distancePolylineKm(cur.pts)
                val rec = TripRecord(cur.startTs, cur.lastMoveTs, cur.startOdo, cur.endOdo, cur.startSoc, cur.endSoc, trackKm, cur.pts)
                Ledger.saveTrip(ctx, vin, rec)
                saved = rec
            }
            sp.edit().remove(activeKey(vin)).apply()
            return saved
        } else {
            sp.edit().putString(activeKey(vin), cur.toJson().toString()).apply()
            return null
        }
    }

    /** 距离下次结算还剩多少秒（供 UI 展示「行程记录中」状态）；无进行中行程返回 null。 */
    fun activeStatus(ctx: Context, vin: String?): Pair<Long, Int>? {
        if (vin.isNullOrBlank()) return null
        val raw = pref(ctx).getString(activeKey(vin), null) ?: return null
        val a = runCatching { Active.fromJson(JSONObject(raw)) }.getOrNull() ?: return null
        val idleSec = ((System.currentTimeMillis() - a.lastMoveTs) / 1000L).coerceAtLeast(0L)
        return idleSec to a.pts.size
    }

    private fun distancePolylineKm(pts: List<Pair<Double, Double>>): Double {
        if (pts.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until pts.size) {
            sum += Scene.distance(pts[i - 1].first, pts[i - 1].second, pts[i].first, pts[i].second)
        }
        return sum / 1000.0
    }

    internal const val TRIP_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS trip(vin TEXT NOT NULL, startTs INTEGER NOT NULL, endTs INTEGER NOT NULL, " +
            "odoKm REAL NOT NULL, trackKm REAL NOT NULL, socDrop REAL NOT NULL, " +
            "startOdo REAL NOT NULL, endOdo REAL NOT NULL, startSoc REAL NOT NULL, endSoc REAL NOT NULL, " +
            "pts TEXT NOT NULL, PRIMARY KEY(vin, startTs))"

    internal fun writeRow(db: SQLiteDatabase, vin: String, r: TripRecord) {
        val cv = android.content.ContentValues().apply {
            put("vin", vin); put("startTs", r.startTs); put("endTs", r.endTs)
            put("odoKm", r.odoKm); put("trackKm", r.trackKm); put("socDrop", (r.startSoc - r.endSoc).coerceAtLeast(0.0))
            put("startOdo", r.startOdo); put("endOdo", r.endOdo)
            put("startSoc", r.startSoc); put("endSoc", r.endSoc)
            put("pts", TripRecord.encodePts(r.pts))
        }
        db.insertWithOnConflict("trip", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        db.execSQL("DELETE FROM trip WHERE vin=? AND startTs < ?", arrayOf(vin, (System.currentTimeMillis() - 365L * 86400_000L).toString()))
    }

    internal fun readBetween(db: SQLiteDatabase, vin: String, fromTs: Long, toTs: Long, limit: Int): List<TripRecord> {
        val out = ArrayList<TripRecord>()
        runCatching {
            db.rawQuery(
                "SELECT startTs,endTs,startOdo,endOdo,startSoc,endSoc,trackKm,pts FROM trip " +
                    "WHERE vin=? AND endTs>=? AND startTs<=? ORDER BY startTs DESC LIMIT ?",
                arrayOf(vin, fromTs.toString(), toTs.toString(), limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        TripRecord(
                            c.getLong(0), c.getLong(1), c.getDouble(2), c.getDouble(3),
                            c.getDouble(4), c.getDouble(5), c.getDouble(6),
                            TripRecord.decodePts(c.getString(7) ?: "")
                        )
                    )
                }
            }
        }
        return out.sortedByDescending { it.startTs }
    }
}
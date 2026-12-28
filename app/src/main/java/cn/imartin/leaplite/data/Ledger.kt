package cn.imartin.leaplite.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.YearMonth

/** 一天一条快照：当天最后一次读到的总里程与电量。 */
data class DaySnap(val day: String, val odo: Double, val soc: Double, val ts: Long = 0L)

/**
 * 一个月（或一年）的账：跑了多少、用了几天、大概充了多少电。
 * km 由相邻两次快照的总里程差累加；kwh 由 SOC 上升量按电池容量估算（不是车端计量）。
 */
data class PeriodStat(
    val label: String,
    val km: Double,
    val days: Int,
    val kwh: Double,
    /** 算这笔账时用的电费单价（元/度） */
    val price: Double = 0.6
) {
    val fee: Double get() = kwh * price
}

/** 一次充电：从多少充到多少、过了多久、估算多少度。 */
data class ChargeSession(
    val startTs: Long,
    val endTs: Long,
    val startSoc: Double,
    val endSoc: Double,
    /** 估算充入度数（SOC 上升量 × 电池容量） */
    val kwh: Double,
    /** 采样到的充电功率均值，没有就是 null */
    val avgKw: Double?,
    /** 算这笔账时用的电费单价（元/度） */
    val price: Double = 0.6
) {
    val minutes: Long get() = ((endTs - startTs) / 60000L).coerceAtLeast(0L)
    val fee: Double get() = kwh * price
}

/**
 * 一天的耗电估算：日末 SOC 差值要加回区间内充入的电量，才是这段时间用掉的电。
 * 包含行驶、空调和驻车用电；若车辆靠燃油发电，燃油转化的电量无法从这里区分。
 */
data class ConsumptionDay(
    val day: String,
    val startTs: Long,
    val endTs: Long,
    val startOdo: Double,
    val endOdo: Double,
    val startSoc: Double,
    val endSoc: Double,
    val km: Double,
    val usedKwh: Double,
    val chargedKwh: Double,
    /** 百公里电耗；当天里程太短或没有有效耗电时为 null。 */
    val efficiencyKwh100: Double?
)

/** 某一耗电统计区间内的充电段；跨边界充电按时间分摊出本区间电量。 */
data class DayCharge(
    val session: ChargeSession,
    val allocatedKwh: Double
)

/** 每日详情：耗电估算、区间内充电和操作流水。 */
data class DayDetail(
    val consumption: ConsumptionDay,
    val charges: List<DayCharge>,
    val ops: List<OpLog>,
    val trips: List<TripRecord> = emptyList()
)

/** 单次充电详情：合并后的充电段、采样统计和同区间操作流水。 */
data class ChargeDetail(
    val session: ChargeSession,
    val ops: List<OpLog>,
    val sampleCount: Int,
    val maxKw: Double?
)

/**
 * 一条操作记录：谁、什么时候、做了什么、成没成。
 * ok：1 成功 / 0 失败 / 2 云端受理但车况没变（未确认，不能算成功）。
 */
data class OpLog(
    val ts: Long,
    /** cmd 车控 / setting 设置 / read 读数据 / io 导入导出 / auth 登录续期 */
    val kind: String,
    val label: String,
    val ok: Int,
    val detail: String?
)

/**
 * 库版本 4 的由来，别再往回调（当前为 5，新增 trip 单次行程轨迹表）：
 * 1.48 曾把版本提到 3（装过那一版的人库已经是 3），后来那版功能回退、代码回到 2，
 * 但手机上的库不会跟着降级。于是 1.50 再写 3 时 old==3==new，onUpgrade 根本不跑，
 * op 表永远建不出来，插入被 runCatching 吞掉 —— 记录页一直是空的。
 */
class LedgerDB(ctx: Context) : SQLiteOpenHelper(ctx, "ledger.db", null, 5) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE day(vin TEXT NOT NULL, d TEXT NOT NULL, " +
                "odo REAL NOT NULL, soc REAL NOT NULL, ts INTEGER NOT NULL, PRIMARY KEY(vin, d))"
        )
        db.execSQL(
            "CREATE TABLE snap(vin TEXT NOT NULL, ts INTEGER NOT NULL, soc REAL NOT NULL, " +
                "charging INTEGER NOT NULL, kw REAL NOT NULL, PRIMARY KEY(vin, ts))"
        )
        db.execSQL(OP_TABLE)
        db.execSQL(TripTracker.TRIP_TABLE_SQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) {
            // 1.26 的 day 表保留，只补 snap 表，不丢已有账本
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS snap(vin TEXT NOT NULL, ts INTEGER NOT NULL, " +
                    "soc REAL NOT NULL, charging INTEGER NOT NULL, kw REAL NOT NULL, PRIMARY KEY(vin, ts))"
            )
        }
        if (old < 4) {
            // 操作记录表。用 IF NOT EXISTS：装过 1.48 的库已经是 3，旧 3 里没有这张表，
            // 这一条是把它补上的唯一机会，重复执行也安全
            db.execSQL(OP_TABLE)
        }
        if (old < 5) {
            db.execSQL(TripTracker.TRIP_TABLE_SQL)
        }
    }

    private companion object {
        const val OP_TABLE =
            "CREATE TABLE IF NOT EXISTS op(id INTEGER PRIMARY KEY AUTOINCREMENT, vin TEXT NOT NULL, " +
                "ts INTEGER NOT NULL, kind TEXT NOT NULL, label TEXT NOT NULL, ok INTEGER NOT NULL, detail TEXT)"
    }
}

/**
 * 本机账本，只落在 ledger.db 里，不上传。
 * 每次刷新车况写一条"当天"快照（同一天覆盖，留最后一次）；
 * 跨天差值大于 3 天的不计入充电估算，避免停车一周被当成充了一大口。
 */
object Ledger {

/** 单次行程轨迹：由 TripTracker 停稳超过 5 分钟后落库，只留最近 365 天。 */
    fun saveTrip(ctx: Context, vin: String?, trip: TripRecord) {
        if (vin.isNullOrEmpty()) return
        runCatching { TripTracker.writeRow(db(ctx), vin, trip) }
    }

    /** 删除指定主键的单次行程（供行程合并后移除被并入的后一趟）。 */
    fun deleteTrip(ctx: Context, vin: String?, startTs: Long) {
        if (vin.isNullOrEmpty()) return
        runCatching { db(ctx).delete("trip", "vin=? AND startTs=?", arrayOf(vin, startTs.toString())) }
    }
    /** 查询与 [fromTs, toTs] 有交集的单次行程，按开始时间倒序。 */
    fun tripsBetween(ctx: Context, vin: String?, fromTs: Long, toTs: Long, limit: Int = 60): List<TripRecord> {
        if (vin.isNullOrEmpty()) return emptyList()
        return TripTracker.readBetween(db(ctx), vin, fromTs, toTs, limit)
    }

    /** 电池容量兜底值：设置里没填时按 C10 的 70 kWh 算 */
    private const val DEFAULT_PACK_KWH = 70.0
    private const val DEFAULT_PRICE = 0.6

    private fun packOf(ctx: Context): Double =
        Store(ctx).packKwh.let { if (it in 10.0..200.0) it else DEFAULT_PACK_KWH }

    private fun priceOf(ctx: Context): Double =
        Store(ctx).priceYuan.let { if (it in 0.05..5.0) it else DEFAULT_PRICE }

    private var helper: LedgerDB? = null

    private fun db(ctx: Context): SQLiteDatabase =
        (helper ?: LedgerDB(ctx.applicationContext).also { helper = it }).writableDatabase

    /**
     * 记一条操作。所有车控、设置、导入导出、登录都从这里落库，
     * 只留最近 2000 条，超了删最旧的（SQLite 里这点数据不到 1 MB）。
     */
    fun op(ctx: Context, vin: String?, kind: String, label: String, ok: Int, detail: String? = null): Boolean {
        if (vin.isNullOrEmpty() || label.isEmpty()) return false
        // 写失败要能被上层看见：以前整段吞在 runCatching 里，表没建、磁盘满都表现得像"记录了"
        return runCatching {
            val d = db(ctx)
            d.execSQL(
                "INSERT INTO op(vin,ts,kind,label,ok,detail) VALUES(?,?,?,?,?,?)",
                arrayOf<Any?>(vin, System.currentTimeMillis(), kind, label, ok, detail)
            )
            d.execSQL(
                "DELETE FROM op WHERE vin=? AND id NOT IN " +
                    "(SELECT id FROM op WHERE vin=? ORDER BY id DESC LIMIT 2000)",
                arrayOf(vin, vin)
            )
            true
        }.getOrDefault(false)
    }

    /** 最近的记录，新的在前。 */
    fun ops(ctx: Context, vin: String?, limit: Int = 60): List<OpLog> {
        if (vin.isNullOrEmpty()) return emptyList()
        val out = ArrayList<OpLog>()
        runCatching {
            db(ctx).rawQuery(
                "SELECT ts,kind,label,ok,detail FROM op WHERE vin=? ORDER BY ts DESC, id DESC LIMIT $limit",
                arrayOf(vin)
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        OpLog(
                            c.getLong(0), c.getString(1), c.getString(2), c.getInt(3),
                            if (c.isNull(4)) null else c.getString(4)
                        )
                    )
                }
            }
        }
        return out
    }

    /** 某个时间区间内的操作记录，新的在前；每日详情用，不影响全局最近 60 条状态。 */
    fun opsBetween(
        ctx: Context,
        vin: String?,
        startTs: Long,
        endTs: Long,
        limit: Int = 300
    ): List<OpLog> {
        if (vin.isNullOrEmpty() || endTs < startTs) return emptyList()
        val out = ArrayList<OpLog>()
        runCatching {
            db(ctx).rawQuery(
                "SELECT ts,kind,label,ok,detail FROM op " +
                    "WHERE vin=? AND ts>=? AND ts<=? ORDER BY ts DESC, id DESC LIMIT ?",
                arrayOf(vin, startTs.toString(), endTs.toString(), limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        OpLog(
                            c.getLong(0), c.getString(1), c.getString(2), c.getInt(3),
                            if (c.isNull(4)) null else c.getString(4)
                        )
                    )
                }
            }
        }
        return out
    }

    /** 本车一共存了多少条（不是页面显示的那 60 条）：用来确认"到底写进去没有" */
    fun opCount(ctx: Context, vin: String?): Int {
        if (vin.isNullOrEmpty()) return 0
        var n = 0
        runCatching {
            db(ctx).rawQuery("SELECT COUNT(*) FROM op WHERE vin=?", arrayOf(vin)).use { c ->
                if (c.moveToFirst()) n = c.getInt(0)
            }
        }
        return n
    }

    fun clearOps(ctx: Context, vin: String?) {
        if (vin.isNullOrEmpty()) return
        runCatching { db(ctx).execSQL("DELETE FROM op WHERE vin=?", arrayOf(vin)) }
    }

    /** 清空本车账本快照与充电采样（不动登录态、设置项和操作记录）。 */
    fun clearLedger(ctx: Context, vin: String?) {
        if (vin.isNullOrEmpty()) return
        runCatching {
            val d = db(ctx)
            d.execSQL("DELETE FROM day WHERE vin=?", arrayOf(vin))
            d.execSQL("DELETE FROM snap WHERE vin=?", arrayOf(vin))
        }
    }

    /** 账本里出现过的月份（yyyy-MM 倒序，供月度下钻）。 */
    fun monthKeys(ctx: Context, vin: String?, limit: Int = 6): List<String> {
        if (vin.isNullOrEmpty()) return emptyList()
        val out = ArrayList<String>()
        runCatching {
            db(ctx).rawQuery(
                "SELECT DISTINCT substr(d,1,7) AS ym FROM day WHERE vin=? ORDER BY ym DESC LIMIT ?",
                arrayOf(vin, limit.toString())
            ).use { c -> while (c.moveToNext()) out.add(c.getString(0)) }
        }
        return out
    }

    fun record(ctx: Context, vin: String?, odo: Double?, soc: Double?, charging: Boolean = false, kw: Double? = null) {
        if (vin.isNullOrEmpty() || odo == null || odo <= 0.0) return
        val day = LocalDate.now().toString()
        val now = System.currentTimeMillis()
        runCatching {
            val d = db(ctx)
            d.execSQL(
                "INSERT OR REPLACE INTO day(vin,d,odo,soc,ts) VALUES(?,?,?,?,?)",
                arrayOf<Any?>(vin, day, odo, soc ?: -1.0, now)
            )
            if (soc != null && soc >= 0.0) {
                // 相邻两次都充电、且 2 分钟内 SOC 没动，就不重复写，避免曲线被压平
                val last = d.rawQuery(
                    "SELECT ts,soc,charging FROM snap WHERE vin=? ORDER BY ts DESC LIMIT 1",
                    arrayOf(vin)
                ).use { if (it.moveToFirst()) Triple(it.getLong(0), it.getDouble(1), it.getInt(2) != 0) else null }
                val skip = last != null && now - last.first < 120_000L &&
                    kotlin.math.abs(last.second - soc) < 0.5 && last.third == charging
                if (!skip) {
                    d.execSQL(
                        "INSERT OR REPLACE INTO snap(vin,ts,soc,charging,kw) VALUES(?,?,?,?,?)",
                        arrayOf<Any?>(vin, now, soc, if (charging) 1 else 0, kw ?: 0.0)
                    )
                    // 只留 180 天，别让一个后台轮询把库撑大
                    d.execSQL("DELETE FROM snap WHERE vin=? AND ts < ?", arrayOf<Any?>(vin, now - 180L * 86400_000L))
                }
            }
        }
    }

    /**
     * 充电历史：把连续上升的 SOC 采样合并成一次充电。
     * 断点：SOC 掉超过 1%、或两次采样隔了 3 天以上；只保留估算 ≥1 kWh 的段。
     */
    fun sessions(
        ctx: Context,
        vin: String?,
        limit: Int = 8,
        minKwh: Double = 1.0
    ): List<ChargeSession> {
        if (vin.isNullOrEmpty()) return emptyList()
        val pack = packOf(ctx)
        val price = priceOf(ctx)
        data class S(val ts: Long, val soc: Double, val charging: Boolean, val kw: Double)
        val all = ArrayList<S>()
        runCatching {
            db(ctx).rawQuery(
                "SELECT ts,soc,charging,kw FROM snap WHERE vin=? ORDER BY ts ASC",
                arrayOf(vin)
            ).use { c ->
                while (c.moveToNext()) all.add(S(c.getLong(0), c.getDouble(1), c.getInt(2) != 0, c.getDouble(3)))
            }
        }
        if (all.size < 2) return emptyList()
        val out = ArrayList<ChargeSession>()
        var start: S? = null
        var prev: S? = null
        var kwSum = 0.0
        var kwN = 0
        fun flush(end: S?) {
            val s = start ?: return
            val e = end ?: return
            val gain = e.soc - s.soc
            val kwh = gain / 100.0 * pack
            if (kwh >= minKwh) {
                out.add(
                    ChargeSession(
                        startTs = s.ts,
                        endTs = e.ts,
                        startSoc = s.soc,
                        endSoc = e.soc,
                        kwh = kwh,
                        avgKw = if (kwN > 0) kwSum / kwN else null,
                        price = price
                    )
                )
            }
            start = null
            kwSum = 0.0
            kwN = 0
        }
        for (s in all) {
            val p = prev
            if (p == null) {
                if (s.charging) start = s
                prev = s
                continue
            }
            val gap = s.ts - p.ts
            val rising = s.soc > p.soc + 0.01
            val dropping = s.soc < p.soc - 1.0
            if (start == null) {
                if (s.charging || rising) start = p
            }
            if (start != null) {
                if (s.kw > 0) {
                    kwSum += s.kw
                    kwN += 1
                }
                if (dropping || gap > 3L * 86400_000L) {
                    flush(p)
                }
            }
            prev = s
        }
        flush(prev)
        return out.sortedByDescending { it.startTs }.take(limit)
    }

    /**
     * 耗电历史：把相邻两天的日末 SOC 差，加回区间内充电段估算电量。
     * 只保留日期间隔不超过 3 天、里程没有回退且充电采样没有明显缺失的区间。
     */
    fun consumptionDays(ctx: Context, vin: String?, limit: Int = 14, monthPrefix: String? = null): List<ConsumptionDay> {
        if (vin.isNullOrEmpty()) return emptyList()
        val days = load(ctx, vin).filter { it.soc >= 0.0 }
        if (days.size < 2) return emptyList()

        val pack = packOf(ctx)
        // 耗电还原不能漏掉小于 1 kWh 的补电段；列表展示阈值仍由默认参数控制。
        val charges = sessions(ctx, vin, 500, 0.0)
        val zone = java.time.ZoneId.systemDefault()
        val dayMs = 24L * 60L * 60_000L
        fun dateStart(d: LocalDate): Long =
            d.atStartOfDay(zone).toInstant().toEpochMilli()

        val out = ArrayList<ConsumptionDay>()
        for (i in 1 until days.size) {
            val prev = days[i - 1]
            val cur = days[i]
            val pd = runCatching { LocalDate.parse(prev.day) }.getOrNull() ?: continue
            val cd = runCatching { LocalDate.parse(cur.day) }.getOrNull() ?: continue
            val gap = java.time.temporal.ChronoUnit.DAYS.between(pd, cd)
            if (gap !in 1..3) continue

            val km = cur.odo - prev.odo
            if (km < 0.0) continue

            val startTs = if (prev.ts > 0L) prev.ts else dateStart(pd)
            val endTs = if (cur.ts > 0L) cur.ts else dateStart(cd) + dayMs - 1L
            if (endTs <= startTs) continue

            val chargedKwh = charges.sumOf { overlapChargeKwh(it, startTs, endTs) }
            val rawUsedKwh = (prev.soc - cur.soc) / 100.0 * pack + chargedKwh

            // 充电段明显缺失时，SOC 上涨无法被加回，算出来会是较大的负数；这一天不硬凑。
            if (rawUsedKwh < -1.0) continue
            val usedKwh = rawUsedKwh.coerceAtLeast(0.0)

            // 里程太短且没有明显驻车耗电时，不生成一条噪声记录。
            if (km < 1.0 && usedKwh < 1.0) continue

            out.add(
                ConsumptionDay(
                    day = cur.day,
                    startTs = startTs,
                    endTs = endTs,
                    startOdo = prev.odo,
                    endOdo = cur.odo,
                    startSoc = prev.soc,
                    endSoc = cur.soc,
                    km = km.coerceAtLeast(0.0),
                    usedKwh = usedKwh,
                    chargedKwh = chargedKwh,
                    efficiencyKwh100 = if (km >= 1.0 && usedKwh >= 0.05) {
                        usedKwh / km * 100.0
                    } else {
                        null
                    }
                )
            )
        }
        val sorted = out.sortedByDescending { it.endTs }
        return if (monthPrefix != null) sorted.filter { it.day.startsWith(monthPrefix) }.take(200)
        else sorted.take(limit)
    }

    /** 单日详情：耗电卡片对应的快照区间、区间内充电段和操作流水。 */
    fun dayDetail(ctx: Context, vin: String?, day: ConsumptionDay): DayDetail {
        val charges = if (vin.isNullOrEmpty()) {
            emptyList()
        } else {
            sessions(ctx, vin, 500, 0.0).mapNotNull { session ->
                val kwh = overlapChargeKwh(session, day.startTs, day.endTs)
                if (kwh >= 0.05) DayCharge(session, kwh) else null
            }.sortedBy { it.session.startTs }
        }
        val ops = opsBetween(ctx, vin, day.startTs, day.endTs)
        val trips = if (vin.isNullOrEmpty()) emptyList() else tripsBetween(ctx, vin, day.startTs, day.endTs)
        return DayDetail(day, charges, ops, trips)
    }

    /** 单次充电详情：采样点数、峰值功率和同一时间段的操作记录。 */
    fun chargeDetail(ctx: Context, vin: String?, session: ChargeSession): ChargeDetail {
        val ops = opsBetween(ctx, vin, session.startTs, session.endTs)
        var sampleCount = 0
        var maxKw: Double? = null
        if (!vin.isNullOrEmpty()) {
            runCatching {
                db(ctx).rawQuery(
                    "SELECT COUNT(*), MAX(kw) FROM snap " +
                        "WHERE vin=? AND ts>=? AND ts<=?",
                    arrayOf(vin, session.startTs.toString(), session.endTs.toString())
                ).use { c ->
                    if (c.moveToFirst()) {
                        sampleCount = c.getInt(0)
                        if (!c.isNull(1)) {
                            val kw = c.getDouble(1)
                            if (kw > 0.0) maxKw = kw
                        }
                    }
                }
            }
        }
        return ChargeDetail(session, ops, sampleCount, maxKw)
    }

    /** 充电段跨越日快照边界时，按时间重叠比例把估算电量分摊到对应区间。 */
    private fun overlapChargeKwh(session: ChargeSession, startTs: Long, endTs: Long): Double {
        val sessionDuration = session.endTs - session.startTs
        if (sessionDuration <= 0L) {
            return if (session.startTs in startTs..endTs) session.kwh else 0.0
        }
        val overlapStart = maxOf(session.startTs, startTs)
        val overlapEnd = minOf(session.endTs, endTs)
        if (overlapEnd <= overlapStart) return 0.0
        return session.kwh * (overlapEnd - overlapStart).toDouble() / sessionDuration.toDouble()
    }

    private fun load(ctx: Context, vin: String?): List<DaySnap> {
        if (vin.isNullOrEmpty()) return emptyList()
        val out = ArrayList<DaySnap>()
        runCatching {
            db(ctx).rawQuery(
                "SELECT d,odo,soc,ts FROM day WHERE vin=? ORDER BY d ASC",
                arrayOf(vin)
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        DaySnap(
                            day = c.getString(0),
                            odo = c.getDouble(1),
                            soc = c.getDouble(2),
                            ts = c.getLong(3)
                        )
                    )
                }
            }
        }
        return out
    }

    /**
     * 近 n 个月（含本月）的账，最后一项是最新月份。
     * 传入 ctx 与 vin；没有任何数据时返回空列表，界面自己提示。
     */
    fun months(ctx: Context, vin: String?, n: Int = 6): List<PeriodStat> {
        val all = load(ctx, vin)
        if (all.size < 2) return emptyList()
        val pack = packOf(ctx)
        val price = priceOf(ctx)
        val parse = { s: String -> runCatching { LocalDate.parse(s) }.getOrNull() }
        val today = LocalDate.now()
        val buckets = LinkedHashMap<String, Triple<Double, Int, Double>>()
        for (i in 0 until n) {
            val ym = YearMonth.from(today).minusMonths((n - 1 - i).toLong())
            buckets[ym.toString()] = Triple(0.0, 0, 0.0)
        }
        for (i in 1 until all.size) {
            val prev = all[i - 1]
            val cur = all[i]
            val pd = parse(prev.day) ?: continue
            val cd = parse(cur.day) ?: continue
            val gap = java.time.temporal.ChronoUnit.DAYS.between(pd, cd)
            val key = YearMonth.from(cd).toString()
            val b = buckets[key] ?: continue
            val dOdo = cur.odo - prev.odo
            val addKm = if (dOdo > 0.0) dOdo else 0.0
            // SOC 上升才算是充了电；跨天太久的不算，避免把停车掉的电补回去当成充电
            val addKwh = if (gap <= 3 && cur.soc >= 0.0 && prev.soc >= 0.0 && cur.soc > prev.soc) {
                (cur.soc - prev.soc) / 100.0 * pack
            } else 0.0
            buckets[key] = Triple(b.first + addKm, b.second + 1, b.third + addKwh)
        }
        return buckets.map { (k, v) ->
            val ym = YearMonth.parse(k)
            PeriodStat("${ym.monthValue}月", v.first, v.second, v.third, price)
        }
    }

    /**
     * 全部有数据的月份，新的在前。与 [months] 的区别：不按固定月数铺空桶，
     * 只管真的留下快照的月份，供「全部历史」按月翻；标签带年份，跨年也看得懂。
     */
    fun monthList(ctx: Context, vin: String?, limit: Int = 60): List<Pair<String, PeriodStat>> {
        val all = load(ctx, vin)
        if (all.size < 2) return emptyList()
        val pack = packOf(ctx)
        val price = priceOf(ctx)
        val parse = { s: String -> runCatching { LocalDate.parse(s) }.getOrNull() }
        val buckets = LinkedHashMap<String, Triple<Double, Int, Double>>()
        for (i in 1 until all.size) {
            val prev = all[i - 1]
            val cur = all[i]
            val pd = parse(prev.day) ?: continue
            val cd = parse(cur.day) ?: continue
            val gap = java.time.temporal.ChronoUnit.DAYS.between(pd, cd)
            val key = java.time.YearMonth.from(cd).toString()
            val b = buckets[key] ?: Triple(0.0, 0, 0.0)
            val dOdo = cur.odo - prev.odo
            val addKm = if (dOdo > 0.0) dOdo else 0.0
            val addKwh = if (gap <= 3 && cur.soc >= 0.0 && prev.soc >= 0.0 && cur.soc > prev.soc) {
                (cur.soc - prev.soc) / 100.0 * pack
            } else 0.0
            buckets[key] = Triple(b.first + addKm, b.second + 1, b.third + addKwh)
        }
        return buckets.entries
            .map { (k, v) ->
                val ym = java.time.YearMonth.parse(k)
                k to PeriodStat("${ym.year}年${ym.monthValue}月", v.first, v.second, v.third, price)
            }
            .sortedByDescending { it.first }
            .take(limit)
    }

    /** 今年累计（1 月 1 日至今），没用数据就返回 null。 */
    fun year(ctx: Context, vin: String?): PeriodStat? {
        val all = load(ctx, vin)
        if (all.size < 2) return null
        val pack = packOf(ctx)
        val price = priceOf(ctx)
        val parse = { s: String -> runCatching { LocalDate.parse(s) }.getOrNull() }
        val year = LocalDate.now().year
        var km = 0.0
        var days = 0
        var kwh = 0.0
        for (i in 1 until all.size) {
            val prev = all[i - 1]
            val cur = all[i]
            val cd = parse(cur.day) ?: continue
            if (cd.year != year) continue
            val pd = parse(prev.day) ?: continue
            val gap = java.time.temporal.ChronoUnit.DAYS.between(pd, cd)
            val dOdo = cur.odo - prev.odo
            if (dOdo > 0) km += dOdo
            days += 1
            if (gap <= 3 && cur.soc >= 0.0 && prev.soc >= 0.0 && cur.soc > prev.soc) {
                kwh += (cur.soc - prev.soc) / 100.0 * pack
            }
        }
        if (days == 0) return null
        return PeriodStat("$year 年", km, days, kwh, price)
    }

    /** 账本里总共存了多少天，用来判断"攒够了没有" */
    fun dayCount(ctx: Context, vin: String?): Int =
        if (vin.isNullOrEmpty()) 0 else
        runCatching {
            db(ctx).rawQuery("SELECT COUNT(*) FROM day WHERE vin=?", arrayOf(vin)).use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
        }.getOrDefault(0)

    /**
     * 导出成 CSV 文本：前半段是每日快照，后半段是充电采样，中间空行隔开。
     * 用 # 注释行分段，Excel / Numbers 直接打开也能看；导出内容只含本车的本机数据。
     */
    fun exportCsv(ctx: Context, vin: String?, carTag: String): String {
        val sb = StringBuilder()
        sb.append("# 轻驭 本机账本导出\n")
        sb.append("# 车型 ").append(carTag).append(" · 导出时间 ")
            .append(java.time.LocalDateTime.now().withNano(0)).append('\n')
        sb.append(
            "# 里程单位 km，电量单位 %，功率单位 kW，度数为 SOC 上升量 × " +
                String.format(java.util.Locale.CHINA, "%.0f", packOf(ctx)) + " kWh 的估算值，" +
                "电费按 " + String.format(java.util.Locale.CHINA, "%.2f", priceOf(ctx)) + " 元/度算\n\n"
        )
        sb.append("## 每日快照\n")
        sb.append("day,odometer_km,soc_pct\n")
        if (!vin.isNullOrEmpty()) {
            runCatching {
                db(ctx).rawQuery("SELECT d,odo,soc FROM day WHERE vin=? ORDER BY d ASC", arrayOf(vin)).use { c ->
                    while (c.moveToNext()) {
                        val soc = c.getDouble(2)
                        sb.append(c.getString(0)).append(',')
                            .append(String.format(java.util.Locale.CHINA, "%.1f", c.getDouble(1))).append(',')
                            .append(if (soc >= 0) String.format(java.util.Locale.CHINA, "%.1f", soc) else "")
                            .append('\n')
                    }
                }
            }
        }
        sb.append("\n## 充电采样\n")
        sb.append("time,soc_pct,charging,kw\n")
        if (!vin.isNullOrEmpty()) {
            runCatching {
                db(ctx).rawQuery("SELECT ts,soc,charging,kw FROM snap WHERE vin=? ORDER BY ts ASC", arrayOf(vin)).use { c ->
                    val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                    while (c.moveToNext()) {
                        val t = java.time.Instant.ofEpochMilli(c.getLong(0))
                            .atZone(java.time.ZoneId.systemDefault()).format(fmt)
                        sb.append(t).append(',')
                            .append(String.format(java.util.Locale.CHINA, "%.1f", c.getDouble(1))).append(',')
                            .append(if (c.getInt(2) != 0) 1 else 0).append(',')
                            .append(String.format(java.util.Locale.CHINA, "%.2f", c.getDouble(3)))
                            .append('\n')
                    }
                }
            }
        }
        sb.append("\n## 充电历史（还原）\n")
        sb.append("start,end,start_soc_pct,end_soc_pct,est_kwh,minutes,avg_kw\n")
        sessions(ctx, vin, 500).forEach { s ->
            val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            sb.append(
                java.time.Instant.ofEpochMilli(s.startTs).atZone(java.time.ZoneId.systemDefault()).format(fmt)
            ).append(',')
                .append(java.time.Instant.ofEpochMilli(s.endTs).atZone(java.time.ZoneId.systemDefault()).format(fmt)).append(',')
                .append(String.format(java.util.Locale.CHINA, "%.0f", s.startSoc)).append(',')
                .append(String.format(java.util.Locale.CHINA, "%.0f", s.endSoc)).append(',')
                .append(String.format(java.util.Locale.CHINA, "%.2f", s.kwh)).append(',')
                .append(s.minutes).append(',')
                .append(s.avgKw?.let { String.format(java.util.Locale.CHINA, "%.2f", it) } ?: "")
                .append('\n')
        }
        sb.append("\n## 耗电估算（只读参考）\n")
        sb.append("end_day,km,used_kwh,charged_kwh,kwh_per_100km\n")
        consumptionDays(ctx, vin, limit = 1000).sortedBy { it.day }.forEach { c ->
            sb.append(c.day).append(',')
                .append(String.format(java.util.Locale.CHINA, "%.1f", c.km)).append(',')
                .append(String.format(java.util.Locale.CHINA, "%.2f", c.usedKwh)).append(',')
                .append(String.format(java.util.Locale.CHINA, "%.2f", c.chargedKwh)).append(',')
                .append(c.efficiencyKwh100?.let { String.format(java.util.Locale.CHINA, "%.1f", it) } ?: "")
                .append('\n')
        }
        sb.append("\n## 操作记录\n")
        sb.append("time,kind,label,result,detail\n")
        if (!vin.isNullOrEmpty()) {
            runCatching {
                db(ctx).rawQuery(
                    "SELECT ts,kind,label,ok,detail FROM op WHERE vin=? ORDER BY ts ASC",
                    arrayOf(vin)
                ).use { c ->
                    val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                    while (c.moveToNext()) {
                        val t = java.time.Instant.ofEpochMilli(c.getLong(0))
                            .atZone(java.time.ZoneId.systemDefault()).format(fmt)
                        val result = when (c.getInt(3)) {
                            1 -> "成功"
                            2 -> "未确认"
                            else -> "失败"
                        }
                        val detail = (if (c.isNull(4)) "" else c.getString(4) ?: "")
                            .replace(",", "，").replace("\n", " ")
                        sb.append(t).append(',')
                            .append(c.getString(1)).append(',')
                            .append(c.getString(2).replace(",", "，")).append(',')
                            .append(result).append(',')
                            .append(detail).append('\n')
                    }
                }
            }
        }
        return sb.toString()
    }

    /**
     * 从导出的 CSV 恢复账本：只认「每日快照」和「充电采样」两段，充电历史是算出来的不导入。
     * 同一天 / 同一时间戳已经存在就跳过（INSERT OR IGNORE），所以重复导入不会翻倍。
     * 返回 (新写入的天数, 新写入的采样数)。
     */
    fun importCsv(ctx: Context, vin: String?, text: String): Pair<Int, Int> {
        if (vin.isNullOrEmpty()) return 0 to 0
        val d = db(ctx)
        var days = 0
        var snaps = 0
        var section = ""
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        d.beginTransaction()
        try {
            val dayStmt = d.compileStatement("INSERT OR IGNORE INTO day(vin,d,odo,soc,ts) VALUES(?,?,?,?,?)")
            val snapStmt = d.compileStatement("INSERT OR IGNORE INTO snap(vin,ts,soc,charging,kw) VALUES(?,?,?,?,?)")
            text.lineSequence().forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty()) return@forEach
                if (line.startsWith("##")) {
                    section = line
                    return@forEach
                }
                if (line.startsWith("#")) return@forEach
                val f = line.split(',')
                if (section.contains("每日快照")) {
                    if (f.size < 2 || f[0].trim().equals("day", true)) return@forEach
                    val day = f[0].trim()
                    if (day.length != 10) return@forEach
                    val odo = f[1].trim().toDoubleOrNull() ?: return@forEach
                    val soc = f.getOrNull(2)?.trim()?.toDoubleOrNull() ?: -1.0
                    dayStmt.clearBindings()
                    dayStmt.bindString(1, vin)
                    dayStmt.bindString(2, day)
                    dayStmt.bindDouble(3, odo)
                    dayStmt.bindDouble(4, soc)
                    dayStmt.bindLong(5, 0L)
                    if (dayStmt.executeInsert() > 0) days++
                } else if (section.contains("充电采样")) {
                    if (f.size < 4 || f[0].trim().startsWith("time", true)) return@forEach
                    val ts = runCatching {
                        java.time.LocalDateTime.parse(f[0].trim(), fmt)
                            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    }.getOrNull() ?: return@forEach
                    val soc = f[1].trim().toDoubleOrNull() ?: return@forEach
                    val charging = f[2].trim().toIntOrNull() ?: 0
                    val kw = f[3].trim().toDoubleOrNull() ?: 0.0
                    snapStmt.clearBindings()
                    snapStmt.bindString(1, vin)
                    snapStmt.bindLong(2, ts)
                    snapStmt.bindDouble(3, soc)
                    snapStmt.bindLong(4, charging.toLong())
                    snapStmt.bindDouble(5, kw)
                    if (snapStmt.executeInsert() > 0) snaps++
                }
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
        return days to snaps
    }
}

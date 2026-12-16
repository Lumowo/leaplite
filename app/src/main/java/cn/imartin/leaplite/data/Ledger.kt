package cn.imartin.leaplite.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.YearMonth

/** 一天一条快照：当天最后一次读到的总里程与电量。 */
data class DaySnap(val day: String, val odo: Double, val soc: Double)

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
 * 库版本 4 的由来，别再往回调：
 * 1.48 曾把版本提到 3（装过那一版的人库已经是 3），后来那版功能回退、代码回到 2，
 * 但手机上的库不会跟着降级。于是 1.50 再写 3 时 old==3==new，onUpgrade 根本不跑，
 * op 表永远建不出来，插入被 runCatching 吞掉 —— 记录页一直是空的。
 */
class LedgerDB(ctx: Context) : SQLiteOpenHelper(ctx, "ledger.db", null, 4) {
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

    fun record(ctx: Context, vin: String?, odo: Double?, soc: Double?, charging: Boolean = false, kw: Double? = null) {
        if (vin.isNullOrEmpty() || odo == null || odo <= 0.0) return
        val day = LocalDate.now().toString()
        val now = System.currentTimeMillis()
        runCatching {
            val d = db(ctx)
            d.execSQL(
                "INSERT OR REPLACE INTO day(vin,d,odo,soc,ts) VALUES(?,?,?,?,?)",
                arrayOf(vin, day, odo, soc ?: -1.0, now)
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
                        arrayOf(vin, now, soc, if (charging) 1 else 0, kw ?: 0.0)
                    )
                    // 只留 180 天，别让一个后台轮询把库撑大
                    d.execSQL("DELETE FROM snap WHERE vin=? AND ts < ?", arrayOf(vin, now - 180L * 86400_000L))
                }
            }
        }
    }

    /**
     * 充电历史：把连续上升的 SOC 采样合并成一次充电。
     * 断点：SOC 掉超过 1%、或两次采样隔了 3 天以上；只保留估算 ≥1 kWh 的段。
     */
    fun sessions(ctx: Context, vin: String?, limit: Int = 8): List<ChargeSession> {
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
            if (kwh >= 1.0) {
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

    private fun load(ctx: Context, vin: String?): List<DaySnap> {
        if (vin.isNullOrEmpty()) return emptyList()
        val out = ArrayList<DaySnap>()
        runCatching {
            db(ctx).rawQuery(
                "SELECT d,odo,soc FROM day WHERE vin=? ORDER BY d ASC",
                arrayOf(vin)
            ).use { c ->
                while (c.moveToNext()) out.add(DaySnap(c.getString(0), c.getDouble(1), c.getDouble(2)))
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

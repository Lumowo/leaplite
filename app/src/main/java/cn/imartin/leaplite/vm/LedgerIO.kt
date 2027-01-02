package cn.imartin.leaplite.vm

import android.app.Application
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 本机账本：统计重算、CSV 导出导入、清空、电池容量与电价口径。
 *
 * 从 MainViewModel 整簇搬出。它只读写 Ledger 与本机存储，不参与车控与车况解析，
 * 所以能独立成型；对外仍是 MainViewModel 上的同名方法。
 */
internal class LedgerIO(
    private val ctx: Application,
    private val state: MutableStateFlow<Ui>,
    private val scope: CoroutineScope,
    private val repo: Repo,
    private val say: (String) -> Unit,
    private val fail: (String) -> Unit,
    private val op: (String, String, Int, String?) -> Unit
) {

    /** 重算全部统计：月份、年度、天数、充电段、日耗电。 */
    fun reload() {
        state.update {
            it.copy(
                ledger = Ledger.months(ctx, repo.vin()),
                ledgerYear = Ledger.year(ctx, repo.vin()),
                ledgerDays = Ledger.dayCount(ctx, repo.vin()),
                sessions = Ledger.sessions(ctx, repo.vin()),
                consumptions = Ledger.consumptionDays(ctx, repo.vin())
            )
        }
    }

    fun export() {
        scope.launch {
            runCatching {
                val tag = cn.imartin.leaplite.data.CarModel.code(repo.s.carType, repo.s.carName)
                val csv = Ledger.exportCsv(ctx, repo.vin(), tag)
                val dir = java.io.File(ctx.cacheDir, "export").apply { mkdirs() }
                val stamp = java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
                val f = java.io.File(dir, "轻驭账本-$tag-$stamp.csv")
                f.outputStream().use { o ->
                    // UTF-8 BOM：Excel 直接双击打开中文不乱码
                    o.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                    o.write(csv.toByteArray(Charsets.UTF_8))
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    putExtra(android.content.Intent.EXTRA_SUBJECT, "轻驭账本 $tag")
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(
                    android.content.Intent.createChooser(send, "导出账本").apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                f.name
            }.onSuccess { name ->
                say("已生成 $name")
                op("io", "导出账本", 1, name)
            }.onFailure {
                fail("导出失败：${it.message ?: "未知原因"}")
                op("io", "导出账本", 0, it.message)
            }
        }
    }

    /** 导入 CSV：合并进本机账本，已存在的不覆盖，导完刷新统计。 */
    fun importCsv(text: String) {
        scope.launch {
            runCatching { Ledger.importCsv(ctx, repo.vin(), text) }
                .onSuccess { (days, snaps) ->
                    reload()
                    say(
                        if (days == 0 && snaps == 0) "这个文件里的记录本机都有了，没重复写入"
                        else "已导入 $days 天快照、$snaps 条采样"
                    )
                    op("io", "导入账本", 1, "$days 天 / $snaps 条采样")
                }
                .onFailure {
                    fail("导入失败：${it.message ?: "文件格式不对"}")
                    op("io", "导入账本", 0, it.message)
                }
        }
    }

    fun clear() {
        Ledger.clearLedger(ctx, repo.vin())
        reload()
        op("setting", "清空本车账本快照与充电采样", 1, null)
        say("本车账本已清空，登录与操作记录保留")
    }

    /** 改电池容量：立刻按新容量重算账本，不用等下次刷新。 */
    fun setPack(kwh: Double) {
        val v = kwh.coerceIn(20.0, 120.0)
        repo.store.packKwh = v
        state.update { it.copy(packKwh = v) }
        reload()
        say("电池容量按 ${v.toInt()} kWh 估算")
        op("setting", "电池容量 → ${v.toInt()} kWh", 1, null)
    }

    /** 改默认电价：只影响没单独设过价的那几次充电。 */
    fun setPrice(yuan: Double) {
        val v = (Math.round(yuan * 100.0) / 100.0).coerceIn(0.1, 3.0)
        repo.store.priceYuan = v
        state.update { it.copy(priceYuan = v) }
        reload()
        say("默认电费按 ${fmt(v)} 元/度算，单次设过的不受影响")
        op("setting", "默认电价 → ${fmt(v)} 元/度", 1, null)
    }

    /**
     * 给某一次充电单独设电价；传 null 表示改回默认价。
     * 只落本机账本，不碰车端，也不改默认电价。
     */
    fun setChargePrice(startTs: Long, yuan: Double?) {
        val v = yuan?.let { (Math.round(it * 100.0) / 100.0).coerceIn(0.1, 5.0) }
        if (!Ledger.setSessionPrice(ctx, repo.vin(), startTs, v)) {
            fail("这次充电的单价没写进去")
            return
        }
        reload()
        // 写完再读一遍确认真的套到这了：套不上就如实说没落上，别让提示谎报成功。
        val hit = Ledger.sessions(ctx, repo.vin(), 2000, 0.0)
            .firstOrNull { Math.abs(it.startTs - startTs) <= PRICE_MATCH_MS }
        val landed = when {
            hit == null -> false
            v == null -> !hit.priceManual
            else -> hit.priceManual && Math.abs(hit.price - v) < 0.005
        }
        if (!landed) {
            fail(if (v == null) "这次充电没改回默认价，账本里没读到这段" else "单价没落到这次充电上，账本里没读到")
            return
        }
        if (v == null) {
            say("这次充电已改回默认电价")
            op("setting", "单次电价 → 默认", 1, null)
        } else {
            say("这次充电按 ${fmt(v)} 元/度算")
            op("setting", "单次电价 → ${fmt(v)} 元/度", 1, null)
        }
    }

    companion object {
        /** 与 Ledger 里单次电价的最短匹配窗口保持一致（10 分钟）。 */
        private const val PRICE_MATCH_MS = 10L * 60_000L
    }

    private fun fmt(v: Double) = String.format(java.util.Locale.CHINA, "%.2f", v)
}

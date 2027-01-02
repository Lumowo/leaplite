package cn.imartin.leaplite.vm

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import cn.imartin.leaplite.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 设置备份：只存外观、账本阈值和六个确认开关，换机或重装后一键导回去。
 * 账号、口令、密钥、VIN、操作密码、应用锁一律不进文件——导出去的文件可以随便传，
 * 拿不到登录态，也打不开别人的车。
 */
class SettingsIO(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val repo: Repo,
    private val say: (String) -> Unit,
    private val fail: (String) -> Unit,
    private val op: (String, String, Int, String?) -> Unit,
    private val onImported: () -> Unit
) {

    /**
     * 按分组导出。groups 里放哪几组就只写哪几组，空集合不导出：
     * look 外观 / quick 快捷按钮 / ledger 账本口径 / poll 轮询与离车 /
     * display 显示与地图 / confirm 六个确认开关。
     */
    fun export(groups: Set<String>) {
        scope.launch {
            runCatching {
                if (groups.isEmpty()) error("没有选中任何要备份的项目")
                val s = repo.store
                val o = JSONObject()
                o.put("app", "leaplite")
                o.put("kind", "settings")
                o.put("version", 1)
                o.put("exportedAt", System.currentTimeMillis())
                o.put("groups", groups.joinToString(","))
                if ("look" in groups) {
                    o.put("themeMode", s.themeMode)
                    o.put("palette", s.palette)
                    o.put("iconFollowPalette", s.iconFollowPalette)
                }
                if ("quick" in groups) {
                    o.put("quickActions", s.quickActions)
                }
                if ("ledger" in groups) {
                    o.put("packKwh", s.packKwh)
                    o.put("priceYuan", s.priceYuan)
                }
                if ("poll" in groups) {
                    o.put("pollSec", s.pollSec)
                    o.put("awayDelaySec", s.awayDelaySec)
                }
                if ("display" in groups) {
                    o.put("tireUnitKpa", s.tireUnitKpa)
                    o.put("preferDynamicRange", s.preferDynamicRange)
                    o.put("mapPreference", s.mapPreference)
                    o.put("city", s.city)
                    o.put("autoCheckUpdate", s.autoCheckUpdate)
                }
                if ("confirm" in groups) {
                    o.put("unlockConfirm", s.unlockConfirm)
                    o.put("trunkConfirm", s.trunkConfirm)
                    o.put("windowConfirm", s.windowConfirm)
                    o.put("chargerConfirm", s.chargerConfirm)
                    o.put("widgetConfirm", s.widgetConfirm)
                    o.put("tileConfirm", s.tileConfirm)
                }

                val dir = java.io.File(ctx.cacheDir, "export").apply { mkdirs() }
                val stamp = LocalDateTime.now()
                    .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
                val f = java.io.File(dir, "轻驭设置-$stamp.json")
                f.writeText(o.toString(2), Charsets.UTF_8)
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "轻驭设置备份")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(
                    Intent.createChooser(send, "导出设置").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                f.name
            }.onSuccess { name ->
                say("已生成 $name")
                op("io", "导出设置备份", 1, name)
            }.onFailure {
                fail("导出失败：${it.message ?: "未知原因"}")
                op("io", "导出设置备份", 0, it.message)
            }
        }
    }

    /** 只认本应用导出的设置备份；缺哪个键就跳过哪个，不整包作废。 */
    fun import(text: String) {
        scope.launch {
            runCatching { applyJson(text) }
                .onSuccess { n ->
                    onImported()
                    say("已恢复 $n 项设置")
                    op("io", "导入设置备份", 1, "$n 项")
                }
                .onFailure {
                    fail("设置备份读不了：${it.message ?: "不是轻驭设置备份"}")
                    op("io", "导入设置备份", 0, it.message)
                }
        }
    }

    private fun applyJson(text: String): Int {
        val o = JSONObject(text)
        require(o.optString("app") == "leaplite" && o.optString("kind") == "settings") {
            "不是轻驭设置备份文件"
        }
        val s = repo.store
        var n = 0
        fun flag(key: String, set: (Boolean) -> Unit) {
            if (o.has(key)) { set(o.optBoolean(key)); n++ }
        }
        fun num(key: String, set: (Double) -> Unit) {
            if (o.has(key)) { set(o.optDouble(key)); n++ }
        }
        fun int(key: String, set: (Int) -> Unit) {
            if (o.has(key)) { set(o.optInt(key)); n++ }
        }
        fun str(key: String, set: (String) -> Unit) {
            if (o.has(key)) { set(o.optString(key)); n++ }
        }

        int("themeMode") { s.themeMode = it.coerceIn(0, 2) }
        int("palette") { s.palette = it }
        flag("iconFollowPalette") { s.iconFollowPalette = it }
        str("quickActions") { if (it.isNotBlank()) s.quickActions = it }
        num("packKwh") { if (it > 10.0) s.packKwh = it }
        num("priceYuan") { if (it >= 0.0) s.priceYuan = it }
        int("pollSec") { if (it >= 20) s.pollSec = it }
        int("awayDelaySec") { if (it >= 0) s.awayDelaySec = it }
        flag("tireUnitKpa") { s.tireUnitKpa = it }
        flag("preferDynamicRange") { s.preferDynamicRange = it }
        str("mapPreference") { if (it in setOf("auto", "amap", "geo")) s.mapPreference = it }
        str("city") { s.city = it.trim().take(12) }
        flag("autoCheckUpdate") { s.autoCheckUpdate = it }
        flag("unlockConfirm") { s.unlockConfirm = it }
        flag("trunkConfirm") { s.trunkConfirm = it }
        flag("windowConfirm") { s.windowConfirm = it }
        flag("chargerConfirm") { s.chargerConfirm = it }
        flag("widgetConfirm") { s.widgetConfirm = it }
        flag("tileConfirm") { s.tileConfirm = it }
        return n
    }
}

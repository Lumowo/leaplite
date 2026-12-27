package cn.imartin.leaplite.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/** GitHub Release 在线检查更新与 APK 下载安装。 */
object UpdateChecker {
    const val RELEASES_PAGE = "https://github.com/Lumowo/leaplite/releases"
    const val PROJECT_PAGE = "https://github.com/Lumowo/leaplite"
    const val CHANGELOG_PAGE = "https://github.com/Lumowo/leaplite/blob/main/CHANGELOG.md"
    const val LICENSE_PAGE = "https://www.gnu.org/licenses/gpl-3.0.html"
    private const val LATEST_API = "https://api.github.com/repos/Lumowo/leaplite/releases/latest"

    data class ReleaseInfo(
        val tag: String,
        val versionName: String,
        val notes: String,
        val pageUrl: String,
        val apkUrl: String?,
        val apkSize: Long,
        val publishedAt: String = ""
    )

    private val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun currentVersion(ctx: Context): Pair<String, Int> = runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val vn = pi.versionName ?: ""
        val vc = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
        vn to vc
    }.getOrDefault("" to 0)

    suspend fun checkLatest(): ReleaseInfo = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(LATEST_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "LeapLite-Update")
            .build()
        val body = apiClient.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(
                    when (resp.code) {
                        404 -> "GitHub 上还没有正式 Release"
                        403, 429 -> "GitHub 访问限流（HTTP ${resp.code}），稍后再试或用浏览器下载"
                        else -> "无法连接 GitHub（HTTP ${resp.code}），请检查网络或改用浏览器打开"
                    }
                )
            }
            text
        }
        val o = JSONObject(body)
        val tag = o.optString("tag_name", "")
        val vn = tag.removePrefix("v").removePrefix("V").trim()
        if (vn.isEmpty()) throw IllegalStateException("Release 里没有识别到版本号")
        val arr = o.optJSONArray("assets")
        var apkUrl: String? = null
        var apkSize = 0L
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val name = a.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    val url = a.optString("browser_download_url", "")
                    if (url.isNotEmpty()) {
                        apkUrl = url
                        apkSize = a.optLong("size", 0L)
                        break
                    }
                }
            }
        }
        ReleaseInfo(
            tag = tag,
            versionName = vn,
            notes = o.optString("body", "").take(900),
            pageUrl = o.optString("html_url", "").ifBlank { RELEASES_PAGE },
            apkUrl = apkUrl,
            apkSize = apkSize,
            publishedAt = o.optString("published_at", "")
        )
    }

    /** 按数字段比较版本：remote > local 才算有新版本。 */
    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val n = maxOf(r.size, l.size)
        for (i in 0 until n) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    fun localApkFile(ctx: Context, versionName: String): File =
        File(File(ctx.cacheDir, "update"), "LeapLite-$versionName.apk")

    fun hasLocalApk(ctx: Context, versionName: String): Boolean {
        val f = localApkFile(ctx, versionName)
        return f.isFile && f.length() > 100_000L
    }

    suspend fun download(
        ctx: Context,
        info: ReleaseInfo,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val url = info.apkUrl ?: throw IllegalStateException("这个 Release 没有上传 APK 附件，请改用浏览器下载")
        val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
        val target = localApkFile(ctx, info.versionName)
        // 已经完整下载过同一个版本且大小一致就直接复用
        if (info.apkSize > 0L && target.isFile && target.length() == info.apkSize) {
            onProgress(100)
            return@withContext target
        }
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name != target.name) runCatching { f.delete() }
        }
        val tmp = File(dir, target.name + ".part")
        if (tmp.exists()) runCatching { tmp.delete() }

        val req = Request.Builder().url(url).header("User-Agent", "LeapLite-Update").build()
        downloadClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("APK 下载失败（HTTP ${resp.code}）")
            val body = resp.body ?: throw IllegalStateException("下载响应为空")
            val total = if (info.apkSize > 0L) info.apkSize else body.contentLength()
            var lastPct = -1
            FileOutputStream(tmp).use { out ->
                val input = body.byteStream()
                val buf = ByteArray(64 * 1024)
                var written = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    written += n
                    if (total > 0L) {
                        val pct = ((written * 100L) / total).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
                out.flush()
                if (written < 100_000L) throw IllegalStateException("下载的文件太小，可能不是有效的安装包")
            }
        }
        // 校验 ZIP/APK 文件头，避免把 GitHub 的登录/错误 HTML 页当成 APK
        tmp.inputStream().use { input ->
            val h = ByteArray(2)
            if (input.read(h) < 2 || h[0] != 'P'.code.toByte() || h[1] != 'K'.code.toByte()) {
                runCatching { tmp.delete() }
                throw IllegalStateException("下载内容不是有效的安装包（可能被网络劫持或返回了网页）")
            }
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) throw IllegalStateException("保存安装包失败，请清理存储空间后重试")
        onProgress(100)
        target
    }

    /** 调起系统安装器；若缺“安装未知来源应用”权限，则跳系统授权页并返回 false。 */
    fun install(ctx: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            openUnknownSourcesSettings(ctx)
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(i)
        return true
    }

    fun openUnknownSourcesSettings(ctx: Context) {
        runCatching {
            val i = if (Build.VERSION.SDK_INT >= 26) {
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
            } else {
                Intent(android.provider.Settings.ACTION_SETTINGS)
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        }
    }

    fun openUrl(ctx: Context, url: String): Boolean = runCatching {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        true
    }.getOrDefault(false)
}

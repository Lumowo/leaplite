package cn.imartin.leaplite.vm

import android.app.Application
import cn.imartin.leaplite.data.UpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 应用更新：查新版本、下载安装包、调起安装器、打开发布页。
 *
 * 从 MainViewModel 里整簇搬出来——它只碰 UpdateChecker 和三个界面状态字段
 * （updateChecking / updateDownloading / updateProgress / updateStatus / latestRelease），
 * 不参与车控，也不改动车况数据，是这一段里最独立的一块。
 * 对外入口仍是 MainViewModel 上的同名方法，UI 层无需改动。
 */
internal class UpdateCenter(
    private val ctx: Application,
    private val state: MutableStateFlow<Ui>,
    private val scope: CoroutineScope,
    private val note: (String) -> Unit,
    private val say: (String) -> Unit,
    private val fail: (String) -> Unit
) {

    fun check(manual: Boolean = true) {
        val cur = state.value
        if (cur.updateChecking || cur.updateDownloading) return
        state.update {
            it.copy(updateChecking = true, updateStatus = if (manual) "正在连接 GitHub…" else it.updateStatus)
        }
        scope.launch {
            try {
                val info = UpdateChecker.checkLatest()
                val (localV, _) = UpdateChecker.currentVersion(ctx)
                if (UpdateChecker.isNewer(info.versionName, localV)) {
                    state.update {
                        it.copy(
                            updateChecking = false,
                            latestRelease = info,
                            updateStatus = "发现新版本 ${info.versionName}（当前 $localV）",
                            updateHasApk = UpdateChecker.hasLocalApk(ctx, info.versionName)
                        )
                    }
                    if (manual) note("发现新版本 ${info.versionName}，可点「下载更新」")
                } else {
                    state.update {
                        it.copy(
                            updateChecking = false,
                            latestRelease = null,
                            updateHasApk = false,
                            updateStatus = "当前已是最新版本（$localV）"
                        )
                    }
                    if (manual) note("当前已是最新版本（$localV）")
                }
            } catch (e: Exception) {
                val msg = e.message ?: "检查更新失败，请检查网络"
                state.update { it.copy(updateChecking = false, updateStatus = msg) }
                if (manual) fail(msg)
            }
        }
    }

    fun downloadOrInstall() {
        val info = state.value.latestRelease ?: return
        if (state.value.updateDownloading) return

        fun tryInstall(): Boolean {
            val file = UpdateChecker.localApkFile(ctx, info.versionName)
            return runCatching { UpdateChecker.install(ctx, file) }.getOrElse { e ->
                fail("无法打开安装器：" + (e.message ?: "未知错误"))
                false
            }
        }

        if (state.value.updateHasApk || UpdateChecker.hasLocalApk(ctx, info.versionName)) {
            state.update { it.copy(updateHasApk = true) }
            val started = tryInstall()
            say(if (started) "已调起系统安装器" else "请先在系统页面允许「安装未知来源应用」，再回来点一次安装")
            return
        }

        state.update {
            it.copy(updateDownloading = true, updateProgress = 0, updateStatus = "正在下载 ${info.versionName}…")
        }
        scope.launch {
            try {
                UpdateChecker.download(ctx, info) { pct ->
                    state.update { s -> if (s.updateDownloading) s.copy(updateProgress = pct) else s }
                }
                state.update {
                    it.copy(
                        updateDownloading = false,
                        updateHasApk = true,
                        updateProgress = 100,
                        updateStatus = "安装包已下载完成"
                    )
                }
                val started = tryInstall()
                say(if (started) "下载完成，请在安装器里确认安装" else "下载完成。请先允许「安装未知来源应用」，再回来点「安装已下载包」")
            } catch (e: Exception) {
                val msg = "下载失败：" + (e.message ?: "网络中断") + "（可改用浏览器下载）"
                state.update { it.copy(updateDownloading = false, updateStatus = msg) }
                fail(msg)
            }
        }
    }

    fun openReleasePage(url: String? = null) {
        val target = url ?: state.value.latestRelease?.pageUrl ?: UpdateChecker.RELEASES_PAGE
        if (!UpdateChecker.openUrl(ctx, target)) note("手机里没有能打开网页的浏览器")
    }

    fun openUrl(url: String) {
        if (!UpdateChecker.openUrl(ctx, url)) note("手机里没有能打开网页的浏览器")
    }
}

package cn.imartin.leaplite.vm

import java.util.Locale

/*
 * 提示、诊断与登录态文案：全部是无状态纯函数。
 * 从 MainViewModel 里搬出来只为让它只操心状态流转；这里不许碰 _st、repo 和 Android 上下文。
 */

/** 最近错误留本机 20 条，一行一条，空行丢掉。 */
internal fun parseRecentErrors(s: String): List<String> =
    s.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.take(20)

/**
 * 把云端鉴权失败翻译成用户能动手的话。
 * 单机版最常见的坑：与官方 App 顶号——只补一句提示，原始信息仍完整保留。
 */
internal fun friendlyAuthMessage(raw: String): String {
    val low = raw.lowercase(Locale.CHINA)
    val kicked = raw.contains("顶下线") || raw.contains("挤下线") || raw.contains("重新登录") ||
        raw.contains("登录已失效") || raw.contains("登录已过期") || raw.contains("登录凭证失效") ||
        (low.contains("token") && (low.contains("invalid") || low.contains("expire")))
    return if (kicked && !raw.contains("副账号")) {
        "$raw（若与官方 App 互相顶号，可在官方 App 把车共享给副账号后登录副账号）"
    } else raw
}

/** 网络抖动、车机休眠这类错误不算"真失败"：重试有意义，不用弹满屏红字。 */
internal fun isTransientStateError(e: Throwable?): Boolean {
    if (e == null) return false
    if (e is java.io.IOException) return true
    val message = e.message.orEmpty()
    return message.contains("30235") ||
        listOf(
            "超时", "网络", "连接", "无法连接", "无响应", "未响应",
            "不在线", "离线", "休眠", "timeout", "connect", "network",
            "unreachable", "502", "503", "504"
        ).any { message.contains(it, ignoreCase = true) }
}

/** 上次续期是谁干的、什么时候。 */
internal fun renewTextOf(at: Long, by: String): String {
    if (at <= 0L) return "还没有续期过"
    val who = when (by) {
        "manual" -> "手动"
        "watch" -> "后台值守"
        else -> "自动"
    }
    return "${hhmmOf(at)} · $who"
}

/** 剩余有效期文案，-1 表示没登录。 */
internal fun tokenLeftTextOf(at: Long, loggedIn: Boolean, now: Long = System.currentTimeMillis()): String {
    if (!loggedIn) return "未登录"
    if (at <= 0L) return "待首次续期"
    val left = at + 6 * 60 * 60_000L - now
    if (left <= 0L) return "已过期"
    val h = left / 3_600_000L
    val m = left % 3_600_000L / 60_000L
    return if (h > 0) "约剩 $h 小时 $m 分" else "约剩 $m 分钟"
}

/** 诊断信息里用的 HH:mm；原本借的是 ui 包里那个，vm 不该反向依赖 ui，所以自带一份。 */
private fun hhmmOf(ts: Long): String =
    java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(java.util.Date(ts))

/**
 * 「复制诊断信息」的正文：不含手机号、token 和完整 VIN。
 * 设备与版本由调用方传进来，这里只负责拼。
 */
internal fun buildDiagText(
    versionName: String,
    versionCode: Int,
    buildTime: String,
    device: String,
    carCode: String,
    loggedIn: Boolean,
    recentErrors: List<String>
): String = buildString {
    appendLine("轻驭 v$versionName (code $versionCode) · 构建 $buildTime")
    appendLine("设备：$device")
    appendLine("车型：$carCode · 登录态：${if (loggedIn) "已登录" else "未登录"}")
    if (recentErrors.isNotEmpty()) {
        appendLine("最近错误：")
        recentErrors.forEach { appendLine("  $it") }
    } else {
        appendLine("最近错误：本次会话暂无记录")
    }
}

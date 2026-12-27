package cn.imartin.leaplite.ui

import android.content.Context
import android.view.Gravity
import android.widget.Toast

/**
 * 全站统一的结果轻提示。
 *
 * 固定显示在屏幕顶部（状态栏下方 12dp），与 App 内那条结果提示条同一位置：
 * 底部有悬浮导航胶囊，提示放底部会被胶囊和拇指挡住。
 * 系统 Toast 默认落在底部，所以这里必须显式指定顶部居中。
 */
fun tip(ctx: Context, text: String, long: Boolean = false) {
    runCatching {
        val msg = Toast.makeText(ctx, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT)
        val density = ctx.resources.displayMetrics.density
        val statusBar = runCatching {
            val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0
        }.getOrDefault(0)
        msg.setGravity(
            Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            0,
            statusBar + (12 * density).toInt()
        )
        msg.show()
    }
}

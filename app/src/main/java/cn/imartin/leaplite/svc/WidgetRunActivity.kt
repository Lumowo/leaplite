package cn.imartin.leaplite.svc

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

/**
 * 桌面小组件按下后先拉起的透明页，兼做屏幕顶部的结果提示条。
 *
 * 两件事：
 * 1. 小组件的点击是后台广播，不少国产系统会掐掉后台进程的联网，指令还没发出去就「网络不通」。
 *    用这个看不见的页面把 App 短暂顶到前台，指令发完再关掉。
 * 2. 系统自带的短提示固定在屏幕底部，挪不动；这里在结果出来时把窗口缩成顶部一个小黑条，
 *    显示两秒多后自动消失。窗口只有黑条那么大，不挡桌面上的其它点击。
 */
class WidgetRunActivity : Activity() {

    companion object {
        /** 还在跑的指令数：连按几个按钮时，最后一个跑完才关门 */
        private var running = 0

        /** 结果条停留多久 */
        private const val SHOW_MS = 2_400L
    }

    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 发送期间窗口缩成一个点：看不见，也不挡桌面
        shrink()
        run(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        run(intent)
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun run(i: Intent?) {
        val action = i?.action
        if (action == null || !WidgetProvider.isCommand(action)) {
            finishQuietly()
            return
        }
        running++
        val app = applicationContext
        // 用进程级作用域跑：页面被系统收掉也不打断正在下发的指令
        WidgetProvider.launch(app, action) { text ->
            running--
            text?.let { showResult(it) }
            if (running <= 0) main.postDelayed({ finishQuietly() }, SHOW_MS)
        }
    }

    /** 在屏幕顶部正中显示一个小黑条 */
    private fun showResult(text: String) {
        val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }
        val pill = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(0xE6222226.toInt())
            }
        }
        val root = FrameLayout(this).apply {
            addView(
                pill,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL
                )
            )
        }
        setContentView(root)
        window.attributes = window.attributes.apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            val sb = resources.getIdentifier("status_bar_height", "dimen", "android")
            y = (if (sb > 0) resources.getDimensionPixelSize(sb) else dp(24)) + dp(12)
        }
    }

    /** 发送期间把窗口缩成一个点 */
    private fun shrink() {
        window.setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        window.setLayout(1, 1)
    }

    private fun finishQuietly() {
        runCatching {
            finish()
            overridePendingTransition(0, 0)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // 正在发送时按返回键：不关门也不打断，发完自动关；否则指令会被拦腰截断
    }
}

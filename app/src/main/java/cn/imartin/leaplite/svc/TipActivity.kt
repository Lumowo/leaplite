package cn.imartin.leaplite.svc

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

/**
 * 屏幕顶部的结果胶囊，全站唯一的瞬时提示窗口。
 *
 * 为什么不用系统短提示：系统 Toast 默认落在屏幕底部，`setGravity` 在多数国产系统上
 * 会被 ROM 覆盖掉，实测 iQOO/OriginOS 压不住，所以底部提示挪不上来。
 * 这里改成和小组件结果条同一套做法——用透明的极小窗口在顶部正中画一条黑胶囊，
 * 停留两三秒后自己关掉，位置在任何 ROM 上都由我们自己决定。
 *
 * 磁贴、桌面小组件、App 内弹窗的提示都走这里（统一出口见 ui/Tip.kt 的 tip()）。
 */
class TipActivity : Activity() {

    companion object {
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_MS = "ms"

        /** 胶囊默认停留时长，与小组件结果条一致 */
        private const val SHOW_MS = 2_400L

        /** 从任意上下文弹一条顶部胶囊；拉起失败不影响主流程。 */
        fun show(ctx: Context, text: String, ms: Long = SHOW_MS) {
            runCatching {
                ctx.startActivity(
                    Intent(ctx, TipActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        .putExtra(EXTRA_TEXT, text)
                        .putExtra(EXTRA_MS, ms)
                )
            }
        }
    }

    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = intent
        render(i?.getStringExtra(EXTRA_TEXT).orEmpty())
        scheduleDismiss(i?.getLongExtra(EXTRA_MS, SHOW_MS) ?: SHOW_MS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 连点时复用同一个窗口，只换文字，不闪第二下
        render(intent.getStringExtra(EXTRA_TEXT).orEmpty())
        scheduleDismiss(intent.getLongExtra(EXTRA_MS, SHOW_MS))
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun render(text: String) {
        // 浮条是深底浅字，取当前配色所属中性族的舞台色，换配色时黑条也跟着偏一点
        val store = cn.imartin.leaplite.data.Repo.get(applicationContext).store
        val neutral = cn.imartin.leaplite.ui.Neutrals.of(
            cn.imartin.leaplite.ui.Palettes.of(store.palette).family, true
        )
        val pill = TextView(this).apply {
            this.text = text
            setTextColor(neutral.onStage.toInt())
            textSize = 14f
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(neutral.stage.toInt())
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

    private fun scheduleDismiss(ms: Long) {
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ finishQuietly() }, ms)
    }

    private fun finishQuietly() {
        runCatching {
            finish()
            overridePendingTransition(0, 0)
        }
    }
}

package cn.imartin.leaplite.svc

import android.app.Activity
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
    private var confirmShowing = false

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
        if (confirmShowing) return
        val store = cn.imartin.leaplite.data.Repo.get(applicationContext).store
        // 小组件防误触：解锁车门、从关闭状态打开后备箱前先在桌面弹确认卡
        val needConfirm = store.widgetConfirm && (
            action == WidgetProvider.A_UNLOCK ||
                (action == WidgetProvider.A_TRUNK && !store.wTrunk)
            )
        if (needConfirm) {
            showConfirm(action)
            return
        }
        execute(action)
    }

    private fun execute(action: String) {
        running++
        val app = applicationContext
        // 用进程级作用域跑：页面被系统收掉也不打断正在下发的指令
        WidgetProvider.launch(app, action) { text ->
            running--
            text?.let { showResult(it) }
            if (running <= 0) main.postDelayed({ finishQuietly() }, SHOW_MS)
        }
    }

    private fun showConfirm(action: String) {
        confirmShowing = true
        val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }
        val title = if (action == WidgetProvider.A_UNLOCK) "解锁车门？" else "打开后备箱？"
        val body = if (action == WidgetProvider.A_UNLOCK) {
            "车辆解锁后可直接拉门进入，请确认车辆在你的视线或可控范围内。"
        } else {
            "后备箱即将开启，请确认车尾附近没有人和障碍物。"
        }
        val okLabel = if (action == WidgetProvider.A_UNLOCK) "确认解锁" else "确认打开"

        fun roundBg(color: Int, radius: Int) = GradientDrawable().apply {
            cornerRadius = dp(radius).toFloat()
            setColor(color)
        }

        // 确认卡是固定的白卡（不跟深色模式变），所以这里取白天的强调色：深色配白字永远读得清。
        // 之前写死过棕色，换主题后这张卡会成为唯一的棕色残留。
        // 卡片里的灰度也走 Neutrals 的白天值，和 App 内同族的中性色对齐，不再各写一份字面量。
        val store = cn.imartin.leaplite.data.Repo.get(applicationContext).store
        val spec = cn.imartin.leaplite.ui.Palettes.of(store.palette)
        val accentOnCard = spec.dayAccent.toInt()
        val neutral = cn.imartin.leaplite.ui.Neutrals.of(spec.family, false)

        val card = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            background = roundBg(neutral.card.toInt(), 22)
            setPadding(dp(20), dp(20), dp(20), dp(18))
            addView(
                TextView(this@WidgetRunActivity).apply {
                    text = title
                    setTextColor(neutral.ink.toInt())
                    textSize = 17f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
            )
            addView(
                TextView(this@WidgetRunActivity).apply {
                    text = body
                    setTextColor(neutral.ink2.toInt())
                    textSize = 13f
                    setLineSpacing(dp(3).toFloat(), 1.0f)
                },
                android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            )
            val row = android.widget.LinearLayout(this@WidgetRunActivity).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
            }
            val cancel = TextView(this@WidgetRunActivity).apply {
                text = "取消"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(neutral.ink2.toInt())
                background = roundBg(neutral.trackBg.toInt(), 12)
                setOnClickListener { dismissConfirm() }
            }
            val ok = TextView(this@WidgetRunActivity).apply {
                text = okLabel
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(spec.dayOnAccent.toInt())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = roundBg(accentOnCard, 12)
                setOnClickListener {
                    confirmShowing = false
                    shrink()
                    execute(action)
                }
            }
            val lp = android.widget.LinearLayout.LayoutParams(
                0,
                dp(44),
                1f
            )
            row.addView(cancel, lp)
            row.addView(
                ok,
                android.widget.LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(10) }
            )
            addView(row, android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(0x66000000.toInt())
            addView(
                card,
                FrameLayout.LayoutParams(
                    minOf((resources.displayMetrics.widthPixels - dp(48)), dp(320)),
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }
        setContentView(root)
        window.attributes = window.attributes.apply {
            gravity = Gravity.CENTER
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            alpha = 1f
            dimAmount = 0f
        }
    }

    private fun dismissConfirm() {
        confirmShowing = false
        finishQuietly()
    }

    /** 在屏幕顶部正中显示一个小黑条 */
    private fun showResult(text: String) {
        val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }
        // 和 TipActivity 的浮条同一套取值：深底浅字，颜色跟当前配色的中性族走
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
        if (confirmShowing) {
            dismissConfirm()
            return
        }
        // 正在发送时按返回键：不关门也不打断，发完自动关；否则指令会被拦腰截断
    }
}

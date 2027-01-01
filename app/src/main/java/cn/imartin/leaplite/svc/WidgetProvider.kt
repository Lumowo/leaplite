package cn.imartin.leaplite.svc

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import cn.imartin.leaplite.MainActivity
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.ui.agoText
import cn.imartin.leaplite.ui.Neutrals
import cn.imartin.leaplite.ui.Palettes
import cn.imartin.leaplite.ui.resolveDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WidgetUpdate {
    fun push(ctx: Context) {
        runCatching {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, WidgetProvider::class.java))
            ids.forEach { WidgetProvider.render(ctx, mgr, it) }
        }
    }
}

/**
 * 桌面小组件：读本地缓存渲染，六个按钮直接下发指令，不需要先开 App。
 * 明暗两套布局：App 外观设"跟随系统"时随系统切（进程内监听系统深色变化，另有半小时兜底刷新），
 * 手动选了白天/黑夜时以手动为准。
 */
class WidgetProvider : AppWidgetProvider() {

    companion object {
        const val A_LOCK = "cn.imartin.leaplite.WIDGET_LOCK"
        const val A_UNLOCK = "cn.imartin.leaplite.WIDGET_UNLOCK"
        const val A_FIND = "cn.imartin.leaplite.WIDGET_FIND"
        const val A_WIN = "cn.imartin.leaplite.WIDGET_WIN"
        const val A_TRUNK = "cn.imartin.leaplite.WIDGET_TRUNK"
        const val A_REFRESH = "cn.imartin.leaplite.WIDGET_REFRESH"

        private val ALL = listOf(A_LOCK, A_UNLOCK, A_FIND, A_WIN, A_TRUNK, A_REFRESH)

        /** 回执照显示多久：过了这段时间那行字退回更新时间 */
        private const val MSG_MS = 10_000L

        fun isCommand(action: String) = action in ALL

        /**
         * 由 WidgetRunActivity 调用：发指令、写回执和记录，跑完后把结果文案交回主线程，
         * 由透明页在屏幕顶部显示，再关门。
         * 用进程级作用域而不是广播的 goAsync：广播只给十来秒，串几个请求不够用。
         */
        fun launch(ctx: Context, action: String, onDone: (text: String?) -> Unit) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                var text: String? = null
                try {
                    text = run(ctx, action)
                } catch (e: Exception) {
                    // 连 run 自己都挂了（取仓库、发通知都可能抛），也得留一句话，不能算点过
                    text = "没成功·" + shortWhy(e.message ?: "未知原因")
                    Notifier.alert(ctx, "小组件出错", e.message ?: "未知原因")
                } finally {
                    WidgetUpdate.push(ctx)
                    val out = text
                    withContext(Dispatchers.Main) { onDone(out) }
                    // 回执那行字会过期，隔一会儿再画一次，让它自己退回更新时间
                    delay(MSG_MS + 1_000L)
                    WidgetUpdate.push(ctx)
                }
            }
        }

        fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val repo = Repo.get(ctx)
            val store = repo.store
            val dark = resolveDark(ctx, store.themeMode)
            val v = RemoteViews(
                ctx.packageName,
                if (dark) R.layout.widget_dark else R.layout.widget
            )
            v.setTextViewText(R.id.w_car, carTag(repo))
            v.setTextViewText(R.id.w_soc, if (store.wSoc < 0) "--" else store.wSoc.toString())
            // 桌面件是 RemoteViews，走不了 Compose 的 D 令牌：强调色、语义色和灰度都按当前配色在代码里补一份。
            // 中性色取自 Neutrals（和 App 内同一张表），改族时两边一起变。
            val spec = Palettes.of(store.palette)
            val neutral = Neutrals.of(spec.family, dark)
            val accentInt = (if (dark) spec.nightAccent else spec.dayAccent).toInt()
            val warnInt = (if (dark) spec.nightWarn else spec.dayWarn).toInt()
            val dangerInt = (if (dark) spec.nightDanger else spec.dayDanger).toInt()
            val inkInt = neutral.ink.toInt()
            val ink2Int = neutral.ink2.toInt()
            // 电量掉到 20% 以下直接染警示色：桌面上扫一眼就知道该充了，不用读数字
            v.setTextColor(R.id.w_soc, if (store.wSoc in 0..20) warnInt else inkInt)
            v.setTextColor(R.id.w_pct, ink2Int)
            // 状态只用图标表达：门锁看形状（闭上/开上），车窗和充电只在有情况时出现
            v.setImageViewResource(
                R.id.w_st_lock,
                if (store.wLocked) lockIcon(dark) else unlockIcon(dark)
            )
            v.setViewVisibility(R.id.w_st_win, if (store.wWindows > 0) View.VISIBLE else View.GONE)
            if (store.wWindows > 0) v.setImageViewResource(R.id.w_st_win, windowIcon(dark))
            v.setViewVisibility(R.id.w_st_bolt, if (store.wCharging) View.VISIBLE else View.GONE)
            if (store.wCharging) v.setImageViewResource(R.id.w_st_bolt, boltIcon(dark))
            // 时间那格是全件唯一的新鲜度线索，按用处排优先级：
            // 刚按过按钮 → 回执；正在充电 → 当前功率；其余 → 多久以前读的车况。
            // 以前只写 HH:mm，读到 11:26 的数据下午三点还写着 11:26，等于谎报新鲜。
            val now = System.currentTimeMillis()
            val flash = store.wMsg.isNotEmpty() && now - store.wMsgAt < MSG_MS
            // 六个格子统一用中性格子底，图标和标签全部走强调色，不再让"上锁"单独占一块实心深色：
            // 一处深、五处浅，桌面那一片看着是乱的，也和 App 内"浅底 + 彩色字"的按钮对不上。
            v.setTextColor(R.id.w_car, accentInt)
            ACTION_LABELS.forEach { v.setTextColor(it, accentInt) }
            // setColorFilter 是 RemoteViews 里给位图换色的标准做法。极少数机器上若被拦，
            // 就退回布局里写死的墨色/浅色图标——宁可颜色不跟随，也不能让整个小组件渲染不出来。
            runCatching {
                ACTION_ICONS.forEach { v.setInt(it, "setColorFilter", accentInt) }
            }
            val age = if (store.wUpdated > 0) now - store.wUpdated else -1L
            val timeText: String
            val timeColor: Int
            when {
                flash -> {
                    timeText = store.wMsg
                    timeColor = if (store.wMsgBad) dangerInt else accentInt
                }
                store.wCharging && store.wKw > 0f -> {
                    timeText = String.format(Locale.CHINA, "充电 %.1f kW", store.wKw)
                    timeColor = accentInt
                }
                store.wUpdated <= 0 -> {
                    timeText = "—"
                    timeColor = ink2Int
                }
                // 5 分钟内就报时刻，再早一律说"多久前"，一小时以上转警示色
                age < 5 * 60_000L -> {
                    timeText = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(store.wUpdated))
                    timeColor = ink2Int
                }
                else -> {
                    timeText = agoText(age)
                    timeColor = if (age >= 60 * 60_000L) warnInt else ink2Int
                }
            }
            v.setTextViewText(R.id.w_time, timeText)
            v.setTextColor(R.id.w_time, timeColor)
            v.setOnClickPendingIntent(R.id.w_lock, command(ctx, A_LOCK, 11))
            v.setOnClickPendingIntent(R.id.w_unlock, command(ctx, A_UNLOCK, 12))
            v.setOnClickPendingIntent(R.id.w_find, command(ctx, A_FIND, 13))
            v.setOnClickPendingIntent(R.id.w_win, command(ctx, A_WIN, 14))
            v.setOnClickPendingIntent(R.id.w_trunk, command(ctx, A_TRUNK, 15))
            v.setOnClickPendingIntent(R.id.w_refresh, command(ctx, A_REFRESH, 16))
            v.setOnClickPendingIntent(R.id.w_soc, open(ctx, 21))
            v.setOnClickPendingIntent(R.id.w_car, open(ctx, 23))
            // 刚按过且没成功：点那行字直接进操作记录看原因；其余时候照旧进首页
            v.setOnClickPendingIntent(
                R.id.w_time,
                if (flash && store.wMsgBad) open(ctx, 22, "ops") else open(ctx, 22)
            )
            mgr.updateAppWidget(id, v)
        }

        /**
         * 表头的车型标签：跟首页同一套 CarModel 规则，换车后自动变 C11 / B10 之类。
         * 只显示 2~4 个字符，避免挤掉电量。
         */
        private fun carTag(repo: Repo): String =
            cn.imartin.leaplite.data.CarModel.code(repo.s.carType, repo.s.carName)

        // 图标是画好的 PNG，深浅底各一套：浅底用墨色，深底用亮色
        private fun lockIcon(dark: Boolean) =
            if (dark) R.drawable.ic_w_lock_lt else R.drawable.ic_w_lock_ink

        private fun unlockIcon(dark: Boolean) =
            if (dark) R.drawable.ic_w_unlock_lt else R.drawable.ic_w_unlock_ink

        private fun windowIcon(dark: Boolean) =
            if (dark) R.drawable.ic_w_window_lt else R.drawable.ic_w_window_ink

        private fun boltIcon(dark: Boolean) =
            if (dark) R.drawable.ic_w_bolt_lt else R.drawable.ic_w_bolt_ink

        /** 六个动作格子的图标与标签，换配色时整组一起改色 */
        private val ACTION_ICONS = listOf(
            R.id.w_lock_ic, R.id.w_unlock_ic, R.id.w_find_ic,
            R.id.w_window_ic, R.id.w_trunk_ic, R.id.w_refresh_ic
        )
        private val ACTION_LABELS = listOf(
            R.id.w_lock_lb, R.id.w_unlock_lb, R.id.w_find_lb,
            R.id.w_win_lb, R.id.w_trunk_lb, R.id.w_refresh_lb
        )

        /**
         * 六个按钮不再走后台广播，而是拉起透明页 WidgetRunActivity 把 App 顶到前台再发指令：
         * 后台进程会被不少系统掐掉联网，指令根本发不出去。
         */
        private fun command(ctx: Context, action: String, code: Int): PendingIntent {
            val i = Intent(ctx, WidgetRunActivity::class.java)
                .setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            return PendingIntent.getActivity(
                ctx, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun open(ctx: Context, code: Int, route: String? = null): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (route != null) putExtra("route", route)
            }
            return PendingIntent.getActivity(
                ctx, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        /** 发指令并写回执。返回值是给顶部提示条显示的结果文案，null 表示连结果都没拿到。 */
        private suspend fun run(ctx: Context, action: String): String? {
            val repo = Repo.get(ctx)
            val store = repo.store
            val name = when (action) {
                A_LOCK -> "上锁"; A_UNLOCK -> "解锁"; A_FIND -> "寻车"; A_WIN -> "关窗"; A_TRUNK -> "后备箱"
                else -> "刷新"
            }
            val opLabel = "小组件·$name"
            // 刷新只是读车况，其余都是下发指令；记录页按这两类分色
            val opKind = if (action == A_REFRESH) "read" else "cmd"
            var result: String? = null
            // 桌面上没法弹对话框，就把回执写到那行时间上：按下去先「发送中…」，成了写结果，败了写「没成功」
            fun flash(text: String, bad: Boolean) {
                store.wMsg = text
                store.wMsgAt = System.currentTimeMillis()
                store.wMsgBad = bad
                WidgetUpdate.push(ctx)
                // 顶部提示条只报结果；失败带上动作名，成功文案本身就带动作
                if (text != "发送中…") result = if (bad) "$name：$text" else text
            }
            if (!repo.loggedIn() || !repo.hasPin()) {
                flash("先登录", true)
                Notifier.alert(ctx, "还不能车控", "先在 App 里登录并设置 4 位操作密码")
                Ledger.op(ctx, repo.vin(), opKind, opLabel, 0, "未登录或没设操作密码")
                return result
            }
            flash("发送中…", false)
            try {
                var done = ""
                when (action) {
                    A_LOCK -> done = repo.cmd(110, mapOf("value" to "lock"), "已上锁")
                    A_UNLOCK -> done = repo.cmd(110, mapOf("value" to "unlock"), "已解锁")
                    A_FIND -> done = repo.cmd(120, mapOf("value" to "true"), "已鸣笛寻车")
                    A_WIN -> done = repo.cmd(230, mapOf("value" to "0"), "车窗已全关")
                    // 尾门按键做成开/关切换：车端开着就关，关着就开
                    A_TRUNK -> {
                        val open = store.wTrunk
                        done = repo.cmd(
                            130,
                            mapOf("value" to if (open) "false" else "true"),
                            if (open) "后备箱已关闭" else "后备箱已打开"
                        )
                    }

                    else -> repo.state()
                }
                // 指令成功了但桌面缓存还是旧的，顺手读一遍真车况再重画
                if (action != A_REFRESH) runCatching { repo.state() }
                flash(done.ifEmpty { "已刷新" }, false)
                Ledger.op(ctx, repo.vin(), opKind, opLabel, 1, done.ifEmpty { "已刷新" })
            } catch (e: Exception) {
                // 小组件里弹不出对话框，失败必须落到通知和操作记录，不能装作没点过
                val why = e.message ?: "未知原因"
                flash("没成功·" + shortWhy(why), true)
                Ledger.op(ctx, repo.vin(), opKind, opLabel, 0, why)
                Notifier.alert(ctx, "车控没成功", "$opLabel：$why")
            }
            return result
        }

        /**
         * 把失败原因压成四五个字，小组件那行字只有十来个字的位置。
         * 完整原话在通知和操作记录里。
         */
        private fun shortWhy(why: String): String = when {
            why.contains("密码") -> "密码没过"
            why.contains("登录") || why.contains("token", true) -> "登录过期"
            why.contains("HTTP") -> "云端故障"
            why.contains("timeout", true) || why.contains("timed out", true) -> "网络超时"
            why.contains("connect", true) || why.contains("resolve host", true) ||
                why.contains("network", true) -> "网络不通"
            why.contains("车端") || why.contains("回执") -> "车端没响应"
            else -> why.take(6)
        }
    }

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, mgr, it) }
    }
}

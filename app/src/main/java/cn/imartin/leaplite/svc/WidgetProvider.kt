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
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.ui.resolveDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
            // 状态只用图标表达：门锁看形状（闭上/开上），车窗和充电只在有情况时出现
            v.setImageViewResource(
                R.id.w_st_lock,
                if (store.wLocked) lockIcon(dark) else unlockIcon(dark)
            )
            v.setViewVisibility(R.id.w_st_win, if (store.wWindows > 0) View.VISIBLE else View.GONE)
            if (store.wWindows > 0) v.setImageViewResource(R.id.w_st_win, windowIcon(dark))
            v.setViewVisibility(R.id.w_st_bolt, if (store.wCharging) View.VISIBLE else View.GONE)
            if (store.wCharging) v.setImageViewResource(R.id.w_st_bolt, boltIcon(dark))
            v.setTextViewText(
                R.id.w_time,
                if (store.wUpdated <= 0) "—" else SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(store.wUpdated))
            )
            v.setOnClickPendingIntent(R.id.w_lock, broadcast(ctx, A_LOCK, 11))
            v.setOnClickPendingIntent(R.id.w_unlock, broadcast(ctx, A_UNLOCK, 12))
            v.setOnClickPendingIntent(R.id.w_find, broadcast(ctx, A_FIND, 13))
            v.setOnClickPendingIntent(R.id.w_win, broadcast(ctx, A_WIN, 14))
            v.setOnClickPendingIntent(R.id.w_trunk, broadcast(ctx, A_TRUNK, 15))
            v.setOnClickPendingIntent(R.id.w_refresh, broadcast(ctx, A_REFRESH, 16))
            v.setOnClickPendingIntent(R.id.w_soc, open(ctx, 21))
            v.setOnClickPendingIntent(R.id.w_car, open(ctx, 23))
            v.setOnClickPendingIntent(R.id.w_time, open(ctx, 22))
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

        private fun broadcast(ctx: Context, action: String, code: Int): PendingIntent {
            val i = Intent(ctx, WidgetProvider::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                ctx, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun open(ctx: Context, code: Int): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                ctx, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private suspend fun run(ctx: Context, action: String) {
            val repo = Repo.get(ctx)
            if (!repo.loggedIn() || !repo.hasPin()) {
                Notifier.alert(ctx, "还不能车控", "先在 App 里登录并设置 4 位操作密码")
                return
            }
            try {
                when (action) {
                    A_LOCK -> repo.cmd(110, mapOf("value" to "lock"), "已上锁")
                    A_UNLOCK -> repo.cmd(110, mapOf("value" to "unlock"), "已解锁")
                    A_FIND -> repo.cmd(120, mapOf("value" to "true"), "已鸣笛寻车")
                    A_WIN -> repo.cmd(230, mapOf("value" to "0"), "车窗已全关")
                    // 尾门按键做成开/关切换：车端开着就关，关着就开
                    A_TRUNK -> {
                        val open = repo.store.wTrunk
                        repo.cmd(
                            130,
                            mapOf("value" to if (open) "false" else "true"),
                            if (open) "后备箱已关闭" else "后备箱已打开"
                        )
                    }

                    else -> repo.state()
                }
                // 指令成功了但桌面缓存还是旧的，顺手读一遍真车况再重画
                if (action != A_REFRESH) runCatching { repo.state() }
            } catch (e: Exception) {
                // 小组件里弹不出对话框，失败必须落到通知，不能装作没点过
                Notifier.alert(ctx, "车控没成功", e.message ?: "未知原因")
            }
        }
    }

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, mgr, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in ALL) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching { run(context, action) }
            } catch (e: Exception) {
                // 小组件不能弹错误，失败时保留上次缓存
            } finally {
                WidgetUpdate.push(context)
                pending.finish()
            }
        }
    }
}


package cn.imartin.leaplite.svc

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import cn.imartin.leaplite.data.Prep
import cn.imartin.leaplite.data.Repo

/**
 * 定时备车只排一个闹钟：取所有启用计划里最早的下一次时刻。
 * 用 setAndAllowWhileIdle 而不是精确闹钟，避免申请精确闹钟权限，
 * 代价是系统可能推迟几分钟——对备车场景够用。
 */
object PrepScheduler {

    private const val REQ = 8801

    private fun intent(ctx: Context): PendingIntent {
        val i = Intent(ctx, PrepReceiver::class.java).setAction(PrepReceiver.A_TICK)
        return PendingIntent.getBroadcast(
            ctx, REQ, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun reschedule(ctx: Context) {
        runCatching {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = intent(ctx)
            am.cancel(pi)
            val now = System.currentTimeMillis()
            val next = Repo.get(ctx).prep()
                .filter { it.enabled }
                .mapNotNull { Prep.nextRun(it, now) }
                .minOrNull() ?: return
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        }
    }
}

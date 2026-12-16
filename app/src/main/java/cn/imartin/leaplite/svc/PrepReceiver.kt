package cn.imartin.leaplite.svc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cn.imartin.leaplite.data.Prep
import cn.imartin.leaplite.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 定时备车的触发点：执行到点的计划，然后排下一次。 */
class PrepReceiver : BroadcastReceiver() {

    companion object {
        const val A_TICK = "cn.imartin.leaplite.PREP_TICK"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != A_TICK) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = Repo.get(app)
                if (!repo.loggedIn()) {
                    Notifier.alert(app, "定时备车没执行", "登录已失效，打开 App 重新登录后会自动排下一次")
                    return@launch
                }
                val now = System.currentTimeMillis()
                val day = Prep.dayKey(now)
                val due = repo.prep().filter { Prep.isDue(it, now) }
                due.forEach { p ->
                    // 先记「今天跑过」，即使失败也不在同一天反复重试
                    repo.markPrepRan(p.id, day)
                    runCatching { repo.runPrep(p) }
                        .onSuccess {
                            Notifier.alert(
                                app,
                                "定时备车已下发",
                                "${Prep.time(p)} · 空调 ${p.temp}℃" + if (p.heat > 0) " · 主驾加热 ${p.heat} 档" else ""
                            )
                        }
                        .onFailure { e ->
                            Notifier.alert(
                                app,
                                "定时备车失败",
                                "${Prep.time(p)} 的备车没成功：${e.message ?: "未知原因"}"
                            )
                        }
                }
            } catch (e: Exception) {
                Notifier.alert(app, "定时备车失败", e.message ?: "未知原因")
            } finally {
                PrepScheduler.reschedule(app)
                pending.finish()
            }
        }
    }
}

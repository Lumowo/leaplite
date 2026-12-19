package cn.imartin.leaplite.svc

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cn.imartin.leaplite.MainActivity
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.data.Scene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object Notifier {
    const val CH_ALERT = "car_alert"
    const val CH_ONGOING = "car_ongoing"
    const val ID_ONGOING = 1
    const val ID_ALERT = 2

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, "离车提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "车门未锁、车窗未关、充电异常"
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "后台值守", NotificationManager.IMPORTANCE_LOW).apply {
                description = "监控车辆状态时的常驻通知"
                setShowBadge(false)
            }
        )
    }

    private fun tap(ctx: Context): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("route", "remind")
        }
        return PendingIntent.getActivity(
            ctx, 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun ongoing(ctx: Context, text: String): Notification =
        NotificationCompat.Builder(ctx, CH_ONGOING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("离车提醒值守中")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(tap(ctx))
            .build()

    fun alert(ctx: Context, title: String, body: String) {
        val n = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tap(ctx))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(ID_ALERT, n) }
    }

    fun clearAlert(ctx: Context) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(ID_ALERT) }
    }
}

class WatchService : Service() {

    companion object {
        /** 返回 true 表示系统真的接了这个前台服务请求；false 就说明被拦了，界面要报出来。 */
        fun start(ctx: Context): Boolean {
            val r = runCatching {
                ContextCompat.startForegroundService(ctx, Intent(ctx, WatchService::class.java))
            }
            return r.isSuccess
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, WatchService::class.java)) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifier.channels(this)
        startForeground(Notifier.ID_ONGOING, Notifier.ongoing(this, "正在读取车辆状态…"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (job == null) job = scope.launch { loop() }
        return START_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun loop() {
        val repo = Repo.get(this)
        var parkedSince = 0L
        /** 这次驻车已经发过「离车检查通过」 */
        var awayNoted = false
        var lastKey: String? = null
        var lastPushAt = 0L
        var lastAuthAlert = 0L
        var lastReadAlert = 0L
        var prevCharging: Boolean? = null
        /** 已经提醒到的低电档位：0 = 30%、1 = 20%、2 = 10%，-1 表示还没提醒 */
        var socTierDone = -1
        val socTiers = doubleArrayOf(30.0, 20.0, 10.0)

        while (currentCoroutineContext().isActive) {
            val store = repo.store
            val interval = (store.pollSec.coerceIn(30, 900)) * 1000L
            if (!repo.loggedIn()) {
                delay(60_000)
                continue
            }
            val nowMs = System.currentTimeMillis()
            // 后台也得自己续期，不然挂到第 6 小时就只剩下空转；续不上必须出声
            if (repo.tokenDue()) {
                val why = runCatching { repo.renewToken("watch") }.getOrNull()
                // 后台续上了也要留痕：人回来看设置时能查到"凌晨那次是值守续的"，不是凭空变新
                if (why == null) {
                    runCatching {
                        Ledger.op(this@WatchService, repo.vin(), "auth", "账号续期", 1, "后台值守续期")
                    }
                } else if (nowMs - lastAuthAlert > 60 * 60_000L) {
                    lastAuthAlert = nowMs
                    runCatching {
                        Notifier.alert(
                            this@WatchService,
                            "登录已过期",
                            "后台续期失败：$why。值守还在跑，但读不到车况，打开轻驭重新登录"
                        )
                    }
                }
            }
            val st = runCatching { repo.state() }.getOrNull()
            if (st == null) {
                // 读不到车况不能无限沉默：半小时说一次，别把「一直在失败」装成「一切正常」
                if (nowMs - lastReadAlert > 30 * 60_000L) {
                    lastReadAlert = nowMs
                    runCatching {
                        Notifier.alert(
                            this@WatchService,
                            "后台读不到车况",
                            "已经连续失败一段时间，可能是网络、云端或登录失效。离车提醒暂时不可靠，打开轻驭点刷新看看"
                        )
                    }
                }
                delay(interval)
                continue
            }

            // 驻车满用户设定的秒数才认定「离车」，按真实时间算，不受轮询间隔影响
            val awayDelayMs = store.awayDelaySec.coerceIn(10, 600) * 1000L
            if (st.parked) {
                if (parkedSince == 0L) parkedSince = nowMs
            } else {
                parkedSince = 0L
                awayNoted = false
            }
            val away = parkedSince > 0 && nowMs - parkedSince >= awayDelayMs

            // 位置场景：进场时按配置执行，只在车辆静止时动作
            runCatching {
                val scenes = repo.scenes()
                val lat = st.lat
                val lon = st.lon
                if (scenes.isNotEmpty() && lat != null && lon != null) {
                    var changed = false
                    val next = scenes.map { sc ->
                        val d = Scene.distance(lat, lon, sc.lat, sc.lon)
                        val inside = d <= sc.radius
                        if (inside != sc.lastInside) {
                            changed = true
                            if (inside && sc.enabled && st.parked) repo.applyScene(sc)
                        }
                        sc.copy(lastInside = inside)
                    }
                    if (changed) repo.saveScenes(next)
                }
            }

            val soc = st.soc ?: 100.0
            // 门/窗/尾门只在真正离车后判定；胎压、电量不受驻车状态限制。
            // 口径与离车页「立即检查」共用 RemindEval，避免手动和后台结果不一致。
            val issues = RemindEval.issues(st, store, away)
            // 低电三档：30% / 20% / 10% 各提醒一次，充回到 35% 以上重新计数
            if (soc > 35.0) socTierDone = -1
            if (store.remindSoc) {
                var tier = -1
                for (i in socTiers.indices) {
                    if (soc <= socTiers[i]) {
                        tier = i
                        break
                    }
                }
                if (tier >= 0 && tier > socTierDone) {
                    socTierDone = tier
                    Notifier.alert(
                        this,
                        "电量偏低 ${soc.toInt()}%",
                        "已经低于 ${socTiers[tier].toInt()}%，记得插枪。"
                    )
                }
            }
            val chargingNow = st.charging
            if (store.remindCharge && prevCharging == true && !chargingNow) {
                val target = store.chargeTarget
                val done = soc >= (target - 3)
                Notifier.alert(
                    this,
                    if (done) "充电完成" else "充电已停止",
                    if (done) "电量已到 ${soc.toInt()}%，可以拔枪了。" else "电量 ${soc.toInt()}%，充电在中途停止。"
                )
            }
            prevCharging = chargingNow

            val key = issues.joinToString("|")
            val now = System.currentTimeMillis()
            if (issues.isEmpty()) {
                if (lastKey != null) Notifier.clearAlert(this)
                lastKey = null
                // 离车检查完一切正常也要说一声：以前只有出问题才通知，正常时像没检查过
                if (away && !awayNoted) {
                    awayNoted = true
                    val ok = RemindEval.okParts(st, store, true)
                    if (ok.isNotEmpty()) {
                        val text = ok.joinToString(" · ")
                        Notifier.alert(this, "离车检查通过", text)
                        runCatching { Ledger.op(this, repo.vin(), "read", "离车检查", 1, text) }
                    }
                }
                runCatching {
                    startForeground(
                        Notifier.ID_ONGOING,
                        Notifier.ongoing(
                            this,
                            if (chargingNow) "充电中 · ${soc.toInt()}%" else "一切正常 · ${soc.toInt()}%"
                        )
                    )
                }
            } else {
                val changed = key != lastKey || now - lastPushAt > 30 * 60_000L
                if (changed) {
                    Notifier.alert(this, issues.first(), issues.joinToString(" · "))
                    runCatching { Ledger.op(this, repo.vin(), "read", "离车提醒", 0, issues.joinToString(" · ")) }
                    lastKey = key
                    lastPushAt = now
                    store.lastAlertAt = now
                }
                runCatching {
                    startForeground(
                        Notifier.ID_ONGOING,
                        Notifier.ongoing(this, issues.joinToString(" · "))
                    )
                }
            }
            delay(interval)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val repo = Repo.get(context)
        if (repo.store.remindEnabled && repo.loggedIn()) {
            WatchService.start(context)
        }
        // 重启或覆盖安装都会清掉闹钟，这里重新排定时备车
        PrepScheduler.reschedule(context)
    }
}

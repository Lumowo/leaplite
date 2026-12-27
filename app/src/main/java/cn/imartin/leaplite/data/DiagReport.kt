package cn.imartin.leaplite.data

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一键脱敏诊断报告：不含 token、完整手机号、完整 VIN 与经纬度，方便直接发给开发者排障。 */
object DiagReport {
    suspend fun build(ctx: Context, sState: CarState?, recentErrors: List<String>): String =
        withContext(Dispatchers.IO) {
            val repo = Repo.get(ctx)
            val app = ctx.applicationContext
            val now = System.currentTimeMillis()
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
            val out = StringBuilder()
            out.append("【轻驭 LeapLite 诊断报告】").append(sdf.format(Date(now))).append("\n")

            runCatching {
                val pi = app.packageManager.getPackageInfo(app.packageName, 0)
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode.toString() else pi.versionCode.toString()
                out.append("版本：${pi.versionName} (code $code) · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · ${Build.MODEL}\n")
            }

            val vin = repo.vin()
            val maskedPhone = repo.s.phone?.let { if (it.length == 11) it.replaceRange(3, 7, "****") else "***" } ?: "未记录"
            out.append("账号：手机号 $maskedPhone · 已登录=${repo.loggedIn()} · 账号 token 距今 ${hoursAgo(repo.s.tokenAt, now)} · 车端 token ${if (repo.s.carToken.isNullOrEmpty()) "未获取" else "已持有"}\n")
            out.append("车辆：VIN ****${vin?.takeLast(4) ?: "无"} · 已设操作密码=${repo.hasPin()}\n")

            val st = sState
            if (st != null) {
                val collectMin = if (st.collectTime > 0L) ((now - st.collectTime) / 60_000L) else -1L
                out.append("车况：SOC ${st.soc?.toInt() ?: "—"}% · 续航 ${st.range?.toInt() ?: "—"}km · 速度 ${st.speed ?: 0} · 档位 ${st.gear ?: "—"} · P档判定=${st.parked}\n")
                out.append("状态：锁车=${st.locked} · 门开=${st.doorsOpen} · 窗开=${st.windowsOpen} · 尾门=${st.trunkOpen} · 充电=${st.charging}(${String.format(java.util.Locale.US, "%.2f", st.chargeKw ?: 0.0)}kW) · 插枪=${st.chargeConn} · 空调=${st.acOn}\n")
                out.append("时效：车端采集于 ${if (st.collectTime > 0L) sdf.format(Date(st.collectTime)) else "未知"}（距今 ${collectMin} 分钟） · 坐标 ${if (st.lat != null && st.lon != null) "已上报(位置已隐藏)" else "未上报"}\n")
            } else {
                out.append("车况：当前界面暂无车况缓存\n")
            }

            val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val battOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) pm?.isIgnoringBatteryOptimizations(app.packageName) == true else true
            val notifOk = NotificationManagerCompat.from(app).areNotificationsEnabled()
            val beat = repo.store.lastWatchBeatAt
            val beatText = if (beat > 0L) "心跳 ${(now - beat) / 1000L}s 前" else if (repo.store.remindEnabled) "心跳 未启动(等待首次)" else "心跳 未运行(离车提醒未开启)"
            out.append("值守：离车提醒开关=${repo.store.remindEnabled} · $beatText · 轮询间隔 ${repo.store.pollSec}s · 电池优化豁免=$battOk · 通知权限=$notifOk\n")
            out.append("行程采样：Boost 加速剩余 ${((repo.store.boostUntil - now) / 60_000L).coerceAtLeast(0L)} 分钟 · 进行中行程 ${TripTracker.activeStatus(app, vin)?.let { "有(空闲${it.first}秒,轨迹点${it.second})" } ?: "无"} · 今日已结算行程 ${Ledger.tripsBetween(app, vin, startOfToday(now), now + 1).size} 趟\n")

            runCatching {
                val plan = repo.plan()
                out.append("充电计划回读正常：enable=${plan.enable} ${plan.begin}-${plan.end} ${plan.percent}%\n")
            }.onFailure {
                out.append("充电计划回读异常：${it.message}\n")
            }
            val (apptLine, apptDebugs) = runCatching {
                val r171 = repo.readAppointmentControls(171)
                val r361 = repo.readAppointmentControls(361)
                val line = "171回读=${r171.ok}(${r171.controls.length()}条) · 361回读=${r361.ok}(${r361.controls.length()}条)"
                Pair(line, Pair(r171.debug, r361.debug))
            }.getOrElse { Pair("查询异常：${it.message ?: "未知"}", Pair("", "")) }
            out.append("车端定时回读：$apptLine\n")
            if (apptDebugs.first.isNotBlank()) out.append("  171接口摘要：${Repo.scrubGeo(apptDebugs.first).take(500)}\n")
            if (apptDebugs.second.isNotBlank()) out.append("  361接口摘要：${Repo.scrubGeo(apptDebugs.second).take(500)}\n")
            if (repo.store.configDebug.isNotBlank()) out.append("  commonConfig 键摘要：${repo.store.configDebug}\n")

            if (recentErrors.isNotEmpty()) {
                out.append("\n— 最近错误摘要（本机已自动打码）—\n")
                recentErrors.take(10).forEach { out.append("· ").append(Repo.scrubGeo(it.take(140))).append("\n") }
            }

            val ops = Ledger.ops(app, vin, 25)
            if (ops.isNotEmpty()) {
                out.append("\n— 近期操作流水（位置已脱敏）—\n")
                val timeFmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA)
                ops.take(25).forEach { o ->
                    val flag = when (o.ok) { 1 -> "成功"; 2 -> "未确认"; else -> "失败" }
                    out.append(timeFmt.format(Date(o.ts))).append(" [").append(flag).append("] ")
                        .append(o.label).append(" · ").append(Repo.scrubGeo(o.detail ?: "").take(100)).append("\n")
                }
            }
            out.append("（报告已隐藏经纬度、完整 VIN、完整手机号与所有登录凭证）\n")
            out.toString()
        }

    private fun hoursAgo(at: Long, now: Long): String =
        if (at <= 0L) "未知" else String.format(Locale.CHINA, "%.1f小时", (now - at) / 3600_000.0)

    private fun startOfToday(now: Long): Long {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
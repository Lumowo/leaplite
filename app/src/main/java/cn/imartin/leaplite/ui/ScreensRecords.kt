package cn.imartin.leaplite.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import cn.imartin.leaplite.BuildConfig
import cn.imartin.leaplite.data.ConsumptionDay
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.data.Sample
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import java.util.Locale

@Composable
fun RecordsScreen(st: Ui, vm: MainViewModel) {
    val t = st.trend
    val now = rememberNow()
    val week = Sample.within(st.history, 7, now)
    val days = Sample.dailyKm(week, 7, now)
    val km7 = days.sumOf { it.second.toDouble() }
    val peak = days.maxByOrNull { it.second }
    val socs = week.map { it.soc }
    val series = Sample.dailySoc(week, 7, now)
    val low = socs.minOrNull()
    val charges = Sample.chargeCount(week)
    val gain = week.zipWithNext().sumOf { (a, b) -> (b.soc - a.soc).coerceAtLeast(0) }

    Screen(onRefresh = { vm.loadTrend() }, refreshing = st.trendBusy) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    "统计",
                    style = T.h1.copy(
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        letterSpacing = (-0.2).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = D.ink
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "近 7 天 · 本机与云端周报",
                    style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                    color = D.ink3
                )
            }
        }
        Gap(9)

        // 电量主图
        VCard(pad = 16) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            if (socs.isEmpty()) "—" else "${socs.last()}",
                            style = T.numBig.copy(fontSize = 27.sp, lineHeight = 31.sp, letterSpacing = (-1.2).sp),
                            color = D.ink
                        )
                        Text("%", style = T.capM.copy(fontSize = 13.sp), color = D.ink3, modifier = Modifier.padding(bottom = 5.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "当前电量 · 期间最低 ${low ?: "—"}%",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.2.sp),
                        color = D.ink3
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "充电 $charges 次",
                        style = T.capM.copy(fontSize = 11.sp),
                        color = D.accent
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "本机 +$gain% · 存 ${week.size} 点",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (series.size < 2) {
                Text(
                    "数据还不够画曲线：每刷新一次记一个点，10 分钟内只算一个。",
                    style = T.cap,
                    color = D.ink3
                )
            } else {
                SparkArea(series.map { it.second }, D.accent, height = 62, floor = 0f)
                XRow(series.map { it.first })
            }
        }
        Gap(9)

        // 四格
        VCard(pad = 16) {
            CardHead(
                "近 7 天数据",
                "本机采样",
                note = "里程按总里程差值算；电耗来自云端周报",
                big = true
            )
            MiniStats(
                listOf(
                    MiniSpec(R.drawable.ic_v_chart, String.format(Locale.CHINA, "%.0f", km7), "km", "本机记录"),
                    MiniSpec(
                        R.drawable.ic_v_bolt,
                        t?.hundredKmEc?.let { String.format(Locale.CHINA, "%.1f", it) } ?: "—",
                        "",
                        "kWh/100km"
                    ),
                    MiniSpec(
                        R.drawable.ic_v_wave,
                        t?.let {
                            String.format(Locale.CHINA, "%.1f", (it.driverEc ?: 0.0) + (it.acEc ?: 0.0) + (it.otherEc ?: 0.0))
                        } ?: "—",
                        "kWh",
                        "上周总耗电"
                    ),
                    MiniSpec(R.drawable.ic_v_clock, "${t?.deliveryDays ?: 0}", "天", "车龄")
                )
            )
        }
        Gap(9)

        // 每日里程
        VCard(pad = 16) {
            CardHead(
                "每日里程",
                peak?.let { if (it.second > 0) "峰值 ${it.second.toInt()} km · ${dayName(it.first)}" else "还没有里程" },
                big = true
            )
            BarsRow(
                values = days.map { it.second },
                labels = days.map { dayName(it.first) },
                valueSuffix = " km"
            )
            XRow(days.map { it.first })
            if (km7 <= 0.0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "里程柱靠每次刷新的总里程差值算，跑两天就有了。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }
        Gap(9)

        // 上周能耗拆分
        VCard(pad = 16) {
            CardHead(
                "上周能耗拆分",
                t?.rank?.let { r -> "超过 " + r.trimEnd('%') + "% 车主" } ?: "云端周报",
                note = "云端周报口径，按驱动、空调、其它拆分",
                big = true
            )
            val driver = t?.driverEc ?: 0.0
            val ac = t?.acEc ?: 0.0
            val other = t?.otherEc ?: 0.0
            val total = driver + ac + other
            if (total <= 0.0) {
                Text("云端暂未返回上周数据。", style = T.cap, color = D.ink3)
            } else {
                EnergyPart("驱动", R.drawable.ic_v_wind, driver, total, first = true)
                EnergyPart("空调", R.drawable.ic_v_temp, ac, total)
                EnergyPart("其它", R.drawable.ic_v_bolt, other, total)
            }
        }
        Gap(9)

        // 电池健康度 SoH 估算
        VCard(pad = 16) {
            val ctx = LocalContext.current
            val scope = rememberCoroutineScope()
            var sohEst by remember { mutableStateOf<cn.imartin.leaplite.data.SohEst?>(null) }
            var sohTotal by remember { mutableStateOf(0) }
            var sohBusy by remember { mutableStateOf(false) }
            fun recalc() {
                val (e, n) = vm.repo.computeLocalSoh(st.packKwh)
                sohEst = e
                sohTotal = n
            }
            LaunchedEffect(st.packKwh) {
                withContext(Dispatchers.IO) { recalc() }
            }
            CardHead(
                "电池健康度估算",
                trailing = sohEst?.let { "样本 ${it.sampleCount} 次" } ?: "估算参考",
                note = "官方能耗 ÷ 电量降幅，取近 30 次中位数",
                big = true
            )
            val e = sohEst
            if (e != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        String.format(Locale.CHINA, "%.1f%%", e.percent),
                        style = T.h2.copy(fontSize = 28.sp),
                        color = D.accent
                    )
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("估算可用容量 ${String.format(Locale.CHINA, "%.1f", e.capKwh)} kWh", style = T.capM.copy(fontSize = 12.sp), color = D.ink)
                        Spacer(Modifier.height(3.dp))
                        Text("标称容量 ${st.packKwh.toInt()} kWh · 累计 ${sohTotal} 个样本", style = T.micro.copy(fontSize = 10.sp), color = D.ink3)
                    }
                }
            } else {
                Text(
                    "有效长途样本 ${sohTotal}/3（满 3 个出估算结果）",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.ink2
                )
            }
            Spacer(Modifier.height(10.dp))
            SoftAction(
                if (sohBusy) "正在同步官方能耗…" else "同步近期官方能耗并计算",
                Modifier.fillMaxWidth(),
                primary = false,
                enabled = !sohBusy
            ) {
                if (sohBusy) return@SoftAction
                sohBusy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            val tsNow = System.currentTimeMillis()
                            val trips = Ledger.tripsBetween(ctx, vm.repo.vin(), tsNow - 60L * 86400_000L, tsNow + 60_000L, 150)
                            val (att, okCnt) = vm.repo.syncTripsEnergyBatch(trips, 8)
                            val (se, cnt) = vm.repo.computeLocalSoh(st.packKwh)
                            Triple(Triple(att, okCnt, 0), se, cnt)
                        }.getOrNull()
                    }
                    sohBusy = false
                    if (res != null) {
                        sohEst = res.second
                        sohTotal = res.third
                        val att = res.first.first
                        val okCnt = res.first.second
                        vm.note(when {
                            okCnt > 0 -> "新补拉 $okCnt 趟官方能耗，样本数已更新"
                            att == 0 -> "近 60 天长途行程官方能耗均已同步"
                            else -> vm.repo.lastTripEcHint.ifBlank { "云端暂未返回更多单趟能耗分项" }
                        })
                    } else {
                        vm.note("读取本地行程或同步失败，请稍后重试")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "仅统计掉电 ≥5% 行程，属统计参考而非 BMS 诊断。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp),
                color = D.ink3
            )
        }
        Gap(9)
        // 近六周电耗
        VCard(pad = 16) {
            CardHead("近六周百公里电耗", t?.weekly?.lastOrNull()?.let {
                String.format(Locale.CHINA, "本周 %.1f", it.second)
            }, big = true)
            val w = t?.weekly?.takeLast(6) ?: emptyList()
            if (w.isEmpty()) {
                Text("云端暂未返回周明细。", style = T.cap, color = D.ink3)
            } else {
                BarsRow(
                    values = w.map { it.second.toFloat() },
                    maxHeight = 46,
                    labels = w.map { it.first.takeLast(5) },
                    valueSuffix = " kWh/100km",
                    valueDecimals = 1
                )
                XRow(w.map { it.first.takeLast(5) })
            }
        }
        Gap(9)

        // 月度账本：本机 SQLite，按天存快照，按月聚合
        VCard(pad = 16) {
            val months = st.ledger
            val cur = months.lastOrNull()
            var drillMonth by remember { mutableStateOf<String?>(null) }
            CardHead(
                "月度账本",
                if (st.ledgerDays >= 2) "本机 ${st.ledgerDays} 天记录" else "攒两天就有",
                icon = R.drawable.ic_v_chart,
                big = true
            )
            if (months.isEmpty()) {
                Text(
                    "每天第一次刷新会记一条里程与电量快照，攒两天就能算出这个月跑了多少。数据只存本机 SQLite。",
                    style = T.cap.copy(fontSize = 12.sp),
                    color = D.ink3
                )
            } else {
                BarsRow(
                    values = months.map { it.km.toFloat() },
                    maxHeight = 50,
                    labels = months.map { it.label },
                    valueSuffix = " km",
                    supportText = { i ->
                        "充电 ${months[i].kwh.toInt()} kWh · 约 ${months[i].fee.toInt()} 元"
                    }
                )
                XRow(months.map { it.label })
                Spacer(Modifier.height(8.dp))
                val ctx = LocalContext.current
                val monthKeys = remember(st.ledgerDays, st.sessions.size) {
                    Ledger.monthKeys(ctx, vm.repo.vin(), 6)
                }
                if (monthKeys.isNotEmpty()) {
                    Text(
                        "点月份查看每日明细",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        monthKeys.forEach { mk ->
                            val label = (mk.substringAfterLast('-').toIntOrNull() ?: 0).toString() + "月"
                            Chip(label, drillMonth == mk) {
                                drillMonth = if (drillMonth == mk) null else mk
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                MiniStats(
                    listOf(
                        MiniSpec(R.drawable.ic_v_gear, "${cur?.km?.toInt() ?: 0}", "km", "本月里程"),
                        MiniSpec(R.drawable.ic_v_clock, "${cur?.days ?: 0}", "天", "记录天"),
                        MiniSpec(R.drawable.ic_v_bolt, String.format(Locale.CHINA, "%.0f", cur?.kwh ?: 0.0), "kWh", "估算充电"),
                        MiniSpec(R.drawable.ic_v_battery, String.format(Locale.CHINA, "%.0f", cur?.fee ?: 0.0), "元", "估算电费")
                    )
                )
                st.ledgerYear?.let { y ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${y.label}累计 ${y.km.toInt()} km · 估算充电 ${String.format(Locale.CHINA, "%.0f", y.kwh)} kWh（约 ${String.format(Locale.CHINA, "%.0f", y.fee)} 元）",
                        style = T.cap.copy(fontSize = 12.sp),
                        color = D.ink
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "里程按日差累加，充电与电费按电量涨幅估算（容量与单价在应用设置修改）。",
                    style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
                    color = D.ink3
                )
                drillMonth?.let { mk ->
                    MonthDetailDialog(monthKey = mk, vm = vm, onClose = { drillMonth = null })
                }
            }
        }
        Gap(4)
    }
}

/** 横轴标签转人话：一→周一，今→今天。副标题里直接甩一个「三」没人看得懂。 */
private fun dayName(label: String): String = if (label == "今") "今天" else "周$label"

@Composable
private fun EnergyPart(label: String, icon: Int, value: Double, total: Double, first: Boolean = false) {
    Column(Modifier.fillMaxWidth()) {
        if (!first) Spacer(Modifier.height(11.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            VIcon(icon, 15, D.ink2)
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                style = T.capM.copy(fontSize = 12.5.sp),
                color = D.ink,
                modifier = Modifier.weight(1f)
            )
            Text(
                String.format(Locale.CHINA, "%.1f kWh · %.0f%%", value, value / total * 100),
                style = T.cap.copy(fontSize = 12.sp),
                color = D.ink2
            )
        }
        Spacer(Modifier.height(6.dp))
        Bar((value / total).toFloat(), height = 6)
    }
}

@Composable
fun RemindScreen(st: Ui, vm: MainViewModel) {
    var flags by remember { mutableStateOf(vm.remindFlags()) }
    fun flip(key: String, v: Boolean) {
        flags = flags + (key to v)
        vm.setRemindFlag(key, v)
    }
    val s = st.state
    // 手动检查时顶部给统一黑圈；判定结论走顶部结果条，由 MainActivity 统一渲染
    Screen(refreshing = st.loading) {
        VCard(pad = 16) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(D.accentSoft),
                    contentAlignment = Alignment.Center
                ) { VIcon(R.drawable.ic_v_bell, 18, D.accent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (st.watching) "离车值守已开启" else "离车自动值守",
                        style = T.capM.copy(fontSize = 14.sp, lineHeight = 19.sp),
                        color = if (st.watching) D.accent else D.ink
                    )
                    Spacer(Modifier.height(2.dp))
                    if (st.watching) {
                        val ctx = LocalContext.current
                        val beat = vm.repo.store.lastWatchBeatAt
                        val ageSec = if (beat > 0L) (System.currentTimeMillis() - beat) / 1000L else -1L
                        val beatOk = ageSec in 0..90
                        Text(
                            if (beatOk) "后台心跳正常 · ${ageSec} 秒前刚检查" else "后台心跳超时，正在拉起值守",
                            style = T.cap.copy(fontSize = 11.sp, lineHeight = 15.sp),
                            color = if (beatOk) D.ink3 else D.warn
                        )
                        if (!beatOk) {
                            androidx.compose.runtime.LaunchedEffect(Unit) {
                                runCatching { cn.imartin.leaplite.svc.WatchService.start(ctx) }
                            }
                        }
                    } else {
                        Text("开启后自动检查门窗、胎压与低电量", style = T.cap.copy(fontSize = 11.sp, lineHeight = 15.sp), color = D.ink3)
                    }
                }
                PillToggle(checked = st.watching) { vm.setWatching(it) }
            }
            Spacer(Modifier.height(12.dp))
            Text("实时车况 · 驻车 ${st.awayDelaySec} 秒后判定", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckCell("门锁", R.drawable.ic_v_lock, s?.locked == true, if (s?.locked == true) "已锁" else "未锁", Modifier.weight(1f))
                CheckCell("车窗", R.drawable.ic_v_window, (s?.windowsOpen ?: 0) == 0, if ((s?.windowsOpen ?: 0) == 0) "已关" else "${s?.windowsOpen} 扇开", Modifier.weight(1f))
                CheckCell("尾门", R.drawable.ic_v_trunk, s?.trunkOpen != true, if (s?.trunkOpen == true) "开着" else "已关", Modifier.weight(1f))
                CheckCell("胎压", R.drawable.ic_v_tire, s?.tireAlarm != true, if (s?.tireAlarm == true) "报警" else "正常", Modifier.weight(1f))
            }
        }
        Gap(9)
        // 检查项目
        VCard(pad = 16) {
            CardHead("离车检查项", "${flags.count { it.value }} 项已开启")
            RemindRow("车门未锁", "解锁后一直没锁", R.drawable.ic_v_lock, flags["lock"] == true) { flip("lock", it) }
            RemindRow("车窗未关", "任一车窗未关到位", R.drawable.ic_v_window, flags["window"] == true) { flip("window", it) }
            RemindRow("后备箱未关", "尾门开着离车", R.drawable.ic_v_trunk, flags["trunk"] == true) { flip("trunk", it) }
            RemindRow("胎压异常", "低于 2.0 bar 或报警位", R.drawable.ic_v_tire, flags["tire"] == true) { flip("tire", it) }
            RemindRow("低电量", "30% / 20% / 10% 三档", R.drawable.ic_v_battery, flags["soc"] == true) { flip("soc", it) }
            RemindRow("充电完成或中断", "充完、意外停止", R.drawable.ic_v_bolt, flags["charge"] == true) { flip("charge", it) }
        }
        Gap(9)

        // 手动动作
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ActCard(
                title = if (st.loading) "正在检查…" else "现在检查一次",
                sub = if (st.loading) "正在读取车况并判定" else "立即读一遍车况并判定",
                icon = R.drawable.ic_v_refresh,
                primary = false,
                modifier = Modifier.weight(1f)
            ) { vm.checkAwayNow() }
            ActCard(
                title = "上锁 + 关窗",
                sub = "一次收尾",
                icon = R.drawable.ic_v_window,
                modifier = Modifier.weight(1f)
            ) { vm.lockAndCloseWindows() }
        }
        Gap(9)

        VCard(pad = 16) {
            CardHead("判定与通知", note = "任一检查项异常即推送通知，恢复后自动消失")
            Text("离车等待", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(8.dp))
            Seg(
                listOf("30 秒", "60 秒", "90 秒"),
                when (st.awayDelaySec) {
                    30 -> 0
                    90 -> 2
                    else -> 1
                }
            ) { i -> vm.setAwayDelay(listOf(30, 60, 90)[i]) }
            Spacer(Modifier.height(6.dp))
            Text("越短越及时，临时拿东西易误报", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)
            Spacer(Modifier.height(14.dp))
            Text("后台刷新频率", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(8.dp))
            Seg(
                listOf("30 秒", "60 秒", "120 秒"),
                when (st.pollSec) {
                    30 -> 0
                    120 -> 2
                    else -> 1
                }
            ) { i -> vm.setPoll(listOf(30, 60, 120)[i]) }
            Spacer(Modifier.height(6.dp))
            Text("越快越灵敏，也越费流量与电量", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)
        }
        Gap(9)
        var msgOta by remember { mutableStateOf(vm.repo.store.msgNotifyOta) }
        var msgAll by remember { mutableStateOf(vm.repo.store.msgNotifyAll) }
        var msgShow by remember { mutableStateOf(false) }
        var msgLoading by remember { mutableStateOf(false) }
        var msgRes by remember { mutableStateOf<cn.imartin.leaplite.data.Repo.MsgListResult?>(null) }
        val mScope = rememberCoroutineScope()

        fun loadMsgs() {
            msgLoading = true
            mScope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { vm.repo.fetchCarMessages(1, 20) }.getOrNull() }
                msgLoading = false
                msgRes = r ?: cn.imartin.leaplite.data.Repo.MsgListResult(false, emptyList(), "请求异常，请检查网络或稍后重试")
            }
        }

        VCard(pad = 16) {
            CardHead(
                "官方车辆消息与 OTA 推送",
                trailing = "云端消息",
                note = "OTA 升级、故障与官方通知都会推送",
                big = true
            )
            RemindRow("车机 OTA 升级推送", "固件 / 系统升级官方消息", R.drawable.ic_v_refresh, msgOta) { on ->
                msgOta = on
                vm.repo.store.msgNotifyOta = on
            }
            RemindRow("其它官方新消息", "含活动与客服通知（默认关）", R.drawable.ic_v_bell, msgAll) { on ->
                msgAll = on
                vm.repo.store.msgNotifyAll = on
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftAction("查看消息列表", Modifier.weight(1f), primary = false) {
                    msgShow = true
                    loadMsgs()
                }
                SoftAction("立即检查新消息", Modifier.weight(1f), primary = false) {
                    mScope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { vm.repo.fetchCarMessages(1, 10) }.getOrNull() }
                        if (r != null && r.ok) {
                            val latest = r.messages.maxOfOrNull { it.timeMs } ?: 0L
                            if (vm.repo.store.msgNotifyLastTs <= 0L && latest > 0L) {
                                vm.repo.store.msgNotifyLastTs = latest
                                vm.note("已建立消息时间基线：当前共 ${r.messages.size} 条官方消息，之后有新推送再提醒")
                            } else {
                                vm.note("已检查：当前最新消息时间为 " + (if (latest > 0) java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(latest)) else "未知") + "，无漏报")
                            }
                        } else {
                            vm.note("读取官方消息失败：" + (r?.debug?.lineSequence()?.firstOrNull()?.take(50) ?: "网络异常"))
                        }
                    }
                }
            }
            if (!st.watching) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "自动推送需开启上方「离车自动值守」，每 10 分钟检查一次。",
                    style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp),
                    color = D.ink3
                )
            }
        }

        if (msgShow) {
            Dialog(onDismissRequest = { msgShow = false }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 640.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(D.card)
                        .border(1.dp, D.line, RoundedCornerShape(24.dp))
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("官方车辆消息", style = T.h2.copy(fontSize = 17.sp), color = D.ink)
                            Spacer(Modifier.height(3.dp))
                            Text(if (msgRes?.ok == false) msgRes?.debug.orEmpty() else "云端官方通知与升级推送", style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 14.sp), color = if (msgRes?.ok == false) D.warn else D.ink3)
                        }
                        Text("刷新", style = T.capM.copy(fontSize = 12.sp), color = D.accent, modifier = Modifier.pressable { if (!msgLoading) loadMsgs() }.padding(8.dp))
                        Text("关闭", style = T.capM, color = D.accent, modifier = Modifier.pressable { msgShow = false }.padding(8.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        val r = msgRes
                        when {
                            msgLoading && r == null -> Text("正在探测国内消息接口并拉取列表…", style = T.cap, color = D.ink3)
                            r == null -> Text("暂无数据", style = T.cap, color = D.ink3)
                            !r.ok -> Text(r.debug, style = T.micro.copy(fontSize = 11.sp, lineHeight = 17.sp), color = D.warn)
                            r.messages.isEmpty() -> Text("云端返回成功，但当前账号没有官方消息。", style = T.cap, color = D.ink3)
                            else -> Column {
                                r.messages.forEach { m ->
                                    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (m.unread) {
                                                Box(Modifier.size(6.dp).clip(CircleShape).background(D.accent))
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            Text(
                                                m.title.ifBlank { "官方通知" },
                                                style = T.capM.copy(fontSize = 13.sp, fontWeight = if (m.unread) FontWeight.Bold else FontWeight.Normal),
                                                color = D.ink,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                if (m.timeMs > 0L) java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(m.timeMs)) else "",
                                                style = T.micro.copy(fontSize = 10.sp),
                                                color = D.ink3
                                            )
                                        }
                                        if (m.text.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(m.text, style = T.micro.copy(fontSize = 11.sp, lineHeight = 16.sp), color = D.ink2)
                                        }
                                    }
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                                }
                            }
                        }
                    }
                }
            }
        }
        Gap(4)
    }
}

@Composable
private fun CheckCell(label: String, icon: Int, ok: Boolean, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (ok) D.accent.copy(alpha = 0.10f) else D.warn.copy(alpha = 0.14f))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VIcon(icon, 16, if (ok) D.accent else D.warn)
        Spacer(Modifier.height(5.dp))
        Text(value, style = T.capM.copy(fontSize = 11.sp), color = if (ok) D.accent else D.warn)
        Spacer(Modifier.height(2.dp))
        Text(label, style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp), color = D.ink3)
    }
}

@Composable
private fun RemindRow(title: String, sub: String, icon: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    VRow(title, icon, sub = sub) {
        PillToggle(checked = on, onChange = onChange)
    }
}

@Composable
fun SettingsScreen(st: Ui, vm: MainViewModel, repo: Repo, onLogout: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    val currentVehicle = st.vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: st.vehicles.firstOrNull()
    val capabilities = cn.imartin.leaplite.data.CarModel.capabilities(currentVehicle, st.state)
    Screen {
        VCard(pad = 16) {
            CardHead("账号", icon = R.drawable.ic_v_lock)
            VRow("手机号", R.drawable.ic_v_home, first = true) {
                Text(
                    repo.s.phone?.let { if (it.length == 11) it.replaceRange(3, 7, "****") else it } ?: "—",
                    style = T.cap.copy(fontSize = 12.5.sp),
                    color = D.ink2
                )
            }
            VRow("设备号", R.drawable.ic_v_gear) {
                Text(repo.s.deviceId.take(8) + "…", style = T.cap.copy(fontSize = 12.5.sp), color = D.ink2)
            }
            VRow("登录凭证", R.drawable.ic_v_shield) {
                Text(
                    if (repo.s.carToken != null) "有效" else "未获取",
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = if (repo.s.carToken != null) D.accent else D.warn
                )
            }
            // 账号 token 约 6 小时，到点会自动续；续不上横幅会报，这里手动也能催一次
            VRow("登录有效期", R.drawable.ic_v_clock) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    rememberNow() // 每 20 秒推一次，让"约剩 N 分"自己走，不用退出重进
                    val left = vm.tokenLeftText()
                    Text(
                        left,
                        style = T.capM.copy(fontSize = 12.5.sp),
                        color = when {
                            left == "已过期" -> D.danger
                            left.startsWith("约剩") && left.contains("分") && !left.contains("小时") -> D.warn
                            else -> D.ink2
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "续期",
                        style = T.capM.copy(fontSize = 12.sp),
                        color = D.accent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(D.accentSoft)
                            .pressable { vm.renewNow() }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }
            // 上次续期落在哪一刻、谁触发的：自动续期以前不留痕，人只能靠"看起来还能用"猜
            VRow("上次续期", R.drawable.ic_v_refresh) {
                Text(
                    vm.lastRenewText(),
                    style = T.cap.copy(fontSize = 12.5.sp),
                    color = if (repo.store.lastRenewAt > 0L) D.ink2 else D.ink3
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "频繁互踢时，可在官方 App 把车共享给副账号，让轻驭登录副账号。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(10.dp))
            Btn("退出登录", primary = false) { onLogout() }
        }

        Gap(9)
        VCard(pad = 16) {
            CardHead("操作密码", if (st.pinSet) "已设置" else "未设置", accent = st.pinSet, icon = R.drawable.ic_v_shield)
            Row(Modifier.fillMaxWidth()) {
                PinInput("新密码", pin, Modifier.weight(1f)) { if (it.length <= 4) pin = it.filter { ch -> ch.isDigit() } }
                Spacer(Modifier.width(10.dp))
                PinInput("再输一次", pin2, Modifier.weight(1f)) { if (it.length <= 4) pin2 = it.filter { ch -> ch.isDigit() } }
            }
            Spacer(Modifier.height(12.dp))
            Btn("保存密码", enabled = pin.length == 4 && pin == pin2) { vm.setPin(pin); pin = ""; pin2 = "" }
            Spacer(Modifier.height(8.dp))
            Text(
                if (st.pinSet) "已设置。忘记只能到车机上重设后再改这里。" else "还没设置，所有车控都会被拒。",
                style = T.cap.copy(fontSize = 11.5.sp),
                color = if (st.pinSet) D.ink3 else D.warn
            )
        }

        Gap(9)
        // ---- 安全与防误触 ----
        VCard(pad = 16) {
            CardHead("安全与防误触", icon = R.drawable.ic_v_shield)
            VRow("进入 App 需要应用锁", R.drawable.ic_v_lock) {
                PillToggle(checked = st.appLockEnabled, onChange = { vm.setAppLock(it) })
            }
            VRow("解锁/后备箱/开窗需确认", R.drawable.ic_v_shield) {
                PillToggle(checked = st.confirmRisky, onChange = { vm.setConfirmRisky(it) })
            }
            VRow("桌面小组件危险键确认", R.drawable.ic_v_gear) {
                PillToggle(checked = st.widgetConfirm, onChange = { vm.setWidgetConfirm(it) })
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "应用锁用系统指纹/人脸/密码；切后台超 1 分钟重锁。锁车、关窗直接执行。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 16.sp),
                color = D.ink3
            )
        }

        Gap(9)
        VCard(pad = 16) {
            CardHead("车辆", "${st.vehicles.size} 台已绑定", icon = R.drawable.ic_v_home)
            if (st.vehicles.isEmpty()) {
                Text("未读到车辆列表", style = T.cap, color = D.ink3)
            } else {
                st.vehicles.forEachIndexed { i, v ->
                    val cur = v.vin == repo.vin()
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (cur) D.accentSoft else Color.Transparent)
                            .clickable { vm.pickVehicle(v) }
                            .padding(horizontal = 11.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (cur) D.accent.copy(alpha = 0.16f) else D.bg),
                            contentAlignment = Alignment.Center
                        ) { VIcon(R.drawable.ic_tab_car, 16, if (cur) D.accent else D.ink2) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                v.name,
                                style = T.capM.copy(fontSize = 14.sp),
                                color = if (cur) D.accent else D.ink
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                buildString {
                                    val spec = cn.imartin.leaplite.data.CarModel.of(v)
                                    append(spec.code)
                                    append(" · ")
                                    append(spec.seatText)
                                    if (v.rights.isNotEmpty()) append(" · ${v.rights.size} 项权限")
                                    if (v.plate.isNotEmpty()) append(" · ${v.plate}")
                                },
                                style = T.cap.copy(fontSize = 11.sp),
                                color = D.ink3
                            )
                        }
                        Text(
                            if (cur) "当前" else "切换",
                            style = T.capM.copy(fontSize = 12.sp),
                            color = if (cur) D.accent else D.ink3
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                val curVinForAlias = vm.repo.vin() ?: ""
                var aliasText by remember(curVinForAlias, st.carAlias) { mutableStateOf(st.carAlias) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var aliasFocused by remember { mutableStateOf(false) }
                    BasicTextField(
                        value = aliasText,
                        onValueChange = { if (it.length <= 20) aliasText = it },
                        singleLine = true,
                        textStyle = T.body.copy(fontSize = 13.sp),
                        cursorBrush = SolidColor(D.accent),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { aliasFocused = it.isFocused }
                            .clip(RoundedCornerShape(10.dp))
                            .background(D.bg)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        decorationBox = { inner ->
                            Box {
                                if (aliasText.isEmpty() && !aliasFocused) {
                                    Text("给当前车起备注，如「白色C10」", style = T.cap.copy(fontSize = 11.sp), color = D.ink3, maxLines = 1)
                                }
                                inner()
                            }
                        }
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(D.accentSoft)
                            .pressable { vm.saveCarAlias(aliasText) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text("保存", style = T.capM.copy(fontSize = 12.sp), color = D.accent)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "已按 ${capabilities.model.code} 适配功能与权限，不支持的车控入口自动隐藏。",
                    style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }

    }
}


@Composable
fun AppSettingsScreen(st: Ui, vm: MainViewModel, go: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val currentVehicle = st.vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: st.vehicles.firstOrNull()
    val capabilities = cn.imartin.leaplite.data.CarModel.capabilities(currentVehicle, st.state)
    val supportedQuickIds = QUICK_IDS.filter { capabilities.supportsQuickAction(it) }
    // 系统文件选择器：读回导出的 CSV 文本再交给账本合并
    val pickCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()
        if (text.isNullOrBlank()) vm.note("读不到这个文件，换个位置再试")
        else vm.importLedger(text)
    }
    Screen {
        VCard(pad = 16) {
            CardHead(
                "外观",
                if (st.dark) "当前黑夜" else "当前白天",
                accent = true,
                icon = R.drawable.ic_v_sun
            )
            Seg(
                listOf("跟随系统", "白天", "黑夜"),
                selected = st.themeMode,
                onSelect = { vm.setTheme(it) }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (st.themeMode == 0) "跟随系统深浅色；桌面小组件下次刷新时同步（最长约半小时）。"
                else "当前固定为" + (if (st.themeMode == 1) "白天" else "黑夜") + "模式，桌面小组件同步此模式。",
                style = T.cap.copy(fontSize = 11.sp, lineHeight = 16.sp),
                color = D.ink3
            )
        }

        Gap(9)
        // ---- 显示与地图偏好 ----
        VCard(pad = 16) {
            CardHead("显示与地图偏好", icon = R.drawable.ic_v_gear)
            Text("胎压单位", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(6.dp))
            Seg(listOf("bar", "kPa"), selected = if (st.tireUnitKpa) 1 else 0, onSelect = { vm.setTireUnitKpa(it == 1) })
            Spacer(Modifier.height(12.dp))
            Text("首页续航优先口径", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(6.dp))
            Seg(
                listOf("标准续航", "动态续航"),
                selected = if (st.preferDynamicRange) 1 else 0,
                onSelect = { vm.setPreferDynamicRange(it == 1) }
            )
            Spacer(Modifier.height(12.dp))
            Text("打开地图时优先使用", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(6.dp))
            Seg(
                listOf("自动（跟随默认）", "优先高德", "系统地图"),
                selected = when (st.mapPreference) {
                    "amap" -> 1
                    "geo" -> 2
                    else -> 0
                },
                onSelect = { vm.setMapPreference(listOf("auto", "amap", "geo")[it]) }
            )
        }

        Gap(9)
        VCard(pad = 16) {
            CardHead("首页快捷按钮", "四个图标位", icon = R.drawable.ic_v_bell)
            (0..3).forEach { i ->
                val cur = st.quick.getOrNull(i) ?: listOf("find", "trunk", "window", "remind")[i]
                if (i > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("位置 ${i + 1}", style = T.capM.copy(fontSize = 12.5.sp), color = D.ink)
                        Spacer(Modifier.weight(1f))
                        Text("当前：${quickLabel(cur)}", style = T.cap.copy(fontSize = 11.5.sp), color = D.accent)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        supportedQuickIds.forEach { id ->
                            Chip(quickShort(id), cur == id) { vm.setQuick(i, id) }
                        }
                    }
                }
            }
        }
        Gap(9)
        Gap(9)
        VCard(pad = 16) {
            CardHead(
                "电池容量与电价",
                icon = R.drawable.ic_v_battery,
                note = "仅用于估算充电度数和电费，不改车端设置"
            )
            VRow("电池容量", R.drawable.ic_v_battery, first = true) {
                Text(
                    "${st.packKwh.toInt()} kWh",
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = D.ink
                )
                Spacer(Modifier.width(8.dp))
                MiniStep("−", st.packKwh > 30.0) { vm.setPack(st.packKwh - 5) }
                Spacer(Modifier.width(6.dp))
                MiniStep("+", st.packKwh < 120.0) { vm.setPack(st.packKwh + 5) }
            }
            VRow("电费单价", R.drawable.ic_v_bolt) {
                Text(
                    String.format(Locale.CHINA, "%.2f 元/度", st.priceYuan),
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = D.ink
                )
                Spacer(Modifier.width(8.dp))
                MiniStep("−", st.priceYuan > 0.1) { vm.setPrice(st.priceYuan - 0.05) }
                Spacer(Modifier.width(6.dp))
                MiniStep("+", st.priceYuan < 3.0) { vm.setPrice(st.priceYuan + 0.05) }
            }
        }

        Gap(9)
        // ---- 版本与更新 ----
        VCard(pad = 16) {
            val (localV, localCode) = remember { UpdateChecker.currentVersion(ctx) }
            CardHead("版本与更新", "code $localCode", icon = R.drawable.ic_v_refresh, big = true)
            Spacer(Modifier.height(6.dp))
            Text(
                "当前 v$localV · 构建 ${BuildConfig.BUILD_TIME}",
                style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(8.dp))
            VRow("启动时自动检查更新") {
                PillToggle(checked = st.autoCheckUpdate, onChange = { vm.setAutoCheckUpdate(it) })
            }
            st.updateStatus?.let { statusText ->
                Spacer(Modifier.height(8.dp))
                Text(statusText, style = T.cap.copy(fontSize = 12.sp), color = D.accent)
            }
            st.latestRelease?.let { rel ->
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(D.bg)
                        .padding(12.dp)
                ) {
                    Text("新版本 ${rel.versionName}（${rel.publishedAt.take(10)}）", style = T.capM.copy(fontSize = 13.sp), color = D.ink)
                    if (rel.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            rel.notes.take(360),
                            style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.sp, lineHeight = 17.sp),
                            color = D.ink2
                        )
                    }
                }
                if (st.updateDownloading) {
                    Spacer(Modifier.height(8.dp))
                    Bar(ratio = st.updateProgress / 100f, height = 5)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "正在下载 ${st.updateProgress}%",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
                Spacer(Modifier.height(10.dp))
                Btn(
                    if (st.updateDownloading) "下载中…" else if (st.updateHasApk) "安装已下载更新包" else "下载更新 ${rel.versionName}",
                    enabled = !st.updateDownloading
                ) { vm.downloadOrInstallUpdate() }
                Spacer(Modifier.height(8.dp))
            }
            Btn(
                if (st.updateChecking) "正在检查…" else "检查更新",
                primary = st.latestRelease == null,
                enabled = !st.updateChecking && !st.updateDownloading
            ) { vm.checkUpdate(manual = true) }
            Spacer(Modifier.height(8.dp))
            Btn("浏览器打开 Releases", primary = false, enabled = !st.updateDownloading) {
                vm.openReleasePage()
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "首次安装若被拦截，去系统设置允许「安装未知来源」后重试。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 16.sp),
                color = D.ink3
            )
        }

        Gap(9)
        // ---- 后台与权限自检 ----
        VCard(pad = 16) {
            CardHead("后台与权限自检", icon = R.drawable.ic_v_bell)
            Spacer(Modifier.height(6.dp))
            var permTick by remember { mutableStateOf(0) }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
                    if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) permTick++
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }
            val ignoreTick = permTick
            val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
            val notifOk = if (Build.VERSION.SDK_INT >= 33) {
                ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else nm?.areNotificationsEnabled() ?: true
            val pm = ctx.getSystemService(android.os.PowerManager::class.java)
            val battOk = pm?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false
            val installOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.packageManager.canRequestPackageInstalls() else true
            if (ignoreTick < 0) Text("")

            if (st.watching) {
                val beat = vm.repo.store.lastWatchBeatAt
                val ageSec = if (beat > 0L) (System.currentTimeMillis() - beat) / 1000L else -1L
                val beatOk = ageSec in 0..120
                Text(
                    if (beatOk) "离车提醒后台心跳正常（${ageSec} 秒前）" else "离车提醒后台心跳已中断，正在重新拉起值守服务…",
                    style = T.micro.copy(fontSize = 11.sp),
                    color = if (beatOk) D.ink3 else D.warn
                )
                if (!beatOk) {
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        runCatching { cn.imartin.leaplite.svc.WatchService.start(ctx) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            PermCheckRow("通知权限", if (notifOk) "已开启" else "未开启", notifOk, "去设置") {
                val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                ctx.startActivity(i)
            }
            PermCheckRow("电池优化白名单", if (battOk) "已在白名单" else "未加白名单", battOk, "去设置") {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                }.onFailure {
                    ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
            PermCheckRow("自启动与后台保活", "需在系统详情手动允许", null, "应用详情") {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
            }
            PermCheckRow("安装未知来源应用", if (installOk) "已允许" else "未允许", installOk, "去设置") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
                }
            }
            PermCheckRow("通知铃声与震动", "由系统渠道「解锁提醒」管理", null, "调整铃声") {
                val i = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                i.putExtra(Settings.EXTRA_CHANNEL_ID, cn.imartin.leaplite.svc.Notifier.CH_ALERT)
                ctx.startActivity(i)
            }
            Spacer(Modifier.height(4.dp))
            LinkRow("信号自检（原数据自检）", "查看") { go("diag") }
            DiagReportSection(st, vm)
            Spacer(Modifier.height(8.dp))
            Text(
                "可在通知栏添加快捷开关磁贴；长按桌面图标弹出快捷菜单。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 16.sp),
                color = D.ink3
            )
        }

        Gap(9)
        VCard(pad = 16) {
            CardHead("数据备份与恢复", if (st.ledgerDays > 0) "${st.ledgerDays} 天记录" else "暂无记录", icon = R.drawable.ic_v_chart, note = "CSV 可直接用 Excel 打开，换机或清数据前建议先导一份")
            Btn("导出账本 CSV", primary = true) { vm.exportLedger() }
            Spacer(Modifier.height(8.dp))
            Btn("从 CSV 导入恢复", primary = false) {
                pickCsv.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/csv", "application/vnd.ms-excel"))
            }
            Spacer(Modifier.height(8.dp))
            Text("导出走系统分享保存；重复导入自动跳过已有记录。", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)

            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(1.dp).background(D.line))
            Text("本机数据维护", style = T.capM.copy(fontSize = 12.5.sp), color = D.ink2)
            Spacer(Modifier.height(10.dp))
            Btn("恢复默认设置", primary = false) {
                vm.askConfirm("恢复默认设置？", "主题、快捷按钮、胎压单位、地图偏好和防误触开关将恢复初始值；登录状态、操作密码和账本数据不受影响。", "恢复默认") {
                    vm.resetSettingsDefaults()
                }
            }
            Spacer(Modifier.height(8.dp))
            Btn("清空本车账本快照", primary = false) {
                vm.askConfirm("清空本车账本？", "将删除当前车辆的每日快照、充电采样和月度统计（已导出的 CSV 不受影响），不可撤销。", "确认清空") {
                    vm.clearLedgerData()
                }
            }
            Spacer(Modifier.height(8.dp))
            Btn("清空操作记录", primary = false) {
                vm.askConfirm("清空操作记录？", "清空本机记录的车控与设置操作日志，不影响车辆云端历史。", "确认清空") {
                    vm.clearOpsWithNotice()
                }
            }
        }
        Gap(9)
        // ---- 关于轻驭 ----
        VCard(pad = 16) {
            CardHead("关于轻驭", "GPL v3", icon = R.drawable.ic_v_shield)
            Text(
                "非官方第三方客户端，续航与费用估算仅供参考，以仪表和电表为准。账号凭证加密存于本机密钥库，数据只存本机。",
                style = T.cap.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(8.dp))
            LinkRow("项目主页（GitHub）", "查看源码") { vm.openUrl(UpdateChecker.PROJECT_PAGE) }
            LinkRow("更新记录与历史版本", "Releases") { vm.openReleasePage() }
            LinkRow("开源许可（GPL v3）", "协议全文") { vm.openUrl(UpdateChecker.LICENSE_PAGE) }
            if (st.recentErrors.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("最近错误摘要（已脱敏）：", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)
                Spacer(Modifier.height(4.dp))
                st.recentErrors.take(2).forEach { line ->
                    Text(
                        line,
                        style = T.micro.copy(fontSize = 10.sp),
                        color = D.ink2,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        EmptyHint("轻驭 ${appVersion()} · 单机版，不采集任何数据")
    }
}

/** 版本号只从安装包读，页面不写死，避免和 build.gradle.kts 对不上。 */
@Composable
private fun appVersion(): String {
    val ctx = LocalContext.current
    return remember {
        runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        }.getOrNull() ?: ""
    }
}

@Composable
private fun PinInput(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    Column(modifier) {
        Text(label, style = T.micro.copy(fontSize = 11.5.sp, letterSpacing = 0.2.sp), color = D.ink3)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(D.bg)
                .padding(horizontal = 13.dp, vertical = 11.dp)
        ) {
            var pinFocused by remember { mutableStateOf(false) }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = T.h2.copy(color = D.ink),
                cursorBrush = SolidColor(D.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().onFocusChanged { pinFocused = it.isFocused },
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty() && !pinFocused) Text("••••", style = T.h2, color = D.ink3, maxLines = 1)
                        inner()
                    }
                }
            )
        }
    }
}

@Composable
private fun PermCheckRow(title: String, status: String, ok: Boolean?, actionText: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = T.capM.copy(fontSize = 13.sp), color = D.ink)
                Spacer(Modifier.height(2.dp))
                Text(
                    status,
                    style = T.cap.copy(fontSize = 11.sp),
                    color = when (ok) {
                        true -> D.accent
                        false -> D.warn
                        null -> D.ink3
                    }
                )
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(D.accentSoft)
                    .pressable(onClick = onAction)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(actionText, style = T.capM.copy(fontSize = 11.5.sp), color = D.accent)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
    }
}

@Composable
private fun LinkRow(title: String, actionLabel: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = T.capM.copy(fontSize = 13.sp), color = D.ink, modifier = Modifier.weight(1f))
        Text("$actionLabel ›", style = T.cap.copy(fontSize = 12.sp), color = D.accent)
    }
}

/** 月度账本下钻：显示该月每天的可还原耗电，再点某一天直接打开统一的「每日详情」弹窗。 */
@Composable
private fun MonthDetailDialog(monthKey: String, vm: MainViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val vin = vm.repo.vin()
    val days by produceState<List<ConsumptionDay>?>(null, monthKey, vin) {
        value = withContext(Dispatchers.IO) { Ledger.consumptionDays(ctx, vin, limit = 31, monthPrefix = monthKey) }
    }
    var openDay by remember { mutableStateOf<ConsumptionDay?>(null) }
    val detailCache by produceState<cn.imartin.leaplite.data.DayDetail?>(null, openDay) {
        value = openDay?.let { d -> withContext(Dispatchers.IO) { Ledger.dayDetail(ctx, vin, d) } }
    }

    Dialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .clip(shape)
                .background(D.card)
                .border(1.dp, D.line, shape)
                .padding(18.dp)
        ) {
            val m = monthKey.substringAfterLast('-').toIntOrNull() ?: 0
            Text("${monthKey.take(4)}年${m}月 · 每日明细", style = T.h2.copy(fontSize = 16.sp), color = D.ink)
            Spacer(Modifier.height(6.dp))
            Text(
                "点击任意一天可查看当天里程起止与充电、操作记录。没有记录的日期表示当天无快照或跨了超过 3 天未同步。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 16.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(12.dp))
            val list = days
            when {
                list == null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text("正在读取…", style = T.cap, color = D.ink3)
                }
                list.isEmpty() -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text("这个月还没有可还原的每日数据", style = T.cap, color = D.ink3)
                }
                else -> Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    list.forEachIndexed { idx, d ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { openDay = d }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(d.day, style = T.capM.copy(fontSize = 13.sp), color = D.ink)
                                Text(
                                    "行驶 ${String.format(Locale.CHINA, "%.0f", d.km)} km · 充电 ${String.format(Locale.CHINA, "%.1f", d.chargedKwh)} 度",
                                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                    color = D.ink3
                                )
                            }
                            Text(
                                "${String.format(Locale.CHINA, "%.1f", d.usedKwh)} 度",
                                style = T.capM.copy(fontSize = 12.sp),
                                color = D.accent
                            )
                        }
                        if (idx < list.lastIndex) Spacer(Modifier.height(1.dp).fillMaxWidth().background(D.line))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Btn("关闭", primary = false, onClick = onClose)
        }
    }

    openDay?.let { d ->
        DayDetailDialog(day = d, detail = detailCache, onClose = { openDay = null }, onCopy = {
            val text = buildString {
                appendLine("${d.day} 耗电摘要")
                appendLine("行驶 ${String.format(Locale.CHINA, "%.1f", d.km)} km · 估算耗电 ${String.format(Locale.CHINA, "%.1f", d.usedKwh)} kWh")
                detailCache?.let { dd ->
                    appendLine("当日充电 ${dd.charges.size} 次 · 本机操作 ${dd.ops.size} 条")
                }
            }
            clipboardSafeCopy(ctx, text)
            vm.note("当日摘要已复制")
        })
    }
}

private fun clipboardSafeCopy(ctx: android.content.Context, text: String) {
    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    cm?.setPrimaryClip(android.content.ClipData.newPlainText("每日耗电摘要", text))
}

private val SIG: Map<String, String> = mapOf(
    "2" to "经度", "3" to "纬度", "1" to "车端时间",
    "100003" to "电量%", "1204" to "电量(整)", "2188" to "续航", "3260" to "续航(高速标准)",
    "1318" to "总里程", "1319" to "车速", "1010" to "档位",
    "1298" to "门锁", "1277" to "主驾门", "1278" to "副驾门", "1279" to "左后门", "1280" to "右后门",
    "1281" to "后备箱", "1693" to "窗1", "1694" to "窗2", "1695" to "窗3", "1696" to "窗4",
    "644" to "窗开度左前", "865" to "窗开度右前", "645" to "窗开度左后", "866" to "窗开度右后",
    "1724" to "遮阳帘", "1718" to "天窗",
    "2646" to "胎压左前", "2653" to "胎压右前", "2660" to "胎压左后", "2667" to "胎压右后",
    "2641" to "胎压报左前", "2648" to "胎压报右前", "2655" to "胎压报左后", "2662" to "胎压报右后",
    "1149" to "充电枪", "1177" to "充电电压", "1178" to "充电电流", "1200" to "剩余充电分钟",
    "1182" to "电池最低温", "1186" to "电池加热", "48" to "健康充电",
    "1938" to "空调开关", "3713" to "空调模式", "2183" to "设定温度左", "2184" to "设定温度右",
    "1349" to "车内温度", "1941" to "风量", "1943" to "内外循环", "1945" to "前挡除霜",
    "2100" to "主驾加热", "2101" to "主驾通风", "2118" to "副驾加热", "2119" to "副驾通风",
    "1816" to "方向盘加热", "1624" to "方向盘余时", "49" to "左镜加热", "50" to "右镜加热",
    "3636" to "停车监控", "3638" to "驻车照片", "1255" to "防盗",
    "1348" to "加热功率", "3736" to "充满截断", "3737" to "预约跳过",
    "1946" to "后风挡加热", "1197" to "直流快充枪", "1480" to "电子手刹",
    "2669" to "极速降温中", "2681" to "极速升温中", "1258" to "整车就绪", "1944" to "车辆状态码",
    "1879" to "二排左加热", "1880" to "二排右加热", "3727" to "二排左通风", "3728" to "二排右通风",
    "12276" to "三排左加热", "12277" to "三排右加热",
    "47" to "充电插枪", "1256" to "远程会话", "1939" to "空调模式(旧)",
    "2189" to "泊车辅助", "2190" to "纬度2", "2191" to "经度2",
    "12054" to "限速开关", "6047" to "限速单位", "6048" to "限速值",
    "2956" to "燃油加热档",
    "3235" to "油量%", "3263" to "油量毫升",
    "3257" to "纯电续航(城市标准)", "3256" to "燃油续航(城市标准)", "3258" to "综合续航(城市标准)",
    "3259" to "燃油续航(高速标准)", "3261" to "综合续航(高速标准)", "3262" to "续航标准编号",
    "sts" to "车端上报时刻"
)

@Composable
fun DiagScreen(s: cn.imartin.leaplite.data.CarState?, repo: Repo) {
    var hidden by remember { mutableStateOf(repo.store.hiddenSignals) }
    val raw = s?.raw ?: emptyMap()
    Screen {

        VCard(pad = 16) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${raw.size}", style = T.numBig.copy(fontSize = 28.sp), color = D.ink)
                Text(
                    " 项数据",
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = D.ink3,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "车端上报时刻 ${s?.sts?.toLong() ?: 0}",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }
        Gap(9)
        VCard(pad = 16) {
            CardHead("全部车况字段", "${raw.size} 项 · 点按标灰/恢复")
            val keys = raw.keys.sortedBy { it.toIntOrNull() ?: 999999 }
            if (keys.isEmpty()) EmptyHint("还没有读到车况")
            keys.forEachIndexed { idx, k ->
                val isHidden = hidden.contains(k)
                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = if (isHidden) hidden - k else hidden + k
                            hidden = next
                            repo.store.hiddenSignals = next
                        }
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        SIG[k] ?: "未命名数据",
                        style = T.capM.copy(fontSize = 12.sp),
                        color = if (isHidden) D.ink3 else D.ink,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "#$k",
                        style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp),
                        color = D.ink3,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Text(
                        String.format(Locale.CHINA, "%.2f", raw[k] ?: 0.0),
                        style = T.capM.copy(fontSize = 12.sp),
                        color = if (isHidden) D.ink3 else D.accent
                    )
                }
            }
        }
        Gap(9)
        EmptyHint("已命名 ${raw.keys.count { SIG.containsKey(it) }}/${raw.size} 项 · 标灰 ${hidden.size} 项")
    }
}

/** 设置行里的小步进键：30dp 圆点，比 Kit 的 44dp StepButton 更适合塞进一行。 */
@Composable
private fun MiniStep(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (enabled) D.accentSoft else D.bg)
            .pressable(enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = T.capM.copy(fontSize = 15.sp), color = if (enabled) D.accent else D.ink3)
    }
}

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
        Gap(8)

        // 电量主图
        VCard(pad = 12) {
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
        Gap(8)

        Section("里程与电耗")
        // 四格
        VCard(pad = 12) {
            CardHead(
                "近 7 天数据",
                "本机采样",
                note = "里程按总里程差值算；电耗来自云端周报")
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
        Gap(8)

        // 每日里程
        VCard(pad = 12) {
            CardHead(
                "每日里程",
                peak?.let { if (it.second > 0) "峰值 ${it.second.toInt()} km · ${dayName(it.first)}" else "还没有里程" })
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
        Gap(8)

        // 上周能耗拆分
        VCard(pad = 12) {
            CardHead(
                "上周能耗拆分",
                t?.rank?.let { r -> "超过 " + r.trimEnd('%') + "% 车主" } ?: "云端周报",
                note = "云端周报口径，按驱动、空调、其它拆分")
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
        Gap(8)

        Section("电池")
        // 电池健康度 SoH 估算
        VCard(pad = 12) {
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
                note = "官方能耗 ÷ 电量降幅，取近 30 次中位数")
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
        Gap(8)
        // 近六周电耗
        VCard(pad = 12) {
            CardHead("近六周百公里电耗", t?.weekly?.lastOrNull()?.let {
                String.format(Locale.CHINA, "本周 %.1f", it.second)
            })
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
        Gap(8)

        Section("账本")
        // 月度账本：本机 SQLite，按天存快照，按月聚合
        VCard(pad = 12) {
            val months = st.ledger
            val cur = months.lastOrNull()
            var drillMonth by remember { mutableStateOf<String?>(null) }
            CardHead(
                "月度账本",
                if (st.ledgerDays >= 2) "本机 ${st.ledgerDays} 天记录" else "攒两天就有",
                icon = R.drawable.ic_v_chart)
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
                list.isEmpty() -> Box(Modifier.fillMaxWidth().height(168.dp), contentAlignment = Alignment.Center) {
                    EmptyState(
                        text = "这个月还没有可还原的每日数据",
                        sub = "每次刷新会存一份电量与里程快照，攒下就能按天还原",
                        icon = R.drawable.ic_v_chart
                    )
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
            Btn("关闭", onClick = onClose)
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



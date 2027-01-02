package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.ChargeDetail
import cn.imartin.leaplite.data.ChargeSession
import cn.imartin.leaplite.data.ConsumptionDay
import cn.imartin.leaplite.data.DayDetail
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.PeriodStat
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class HistoryTab(val title: String, val label: String) {
    Charges("充电记录", "充电"),
    Days("每日耗电", "耗电"),
    Months("月度账本", "月度"),
    Ops("操作流水", "操作"),
    Scenes("场景触发", "场景")
}

/**
 * 记录总页：充电、每日耗电、月度账本、操作流水、场景触发全在这一页，
 * 列表入口传入所属类别，仍可在页内切换。
 * 各列表的上限只在这里放宽，原页面仍保留最近几条的紧凑口径。
 */
@Composable
fun HistoryAllScreen(st: Ui, vm: MainViewModel, initial: HistoryTab) {
    val ctx = LocalContext.current
    val vin = vm.repo.vin()
    var tab by rememberSaveable(initial) { mutableStateOf(initial) }
    var selectedCharge by remember { mutableStateOf<ChargeSession?>(null) }
    var selectedDay by remember { mutableStateOf<ConsumptionDay?>(null) }
    var selectedMonth by remember { mutableStateOf<String?>(null) }

    // 切到操作流水时重读一次，别拿上次会话的列表冒充这次
    LaunchedEffect(tab) {
        if (tab == HistoryTab.Ops) vm.reloadOps()
        if (tab == HistoryTab.Scenes) vm.reloadSceneLogs()
    }

    val charges by produceState<List<ChargeSession>>(emptyList(), vin) {
        value = withContext(Dispatchers.IO) { Ledger.sessions(ctx, vin, 200, 0.0) }
    }
    val days by produceState<List<ConsumptionDay>>(emptyList(), vin) {
        value = withContext(Dispatchers.IO) { Ledger.consumptionDays(ctx, vin, 365) }
    }
    val months by produceState<List<Pair<String, PeriodStat>>>(emptyList(), vin) {
        value = withContext(Dispatchers.IO) { Ledger.monthList(ctx, vin, 60) }
    }

    Screen {
        VCard(pad = 12) {
            CardHead(
                tab.title,
                when (tab) {
                    HistoryTab.Charges -> "${charges.size} 次充电"
                    HistoryTab.Days -> "${days.size} 天耗电"
                    HistoryTab.Months -> "${months.size} 个月"
                    HistoryTab.Ops -> "${st.ops.size} 条操作"
                    HistoryTab.Scenes -> "${st.sceneLogs.size} 条触发"
                },
                icon = R.drawable.ic_v_clock
            )
            Seg(HistoryTab.entries.map { it.label }, tab.ordinal) { tab = HistoryTab.entries[it] }
            Spacer(Modifier.height(8.dp))
            Text(
                when (tab) {
                    HistoryTab.Charges -> "本机快照合并出来的每次充电，最多 200 次；点一条看分段详情与花费。"
                    HistoryTab.Days -> "按日末电量差加回充电量估算，最多 365 天；点一天看当天里程、充电段与行程。"
                    HistoryTab.Months -> "只列真正留下过快照的月份，最多 60 个月；点一个月看当月每日明细。"
                    HistoryTab.Ops -> "车控、刷新、改设置、登录都会留一条，最多 200 条；点一条展开类别与原因。"
                    HistoryTab.Scenes -> "车开进圈内并停稳后留一条，本机全量；失败的会标黄。"
                },
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                color = D.ink3
            )
        }
        Gap(8)

        if (tab == HistoryTab.Charges) {
            VCard(pad = 12) {
                if (charges.isEmpty()) {
                    Text(
                        "插枪后多刷新几次，电量上涨的一段会合成一次充电（只存本机）。",
                        style = T.cap.copy(fontSize = 12.sp),
                        color = D.ink3
                    )
                } else {
                    charges.forEachIndexed { i, it ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .pressable { selectedCharge = it }
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(D.accentSoft),
                                contentAlignment = Alignment.Center
                            ) { VIcon(R.drawable.ic_v_bolt, 15, D.accent) }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${dayOf(it.startTs)} · ${n0(it.startSoc)}% → ${n0(it.endSoc)}%",
                                    style = T.capM.copy(fontSize = 12.sp),
                                    color = D.ink
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    buildString {
                                        append("${String.format(Locale.CHINA, "%.1f", it.kwh)} kWh")
                                        append(" · ${it.minutes} 分钟")
                                        it.avgKw?.takeIf { k -> k > 0 }?.let { k ->
                                            append(" · ${String.format(Locale.CHINA, "%.1f", k)} kW")
                                        }
                                    },
                                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                    color = D.ink3
                                )
                            }
                            Text(
                                "≈${String.format(Locale.CHINA, "%.0f", it.fee)} 元",
                                style = T.capM.copy(fontSize = 12.sp),
                                color = D.ink2
                            )
                            Spacer(Modifier.width(2.dp))
                            Text("›", style = T.capM.copy(fontSize = 17.sp), color = D.ink3)
                        }
                    }
                }
            }
        } else if (tab == HistoryTab.Days) {
            VCard(pad = 12) {
                if (days.isEmpty()) {
                    Text(
                        "每天留下里程和电量快照后自动估算当日耗电（只存本机）。",
                        style = T.cap.copy(fontSize = 12.sp),
                        color = D.ink3
                    )
                } else {
                    days.forEachIndexed { i, it ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .pressable { selectedDay = it }
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(D.accentSoft),
                                contentAlignment = Alignment.Center
                            ) { VIcon(R.drawable.ic_v_chart, 15, D.accent) }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${dayOf(it.endTs)} · ${n0(it.km)} km",
                                    style = T.capM.copy(fontSize = 12.sp),
                                    color = D.ink
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    buildString {
                                        append("${n0(it.startSoc)}% → ${n0(it.endSoc)}%")
                                        val efficiency = it.efficiencyKwh100
                                        if (efficiency != null) {
                                            append(" · ")
                                            append(String.format(Locale.CHINA, "%.1f", efficiency))
                                            append(" kWh/100km")
                                        } else if (it.km < 1.0) {
                                            append(" · 驻车/车内用电")
                                        }
                                    },
                                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                    color = D.ink3
                                )
                            }
                            Text(
                                "≈${String.format(Locale.CHINA, "%.1f", it.usedKwh)} 度",
                                style = T.capM.copy(fontSize = 12.sp),
                                color = D.ink2
                            )
                            Spacer(Modifier.width(2.dp))
                            Text("›", style = T.capM.copy(fontSize = 17.sp), color = D.ink3)
                        }
                    }
                }
            }
        } else if (tab == HistoryTab.Months) {
            VCard(pad = 12) {
                if (months.isEmpty()) {
                    Text(
                        "每天第一次刷新会记一条里程与电量快照，攒两天就能按月算出跑了多少。",
                        style = T.cap.copy(fontSize = 12.sp),
                        color = D.ink3
                    )
                } else {
                    months.forEachIndexed { i, (key, m) ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .pressable { selectedMonth = key }
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(D.accentSoft),
                                contentAlignment = Alignment.Center
                            ) { VIcon(R.drawable.ic_v_chart, 15, D.accent) }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${m.label} · ${String.format(Locale.CHINA, "%.0f", m.km)} km",
                                    style = T.capM.copy(fontSize = 12.sp),
                                    color = D.ink
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${m.days} 天记录 · 估算充电 ${String.format(Locale.CHINA, "%.0f", m.kwh)} kWh",
                                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                    color = D.ink3
                                )
                            }
                            Text(
                                "≈${String.format(Locale.CHINA, "%.0f", m.fee)} 元",
                                style = T.capM.copy(fontSize = 12.sp),
                                color = D.ink2
                            )
                            Spacer(Modifier.width(2.dp))
                            Text("›", style = T.capM.copy(fontSize = 17.sp), color = D.ink3)
                        }
                    }
                }
            }
        } else if (tab == HistoryTab.Ops) {
            OpsFilterList(st, vm)
        } else {
            VCard(pad = 12) {
                if (st.sceneLogs.isEmpty()) {
                    Text(
                        "车开进圈内并停稳后会在这里留一条记录。",
                        style = T.cap.copy(fontSize = 12.sp),
                        color = D.ink3
                    )
                } else {
                    st.sceneLogs.forEachIndexed { i, line ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        Text(
                            line,
                            style = T.cap.copy(fontSize = 12.sp),
                            color = if (line.contains("失败")) D.warn else D.ink2,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
        Gap(8)
    }

    val selMonth = selectedMonth
    if (selMonth != null) {
        MonthDetailDialog(monthKey = selMonth, vm = vm, onClose = { selectedMonth = null })
    }

    val selDay = selectedDay
    if (selDay != null) {
        val detail by produceState<DayDetail?>(null, selDay) {
            value = withContext(Dispatchers.IO) { Ledger.dayDetail(ctx, vin, selDay) }
        }
        DayDetailDialog(
            day = selDay,
            detail = detail,
            onClose = { selectedDay = null },
            onCopy = { vm.note("已复制") }
        )
    }

    val selCharge = selectedCharge
    if (selCharge != null) {
        val detail by produceState<ChargeDetail?>(null, selCharge) {
            value = withContext(Dispatchers.IO) { Ledger.chargeDetail(ctx, vin, selCharge) }
        }
        ChargeDetailDialog(
            session = selCharge,
            detail = detail,
            defaultPrice = st.priceYuan,
            onSetPrice = { p -> vm.setChargePrice(selCharge.startTs, p) },
            onClose = { selectedCharge = null },
            onCopy = { vm.note("已复制") }
        )
    }
}

/** 卡片右下角的「查看全部」入口：一行小字 + 箭头，跟卡片正文同轴。 */
@Composable
fun SeeAllRow(text: String, onClick: () -> Unit) {
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .pressable { onClick() }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        Text(text, style = T.capM.copy(fontSize = 11.5.sp), color = D.accent)
        Spacer(Modifier.width(3.dp))
        Text("›", style = T.capM.copy(fontSize = 15.sp), color = D.accent)
    }
}

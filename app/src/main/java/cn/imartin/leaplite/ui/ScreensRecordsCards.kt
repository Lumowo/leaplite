package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.ChargeDetail
import cn.imartin.leaplite.data.ChargeSession
import cn.imartin.leaplite.data.ConsumptionDay
import cn.imartin.leaplite.data.DayDetail
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * 统计页专用的三张卡：油箱、充电历史、耗电历史。
 *
 * 原先油箱、充电历史、耗电历史都挂在充电页上，那页一半是操作一半是报表。
 * 现在操作留在充电页（开始/停止、充电上限、预约、养护），这三张只认数据，
 * 跟着统计页走；点条目开的还是原来那两个详情弹窗。
 */

/** 统计页卡片上每块历史最多先摆几条，剩下的走「查看全部」那一页。 */
private const val CARD_ROWS = 3

/** 增程版才有油箱：纯电车不会回报油量，这一整块直接不出现。 */
@Composable
internal fun FuelCard(s: CarState?) {
    val fuel = s?.fuelPct ?: return
    VCard(pad = 12) {
        val low = fuel < 15
        CardHead(
            "油箱",
            if (low) "建议加油" else "剩余 ${n0(fuel)}%",
            accent = low,
            icon = R.drawable.ic_v_fuel,
            note = "仅增程版显示；油电合计＝纯电续航＋燃油续航。")
        MiniStats(
            listOf(
                MiniSpec(R.drawable.ic_v_fuel, n0(fuel), "%", "油量"),
                MiniSpec(R.drawable.ic_v_gear, n0(s.fuelRange), "km", "加油能跑"),
                MiniSpec(R.drawable.ic_v_battery, n0(s.totalRange), "km", "油电合计")
            ),
            tint = D.ink3
        )
    }
}

/** 充电历史：本机快照合并出来的每次充电（电量连续上升算一次）。 */
@Composable
internal fun ChargeHistoryCard(st: Ui, vm: MainViewModel, openHistory: (HistoryTab) -> Unit) {
    val ctx = LocalContext.current
    var selectedCharge by remember { mutableStateOf<ChargeSession?>(null) }
    val list = st.sessions

    VCard(pad = 12) {
        CardHead(
            "充电历史",
            when {
                list.isEmpty() -> "插枪后刷新几次"
                else -> "近 ${list.size} 次 · 先列 ${minOf(list.size, CARD_ROWS)} 条"
            },
            icon = R.drawable.ic_v_bolt)
        if (list.isEmpty()) {
            Text(
                "插枪后多刷新几次，电量上涨的一段会合成一次充电（只存本机）。",
                style = T.cap.copy(fontSize = 12.sp),
                color = D.ink3
            )
        } else {
            list.take(CARD_ROWS).forEachIndexed { i, it ->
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
                                if (it.priceManual) {
                                    append(" · 电价 ${String.format(Locale.CHINA, "%.2f", it.price)}")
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
                    Text(
                        "›",
                        style = T.capM.copy(fontSize = 17.sp),
                        color = D.ink3
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "按电量涨幅估算（满充约 ${st.packKwh.toInt()} 度 · 默认 " +
                    String.format(Locale.CHINA, "%.2f", st.priceYuan) + " 元/度），每次可单独设价，非官方账单。",
                style = T.micro.copy(fontSize = 10.5.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                color = D.ink3
            )
            SeeAllRow("查看全部 ${list.size} 次") { openHistory(HistoryTab.Charges) }
        }
    }

    val session = selectedCharge
    if (session != null) {
        val detail by produceState<ChargeDetail?>(null, session) {
            value = Ledger.chargeDetail(ctx, vm.repo.vin(), session)
        }
        ChargeDetailDialog(
            session = session,
            detail = detail,
            defaultPrice = st.priceYuan,
            onSetPrice = { p -> vm.setChargePrice(session.startTs, p) },
            onClose = { selectedCharge = null },
            onCopy = { vm.note("已复制") }
        )
    }
}

/** 耗电历史：按日末 SOC 差 + 当日充电量还原，和充电历史用同一套本机快照。 */
@Composable
internal fun ConsumptionHistoryCard(st: Ui, vm: MainViewModel, openHistory: (HistoryTab) -> Unit) {
    val ctx = LocalContext.current
    var selectedDay by remember { mutableStateOf<ConsumptionDay?>(null) }
    val consumption = st.consumptions

    VCard(pad = 12) {
        CardHead(
            "耗电历史",
            when {
                consumption.isEmpty() -> "多攒几天里程和电量"
                else -> "近 ${consumption.size} 天 · 先列 ${minOf(consumption.size, CARD_ROWS)} 天"
            },
            icon = R.drawable.ic_v_chart)
        run {
            val boostUntil = st.boostUntil
            val nowTick = remember(boostUntil) { mutableStateOf(System.currentTimeMillis()) }
            LaunchedEffect(boostUntil) {
                while (boostUntil > System.currentTimeMillis()) {
                    nowTick.value = System.currentTimeMillis()
                    delay(30_000L)
                }
                nowTick.value = System.currentTimeMillis()
            }
            val leftMin = ((boostUntil - nowTick.value) / 60_000L).coerceAtLeast(0L)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(D.bg)
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("行程自动记录", style = T.capM.copy(fontSize = 11.5.sp), color = D.ink)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (leftMin > 0L) "20 秒一次读云端缓存，不唤醒车辆"
                        else "行驶中自动采样，短途起终点可开加速",
                        style = T.micro.copy(fontSize = 9.5.sp),
                        color = if (leftMin > 0L) D.accent else D.ink3
                    )
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(D.accentSoft)
                        .pressable { if (leftMin > 0L) vm.stopBoost() else vm.boostTrips(30) }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        if (leftMin > 0L) "停止 · 剩${leftMin}分" else "加速30分",
                        style = T.capM.copy(fontSize = 10.5.sp),
                        color = D.accent
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (consumption.isEmpty()) {
            Text(
                "每天留下里程和电量快照后自动估算当日耗电（只存本机）。",
                style = T.cap.copy(fontSize = 12.sp),
                color = D.ink3
            )
        } else {
            consumption.take(CARD_ROWS).forEachIndexed { i, it ->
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
                    Text(
                        "›",
                        style = T.capM.copy(fontSize = 17.sp),
                        color = D.ink3
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "按日末电量差加回充电量估算（含空调与驻车用电），非车端行程电耗。",
                style = T.micro.copy(fontSize = 10.5.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                color = D.ink3
            )
            SeeAllRow("查看全部 ${consumption.size} 天") { openHistory(HistoryTab.Days) }
        }
    }

    val day = selectedDay
    if (day != null) {
        val detail by produceState<DayDetail?>(null, day) {
            value = Ledger.dayDetail(ctx, vm.repo.vin(), day)
        }
        DayDetailDialog(
            day = day,
            detail = detail,
            onClose = { selectedDay = null },
            onCopy = { vm.note("已复制") }
        )
    }
}

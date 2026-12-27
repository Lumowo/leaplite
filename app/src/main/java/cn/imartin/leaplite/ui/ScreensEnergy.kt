package cn.imartin.leaplite.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.ChargeDetail
import cn.imartin.leaplite.data.ChargeSession
import cn.imartin.leaplite.data.ConsumptionDay
import cn.imartin.leaplite.data.DayDetail
import cn.imartin.leaplite.data.TripRecord
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.OpLog
import cn.imartin.leaplite.data.Sample
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun EnergyScreen(st: Ui, s: CarState?, vm: MainViewModel) {
    var target by remember { mutableStateOf(st.plan?.percent ?: 80) }
    val begins = listOf("22:00", "23:00", "00:00")
    val ends = listOf("06:00", "07:00", "08:00")
    var begin by remember { mutableStateOf(begins.indexOf(st.plan?.begin).let { if (it < 0) 0 else it }) }
    var end by remember { mutableStateOf(ends.indexOf(st.plan?.end).let { if (it < 0) 2 else it }) }
    LaunchedEffect(st.plan) {
        st.plan?.let { p ->
            begins.indexOf(p.begin).takeIf { it >= 0 }?.let { begin = it }
            ends.indexOf(p.end).takeIf { it >= 0 }?.let { end = it }
        }
    }
    val currentVehicle = st.vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: st.vehicles.firstOrNull()
    val capabilities = cn.imartin.leaplite.data.CarModel.capabilities(currentVehicle, s)
    val now = rememberNow()
    val week = Sample.within(st.history, 7, now)
    val series = Sample.dailySoc(week, 7, now)

    // 预热：开关显示车端真实状态；刚按下去的那一下先乐观显示，等车况回来再对齐
    val heating = s?.batteryHeat == true || (s?.ptcKw ?: 0.0) > 0
    var ptcAsk by remember { mutableStateOf(false) }
    var ptcPending by remember { mutableStateOf<Boolean?>(null) }
    var ptcAt by remember { mutableStateOf(0L) }
    var selectedDay by remember { mutableStateOf<ConsumptionDay?>(null) }
    var selectedCharge by remember { mutableStateOf<ChargeSession?>(null) }
    LaunchedEffect(heating, ptcPending) {
        if (ptcPending != null && heating == ptcPending) ptcPending = null
    }
    LaunchedEffect(ptcPending, ptcAt) {
        val want = ptcPending ?: return@LaunchedEffect
        delay(if (want) 25_000 else 9_000)
        ptcPending = null
    }

    Screen(onRefresh = { vm.refresh(); vm.loadPlan() }, refreshing = st.loading || st.planBusy) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    "能耗",
                    style = T.h1.copy(
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        letterSpacing = (-0.2).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = D.ink
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append(
                            when {
                                s?.charging == true -> "充电中"
                                (s?.chargeConn ?: 0) in 1..4 -> "已插枪 · 未充电"
                                else -> "未插枪"
                            }
                        )
                    },
                    style = T.micro.copy(fontSize = 10.sp),
                    color = D.ink3
                )
                StaleLine(st.updatedAt)
            }
        }
        Gap(9)

        // 充电主卡：电量环 + 关键充电指标，开始/停止操作放在首屏
        val charging = s?.charging == true
        val plugged = (s?.chargeConn ?: 0) in 1..4
        val connectorText = when {
            s?.dcFast == true -> "直流快充"
            plugged -> "交流慢充"
            else -> "未连接"
        }
        VCard(pad = 16) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RingGauge(
                    ratio = ((s?.soc ?: 0.0) / 100.0).toFloat(),
                    size = 84,
                    stroke = 8,
                    color = if (charging) D.accent else D.accent.copy(alpha = 0.55f),
                    track = D.line
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            n0(s?.soc),
                            style = T.display.copy(
                                fontSize = 22.sp,
                                lineHeight = 26.sp,
                                letterSpacing = (-1.1).sp
                            ),
                            color = D.ink
                        )
                        Text(
                            "%",
                            style = T.capM.copy(fontSize = 11.sp),
                            color = D.ink3,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "剩余续航",
                            style = T.cap.copy(fontSize = 11.sp),
                            color = D.ink3
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (plugged) D.accentSoft else D.bg)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                connectorText,
                                style = T.micro.copy(fontSize = 9.sp),
                                color = if (plugged) D.accent else D.ink3,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(Modifier.height(1.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            n0(s?.range),
                            style = T.num.copy(fontSize = 24.sp, letterSpacing = (-1.1).sp),
                            color = D.ink
                        )
                        Text(
                            " km",
                            style = T.cap.copy(fontSize = 11.sp),
                            color = D.ink3,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Bar(
                        ratio = ((s?.soc ?: 0.0) / 100.0).toFloat(),
                        tint = if (charging) D.accent else D.accent.copy(alpha = 0.45f),
                        height = 5
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
            Spacer(Modifier.height(8.dp))

            MiniStats(
                listOf(
                    MiniSpec(
                        R.drawable.ic_v_bolt,
                        if ((s?.chargeKw ?: 0.0) > 0) n1(s?.chargeKw) else if (charging) "0.0" else "—",
                        if (charging) "kW" else "",
                        "实时功率"
                    ),
                    MiniSpec(
                        R.drawable.ic_v_clock,
                        when {
                            charging && s?.chargeMin != null -> "${s.chargeMin}"
                            charging -> "计算中"
                            else -> "—"
                        },
                        if (charging && s?.chargeMin != null) "分" else "",
                        "预计剩余"
                    ),
                    MiniSpec(
                        R.drawable.ic_v_battery,
                        "${st.plan?.percent ?: "—"}",
                        if (st.plan != null) "%" else "",
                        "充电上限"
                    )
                ),
                tint = D.accent
            )

            Spacer(Modifier.height(10.dp))
            if (capabilities.canRemoteChargeSwitch) {
                Btn(if (charging) "停止充电" else "开始充电", primary = !charging) {
                    vm.chargeSwitch(!charging)
                }
            } else {
                Text(
                    "当前车型或共享账号未开放远程开始 / 停止充电；插枪后可在车机或官方 App 操作。",
                    style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
                    color = D.ink3
                )
            }

            if (capabilities.abilities.isEmpty() || capabilities.abilities.contains("53")) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("充电枪电子锁", style = T.cap.copy(fontSize = 11.sp), color = D.ink3, modifier = Modifier.weight(1f))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(D.accentSoft)
                            .pressable {
                                if (s?.charging == true) vm.note("请先停止充电再解锁充电枪")
                                else vm.askConfirm("解锁充电枪？", "确认远程解锁充电枪电子锁？解锁后即可拔枪，请在车辆停稳时操作。", "解锁充电枪") { vm.unlockCharger() }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("解锁充电枪", style = T.capM.copy(fontSize = 11.5.sp), color = D.accent)
                    }
                }
            }
        }
        Gap(9)

        // 电池状态（预热 / 加热功率 / 快慢充都是车端真实数据）
        VCard(pad = 16) {
            CardHead(
                "电池状态",
                when {
                    (s?.ptcKw ?: 0.0) > 0 -> "加热 ${n1(s?.ptcKw)} kW"
                    s?.batteryHeat == true -> "加热待命"
                    s?.dcFast == true -> "快充中"
                    plugged -> "慢充中"
                    else -> null
                },
                accent = (s?.ptcKw ?: 0.0) > 0,
                note = "车端天冷或快充前会自动预热，是否真在加热以功率为准。",
                big = true
            )
            MiniStats(
                listOf(
                    MiniSpec(
                        R.drawable.ic_v_temp,
                        n1(s?.batteryTemp),
                        "°",
                        "电池温度"
                    ),
                    MiniSpec(
                        R.drawable.ic_v_bolt,
                        when {
                            (s?.ptcKw ?: 0.0) > 0 -> "加热"
                            s?.batteryHeat == true -> "待机"
                            else -> "待机"
                        },
                        "",
                        "电池加热"
                    ),
                    MiniSpec(
                        R.drawable.ic_v_wind,
                        if ((s?.ptcKw ?: 0.0) > 0) n1(s?.ptcKw) else "0",
                        "kW",
                        "加热功率"
                    ),
                    MiniSpec(
                        R.drawable.ic_v_battery,
                        if (s?.dcFast == true) "快充" else if ((s?.chargeConn ?: 0) in 1..4) "慢充" else "未插",
                        "",
                        "充电类型"
                    )
                ),
                tint = D.ink3
            )
        }

        // 增程版才有油箱：纯电车不会回报油量，这一整块直接不出现
        if (s?.fuelPct != null) {
            Gap(9)
            VCard(pad = 16) {
                val low = s.fuelPct < 15
                CardHead(
                    "油箱",
                    if (low) "建议加油" else "剩余 ${n0(s.fuelPct)}%",
                    accent = low,
                    icon = R.drawable.ic_v_fuel,
                    note = "仅增程版显示；油电合计＝纯电续航＋燃油续航。",
                    big = true
                )
                MiniStats(
                    listOf(
                        MiniSpec(R.drawable.ic_v_fuel, n0(s.fuelPct), "%", "油量"),
                        MiniSpec(R.drawable.ic_v_gear, n0(s.fuelRange), "km", "加油能跑"),
                        MiniSpec(R.drawable.ic_v_battery, n0(s.totalRange), "km", "油电合计")
                    ),
                    tint = D.ink3
                )
            }
        }
        Gap(9)

        // 充电历史：本机记录合并出来的每次充电（电量连续上升算一次）
        VCard(pad = 16) {
            val list = st.sessions
            CardHead(
                "充电历史",
                when {
                    list.isEmpty() -> "插枪后刷新几次"
                    else -> "近 ${list.size} 次 · 本机"
                },
                icon = R.drawable.ic_v_bolt,
                big = true
            )
            if (list.isEmpty()) {
                Text(
                    "插枪后多刷新几次，电量上涨的一段会合成一次充电（只存本机）。",
                    style = T.cap.copy(fontSize = 12.sp),
                    color = D.ink3
                )
            } else {
                list.forEachIndexed { i, it ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .pressable { selectedCharge = list[i] }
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
                        Text(
                            "›",
                            style = T.capM.copy(fontSize = 17.sp),
                            color = D.ink3
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "按电量涨幅估算（满充约 ${st.packKwh.toInt()} 度 · " + String.format(Locale.CHINA, "%.2f", st.priceYuan) + " 元/度），非官方账单。",
                    style = T.micro.copy(fontSize = 10.5.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                    color = D.ink3
                )
            }
        }
        Gap(9)

        // 耗电历史：按日末 SOC 差 + 当日充电量还原，和充电历史使用同一套本机快照。
        VCard(pad = 16) {
            val consumption = st.consumptions
            CardHead(
                "耗电历史",
                when {
                    consumption.isEmpty() -> "多攒几天里程和电量"
                    else -> "近 ${consumption.size} 天 · 本机估算"
                },
                icon = R.drawable.ic_v_chart,
                big = true
            )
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
                        .clip(RoundedCornerShape(11.dp))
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
                consumption.forEachIndexed { i, it ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .pressable { selectedDay = consumption[i] }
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
            }
        }
        Gap(9)

        VCard(pad = 16) {
            CardHead(
                "近 7 天电量",
                if (series.size >= 2) "充电 ${Sample.chargeCount(week)} 次" else "采样中",
                accent = true,
                big = true
            )
            if (series.size < 2) {
                Text("刷新几次车况就会攒出曲线，数据只在本机。", style = T.cap, color = D.ink3)
            } else {
                SparkArea(series.map { it.second }, D.accent, height = 52, floor = 0f)
                XRow(series.map { it.first })
            }
        }
        Gap(9)

        // 充电上限
        VCard(pad = 16) {
            CardHead("充电上限", "$target%", accent = true, big = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (p in listOf(50, 60, 70, 80, 90, 100)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (target == p) D.accent else D.bg)
                            .pressable { target = p },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$p%",
                            style = if (target == p)
                                T.capM.copy(fontSize = 12.sp)
                            else
                                T.cap.copy(fontSize = 12.sp),
                            color = if (target == p) D.onAccent else D.ink2,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Btn("设为 $target%") { vm.setSoc(target) }
            Spacer(Modifier.height(8.dp))
            Text(
                "修改充电上限不会影响已有预约时段。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = D.ink3
            )
        }
        Gap(9)

        // 预约充电
        VCard(pad = 16) {
            CardHead(
                "预约充电",
                st.plan?.let { "${it.begin} – ${it.end}" } ?: "未读取",
                big = true
            )
            VRow("按时间段充电", R.drawable.ic_v_clock, first = true) {
                CarToggle("plan", st.plan?.enable == true) { vm.setPlan(it) }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("开始时间", style = T.cap.copy(fontSize = 11.5.sp), color = D.ink3)
                    Spacer(Modifier.height(7.dp))
                    Seg(begins, begin) { begin = it }
                }
                Column(Modifier.weight(1f)) {
                    Text("结束时间", style = T.cap.copy(fontSize = 11.5.sp), color = D.ink3)
                    Spacer(Modifier.height(7.dp))
                    Seg(ends, end) { end = it }
                }
            }
            Spacer(Modifier.height(13.dp))
            Btn("下发 ${begins[begin]} – ${ends[end]}", primary = false) {
                vm.setPlanWindow(begins[begin], ends[end])
            }
        }
        Gap(9)

        // 充电养护：开始/停止已放到顶部主卡，这里只保留车辆养护开关
        VCard(pad = 16) {
            CardHead("充电养护", "开关状态与车端同步", big = true)
            VRow("健康充电", R.drawable.ic_v_shield, first = true) {
                Text(
                    if (s?.healthyCharge == true) "已开启" else "已关闭",
                    style = T.cap,
                    color = if (s?.healthyCharge == true) D.accent else D.ink3,
                    modifier = Modifier.padding(end = 10.dp)
                )
                CarToggle("healthy", s?.healthyCharge == true) { vm.healthy(it) }
            }
            VRow("电池预热", R.drawable.ic_v_temp) {
                Text(
                    when {
                        (s?.ptcKw ?: 0.0) > 0 -> "正在加热 ${n1(s?.ptcKw)} kW"
                        heating -> "加热中 · 0 功率"
                        ptcPending == true -> "正在启动…"
                        ptcPending == false -> "正在关闭…"
                        else -> "未预热"
                    },
                    style = T.cap,
                    color = if (heating || ptcPending == true) D.accent else D.ink3,
                    modifier = Modifier.padding(end = 10.dp)
                )
                PillToggle(checked = ptcPending ?: heating) { want ->
                    if (want) {
                        // 开之前先说清楚：预热发出去之后不一定关得回来
                        ptcAsk = true
                    } else {
                        ptcPending = false
                        ptcAt = System.currentTimeMillis()
                        vm.ptc(false)
                    }
                }
            }
            if (st.ptcOffTried && heating) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "车端仍在加热，开关已回「开」，温度到位才会停。",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.warn,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "再关一次",
                        style = T.micro.copy(fontSize = 10.sp),
                        color = D.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .pressable { ptcPending = false; ptcAt = System.currentTimeMillis(); vm.ptc(false) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "健康充电建议慢充日常开启；预热留给天冷快充前。",
                style = T.cap.copy(fontSize = 11.sp, lineHeight = 16.sp),
                color = D.ink3
            )
        }
    }

    if (ptcAsk) {
        ConfirmDialog(
            title = "开始电池预热？",
            body = "天冷快充前预热最有效，平时开着较费电。\n\n预热启动后由车端接管，温度到位才会停；手动关不掉时开关会回到「开」并提示你。",
            okText = "开始预热",
            onOk = {
                ptcAsk = false
                ptcPending = true
                ptcAt = System.currentTimeMillis()
                vm.ptc(true)
            },
            onCancel = { ptcAsk = false }
        )
    }

    val ctx = LocalContext.current
    val selected = selectedDay
    if (selected != null) {
        val detail by produceState<DayDetail?>(null, selected) {
            value = Ledger.dayDetail(ctx, vm.repo.vin(), selected)
        }
        DayDetailDialog(
            day = selected,
            detail = detail,
            onClose = { selectedDay = null },
            onCopy = { vm.note("已复制") }
        )
    }

    val selectedChargeSession = selectedCharge
    if (selectedChargeSession != null) {
        val detail by produceState<ChargeDetail?>(null, selectedChargeSession) {
            value = Ledger.chargeDetail(ctx, vm.repo.vin(), selectedChargeSession)
        }
        ChargeDetailDialog(
            session = selectedChargeSession,
            detail = detail,
            onClose = { selectedCharge = null },
            onCopy = { vm.note("已复制") }
        )
    }
}

@Composable
fun SafetyScreen(st: Ui, s: CarState?, vm: MainViewModel) {
    Screen {
        VCard(pad = 16) {
            CardHead(
                "停车监控",
                if (s?.sentry == true) "已布防" else "未开启",
                accent = s?.sentry == true,
                icon = R.drawable.ic_v_shield,
                note = "锁车后原地录像，耗电略增；子账号常无权限",
                big = true
            )
            VRow("监控开关", first = true) {
                CarToggle("sentry", s?.sentry == true) { vm.sentry(it) }
            }
        }

        Gap(9)
        VCard(pad = 16) {
            CardHead("车身状态", big = true)
            VRow("车门", R.drawable.ic_v_unlock, first = true) {
                Text(
                    if (s?.doorsOpen == true) "有门未关" else "全部关闭",
                    style = T.cap,
                    color = if (s?.doorsOpen == true) D.warn else D.ink2
                )
            }
            VRow("门锁", R.drawable.ic_v_lock) {
                Text(
                    if (s?.locked == true) "已上锁" else "未上锁",
                    style = T.cap,
                    color = if (s?.locked == true) D.ink2 else D.warn
                )
            }
            VRow("车窗", R.drawable.ic_v_window) {
                Text(
                    if ((s?.windowsOpen ?: 0) > 0) "${s!!.windowsOpen} 扇开启" else "全部关闭",
                    style = T.cap,
                    color = if ((s?.windowsOpen ?: 0) > 0) D.warn else D.ink2
                )
            }
            VRow("后备箱", R.drawable.ic_v_trunk) {
                Text(
                    if (s?.trunkOpen == true) "开启" else "关闭",
                    style = T.cap,
                    color = if (s?.trunkOpen == true) D.warn else D.ink2
                )
            }
            VRow("遮阳帘", R.drawable.ic_v_sun) {
                Text(if ((s?.sunshade ?: 0) > 50) "已打开" else "已收起", style = T.cap, color = D.ink2)
            }
            VRow("胎压报警", R.drawable.ic_v_tire) {
                Text(
                    if (s?.tireAlarm == true) "有报警" else "正常",
                    style = T.cap,
                    color = if (s?.tireAlarm == true) D.warn else D.ink2
                )
            }
            VRow("防盗报警", R.drawable.ic_v_lock) {
                Text(
                    if ((s?.raw?.get("1255") ?: 0.0) != 0.0) "已开启" else "未开启",
                    style = T.cap,
                    color = D.ink2
                )
            }
            VRow("电子手刹", R.drawable.ic_v_park) {
                Text(
                    when (s?.epb) {
                        true -> "已拉起"
                        false -> "已释放"
                        else -> "未回报"
                    },
                    style = T.cap,
                    color = if (s?.epb == false) D.warn else D.ink2
                )
            }
        }

        Gap(9)
        val photoBmp = remember(st.photo) {
            st.photo?.let { bytes -> runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() }
        }
        VCard(pad = 16) {
            CardHead("驻车照片", if (photoBmp != null) "重新获取" else null, accent = true, onClick = if (photoBmp != null) ({ vm.loadPhoto() }) else null, icon = R.drawable.ic_v_chart, big = true)
            val showBmp = photoBmp
            if (showBmp != null) {
                Image(
                    bitmap = showBmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(D.rIn))
                )
            } else {
                Text(
                    if ((s?.raw?.get("3638") ?: 0.0) != 0.0) "车端已有照片，停稳后需等约半分钟上传完成。"
                    else "锁车停稳后，点下方从云端获取照片。",
                    style = T.cap,
                    color = D.ink2
                )
                Spacer(Modifier.height(11.dp))
                Btn("从云端获取照片", primary = true) { vm.loadPhoto() }
            }
        }
    }
}

/** 时间戳 → 12/16，充电历史用 */
private fun dayOf(ts: Long): String = runCatching {
    java.time.Instant.ofEpochMilli(ts)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDate()
        .let { "${it.monthValue}/${it.dayOfMonth}" }
}.getOrDefault("—")

/** 时间戳 → 12/24 08:15，每日详情的跨快照区间用。 */
private fun mdHm(ts: Long): String = runCatching {
    val t = java.time.Instant.ofEpochMilli(ts)
        .atZone(java.time.ZoneId.systemDefault())
    "${t.monthValue}/${t.dayOfMonth} ${String.format(Locale.CHINA, "%02d:%02d", t.hour, t.minute)}"
}.getOrDefault("—")

@Composable
internal fun DayDetailDialog(
    day: ConsumptionDay,
    detail: DayDetail?,
    onClose: () -> Unit,
    onCopy: () -> Unit
) {
    val ctx = LocalContext.current
    val repo = remember { cn.imartin.leaplite.data.Repo.get(ctx) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var localTrips by remember(detail) { mutableStateOf<List<TripRecord>?>(null) }
    val shownTrips = localTrips ?: detail?.trips ?: emptyList()
    var ecMap by remember { mutableStateOf<Map<Long, cn.imartin.leaplite.data.TripEc>>(emptyMap()) }
    var undoState by remember { mutableStateOf(cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, repo.vin())) }
    var ecBusy by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(shownTrips) {
        val v = repo.vin()
        ecMap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val m = HashMap<Long, cn.imartin.leaplite.data.TripEc>()
            for (tr in shownTrips) {
                cn.imartin.leaplite.data.TripEnergyStore.getEc(ctx, v, tr.startTs)?.let { m[tr.startTs] = it }
            }
            m
        }
    }

    val allOps = detail?.ops ?: emptyList()
    var openTripForDay by remember { mutableStateOf<TripRecord?>(null) }

    Dialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 690.dp)
                .shadow(24.dp, shape, clip = false, ambientColor = D.shadowSoft, spotColor = D.shadowSpot)
                .clip(shape)
                .background(D.card)
                .border(1.dp, D.line, shape)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${dayOf(day.endTs)} 详情",
                        style = T.h2.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        color = D.ink
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${mdHm(day.startTs)} → ${mdHm(day.endTs)}",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                    Text(
                        "总里程 ${n0(day.startOdo)} → ${n0(day.endOdo)} km",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
                Text(
                    "关闭",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(D.accentSoft)
                        .pressable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(13.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric("行驶里程", "${n0(day.km)} km", Modifier.weight(1f))
                DetailMetric("估算耗电", "${String.format(Locale.CHINA, "%.1f", day.usedKwh)} 度", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric(
                    "百公里电耗",
                    day.efficiencyKwh100?.let { String.format(Locale.CHINA, "%.1f", it) + " 度" }
                        ?: if (day.km < 1.0) "驻车用电" else "—",
                    Modifier.weight(1f)
                )
                DetailMetric("区间充入", "${String.format(Locale.CHINA, "%.1f", day.chargedKwh)} 度", Modifier.weight(1f))
            }

            Spacer(Modifier.height(16.dp))
            DetailSectionTitle("充电补能", if (detail == null) "读取中" else "${detail.charges.size} 段")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .padding(horizontal = 12.dp)
            ) {
                when {
                    detail == null -> DetailEmptyText("正在读取当天充电采样…")
                    detail.charges.isEmpty() -> DetailEmptyText("本区间没有识别到充电段")
                    else -> detail.charges.forEachIndexed { i, charge ->
                        if (i > 0) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        }
                        val s = charge.session
                        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${mdHm(s.startTs)} → ${mdHm(s.endTs)}",
                                    style = T.capM.copy(fontSize = 12.sp),
                                    color = D.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${String.format(Locale.CHINA, "%.1f", charge.allocatedKwh)} 度",
                                    style = T.capM.copy(fontSize = 12.sp),
                                    color = D.accent
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                buildString {
                                    append("${n0(s.startSoc)}% → ${n0(s.endSoc)}%")
                                    append(" · 整段 ${String.format(Locale.CHINA, "%.1f", s.kwh)} 度")
                                    append(" · ${s.minutes} 分钟")
                                    s.avgKw?.takeIf { it > 0 }?.let {
                                        append(" · 均功率 ${String.format(Locale.CHINA, "%.1f", it)} kW")
                                    }
                                },
                                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                color = D.ink3
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.height(16.dp))
            DetailSectionTitle("行程记录", if (detail == null) "读取中" else "${shownTrips.size} 趟 · 本机采样")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .padding(horizontal = 12.dp)
            ) {
                when {
                    detail == null -> DetailEmptyText("正在读取当天行程…")
                    shownTrips.isEmpty() -> DetailEmptyText("暂无单次行程：开车时刷新会自动记录，停稳 5 分钟后结算。")
                    else -> shownTrips.forEachIndexed { ti, tr ->
                        if (ti > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                            Column(Modifier.fillMaxWidth().pressable { openTripForDay = tr }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${mdHm(tr.startTs)} → ${mdHm(tr.endTs)}",
                                        style = T.capM.copy(fontSize = 12.sp),
                                        color = D.ink,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "${String.format(Locale.CHINA, "%.1f", tr.km)} km",
                                        style = T.capM.copy(fontSize = 12.sp),
                                        color = D.accent
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "电量 ${n0(tr.startSoc)}→${n0(tr.endSoc)}% · ${tr.minutes} 分钟 ›",
                                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                    color = D.ink3
                                )
                                ecMap[tr.startTs]?.let { ec ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        String.format(Locale.CHINA, "官方分项：驱动 %.2f · 空调 %.2f · 其它 %.2f 度", ec.driver, ec.ac, ec.other),
                                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                        color = D.accent
                                    )
                                }
                            }
                            if (ti < shownTrips.size - 1) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Text(
                                        "与上一趟合并",
                                        style = T.micro.copy(fontSize = 10.5.sp),
                                        color = D.accent,
                                        modifier = Modifier.pressable {
                                            val prev = shownTrips[ti + 1]
                                            val vin = repo.vin()
                                            if (vin != null) {
                                                runCatching {
                                                    cn.imartin.leaplite.data.TripEnergyStore.mergeIntoPrev(ctx, vin, prev, tr)
                                                }.onSuccess {
                                                    localTrips = Ledger.tripsBetween(ctx, vin, day.startTs, day.endTs)
                                                    undoState = cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, vin)
                                                    android.widget.Toast.makeText(ctx, "已与上一趟合并，点下方「撤销上次行程合并」可还原", android.widget.Toast.LENGTH_SHORT).show()
                                                }.onFailure {
                                                    android.widget.Toast.makeText(ctx, it.message ?: "合并失败", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }.padding(start = 8.dp, top = 4.dp, bottom = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SoftAction(
                if (ecBusy) "正在拉取官方能耗…" else "同步本区间官方能耗分项",
                Modifier.fillMaxWidth(),
                primary = false,
                enabled = !ecBusy
            ) {
                if (ecBusy) return@SoftAction
                ecBusy = true
                scope.launch {
                    val (attempt, okCnt) = runCatching {
                        repo.syncTripsEnergyBatch(shownTrips, 8)
                    }.getOrDefault(Pair(0, 0))
                    ecBusy = false
                    undoState = cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, repo.vin())
                    val msg = when {
                        okCnt > 0 -> "已拉取 $okCnt 趟官方能耗分项"
                        attempt == 0 -> "本区间行程暂无待补拉的电量消耗，或均已同步"
                        else -> repo.lastTripEcHint.ifBlank { "云端暂未返回本区间行程的官方分项" }
                    }
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            }
            if (undoState) {
                Spacer(Modifier.height(6.dp))
                SoftAction("撤销上次行程合并", Modifier.fillMaxWidth(), primary = false) {
                    val vin = repo.vin()
                    val ok = cn.imartin.leaplite.data.TripEnergyStore.undoLastMerge(ctx, vin)
                    if (ok) {
                        localTrips = Ledger.tripsBetween(ctx, vin, day.startTs, day.endTs)
                        undoState = cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, vin)
                        openTripForDay = null
                        android.widget.Toast.makeText(ctx, "已还原被合并的两趟行程", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        android.widget.Toast.makeText(ctx, "没有可撤销的合并记录", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            DetailOpsSection(
                ops = allOps,
                loading = detail == null,
                emptyText = "这个统计区间没有车控、刷新、设置或账号操作。",
                filteredEmptyText = "重点操作没有异常；点右上角「全部记录」可看刷新和设置变更。",
                onCopy = onCopy
            )

            Spacer(Modifier.height(11.dp))
            Text(
                "区间按相邻快照计算，非完整自然日；操作流水保留最近 2000 条。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        openTripForDay?.let { tr ->
            TripTrackDialog(
                trip = tr,
                packKwh = cn.imartin.leaplite.data.Store(androidx.compose.ui.platform.LocalContext.current).packKwh,
                onClose = { openTripForDay = null }
            )
        }
    }
}

@Composable
private fun ChargeDetailDialog(
    session: ChargeSession,
    detail: ChargeDetail?,
    onClose: () -> Unit,
    onCopy: () -> Unit
) {
    Dialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 690.dp)
                .shadow(24.dp, shape, clip = false, ambientColor = D.shadowSoft, spotColor = D.shadowSpot)
                .clip(shape)
                .background(D.card)
                .border(1.dp, D.line, shape)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${dayOf(session.startTs)} 充电详情",
                        style = T.h2.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        color = D.ink
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${mdHm(session.startTs)} → ${mdHm(session.endTs)}",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
                Text(
                    "关闭",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(D.accentSoft)
                        .pressable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(13.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 11.dp)
            ) {
                Text(
                    "${n0(session.startSoc)}% → ${n0(session.endSoc)}%" +
                        " · +${String.format(Locale.CHINA, "%.0f", session.endSoc - session.startSoc)}%",
                    style = T.capM.copy(fontSize = 14.sp),
                    color = D.accent
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "SOC 上升量按电池容量估算，不是充电桩账单电量。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink2
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric("估算电量", "${String.format(Locale.CHINA, "%.1f", session.kwh)} 度", Modifier.weight(1f))
                DetailMetric("估算电费", "${String.format(Locale.CHINA, "%.1f", session.fee)} 元", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric("充电时长", "${session.minutes} 分钟", Modifier.weight(1f))
                DetailMetric(
                    "平均功率",
                    session.avgKw?.takeIf { it > 0 }?.let { String.format(Locale.CHINA, "%.1f", it) + " kW" } ?: "—",
                    Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric(
                    "峰值功率",
                    detail?.maxKw?.let { String.format(Locale.CHINA, "%.1f", it) + " kW" }
                        ?: if (detail == null) "读取中" else "—",
                    Modifier.weight(1f)
                )
                DetailMetric(
                    "采样点",
                    if (detail == null) "读取中" else "${detail.sampleCount} 个",
                    Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(16.dp))
            DetailOpsSection(
                ops = detail?.ops ?: emptyList(),
                loading = detail == null,
                emptyText = "这次充电时间段内没有车控、刷新、设置或账号操作。",
                filteredEmptyText = "重点操作没有异常；点右上角「全部记录」可看刷新和设置变更。",
                onCopy = onCopy
            )

            Spacer(Modifier.height(11.dp))
            Text(
                "充电段由连续上升的 SOC 采样合并；采样间隔过大或充电中出现明显掉电时，可能被拆成多段。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }
    }
}

@Composable
private fun DetailOpsSection(
    ops: List<OpLog>,
    loading: Boolean,
    emptyText: String,
    filteredEmptyText: String,
    onCopy: () -> Unit
) {
    var showAll by remember { mutableStateOf(false) }
    var openOp by remember(showAll) { mutableStateOf(-1) }
    val visibleOps = if (showAll) {
        ops
    } else {
        ops.filter { it.ok != 1 || it.kind == "cmd" || it.kind == "auth" || it.kind == "io" }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        DetailSectionTitle(
            "操作记录",
            if (loading) "读取中" else "${visibleOps.size}/${ops.size} 条",
            modifier = Modifier.weight(1f)
        )
        if (ops.isNotEmpty()) {
            Text(
                if (showAll) "只看重点" else "全部记录",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(D.accentSoft)
                    .pressable {
                        showAll = !showAll
                        openOp = -1
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(D.bg)
            .padding(horizontal = 12.dp)
    ) {
        when {
            loading -> DetailEmptyText("正在读取操作记录…")
            visibleOps.isEmpty() && ops.isEmpty() -> DetailEmptyText(emptyText)
            visibleOps.isEmpty() -> DetailEmptyText(filteredEmptyText)
            else -> visibleOps.forEachIndexed { i, op ->
                if (i > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                }
                OpRow(
                    o = op,
                    expanded = openOp == i,
                    onTap = { openOp = if (openOp == i) -1 else i },
                    onCopy = onCopy
                )
            }
        }
    }
}

@Composable
private fun DetailMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(D.bg)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
            color = D.ink3
        )
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = T.capM.copy(fontSize = 14.sp),
            color = D.ink
        )
    }
}

@Composable
private fun DetailSectionTitle(title: String, trailing: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = T.capM.copy(fontSize = 13.sp),
            color = D.ink,
            modifier = Modifier.weight(1f)
        )
        Text(
            trailing,
            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
            color = D.ink3
        )
    }
}

@Composable
private fun DetailEmptyText(text: String) {
    Text(
        text,
        style = T.cap.copy(fontSize = 12.sp),
        color = D.ink3,
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)
    )
}

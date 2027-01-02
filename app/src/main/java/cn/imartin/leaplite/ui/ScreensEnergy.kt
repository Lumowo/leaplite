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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Store
import cn.imartin.leaplite.openNearbyChargers
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun EnergyScreen(st: Ui, vm: MainViewModel) {
    val s = st.state
    val ctx = LocalContext.current
    var showActivity by remember { mutableStateOf(false) }
    var chosenLimit by remember(st.activeVin, st.plan?.percent) { mutableStateOf<Int?>(null) }
    val target = chosenLimit ?: st.plan?.percent?.takeIf { it in 50..100 } ?: 80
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
    val capabilities = st.capabilities

    // 预热：开关显示车端真实状态；刚按下去的那一下先乐观显示，等车况回来再对齐
    val heating = s?.batteryHeat == true || (s?.ptcKw ?: 0.0) > 0
    var ptcAsk by remember { mutableStateOf(false) }
    var ptcPending by remember { mutableStateOf<Boolean?>(null) }
    var ptcAt by remember { mutableStateOf(0L) }
    LaunchedEffect(heating, ptcPending) {
        if (ptcPending != null && heating == ptcPending) ptcPending = null
    }
    LaunchedEffect(ptcPending, ptcAt) {
        val want = ptcPending ?: return@LaunchedEffect
        delay(if (want) 25_000 else 9_000)
        ptcPending = null
    }

    Screen(onRefresh = { vm.refresh(); vm.loadPlan() }, refreshing = st.loading || st.planBusy) {
        PageHead(
            "充电",
            sub = s.chargeText,
            note = { StaleLine(st.updatedAt) }
        )

        val charging = s?.charging == true
        val plugged = (s?.chargeConn ?: 0) in 1..4
        val connectorText = when {
            s?.dcFast == true -> "直流快充"
            plugged -> "交流慢充"
            s?.chargeConn == null -> "未上报"
            else -> "未连接"
        }
        VCard() {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("当前电量", style = T.capM, color = D.ink3)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FitText(n0(s?.soc), T.display, D.ink, Modifier.weight(1f, fill = false).alignByBaseline(), minSize = 22f)
                        Text(" %", style = T.bodyM, color = D.ink3, modifier = Modifier.alignByBaseline())
                    }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("剩余续航", style = T.capM, color = D.ink3)
                    FitText("${n0(s?.range)} km", T.num, D.ink)
                    Text(connectorText, style = T.cap, color = if (plugged) D.accent else D.ink3)
                }
            }
            Gap(8)
            BatteryBar(s?.soc, height = 10)
            Gap(10)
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
                            charging && s.chargeMin != null -> "${s.chargeMin}"
                            charging -> "计算中"
                            else -> "—"
                        },
                        if (charging && s.chargeMin != null) "分" else "",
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
                Btn(if (charging) "停止充电" else "开始充电", primary = true, enabled = !st.busy) {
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
                                else if (st.chargerConfirm) vm.askConfirm("解锁充电枪？", "确认远程解锁充电枪电子锁？解锁后即可拔枪，请在车辆停稳时操作。", "解锁充电枪") { vm.unlockCharger() }
                                else vm.unlockCharger()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("解锁充电枪", style = T.capM.copy(fontSize = 11.5.sp), color = D.accent)
                    }
                }
            }
        }
        Gap(8)

        // 充电上限
        VCard(pad = 12) {
            CardHead("充电上限", "$target%", accent = true)
            Slider(
                value = target.toFloat(),
                onValueChange = { chosenLimit = it.roundToInt() },
                modifier = Modifier.semantics { contentDescription = "充电上限 $target%" },
                valueRange = 50f..100f,
                steps = 4,
                colors = SliderDefaults.colors(
                    thumbColor = D.accent, activeTrackColor = D.accent, inactiveTrackColor = D.line,
                    activeTickColor = D.onAccent, inactiveTickColor = D.ink3
                )
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("50%", style = T.cap, color = D.ink3)
                Text("100%", style = T.cap, color = D.ink3)
            }
            Gap(8)
            Btn("设为 $target%", enabled = !st.busy && !st.planBusy) { vm.setSoc(target) }
            Spacer(Modifier.height(8.dp))
            Text(
                "修改充电上限不会影响已有预约时段。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = D.ink3
            )
        }
        Gap(8)

        Section("电池")
        // 电池状态（预热 / 加热功率 / 快慢充都是车端真实数据）
        VCard(pad = 12) {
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
                note = "车端天冷或快充前会自动预热，是否真在加热以功率为准。")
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
        Gap(8)

        Section("充电计划")
        // 预约充电
        VCard(pad = 12) {
            CardHead(
                "预约充电",
                st.plan?.let { "${it.begin} – ${it.end}" } ?: "未读取")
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
            Btn("下发 ${begins[begin]} – ${ends[end]}") {
                vm.setPlanWindow(begins[begin], ends[end])
            }
        }
        Gap(8)

        Section("补能")
        // 找桩交给地图 App，活动只在点开时抓一次：本机不存 map key、不跑后台抓取
        VCard(pad = 12) {
            CardHead(
                "找桩与活动",
                if (s?.charging == true) "正在充电" else null,
                icon = R.drawable.ic_v_bolt,
                note = "附近充电桩用车辆位置在地图里搜；充电活动点开才抓一次"
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Btn("附近充电桩", Modifier.weight(1f), primary = false) {
                    val vin = st.activeVin ?: vm.repo.vin()
                    val live = if (s?.lat != null && s?.lon != null) s.lat to s.lon else null
                    val spot = if (live == null) {
                        Store(ctx).parkSpot(vin)?.let { it.first to it.second }
                    } else {
                        null
                    }
                    val pos = live ?: spot
                    if (pos == null) {
                        vm.note("车辆还没上报位置：先刷新一次车况，或在定位页标记停车位置")
                    } else if (!openNearbyChargers(ctx, pos.first, pos.second, st.mapPreference)) {
                        vm.note("没找到能打开的地图，装个高德或系统地图再试")
                    }
                }
                Btn("充电活动", Modifier.weight(1f), primary = false) { showActivity = true }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "附近的桩只在本机做跳转，不申请任何地图 key；活动弹窗把几个充电活动合起来列，打开时才联网抓一次，抓不到就给官方入口。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp),
                color = D.ink3
            )
        }
        Gap(8)

        Section("养护")
        // 充电养护：开始/停止已放到顶部主卡，这里只保留车辆养护开关
        VCard(pad = 12) {
            CardHead("充电养护", "开关状态与车端同步")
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

    if (showActivity) {
        ChargeActivityDialog(lat = s?.lat, lon = s?.lon, onClose = { showActivity = false })
    }
}

/** 时间戳 → 12/16，充电历史用 */
internal fun dayOf(ts: Long): String = runCatching {
    java.time.Instant.ofEpochMilli(ts)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDate()
        .let { "${it.monthValue}/${it.dayOfMonth}" }
}.getOrDefault("—")

/** 时间戳 → 12/24 08:15，每日详情的跨快照区间用。 */
internal fun mdHm(ts: Long): String = runCatching {
    val t = java.time.Instant.ofEpochMilli(ts)
        .atZone(java.time.ZoneId.systemDefault())
    "${t.monthValue}/${t.dayOfMonth} ${String.format(Locale.CHINA, "%02d:%02d", t.hour, t.minute)}"
}.getOrDefault("—")

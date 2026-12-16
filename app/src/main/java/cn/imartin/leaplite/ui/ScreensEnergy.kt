package cn.imartin.leaplite.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.Sample
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun EnergyScreen(st: Ui, s: CarState?, vm: MainViewModel) {
    var target by remember { mutableStateOf(st.plan?.percent ?: 80) }
    var begin by remember { mutableStateOf(0) }
    var end by remember { mutableStateOf(2) }
    val begins = listOf("22:00", "23:00", "00:00")
    val ends = listOf("06:00", "07:00", "08:00")
    val now = rememberNow()
    val week = Sample.within(st.history, 7, now)
    val series = Sample.dailySoc(week, 7, now)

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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("充电", style = T.h1.copy(fontSize = 19.sp), color = D.ink)
                Spacer(Modifier.height(5.dp))
                Text(
                    buildString {
                        append(
                            when {
                                s?.charging == true -> "充电中"
                                (s?.chargeConn ?: 0) in 1..4 -> "已插枪 · 未充电"
                                else -> "未插枪"
                            }
                        )
                        st.plan?.let { append(" · 上限 ${it.percent}%") }
                    },
                    style = T.micro.copy(fontSize = 11.sp),
                    color = D.ink3
                )
                StaleLine(st.updatedAt)
            }
            Text(
                if (st.planBusy) "读取中…" else "读计划",
                style = T.capM.copy(fontSize = 13.sp),
                color = if (st.planBusy) D.ink3 else D.accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(D.accentSoft)
                    .pressable(enabled = !st.planBusy) { vm.loadPlan() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        Gap(12)

        // 电池图 + 电量
        HeroCard(pad = 16) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BatteryBody(
                    ratio = ((s?.soc ?: 0.0) / 100.0).toFloat(),
                    width = 128,
                    height = 64
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            n0(s?.soc),
                            style = T.num.copy(fontSize = 34.sp, letterSpacing = (-1.6).sp),
                            color = D.onStage
                        )
                        Text("%", style = T.capM, color = D.onStage2, modifier = Modifier.padding(bottom = 5.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "剩余电量 · ${n0(s?.range)} km",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.2.sp),
                        color = D.ink3
                    )
                }
            }
            Spacer(Modifier.height(13.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(D.hairline))
            Spacer(Modifier.height(10.dp))
            MiniStats(
                listOf(
                    MiniSpec(
                        R.drawable.ic_v_bolt,
                        when {
                            s?.charging == true -> "充电中"
                            (s?.chargeConn ?: 0) in 1..4 -> "已插"
                            else -> "未插"
                        },
                        "",
                        "充电枪"
                    ),
                    MiniSpec(R.drawable.ic_v_battery, "${st.plan?.percent ?: "—"}", "%", "充电上限"),
                    MiniSpec(
                        R.drawable.ic_v_wind,
                        when {
                            (s?.chargeKw ?: 0.0) > 0 -> n1(s?.chargeKw)
                            s?.charging == true -> "0.0"
                            else -> "—"
                        },
                        "kW",
                        "当前功率"
                    )
                ),
                tint = D.ink3,
                onDark = true
            )
        }
        Gap(10)

        // 电池状态（预热 / 加热功率 / 快慢充都是车端真实数据）
        VCard(pad = 12) {
            CardHead(
                "电池状态",
                when {
                    (s?.ptcKw ?: 0.0) > 0 -> "正在加热 ${n1(s?.ptcKw)} kW"
                    s?.batteryHeat == true -> "车端标记加热 · 0 功率"
                    s?.dcFast == true -> "正在快充"
                    (s?.chargeConn ?: 0) in 1..4 -> "正在慢充"
                    else -> null
                },
                accent = (s?.ptcKw ?: 0.0) > 0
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
            Spacer(Modifier.height(8.dp))
            Text(
                "天冷、充满电、插着枪的时候，电池会自己加热，这时下面「电池预热」的开关也会自己变成开。想看真在不在加热，认「加热功率」有没有数字。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        // 增程版才有油箱：纯电车不会回报油量，这一整块直接不出现
        if (s?.fuelPct != null) {
            Gap(10)
            VCard(pad = 12) {
                val low = s.fuelPct < 15
                CardHead(
                    "油箱",
                    if (low) "建议加油" else "剩余 ${n0(s.fuelPct)}%",
                    accent = low,
                    icon = R.drawable.ic_v_fuel
                )
                MiniStats(
                    listOf(
                        MiniSpec(R.drawable.ic_v_fuel, n0(s.fuelPct), "%", "油量"),
                        MiniSpec(R.drawable.ic_v_gear, n0(s.fuelRange), "km", "加油能跑"),
                        MiniSpec(R.drawable.ic_v_battery, n0(s.totalRange), "km", "油电合计")
                    ),
                    tint = D.ink3
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "只有能烧油发电的增程车才有这几项，纯电车不出这块。油电合计＝电还能跑 + 油还能跑。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }
        Gap(10)

        // 充电历史：本机记录合并出来的每次充电（电量连续上升算一次）
        VCard(pad = 13) {
            val list = st.sessions
            CardHead(
                "充电历史",
                when {
                    list.isEmpty() -> "插枪后刷新几次"
                    else -> "近 ${list.size} 次 · 本机"
                },
                icon = R.drawable.ic_v_bolt
            )
            if (list.isEmpty()) {
                Text(
                    "插枪充电时多刷新几次，App 会把电量一路往上涨的几次记录合成一次充电，记在这里。数据只存本机。",
                    style = T.cap.copy(fontSize = 12.sp),
                    color = D.ink3
                )
            } else {
                list.forEachIndexed { i, it ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 9.dp),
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
                                style = T.capM.copy(fontSize = 13.sp),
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
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "按电量涨了多少个百分点估算，一次满充约 ${st.packKwh.toInt()} 度电，电费按 " +
                        String.format(Locale.CHINA, "%.2f", st.priceYuan) +
                        " 元/度算（设置里能改）。车端不给每次充电的账单，只能这样还原。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }
        Gap(10)
        VCard(pad = 13) {
            CardHead(
                "近 7 天电量",
                if (series.size >= 2) "充电 ${Sample.chargeCount(week)} 次" else "采样中",
                accent = true
            )
            if (series.size < 2) {
                Text("刷新几次车况就会攒出曲线，数据只在本机。", style = T.cap, color = D.ink3)
            } else {
                SparkArea(series.map { it.second }, D.accent, height = 52, floor = 0f)
                XRow(series.map { it.first })
            }
        }
        Gap(10)

        // 充电上限
        VCard(pad = 13) {
            CardHead("充电上限", "$target%", accent = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (p in listOf(50, 60, 70, 80, 90, 100)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (target == p) D.accent else D.bg)
                            .pressable { target = p },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$p",
                            style = if (target == p) T.capM else T.cap,
                            color = if (target == p) D.onAccent else D.ink2
                        )
                    }
                }
            }
            Spacer(Modifier.height(11.dp))
            Btn("设为 $target%") { vm.setSoc(target) }
            Spacer(Modifier.height(7.dp))
            Text(
                "改上限不会动你的预约时段。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }
        Gap(10)

        // 预约充电
        VCard(pad = 13) {
            CardHead("预约充电", st.plan?.let { "${it.begin} – ${it.end}" } ?: "未读取")
            VRow("按时间段充电", R.drawable.ic_v_clock, first = true) {
                CarToggle("plan", st.plan?.enable == true) { vm.setPlan(it) }
            }
            Spacer(Modifier.height(9.dp))
            Text("开始", style = T.micro.copy(fontSize = 10.sp), color = D.ink3)
            Spacer(Modifier.height(6.dp))
            Seg(begins, begin) { begin = it }
            Spacer(Modifier.height(9.dp))
            Text("结束", style = T.micro.copy(fontSize = 10.sp), color = D.ink3)
            Spacer(Modifier.height(6.dp))
            Seg(ends, end) { end = it }
            Spacer(Modifier.height(11.dp))
            Btn("下发 ${begins[begin]} – ${ends[end]}", primary = false) {
                vm.setPlanWindow(begins[begin], ends[end])
            }
        }
        Gap(10)

        // 充电控制
        VCard(pad = 13) {
            CardHead("充电控制", if (s?.charging == true) "正在充电" else null)
            Btn(if (s?.charging == true) "停止充电" else "开始充电", primary = false) {
                vm.chargeSwitch(s?.charging != true)
            }
            Spacer(Modifier.height(10.dp))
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
                        "关不掉：停止指令发过了，车端还在加热，开关已经自动回到「开」。插着枪、天冷、快充前车会自己判断要不要加热，温度到位才会停。",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.warn,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "再关一次",
                        style = T.micro.copy(fontSize = 11.sp),
                        color = D.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .pressable { ptcPending = false; ptcAt = System.currentTimeMillis(); vm.ptc(false) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "开关跟着车端走：车端在加热它就显示开，加热停了才熄。手动关不掉时会自己回到开并提示你。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "健康充电是慢充养护，日常建议一直开；预热留给天冷快充前用。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }
        Gap(14)
        EmptyHint("部分车型不支持主动开始 / 停止充电")
    }

    if (ptcAsk) {
        ConfirmDialog(
            title = "开始电池预热？",
            body = "预热是把电池加热到适合快充的温度，天冷快充前用最有意义，平时开着只是白耗电。\n\n" +
                "要提醒一句：发出去之后不一定能马上手动关掉。车端会自己判断——插着枪、天冷、快充前它都可能继续加热，" +
                "官方 App 也拦不住，只有温度到位或者车自己决定才会停。\n\n" +
                "这里的开关跟着车端真实状态走：关不掉时它会自动回到「开」，并告诉你没关掉。",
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
}

@Composable
fun SafetyScreen(st: Ui, s: CarState?, vm: MainViewModel) {
    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_shield, 20, D.accent)
            Spacer(Modifier.width(9.dp))
            // 标题在顶部返回条上，这里只留一句说明，不再画一遍"安全"
            Text(
                "停车监控和驻车照片要看账号权限",
                style = T.cap.copy(fontSize = 12.sp),
                color = D.ink2
            )
        }
        Gap(12)

        VCard(pad = 13) {
            CardHead("停车监控", if (s?.sentry == true) "已布防" else "未开启", accent = s?.sentry == true)
            VRow("开关", R.drawable.ic_v_shield, first = true) {
                Text(
                    if (s?.sentry == true) "耗电略增" else "开启后耗电略增",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3,
                    modifier = Modifier.padding(end = 10.dp)
                )
                CarToggle("sentry", s?.sentry == true) { vm.sentry(it) }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "锁车后原地录像，耗电比平时多一点。主账号一般有权限，共用车的子账号常被车端拒绝。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        Gap(10)
        VCard(pad = 13) {
            CardHead("车身状态")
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

        Gap(10)
        val bmp = remember(st.photo) {
            st.photo?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
        }
        VCard(pad = 13) {
            CardHead("驻车照片", "重新获取", accent = true, onClick = { vm.loadPhoto() })
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(D.rIn))
                )
            } else {
                Text(
                    if ((s?.raw?.get("3638") ?: 0.0) != 0.0) {
                        "车端说这张照片已经有了，点右上角「重新获取」；刚停好车要等半分钟左右照片才传完。"
                    } else {
                        "车端还没有照片。停好车、锁好车，再点右上角「重新获取」。"
                    },
                    style = T.cap,
                    color = D.ink2
                )
                Spacer(Modifier.height(11.dp))
                Btn("从云端获取", primary = false) { vm.loadPhoto() }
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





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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 空调页（V7 B 改法）：标题栏不再放开关，温度环本身就是开关。
 * 轻点圆环 = 开 / 关；环左右两侧的 − + 只改温度，不下发。
 */
@Composable
fun ClimateScreen(st: Ui, s: CarState?, vm: MainViewModel) {
    val on = s?.acOn == true
    val startTemp = (s?.acTemp ?: 24.0).toInt().coerceIn(16, 32)
    var temp by remember(s?.acTemp) { mutableStateOf(startTemp) }
    var fan by remember(s?.fan) { mutableStateOf((s?.fan ?: 3).coerceIn(1, 7)) }
    var mode by remember(s?.acMode) {
        mutableStateOf(
            when (s?.acMode) {
                1 -> 0
                3 -> 1
                4 -> 2
                else -> 3
            }
        )
    }
    var recirc by remember(s?.recirc) { mutableStateOf(s?.recirc == true) }

    fun apply() = vm.acOn(temp, fan, modeOf(mode), if (recirc) "in" else "out", mode == 3)

    // 空调开着时，改完停手 700ms 就下发；只改数字不下发会让环里的温度和车里打架
    val scope = rememberCoroutineScope()
    var debounce by remember { mutableStateOf<Job?>(null) }
    fun live() {
        if (!on) return
        debounce?.cancel()
        debounce = scope.launch {
            delay(700)
            vm.acLive(temp, fan, modeOf(mode), if (recirc) "in" else "out", mode == 3)
        }
    }

    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_wind, 20, if (on) D.accent else D.ink3)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("空调", style = T.h1.copy(fontSize = 19.sp), color = D.ink)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (on) "运行中 · 车内 ${n1(s?.inTemp)}°" else "已关闭 · 车内 ${n1(s?.inTemp)}°",
                    style = T.micro.copy(fontSize = 11.sp),
                    color = D.ink3
                )
                StaleLine(st.updatedAt)
            }
            Text(
                "一键除霜",
                style = T.capM.copy(fontSize = 13.sp),
                color = D.accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .pressable { vm.acPreset("defrost") }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Gap(12)

        // 温度环 = 开关
        HeroCard(pad = 16) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                RoundStep("−", enabled = temp > 16) { if (temp > 16) { temp -= 1; live() } }
                Spacer(Modifier.width(10.dp))
                RingGauge(
                    ratio = (temp - 16) / 16f,
                    size = 142,
                    stroke = 10,
                    color = if (on) D.accent else D.ink3.copy(alpha = 0.55f),
                    track = dimTrack,
                    modifier = Modifier.pressable {
                        if (on) vm.acOff() else apply()
                    }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "$temp",
                                style = T.display.copy(fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-1.8).sp),
                                color = if (on) D.onStage else D.onStage2
                            )
                            Text(
                                "°",
                                style = T.h2,
                                color = D.onStage2,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (on) D.accent else D.ink3)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (on) "运行中" else "已关闭",
                                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.4.sp),
                                color = if (on) D.accent else D.ink3
                            )
                        }
                        if (!on) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "上次设定 $startTemp°",
                                style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp),
                                color = D.ink3
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                RoundStep("+", enabled = temp < 32) { if (temp < 32) { temp += 1; live() } }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (on) "轻点圆环即可关闭空调" else "轻点圆环即可开启空调",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.3.sp),
                color = if (on) D.ink3 else D.accent,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(D.hairline))
            Spacer(Modifier.height(10.dp))
            MiniStats(
                listOf(
                    MiniSpec(R.drawable.ic_v_wind, if (on) "${s?.fan ?: fan}" else "—", if (on) "档" else "", "风量"),
                    MiniSpec(R.drawable.ic_v_temp, n1(s?.inTemp), "°", "车内温度"),
                    MiniSpec(R.drawable.ic_v_temp, if (on) n0(s?.acTemp) else "$startTemp", "°", "主驾设定"),
                    MiniSpec(R.drawable.ic_v_temp, if (on) n1(s?.acTempPass) else "—", "°", "副驾设定")
                ),
                tint = D.ink3,
                onDark = true
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (s?.defrost == true) "前挡除霜中 · 风量自动拉满" else "前挡除霜未开启",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.2.sp),
                    color = if (s?.defrost == true) D.accent else D.ink3,
                    modifier = Modifier.weight(1f)
                )
                if (s?.defrost == true) {
                    Text(
                        "关闭除霜",
                        style = T.micro.copy(fontSize = 11.sp),
                        color = D.accent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .pressable { vm.defrost(false) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Gap(10)

        // 模式 + 风量
        VCard(pad = 13) {
            CardHead("出风与风量", if (on) modeName(mode) else "空调关闭")
            Seg(listOf("制冷", "制热", "换气", "自动"), mode) { mode = it; live() }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundStep("−", enabled = fan > 1) { if (fan > 1) { fan -= 1; live() } }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$fan", style = T.num.copy(fontSize = 22.sp), color = if (on) D.ink else D.ink3)
                        Text(
                            " / 7 档",
                            style = T.cap,
                            color = D.ink3,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    LevelBar(if (on) fan else 0, total = 7, width = 176)
                }
                RoundStep("+", enabled = fan < 7) { if (fan < 7) { fan += 1; live() } }
            }
            Spacer(Modifier.height(12.dp))
            Seg(listOf("外循环", "内循环"), if (recirc) 1 else 0) { recirc = it == 1; live() }
            Spacer(Modifier.height(10.dp))
            Btn(if (on) "按当前设置下发" else "开启并下发", primary = true) { apply() }
        }
        Gap(10)

        // 一键模式
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            QuickTile(
                R.drawable.ic_v_bolt,
                if (s?.fastCool == true) "降温中" else "极速降温",
                Modifier.weight(1f),
                hot = s?.fastCool == true
            ) { vm.acPreset("cool") }
            QuickTile(
                R.drawable.ic_v_temp,
                if (s?.fastHeat == true) "升温中" else "极速升温",
                Modifier.weight(1f),
                hot = s?.fastHeat == true
            ) { vm.acPreset("heat") }
        }
        Gap(9)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            QuickTile(R.drawable.ic_v_wind, "快速除味", Modifier.weight(1f)) { vm.acPreset("odor") }
            QuickTile(
                R.drawable.ic_v_defrost,
                if (s?.defrost == true) "除霜中" else "前挡除霜",
                Modifier.weight(1f),
                hot = s?.defrost == true
            ) { vm.defrost(s?.defrost != true) }
        }
        Gap(10)

        // 座舱设置
        VCard(pad = 13) {
            CardHead("座舱设置", "点档位直接下发")
            VRow("主驾座椅加热", R.drawable.ic_v_seat, first = true) {
                LevelSeg(s?.seatHeatDriver ?: 0) { vm.seat("driver", it, true) }
            }
            VRow("主驾座椅通风", R.drawable.ic_v_wind) {
                LevelSeg(s?.seatVentDriver ?: 0) { vm.seat("driver", it, false) }
            }
            VRow("副驾座椅加热", R.drawable.ic_v_seat) {
                LevelSeg(s?.seatHeatPass ?: 0) { vm.seat("copilot", it, true) }
            }
            VRow("副驾座椅通风", R.drawable.ic_v_wind) {
                LevelSeg(s?.seatVentPass ?: 0) { vm.seat("copilot", it, false) }
            }
            VRow("方向盘加热", R.drawable.ic_v_gear) {
                CarToggle("steer", s?.steeringHeat == true) { vm.steeringHeat(it) }
            }
            VRow("后视镜加热", R.drawable.ic_v_sun) {
                CarToggle("mirror", s?.mirrorHeat == true) { vm.mirrorHeat(it) }
            }
            VRow("后风挡加热", R.drawable.ic_v_defrost) {
                Text(
                    if (s?.rearHeat == true) "加热中" else "未开启",
                    style = T.cap,
                    color = if (s?.rearHeat == true) D.accent else D.ink3,
                    modifier = Modifier.padding(end = 8.dp)
                )
                CarToggle("rearwin", s?.rearHeat == true || s?.mirrorHeat == true) { vm.mirrorHeat(it) }
            }
            VRow("前挡除霜", R.drawable.ic_v_defrost) {
                Text(
                    if (s?.defrost == true) "除霜中" else "未开启",
                    style = T.cap,
                    color = if (s?.defrost == true) D.accent else D.ink3,
                    modifier = Modifier.padding(end = 10.dp)
                )
                CarToggle("defrost", s?.defrost == true) { vm.defrost(it) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "这台车的后风挡和后视镜是同一路加热，开哪个都会一起热。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        // 出发前预冷
        if (st.prep.isNotEmpty()) {
            Gap(10)
            VCard(pad = 13) {
                CardHead("出发前预冷", "定时备车")
                st.prep.take(1).forEach { p ->
                    VRow("${two(p.hh)}:${two(p.mm)} · ${p.temp}°", R.drawable.ic_v_clock, first = true) {
                        Text(
                            if (p.enabled) "已开启" else "已暂停",
                            style = T.cap,
                            color = if (p.enabled) D.accent else D.ink3,
                            modifier = Modifier.pressable { vm.runPrepNow(p.id) }
                        )
                    }
                }
            }
        }
        Gap(14)
        EmptyHint("极速降温 / 升温车端不回读，属正常现象")
    }
}

private fun two(v: Int) = if (v < 10) "0$v" else "$v"

private fun levelText(l: Int) = if (l <= 0) "关" else "$l 档"

/** 0 至 3 档的紧凑点选条：点下去先本地置位，云端的档位追上再交还，9 秒没追上就回落。 */
@Composable
private fun LevelSeg(level: Int, onPick: (Int) -> Unit) {
    var pending by remember { mutableStateOf<Int?>(null) }
    var at by remember { mutableStateOf(0L) }
    LaunchedEffect(level) { if (pending != null && level == pending) pending = null }
    LaunchedEffect(at) {
        if (at == 0L) return@LaunchedEffect
        delay(9000)
        pending = null
    }
    val show = pending ?: level
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..3) {
            val sel = show == i
            Box(
                Modifier
                    .padding(start = if (i == 0) 0.dp else 5.dp)
                    .width(if (i == 0) 33.dp else 26.dp)
                    .height(29.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (sel) D.accent else D.bg)
                    .pressable {
                        pending = i
                        at = System.currentTimeMillis()
                        onPick(i)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (i == 0) "关" else "$i",
                    style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                    color = if (sel) D.onAccent else D.ink2
                )
            }
        }
    }
}

private fun modeName(i: Int): String = when (i) {
    0 -> "制冷"
    1 -> "制热"
    2 -> "换气"
    else -> "自动"
}

private fun modeOf(i: Int): String = when (i) {
    0 -> "cold"
    1 -> "hot"
    2 -> "nohotcold"
    else -> "wind"
}

@Composable
private fun RoundStep(text: String, enabled: Boolean = true, onClick: () -> Unit) {    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (enabled) D.card else D.card.copy(alpha = 0.5f))
            .pressable(enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = T.h2.copy(fontSize = 20.sp),
            color = if (enabled) D.ink else D.ink3.copy(alpha = 0.5f)
        )
    }
}

@Composable
fun ComfortScreen(s: CarState?, vm: MainViewModel) {
    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_seat, 20, D.accent)
            Spacer(Modifier.width(9.dp))
            Column {
                Text("座舱舒适", style = T.h1.copy(fontSize = 19.sp), color = D.ink)
                Spacer(Modifier.height(3.dp))
                Text("档位 0 为关闭，1 至 3 档递增", style = T.micro.copy(fontSize = 11.sp), color = D.ink3)
            }
        }
        Gap(14)

        SeatCard(
            title = "主驾",
            heat = s?.seatHeatDriver ?: 0,
            vent = s?.seatVentDriver ?: 0,
            onHeat = { l -> vm.seat("driver", l, true) },
            onVent = { l -> vm.seat("driver", l, false) }
        )
        Gap(10)
        SeatCard(
            title = "副驾",
            heat = s?.seatHeatPass ?: 0,
            vent = s?.seatVentPass ?: 0,
            onHeat = { l -> vm.seat("copilot", l, true) },
            onVent = { l -> vm.seat("copilot", l, false) }
        )

        Gap(10)
        VCard(pad = 13) {
            CardHead("方向盘与后视镜")
            VRow("方向盘加热", R.drawable.ic_v_gear, first = true) {
                Text(
                    if (s?.steeringHeat == true) "已开启" else "已关闭",
                    style = T.cap,
                    color = if (s?.steeringHeat == true) D.accent else D.ink3,
                    modifier = Modifier.padding(end = 10.dp)
                )
                CarToggle("steer", s?.steeringHeat == true) { vm.steeringHeat(it) }
            }
            VRow("后视镜加热", R.drawable.ic_v_sun) {
                Text(
                    if (s?.mirrorHeat == true) "已开启" else "已关闭",
                    style = T.cap,
                    color = if (s?.mirrorHeat == true) D.accent else D.ink3,
                    modifier = Modifier.padding(end = 10.dp)
                )
                CarToggle("mirror", s?.mirrorHeat == true) { vm.mirrorHeat(it) }
            }
            VRow("后风挡加热", R.drawable.ic_v_defrost) {
                Text(
                    if (s?.rearHeat == true) "加热中" else "未开启",
                    style = T.cap,
                    color = if (s?.rearHeat == true) D.accent else D.ink3,
                    modifier = Modifier.padding(end = 8.dp)
                )
                CarToggle("rearwin", s?.rearHeat == true || s?.mirrorHeat == true) { vm.mirrorHeat(it) }
            }
        }

        Gap(10)
        val spec = cn.imartin.leaplite.data.CarModel.of(vm.repo.s.carType, vm.repo.s.carName)
        VCard(pad = 13) {
            CardHead("二排座椅", "${spec.seatText} · 按车支持")
            VRow("二排左侧加热", R.drawable.ic_v_seat, first = true) {
                Text(levelText((s?.raw?.get("1879") ?: 0.0).toInt()), style = T.cap, color = D.ink2)
            }
            VRow("二排右侧加热", R.drawable.ic_v_seat) {
                Text(levelText((s?.raw?.get("1880") ?: 0.0).toInt()), style = T.cap, color = D.ink2)
            }
            VRow("二排左侧通风", R.drawable.ic_v_wind) {
                Text(levelText((s?.raw?.get("3727") ?: 0.0).toInt()), style = T.cap, color = D.ink2)
            }
            VRow("二排右侧通风", R.drawable.ic_v_wind) {
                Text(levelText((s?.raw?.get("3728") ?: 0.0).toInt()), style = T.cap, color = D.ink2)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (spec.thirdRow) "这台车的二排加热和三排共用一路数据，读到 0 就是没选装座椅加热。"
                else "二排加热 / 通风是选装件，读到 0 就是这台车没这项配置。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        // 三排：只有六座 / 七座车才有（C16），五座车（C10 / C11 / B10）直接不显示这一块
        if (spec.thirdRow) {
            Gap(10)
            VCard(pad = 13) {
                CardHead("三排座椅", "${spec.seatText} · 按车支持", icon = R.drawable.ic_v_seat)
                VRow("三排左侧加热", R.drawable.ic_v_seat, first = true) {
                    Text(levelText((s?.raw?.get("12276") ?: 0.0).toInt()), style = T.cap, color = D.ink2)
                }
                VRow("三排右侧加热", R.drawable.ic_v_seat) {
                    Text(levelText((s?.raw?.get("12277") ?: 0.0).toInt()), style = T.cap, color = D.ink2)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "三排只有加热、没有通风，也不能单独控制，这里只显示车上的实际档位。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }
    }
}

@Composable
private fun SeatCard(
    title: String,
    heat: Int,
    vent: Int,
    onHeat: (Int) -> Unit,
    onVent: (Int) -> Unit
) {
    VCard(pad = 13) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_seat, 18, D.accent)
            Spacer(Modifier.width(8.dp))
            Text(title, style = T.capM.copy(fontSize = 14.sp), color = D.ink, modifier = Modifier.weight(1f))
            Text(
                buildString {
                    if (heat > 0) append("加热 $heat 档")
                    if (heat > 0 && vent > 0) append(" · ")
                    if (vent > 0) append("通风 $vent 档")
                    if (heat == 0 && vent == 0) append("已关")
                },
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = if (heat > 0 || vent > 0) D.accent else D.ink3
            )
        }
        Spacer(Modifier.height(11.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("加热", style = T.cap, color = D.ink3, modifier = Modifier.width(34.dp))
            Seg(listOf("关", "1", "2", "3"), heat.coerceIn(0, 3)) { onHeat(it) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("通风", style = T.cap, color = D.ink3, modifier = Modifier.width(34.dp))
            Seg(listOf("关", "1", "2", "3"), vent.coerceIn(0, 3)) { onVent(it) }
        }
    }
}




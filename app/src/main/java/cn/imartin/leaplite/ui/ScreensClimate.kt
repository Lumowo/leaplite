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
import androidx.compose.ui.text.font.FontWeight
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
        // 头部：图标 + 标题/车内温度，右侧除霜快捷开关
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_wind, 27, if (on) D.accent else D.ink3)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "空调",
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
                    if (on) "运行中 · 车内 ${n1(s?.inTemp)}°" else "已关闭 · 车内 ${n1(s?.inTemp)}°",
                    style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                    color = D.ink3
                )
                StaleLine(st.updatedAt)
            }
        }
        Gap(9)

        // 温度主卡：圆环负责开关，两侧步进负责调温；风量在下方专门控制，避免重复指标
        VCard(pad = 14) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                RoundStep("−", enabled = temp > 16, size = 40) {
                    if (temp > 16) { temp -= 1; live() }
                }
                Spacer(Modifier.width(12.dp))
                RingGauge(
                    ratio = (temp - 16) / 16f,
                    size = 96,
                    stroke = 8,
                    color = if (on) D.accent else D.ink3.copy(alpha = 0.45f),
                    track = D.line,
                    modifier = Modifier.pressable {
                        if (on) vm.acOff() else apply()
                    }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "$temp",
                                style = T.display.copy(fontSize = 27.sp, lineHeight = 31.sp, letterSpacing = (-1.4).sp),
                                color = if (on) D.ink else D.ink3
                            )
                            Text(
                                "°",
                                style = T.h2.copy(fontSize = 15.sp),
                                color = D.ink3,
                                modifier = Modifier.padding(bottom = 7.dp)
                            )
                        }
                        Text(
                            if (on) "运行中" else "已关闭",
                            style = T.micro.copy(fontSize = 9.5.sp, letterSpacing = 0.3.sp),
                            color = if (on) D.accent else D.ink3
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                RoundStep("+", enabled = temp < 32, size = 40) {
                    if (temp < 32) { temp += 1; live() }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
            Spacer(Modifier.height(9.dp))
            MiniStats(
                listOf(
                    MiniSpec(R.drawable.ic_v_temp, n1(s?.inTemp), "°", "车内温度"),
                    MiniSpec(R.drawable.ic_v_temp, if (on) n0(s?.acTemp) else "$startTemp", "°", "主驾设定"),
                    MiniSpec(R.drawable.ic_v_temp, if (on) n1(s?.acTempPass) else "—", "°", "副驾设定")
                ),
                tint = D.accent
            )
        }
        Gap(9)

        // 模式 + 风量
        VCard(pad = 14) {
            CardHead("出风与风量", if (on) modeName(mode) else "空调关闭", big = true)
            Seg(listOf("制冷", "制热", "换气", "自动"), mode) { mode = it; live() }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundStep("−", enabled = fan > 1, size = 42) { if (fan > 1) { fan -= 1; live() } }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$fan", style = T.num.copy(fontSize = 21.sp), color = if (on) D.ink else D.ink3)
                        Text(
                            " / 7 档",
                            style = T.cap.copy(fontSize = 12.sp),
                            color = D.ink3,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FanBars(if (on) fan else 0, total = 7, modifier = Modifier.fillMaxWidth())
                }
                RoundStep("+", enabled = fan < 7, size = 42) { if (fan < 7) { fan += 1; live() } }
            }
            Spacer(Modifier.height(14.dp))
            Seg(listOf("外循环", "内循环"), if (recirc) 1 else 0) { recirc = it == 1; live() }
            Spacer(Modifier.height(12.dp))
            Btn(if (on) "按当前设置下发" else "开启并下发", primary = true) { apply() }
        }
        Gap(9)

        // 高频场景：四列等宽入口，避免 2×2 按钮把卡片撑得过高
        VCard(pad = 14) {
            CardHead("快捷场景", big = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SceneGridButton(
                    R.drawable.ic_v_bolt,
                    if (s?.fastCool == true) "降温中" else "极速降温",
                    active = s?.fastCool == true,
                    modifier = Modifier.weight(1f)
                ) { vm.acPreset("cool") }
                SceneGridButton(
                    R.drawable.ic_v_temp,
                    if (s?.fastHeat == true) "升温中" else "极速升温",
                    active = s?.fastHeat == true,
                    modifier = Modifier.weight(1f)
                ) { vm.acPreset("heat") }
                SceneGridButton(
                    R.drawable.ic_v_wind,
                    "快速除味",
                    modifier = Modifier.weight(1f)
                ) { vm.acPreset("odor") }
                SceneGridButton(
                    R.drawable.ic_v_defrost,
                    if (s?.defrost == true) "除霜中" else "前挡除霜",
                    active = s?.defrost == true,
                    modifier = Modifier.weight(1f)
                ) { vm.defrost(s?.defrost != true) }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                "极速降温 / 升温由车端执行，部分状态不会回读。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = D.ink3
            )
        }
        Gap(9)

        // 座舱舒适：主/副驾档位并排，加热类开关用两列网格，减少长列表的零碎感
        VCard(pad = 14) {
            CardHead("座舱舒适", "点档位直接下发", big = true)
            SeatClimateCard(
                title = "主驾",
                heat = s?.seatHeatDriver ?: 0,
                vent = s?.seatVentDriver ?: 0,
                onHeat = { vm.seat("driver", it, true) },
                onVent = { vm.seat("driver", it, false) }
            )
            Spacer(Modifier.height(9.dp))
            SeatClimateCard(
                title = "副驾",
                heat = s?.seatHeatPass ?: 0,
                vent = s?.seatVentPass ?: 0,
                onHeat = { vm.seat("copilot", it, true) },
                onVent = { vm.seat("copilot", it, false) }
            )
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ClimateToggleCell("方向盘加热", s?.steeringHeat == true, Modifier.weight(1f)) {
                    vm.steeringHeat(it)
                }
                ClimateToggleCell("后视镜加热", s?.mirrorHeat == true, Modifier.weight(1f)) {
                    vm.mirrorHeat(it)
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ClimateToggleCell(
                    "后风挡加热",
                    s?.rearHeat == true || s?.mirrorHeat == true,
                    Modifier.weight(1f)
                ) { vm.mirrorHeat(it) }
                ClimateToggleCell("前挡除霜", s?.defrost == true, Modifier.weight(1f)) {
                    vm.defrost(it)
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                "后风挡和后视镜是同一路加热，开哪个都会一起热。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = D.ink3
            )
        }

        // 出发前备车
        if (st.prep.isNotEmpty()) {
            Gap(9)
            VCard(pad = 14) {
                CardHead("出发前备车", "定时开空调", big = true)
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
        Gap(6)
    }
}

/** 空调页高频场景入口：图标在上、文案在下，四列等宽。 */
@Composable
private fun SceneGridButton(
    icon: Int,
    text: String,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .height(72.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) D.accent else D.accentSoft)
            .pressable { onClick() }
            .padding(vertical = 9.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (active) D.onAccent.copy(alpha = 0.18f) else D.accent.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            VIcon(icon, 16, if (active) D.onAccent else D.accent)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text,
            style = T.capM.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
            color = if (active) D.onAccent else D.accent,
            maxLines = 1
        )
    }
}

/** 主/副驾座椅加热通风合并卡，档位条等宽铺满。 */
@Composable
private fun SeatClimateCard(
    title: String,
    heat: Int,
    vent: Int,
    modifier: Modifier = Modifier,
    onHeat: (Int) -> Unit,
    onVent: (Int) -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(D.bg)
            .padding(11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_seat, 15, D.accent)
            Spacer(Modifier.width(7.dp))
            Text(
                title,
                style = T.capM.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                color = D.ink,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))
        SeatLevelRow("加热", heat, onHeat)
        Spacer(Modifier.height(9.dp))
        SeatLevelRow("通风", vent, onVent)
    }
}

@Composable
private fun SeatLevelRow(label: String, level: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = T.capM.copy(fontSize = 12.sp),
            color = D.ink2,
            modifier = Modifier.width(34.dp)
        )
        LevelSeg(level = level, soft = true, modifier = Modifier.weight(1f), onPick = onPick)
    }
}

/** 方向盘、后视镜等开关的两列网格单元。 */
@Composable
private fun ClimateToggleCell(
    title: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(D.bg)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = T.capM.copy(fontSize = 12.5.sp),
            color = D.ink,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        CarToggle(title, checked) { onChange(it) }
    }
}

/** 风量分段条：随卡片宽度伸缩，避免固定宽度在窄屏上拥挤。 */
@Composable
private fun FanBars(level: Int, total: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total) { i ->
            Box(
                Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (i < level) D.accent else D.line)
            )
        }
    }
}

private fun two(v: Int) = if (v < 10) "0$v" else "$v"

private fun levelText(l: Int) = if (l <= 0) "关" else "$l 档"

/** 0 至 3 档的等宽点选条：点下去先本地置位，云端档位追上再交还，9 秒没追上就回落。 */
@Composable
private fun LevelSeg(
    level: Int,
    modifier: Modifier = Modifier,
    soft: Boolean = false,
    onPick: (Int) -> Unit
) {
    var pending by remember { mutableStateOf<Int?>(null) }
    var at by remember { mutableStateOf(0L) }
    LaunchedEffect(level) { if (pending != null && level == pending) pending = null }
    LaunchedEffect(at) {
        if (at == 0L) return@LaunchedEffect
        delay(9000)
        pending = null
    }
    val show = pending ?: level
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for (i in 0..3) {
            val sel = show == i
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        when {
                            sel -> D.accent
                            soft -> D.card
                            else -> D.bg
                        }
                    )
                    .pressable {
                        pending = i
                        at = System.currentTimeMillis()
                        onPick(i)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (i == 0) "关" else "$i 档",
                    style = T.capM.copy(fontSize = 12.sp, letterSpacing = 0.sp),
                    color = if (sel) D.onAccent else D.ink2,
                    maxLines = 1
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
private fun RoundStep(text: String, enabled: Boolean = true, size: Int = 40, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (enabled) D.card else D.card.copy(alpha = 0.5f))
            .pressable(enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = T.h2.copy(fontSize = if (size >= 44) 18.sp else 16.sp),
            color = if (enabled) D.ink else D.ink3.copy(alpha = 0.5f)
        )
    }
}

@Composable
fun ComfortScreen(s: CarState?, vm: MainViewModel) {
    val capabilities = cn.imartin.leaplite.data.CarModel.capabilities(
        vm.repo.s.carType,
        vm.repo.s.carName,
        s
    )
    val spec = capabilities.model
    val showRearClimate = capabilities.showRearClimate

    Screen {
        VCard(pad = 14) {
            Text(
                if (showRearClimate || spec.thirdRow) {
                    "主/副驾座椅、方向盘、后视镜和除霜控制已统一放在「空调」页；这里只保留后排座椅状态。"
                } else {
                    "这台 ${spec.code} 的主/副驾座椅加热通风，以及方向盘、后视镜和除霜控制，已统一放在「空调」页。"
                },
                style = T.cap.copy(fontSize = 12.sp, lineHeight = 18.sp),
                color = D.ink2
            )
        }

        if (showRearClimate) {
            Gap(9)
            VCard(pad = 14) {
                CardHead("二排加热 / 通风", "${spec.seatText} · 按配置显示", big = true)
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
                    "档位为 0 表示功能关闭；若车辆没有对应选装，云端可能不会回报该信号。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }

        // 三排：只有六座 / 七座车才有（C16），五座车（C10 / C11 / B10）直接不显示这一块
        if (spec.thirdRow) {
            Gap(9)
            VCard(pad = 14) {
                CardHead("三排座椅", "${spec.seatText} · 按车支持", icon = R.drawable.ic_v_seat, big = true)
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

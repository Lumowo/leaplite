package cn.imartin.leaplite.ui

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
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ClimateScreen(st: Ui, vm: MainViewModel) {
    val s = st.state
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
        PageHead(
            "空调",
            sub = if (s == null) "暂无车况" else "${s.climateText} · 车内 ${n1(s.inTemp)}°",
            note = { StaleLine(st.updatedAt) }
        )

        // 调温和开关分开，关闭前取消待发的调温指令。
        VCard(pad = 12) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                RoundStep("−", enabled = temp > 16, size = 48) {
                    if (temp > 16) { temp -= 1; live() }
                }
                Spacer(Modifier.width(12.dp))
                RingGauge(
                    ratio = (temp - 16) / 16f,
                    size = 100,
                    stroke = 7,
                    color = if (on) D.accent else D.ink3.copy(alpha = 0.45f),
                    track = D.line
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "$temp",
                                style = T.ringNum,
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
                            s.climateText,
                            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                            color = if (on) D.accent else D.ink3
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                RoundStep("+", enabled = temp < 32, size = 48) {
                    if (temp < 32) { temp += 1; live() }
                }
            }
            Gap(9)
            Seg(listOf("制冷", "制热", "换气", "自动"), mode) { mode = it; live() }
            Gap(8)
            Btn(if (on) "关闭空调" else "开启空调", primary = true, enabled = !st.busy) {
                debounce?.cancel()
                if (on) vm.acOff() else apply()
            }
        }
        Gap(8)
        VCard() {
            CardHead("风量", "$fan 档")
            Seg(listOf("1", "2", "3", "4", "5", "6", "7"), fan - 1) {
                fan = it + 1
                live()
            }
            Gap(8)
            Seg(listOf("外循环", "内循环"), if (recirc) 1 else 0) { recirc = it == 1; live() }
            if (on) {
                Gap(8)
                Btn("应用当前设置", enabled = !st.busy) {
                    debounce?.cancel()
                    apply()
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
            Spacer(Modifier.height(9.dp))
            MiniStats(
                listOf(
                    MiniSpec(R.drawable.ic_v_temp, n1(s?.inTemp), "°", "车内温度"),
                    MiniSpec(R.drawable.ic_v_temp, if (on) n0(s.acTemp) else "$startTemp", "°", "主驾设定"),
                    MiniSpec(R.drawable.ic_v_temp, n0(s?.acTempPass?.takeIf { it in 16.0..32.0 } ?: (s?.acTemp ?: startTemp.toDouble())), "°", "副驾设定")
                ),
                tint = D.accent
            )
        }
        Gap(8)

        // 高频场景：四列等宽入口，避免 2×2 按钮把卡片撑得过高
        VCard(pad = 12) {
            CardHead("快捷场景")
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
                "极速降温/升温由车端执行，部分状态不回读。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = D.ink3
            )
        }
        Gap(8)

        // 座舱舒适：主/副驾档位并排，加热类开关用两列网格，减少长列表的零碎感
        VCard(pad = 12) {
            CardHead("座舱舒适")
            SeatClimateCard(
                title = "主驾",
                heat = s?.seatHeatDriver ?: 0,
                vent = s?.seatVentDriver ?: 0,
                onHeat = { vm.seat("driver", it, true) },
                onVent = { vm.seat("driver", it, false) }
            )
            Spacer(Modifier.height(10.dp))
            SeatClimateCard(
                title = "副驾",
                heat = s?.seatHeatPass ?: 0,
                vent = s?.seatVentPass ?: 0,
                onHeat = { vm.seat("copilot", it, true) },
                onVent = { vm.seat("copilot", it, false) }
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClimateToggleCell("方向盘加热", s?.steeringHeat == true, Modifier.weight(1f)) {
                    vm.steeringHeat(it)
                }
                ClimateToggleCell("前挡除霜", s?.defrost == true, Modifier.weight(1f)) {
                    vm.defrost(it)
                }
            }
            Spacer(Modifier.height(8.dp))
            ClimateToggleCell("后风挡 / 后视镜加热", s?.rearHeat == true || s?.mirrorHeat == true, Modifier.fillMaxWidth()) {
                vm.mirrorHeat(it)
            }
        }

        // 备车方案属于低频配置，放在页尾，不挡每天的调温与舒适开关
        Section("备车方案")
        PreparePresetSection(st, vm)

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
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(D.accentSoft)
            .then(if (active) Modifier.border(1.dp, D.accent.copy(alpha = 0.34f), RoundedCornerShape(12.dp)) else Modifier)
            .pressable { onClick() }
            .padding(vertical = 5.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(D.accent.copy(alpha = if (active) 0.16f else 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            VIcon(icon, 16, D.accent)
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text,
            style = T.capM.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
            color = D.accent,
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
            .padding(9.dp)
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
        Spacer(Modifier.height(7.dp))
        SeatLevelRow("加热", heat, onHeat)
        Spacer(Modifier.height(6.dp))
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
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            sel -> D.accentSoft
                            soft -> D.card
                            else -> D.bg
                        }
                    )
                    .then(if (sel) Modifier.border(1.dp, D.accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp)) else Modifier)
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
                    color = if (sel) D.accent else D.ink2,
                    maxLines = 1
                )
            }
        }
    }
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
            .background(if (enabled) D.bg else D.bg.copy(alpha = 0.5f))
            .pressable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = T.h2.copy(fontSize = if (size >= 44) 18.sp else 16.sp),
            color = if (enabled) D.ink else D.ink3.copy(alpha = 0.5f)
        )
    }
}

package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.QuickAction
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui

@Composable
fun HomeScreen(st: Ui, vm: MainViewModel, go: (Destination) -> Unit) {
    val car = st.state
    val capabilities = st.capabilities
    val shortcuts = remember(st.quick, st.currentVehicle) { st.quickLayout }
    var editing by rememberSaveable(st.activeVin) { mutableStateOf(false) }
    var showWindows by rememberSaveable(st.activeVin) { mutableStateOf(false) }
    val windows = QuickAction.Windows.availableFor(capabilities)
    val shade = QuickAction.Sunshade.availableFor(capabilities)
    val canLock = QuickAction.Lock.availableFor(capabilities)
    val windowTitle = when {
        windows && shade -> "车窗与遮阳帘"
        windows -> "车窗控制"
        else -> "遮阳帘控制"
    }
    Screen(onRefresh = { vm.refresh(report = true) }, refreshing = st.loading) {
        VehicleHeader(st) { go(Destination.Location) }
        Gap(10)
        VehicleSummary(st)
        Gap(9)
        VCard() {
            CardHead("快捷车控", "编辑", onClick = { editing = true }, trailingColor = D.accent)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canLock) {
                    val locked = car?.locked == true
                    ControlButton(
                        icon = if (locked) R.drawable.ic_v_unlock else R.drawable.ic_v_lock,
                        label = if (locked) "解锁车门" else "锁车",
                        status = car.lockText, warning = car?.locked == false, enabled = !st.busy
                    ) {
                        if (locked) vm.unlock() else vm.lock()
                    }
                }
                ControlButton(
                    icon = R.drawable.ic_v_wind,
                    label = "空调",
                    status = if (car?.acOn == true && car.acTemp != null) {
                        "${n0(car.acTemp)}°C · ${car.climateText}"
                    } else car.climateText,
                    active = car?.acOn == true
                ) { go(Destination.Climate) }
            }
            if (!canLock) {
                Gap(8)
                Text(car.lockText, style = T.capM, color = if (car?.locked == false) D.warn else D.ink2)
            }
            Gap(6)
            QuickRow(shortcuts.slots, busy = st.busy) { _, action -> action.execute(vm, go) }
        }
        Gap(9)
        VehicleDetails(st) { go(Destination.Records) }
        if (windows || shade) {
            Gap(9)
            Row(
                Modifier.fillMaxWidth().cardFrame().background(D.card)
                    .pressable { showWindows = true }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VIcon(if (shade) R.drawable.ic_v_sun else R.drawable.ic_v_window, 18, D.accent)
                Spacer(Modifier.width(8.dp))
                Text(windowTitle, style = T.btn, color = D.ink, modifier = Modifier.weight(1f))
                Text("›", style = T.h2, color = D.ink3)
            }
        }
    }
    if (editing) {
        ActionSheet("编辑快捷车控", { editing = false }) {
            QuickEditor(shortcuts, vm::setQuick)
            Gap(14)
            Btn("完成", primary = true) { editing = false }
        }
    }
    if (showWindows && (windows || shade)) {
        ActionSheet(windowTitle, { showWindows = false }) {
            WindowControls(st, windows, shade, vm) { showWindows = false }
            Gap(12)
            Btn("完成") { showWindows = false }
        }
    }
}

@Composable
private fun RowScope.ControlButton(
    icon: Int,
    label: String,
    status: String,
    active: Boolean = false,
    warning: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        Modifier.weight(1f).clip(RoundedCornerShape(D.rIn))
            .background(if (active) D.accentSoft else D.trackBg).pressable(enabled = enabled, onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(29.dp).background(D.card, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
            VIcon(icon, 18, if (enabled) D.accent else D.ink3)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            FitText(label, T.btn.copy(fontWeight = FontWeight.SemiBold), when {
                !enabled -> D.ink3
                active -> D.accent
                else -> D.ink
            }, minSize = 11f)
            Gap(2)
            Text(status, style = T.cap, color = if (warning) D.warn else D.ink2)
        }
    }
}

@Composable
private fun VehicleDetails(st: Ui, onStats: () -> Unit) {
    val car = st.state
    // 首页固定双栏；窄屏或大字号只压缩内边距和胎压插图，不改成上下排列。
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 336.dp * LocalDensity.current.fontScale
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            TireCard(
                car?.tires.orEmpty(), Modifier.weight(1f).fillMaxHeight(),
                unitKpa = st.tireUnitKpa, alarm = car?.tireAlarm == true, compact = compact
            )
            VCard(Modifier.weight(1f).fillMaxHeight(), pad = if (compact) 8 else 12) {
                CardHead("车况", "统计 ›", onClick = onStats, trailingColor = D.accent)
                Reading("里程", "${kmGrouped(car?.odometer)} km")
                Reading("车速", "${n0(car?.speed)} km/h")
                Reading("档位", car?.gearText ?: "—")
                Reading("车内", "${n1(car?.inTemp)} °C")
                Reading("电池", "${n0(car?.batteryTemp)} °C")
            }
        }
    }
}

@Composable
private fun Reading(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = T.cap, color = D.ink3)
        Spacer(Modifier.width(6.dp))
        FitText(value, T.btn, D.ink, Modifier.weight(1f), minSize = 11f, align = TextAlign.End)
    }
}

private val windowActions = listOf("全关" to "0", "微开" to "2", "半开" to "5", "全开" to "10")

@Composable
private fun WindowControls(st: Ui, windows: Boolean, shade: Boolean, vm: MainViewModel, onDismiss: () -> Unit) {
    val car = st.state
    if (windows) {
        CardHead(
            "车窗", car.windowText, icon = R.drawable.ic_v_window,
            trailingColor = if ((car?.windowsOpen ?: 0) > 0) D.warn else D.ink3
        )
        Gap(4)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            windowActions.forEach { (name, value) ->
                Btn(name, Modifier.weight(1f), enabled = !st.busy) {
                    onDismiss()
                    vm.windows(value)
                }
            }
        }
    }
    if (shade) {
        val position = car?.sunshade
        val open = position != null && position > 50
        VRow("遮阳帘", R.drawable.ic_v_sun, first = !windows, modifier = Modifier.padding(top = if (windows) 12.dp else 0.dp)) {
            Text(
                when {
                    position == null -> "状态未知"
                    open -> "已开启"
                    else -> "已关闭"
                },
                style = T.cap, color = D.ink3, modifier = Modifier.padding(end = 10.dp)
            )
            CarToggle("sunshade", open, enabled = !st.busy) {
                onDismiss()
                vm.sunshade(it)
            }
        }
    }
}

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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.QuickAction
import cn.imartin.leaplite.data.QuickLayout
import cn.imartin.leaplite.vm.MainViewModel

private val QuickAction.icon: Int
    get() = when (this) {
        QuickAction.Find -> R.drawable.ic_v_find
        QuickAction.Climate -> R.drawable.ic_v_wind
        QuickAction.Trunk -> R.drawable.ic_v_trunk
        QuickAction.Windows -> R.drawable.ic_v_window
        QuickAction.Lock -> R.drawable.ic_v_lock
        QuickAction.Unlock -> R.drawable.ic_v_unlock
        QuickAction.Sunshade -> R.drawable.ic_v_sun
        QuickAction.Remind -> R.drawable.ic_v_bell
        QuickAction.Energy -> R.drawable.ic_v_bolt
        QuickAction.Records -> R.drawable.ic_v_chart
    }

internal fun QuickAction.execute(vm: MainViewModel, go: (Destination) -> Unit) {
    val car = vm.st.value.state
    when (this) {
        QuickAction.Find -> vm.findCar()
        QuickAction.Trunk -> vm.trunk(car?.trunkOpen != true)
        QuickAction.Windows -> vm.windows("0")
        QuickAction.Lock -> vm.lock()
        QuickAction.Unlock -> vm.unlock()
        QuickAction.Sunshade -> vm.sunshade((car?.sunshade ?: 0) <= 50)
        QuickAction.Climate -> go(Destination.Climate)
        QuickAction.Remind -> go(Destination.Remind)
        QuickAction.Energy -> go(Destination.Energy)
        QuickAction.Records -> go(Destination.Records)
    }
}

@Composable
internal fun QuickRow(
    actions: List<QuickAction>,
    selected: Int? = null,
    busy: Boolean = false,
    onClick: (Int, QuickAction) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        actions.forEachIndexed { i, action ->
            val active = selected == i
            val enabled = !busy || action == QuickAction.Climate || action == QuickAction.Energy ||
                action == QuickAction.Remind || action == QuickAction.Records
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(D.rIn))
                    .semantics { contentDescription = if (selected != null) "位置 ${i + 1}" else action.title }
                    .pressable(enabled = enabled) { onClick(i, action) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(33.dp).clip(RoundedCornerShape(D.rIn))
                        .background(if (active) D.accent else D.trackBg),
                    contentAlignment = Alignment.Center
                ) { VIcon(action.icon, 18, when { !enabled -> D.ink3; active -> D.onAccent; else -> D.ink2 }) }
                Spacer(Modifier.height(4.dp))
                FitText(action.label, T.capM, if (active) D.accent else D.ink2, align = TextAlign.Center, minSize = 10f)
            }
        }
    }
}

@Composable
internal fun QuickSettings(layout: QuickLayout, onSelect: (Int, QuickAction) -> Unit) {
    VCard() {
        CardHead("首页快捷按钮", "点选位置后更换")
        QuickEditor(layout, onSelect)
    }
}

@Composable
internal fun QuickEditor(layout: QuickLayout, onSelect: (Int, QuickAction) -> Unit) {
    var slot by rememberSaveable { mutableIntStateOf(0) }
    val index = slot.coerceIn(layout.slots.indices)
    QuickRow(layout.slots, index) { i, _ -> slot = i }
    Gap(8)
    Text("位置 ${index + 1} · 选择已有按钮会交换位置", style = T.cap, color = D.ink3)
    Gap(8)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        layout.choices.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { action ->
                    val active = layout.slots[index] == action
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (active) D.accentSoft else D.bg)
                            .pressable { onSelect(index, action) }.heightIn(min = 44.dp)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VIcon(action.icon, 17, if (active) D.accent else D.ink3)
                        Spacer(Modifier.width(7.dp))
                        Text(action.title, style = T.btn, color = if (active) D.accent else D.ink2)
                    }
                }
                if (row.size < 2) Spacer(Modifier.weight(1f))
            }
        }
    }
}

package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import cn.imartin.leaplite.vm.MainViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.vm.Ui

@Composable
fun MoreScreen(st: Ui, vm: MainViewModel, go: (Destination) -> Unit) {
    var appearance by rememberSaveable { mutableStateOf(false) }
    val car = st.state
    val vehicle = st.currentVehicle
    Screen {
        PageHead("我的")
        VCard() {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    FitText(st.vehicleName, T.h2, D.ink)
                    Gap(4)
                    Text(
                        listOfNotNull(showPlate(vehicle), st.capabilities.model.seatText,
                            if (st.capabilities.hasFuelTank) "增程" else null).joinToString(" · "),
                        style = T.cap, color = D.ink3
                    )
                    Gap(4)
                    Text("${kmGrouped(car?.odometer)} km", style = T.num, color = D.ink)
                }
                CarIllustration(Modifier.fillMaxWidth(0.40f), tint = D.accent)
            }
            Gap(4)
            Text("${car.lockText}  ·  ${car.chargeText}", style = T.capM, color = when (car?.locked) {
                // 已锁车是正常状态，用强调色而不是语义绿：换配色时这里要跟着变
                true -> D.accent
                false -> D.warn
                null -> D.ink3
            })
        }
        Section("车辆服务")
        VCard(pad = 4) {
            MenuEntry(Destination.Location, R.drawable.ic_v_pin, "地图、停车标记与导航发到车", go)
            MenuEntry(Destination.Safety, R.drawable.ic_v_shield, "车身状态、停车监控与照片", go)
            MenuEntry(Destination.Remind, R.drawable.ic_v_bell, if (st.watching) "离车值守已开启" else "门窗、胎压与低电量提醒", go)
            MenuEntry(Destination.Automate, R.drawable.ic_v_clock, "位置场景与定时备车", go)
        }
        Section("记录与工具")
        VCard(pad = 4) {
            MenuEntry(Destination.Ops, R.drawable.ic_v_msg,
                if (st.ops.isEmpty()) "车控与设置记录" else "最近 ${st.ops.size} 条操作", go)
            MenuEntry(Destination.Dvr, R.drawable.ic_v_wave, "行车录像鱼眼矫正", go)
        }
        Section("设置")
        VCard(pad = 4) {
            MenuEntry(Destination.Settings, R.drawable.ic_v_gear, "切换车辆、操作密码与防误触", go)
            MenuRow("外观", R.drawable.ic_v_sun, Palettes.of(st.palette).label + if (st.dark) " · 深色" else " · 浅色") {
                appearance = true
            }
            MenuEntry(Destination.AppSettings, R.drawable.ic_v_gear, "快捷操作、备份与更新", go)
        }
        Gap(12)
        EmptyHint("轻驭 · 中国区云端")
    }
    if (appearance) {
        ActionSheet("外观", { appearance = false }) {
            AppearanceControls(st, vm)
            Gap(12)
            Btn("完成", primary = true) { appearance = false }
        }
    }
}

@Composable
private fun MenuEntry(destination: Destination, icon: Int, subtitle: String, go: (Destination) -> Unit) {
    MenuRow(destination.title, icon, subtitle) { go(destination) }
}

@Composable
private fun MenuRow(title: String, icon: Int, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(D.rIn))
            .pressable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(29.dp).clip(RoundedCornerShape(10.dp)).background(D.accentSoft),
            contentAlignment = Alignment.Center
        ) { VIcon(icon, 17, D.accent) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = T.bodyM, color = D.ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = T.cap, color = D.ink3)
        }
        Text("›", style = T.h2, color = D.ink3)
    }
}

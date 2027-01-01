package cn.imartin.leaplite.ui

import cn.imartin.leaplite.R

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.data.Scene
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui

@Composable
fun AutomateScreen(st: Ui, vm: MainViewModel, openHistory: (HistoryTab) -> Unit) {
    var name by remember { mutableStateOf("家") }
    var radiusIdx by remember { mutableStateOf(1) }
    var actionIdx by remember { mutableStateOf(0) }
    val radii = listOf(150, 300, 500)
    val actions = Scene.ACTIONS

    Screen {
        CloudScheduleSection(st, vm)

        Gap(12)
        Text("位置场景", style = T.h2, color = D.ink)
        Spacer(Modifier.height(4.dp))
        Text("按车辆坐标判断进驻，不需要手机定位权限。", style = T.cap.copy(fontSize = 11.5.sp), color = D.ink3)
        Spacer(Modifier.height(12.dp))

        if (st.scenes.isEmpty()) {
            VCard {
                EmptyState(
                    text = "还没有场景",
                    sub = "用车辆当前位置建一个「家」或「公司」，进圈自动执行你选的指令",
                    icon = R.drawable.ic_v_pin,
                    compact = true
                )
            }
        } else {
            st.scenes.forEach { sc ->
                VCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sc.name, style = T.capM.copy(fontSize = 14.sp), color = D.ink)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "${sc.radius} 米内 · ${Scene.label(sc.action)}" + if (sc.lastInside) " · 在圈内" else "",
                                style = T.cap.copy(fontSize = 11.5.sp),
                                color = D.ink3
                            )
                        }
                        PillToggle(checked = sc.enabled) { vm.toggleScene(sc.id, it) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Seg(actions.map { Scene.label(it) }, actions.indexOf(sc.action)) {
                        vm.updateScene(sc.id, actions[it], sc.radius)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(
                            "删除场景",
                            style = T.capM.copy(fontSize = 12.sp),
                            color = D.warn,
                            modifier = Modifier
                                .pressable { vm.deleteScene(sc.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(8.dp))
        VCard {
            CardHead("最近触发", if (st.sceneLogs.isEmpty()) "暂无" else "${st.sceneLogs.size} 条")
            if (st.sceneLogs.isEmpty()) {
                Text("车开进圈内并停稳后会在这里留一条记录。", style = T.cap.copy(fontSize = 12.sp), color = D.ink3)
            } else {
                st.sceneLogs.take(5).forEachIndexed { i, line ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                    Text(
                        line,
                        style = T.cap.copy(fontSize = 12.sp),
                        color = if (line.contains("失败")) D.warn else D.ink2,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                if (st.sceneLogs.size > 5) {
                    SeeAllRow("查看全部 ${st.sceneLogs.size} 条") { openHistory(HistoryTab.Scenes) }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        VCard {
            CardHead("新建场景", note = "车速为 0 时触发；需已设 4 位操作密码并开启后台值守")
            InputField("名称", name, placeholder = "家 / 公司 / 学校") { name = it }
            Spacer(Modifier.height(12.dp))
            Text("半径", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(6.dp))
            Seg(radii.map { "$it 米" }, radiusIdx) { radiusIdx = it }
            Spacer(Modifier.height(12.dp))
            Text("进场动作", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(6.dp))
            Seg(actions.map { Scene.label(it) }, actionIdx) { actionIdx = it }
            Spacer(Modifier.height(14.dp))
            Btn("用车辆当前位置创建") { vm.addScene(name, radii[radiusIdx], actions[actionIdx]) }
        }
        Spacer(Modifier.height(12.dp))
    }
}

package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.data.Prep
import cn.imartin.leaplite.data.Scene
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui

@Composable
fun AutomateScreen(st: Ui, vm: MainViewModel) {
    var name by remember { mutableStateOf("家") }
    var radiusIdx by remember { mutableStateOf(1) }
    var actionIdx by remember { mutableStateOf(0) }
    val radii = listOf(150, 300, 500)
    val actions = Scene.ACTIONS

    Screen {
        Text(
            "自动化",
            style = T.h1.copy(
                fontSize = 18.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = D.ink
        )
        Gap(3)
        Text("位置场景用车辆坐标触发；定时备车按时间本地触发。", style = T.cap.copy(fontSize = 11.5.sp), color = D.ink3)
        Gap(9)

        PrepSection(st, vm)

        Gap(9)
        Text("位置场景", style = T.h2, color = D.ink)
        Gap(4)
        Text("用车辆自己的坐标判断进驻，不需要手机定位权限。", style = T.cap, color = D.ink3)
        Gap(9)

        SectionTitle("已建场景")
        if (st.scenes.isEmpty()) {
            CardBox(pad = 14) {
                Text("还没有场景。下面用车辆当前位置建一个，比如“家”或“公司”。", style = T.cap, color = D.ink2)
            }
        } else {
            st.scenes.forEach { sc ->
                CardBox(pad = 14) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sc.name, style = T.bodyM, color = D.ink)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${sc.radius} 米内 · ${Scene.label(sc.action)}" +
                                    if (sc.lastInside) " · 当前在圈内" else "",
                                style = T.cap,
                                color = D.ink3
                            )
                        }
                        PillToggle(checked = sc.enabled) { vm.toggleScene(sc.id, it) }
                    }
                    Gap(9)
                    Seg(actions.map { Scene.label(it) }, actions.indexOf(sc.action)) {
                        vm.updateScene(sc.id, actions[it], sc.radius)
                    }
                    Gap(8)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(
                            "删除",
                            style = T.capM,
                            color = D.warn,
                            modifier = Modifier
                                .clickable { vm.deleteScene(sc.id) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
                Gap(9)
            }
        }

        Gap(9)
        SectionTitle("最近触发")
        CardBox(pad = 14) {
            if (st.sceneLogs.isEmpty()) {
                Text(
                    "还没有触发记录。车开进圈里并停稳后，这里会留一条，最多存 10 条。",
                    style = T.cap,
                    color = D.ink2
                )
            } else {
                st.sceneLogs.take(5).forEachIndexed { i, line ->
                    if (i > 0) Spacer(Modifier.height(7.dp))
                    Text(
                        line,
                        style = T.cap,
                        color = if (line.contains("失败")) D.warn else D.ink2
                    )
                }
                if (st.sceneLogs.size > 5) {
                    Spacer(Modifier.height(7.dp))
                    Text("本机只留最近 10 条", style = T.micro, color = D.ink3)
                }
            }
        }

        Gap(9)
        SectionTitle("新建场景")
        CardBox(pad = 14) {
            InputField("名称", name, placeholder = "家 / 公司 / 学校") { name = it }
            Gap(9)
            Text("半径", style = T.cap, color = D.ink3)
            Seg(radii.map { "$it 米" }, radiusIdx) { radiusIdx = it }
            Gap(9)
            Text("进场动作", style = T.cap, color = D.ink3)
            Seg(actions.map { Scene.label(it) }, actionIdx) { actionIdx = it }
            Gap(9)
            Btn("用车辆当前位置创建") { vm.addScene(name, radii[radiusIdx], actions[actionIdx]) }
            Gap(8)
            Text(
                "只在车速为 0 时执行；车控动作需要已设置 4 位操作密码。想让它常驻判定，记得打开「离车提醒」的后台值守。",
                style = T.cap,
                color = D.ink3
            )
        }
        Gap(9)
        EmptyHint("坐标坐标系 GCJ-02，与高德一致")
    }
}

@Composable
private fun PrepSection(st: Ui, vm: MainViewModel) {
    var hour by remember { mutableStateOf("07") }
    var minute by remember { mutableStateOf("30") }
    var days by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) }
    var tempIdx by remember { mutableStateOf(3) }
    var heat by remember { mutableStateOf(0) }
    val temps = listOf(18, 20, 22, 24, 26)

    SectionTitle("定时备车")
    if (st.prep.isEmpty()) {
        CardBox(pad = 14) {
            Text("还没有计划。设一条工作日早上 7:30 的，出门前车里就是合适温度。", style = T.cap, color = D.ink2)
        }
        Gap(9)
    } else {
        st.prep.forEach { p ->
            CardBox(pad = 14) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Prep.time(p), style = T.h2, color = D.ink)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${Prep.daysText(p.days)} · ${p.temp}℃" +
                                if (p.heat > 0) " · 主驾 ${p.heat} 档" else "",
                            style = T.cap,
                            color = D.ink3
                        )
                    }
                    PillToggle(checked = p.enabled) { vm.togglePrep(p.id, it) }
                }
                Gap(8)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        "立即执行",
                        style = T.capM,
                        color = D.accent,
                        modifier = Modifier
                            .clickable { vm.runPrepNow(p.id) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                    Text(
                        "删除",
                        style = T.capM,
                        color = D.warn,
                        modifier = Modifier
                            .clickable { vm.deletePrep(p.id) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
            Gap(9)
        }
    }

    CardBox(pad = 14) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                InputField("小时", hour) {
                    if (it.length <= 2) hour = it.filter { c -> c.isDigit() }
                }
            }
            Spacer(Modifier.padding(horizontal = 5.dp))
            Column(Modifier.weight(1f)) {
                InputField("分钟", minute) {
                    if (it.length <= 2) minute = it.filter { c -> c.isDigit() }
                }
            }
        }
        Gap(9)
        Text("重复", style = T.cap, color = D.ink3)
        Gap(6)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Prep.DAY_LABELS.forEachIndexed { i, label ->
                val d = i + 1
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (d in days) D.accent else D.bg)
                        .clickable {
                            days = if (d in days) days - d else days + d
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, style = T.capM, color = if (d in days) D.onAccent else D.ink2)
                }
            }
        }
        Gap(9)
        Text("空调温度", style = T.cap, color = D.ink3)
        Seg(temps.map { "$it℃" }, tempIdx) { tempIdx = it }
        Gap(9)
        Text("主驾座椅加热", style = T.cap, color = D.ink3)
        Seg(listOf("关", "1 档", "2 档", "3 档"), heat) { heat = it }
        Gap(9)
        Btn("保存备车计划") {
            val h = hour.toIntOrNull() ?: 7
            val m = minute.toIntOrNull() ?: 30
            vm.addPrep(h, m, days, temps[tempIdx], heat)
        }
        Gap(8)
        Text(
            "到点自动开空调、开座椅加热，成功失败都会通知你。手机省电时可能晚几分钟，但一天只跑一次。",
            style = T.cap,
            color = D.ink3
        )
    }
}

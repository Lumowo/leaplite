package cn.imartin.leaplite.ui

import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import java.util.Locale

@Composable
fun RemindScreen(st: Ui, vm: MainViewModel) {
    var flags by remember { mutableStateOf(vm.remindFlags()) }
    fun flip(key: String, v: Boolean) {
        flags = flags + (key to v)
        vm.setRemindFlag(key, v)
    }
    val s = st.state
    // 手动检查时顶部给统一黑圈；判定结论走顶部结果条，由 MainActivity 统一渲染
    Screen(refreshing = st.loading) {
        VCard(pad = 16) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(D.accentSoft),
                    contentAlignment = Alignment.Center
                ) { VIcon(R.drawable.ic_v_bell, 18, D.accent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (st.watching) "离车值守已开启" else "离车自动值守",
                        style = T.capM.copy(fontSize = 14.sp, lineHeight = 19.sp),
                        color = if (st.watching) D.accent else D.ink
                    )
                    Spacer(Modifier.height(2.dp))
                    if (st.watching) {
                        val ctx = LocalContext.current
                        val beat = vm.repo.store.lastWatchBeatAt
                        val ageSec = if (beat > 0L) (System.currentTimeMillis() - beat) / 1000L else -1L
                        val beatOk = ageSec in 0..90
                        Text(
                            if (beatOk) "后台心跳正常 · ${ageSec} 秒前刚检查" else "后台心跳超时，正在拉起值守",
                            style = T.cap.copy(fontSize = 11.sp, lineHeight = 15.sp),
                            color = if (beatOk) D.ink3 else D.warn
                        )
                        if (!beatOk) {
                            androidx.compose.runtime.LaunchedEffect(Unit) {
                                runCatching { cn.imartin.leaplite.svc.WatchService.start(ctx) }
                            }
                        }
                    } else {
                        Text("开启后自动检查门窗、胎压与低电量", style = T.cap.copy(fontSize = 11.sp, lineHeight = 15.sp), color = D.ink3)
                    }
                }
                PillToggle(checked = st.watching) { vm.setWatching(it) }
            }
            Spacer(Modifier.height(12.dp))
            Text("实时车况 · 驻车 ${st.awayDelaySec} 秒后判定", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckCell("门锁", R.drawable.ic_v_lock, s?.locked == true, if (s?.locked == true) "已锁" else "未锁", Modifier.weight(1f))
                CheckCell("车窗", R.drawable.ic_v_window, (s?.windowsOpen ?: 0) == 0, if ((s?.windowsOpen ?: 0) == 0) "已关" else "${s?.windowsOpen} 扇开", Modifier.weight(1f))
                CheckCell("尾门", R.drawable.ic_v_trunk, s?.trunkOpen != true, if (s?.trunkOpen == true) "开着" else "已关", Modifier.weight(1f))
                CheckCell("胎压", R.drawable.ic_v_tire, s?.tireAlarm != true, if (s?.tireAlarm == true) "报警" else "正常", Modifier.weight(1f))
            }
        }
        Gap(8)
        // 检查项目
        VCard(pad = 16) {
            CardHead("离车检查项", "${flags.count { it.value }} 项已开启")
            RemindRow("车门未锁", "解锁后一直没锁", R.drawable.ic_v_lock, flags["lock"] == true) { flip("lock", it) }
            RemindRow("车窗未关", "任一车窗未关到位", R.drawable.ic_v_window, flags["window"] == true) { flip("window", it) }
            RemindRow("后备箱未关", "尾门开着离车", R.drawable.ic_v_trunk, flags["trunk"] == true) { flip("trunk", it) }
            RemindRow("胎压异常", "低于 2.0 bar 或报警位", R.drawable.ic_v_tire, flags["tire"] == true) { flip("tire", it) }
            RemindRow("低电量", "30% / 20% / 10% 三档", R.drawable.ic_v_battery, flags["soc"] == true) { flip("soc", it) }
            RemindRow("充电完成或中断", "充完、意外停止", R.drawable.ic_v_bolt, flags["charge"] == true) { flip("charge", it) }
        }
        Gap(8)

        // 手动动作
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ActCard(
                title = if (st.loading) "正在检查…" else "现在检查一次",
                sub = if (st.loading) "正在读取车况并判定" else "立即读一遍车况并判定",
                icon = R.drawable.ic_v_refresh,
                primary = false,
                modifier = Modifier.weight(1f)
            ) { vm.checkAwayNow() }
            ActCard(
                title = "上锁 + 关窗",
                sub = "一次收尾",
                icon = R.drawable.ic_v_window,
                modifier = Modifier.weight(1f)
            ) { vm.lockAndCloseWindows() }
        }
        Gap(8)

        VCard(pad = 16) {
            CardHead("判定与通知", note = "任一检查项异常即推送通知，恢复后自动消失")
            Text("离车等待", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(8.dp))
            Seg(
                listOf("30 秒", "60 秒", "90 秒"),
                when (st.awayDelaySec) {
                    30 -> 0
                    90 -> 2
                    else -> 1
                }
            ) { i -> vm.setAwayDelay(listOf(30, 60, 90)[i]) }
            Spacer(Modifier.height(6.dp))
            Text("越短越及时，临时拿东西易误报", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)
            Spacer(Modifier.height(14.dp))
            Text("后台刷新频率", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(8.dp))
            Seg(
                listOf("30 秒", "60 秒", "120 秒"),
                when (st.pollSec) {
                    30 -> 0
                    120 -> 2
                    else -> 1
                }
            ) { i -> vm.setPoll(listOf(30, 60, 120)[i]) }
            Spacer(Modifier.height(6.dp))
            Text("越快越灵敏，也越费流量与电量", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)
        }
        Gap(8)
        var msgOta by remember { mutableStateOf(vm.repo.store.msgNotifyOta) }
        var msgAll by remember { mutableStateOf(vm.repo.store.msgNotifyAll) }
        var msgShow by remember { mutableStateOf(false) }
        var msgLoading by remember { mutableStateOf(false) }
        var msgRes by remember { mutableStateOf<cn.imartin.leaplite.data.Repo.MsgListResult?>(null) }
        val mScope = rememberCoroutineScope()

        fun loadMsgs() {
            msgLoading = true
            mScope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { vm.repo.fetchCarMessages(1, 20) }.getOrNull() }
                msgLoading = false
                msgRes = r ?: cn.imartin.leaplite.data.Repo.MsgListResult(false, emptyList(), "请求异常，请检查网络或稍后重试")
            }
        }

        VCard(pad = 16) {
            CardHead(
                "官方车辆消息与 OTA 推送",
                trailing = "云端消息",
                note = "OTA 升级、故障与官方通知都会推送")
            RemindRow("车机 OTA 升级推送", "固件 / 系统升级官方消息", R.drawable.ic_v_refresh, msgOta) { on ->
                msgOta = on
                vm.repo.store.msgNotifyOta = on
            }
            RemindRow("其它官方新消息", "含活动与客服通知（默认关）", R.drawable.ic_v_bell, msgAll) { on ->
                msgAll = on
                vm.repo.store.msgNotifyAll = on
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftAction("查看消息列表", Modifier.weight(1f), primary = false) {
                    msgShow = true
                    loadMsgs()
                }
                SoftAction("立即检查新消息", Modifier.weight(1f), primary = false) {
                    mScope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { vm.repo.fetchCarMessages(1, 10) }.getOrNull() }
                        if (r != null && r.ok) {
                            val latest = r.messages.maxOfOrNull { it.timeMs } ?: 0L
                            if (vm.repo.store.msgNotifyLastTs <= 0L && latest > 0L) {
                                vm.repo.store.msgNotifyLastTs = latest
                                vm.note("已建立消息时间基线：当前共 ${r.messages.size} 条官方消息，之后有新推送再提醒")
                            } else {
                                vm.note("已检查：当前最新消息时间为 " + (if (latest > 0) java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(latest)) else "未知") + "，无漏报")
                            }
                        } else {
                            vm.note("读取官方消息失败：" + (r?.debug?.lineSequence()?.firstOrNull()?.take(50) ?: "网络异常"))
                        }
                    }
                }
            }
            if (!st.watching) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "自动推送需开启上方「离车自动值守」，每 10 分钟检查一次。",
                    style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp),
                    color = D.ink3
                )
            }
        }

        if (msgShow) {
            Dialog(onDismissRequest = { msgShow = false }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 640.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(D.card)
                        .border(1.dp, D.line, RoundedCornerShape(24.dp))
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("官方车辆消息", style = T.h2.copy(fontSize = 17.sp), color = D.ink)
                            Spacer(Modifier.height(3.dp))
                            Text(if (msgRes?.ok == false) msgRes?.debug.orEmpty() else "云端官方通知与升级推送", style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 14.sp), color = if (msgRes?.ok == false) D.warn else D.ink3)
                        }
                        Text("刷新", style = T.capM.copy(fontSize = 12.sp), color = D.accent, modifier = Modifier.pressable { if (!msgLoading) loadMsgs() }.padding(8.dp))
                        Text("关闭", style = T.capM, color = D.accent, modifier = Modifier.pressable { msgShow = false }.padding(8.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        val r = msgRes
                        when {
                            msgLoading && r == null -> Text("正在探测国内消息接口并拉取列表…", style = T.cap, color = D.ink3)
                            r == null -> Text("暂无数据", style = T.cap, color = D.ink3)
                            !r.ok -> Text(r.debug, style = T.micro.copy(fontSize = 11.sp, lineHeight = 17.sp), color = D.warn)
                            r.messages.isEmpty() -> EmptyState(
                                text = "云端返回成功，但当前账号没有官方消息",
                                sub = "新车发布、保养召回这类通知会汇总到这里",
                                icon = R.drawable.ic_v_bell,
                                compact = true
                            )
                            else -> Column {
                                r.messages.forEach { m ->
                                    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (m.unread) {
                                                Box(Modifier.size(6.dp).clip(CircleShape).background(D.accent))
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            Text(
                                                m.title.ifBlank { "官方通知" },
                                                style = T.capM.copy(fontSize = 13.sp, fontWeight = if (m.unread) FontWeight.Bold else FontWeight.Normal),
                                                color = D.ink,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                if (m.timeMs > 0L) java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(m.timeMs)) else "",
                                                style = T.micro.copy(fontSize = 10.sp),
                                                color = D.ink3
                                            )
                                        }
                                        if (m.text.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(m.text, style = T.micro.copy(fontSize = 11.sp, lineHeight = 16.sp), color = D.ink2)
                                        }
                                    }
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                                }
                            }
                        }
                    }
                }
            }
        }
        Gap(4)
    }
}

@Composable
private fun CheckCell(label: String, icon: Int, ok: Boolean, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (ok) D.accent.copy(alpha = 0.10f) else D.warn.copy(alpha = 0.14f))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VIcon(icon, 16, if (ok) D.accent else D.warn)
        Spacer(Modifier.height(5.dp))
        Text(value, style = T.capM.copy(fontSize = 11.sp), color = if (ok) D.accent else D.warn)
        Spacer(Modifier.height(2.dp))
        Text(label, style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp), color = D.ink3)
    }
}

@Composable
private fun RemindRow(title: String, sub: String, icon: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    VRow(title, icon, sub = sub) {
        PillToggle(checked = on, onChange = onChange)
    }
}


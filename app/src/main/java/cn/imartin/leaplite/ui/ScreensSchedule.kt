package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.CloudSchedule
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CloudScheduleSection(st: Ui, vm: MainViewModel) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<CloudSchedule>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var readAllOk by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    var hour by remember { mutableStateOf("07") }
    var minute by remember { mutableStateOf("30") }
    var localDays by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) }
    var typeIdx by remember { mutableStateOf(0) }
    val presets = remember { vm.repo.store.preparePresets() }
    var presetIdx by remember { mutableStateOf(0) }
    var readHint by remember { mutableStateOf("") }

    LaunchedEffect(reloadKey) {
        loading = true
        val (l, ok) = withContext(Dispatchers.IO) {
            runCatching { vm.repo.listCloudSchedules() }.getOrDefault(Pair(emptyList(), false))
        }
        list = l
        readAllOk = ok
        readHint = vm.repo.lastScheduleReadHint
        loading = false
    }

    VCard(pad = 12) {
        CardHead(
            "车端定时计划",
            trailing = if (loading) "读取中…" else "刷新",
            accent = true,
            onClick = { reloadKey++ },
            icon = R.drawable.ic_v_clock,
            note = "存在车机里，手机关机或退出也会按时执行"
        )

        when {
            loading -> Text("正在读取车机现有定时计划…", style = T.cap, color = D.ink3)
            list.isEmpty() -> EmptyState(
                text = if (readAllOk) "暂无定时计划" else "暂未读回车端计划",
                sub = when {
                    readAllOk -> "在下方新建一条，存在车机里，手机不在也会按时执行"
                    readHint.isNotBlank() -> "可在下方新建；写入前会先请你确认是否覆盖原有计划"
                    else -> "保存时会尝试合并，合并不了会请你确认覆盖"
                },
                icon = R.drawable.ic_v_clock,
                compact = true
            )
            else -> list.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${item.timeLabel} · ${item.summary}",
                            style = T.capM,
                            color = if (item.enabled) D.ink else D.ink3
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${item.daysLabel} · ${when (item.cmdId) { 361 -> "备车计划(361)"; 161 -> "电池预热(161)"; else -> "空调计划(171)" }} · 下次 ${item.nextRunLabel()}",
                            style = T.micro.copy(fontSize = 10.sp),
                            color = D.ink3
                        )
                    }
                    PillToggle(checked = item.enabled, enabled = !busy) {
                        busy = true
                        scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                runCatching { vm.repo.mutateCloudSchedule(item, toggle = true) }
                            }
                            busy = false
                            r.onSuccess { vm.note("车端定时开关已更新"); reloadKey++ }
                                .onFailure { vm.note(it.message ?: "修改失败") }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        "删除",
                        style = T.capM.copy(fontSize = 11.5.sp),
                        color = D.warn,
                        modifier = Modifier.pressable {
                            if (busy) return@pressable
                            vm.askConfirm(
                                "删除车端这条定时计划？",
                                "将从车机定时计划列表中移除 ${item.timeLabel}（${item.daysLabel}），其余计划保留。",
                                "删除"
                            ) {
                                busy = true
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) {
                                        runCatching { vm.repo.mutateCloudSchedule(item, toggle = false) }
                                    }
                                    busy = false
                                    r.onSuccess { vm.note("车端定时计划已删除"); reloadKey++ }
                                        .onFailure { vm.note(it.message ?: "删除失败") }
                                }
                            }
                        }.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (!loading && readHint.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(readHint, style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp), color = D.ink3)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
        Spacer(Modifier.height(10.dp))
        Text("新增车端定时", style = T.capM, color = D.ink)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) { InputField("小时", hour) { if (it.length <= 2) hour = it.filter { c -> c.isDigit() } } }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { InputField("分钟", minute) { if (it.length <= 2) minute = it.filter { c -> c.isDigit() } } }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CloudSchedule.WEEK_LABELS.forEachIndexed { i, label ->
                val localD = i + 1 // 1=周一 .. 7=周日
                val on = localD in localDays
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (on) D.accentSoft else D.bg)
                        .border(1.dp, if (on) D.accent.copy(alpha = 0.35f) else D.line, RoundedCornerShape(9.dp))
                        .pressable { localDays = if (on) localDays - localD else localDays + localD }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, style = T.capM, color = if (on) D.accent else D.ink2)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Seg(listOf("备车组合（含座椅）", "纯空调", "电池预热"), typeIdx) { typeIdx = it }
        Spacer(Modifier.height(6.dp))
        val activePreset = presets.getOrNull(presetIdx.coerceIn(0, (presets.size - 1).coerceAtLeast(0)))
        if (typeIdx != 2 && presets.isNotEmpty() && activePreset != null) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEachIndexed { i, p ->
                    Chip(p.name, presetIdx == i) { presetIdx = i }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(activePreset.summary(), style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp), color = D.ink3)
        } else if (typeIdx == 2) {
            Text("到点自动加热动力电池，低温充电或出发前更护电池。", style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp), color = D.ink3)
        }
        Spacer(Modifier.height(10.dp))
        SoftAction(if (busy) "正在下发…" else "保存到车端定时", Modifier.fillMaxWidth(), enabled = !busy && (typeIdx == 2 || activePreset != null)) {
            if (localDays.isEmpty()) {
                vm.note("至少选择一天重复日期")
                return@SoftAction
            }
            val h = (hour.toIntOrNull() ?: 7).coerceIn(0, 23)
            val m = (minute.toIntOrNull() ?: 30).coerceIn(0, 59)
            val days0 = localDays.sorted().map { CloudSchedule.toCloudDay(it) }
            val cmdId = when (typeIdx) { 0 -> 361; 1 -> 171; else -> 161 }
            val entry = when (cmdId) {
                361 -> CloudSchedule.build361(activePreset ?: return@SoftAction, h, m, days0)
                171 -> CloudSchedule.build171(activePreset ?: return@SoftAction, h, m, days0)
                else -> CloudSchedule.build161(h, m, days0)
            }
            busy = true
            scope.launch {
                val planRes = withContext(Dispatchers.IO) {
                    runCatching { vm.repo.buildUpsertPlanPayload(cmdId, entry) }
                }
                busy = false
                val plan = planRes.getOrNull()
                if (plan == null) {
                    vm.note(planRes.exceptionOrNull()?.message ?: "读取现有计划失败")
                    return@launch
                }
                if (plan.reason.contains("已达 12 条")) {
                    vm.note(plan.reason)
                    return@launch
                }
                if (plan.needConfirmOverwrite) {
                    vm.askConfirm(
                        "云端计划回读不完整，需确认覆盖风险",
                        "暂时读不到车端现有计划（${plan.reason}）。车端定时为整组覆盖写入，继续可能替换原有预约，是否仍写入？",
                        "确认写入"
                    ) {
                        busy = true
                        scope.launch {
                            val w = withContext(Dispatchers.IO) {
                                runCatching { vm.repo.writeSchedulePayload(cmdId, plan.payload) }
                            }
                            busy = false
                            w.onSuccess { vm.note("车端定时计划已下发"); reloadKey++ }
                                .onFailure { vm.note(it.message ?: "下发失败") }
                        }
                    }
                } else {
                    busy = true
                    scope.launch {
                        val w = withContext(Dispatchers.IO) {
                            runCatching { vm.repo.writeSchedulePayload(cmdId, plan.payload) }
                        }
                        busy = false
                        w.onSuccess { vm.note("已合并现有计划并保存到车端"); reloadKey++ }
                            .onFailure { vm.note(it.message ?: "下发失败") }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "保存前自动合并车端现有计划。",
            style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp),
            color = D.ink3
        )
    }
}

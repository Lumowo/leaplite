package cn.imartin.leaplite.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.CloudSchedule
import cn.imartin.leaplite.data.DiagReport
import cn.imartin.leaplite.data.PoiParser
import cn.imartin.leaplite.data.PoiSpot
import cn.imartin.leaplite.data.PreparePreset
import cn.imartin.leaplite.data.TripRecord
import cn.imartin.leaplite.openCarMap
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun psHm(ts: Long): String = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))
internal fun psFullHm(ts: Long): String = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ts))

// ================= 1. 一键备车方案（cmd 360） =================

@Composable
fun PreparePresetSection(s: CarState?, vm: MainViewModel) {
    val vehicles = vm.st.value.vehicles
    val currentVehicle = vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: vehicles.firstOrNull()
    val canPrepareCar = cn.imartin.leaplite.data.CarModel.capabilities(currentVehicle, s).hasRight(360)
    var presets by remember { mutableStateOf(vm.repo.store.preparePresets()) }
    var editTarget by remember { mutableStateOf<PreparePreset?>(null) }
    var editOpen by remember { mutableStateOf(false) }

    VCard(pad = 16) {
        CardHead(
            "一键备车",
            trailing = "组合方案 · 一次下发",
            icon = R.drawable.ic_v_wind,
            note = "空调、座椅、方向盘等偏好打包，上车前一键执行"
        )
        if (!canPrepareCar) {
            Text(
                "当前账号无一键备车权限（rightList 360），可在官方 App 共享权限中开启。",
                style = T.cap, color = D.ink3
            )
            Spacer(Modifier.height(8.dp))
        }
        presets.forEachIndexed { idx, p ->
            if (idx > 0) Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(D.bg)
                    .padding(start = 11.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .pressable { editTarget = p; editOpen = true }
                        .padding(vertical = 3.dp)
                ) {
                    Text(p.name, style = T.capM.copy(fontSize = 13.sp), color = D.ink)
                    Spacer(Modifier.height(3.dp))
                    Text(p.summary(), style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 15.sp), color = D.ink3)
                }
                SoftAction("执行", enabled = canPrepareCar) { vm.prepareNow(p) }
            }
        }
        if (presets.isEmpty()) {
            EmptyState(
                text = "还没有方案",
                sub = "点下方「＋ 新建方案」，把温度、座椅和风向存成一套，出门前一键执行",
                icon = R.drawable.ic_v_gear,
                compact = true
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("点已有方案可编辑", style = T.cap.copy(fontSize = 11.sp), color = D.ink3, modifier = Modifier.weight(1f))
            Text(
                "＋ 新建方案",
                style = T.capM.copy(fontSize = 12.5.sp),
                color = D.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(D.accentSoft)
                    .pressable { editTarget = null; editOpen = true }
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            )
        }
    }

    if (editOpen) {
        PresetEditDialog(
            initial = editTarget,
            onDismiss = { editOpen = false },
            onSave = { saved ->
                val list = presets.toMutableList()
                val idx = list.indexOfFirst { it.id == saved.id }
                if (idx >= 0) list[idx] = saved else list.add(saved)
                vm.repo.store.savePreparePresets(list)
                presets = list
                editOpen = false
                vm.note("备车方案已保存")
            },
            onDelete = { target ->
                val list = presets.filterNot { it.id == target.id }
                vm.repo.store.savePreparePresets(list)
                presets = list
                editOpen = false
                vm.note("已删除方案")
            }
        )
    }
}

@Composable
private fun PresetEditDialog(
    initial: PreparePreset?,
    onDismiss: () -> Unit,
    onSave: (PreparePreset) -> Unit,
    onDelete: (PreparePreset) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var temp by remember { mutableStateOf(initial?.temp ?: 24) }
    var fan by remember { mutableStateOf(initial?.fan ?: 3) }
    var modeIdx by remember { mutableStateOf(when (initial?.mode) { "cold" -> 0; "hot" -> 1; else -> 2 }) }
    var recirc by remember { mutableStateOf(initial?.recirc ?: true) }
    var defrost by remember { mutableStateOf(initial?.defrost ?: false) }
    var sd by remember { mutableStateOf(initial?.seatDriver ?: 0) }
    var sp by remember { mutableStateOf(initial?.seatPass ?: 0) }
    var steer by remember { mutableStateOf(initial?.steerHeat ?: false) }
    var mirror by remember { mutableStateOf(initial?.mirrorHeat ?: false) }
    var delConfirm by remember { mutableStateOf(false) }
    val modes = listOf("cold", "hot", "nohotcold")

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(D.card)
                .border(1.dp, D.line, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            Text(if (initial == null) "新建备车方案" else "编辑备车方案", style = T.h2, color = D.ink)
            Spacer(Modifier.height(12.dp))
            InputField("方案名称", name, placeholder = "如：夏日速冷") { name = it }
            Spacer(Modifier.height(10.dp))
            Text("温度与风量", style = T.cap, color = D.ink3)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("温度", style = T.capM, color = D.ink2, modifier = Modifier.width(36.dp))
                SoftAction("−", Modifier.weight(1f), primary = false, enabled = temp > 18) { temp -= 1 }
                Text("${temp}℃", style = T.capM.copy(fontSize = 14.sp), color = D.ink, modifier = Modifier.width(46.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                SoftAction("＋", Modifier.weight(1f), primary = false, enabled = temp < 32) { temp += 1 }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("风量", style = T.capM, color = D.ink2, modifier = Modifier.width(36.dp))
                SoftAction("−", Modifier.weight(1f), primary = false, enabled = fan > 1) { fan -= 1 }
                Text("${fan} 挡", style = T.capM.copy(fontSize = 14.sp), color = D.ink, modifier = Modifier.width(46.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                SoftAction("＋", Modifier.weight(1f), primary = false, enabled = fan < 7) { fan += 1 }
            }
            Spacer(Modifier.height(10.dp))
            Seg(listOf("制冷", "制热", "通风"), modeIdx) { modeIdx = it }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("内循环", recirc) { recirc = !recirc }
                Chip("前挡除雾", defrost) { defrost = !defrost }
                Chip("方向盘加热", steer) { steer = !steer }
                Chip("后视镜加热", mirror) { mirror = !mirror }
            }
            Spacer(Modifier.height(12.dp))
            Text("主驾座椅（加热 / 通风）", style = T.cap, color = D.ink3)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                PreparePreset.seatOptions().forEach { (code, label) ->
                    Chip(label, sd == code) { sd = code }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("副驾座椅（加热 / 通风）", style = T.cap, color = D.ink3)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                PreparePreset.seatOptions().forEach { (code, label) ->
                    Chip(label, sp == code) { sp = code }
                }
            }
            Spacer(Modifier.height(16.dp))
            SoftAction("保存方案", Modifier.fillMaxWidth(), enabled = name.trim().isNotEmpty()) {
                val baseId = initial?.id?.ifBlank { null } ?: ("p_" + System.currentTimeMillis())
                onSave(
                    PreparePreset(
                        id = baseId, name = name.trim(), mode = modes[modeIdx], temp = temp, fan = fan,
                        recirc = recirc, defrost = defrost, seatDriver = sd, seatPass = sp,
                        steerHeat = steer, mirrorHeat = mirror
                    )
                )
            }
            if (initial != null) {
                Spacer(Modifier.height(8.dp))
                SoftAction("删除此方案", Modifier.fillMaxWidth(), primary = false) { delConfirm = true }
            }
            Spacer(Modifier.height(6.dp))
            Text("取消", style = T.capM, color = D.ink3, modifier = Modifier.align(Alignment.CenterHorizontally).pressable { onDismiss() }.padding(8.dp))
        }
    }

    if (delConfirm && initial != null) {
        ConfirmDialog(
            title = "删除「${initial.name}」？",
            body = "仅删除本机快捷组合，不影响车辆当前设置。",
            okText = "删除",
            onOk = { delConfirm = false; onDelete(initial) },
            onCancel = { delConfirm = false }
        )
    }
}

// ================= 2. 导航目的地发送到车（cmd 360 syn_path） =================

// ================= 3. 单次行程轨迹弹窗（自绘正北朝上折线） =================

// ================= 4. 车端原生定时备车计划（171 / 361） =================

// ================= 5. 一键脱敏诊断报告 =================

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

private fun psHm(ts: Long): String = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))
private fun psFullHm(ts: Long): String = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ts))

/** 浅青柔和按钮（非突兀深绿实心）：用于本模块的主次操作。 */
@Composable
fun SoftAction(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (!enabled) D.bg else if (primary) D.accentSoft else D.card)
            .border(1.dp, if (enabled && !primary) D.line else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(12.dp))
            .pressable { if (enabled) onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = T.capM.copy(fontSize = 12.5.sp),
            color = if (!enabled) D.ink3 else if (primary) D.accent else D.ink
        )
    }
}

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
            Text("还没有方案，点下方新建。", style = T.cap, color = D.ink3)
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

@Composable
fun NavToCarSection(s: CarState?, vm: MainViewModel) {
    val vehicles = vm.st.value.vehicles
    val currentVehicle = vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: vehicles.firstOrNull()
    val canSendNav = cn.imartin.leaplite.data.CarModel.capabilities(currentVehicle, s).hasRight(180)
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var resolved by remember { mutableStateOf<PoiSpot?>(null) }
    var parsing by remember { mutableStateOf(false) }
    var pois by remember { mutableStateOf(vm.repo.store.savedPois()) }

    VCard(pad = 16) {
        CardHead(
            "导航发送到车",
            trailing = "车机高德 · 零偏移",
            icon = R.drawable.ic_v_pin,
            note = "目的地提前发到车机，上车确认即可导航"
        )
        if (!canSendNav) {
            Text(
                "当前账号无发送导航权限（rightList 180），可在官方 App 共享权限中开启。",
                style = T.cap, color = D.ink3
            )
            Spacer(Modifier.height(8.dp))
        }

        InputField("目的地坐标或链接", input, placeholder = "经度,纬度 或高德链接") { input = it }
        Spacer(Modifier.height(8.dp))
        SoftAction(if (parsing) "识别中…" else "识别坐标", Modifier.fillMaxWidth(), enabled = !parsing && input.trim().isNotEmpty()) {
            scope.launch {
                parsing = true
                val r = try {
                    withContext(Dispatchers.IO) { PoiParser.resolve(input) }
                } catch (_: Exception) {
                    null
                } finally {
                    parsing = false
                }
                if (r != null) {
                    resolved = r
                    vm.note("已识别坐标 ${String.format(Locale.CHINA, "%.6f", r.lat)}, ${String.format(Locale.CHINA, "%.6f", r.lon)}")
                } else if (input.trim().matches(Regex("""[0-9]+"""))) {
                    vm.note("单独一个数字不是坐标：请填 经度,纬度（如 118.798035,31.968763）")
                } else {
                    vm.note("没认出坐标：请确认粘贴了完整的「经度,纬度」或有效高德分享链接（链接码大小写敏感）")
                }
            }
        }

        if (resolved != null) {
            val r = resolved!!
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(D.accentSoft)
                    .padding(12.dp)
            ) {
                Column {
                    Text(r.name.ifBlank { "识别到的坐标点" }, style = T.capM, color = D.accent)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "GCJ-02 坐标 ${String.format(Locale.CHINA, "%.6f", r.lat)}, ${String.format(Locale.CHINA, "%.6f", r.lon)}",
                        style = T.micro.copy(fontSize = 10.5.sp),
                        color = D.ink2
                    )
                    if (r.address.isNotBlank() && r.address != r.name) {
                        Spacer(Modifier.height(3.dp))
                        Text(r.address, style = T.micro.copy(fontSize = 10.sp), color = D.ink3)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftAction("保存常用", Modifier.weight(1f), primary = false) {
                            val spotName = r.name.ifBlank { "目的地 " + String.format(Locale.CHINA, "%.4f", r.lat) }
                            val dup = pois.any { kotlin.math.abs(it.lat - r.lat) < 0.00001 && kotlin.math.abs(it.lon - r.lon) < 0.00001 }
                            if (dup) {
                                vm.note("该位置已在常用目的地中，不会重复添加")
                            } else {
                                val spot = PoiSpot(spotName, r.address.ifBlank { spotName }, r.lat, r.lon)
                                vm.repo.store.addSavedPoi(spot)
                                pois = vm.repo.store.savedPois()
                                vm.note("已保存常用目的地「${spotName}」")
                            }
                        }
                        SoftAction("发送到车", Modifier.weight(1f), enabled = canSendNav) {
                            val spotName = r.name.ifBlank { "目的地" }
                            vm.sendPoiToCar(r.copy(name = spotName, address = r.address.ifBlank { spotName }))
                        }
                    }
                }
            }
        }
        if (pois.isNotEmpty()) {
            Spacer(Modifier.height(13.dp))
            Text("常用目的地", style = T.cap, color = D.ink3)
            Spacer(Modifier.height(6.dp))
            pois.forEachIndexed { idx, p ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name.ifBlank { "目的地 ${idx + 1}" }, style = T.capM, color = D.ink)
                        Text(
                            String.format(Locale.CHINA, "%.4f, %.4f", p.lat, p.lon),
                            style = T.micro.copy(fontSize = 10.sp),
                            color = D.ink3
                        )
                    }
                    SoftAction("发送", enabled = canSendNav) {
                        val spot = if (p.name.isBlank()) p.copy(name = "常用目的地") else p
                        vm.sendPoiToCar(spot)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "删",
                        style = T.cap.copy(fontSize = 12.sp),
                        color = D.ink3,
                        modifier = Modifier.pressable {
                            vm.repo.store.removeSavedPoi(idx)
                            pois = vm.repo.store.savedPois()
                            vm.note("已移除常用目的地")
                        }.padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (s?.lat != null && s.lon != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                "收藏当前车位",
                style = T.capM.copy(fontSize = 11.5.sp),
                color = D.accent,
                modifier = Modifier.pressable {
                    val dup = pois.any { kotlin.math.abs(it.lat - s.lat) < 0.00005 && kotlin.math.abs(it.lon - s.lon) < 0.00005 }
                    if (dup) {
                        vm.note("当前车辆位置已在常用目的地中，不会重复添加")
                    } else {
                        val spot = PoiSpot("当前停车位置", "", s.lat, s.lon)
                        vm.repo.store.addSavedPoi(spot)
                        pois = vm.repo.store.savedPois()
                        vm.note("已收藏当前车辆位置为「当前停车位置」")
                    }
                }.padding(vertical = 4.dp)
            )
        }
    }
}

// ================= 3. 单次行程轨迹弹窗（自绘正北朝上折线） =================

@Composable
fun TripTrackDialog(trip: TripRecord, packKwh: Double, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { cn.imartin.leaplite.data.Repo.get(ctx) }
    val prefMap = remember { cn.imartin.leaplite.data.Store(ctx).mapPreference }
    var localEc by remember(trip.startTs) { mutableStateOf(cn.imartin.leaplite.data.TripEnergyStore.getEc(ctx, repo.vin(), trip.startTs)) }
    var ecBusy by remember(trip.startTs) { mutableStateOf(false) }
    val kwh = localEc?.total ?: trip.usedKwh(packKwh)
    val eff = if (trip.km >= 1.0) kwh / trip.km * 100.0 else null
    val pts = trip.pts

    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(D.card)
                .border(1.dp, D.line, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("单次行程", style = T.h2.copy(fontSize = 17.sp), color = D.ink)
                    Spacer(Modifier.height(3.dp))
                    Text("${psFullHm(trip.startTs)} → ${psHm(trip.endTs)}", style = T.micro.copy(fontSize = 10.5.sp), color = D.ink3)
                }
                Text("关闭", style = T.capM, color = D.accent, modifier = Modifier.pressable { onClose() }.padding(8.dp))
            }
            Spacer(Modifier.height(13.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(236.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .border(1.dp, D.line, RoundedCornerShape(14.dp))
            ) {
                if (pts.size < 2) {
                    Text(
                        "坐标点不足，未绘制轨迹\n里程仍按表显记录",
                        style = T.cap.copy(fontSize = 12.sp, lineHeight = 18.sp),
                        color = D.ink3,
                        modifier = Modifier.align(Alignment.Center).padding(20.dp)
                    )
                } else {
                    Canvas(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 34.dp)) {
                        val avgLat = Math.toRadians(pts.map { it.first }.average())
                        val cosLat = kotlin.math.cos(avgLat).coerceAtLeast(0.05)
                        val xs = pts.map { it.second * cosLat }
                        val ys = pts.map { -it.first }
                        val minX = xs.minOrNull() ?: 0.0
                        val maxX = xs.maxOrNull() ?: 1.0
                        val minY = ys.minOrNull() ?: 0.0
                        val maxY = ys.maxOrNull() ?: 1.0
                        val spanX = (maxX - minX).coerceAtLeast(0.0004)
                        val spanY = (maxY - minY).coerceAtLeast(0.0004)
                        val scale = minOf(size.width / spanX, size.height / spanY)
                        val offX = (size.width - spanX * scale) / 2.0
                        val offY = (size.height - spanY * scale) / 2.0
                        fun pos(i: Int) = Offset(((xs[i] - minX) * scale + offX).toFloat(), ((ys[i] - minY) * scale + offY).toFloat())
                        val path = Path()
                        path.moveTo(pos(0).x, pos(0).y)
                        for (i in 1 until pts.size) path.lineTo(pos(i).x, pos(i).y)
                        drawPath(path, color = D.accent, style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawCircle(color = D.card, radius = 15f, center = pos(0))
                        drawCircle(color = D.accent, radius = 11f, center = pos(0))
                        val endP = pos(pts.size - 1)
                        drawCircle(color = D.card, radius = 15f, center = endP)
                        drawCircle(color = D.ink, radius = 11f, center = endP)
                    }
                    Text(
                        "北 ↑   起点 ●（青）   终点 ●（深灰）",
                        style = T.micro.copy(fontSize = 10.sp),
                        color = D.ink3,
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftInfoBox("行驶里程", String.format(Locale.CHINA, "%.1f km", trip.km), Modifier.weight(1f))
                SoftInfoBox("行驶时长", "${trip.minutes} 分钟", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftInfoBox(if (localEc != null) "官方总耗电" else "估算电耗", String.format(Locale.CHINA, "%.1f 度", kwh), Modifier.weight(1f))
                SoftInfoBox("百公里电耗", eff?.let { String.format(Locale.CHINA, "%.1f 度", it) } ?: "短途估算", Modifier.weight(1f))
            }
            localEc?.let { ec ->
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftInfoBox("驱动能耗", String.format(Locale.CHINA, "%.2f", ec.driver), Modifier.weight(1f))
                    SoftInfoBox("空调能耗", String.format(Locale.CHINA, "%.2f", ec.ac), Modifier.weight(1f))
                    SoftInfoBox("其它电器", String.format(Locale.CHINA, "%.2f", ec.other), Modifier.weight(1f))
                }
            } ?: run {
                Spacer(Modifier.height(8.dp))
                SoftAction(
                    if (ecBusy) "正在拉取官方能耗…" else "拉取本趟官方能耗拆分",
                    Modifier.fillMaxWidth(),
                    primary = false,
                    enabled = !ecBusy
                ) {
                    if (ecBusy) return@SoftAction
                    ecBusy = true
                    scope.launch {
                        val ec = runCatching {
                            repo.fetchTripEnergy(trip.startTs, trip.endTs, null, trip.startSoc - trip.endSoc)
                        }.getOrNull()
                        ecBusy = false
                        if (ec != null) {
                            cn.imartin.leaplite.data.TripEnergyStore.putEc(ctx, repo.vin(), trip.startTs, ec)
                            localEc = ec
                            android.widget.Toast.makeText(ctx, "已获取本趟官方能耗分项", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            val hint = repo.lastTripEcHint.ifBlank { "云端暂未返回本趟能耗分项，已保留电量差估算" }
                            android.widget.Toast.makeText(ctx, hint, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }

            val endPt = trip.endLatLon()
            if (endPt != null) {
                Spacer(Modifier.height(12.dp))
                SoftAction("在地图打开终点位置", Modifier.fillMaxWidth(), primary = false) {
                    openCarMap(ctx, endPt.first, endPt.second, prefMap, "行程终点")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (localEc != null) "里程取表显与轨迹较大值；能耗为云端官方分项（度）。"
                else "里程取表显与轨迹较大值；电耗按电量差估算，拉取后可看官方分项。",
                style = T.micro.copy(fontSize = 10.sp),
                color = D.ink3
            )
        }
    }
}

@Composable
private fun SoftInfoBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(D.bg)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, style = T.micro.copy(fontSize = 10.sp), color = D.ink3)
        Spacer(Modifier.height(4.dp))
        Text(value, style = T.capM.copy(fontSize = 14.sp), color = D.ink)
    }
}

// ================= 4. 车端原生定时备车计划（171 / 361） =================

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

    CardBox(pad = 16) {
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
            list.isEmpty() -> Text(if (readAllOk) "暂无定时计划。" else if (readHint.isNotBlank()) "暂未完整读回现有计划，可在下方新建；写入前会请你确认覆盖。" else "暂未读回车端计划，保存时会尝试合并或请你确认覆盖。", style = T.cap, color = D.ink2)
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

// ================= 5. 一键脱敏诊断报告 =================

@Composable
fun DiagReportSection(st: Ui, vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<String?>(null) }

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftAction(
            if (busy) "正在生成诊断报告…" else "一键脱敏诊断报告",
            Modifier.fillMaxWidth(),
            primary = true,
            enabled = !busy
        ) {
            busy = true
            scope.launch {
                val text = runCatching { DiagReport.build(ctx, vm.st.value.state, vm.st.value.recentErrors) }
                    .getOrElse { "诊断报告生成失败：${it.message}" }
                busy = false
                report = text
            }
        }
    }

    report?.let { text ->
        Dialog(onDismissRequest = { report = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 650.dp)
                    .shadow(24.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(D.card)
                    .border(1.dp, D.line, RoundedCornerShape(24.dp))
                    .padding(18.dp)
            ) {
                Text("脱敏诊断报告", style = T.h2, color = D.ink)
                Spacer(Modifier.height(4.dp))
                Text("已脱敏经纬度、VIN、手机号与登录凭证，可直接发送。", style = T.micro.copy(fontSize = 10.5.sp), color = D.ink3)
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(D.bg)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(text, style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 16.sp), color = D.ink2)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftAction("复制报告", Modifier.weight(1f), primary = false) {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("LeapLite诊断报告", text))
                        vm.note("诊断报告已复制，可直接粘贴发送")
                    }
                    SoftAction("分享", Modifier.weight(1f), primary = true) {
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "轻驭 LeapLite 诊断报告")
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        ctx.startActivity(Intent.createChooser(i, "发送诊断报告"))
                    }
                }
            }
        }
    }
}
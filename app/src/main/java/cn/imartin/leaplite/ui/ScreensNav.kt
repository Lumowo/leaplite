package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.PoiParser
import cn.imartin.leaplite.data.PoiSpot
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun NavToCarSection(s: CarState?, vm: MainViewModel) {
    val st by vm.st.collectAsState()
    val vehicles = st.vehicles
    val currentVehicle = vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: vehicles.firstOrNull()
    val canSendNav = cn.imartin.leaplite.data.CarModel.capabilities(currentVehicle, s).hasRight(180)
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var resolved by remember { mutableStateOf<PoiSpot?>(null) }
    var parsing by remember { mutableStateOf(false) }
    var pois by remember { mutableStateOf(vm.repo.store.savedPois()) }

    VCard(pad = 12) {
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
                        SoftAction("保存常用", Modifier.weight(1f)) {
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

package cn.imartin.leaplite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import java.util.Locale

@Composable
fun LocationScreen(st: Ui, vm: MainViewModel, onOpenCoord: (Double, Double) -> Unit) {
    val s = st.state
    val vin = st.activeVin
    val vehicle = st.currentVehicle
    var spot by remember(vin) { mutableStateOf(vm.repo.store.parkSpot(vin)) }
    val saved = spot

    fun saveCurrentAsPark() {
        val lat = s?.lat
        val lon = s?.lon
        if (lat == null || lon == null) {
            vm.note("车还没上报坐标，先下拉刷新一次车况")
            return
        }
        vm.repo.store.setParkSpot(vin, lat, lon)
        spot = vm.repo.store.parkSpot(vin)
        vm.note("已保存停车位置，可一键导航回这里")
    }

    Screen(onRefresh = { vm.refresh(report = true) }, refreshing = st.loading) {
        VCard(pad = 12) {
            CardHead(
                "当前车辆坐标",
                if (s?.collectTime ?: 0L > 0L) "采集于 ${hhmm(s?.collectTime ?: 0L)}" else null,
                icon = R.drawable.ic_v_pin,
                note = "GCJ-02 坐标系，与高德、腾讯底图一致"
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (s?.lat == null || s.lon == null) "暂未上报"
                else String.format(Locale.CHINA, "%.6f, %.6f", s.lat, s.lon),
                style = T.num.copy(fontSize = 20.sp),
                color = D.ink
            )
            Spacer(Modifier.height(13.dp))
            Btn("在地图打开当前位置") {
                if (s?.lat != null && s.lon != null) onOpenCoord(s.lat, s.lon)
                else vm.note("车还没上报坐标，先下拉刷新一次车况")
            }
        }
        Gap(8)
        NavToCarSection(st, vm)
        Gap(8)
        VCard(pad = 12) {
            CardHead(
                "停车位置标记",
                if (saved != null) "已保存" else "未保存",
                icon = R.drawable.ic_v_park,
                note = "记下当前车位坐标，之后不随车辆移动"
            )
            Spacer(Modifier.height(6.dp))
            if (saved == null) {
                Text(
                    "还未标记停车位置。",
                    style = T.cap.copy(fontSize = 12.sp, lineHeight = 18.sp),
                    color = D.ink3
                )
                Spacer(Modifier.height(12.dp))
                Btn("把当前位置存为停车点") { saveCurrentAsPark() }
            } else {
                Text(
                    String.format(Locale.CHINA, "%.6f, %.6f", saved.first, saved.second),
                    style = T.num.copy(fontSize = 17.sp),
                    color = D.ink
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "标记于 ${hhmm(saved.third)}",
                    style = T.cap.copy(fontSize = 12.sp),
                    color = D.ink3
                )
                Spacer(Modifier.height(12.dp))
                Btn("导航回停车点") { onOpenCoord(saved.first, saved.second) }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { Btn("更新为当前位置") { saveCurrentAsPark() } }
                    Box(Modifier.weight(1f)) {
                        Btn("清除") {
                            vm.askConfirm("清除停车位置", "清除后需要重新标记才能导航回该停车点。", label = "清除") {
                                vm.repo.store.clearParkSpot(vin)
                                spot = vm.repo.store.parkSpot(vin)
                            }
                        }
                    }
                }
            }
        }
        Gap(8)
        VCard(pad = 12) {
            CardHead("车辆概况", note = st.capabilities.summary)
            VRow("车牌", R.drawable.ic_v_lock, first = true) {
                Text(showPlate(vehicle) ?: "未设置", style = T.cap, color = D.ink2)
            }
            VRow("车型", R.drawable.ic_v_gear) {
                Text(st.capabilities.model.code, style = T.cap, color = D.ink2)
            }
            VRow("座位", R.drawable.ic_v_seat) {
                val spec = st.capabilities.model
                Text(spec.seatText, style = T.cap, color = D.ink2)
            }
            VRow("动力", R.drawable.ic_v_bolt) {
                Text(
                    if (st.capabilities.hasFuelTank) "纯电 + 油箱" else if (s == null) "未上报" else "纯电",
                    style = T.cap,
                    color = D.ink2
                )
            }
            if (s?.fuelPct != null) {
                VRow("油量", R.drawable.ic_v_bolt) {
                    Text("${n0(s.fuelPct)}% · ${n0(s.fuelRange)} km", style = T.cap, color = D.ink2)
                }
            }
            VRow("状态时刻", R.drawable.ic_v_clock) {
                Text(hhmm(s?.collectTime ?: 0L), style = T.cap, color = D.ink2)
            }
        }
    }
}

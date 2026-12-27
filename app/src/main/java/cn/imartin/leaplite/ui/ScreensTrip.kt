package cn.imartin.leaplite.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import cn.imartin.leaplite.data.TripRecord
import cn.imartin.leaplite.openCarMap
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.launch
import java.util.Locale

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

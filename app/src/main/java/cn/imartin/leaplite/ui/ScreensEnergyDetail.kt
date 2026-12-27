package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import cn.imartin.leaplite.data.ChargeDetail
import cn.imartin.leaplite.data.ChargeSession
import cn.imartin.leaplite.data.ConsumptionDay
import cn.imartin.leaplite.data.DayDetail
import cn.imartin.leaplite.data.TripRecord
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.OpLog
import cn.imartin.leaplite.vm.Ui
import java.util.Locale

@Composable
internal fun DayDetailDialog(
    day: ConsumptionDay,
    detail: DayDetail?,
    onClose: () -> Unit,
    onCopy: () -> Unit
) {
    val ctx = LocalContext.current
    val repo = remember { cn.imartin.leaplite.data.Repo.get(ctx) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var localTrips by remember(detail) { mutableStateOf<List<TripRecord>?>(null) }
    val shownTrips = localTrips ?: detail?.trips ?: emptyList()
    var ecMap by remember { mutableStateOf<Map<Long, cn.imartin.leaplite.data.TripEc>>(emptyMap()) }
    var undoState by remember { mutableStateOf(cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, repo.vin())) }
    var ecBusy by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(shownTrips) {
        val v = repo.vin()
        ecMap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val m = HashMap<Long, cn.imartin.leaplite.data.TripEc>()
            for (tr in shownTrips) {
                cn.imartin.leaplite.data.TripEnergyStore.getEc(ctx, v, tr.startTs)?.let { m[tr.startTs] = it }
            }
            m
        }
    }

    val allOps = detail?.ops ?: emptyList()
    var openTripForDay by remember { mutableStateOf<TripRecord?>(null) }

    Dialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 690.dp)
                .shadow(24.dp, shape, clip = false, ambientColor = D.shadowSoft, spotColor = D.shadowSpot)
                .clip(shape)
                .background(D.card)
                .border(1.dp, D.line, shape)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${dayOf(day.endTs)} 详情",
                        style = T.h2.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        color = D.ink
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${mdHm(day.startTs)} → ${mdHm(day.endTs)}",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                    Text(
                        "总里程 ${n0(day.startOdo)} → ${n0(day.endOdo)} km",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
                Text(
                    "关闭",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(D.accentSoft)
                        .pressable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(13.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric("行驶里程", "${n0(day.km)} km", Modifier.weight(1f))
                DetailMetric("估算耗电", "${String.format(Locale.CHINA, "%.1f", day.usedKwh)} 度", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric(
                    "百公里电耗",
                    day.efficiencyKwh100?.let { String.format(Locale.CHINA, "%.1f", it) + " 度" }
                        ?: if (day.km < 1.0) "驻车用电" else "—",
                    Modifier.weight(1f)
                )
                DetailMetric("区间充入", "${String.format(Locale.CHINA, "%.1f", day.chargedKwh)} 度", Modifier.weight(1f))
            }

            Spacer(Modifier.height(16.dp))
            DetailSectionTitle("充电补能", if (detail == null) "读取中" else "${detail.charges.size} 段")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .padding(horizontal = 12.dp)
            ) {
                when {
                    detail == null -> DetailEmptyText("正在读取当天充电采样…")
                    detail.charges.isEmpty() -> DetailEmptyText("本区间没有识别到充电段")
                    else -> detail.charges.forEachIndexed { i, charge ->
                        if (i > 0) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        }
                        val s = charge.session
                        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${mdHm(s.startTs)} → ${mdHm(s.endTs)}",
                                    style = T.capM.copy(fontSize = 12.sp),
                                    color = D.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${String.format(Locale.CHINA, "%.1f", charge.allocatedKwh)} 度",
                                    style = T.capM.copy(fontSize = 12.sp),
                                    color = D.accent
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                buildString {
                                    append("${n0(s.startSoc)}% → ${n0(s.endSoc)}%")
                                    append(" · 整段 ${String.format(Locale.CHINA, "%.1f", s.kwh)} 度")
                                    append(" · ${s.minutes} 分钟")
                                    s.avgKw?.takeIf { it > 0 }?.let {
                                        append(" · 均功率 ${String.format(Locale.CHINA, "%.1f", it)} kW")
                                    }
                                },
                                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                color = D.ink3
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.height(16.dp))
            DetailSectionTitle("行程记录", if (detail == null) "读取中" else "${shownTrips.size} 趟 · 本机采样")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .padding(horizontal = 12.dp)
            ) {
                when {
                    detail == null -> DetailEmptyText("正在读取当天行程…")
                    shownTrips.isEmpty() -> DetailEmptyText("暂无单次行程：开车时刷新会自动记录，停稳 5 分钟后结算。")
                    else -> shownTrips.forEachIndexed { ti, tr ->
                        if (ti > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                            Column(Modifier.fillMaxWidth().pressable { openTripForDay = tr }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${mdHm(tr.startTs)} → ${mdHm(tr.endTs)}",
                                        style = T.capM.copy(fontSize = 12.sp),
                                        color = D.ink,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "${String.format(Locale.CHINA, "%.1f", tr.km)} km",
                                        style = T.capM.copy(fontSize = 12.sp),
                                        color = D.accent
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "电量 ${n0(tr.startSoc)}→${n0(tr.endSoc)}% · ${tr.minutes} 分钟 ›",
                                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                    color = D.ink3
                                )
                                ecMap[tr.startTs]?.let { ec ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        String.format(Locale.CHINA, "官方分项：驱动 %.2f · 空调 %.2f · 其它 %.2f 度", ec.driver, ec.ac, ec.other),
                                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                        color = D.accent
                                    )
                                }
                            }
                            if (ti < shownTrips.size - 1) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Text(
                                        "与上一趟合并",
                                        style = T.micro.copy(fontSize = 10.5.sp),
                                        color = D.accent,
                                        modifier = Modifier.pressable {
                                            val prev = shownTrips[ti + 1]
                                            val vin = repo.vin()
                                            if (vin != null) {
                                                runCatching {
                                                    cn.imartin.leaplite.data.TripEnergyStore.mergeIntoPrev(ctx, vin, prev, tr)
                                                }.onSuccess {
                                                    localTrips = Ledger.tripsBetween(ctx, vin, day.startTs, day.endTs)
                                                    undoState = cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, vin)
                                                    android.widget.Toast.makeText(ctx, "已与上一趟合并，点下方「撤销上次行程合并」可还原", android.widget.Toast.LENGTH_SHORT).show()
                                                }.onFailure {
                                                    android.widget.Toast.makeText(ctx, it.message ?: "合并失败", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }.padding(start = 8.dp, top = 4.dp, bottom = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SoftAction(
                if (ecBusy) "正在拉取官方能耗…" else "同步本区间官方能耗分项",
                Modifier.fillMaxWidth(),
                primary = false,
                enabled = !ecBusy
            ) {
                if (ecBusy) return@SoftAction
                ecBusy = true
                scope.launch {
                    val (attempt, okCnt) = runCatching {
                        repo.syncTripsEnergyBatch(shownTrips, 8)
                    }.getOrDefault(Pair(0, 0))
                    ecBusy = false
                    undoState = cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, repo.vin())
                    val msg = when {
                        okCnt > 0 -> "已拉取 $okCnt 趟官方能耗分项"
                        attempt == 0 -> "本区间行程暂无待补拉的电量消耗，或均已同步"
                        else -> repo.lastTripEcHint.ifBlank { "云端暂未返回本区间行程的官方分项" }
                    }
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            }
            if (undoState) {
                Spacer(Modifier.height(6.dp))
                SoftAction("撤销上次行程合并", Modifier.fillMaxWidth(), primary = false) {
                    val vin = repo.vin()
                    val ok = cn.imartin.leaplite.data.TripEnergyStore.undoLastMerge(ctx, vin)
                    if (ok) {
                        localTrips = Ledger.tripsBetween(ctx, vin, day.startTs, day.endTs)
                        undoState = cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, vin)
                        openTripForDay = null
                        android.widget.Toast.makeText(ctx, "已还原被合并的两趟行程", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        android.widget.Toast.makeText(ctx, "没有可撤销的合并记录", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            DetailOpsSection(
                ops = allOps,
                loading = detail == null,
                emptyText = "这个统计区间没有车控、刷新、设置或账号操作。",
                filteredEmptyText = "重点操作没有异常；点右上角「全部记录」可看刷新和设置变更。",
                onCopy = onCopy
            )

            Spacer(Modifier.height(11.dp))
            Text(
                "区间按相邻快照计算，非完整自然日；操作流水保留最近 2000 条。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        openTripForDay?.let { tr ->
            TripTrackDialog(
                trip = tr,
                packKwh = cn.imartin.leaplite.data.Store(androidx.compose.ui.platform.LocalContext.current).packKwh,
                onClose = { openTripForDay = null }
            )
        }
    }
}
@Composable
internal fun ChargeDetailDialog(
    session: ChargeSession,
    detail: ChargeDetail?,
    onClose: () -> Unit,
    onCopy: () -> Unit
) {
    Dialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 690.dp)
                .shadow(24.dp, shape, clip = false, ambientColor = D.shadowSoft, spotColor = D.shadowSpot)
                .clip(shape)
                .background(D.card)
                .border(1.dp, D.line, shape)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${dayOf(session.startTs)} 充电详情",
                        style = T.h2.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        color = D.ink
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${mdHm(session.startTs)} → ${mdHm(session.endTs)}",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
                Text(
                    "关闭",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(D.accentSoft)
                        .pressable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(13.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 11.dp)
            ) {
                Text(
                    "${n0(session.startSoc)}% → ${n0(session.endSoc)}%" +
                        " · +${String.format(Locale.CHINA, "%.0f", session.endSoc - session.startSoc)}%",
                    style = T.capM.copy(fontSize = 14.sp),
                    color = D.accent
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "SOC 上升量按电池容量估算，不是充电桩账单电量。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink2
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric("估算电量", "${String.format(Locale.CHINA, "%.1f", session.kwh)} 度", Modifier.weight(1f))
                DetailMetric("估算电费", "${String.format(Locale.CHINA, "%.1f", session.fee)} 元", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric("充电时长", "${session.minutes} 分钟", Modifier.weight(1f))
                DetailMetric(
                    "平均功率",
                    session.avgKw?.takeIf { it > 0 }?.let { String.format(Locale.CHINA, "%.1f", it) + " kW" } ?: "—",
                    Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailMetric(
                    "峰值功率",
                    detail?.maxKw?.let { String.format(Locale.CHINA, "%.1f", it) + " kW" }
                        ?: if (detail == null) "读取中" else "—",
                    Modifier.weight(1f)
                )
                DetailMetric(
                    "采样点",
                    if (detail == null) "读取中" else "${detail.sampleCount} 个",
                    Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(16.dp))
            DetailOpsSection(
                ops = detail?.ops ?: emptyList(),
                loading = detail == null,
                emptyText = "这次充电时间段内没有车控、刷新、设置或账号操作。",
                filteredEmptyText = "重点操作没有异常；点右上角「全部记录」可看刷新和设置变更。",
                onCopy = onCopy
            )

            Spacer(Modifier.height(11.dp))
            Text(
                "充电段由连续上升的 SOC 采样合并；采样间隔过大或充电中出现明显掉电时，可能被拆成多段。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }
    }
}
@Composable
internal fun DetailOpsSection(
    ops: List<OpLog>,
    loading: Boolean,
    emptyText: String,
    filteredEmptyText: String,
    onCopy: () -> Unit
) {
    var showAll by remember { mutableStateOf(false) }
    var openOp by remember(showAll) { mutableStateOf(-1) }
    val visibleOps = if (showAll) {
        ops
    } else {
        ops.filter { it.ok != 1 || it.kind == "cmd" || it.kind == "auth" || it.kind == "io" }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        DetailSectionTitle(
            "操作记录",
            if (loading) "读取中" else "${visibleOps.size}/${ops.size} 条",
            modifier = Modifier.weight(1f)
        )
        if (ops.isNotEmpty()) {
            Text(
                if (showAll) "只看重点" else "全部记录",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(D.accentSoft)
                    .pressable {
                        showAll = !showAll
                        openOp = -1
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(D.bg)
            .padding(horizontal = 12.dp)
    ) {
        when {
            loading -> DetailEmptyText("正在读取操作记录…")
            visibleOps.isEmpty() && ops.isEmpty() -> DetailEmptyText(emptyText)
            visibleOps.isEmpty() -> DetailEmptyText(filteredEmptyText)
            else -> visibleOps.forEachIndexed { i, op ->
                if (i > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                }
                OpRow(
                    o = op,
                    expanded = openOp == i,
                    onTap = { openOp = if (openOp == i) -1 else i },
                    onCopy = onCopy
                )
            }
        }
    }
}
@Composable
internal fun DetailMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(D.bg)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
            color = D.ink3
        )
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = T.capM.copy(fontSize = 14.sp),
            color = D.ink
        )
    }
}
@Composable
internal fun DetailSectionTitle(title: String, trailing: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = T.capM.copy(fontSize = 13.sp),
            color = D.ink,
            modifier = Modifier.weight(1f)
        )
        Text(
            trailing,
            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
            color = D.ink3
        )
    }
}
@Composable
internal fun DetailEmptyText(text: String) {
    Text(
        text,
        style = T.cap.copy(fontSize = 12.sp),
        color = D.ink3,
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)
    )
}

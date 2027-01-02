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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import cn.imartin.leaplite.data.ChargeDetail
import cn.imartin.leaplite.data.ChargeSession
import cn.imartin.leaplite.data.ConsumptionDay
import cn.imartin.leaplite.data.DayDetail
import cn.imartin.leaplite.data.TripRecord
import cn.imartin.leaplite.data.Ledger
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

    var openTripForDay by remember { mutableStateOf<TripRecord?>(null) }

    Dialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(D.rSheet)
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
                                                    tip(ctx, "已与上一趟合并，点下方「撤销上次行程合并」可还原")
                                                }.onFailure {
                                                    tip(ctx, it.message ?: "合并失败")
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
                    tip(ctx, msg, long = true)
                }
            }
            if (undoState) {
                Spacer(Modifier.height(6.dp))
                SoftAction("撤销上次行程合并", Modifier.fillMaxWidth()) {
                    val vin = repo.vin()
                    val ok = cn.imartin.leaplite.data.TripEnergyStore.undoLastMerge(ctx, vin)
                    if (ok) {
                        localTrips = Ledger.tripsBetween(ctx, vin, day.startTs, day.endTs)
                        undoState = cn.imartin.leaplite.data.TripEnergyStore.hasUndo(ctx, vin)
                        openTripForDay = null
                        tip(ctx, "已还原被合并的两趟行程")
                    } else {
                        tip(ctx, "没有可撤销的合并记录")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "区间按相邻快照计算，非完整自然日。",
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
    defaultPrice: Double = 0.6,
    onSetPrice: ((Double?) -> Unit)? = null,
    onClose: () -> Unit,
    onCopy: () -> Unit
) {
    val ctx = LocalContext.current
    // 这次充电的电价：手动设过就用手动值，否则跟随默认价。只改这一次，不动全局。
    var manual by remember(session.startTs) { mutableStateOf(if (session.priceManual) session.price else null) }
    var editing by remember(session.startTs) { mutableStateOf(false) }
    // 输入框起手留空，当前价放在 placeholder 里：这样用户直接输入的就是新价，
    // 不会出现「0.60」后面接着打「0.35」被截成 0.60、看着成功其实没改的情况。
    var draft by remember(session.startTs, editing) { mutableStateOf("") }
    val price = manual ?: defaultPrice
    val fee = session.kwh * price

    Dialog(onDismissRequest = onClose) {
        val shape = RoundedCornerShape(D.rSheet)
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
                DetailMetric("估算电费", "${String.format(Locale.CHINA, "%.1f", fee)} 元", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            // 电价只改这一次：点开填个数，保存后立刻重算这次的电费
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .pressable(enabled = onSetPrice != null) { editing = !editing }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "这次的电价",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3,
                        modifier = Modifier.weight(1f)
                    )
                    if (onSetPrice != null) {
                        Text(
                            if (editing) "收起" else "改",
                            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                            color = D.accent
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    String.format(Locale.CHINA, "%.2f", price) + " 元/度 · " +
                        if (manual != null) "单独设过" else "默认价",
                    style = T.capM.copy(fontSize = 14.sp),
                    color = D.ink
                )
            }
            if (editing && onSetPrice != null) {
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(D.card)
                        .border(1.dp, D.line, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    InputField(
                        "这次的电费单价（元/度）",
                        draft,
                        KeyboardType.Decimal,
                        placeholder = String.format(Locale.CHINA, "当前 %.2f，直接输入新价", price)
                    ) { s ->
                        draft = decimalFilter(s)
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("保存", Modifier.weight(1f), primary = true) {
                            val v = draft.toDoubleOrNull()
                            if (v == null || v <= 0.0) {
                                tip(ctx, "单价要填个大于 0 的数")
                            } else {
                                // 落库按两位小数取整，提示里的数和实际存的数必须是同一个
                                val target = Math.round(v.coerceIn(0.1, 5.0) * 100.0) / 100.0
                                if (Math.abs(target - price) < 0.005) {
                                    editing = false
                                    tip(ctx, "和现在的价一样，没改动")
                                } else {
                                    onSetPrice.invoke(target)
                                    manual = target
                                    editing = false
                                    tip(ctx, "这次按 ${String.format(Locale.CHINA, "%.2f", target)} 元/度算")
                                }
                            }
                        }
                        Btn("用默认价", Modifier.weight(1f)) {
                            onSetPrice.invoke(null)
                            manual = null
                            editing = false
                            tip(ctx, "这次改回默认电价")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "只影响这一次的电费，不改设置里的默认价。",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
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
            Text(
                "充电段由连续上升的 SOC 采样合并；采样间隔过大或充电中出现明显掉电时，可能被拆成多段。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "“这次的电价”只算这一次；没单独设过的充电按设置里的默认单价估算。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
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

package cn.imartin.leaplite.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.Sample
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun n0(d: Double?): String = if (d == null || d.isNaN()) "—" else d.toInt().toString()
fun n1(d: Double?): String = if (d == null || d.isNaN()) "—" else String.format(Locale.CHINA, "%.1f", d)
fun hhmm(ts: Long): String =
    if (ts <= 0) "—" else SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))

val QUICK_IDS = listOf(
    "find", "climate", "trunk", "window", "lock", "unlock", "sunshade", "remind", "energy", "records"
)

fun quickLabel(id: String): String = when (id) {
    "find" -> "鸣笛寻车"
    "climate" -> "空调速控"
    "trunk" -> "开后备箱"
    "window" -> "车窗全关"
    "lock" -> "上锁"
    "unlock" -> "解锁"
    "sunshade" -> "开遮阳帘"
    "remind" -> "离车提醒"
    "energy" -> "充电"
    "records" -> "记录"
    else -> "快捷"
}

/** 首页快捷块的短标签（V7 是图标 + 两三个字）。 */
fun quickShort(id: String): String = when (id) {
    "find" -> "寻车"
    "climate" -> "空调"
    "trunk" -> "后备箱"
    "window" -> "关窗"
    "lock" -> "上锁"
    "unlock" -> "解锁"
    "sunshade" -> "遮阳帘"
    "remind" -> "离车提醒"
    "energy" -> "充电"
    "records" -> "记录"
    else -> "快捷"
}

private fun quickIcon(id: String): Int = when (id) {
    "find" -> R.drawable.ic_v_find
    "climate" -> R.drawable.ic_v_wind
    "trunk" -> R.drawable.ic_v_trunk
    "window" -> R.drawable.ic_v_window
    "lock" -> R.drawable.ic_v_lock
    "unlock" -> R.drawable.ic_v_unlock
    "sunshade" -> R.drawable.ic_v_sun
    "remind" -> R.drawable.ic_v_bell
    "energy" -> R.drawable.ic_v_bolt
    "records" -> R.drawable.ic_v_chart
    else -> R.drawable.ic_v_refresh
}

fun runQuick(id: String, vm: MainViewModel, go: (String) -> Unit) {
    when (id) {
        "find" -> vm.findCar()
        "trunk" -> vm.trunk(true)
        "window" -> vm.windows("0")
        "lock" -> vm.lock()
        "unlock" -> vm.unlock()
        "sunshade" -> vm.sunshade(true)
        "energy" -> go("energy")
        "records" -> go("records")
        "remind" -> go("remind")
        else -> go("climate")
    }
}

@Composable
fun HomeScreen(st: Ui, vm: MainViewModel, go: (String) -> Unit) {
    val s = st.state
    val cur = st.vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: st.vehicles.firstOrNull()
    val model = modelOf(cur)
    val now = rememberNow()
    val stale = st.updatedAt > 0 && now - st.updatedAt > 3 * 60_000L
    val week = Sample.within(st.history, 7, now)
    val series = Sample.dailySoc(week, 7, now)
    Screen(onRefresh = { vm.refresh() }, refreshing = st.loading) {
        // 头部
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(model, style = T.h1.copy(fontSize = 19.sp, letterSpacing = (-0.2).sp), color = D.ink)
                Spacer(Modifier.height(5.dp))
                Text(
                    buildString {
                        showPlate(cur)?.let { append(it) }
                        if (s != null) {
                            if (isNotEmpty()) append(" · ")
                            append("${s.gearText} 档")
                        }
                        if (st.updatedAt > 0) {
                            // 超过 3 分钟没读到车况，就不能再拿"· 更新 11:26"糊过去
                            if (stale) append(" · 数据 ${hhmm(st.updatedAt)}，${agoText(now - st.updatedAt)}")
                            else append(" · 更新 ${hhmm(st.updatedAt)}")
                        }
                    },
                    style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.1.sp),
                    color = if (stale) D.warn else D.ink3
                )
                if (stale) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "点右上刷新，或下拉重新读取",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
            }
            Row(
                Modifier.clip(CircleShape).clickable { vm.refresh() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VIcon(R.drawable.ic_v_refresh, 15, if (st.loading) D.ink3 else D.accent)
                Spacer(Modifier.width(5.dp))
                Text(
                    if (st.loading) "读取中" else "刷新",
                    style = T.capM.copy(fontSize = 13.sp),
                    color = if (st.loading) D.ink3 else D.accent
                )
            }
        }
        Gap(12)

        // 电环 + 三指标
        HeroCard(pad = 18) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RingGauge(
                    ratio = ((s?.soc ?: 0.0) / 100.0).toFloat(),
                    size = 128,
                    stroke = 9,
                    color = D.accent,
                    track = dimTrack
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(n0(s?.soc), style = T.display.copy(fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-1.6).sp), color = D.onStage)
                            Text("%", style = T.capM, color = D.onStage2, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Text("剩余电量", style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.6.sp), color = D.ink3)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    StackStat(n0(s?.range), "km", "表显续航")
                    Spacer(Modifier.height(9.dp))
                    StackStat(n0(s?.odometer), "km", "总里程")
                    Spacer(Modifier.height(9.dp))
                    StackStat(n0(s?.speed), "km/h", "当前车速")
                }
            }
        }
        Gap(10)

        // 四轮独立胎压
        TireCard(s?.tires ?: emptyList())
        Gap(10)

        // 四格指标
        VCard(pad = 12) {
            CardHead("车况速览", "车窗 · 电池 · 车内 · 空调")
            MiniStats(
                listOf(
                    MiniSpec(R.drawable.ic_v_window, "${s?.windowsOpen ?: 0}", "扇", "车窗开"),
                    MiniSpec(R.drawable.ic_v_temp, n0(s?.batteryTemp), "°", "电池温度"),
                    MiniSpec(R.drawable.ic_v_home, n1(s?.inTemp), "°", "车内温度"),
                    MiniSpec(
                        R.drawable.ic_v_wind,
                        if (s?.acOn == true) n0(s.acTemp) else "关",
                        if (s?.acOn == true) "°" else "",
                        "空调"
                    )
                )
            )
        }
        Gap(10)

        // 状态条
        StatusStrip(
            listOf(
                StripSpec(
                    if (s?.locked == true) R.drawable.ic_v_lock else R.drawable.ic_v_unlock,
                    if (s?.locked == true) "已锁车" else "未锁车",
                    s?.locked == true
                ),
                StripSpec(
                    R.drawable.ic_v_window,
                    if ((s?.windowsOpen ?: 0) > 0) "车窗 ${s!!.windowsOpen} 扇开" else "车窗已关",
                    (s?.windowsOpen ?: 0) == 0
                ),
                StripSpec(
                    R.drawable.ic_v_bolt,
                    when {
                        s?.charging == true -> "充电中"
                        (s?.chargeConn ?: 0) in 1..4 -> "已插枪"
                        else -> "未插枪"
                    },
                    s?.charging == true
                ),
                StripSpec(
                    R.drawable.ic_v_park,
                    when (s?.epb) {
                        true -> "已驻车"
                        false -> "未驻车"
                        else -> "手刹—"
                    },
                    s?.epb == true
                )
            )
        )
        Gap(10)

        // 两个大动作
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ActCard(
                title = if (s?.locked == true) "解锁" else "上锁",
                sub = if (s?.locked == true) "当前已锁 · 单击离车" else "当前未锁",
                icon = if (s?.locked == true) R.drawable.ic_v_unlock else R.drawable.ic_v_lock,
                primary = true,
                modifier = Modifier.weight(1f)
            ) { if (s?.locked == true) vm.unlock() else vm.lock() }
            ActCard(
                title = if (s?.acOn == true) "空调 ${n0(s.acTemp)}°" else "空调 已关",
                sub = if (s?.acOn == true) "${modeName(s.acMode)} · 风量 ${s.fan ?: 0}" else "点击进入控制",
                icon = R.drawable.ic_v_wind,
                modifier = Modifier.weight(1f)
            ) { go("climate") }
        }
        Gap(9)

        // 四个图标快捷
        val quick = st.quick.ifEmpty { listOf("find", "trunk", "window", "remind") }.take(4)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            quick.forEach { id ->
                QuickTile(
                    icon = quickIcon(id),
                    label = quickShort(id),
                    hot = id == "remind",
                    modifier = Modifier.weight(1f)
                ) { runQuick(id, vm, go) }
            }

        }
        Gap(10)

        // 近 7 天电量
        VCard(pad = 13) {
            CardHead(
                "近 7 天电量",
                if (series.size >= 2) socToday(week, now) else "采样中",
                accent = true,
                note = "每天取最后一次读到的电量；只有刷新车况时才采一个点"
            )
            if (series.size < 2) {
                Text(
                    "每次刷新车况会记一个点（10 分钟合并），攒两天就能画出趋势。",
                    style = T.cap,
                    color = D.ink3
                )
            } else {
                SparkArea(series.map { it.second }, D.accent, height = 56, floor = 0f)
                XRow(series.map { it.first })
            }
        }
        Gap(10)

        // 车窗与遮阳帘（比官方快，保留）
        VCard(pad = 13) {
            CardHead(
                "车窗与遮阳帘",
                if ((s?.windowsOpen ?: 0) > 0) "${s!!.windowsOpen} 扇开着" else "已全关",
                accent = (s?.windowsOpen ?: 0) > 0,
                note = "四扇窗一起动，点下面任一档位立即下发"
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WinChip("全关", Modifier.weight(1f)) { vm.windows("0") }
                WinChip("微开", Modifier.weight(1f)) { vm.windows("2") }
                WinChip("半开", Modifier.weight(1f)) { vm.windows("5") }
                WinChip("全开", Modifier.weight(1f)) { vm.windows("10") }
            }
            Spacer(Modifier.height(10.dp))
            VRow(
                title = "遮阳帘",
                icon = R.drawable.ic_v_sun,
                first = false
            ) {
                Text(
                    if ((s?.sunshade ?: 0) > 50) "已打开" else "已收起",
                    style = T.cap,
                    color = D.ink3,
                    modifier = Modifier.padding(end = 10.dp)
                )
                CarToggle("sunshade", (s?.sunshade ?: 0) > 50) { vm.sunshade(it) }
            }
        }
    }
}

/** 车型统一走 CarModel，首页 / 小组件 / 设置里显示的型号保证一致。 */
private fun modelOf(v: cn.imartin.leaplite.data.VehicleInfo?): String =
    cn.imartin.leaplite.data.CarModel.code(v?.carType, v?.name)

/**
 * 车牌：账号里的 plateNumber 有时是空的，有时直接塞了 17 位 VIN。
 * 这两种都不显示——首页标题已经写了车型，没必要再顶一串车架号。
 */
private fun showPlate(v: cn.imartin.leaplite.data.VehicleInfo?): String? {
    val p = v?.plate?.trim().orEmpty()
    if (p.isEmpty()) return null
    val vinLike = p.length >= 15 && p.none { it == '·' || it == '-' } && p.all { it.isLetterOrDigit() }
    return if (vinLike) null else p
}

private fun modeName(m: Int?): String = when (m) {
    1 -> "制冷"
    3 -> "制热"
    4 -> "换气"
    else -> "自动"
}

/**
 * 今日电量变化：今天第一个采样点 → 最新一点。
 * 原来拿"最后两个采样点"当今日变化，那两点可能只隔 15 分钟，写出来是"今日持平"，纯误导。
 */
private fun socToday(week: List<Sample>, now: Long): String {
    val last = week.lastOrNull() ?: return "—"
    val cal = Calendar.getInstance()
    cal.timeInMillis = now
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val start = cal.timeInMillis
    val first = week.firstOrNull { it.t >= start }
    if (first == null || first.t >= last.t) return "现在 ${last.soc}%"
    val d = last.soc - first.soc
    return when {
        d > 0 -> "今日 +$d%"
        d < 0 -> "今日 $d%"
        else -> "今日没变化"
    }
}

@Composable
private fun StackStat(value: String, unit: String, label: String) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                style = T.num.copy(fontSize = 19.sp, lineHeight = 23.sp, letterSpacing = (-0.6).sp),
                color = D.onStage,
                maxLines = 1
            )
            Text(
                unit,
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.sp),
                color = D.onStage2,
                modifier = Modifier.padding(start = 3.dp, bottom = 2.dp)
            )
        }
        Text(
            label,
            style = T.micro.copy(fontSize = 9.5.sp, lineHeight = 13.sp, letterSpacing = 0.3.sp),
            color = D.ink3,
            modifier = Modifier.padding(top = 3.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun WinChip(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(D.bg)
            .border(1.dp, D.line, RoundedCornerShape(12.dp))
            .pressable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = T.capM.copy(fontSize = 12.sp), color = D.ink)
    }
}

// ---------------- 更多 ----------------

@Composable
fun MoreScreen(st: Ui, vm: MainViewModel, go: (String) -> Unit) {
    val s = st.state
    val cur = st.vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: st.vehicles.firstOrNull()
    val t = st.trend
    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("更多", style = T.h1.copy(fontSize = 19.sp), color = D.ink)
                Spacer(Modifier.height(5.dp))
                Text(
                    buildString {
                        append(modelOf(cur))
                        showPlate(cur)?.let { append(" · $it") }
                    },
                    style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.1.sp),
                    color = D.ink3
                )
            }
            Text(
                "账号 ›",
                style = T.capM.copy(fontSize = 13.sp),
                color = D.ink3,
                modifier = Modifier.clip(CircleShape).clickable { go("settings") }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        Gap(12)

        // 车辆卡：车图 + 两条状态标签
        HeroCard(pad = 14) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    FitText(
                        if (s?.locked == true) "车辆在库 · 已锁车" else "车辆未锁 · 注意安全",
                        style = T.capM.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = D.onStage,
                        modifier = Modifier.fillMaxWidth(),
                        minSize = 10.5f
                    )
                    Spacer(Modifier.height(5.dp))
                    FitText(
                        "${modelOf(cur)} · 总里程 ${n0(s?.odometer)} km",
                        style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.2.sp),
                        color = D.ink3,
                        modifier = Modifier.fillMaxWidth(),
                        minSize = 8.5f
                    )
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Badge(if (s?.locked == true) "已锁车" else "未锁车", s?.locked == true)
                        Badge(
                            when {
                                s?.charging == true -> "充电中"
                                (s?.chargeConn ?: 0) in 1..4 -> "已插枪"
                                else -> "未插枪"
                            },
                            s?.charging == true
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Image(
                    painter = painterResource(R.drawable.car),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.width(132.dp).height(78.dp)
                )
            }
        }
        Gap(10)

        // 2×3 图标网格
        TileGrid(
            listOf(
                Triple(R.drawable.ic_v_seat, "座舱舒适", "座椅方向盘") to "comfort",
                Triple(R.drawable.ic_v_shield, "安全", "监控·照片") to "safety",
                Triple(R.drawable.ic_v_bell, "离车提醒", "门锁车窗") to "remind",
                Triple(R.drawable.ic_v_clock, "自动化", "定时备车") to "automate",
                Triple(R.drawable.ic_v_chart, "数据自检", "${s?.raw?.size ?: 0} 项数据") to "diag",
                Triple(R.drawable.ic_v_gear, "设置", "密码外观") to "settings"
            ),
            hotIndex = 2
        ) { go(it) }

        Gap(10)
        // 操作记录单独一页，入口放这儿：硬塞进网格会变成第七格，2×3 的排布就散了
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(D.card)
                .border(1.dp, D.line, RoundedCornerShape(18.dp))
                .pressable { go("ops") }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VIcon(R.drawable.ic_v_msg, 20, D.accent)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text("操作记录", style = T.capM.copy(fontSize = 13.sp), color = D.ink)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (st.ops.isEmpty()) "车控、刷新、改设置都留一条底"
                    else "最近 ${st.ops.size} 条 · 可查成败与原因",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
            Text("›", style = T.capM.copy(fontSize = 16.sp), color = D.ink3)
        }

        Gap(10)
        VCard(pad = 13) {
            CardHead(
                "用车数据",
                if (t != null) "车龄 ${t.deliveryDays} 天" else null,
                note = "总里程、百公里电耗、电池温度、车窗"
            )
            VRow("总里程", R.drawable.ic_v_chart, first = true) {
                Text("${n0(s?.odometer ?: t?.totalMileage?.toDouble())} km", style = T.cap, color = D.ink2)
            }
            VRow("百公里电耗", R.drawable.ic_v_bolt) {
                Text(
                    t?.hundredKmEc?.let { String.format(Locale.CHINA, "%.1f kWh", it) } ?: "—",
                    style = T.cap,
                    color = if (t?.hundredKmEc != null) D.accent else D.ink3
                )
            }
            val bt = s?.batteryTemp
            VRow("电池温度", R.drawable.ic_v_temp) {
                Text(
                    if (bt == null) "—" else "${n1(bt)}° ${if (bt in 5.0..45.0) "正常" else "留意"}",
                    style = T.cap,
                    color = D.ink2
                )
            }
            VRow("车窗", R.drawable.ic_v_window) {
                Text(
                    if ((s?.windowsOpen ?: 0) > 0) "${s!!.windowsOpen} 扇未关" else "全部关闭",
                    style = T.cap,
                    color = if ((s?.windowsOpen ?: 0) > 0) D.warn else D.ink2
                )
            }
        }

        Gap(10)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ActCard(
                title = "上锁 + 关窗",
                sub = "锁车后自动查一遍",
                icon = R.drawable.ic_v_window,
                primary = true,
                modifier = Modifier.weight(1f)
            ) { vm.lockAndCloseWindows() }
            ActCard(
                title = "鸣笛寻车",
                sub = "地下车库常用",
                icon = R.drawable.ic_v_find,
                modifier = Modifier.weight(1f)
            ) { vm.findCar() }
        }
        Gap(14)
        EmptyHint("轻驭 · 中国区云端 · 数据只存本机")
    }
}

@Composable
private fun Badge(text: String, on: Boolean) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (on) D.accent.copy(alpha = 0.16f) else Color(0x14FFFFFF))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            style = T.micro.copy(fontSize = 9.5.sp, letterSpacing = 0.sp),
            color = if (on) D.accent else D.ink2
        )
    }
}

@Composable
private fun TileGrid(
    items: List<Pair<Triple<Int, String, String>, String>>,
    hotIndex: Int = -1,
    onPick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                row.forEach { (spec, route) ->
                    val idx = items.indexOfFirst { it.second == route }
                    val (icon, title, sub) = spec
                    val hot = idx == hotIndex
                    Column(
                        Modifier
                            .weight(1f)
                            .height(94.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (hot) D.accentSoft else D.card)
                            .border(1.dp, if (hot) D.accent.copy(alpha = 0.28f) else D.line, RoundedCornerShape(18.dp))
                            .pressable { onPick(route) }
                            .padding(horizontal = 11.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        VIcon(icon, 20, D.accent)
                        Column {
                            FitText(
                                title,
                                style = T.capM.copy(fontSize = 12.sp, lineHeight = 17.sp),
                                color = D.ink,
                                modifier = Modifier.fillMaxWidth(),
                                minSize = 9.5f
                            )
                            Spacer(Modifier.height(3.dp))
                            FitText(
                                sub,
                                style = T.micro.copy(fontSize = 9.sp, lineHeight = 13.sp, letterSpacing = 0.sp),
                                color = D.ink3,
                                modifier = Modifier.fillMaxWidth(),
                                minSize = 7.5f
                            )
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun LocationScreen(st: Ui, s: CarState?, onOpenMap: () -> Unit) {
    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_home, 20, D.accent)
            Spacer(Modifier.width(9.dp))
            // 标题已经在顶部返回条上写着，这里只补一句说明，不重复第二遍"位置"
            Text(
                "坐标来自车端上报 · GCJ-02，与高德、腾讯底图一致",
                style = T.cap.copy(fontSize = 12.sp),
                color = D.ink2
            )
        }
        Gap(12)
        HeroCard(pad = 18) {
            Text("车辆坐标", style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.5.sp), color = D.ink3)
            Gap(8)
            Text(
                if (s?.lat == null || s.lon == null) "暂未上报"
                else String.format(Locale.CHINA, "%.6f, %.6f", s.lat, s.lon),
                style = T.num.copy(fontSize = 22.sp),
                color = D.onStage
            )
            Gap(16)
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(D.accent)
                    .pressable { onOpenMap() }
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VIcon(R.drawable.ic_v_home, 15, D.onAccent)
                Spacer(Modifier.width(7.dp))
                Text("在地图打开", style = T.capM, color = D.onAccent)
            }
        }
        Gap(10)
        VCard(pad = 13) {
            CardHead("车辆概况")
            VRow("车牌", R.drawable.ic_v_lock, first = true) {
                Text(st.vehicles.firstOrNull()?.plate?.ifEmpty { "未设置" } ?: "未设置", style = T.cap, color = D.ink2)
            }
            VRow("车型", R.drawable.ic_v_gear) {
                Text(modelOf(st.vehicles.firstOrNull()), style = T.cap, color = D.ink2)
            }
            VRow("座位", R.drawable.ic_v_seat) {
                val spec = cn.imartin.leaplite.data.CarModel.of(st.vehicles.firstOrNull())
                Text(spec.seatText, style = T.cap, color = D.ink2)
            }
            VRow("动力", R.drawable.ic_v_bolt) {
                Text(
                    if (cn.imartin.leaplite.data.CarModel.hasFuel(s)) "纯电 + 油箱" else "纯电",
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

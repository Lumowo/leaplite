package cn.imartin.leaplite.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
import java.util.Date
import java.util.Locale

fun n0(d: Double?): String = if (d == null || d.isNaN()) "—" else d.toInt().toString()
fun n1(d: Double?): String = if (d == null || d.isNaN()) "—" else String.format(Locale.CHINA, "%.1f", d)

/** 里程整数加千分位：12345 -> 12,345。 */
fun kmGrouped(d: Double?): String =
    if (d == null || d.isNaN()) "—" else String.format(Locale.CHINA, "%,d", d.toInt())
fun hhmm(ts: Long): String =
    if (ts <= 0) "—" else SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))

val QUICK_IDS = listOf(
    "find", "climate", "trunk", "window", "lock", "unlock", "sunshade", "remind", "energy", "records"
)

fun quickLabel(id: String): String = when (id) {
    "find" -> "鸣笛寻车"
    "climate" -> "空调速控"
    "trunk" -> "后备箱开关"
    "window" -> "车窗全关"
    "lock" -> "上锁"
    "unlock" -> "解锁"
    "sunshade" -> "遮阳帘开关"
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

/** 快捷块图标。 */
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
    val car = vm.st.value.state
    when (id) {
        "find" -> vm.findCar()
        "trunk" -> vm.trunk(car?.trunkOpen != true)
        "window" -> vm.windows("0")
        "lock" -> vm.lock()
        "unlock" -> vm.unlock()
        "sunshade" -> vm.sunshade((car?.sunshade ?: 0) <= 50)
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
    val capabilities = cn.imartin.leaplite.data.CarModel.capabilities(cur, s)
    val locked = s?.locked == true
    val now = rememberNow()
    val stale = st.updatedAt > 0 && now - st.updatedAt > 3 * 60_000L
    val week = Sample.within(st.history, 7, now)
    val series = Sample.dailySoc(week, 7, now)
    // 首页玻璃材质：背景色晕与玻璃卡共用一个 Haze 状态
    val haze = rememberHomeHaze()
    HomeShell(haze) {
    Screen(onRefresh = { vm.refresh(report = true) }, refreshing = st.loading) {
        // 头部：车标 + 车型/状态，右侧定位；底部一条发丝线做分区
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_tab_car, 26, D.accent)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    model,
                    style = T.h1.copy(
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        letterSpacing = (-0.3).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = D.ink
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        val ct = s?.collectTime ?: 0L
                        val carCached = ct > 0L && now - ct > 15 * 60_000L
                        append(if (locked) "已锁车" else "未锁车")
                        if (carCached) append(" · 车况为 ${hhmm(ct)} 缓存")
                        else if (st.updatedAt > 0) append(" · 更新 ${hhmm(st.updatedAt)}")
                    },
                    style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.1.sp),
                    color = if (stale || ((s?.collectTime ?: 0L) > 0L && now - s!!.collectTime > 15 * 60_000L)) D.warn else D.ink3
                )
            }
            Box(
                Modifier
                    .size(36.dp)
                    .shadow(
                        8.dp,
                        CircleShape,
                        clip = false,
                        ambientColor = D.softShade,
                        spotColor = D.softShade
                    )
                    .clip(CircleShape)
                    .background(D.cardHi)
                    .pressable { go("location") },
                contentAlignment = Alignment.Center
            ) { VIcon(R.drawable.ic_v_pin, 18, D.ink2) }
        }
        Box(
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(D.line.copy(alpha = 0.55f))
        )
        Gap(12)

        // 电量与续航（玻璃卡：背后色晕被真实模糊 + 渐变描边）
        GlassCard(haze, pad = 18) {
            HomeTitle("电量与续航")
            Row(verticalAlignment = Alignment.CenterVertically) {
                RingGauge(
                    ratio = ((s?.soc ?: 0.0) / 100.0).toFloat(),
                    size = 88,
                    stroke = 6,
                    color = D.accent,
                    track = D.line.copy(alpha = 0.75f)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                n0(s?.soc),
                                style = T.display.copy(
                                    fontSize = 30.sp,
                                    lineHeight = 34.sp,
                                    letterSpacing = (-1.6).sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = D.ink
                            )
                            Text("%", style = T.capM.copy(fontSize = 11.sp), color = D.ink3, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Text("剩余电量", style = T.micro.copy(fontSize = 9.5.sp, lineHeight = 12.sp, letterSpacing = 0.2.sp), color = D.ink3)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    run {
                        val hasFuel = cn.imartin.leaplite.data.CarModel.hasFuel(s)
                        var totalOn by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                        val showTotal = hasFuel && totalOn
                        HeroStat(
                            R.drawable.ic_v_pin,
                            n0(if (showTotal) (s?.totalRange ?: s?.range) else s?.range),
                            "km",
                            when {
                                !hasFuel -> "表显续航"
                                showTotal -> "油电合计"
                                else -> "纯电续航"
                            },
                            loading = s == null,
                            onClick = if (hasFuel) ({ totalOn = !totalOn }) else null
                        )
                    }
                    HeroDivider()
                    HeroStat(R.drawable.ic_tab_car, kmGrouped(s?.odometer), "km", "总里程", loading = s == null)
                    HeroDivider()
                    HeroStat(R.drawable.ic_v_gauge, n0(s?.speed), "km/h", "当前车速", loading = s == null)
                }
                Spacer(Modifier.width(6.dp))
                // 车侧线稿：底下垫一层柔光，充电时再叠一圈呼吸脉冲，让 2D 图不再像"贴上去的"
                Box(Modifier.width(86.dp).height(52.dp), contentAlignment = Alignment.Center) {
                    if (s?.charging == true) {
                        PulseRing(Modifier.size(50.dp))
                    }
                    Box(
                        Modifier
                            .width(70.dp)
                            .height(26.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(D.glow, D.glow2),
                                    radius = 160f
                                )
                            )
                    )
                    Image(
                        painter = painterResource(R.drawable.car_side),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.width(86.dp).height(52.dp)
                    )
                }
            }
        }
        Gap(9)

        // 胎压 + 车况速览：左右等宽、等高。
        // 等高不能用 IntrinsicSize.Max（子树 FitText 是 BoxWithConstraints，固有测量会崩），
        // 也不能在普通测量里把同一个 Measurable 测两次（会抛 IllegalStateException）。
        // 这里用固定行高 + fillMaxHeight：每个子项只被测量一次，不触发上述两类限制。
        Row(
            Modifier.fillMaxWidth().height(176.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TireCard(
                s?.tires ?: emptyList(),
                modifier = Modifier.weight(1f).fillMaxHeight(),
                unitKpa = st.tireUnitKpa,
                alarm = s?.tireAlarm == true
            )
            SoftCard(pad = 14, modifier = Modifier.weight(1f).fillMaxHeight()) {
                CardHead("车况速览", "查看更多 ›", onClick = { go("records") }, big = true)
                MiniGrid(
                    listOf(
                        MiniSpec(R.drawable.ic_v_window, "${s?.windowsOpen ?: 0}", "扇", "车窗"),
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
        }
        Gap(9)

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
        Gap(9)

        // 两个大动作：卡内顶部状态 + 底部独立按钮
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            HomeActionCard(
                title = "车锁",
                sub = if (locked) "已锁车" else "未锁车",
                icon = if (locked) R.drawable.ic_v_lock else R.drawable.ic_v_unlock,
                btnText = if (locked) "解锁" else "上锁",
                btnIcon = if (locked) R.drawable.ic_v_unlock else R.drawable.ic_v_lock,
                modifier = Modifier.weight(1f)
            ) { if (locked) vm.unlock() else vm.lock() }
            HomeActionCard(
                title = if (s?.acOn == true) "空调 ${n0(s.acTemp)}°" else "空调",
                sub = if (s?.acOn == true) "${modeName(s.acMode)} · 风量 ${s.fan ?: 0}" else "已关",
                icon = R.drawable.ic_v_wind,
                btnText = if (s?.acOn == true) "调节空调" else "去开空调",
                modifier = Modifier.weight(1f)
            ) { go("climate") }
        }
        Gap(9)

        // 快捷操作最多四格：旧配置缺项用默认补齐；账号权限明确不支持的动作不显示。
        val defaultQuick = listOf("find", "trunk", "window", "remind")
        val supportedQuickIds = QUICK_IDS.filter { capabilities.supportsQuickAction(it) }
        val configuredQuick = (0 until 4).mapNotNull { i ->
            st.quick.getOrNull(i)?.takeIf { it.isNotBlank() }
        }
        val quick = (
            configuredQuick + defaultQuick + QUICK_IDS
            )
            .distinct()
            .filter { it in supportedQuickIds }
            .take(4)
        if (quick.isNotEmpty()) {
            GlassCard(haze, pad = 18) {
                HomeTitle("快捷操作")
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    quick.forEach { id ->
                        QuickLineItem(
                            icon = quickIcon(id),
                            label = quickShort(id),
                            modifier = Modifier.weight(1f)
                        ) { runQuick(id, vm, go) }
                    }
                }
            }
        }
        Gap(10)

        // 近 7 天电量趋势
        SoftCard(pad = 18) {
            HomeTitle("近 7 天电量趋势", "查看更多 ›") { go("records") }
            if (series.size < 2) {
                Text(
                    "每次刷新车况会记一个点（10 分钟合并），攒两天就能画出趋势。",
                    style = T.cap,
                    color = D.ink3
                )
            } else {
                HomeTrendChart(
                    series.map { it.second },
                    Modifier.fillMaxWidth().height(88.dp)
                )
                XRow(series.map { it.first })
            }
        }
        Gap(10)

        // 车窗与遮阳帘
        val winOpen = s?.windowsOpen ?: 0
        SoftCard(pad = 18) {
            HomeTitle("车窗与遮阳帘")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VIcon(R.drawable.ic_v_window, 21, D.accent)
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "车窗控制",
                        style = T.capM.copy(fontSize = 14.5.sp, lineHeight = 20.sp),
                        color = D.ink
                    )
                }
                Spacer(Modifier.width(10.dp))
                // iOS 风分段控件：整条浅槽 + 选中项白色浮块
                Row(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(D.trackBg)
                        .border(1.dp, D.line.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    WinChip("全关", Modifier.weight(1f), selected = winOpen == 0) { vm.windows("0") }
                    WinChip("微开", Modifier.weight(1f), selected = winOpen == 2) { vm.windows("2") }
                    WinChip("半开", Modifier.weight(1f), selected = winOpen == 5) { vm.windows("5") }
                    WinChip("全开", Modifier.weight(1f), selected = winOpen == 10) { vm.windows("10") }
                }
            }
            VRow(
                title = "遮阳帘",
                icon = R.drawable.ic_v_sun,
                first = false,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text(
                    if ((s?.sunshade ?: 0) > 50) "已开启" else "已关闭",
                    style = T.cap.copy(fontSize = 13.sp),
                    color = D.ink3,
                    modifier = Modifier.padding(end = 10.dp)
                )
                CarToggle("sunshade", (s?.sunshade ?: 0) > 50) { vm.sunshade(it) }
            }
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

@Composable
private fun HeroDivider() {
    // 与指标文字左缘对齐（图标盒 22 + 间距 8），不穿过图标
    Box(
        Modifier
            .padding(start = 30.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(D.line.copy(alpha = 0.65f))
    )
}

@Composable
private fun HeroStat(
    icon: Int,
    value: String,
    unit: String,
    label: String,
    loading: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressable { onClick() } else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(9.dp)).background(D.accentSoft),
            contentAlignment = Alignment.Center
        ) { VIcon(icon, 15, D.accent) }
        Spacer(Modifier.width(9.dp))
        Column {
            if (loading) {
                ShimmerBar(width = 52, height = 15)
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        value,
                        style = T.num.copy(fontSize = 17.sp, lineHeight = 21.sp, letterSpacing = (-0.6).sp),
                        color = D.ink,
                        maxLines = 1
                    )
                    Text(
                        unit,
                        style = T.micro.copy(fontSize = 9.sp, lineHeight = 12.sp),
                        color = D.ink3,
                        modifier = Modifier.padding(start = 3.dp, bottom = 3.dp)
                    )
                }
            }
            Text(
                label,
                style = T.micro.copy(fontSize = 9.5.sp, lineHeight = 13.sp, letterSpacing = 0.3.sp),
                color = D.ink3,
                modifier = Modifier.padding(top = 1.dp),
                maxLines = 1
            )
        }
    }
}

/** 加载骨架：一段会缓慢扫光的浅色长条，替代"直接跳出数字"。 */
@Composable
private fun ShimmerBar(width: Int = 52, height: Int = 15) {
    val tr = rememberInfiniteTransition(label = "skeleton")
    val shift by tr.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeletonShift"
    )
    Box(
        Modifier
            .size(width.dp, height.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(D.trackBg, D.line.copy(alpha = 0.9f), D.trackBg),
                    start = Offset(shift * 120f - 60f, 0f),
                    end = Offset(shift * 120f + 20f, 40f)
                )
            )
    )
}

/** 首页卡片标题：16sp 半粗，右侧可放“查看更多 ›”。 */
@Composable
private fun HomeTitle(text: String, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = T.h2.copy(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = D.ink,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                trailing,
                style = T.capM.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                color = D.ink3,
                maxLines = 1,
                modifier = if (onTrailing != null) Modifier.pressable { onTrailing() } else Modifier
            )
        }
    }
}

/** 首页四格快捷入口：柔底图标 + 单行短标题，保证四个等宽位置都能显示。 */
@Composable
private fun QuickLineItem(
    icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .pressable { onClick() }
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(D.cardHi, D.accentSoft)))
                .border(1.dp, D.accent.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            VIcon(icon, 20, D.accent)
        }
        Spacer(Modifier.height(7.dp))
        Text(
            label,
            style = T.capM.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
            color = D.ink2,
            maxLines = 1
        )
    }
}

@Composable
private fun HomeActionCard(
    title: String,
    sub: String,
    icon: Int,
    btnText: String,
    btnIcon: Int = icon,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    SoftCard(pad = 16, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(10.dp)).background(D.accentSoft),
                contentAlignment = Alignment.Center
            ) { VIcon(icon, 17, D.accent) }
            Spacer(Modifier.width(9.dp))
            Text(
                title,
                style = T.h2.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
                color = D.ink,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            sub,
            style = T.cap.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = D.ink3,
            maxLines = 1
        )
        Spacer(Modifier.height(13.dp))
        // 按钮保持浅色：极淡渐变底 + 细描边 + 墨绿字，状态切换时淡入淡出
        Box(
            Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(listOf(D.cardHi, D.accentSoft)))
                .border(1.dp, D.accent.copy(alpha = 0.22f), RoundedCornerShape(50))
                .pressable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Crossfade(targetState = btnText, label = "actionBtn") { shown ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VIcon(btnIcon, 15, D.accent)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        shown,
                        style = T.capM.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.3.sp),
                        color = D.accent,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun WinChip(text: String, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier
            .fillMaxHeight()
            .clip(shape)
            .then(
                if (selected) Modifier.shadow(
                    3.dp, shape, clip = false,
                    ambientColor = D.shadowSoft, spotColor = D.shadowSoft
                ) else Modifier
            )
            .background(if (selected) D.card else Color.Transparent)
            .pressable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = if (selected) T.capM.copy(fontSize = 13.sp) else T.cap.copy(fontSize = 13.sp),
            color = if (selected) D.accent else D.ink3,
            maxLines = 1
        )
    }
}

// ---------------- 更多 ----------------

@Composable
fun MoreScreen(st: Ui, vm: MainViewModel, go: (String) -> Unit) {
    val s = st.state
    val cur = st.vehicles.firstOrNull { it.vin == vm.repo.vin() } ?: st.vehicles.firstOrNull()
    val capabilities = cn.imartin.leaplite.data.CarModel.capabilities(cur, s)
    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    "我的",
                    style = T.h1.copy(
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        letterSpacing = (-0.2).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = D.ink
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        append(modelOf(cur))
                        append(" · ")
                        append(capabilities.summary)
                        showPlate(cur)?.let { append(" · $it") }
                    },
                    style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                    color = D.ink3
                )
            }
        }
        Gap(9)

        // 车辆卡：车图 + 两条状态标签
        VCard(pad = 16) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    FitText(
                        showPlate(cur) ?: modelOf(cur),
                        style = T.capM.copy(fontSize = 14.sp, lineHeight = 19.sp),
                        color = D.ink,
                        modifier = Modifier.fillMaxWidth(),
                        minSize = 11f
                    )
                    Spacer(Modifier.height(4.dp))
                    FitText(
                        (if (showPlate(cur) != null) "${modelOf(cur)} · " else "") + "总里程 ${n0(s?.odometer)} km",
                        style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.1.sp),
                        color = D.ink3,
                        modifier = Modifier.fillMaxWidth(),
                        minSize = 8.5f
                    )
                    Spacer(Modifier.height(7.dp))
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
                    painter = painterResource(R.drawable.car_side),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.width(118.dp).height(69.dp)
                )
            }
        }
        Gap(9)

        // 2×3 图标网格：前排座椅已并入空调页，去掉名不副实的「座椅控制」格，换成两个设置入口
        TileGrid(
            listOf(
                Triple(R.drawable.ic_v_shield, "安全", "监控·照片") to "safety",
                Triple(R.drawable.ic_v_bell, "离车提醒", "门锁车窗") to "remind",
                Triple(R.drawable.ic_v_clock, "自动化", "定时备车") to "automate",
                Triple(R.drawable.ic_v_wave, "录像矫正", "鱼眼去畸变") to "dvr",
                Triple(R.drawable.ic_v_gear, "账号与车控", "密码·防误触") to "settings",
                Triple(R.drawable.ic_v_sun, "应用与数据", "外观·更新·备份") to "app_settings"
            )
        ) { go(it) }

        Gap(9)
        VCard(pad = 16) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .pressable { go("ops") }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(D.accentSoft),
                    contentAlignment = Alignment.Center
                ) { VIcon(R.drawable.ic_v_msg, 18, D.accent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("操作记录", style = T.capM.copy(fontSize = 14.sp), color = D.ink)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (st.ops.isEmpty()) "车控与设置留痕" else "最近 ${st.ops.size} 条 · 可查成败",
                        style = T.cap.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                        color = D.ink3
                    )
                }
                Text("›", style = T.capM.copy(fontSize = 18.sp), color = D.ink3)
            }
            Box(Modifier.fillMaxWidth().padding(start = 48.dp).height(1.dp).background(D.line))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .pressable { go("location") }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(D.accentSoft),
                    contentAlignment = Alignment.Center
                ) { VIcon(R.drawable.ic_v_pin, 18, D.accent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("车辆位置", style = T.capM.copy(fontSize = 14.sp), color = D.ink)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (s?.lat != null && s.lon != null) "坐标、地图与停车标记" else "暂无坐标，可先刷新车况",
                        style = T.cap.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                        color = D.ink3
                    )
                }
                Text("›", style = T.capM.copy(fontSize = 18.sp), color = D.ink3)
            }
        }

        Gap(9)
        EmptyHint("轻驭 · 中国区云端 · 数据只存本机")
    }
}

@Composable
private fun Badge(text: String, on: Boolean) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (on) D.accent.copy(alpha = 0.16f) else D.bg)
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
    onPick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (spec, route) ->
                    val (icon, title, sub) = spec
                    Column(
                        Modifier
                            .weight(1f)
                            .height(104.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(D.card)
                            .border(1.dp, D.line.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                            .pressable { onPick(route) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(D.accentSoft),
                            contentAlignment = Alignment.Center
                        ) { VIcon(icon, 17, D.accent) }
                        Column {
                            Text(
                                title,
                                style = T.capM.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                color = D.ink,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                sub,
                                style = T.cap.copy(fontSize = 10.sp, lineHeight = 14.sp),
                                color = D.ink3,
                                maxLines = 1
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
fun LocationScreen(st: Ui, s: CarState?, vm: MainViewModel, onOpenCoord: (Double, Double) -> Unit) {
    val vin = vm.repo.vin()
    var parkTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val tick = parkTick
    val spot = vm.repo.store.parkSpot(vin)

    fun saveCurrentAsPark() {
        val lat = s?.lat
        val lon = s?.lon
        if (lat == null || lon == null) {
            vm.note("车还没上报坐标，先下拉刷新一次车况")
            return
        }
        vm.repo.store.setParkSpot(vin, lat, lon)
        parkTick++
        vm.note("已保存停车位置，可一键导航回这里")
    }

    @Composable
    fun SoftBtn(text: String, primary: Boolean = false, onClick: () -> Unit) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (primary) D.accentSoft else D.card)
                .border(1.dp, if (primary) Color.Transparent else D.line, RoundedCornerShape(14.dp))
                .pressable { onClick() }
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text, style = T.capM.copy(fontSize = 13.sp), color = if (primary) D.accent else D.ink)
        }
    }

    Screen(onRefresh = { vm.refresh(report = true) }, refreshing = st.loading) {
        VCard(pad = 16) {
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
            SoftBtn("在地图打开当前位置", primary = true) {
                if (s?.lat != null && s.lon != null) onOpenCoord(s.lat, s.lon)
                else vm.note("车还没上报坐标，先下拉刷新一次车况")
            }
        }
        Gap(9)
        NavToCarSection(s, vm)
        Gap(9)
        VCard(pad = 16) {
            CardHead(
                "停车位置标记",
                if (spot != null) "已保存" else "未保存",
                icon = R.drawable.ic_v_park,
                note = "记下当前车位坐标，之后不随车辆移动"
            )
            Spacer(Modifier.height(6.dp))
            if (spot == null) {
                Text(
                    "还未标记停车位置。",
                    style = T.cap.copy(fontSize = 12.sp, lineHeight = 18.sp),
                    color = D.ink3
                )
                Spacer(Modifier.height(12.dp))
                SoftBtn("把当前位置存为停车点", primary = true) { saveCurrentAsPark() }
            } else {
                Text(
                    String.format(Locale.CHINA, "%.6f, %.6f", spot.first, spot.second),
                    style = T.num.copy(fontSize = 17.sp),
                    color = D.ink
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "标记于 ${hhmm(spot.third)}",
                    style = T.cap.copy(fontSize = 12.sp),
                    color = D.ink3
                )
                Spacer(Modifier.height(12.dp))
                SoftBtn("导航回停车点", primary = true) { onOpenCoord(spot.first, spot.second) }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { SoftBtn("更新为当前位置") { saveCurrentAsPark() } }
                    Box(Modifier.weight(1f)) {
                        SoftBtn("清除") {
                            vm.askConfirm("清除停车位置", "清除后需要重新标记才能导航回该停车点。", label = "清除") {
                                vm.repo.store.clearParkSpot(vin)
                                parkTick++
                            }
                        }
                    }
                }
            }
        }
        Gap(9)
        VCard(pad = 16) {
            CardHead("车辆概况", big = true)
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

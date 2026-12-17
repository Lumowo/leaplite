package cn.imartin.leaplite.ui

import cn.imartin.leaplite.R

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** 统一的图标入口：全部是 24 视口、1.7 描边的矢量，颜色走 tint。 */
@Composable
fun VIcon(res: Int, size: Int = 18, tint: Color = D.ink2, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(res),
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size.dp)
    )
}

/** V7 卡片：20dp 圆角。白天靠柔和投影浮起（不再压一圈硬描边），黑夜靠 1dp 描边分层。 */
@Composable
fun VCard(
    modifier: Modifier = Modifier,
    pad: Int = 14,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(D.r)
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (D.isDark) Modifier
                else Modifier.shadow(
                    9.dp,
                    shape,
                    clip = false,
                    ambientColor = D.shadowSoft,
                    spotColor = D.shadowSpot
                )
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(D.cardTop, D.cardBottom)))
            .then(
                if (D.isDark) Modifier.border(1.dp, D.line, shape)
                else Modifier.border(1.dp, Color(0x0A000000), shape)
            )
            .padding(pad.dp)
    ) { content() }
}

/** 舞台卡：上亮下暗的渐变，放环形、车图、大数。 */
@Composable
fun HeroCard(
    modifier: Modifier = Modifier,
    pad: Int = 18,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(D.rBig))
            .background(Brush.verticalGradient(listOf(D.stageTop, D.stageBottom)))
            .border(1.dp, D.hairline, RoundedCornerShape(D.rBig))
    ) {
        // 左上角一圈强调色雾光，舞台卡不至于平
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(D.glow, D.glow2),
                            center = Offset(size.width * 0.24f, size.height * 0.10f),
                            radius = size.width * 0.72f
                        ),
                        radius = size.width * 0.72f,
                        center = Offset(size.width * 0.24f, size.height * 0.10f)
                    )
                }
        )
        // 顶部一道极细高光：给深色舞台一点金属边缘感
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            D.onStage.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
        )
        Column(Modifier.padding(pad.dp)) { content() }
    }
}

@Composable
fun CardHead(
    title: String,
    trailing: String? = null,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
    icon: Int? = null,
    /** 标题下那行小字：标题要短，说不清的补充放这儿，别塞进 trailing */
    note: String? = null
) {
    Column(Modifier.fillMaxWidth().padding(bottom = if (note == null) 11.dp else 7.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    if (D.isDark) Color(0x333ED598) else Color(0xFFDDEBE4),
                                    if (D.isDark) Color(0x1A3ED598) else Color(0xFFEAF3EE)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) { VIcon(icon, 15, D.accent) }
                Spacer(Modifier.width(9.dp))
            }
            FitText(
                title,
                style = T.capM.copy(letterSpacing = 0.2.sp),
                color = D.ink,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                Spacer(Modifier.width(6.dp))
                FitText(
                    trailing,
                    style = T.cap,
                    color = if (accent) D.accent else D.ink3,
                    modifier = if (onClick != null) Modifier.pressable { onClick() } else Modifier
                )
            }
        }
        if (note != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                note,
                style = T.micro.copy(fontSize = 10.5.sp, letterSpacing = 0.sp, lineHeight = 14.sp),
                color = D.ink3,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * 环形仪表。温度环和电量环都用它，环本身可当作开关点。
 */
@Composable
fun RingGauge(
    ratio: Float,
    modifier: Modifier = Modifier,
    size: Int = 132,
    stroke: Int = 9,
    color: Color = D.accent,
    track: Color = D.line,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.dp.toPx()
            val inset = sw / 2f
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(sw, cap = StrokeCap.Round)
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * ratio.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(sw, cap = StrokeCap.Round)
            )
        }
        content()
    }
}

/** 面积折线：V7 里所有趋势都用它，末端带一个圆点。 */
@Composable
fun SparkArea(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Int = 54,
    floor: Float? = null
) {
    Canvas(modifier.fillMaxWidth().height(height.dp)) {
        if (values.size < 2) return@Canvas
        // 两条虚线基准，图表看起来更像图表
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))
        for (i in 1..2) {
            val y = size.height * i / 3f
            drawLine(
                color = D.line.copy(alpha = 0.85f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
                pathEffect = dash
            )
        }
        val lo = floor ?: values.min()
        val hi = values.max()
        val span = (hi - lo).takeIf { it > 0.001f } ?: 1f
        val step = size.width / (values.size - 1)
        val top = size.height * 0.10f
        val usable = size.height * 0.80f
        fun yOf(v: Float) = top + usable - ((v - lo) / span) * usable

        val line = Path()
        values.forEachIndexed { i, v ->
            val x = i * step
            if (i == 0) line.moveTo(x, yOf(v)) else line.lineTo(x, yOf(v))
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(
            area,
            brush = Brush.verticalGradient(
                listOf(color.copy(alpha = 0.26f), color.copy(alpha = 0f))
            )
        )
        drawPath(
            line,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(color, radius = 3.2.dp.toPx(), center = Offset(size.width - 2.dp.toPx(), yOf(values.last())))
    }
}

/** 柱状图：给每日里程用，最后一根高亮。 */
@Composable
fun BarsRow(
    values: List<Float>,
    modifier: Modifier = Modifier,
    maxHeight: Int = 56,
    color: Color = D.accent,
    dim: Color = D.ink3
) {
    val hi = values.maxOrNull() ?: 0f
    Row(
        modifier.fillMaxWidth().height(maxHeight.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        values.forEachIndexed { i, v ->
            val frac = if (hi <= 0f) 0.04f else (v / hi).coerceIn(0.04f, 1f)
            val on = i == values.lastIndex
            Box(
                Modifier
                    .weight(1f)
                    .height((maxHeight * frac).dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (on) color else dim.copy(alpha = 0.55f))
            )
        }
    }
}

data class MiniSpec(val icon: Int, val value: String, val unit: String, val label: String)

/** 一排四格迷你指标，中间用发丝线分隔。onDark 用于放在深色大卡里的情况。 */
@Composable
fun MiniStats(
    items: List<MiniSpec>,
    modifier: Modifier = Modifier,
    tint: Color = D.accent,
    onDark: Boolean = false
) {
    val valueColor = if (onDark) D.onStage else D.ink
    val subColor = if (onDark) D.onStage2 else D.ink3
    Row(modifier.fillMaxWidth()) {
        items.forEachIndexed { i, m ->
            if (i > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(44.dp)
                        .background(if (onDark) D.hairline else D.line)
                        .align(Alignment.CenterVertically)
                )
            }
            Column(
                Modifier.weight(1f).padding(horizontal = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (onDark) D.onStage.copy(alpha = 0.10f) else D.accentSoft),
                    contentAlignment = Alignment.Center
                // tint 以前传进来却没用，两边的颜色还是同一个值；现在真正生效：浅底按 tint，深底固定强调色
                ) { VIcon(m.icon, 15, if (onDark) D.accent else tint) }
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        m.value,
                        style = T.capM.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = valueColor,
                        maxLines = 1
                    )
                    if (m.unit.isNotEmpty()) {
                        Text(
                            m.unit,
                            style = T.micro.copy(fontSize = 9.sp, lineHeight = 12.sp),
                            color = subColor,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                FitText(
                    m.label,
                    style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp, lineHeight = 12.sp),
                    color = subColor,
                    modifier = Modifier.fillMaxWidth(),
                    minSize = 7.5f,
                    align = TextAlign.Center
                )
            }
        }
    }
}

data class StripSpec(val icon: Int, val text: String, val ok: Boolean)

/** 三格状态条：锁 / 窗 / 枪。 */
@Composable
fun StatusStrip(items: List<StripSpec>, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .then(
                if (D.isDark) Modifier
                else Modifier.shadow(
                    8.dp,
                    shape,
                    clip = false,
                    ambientColor = D.shadowSoft,
                    spotColor = D.shadowSpot
                )
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(D.cardTop, D.cardBottom)))
            .border(1.dp, if (D.isDark) D.line else Color(0x0A000000), shape)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, it ->
            if (i > 0) Box(Modifier.width(1.dp).height(16.dp).background(D.line))
            Row(
                Modifier.weight(1f).padding(horizontal = 3.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VIcon(it.icon, 15, if (it.ok) D.accent else D.ink3)
                Spacer(Modifier.width(5.dp))
                FitText(
                    it.text,
                    style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
                    color = if (it.ok) D.ink2 else D.ink3,
                    modifier = Modifier.weight(1f),
                    minSize = 8f
                )
            }
        }
    }
}

/** 大动作卡：左侧标题+副标题，右上角图标。primary 用强调色铺满。 */
@Composable
fun ActCard(
    title: String,
    sub: String,
    icon: Int,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(D.r)
    Row(
        modifier
            .then(
                if (primary) Modifier
                else Modifier.shadow(
                    7.dp,
                    shape,
                    clip = false,
                    ambientColor = D.shadowSoft,
                    spotColor = D.shadowSpot
                )
            )
            .height(84.dp)
            .clip(shape)
            .background(
                if (primary) Brush.verticalGradient(
                    listOf(D.accent, D.accent.copy(alpha = 0.87f))
                ) else Brush.verticalGradient(listOf(D.cardTop, D.cardBottom))
            )
            .border(1.dp, if (primary) Color.Transparent else if (D.isDark) D.line else Color(0x0A000000), shape)
            .pressable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            FitText(title, style = T.h2.copy(fontSize = 16.sp), color = if (primary) D.onAccent else D.ink, minSize = 12f)
            Spacer(Modifier.height(3.dp))
            FitText(
                sub,
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.2.sp),
                color = if (primary) D.onAccent.copy(alpha = 0.72f) else D.ink3,
                minSize = 8f
            )
        }
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (primary) D.onAccent.copy(alpha = 0.16f) else D.accentSoft),
            contentAlignment = Alignment.Center
        ) { VIcon(icon, 19, if (primary) D.onAccent else D.accent) }
    }
}

/** 图标快捷块：图标上、文字下，64dp 高。 */
@Composable
fun QuickTile(
    icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    hot: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .then(
                if (D.isDark) Modifier
                else Modifier.shadow(
                    6.dp,
                    shape,
                    clip = false,
                    ambientColor = D.shadowSoft,
                    spotColor = D.shadowSoft
                )
            )
            .height(72.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(D.cardTop, D.cardBottom)))
            .border(1.dp, if (D.isDark) D.line else Color(0x0A000000), shape)
            .pressable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(31.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (hot) Brush.verticalGradient(
                        listOf(D.accent.copy(alpha = 0.22f), D.accent.copy(alpha = 0.10f))
                    ) else Brush.verticalGradient(listOf(D.accentSoft, D.accentSoft.copy(alpha = 0.55f)))
                ),
            contentAlignment = Alignment.Center
        ) { VIcon(icon, 18, D.accent) }
        Spacer(Modifier.height(5.dp))
        FitText(
            label,
            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
            color = if (hot) D.accent else D.ink2,
            modifier = Modifier.fillMaxWidth(),
            minSize = 8f,
            align = TextAlign.Center
        )
    }
}

/** 设置行：左侧图标+标题，右侧自定义尾巴。 */
@Composable
fun VRow(
    title: String,
    icon: Int? = null,
    first: Boolean = false,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit
) {
    Column(modifier.fillMaxWidth()) {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
        Row(
            Modifier.fillMaxWidth().padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                VIcon(icon, 15, D.ink2)
                Spacer(Modifier.width(9.dp))
            }
            FitText(title, style = T.cap, color = D.ink, modifier = Modifier.weight(1f), minSize = 11f)
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/** 三档小段条：座椅加热、电池健康这类 0~3 的值。 */
@Composable
fun LevelBar(level: Int, total: Int = 3, width: Int = 52) {
    Row(Modifier.width(width.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until total) {
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i < level) D.accent else D.line)
            )
        }
    }
}

/** 电池主体图形：充电页顶部那个横置电池。 */
@Composable
fun BatteryBody(ratio: Float, modifier: Modifier = Modifier, width: Int = 152, height: Int = 74) {
    Box(modifier.width((width + 8).dp).height(height.dp)) {
        Box(
            Modifier
                .width(width.dp)
                .height(height.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(2.dp, D.onStage2.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                .padding(5.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(ratio.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.horizontalGradient(listOf(D.accent.copy(alpha = 0.55f), D.accent)))
            )
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(4.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(D.onStage2.copy(alpha = 0.30f))
        )
    }
}

/** 横轴刻度。 */
@Composable
fun XRow(labels: List<String>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEach {
            Text(
                it,
                style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp),
                color = D.ink3,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** 关闭态的灰环（空调环、电量环关闭时用）。 */
val dimTrack: Color get() = if (D.isDark) Color(0x14FFFFFF) else Color(0x0F000000)

/** 四轮胎压：左右两列数值 + 中间俯视车身图，轮子颜色跟着压力走。 */
@Composable
fun TireCard(tires: List<Double>, modifier: Modifier = Modifier, title: String = "四轮独立胎压") {
    val vals = (0..3).map { i -> tires.getOrNull(i)?.takeIf { it > 0.0 } }
    val bad = vals.any { it != null && (it < 2.2 || it > 3.0) }
    VCard(pad = 15, modifier = modifier) {
        CardHead(
            title = title,
            trailing = when {
                vals.all { it == null } -> "读取中"
                bad -> "需注意"
                else -> "全部正常"
            },
            accent = !bad,
            icon = R.drawable.ic_v_tire
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TireCell("左前", vals[0])
                Spacer(Modifier.height(15.dp))
                TireCell("左后", vals[2])
            }
            CarTop(vals)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                TireCell("右前", vals[1], end = true)
                Spacer(Modifier.height(15.dp))
                TireCell("右后", vals[3], end = true)
            }
        }
    }
}

@Composable
private fun TireCell(label: String, v: Double?, end: Boolean = false) {
    val ok = v == null || (v >= 2.2 && v <= 3.0)
    Column(horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Text(label, style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp), color = D.ink3)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (v == null) "—" else String.format(Locale.CHINA, "%.1f", v),
                style = T.display.copy(fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.8).sp),
                color = if (ok) D.ink else D.warn,
                maxLines = 1
            )
            Text(
                "bar",
                style = T.micro.copy(fontSize = 9.sp, lineHeight = 12.sp),
                color = D.ink3,
                modifier = Modifier.padding(start = 3.dp, bottom = 3.dp)
            )
        }
    }
}

/** 俯视车身示意：车身 + 前后风挡 + 四个轮子，轮子按胎压上色。 */
@Composable
private fun CarTop(vals: List<Double?>) {
    Canvas(
        Modifier
            .padding(horizontal = 12.dp)
            .size(width = 46.dp, height = 96.dp)
    ) {
        val w = size.width
        val h = size.height
        val bodyW = w * 0.60f
        val left = (w - bodyW) / 2f
        val r = CornerRadius(bodyW * 0.36f, bodyW * 0.36f)
        drawRoundRect(D.ink.copy(alpha = 0.07f), Offset(left, 0f), Size(bodyW, h), r)
        drawRoundRect(D.line, Offset(left, 0f), Size(bodyW, h), r, style = Stroke(1.dp.toPx()))
        drawLine(
            D.line,
            Offset(left + bodyW * 0.10f, h * 0.27f),
            Offset(left + bodyW * 0.90f, h * 0.27f),
            1.dp.toPx()
        )
        drawLine(
            D.line,
            Offset(left + bodyW * 0.12f, h * 0.72f),
            Offset(left + bodyW * 0.88f, h * 0.72f),
            1.dp.toPx()
        )
        val tw = w * 0.14f
        val th = h * 0.16f
        val xL = left - tw * 0.78f
        val xR = left + bodyW - tw * 0.22f
        fun wheel(x: Float, y: Float, v: Double?) {
            val c = when {
                v == null -> D.line
                v < 2.2 || v > 3.0 -> D.warn
                else -> D.accent
            }
            drawRoundRect(c, Offset(x, y), Size(tw, th), CornerRadius(tw / 2f, tw / 2f))
        }
        wheel(xL, h * 0.09f, vals[0])
        wheel(xR, h * 0.09f, vals[1])
        wheel(xL, h * 0.66f, vals[2])
        wheel(xR, h * 0.66f, vals[3])
    }
}

/**
 * 数据新鲜度：车况超过 3 分钟没读到就显形。
 * 界面上大量"全部正常""已锁车"是绝对判断，旧数据必须自己说明自己是旧的，
 * 否则用户看到的是一个和两小时前一模一样的界面。刚读到新数据时什么都不画。
 * now 由 rememberNow 推着走，页面停在那里，"已 N 分钟没刷新"也会自己往上涨。
 */
@Composable
fun StaleLine(updatedAt: Long, modifier: Modifier = Modifier, staleMs: Long = 3 * 60_000L) {
    val now = rememberNow()
    if (updatedAt <= 0L) return
    val age = now - updatedAt
    if (age <= staleMs) return
    Row(
        modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(D.warn)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "数据 ${hhmm(updatedAt)} · ${agoText(age)}没刷新，不是当前状态",
            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
            color = D.warn
        )
    }
}

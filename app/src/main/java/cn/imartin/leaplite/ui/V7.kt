package cn.imartin.leaplite.ui

import cn.imartin.leaplite.R

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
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
    pad: Int = 16,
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

/**
 * 首页柔光卡：24dp 圆角、双层柔和投影、卡内极淡渐变，白天不描边。
 * 只在首页使用；其他页面继续用 [VCard]，避免一次改动波及全部界面。
 *
 * [hairline] 打开后收一圈斜向渐变发丝边（左上偏亮、右下偏暗），
 * 让白卡在浅色底上边缘更"立"，默认关闭，不影响已有调用方。
 */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    pad: Int = 18,
    hairline: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(D.rHome)
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (D.isDark) Modifier
                else Modifier
                    .shadow(18.dp, shape, clip = false, ambientColor = D.softShade, spotColor = D.softShade)
                    .shadow(2.dp, shape, clip = false, ambientColor = D.softShade2, spotColor = D.softShade2)
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(D.cardHi, D.cardLo)))
            .then(
                when {
                    hairline -> Modifier.border(
                        1.dp,
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = if (D.isDark) 0.16f else 0.90f),
                            0.5f to D.line.copy(alpha = if (D.isDark) 0.55f else 0.75f),
                            1f to Color.Black.copy(alpha = if (D.isDark) 0.22f else 0.045f)
                        ),
                        shape
                    )
                    D.isDark -> Modifier.border(1.dp, D.line, shape)
                    else -> Modifier
                }
            )
            .padding(pad.dp)
    ) { content() }
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun CardHead(
    title: String,
    trailing: String? = null,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
    icon: Int? = null,
    note: String? = null,
    big: Boolean = true,
    trailingColor: Color? = null
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = if (note == null) 10.dp else 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (accent) D.accentSoft else D.bg),
                    contentAlignment = Alignment.Center
                ) { VIcon(icon, 13, if (accent) D.accent else D.ink2) }
                Spacer(Modifier.width(8.dp))
            }
            FitText(
                title,
                style = T.h2.copy(fontSize = 16.sp, lineHeight = 22.sp),
                color = D.ink,
                modifier = Modifier.weight(1f),
                minSize = 14f
            )
            if (trailing != null) {
                Text(
                    trailing,
                    style = T.capM.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                    color = trailingColor ?: (if (accent) D.accent else D.ink3),
                    modifier = Modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier).padding(start = 8.dp),
                    maxLines = 1
                )
            }
        }
        if (note != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                note,
                style = T.cap.copy(fontSize = 11.sp, letterSpacing = 0.sp, lineHeight = 16.sp),
                color = D.ink3,
                modifier = Modifier.fillMaxWidth().then(if (icon != null) Modifier.padding(start = 30.dp) else Modifier)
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
    size: Int = 116,
    stroke: Int = 8,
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
    height: Int = 46,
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

/**
 * 柱状图：每日里程、周电耗、月度里程共用。
 *
 * 传入 labels / 单位后，点整列热区会弹出气泡；再点同一根或点弹层外部关闭。
 * 没传 labels 时仍可显示数值，只是气泡没有标题。
 */
@Composable
fun BarsRow(
    values: List<Float>,
    modifier: Modifier = Modifier,
    maxHeight: Int = 48,
    color: Color = D.accent,
    dim: Color = D.ink3,
    labels: List<String> = emptyList(),
    valueSuffix: String = "",
    valueDecimals: Int = 0,
    supportText: ((Int) -> String?)? = null
) {
    var selected by remember { mutableStateOf<Int?>(null) }
    val hi = values.maxOrNull() ?: 0f
    val tipShape = RoundedCornerShape(14.dp)
    val tipBg = if (D.isDark) Color(0xB3303835) else Color(0xBFE7ECE9)
    val tipBorder = if (D.isDark) Color(0x2EFFFFFF) else Color(0xCCFFFFFF)
    val tipValueColor = if (D.isDark) D.onStage else D.ink
    val tipSubColor = if (D.isDark) D.onStage2 else D.ink2
    val tipGapPx = with(LocalDensity.current) { 5.dp.roundToPx() }
    Row(
        modifier.fillMaxWidth().height(maxHeight.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        values.forEachIndexed { i, v ->
            val frac = if (hi <= 0f) 0.04f else (v / hi).coerceIn(0.04f, 1f)
            val active = selected == i || (selected == null && i == values.lastIndex)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { selected = if (selected == i) null else i },
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((maxHeight * frac).dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (active) color else dim.copy(alpha = 0.55f))
                ) {
                    if (selected == i) {
                        Popup(
                        popupPositionProvider = BarTipPositionProvider(tipGapPx),
                        onDismissRequest = { selected = null },
                        properties = PopupProperties(focusable = true)
                    ) {
                        Column(
                            modifier = Modifier
                                .clip(tipShape)
                                .background(tipBg)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = if (D.isDark) 0.10f else 0.48f),
                                            Color.White.copy(alpha = 0.02f)
                                        )
                                    )
                                )
                                .border(1.dp, tipBorder, tipShape)
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            labels.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { title ->
                                Text(
                                    title,
                                    color = tipSubColor,
                                    fontSize = 9.5.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 1
                                )
                            }
                            Text(
                                formatBarValue(v, valueDecimals, valueSuffix),
                                color = tipValueColor,
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            supportText?.invoke(i)?.takeIf { it.isNotBlank() }?.let { extra ->
                                Text(
                                    extra,
                                    color = tipSubColor,
                                    fontSize = 9.5.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

/** 气泡优先贴在对应柱体顶部上方；横向尽量居中，并避免超出屏幕。 */
private class BarTipPositionProvider(private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - gapPx).coerceAtLeast(gapPx)
        val x = (anchorBounds.left + anchorBounds.width / 2 - popupContentSize.width / 2)
            .coerceIn(gapPx, maxX)
        val aboveY = anchorBounds.top - popupContentSize.height - gapPx
        val y = if (aboveY >= gapPx) {
            aboveY
        } else {
            anchorBounds.bottom + gapPx
        }
        return IntOffset(x, y)
    }
}

private fun formatBarValue(value: Float, decimals: Int, suffix: String): String =
    if (decimals <= 0) {
        "${value.toInt()}$suffix"
    } else {
        String.format(Locale.CHINA, "%.${decimals}f%s", value, suffix)
    }

data class MiniSpec(val icon: Int, val value: String, val unit: String, val label: String)

/** 一排四格迷你指标，中间用发丝线分隔。onDark 用于放在深色大卡里的情况。 */
@Composable
fun MiniStats(items: List<MiniSpec>, tint: Color = D.accent) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { spec ->
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(D.bg),
                    contentAlignment = Alignment.Center
                ) { VIcon(spec.icon, 13, tint) }
                Spacer(Modifier.height(6.dp))
                FitText(
                    if (spec.unit.isEmpty()) spec.value else "${spec.value}${spec.unit}",
                    style = T.bodyM.copy(fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
                    color = D.ink,
                    modifier = Modifier.fillMaxWidth(),
                    minSize = 10f,
                    align = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    spec.label,
                    style = T.cap.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = D.ink3,
                    maxLines = 1
                )
            }
        }
    }
}

/** 2×2 四宫格迷你指标：两列两行，格子居中排图标、数值与标签。 */
@Composable
fun MiniGrid(
    items: List<MiniSpec>,
    modifier: Modifier = Modifier,
    tint: Color = D.accent,
    onDark: Boolean = false
) {
    val valueColor = if (onDark) D.onStage else D.ink
    val subColor = if (onDark) D.onStage2 else D.ink3
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { m ->
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier
                                .size(21.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (onDark) D.onStage.copy(alpha = 0.10f) else D.accentSoft),
                            contentAlignment = Alignment.Center
                        ) { VIcon(m.icon, 14, if (onDark) D.accent else tint) }
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                m.value,
                                style = T.capM.copy(fontSize = 13.5.sp, lineHeight = 17.sp, letterSpacing = (-0.3).sp),
                                color = valueColor,
                                maxLines = 1
                            )
                            if (m.unit.isNotEmpty()) {
                                Text(
                                    m.unit,
                                    style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                                    color = subColor,
                                    modifier = Modifier.padding(bottom = 1.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(1.dp))
                        FitText(
                            m.label,
                            style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.1.sp),
                            color = subColor,
                            modifier = Modifier.fillMaxWidth(),
                            minSize = 7.5f,
                            align = TextAlign.Center
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

data class StripSpec(val icon: Int, val text: String, val ok: Boolean)

/** 状态条：四个药丸胶囊横排，正常态为浮起的白胶囊，异常态退到浅槽里。 */
@Composable
fun StatusStrip(items: List<StripSpec>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            val shape = RoundedCornerShape(50)
            Row(
                Modifier
                    .weight(1f)
                    .then(
                        if (D.isDark) Modifier
                        else Modifier.shadow(
                            7.dp,
                            shape,
                            clip = false,
                            ambientColor = D.softShade,
                            spotColor = D.softShade
                        )
                    )
                    .clip(shape)
                    .then(
                        if (item.ok) Modifier.background(Brush.verticalGradient(listOf(D.cardHi, D.cardLo)))
                        else Modifier.background(D.trackBg)
                    )
                    .then(if (D.isDark) Modifier.border(1.dp, D.line, shape) else Modifier)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VIcon(item.icon, 13, if (item.ok) D.accent else D.ink3)
                Spacer(Modifier.width(4.dp))
                FitText(
                    item.text,
                    style = T.micro.copy(fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.sp),
                    color = if (item.ok) D.ink2 else D.ink3,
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
            .height(64.dp)
            .clip(shape)
            .background(
                if (primary) Brush.verticalGradient(
                    listOf(D.accent, D.accent.copy(alpha = 0.87f))
                ) else Brush.verticalGradient(listOf(D.cardTop, D.cardBottom))
            )
            .border(1.dp, if (primary) Color.Transparent else if (D.isDark) D.line else Color(0x0A000000), shape)
            .pressable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            FitText(title, style = T.h2.copy(fontSize = 14.sp), color = if (primary) D.onAccent else D.ink, minSize = 12f)
            Spacer(Modifier.height(2.dp))
            FitText(
                sub,
                style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.2.sp),
                color = if (primary) D.onAccent.copy(alpha = 0.72f) else D.ink3,
                minSize = 8f
            )
        }
        Box(
            Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (primary) D.onAccent.copy(alpha = 0.16f) else D.accentSoft),
            contentAlignment = Alignment.Center
        ) { VIcon(icon, 15, if (primary) D.onAccent else D.accent) }
    }
}

/** 设置行：左侧图标+标题，右侧自定义尾巴。 */
@Composable
fun VRow(
    title: String,
    icon: Int? = null,
    first: Boolean = false,
    sub: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit
) {
    Column(modifier.fillMaxWidth()) {
        if (!first) {
            Box(
                Modifier.fillMaxWidth()
                    .padding(start = if (icon != null) 24.dp else 0.dp)
                    .height(1.dp)
                    .background(D.line)
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                VIcon(icon, 15, D.ink2)
                Spacer(Modifier.width(9.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = T.capM.copy(fontSize = 13.sp, lineHeight = 18.sp), color = D.ink)
                if (sub != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(sub, style = T.cap.copy(fontSize = 11.sp, lineHeight = 15.sp), color = D.ink3)
                }
            }
            Spacer(Modifier.width(10.dp))
            trailing()
        }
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
fun TireCard(
    tires: List<Double>,
    modifier: Modifier = Modifier,
    title: String = "胎压",
    unitKpa: Boolean = false,
    alarm: Boolean = false
) {
    val vals = (0..3).map { i -> tires.getOrNull(i)?.takeIf { it > 0.0 } }
    val bad = alarm || vals.any { it != null && (it < 2.2 || it > 3.0) }
    SoftCard(pad = 14, modifier = modifier) {
        CardHead(
            title = title,
            trailing = when {
                alarm -> "胎压报警"
                vals.all { it == null } -> "读取中"
                bad -> "需注意"
                else -> if (unitKpa) "kPa · 正常" else "正常"
            },            accent = !bad,
            trailingColor = if (bad) D.warn else null,
            big = true
        )
        Row(
            Modifier.fillMaxWidth().weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                TireCell("左前", vals[0], unitKpa = unitKpa)
                Spacer(Modifier.height(9.dp))
                TireCell("左后", vals[2], unitKpa = unitKpa)
            }
            CarTop(vals)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                TireCell("右前", vals[1], end = true, unitKpa = unitKpa)
                Spacer(Modifier.height(9.dp))
                TireCell("右后", vals[3], end = true, unitKpa = unitKpa)
            }
        }
    }
}

@Composable
private fun TireCell(label: String, v: Double?, end: Boolean = false, unitKpa: Boolean = false) {
    val ok = v == null || (v >= 2.2 && v <= 3.0)
    Column(horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Text(label, style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp), color = D.ink3)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (v == null) "—" else if (unitKpa) "${(v * 100.0).toInt()}" else String.format(Locale.CHINA, "%.1f", v),
                style = T.display.copy(fontSize = if (unitKpa) 16.sp else 18.sp, lineHeight = 22.sp, letterSpacing = (-0.8).sp),
                color = if (ok) D.ink else D.warn,
                maxLines = 1
            )
            Text(
                if (unitKpa) "kPa" else "bar",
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
            .size(width = 36.dp, height = 74.dp)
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

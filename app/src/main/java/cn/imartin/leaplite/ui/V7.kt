package cn.imartin.leaplite.ui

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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.shadow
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

/**
 * 全站唯一的页标题区：主标题、副标题及可选的辅助操作。
 * 标题页、Tab 页都用它，切页时文字基线才一致；右侧可挂一个小操作。
 * icon 给带图标的页（空调页等）；note 放副标下面的第三条（如 StaleLine）。
 * 字号统一取 T.pageTitle / T.pageSub，别处不要再手写 18sp 标题。
 */
@Composable
fun PageHead(
    title: String,
    sub: String? = null,
    icon: Int? = null,
    iconTint: Color? = null,
    note: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        if (icon != null) {
            VIcon(icon, 27, iconTint ?: D.ink3)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            FitText(
                title,
                style = T.pageTitle,
                color = D.ink,
                modifier = Modifier.fillMaxWidth(),
                minSize = 13f
            )
            if (sub != null) {
                Spacer(Modifier.height(3.dp))
                FitText(
                    sub,
                    style = T.pageSub,
                    color = D.ink3,
                    modifier = Modifier.fillMaxWidth(),
                    minSize = 8.5f
                )
            }
            if (note != null) note()
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
    Spacer(Modifier.height(10.dp))
}

/**
 * 分区标签：一行灰字，把长页面的卡片切成 2–4 组。
 * 只有字：无底色、无描边、无图标，纯靠字号和留白分层。
 */
@Composable
fun Section(label: String) {
    Text(
        label,
        style = T.micro.copy(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.2.sp,
            fontWeight = FontWeight.Medium
        ),
        color = D.ink3,
        modifier = Modifier.padding(start = 2.dp, top = 11.dp, bottom = 6.dp)
    )
}

/** 首页渐变和普通卡片共用轮廓，背景由各自绘制。 */
internal fun Modifier.cardFrame(): Modifier {
    val shape = RoundedCornerShape(D.r)
    return shadow(2.dp, shape, ambientColor = D.shadowSoft, spotColor = D.shadowSoft)
        .border(0.5.dp, D.line.copy(alpha = if (D.isDark) 1f else 0.65f), shape)
}

@Composable
fun VCard(
    modifier: Modifier = Modifier,
    pad: Int = 12,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier.fillMaxWidth().cardFrame().background(D.card)
            .padding(horizontal = pad.dp, vertical = minOf(pad, 9).dp),
        content = content
    )
}

/**
 * 全站唯一的卡片标题：15sp 半粗 + 右侧可选“查看更多 ›”，可选左侧小图标与下方说明。
 * 之前的 HomeTitle 已合并到这里。
 */
@Composable
fun CardHead(
    title: String,
    trailing: String? = null,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
    icon: Int? = null,
    note: String? = null,
    trailingColor: Color? = null
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = if (note == null) 4.dp else 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (accent) D.accentSoft else D.bg),
                    contentAlignment = Alignment.Center
                ) { VIcon(icon, 13, if (accent) D.accent else D.ink2) }
                Spacer(Modifier.width(8.dp))
            }
            FitText(
                title,
                style = T.h2.copy(fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold),
                color = D.ink,
                modifier = Modifier.weight(1f),
                minSize = 13f
            )
            if (trailing != null) {
                Text(
                    trailing,
                    style = T.capM,
                    color = trailingColor ?: (if (accent) D.accent else D.ink3),
                    modifier = Modifier.then(if (onClick != null) Modifier.pressable(onClick = onClick).padding(vertical = 6.dp) else Modifier).padding(start = 8.dp),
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
 * 温度环只显示设定值，空调开关由独立按钮控制。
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
    // 气泡是浮在卡片上的小卡：底、描边、文字全取当前令牌，明暗和六套配色都自动对齐
    val tipShape = RoundedCornerShape(14.dp)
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
                                .shadow(8.dp, tipShape, ambientColor = D.shadowSpot, spotColor = D.shadowSpot)
                                .clip(tipShape)
                                .background(D.card)
                                .border(1.dp, D.line, tipShape)
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            labels.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { title ->
                                Text(
                                    title,
                                    color = D.ink3,
                                    fontSize = 9.5.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 1
                                )
                            }
                            Text(
                                formatBarValue(v, valueDecimals, valueSuffix),
                                color = D.ink,
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            supportText?.invoke(i)?.takeIf { it.isNotBlank() }?.let { extra ->
                                Text(
                                    extra,
                                    color = D.ink3,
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
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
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
                        .size(21.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(D.bg),
                    contentAlignment = Alignment.Center
                ) { VIcon(spec.icon, 13, tint) }
                Spacer(Modifier.height(4.dp))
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
    Row(
        modifier
            .heightIn(min = 54.dp)
            .then(if (primary) Modifier.clip(RoundedCornerShape(D.r)) else Modifier.cardFrame())
            .background(if (primary) D.accent else D.card)
            .pressable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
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
                .clip(RoundedCornerShape(12.dp))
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
            Modifier.fillMaxWidth().padding(vertical = 7.dp),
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

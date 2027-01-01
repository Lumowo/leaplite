package cn.imartin.leaplite.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** 四轮胎压：左右两列数值 + 中间俯视车身图，轮子颜色跟着压力走。 */
@Composable
fun TireCard(
    tires: List<Double?>,
    modifier: Modifier = Modifier,
    unitKpa: Boolean = false,
    alarm: Boolean = false,
    compact: Boolean = false
) {
    val values = List(4) { tires.getOrNull(it) }
    val bad = alarm || values.any { it != null && it !in 2.2..3.0 }
    val summary = when {
        alarm -> "报警"
        bad -> "需注意"
        values.all { it == null } -> "暂无数据"
        null in values -> "部分缺失"
        else -> "正常"
    }
    val unit = if (unitKpa) "kPa" else "bar"
    VCard(modifier, pad = if (compact) 8 else 12) {
        Row(Modifier.fillMaxWidth().heightIn(min = 29.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("胎压", style = T.title.copy(fontWeight = FontWeight.SemiBold), color = D.ink)
            Spacer(Modifier.width(4.dp))
            FitText(
                summary, T.capM, when {
                    alarm -> D.danger
                    bad -> D.warn
                    null in values -> D.ink3
                    // 正常态跟主题色走：全站只有"主题色 + 琥珀警示 + 红报警"三种颜色
                    else -> D.accent
                }, Modifier.weight(1f), minSize = 9f, align = TextAlign.End
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TireCell("左前", values[0], unitKpa)
                Spacer(Modifier.height(8.dp))
                TireCell("左后", values[2], unitKpa)
            }
            CarTop(values, compact)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                TireCell("右前", values[1], unitKpa, end = true)
                Spacer(Modifier.height(8.dp))
                TireCell("右后", values[3], unitKpa, end = true)
            }
        }
        Text(unit, style = T.cap, color = D.ink3, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun TireCell(label: String, v: Double?, unitKpa: Boolean, end: Boolean = false) {
    val value = when {
        v == null -> "—"
        unitKpa -> (v * 100.0).roundToInt().toString()
        else -> n1(v)
    }
    val align = if (end) TextAlign.End else TextAlign.Start
    Column(horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        FitText(label, T.cap, D.ink3, Modifier.fillMaxWidth(), minSize = 9f, align = align)
        FitText(
            value, T.num, if (v != null && v !in 2.2..3.0) D.warn else D.ink,
            Modifier.fillMaxWidth(), minSize = 10f, align = align
        )
    }
}

/** 俯视车身示意：车身 + 前后风挡 + 四个轮子，轮子按胎压上色。 */
@Composable
private fun CarTop(vals: List<Double?>, compact: Boolean) {
    Canvas(
        Modifier
            .padding(horizontal = if (compact) 2.dp else 4.dp)
            .size(width = if (compact) 28.dp else 36.dp, height = 74.dp)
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

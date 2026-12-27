package cn.imartin.leaplite.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.lineSeries
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import cn.imartin.leaplite.R
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * 首页玻璃材质层：只被首页使用。
 *
 * 思路：先铺一层会缓慢呼吸的背景色晕（[HomeBackdrop]，同时登记成 Haze 的模糊来源），
 * 再由 [GlassCard] 把背后的色晕真实模糊掉——这样卡片会“透出”底下的光，
 * 而不是靠渐变假装有厚度。所有组件的内外尺寸、间距与原 SoftCard 一致，布局不动。
 */

/** 首页专用的 Haze 状态：背后色晕与玻璃卡共享同一个状态。 */
@Composable
fun rememberHomeHaze(): HazeState = rememberHazeState()

/**
 * 首页整体容器：底层色晕 + 上层滚动内容。
 * 内容仍然由原来的 Screen 承载，这里只多垫了一层背景，不改任何布局参数。
 */
@Composable
fun HomeShell(haze: HazeState, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        HomeBackdrop(haze, Modifier.matchParentSize())
        content()
    }
}

/** 背景色晕：一团偏墨绿的光 + 一团极淡暖光，20 秒一轮来回漂移。 */
@Composable
fun HomeBackdrop(haze: HazeState, modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "backdrop")
    val phase by tr.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(20_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "phase"
    )
    val coolAlpha = if (D.isDark) 0.30f else 0.17f
    val warmAlpha = if (D.isDark) 0.16f else 0.10f
    Box(modifier.background(D.bg).hazeSource(haze)) {
        // 左上：主光。漂移幅度很小，只在卡片边缘能感觉到变化，不抢内容
        Box(
            Modifier
                .fillMaxWidth(0.95f)
                .height(330.dp)
                .offset(y = (-130).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(D.accent.copy(alpha = coolAlpha), Color.Transparent),
                        center = Offset(140f + phase * 70f, 120f),
                        radius = 640f
                    )
                )
        )
        // 右下：一点暖色，避免整页发青
        Box(
            Modifier
                .fillMaxWidth(0.75f)
                .height(300.dp)
                .align(Alignment.BottomEnd)
                .background(
                    Brush.radialGradient(
                        colors = listOf(D.warn.copy(alpha = warmAlpha), Color.Transparent),
                        center = Offset(180f, 150f + phase * 50f),
                        radius = 560f
                    )
                )
        )
    }
}

/**
 * 玻璃卡：尺寸、圆角、内边距与 [SoftCard] 完全一致。
 * 差别只在表面材质——用 Haze 模糊身后色晕，再叠一层极淡的渐变描边收边。
 */
@Composable
fun GlassCard(
    haze: HazeState,
    modifier: Modifier = Modifier,
    pad: Int = 18,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(D.rHome)
    val style = remember(D.isDark) { glassStyle(D.isDark) }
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
            .hazeBlur(input = HazeInput.Backdrop(haze), style = style)
            .border(
                1.dp,
                Brush.linearGradient(
                    0f to D.accent.copy(alpha = if (D.isDark) 0.34f else 0.20f),
                    0.55f to Color.Transparent,
                    1f to D.accent.copy(alpha = if (D.isDark) 0.10f else 0.05f)
                ),
                shape
            )
            .padding(pad.dp)
    ) { content() }
}

/**
 * 玻璃卡的模糊配方。
 * Android 12 以上是真模糊；12 以下 Haze 自动退化成半透明底（fallbackColorEffect），不会糊成一片。
 */
private fun glassStyle(dark: Boolean): HazeBlurStyle = HazeBlurStyle {
    blurRadius(if (dark) 26.dp else 20.dp)
    backgroundColor(if (dark) Color(0xD9141B19) else Color(0xC2FFFFFF))
    noiseFactor(if (dark) 0.03f else 0.02f)
    colorEffects(
        listOf(
            HazeColorEffect.tint(if (dark) Color(0x142BD4B7) else Color(0x0F0F766E))
        )
    )
    fallbackColorEffect(HazeColorEffect.tint(if (dark) Color(0xEE141B19) else Color(0xF0FFFFFF)))
}

/** 未锁车时在锁图标外面呼吸一圈的动效，尺寸与图标盒一致，不改变布局。 */
@Composable
fun PulseRing(modifier: Modifier = Modifier) {
    val comp by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.pulse_ring))
    LottieAnimation(
        composition = comp,
        iterations = LottieConstants.IterateForever,
        modifier = modifier
    )
}

/**
 * 近 7 天趋势（Vico 版本）：平滑折线 + 面积渐变，无坐标轴、无网格，
 * 保持原来 88dp 的高度和"纯装饰性迷你图"的气质。
 * 点数不足两个时不画（与原逻辑一致）。
 */
@Composable
fun HomeTrendChart(values: List<Float>, modifier: Modifier = Modifier) {
    if (values.size < 2) return
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(values) {
        producer.runTransaction {
            lineSeries {
                series(values.indices.map { it.toFloat() }, values)
            }
        }
    }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(
                lineProvider = LineCartesianLayer.LineProvider.series(
                    LineCartesianLayer.rememberLine(
                        fill = LineCartesianLayer.LineFill.single(Fill(D.accent)),
                        areaFill = LineCartesianLayer.AreaFill.single(
                            Fill(D.accent.copy(alpha = 0.14f))
                        )
                    )
                )
            )
        ),
        modelProducer = producer,
        modifier = modifier
    )
}

package cn.imartin.leaplite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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

/**
 * 首页动效与图表：只被首页使用。
 *
 * 这里不放表面材质（卡片仍是 V7 的 SoftCard），只放两样“会动/会变形”的东西：
 * 充电时的呼吸脉冲、以及比折线更顺滑的趋势曲线。
 */

/** 充电时在车侧线稿外面呼吸一圈，尺寸由调用方给定（50dp），不改变布局。 */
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
 * 近 7 天趋势：平滑折线 + 面积渐变，无坐标轴、无网格。
 * 高度仍由调用方传 88dp，点位不足两个时不画（与原 SparkArea 行为一致）。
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

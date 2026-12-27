package cn.imartin.leaplite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.lineSeries
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill

/**
 * 近 7 天趋势：一根平滑的细线，不铺面积渐变、不画坐标轴和网格。
 * 朴素取向——曲线只负责把趋势说清楚，不做视觉装饰。高度由调用方给 88dp。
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
                        fill = LineCartesianLayer.LineFill.single(Fill(D.accent))
                    )
                )
            )
        ),
        modelProducer = producer,
        modifier = modifier
    )
}

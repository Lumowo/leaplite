package cn.imartin.leaplite.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.vm.Ui

internal val Ui.vehicleName: String
    get() = carAlias.ifBlank { currentVehicle?.let { "零跑 ${capabilities.model.code}" } ?: "我的车辆" }

internal val CarState?.lockText: String
    get() = when (this?.locked) {
        true -> "已锁车"
        false -> "未锁车"
        null -> "车锁未知"
    }

internal val CarState?.climateText: String
    get() = when {
        this?.acOn == true -> "运行中"
        this?.raw?.containsKey("1938") == true -> "已关闭"
        else -> "状态未知"
    }

internal val CarState?.chargeText: String
    get() = when {
        this?.charging == true -> "充电中"
        this?.chargeConn == null -> "充电未知"
        chargeConn in 1..4 -> "已插枪"
        else -> "未插枪"
    }

internal val CarState?.windowText: String
    get() = when {
        this == null -> "车窗未知"
        windowCount == 0 -> "车窗已关"
        windowCount != null -> "${windowsOpen} 扇未关"
        windowsOpen > 0 -> "车窗未关"
        else -> "车窗未知"
    }

@Composable
internal fun VehicleHeader(st: Ui, onLocation: () -> Unit) {
    val now = rememberNow()
    val collected = st.state?.collectTime ?: 0L
    val cached = collected > 0 && now - collected > 15 * 60_000L
    val stale = st.updatedAt > 0 && now - st.updatedAt > 3 * 60_000L
    val subtitle = when {
        cached -> "缓存车况 · ${agoText(now - collected)}采集"
        stale -> "${agoText(now - st.updatedAt)}更新 · 下拉刷新"
        st.updatedAt > 0 -> "车况更新于 ${hhmm(st.updatedAt)}"
        st.loading -> "正在同步车况…"
        else -> "暂无车况 · 下拉刷新"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            FitText(st.vehicleName, T.pageTitle, D.ink, minSize = 17f)
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val dot = when {
                    stale || cached -> D.warn
                    st.updatedAt > 0 && st.state != null -> D.accent
                    else -> D.ink3
                }
                Spacer(Modifier.size(6.dp).background(dot, CircleShape))
                Spacer(Modifier.width(5.dp))
                Text(subtitle, style = T.pageSub, color = if (stale || cached) D.warn else D.ink3)
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(D.card)
                .border(1.dp, D.line, CircleShape)
                .semantics { contentDescription = "车辆位置" }
                .pressable(onClick = onLocation),
            contentAlignment = Alignment.Center
        ) { VIcon(R.drawable.ic_v_pin, 21, D.accent) }
    }
}

/** 首页和登录页共用项目内的车身矢量图。 */
@Composable
internal fun CarIllustration(modifier: Modifier, tint: Color = D.onStage) {
    Image(
        painter = painterResource(R.drawable.ic_car_quarter),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.aspectRatio(700f / 354f)
    )
}

@Composable
internal fun VehiclePanel(content: @Composable ColumnScope.() -> Unit) {
    val light = lerp(D.stage, D.onStage, if (D.isDark) 0.09f else 0.13f)
    val edge = lerp(light, D.accent, if (D.palette == Palettes.DEFAULT) 0f else 0.20f)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(D.r))
            .background(Brush.horizontalGradient(listOf(D.stage, edge)))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        content = content
    )
}

@Composable
internal fun VehicleSummary(st: Ui) {
    val car = st.state
    val switchable = st.capabilities.hasFuelTank && car?.totalRange != null
    var total by rememberSaveable(st.activeVin) { mutableStateOf(false) }
    val range = if (switchable && total) car.totalRange else car?.range
    val label = when {
        switchable && total -> "综合续航"
        st.capabilities.hasFuelTank -> "纯电续航"
        st.preferDynamicRange && car?.raw?.containsKey("3260") == true -> "动态续航"
        else -> "表显续航"
    }
    val edge = lerp(D.card, D.accent, if (D.isDark) 0.09f else 0.045f)
    Column(
        Modifier.fillMaxWidth().cardFrame()
            .background(Brush.linearGradient(listOf(D.card, D.card, edge)))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(Modifier.weight(0.43f)) {
                Column(
                    if (switchable) Modifier.semantics { contentDescription = "切换纯电和综合续航" }
                        .pressable { total = !total }
                    else Modifier
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = T.capM, color = D.ink3)
                        if (switchable) {
                            Spacer(Modifier.width(5.dp))
                            VIcon(R.drawable.ic_v_refresh, 14, D.ink)
                        }
                    }
                    Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        FitText(
                            n0(range), T.display.copy(fontWeight = FontWeight.SemiBold),
                            D.ink, Modifier.weight(1f, fill = false).alignByBaseline(), minSize = 18f
                        )
                        Text("km", style = T.bodyM, color = D.ink3, modifier = Modifier.padding(start = 4.dp).alignByBaseline())
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    Modifier.widthIn(max = 132.dp).semantics(mergeDescendants = true) {
                        contentDescription = "电池电量 ${n0(car?.soc)}%"
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VIcon(R.drawable.ic_v_battery, 16, D.ink3)
                    Spacer(Modifier.width(5.dp))
                    Box(Modifier.weight(1f)) { BatteryBar(car?.soc) }
                    Spacer(Modifier.width(6.dp))
                    Text("${n0(car?.soc)}%", style = T.capM, color = D.ink)
                }
            }
            CarIllustration(Modifier.weight(0.57f), tint = lerp(D.ink, D.accent, 0.16f))
        }
        Gap(8)
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(D.line))
        Gap(8)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Status(R.drawable.ic_v_window, car.windowText, (car?.windowsOpen ?: 0) > 0)
            Status(R.drawable.ic_v_bolt, car.chargeText)
            Status(R.drawable.ic_v_park, when (car?.epb) {
                true -> "已驻车"
                false -> "未驻车"
                null -> "驻车未知"
            })
        }
    }
}

@Composable
internal fun BatteryBar(soc: Double?, height: Int = 6) {
    val ratio = ((soc ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
    // 电量进度是"有多少电"的读数，跟着主题强调色走；只有掉到 20% 以下才转警示色
    Box(Modifier.fillMaxWidth().height(height.dp).clip(CircleShape).background(D.line)) {
        Spacer(Modifier.fillMaxWidth(ratio).fillMaxHeight().background(if (ratio <= 0.2f) D.warn else D.accent, CircleShape))
    }
}

@Composable
private fun RowScope.Status(icon: Int, label: String, warning: Boolean = false) {
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        VIcon(icon, 15, if (warning) D.warn else D.ink3)
        Spacer(Modifier.width(5.dp))
        FitText(label, T.capM, if (warning) D.warn else D.ink, minSize = 10f)
    }
}

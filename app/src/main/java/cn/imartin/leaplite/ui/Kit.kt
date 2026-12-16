package cn.imartin.leaplite.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.isUnspecified
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 会自己走的"现在"。
 *
 * 页面里凡是要说"3 分钟前""数据 11:26 未刷新"的地方，以前都是在组合那一刻取一次
 * `System.currentTimeMillis()`，人只要不动屏幕，这个值就停在打开页面那一刻：
 * 摆一下午，界面还是"更新 11:26 · 未刷新"，看着像刚读过。
 *
 * 这里每 20 秒推一个新值，读到它的 composable 自己重组，相对时间才会走。
 * 只在用得着的地方调用，页面销毁计时就停。
 */
@Composable
fun rememberNow(periodMs: Long = 20_000L): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(periodMs)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/**
 * "多久以前"：一串时间只写到分钟就够，别让人拿 11:26 自己算。
 * 首页、记录页、小组件说的是同一套话，读数才对得上。
 */
fun agoText(ms: Long): String = when {
    ms < 60_000L -> "刚刚"
    ms < 3_600_000L -> "${ms / 60_000L} 分钟前"
    ms < 86_400_000L -> "${ms / 3_600_000L} 小时前"
    else -> "${ms / 86_400_000L} 天前"
}

/**
 * 页面骨架：整页滚动 + 末尾留出悬浮胶囊的高度。
 * 传了 onRefresh 的页面（现在只有首页）可以下拉刷新：拉到 80px 松手就调一次，
 * 顶部浮一条小提示，不占布局、不推内容。
 */
@Composable
fun Screen(
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = rememberScrollState()
    var pull by remember { mutableStateOf(0f) }
    val trigger = 80f
    val conn = remember(onRefresh, refreshing) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (onRefresh == null || refreshing) return Offset.Zero
                // 已经在顶部还往下拉：把这段手势收下来当作下拉量
                if (available.y > 0f && scroll.value == 0) {
                    pull = (pull + available.y * 0.5f).coerceAtMost(160f)
                    return Offset(0f, available.y)
                }
                if (available.y < 0f && pull > 0f) {
                    pull = (pull + available.y * 0.8f).coerceAtLeast(0f)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val fire = onRefresh != null && !refreshing && pull >= trigger
                pull = 0f
                if (fire) onRefresh?.invoke()
                return Velocity.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .nestedScroll(conn)
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp)
        ) {
            content()
            // 内容一路铺到屏幕最底：只在滚动末尾留出悬浮胶囊的高度，最后一行不会被压住
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            )
        }
        if (onRefresh != null && (pull > 0f || refreshing)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 8.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(13.dp))
                        .background(D.card)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        when {
                            refreshing -> "正在刷新…"
                            pull >= trigger -> "松开刷新"
                            else -> "下拉刷新"
                        },
                        style = T.cap,
                        color = if (refreshing || pull >= trigger) D.accent else D.ink3
                    )
                }
            }
        }
    }
}

@Composable
fun Gap(h: Int = 12) {
    Spacer(Modifier.height(h.dp))
}

/**
 * 单行自适应文字：给的宽度放不下就逐级缩字号，不换行、不截断。
 * 用在"一行里字很多"的地方——设置行标题、四格指标标签、快捷块文字、卡片标题。
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    minSize: Float = 8f,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val maxW = constraints.maxWidth
        val start = if (style.fontSize.isUnspecified) 13f else style.fontSize.value
        val fitted = remember(text, maxW, start, minSize, maxLines) {
            if (maxW <= 0) start
            else {
                var s = start
                while (s > minSize) {
                    val one = measurer.measure(
                        AnnotatedString(text),
                        style.copy(fontSize = s.sp),
                        maxLines = maxLines,
                        softWrap = false
                    )
                    if (one.size.width <= maxW) return@remember s
                    s -= 0.5f
                }
                minSize
            }
        }
        Text(
            text,
            style = style.copy(fontSize = fitted.sp),
            color = color,
            maxLines = maxLines,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = align,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 统一按下反馈：轻微缩放 + 无涟漪。
 * 晨雾这一套是静态、克制的，Material 的大涟漪会显得脏。
 */
@Composable
fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    // 按下反馈要看得见：缩一点 + 压暗一点，点哪儿都有回应
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = tween(110),
        label = "press"
    )
    val dim by animateFloatAsState(
        targetValue = if (pressed) 0.72f else 1f,
        animationSpec = tween(110),
        label = "pressDim"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = dim
        }
        .clickable(
            interactionSource = src,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    pad: Int = 18,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(D.r)
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (dark) Modifier
                else Modifier.shadow(
                    elevation = 12.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = D.shadowSoft,
                    spotColor = D.shadowSpot
                )
            )
            .clip(shape)
            .background(if (dark) D.stage else D.card)
            .then(if (D.isDark) Modifier.border(1.dp, D.hairline, shape) else Modifier)
            .padding(pad.dp)
    ) { content() }
}

@Composable
fun SectionTitle(t: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            t,
            style = T.capM,
            color = D.ink3,
            modifier = Modifier.weight(1f)
        )
        if (action != null && onAction != null) {
            Text(action, style = T.capM, color = D.accent, modifier = Modifier.clickable { onAction() })
        }
    }
}

/**
 * 车控开关：点下去立刻变，云端回读到目标值后再交出控制权。
 *
 * 为什么需要它：车控指令是异步的，云端车况有几十秒延迟，如果只读服务端状态，
 * 就会出现「提示已开启，但开关还停在关」的错觉。这里先乐观置位，等 refresh 把
 * 真实状态读回来（和本地临时态一致）就撤掉临时态；12 秒还没对上就回落到服务端。
 *
 * trusted = false 用于云端没有对应信号量的功能（电池预热），此时本地状态即真相。
 */
@Composable
fun CarToggle(
    key: String,
    checked: Boolean,
    enabled: Boolean = true,
    trusted: Boolean = true,
    onSet: (Boolean) -> Unit
) {
    var pending by remember(key) { mutableStateOf<Boolean?>(null) }
    var at by remember(key) { mutableStateOf(0L) }

    LaunchedEffect(key, checked) {
        if (pending != null && checked == pending) pending = null
    }
    LaunchedEffect(key, at) {
        if (trusted && pending != null) {
            delay(12_000)
            pending = null
        }
    }

    PillToggle(checked = pending ?: checked, enabled = enabled) {
        pending = it
        at = System.currentTimeMillis()
        onSet(it)
    }
}

@Composable
fun PillToggle(checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val track by animateColorAsState(
        targetValue = when {
            !enabled -> D.line
            checked -> D.accent
            else -> D.line
        },
        animationSpec = tween(160),
        label = "track"
    )
    val knob by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(160),
        label = "knob"
    )
    Box(
        Modifier
            .width(46.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(track)
            .pressable(enabled) { onChange(!checked) }
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .graphicsLayer { translationX = knob * 18.dp.toPx() }
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun Seg(items: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(D.bg)
            .padding(4.dp)
    ) {
        items.forEachIndexed { i, s ->
            val on = i == selected
            val fg by animateColorAsState(
                targetValue = if (on) D.ink else D.ink2,
                animationSpec = tween(150),
                label = "segFg"
            )
            Box(
                Modifier
                    .weight(1f)
                    .then(
                        if (on) Modifier.shadow(
                            3.dp,
                            RoundedCornerShape(10.dp),
                            clip = false,
                            ambientColor = D.shadowSoft,
                            spotColor = D.shadowSoft
                        ) else Modifier
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) D.card else Color.Transparent)
                    .pressable { onSelect(i) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    s,
                    style = if (on) T.capM else T.cap,
                    color = fg,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun Btn(text: String, primary: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(D.rIn)
    Box(
        Modifier
            .fillMaxWidth()
            .then(
                if (primary && enabled) Modifier.shadow(
                    10.dp,
                    shape,
                    clip = false,
                    ambientColor = D.accent.copy(alpha = 0.14f),
                    spotColor = D.accent.copy(alpha = 0.22f)
                ) else Modifier
            )
            .clip(shape)
            .background(
                when {
                    !enabled -> D.bg
                    primary -> D.accent
                    else -> D.card
                }
            )
            .then(
                if (!primary && enabled) Modifier.border(1.dp, D.line, shape) else Modifier
            )
            .pressable(enabled) { onClick() }
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = T.bodyM,
            color = when {
                !enabled -> D.ink3
                primary -> D.onAccent
                else -> D.ink
            }
        )
    }
}

@Composable
fun Bar(ratio: Float, tint: Color = D.accent, track: Color = D.line, height: Int = 6) {
    val r = ratio.coerceIn(0f, 1f).coerceAtLeast(0.002f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(CircleShape)
            .background(track)
    ) {
        Box(
            Modifier
                .fillMaxWidth(r)
                .height(height.dp)
                .clip(CircleShape)
                .background(tint)
        )
    }
}

@Composable
fun Chip(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (active) D.accent else D.card)
            .then(if (active) Modifier else Modifier.border(1.dp, D.line, CircleShape))
            .pressable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, style = T.capM, color = if (active) D.onAccent else D.ink2)
    }
}

@Composable
fun EmptyHint(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
        Text(text, style = T.cap, color = D.ink3)
    }
}

/**
 * 轻量确认弹窗：标题 + 说明 + 取消 / 确认两个按钮。
 * 用在发出去就可能收不回来的指令前（电池预热这类），先讲清楚代价再让用户点。
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    okText: String,
    cancelText: String = "取消",
    onOk: () -> Unit,
    onCancel: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(24.dp, shape, clip = false, ambientColor = D.shadowSoft, spotColor = D.shadowSpot)
                .clip(shape)
                .background(D.card)
                .border(1.dp, D.line, shape)
                .padding(20.dp)
        ) {
            Text(title, style = T.h2, color = D.ink)
            Spacer(Modifier.height(10.dp))
            Text(body, style = T.body, color = D.ink2)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Btn(cancelText, primary = false) { onCancel() } }
                Box(Modifier.weight(1f)) { Btn(okText, primary = true) { onOk() } }
            }
        }
    }
}


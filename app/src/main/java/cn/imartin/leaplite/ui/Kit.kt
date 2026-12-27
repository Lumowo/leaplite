package cn.imartin.leaplite.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
 *
 * 传了 onRefresh 的页面支持下拉刷新，动效参照常见信息流：跟手阻尼下拉，
 * 拉到阈值时进度环合拢并给一次轻震动，松手吸附在顶部转圈，读完回弹收起，全程不出现文字。
 * 不是下拉触发的读取（首次进入、点底部标签重读）在顶部显示同一个黑圈，且不推挤内容。
 * 已有旧数据的后台静默重读不要把 refreshing 传成 true，界面就完全不被打断。
 */
@Composable
fun Screen(
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val triggerPx = with(density) { 64.dp.toPx() }
    val holdPx = with(density) { 42.dp.toPx() }
    val maxPullPx = with(density) { 110.dp.toPx() }
    val hiddenY = with(density) { 40.dp.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // 这次刷新是否由下拉手势触发：触发后指示器吸附住，等 refreshing 落回 false 再收起
    var fired by remember { mutableStateOf(false) }
    // LaunchedEffect(fired) 不能直接捕获 refreshing 参数：效果不重启时读到的是首帧的旧值，
    // 刷新结束也收不到 false，圈会一直转。用 rememberUpdatedState 始终读最新值。
    val refreshingNow by rememberUpdatedState(refreshing)
    val haptic = LocalHapticFeedback.current
    val settle = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)

    LaunchedEffect(fired) {
        if (!fired) return@LaunchedEffect
        // 状态翻转有一帧延迟：先等刷新真正开始；一直没开始（比如被「指令在路上」拦下）就直接收回
        withTimeoutOrNull(500) {
            snapshotFlow { refreshingNow }.first { it }
        }
        // 等刷新结束；再加 30s 兜底，云端真挂了也不能让圈无限转
        withTimeoutOrNull(30_000) {
            snapshotFlow { refreshingNow }.first { !it }
        }
        offset.animateTo(0f, settle)
        fired = false
    }

    val conn = remember(onRefresh) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (onRefresh == null || fired) return Offset.Zero
                // 已在顶部还往下拉：在 pre-scroll 就把这段手势收下来当下拉量，
                // 避免被子级滚动容器或系统边缘光晕吃掉，导致拉不动
                if (scroll.value == 0 && available.y > 0f) {
                    val next = (offset.value + available.y * 0.5f).coerceAtMost(maxPullPx)
                    if (offset.value < triggerPx && next >= triggerPx) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    scope.launch { offset.snapTo(next) }
                    return Offset(0f, available.y)
                }
                // 已有下拉量时往上推：先把下拉收回去
                if (offset.value > 0f && available.y < 0f) {
                    val consume = (-available.y).coerceAtMost(offset.value)
                    scope.launch { offset.snapTo((offset.value - consume).coerceAtLeast(0f)) }
                    return Offset(0f, -consume)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (onRefresh == null || fired) return Offset.Zero
                // 兜底：子级滚动后仍有余量往上推时，继续收回下拉量
                if (offset.value > 0f && available.y < 0f) {
                    val next = (offset.value + available.y * 0.8f).coerceAtLeast(0f)
                    scope.launch { offset.snapTo(next) }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (onRefresh != null && !fired && offset.value >= triggerPx) {
                    fired = true
                    onRefresh.invoke()
                    offset.animateTo(holdPx, settle)
                } else if (!fired) {
                    offset.animateTo(0f, settle)
                }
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
                .graphicsLayer { translationY = offset.value }
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp)
        ) {
            content()
            // 内容一路铺到屏幕最底：只在滚动末尾留出悬浮胶囊的高度，最后一行不会被压住
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            )
        }

        when {
            // 下拉手势进行中，或下拉刷新还在跑：指示器跟着手指从顶部滑入，内容同步下移
            onRefresh != null && (offset.value > 1f || fired) -> {
                val frac = (offset.value / triggerPx).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .graphicsLayer {
                            translationY = offset.value - hiddenY
                            val s = 0.82f + 0.18f * frac
                            scaleX = s
                            scaleY = s
                            alpha = if (fired) 1f else frac
                        }
                ) {
                    PullSpinner(progress = if (fired || refreshing) null else frac)
                }
            }
            // 非下拉触发的读取（首次进页面、点底部标签重读）：同一个黑圈浮在顶部，不推内容
            refreshing -> {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    PullSpinner(progress = null)
                }
            }
        }
    }
}

/**
 * 顶部黑色小圆底 + 白色弧圈。
 * progress 为 0..1 时是跟手进度环；为 null 时是持续旋转的加载环。
 */
@Composable
private fun PullSpinner(progress: Float?) {
    val transition = rememberInfiniteTransition(label = "pullSpin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing)),
        label = "pullAngle"
    )
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(D.stage.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(16.dp)) {
            val stroke = Stroke(width = size.minDimension * 0.16f, cap = StrokeCap.Round)
            if (progress == null) {
                drawArc(
                    color = Color.White,
                    startAngle = angle,
                    sweepAngle = 100f,
                    useCenter = false,
                    style = stroke
                )
            } else {
                drawArc(
                    color = Color.White.copy(alpha = 0.25f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke
                )
                drawArc(
                    color = Color.White,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = stroke
                )
            }
        }
    }
}

@Composable
fun Gap(h: Int = 12) {
    val snapped = when {
        h <= 4 -> 4
        h <= 8 -> 8
        else -> ((h + 3) / 4) * 4
    }
    Spacer(Modifier.height(snapped.dp))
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
fun Modifier.pressable(dim: Boolean = true, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    // 按下反馈要看得见：缩一点；需要时再压暗（实心/带边按钮只缩，压暗会显脏、像失真）
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = tween(110),
        label = "press"
    )
    val dimAlpha by animateFloatAsState(
        targetValue = if (pressed && dim) 0.72f else 1f,
        animationSpec = tween(110),
        label = "pressDim"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = dimAlpha
        }
        .clickable(
            interactionSource = src,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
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
            .clip(RoundedCornerShape(12.dp))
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
                    .padding(vertical = 8.dp),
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
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    !enabled -> D.bg
                    primary -> D.accentSoft
                    else -> D.bg
                }
            )
            .pressable(enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = T.capM.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
            color = when {
                !enabled -> D.ink3
                primary -> D.accent
                else -> D.ink2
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
fun Chip(text: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (active) D.accentSoft else D.bg)
            .then(if (active) Modifier.border(1.dp, D.accent.copy(alpha = 0.28f), shape) else Modifier)
            .pressable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = T.capM.copy(fontSize = 12.sp, letterSpacing = 0.sp), color = if (active) D.accent else D.ink2, maxLines = 1)
    }
}

/** 一行居中灰字。只用于页脚署名这类附注，列表为空请用 EmptyState。 */
@Composable
fun EmptyHint(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.Center) {
        Text(text, style = T.cap, color = D.ink3)
    }
}

/**
 * 全站统一的空状态：一个线性小图 + 一句主文案 + 可选副文案 / 可选操作。
 * 朴素做法：不套卡、不加底色、不加动效，图与字都用现成灰阶；卡内使用传 compact = true。
 */
@Composable
fun EmptyState(
    text: String,
    sub: String? = null,
    icon: Int? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    compact: Boolean = false
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 14.dp else 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (icon != null) {
            VIcon(icon, size = 24, tint = D.ink3.copy(alpha = 0.75f))
            Spacer(Modifier.height(9.dp))
        }
        Text(
            text,
            style = T.cap.copy(fontSize = 13.sp),
            color = D.ink2,
            textAlign = TextAlign.Center
        )
        if (sub != null) {
            Spacer(Modifier.height(5.dp))
            Text(
                sub,
                style = T.micro.copy(fontSize = 11.sp, lineHeight = 16.sp),
                color = D.ink3,
                textAlign = TextAlign.Center
            )
        }
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .pressable(dim = false) { onAction() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(actionText, style = T.capM.copy(fontSize = 12.5.sp), color = D.accent)
            }
        }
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
            Spacer(Modifier.height(8.dp))
            Text(body, style = T.body, color = D.ink2)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Btn(cancelText, primary = false) { onCancel() } }
                Box(Modifier.weight(1f)) { Btn(okText, primary = true) { onOk() } }
            }
        }
    }
}

/* ---- 跨页面共用的小工具 ---- */

internal fun clipboardSafeCopy(ctx: android.content.Context, text: String) {
    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    cm?.setPrimaryClip(android.content.ClipData.newPlainText("每日耗电摘要", text))
}

@Composable
internal fun MiniStep(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (enabled) D.accentSoft else D.bg)
            .pressable(enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = T.capM.copy(fontSize = 15.sp), color = if (enabled) D.accent else D.ink3)
    }
}

/** 浅青柔和按钮（非突兀深绿实心）：用于本模块的主次操作。 */
@Composable
internal fun SoftAction(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (!enabled) D.bg else if (primary) D.accentSoft else D.card)
            .border(1.dp, if (enabled && !primary) D.line else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(12.dp))
            .pressable { if (enabled) onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = T.capM.copy(fontSize = 12.5.sp),
            color = if (!enabled) D.ink3 else if (primary) D.accent else D.ink
        )
    }
}

@Composable
internal fun SoftInfoBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(D.bg)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, style = T.micro.copy(fontSize = 10.sp), color = D.ink3)
        Spacer(Modifier.height(4.dp))
        Text(value, style = T.capM.copy(fontSize = 14.sp), color = D.ink)
    }
}

package cn.imartin.leaplite

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.imartin.leaplite.ui.AutomateScreen
import cn.imartin.leaplite.ui.ComfortScreen
import cn.imartin.leaplite.ui.ClimateScreen
import cn.imartin.leaplite.ui.D
import cn.imartin.leaplite.ui.DiagScreen
import cn.imartin.leaplite.ui.EnergyScreen
import cn.imartin.leaplite.ui.HomeScreen
import cn.imartin.leaplite.ui.LocationScreen
import cn.imartin.leaplite.ui.LoginScreen
import cn.imartin.leaplite.ui.MoreScreen
import cn.imartin.leaplite.ui.OpsScreen
import cn.imartin.leaplite.ui.RecordsScreen
import cn.imartin.leaplite.ui.RemindScreen
import cn.imartin.leaplite.ui.SafetyScreen
import cn.imartin.leaplite.ui.SettingsScreen
import cn.imartin.leaplite.ui.T
import cn.imartin.leaplite.ui.pressable
import cn.imartin.leaplite.vm.MainViewModel
import kotlinx.coroutines.delay

private val TABS = listOf(
    Triple("car", "车", R.drawable.ic_tab_car),
    Triple("climate", "空调", R.drawable.ic_tab_climate),
    Triple("energy", "充电", R.drawable.ic_tab_energy),
    Triple("records", "记录", R.drawable.ic_tab_records),
    Triple("more", "更多", R.drawable.ic_tab_more)
)

private val SUB_TITLES = mapOf(
    "comfort" to "座舱舒适",
    "safety" to "安全",
    "location" to "位置",
    "remind" to "离车提醒",
    "automate" to "自动化",
    "diag" to "信号自检",
    "ops" to "操作记录",
    "settings" to "设置"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        transparentBars()
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        // 主题必须在首帧之前定好，否则会先闪一下浅色
        runCatching {
            val store = cn.imartin.leaplite.data.Repo.get(this).store
            D.apply(normalizeMode(store.themeMode))
        }
        val startRoute = intent?.getStringExtra("route")
        setContent { ZoomRoot { Root(startRoute) } }
    }

    /**
     * 状态栏 / 手势条一律透明：不让系统在那条区域自己刷一层灰底。
     * Android 15 起系统强制边到边、底色本来透明，这两个 setter 已废弃且不再生效，
     * 所以只在 35 以下显式设，避免调一个没用的废弃接口。
     */
    @Suppress("DEPRECATION")
    private fun transparentBars() {
        if (android.os.Build.VERSION.SDK_INT < 35) {
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }
    }

    private fun normalizeMode(mode: Int) =
        cn.imartin.leaplite.ui.resolveDark(this, mode)
}

/**
 * 全局等比放大：density 乘 1.16，dp 和 sp 一起变大（约 +16%）。
 * 注意方向：density 是「1dp 占多少 px」，乘大会让界面变大，乘小会整体缩小。
 */
@Composable
private fun ZoomRoot(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(base.density * 1.16f, base.fontScale)
    ) { content() }
}

@Composable
private fun Root(startRoute: String?) {
    val vm: MainViewModel = viewModel()
    val st by vm.st.collectAsState()
    val ctx = LocalContext.current
    var route by remember { mutableStateOf(startRoute ?: "car") }

    LaunchedEffect(Unit) { vm.boot() }

    // 从后台回到前台：车况超过 45 秒没更新就静默补一次，避免看到十分钟前的电量
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.refreshIfStale()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // 状态栏 / 导航栏图标跟着明暗走：白天要深色图标，黑夜要浅色图标
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(st.dark) {
        val w = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val c = WindowCompat.getInsetsController(w, view)
        c.isAppearanceLightStatusBars = !st.dark
        c.isAppearanceLightNavigationBars = !st.dark
    }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(st.loggedIn) {
        if (st.loggedIn && Build.VERSION.SDK_INT >= 33) {
            perm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(route) {
        when (route) {
            "energy" -> vm.loadPlan(announce = false)
            "records" -> vm.loadTrend(announce = false)
            "automate" -> vm.reloadSceneLogs()
            "diag" -> vm.refresh(false)
        }
    }

    BackHandler(enabled = st.loggedIn && route !in TABS.map { it.first }) { route = "more" }

    val banner = st.err ?: st.msg
    // 成功提示自己走；错误必须由人确认，别让一句报错自己消失掉
    LaunchedEffect(st.msgId) {
        if (st.err == null && st.msg != null) {
            delay(2800)
            vm.clearMsg()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(D.bgTop, D.bgBottom)))
            .drawBehind {
                // 顶部一层极淡的强调色雾光，页面不是一块死渐变
                val r = size.width * 0.95f
                val c = Offset(size.width * 0.5f, -size.height * 0.04f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(D.glow, D.glow2),
                        center = c,
                        radius = r
                    ),
                    radius = r,
                    center = c
                )
            }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (!st.loggedIn) {
                Box(Modifier.weight(1f)) { LoginScreen(st, vm) }
            } else {
                if (route !in TABS.map { it.first }) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(D.card)
                                .border(1.dp, D.line, CircleShape)
                                .pressable { route = "more" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("‹", style = T.h2, color = D.ink)
                        }
                        Spacer(Modifier.size(12.dp))
                        Text(SUB_TITLES[route] ?: "", style = T.title, color = D.ink)
                    }
                }
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    when (route) {
                        "car" -> HomeScreen(st, vm) { route = it }
                        "climate" -> ClimateScreen(st, st.state, vm)
                        "energy" -> EnergyScreen(st, st.state, vm)
                        "records" -> RecordsScreen(st, vm)
                        "more" -> MoreScreen(st, vm) { route = it }
                        "comfort" -> ComfortScreen(st.state, vm)
                        "safety" -> SafetyScreen(st, st.state, vm)
                        "location" -> LocationScreen(st, st.state) {
                            val lat = st.state?.lat
                            val lon = st.state?.lon
                            if (lat == null || lon == null) {
                                vm.note("车还没上报坐标，先刷新一次车况")
                            } else {
                                val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(%E6%88%91%E7%9A%84%E8%BD%A6)")
                                val ok = runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                }.isSuccess
                                if (!ok) vm.note("手机里没有能打开地图的应用")
                            }
                        }
                        "remind" -> RemindScreen(st, vm)
                        "automate" -> AutomateScreen(st, vm)
                        "diag" -> DiagScreen(st.state, vm.repo)
                        "ops" -> OpsScreen(st, vm)
                        "settings" -> SettingsScreen(st, vm, vm.repo) {
                            vm.setWatching(false)
                            vm.logout()
                            route = "car"
                        }
                    }
                    // 胶囊浮在内容之上：不占布局高度，下面不留任何底条、渐变或遮罩
                    BottomBar(current = route) { k ->
                        if (k == route) {
                            // 再点当前这页也有回应：重新拉一次这页的数据
                            when (k) {
                                "car" -> vm.refresh()
                                "energy" -> vm.loadPlan()
                                "records" -> vm.loadTrend()
                                else -> vm.note("已经在「${TABS.first { it.first == k }.second}」这页了")
                            }
                        } else {
                            route = k
                        }
                    }
                }
            }
        }

        if (banner != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Box(
                    Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 96.dp, start = 24.dp, end = 24.dp)
                        .widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (st.err != null) D.danger else D.stage)
                        .then(if (st.err != null) Modifier.clickable { vm.clearMsg() } else Modifier)
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    if (st.err != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(banner, style = T.body, color = Color.White, modifier = Modifier.weight(1f, false))
                            Spacer(Modifier.width(12.dp))
                            Text("轻点关闭", style = T.micro.copy(fontSize = 10.sp), color = Color(0xCCFFFFFF))
                        }
                    } else {
                        Text(banner, style = T.body, color = Color.White)
                    }
                }
            }
        } else if (st.busy) {
            // 指令在路上：先给一个「正在下发」的动效，别让人以为点了没反应
            BusyChip()
        }
    }
}

@Composable
private fun BusyChip() {
    val spin = rememberInfiniteTransition(label = "busy")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "busyAngle"
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier
                .navigationBarsPadding()
                .padding(bottom = 96.dp, start = 24.dp, end = 24.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(D.stage.copy(alpha = 0.92f))
                .padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(Modifier.size(14.dp)) {
                drawArc(
                    color = Color.White,
                    startAngle = angle,
                    sweepAngle = 100f,
                    useCenter = false,
                    style = Stroke(width = size.minDimension * 0.16f)
                )
            }
            Spacer(Modifier.width(9.dp))
            Text("正在下发指令…", style = T.cap, color = Color.White)
        }
    }
}

@Composable
private fun BottomBar(current: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val pill = RoundedCornerShape(30.dp)
    val chip = RoundedCornerShape(15.dp)
    Box(
        modifier
            .fillMaxWidth()
            // 只留这颗悬浮胶囊，四周全部透出页面内容
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 14.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(22.dp, pill, clip = false, ambientColor = D.shadowSoft, spotColor = D.shadowSpot)
                .clip(pill)
                .background(
                    Brush.verticalGradient(
                        listOf(D.cardTop, D.cardBottom)
                    )
                )
                .border(1.dp, D.line.copy(alpha = 0.85f), pill)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for ((key, label, icon) in TABS) {
                val on = current == key || (SUB_TITLES.containsKey(current) && key == "more")
                val bg by animateColorAsState(
                    targetValue = if (on) D.accentSoft else Color.Transparent,
                    animationSpec = tween(180),
                    label = "tabBg"
                )
                val fg by animateColorAsState(
                    targetValue = if (on) D.accent else D.ink3,
                    animationSpec = tween(180),
                    label = "tabFg"
                )
                val iconSize by animateFloatAsState(
                    targetValue = if (on) 23f else 21f,
                    animationSpec = tween(180),
                    label = "tabSize"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressable { onSelect(key) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(chip)
                            .background(bg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(icon),
                            contentDescription = label,
                            tint = fg,
                            modifier = Modifier.size(iconSize.dp)
                        )
                    }
                }
            }
        }
    }
}

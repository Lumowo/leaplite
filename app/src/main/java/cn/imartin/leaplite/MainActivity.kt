package cn.imartin.leaplite

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.Arrangement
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
import cn.imartin.leaplite.ui.ClimateScreen
import cn.imartin.leaplite.ui.D
import cn.imartin.leaplite.ui.DiagScreen
import cn.imartin.leaplite.ui.DvrCorrectScreen
import cn.imartin.leaplite.ui.EnergyScreen
import cn.imartin.leaplite.ui.HomeScreen
import cn.imartin.leaplite.ui.LocationScreen
import cn.imartin.leaplite.ui.LoginScreen
import cn.imartin.leaplite.ui.MoreScreen
import cn.imartin.leaplite.ui.OpsScreen
import cn.imartin.leaplite.ui.RecordsScreen
import cn.imartin.leaplite.ui.RemindScreen
import cn.imartin.leaplite.ui.SafetyScreen
import cn.imartin.leaplite.ui.AppSettingsScreen
import cn.imartin.leaplite.ui.SettingsScreen
import cn.imartin.leaplite.ui.T
import cn.imartin.leaplite.ui.pressable
import cn.imartin.leaplite.vm.MainViewModel
import kotlinx.coroutines.delay
import java.net.URLEncoder

private val TABS = listOf(
    Triple("car", "首页", R.drawable.ic_tab_car),
    Triple("climate", "空调", R.drawable.ic_tab_climate),
    Triple("energy", "能耗", R.drawable.ic_tab_energy),
    Triple("records", "统计", R.drawable.ic_tab_records),
    Triple("more", "我的", R.drawable.ic_tab_more)
)

private val SUB_TITLES = mapOf(
    "safety" to "安全",
    "location" to "位置",
    "remind" to "离车提醒",
    "automate" to "自动化",
    "diag" to "信号自检",
    "dvr" to "录像矫正",
    "ops" to "操作记录",
    "settings" to "账号与车控",
    "app_settings" to "应用与数据"
)

fun openCarMap(context: Context, lat: Double, lon: Double, pref: String = "auto", poiName: String = "我的车"): Boolean {
    val geoUri = Uri.parse("geo:0,0?q=$lat,$lon&z=17")
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)

    fun tryAmap(): Boolean {
        val name = URLEncoder.encode(poiName.ifBlank { "我的车" }, "UTF-8")
        val amapUri = Uri.parse(
            "androidamap://viewMap?sourceApplication=LeapLite&poiname=$name" +
                "&lat=$lat&lon=$lon&dev=0"
        )
        val amapIntent = Intent(Intent.ACTION_VIEW, amapUri)
        val canOpenAmap = amapIntent.resolveActivity(context.packageManager) != null
        return canOpenAmap && runCatching { context.startActivity(amapIntent) }.isSuccess
    }

    // 用户指定系统地图选择：直接走纯坐标 geo 链接，不带中文标注避免编码乱码
    if (pref == "geo") {
        return runCatching { context.startActivity(geoIntent) }.isSuccess
    }
    if (pref == "amap" && tryAmap()) return true

    // auto：系统默认地图是高德时走高德自己的标注协议
    @Suppress("DEPRECATION")
    val defaultPackage = context.packageManager
        .resolveActivity(geoIntent, PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo
        ?.packageName

    if (defaultPackage == "com.autonavi.minimap" && tryAmap()) {
        return true
    }

    return runCatching { context.startActivity(geoIntent) }.isSuccess
}

class MainActivity : ComponentActivity() {
    private val routeExtra = mutableStateOf<String?>(null)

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
        routeExtra.value = intent?.getStringExtra("route")
        setContent {
            ZoomRoot {
                Root(routeExtra.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeExtra.value = intent.getStringExtra("route")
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
 * 全局等比缩放：density 乘 1.0，按系统原生密度显示（不再整体放大）。
 * 注意方向：density 是「1dp 占多少 px」，乘大会让界面变大，乘小会整体缩小。
 */
@Composable
private fun ZoomRoot(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(base.density * 1.0f, base.fontScale)
    ) { content() }
}

@Composable
private fun Root(startRoute: String?) {
    val vm: MainViewModel = viewModel()
    val st by vm.st.collectAsState()
    val ctx = LocalContext.current
    var route by remember { mutableStateOf(startRoute ?: "car") }
    var lastTab by remember { mutableStateOf("car") }

    LaunchedEffect(startRoute) {
        if (!startRoute.isNullOrBlank() && (startRoute in TABS.map { it.first } || startRoute in SUB_TITLES.keys)) {
            route = startRoute
        }
    }

    LaunchedEffect(Unit) {
        vm.boot()
        vm.silentCheckUpdateOnBoot()
    }

    // ---- 应用锁：开启后冷启动锁定；切到后台超过 60 秒再回来重新验证系统锁屏 ----
    val km = remember { ctx.getSystemService(android.app.KeyguardManager::class.java) }
    var appLocked by remember { mutableStateOf(vm.repo.store.appLockEnabled && st.loggedIn) }
    var lastStopAt by remember { mutableStateOf(0L) }
    val lockLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            appLocked = false
        } else if (appLocked) {
            vm.note("未完成验证，轻驭保持锁定")
        }
    }
    val promptUnlock: () -> Unit = {
        val intent = runCatching { km?.createConfirmDeviceCredentialIntent("解锁轻驭", "验证锁屏密码、指纹或人脸后使用车控") }.getOrNull()
        if (intent != null) lockLauncher.launch(intent) else appLocked = false
    }

    LaunchedEffect(st.appLockEnabled) {
        if (!st.appLockEnabled) appLocked = false
    }
    LaunchedEffect(appLocked) {
        if (appLocked) promptUnlock()
    }

    // 从后台回到前台：车况超过 45 秒没更新就静默补一次，避免看到十分钟前的电量
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) lastStopAt = System.currentTimeMillis()
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (vm.repo.store.appLockEnabled && vm.repo.loggedIn() &&
                    lastStopAt > 0L && System.currentTimeMillis() - lastStopAt > 60_000L
                ) {
                    appLocked = true
                }
                vm.refreshIfStale()
            }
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
        if (route in TABS.map { it.first }) lastTab = route
        when (route) {
            "energy" -> vm.loadPlan(report = false)
            "records" -> vm.loadTrend(report = false)
            "automate" -> vm.reloadSceneLogs()
            "diag" -> vm.refresh(false)
        }
    }

    BackHandler(enabled = st.loggedIn && route !in TABS.map { it.first }) { route = lastTab }

    val banner = st.err ?: st.msg
    // 成功和普通失败都自动消失；用户仍可点击提示立即关闭，避免红框长时间挡住后续状态。
    LaunchedEffect(st.msgId, st.err, st.msg) {
        if (banner != null) {
            delay(if (st.err != null) 3600 else 2600)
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
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(D.accentSoft)
                                .pressable { route = lastTab },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_v_back),
                                contentDescription = "返回",
                                tint = D.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.size(11.dp))
                        Text(
                            SUB_TITLES[route] ?: "",
                            style = T.h2.copy(fontSize = 17.sp),
                            color = D.ink
                        )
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
                        "safety" -> SafetyScreen(st, st.state, vm)
                        "location" -> LocationScreen(st, st.state, vm) { lat, lon ->
                            val ok = openCarMap(ctx, lat, lon, st.mapPreference)
                            if (!ok) vm.note("手机里没有能打开地图的应用")
                        }
                        "remind" -> RemindScreen(st, vm)
                        "automate" -> AutomateScreen(st, vm)
                        "diag" -> DiagScreen(st.state, vm.repo)
                        "dvr" -> DvrCorrectScreen(vm)
                        "ops" -> OpsScreen(st, vm)
                        "settings" -> SettingsScreen(st, vm, vm.repo) {
                            vm.setWatching(false)
                            vm.logout()
                            route = "car"
                        }
                        "app_settings" -> AppSettingsScreen(st, vm, go = { route = it })
                    }
                    // 胶囊浮在内容之上：不占布局高度，下面不留任何底条、渐变或遮罩
                    BottomBar(current = route) { k ->
                        if (k == route) {
                            // 再点当前这页也有回应：重新拉一次这页的数据
                            when (k) {
                                "car" -> vm.refresh(report = true)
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
            // 结果提示固定在屏幕顶部：底部有导航胶囊，放那里会被拇指和胶囊挡住
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(
                    Modifier
                        .statusBarsPadding()
                        .padding(top = 12.dp, start = 24.dp, end = 24.dp)
                        .widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (st.err != null) D.danger else D.stage)
                        .clickable { vm.clearMsg() }
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text(banner, style = T.body, color = Color.White)
                }
            }
        } else if (st.busy) {
            // 指令在路上：先给一个「正在下发」的动效，别让人以为点了没反应
            BusyChip()
        }

        // 全局二次确认弹窗：解锁、后备箱、降车窗以及清空数据共用
        val confirmTitle = st.confirmTitle
        if (confirmTitle != null) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { vm.cancelConfirm() }) {
                val shape = RoundedCornerShape(24.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .shadow(20.dp, shape, clip = false)
                        .clip(shape)
                        .background(D.card)
                        .border(1.dp, D.line, shape)
                        .padding(20.dp)
                ) {
                    Text(confirmTitle, style = T.h2.copy(fontSize = 17.sp), color = D.ink)
                    Spacer(Modifier.height(10.dp))
                    Text(st.confirmBody, style = T.cap.copy(fontSize = 13.sp, lineHeight = 20.sp), color = D.ink2)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(D.bg)
                                .pressable { vm.cancelConfirm() }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("取消", style = T.capM.copy(fontSize = 13.sp), color = D.ink2)
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(D.accent)
                                .pressable { vm.confirmNow() }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(st.confirmLabel, style = T.capM.copy(fontSize = 13.sp), color = D.onAccent)
                        }
                    }
                }
            }
        }

        // 应用锁遮罩：盖在最上层，不验证看不到任何车况与车控按钮
        if (appLocked) {
            BackHandler(enabled = true) { (ctx as? android.app.Activity)?.finish() }
            Column(
                Modifier
                    .fillMaxSize()
                    .background(D.bg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(D.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_v_lock),
                        contentDescription = null,
                        tint = D.accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text("轻驭已锁定", style = T.h2.copy(fontSize = 20.sp), color = D.ink)
                Spacer(Modifier.height(8.dp))
                Text("验证手机锁屏密码、指纹或人脸后继续使用", style = T.cap, color = D.ink3)
                Spacer(Modifier.height(24.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(D.accent)
                        .pressable { promptUnlock() }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("解锁轻驭", style = T.capM.copy(fontSize = 15.sp), color = D.onAccent)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "退出 App",
                    style = T.cap,
                    color = D.ink3,
                    modifier = Modifier.pressable { (ctx as? android.app.Activity)?.finish() }.padding(8.dp)
                )
            }
        }
    }
}

/**
 * 指令在路上时的回应：顶部一个小转圈，不带文字。
 * 文字只留给结果（已解锁 / 解锁失败），过程不说话。
 */
@Composable
private fun BusyChip() {
    val spin = rememberInfiniteTransition(label = "busy")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "busyAngle"
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .statusBarsPadding()
                .padding(top = 12.dp)
                .size(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(D.stage.copy(alpha = 0.92f)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(16.dp)) {
                drawArc(
                    color = Color.White,
                    startAngle = angle,
                    sweepAngle = 100f,
                    useCenter = false,
                    style = Stroke(width = size.minDimension * 0.16f)
                )
            }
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

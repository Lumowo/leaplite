package cn.imartin.leaplite

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.imartin.leaplite.ui.AppNavigation
import cn.imartin.leaplite.ui.Btn
import cn.imartin.leaplite.ui.ConfirmDialog
import cn.imartin.leaplite.ui.D
import cn.imartin.leaplite.ui.LoginScreen
import cn.imartin.leaplite.ui.T
import cn.imartin.leaplite.ui.VIcon
import cn.imartin.leaplite.ui.pressable
import cn.imartin.leaplite.vm.MainViewModel
import kotlinx.coroutines.delay

private const val EXTRA_ROUTE = "route"
private const val STATE_PENDING_ROUTE = "leaplite.pending_route"

internal fun restoreShortcutRoute(
    hasSavedState: Boolean,
    pendingRoute: String?,
    routeFromIntent: () -> String?
): String? = if (hasSavedState) pendingRoute else routeFromIntent()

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
            D.apply(normalizeMode(store.themeMode), store.palette)
            // 图标是系统的组件开关，不是我们的数据，升级、清数据、手动改设置都可能让它和配色脱节。
            // 每次冷启动对一次齐；IconSwitcher 会先比较现状，没有变化就不调系统接口。
            if (store.iconFollowPalette) {
                cn.imartin.leaplite.svc.IconSwitcher.apply(this, store.palette)
            }
        }
        routeExtra.value = restoreShortcutRoute(
            hasSavedState = savedInstanceState != null,
            pendingRoute = savedInstanceState?.getString(STATE_PENDING_ROUTE)
        ) { intent?.getStringExtra(EXTRA_ROUTE) }
        setContent {
            Root(routeExtra.value) { routeExtra.value = null }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // 登录或解锁前保留未处理的入口；已处理的入口不能在重建时重放。
        outState.putString(STATE_PENDING_ROUTE, routeExtra.value)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeExtra.value = intent.getStringExtra(EXTRA_ROUTE)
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

@Composable
private fun Root(startRoute: String?, onRouteHandled: () -> Unit) {
    val vm: MainViewModel = viewModel()
    val st by vm.st.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        vm.boot()
        vm.silentCheckUpdateOnBoot()
    }

    // ---- 应用锁：开启后冷启动锁定；切到后台超过 60 秒再回来重新验证系统锁屏 ----
    val km = remember { ctx.getSystemService(android.app.KeyguardManager::class.java) }
    var appLocked by remember { mutableStateOf(vm.repo.store.appLockEnabled && st.loggedIn) }
    var lastStopAt by remember { mutableLongStateOf(0L) }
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
            .background(D.bg)
    ) {
        val screens = rememberSaveableStateHolder()
        if (appLocked) {
            UnlockScreen(promptUnlock) { (ctx as? android.app.Activity)?.finish() }
            return@Box
        }
        if (st.loggedIn) {
            screens.SaveableStateProvider("signedIn") {
                AppNavigation(st, vm, startRoute, onRouteHandled)
            }
        } else {
            LaunchedEffect(Unit) { screens.removeState("signedIn") }
            LoginScreen(st, vm)
        }

        if (banner != null) {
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
                    Text(banner, style = T.body, color = if (st.err != null && D.isDark) D.stage else D.onStage)
                }
            }
        } else if (st.busy) {
            // 指令在路上：先给一个「正在下发」的动效，别让人以为点了没反应
            BusyChip()
        }

        st.confirmTitle?.let { title ->
            ConfirmDialog(
                title = title, body = st.confirmBody, okText = st.confirmLabel,
                onOk = vm::confirmNow, onCancel = vm::cancelConfirm
            )
        }
    }
}

@Composable
private fun UnlockScreen(promptUnlock: () -> Unit, exit: () -> Unit) {
    BackHandler(onBack = exit)
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        VIcon(R.drawable.ic_v_lock, 40, D.accent)
        Spacer(Modifier.height(20.dp))
        Text("轻驭已锁定", style = T.pageTitle, color = D.ink)
        Spacer(Modifier.height(8.dp))
        Text("验证手机锁屏密码、指纹或人脸后继续使用", style = T.cap, color = D.ink2)
        Spacer(Modifier.height(24.dp))
        Btn("解锁轻驭", primary = true, onClick = promptUnlock)
        Text("退出应用", style = T.body, color = D.ink2, modifier = Modifier.pressable(onClick = exit).padding(16.dp))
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

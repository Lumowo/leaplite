package cn.imartin.leaplite.ui

import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import cn.imartin.leaplite.BuildConfig
import cn.imartin.leaplite.data.UpdateChecker
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import java.util.Locale

@Composable
fun SettingsScreen(st: Ui, vm: MainViewModel, repo: Repo, onLogout: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    val capabilities = st.capabilities
    Screen {
        VCard(pad = 12) {
            CardHead("账号", icon = R.drawable.ic_v_lock)
            VRow("手机号", R.drawable.ic_v_home, first = true) {
                Text(
                    repo.s.phone?.let { if (it.length == 11) it.replaceRange(3, 7, "****") else it } ?: "—",
                    style = T.cap.copy(fontSize = 12.5.sp),
                    color = D.ink2
                )
            }
            VRow("设备号", R.drawable.ic_v_gear) {
                Text(repo.s.deviceId.take(8) + "…", style = T.cap.copy(fontSize = 12.5.sp), color = D.ink2)
            }
            VRow("登录凭证", R.drawable.ic_v_shield) {
                Text(
                    if (repo.s.carToken != null) "有效" else "未获取",
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = if (repo.s.carToken != null) D.accent else D.warn
                )
            }
            // 账号 token 约 6 小时，到点会自动续；续不上横幅会报，这里手动也能催一次
            VRow("登录有效期", R.drawable.ic_v_clock) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    rememberNow() // 每 20 秒推一次，让"约剩 N 分"自己走，不用退出重进
                    val left = vm.tokenLeftText()
                    Text(
                        left,
                        style = T.capM.copy(fontSize = 12.5.sp),
                        color = when {
                            left == "已过期" -> D.danger
                            left.startsWith("约剩") && left.contains("分") && !left.contains("小时") -> D.warn
                            else -> D.ink2
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "续期",
                        style = T.capM.copy(fontSize = 12.sp),
                        color = D.accent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(D.accentSoft)
                            .pressable { vm.renewNow() }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }
            // 上次续期落在哪一刻、谁触发的：自动续期以前不留痕，人只能靠"看起来还能用"猜
            VRow("上次续期", R.drawable.ic_v_refresh) {
                Text(
                    vm.lastRenewText(),
                    style = T.cap.copy(fontSize = 12.5.sp),
                    color = if (repo.store.lastRenewAt > 0L) D.ink2 else D.ink3
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "频繁互踢时，可在官方 App 把车共享给副账号，让轻驭登录副账号。",
                style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(10.dp))
            Btn("退出登录") { onLogout() }
        }

        Gap(8)
        VCard(pad = 12) {
            CardHead("操作密码", if (st.pinSet) "已设置" else "未设置", accent = st.pinSet, icon = R.drawable.ic_v_shield)
            Row(Modifier.fillMaxWidth()) {
                PinInput("新密码", pin, Modifier.weight(1f)) { if (it.length <= 4) pin = it.filter { ch -> ch.isDigit() } }
                Spacer(Modifier.width(10.dp))
                PinInput("再输一次", pin2, Modifier.weight(1f)) { if (it.length <= 4) pin2 = it.filter { ch -> ch.isDigit() } }
            }
            Spacer(Modifier.height(12.dp))
            Btn("保存密码", enabled = pin.length == 4 && pin == pin2) { vm.setPin(pin); pin = ""; pin2 = "" }
            Spacer(Modifier.height(8.dp))
            Text(
                if (st.pinSet) "已设置。忘记只能到车机上重设后再改这里。" else "还没设置，所有车控都会被拒。",
                style = T.cap.copy(fontSize = 11.5.sp),
                color = if (st.pinSet) D.ink3 else D.warn
            )
        }

        Gap(8)
        // ---- 安全与防误触 ----
        VCard(pad = 12) {
            CardHead("安全与防误触", icon = R.drawable.ic_v_shield)
            VRow("进入 App 需要应用锁", R.drawable.ic_v_lock) {
                PillToggle(checked = st.appLockEnabled, onChange = { vm.setAppLock(it) })
            }
            VRow("解锁车门需确认", R.drawable.ic_v_unlock) {
                PillToggle(checked = st.unlockConfirm, onChange = { vm.setConfirm("unlock", it) })
            }
            VRow("打开后备箱需确认", R.drawable.ic_v_trunk) {
                PillToggle(checked = st.trunkConfirm, onChange = { vm.setConfirm("trunk", it) })
            }
            VRow("降下车窗需确认", R.drawable.ic_v_window) {
                PillToggle(checked = st.windowConfirm, onChange = { vm.setConfirm("window", it) })
            }
            VRow("解锁充电枪需确认", R.drawable.ic_v_bolt) {
                PillToggle(checked = st.chargerConfirm, onChange = { vm.setConfirm("charger", it) })
            }
            VRow("桌面小组件需确认", R.drawable.ic_v_gear) {
                PillToggle(checked = st.widgetConfirm, onChange = { vm.setConfirm("widget", it) })
            }
            VRow("控制中心磁贴需确认", R.drawable.ic_v_shield) {
                PillToggle(checked = st.tileConfirm, onChange = { vm.setConfirm("tile", it) })
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "应用锁用系统指纹/人脸/密码；切后台超 1 分钟重锁。六项各自独立、默认全关；上锁、关后备箱、关窗是安全动作，始终一步直达，只拦危险方向。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 16.sp),
                color = D.ink3
            )
        }

        Gap(8)
        VCard(pad = 12) {
            CardHead("车辆", "${st.vehicles.size} 台已绑定", icon = R.drawable.ic_v_home)
            if (st.vehicles.isEmpty()) {
                Text("未读到车辆列表", style = T.cap, color = D.ink3)
            } else {
                st.vehicles.forEachIndexed { i, v ->
                    val cur = v.vin == repo.vin()
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (cur) D.accentSoft else Color.Transparent)
                            .clickable { vm.pickVehicle(v) }
                            .padding(horizontal = 11.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (cur) D.accent.copy(alpha = 0.16f) else D.bg),
                            contentAlignment = Alignment.Center
                        ) { VIcon(R.drawable.ic_tab_car, 16, if (cur) D.accent else D.ink2) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                v.name,
                                style = T.capM.copy(fontSize = 14.sp),
                                color = if (cur) D.accent else D.ink
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                buildString {
                                    val spec = cn.imartin.leaplite.data.CarModel.of(v)
                                    append(spec.code)
                                    append(" · ")
                                    append(spec.seatText)
                                    if (v.rights.isNotEmpty()) append(" · ${v.rights.size} 项权限")
                                    showPlate(v)?.let { append(" · $it") }
                                },
                                style = T.cap.copy(fontSize = 11.sp),
                                color = D.ink3
                            )
                        }
                        Text(
                            if (cur) "当前" else "切换",
                            style = T.capM.copy(fontSize = 12.sp),
                            color = if (cur) D.accent else D.ink3
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                val curVinForAlias = vm.repo.vin() ?: ""
                var aliasText by remember(curVinForAlias, st.carAlias) { mutableStateOf(st.carAlias) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var aliasFocused by remember { mutableStateOf(false) }
                    BasicTextField(
                        value = aliasText,
                        onValueChange = { if (it.length <= 20) aliasText = it },
                        singleLine = true,
                        textStyle = T.body.copy(fontSize = 13.sp, color = D.ink),
                        cursorBrush = SolidColor(D.accent),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { aliasFocused = it.isFocused }
                            .clip(RoundedCornerShape(10.dp))
                            .background(D.bg)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        decorationBox = { inner ->
                            Box {
                                if (aliasText.isEmpty() && !aliasFocused) {
                                    Text("给当前车起备注，如「白色C10」", style = T.cap.copy(fontSize = 11.sp), color = D.ink3, maxLines = 1)
                                }
                                inner()
                            }
                        }
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(D.accentSoft)
                            .pressable { vm.saveCarAlias(aliasText) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text("保存", style = T.capM.copy(fontSize = 12.sp), color = D.accent)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "当前车型为 ${capabilities.model.code}，快捷操作会根据账号权限显示。",
                    style = T.micro.copy(fontSize = 10.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }

    }
}

@Composable
internal fun AppearanceControls(st: Ui, vm: MainViewModel) {
    Seg(
        listOf("跟随系统", "白天", "黑夜"),
        selected = st.themeMode,
        onSelect = { vm.setTheme(it) }
    )
    Spacer(Modifier.height(8.dp))
    Text(
        if (st.themeMode == 0) "跟随系统深浅色；桌面小组件下次刷新时同步（最长约半小时）。"
        else "当前固定为" + (if (st.themeMode == 1) "白天" else "黑夜") + "模式，桌面小组件同步此模式。",
        style = T.cap.copy(fontSize = 11.sp, lineHeight = 16.sp),
        color = D.ink3
    )

    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
    Spacer(Modifier.height(12.dp))
    Text("配色", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
    Spacer(Modifier.height(9.dp))
    // 色点用各自主题自己的强调色，所以站在当前配色里也能看出别的主题长什么样
    Palettes.all.indices.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { i ->
                val p = Palettes.all[i]
                val on = i == st.palette
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .pressable { if (!on) vm.setPalette(i) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .then(
                                if (on) Modifier.border(2.dp, D.ink.copy(alpha = 0.55f), CircleShape)
                                else Modifier.border(1.dp, D.line, CircleShape)
                            )
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(Color(if (st.dark) p.nightAccent else p.dayAccent))
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        p.label,
                        style = T.capM,
                        color = if (on) D.ink else D.ink3,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun AppSettingsScreen(st: Ui, vm: MainViewModel, go: (Destination) -> Unit) {
    val ctx = LocalContext.current
    // 系统文件选择器：账本 CSV 或设置备份 JSON，按内容首字符分流
    val pickCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()
        when {
            text.isNullOrBlank() -> vm.note("读不到这个文件，换个位置再试")
            text.trimStart().startsWith("{") -> vm.importSettings(text)
            else -> vm.importLedger(text)
        }
    }
    var showBackup by remember { mutableStateOf(false) }
    var backupGroups by remember { mutableStateOf(BACKUP_GROUPS.map { it.id }.toSet()) }
    Screen {
        VCard(pad = 12) {
            CardHead(
                "外观",
                if (st.dark) "当前黑夜" else "当前白天",
                accent = true,
                icon = R.drawable.ic_v_sun
            )
            AppearanceControls(st, vm)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("桌面图标也跟随配色", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (st.iconFollowPalette) "切换主题后图标会重建，可能需要从抽屉重新拖到桌面"
                        else "默认关：图标固定，只有 App 内颜色变",
                        style = T.micro.copy(fontSize = 10.sp, lineHeight = 14.sp),
                        color = D.ink3
                    )
                }
                Spacer(Modifier.width(10.dp))
                PillToggle(checked = st.iconFollowPalette) { vm.setIconFollowPalette(it) }
            }
        }

        Gap(8)
        // ---- 显示与地图偏好 ----
        VCard(pad = 12) {
            CardHead("显示与地图偏好", icon = R.drawable.ic_v_gear)
            Text("胎压单位", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(6.dp))
            Seg(listOf("bar", "kPa"), selected = if (st.tireUnitKpa) 1 else 0, onSelect = { vm.setTireUnitKpa(it == 1) })
            Spacer(Modifier.height(12.dp))
            Text("首页续航优先口径", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(6.dp))
            Seg(
                listOf("标准续航", "动态续航"),
                selected = if (st.preferDynamicRange) 1 else 0,
                onSelect = { vm.setPreferDynamicRange(it == 1) }
            )
            Spacer(Modifier.height(12.dp))
            Text("打开地图时优先使用", style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
            Spacer(Modifier.height(6.dp))
            Seg(
                listOf("自动（跟随默认）", "优先高德", "系统地图"),
                selected = when (st.mapPreference) {
                    "amap" -> 1
                    "geo" -> 2
                    else -> 0
                },
                onSelect = { vm.setMapPreference(listOf("auto", "amap", "geo")[it]) }
            )
        }

        Gap(8)
        QuickSettings(st.quickLayout, vm::setQuick)
        Section("车端参数")
        VCard(pad = 12) {
            CardHead(
                "电池容量与电价",
                icon = R.drawable.ic_v_battery,
                note = "默认单价用于没单独设过价的充电；单次可在充电详情里改，不改车端设置"
            )
            VRow("电池容量", R.drawable.ic_v_battery, first = true) {
                Text(
                    "${st.packKwh.toInt()} kWh",
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = D.ink
                )
                Spacer(Modifier.width(8.dp))
                MiniStep("−", st.packKwh > 30.0) { vm.setPack(st.packKwh - 5) }
                Spacer(Modifier.width(6.dp))
                MiniStep("+", st.packKwh < 120.0) { vm.setPack(st.packKwh + 5) }
            }
            // 默认单价可以直接点数字输入，±0.05 的加减仍留着做微调
            var priceEdit by remember { mutableStateOf(false) }
            var priceDraft by remember { mutableStateOf("") }
            VRow("默认电费单价", R.drawable.ic_v_bolt) {
                Text(
                    String.format(Locale.CHINA, "%.2f 元/度", st.priceYuan),
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = if (priceEdit) D.accent else D.ink,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .pressable { priceEdit = !priceEdit; priceDraft = "" }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                )
                Spacer(Modifier.width(8.dp))
                MiniStep("−", st.priceYuan > 0.1) { vm.setPrice(st.priceYuan - 0.05) }
                Spacer(Modifier.width(6.dp))
                MiniStep("+", st.priceYuan < 3.0) { vm.setPrice(st.priceYuan + 0.05) }
            }
            if (priceEdit) {
                Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    InputField(
                        "默认电费单价（元/度）",
                        priceDraft,
                        KeyboardType.Decimal,
                        placeholder = String.format(Locale.CHINA, "当前 %.2f，直接输入新价", st.priceYuan)
                    ) { priceDraft = decimalFilter(it) }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("保存", Modifier.weight(1f), primary = true) {
                            val v = priceDraft.toDoubleOrNull()
                            if (v == null || v <= 0.0) {
                                tip(ctx, "单价要填个大于 0 的数")
                            } else {
                                val target = Math.round(v.coerceIn(0.1, 3.0) * 100.0) / 100.0
                                priceEdit = false
                                if (Math.abs(target - st.priceYuan) < 0.005) {
                                    tip(ctx, "和现在的价一样，没改动")
                                } else {
                                    vm.setPrice(target)
                                }
                            }
                        }
                        Btn("取消", Modifier.weight(1f)) { priceEdit = false }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "默认价只管没单独设过价的充电，不会动已经单独设过价的记录。",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
            }
        }

        Section("更新与权限")
        // ---- 版本与更新 ----
        VCard(pad = 12) {
            val (localV, localCode) = remember { UpdateChecker.currentVersion(ctx) }
            CardHead("版本与更新", "code $localCode", icon = R.drawable.ic_v_refresh)
            Spacer(Modifier.height(6.dp))
            Text(
                "当前 v$localV · 构建 ${BuildConfig.BUILD_TIME}",
                style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(8.dp))
            VRow("启动时自动检查更新") {
                PillToggle(checked = st.autoCheckUpdate, onChange = { vm.setAutoCheckUpdate(it) })
            }
            st.updateStatus?.let { statusText ->
                Spacer(Modifier.height(8.dp))
                Text(statusText, style = T.cap.copy(fontSize = 12.sp), color = D.accent)
            }
            st.latestRelease?.let { rel ->
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(D.bg)
                        .padding(12.dp)
                ) {
                    Text("新版本 ${rel.versionName}（${rel.publishedAt.take(10)}）", style = T.capM.copy(fontSize = 13.sp), color = D.ink)
                    if (rel.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            rel.notes.take(360),
                            style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.sp, lineHeight = 17.sp),
                            color = D.ink2
                        )
                    }
                }
                if (st.updateDownloading) {
                    Spacer(Modifier.height(8.dp))
                    Bar(ratio = st.updateProgress / 100f, height = 5)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "正在下载 ${st.updateProgress}%",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
                Spacer(Modifier.height(10.dp))
                Btn(
                    if (st.updateDownloading) "下载中…" else if (st.updateHasApk) "安装已下载更新包" else "下载更新 ${rel.versionName}",
                    enabled = !st.updateDownloading
                ) { vm.downloadOrInstallUpdate() }
                Spacer(Modifier.height(8.dp))
            }
            Btn(
                if (st.updateChecking) "正在检查…" else "检查更新",
                enabled = !st.updateChecking && !st.updateDownloading
            ) { vm.checkUpdate(manual = true) }
            Spacer(Modifier.height(8.dp))
            Btn("浏览器打开 Releases", enabled = !st.updateDownloading) {
                vm.openReleasePage()
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "首次安装若被拦截，去系统设置允许「安装未知来源」后重试。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 16.sp),
                color = D.ink3
            )
        }

        Gap(8)
        // ---- 后台与权限自检 ----
        VCard(pad = 12) {
            CardHead("后台与权限自检", icon = R.drawable.ic_v_bell)
            Spacer(Modifier.height(6.dp))
            var permTick by remember { mutableStateOf(0) }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
                    if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) permTick++
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }
            val ignoreTick = permTick
            val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
            val notifOk = if (Build.VERSION.SDK_INT >= 33) {
                ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else nm?.areNotificationsEnabled() ?: true
            val pm = ctx.getSystemService(android.os.PowerManager::class.java)
            val battOk = pm?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false
            val installOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.packageManager.canRequestPackageInstalls() else true
            if (ignoreTick < 0) Text("")

            if (st.watching) {
                val beat = vm.repo.store.lastWatchBeatAt
                val ageSec = if (beat > 0L) (System.currentTimeMillis() - beat) / 1000L else -1L
                val beatOk = ageSec in 0..120
                Text(
                    if (beatOk) "离车提醒后台心跳正常（${ageSec} 秒前）" else "离车提醒后台心跳已中断，正在重新拉起值守服务…",
                    style = T.micro.copy(fontSize = 11.sp),
                    color = if (beatOk) D.ink3 else D.warn
                )
                if (!beatOk) {
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        runCatching { cn.imartin.leaplite.svc.WatchService.start(ctx) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            PermCheckRow("通知权限", if (notifOk) "已开启" else "未开启", notifOk, "去设置") {
                val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                ctx.startActivity(i)
            }
            PermCheckRow(
                "电池优化白名单",
                if (battOk) "已在白名单" else "未加白名单",
                battOk,
                if (battOk) "查看" else "去设置"
            ) {
                // 有权限时系统会弹「是否允许忽略电池优化」。国产 ROM 常静默丢弃这个请求，
                // 所以已豁免时直接翻到系统白名单列表，未豁免时逐级兜底并给出手动路径——
                // 不假设某一步真的弹出了界面。
                if (battOk) {
                    val list = runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }.isSuccess
                    if (!list) {
                        runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${ctx.packageName}".toUri()))
                        }
                    }
                } else {
                    val asked = runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${ctx.packageName}".toUri()))
                    }.isSuccess
                    if (asked) {
                        vm.note("若没弹出「忽略电池优化」确认框，回设置页下拉刷新看状态")
                    } else {
                        val list = runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }.isSuccess
                        if (!list) {
                            runCatching {
                                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${ctx.packageName}".toUri()))
                            }
                        }
                        vm.note("系统没弹白名单请求：设置 → 电池 → 后台耗电管理 → 轻驭 → 允许后台高耗电")
                    }
                }
            }
            PermCheckRow("自启动与后台保活", "需在系统详情手动允许", null, "应用详情") {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${ctx.packageName}".toUri()))
            }
            PermCheckRow("安装未知来源应用", if (installOk) "已允许" else "未允许", installOk, "去设置") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${ctx.packageName}".toUri()))
                }
            }
            PermCheckRow("通知铃声与震动", "由系统渠道「解锁提醒」管理", null, "调整铃声") {
                val i = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                i.putExtra(Settings.EXTRA_CHANNEL_ID, cn.imartin.leaplite.svc.Notifier.CH_ALERT)
                ctx.startActivity(i)
            }
            Spacer(Modifier.height(4.dp))
            LinkRow("信号自检（原数据自检）", "查看") { go(Destination.Diag) }
            DiagReportSection(st, vm)
            Spacer(Modifier.height(8.dp))
            // 磁贴不会自己出现在控制中心：Android 13+ 直接向系统请求添加，低版本只能给手动路径。
            // 磁贴名在组合期先取好再带进点击回调：回调里的 ctx.getString 不跟随 Configuration，
            // 系统语言或字号变了会拿到过期值（lint 的 LocalContextGetResourceValueCall 就是报这个）。
            val tileLabel = stringResource(R.string.tile_lock)
            Btn("把「轻驭车锁」加到控制中心") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching {
                        ctx.getSystemService(android.app.StatusBarManager::class.java)?.requestAddTileService(
                            android.content.ComponentName(ctx, cn.imartin.leaplite.svc.LockTileService::class.java),
                            tileLabel,
                            android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_v_lock),
                            ctx.mainExecutor
                        ) { code ->
                            val tip = when (code) {
                                1 -> "已加到控制中心"
                                2 -> "控制中心里已经有它了"
                                4 -> "已取消添加"
                                else -> "系统没有添加，可在编辑界面手动拖上去"
                            }
                            android.os.Handler(android.os.Looper.getMainLooper()).post { vm.note(tip) }
                        }
                    }.onFailure {
                        vm.note("下拉控制中心 → 右上角画笔 → 拖动「轻驭车锁」到上方")
                    }
                } else {
                    vm.note("下拉控制中心 → 右上角画笔 → 在下方拖动「轻驭车锁」")
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "「轻驭车锁」是控制中心的磁贴，点一下切换上锁 / 解锁（解锁前会先弹确认），长按桌面图标可弹空调 / 充电 / 位置三个入口。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 16.sp),
                color = D.ink3
            )
        }

        Section("数据与关于")
        VCard(pad = 12) {
            CardHead("数据备份与恢复", if (st.ledgerDays > 0) "${st.ledgerDays} 天记录" else "暂无记录", icon = R.drawable.ic_v_chart, note = "CSV 可直接用 Excel 打开，换机或清数据前建议先导一份")
            Btn("导出账本 CSV") { vm.exportLedger() }
            Spacer(Modifier.height(8.dp))
            Btn("导出设置备份") { showBackup = true }
            Spacer(Modifier.height(8.dp))
            Btn("从文件导入恢复") {
                pickCsv.launch(
                    arrayOf(
                        "text/*", "text/csv", "application/json",
                        "text/comma-separated-values", "application/csv", "application/vnd.ms-excel"
                    )
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "账本 CSV 走分享另存；设置备份只含外观、阈值和六个确认开关，不含账号、口令、VIN 与应用锁。导出前可以只勾选要备份的分组；导入时没写进文件的项不会被改动，重复导入自动跳过已有记录。",
                style = T.cap.copy(fontSize = 11.sp),
                color = D.ink3
            )

            if (showBackup) {
                Dialog(onDismissRequest = { showBackup = false }) {
                    val shape = RoundedCornerShape(24.dp)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .shadow(18.dp, shape, clip = false)
                            .clip(shape)
                            .background(D.card)
                            .border(1.dp, D.line, shape)
                            .padding(18.dp)
                    ) {
                        Text("导出哪些设置", style = T.h2.copy(fontSize = 16.sp), color = D.ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "只把选中的分组写进文件，没选的不会出现，导入时也就不会动它们。",
                            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                            color = D.ink3
                        )
                        Spacer(Modifier.height(6.dp))
                        BACKUP_GROUPS.forEach { g ->
                            VRow(g.title, g.icon, sub = g.sub) {
                                PillToggle(checked = g.id in backupGroups, onChange = { on ->
                                    backupGroups = if (on) backupGroups + g.id else backupGroups - g.id
                                })
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Btn("全选", Modifier.weight(1f)) { backupGroups = BACKUP_GROUPS.map { it.id }.toSet() }
                            Btn("全不选", Modifier.weight(1f)) { backupGroups = emptySet() }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Btn("取消", Modifier.weight(1f)) { showBackup = false }
                            Btn("导出", Modifier.weight(1f), enabled = backupGroups.isNotEmpty()) {
                                showBackup = false
                                vm.exportSettings(backupGroups)
                            }
                        }
                    }
                }
            }

            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(1.dp).background(D.line))
            Text("本机数据维护", style = T.capM.copy(fontSize = 12.5.sp), color = D.ink2)
            Spacer(Modifier.height(10.dp))
            Btn("恢复默认设置") {
                vm.askConfirm("恢复默认设置？", "主题、快捷按钮、胎压单位、地图偏好和防误触开关将恢复初始值；登录状态、操作密码和账本数据不受影响。", "恢复默认") {
                    vm.resetSettingsDefaults()
                }
            }
            Spacer(Modifier.height(8.dp))
            Btn("清空本车账本快照") {
                vm.askConfirm("清空本车账本？", "将删除当前车辆的每日快照、充电采样和月度统计（已导出的 CSV 不受影响），不可撤销。", "确认清空") {
                    vm.clearLedgerData()
                }
            }
            Spacer(Modifier.height(8.dp))
            Btn("清空操作记录") {
                vm.askConfirm("清空操作记录？", "清空本机记录的车控与设置操作日志，不影响车辆云端历史。", "确认清空") {
                    vm.clearOpsWithNotice()
                }
            }
        }
        Gap(8)
        // ---- 关于轻驭 ----
        VCard(pad = 12) {
            CardHead("关于轻驭", "GPL v3", icon = R.drawable.ic_v_shield)
            Text(
                "非官方第三方客户端，续航与费用估算仅供参考，以仪表和电表为准。账号凭证加密存于本机密钥库，数据只存本机。",
                style = T.cap.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(8.dp))
            LinkRow("项目主页（GitHub）", "查看源码") { vm.openUrl(UpdateChecker.PROJECT_PAGE) }
            LinkRow("更新记录与历史版本", "Releases") { vm.openReleasePage() }
            LinkRow("开源许可（GPL v3）", "协议全文") { vm.openUrl(UpdateChecker.LICENSE_PAGE) }
            if (st.recentErrors.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("最近错误摘要（已脱敏）：", style = T.cap.copy(fontSize = 11.sp), color = D.ink3)
                Spacer(Modifier.height(4.dp))
                st.recentErrors.take(2).forEach { line ->
                    Text(
                        line,
                        style = T.micro.copy(fontSize = 10.sp),
                        color = D.ink2,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        EmptyHint("轻驭 ${appVersion()} · 单机版，不采集任何数据")
    }
}

/** 版本号只从安装包读，页面不写死，避免和 build.gradle.kts 对不上。 */
@Composable
private fun appVersion(): String {
    val ctx = LocalContext.current
    return remember {
        runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        }.getOrNull() ?: ""
    }
}

@Composable
private fun PinInput(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    Column(modifier) {
        Text(label, style = T.micro.copy(fontSize = 11.5.sp, letterSpacing = 0.2.sp), color = D.ink3)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(D.bg)
                .padding(horizontal = 13.dp, vertical = 11.dp)
        ) {
            var pinFocused by remember { mutableStateOf(false) }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = T.h2.copy(color = D.ink),
                cursorBrush = SolidColor(D.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().onFocusChanged { pinFocused = it.isFocused },
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty() && !pinFocused) Text("••••", style = T.h2, color = D.ink3, maxLines = 1)
                        inner()
                    }
                }
            )
        }
    }
}

@Composable
private fun PermCheckRow(title: String, status: String, ok: Boolean?, actionText: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            // 整行可点：原来只有右侧小徽标能点，点标题或空白处没反应。
            Modifier.fillMaxWidth().pressable { onAction() }.padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = T.capM.copy(fontSize = 13.sp), color = D.ink)
                Spacer(Modifier.height(2.dp))
                Text(
                    status,
                    style = T.cap.copy(fontSize = 11.sp),
                    color = when (ok) {
                        true -> D.accent
                        false -> D.warn
                        null -> D.ink3
                    }
                )
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(D.accentSoft)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(actionText, style = T.capM.copy(fontSize = 11.5.sp), color = D.accent)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
    }
}

@Composable
private fun LinkRow(title: String, actionLabel: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = T.capM.copy(fontSize = 13.sp), color = D.ink, modifier = Modifier.weight(1f))
        Text("$actionLabel ›", style = T.cap.copy(fontSize = 12.sp), color = D.accent)
    }
}

/** 设置备份的一个可选分组：id 与 SettingsIO 里的一致性由这两处常量对齐。 */
private data class BackupGroup(val id: String, val title: String, val sub: String, val icon: Int)

private val BACKUP_GROUPS = listOf(
    BackupGroup("look", "外观", "明暗模式、配色、桌面图标是否跟随配色", R.drawable.ic_v_sun),
    BackupGroup("quick", "首页快捷按钮", "首页那排快捷车控的顺序与内容", R.drawable.ic_v_gear),
    BackupGroup("ledger", "账本口径", "电池容量与电费单价", R.drawable.ic_v_chart),
    BackupGroup("poll", "轮询与离车", "刷新间隔、驻车后多久认定离车", R.drawable.ic_v_clock),
    BackupGroup("display", "显示与地图", "胎压单位、续航口径、地图偏好、自动检查更新", R.drawable.ic_v_gauge),
    BackupGroup("confirm", "六个确认开关", "解锁 / 后备箱 / 车窗 / 充电枪 / 小组件 / 磁贴", R.drawable.ic_v_shield)
)

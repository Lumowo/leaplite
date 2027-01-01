package cn.imartin.leaplite.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.openCarMap
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui

/** 外部快捷方式、通知仍传入原来的 route 字符串，应用内使用枚举。 */
enum class Destination(val route: String, val title: String, val icon: Int? = null) {
    Home("car", "首页", R.drawable.ic_tab_car),
    Climate("climate", "空调", R.drawable.ic_tab_climate),
    Energy("energy", "充电", R.drawable.ic_tab_energy),
    Records("records", "统计", R.drawable.ic_tab_records),
    More("more", "我的", R.drawable.ic_tab_more),
    Safety("safety", "安全"),
    Location("location", "车辆位置"),
    Remind("remind", "离车提醒"),
    Automate("automate", "自动化"),
    Diag("diag", "信号自检"),
    Dvr("dvr", "录像矫正"),
    History("history_all", "全部记录"),
    Ops("ops", "操作记录"),
    Settings("settings", "账号与车控"),
    AppSettings("app_settings", "应用与数据");

    companion object {
        val tabs = entries.filter { it.icon != null }
        fun fromRoute(route: String?) = entries.find { it.route == route } ?: Home
    }
}

internal fun List<Destination>.navigateTo(target: Destination): List<Destination> = when {
    target in Destination.tabs -> listOf(target)
    target in this -> take(indexOf(target) + 1)
    else -> this + target
}

@Composable
internal fun AppNavigation(
    st: Ui,
    vm: MainViewModel,
    startRoute: String?,
    onRouteHandled: () -> Unit
) {
    var path by rememberSaveable { mutableStateOf(listOf(Destination.Home)) }
    var section by rememberSaveable { mutableStateOf(HistoryTab.Charges) }
    val current = path.last()
    val go: (Destination) -> Unit = { path = path.navigateTo(it) }
    val back: () -> Unit = { if (path.size > 1) path = path.dropLast(1) }
    val history: (HistoryTab) -> Unit = {
        section = it
        go(Destination.History)
    }
    LaunchedEffect(startRoute) {
        if (startRoute != null) {
            val target = Destination.fromRoute(startRoute)
            if (target == Destination.History) section = HistoryTab.Charges
            go(target)
            onRouteHandled()
        }
    }
    LaunchedEffect(current) {
        when (current) {
            Destination.Energy -> vm.loadPlan(report = false)
            Destination.Records -> vm.loadTrend(report = false)
            Destination.Automate -> vm.reloadSceneLogs()
            Destination.Diag -> vm.refresh(false)
            else -> Unit
        }
    }
    BackHandler(path.size > 1, onBack = back)
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        if (path.size > 1) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(D.rIn))
                        .semantics { contentDescription = "返回" }.pressable(onClick = back),
                    contentAlignment = Alignment.Center
                ) { VIcon(R.drawable.ic_v_back, 21, D.ink) }
                Text(current.title, style = T.h2, color = D.ink)
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (current) {
                Destination.Home -> HomeScreen(st, vm, go)
                Destination.Climate -> ClimateScreen(st, vm)
                Destination.Energy -> EnergyScreen(st, vm)
                Destination.Records -> RecordsScreen(st, vm, history)
                Destination.More -> MoreScreen(st, vm, go)
                Destination.Safety -> SafetyScreen(st, vm)
                Destination.Location -> LocationScreen(st, vm) { lat, lon ->
                    if (!openCarMap(context, lat, lon, st.mapPreference)) {
                        vm.note("手机里没有能打开地图的应用")
                    }
                }
                Destination.Remind -> RemindScreen(st, vm)
                Destination.Automate -> AutomateScreen(st, vm, history)
                Destination.Diag -> DiagScreen(st.state, vm.repo)
                Destination.Dvr -> DvrCorrectScreen(vm)
                Destination.History -> HistoryAllScreen(st, vm, section)
                Destination.Ops -> OpsScreen(st, vm)
                Destination.Settings -> SettingsScreen(st, vm, vm.repo) {
                    vm.setWatching(false)
                    vm.logout()
                }
                Destination.AppSettings -> AppSettingsScreen(st, vm, go)
            }
        }
        BottomBar(path.first()) { tab ->
            if (current != tab) go(tab)
            else when (tab) {
                Destination.Home -> vm.refresh(report = true)
                Destination.Energy -> vm.loadPlan()
                Destination.Records -> vm.loadTrend()
                else -> vm.note("已经在「${tab.title}」这页了")
            }
        }
    }
}

@Composable
internal fun BottomBar(active: Destination, onSelect: (Destination) -> Unit) {
    val shape = RoundedCornerShape(29.dp)
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp)
            .padding(top = 4.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.widthIn(max = 616.dp).fillMaxWidth()
                .shadow(8.dp, shape, ambientColor = D.shadowSoft, spotColor = D.shadowSoft)
                .background(D.card.copy(alpha = 0.92f))
                .border(1.dp, Color.White.copy(alpha = if (D.isDark) 0.10f else 0.75f), shape)
                .selectableGroup().padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Destination.tabs.forEach { tab ->
                val selected = active == tab
                val tint by animateColorAsState(if (selected) D.accent else D.ink3, label = "tabTint")
                val background by animateColorAsState(
                    if (selected) D.accentSoft else Color.Transparent, label = "tabBackground"
                )
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(background)
                        .selectable(selected, role = Role.Tab) {
                            if (!selected) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(tab)
                        }
                        .heightIn(min = 48.dp).padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    VIcon(requireNotNull(tab.icon), 20, tint)
                    Spacer(Modifier.height(3.dp))
                    Text(tab.title, style = T.capM.copy(fontSize = 11.sp, lineHeight = 15.sp), color = tint)
                }
            }
        }
    }
}

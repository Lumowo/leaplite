package cn.imartin.leaplite.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.OpLog
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.data.Sample
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import java.util.Locale

@Composable
fun RecordsScreen(st: Ui, vm: MainViewModel) {
    val t = st.trend
    val now = System.currentTimeMillis()
    val week = Sample.within(st.history, 7, now)
    val days = Sample.dailyKm(week, 7, now)
    val km7 = days.sumOf { it.second.toDouble() }
    val peak = days.maxByOrNull { it.second }
    val socs = week.map { it.soc }
    val series = Sample.dailySoc(week, 7, now)
    val low = socs.minOrNull()
    val charges = Sample.chargeCount(week)
    val gain = week.zipWithNext().sumOf { (a, b) -> (b.soc - a.soc).coerceAtLeast(0) }

    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("记录", style = T.h1.copy(fontSize = 19.sp), color = D.ink)
                Spacer(Modifier.height(5.dp))
                Text(
                    "近 7 天 · 只存本机 · 不上传",
                    style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.1.sp),
                    color = D.ink3
                )
            }
            Text(
                if (st.trendBusy) "更新中…" else "更新",
                style = T.capM.copy(fontSize = 13.sp),
                color = if (st.trendBusy) D.ink3 else D.accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(D.accentSoft)
                    .pressable(enabled = !st.trendBusy) { vm.loadTrend() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        Gap(12)

        // 电量主图
        HeroCard(pad = 16) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            if (socs.isEmpty()) "—" else "${socs.last()}",
                            style = T.numBig.copy(fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-1).sp),
                            color = D.onStage
                        )
                        Text("%", style = T.capM, color = D.onStage2, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "当前电量 · 期间最低 ${low ?: "—"}%",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.2.sp),
                        color = D.ink3
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "充电 $charges 次",
                        style = T.capM.copy(fontSize = 11.sp),
                        color = D.accent
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "本机 +$gain% · 存 ${week.size} 点",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (series.size < 2) {
                Text(
                    "数据还不够画曲线：每刷新一次记一个点，10 分钟内只算一个。",
                    style = T.cap,
                    color = D.ink3
                )
            } else {
                SparkArea(series.map { it.second }, D.accent, height = 62, floor = 0f)
                XRow(series.map { it.first })
            }
        }
        Gap(10)

        // 操作记录紧跟电量主图：这是"我点过什么"的账，不该压到页面最底下
        OpCard(st, vm)
        Gap(10)

        // 四格
        VCard(pad = 12) {
            MiniStats(
                listOf(
                    MiniSpec(R.drawable.ic_v_chart, String.format(Locale.CHINA, "%.0f", km7), "km", "本机记录"),
                    MiniSpec(
                        R.drawable.ic_v_bolt,
                        t?.hundredKmEc?.let { String.format(Locale.CHINA, "%.1f", it) } ?: "—",
                        "",
                        "kWh/100km"
                    ),
                    MiniSpec(
                        R.drawable.ic_v_wave,
                        t?.let {
                            String.format(Locale.CHINA, "%.1f", (it.driverEc ?: 0.0) + (it.acEc ?: 0.0) + (it.otherEc ?: 0.0))
                        } ?: "—",
                        "kWh",
                        "上周总耗电"
                    ),
                    MiniSpec(R.drawable.ic_v_clock, "${t?.deliveryDays ?: 0}", "天", "车龄")
                )
            )
        }
        Gap(10)

        // 每日里程
        VCard(pad = 13) {
            CardHead(
                "每日里程",
                peak?.let { if (it.second > 0) "峰值 ${it.second.toInt()} km · ${it.first}" else "还没有里程" }
            )
            BarsRow(days.map { it.second })
            XRow(days.map { it.first })
            if (km7 <= 0.0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "里程柱靠每次刷新的总里程差值算，跑两天就有了。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }
        Gap(10)

        // 上周能耗拆分
        VCard(pad = 13) {
            CardHead("上周能耗拆分", t?.rank?.let { r -> "超过 " + r.trimEnd('%') + "% 车主" } ?: "云端周报")
            val driver = t?.driverEc ?: 0.0
            val ac = t?.acEc ?: 0.0
            val other = t?.otherEc ?: 0.0
            val total = driver + ac + other
            if (total <= 0.0) {
                Text("云端暂未返回上周数据。", style = T.cap, color = D.ink3)
            } else {
                EnergyPart("驱动", R.drawable.ic_v_wind, driver, total, first = true)
                EnergyPart("空调", R.drawable.ic_v_temp, ac, total)
                EnergyPart("其它", R.drawable.ic_v_bolt, other, total)
            }
        }
        Gap(10)

        // 近六周电耗
        VCard(pad = 13) {
            CardHead("近六周百公里电耗", t?.weekly?.lastOrNull()?.let {
                String.format(Locale.CHINA, "本周 %.1f", it.second)
            })
            val w = t?.weekly?.takeLast(6) ?: emptyList()
            if (w.isEmpty()) {
                Text("云端暂未返回周明细。", style = T.cap, color = D.ink3)
            } else {
                BarsRow(w.map { it.second.toFloat() }, maxHeight = 46)
                XRow(w.map { it.first.takeLast(5) })
            }
        }
        Gap(10)

        // 月度账本：本机 SQLite，按天存快照，按月聚合
        VCard(pad = 13) {
            val months = st.ledger
            val cur = months.lastOrNull()
            CardHead(
                "月度账本",
                if (st.ledgerDays >= 2) "本机 ${st.ledgerDays} 天记录" else "攒两天就有",
                icon = R.drawable.ic_v_chart
            )
            if (months.isEmpty()) {
                Text(
                    "每天第一次刷新会记一条里程与电量快照，攒两天就能算出这个月跑了多少。数据只存本机 SQLite。",
                    style = T.cap.copy(fontSize = 12.sp),
                    color = D.ink3
                )
            } else {
                BarsRow(months.map { it.km.toFloat() }, maxHeight = 50)
                XRow(months.map { it.label })
                Spacer(Modifier.height(8.dp))
                MiniStats(
                    listOf(
                        MiniSpec(R.drawable.ic_v_gear, "${cur?.km?.toInt() ?: 0}", "km", "本月里程"),
                        MiniSpec(R.drawable.ic_v_clock, "${cur?.days ?: 0}", "天", "记录天"),
                        MiniSpec(R.drawable.ic_v_bolt, String.format(Locale.CHINA, "%.0f", cur?.kwh ?: 0.0), "kWh", "估算充电"),
                        MiniSpec(R.drawable.ic_v_battery, String.format(Locale.CHINA, "%.0f", cur?.fee ?: 0.0), "元", "估算电费")
                    )
                )
                st.ledgerYear?.let { y ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${y.label}累计 ${y.km.toInt()} km · 估算充电 ${String.format(Locale.CHINA, "%.0f", y.kwh)} kWh（约 ${String.format(Locale.CHINA, "%.0f", y.fee)} 元）",
                        style = T.cap.copy(fontSize = 12.sp),
                        color = D.ink
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "里程＝相邻两天总里程的差加起来；充电量按电量涨了多少个百分点估算（一次满充约 " +
                        "${st.packKwh.toInt()} 度电），电费按 " +
                        String.format(Locale.CHINA, "%.2f", st.priceYuan) +
                        " 元/度算。这两个数在设置里能改。中间隔了 3 天以上就不算充电，都是本机估算，不是车上的电表。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }
        Gap(14)
        EmptyHint("逐条行程官方已按规定下线，云端取不到")
    }
}

@Composable
private fun EnergyPart(label: String, icon: Int, value: Double, total: Double, first: Boolean = false) {
    Column(Modifier.fillMaxWidth()) {
        if (!first) Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            VIcon(icon, 14, D.ink2)
            Spacer(Modifier.width(7.dp))
            Text(label, style = T.cap, color = D.ink, modifier = Modifier.weight(1f))
            Text(
                String.format(Locale.CHINA, "%.1f kWh · %.0f%%", value, value / total * 100),
                style = T.cap,
                color = D.ink2
            )
        }
        Spacer(Modifier.height(5.dp))
        Bar((value / total).toFloat(), height = 5)
    }
}

@Composable
fun RemindScreen(st: Ui, vm: MainViewModel) {
    var flags by remember { mutableStateOf(vm.remindFlags()) }
    fun flip(key: String, v: Boolean) {
        flags = flags + (key to v)
        vm.setRemindFlag(key, v)
    }
    val s = st.state
    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_bell, 20, D.accent)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("离车提醒", style = T.h1.copy(fontSize = 19.sp), color = D.ink)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (st.watching) "值守中 · 通知栏常驻" else "未开启值守",
                    style = T.micro.copy(fontSize = 11.sp),
                    color = if (st.watching) D.accent else D.ink3
                )
            }
            PillToggle(checked = st.watching) { vm.setWatching(it) }
        }
        Gap(12)

        // 舞台：状态 + 四项实时检查
        HeroCard(pad = 16) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(D.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) { VIcon(R.drawable.ic_v_bell, 20, D.accent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "离开后自动检查",
                        style = T.capM.copy(fontSize = 14.sp),
                        color = D.onStage
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "驻车 90 秒后判定，异常才推一条通知",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
            }
            Spacer(Modifier.height(13.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckCell("门锁", R.drawable.ic_v_lock, s?.locked == true, if (s?.locked == true) "已锁" else "未锁", Modifier.weight(1f))
                CheckCell("车窗", R.drawable.ic_v_window, (s?.windowsOpen ?: 0) == 0, if ((s?.windowsOpen ?: 0) == 0) "已关" else "${s?.windowsOpen} 扇开", Modifier.weight(1f))
                CheckCell("尾门", R.drawable.ic_v_trunk, s?.trunkOpen != true, if (s?.trunkOpen == true) "开着" else "已关", Modifier.weight(1f))
                CheckCell("胎压", R.drawable.ic_v_tire, s?.tireAlarm != true, if (s?.tireAlarm == true) "报警" else "正常", Modifier.weight(1f))
            }
        }
        Gap(10)

        // 检查项目
        VCard(pad = 13) {
            CardHead("检查项目", "${flags.count { it.value }} 项已开启")
            RemindRow("车门未锁", "解锁后一直没锁", R.drawable.ic_v_lock, flags["lock"] == true) { flip("lock", it) }
            RemindRow("车窗未关", "任一车窗未关到位", R.drawable.ic_v_window, flags["window"] == true) { flip("window", it) }
            RemindRow("后备箱未关", "尾门开着离车", R.drawable.ic_v_trunk, flags["trunk"] == true) { flip("trunk", it) }
            RemindRow("胎压异常", "低于 2.0 bar 或报警位", R.drawable.ic_v_tire, flags["tire"] == true) { flip("tire", it) }
            RemindRow("低电量", "30% / 20% / 10% 三档", R.drawable.ic_v_battery, flags["soc"] == true) { flip("soc", it) }
            RemindRow("充电完成或中断", "充完、意外停止", R.drawable.ic_v_bolt, flags["charge"] == true) { flip("charge", it) }
        }
        Gap(10)

        // 手动动作
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ActCard(
                title = "现在检查一次",
                sub = "立即读一遍车况",
                icon = R.drawable.ic_v_refresh,
                primary = true,
                modifier = Modifier.weight(1f)
            ) { vm.refresh() }
            ActCard(
                title = "上锁 + 关窗",
                sub = "一次收尾",
                icon = R.drawable.ic_v_window,
                modifier = Modifier.weight(1f)
            ) { vm.lockAndCloseWindows() }
        }
        Gap(10)

        VCard(pad = 13) {
            CardHead("后台怎么跑的")
            Text(
                "驻车且车速为 0 持续 90 秒后开始判定；门未锁、窗未关、后备箱开着任一条成立就推一条通知，恢复正常自动消失。",
                style = T.cap,
                color = D.ink2
            )
            Spacer(Modifier.height(9.dp))
            Text(
                "轮询间隔",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(6.dp))
            Seg(
                listOf("30 秒", "60 秒", "120 秒"),
                when (st.pollSec) {
                    30 -> 0
                    120 -> 2
                    else -> 1
                }
            ) { i -> vm.setPoll(listOf(30, 60, 120)[i]) }
            Spacer(Modifier.height(8.dp))
            Text(
                "现在每 ${st.pollSec} 秒读一次车况。调快更灵敏、更费流量和电；调慢省电，但漏看的时间会长一点。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }
        Gap(14)
        EmptyHint(if (st.watching) "值守中 · 通知栏常驻" else "未开启值守")
    }
}

@Composable
private fun CheckCell(label: String, icon: Int, ok: Boolean, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (ok) Color(0x0FFFFFFF) else D.warn.copy(alpha = 0.14f))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VIcon(icon, 16, if (ok) D.accent else D.warn)
        Spacer(Modifier.height(5.dp))
        Text(value, style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.sp), color = if (ok) D.onStage else D.warn)
        Spacer(Modifier.height(2.dp))
        Text(label, style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp), color = D.ink3)
    }
}

@Composable
private fun RemindRow(title: String, sub: String, icon: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    VRow(title, icon) {
        Text(
            sub,
            style = T.micro.copy(fontSize = 9.5.sp, letterSpacing = 0.sp),
            color = D.ink3,
            modifier = Modifier.padding(end = 10.dp)
        )
        PillToggle(checked = on, onChange = onChange)
    }
}

@Composable
fun SettingsScreen(st: Ui, vm: MainViewModel, repo: Repo, onLogout: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    // 系统文件选择器：读回导出的 CSV 文本再交给账本合并
    val pickCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()
        if (text.isNullOrBlank()) vm.note("读不到这个文件，换个位置再试")
        else vm.importLedger(text)
    }
    Screen {
        VCard(pad = 14) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(D.accentSoft),
                    contentAlignment = Alignment.Center
                ) { VIcon(R.drawable.ic_v_gear, 20, D.accent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("单机版", style = T.capM.copy(fontSize = 14.sp), color = D.ink)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "开锁、开空调这类操作都用这 4 位密码确认，密码只存在本机",
                        style = T.cap.copy(fontSize = 11.5.sp),
                        color = D.ink3
                    )
                }
            }
        }

        Gap(10)
        VCard(pad = 14) {
            CardHead(
                "外观",
                if (st.dark) "当前黑夜" else "当前白天",
                accent = true,
                icon = R.drawable.ic_v_sun
            )
            Seg(
                listOf("跟随系统", "白天", "黑夜"),
                selected = st.themeMode,
                onSelect = { vm.setTheme(it) }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                when (st.themeMode) {
                    2 -> "黑夜：近黑底 + 亮绿强调，晚上不刺眼，和图标同一套色。"
                    1 -> "白天：灰白底 + 墨绿强调，阳光下最清楚。"
                    else -> "跟随系统：系统开深色就变黑夜，关掉就回白天。"
                },
                style = T.cap.copy(fontSize = 12.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (st.themeMode == 0) "桌面小组件也跟随系统：系统切深色后，小组件会在下次刷新（最多半小时）换深色底。"
                else "桌面小组件跟这里的选择走，不会跟随系统自动变；想让它夜里变暗就切到「跟随系统」。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        Gap(10)
        VCard(pad = 14) {
            CardHead("操作密码", if (st.pinSet) "已设置" else "未设置", accent = st.pinSet, icon = R.drawable.ic_v_shield)
            Row {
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

        Gap(10)
        VCard(pad = 14) {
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
                                    if (v.plate.isNotEmpty()) append(" · ${v.plate}")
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
                val spec = cn.imartin.leaplite.data.CarModel.of(
                    st.vehicles.firstOrNull { it.vin == repo.vin() } ?: st.vehicles.firstOrNull()
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "当前按 ${spec.code} ${spec.seatText} 显示：五座车不出三排座椅，能烧油的版本才出油箱卡。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
        }

        Gap(10)
        VCard(pad = 14) {
            CardHead("数据导出", if (st.ledgerDays > 0) "${st.ledgerDays} 天记录" else "还没有记录", icon = R.drawable.ic_v_chart)
            Text(
                "把本机记录导成 CSV 表格（Excel 能直接打开）：每天的里程和电量、每次充电的明细、算出来的充电历史。换手机或清数据前先导一份。",
                style = T.cap.copy(fontSize = 12.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(D.accent)
                    .clickable { vm.exportLedger() }
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                VIcon(R.drawable.ic_v_msg, 15, D.onAccent)
                Spacer(Modifier.width(7.dp))
                Text("导出账本 CSV", style = T.capM, color = D.onAccent)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "导出后走系统分享面板，可以存到手机文件、发微信或飞书；文件带 UTF-8 BOM，Excel 双击不乱码。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(9.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(D.accentSoft)
                    .clickable { pickCsv.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/csv", "application/vnd.ms-excel")) }
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                VIcon(R.drawable.ic_v_refresh, 15, D.accent)
                Spacer(Modifier.width(7.dp))
                Text("从 CSV 导入恢复", style = T.capM, color = D.accent)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "只认「每日快照」和「充电采样」两段；同一天、同一时刻的记录已经存在就跳过，重复导入不会翻倍。换手机装好后先导这一份。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        Gap(10)
        VCard(pad = 14) {
            CardHead(
                "账本口径",
                "${st.packKwh.toInt()} kWh · ${String.format(Locale.CHINA, "%.2f", st.priceYuan)} 元/度",
                icon = R.drawable.ic_v_bolt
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
            VRow("电费单价", R.drawable.ic_v_bolt) {
                Text(
                    String.format(Locale.CHINA, "%.2f 元/度", st.priceYuan),
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = D.ink
                )
                Spacer(Modifier.width(8.dp))
                MiniStep("−", st.priceYuan > 0.1) { vm.setPrice(st.priceYuan - 0.05) }
                Spacer(Modifier.width(6.dp))
                MiniStep("+", st.priceYuan < 3.0) { vm.setPrice(st.priceYuan + 0.05) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "只影响本机账本的估算：容量决定「充了多少度」，单价决定「花了多少钱」。C10 是 69.9 kWh，家充常见 0.5–0.6 元/度，快充 1.2–1.8 元/度。改完账本立刻按新口径重算。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }

        Gap(10)
        VCard(pad = 14) {
            CardHead("首页快捷按钮", "四个图标位", icon = R.drawable.ic_v_bell)
            Text(
                "首页那排图标块，改成你最常用的动作。",
                style = T.cap.copy(fontSize = 12.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(12.dp))
            (0..3).forEach { i ->
                val cur = st.quick.getOrNull(i) ?: listOf("find", "trunk", "window", "remind")[i]
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "第 ${i + 1} 个",
                        style = T.capM.copy(fontSize = 12.sp),
                        color = D.accent
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(quickLabel(cur), style = T.cap.copy(fontSize = 12.sp), color = D.ink2)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QUICK_IDS.forEach { id ->
                        Chip(quickShort(id), cur == id) { vm.setQuick(i, id) }
                    }
                }
                if (i < 3) Spacer(Modifier.height(14.dp))
            }
        }

        Gap(10)
        VCard(pad = 14) {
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
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Btn("退出登录", primary = false) { onLogout() }
        }
        Gap(14)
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
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = T.h2.copy(color = D.ink),
                cursorBrush = SolidColor(D.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                decorationBox = { inner ->
                    if (value.isEmpty()) Text("••••", style = T.h2, color = D.ink3)
                    inner()
                }
            )
        }
    }
}

private val SIG: Map<String, String> = mapOf(
    "2" to "经度", "3" to "纬度", "1" to "车端时间",
    "100003" to "电量%", "1204" to "电量(整)", "2188" to "续航", "3260" to "续航(高速标准)",
    "1318" to "总里程", "1319" to "车速", "1010" to "档位",
    "1298" to "门锁", "1277" to "主驾门", "1278" to "副驾门", "1279" to "左后门", "1280" to "右后门",
    "1281" to "后备箱", "1693" to "窗1", "1694" to "窗2", "1695" to "窗3", "1696" to "窗4",
    "644" to "窗开度左前", "865" to "窗开度右前", "645" to "窗开度左后", "866" to "窗开度右后",
    "1724" to "遮阳帘", "1718" to "天窗",
    "2646" to "胎压左前", "2653" to "胎压右前", "2660" to "胎压左后", "2667" to "胎压右后",
    "2641" to "胎压报左前", "2648" to "胎压报右前", "2655" to "胎压报左后", "2662" to "胎压报右后",
    "1149" to "充电枪", "1177" to "充电电压", "1178" to "充电电流", "1200" to "剩余充电分钟",
    "1182" to "电池最低温", "1186" to "电池加热", "48" to "健康充电",
    "1938" to "空调开关", "3713" to "空调模式", "2183" to "设定温度左", "2184" to "设定温度右",
    "1349" to "车内温度", "1941" to "风量", "1943" to "内外循环", "1945" to "前挡除霜",
    "2100" to "主驾加热", "2101" to "主驾通风", "2118" to "副驾加热", "2119" to "副驾通风",
    "1816" to "方向盘加热", "1624" to "方向盘余时", "49" to "左镜加热", "50" to "右镜加热",
    "3636" to "停车监控", "3638" to "驻车照片", "1255" to "防盗",
    "1348" to "加热功率", "3736" to "充满截断", "3737" to "预约跳过",
    "1946" to "后风挡加热", "1197" to "直流快充枪", "1480" to "电子手刹",
    "2669" to "极速降温中", "2681" to "极速升温中", "1258" to "整车就绪", "1944" to "车辆状态码",
    "1879" to "二排左加热", "1880" to "二排右加热", "3727" to "二排左通风", "3728" to "二排右通风",
    "12276" to "三排左加热", "12277" to "三排右加热",
    "47" to "充电插枪", "1256" to "远程会话", "1939" to "空调模式(旧)",
    "2189" to "泊车辅助", "2190" to "纬度2", "2191" to "经度2",
    "12054" to "限速开关", "6047" to "限速单位", "6048" to "限速值",
    "2956" to "燃油加热档",
    "3235" to "油量%", "3263" to "油量毫升",
    "3257" to "纯电续航(城市标准)", "3256" to "燃油续航(城市标准)", "3258" to "综合续航(城市标准)",
    "3259" to "燃油续航(高速标准)", "3261" to "综合续航(高速标准)", "3262" to "续航标准编号",
    "sts" to "车端上报时刻"
)

@Composable
fun DiagScreen(s: cn.imartin.leaplite.data.CarState?, repo: Repo) {
    var hidden by remember { mutableStateOf(repo.store.hiddenSignals) }
    val raw = s?.raw ?: emptyMap()
    Screen {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VIcon(R.drawable.ic_v_chart, 20, D.accent)
            Spacer(Modifier.width(9.dp))
            Column {
                Text("数据自检", style = T.h1.copy(fontSize = 19.sp), color = D.ink)
                Spacer(Modifier.height(3.dp))
                Text("点一下把本车没有的数据标灰", style = T.micro.copy(fontSize = 11.sp), color = D.ink3)
            }
        }
        Gap(14)
        HeroCard(pad = 16) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${raw.size}", style = T.numBig.copy(fontSize = 30.sp), color = D.onStage)
                Text(
                    " 项数据",
                    style = T.cap,
                    color = D.onStage2,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "车端上报时刻 ${s?.sts?.toLong() ?: 0}",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }
        Gap(10)
        VCard(pad = 8) {
            val keys = raw.keys.sortedBy { it.toIntOrNull() ?: 999999 }
            if (keys.isEmpty()) EmptyHint("还没有读到车况")
            keys.forEachIndexed { idx, k ->
                val isHidden = hidden.contains(k)
                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = if (isHidden) hidden - k else hidden + k
                            hidden = next
                            repo.store.hiddenSignals = next
                        }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        SIG[k] ?: "未命名数据",
                        style = T.capM.copy(fontSize = 12.sp),
                        color = if (isHidden) D.ink3 else D.ink,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "#$k",
                        style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp),
                        color = D.ink3,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Text(
                        String.format(Locale.CHINA, "%.2f", raw[k] ?: 0.0),
                        style = T.capM.copy(fontSize = 12.sp),
                        color = if (isHidden) D.ink3 else D.accent
                    )
                }
            }
        }
        Gap(14)
        EmptyHint("已命名 ${raw.keys.count { SIG.containsKey(it) }}/${raw.size} 项 · 标灰 ${hidden.size} 项")
    }
}
















/** 设置行里的小步进键：30dp 圆点，比 Kit 的 44dp StepButton 更适合塞进一行。 */
@Composable
private fun MiniStep(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (enabled) D.bg else D.bg.copy(alpha = 0.5f))
            .pressable(enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = T.capM, color = if (enabled) D.ink else D.ink3)
    }
}

/** 一条记录落在哪一天：今天的只写时分，更早的带上月日，别让"08:12"骗人。 */
private fun opTime(ts: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = ts }
    val n = java.util.Calendar.getInstance()
    val hm = String.format(Locale.CHINA, "%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
    val sameDay = c.get(java.util.Calendar.YEAR) == n.get(java.util.Calendar.YEAR) &&
        c.get(java.util.Calendar.DAY_OF_YEAR) == n.get(java.util.Calendar.DAY_OF_YEAR)
    return if (sameDay) hm
    else String.format(Locale.CHINA, "%d/%d %s", c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH), hm)
}

private fun opKind(kind: String): String = when (kind) {
    "cmd" -> "车控指令"
    "read" -> "读取车况"
    "setting" -> "设置"
    "io" -> "账本导入导出"
    "auth" -> "账号"
    else -> kind
}

private fun opResult(ok: Int): Pair<Color, String> = when (ok) {
    1 -> D.accent to "成功"
    0 -> D.danger to "失败"
    else -> D.warn to "未确认"
}

/**
 * 操作记录：这台 App 究竟替你做过什么，一条条留着。
 * 车控发出去就收不回来，事后能翻"那次我到底点没点、成没成"比什么都要紧；
 * 默认只翻失败和未确认的（成功记录太多，会把真正要看的淹掉），要全量再点一下。
 */
@Composable
private fun OpCard(st: Ui, vm: MainViewModel) {
    val ctx = LocalContext.current
    // 默认就把话全摆出来：1.50 之前默认「只看异常」，正常操作全被折叠，
    // 点了一堆按钮进来只看到一句「没有失败或未确认的记录」，等于白记
    var onlyBad by remember { mutableStateOf(false) }
    var open by remember(onlyBad) { mutableStateOf(-1) }
    var askClear by remember { mutableStateOf(false) }
    val bad = st.ops.count { it.ok != 1 }
    val rows = if (onlyBad) st.ops.filter { it.ok != 1 } else st.ops
    // 进页面就重读一次：别让上一次会话留下的旧列表冒充这次
    LaunchedEffect(Unit) { vm.reloadOps() }

    VCard(pad = 14) {
        CardHead(
            "操作记录",
            trailing = when {
                st.ops.isEmpty() -> "暂无"
                else -> "${st.ops.size} 条 · 最近 ${opTime(st.ops.first().ts)}"
            },
            accent = bad > 0
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OpChip("全部 ${st.ops.size}", !onlyBad) { onlyBad = false }
            Spacer(Modifier.width(8.dp))
            OpChip("只看异常 $bad", onlyBad) { onlyBad = true }
            Spacer(Modifier.weight(1f))
            if (st.ops.isNotEmpty()) {
                Text(
                    "清空",
                    style = T.cap.copy(fontSize = 12.sp),
                    color = D.ink2,
                    modifier = Modifier
                        .clip(CircleShape)
                        .pressable { askClear = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (rows.isEmpty()) {
            Text(
                if (st.ops.isEmpty()) "还没有记录。车控、刷新、改设置、登录都会在这里留一条。"
                else "没有失败或未确认的记录，最近这些操作都成了。",
                style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        } else {
            rows.take(60).forEachIndexed { i, o ->
                val expanded = open == i
                val (tint, word) = opResult(o.ok)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .pressable { open = if (expanded) -1 else i }
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            opTime(o.ts),
                            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                            color = D.ink3,
                            modifier = Modifier.width(50.dp)
                        )
                        Text(
                            o.label,
                            style = T.cap.copy(fontSize = 12.5.sp),
                            color = D.ink,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            word,
                            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                            color = tint,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tint.copy(alpha = 0.12f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (expanded) {
                        Spacer(Modifier.height(7.dp))
                        Text(
                            opKind(o.kind) + (if (o.detail.isNullOrBlank()) "" else " · ${o.detail}"),
                            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                            color = D.ink2
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "复制这条",
                            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                            color = D.accent,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(D.accentSoft)
                                .pressable {
                                    val line = "${opTime(o.ts)} ${opKind(o.kind)} ${o.label} $word" +
                                        (if (o.detail.isNullOrBlank()) "" else "：${o.detail}")
                                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                        as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("轻驭", line))
                                    android.widget.Toast
                                        .makeText(ctx, "已复制", android.widget.Toast.LENGTH_SHORT)
                                        .show()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
        Text(
            "只存本机，失败和未确认的会一直留着；随月度账本一起导出 CSV。",
            style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
            color = D.ink3,
            modifier = Modifier.padding(top = 6.dp)
        )
    }

    if (askClear) {
        ConfirmDialog(
            title = "清空操作记录",
            body = "只删本机这张表，车和云端都不受影响。清空后这段时间点过什么就再也查不到了。",
            okText = "清空",
            onOk = {
                askClear = false
                vm.clearOps()
            },
            onCancel = { askClear = false }
        )
    }
}

@Composable
private fun OpChip(text: String, on: Boolean, tap: () -> Unit) {
    Text(
        text,
        style = T.micro.copy(fontSize = 11.sp, letterSpacing = 0.sp),
        color = if (on) Color.White else D.ink2,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (on) D.accent else D.line)
            .pressable { tap() }
            .padding(horizontal = 11.dp, vertical = 5.dp)
    )
}
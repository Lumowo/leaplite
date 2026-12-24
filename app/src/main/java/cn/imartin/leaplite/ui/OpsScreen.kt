package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.OpLog
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import java.util.Calendar
import java.util.Locale

/**
 * 操作记录单独一页：这台 App 究竟替你做过什么，成没成，全在这。
 *
 * 1.48–1.51 把它当记录页里的一张卡，得滚下去才看得见，等于没做；这一版独立成页，
 * 从「更多 › 操作记录」进，顶部先给结论（共几条、几条异常），再给流水。
 * 车控发出去就收不回来，事后能翻"那次我到底点没点、成没成"比什么都要紧。
 */
@Composable
fun OpsScreen(st: Ui, vm: MainViewModel) {
    val ctx = LocalContext.current
    var onlyBad by remember { mutableStateOf(false) }
    var open by remember(onlyBad) { mutableStateOf(-1) }
    var askClear by remember { mutableStateOf(false) }

    // 进页面重读一次，别让上次会话留下的列表冒充这次
    LaunchedEffect(Unit) { vm.reloadOps() }

    val total = remember(st.ops) { Ledger.opCount(ctx, vm.repo.vin()) }
    val bad = st.ops.count { it.ok != 1 }
    val rows = if (onlyBad) st.ops.filter { it.ok != 1 } else st.ops

    Screen {
        // 一句话结论：先告诉人这张表是活的还是空的
        VCard(pad = 14) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (total <= 0) "还没有记录" else "本机共 $total 条",
                        style = T.h2.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                        color = D.ink
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        when {
                            total <= 0 -> "车控、刷新、改设置、登录都会在这里留一条"
                            st.ops.isEmpty() -> "这个列表还没读出来，点「重读」"
                            else -> "最近 ${st.ops.size} 条 · 最近一次 ${opTime(st.ops.first().ts)}"
                        },
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
                Text(
                    "重读",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.accent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(D.accentSoft)
                        .pressable { vm.reloadOps() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            if (bad > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "$bad 条失败或未确认，点下面「只看异常」看是哪些",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.warn
                )
            }
        }

        Gap(9)
        Seg(
            listOf("全部 ${st.ops.size}", "只看异常 $bad"),
            if (onlyBad) 1 else 0
        ) { i -> onlyBad = i == 1 }

        Gap(9)
        VCard(pad = 14) {
            CardHead("记录明细", if (onlyBad) "只看异常 · ${rows.size} 条" else "${rows.size} 条")
            if (rows.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (st.ops.isEmpty()) "还没有记录，回首页点一下刷新就会出现一条"
                        else "没有失败或未确认的记录，最近这些都成了",
                        style = T.cap.copy(fontSize = 12.sp),
                        color = D.ink3
                    )
                }
            } else {
                rows.forEachIndexed { i, o ->
                    OpRow(
                        o = o,
                        expanded = open == i,
                        onTap = { open = if (open == i) -1 else i },
                        onCopy = { vm.note("已复制") }
                    )
                }
            }
        }

        if (st.ops.isNotEmpty()) {
            Gap(9)
            Text(
                "清空只删本机这张表，车和云端都不受影响。记录随月度账本一起导出 CSV。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
            Spacer(Modifier.height(10.dp))
            Btn("清空操作记录", primary = false) { askClear = true }
        }
        Gap(9)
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

/** 一行记录：时间 · 做了什么 · 结果；点开看类别、原因，并能复制整条。 */
@Composable
internal fun OpRow(o: OpLog, expanded: Boolean, onTap: () -> Unit, onCopy: () -> Unit) {
    val ctx = LocalContext.current
    val (tint, word) = opResult(o.ok)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .pressable { onTap() }
            .padding(vertical = 11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                opTime(o.ts),
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3,
                modifier = Modifier.width(66.dp)
            )
            Text(
                o.label,
                style = T.cap.copy(fontSize = 12.sp),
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
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            onCopy()
                        }
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                )
            }
        }
    }
}

/** 今天的只写时分，更早的带月日，别让「08:12」骗人。 */
private fun opTime(ts: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = ts }
    val n = Calendar.getInstance()
    val hm = String.format(Locale.CHINA, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    val sameDay = c.get(Calendar.YEAR) == n.get(Calendar.YEAR) &&
        c.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) hm
    else String.format(Locale.CHINA, "%d/%d %s", c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), hm)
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

package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui

/**
 * 操作记录列表本体：筛选、明细、清空。
 * 「我的 › 操作记录」独立页和「记录」总页共用这一份，两处逻辑不要各自漂。
 */
@Composable
internal fun OpsFilterList(st: Ui, vm: MainViewModel) {
    var onlyBad by remember { mutableStateOf(false) }
    var open by remember(onlyBad) { mutableStateOf(-1) }
    var askClear by remember { mutableStateOf(false) }

    val bad = st.ops.count { it.ok != 1 }
    val rows = if (onlyBad) st.ops.filter { it.ok != 1 } else st.ops

    Seg(listOf("全部 ${st.ops.size}", "只看异常 $bad"), if (onlyBad) 1 else 0) { i -> onlyBad = i == 1 }
    Gap(8)
    VCard(pad = 12) {
        CardHead("记录明细", if (onlyBad) "只看异常 · ${rows.size} 条" else "${rows.size} 条")
        if (rows.isEmpty()) {
            EmptyState(
                text = if (st.ops.isEmpty()) "还没有记录" else "没有失败或未确认的记录",
                sub = if (st.ops.isEmpty()) "回首页点一下刷新，或者做一次车控，这里就会留一条" else "最近这些指令都成功了",
                icon = R.drawable.ic_v_msg,
                compact = true
            )
        } else {
            rows.forEachIndexed { i, o ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 66.dp).height(1.dp).background(D.line))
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
        Gap(8)
        Btn("清空操作记录") { askClear = true }
    }
    if (askClear) {
        ConfirmDialog(
            title = "清空操作记录",
            body = "只删除本机操作日志，不影响车辆云端，清空后无法恢复。",
            okText = "清空",
            onOk = {
                askClear = false
                vm.clearOps()
            },
            onCancel = { askClear = false }
        )
    }
}

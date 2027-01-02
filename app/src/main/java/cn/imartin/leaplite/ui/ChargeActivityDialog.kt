package cn.imartin.leaplite.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import cn.imartin.leaplite.data.ChargeActivityFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 充电活动弹窗：点开才抓一次，抓到的只存本机。
 *
 * 这里不报名、不判定奖励——报名和发放在供电公司那边，
 * 弹窗只负责把“最近有什么活动、去哪看”摆到眼前，别让人翻公众号历史。
 */
@Composable
internal fun ChargeActivityDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf(ChargeActivityFeed.cached(ctx)) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    fun load() {
        if (busy) return
        busy = true
        scope.launch {
            val s = withContext(Dispatchers.IO) { ChargeActivityFeed.fetch() }
            ChargeActivityFeed.save(ctx, s)
            snap = s
            note = s.note.ifBlank { null }
            busy = false
        }
    }

    LaunchedEffect(Unit) { if (snap == null) load() }

    fun open(url: String) {
        if (url.isBlank()) {
            tip(ctx, "这条没有可打开的链接")
            return
        }
        val ok = runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        }.isSuccess
        if (!ok) tip(ctx, "没有能打开这个链接的应用")
    }

    val shape = RoundedCornerShape(D.rSheet)
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 690.dp)
                .shadow(24.dp, shape, clip = false, ambientColor = D.shadowSoft, spotColor = D.shadowSpot)
                .clip(shape)
                .background(D.card)
                .border(1.dp, D.line, shape)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "充电活动",
                        style = T.h2.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        color = D.ink
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "多个活动合并列出，点开才抓一次",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
                Text(
                    "关闭",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(D.accentSoft)
                        .pressable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    "报名在「国网安徽电力」服务号 → 慧生活 → 皖美充电",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.accent
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "先报名、再在活动时段内充电才算数；奖励由供电公司预存到用电户号，App 只帮你看活动。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                    color = D.ink2
                )
            }

            Spacer(Modifier.height(14.dp))
            DetailSectionTitle(
                "抓到的活动",
                when {
                    busy -> "抓取中"
                    snap == null -> "还没抓过"
                    else -> "${snap?.items?.size ?: 0} 条"
                }
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .padding(horizontal = 12.dp)
            ) {
                val items = snap?.items ?: emptyList()
                when {
                    busy && items.isEmpty() -> DetailEmptyText("正在抓最新活动…")
                    items.isEmpty() -> DetailEmptyText(
                        note ?: "还没有抓到条目，点下面的「重新抓取」再试一次。"
                    )
                    else -> items.forEachIndexed { i, item ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .pressable { open(item.url) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    style = T.capM.copy(fontSize = 12.sp),
                                    color = D.ink
                                )
                                if (item.source.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        item.source,
                                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                        color = D.ink3
                                    )
                                }
                            }
                            Text("›", style = T.capM.copy(fontSize = 17.sp), color = D.ink3)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            DetailSectionTitle("官方入口", "常在，不看抓取结果")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .padding(horizontal = 12.dp)
            ) {
                ChargeActivityFeed.official.forEachIndexed { i, item ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .pressable { open(item.url) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = T.capM.copy(fontSize = 12.sp), color = D.ink)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                item.source,
                                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                color = D.ink3
                            )
                        }
                        Text("›", style = T.capM.copy(fontSize = 17.sp), color = D.ink3)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Btn(
                if (busy) "正在抓取…" else "重新抓取",
                Modifier.fillMaxWidth(),
                enabled = !busy,
                primary = true
            ) { load() }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        val at = snap?.fetchedAt ?: 0L
                        append(
                            if (at > 0) "上次获取 " + mdHm(at) else "本机还没有抓到过活动"
                        )
                    },
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "仅供参考",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = D.ink3
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "活动规则与发放以供电公司、运营商的正式公告为准；这里只做入口和消息汇总。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                color = D.ink3
            )
        }
    }
}

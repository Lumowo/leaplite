package cn.imartin.leaplite.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import cn.imartin.leaplite.data.GeoCity
import cn.imartin.leaplite.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/**
 * 充电活动弹窗：按「当前所在城市」找附近的充电优惠活动，点开才抓一次，抓到的只存本机。
 *
 * 城市来源：手填的优先，没填就用车辆上报的坐标经系统 Geocoder 识别（[GeoCity]）。
 * 只列能确认是近 [ChargeActivityFeed.FRESH_DAYS] 天发布的条目，认不出时间的一律不显示；
 * 抓不到就给通用的兜底入口（复制关键词去微信搜、跳抖音搜索、跳地图看桩），不硬凑条目。
 */
@Composable
internal fun ChargeActivityDialog(lat: Double?, lon: Double?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(ctx) }

    var manual by remember { mutableStateOf(store.city) }
    var auto by remember { mutableStateOf(store.cityAuto) }
    val city = manual.trim().ifBlank { auto.trim() }
    val cityFrom = when {
        manual.isNotBlank() -> "手填"
        auto.isNotBlank() -> "按车辆位置识别"
        else -> "还没定"
    }
    val keyword = (city.ifBlank { "所在城市" }) + " 充电 优惠"

    var snap by remember {
        mutableStateOf(ChargeActivityFeed.cached(ctx)?.takeIf { it.city == city })
    }
    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var draft by remember(city) { mutableStateOf(if (manual.isNotBlank()) manual else city) }
    var note by remember { mutableStateOf<String?>(null) }

    suspend fun loadNow(c: String) {
        busy = true
        note = null
        val s = withContext(Dispatchers.IO) { ChargeActivityFeed.fetch(c) }
        ChargeActivityFeed.save(ctx, s)
        snap = s
        note = s.note.ifBlank { null }
        busy = false
    }

    LaunchedEffect(Unit) {
        var c = city
        // 手填和缓存都没有，才拿车辆坐标去识别一次城市
        if (c.isBlank() && lat != null && lon != null) {
            val got = withContext(Dispatchers.IO) { GeoCity.lookup(ctx, lat, lon) }
            if (got.isNotBlank()) {
                store.cityAuto = got
                auto = got
                c = got
            }
        }
        if (snap == null) loadNow(c)
    }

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

    fun copyKeyword() {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm == null) {
            tip(ctx, "复制不了，手动记一下：$keyword")
            return
        }
        cm.setPrimaryClip(ClipData.newPlainText("充电活动关键词", keyword))
        tip(ctx, "已复制「$keyword」，去微信搜索里粘贴")
    }

    fun openDouyin() {
        val enc = URLEncoder.encode(keyword, "UTF-8")
        // 先试抖音 App 的搜索页；没装或 scheme 不认，就退到网页版
        val ok = runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, "snssdk1128://search?keyword=$enc".toUri()))
        }.isSuccess || runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, "https://www.douyin.com/search/$enc".toUri()))
        }.isSuccess
        if (!ok) tip(ctx, "没打开抖音，先复制关键词去微信或浏览器搜")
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
                        "按所在城市找，只列近 ${ChargeActivityFeed.FRESH_DAYS} 天的",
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
            // 城市：手填的优先，没填就用车辆位置识别出来的；两样都没有就别硬猜
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.accentSoft)
                    .pressable { editing = !editing }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "城市",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (editing) "收起" else "改",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.accent
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    (city.ifBlank { "还没定到城市" }) + " · " + cityFrom,
                    style = T.capM.copy(fontSize = 14.sp),
                    color = D.accent
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "活动按这个城市搜；人在别处出差时在这里改一下就行。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                    color = D.ink2
                )
            }

            if (editing) {
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(D.card)
                        .border(1.dp, D.line, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    InputField("所在城市（如 南京）", draft) { s ->
                        draft = s.filter { !it.isWhitespace() }.take(12)
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("保存并按它找", Modifier.weight(1f), primary = true) {
                            val v = draft.trim()
                            store.city = v
                            manual = v
                            editing = false
                            scope.launch { loadNow(v.ifBlank { auto.trim() }) }
                        }
                        Btn("用自动识别", Modifier.weight(1f)) {
                            store.city = ""
                            manual = ""
                            editing = false
                            scope.launch { loadNow(auto.trim()) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "留空表示跟随车辆位置；这里填的只影响活动检索，不改车端设置。",
                        style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        color = D.ink3
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            DetailSectionTitle(
                "近 ${ChargeActivityFeed.FRESH_DAYS} 天的活动",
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
                    busy && items.isEmpty() -> DetailEmptyText(
                        if (city.isBlank()) "正在按全国找，定到城市会更准…" else "正在找「$city」的充电活动…"
                    )
                    items.isEmpty() -> DetailEmptyText(
                        note ?: "还没抓到条目，点下面的「重新抓取」再试一次。"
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
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    buildList {
                                        if (item.at > 0) add(dayOf(item.at))
                                        if (item.source.isNotBlank()) add(item.source)
                                    }.joinToString(" · "),
                                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                    color = D.ink3
                                )
                            }
                            Text("›", style = T.capM.copy(fontSize = 17.sp), color = D.ink3)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Btn(
                if (busy) "正在抓取…" else "重新抓取",
                Modifier.fillMaxWidth(),
                enabled = !busy
            ) { scope.launch { loadNow(city) } }

            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(D.bg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    "抓不到、或者想看更多",
                    style = T.capM.copy(fontSize = 12.sp),
                    color = D.ink2
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "公众号和抖音的搜索结果没有公开接口可抓，只能这样打开去搜；" +
                        "搜「$keyword」，本地服务号和报纸常先发。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                    color = D.ink3
                )
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("复制关键词", Modifier.weight(1f)) { copyKeyword() }
                    Btn("打开抖音搜", Modifier.weight(1f)) { openDouyin() }
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    "桩上的实时电价和空闲枪，用「充电」页的「附近充电桩」跳地图看更准；" +
                        "运营商自己的 App/小程序（国网 e 充电、特来电、星星充电等）会挂当期活动。",
                    style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                    color = D.ink3
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        val at = snap?.fetchedAt ?: 0L
                        append(if (at > 0) "上次获取 " + mdHm(at) else "本机还没有抓到过")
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
                "活动规则与发放以运营商、供电公司的正式公告为准；本机不报名、不代领、不定时刷新。",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp, lineHeight = 15.sp),
                color = D.ink3
            )
        }
    }
}

package cn.imartin.leaplite.data

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 充电活动情报：只在用户点开弹窗时抓一次，不做定时、不做后台、不推送。
 *
 * 做法是抓一个公开搜索结果页，挑标题里带充电/放电活动的条目；不登录、不存账号信息，
 * 抓到的结果只落本机缓存。抓不到就返回空列表，由界面的官方入口兜底。
 * 这类活动多是“报名后在活动时段内充电，按度奖励电费”，报名入口在
 * 「国网安徽电力」服务号 → 慧生活 → 皖美充电，App 内不代报名。
 */
object ChargeActivityFeed {

    data class Item(
        val title: String,
        val source: String,
        val url: String
    )

    data class Snapshot(
        val items: List<Item>,
        val fetchedAt: Long,
        val note: String = ""
    )

    private const val QUERY = "皖美充电 活动"
    private const val SEARCH = "https://m.sogou.com/web/searchList.jsp?keyword="
    private const val PREF_KEY = "chargeActivity"

    /** 移动版 UA：站点按 UA 出静态结果页，换成桌面 UA 会拿不到可解析的结构。 */
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120 Mobile Safari/537.36"

    /** 常驻的官方入口：抓取失败时也有地方可去。 */
    val official = listOf(
        Item(
            "安徽充换电（皖事通）· 一键找桩与比价",
            "安徽省汽车办",
            "https://www.ahzwfw.gov.cn/wst-renew/convenientInfoV2/#/home?id=ea19e41d7f324fc1a0d07726042d62bb"
        ),
        Item(
            "皖美充电，畅行安徽 · 安徽充换电上线通告",
            "安徽省发展改革委",
            "https://fzggw.ah.gov.cn/ywdt/gzdt/149720281.html"
        )
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** 抓一次；不抛异常，失败原因放进 [Snapshot.note]。 */
    fun fetch(): Snapshot {
        val now = System.currentTimeMillis()
        return runCatching {
            val req = Request.Builder()
                .url(SEARCH + URLEncoder.encode(QUERY, "UTF-8"))
                .header("User-Agent", UA)
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Snapshot(emptyList(), now, "搜索页返回 HTTP ${resp.code}，过会儿再试")
                } else {
                    val items = parse(resp.body?.string().orEmpty())
                    Snapshot(
                        items = items,
                        fetchedAt = now,
                        note = if (items.isEmpty()) "这次没抓到活动，可能已结束或页面改版；可以去下面的官方入口看" else ""
                    )
                }
            }
        }.getOrElse {
            Snapshot(emptyList(), now, "没连上网络：${it.message ?: "未知原因"}")
        }
    }

    fun cached(ctx: Context): Snapshot? {
        val raw = prefs(ctx).getString(PREF_KEY, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("items") ?: JSONArray()
            val items = ArrayList<Item>()
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                items.add(
                    Item(
                        title = it.optString("title"),
                        source = it.optString("source"),
                        url = it.optString("url")
                    )
                )
            }
            Snapshot(items, o.optLong("at"), o.optString("note"))
        }.getOrNull()
    }

    fun save(ctx: Context, s: Snapshot) {
        val arr = JSONArray()
        s.items.forEach {
            arr.put(
                JSONObject()
                    .put("title", it.title)
                    .put("source", it.source)
                    .put("url", it.url)
            )
        }
        prefs(ctx).edit()
            .putString(PREF_KEY, JSONObject().put("items", arr).put("at", s.fetchedAt).put("note", s.note).toString())
            .apply()
    }

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("leaplite", Context.MODE_PRIVATE)

    /** 结果条目的形状：<a href="…pcurl=…"><h3>标题</h3> */
    private val ITEM = Regex(
        "<a[^>]*href=\"([^\"]*)\"[^>]*>\\s*<h3[^>]*>(.*?)</h3>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val TAG = Regex("<[^>]+>")
    private val HIT = Regex("充电|放电|补能|度电|电费|奖励")
    /** 搜索结果里常见的不相干条目。 */
    private val NOISE = Regex("充电宝|数据线|充电器|耳机|手机")

    private fun parse(html: String): List<Item> {
        val out = ArrayList<Item>()
        for (m in ITEM.findAll(html)) {
            val title = TAG.replace(m.groupValues[2], "").trim()
            if (title.length < 4 || !HIT.containsMatchIn(title) || NOISE.containsMatchIn(title)) continue
            val url = realUrl(m.groupValues[1])
            if (url.isEmpty()) continue
            if (out.any { it.url == url || it.title == title }) continue
            out.add(Item(title.take(60), hostOf(url), url))
            if (out.size >= 12) break
        }
        return out
    }

    /** 搜索页给的是带统计参数的跳转地址，把里面的 pcurl / url 解出来直达原文。 */
    private fun realUrl(link: String): String {
        val hit = Regex("(?:pcurl|url)=([^&\"]+)").find(link)?.groupValues?.get(1)
            ?: return ""
        val url = runCatching { URLDecoder.decode(hit, "UTF-8") }.getOrDefault("")
        return if (url.startsWith("http")) url else ""
    }

    private fun hostOf(url: String): String = runCatching {
        java.net.URI(url).host?.removePrefix("www.") ?: ""
    }.getOrDefault("")
}

package cn.imartin.leaplite.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
 * 这类活动不止一个——国网的「皖美充电」「皖美放电」、铁塔和银联的「一分钱充电」、
 * 居民桩的惠民补贴都会轮流来。做法是按几个活动名分别抓公开搜索结果页，
 * 每个活动名下只留标题里真的出现该活动名字的条目（不会把别家活动算成它），最后合并去重。
 * 不登录、不存账号信息，结果只落本机缓存；抓不到就交官方入口兜底。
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

    /** 一项活动：检索词 + 标题里必须出现的活动名（任一即可）+ 是否还要求带活动字样。 */
    private class Topic(
        val query: String,
        val tokens: List<String>,
        val needsPromo: Boolean = false
    )

    private val TOPICS = listOf(
        // 国网安徽电力「电车充绿电 皖美伴出行」，服务号里就叫皖美充电
        Topic("皖美充电", listOf("皖美充电", "皖美伴出行")),
        // 反向放电（V2G）：把电卖回电网，和充电活动是一套体系
        Topic("皖美放电", listOf("皖美放电", "反向放电")),
        // 铁塔、银联等的惠民活动
        Topic("安徽 一分钱充电", listOf("一分钱充电", "1分钱充电", "1分钱充")),
        // 泛搜一档：必须同时带“充电”和活动字样，免得混进别的促销
        Topic("安徽 充电桩 优惠 活动", listOf("充电"), needsPromo = true)
    )

    private const val SEARCH = "https://m.sogou.com/web/searchList.jsp?keyword="
    private const val PREF_KEY = "chargeActivity"

    /** 移动版 UA：站点按 UA 出静态结果页，换成桌面 UA 会拿不到可解析的结构。 */
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120 Mobile Safari/537.36"

    /** 常驻的官方入口：抓取失败时也有地方可去。 */
    val official = listOf(
        Item(
            "皖美充电，畅行安徽 · 安徽充换电上线通告",
            "安徽省发展改革委",
            "https://fzggw.ah.gov.cn/ywdt/gzdt/149720281.html"
        ),
        Item(
            "安徽充换电（皖事通）· 找桩与比价",
            "安徽省汽车办",
            "https://www.ahzwfw.gov.cn/wst-renew/convenientInfoV2/#/home?id=ea19e41d7f324fc1a0d07726042d62bb"
        )
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** 抓一次：几个活动名并发抓，不抛异常，失败原因放进 [Snapshot.note]。 */
    suspend fun fetch(): Snapshot {
        val now = System.currentTimeMillis()
        val perTopic = coroutineScope {
            TOPICS.map { t ->
                async(Dispatchers.IO) { runCatching { grab(t) }.getOrDefault(emptyList()) }
            }.awaitAll()
        }
        val merged = ArrayList<Item>()
        perTopic.forEach { list ->
            for (item in list) {
                if (merged.any { it.url == item.url || it.title == item.title }) continue
                merged.add(item)
            }
        }
        val items = merged.take(16)
        return Snapshot(
            items = items,
            fetchedAt = now,
            note = if (items.isEmpty()) "这次没抓到活动，可能都已结束或页面改版；可以去下面的官方入口看" else ""
        )
    }

    /** 单个活动名抓一页，只留标题对得上的条目。 */
    private fun grab(t: Topic): List<Item> {
        val req = Request.Builder()
            .url(SEARCH + URLEncoder.encode(t.query, "UTF-8"))
            .header("User-Agent", UA)
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            return parse(resp.body?.string().orEmpty(), t)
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
    /** 泛搜那一档还要带活动字样，否则全是行业新闻和别家促销。 */
    private val PROMO = Regex("活动|优惠|补贴|奖励|福利|免费|折扣")
    /** 搜索结果里常见的不相干条目。 */
    private val NOISE = Regex("充电宝|数据线|充电器|耳机|手机|招聘")

    private fun parse(html: String, t: Topic): List<Item> {
        val out = ArrayList<Item>()
        for (m in ITEM.findAll(html)) {
            val title = clean(TAG.replace(m.groupValues[2], ""))
            if (title.length < 4) continue
            if (t.tokens.none { title.contains(it) }) continue
            if (t.needsPromo && !PROMO.containsMatchIn(title)) continue
            if (NOISE.containsMatchIn(title)) continue
            val url = realUrl(m.groupValues[1])
            if (url.isEmpty()) continue
            if (out.any { it.url == url || it.title == title }) continue
            out.add(Item(title.take(60), hostOf(url), url))
            if (out.size >= 8) break
        }
        return out
    }

    /** 有的结果把 source、datetime 一起塞进标题，去掉这些尾巴只留人话。 */
    private fun clean(raw: String): String =
        raw.substringBefore(" source:").substringBefore(" datetime:").trim()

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

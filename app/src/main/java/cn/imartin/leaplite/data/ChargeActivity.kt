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
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * 充电活动情报：只按「当前所在城市」找，只在用户点开弹窗时抓一次，不做定时、不做后台、不推送。
 *
 * 城市从哪来：设置里手填的优先，没填就用车辆上报的经纬度经系统 Geocoder 识别（见 [GeoCity]）。
 * 拿到城市后按「城市 + 充电 + 活动字样」组词去抓公开结果页（搜狗移动版，静态可解析），
 * 结果页本身不带时间，所以每条还要再开一次正文页取发布时间。
 *
 * 所有条目都要过同一道门槛：**只留能确认是 [FRESH_DAYS] 天内发布的**，认不出发布时间的一律不显示。
 * 宁可一条不列，也不把过期活动当成现在的活动摆出来。
 *
 * 公众号和抖音的搜索结果没有可用的公开接口（公众号搜索页直接回空、抖音要客户端签名），
 * 所以那两头只做成弹窗里的兜底入口，不假装抓得到。
 */
object ChargeActivityFeed {

    data class Item(
        val title: String,
        val source: String,
        val url: String,
        /** 能确认的发布时间；0 表示认不出（这种一律不显示）。 */
        val at: Long = 0L
    )

    data class Snapshot(
        /** 这次是按哪个城市抓的；空串表示没定到城市，按全国搜的。 */
        val city: String = "",
        val items: List<Item> = emptyList(),
        val fetchedAt: Long = 0L,
        val note: String = "",
        /** 这次一共拿到多少条候选（含被时间门槛剔掉的），用来说明为什么是 0 条。 */
        val scanned: Int = 0
    )

    /** 只显示这么多天内发布的；认不出发布时间的一律不显示。 */
    const val FRESH_DAYS = 30

    private const val DAY = 86_400_000L
    private const val PREF_KEY = "chargeActivity"
    private const val SOGOU = "https://m.sogou.com/web/searchList.jsp?keyword="

    /** 移动版 UA：搜狗按 UA 出静态结果页，换成桌面 UA 会拿不到可解析的结构。 */
    private const val UA_MOBILE =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120 Mobile Safari/537.36"

    /** 头条和正文页用桌面 UA 出 SSR 页。 */
    private const val UA_DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Safari/537.36"

    /** 一项检索：检索词 + 标题里必须出现的词（任一即可）+ 是否还要求带活动字样。 */
    private class Topic(
        val query: String,
        val tokens: List<String>,
        val needsPromo: Boolean = false
    )

    /**
     * 按城市组词，不写死任何省份的活动名——人在哪个城市就找哪个城市的。
     * 城市没定下来时才退回全国泛搜，并在弹窗里说明会不准。
     */
    private fun topicsFor(city: String): List<Topic> {
        val c = city.trim()
        if (c.isEmpty()) {
            return listOf(Topic("充电 优惠 活动", listOf("充电"), needsPromo = true))
        }
        return listOf(
            Topic("$c 充电 优惠 活动", listOf("充电"), needsPromo = true),
            Topic("$c 充电桩 补贴 政策", listOf("充电"), needsPromo = true),
            Topic("$c 充电站 免费 福利", listOf("充电"), needsPromo = true)
        )
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** 抓一次（按城市组词）：几个词并发抓，不抛异常，失败原因放进 [Snapshot.note]。 */
    suspend fun fetch(city: String): Snapshot {
        val now = System.currentTimeMillis()
        val c = city.trim()
        val topics = topicsFor(c)

        // 结果页并发抓
        val listed = coroutineScope {
            topics.map { t ->
                async(Dispatchers.IO) { runCatching { sogou(t) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }

        val cand = ArrayList<Item>()
        listed.forEach { addTo(cand, it) }
        val scanned = cand.size
        val pool = ArrayList<Item>()

        // 结果页只有标题和链接，没有时间：逐条开正文页取发布时间，取不到就不要
        // 抓正文比抓结果页贵，先挑更像活动的条目（标题里活动字样多的）再抓
        val order = cand.sortedByDescending { item -> PROMO.findAll(item.title).count() }
        val probed = coroutineScope {
            order.take(10).map { item ->
                async(Dispatchers.IO) { runCatching { withDate(item) }.getOrNull() }
            }.awaitAll()
        }
        probed.forEach { it?.let { x -> addTo(pool, x) } }

        val fresh = pool
            .filter { it.at > 0 && it.at <= now + DAY && now - it.at <= FRESH_DAYS * DAY }
            .sortedByDescending { it.at }
            .take(12)

        val note = when {
            fresh.isNotEmpty() -> ""
            c.isEmpty() -> "没定到城市，只按全国搜了一次；填个城市或让车辆上报位置会准得多"
            scanned == 0 -> "「$c」这次一条都没搜到，可能被站点限流，过会儿再点一次"
            else -> "「$c」扫了 $scanned 条，没有能确认是近 $FRESH_DAYS 天内发布的；" +
                "过期和认不出时间的都没列出来"
        }
        return Snapshot(c, fresh, now, note, scanned)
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
                        url = it.optString("url"),
                        at = it.optLong("at")
                    )
                )
            }
            Snapshot(
                city = o.optString("city"),
                items = items,
                fetchedAt = o.optLong("at"),
                note = o.optString("note"),
                scanned = o.optInt("scanned")
            )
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
                    .put("at", it.at)
            )
        }
        prefs(ctx).edit()
            .putString(
                PREF_KEY,
                JSONObject()
                    .put("city", s.city)
                    .put("items", arr)
                    .put("at", s.fetchedAt)
                    .put("note", s.note)
                    .put("scanned", s.scanned)
                    .toString()
            )
            .apply()
    }

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("leaplite", Context.MODE_PRIVATE)

    // ---- 搜狗移动结果页：只有标题和链接，时间要再开正文页取 ----

    private fun sogou(t: Topic): List<Item> {
        val req = Request.Builder()
            .url(SOGOU + URLEncoder.encode(t.query, "UTF-8"))
            .header("User-Agent", UA_MOBILE)
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            return parseSogou(resp.body?.string().orEmpty(), t)
        }
    }

    /** 结果条目的形状：<a href="…pcurl=…"><h3>标题</h3> */
    private val ITEM = Regex(
        "<a[^>]*href=\"([^\"]*)\"[^>]*>\\s*<h3[^>]*>(.*?)</h3>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val TAG = Regex("<[^>]+>")

    private fun parseSogou(html: String, t: Topic): List<Item> {
        val out = ArrayList<Item>()
        for (m in ITEM.findAll(html)) {
            val title = clean(TAG.replace(m.groupValues[2], ""))
            if (!keep(title, t)) continue
            val url = realUrl(m.groupValues[1])
            if (url.isEmpty()) continue
            addTo(out, Item(title.take(60), hostOf(url), url))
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

    /** 打开正文页取发布时间；取不到返回 null（这条就不要了）。 */
    private fun withDate(item: Item): Item? {
        val req = Request.Builder()
            .url(item.url)
            .header("User-Agent", UA_DESKTOP)
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val at = dateOf(resp.body?.string().orEmpty()) ?: return null
            return item.copy(at = at)
        }
    }

    /**
     * 正文页的发布时间，按可靠性依次认：结构化字段（JSON-LD / og / 站点自带的 publish_time）优先，
     * 再看正文里的中文日期。页尾的版权年和 JS 里的当天时间都不认，免得把老文章当成今天的。
     */
    private val STAMP = listOf(
        Regex("\"(?:datePublished|date_published)\"\\s*:\\s*\"([^\"]{6,40})\""),
        Regex("(?:property|name)=\"article:published_time\"[^>]*content=\"([^\"]{6,40})\""),
        Regex("content=\"([^\"]{6,40})\"[^>]*(?:property|name)=\"article:published_time\""),
        Regex(
            "\"(?:publish_time|publishTime|createTime|pubdate|pubDate|publishDate)\"" +
                "\\s*:\\s*\"?(\\d{9,13})\"?"
        ),
        Regex(
            "\"(?:publish_time|publishTime|createTime|pubdate|pubDate|publishDate)\"" +
                "\\s*:\\s*\"(20\\d{2}[-/]\\d{1,2}[-/]\\d{1,2}[^\"\\s]{0,16})\""
        ),
        Regex("(20\\d{2}年\\d{1,2}月\\d{1,2}日)")
    )

    private fun dateOf(html: String): Long? {
        if (html.isEmpty()) return null
        val scan = html.take(200_000)
        val now = System.currentTimeMillis()
        for (re in STAMP) {
            val raw = re.find(scan)?.groupValues?.get(1) ?: continue
            val at = stampOf(raw) ?: continue
            // 兜一层范围校验：太早的不认，未来的不认
            if (at < now - 3L * 365 * DAY || at > now + DAY) continue
            return at
        }
        return null
    }

    private fun stampOf(raw: String): Long? {
        val s = raw.trim()
        if (s.length in 10..13 && s.all { it.isDigit() }) {
            val v = s.toLongOrNull() ?: return null
            return if (v > 9_999_999_999L) v else v * 1000
        }
        val m = Regex("(20\\d{2})[-/年](\\d{1,2})[-/月](\\d{1,2})").find(s) ?: return null
        val y = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val d = m.groupValues[3].toIntOrNull() ?: return null
        return runCatching {
            LocalDate.of(y, mo, d).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }

    // ---- 共用 ----

    /** 泛搜那一档还要带活动字样，否则全是行业新闻和别家促销。 */
    private val PROMO = Regex("活动|优惠|补贴|奖励|福利|免费|折扣")
    private val NOISE = Regex("充电宝|数据线|充电器|耳机|手机|招聘")

    private fun keep(title: String, t: Topic): Boolean {
        if (title.length < 4) return false
        if (t.tokens.none { title.contains(it) }) return false
        if (t.needsPromo && !PROMO.containsMatchIn(title)) return false
        if (NOISE.containsMatchIn(title)) return false
        return true
    }

    private fun addTo(list: MutableList<Item>, item: Item) {
        if (list.any { it.url == item.url || it.title == item.title }) return
        list.add(item)
    }

    private fun hostOf(url: String): String = runCatching {
        java.net.URI(url).host?.removePrefix("www.") ?: ""
    }.getOrDefault("")
}

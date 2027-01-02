package cn.imartin.leaplite

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import java.net.URLEncoder

fun openCarMap(context: Context, lat: Double, lon: Double, pref: String = "auto", poiName: String = "我的车"): Boolean {
    val geoUri = "geo:0,0?q=$lat,$lon&z=17".toUri()
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)

    fun tryAmap(): Boolean {
        val name = URLEncoder.encode(poiName.ifBlank { "我的车" }, "UTF-8")
        val amapUri = (
            "androidamap://viewMap?sourceApplication=LeapLite&poiname=$name" +
                "&lat=$lat&lon=$lon&dev=0"
        ).toUri()
        val amapIntent = Intent(Intent.ACTION_VIEW, amapUri)
        val canOpenAmap = amapIntent.resolveActivity(context.packageManager) != null
        return canOpenAmap && runCatching { context.startActivity(amapIntent) }.isSuccess
    }

    // 用户指定系统地图选择：直接走纯坐标 geo 链接，不带中文标注避免编码乱码
    if (pref == "geo") {
        return runCatching { context.startActivity(geoIntent) }.isSuccess
    }
    if (pref == "amap" && tryAmap()) return true

    // auto：系统默认地图是高德时走高德自己的标注协议
    @Suppress("DEPRECATION")
    val defaultPackage = context.packageManager
        .resolveActivity(geoIntent, PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo
        ?.packageName

    if (defaultPackage == "com.autonavi.minimap" && tryAmap()) {
        return true
    }

    return runCatching { context.startActivity(geoIntent) }.isSuccess
}

/**
 * 看附近充电桩：不申请、不内置任何地图 key，直接把车辆坐标交给地图 App 做周边搜索。
 *
 * 坐标本来就是本项目里的 GCJ-02（车辆上报），高德侧 dev=0 表示无需再加密。
 * 顺序：用户偏好（amap/geo）→ 默认地图是高德 → 系统地图 → 网页版高德；都不行返回 false。
 */
fun openNearbyChargers(
    context: Context,
    lat: Double,
    lon: Double,
    pref: String = "auto",
    keywords: String = "充电桩"
): Boolean {
    val kw = URLEncoder.encode(keywords.ifBlank { "充电桩" }, "UTF-8")

    fun tryAmap(): Boolean {
        val uri = (
            "androidamap://arroundpoi?sourceApplication=LeapLite&keywords=$kw" +
                "&lat=$lat&lon=$lon&dev=0"
        ).toUri()
        val i = Intent(Intent.ACTION_VIEW, uri)
        return i.resolveActivity(context.packageManager) != null &&
            runCatching { context.startActivity(i) }.isSuccess
    }

    fun tryGeo(): Boolean {
        val uri = "geo:$lat,$lon?q=$kw".toUri()
        return runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }.isSuccess
    }

    fun tryWeb(): Boolean {
        val uri = "https://uri.amap.com/search?keyword=$kw&center=$lon,$lat".toUri()
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
    }

    if (pref == "amap" && tryAmap()) return true
    if (pref == "geo" && (tryGeo() || tryWeb())) return true

    @Suppress("DEPRECATION")
    val defaultPackage = context.packageManager
        .resolveActivity(Intent(Intent.ACTION_VIEW, "geo:$lat,$lon".toUri()), PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo
        ?.packageName

    if (defaultPackage == "com.autonavi.minimap" && tryAmap()) return true
    if (tryGeo()) return true
    return tryWeb()
}

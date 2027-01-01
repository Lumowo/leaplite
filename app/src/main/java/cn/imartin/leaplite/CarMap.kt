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

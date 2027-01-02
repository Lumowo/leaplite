package cn.imartin.leaplite.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 把车辆上报的坐标翻成城市名，只用来给充电活动定检索范围。
 *
 * 走系统自带的 Geocoder，不接第三方服务、不要 key；某些机型没有可用的地理编码服务就返回空串，
 * 由设置里手填的城市兜底。坐标是 GCJ-02，与 Geocoder 期望的 WGS-84 差几百米，判断城市够用。
 */
object GeoCity {

    /** 阻塞调用，必须在后台线程用；失败返回空串。 */
    fun lookup(ctx: Context, lat: Double, lon: Double): String {
        if (lat == 0.0 && lon == 0.0) return ""
        if (!Geocoder.isPresent()) return ""
        val geo = Geocoder(ctx.applicationContext, Locale.CHINA)
        val raw = if (Build.VERSION.SDK_INT >= 33) {
            lookupAsync(geo, lat, lon)
        } else {
            lookupSync(geo, lat, lon)
        }
        return tidy(raw)
    }

    @Suppress("DEPRECATION")
    private fun lookupSync(g: Geocoder, lat: Double, lon: Double): String = runCatching {
        g.getFromLocation(lat, lon, 1)?.firstOrNull()?.let { pick(it) } ?: ""
    }.getOrDefault("")

    private fun lookupAsync(g: Geocoder, lat: Double, lon: Double): String {
        val latch = CountDownLatch(1)
        var out = ""
        runCatching {
            g.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                    out = addresses.firstOrNull()?.let { pick(it) } ?: ""
                    latch.countDown()
                }

                override fun onError(errorMessage: String?) {
                    latch.countDown()
                }
            })
            latch.await(6, TimeUnit.SECONDS)
        }
        return out
    }

    /** 城市名优先，没有就用区县，再没有用省。 */
    private fun pick(a: Address): String =
        a.locality ?: a.subAdminArea ?: a.adminArea ?: ""

    /** 「南京市」→「南京」，「安徽省」→「安徽」，太长的不认。 */
    private fun tidy(raw: String): String {
        val s = raw.trim()
            .removeSuffix("市")
            .removeSuffix("地区")
            .removeSuffix("自治州")
            .removeSuffix("省")
            .trim()
        return if (s.length in 2..12) s else ""
    }
}

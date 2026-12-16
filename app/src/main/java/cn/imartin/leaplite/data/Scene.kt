package cn.imartin.leaplite.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 位置场景：用「车自己的 GCJ-02 坐标」判断进/出某个圈，
 * 不需要手机定位权限，也不依赖 Google 服务。
 */
data class Scene(
    val id: String = "",
    val name: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val radius: Int = 300,
    val action: String = "notify",
    val enabled: Boolean = true,
    val lastInside: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("lat", lat)
        put("lon", lon)
        put("radius", radius)
        put("action", action)
        put("enabled", enabled)
        put("lastInside", lastInside)
    }

    companion object {
        val ACTIONS = listOf("notify", "window", "lock", "both")

        fun label(action: String): String = when (action) {
            "window" -> "关闭车窗"
            "lock" -> "上锁"
            "both" -> "关窗并上锁"
            else -> "只提醒"
        }

        fun parse(raw: String): List<Scene> {
            val out = ArrayList<Scene>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    out.add(
                        Scene(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            lat = o.optDouble("lat", 0.0),
                            lon = o.optDouble("lon", 0.0),
                            radius = o.optInt("radius", 300),
                            action = o.optString("action", "notify"),
                            enabled = o.optBoolean("enabled", true),
                            lastInside = o.optBoolean("lastInside", false)
                        )
                    )
                }
            }
            return out
        }

        fun encode(list: List<Scene>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        /** 两点球面距离，米。 */
        fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
            return 2 * r * atan2(sqrt(a), sqrt(1 - a))
        }
    }
}

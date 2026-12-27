package cn.imartin.leaplite.data

import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 零跑中国区协议常量。 */
object K {
    const val GW = "https://appgateway.leapmotor.com"
    const val ACC = "https://appuser.leapmotor.cn/app-user"
    const val GLOBAL = "https://app-gw-global-master.leapmotor.com"

    const val P_SIGNAL = "/app/app-signal-service/signal/info/query"
    const val P_REMOTE = "v3/api/appremotectl"
    const val P_REMOTE_QUERY = "v3/api/appremotectl/query"
    const val P_VERIFY_PWD = "v3/api/appoperate/verifyoperatepwdnew"
    const val P_HEALTHY = "v3/api/healthyCharging/control"
    const val P_CONFIG = "v3/api/vehicleinfo/commonConfig"
    const val P_APPOINTMENT = "v3/api/vehicle/v1/app/remote/ctl/getAppointment"
    const val P_CHASSIS = "v3/api/chassis/query"
    const val P_MILEAGE = "v3/api/drivingrecord/mileage/energy/detail"
    const val P_EC_RANK = "v3/api/drivingrecord/getLastNweeks100kmECAndRank"
    const val P_LAST_WEEK = "v3/api/drivingrecord/getLastweekEC"
    const val API_PREFIX = "/carownerservice/"

    const val VERSION = "1.22.98"
    const val SUBVERSION = "3.21.3-2"
    const val RSA_PUBKEY =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDHUIQKhkwNqJFTZPe98mC1lmpbY9r/+7PEWZg8ebqYXT3sumKRaQ0zcoTx42x0iybmCRXy4CcZrgGAbwKzwqwNw0rFquJ6c7mgQA6k3lZU3p96qBlzK7DSkoFR6mO9pjcd2hlJ8wH+IwI5b8IWWZhwVN/4cM7npG0S0zeRn3soEwIDAQAB"
}

/** 会话材料（内存态，持久化由 Store 负责）。 */
class Sess {
    var deviceId: String = ""
    var phone: String? = null
    var token: String? = null
    /** 账号 token 拿到手的时刻：约 6 小时有效，靠它判断该不该提前续 */
    var tokenAt: Long = 0L
    var refreshToken: String? = null
    var accountId: String? = null
    var carToken: String? = null
    var carTokenAt: Long = 0L
    var r2: String? = null
    var r3: String? = null
    var hkdf: String? = null
    var vin: String? = null
    var carType: String? = null
    var carName: String? = null
    var pin: String? = null

    fun sealKey(): ByteArray {
        hkdf?.takeIf { it.isNotEmpty() }?.let { return Cr.hexToBytes(it) }
        val ct = carToken ?: throw IllegalStateException("缺少车端 token")
        val a = r2 ?: throw IllegalStateException("缺少 signParam.r2")
        val b = r3 ?: throw IllegalStateException("缺少 signParam.r3")
        return Cr.hexToBytes(Cr.deriveHkdfKey(ct, a, b).also { hkdf = it })
    }
}

object Cr {
    private val HEX = "0123456789abcdef".toCharArray()

    fun pyStr(v: Any?): String = when (v) {
        null -> "None"
        is Boolean -> if (v) "True" else "False"
        else -> v.toString()
    }

    fun toHex(b: ByteArray): String {
        val sb = StringBuilder(b.size * 2)
        for (x in b) {
            val v = x.toInt() and 0xFF
            sb.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return sb.toString()
    }

    fun b64d(s: String): ByteArray {
        val std = s.replace('-', '+').replace('_', '/')
        val pad = (4 - std.length % 4) % 4
        return Base64.getDecoder().decode(std + "=".repeat(pad))
    }

    fun b64u(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)

    fun md5Mid16(t: String): String {
        val h = toHex(MessageDigest.getInstance("MD5").digest(t.toByteArray(Charsets.UTF_8)))
        return h.substring(8, 24)
    }

    fun hmac(key: ByteArray, data: String): String {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(key, "HmacSHA256"))
        return toHex(m.doFinal(data.toByteArray(Charsets.UTF_8)))
    }

    fun deriveHkdfKey(jwt: String, r2: String, r3: String): String {
        val parts = jwt.split(".")
        require(parts.size == 3) { "车端 token 不是合法 JWT" }
        val a = b64d(r2); val b = b64d(r3); val c = b64d(parts[2])
        val n = minOf(a.size, b.size, c.size)
        val out = ByteArray(n) { i ->
            ((a[i].toInt() and 0xFF) xor (b[i].toInt() and 0xFF) xor (c[i].toInt() and 0xFF)).toByte()
        }
        return toHex(out)
    }

    fun sortConcat(m: Map<String, Any?>): String =
        m.keys.sorted().joinToString("") { pyStr(m[it]) }

    fun rsaPhone(phone: String): String = rsaPhone(phone, K.RSA_PUBKEY)

    fun rsaPhone(phone: String, key: String): String {
        val der = Base64.getDecoder().decode(key)
        val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der))
        val c = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        c.init(Cipher.ENCRYPT_MODE, pub)
        return b64u(c.doFinal(phone.toByteArray(Charsets.UTF_8)))
    }

    fun hexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i ->
            ((Character.digit(hex[i * 2], 16) shl 4) or Character.digit(hex[i * 2 + 1], 16)).toByte()
        }

    /** 操作密码：AES-128-CBC + PKCS7 + base64，密钥由车端 JWT 前 64 字符派生。 */
    fun encPin(pin: String, carToken: String?): String {
        val k: String
        val iv: String
        if (carToken != null && carToken.length >= 64) {
            k = md5Mid16(carToken.substring(0, 32))
            iv = md5Mid16(carToken.substring(32, 64))
        } else {
            k = "f1cf0c025baec0e2"
            iv = "6b6a1fe94e133fd7"
        }
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(k.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(iv.toByteArray(Charsets.UTF_8))
        )
        return Base64.getEncoder().encodeToString(c.doFinal(pin.toByteArray(Charsets.UTF_8)))
    }
}

/** 中国区云端客户端。 */
class Api(val s: Sess) {

    private val enc = { t: String -> URLEncoder.encode(t, "UTF-8") }

    private fun signedHeaders(): MutableMap<String, String> = mutableMapOf(
        "acceptLanguage" to "zh-CN",
        "channel" to "1",
        "deviceType" to "android",
        "source" to "leapmotor",
        "timestamp" to System.currentTimeMillis().toString(),
        "version" to K.VERSION,
        "deviceId" to s.deviceId
    )

    private fun extraHeaders(): MutableMap<String, String> {
        val h = mutableMapOf(
            "x-region" to "CN",
            "x-subversion" to K.SUBVERSION,
            "x-api-signature-version" to "2.0"
        )
        s.carToken?.let { h["token"] = it }
        s.accountId?.let { h["userId"] = it }
        s.vin?.let { h["carvin"] = it }
        s.carType?.let { h["cartype"] = it }
        return h
    }

    fun headers(payload: Map<String, Any?>, accountScope: Boolean = false): MutableMap<String, String> {
        val h = signedHeaders()
        val merged = LinkedHashMap<String, Any?>()
        merged.putAll(payload)
        merged.putAll(h)
        val raw = Cr.sortConcat(merged)
        val sig = Cr.hmac(s.sealKey(), raw)
        h.putAll(extraHeaders())
        if (accountScope) s.accountId?.let { h["userId"] = it }
        h["sign"] = sig
        h["digest"] = sig
        return h
    }

    private fun accountHeaders(): MutableMap<String, String> = mutableMapOf(
        "APPPlatform" to "Android",
        "APPVersion" to K.VERSION,
        "C-VERSIONS" to "APP",
        "Content-Type" to "application/json;charset=UTF-8",
        "APPImei" to s.deviceId
    )

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun http(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: Map<String, Any?>? = null,
        form: Boolean = false
    ): JSONObject {
        val rb = Request.Builder().url(url)
        headers.forEach { (k, v) -> rb.addHeader(k, v) }
        val reqBody: RequestBody? = when {
            body == null && method == "GET" -> null
            body == null -> ByteArray(0).toRequestBody(null)
            form -> FormBody.Builder().apply {
                body.forEach { (k, v) -> add(k, Cr.pyStr(v)) }
            }.build()
            else -> {
                val o = JSONObject()
                body.forEach { (k, v) -> o.put(k, v) }
                o.toString().toRequestBody("application/json;charset=UTF-8".toMediaType())
            }
        }
        rb.method(method, reqBody)
        client.newCall(rb.build()).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            return try {
                JSONObject(text)
            } catch (e: Exception) {
                // 网关 5xx 会回 HTML：别把"code=-1"甩给用户，说清是第几号协议错误
                if (resp.code !in 200..299) {
                    throw java.io.IOException("云端返回 HTTP ${resp.code}（网关忙或临时故障），稍后再试")
                }
                JSONObject().put("_raw", text).put("_http", resp.code)
            }
        }
    }

    /**
     * 下载 OSS 上的图片。驻车照片的地址是 `http://lp-carnet.oss-…`，
     * 而 App 关着明文流量（usesCleartextTraffic=false），所以必须把 scheme 换成 https 再取一次。
     */
    fun photo(url: String): ByteArray? {
        val candidates = if (url.startsWith("http://")) {
            listOf(url.replaceFirst("http://", "https://"), url)
        } else {
            listOf(url)
        }
        for (u in candidates) {
            try {
                client.newCall(Request.Builder().url(u).build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val b = resp.body?.bytes() ?: return@use
                    if (b.size > 512) return b
                }
            } catch (e: Exception) {
                // 换下一种 scheme 再试
            }
        }
        return null
    }

    // ---------- 账号 ----------

    fun sendSms(phone: String): JSONObject {
        val url = "${K.ACC}/applogin/compliance/sendmessagecode?phoneNo=${Cr.rsaPhone(phone)}"
        return http("GET", url, accountHeaders())
    }

    fun login(phone: String, code: String): JSONObject {
        val q = listOf(
            "phoneNoCiphertext" to Cr.rsaPhone(phone),
            "smsCode" to code,
            "os" to "android",
            "pageUrl" to "精选",
            "deviceID" to s.deviceId
        ).joinToString("&") { enc(it.first) + "=" + enc(it.second) }
        val r = http("POST", "${K.ACC}/applogin/check_login_with_phone?$q", accountHeaders())
        if (r.optInt("code") == 200) {
            s.phone = phone
            val data = r.optJSONObject("data")
            var vo = JSONObject()
            for (key in listOf("appLoginVO", "appOneLoginVO", "appOtherLoginVO")) {
                data?.optJSONObject(key)?.let { vo = it }
                if (vo.has("token")) break
            }
            if (!vo.has("token") && data?.has("token") == true) vo = data
            vo.optString("token").takeIf { it.isNotEmpty() }?.let {
                s.token = it
                s.tokenAt = System.currentTimeMillis()
            }
            vo.optString("refreshToken").takeIf { it.isNotEmpty() }?.let { s.refreshToken = it }
            val uid = vo.optString("accountId").ifEmpty { vo.optString("userId") }
            if (uid.isNotEmpty()) s.accountId = uid
        }
        return r
    }

    fun refreshAccount(): JSONObject {
        val refresh = s.refreshToken ?: throw IllegalStateException("缺少 refreshToken")
        val accId = s.accountId ?: throw IllegalStateException("缺少 accountId")
        val phone = s.phone ?: throw IllegalStateException("缺少手机号")
        val p = linkedMapOf<String, Any?>(
            "timespan" to System.currentTimeMillis().toString(),
            "nonce" to (10000..9999999).random().toString(),
            "deviceID" to s.deviceId,
            "refreshtoken" to refresh,
            "accountId" to accId,
            "accountNumber" to Cr.rsaPhone(phone)
        )
        val raw = p.keys.sorted().joinToString("") { Cr.pyStr(p[it]) }
        val sign = Cr.md5Mid16(raw)
        p.remove("refreshtoken")
        val q = p.entries.joinToString("&") { enc(it.key) + "=" + enc(Cr.pyStr(it.value)) } + "&signStr=$sign"
        val h = accountHeaders().apply {
            remove("Content-Type")
            put("XFX-CDN-CROSS-REFRESH-NODE", refresh)
            put("XFX-CDN-VRS", "v4")
        }
        s.token?.let { h["XFX-CDN-CROSS-NODE"] = it }
        val r = http("GET", "${K.ACC}/appuseroperate/getnewtoken?$q", h)
        if (r.optInt("code") in listOf(0, 200)) {
            val d = r.optJSONObject("data")
            d?.optString("token")?.takeIf { it.isNotEmpty() }?.let {
                s.token = it
                s.tokenAt = System.currentTimeMillis()
            }
            // 云端有时连 refreshToken 一起换新，不接住下一次就没得续了
            d?.optString("refreshToken")?.takeIf { it.isNotEmpty() }?.let { s.refreshToken = it }
        }
        return r
    }

    fun carLogin(): JSONObject {
        val accId = s.accountId ?: throw IllegalStateException("缺少 accountId")
        val token = s.token ?: throw IllegalStateException("缺少账号 token")
        val body = linkedMapOf<String, Any?>(
            "identifier" to accId,
            "security" to token,
            "identifierType" to "1"
        )
        val h = signedHeaders()
        val merged = LinkedHashMap<String, Any?>()
        merged.putAll(body)
        merged.putAll(h)
        val raw = Cr.sortConcat(merged)
        val sig = Cr.toHex(MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))).uppercase()
        h.putAll(extraHeaders())
        h.remove("token")
        h["sign"] = sig
        h["digest"] = sig
        val r = http("POST", "${K.GLOBAL}/base/base-user/account/v1/login", h, body = body)
        r.optJSONObject("data")?.let { d ->
            d.optString("accessToken").takeIf { it.isNotEmpty() }?.let {
                s.carToken = it
                s.carTokenAt = System.currentTimeMillis()
                s.hkdf = null
            }
            d.optJSONObject("signParam")?.let { sp ->
                sp.optString("r2").takeIf { it.isNotEmpty() }?.let { s.r2 = it }
                sp.optString("r3").takeIf { it.isNotEmpty() }?.let { s.r3 = it }
            }
            d.optString("accountId").takeIf { it.isNotEmpty() }?.let { s.accountId = it }
        }
        return r
    }

    // ---------- 车端 ----------

    fun vehicles(): JSONObject =
        http("GET", "${K.GLOBAL}/app/app-global-service/v1/vehicle/list", headers(emptyMap(), true))

    fun state(vin: String): JSONObject {
        val body = mapOf("vin" to vin)
        return http("POST", K.GW + K.P_SIGNAL, headers(body), body = body, form = true)
    }

    fun carGet(path: String, params: Map<String, Any?>): JSONObject {
        var url = K.GW + K.API_PREFIX + path.trimStart('/')
        if (params.isNotEmpty()) {
            url += "?" + params.entries.joinToString("&") {
                enc(it.key) + "=" + enc(Cr.pyStr(it.value))
            }
        }
        return http("GET", url, headers(params))
    }

    fun carPost(path: String, body: Map<String, Any?>): JSONObject =
        http("POST", K.GW + K.API_PREFIX + path.trimStart('/'), headers(body), body = body, form = true)

    fun remote(vin: String, cmdId: Int, state: Map<String, Any?>): JSONObject {
        val obj = JSONObject()
        state.forEach { (k, v) -> obj.put(k, v) }
        return remoteJson(vin, cmdId, obj.toString())
    }

    /** 直接下发已序列化的 JSON 字符串，支持 360/171/361 的嵌套对象与数组。 */
    fun remoteJson(vin: String, cmdId: Int, stateJson: String): JSONObject {
        val body = linkedMapOf<String, Any?>(
            "cmdid" to cmdId.toString(),
            "state" to stateJson,
            "carvin" to vin,
            "nonce" to (1000000..9999999).random().toString()
        )
        s.pin?.takeIf { it.isNotEmpty() }?.let { body["oppwd"] = Cr.encPin(it, s.carToken) }
        return carPost(K.P_REMOTE, body)
    }
    fun verifyPin(vin: String): JSONObject {
        val body = linkedMapOf<String, Any?>("vin" to vin)
        s.pin?.takeIf { it.isNotEmpty() }?.let { body["oprpwd"] = Cr.encPin(it, s.carToken) }
        return carPost(K.P_VERIFY_PWD, body)
    }

    fun healthyCharge(vin: String, on: Boolean): JSONObject {
        val body = linkedMapOf<String, Any?>("carvin" to vin, "state" to if (on) 1 else 0)
        s.pin?.takeIf { it.isNotEmpty() }?.let { body["oppwd"] = Cr.encPin(it, s.carToken) }
        return carPost(K.P_HEALTHY, body)
    }

    fun queryCmd(msgId: String): JSONObject = carGet(K.P_REMOTE_QUERY, mapOf("msgID" to msgId))
}

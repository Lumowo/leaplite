package cn.imartin.leaplite.data

import android.content.Context
import cn.imartin.leaplite.svc.Notifier
import cn.imartin.leaplite.svc.WidgetUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class Repo private constructor(ctx: Context) {

    companion object {
        @Volatile
        private var inst: Repo? = null

        fun get(ctx: Context): Repo = inst ?: synchronized(this) {
            inst ?: Repo(ctx.applicationContext).also { inst = it }
        }
    }

    val store = Store(ctx)
    val s: Sess = Sess().also { store.load(it) }
    private val appCtx: Context = ctx.applicationContext
    private var pinChecked = false

    private fun api() = Api(s)

    fun loggedIn(): Boolean = !s.token.isNullOrEmpty()
    fun hasPin(): Boolean = !s.pin.isNullOrEmpty()
    fun vin(): String? = s.vin

    private fun msg(o: JSONObject): String {
        val m = o.optString("message")
        if (m.isNotEmpty()) return m
        val m2 = o.optString("msg")
        if (m2.isNotEmpty()) return m2
        return "code=" + o.optInt("code", -1)
    }

    private fun isSignError(o: JSONObject): Boolean {
        val t = o.toString()
        return t.contains("签名") || t.contains("sign") || o.optInt("code") == 403
    }

    /** 车端 token 约 2 小时，提前 20 分钟换新。 */
    private fun ensureCar() {
        if (!loggedIn()) throw IllegalStateException("请先登录")
        val fresh = s.carToken != null && System.currentTimeMillis() - s.carTokenAt < 100 * 60_000L
        if (fresh) return
        var r = api().carLogin()
        if (r.optInt("code") != 0) {
            runCatching { api().refreshAccount() }
            r = api().carLogin()
        }
        store.save(s)
        if (s.carToken.isNullOrEmpty()) throw IllegalStateException("车端登录失败：${msg(r)}")
    }

    /** 账号 token 约 6 小时，5 小时就该换：等它过期再续，车控会先一步失效。 */
    fun tokenDue(): Boolean {
        if (!loggedIn()) return false
        return System.currentTimeMillis() - s.tokenAt > 5 * 60 * 60_000L
    }

    /**
     * 主动续期。null = 续上了（或本来不用续），否则是可读的失败原因。
     * by 只用于记在本地：auto 前台自动 / manual 手动点 / watch 后台值守。
     */
    suspend fun renewToken(by: String = "auto"): String? = withContext(Dispatchers.IO) {
        if (!loggedIn()) return@withContext null
        val before = s.tokenAt
        val r = runCatching { api().refreshAccount() }
        val why: String? = r.exceptionOrNull()?.let { it.message ?: "续期请求没能发出去" }
            ?: r.getOrNull()?.let { o ->
                val code = o.optInt("code")
                when {
                    code in listOf(0, 200) && s.tokenAt > before -> null
                    code in listOf(0, 200) -> "云端受理了但没给新 token"
                    else -> msg(o).ifBlank { "云端拒绝续期（code $code）" }
                }
            }
        if (why == null) {
            store.save(s)
            store.lastRenewAt = System.currentTimeMillis()
            store.lastRenewBy = by
        }
        why
    }

    suspend fun sendSms(phone: String): String = withContext(Dispatchers.IO) {
        val r = api().sendSms(phone)
        store.save(s)
        when (r.optInt("code")) {
            200 -> "验证码已发送"
            36 -> "发送过于频繁，请稍后再试"
            1023 -> "触发风控，约 15 分钟后再试"
            else -> "发送失败：${msg(r)}"
        }
    }

    suspend fun login(phone: String, code: String): VehicleInfo? = withContext(Dispatchers.IO) {
        val r = api().login(phone, code)
        if (r.optInt("code") != 200) throw IllegalStateException("登录失败：${msg(r)}")
        store.save(s)
        if (s.carToken == null) ensureCar()
        val cars = vehiclesInternal()
        cars.firstOrNull()?.also { pick(it) }
    }

    private fun pick(v: VehicleInfo) {
        s.vin = v.vin
        s.carType = v.carType
        s.carName = v.name
        store.save(s)
    }

    /**
     * 手动切换当前车辆。车端 token 与「操作密码已校验」的缓存都必须作废，
     * 否则会拿 A 车的 token 去操作 B 车。
     */
    fun useVehicle(v: VehicleInfo) {
        if (v.vin == s.vin) return
        s.vin = v.vin
        s.carType = v.carType
        s.carName = v.name
        s.carToken = null
        s.carTokenAt = 0L
        store.save(s)
        pinChecked = false
        runCatching { WidgetUpdate.push(appCtx) }
    }

    suspend fun vehicles(): List<VehicleInfo> = withContext(Dispatchers.IO) {
        ensureCar()
        vehiclesInternal()
    }

    private fun vehiclesInternal(): List<VehicleInfo> {
        val r = api().vehicles()
        val data = r.optJSONObject("data") ?: return emptyList()
        val out = LinkedHashMap<String, VehicleInfo>()
        for (key in listOf("bindcars", "sharedcars", "cars", "list", "vehicleList")) {
            val arr: JSONArray = data.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val vin = o.optString("vin").ifEmpty { o.optString("carVin") }.ifEmpty { o.optString("carvin") }
                if (vin.isEmpty()) continue
                val name = o.optString("nickName").ifEmpty { o.optString("vinNickname") }
                    .ifEmpty { o.optString("name") }.ifEmpty { "我的 C10" }
                val rights = parseCodeSet(o.opt("rightList"))
                val abilities = parseCodeSet(o.opt("abilities"))
                val moduleRights = parseCodeSet(o.opt("moduleRights"))
                out[vin] = VehicleInfo(
                    vin = vin,
                    name = name,
                    plate = o.optString("plateNumber").ifEmpty { o.optString("plateNo") },
                    carType = o.optString("carType").ifEmpty { o.optString("carTypeCode") },
                    rights = rights,
                    abilities = abilities,
                    moduleRights = moduleRights
                )
            }
        }
        return out.values.toList()
    }

    /**
     * 车辆列表里的权限字段格式并不稳定：可能是 ["110"]、"110,120"，
     * 也可能是 [{"code":"110"}]。统一拍平成字符串集合，UI 再决定怎么用。
     */
    private fun parseCodeSet(raw: Any?): Set<String> {
        val out = LinkedHashSet<String>()
        when (raw) {
            is JSONArray -> {
                for (i in 0 until raw.length()) {
                    when (val item = raw.opt(i)) {
                        is JSONObject -> {
                            listOf("code", "rightCode", "abilityCode", "value", "id")
                                .firstNotNullOfOrNull { key ->
                                    item.optString(key).takeIf { it.isNotBlank() }
                                }?.let { out.addAll(splitCodes(it)) }
                        }
                        else -> out.addAll(splitCodes(raw.optString(i)))
                    }
                }
            }
            is String -> out.addAll(splitCodes(raw))
        }
        return out
    }

    private fun splitCodes(text: String?): List<String> =
        text?.split(",", "，", ";", "；")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

    suspend fun state(): CarState = withContext(Dispatchers.IO) {
        ensureCar()
        val v = s.vin ?: throw IllegalStateException("没有可用车辆，请重新登录")
        var r = api().state(v)
        if (r.optInt("code") != 0 && isSignError(r)) {
            s.carToken = null
            ensureCar()
            r = api().state(v)
        }
        if (r.optInt("code") != 0 && r.optJSONObject("data") == null) {
            throw IllegalStateException("读取车况失败：${msg(r)}")
        }
        val st = CarState.parse(r)
        if (r.optInt("code") == 0) {
            store.saveCarStateCache(v, r.toString(), System.currentTimeMillis())
        }
        store.wSoc = st.soc?.toInt() ?: -1
        store.wRange = st.range?.toInt() ?: -1
        store.wLocked = st.locked == true
        store.wWindows = st.windowsOpen
        store.wCharging = st.charging
        store.wKw = st.chargeKw?.toFloat() ?: 0f
        store.wTrunk = st.trunkOpen
        store.wUpdated = System.currentTimeMillis()
        runCatching { WidgetUpdate.push(appCtx) }
        runCatching {
            val point = Sample(
                t = System.currentTimeMillis(),
                soc = store.wSoc,
                range = store.wRange,
                charging = store.wCharging,
                odo = st.odometer?.toInt() ?: 0
            )
            if (point.soc >= 0) {
                store.socHistory = Sample.encodeList(Sample.append(history(), point))
            }
        }
        st
    }

    /** 上次云端明确返回成功的车况；弱网或 T-BOX 休眠时先展示它。 */
    fun cachedState(): Pair<CarState, Long>? = runCatching {
        val (json, at) = store.cachedCarState(s.vin) ?: return null
        if (at <= 0L) return null
        CarState.parse(JSONObject(json)) to at
    }.getOrNull()

    // ---------- 本地车况历史 ----------

    fun history(): List<Sample> = Sample.parse(store.socHistory)

    // ---------- 场景 ----------

    fun scenes(): List<Scene> = Scene.parse(store.scenesJson)

    fun saveScenes(list: List<Scene>) {
        store.scenesJson = Scene.encode(list)
    }

    /** 进场动作：只在车辆静止时被调用。执行结果会留一条本地记录。 */
    suspend fun applyScene(sc: Scene) {
        val detail = try {
            when (sc.action) {
                "window" -> cmd(230, mapOf("value" to "0"), "已关窗")
                "lock" -> cmd(110, mapOf("value" to "lock"), "已上锁")
                "both" -> {
                    val a = cmd(230, mapOf("value" to "0"), "已关窗")
                    val b = cmd(110, mapOf("value" to "lock"), "已上锁")
                    "$a · $b"
                }
                else -> {
                    Notifier.alert(appCtx, sc.name, "车已到达 ${sc.name}，当前动作：只提醒")
                    "只提醒"
                }
            }
        } catch (e: Exception) {
            val m = e.message ?: "未知原因"
            Notifier.alert(appCtx, "场景动作没成功", "${sc.name}：$m")
            "失败：$m"
        }
        runCatching { logScene(sc.name, detail) }
    }

    // ---------- 场景触发记录 ----------

    /** 最近触发记录，一行一条，新的在前。 */
    fun sceneLogs(): List<String> = store.sceneLog.split("\n").filter { it.isNotBlank() }

    private fun logScene(name: String, detail: String) {
        val now = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
            .format(java.util.Date())
        val list = ArrayList<String>()
        list.add("$now · $name · $detail")
        list.addAll(sceneLogs().take(9))
        store.sceneLog = list.joinToString("\n")
    }

    // ---------- 定时备车 ----------

    fun prep(): List<Prep> = Prep.parse(store.prepJson)

    fun savePrep(list: List<Prep>) {
        store.prepJson = Prep.encode(list)
    }

    /** 标记这条计划今天已经跑过，避免闹钟补发时重复执行。 */
    fun markPrepRan(id: String, day: Long) {
        val cur = prep()
        if (cur.none { it.id == id }) return
        savePrep(cur.map { if (it.id == id) it.copy(lastRunDay = day) else it })
    }

    /** 执行一条备车计划：开空调，可选主驾加热。 */
    suspend fun runPrep(p: Prep): String {
        val ac = cmd(
            170,
            linkedMapOf(
                "circle" to "in",
                "mode" to "nohotcold",
                "operate" to "manual",
                "position" to "all",
                "temperature" to p.temp.toString(),
                "windlevel" to 4,
                "wshld" to "0"
            ),
            "空调已开 ${p.temp}℃"
        )
        if (p.heat <= 0) return ac
        return runCatching {
            cmd(301, linkedMapOf("position" to "driver", "level" to p.heat.toString()), "主驾加热 ${p.heat} 档")
        }.getOrElse {
            throw IllegalStateException("空调已开 ${p.temp}℃，但主驾加热没成功：${it.message}")
        }
    }

    private fun ensurePin() {
        if (!hasPin()) throw IllegalStateException("请先在设置里设置 4 位操作密码")
        if (pinChecked) return
        val v = s.vin
        if (v.isNullOrEmpty()) throw IllegalStateException("没有可用车辆")
        var r = api().verifyPin(v)
        // 签名被拒不一定是密码错：车端 token 换过、本地签名材料没跟着换也会这样，重登一次再试
        if (!pinOk(r) && isSignError(r)) {
            resetCarSession()
            ensureCar()
            r = api().verifyPin(v)
        }
        if (!pinOk(r)) throw IllegalStateException("操作密码校验失败：${msg(r)}")
        pinChecked = true
    }

    private fun pinOk(r: JSONObject) = r.optInt("code") == 0 || r.optInt("code") == 200

    /** 作废车端 token 和由它派生的签名材料，下一次请求会重新登录车端。 */
    private fun resetCarSession() {
        s.carToken = null
        s.carTokenAt = 0L
        s.hkdf = null
    }

    /**
     * 下发车控指令。云端没受理就抛异常（带云端原话），由界面用错误色提示，
     * 不能再把"失败"当成功文案糊过去——那样门没锁上看起来也像锁上了。
     */
    suspend fun cmd(cmdId: Int, body: Map<String, Any?>, label: String): String =
        withContext(Dispatchers.IO) {
            ensureCar()
            ensurePin()
            var r = api().remote(s.vin!!, cmdId, body)
            // 和 state() 同一套兜底：签名被拒就重登车端再发一次。
            // 桌面小组件所在的进程往往是冷启动的，签名材料是现算的，比开着 App 时更容易撞上这一下
            if (r.optInt("code", -1) != 0 && isSignError(r)) {
                resetCarSession()
                ensureCar()
                r = api().remote(s.vin!!, cmdId, body)
            }
            val code = r.optInt("code", -1)
            if (code != 0) throw IllegalStateException("$label 失败：${msg(r)}")
            // 云端受理不等于车端执行：顺手查一次执行回执，见 failByAck 的注释
            ackId(r)?.let { id ->
                failByAck(id)?.let { why -> throw IllegalStateException("$label 失败：$why") }
            }
            label
        }

    /** 从下发返回里找这次指令的回执号；字段名各版本不一样，挨个试。 */
    private fun ackId(r: JSONObject): String? {
        val d = r.optJSONObject("data") ?: return null
        for (k in listOf("msgID", "msgId", "msgid", "msg_id", "messageId", "id")) {
            val v = d.optString(k)
            if (v.isNotEmpty() && v != "null") return v
        }
        return null
    }

    /**
     * 查执行回执，只用来抓"车端明确拒绝"这一种情况。
     * 协议没有公开文档，所以判定很保守：回执里没有 data 就当查不到、一律放行；
     * 只有 success/result 明确为 false，或文案里出现失败/超时/未响应/离线才判失败。
     * 认不出来的字段不猜，宁可放过也不误报——避免把成功指令说成失败。
     */
    private suspend fun failByAck(msgId: String): String? {
        val r = runCatching { api().queryCmd(msgId) }.getOrNull() ?: return null
        val d = r.optJSONObject("data") ?: return null
        val text = (
            r.optString("msg") + " " + r.optString("message") + " " +
                d.optString("msg") + " " + d.optString("message") + " " + d.optString("errMsg")
            ).trim()
        val okFlag = d.optBoolean("success", true) && d.optBoolean("result", true)
        val badText = listOf("失败", "超时", "未响应", "无响应", "不在线", "离线", "未执行")
            .any { text.contains(it) }
        if (!okFlag || badText) {
            return text.ifEmpty { "车端回执 code=${r.optInt("code")}" }
        }
        return null
    }

    suspend fun healthy(on: Boolean): String = withContext(Dispatchers.IO) {
        ensureCar()
        ensurePin()
        val r = api().healthyCharge(s.vin!!, on)
        if (r.optInt("code") != 0) throw IllegalStateException("健康充电设置失败：${msg(r)}")
        if (on) "健康充电已开启" else "健康充电已关闭"
    }

    suspend fun plan(): ChargePlan = withContext(Dispatchers.IO) {
        ensureCar()
        val r = api().carGet(K.P_CONFIG, mapOf("vin" to s.vin!!))
        val cfg = r.optJSONObject("data")?.optJSONObject("config")?.optJSONObject("3")
        parsePlan(cfg)
    }

    private fun parsePlan(c: JSONObject?): ChargePlan {
        if (c == null) return ChargePlan()
        return ChargePlan(
            percent = c.optInt("percent", 80),
            enable = c.optInt("isEnable", 0) == 1,
            begin = c.optString("beginTime", "00:00"),
            end = c.optString("endTime", "08:00"),
            cycles = c.optString("cycles", "1,1,1,1,1,1,1"),
            circulation = c.optInt("circulation", 1),
            recharge = c.optInt("recharge", 1)
        )
    }

    /** 服务端整段覆盖，必须先读后写。 */
    suspend fun setPlan(
        percent: Int? = null,
        enable: Boolean? = null,
        begin: String? = null,
        end: String? = null,
        cycles: String? = null
    ): String = withContext(Dispatchers.IO) {
        val cur = try {
            plan()
        } catch (e: Exception) {
            throw IllegalStateException("读不到当前充电计划，未下发以免覆盖预约设置")
        }
        val body = linkedMapOf<String, Any?>(
            "chargeEnable" to (if (enable != null) (if (enable) 1 else 0) else (if (cur.enable) 1 else 0)),
            "chargesoc" to (percent ?: cur.percent).coerceIn(50, 100),
            "circulation" to cur.circulation,
            "cycles" to (cycles ?: cur.cycles),
            "endtime" to (end ?: cur.end),
            "recharge" to cur.recharge,
            "starttime" to (begin ?: cur.begin)
        )
        cmd(190, body, "充电计划已更新")
    }

    suspend fun trend(): TrendInfo = withContext(Dispatchers.IO) {
        ensureCar()
        val v = s.vin!!
        var t = TrendInfo()
        runCatching {
            val md = api().carGet(K.P_MILEAGE, mapOf("vin" to v)).optJSONObject("data")
            if (md != null) {
                t = t.copy(
                    totalMileage = md.optInt("totalmileage", md.optInt("totalMileage", 0)),
                    deliveryDays = md.optInt("deliveryDays", 0)
                )
            }
        }
        runCatching {
            val d = api().carGet(K.P_EC_RANK, mapOf("carvin" to v)).optJSONObject("data") ?: return@runCatching
            d.optJSONObject("rankResult")?.let {
                t = t.copy(
                    hundredKmEc = it.optDouble("hundredKmEC", Double.NaN).takeIf { x -> !x.isNaN() },
                    rank = it.optString("rank").ifEmpty { null }
                )
            }
            val arr = d.optJSONArray("weeklyEC")
            if (arr != null) {
                val list = ArrayList<Pair<String, Double>>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(o.optString("weekStart") to o.optDouble("hundredKmEC", 0.0))
                }
                t = t.copy(weekly = list)
            }
        }
        runCatching {
            val lw = api().carGet(K.P_LAST_WEEK, mapOf("carvin" to v)).optJSONObject("data")
            if (lw != null) {
                t = t.copy(
                    driverEc = lw.optString("driverEC").toDoubleOrNull(),
                    acEc = lw.optString("acEC").toDoubleOrNull(),
                    otherEc = lw.optString("otherEC").toDoubleOrNull()
                )
            }
        }
        t
    }

    suspend fun parkingPhoto(): ByteArray = withContext(Dispatchers.IO) {
        ensureCar()
        val r = api().carGet(K.P_CHASSIS, mapOf("vin" to s.vin!!))
        val d = r.optJSONObject("data")
            ?: throw IllegalStateException("云端没有返回照片数据（code=${r.optInt("code")} ${msg(r)}）")
        val url = d.optString("fileUrl").ifEmpty { d.optString("photoUrl") }
            .ifEmpty { d.optString("url") }.ifEmpty { d.optString("picUrl") }
        if (url.isEmpty()) throw IllegalStateException("这辆车还没上传过驻车照片")
        api().photo(url)
            ?: throw IllegalStateException("照片地址拿到了但下载失败（${if (url.startsWith("http://")) "http" else "https"}）")
    }

    fun setPin(pin: String) {
        s.pin = pin
        pinChecked = false
        store.save(s)
    }

    fun logout() {
        store.clearSession()
        s.phone = null; s.token = null; s.refreshToken = null; s.accountId = null
        s.carToken = null; s.vin = null; s.carName = null; s.pin = null; s.hkdf = null
    }
}

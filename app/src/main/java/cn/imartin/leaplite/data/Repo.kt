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
        /** 脱敏工具：去掉坐标数值、长串 token 与手机号，保留结构供排障。 */
        fun scrubGeo(text: String): String {
            var s = text
            s = s.replace(Regex("""1[01]\d\.\d{3,}"""), "[lon]")
            s = s.replace(Regex("""[3-5]\d\.\d{4,}"""), "[lat]")
            s = s.replace(Regex("""\b1\d{10}\b"""), "1**********")
            s = s.replace(Regex("""[A-Za-z0-9_\-]{32,}"""), "[key]")
            return s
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
        val st = CarState.parse(r, store.preferDynamicRange)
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
        runCatching {
            val savedTrip = TripTracker.feed(appCtx, v, st)
            if (savedTrip != null) {
                runCatching {
                    val prevEnd = Ledger.tripsBetween(appCtx, v, savedTrip.startTs - 24 * 3600_000L, savedTrip.startTs, 10)
                        .filter { it.startTs < savedTrip.startTs }
                        .maxByOrNull { it.startTs }?.endTs
                    val ec = fetchTripEnergy(savedTrip.startTs, savedTrip.endTs, prevEnd, savedTrip.startSoc - savedTrip.endSoc)
                    if (ec != null) TripEnergyStore.putEc(appCtx, v, savedTrip.startTs, ec)
                }
            }
        }
        st
    }

    /** 上次云端明确返回成功的车况；弱网或 T-BOX 休眠时先展示它。 */
    fun cachedState(): Pair<CarState, Long>? = runCatching {
        val (json, at) = store.cachedCarState(s.vin) ?: return null
        if (at <= 0L) return null
        CarState.parse(JSONObject(json), store.preferDynamicRange) to at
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
        val confObj = r.optJSONObject("data")?.optJSONObject("config")
        runCatching {
            if (confObj != null) store.configDebug = summarizeConfigKeys(confObj)
        }
        val cfg = confObj?.optJSONObject("3")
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

    /** 嵌套 JSON 指令下发（360 / 171 / 361）：与 cmd() 同一套鉴权、签名重试与回执核对。 */
    suspend fun cmdJson(cmdId: Int, stateJson: JSONObject, label: String): String =
        withContext(Dispatchers.IO) {
            ensureCar()
            ensurePin()
            val jsonStr = stateJson.toString()
            var r = api().remoteJson(s.vin!!, cmdId, jsonStr)
            if (r.optInt("code", -1) != 0 && isSignError(r)) {
                resetCarSession()
                ensureCar()
                r = api().remoteJson(s.vin!!, cmdId, jsonStr)
            }
            val code = r.optInt("code", -1)
            if (code != 0) throw IllegalStateException("$label 失败：${msg(r)}")
            ackId(r)?.let { id ->
                failByAck(id)?.let { why -> throw IllegalStateException("$label 失败：$why") }
            }
            label
        }

    /** cmd 360：一键备车（空调 + 座椅 + 方向盘 + 后视镜，只含方案里开启的维度）。 */
    suspend fun sendPrepareCar(preset: PreparePreset): String =
        cmdJson(360, preset.toDatacontent(), "「${preset.name}」已下发")

    /**
     * cmd 180：单独发送导航目的地到车机（官方 Send Destination 扁平五参数，不触发空调等其他模块）。
     * 经纬度为 GCJ-02（与车机高德一致），以字符串传递避免精度丢失。
     */
    suspend fun sendNavigation(spot: PoiSpot): String {
        val latStr = java.math.BigDecimal.valueOf(spot.lat).stripTrailingZeros().toPlainString()
        val lonStr = java.math.BigDecimal.valueOf(spot.lon).stripTrailingZeros().toPlainString()
        val nm = spot.name.trim().ifBlank { "目的地" }
        val addr = spot.address.trim().ifBlank { if (spot.name.isNotBlank()) spot.name.trim() else "$latStr,$lonStr" }
        return cmd(
            180,
            mapOf("address" to addr, "addressname" to nm, "latitude" to latStr, "longitude" to lonStr, "linenum" to "0"),
            "导航已发到车"
        )
    }

    /** cmd 192：远程解锁充电枪（operation=unlock）。 */
    suspend fun unlockCharger(): String = cmd(192, mapOf("operation" to "unlock"), "充电枪解锁指令已下发")

    data class AppointmentRead(val ok: Boolean, val controls: JSONArray, val reason: String, val debug: String = "")

    /** 最近一次 listCloudSchedules 回读失败的界面可读原因汇总（仅内存态，供自动化页展示）。 */
    @Volatile
    var lastScheduleReadHint: String = ""

    /** 把 commonConfig 的 config 各 key 结构压成简短摘要（脱敏经纬度），供诊断报告排查国内计划键名。 */
    private fun summarizeConfigKeys(conf: JSONObject): String {
        val sb = StringBuilder()
        val keys = conf.keys()
        var count = 0
        while (keys.hasNext() && count < 30) {
            val k = keys.next()
            val v = conf.opt(k)
            val snippet = when (v) {
                null, JSONObject.NULL -> "null"
                is JSONObject -> "obj{" + v.keys().asSequence().take(10).joinToString(",") + "}"
                is JSONArray -> "arr(${v.length()})"
                else -> v.toString().take(40)
            }
            sb.append(k).append(':').append(snippet).append("  ")
            count++
        }
        return scrubGeo(sb.toString())
    }


    /**
     * 回读 171 / 361 现有计划列表。只有明确拿到 controls 数组（含空数组）才返回 ok=true，
     * 绝不可把「读不到 / 权限拒绝 / 格式未知」当成空列表去全量覆盖。
     */
    suspend fun readAppointmentControls(cmdId: Int): AppointmentRead = withContext(Dispatchers.IO) {
        ensureCar()
        val vin = s.vin ?: return@withContext AppointmentRead(false, JSONArray(), "未绑定车辆", "未绑定车辆")
        // 途径 1：commonConfig 里含 controls 的配置项（与充电计划 config.3 同源的存储方式）
        runCatching {
            val r = api().carGet(K.P_CONFIG, mapOf("vin" to vin))
            if (r.optInt("code", -1) == 0) {
                val conf = r.optJSONObject("data")?.optJSONObject("config")
                if (conf != null) {
                    store.configDebug = summarizeConfigKeys(conf)
                    val keys = conf.keys()
                    val matches = ArrayList<String>()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val vo = conf.optJSONObject(k) ?: continue
                        val ctr = vo.optJSONArray("controls")
                        if (ctr != null) {
                            val cId = vo.optInt("cmdId", vo.optInt("cmdid", 0))
                            if (cId == cmdId) {
                                return@withContext AppointmentRead(true, ctr, "commonConfig.$k", "commonConfig.$k -> controls(${ctr.length()})")
                            }
                            matches.add(k)
                        }
                    }
                    if (matches.size == 1 && cmdId == 171) {
                        val ctr = conf.optJSONObject(matches[0])?.optJSONArray("controls")
                        if (ctr != null) return@withContext AppointmentRead(true, ctr, "commonConfig.${matches[0]}", "commonConfig.${matches[0]} -> controls(${ctr.length()})")
                    }
                }
            }
        }

        // 途径 2：getAppointment 查询端点。国内远控习惯 carvin/cmdid，海外文档为 vin/cmdId；
        // 每次请求只带一套参数以保证 HMAC 签名自洽，两组依次尝试并把各自返回分别记入诊断摘要。
        val debugParts = ArrayList<String>()
        val paramSets = listOf(
            "carvin/cmdid" to mapOf("carvin" to vin, "cmdid" to cmdId.toString()),
            "vin/cmdId" to mapOf("vin" to vin, "cmdId" to cmdId.toString())
        )
        var lastCode = -999
        var lastMsg = ""
        var lastError = ""
        var sawSleepTimeout = false

        for ((tag, body) in paramSets) {
            try {
                val r = api().carPost(K.P_APPOINTMENT, body)
                val code = if (r.has("code")) r.optInt("code", -999) else r.optInt("result", -999)
                val resField = if (r.has("result")) r.optInt("result", -999) else -999
                val rawData = r.opt("data")
                val m = msg(r).take(100)
                val brief = runCatching { scrubGeo(rawData.toString().take(120)) }.getOrDefault("")
                debugParts.add("$tag code=$code result=$resField msg=${scrubGeo(m).take(80)} data=$brief")
                lastCode = code
                lastMsg = if (r.optString("message").isNotBlank() || r.optString("msg").isNotBlank()) m else ""
                if (code == 30235) sawSleepTimeout = true
                if (code == 0 || code == 200) {
                    val arr = extractControlsArray(rawData)
                    if (arr != null) {
                        return@withContext AppointmentRead(true, arr, "getAppointment($cmdId)", debugParts.joinToString(" | "))
                    }
                    if (rawData == null || rawData == JSONObject.NULL || (rawData is String && rawData.isBlank())) {
                        return@withContext AppointmentRead(true, JSONArray(), "getAppointment($cmdId) 空列表", debugParts.joinToString(" | "))
                    }
                    lastError = "返回结构未识别（$brief）"
                    continue
                }
                if (m.contains("permission", ignoreCase = true) || m.contains("权限")) {
                    return@withContext AppointmentRead(
                        false, JSONArray(),
                        "当前车辆/账号无该定时类型权限（${m.take(40)}）",
                        debugParts.joinToString(" | ")
                    )
                }
            } catch (e: Exception) {
                val why = (e.message ?: "网络异常").take(100)
                debugParts.add("$tag 异常：${scrubGeo(why)}")
                lastError = why
            }
        }

        val reason = when {
            sawSleepTimeout -> "车辆休眠或云端转发超时（30235），可在车机屏幕点亮后点刷新重试"
            lastCode == -999 && lastError.isNotBlank() -> "查询异常：$lastError"
            lastCode == -999 -> "云端查询未返回计划列表"
            else -> "云端拒绝（code=$lastCode${if (lastMsg.isNotBlank()) " $lastMsg" else ""}）"
        }
        AppointmentRead(false, JSONArray(), reason, debugParts.joinToString(" | "))
    }
    private fun extractControlsArray(data: Any?): JSONArray? {
        when (data) {
            is JSONArray -> return data
            is JSONObject -> {
                data.optJSONArray("controls")?.let { return it }
                data.optString("controls", null)?.takeIf { it.startsWith("[") }?.let {
                    return runCatching { JSONArray(it) }.getOrNull()
                }
                if (data.has("start_time")) {
                    val arr = JSONArray(); arr.put(data); return arr
                }
            }
            is String -> {
                val t = data.trim()
                if (t.startsWith("[")) return runCatching { JSONArray(t) }.getOrNull()
                if (t.startsWith("{")) return runCatching { extractControlsArray(JSONObject(t)) }.getOrNull()
            }
        }
        return null
    }

    /** 读取车端现有 171 / 361 计划合并展示；返回 Pair(计划列表, 是否两类都回读成功)。 */
    suspend fun listCloudSchedules(): Pair<List<CloudSchedule>, Boolean> {
        val r171 = readAppointmentControls(171)
        val r361 = readAppointmentControls(361)
        val r161 = runCatching { readAppointmentControls(161) }.getOrElse {
            AppointmentRead(false, JSONArray(), it.message ?: "查询异常", "")
        }
        lastScheduleReadHint = listOfNotNull(
            if (!r171.ok) "空调定时(171)：${r171.reason}" else null,
            if (!r361.ok) "备车定时(361)：${r361.reason}" else null,
            if (!r161.ok) "电池预热定时(161)：${r161.reason}" else null
        ).joinToString("\n")
        val list = ArrayList<CloudSchedule>()
        if (r171.ok) list.addAll(CloudSchedule.parseControls(r171.controls, 171))
        if (r361.ok) list.addAll(CloudSchedule.parseControls(r361.controls, 361))
        if (r161.ok) list.addAll(CloudSchedule.parseControls(r161.controls, 161))
        return Pair(list.sortedWith(compareBy({ it.hh }, { it.mm })), r171.ok && r361.ok)
    }

    data class PlanWritePlan(val needConfirmOverwrite: Boolean, val reason: String, val payload: JSONObject)

    /**
     * 计算新增一条计划后的合并 payload（不下发）。
     * 若回读不到现有列表，返回 needConfirmOverwrite=true 与仅含该条的兜底 payload，由用户明确确认后再写。
     */
    suspend fun buildUpsertPlanPayload(cmdId: Int, entry: JSONObject): PlanWritePlan {
        val cur = readAppointmentControls(cmdId)
        val merged = JSONArray()
        val sid = entry.optString("set_id")
        if (cur.ok) {
            var replaced = false
            for (i in 0 until cur.controls.length()) {
                val o = cur.controls.optJSONObject(i) ?: continue
                if (sid.isNotEmpty() && o.optString("set_id") == sid) {
                    merged.put(entry); replaced = true
                } else {
                    merged.put(o)
                }
            }
            if (!replaced) merged.put(entry)
            if (merged.length() > 12) return PlanWritePlan(false, "车端定时计划已达 12 条上限，请先删除不用的计划", JSONObject().put("controls", merged))
            return PlanWritePlan(false, "已合并车端现有 ${cur.controls.length()} 条计划", JSONObject().put("controls", merged))
        }
        merged.put(entry)
        return PlanWritePlan(true, cur.reason, JSONObject().put("controls", merged))
    }

    suspend fun writeSchedulePayload(cmdId: Int, payload: JSONObject): String =
        cmdJson(cmdId, payload, "车端定时计划已下发")

    /** 开关或删除已有车端计划：必须先读到完整现有列表，避免误删其他计划。 */
    suspend fun mutateCloudSchedule(item: CloudSchedule, toggle: Boolean): String {
        val cur = readAppointmentControls(item.cmdId)
        if (!cur.ok) throw IllegalStateException("暂时读不到车端现有定时计划列表（${cur.reason}），为避免覆盖其他预约，本次未修改")
        val merged = JSONArray()
        for (i in 0 until cur.controls.length()) {
            val o = cur.controls.optJSONObject(i) ?: continue
            val same = if (item.setId.isNotEmpty()) o.optString("set_id") == item.setId
                else (o.optString("start_time") == item.raw.optString("start_time"))
            if (!same) {
                merged.put(o)
            } else if (toggle) {
                if (item.cmdId == 361) o.put("enable", !item.enabled) else o.put("on", if (!item.enabled) "1" else "0")
                o.put("start_time", CloudSchedule.formatStartTime(item.hh, item.mm, item.days))
                merged.put(o)
            }
        }
        return writeSchedulePayload(item.cmdId, JSONObject().put("controls", merged))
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

    // ================= 单次行程官方能耗分项与电池健康估算 =================

    @Volatile
    var lastTripEcHint: String = ""

    private fun numOrNull(o: JSONObject?, key: String): Double? {
        if (o == null || !o.has(key) || o.isNull(key)) return null
        return o.optString(key).trim().toDoubleOrNull()
    }

    /**
     * 拉取指定时段的官方云端能耗三分项（driverEC/acEC/otherEC）。
     * 参考开源社区经验：查询 begin 需早于行程起点（取上一趟结束时间，否则提前 30 分钟），以覆盖云端上电锚点。
     * 若云端忽略自定义窗口回传整周汇总（反推容量超合理区间），拒绝采用并保留本机 SOC 估算。
     */
    suspend fun fetchTripEnergy(startMs: Long, endMs: Long, prevEndMs: Long? = null, socDrop: Double = 0.0): TripEc? =
        withContext(Dispatchers.IO) {
            ensureCar()
            val v = s.vin ?: return@withContext null
            val beginMs = if (prevEndMs != null && prevEndMs in (startMs - 24 * 3600_000L)..startMs) {
                prevEndMs
            } else {
                startMs - 30 * 60_000L
            }
            val beginSec = (beginMs / 1000L).toString()
            val endSec = (endMs / 1000L).toString()
            try {
                val r = api().carGet(
                    K.P_LAST_WEEK,
                    mapOf("carvin" to v, "begintime" to beginSec, "endtime" to endSec)
                )
                val code = if (r.has("code")) r.optInt("code", -999) else 0
                if (code != 0 && code != 200) {
                    lastTripEcHint = "云端能耗查询未返回成功（code=$code ${msg(r).take(40)}），已保留本机电量差估算"
                    return@withContext null
                }
                var data = r.optJSONObject("data")
                if (data != null && numOrNull(data, "driverEC") == null && data.optJSONObject("data") != null) {
                    data = data.optJSONObject("data")
                }
                val d = numOrNull(data, "driverEC")
                val a = numOrNull(data, "acEC")
                val o = numOrNull(data, "otherEC")
                if (data == null || (d == null && a == null && o == null)) {
                    lastTripEcHint = "云端暂未返回该趟能耗分项，已保留本机电量差估算"
                    return@withContext null
                }
                val ec = TripEc(d ?: 0.0, a ?: 0.0, o ?: 0.0)
                if (!TripEnergyStore.isPlausible(ec, socDrop)) {
                    lastTripEcHint = "云端回传的分项数值不符合单趟时段（可能返回了整周汇总），已自动忽略并保留估算值"
                    return@withContext null
                }
                lastTripEcHint = ""
                ec
            } catch (e: Exception) {
                lastTripEcHint = "拉取官方能耗失败：${(e.message ?: "网络异常").take(60)}"
                null
            }
        }

    /** 为一批行程补拉缺失的官方能耗分项；返回 Pair(本次尝试条数, 成功入库条数)。 */
    suspend fun syncTripsEnergyBatch(trips: List<TripRecord>, maxTrips: Int = 8): Pair<Int, Int> =
        withContext(Dispatchers.IO) {
            ensureCar()
            val v = s.vin ?: return@withContext Pair(0, 0)
            val sortedAsc = trips.sortedBy { it.startTs }
            val target = ArrayList<TripRecord>()
            for (t in sortedAsc) {
                val drop = t.startSoc - t.endSoc
                if (drop >= 1.5 && TripEnergyStore.getEc(appCtx, v, t.startTs) == null) target.add(t)
            }
            // 最近的最优先补拉
            val toFetch = target.takeLast(maxTrips)
            var okCount = 0
            for (t in toFetch) {
                val prevEnd = sortedAsc.filter { it.startTs < t.startTs }.maxByOrNull { it.startTs }?.endTs
                val ec = fetchTripEnergy(t.startTs, t.endTs, prevEnd, t.startSoc - t.endSoc)
                if (ec != null) {
                    TripEnergyStore.putEc(appCtx, v, t.startTs, ec)
                    okCount++
                }
                kotlinx.coroutines.delay(200)
            }
            Pair(toFetch.size, okCount)
        }

    /** 计算电池健康度 SoH：读取近 60 天本机行程配合已同步的官方能耗样本。 */
    fun computeLocalSoh(packKwh: Double): Pair<SohEst?, Int> {
        val v = vin() ?: return Pair(null, 0)
        val now = System.currentTimeMillis()
        val trips = Ledger.tripsBetween(appCtx, v, now - 60L * 86400_000L, now + 60_000L, 200)
        return TripEnergyStore.calcSoh(appCtx, v, packKwh, trips)
    }

    // ================= 官方车辆消息中心与 OTA 推送提醒 =================

    data class CarMsg(val title: String, val text: String, val timeMs: Long, val unread: Boolean)
    data class MsgListResult(val ok: Boolean, val messages: List<CarMsg>, val debug: String)

    private fun parseMsgTime(o: JSONObject): Long {
        for (k in listOf("sendTime", "send_time", "createTime", "gmtCreate", "create_time")) {
            val raw = o.opt(k)
            if (raw == null || raw == JSONObject.NULL) continue
            val v = when (raw) {
                is Number -> raw.toLong()
                else -> raw.toString().trim().toLongOrNull()
            }
            if (v != null && v > 0L) return if (v < 100_000_000_000L) v * 1000L else v
            val sTxt = raw.toString().trim()
            if (sTxt.length >= 16) {
                val ts = runCatching {
                    java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA).parse(sTxt.take(19))?.time
                }.getOrNull()
                if (ts != null && ts > 0L) return ts
            }
        }
        return 0L
    }

    private fun extractMsgArray(r: JSONObject): List<JSONObject>? {
        val data = r.opt("data")
        val arr: JSONArray = when (data) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("list") ?: data.optJSONArray("messages")
                ?: data.optJSONArray("records") ?: data.optJSONArray("rows")
            else -> null
        } ?: return null
        val out = ArrayList<JSONObject>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
        return out
    }

    /**
     * 拉取官方车辆消息列表：国内网关未公开该路径映射，采用多候选路径依次探测，
     * 探测成功后缓存路径，后续优先走已通路径；全部失败如实返回各路径 code/msg 供排查。
     */
    suspend fun fetchCarMessages(pageNo: Int = 1, pageSize: Int = 20): MsgListResult = withContext(Dispatchers.IO) {
        ensureCar()
        val body = linkedMapOf<String, Any?>(
            "pageNo" to pageNo.toString(),
            "pageSize" to pageSize.toString()
        )
        data class Cand(val tag: String, val relPath: String?, val fullUrl: String?)

        val allCands = listOf(
            Cand("carownerservice/message/v1/list", "message/v1/list", null),
            Cand("carownerservice/oversea/message/v1/list", "oversea/message/v1/list", null),
            Cand("v3/api/message/v1/list", null, K.GW + "/v3/api/message/v1/list"),
            Cand("v3/api/message/list", null, K.GW + "/v3/api/message/list")
        )
        val cached = store.msgListPath
        val ordered = if (cached.isNotEmpty()) {
            val hit = allCands.filter { it.tag == cached }
            hit + allCands.filterNot { it.tag == cached }
        } else allCands

        val debugParts = ArrayList<String>()
        for (c in ordered) {
            try {
                val r = if (c.relPath != null) api().carPost(c.relPath, body)
                    else api().http("POST", c.fullUrl!!, api().headers(body), body = body, form = true)
                val code = if (r.has("code")) r.optInt("code", -999) else r.optInt("result", -999)
                val m = msg(r).take(60)
                val arr = if (code == 0 || code == 200) extractMsgArray(r) else null
                if (arr != null) {
                    store.msgListPath = c.tag
                    val list = arr.map { o ->
                        val title = o.optString("title").ifBlank { o.optString("subject") }.ifBlank { o.optString("name") }
                        val text = o.optString("message").ifBlank { o.optString("content") }.ifBlank { o.optString("text") }
                        val unread = when {
                            o.has("readFlag") -> !o.optBoolean("readFlag", true)
                            o.has("read_flag") -> !o.optBoolean("read_flag", true)
                            o.has("isRead") -> !o.optBoolean("isRead", true)
                            else -> false
                        }
                        CarMsg(title.trim(), text.trim(), parseMsgTime(o), unread)
                    }.sortedByDescending { it.timeMs }
                    val pathInfo = "来源 ${c.tag} · 本页 ${list.size} 条"
                    return@withContext MsgListResult(true, list, pathInfo)
                }
                debugParts.add("${c.tag} code=$code msg=${scrubGeo(m)}")
            } catch (e: Exception) {
                debugParts.add("${c.tag} 异常：${scrubGeo((e.message ?: "网络错误").take(50))}")
            }
        }
        store.msgListPath = ""
        MsgListResult(false, emptyList(), "已尝试 4 个国内候选路径均未返回消息列表：\n" + debugParts.joinToString("\n"))
    }

    /**
     * 后台值守轮询官方新消息：首轮只记录最新时间基线不弹历史消息；
     * 之后只对时间晚于基线的新消息按开关推送（OTA/固件升级类单独开关，默认开启；其它官方消息默认关闭防营销打扰）。
     */
    suspend fun pollCarMessagesForNotify() {
        if (!loggedIn()) return
        if (!store.msgNotifyOta && !store.msgNotifyAll) return
        val res = runCatching { fetchCarMessages(1, 10) }.getOrNull() ?: return
        if (!res.ok || res.messages.isEmpty()) return
        val latestTs = res.messages.maxOf { it.timeMs }
        if (latestTs <= 0L) return
        val last = store.msgNotifyLastTs
        if (last <= 0L) {
            store.msgNotifyLastTs = latestTs
            return
        }
        val fresh = res.messages.filter { it.timeMs > last }.sortedByDescending { it.timeMs }
        store.msgNotifyLastTs = latestTs
        if (fresh.isEmpty()) return

        val otaRe = Regex("""(\bota\b|\bfota\b|固件|系统升级|软件升级|版本升级|新版本|升级推送|车机升级|更新推送)""", RegexOption.IGNORE_CASE)
        val otaList = fresh.filter { it.title.contains(otaRe) || it.text.take(200).contains(otaRe) }
        if (store.msgNotifyOta && otaList.isNotEmpty()) {
            val first = otaList.first()
            val bodyText = first.title.ifBlank { first.text.take(80) }.ifBlank { "官方推送了系统升级相关消息，打开 App 查看详情" }
            Notifier.alertExtra(appCtx, 1101, "车机 OTA / 系统升级通知", bodyText)
        }
        if (store.msgNotifyAll) {
            val others = fresh.filter { it !in otaList }
            if (others.isNotEmpty()) {
                val first = others.first()
                val bodyText = first.title.ifBlank { first.text.take(80) }
                Notifier.alertExtra(appCtx, 1102, "零跑官方新消息", bodyText)
            }
        }
    }
}

package cn.imartin.leaplite.data

/**
 * 车型能力表。
 *
 * 这里只放"官方配置"层面的固定信息（几座、有没有第三排、有没有增程版），
 * 不猜车端信号；车上到底有没有某项功能，仍以 signalMap 是否回报为准。
 * 用途：同一个 App 装在不同车上时自动显隐对应的卡片（如 C16 才有三排座椅、增程版才显示油量）。
 */
data class ModelSpec(
    /** 型号，如 C10 / C11 / C16 / B10 */
    val code: String,
    /** 座位数，5 座 / 6 座 / 7 座 */
    val seats: Int,
    /** 官方是否有增程版（实际有没有油，看 3235 油量信号） */
    val erevOption: Boolean,
    /**
     * 二排座椅加热/通风的车型配置：
     * true=已知车系提供；false=已知车系不提供；null=年款/配置不确定，按信号回报判断。
     */
    val rearClimate: Boolean? = null
) {
    val thirdRow: Boolean get() = seats >= 6
    val seatText: String
        get() = when (seats) {
            4 -> "四座"
            6 -> "六座"
            7 -> "七座"
            else -> "五座"
        }
}

/**
 * 当前登录车辆的实际能力。
 *
 * 车型表只决定座位数、是否有增程版本等硬件大类；账号共享权限以云端 rightList 为准。
 * 云端没给数字权限码时不做激进隐藏，避免因为字段格式变化把 C10/C11 的正常按钮藏掉。
 */
data class VehicleCapabilities(
    val model: ModelSpec,
    val rights: Set<String> = emptySet(),
    val abilities: Set<String> = emptySet(),
    val moduleRights: Set<String> = emptySet(),
    val state: CarState? = null
) {
    private val numericRights: Set<Int> =
        rights.mapNotNull { it.trim().toIntOrNull() }.toSet()

    /** 只有云端确实下发了数字权限码时才按权限隐藏；字符串权限体系保持兼容显示。 */
    val permissionAware: Boolean = numericRights.isNotEmpty()

    fun hasRight(vararg codes: Int): Boolean {
        if (!permissionAware) return true
        return codes.any { it in numericRights }
    }

    val thirdRow: Boolean get() = model.thirdRow
    val hasFuelTank: Boolean get() = CarModel.hasFuel(state)

    /**
     * 二排加热/通风状态卡是否展示。
     *
     * C10/B10 等已知没有二排舒适配置的车型，不能因为云端把未支持 DID 补成 0 就显示四行；
     * 只有真实回报过非零档位时才作为新配置/协议差异兜底出现。未知车型则要求信号 key 存在。
     */
    val showRearClimate: Boolean
        get() {
            val raw = state?.raw ?: return model.rearClimate == true
            val keys = listOf("1879", "1880", "3727", "3728")
            val hasActiveLevel = keys.any { (raw[it] ?: 0.0) != 0.0 }
            return when (model.rearClimate) {
                true -> true
                false -> hasActiveLevel
                null -> keys.any { raw.containsKey(it) } || hasActiveLevel
            }
        }

    /** 首页/设置里的快捷动作是否可显示。页面跳转类动作不依赖车控权限。 */
    fun supportsQuickAction(id: String): Boolean = when (id) {
        "find" -> hasRight(120)
        "trunk" -> hasRight(130)
        "window" -> hasRight(230)
        "lock", "unlock" -> hasRight(110)
        "sunshade" -> hasRight(161, 240)
        "climate" -> hasRight(170, 171)
        else -> true
    }

    /** 193 开始/停止充电，公开协议标注 C10/B10 等新车型支持，最终仍由云端权限和车端执行决定。 */
    val canRemoteChargeSwitch: Boolean get() = hasRight(193)

    val summary: String
        get() = buildList {
            add(model.seatText)
            add(if (hasFuelTank) "增程/燃油" else "纯电或未回报油量")
            if (permissionAware) add("${numericRights.size} 项车控权限")
            if (abilities.isNotEmpty()) add("${abilities.size} 项硬件标记")
        }.joinToString(" · ")
}

object CarModel {

    private val table = listOf(
        ModelSpec("C10", 5, true, rearClimate = false),
        ModelSpec("C11", 5, true, rearClimate = true),
        ModelSpec("C16", 6, true, rearClimate = true),
        ModelSpec("B10", 5, false, rearClimate = false),
        ModelSpec("B01", 5, false),
        ModelSpec("C01", 5, false),
        ModelSpec("T03", 4, false)
    )

    /** 从车端 carType / 昵称里抠型号；认不出来按 C10 走（本 App 的主要用户是 C10）。 */
    fun code(carType: String?, name: String?): String {
        val raw = listOfNotNull(carType, name).joinToString(" ")
        return Regex("[A-Za-z]\\d{1,2}").find(raw)?.value?.uppercase() ?: "C10"
    }

    fun of(carType: String?, name: String?): ModelSpec {
        val c = code(carType, name)
        return table.firstOrNull { it.code == c } ?: ModelSpec(c, 5, false)
    }

    fun of(v: VehicleInfo?): ModelSpec = of(v?.carType, v?.name)

    fun capabilities(v: VehicleInfo?, state: CarState? = null): VehicleCapabilities =
        VehicleCapabilities(
            model = of(v),
            rights = v?.rights ?: emptySet(),
            abilities = v?.abilities ?: emptySet(),
            moduleRights = v?.moduleRights ?: emptySet(),
            state = state
        )

    fun capabilities(carType: String?, name: String?, state: CarState? = null): VehicleCapabilities =
        VehicleCapabilities(model = of(carType, name), state = state)

    /** 实时判断有没有油：车端报了 3235 油量才算增程车在用油。 */
    fun hasFuel(s: CarState?): Boolean = s?.fuelPct != null
}

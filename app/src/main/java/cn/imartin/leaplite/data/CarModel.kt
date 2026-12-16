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
    val erevOption: Boolean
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

object CarModel {

    private val table = listOf(
        ModelSpec("C10", 5, true),
        ModelSpec("C11", 5, true),
        ModelSpec("C16", 6, true),
        ModelSpec("B10", 5, false),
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

    /** 实时判断有没有油：车端报了 3235 油量才算增程车在用油。 */
    fun hasFuel(s: CarState?): Boolean = s?.fuelPct != null
}

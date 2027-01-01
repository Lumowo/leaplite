package cn.imartin.leaplite.data

/** id 用于本地存储和设置备份，调整显示顺序时保持不变。 */
enum class QuickAction(
    val id: String,
    val label: String,
    val title: String = label,
    private vararg val rights: Int
) {
    Find("find", "寻车", "鸣笛寻车", 120),
    Climate("climate", "空调", "空调速控", 170, 171),
    Trunk("trunk", "后备箱", "后备箱开关", 130),
    Windows("window", "关窗", "车窗全关", 230),
    Lock("lock", "上锁", "上锁", 110),
    Unlock("unlock", "解锁", "解锁", 110),
    Sunshade("sunshade", "遮阳帘", "遮阳帘开关", 161, 240),
    Remind("remind", "离车提醒"),
    Energy("energy", "充电"),
    Records("records", "统计");

    fun availableFor(car: VehicleCapabilities): Boolean =
        rights.isEmpty() || car.hasRight(*rights)

    companion object {
        val defaults = listOf(Find, Trunk, Windows, Remind)
        val defaultIds = defaults.joinToString(",") { it.id }
    }
}

/** 首页和设置使用同一份可见顺序。兼容旧版三格配置和来自其他车辆的备份。 */
class QuickLayout(configured: List<String>, car: VehicleCapabilities) {
    val choices = QuickAction.entries.filter { it.availableFor(car) }
    private val preferred = configured.mapNotNull { id -> choices.find { it.id == id } }
    val slots = (preferred + QuickAction.defaults + choices)
        .filter { it in choices }.distinct().take(QuickAction.defaults.size)

    /** 选到已有按钮时交换两个位置，以免去重后其它按钮跟着移位。 */
    fun replace(index: Int, action: QuickAction): List<String>? {
        if (action !in choices || index !in slots.indices || slots[index] == action) return null
        val previous = slots.indexOf(action)
        val next = slots.toMutableList()
        if (previous >= 0) next[previous] = next[index]
        next[index] = action
        return next.map { it.id }
    }
}

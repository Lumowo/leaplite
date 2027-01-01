package cn.imartin.leaplite.svc

import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.Store
import java.util.Locale

/**
 * 离车提醒的判定口径，后台值守和页面上的「立即检查」共用一份，
 * 避免两边阈值、勾选项、文案不一致。
 */
object RemindEval {
    internal data class Checks(
        val lock: Boolean = false,
        val window: Boolean = false,
        val trunk: Boolean = false,
        val tire: Boolean = false,
        val soc: Boolean = false
    )

    internal data class Assessment(
        val issues: List<String>,
        val normal: List<String>,
        val unknown: List<String>
    ) {
        val manualMessage: String
            get() {
                val missing = unknown.joinToString("、")
                return when {
                    issues.isNotEmpty() -> "检查到问题：${issues.joinToString(" · ")}" +
                        if (unknown.isNotEmpty()) "；未能确认：$missing" else ""
                    unknown.isNotEmpty() -> "车况数据不足，未能确认：$missing"
                    normal.isNotEmpty() -> "检查通过 · ${normal.joinToString(" · ")}"
                    else -> "未开启可立即检查的项目"
                }
            }
    }

    /** 只返回已确认的异常；空列表不表示所有检查项均正常。 */
    fun issues(s: CarState, store: Store, cabin: Boolean): List<String> =
        assess(s, store, cabin).issues

    /** 只返回已确认正常的勾选项。 */
    fun okParts(s: CarState, store: Store, cabin: Boolean): List<String> =
        assess(s, store, cabin).normal

    internal fun assess(s: CarState, store: Store, cabin: Boolean): Assessment =
        assess(s, Checks(store.remindLock, store.remindWindow, store.remindTrunk, store.remindTire, store.remindSoc), cabin)

    /**
     * @param cabin 后台只在离车后检查门锁、车窗、尾门；手动检查不受驻车时长限制。
     */
    internal fun assess(s: CarState, checks: Checks, cabin: Boolean): Assessment {
        val issues = ArrayList<String>()
        val normal = ArrayList<String>()
        val unknown = ArrayList<String>()
        fun record(status: Boolean?, label: String, ok: String, issue: () -> String) {
            when (status) {
                true -> normal.add(ok)
                false -> issues.add(issue())
                null -> unknown.add(label)
            }
        }

        if (cabin) {
            if (checks.lock) record(s.locked, "门锁", "车门已锁") { "车门未锁" }
            if (checks.window) record(s.windowsClosed, "车窗", "车窗已关") {
                "车窗未关（${s.windowsOpen} 扇）"
            }
            if (checks.trunk) record(s.trunkClosed, "后备箱", "后备箱已关") { "后备箱未关" }
        }
        if (checks.tire) record(s.tiresOkForReminder, "胎压", "胎压正常") {
            "胎压异常 " + s.tires.joinToString("/") {
                if (it == null) "—" else String.format(Locale.CHINA, "%.1f", it)
            }
        }
        if (checks.soc) {
            val soc = s.soc
            when {
                soc == null -> unknown.add("电量")
                soc <= 20.0 -> issues.add("电量偏低 ${soc.toInt()}%")
                else -> normal.add("电量 ${soc.toInt()}%")
            }
        }
        return Assessment(issues, normal, unknown)
    }
}

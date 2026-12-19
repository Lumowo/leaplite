package cn.imartin.leaplite.svc

import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.Store
import java.util.Locale

/**
 * 离车提醒的判定口径，后台值守和页面上的「立即检查」共用一份，
 * 避免两边阈值、勾选项、文案不一致。
 */
object RemindEval {

    /**
     * 按勾选项目算出当前问题列表，空列表表示全部正常。
     *
     * @param cabin 是否判定车门/车窗/后备箱。后台只有真正离车（驻车满用户设定的等待秒数）才判；
     * 手动「立即检查」传 true，不受驻车时长限制。
     */
    fun issues(s: CarState, store: Store, cabin: Boolean): List<String> {
        val out = ArrayList<String>()
        if (cabin) {
            if (store.remindLock && s.locked == false) out.add("车门未锁")
            if (store.remindWindow && s.windowsOpen > 0) {
                out.add("车窗未关（${s.windowsOpen} 扇）")
            }
            if (store.remindTrunk && s.trunkOpen) out.add("后备箱未关")
        }
        val lowTire = s.tires.any { it in 0.1..1.99 }
        if (store.remindTire && (s.tireAlarm || lowTire)) {
            out.add(
                "胎压异常 " + s.tires.joinToString("/") {
                    String.format(Locale.CHINA, "%.1f", it)
                }
            )
        }
        val soc = s.soc ?: 100.0
        if (store.remindSoc && soc <= 20.0) out.add("电量偏低 ${soc.toInt()}%")
        return out
    }

    /**
     * 全部正常时的正向清单，只包含勾选了且能明确判定的项目。
     * 可能为空（一个检查项都没开），调用方需要给兜底文案。
     */
    fun okParts(s: CarState, store: Store, cabin: Boolean): List<String> {
        val ok = ArrayList<String>()
        if (cabin) {
            if (store.remindLock && s.locked == true) ok.add("车门已锁")
            if (store.remindWindow && s.windowsOpen == 0) ok.add("车窗已关")
            if (store.remindTrunk && !s.trunkOpen) ok.add("后备箱已关")
        }
        val lowTire = s.tires.any { it in 0.1..1.99 }
        if (store.remindTire && !s.tireAlarm && !lowTire) ok.add("胎压正常")
        val soc = s.soc
        if (store.remindSoc && soc != null && soc > 20.0) ok.add("电量 ${soc.toInt()}%")
        return ok
    }
}

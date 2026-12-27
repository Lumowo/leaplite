package cn.imartin.leaplite.ui

import android.content.Context
import cn.imartin.leaplite.svc.TipActivity

/**
 * 全站统一的结果轻提示：一律走屏幕顶部的黑胶囊窗口。
 *
 * 为什么不用系统 Toast：Toast 由系统摆位置，默认落在屏幕底部，`setGravity` 在多数国产
 * 系统上会被 ROM 覆盖掉（实测 iQOO/OriginOS 压不住）。顶部位置只能由我们自己的窗口决定，
 * 所以磁贴、小组件、App 内弹窗都统一交给 [TipActivity]，视觉上是同一条黑胶囊。
 *
 * @param long 需要多停一会儿的长提示（如带排查建议的失败原因）
 */
fun tip(ctx: Context, text: String, long: Boolean = false) {
    TipActivity.show(ctx, text, if (long) 4_000L else 2_400L)
}

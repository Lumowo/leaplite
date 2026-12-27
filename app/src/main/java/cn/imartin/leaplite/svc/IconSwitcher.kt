package cn.imartin.leaplite.svc

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import cn.imartin.leaplite.ui.Palettes

/**
 * 桌面图标跟随配色。
 *
 * Android 的图标是编译期资源，运行时改不了，唯一办法是给每套配色注册一个
 * activity-alias（见 Manifest 里的 LaunchGray / LaunchRose / ...），
 * 切换时把目标别名设为 enabled、其余设为 disabled。
 *
 * 这里故意用 DONT_KILL_APP：切换不能把正在跑的前台服务和通知打断。
 * 代价是桌面会重建一次图标，部分 ROM 会把它挪位置或干脆不显示，
 * 所以这个能力由 Store.iconFollowPalette 控制，默认关闭。
 */
object IconSwitcher {

    /** 下标必须与 [Palettes.all] 顺序严格一致 */
    private val ALIASES = listOf(
        "LaunchGray",   // 石墨
        "LaunchRose",   // 玫红
        "LaunchOrange", // 活力橙
        "LaunchBlue",   // 电能蓝
        "LaunchGreen",  // 墨绿
        "LaunchPurple"  // 深紫
    )

    val available: Boolean get() = ALIASES.isNotEmpty()

    /**
     * 切到第 [palette] 套图标。
     * 先启用目标再停用其余：中间不存在"一个入口都没有"的瞬间，
     * 万一中途抛异常，至少还有一个别名可用，不会把 App 从桌面抹掉。
     */
    fun apply(ctx: Context, palette: Int) {
        val want = palette.coerceIn(0, ALIASES.lastIndex)
        val pm = ctx.packageManager
        val pkg = ctx.packageName

        val target = ComponentName(pkg, "$pkg.${ALIASES[want]}")
        if (pm.getComponentEnabledSetting(target) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            pm.setComponentEnabledSetting(
                target,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }

        ALIASES.forEachIndexed { i, name ->
            if (i == want) return@forEachIndexed
            val c = ComponentName(pkg, "$pkg.$name")
            if (pm.getComponentEnabledSetting(c) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                pm.setComponentEnabledSetting(
                    c,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    /**
     * 把图标恢复到默认那套（关闭"图标跟随"时用）。
     * 不全部禁用：始终留一个 launcher 入口，否则桌面上就找不到这个 App 了。
     */
    fun resetToDefault(ctx: Context) = apply(ctx, Palettes.DEFAULT)
}

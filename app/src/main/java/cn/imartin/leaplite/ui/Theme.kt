package cn.imartin.leaplite.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0 跟随系统 / 1 白天 / 2 黑夜 → 是否真的用深色 */
fun resolveDark(context: Context, mode: Int): Boolean = when (mode) {
    2 -> true
    1 -> false
    else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
}

/**
 * 一套 token，两种明暗。
 *
 * 底色和文字由配色所属的中性色族决定（暖灰 / 冷灰 / 绿灰），强调色由配色决定：
 * 白天 = 浅底深字 + 深强调色，黑夜 = 深底浅字 + 浅强调色。
 *
 * 强调色必须和警示语义色分得开：warn（琥珀）与 danger（红）是固定的语义色。
 * 六套主色（石墨 / 玫红 / 活力橙 / 电能蓝 / 墨绿 / 深紫）在色相上彼此拉开，
 * 暖色那两套把 warn 压成暗琥珀、danger 加深一档，所以主按钮不会被误读成警告，
 * 也不会出现两套配色一眼分不出来。
 *
 * 全站只有三种颜色：主题强调色（读数、"正常"、正常态的文字与图标）、
 * warn（琥珀，提醒）和 danger（红，报警）。早先还有第四种"成功绿"，
 * 换配色时它一动不动，界面看着像没跟主题走，已经整体并进强调色。
 *
 * 所有值都是 mutableStateOf，切换时正在读它们的 Composable 会自动重组，
 * 因此 _st / 各页面不需要任何改动。
 */
/**
 * 一套配色 = 强调色（白天/黑夜）+ 两个语义色 + 所属中性色族。
 *
 * 中性色不在这张表里重复：6 套配色按族共用三组（暖灰 / 冷灰 / 绿灰），
 * 所以加一套新配色只需要加 6 个强调色值和 4 个语义色，不用再填一遍底色。
 */
data class PaletteSpec(
    val label: String,
    val dayAccent: Long,
    val daySoft: Long,
    val dayOnAccent: Long,
    val nightAccent: Long,
    val nightSoft: Long,
    val nightOnAccent: Long,
    /** 0 绿灰 / 1 暖灰 / 2 冷灰 */
    val family: Int,
    val dayWarn: Long,
    val dayDanger: Long,
    val nightWarn: Long,
    val nightDanger: Long
)

/**
 * 可选配色表。顺序就是设置页里色点的顺序，第一项是默认。
 * 新增配色只要往这里追加一行；索引会存进 Store，超出范围时回落到默认。
 */
object Palettes {

    val all = listOf(
        // 石墨：纯中性，最朴素的一套。红橙警示色在灰底上反而最跳，逼着眼睛去看
        // 注意 soft 要比中性底深一档（E6E6EA vs F5F6F8），否则浅底按钮会化进页面里看不出形状
        PaletteSpec(
            "石墨",
            0xFF26272B, 0xFFE6E6EA, 0xFFFFFFFF,
            0xFFC9CBD2, 0x22C9CBD2, 0xFF1A1A1D,
            2,
            0xFFB45309, 0xFFB3261E,
            0xFFF2A93C, 0xFFFF7A66
        ),
        // 玫红：色相 340°，和 danger 的正红差一档，不会和删除类动作糊在一起
        PaletteSpec(
            "玫红",
            0xFFA81D3C, 0xFFFAE9ED, 0xFFFFFFFF,
            0xFFEC7A93, 0x22EC7A93, 0xFF1A070C,
            1,
            0xFF8F6400, 0xFFA3170F,
            0xFFE5A13C, 0xFFFF7A66
        ),
        // 活力橙：暖而跳，警告色压成暗琥珀以示区别
        PaletteSpec(
            "活力橙",
            0xFFC2410C, 0xFFFDEDE3, 0xFFFFFFFF,
            0xFFFBB07A, 0x22FBB07A, 0xFF231004,
            1,
            0xFF8A5A00, 0xFFA3170F,
            0xFFE5A13C, 0xFFFF7A66
        ),
        // 电能蓝：与充电语义同场，和红橙两档警示色都不打架
        PaletteSpec(
            "电能蓝",
            0xFF1F5BC4, 0xFFE9EFFB, 0xFFFFFFFF,
            0xFF5B9BFF, 0x225B9BFF, 0xFF08111F,
            2,
            0xFFB45309, 0xFFB3261E,
            0xFFF2A93C, 0xFFFF6B6B
        ),
        // 墨绿：最初的一套，留在这里不删
        PaletteSpec(
            "墨绿",
            0xFF0F766E, 0xFFE1F0EC, 0xFFFFFFFF,
            0xFF2BD4B7, 0x222BD4B7, 0xFF06251F,
            0,
            0xFFB45309, 0xFFB3261E,
            0xFFF2A93C, 0xFFFF6B6B
        ),
        // 深紫：色相 265°，夹在蓝（222°）和玫红（340°）中间但不近，冷色里最好认的一套
        PaletteSpec(
            "深紫",
            0xFF5B3AA8, 0xFFEFEAFB, 0xFFFFFFFF,
            0xFFA98BF5, 0x22A98BF5, 0xFF0D0819,
            2,
            0xFFB45309, 0xFFB3261E,
            0xFFF2A93C, 0xFFFF6B6B
        )
    )

    const val DEFAULT = 0

    fun of(index: Int): PaletteSpec = all.getOrElse(index) { all[DEFAULT] }

    /** 存进 Store 的下标可能因为降级、手改而越界，统一在这里夹紧 */
    fun clamp(index: Int): Int = index.coerceIn(0, all.lastIndex)
}

/**
 * 一套中性色：底色、卡片、文字、描边、深色舞台。
 * 三族 × 明暗共 6 组，是 [D] 和桌面小组件（RemoteViews 走不了 Compose 令牌）唯一的取值处，
 * 免得两边各写一份灰度，换族时只改一边。
 */
data class Neutral(
    val bg: Long,
    val card: Long,
    val stage: Long,
    val ink: Long,
    val ink2: Long,
    val ink3: Long,
    val line: Long,
    val trackBg: Long,
    val onStage: Long,
    val onStage2: Long
)

object Neutrals {

    /** 0 绿灰 / 1 暖灰 / 2 冷灰，family 越界按暖灰处理 */
    fun of(family: Int, dark: Boolean): Neutral = when (family) {
        2 -> if (dark) Neutral(
            0xFF101217, 0xFF1B1E26, 0xFF141A22,
            0xFFEDF1F6, 0xFF9AA3AF, 0xFF929DAC,
            0xFF262C34, 0xFF272C35,
            0xFFF4F7FB, 0xB8F4F7FB
        ) else Neutral(
            0xFFF0F2F6, 0xFFFFFFFF, 0xFF111722,
            0xFF171A1F, 0xFF4A5260, 0xFF626C7B,
            0xFFE3E6EC, 0xFFEFF2F6,
            0xFFF4F7FB, 0xB8F4F7FB
        )

        0 -> if (dark) Neutral(
            0xFF0F1514, 0xFF1A211F, 0xFF121B19,
            0xFFEAF2F0, 0xFF9AA8A3, 0xFF8F9F99,
            0xFF27312D, 0xFF232C29,
            0xFFF2F7F5, 0xB8F2F7F5
        ) else Neutral(
            0xFFF3F5F1, 0xFFFFFFFF, 0xFF12211E,
            0xFF142421, 0xFF4C615C, 0xFF5D7069,
            0xFFE2EAE6, 0xFFEEF2EE,
            0xFFF2F7F5, 0xB8F2F7F5
        )

        else -> if (dark) Neutral(
            0xFF12100E, 0xFF1D1917, 0xFF16120F,
            0xFFF2EDEA, 0xFFA79C94, 0xFFA99C92,
            0xFF2B2522, 0xFF241F1B,
            0xFFF7F3F0, 0xB8F7F3F0
        ) else Neutral(
            0xFFF7F5F3, 0xFFFFFFFF, 0xFF17120F,
            0xFF1B1714, 0xFF544B45, 0xFF726457,
            0xFFE9E3DD, 0xFFF2EEEA,
            0xFFF7F3F0, 0xB8F7F3F0
        )
    }
}

object D {

    private var dark by mutableStateOf(false)
    val isDark: Boolean get() = dark

    /** 当前配色下标，见 [Palettes.all] */
    private var paletteIndex by mutableStateOf(Palettes.DEFAULT)
    val palette: Int get() = paletteIndex

    // 初始值就取默认那套（石墨 + 冷灰），这样 apply 之前的首帧也不会闪一下别的色
    var bg by mutableStateOf(Color(0xFFF0F2F6)); private set
    var card by mutableStateOf(Color(0xFFFFFFFF)); private set
    var stage by mutableStateOf(Color(0xFF111722)); private set
    var accent by mutableStateOf(Color(0xFF26272B)); private set
    var accentSoft by mutableStateOf(Color(0xFFE6E6EA)); private set
    var onAccent by mutableStateOf(Color(0xFFFFFFFF)); private set
    var ink by mutableStateOf(Color(0xFF171A1F)); private set
    var ink2 by mutableStateOf(Color(0xFF4A5260)); private set
    var ink3 by mutableStateOf(Color(0xFF626C7B)); private set
    var line by mutableStateOf(Color(0xFFE3E6EC)); private set
    var warn by mutableStateOf(Color(0xFFB45309)); private set
    var danger by mutableStateOf(Color(0xFFB3261E)); private set
    var onStage by mutableStateOf(Color(0xFFF4F7FB)); private set
    var onStage2 by mutableStateOf(Color(0xB8F4F7FB)); private set
    var shadowSoft by mutableStateOf(Color(0x17000000)); private set
    var shadowSpot by mutableStateOf(Color(0x30000000)); private set

    /** 分段控件、图标底块的浅槽色 */
    var trackBg by mutableStateOf(Color(0xFFEFF2F6)); private set

    /** 卡片圆角 */
    val r = 18.dp
    /** 卡内层块圆角（卡里的次级方块、输入框、快捷入口） */
    val rIn = 12.dp
    /** 浮层圆角（确认弹窗、诊断浮层、方案编辑等 Dialog/Sheet，比卡片大一档） */
    val rSheet = 24.dp

    /**
     * 应用「深浅 × 配色」。两个维度独立：换配色不动明暗，换明暗不动配色。
     * 不传 palette 时沿用当前那套，所以旧调用点（只改明暗）语义不变。
     */
    fun apply(dark: Boolean, palette: Int = paletteIndex) {
        this.dark = dark
        paletteIndex = Palettes.clamp(palette)
        val p = Palettes.of(paletteIndex)
        accent = Color(if (dark) p.nightAccent else p.dayAccent)
        accentSoft = Color(if (dark) p.nightSoft else p.daySoft)
        onAccent = Color(if (dark) p.nightOnAccent else p.dayOnAccent)
        warn = Color(if (dark) p.nightWarn else p.dayWarn)
        danger = Color(if (dark) p.nightDanger else p.dayDanger)
        shadowSoft = Color(if (dark) 0x40000000 else 0x17000000)
        shadowSpot = Color(if (dark) 0x66000000 else 0x30000000)
        applyFamily(p.family, dark)
    }

    /** 中性色三族：绿灰 / 暖灰 / 冷灰。表在 [Neutrals]，这里只负责搬进可变状态。 */
    private fun applyFamily(family: Int, dark: Boolean) {
        val n = Neutrals.of(family, dark)
        bg = Color(n.bg)
        card = Color(n.card)
        stage = Color(n.stage)
        ink = Color(n.ink)
        ink2 = Color(n.ink2)
        ink3 = Color(n.ink3)
        line = Color(n.line)
        trackBg = Color(n.trackBg)
        onStage = Color(n.onStage)
        onStage2 = Color(n.onStage2)
    }
}

object T {
    /**
     * 所有字号都显式给 lineHeight：有些手机换过系统字体（手写体、加宽体），
     * 这类字体的行高比默认字体大，不给就会上下两行挤在一起。
     */
    val display = TextStyle(
        fontSize = 46.sp,
        lineHeight = 52.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-2.0).sp,
        fontFeatureSettings = "tnum"
    )
    val h1 = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.5).sp)

    /** 页标题：PageHead 专用。全站所有页面标题只取这一个，不再各页手写 18sp。 */
    val pageTitle = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)

    /** 页副标：页标题下面那行灰色小字。 */
    val pageSub = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)
    val h2 = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val bodyM = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val cap = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal)
    val capM = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)

    /** 按钮文字：Btn 与各处自绘动作按钮共用，不要再手写 13sp。 */
    val btn = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)

    /** 仪表环内的主数字（电量百分比等）。 */
    val ringNum = TextStyle(fontSize = 27.sp, lineHeight = 31.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1.4).sp)
    val micro = TextStyle(fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)
    val title = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp)
    val num = TextStyle(
        fontSize = 19.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )
    val numBig = TextStyle(
        fontSize = 33.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum"
    )
}

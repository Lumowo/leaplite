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
 * 白天 = 晨雾：灰白底、墨绿强调、白色卡片带柔和投影。
 * 黑夜 = 夜航：近黑底、亮绿强调、卡片靠 1dp 描边分层（深色下投影看不出来）。
 *
 * 所有值都是 mutableStateOf，切换时正在读它们的 Composable 会自动重组，
 * 因此 _st / 各页面不需要任何改动。
 */
object D {

    private var dark by mutableStateOf(false)
    val isDark: Boolean get() = dark

    var bg by mutableStateOf(Color(0xFFF3F5F1)); private set
    var card by mutableStateOf(Color(0xFFFFFFFF)); private set
    var stage by mutableStateOf(Color(0xFF12211E)); private set
    var accent by mutableStateOf(Color(0xFF0F766E)); private set
    var accentSoft by mutableStateOf(Color(0xFFE1F0EC)); private set
    var onAccent by mutableStateOf(Color(0xFFFFFFFF)); private set
    var ink by mutableStateOf(Color(0xFF142421)); private set
    var ink2 by mutableStateOf(Color(0xFF4C615C)); private set
    var ink3 by mutableStateOf(Color(0xFF75867F)); private set
    var line by mutableStateOf(Color(0xFFE2EAE6)); private set
    var warn by mutableStateOf(Color(0xFFB45309)); private set
    var danger by mutableStateOf(Color(0xFFB3261E)); private set
    var onStage by mutableStateOf(Color(0xFFF2F7F5)); private set
    var onStage2 by mutableStateOf(Color(0x9EF2F7F5)); private set
    var stageTop by mutableStateOf(Color(0xFF1A2E29)); private set
    var stageBottom by mutableStateOf(Color(0xFF0C1714)); private set
    var hairline by mutableStateOf(Color(0x12FFFFFF)); private set
    var shadowSoft by mutableStateOf(Color(0x17000000)); private set
    var shadowSpot by mutableStateOf(Color(0x30000000)); private set
    var bgTop by mutableStateOf(Color(0xFFF3F5F1)); private set
    var bgBottom by mutableStateOf(Color(0xFFF3F5F1)); private set
    var cardTop by mutableStateOf(Color(0xFFFFFFFF)); private set
    var cardBottom by mutableStateOf(Color(0xFFF7FBF9)); private set
    var glow by mutableStateOf(Color(0x220F766E)); private set
    var glow2 by mutableStateOf(Color(0x000F766E)); private set

    // ---- 首页美化专用 token：只被首页新组件读取，其他页面仍用上面的原值 ----
    /** 卡片渐变的上沿，比 cardTop 更亮一档 */
    var cardHi by mutableStateOf(Color(0xFFFFFFFF)); private set
    /** 卡片渐变的下沿，极淡的冷调 */
    var cardLo by mutableStateOf(Color(0xFFFAFCFB)); private set
    /** 分段控件、图标底块的浅槽色 */
    var trackBg by mutableStateOf(Color(0xFFEEF2EE)); private set
    /** 双层柔和投影：近影与远影 */
    var softShade by mutableStateOf(Color(0x0D000000)); private set
    var softShade2 by mutableStateOf(Color(0x0F000000)); private set
    /** 首页卡片圆角 */
    val rHome = 24.dp

    val r = 20.dp
    val rIn = 14.dp
    val rBig = 26.dp

    fun apply(dark: Boolean) {
        this.dark = dark
        if (dark) {
            bg = Color(0xFF0F1514)
            card = Color(0xFF1A211F)
            stage = Color(0xFF121B19)
            accent = Color(0xFF2BD4B7)
            accentSoft = Color(0x222BD4B7)
            onAccent = Color(0xFF06251F)
            ink = Color(0xFFEAF2F0)
            ink2 = Color(0xFF9AA8A3)
            ink3 = Color(0xFF6B7A75)
            line = Color(0xFF27312D)
            warn = Color(0xFFF2A93C)
            danger = Color(0xFFFF6B6B)
            onStage = Color(0xFFF2F7F5)
            onStage2 = Color(0x9EF2F7F5)
            stageTop = Color(0xFF22302B)
            stageBottom = Color(0xFF111B18)
            hairline = Color(0x1AFFFFFF)
            shadowSoft = Color(0x40000000)
            shadowSpot = Color(0x66000000)
            bgTop = Color(0xFF101715)
            bgBottom = Color(0xFF101715)
            cardTop = Color(0xFF1E2623)
            cardBottom = Color(0xFF151D1A)
            glow = Color(0x2E2BD4B7)
            glow2 = Color(0x002BD4B7)
            cardHi = Color(0xFF232B28)
            cardLo = Color(0xFF181F1D)
            trackBg = Color(0xFF232C29)
            softShade = Color(0x66000000)
            softShade2 = Color(0x88000000)
        } else {
            bg = Color(0xFFF3F5F1)
            card = Color(0xFFFFFFFF)
            stage = Color(0xFF12211E)
            accent = Color(0xFF0F766E)
            accentSoft = Color(0xFFE1F0EC)
            onAccent = Color(0xFFFFFFFF)
            ink = Color(0xFF142421)
            ink2 = Color(0xFF4C615C)
            ink3 = Color(0xFF75867F)
            line = Color(0xFFE2EAE6)
            warn = Color(0xFFB45309)
            danger = Color(0xFFB3261E)
            onStage = Color(0xFFF2F7F5)
            onStage2 = Color(0x9EF2F7F5)
            stageTop = Color(0xFF1A2E29)
            stageBottom = Color(0xFF0C1714)
            hairline = Color(0x12FFFFFF)
            shadowSoft = Color(0x17000000)
            shadowSpot = Color(0x30000000)
            bgTop = Color(0xFFF3F5F1)
            bgBottom = Color(0xFFF3F5F1)
            cardTop = Color(0xFFFFFFFF)
            cardBottom = Color(0xFFF7FBF9)
            glow = Color(0x220F766E)
            glow2 = Color(0x000F766E)
            cardHi = Color(0xFFFFFFFF)
            cardLo = Color(0xFFFAFCFB)
            trackBg = Color(0xFFEEF2EE)
            softShade = Color(0x0D000000)
            softShade2 = Color(0x0F000000)
        }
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
    val h2 = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val bodyM = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val cap = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal)
    val capM = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)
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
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

    var bg by mutableStateOf(Color(0xFFF2F2F4)); private set
    var card by mutableStateOf(Color(0xFFFFFFFF)); private set
    var stage by mutableStateOf(Color(0xFF101012)); private set
    var accent by mutableStateOf(Color(0xFF0E7A5F)); private set
    var accentSoft by mutableStateOf(Color(0xFFE7F0EC)); private set
    var onAccent by mutableStateOf(Color(0xFFFFFFFF)); private set
    var ink by mutableStateOf(Color(0xFF111114)); private set
    var ink2 by mutableStateOf(Color(0xFF6C6C73)); private set
    var ink3 by mutableStateOf(Color(0xFFA3A3AA)); private set
    var line by mutableStateOf(Color(0xFFE7E7EA)); private set
    var warn by mutableStateOf(Color(0xFFB4451F)); private set
    var danger by mutableStateOf(Color(0xFFB3261E)); private set
    var onStage by mutableStateOf(Color(0xFFF7F7F8)); private set
    var onStage2 by mutableStateOf(Color(0x9EF7F7F8)); private set
    var stageTop by mutableStateOf(Color(0xFF1C1C22)); private set
    var stageBottom by mutableStateOf(Color(0xFF0A0A0C)); private set
    var hairline by mutableStateOf(Color(0x12FFFFFF)); private set
    var shadowSoft by mutableStateOf(Color(0x17000000)); private set
    var shadowSpot by mutableStateOf(Color(0x30000000)); private set
    var bgTop by mutableStateOf(Color(0xFFF4F4F6)); private set
    var bgBottom by mutableStateOf(Color(0xFFF4F4F6)); private set
    var cardTop by mutableStateOf(Color(0xFFFFFFFF)); private set
    var cardBottom by mutableStateOf(Color(0xFFFBFBFC)); private set
    var glow by mutableStateOf(Color(0x000E7A5F)); private set
    var glow2 by mutableStateOf(Color(0x00000000)); private set

    val r = 20.dp
    val rIn = 14.dp
    val rBig = 26.dp

    fun apply(dark: Boolean) {
        this.dark = dark
        if (dark) {
            bg = Color(0xFF0E1013)
            card = Color(0xFF171A1F)
            stage = Color(0xFF12151A)
            accent = Color(0xFF3ED598)
            accentSoft = Color(0x223ED598)
            onAccent = Color(0xFF06251B)
            ink = Color(0xFFEDEFF2)
            ink2 = Color(0xFF9AA1AC)
            ink3 = Color(0xFF6A7180)
            line = Color(0xFF262B33)
            warn = Color(0xFFF2A93C)
            danger = Color(0xFFFF6B6B)
            onStage = Color(0xFFF4F6F9)
            onStage2 = Color(0x9EF4F6F9)
            stageTop = Color(0xFF1D232B)
            stageBottom = Color(0xFF101318)
            hairline = Color(0x1AFFFFFF)
            shadowSoft = Color(0x40000000)
            shadowSpot = Color(0x66000000)
            bgTop = Color(0xFF11141A)
            bgBottom = Color(0xFF11141A)
            cardTop = Color(0xFF1B1F26)
            cardBottom = Color(0xFF14171C)
            glow = Color(0x2E3ED598)
            glow2 = Color(0x0012C4A0)
        } else {
            bg = Color(0xFFF2F2F4)
            card = Color(0xFFFFFFFF)
            stage = Color(0xFF101012)
            accent = Color(0xFF0E7A5F)
            accentSoft = Color(0xFFE7F0EC)
            onAccent = Color(0xFFFFFFFF)
            ink = Color(0xFF111114)
            ink2 = Color(0xFF6C6C73)
            ink3 = Color(0xFFA3A3AA)
            line = Color(0xFFE7E7EA)
            warn = Color(0xFFB4451F)
            danger = Color(0xFFB3261E)
            onStage = Color(0xFFF7F7F8)
            onStage2 = Color(0x9EF7F7F8)
            stageTop = Color(0xFF1C1C22)
            stageBottom = Color(0xFF0A0A0C)
            hairline = Color(0x12FFFFFF)
            shadowSoft = Color(0x17000000)
            shadowSpot = Color(0x30000000)
            bgTop = Color(0xFFF5F5F7)
            bgBottom = Color(0xFFF5F5F7)
            cardTop = Color(0xFFFFFFFF)
            cardBottom = Color(0xFFFCFCFD)
            glow = Color(0x220E7A5F)
            glow2 = Color(0x000E7A5F)
        }
    }
}

object T {
    /**
     * 所有字号都显式给 lineHeight：有些手机换过系统字体（手写体、加宽体），
     * 这类字体的行高比默认字体大，不给就会上下两行挤在一起。
     */
    val display = TextStyle(
        fontSize = 54.sp,
        lineHeight = 60.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-2.2).sp,
        fontFeatureSettings = "tnum"
    )
    val h1 = TextStyle(fontSize = 31.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.6).sp)
    val h2 = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val bodyM = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val cap = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal)
    val capM = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
    val micro = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
    val title = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp)
    val num = TextStyle(
        fontSize = 22.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )
    val numBig = TextStyle(
        fontSize = 40.sp,
        lineHeight = 45.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-1.4).sp,
        fontFeatureSettings = "tnum"
    )
}
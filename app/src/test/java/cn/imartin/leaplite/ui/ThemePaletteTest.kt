package cn.imartin.leaplite.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 配色的三件事必须真的联动：换配色 → 强调色变、中性族变；换明暗 → 取夜间值。
 *
 * 全站只剩三种颜色：强调色（读数与"正常"）、warn、danger。
 * 早先有过第四种"成功绿"，写死之后换配色一动不动，界面上那几抹绿看着就是没跟主题走；
 * 现在没有任何"成功色"可言，正常态一律取强调色，这里也就专门盯着强调色这条链路。
 */
class ThemePaletteTest {

    private fun reset() = D.apply(false, Palettes.DEFAULT)

    @Test fun everyPaletteMovesAccent() {
        val todos = mutableSetOf<Long>()
        Palettes.all.forEachIndexed { i, p ->
            D.apply(false, i)
            assertEquals("${p.label} 白天强调色没跟上", Color(p.dayAccent), D.accent)
            D.apply(true, i)
            assertEquals("${p.label} 夜间强调色没跟上", Color(p.nightAccent), D.accent)
            todos += p.dayAccent
        }
        // 六套配色各一个强调色，没有两套撞在一起
        assertEquals(Palettes.all.size, todos.size)
        reset()
    }

    @Test fun accentNeverLooksLikeAnAlarm() {
        Palettes.all.forEachIndexed { i, p ->
            D.apply(false, i)
            assertNotEquals("${p.label} 的强调色和报警红太近", Color(p.dayDanger), D.accent)
            assertNotEquals("${p.label} 的强调色和警示琥珀太近", Color(p.dayWarn), D.accent)
        }
        reset()
    }

    @Test fun darkKeepsPaletteButFlipsToNightValues() {
        D.apply(true, 3)
        val p = Palettes.of(3)
        assertEquals(Color(p.nightAccent), D.accent)
        assertEquals(Color(p.nightWarn), D.warn)
        assertEquals(Color(p.nightDanger), D.danger)
        reset()
    }

    @Test fun neutralFamilyFollowsEveryPaletteInBothModes() {
        Palettes.all.forEachIndexed { i, p ->
            D.apply(false, i)
            val day = Neutrals.of(p.family, false)
            assertEquals(Color(day.bg), D.bg)
            assertEquals(Color(day.card), D.card)
            assertEquals(Color(day.ink), D.ink)
            D.apply(true, i)
            val night = Neutrals.of(p.family, true)
            assertEquals(Color(night.bg), D.bg)
            assertEquals(Color(night.ink), D.ink)
        }
        reset()
    }
}

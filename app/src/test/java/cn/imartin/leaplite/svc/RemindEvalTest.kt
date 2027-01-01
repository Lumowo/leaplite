package cn.imartin.leaplite.svc

import cn.imartin.leaplite.data.CarState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindEvalTest {
    @Test fun emptyTelemetryLeavesAllEnabledChecksUnconfirmed() {
        val result = RemindEval.assess(
            CarState(),
            RemindEval.Checks(lock = true, window = true, trunk = true, tire = true, soc = true),
            cabin = true
        )

        assertTrue(result.issues.isEmpty())
        assertTrue(result.normal.isEmpty())
        assertEquals(listOf("门锁", "车窗", "后备箱", "胎压", "电量"), result.unknown)
        assertEquals("车况数据不足，未能确认：门锁、车窗、后备箱、胎压、电量", result.manualMessage)
    }

    @Test fun partialWindowReadDoesNotPassManualCheck() {
        val car = CarState(locked = true, raw = mapOf("1693" to 0.0))
        val result = RemindEval.assess(car, RemindEval.Checks(lock = true, window = true), cabin = true)

        assertTrue(result.issues.isEmpty())
        assertEquals(listOf("车门已锁"), result.normal)
        assertEquals(listOf("车窗"), result.unknown)
        assertEquals("车况数据不足，未能确认：车窗", result.manualMessage)
    }

    @Test fun knownProblemTakesPriorityOverMissingSignals() {
        val car = CarState(windowsOpen = 1, raw = mapOf("1693" to 1.0))
        val result = RemindEval.assess(car, RemindEval.Checks(window = true, tire = true), cabin = true)

        assertEquals(listOf("车窗未关（1 扇）"), result.issues)
        assertEquals(listOf("胎压"), result.unknown)
        assertEquals("检查到问题：车窗未关（1 扇）；未能确认：胎压", result.manualMessage)
    }

    @Test fun allEnabledSignalsKnownAndNormalCanPass() {
        val result = RemindEval.assess(
            CarState(locked = true, soc = 21.0), RemindEval.Checks(lock = true, soc = true), cabin = true
        )

        assertTrue(result.unknown.isEmpty())
        assertEquals("检查通过 · 车门已锁 · 电量 21%", result.manualMessage)
    }

    @Test fun noEnabledChecksDoesNotImplyEverythingIsNormal() {
        val result = RemindEval.assess(CarState(), RemindEval.Checks(), cabin = true)

        assertEquals("未开启可立即检查的项目", result.manualMessage)
    }

    @Test fun backgroundGatingStillSkipsCabinAndKeepsLowBatteryThreshold() {
        val result = RemindEval.assess(
            CarState(locked = false, soc = 20.0), RemindEval.Checks(lock = true, soc = true), cabin = false
        )

        assertEquals(listOf("电量偏低 20%"), result.issues)
        assertTrue(result.unknown.isEmpty())
    }
}

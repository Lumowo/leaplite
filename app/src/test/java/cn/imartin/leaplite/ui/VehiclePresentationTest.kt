package cn.imartin.leaplite.ui

import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.VehicleInfo
import cn.imartin.leaplite.vm.Ui
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehiclePresentationTest {
    private fun state(signals: String) =
        CarState.parse(JSONObject("""{"data":{"signalMap":{$signals}}}"""))

    @Test fun missingWheelsDoNotChangeOtherWheelPositions() {
        val car = state(""""2653":250,"2660":0,"2667":245""")
        assertEquals(listOf(null, 2.5, null, 2.45), car.tires)
    }

    @Test fun noReportDoesNotMeanUnlockedClosedOrUnplugged() {
        for (car in listOf(null, state(""))) {
            assertEquals("车锁未知", car.lockText)
            assertEquals("车窗未知", car.windowText)
            assertEquals("充电未知", car.chargeText)
        }
    }

    @Test fun climateDistinguishesMissingSignalFromOff() {
        assertEquals("状态未知", state("").climateText)
        assertEquals("已关闭", state(""""1938":0""").climateText)
        assertEquals("运行中", state(""""1938":1""").climateText)
    }

    @Test fun incompleteWindowReadingsNeverClaimAllClosed() {
        assertNull(state(""""1693":0""").windowCount)
        assertEquals("车窗未关", state(""""1693":1""").windowText)
        assertEquals("车窗已关", state(""""1693":0,"1694":0,"1695":0,"1696":0""").windowText)
        assertEquals("2 扇未关", state(""""1693":1,"1694":1,"1695":0,"1696":0""").windowText)
    }

    @Test fun missingSignalsAreNeverReportedAsNormal() {
        val car = state(""""1277":0,"2653":244""")
        assertNull(car.tiresOkForReminder)
        assertNull(car.doorsClosed)
        assertNull(car.trunkClosed)
        assertNull(car.windowsClosed)
        val warning = state(""""1277":1,"1281":1,"1695":1,"2653":185""")
        assertEquals(false, warning.tiresOkForReminder)
        assertEquals(false, warning.doorsClosed)
        assertEquals(false, warning.trunkClosed)
        assertEquals(false, warning.windowsClosed)
    }

    @Test fun usesSelectedVehicleForNameAndPermissions() {
        val st = Ui(activeVin = "second", vehicles = listOf(
            VehicleInfo("first", "", "", "C10"),
            VehicleInfo("second", "", "L1234567890123456", "C16", setOf("180"))
        ))
        assertEquals("零跑 C16", st.vehicleName)
        assertEquals(6, st.capabilities.model.seats)
        assertEquals(3, st.quickLayout.slots.size)
        assertNull(showPlate(st.currentVehicle))
        assertEquals("白色小车", st.copy(carAlias = "白色小车").vehicleName)
    }
}

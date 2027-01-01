package cn.imartin.leaplite.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickLayoutTest {
    private fun layout(csv: String, vararg rights: String) = QuickLayout(
        csv.split(","), VehicleCapabilities(CarModel.of("C10", null), rights.toSet())
    )

    @Test fun existingThreeSlotsKeepTheirOrder() {
        assertEquals(
            listOf("find", "climate", "remind", "trunk"),
            layout("find,climate,remind").slots.map { it.id }
        )
    }

    @Test fun invalidDuplicateAndEmptyActionsAreFilledFromDefaults() {
        assertEquals(QuickAction.defaults, layout("find,find,,unknown").slots)
        assertEquals(QuickAction.defaults, layout(QuickAction.defaultIds).slots)
    }

    @Test fun replacingAnExistingActionSwapsItsSlot() {
        val result = layout(QuickAction.defaultIds).replace(2, QuickAction.Find)
        assertEquals(listOf("window", "trunk", "find", "remind"), result)
    }

    @Test fun restrictedAccountHasOnlyAvailableActionsEvenWhenThereAreFewerThanFour() {
        val restricted = layout("trunk,unlock,window,find", "180")
        assertEquals(listOf("remind", "energy", "records"), restricted.slots.map { it.id })
        assertNull(restricted.replace(1, QuickAction.Unlock))
        assertNull(restricted.replace(3, QuickAction.Energy))
    }

    @Test fun onlyNumericPermissionsFilterCommands() {
        assertEquals(QuickAction.entries, layout("", "shared").choices)
        assertEquals(
            listOf("climate", "sunshade", "remind", "energy", "records"),
            layout("", "171", "240").choices.map { it.id }
        )
    }
}

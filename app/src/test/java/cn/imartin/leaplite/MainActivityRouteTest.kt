package cn.imartin.leaplite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MainActivityRouteTest {
    @Test fun coldStartReadsShortcutFromIntent() {
        assertEquals("energy", restoreShortcutRoute(false, null) { "energy" })
    }

    @Test fun recreationRetainsShortcutStillWaitingForLoginOrUnlock() {
        assertEquals("location", restoreShortcutRoute(true, "location") {
            error("Recreation must not read the original intent")
        })
    }

    @Test fun recreationDoesNotReplayConsumedShortcut() {
        assertNull(restoreShortcutRoute(true, null) {
            error("A consumed shortcut must not be replayed")
        })
    }
}

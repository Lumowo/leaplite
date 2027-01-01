package cn.imartin.leaplite.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {
    @Test fun unknownShortcutFallsBackToHome() {
        assertEquals(Destination.Home, Destination.fromRoute("unknown"))
        assertEquals(Destination.Location, Destination.fromRoute("location"))
        assertEquals(Destination.Climate, Destination.fromRoute("climate"))
        assertEquals(Destination.Energy, Destination.fromRoute("energy"))
    }

    @Test fun subpagesKeepTheirOriginAndSwitchingTabsStartsANewPath() {
        val path = listOf(Destination.More).navigateTo(Destination.AppSettings).navigateTo(Destination.Diag)
        assertEquals(listOf(Destination.More, Destination.AppSettings), path.dropLast(1))
        assertEquals(path, path.navigateTo(Destination.Diag))
        assertEquals(listOf(Destination.Home), path.navigateTo(Destination.Home))
        assertEquals(
            listOf(Destination.Records, Destination.History),
            listOf(Destination.Records).navigateTo(Destination.History)
        )
    }
}

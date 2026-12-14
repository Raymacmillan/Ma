package dev.ma.app

import dev.ma.app.guard.SelfGuard
import dev.ma.app.guard.SelfGuard.Line
import dev.ma.app.guard.SelfGuard.Where
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfGuardTest {
    private val h = 2400
    private val desc = "ma watches which app is open so it can rest the "
    private fun t(where: Where, vararg lines: Pair<String, Int>) =
        SelfGuard.threatens(where, lines.map { Line(it.first, it.second) }, "Ma", h, desc)

    @Test fun uninstallDialogForMaIsTurnedBack() {
        assertTrue(t(Where.DIALOG, "ma" to 1500, "do you want to uninstall this app?" to 1600, "ok" to 1800))
    }

    @Test fun uninstallDialogForAnotherAppIsLeftAlone() {
        assertFalse(t(Where.DIALOG, "maps" to 1500, "do you want to uninstall this app?" to 1600))
        assertFalse(t(Where.DIALOG, "instagram" to 1500, "uninstall" to 1600, "summary" to 1700))
    }

    @Test fun updatingMaIsLeftAlone() {
        assertFalse(t(Where.DIALOG, "ma" to 1500, "do you want to update this app?" to 1600, "update" to 1800))
    }

    @Test fun maAppInfoPageIsTurnedBack() {
        assertTrue(t(Where.SETTINGS, "app info" to 100, "ma" to 300, "force stop" to 1200, "uninstall" to 1200))
        assertTrue(t(Where.SETTINGS, "ma" to 300, "deactivate this device admin app" to 2000))
    }

    @Test fun maInAListIsLeftAlone() {
        // An app list further down the page, even with an uninstall button somewhere.
        assertFalse(t(Where.SETTINGS, "apps" to 100, "uninstall" to 2200, "ma" to 1400, "maps" to 1500))
        assertFalse(t(Where.SETTINGS, "app info" to 100, "maps" to 300, "force stop" to 1200, "uninstall" to 1200))
    }

    @Test fun maAccessibilityPageIsTurnedBack() {
        assertTrue(t(Where.SETTINGS, "ma" to 200, "use ma" to 400, "$desc you chose." to 900))
    }

    @Test fun homeScreenOnlyReactsToMaItself() {
        assertTrue(t(Where.LAUNCHER, "uninstall \"ma\"?" to 1000, "ok" to 1200))
        assertFalse(t(Where.LAUNCHER, "ma" to 500, "uninstall" to 900, "maps" to 500))
        assertFalse(t(Where.LAUNCHER, "uninstall \"maps\"?" to 1000))
    }
}

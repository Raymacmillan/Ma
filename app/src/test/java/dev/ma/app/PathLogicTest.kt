package dev.ma.app

import dev.ma.app.data.Veil
import dev.ma.app.path.Habit
import dev.ma.app.path.Metal
import dev.ma.app.path.Milestones
import dev.ma.app.sites.FamilyCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PathLogicTest {

    @Test fun milestonesClimbThroughMetals() {
        assertEquals(1, Milestones.all.first().days)
        assertEquals(Metal.BRONZE, Milestones.all.first { it.days == 7 }.metal)
        assertEquals(Metal.SILVER, Milestones.all.first { it.days == 30 }.metal)
        assertEquals(Metal.GOLD, Milestones.all.first { it.days == 365 }.metal)
        assertEquals(Metal.JADE, Milestones.all.last().metal)
        assertEquals(7, Milestones.next(3)?.days)
        assertEquals(listOf(1, 3), Milestones.reached(5).map { it.days })
    }

    @Test fun onlyTheHighestUncelebratedSealIsGiven() {
        // Came back after four days away: one seal, not a pile of them.
        assertEquals(3, Milestones.uncelebrated(5, 0)?.days)
        assertNull(Milestones.uncelebrated(5, 3))
        assertEquals(7, Milestones.uncelebrated(7, 3)?.days)
    }

    @Test fun habitCountsDaysAndKeepsBestRun() {
        val now = 100 * Habit.DAY
        val h = Habit(name = "x", kind = "LEAVE", createdAt = 0, runStart = now - 10 * Habit.DAY - 5,
            bestRunMs = 40 * Habit.DAY, keptBeforeMs = 50 * Habit.DAY)
        assertEquals(10, h.runDays(now))
        assertEquals(40 * Habit.DAY, h.bestMs(now))
        assertEquals(60, (h.totalKeptMs(now) / Habit.DAY).toInt())
    }

    @Test fun veilHashesAreKeyedAndStable() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val a = Veil(File(dir, "k1"))
        val b = Veil(File(dir, "k2"))
        assertEquals(a.hash("site", "example.com"), a.hash("site", "example.com"))
        assertNotEquals(a.hash("site", "example.com"), b.hash("site", "example.com"))
        assertNotEquals(a.hash("site", "example.com"), a.hash("app", "example.com"))
        // Same key file, same hashes after a restart.
        assertEquals(a.hash("app", "p"), Veil(File(dir, "k1")).hash("app", "p"))
        dir.deleteRecursively()
    }

    @Test fun phrasesFindANameInsideScreenText() {
        val phrases = Veil.phrases("Install Hot Videos 18+ now").toSet()
        assertTrue("hot videos" in phrases)
        assertTrue("hot videos 18" in phrases)
        assertFalse("install now" in phrases)
        assertEquals(listOf("hot", "videos", "18"), Veil.words("Hot  Videos, 18+!"))
    }

    @Test fun familyResolverZeroAnswerIsRead() {
        val q = FamilyCheck.buildQuery("example.com")!!
        // Turn the query into a response with one A record of 0.0.0.0 using a name pointer.
        val r = q.copyOf() + byteArrayOf(0xc0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 0, 0, 0, 0)
        r[2] = 0x81.toByte(); r[3] = 0x80.toByte(); r[7] = 1
        assertTrue(FamilyCheck.answersZero(r))
        val clean = r.copyOf().also { it[it.size - 1] = 34 }
        assertFalse(FamilyCheck.answersZero(clean))
    }

    @Test fun oldKindsBecomeQuietModes() {
        assertEquals(dev.ma.app.path.PathMode.STAY, dev.ma.app.path.PathMode.from("SAFETY"))
        assertEquals(dev.ma.app.path.PathMode.STAY, dev.ma.app.path.PathMode.from("STAY"))
        assertEquals(dev.ma.app.path.PathMode.LEAVE, dev.ma.app.path.PathMode.from("SMOKING"))
        assertEquals(dev.ma.app.path.PathMode.LEAVE, dev.ma.app.path.PathMode.from("LEAVE"))
    }

    @Test fun sealKeepsItsOldKeysAndAppLocksStayApart() {
        val seal = dev.ma.app.security.PinSlot.SEAL
        assertEquals("pin_hash", seal.hash.name)
        assertEquals("fails", seal.fails.name)
        assertEquals("known_pin_hash", dev.ma.app.security.PinSlot.KNOWN.hash.name)
        assertEquals("hidden_locked_until", dev.ma.app.security.PinSlot.HIDDEN.lockedUntil.name)
        assertEquals(dev.ma.app.data.AppLock.REST, dev.ma.app.data.AppLock.from("anything old"))
        assert(dev.ma.app.data.AppLock.CLOSED.ordinal > dev.ma.app.data.AppLock.HIDDEN.ordinal)
        assert(dev.ma.app.data.AppLock.HIDDEN.ordinal > dev.ma.app.data.AppLock.KNOWN.ordinal)
    }
}

package dev.ma.app

import dev.ma.app.guard.Installers
import dev.ma.app.path.DayMark
import dev.ma.app.path.Record
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecordTest {
    private val today = LocalDate.of(2026, 12, 13)
    private fun d(back: Long) = today.minusDays(back)

    // Began 9 days ago. Kept: 9,8,7 days ago, then a miss (6), kept 5,4, slip at 3, kept 2,1 and today.
    private val record = Record(
        first = d(9), today = today,
        kept = setOf(d(9), d(8), d(7), d(5), d(4), d(2), d(1), d(0)),
        slips = setOf(d(3)),
    )

    @Test fun eachDayHasItsMark() {
        assertEquals(DayMark.KEPT, record.mark(d(9)))
        assertEquals(DayMark.MISSED, record.mark(d(6)))
        assertEquals(DayMark.SLIP, record.mark(d(3)))
        assertEquals(DayMark.OUTSIDE, record.mark(d(10)))
        assertEquals(DayMark.OUTSIDE, record.mark(today.plusDays(1)))
    }

    @Test fun countsAndStreaks() {
        assertEquals(8, record.keptCount)
        assertEquals(2, record.missedCount)
        assertEquals(3, record.streak)
        assertEquals(3, record.bestStreak)
        assertEquals(8 to 10, record.rate(30))
        assertEquals(3 to 3, record.rate(3))
    }

    @Test fun anOpenTodayIsNotAFailure() {
        val r = Record(d(2), today, setOf(d(2), d(1)), emptySet())
        assertEquals(DayMark.OPEN, r.mark(today))
        assertEquals(2, r.streak)
        assertEquals(0, r.missedCount)
        assertEquals(2 to 2, r.rate())
    }

    @Test fun weekHasSevenDaysAroundToday() {
        val w = record.week(java.util.Locale.UK)
        assertEquals(7, w.size)
        assertEquals(java.time.DayOfWeek.MONDAY, w.first().dayOfWeek)
        assertTrue(today in w)
    }

    @Test fun storeTitlesMatchOnlyTheAppItself() {
        assertTrue(Installers.names(listOf("tiktok - videos, music & live"), "TikTok"))
        assertTrue(Installers.names(listOf("tiktok"), "tiktok"))
        assertFalse(Installers.names(listOf("apps like tiktok"), "tiktok"))
        assertFalse(Installers.names(listOf("tiktoker studio"), "tiktok"))
        assertFalse(Installers.names(listOf("x-ray scanner"), ""))
    }

    @Test fun timedLocksEndWhenPromised() {
        val now = 1_000_000_000_000L
        assertEquals(0L, dev.ma.app.ui.screens.Span.FOR_GOOD.endsAt(now, null))
        assertEquals(now + 7 * 86_400_000L, dev.ma.app.ui.screens.Span.WEEK.endsAt(now, null))
        val day = LocalDate.of(2027, 1, 4)
        val at = dev.ma.app.ui.screens.Span.DATE.endsAt(now, day)
        assertEquals(day, java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate())
        assertEquals(0L, dev.ma.app.ui.screens.Span.DATE.endsAt(now, null))
    }
}

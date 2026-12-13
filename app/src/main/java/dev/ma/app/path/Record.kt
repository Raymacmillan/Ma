package dev.ma.app.path

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

/** How one day of a path went. */
enum class DayMark {
    /** Marked "I keep today". */
    KEPT,
    /** A day that passed without being kept. */
    MISSED,
    /** The day a person began again. */
    SLIP,
    /** Today, not marked yet. There is still time. */
    OPEN,
    /** Before the path was begun in Ma, or still to come. */
    OUTSIDE,
}

/**
 * A path's daily record: which days were kept, which were not, and the streaks they make.
 * Pure, so it can be tested without a phone. Today never counts against anyone until it
 * is over.
 */
class Record(
    val first: LocalDate,
    val today: LocalDate,
    val kept: Set<LocalDate>,
    val slips: Set<LocalDate>,
) {
    fun mark(d: LocalDate): DayMark = when {
        d.isBefore(first) || d.isAfter(today) -> DayMark.OUTSIDE
        d in slips -> DayMark.SLIP
        d in kept -> DayMark.KEPT
        d == today -> DayMark.OPEN
        else -> DayMark.MISSED
    }

    private fun isKept(d: LocalDate) = mark(d) == DayMark.KEPT

    /** Days from the first day to today. */
    val span: Int get() = (ChronoUnit.DAYS.between(first, today) + 1).toInt().coerceAtLeast(1)

    val keptCount: Int get() = kept.count { mark(it) == DayMark.KEPT }

    /** Days that are over and were not kept, slips included. */
    val missedCount: Int get() {
        var n = 0
        var d = first
        while (d.isBefore(today)) { if (!isKept(d)) n++; d = d.plusDays(1) }
        return n
    }

    /** Kept days in a row, ending today, or yesterday while today is still open. */
    val streak: Int get() {
        var d = if (isKept(today)) today else today.minusDays(1)
        var n = 0
        while (!d.isBefore(first) && isKept(d)) { n++; d = d.minusDays(1) }
        return n
    }

    val bestStreak: Int get() {
        var best = 0
        var run = 0
        var d = first
        while (!d.isAfter(today)) {
            if (isKept(d)) { run++; best = maxOf(best, run) } else if (d != today) run = 0
            d = d.plusDays(1)
        }
        return best
    }

    /** Kept days out of the last [days] days. Today joins the count only once it is kept. */
    fun rate(days: Int = 30): Pair<Int, Int> {
        val from = maxOf(first, today.minusDays(days - 1L))
        var keptN = 0
        var total = 0
        var d = from
        while (!d.isAfter(today)) {
            val k = isKept(d)
            if (d != today || k) total++
            if (k) keptN++
            d = d.plusDays(1)
        }
        return keptN to total
    }

    /** The seven days of this week, starting on the first day of the week where the person lives. */
    fun week(locale: Locale = Locale.getDefault()): List<LocalDate> {
        val firstDay = WeekFields.of(locale).firstDayOfWeek
        var start = today
        while (start.dayOfWeek != firstDay) start = start.minusDays(1)
        return (0L until 7L).map { start.plusDays(it) }
    }

    companion object {
        fun dateOf(ms: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
            Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

        fun of(h: Habit, events: List<HabitEvent>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Record {
            val kept = HashSet<LocalDate>()
            val slips = HashSet<LocalDate>()
            var first = dateOf(h.createdAt, zone)
            for (e in events) {
                val d = dateOf(e.at, zone)
                when (e.eventType) {
                    EventType.CHECKIN -> kept += d
                    EventType.LAPSE -> slips += d
                    else -> Unit
                }
                // A day marked from before the path was made still belongs to the record.
                if (e.eventType == EventType.CHECKIN && d.isBefore(first)) first = d
            }
            return Record(first, dateOf(now, zone), kept, slips)
        }
    }
}

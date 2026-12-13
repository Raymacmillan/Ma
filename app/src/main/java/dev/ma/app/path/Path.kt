package dev.ma.app.path

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

class Path(private val dao: PathDao, scope: CoroutineScope) {

    val habits: StateFlow<List<Habit>?> = dao.habits().stateIn(scope, SharingStarted.Eagerly, null)

    fun events(id: Long): Flow<List<HabitEvent>> = dao.events(id)

    suspend fun begin(name: String, sign: String, mode: PathMode, daysAlready: Int, dailyCost: Double, why: String): Long {
        val now = System.currentTimeMillis()
        val start = now - daysAlready.coerceIn(0, 3650) * Habit.DAY
        // Milestones already behind a person who starts with history are not re-announced.
        val already = Milestones.reached(daysAlready).lastOrNull()?.days ?: 0
        return dao.upsert(
            Habit(
                name = name.trim().ifEmpty { "My path" },
                kind = mode.name, sign = sign, createdAt = now, runStart = start,
                celebratedDays = already, dailyCost = dailyCost, why = why.trim(), since = start,
            )
        )
    }

    /** Changes a habit from its freshest stored copy, so a slow edit never overwrites a newer count. */
    suspend fun edit(id: Long, change: (Habit) -> Habit) {
        dao.habit(id)?.let { dao.upsert(change(it)) }
    }

    suspend fun celebrated(h: Habit, days: Int) {
        dao.habit(h.id)?.let { dao.upsert(it.copy(celebratedDays = maxOf(it.celebratedDays, days))) }
    }

    /**
     * A slip. The current run ends and a new one begins now. Nothing earned is taken away:
     * the finished run joins the days kept, and the longest run is remembered.
     */
    suspend fun beginAgain(h: Habit, note: String, halt: Int) {
        val now = System.currentTimeMillis()
        val cur = dao.habit(h.id) ?: return
        val run = cur.runMs(now)
        dao.upsert(
            cur.copy(
                runStart = now,
                bestRunMs = maxOf(cur.bestRunMs, run),
                keptBeforeMs = cur.keptBeforeMs + run,
                beginnings = cur.beginnings + 1,
                celebratedDays = 0,
            )
        )
        dao.add(HabitEvent(habitId = h.id, type = EventType.LAPSE.name, at = now, note = note.trim(), halt = halt))
    }

    suspend fun log(h: Habit, type: EventType, note: String = "", halt: Int = 0) {
        dao.add(HabitEvent(habitId = h.id, type = type.name, at = System.currentTimeMillis(), note = note.trim(), halt = halt))
    }

    /** Marks [day] kept or not. One mark a day, however many times it is tapped. */
    suspend fun setKept(h: Habit, day: LocalDate, kept: Boolean) {
        val zone = ZoneId.systemDefault()
        val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        dao.clearCheckins(h.id, from, to)
        if (!kept) return
        val now = System.currentTimeMillis()
        val at = if (now in from until to) now else from + Habit.DAY / 2
        dao.add(HabitEvent(habitId = h.id, type = EventType.CHECKIN.name, at = at))
    }

    /** True when every path has been kept today. */
    suspend fun allKeptToday(count: Int): Boolean {
        if (count == 0) return true
        val from = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return dao.keptSince(from) >= count
    }

    suspend fun remove(h: Habit) {
        dao.deleteEvents(h.id)
        dao.delete(h.id)
    }

    companion object {
        fun dayKey(ms: Long): Int {
            val c = Calendar.getInstance().apply { timeInMillis = ms }
            return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
        }

        fun checkedInToday(events: List<HabitEvent>, now: Long): Boolean {
            val today = dayKey(now)
            return events.any { it.eventType == EventType.CHECKIN && dayKey(it.at) == today }
        }

        const val HUNGRY = 1
        const val ANGRY = 2
        const val LONELY = 4
        const val TIRED = 8
    }
}

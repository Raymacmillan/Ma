package dev.ma.app.path

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * One path: something a person is walking away from.
 *
 * The design follows relapse prevention research (Marlatt): a slip is treated as a
 * moment, not a verdict. Starting again resets the current run only. Seals already
 * earned, the longest run and every day kept before stay, so one hard night never
 * erases months of work. That shame spiral, "I've ruined it anyway", is what turns a
 * lapse into a relapse.
 */
@Entity(tableName = "habits")
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The person's own words for it, often a poetic line or a private key. Never a category. */
    val name: String,
    /** LEAVE or STAY, see [PathMode]. */
    val kind: String,
    val createdAt: Long,
    /** When the current run began. */
    val runStart: Long,
    /** Longest single run, in ms, not counting the current one. */
    val bestRunMs: Long = 0,
    /** Sum of all finished runs, in ms. */
    val keptBeforeMs: Long = 0,
    /** How many times the person began again. */
    val beginnings: Int = 0,
    /** The highest milestone (in days) already celebrated during the current run. */
    val celebratedDays: Int = 0,
    /** Money a day the habit used to cost, in the local currency. 0 means not tracked. */
    val dailyCost: Double = 0.0,
    val why: String = "",
    val plan: String = "",
    /** When the very first run began, including days already behind the person when they started tracking. */
    val since: Long = 0,
    /** One quiet kanji from nature the person chose for it, see [Signs]. */
    @ColumnInfo(defaultValue = "道") val sign: String = "道",
) {
    val mode: PathMode get() = PathMode.from(kind)
    val stay: Boolean get() = mode == PathMode.STAY

    fun runMs(now: Long) = (now - runStart).coerceAtLeast(0)
    fun runDays(now: Long) = (runMs(now) / DAY).toInt()
    fun bestMs(now: Long) = maxOf(bestRunMs, runMs(now))
    fun totalKeptMs(now: Long) = keptBeforeMs + runMs(now)

    companion object {
        const val DAY = 86_400_000L
    }
}

enum class EventType { LAPSE, URGE, CHECKIN, HARD_DAY }

@Entity(tableName = "habit_events", indices = [Index("habitId")])
data class HabitEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val type: String,
    val at: Long,
    val note: String = "",
    /** Bits for hungry, angry, lonely, tired: the HALT check. */
    val halt: Int = 0,
) {
    val eventType: EventType get() = runCatching { EventType.valueOf(type) }.getOrDefault(EventType.CHECKIN)
}

@Dao
interface PathDao {
    @Query("SELECT * FROM habits ORDER BY createdAt")
    fun habits(): Flow<List<Habit>>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun habit(id: Long): Habit?

    @Upsert suspend fun upsert(h: Habit): Long

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM habit_events WHERE habitId = :id")
    suspend fun deleteEvents(id: Long)

    @Query("SELECT * FROM habit_events WHERE habitId = :id ORDER BY at DESC")
    fun events(id: Long): Flow<List<HabitEvent>>

    @Upsert suspend fun add(e: HabitEvent): Long

    @Query("DELETE FROM habit_events WHERE habitId = :id AND type = 'CHECKIN' AND at >= :from AND at < :to")
    suspend fun clearCheckins(id: Long, from: Long, to: Long)

    @Query("SELECT COUNT(DISTINCT habitId) FROM habit_events WHERE type = 'CHECKIN' AND at >= :from")
    suspend fun keptSince(from: Long): Int
}

/**
 * Ma never asks what a path is about, so nothing on screen can tell another person.
 * It only asks how the count should behave.
 */
enum class PathMode {
    /** Walking away from something. A slip begins the count again; nothing earned is lost. */
    LEAVE,
    /** Staying through something, such as dark thoughts. Counts days stayed; hard days never reset. */
    STAY;

    companion object {
        // SAFETY was the name used by version 1.1.
        fun from(name: String) = if (name == "STAY" || name == "SAFETY") STAY else LEAVE
    }
}

/** Signs a person can give a path. Plain things from nature, so none of them says anything. */
object Signs {
    val all = listOf("道", "月", "山", "水", "灯", "竹", "松", "石", "風", "空", "朝", "雪")

    /** Names to borrow, for anyone who wants a line rather than a word. */
    val names = listOf(
        "Clear morning", "Still water", "The long night", "Open hands",
        "Unlit lantern", "Quiet mind", "After the rain", "Still here",
    )
}

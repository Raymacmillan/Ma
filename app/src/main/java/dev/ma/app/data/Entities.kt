package dev.ma.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "blocked_apps")
data class BlockedApp(
    @PrimaryKey val packageName: String,
    val label: String,
    val addedAt: Long = System.currentTimeMillis(),
    /** How the app can be opened again, see [AppLock]. */
    @ColumnInfo(defaultValue = "REST") val lock: String = AppLock.REST.name,
    /** When the lock ends and the app is free again. 0 means it lasts until the person frees it. */
    @ColumnInfo(defaultValue = "0") val endsAt: Long = 0,
) {
    val appLock: AppLock get() = AppLock.from(lock)
}

/**
 * How a resting app can be opened, from gentlest to strictest.
 * Moving an app to a stricter lock is free; loosening one asks for the seal.
 */
enum class AppLock(val label: String, val line: String) {
    /** The original behaviour: the seal if one is set, otherwise a short pause. */
    REST("Resting", "Opens after a short pause, or with the seal if you have one."),
    /** A PIN the person knows, for apps they mean to use now and then. */
    KNOWN("My PIN", "Opens with a PIN you know. For apps you still need now and then."),
    /** A PIN drawn by Ma that the person does not know. Someone they trust may hold it. */
    HIDDEN("Unknown PIN", "Opens only with a PIN you do not know. Hand it to someone you trust, or let no one see it."),
    /** No way through from the block screen at all. */
    CLOSED("Closed", "Nothing opens it. It stays shut until you free it here, behind the seal.");

    companion object {
        fun from(name: String) = entries.firstOrNull { it.name == name } ?: REST
    }
}

@Entity(tableName = "blocked_sites")
data class BlockedSite(
    @PrimaryKey val domain: String,
    val name: String,
    val iconUrl: String?,
    val addedAt: Long = System.currentTimeMillis(),
)

/** An app that should not be installed. [key] is the lowercased name used for matching. */
@Entity(tableName = "denied_installs")
data class DeniedInstall(
    @PrimaryKey val key: String,
    val label: String,
    val packageName: String?,
    val addedAt: Long = System.currentTimeMillis(),
    /** The store's icon, when it was chosen from a store search. */
    val iconUrl: String? = null,
    /** The full name the store gives it, when chosen from a search. */
    val storeName: String? = null,
)

/**
 * Something explicit the person chose to block without ever seeing it again. Only a keyed
 * hash is stored, so no list, backup or screen in Ma can show what it was.
 * [kind] is "app" (package), "site" (domain) or "install" (name words).
 */
@Entity(tableName = "veiled")
data class Veiled(
    @PrimaryKey val hash: String,
    val kind: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Dao
interface BlockDao {
    @Query("SELECT * FROM blocked_apps ORDER BY label COLLATE NOCASE")
    fun apps(): Flow<List<BlockedApp>>

    @Upsert suspend fun upsertApp(app: BlockedApp)

    @Upsert suspend fun upsertApps(apps: List<BlockedApp>)

    @Query("DELETE FROM blocked_apps WHERE packageName IN (:pkgs)")
    suspend fun deleteApps(pkgs: List<String>)

    @Query("DELETE FROM blocked_apps WHERE endsAt > 0 AND endsAt <= :now")
    suspend fun deleteEndedApps(now: Long): Int

    @Query("DELETE FROM blocked_apps WHERE packageName = :pkg")
    suspend fun deleteApp(pkg: String)

    @Query("SELECT * FROM blocked_sites ORDER BY addedAt DESC")
    fun sites(): Flow<List<BlockedSite>>

    @Upsert suspend fun upsertSite(site: BlockedSite)

    @Query("DELETE FROM blocked_sites WHERE domain = :domain")
    suspend fun deleteSite(domain: String)

    @Query("SELECT * FROM denied_installs ORDER BY label COLLATE NOCASE")
    fun denied(): Flow<List<DeniedInstall>>

    @Upsert suspend fun upsertDenied(item: DeniedInstall)

    @Query("DELETE FROM denied_installs WHERE `key` = :key")
    suspend fun deleteDenied(key: String)

    @Query("SELECT * FROM veiled")
    fun veiled(): Flow<List<Veiled>>

    @Upsert suspend fun upsertVeiled(item: Veiled)

    @Query("DELETE FROM veiled WHERE hash IN (:hashes)")
    suspend fun deleteVeiled(hashes: List<String>): Int

    @Query("DELETE FROM veiled")
    suspend fun deleteAllVeiled()
}

@Database(
    entities = [
        BlockedApp::class, BlockedSite::class, DeniedInstall::class, Veiled::class,
        dev.ma.app.path.Habit::class, dev.ma.app.path.HabitEvent::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class MaDatabase : RoomDatabase() {
    abstract fun dao(): BlockDao
    abstract fun path(): dev.ma.app.path.PathDao
}

/** 2 to 3: paths lose their categories and gain a sign. Nothing a person wrote is touched. */
val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE habits ADD COLUMN sign TEXT NOT NULL DEFAULT '道'")
        db.execSQL("UPDATE habits SET sign = '灯' WHERE kind = 'SAFETY'")
        db.execSQL("UPDATE habits SET kind = CASE WHEN kind = 'SAFETY' THEN 'STAY' ELSE 'LEAVE' END")
    }
}

/** 3 to 4: every resting app gains a lock. Apps already resting keep behaving as before. */
val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE blocked_apps ADD COLUMN lock TEXT NOT NULL DEFAULT 'REST'")
    }
}

/** 4 to 5: a lock can end on a set date. Every lock already made lasts, as before. */
val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE blocked_apps ADD COLUMN endsAt INTEGER NOT NULL DEFAULT 0")
    }
}

/** 5 to 6: an app kept outside can remember its store icon and full store name. */
val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE denied_installs ADD COLUMN iconUrl TEXT")
        db.execSQL("ALTER TABLE denied_installs ADD COLUMN storeName TEXT")
    }
}

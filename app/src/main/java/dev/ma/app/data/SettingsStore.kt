package dev.ma.app.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore(name = "ma_settings")

enum class PinMode { NONE, CUSTOM, HIDDEN }
enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val pinMode: PinMode = PinMode.NONE,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val pinIterations: Int = 0,
    val failedAttempts: Int = 0,
    val lockedUntil: Long = 0,
    val keyRequestedAt: Long = 0,
    val keyDelayHours: Int = 24,
    val shieldOn: Boolean = false,
    val blockDnsBypass: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val setupSeen: Boolean = false,
    val adultFilter: Boolean = false,
    val reminderOn: Boolean = false,
    val reminderMinute: Int = 21 * 60,
    /** A PIN the person knows, used only by apps locked with "My PIN". */
    val knownPinSet: Boolean = false,
    /** A PIN Ma drew, used only by apps locked with "Unknown PIN". */
    val hiddenPinSet: Boolean = false,
    /** Until this moment nothing can be opened or loosened, not even with the seal. */
    val firmUntil: Long = 0,
    /** Ma refuses to be uninstalled, stopped or cleared until this is turned off behind the seal. */
    val selfGuard: Boolean = false,
) {
    fun firm(now: Long = System.currentTimeMillis()): Boolean = firmUntil > now

    val hasPin: Boolean get() = pinHash != null
    val keyReadyAt: Long get() = if (keyRequestedAt > 0) keyRequestedAt + keyDelayHours * 3_600_000L else 0
}

class SettingsStore(context: Context) {
    private val ds = context.applicationContext.store

    val flow: Flow<Settings> = ds.data.map { p ->
        Settings(
            pinMode = p[PIN_MODE]?.let { runCatching { PinMode.valueOf(it) }.getOrNull() } ?: PinMode.NONE,
            pinHash = p[PIN_HASH],
            pinSalt = p[PIN_SALT],
            pinIterations = p[PIN_ITER] ?: 0,
            failedAttempts = p[FAILS] ?: 0,
            lockedUntil = p[LOCKED_UNTIL] ?: 0,
            keyRequestedAt = p[KEY_REQUESTED] ?: 0,
            keyDelayHours = p[KEY_DELAY] ?: 24,
            shieldOn = p[SHIELD_ON] ?: false,
            blockDnsBypass = p[BLOCK_BYPASS] ?: true,
            themeMode = p[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            setupSeen = p[SETUP_SEEN] ?: false,
            adultFilter = p[ADULT_FILTER] ?: false,
            reminderOn = p[REMINDER_ON] ?: false,
            reminderMinute = p[REMINDER_MINUTE] ?: (21 * 60),
            knownPinSet = p[stringPreferencesKey("known_pin_hash")] != null,
            hiddenPinSet = p[stringPreferencesKey("hidden_pin_hash")] != null,
            firmUntil = p[FIRM_UNTIL] ?: 0L,
            selfGuard = p[SELF_GUARD] ?: false,
        )
    }

    suspend fun current(): Settings = flow.first()

    suspend fun raw(): Preferences = ds.data.first()

    suspend fun edit(block: (MutablePreferences) -> Unit) {
        ds.edit { block(it) }
    }

    companion object {
        val PIN_MODE = stringPreferencesKey("pin_mode")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_ITER = intPreferencesKey("pin_iter")
        val FAILS = intPreferencesKey("fails")
        val LOCKED_UNTIL = longPreferencesKey("locked_until")
        val KEY_REQUESTED = longPreferencesKey("key_requested")
        val KEY_DELAY = intPreferencesKey("key_delay_hours")
        val SHIELD_ON = booleanPreferencesKey("shield_on")
        val BLOCK_BYPASS = booleanPreferencesKey("block_dns_bypass")
        val THEME = stringPreferencesKey("theme")
        val SETUP_SEEN = booleanPreferencesKey("setup_seen")
        val ADULT_FILTER = booleanPreferencesKey("adult_filter")
        val REMINDER_ON = booleanPreferencesKey("reminder_on")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val FIRM_UNTIL = longPreferencesKey("firm_until")
        val SELF_GUARD = booleanPreferencesKey("self_guard")
    }
}

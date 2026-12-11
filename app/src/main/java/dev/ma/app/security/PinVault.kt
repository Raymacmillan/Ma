package dev.ma.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dev.ma.app.data.PinMode
import dev.ma.app.data.SettingsStore
import dev.ma.app.data.SettingsStore.Companion.KEY_DELAY
import dev.ma.app.data.SettingsStore.Companion.KEY_REQUESTED
import dev.ma.app.data.SettingsStore.Companion.PIN_MODE
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Where a PIN lives. The seal guards Ma itself; the other two open only apps
 * locked with them, and never Ma.
 */
enum class PinSlot(prefix: String) {
    SEAL(""), KNOWN("known_"), HIDDEN("hidden_");

    val hash = stringPreferencesKey("${prefix}pin_hash")
    val salt = stringPreferencesKey("${prefix}pin_salt")
    val iter = intPreferencesKey("${prefix}pin_iter")
    val fails = intPreferencesKey("${prefix}fails")
    val lockedUntil = longPreferencesKey("${prefix}locked_until")
}

/**
 * The seal. Only a salted, slow hash of the PIN is kept (PBKDF2 with HMAC-SHA-256),
 * and that hash is itself encrypted with a key that never leaves the phone's Keystore.
 */
class PinVault(private val store: SettingsStore) {

    sealed interface Check {
        data object Ok : Check
        data class Wrong(val triesLeft: Int) : Check
        data class Resting(val until: Long) : Check
    }

    private val session = MutableStateFlow(0L)
    val sessionUntil: StateFlow<Long> = session

    fun sessionOpen(): Boolean = System.currentTimeMillis() < session.value
    fun openSession(minutes: Int = 5) { session.value = System.currentTimeMillis() + minutes * 60_000L }
    fun closeSession() { session.value = 0 }

    fun generateHidden(length: Int = 8): String {
        val r = SecureRandom()
        return buildString { repeat(length) { append(r.nextInt(10)) } }
    }

    suspend fun setPin(pin: String, mode: PinMode) {
        write(PinSlot.SEAL, pin)
        store.edit {
            it[PIN_MODE] = mode.name
            it.remove(KEY_REQUESTED)
        }
        openSession()
    }

    suspend fun removePin() {
        clear(PinSlot.SEAL)
        store.edit {
            it[PIN_MODE] = PinMode.NONE.name
            it.remove(KEY_REQUESTED)
        }
    }

    /** Sets the PIN of an app lock. It never opens the seal itself. */
    suspend fun setAppPin(slot: PinSlot, pin: String) {
        require(slot != PinSlot.SEAL)
        write(slot, pin)
    }

    suspend fun removeAppPin(slot: PinSlot) {
        require(slot != PinSlot.SEAL)
        clear(slot)
    }

    /** Checks the seal. A right PIN opens a short session for changes inside Ma. */
    suspend fun verify(pin: String): Check = verify(PinSlot.SEAL, pin)

    /** Checks the PIN in [slot]. Each slot counts its own wrong tries and pauses on its own. */
    suspend fun verify(slot: PinSlot, pin: String): Check = withContext(Dispatchers.Default) {
        val p = store.raw()
        val now = System.currentTimeMillis()
        val lockedUntil = p[slot.lockedUntil] ?: 0L
        if (lockedUntil > now) return@withContext Check.Resting(lockedUntil)
        val stored = p[slot.hash] ?: return@withContext if (slot == PinSlot.SEAL) Check.Ok else Check.Wrong(0)
        val salt = b64d(p[slot.salt] ?: return@withContext Check.Wrong(0))
        val expected = runCatching { KeystoreBox.open(stored) }.getOrNull()
            ?: return@withContext Check.Wrong(0)
        val ok = MessageDigest.isEqual(derive(pin, salt, p[slot.iter] ?: ITERATIONS), expected)
        if (ok) {
            store.edit { it[slot.fails] = 0; it[slot.lockedUntil] = 0 }
            if (slot == PinSlot.SEAL) openSession()
            Check.Ok
        } else {
            val fails = (p[slot.fails] ?: 0) + 1
            val lock = if (fails >= FREE_TRIES) {
                now + minOf(30_000L shl minOf(fails - FREE_TRIES, 7), 3_600_000L)
            } else 0L
            store.edit { it[slot.fails] = fails; it[slot.lockedUntil] = lock }
            if (lock > 0) Check.Resting(lock) else Check.Wrong(FREE_TRIES - fails)
        }
    }

    private suspend fun write(slot: PinSlot, pin: String) = withContext(Dispatchers.Default) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val sealed = KeystoreBox.seal(derive(pin, salt, ITERATIONS))
        store.edit {
            it[slot.hash] = sealed
            it[slot.salt] = b64(salt)
            it[slot.iter] = ITERATIONS
            it[slot.fails] = 0
            it[slot.lockedUntil] = 0
        }
    }

    private suspend fun clear(slot: PinSlot) = store.edit {
        it.remove(slot.hash); it.remove(slot.salt); it.remove(slot.iter)
        it[slot.fails] = 0; it[slot.lockedUntil] = 0
    }

    /**
     * Holds firm until [until]. It can only ever be lengthened: a shorter time is ignored,
     * so there is no way to end it early.
     */
    suspend fun holdFirm(until: Long) = store.edit {
        val cur = it[dev.ma.app.data.SettingsStore.FIRM_UNTIL] ?: 0L
        if (until > cur) it[dev.ma.app.data.SettingsStore.FIRM_UNTIL] = until
        closeSession()
    }

    suspend fun requestKey() = store.edit { it[KEY_REQUESTED] = System.currentTimeMillis() }
    suspend fun cancelKey() = store.edit { it.remove(KEY_REQUESTED) }
    suspend fun setKeyDelay(hours: Int) = store.edit { it[KEY_DELAY] = hours }

    /** After the waiting period, the key opens the seal: the PIN is removed. */
    suspend fun useKey(): Boolean {
        val s = store.current()
        if (s.firm()) return false
        if (s.keyReadyAt == 0L || System.currentTimeMillis() < s.keyReadyAt) return false
        removePin()
        openSession()
        return true
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        private const val ITERATIONS = 210_000
        private const val FREE_TRIES = 5
    }
}

private fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
private fun b64d(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)

/** AES-GCM with a key held in the Android Keystore. */
private object KeystoreBox {
    private const val ALIAS = "ma_seal"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun seal(data: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return b64(c.iv + c.doFinal(data))
    }

    fun open(text: String): ByteArray {
        val all = b64d(text)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, 12))
        return c.doFinal(all, 12, all.size - 12)
    }
}

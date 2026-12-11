package dev.ma.app.data

import java.io.File
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Turns names into keyed hashes. The key is random, made on first use and kept in the
 * app's private no-backup folder, so a hash cannot be reversed by guessing common names
 * on another device.
 */
class Veil(private val keyFile: File) {

    private val key: ByteArray by lazy {
        runCatching { keyFile.readBytes() }.getOrNull()?.takeIf { it.size == 32 }
            ?: ByteArray(32).also {
                SecureRandom().nextBytes(it)
                keyFile.parentFile?.mkdirs()
                keyFile.writeBytes(it)
            }
    }

    private val mac = ThreadLocal.withInitial {
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
    }

    fun hash(kind: String, value: String): String {
        val out = mac.get()!!.doFinal("$kind:$value".toByteArray())
        val sb = StringBuilder(40)
        for (i in 0 until 20) {
            val b = out[i].toInt() and 0xff
            sb.append(HEX[b shr 4]).append(HEX[b and 0xf])
        }
        return sb.toString()
    }

    companion object {
        const val APP = "app"
        const val SITE = "site"
        const val INSTALL = "install"
        private val HEX = "0123456789abcdef".toCharArray()

        /** "Hot Videos 18+!" becomes "hot videos 18". The same shape for names and screen text. */
        fun words(text: String): List<String> =
            text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

        /** Every run of one to four neighbouring words in [text]. */
        fun phrases(text: String, max: Int = 4): Sequence<String> = sequence {
            val w = words(text)
            for (i in w.indices) {
                for (n in 1..max) {
                    if (i + n > w.size) break
                    yield(w.subList(i, i + n).joinToString(" "))
                }
            }
        }
    }
}

package dev.ma.app.sites

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.SecureRandom

/**
 * Asks Cloudflare's family resolver (1.1.1.3) about a name before Ma fetches anything
 * from it. That resolver answers 0.0.0.0 for adult and malware domains, so Ma can
 * close such a site without ever loading its icon or showing its title.
 */
object FamilyCheck {
    private val resolvers = listOf("1.1.1.3", "1.0.0.3")
    private val random = SecureRandom()

    /** True if flagged, false if clean, null if the resolver could not be reached. */
    fun flagged(domain: String): Boolean? {
        val query = buildQuery(domain) ?: return null
        for (r in resolvers) {
            val answer = runCatching { ask(InetAddress.getByName(r), query) }.getOrNull() ?: continue
            return answersZero(answer)
        }
        return null
    }

    private fun ask(server: InetAddress, query: ByteArray): ByteArray =
        DatagramSocket().use { s ->
            s.soTimeout = 2_500
            s.send(DatagramPacket(query, query.size, server, 53))
            val buf = ByteArray(1_500)
            val p = DatagramPacket(buf, buf.size)
            s.receive(p)
            buf.copyOf(p.length)
        }

    fun buildQuery(domain: String): ByteArray? {
        val labels = domain.trimEnd('.').split('.')
        if (labels.any { it.isEmpty() || it.length > 63 }) return null
        val out = ArrayList<Byte>(32 + domain.length)
        val id = random.nextInt(0x10000)
        listOf(id shr 8, id, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0).forEach { out.add(it.toByte()) }
        labels.forEach { l ->
            out.add(l.length.toByte())
            l.forEach { out.add(it.code.toByte()) }
        }
        listOf(0, 0, 1, 0, 1).forEach { out.add(it.toByte()) }
        return out.toByteArray()
    }

    /** Reads the answer section and looks for an A record of 0.0.0.0. */
    fun answersZero(m: ByteArray): Boolean {
        if (m.size < 12) return false
        fun u16(i: Int) = ((m[i].toInt() and 0xff) shl 8) or (m[i + 1].toInt() and 0xff)
        val qd = u16(4)
        val an = u16(6)
        var i = 12
        fun skipName() {
            while (i < m.size) {
                val len = m[i].toInt() and 0xff
                if (len == 0) { i++; return }
                if (len and 0xc0 == 0xc0) { i += 2; return }
                i += len + 1
            }
        }
        repeat(qd) { skipName(); i += 4 }
        repeat(an) {
            skipName()
            if (i + 10 > m.size) return false
            val type = u16(i)
            val rdLen = u16(i + 8)
            i += 10
            if (type == 1 && rdLen == 4 && i + 4 <= m.size &&
                m[i].toInt() == 0 && m[i + 1].toInt() == 0 && m[i + 2].toInt() == 0 && m[i + 3].toInt() == 0
            ) return true
            i += rdLen
        }
        return false
    }
}

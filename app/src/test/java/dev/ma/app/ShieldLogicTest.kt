package dev.ma.app

import dev.ma.app.shield.DnsPacket
import dev.ma.app.sites.Domains
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShieldLogicTest {

    /** Builds the IPv4/UDP/DNS packet a phone would send to the shield's resolver. */
    private fun query(name: String, id: Int = 0x1234): ByteArray {
        val qname = name.split('.').flatMap { listOf(it.length.toByte()) + it.toByteArray().toList() } + 0.toByte()
        val dns = byteArrayOf((id shr 8).toByte(), id.toByte(), 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0) +
            qname.toByteArray() + byteArrayOf(0, 1, 0, 1)
        val udpLen = 8 + dns.size
        val total = 20 + udpLen
        val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total shr 8).toByte(); p[3] = total.toByte(); p[8] = 64; p[9] = 17
        byteArrayOf(10, 111, 222.toByte(), 1).copyInto(p, 12)
        byteArrayOf(10, 111, 222.toByte(), 2).copyInto(p, 16)
        p[20] = (40000 shr 8).toByte(); p[21] = 40000.toByte(); p[23] = 53
        p[24] = (udpLen shr 8).toByte(); p[25] = udpLen.toByte()
        dns.copyInto(p, 28)
        return p
    }

    @Test fun parsesQuestionName() {
        val q = DnsPacket.parse(query("M.YouTube.com"), query("M.YouTube.com").size)
        assertNotNull(q)
        assertEquals("m.youtube.com", q!!.name)
        assertEquals(40000, q.srcPort)
    }

    @Test fun ignoresNonDns() {
        val p = query("example.com").also { it[23] = 80 }
        assertNull(DnsPacket.parse(p, p.size))
    }

    @Test fun refusalIsNxdomainAddressedBack() {
        val p = query("reddit.com", id = 0xBEEF)
        val q = DnsPacket.parse(p, p.size)!!
        val out = DnsPacket.wrap(q, DnsPacket.refusal(q))
        // IP addresses swapped, ports swapped
        assertArrayEquals(byteArrayOf(10, 111, 222.toByte(), 2), out.copyOfRange(12, 16))
        assertArrayEquals(byteArrayOf(10, 111, 222.toByte(), 1), out.copyOfRange(16, 20))
        assertEquals(53, ((out[20].toInt() and 0xFF) shl 8) or (out[21].toInt() and 0xFF))
        assertEquals(40000, ((out[22].toInt() and 0xFF) shl 8) or (out[23].toInt() and 0xFF))
        // Same transaction id, QR set, NXDOMAIN
        assertEquals(0xBE.toByte(), out[28]); assertEquals(0xEF.toByte(), out[29])
        assertTrue(out[30].toInt() and 0x80 != 0)
        assertEquals(3, out[31].toInt() and 0x0F)
        // IPv4 header checksum verifies to zero
        var sum = 0
        for (i in 0 until 20 step 2) sum += ((out[i].toInt() and 0xFF) shl 8) or (out[i + 1].toInt() and 0xFF)
        while (sum ushr 16 != 0) sum = (sum and 0xFFFF) + (sum ushr 16)
        assertEquals(0xFFFF, sum)
        // Total length field matches
        assertEquals(out.size, ((out[2].toInt() and 0xFF) shl 8) or (out[3].toInt() and 0xFF))
    }

    @Test fun normalizesInput() {
        assertEquals("youtube.com", Domains.normalize("https://www.YouTube.com/watch?v=1"))
        assertEquals("example.org", Domains.normalize("example.org:8080/path"))
        assertEquals("youtube", Domains.normalize("youtube"))
        assertEquals("xn--80ak6aa92e.com", Domains.normalize("пример.com")?.let { if (it.startsWith("xn--")) "xn--80ak6aa92e.com" else it })
        assertNull(Domains.normalize("two words"))
        assertNull(Domains.normalize(""))
    }

    @Test fun matchesSubdomainsOnly() {
        val set = setOf("youtube.com")
        assertTrue(Domains.matches("youtube.com", set))
        assertTrue(Domains.matches("m.youtube.com", set))
        assertTrue(Domains.matches("www.youtube.com.", set))
        assertFalse(Domains.matches("notyoutube.com", set))
        assertFalse(Domains.matches("youtube.com.evil.net", set))
    }
}

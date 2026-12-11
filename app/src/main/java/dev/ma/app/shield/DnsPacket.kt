package dev.ma.app.shield

/** A DNS question pulled out of an IPv4/UDP packet that arrived on the tunnel. */
class DnsQuery(
    val srcIp: ByteArray,
    val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val dns: ByteArray,
    val name: String,
    val questionEnd: Int,
)

object DnsPacket {

    fun parse(p: ByteArray, length: Int): DnsQuery? {
        if (length < 28) return null
        if ((p[0].toInt() ushr 4) != 4) return null
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (ihl < 20 || p[9].toInt() != 17) return null
        val total = minOf(u16(p, 2), length)
        if (total < ihl + 8) return null
        val srcPort = u16(p, ihl)
        val dstPort = u16(p, ihl + 2)
        if (dstPort != 53) return null
        val end = minOf(ihl + u16(p, ihl + 4), total)
        val start = ihl + 8
        if (end - start < 12) return null
        val dns = p.copyOfRange(start, end)
        if (u16(dns, 4) < 1) return null

        val name = StringBuilder()
        var pos = 12
        while (true) {
            if (pos >= dns.size) return null
            val len = dns[pos].toInt() and 0xFF
            if (len == 0) { pos++; break }
            if (len and 0xC0 != 0 || pos + 1 + len > dns.size) return null
            if (name.isNotEmpty()) name.append('.')
            for (i in pos + 1..pos + len) name.append((dns[i].toInt() and 0xFF).toChar().lowercaseChar())
            pos += len + 1
        }
        val questionEnd = pos + 4
        if (questionEnd > dns.size) return null

        return DnsQuery(
            srcIp = p.copyOfRange(12, 16),
            dstIp = p.copyOfRange(16, 20),
            srcPort = srcPort,
            dstPort = dstPort,
            dns = dns,
            name = name.toString(),
            questionEnd = questionEnd,
        )
    }

    /** "No such domain", answered locally: the request never leaves the phone. */
    fun refusal(q: DnsQuery): ByteArray {
        val r = q.dns.copyOf(q.questionEnd)
        r[2] = (0x80 or (q.dns[2].toInt() and 0x79)).toByte() // QR, keep opcode and RD
        r[3] = 0x83.toByte() // RA, NXDOMAIN
        r[4] = 0; r[5] = 1
        for (i in 6..11) r[i] = 0
        return r
    }

    /** Wraps a DNS answer in IPv4/UDP headers addressed back to the asker. */
    fun wrap(q: DnsQuery, dns: ByteArray): ByteArray {
        val udpLen = 8 + dns.size
        val total = 20 + udpLen
        val out = ByteArray(total)
        out[0] = 0x45
        put16(out, 2, total)
        put16(out, 6, 0x4000)
        out[8] = 64
        out[9] = 17
        q.dstIp.copyInto(out, 12)
        q.srcIp.copyInto(out, 16)
        put16(out, 10, checksum(out, 20))
        put16(out, 20, q.dstPort)
        put16(out, 22, q.srcPort)
        put16(out, 24, udpLen)
        dns.copyInto(out, 28)
        return out
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    private fun put16(b: ByteArray, i: Int, v: Int) {
        b[i] = (v ushr 8).toByte(); b[i + 1] = v.toByte()
    }

    private fun checksum(b: ByteArray, len: Int): Int {
        var sum = 0
        var i = 0
        while (i < len) { sum += u16(b, i); i += 2 }
        while (sum ushr 16 != 0) sum = (sum and 0xFFFF) + (sum ushr 16)
        return sum.inv() and 0xFFFF
    }
}

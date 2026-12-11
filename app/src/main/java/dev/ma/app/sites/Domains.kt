package dev.ma.app.sites

import java.net.IDN

object Domains {

    /** Turns "https://www.YouTube.com/watch?v=1" into "youtube.com". Returns null for things that are not hosts. */
    fun normalize(input: String): String? {
        var s = input.trim().lowercase()
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        if ("://" in s) s = s.substringAfter("://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        s = s.substringAfter('@').substringBefore(':')
        s = s.trim('.').removePrefix("www.")
        if (s.isEmpty()) return null
        val ascii = runCatching { IDN.toASCII(s, IDN.ALLOW_UNASSIGNED) }.getOrNull() ?: return null
        if (!ascii.all { it.isLetterOrDigit() || it == '-' || it == '.' }) return null
        return ascii
    }

    /** True if [host] or any parent domain of it is in [set]: "m.youtube.com" matches "youtube.com". */
    fun matches(host: String, set: Set<String>): Boolean = matchOf(host, set) != null

    fun matchOf(host: String, set: Set<String>): String? {
        if (set.isEmpty()) return null
        var h = host.lowercase().trimEnd('.')
        while (true) {
            if (h in set) return h
            val i = h.indexOf('.')
            if (i < 0) return null
            h = h.substring(i + 1)
        }
    }

    /** Short links and sister domains that lead to the same place. */
    val companions: Map<String, List<String>> = mapOf(
        "youtube.com" to listOf("youtu.be", "youtube-nocookie.com"),
        "x.com" to listOf("twitter.com", "t.co"),
        "twitter.com" to listOf("x.com", "t.co"),
        "reddit.com" to listOf("redd.it"),
        "facebook.com" to listOf("fb.com", "fb.watch", "m.me"),
        "instagram.com" to listOf("instagr.am"),
        "pinterest.com" to listOf("pin.it"),
    )

    /** Encrypted DNS resolvers a browser could use to step around the shield. */
    val dnsBypassResolvers: Set<String> = setOf(
        "dns.google", "dns.google.com",
        "cloudflare-dns.com", "mozilla.cloudflare-dns.com", "chrome.cloudflare-dns.com",
        "one.one.one.one", "1dot1dot1dot1.cloudflare-dns.com",
        "dns.quad9.net", "dns9.quad9.net", "dns10.quad9.net", "dns11.quad9.net",
        "doh.opendns.com", "doh.familyshield.opendns.com",
        "dns.adguard-dns.com", "dns.adguard.com", "unfiltered.adguard-dns.com",
        "dns.nextdns.io", "doh.cleanbrowsing.org", "doh.dns.sb", "dns.mullvad.net",
        "dns.controld.com", "freedns.controld.com", "doh.libredns.gr", "dns0.eu",
    )
}

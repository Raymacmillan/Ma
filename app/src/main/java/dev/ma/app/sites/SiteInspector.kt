package dev.ma.app.sites

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class SiteInfo(val domain: String, val name: String, val iconUrl: String?)

sealed interface Lookup {
    data class Found(val info: SiteInfo) : Lookup
    data object NotFound : Lookup
    data object Invalid : Lookup
    /** Marked adult or unsafe. Nothing was fetched from it, and nothing about it is shown. */
    data class Explicit(val domain: String) : Lookup
}

/**
 * Asks a site directly for its name and icon. No third party is involved: the phone
 * resolves the name, then reads the site's own front page.
 */
class SiteInspector {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(14, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun look(input: String): Lookup = withContext(Dispatchers.IO) {
        val base = Domains.normalize(input) ?: return@withContext Lookup.Invalid
        val candidates =
            if ('.' in base) listOf(base)
            else listOf("$base.com", "$base.org", "$base.net", "$base.io", "$base.app")
        val domain = candidates.firstOrNull(::resolves) ?: return@withContext Lookup.NotFound
        if (FamilyCheck.flagged(domain) == true) return@withContext Lookup.Explicit(domain)
        val info = runCatching { read(domain) }.getOrNull()
            ?: SiteInfo(domain, prettyName(domain), "https://$domain/favicon.ico")
        Lookup.Found(info)
    }

    private fun resolves(domain: String): Boolean =
        runCatching { InetAddress.getAllByName(domain).isNotEmpty() }.getOrDefault(false)

    private fun read(domain: String): SiteInfo {
        val request = Request.Builder()
            .url("https://$domain/")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en;q=0.9,ja;q=0.7,ru;q=0.6,es;q=0.6")
            .build()
        client.newCall(request).execute().use { response ->
            val finalUrl = response.request.url
            val bytes = response.body.byteStream().use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (out.size() < MAX_HTML) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            val doc = Jsoup.parse(ByteArrayInputStream(bytes), null, finalUrl.toString())
            val name = siteName(doc) ?: prettyName(domain)
            val icon = bestIcon(doc) ?: finalUrl.resolve("/favicon.ico")?.toString()
            return SiteInfo(domain, name, icon)
        }
    }

    private fun siteName(doc: Document): String? {
        val meta = listOf("meta[property=og:site_name]", "meta[name=application-name]", "meta[name=apple-mobile-web-app-title]")
            .firstNotNullOfOrNull { doc.selectFirst(it)?.attr("content")?.trim()?.takeIf(String::isNotEmpty) }
        val raw = meta ?: doc.title().trim().takeIf(String::isNotEmpty) ?: return null
        val first = raw.split(" | ", " - ", " \u2013 ", " \u2014 ", " \u00b7 ", " : ").first().trim()
        return (if (first.length >= 2) first else raw).take(48)
    }

    private fun bestIcon(doc: Document): String? {
        data class Candidate(val url: String, val score: Int)
        val candidates = doc.select("link[rel][href]").mapNotNull { link ->
            val rel = link.attr("rel").lowercase()
            if ("icon" !in rel) return@mapNotNull null
            val url = link.absUrl("href").takeIf(String::isNotEmpty) ?: return@mapNotNull null
            val size = link.attr("sizes").lowercase().split(' ')
                .mapNotNull { it.substringBefore('x').toIntOrNull() }.maxOrNull() ?: 0
            val isSvg = url.substringBefore('?').endsWith(".svg") || link.attr("type").contains("svg")
            var score = when {
                "apple-touch-icon" in rel -> 300
                isSvg -> 250
                else -> 100
            }
            score += when {
                size == 0 -> 0
                size in 64..256 -> 120
                size > 256 -> 80
                else -> size / 2
            }
            if ("mask-icon" in rel) score = 10
            Candidate(url, score)
        }
        return candidates.maxByOrNull { it.score }?.url
    }

    private fun prettyName(domain: String): String =
        domain.substringBefore('.').replaceFirstChar { it.titlecase() }

    private companion object {
        const val MAX_HTML = 512 * 1024
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0 Mobile Safari/537.36"
    }
}

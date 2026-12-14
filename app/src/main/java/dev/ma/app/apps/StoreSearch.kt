package dev.ma.app.apps

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.concurrent.TimeUnit

/** An app as the store shows it: its exact id, name, maker and icon. */
data class StoreApp(val packageName: String, val name: String, val developer: String, val iconUrl: String?) {
    /** The name people say: "TikTok - Videos, Shop & LIVE" is "TikTok". */
    val shortName: String get() = shorten(name)

    companion object {
        private val CUTS = listOf(" - ", " – ", " — ", ": ", " | ", " · ")

        fun shorten(name: String): String {
            val cut = CUTS.mapNotNull { sep -> name.indexOf(sep).takeIf { it > 0 } }.minOrNull()
            return (if (cut != null) name.substring(0, cut) else name).trim()
        }
    }
}

/**
 * Searches Google Play's public pages, so an app can be chosen by its icon instead of typed.
 * Only the words typed are sent, the same as searching in the Play Store itself.
 */
class StoreSearch {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    /** Results for [query], or null when the store could not be reached. */
    suspend fun search(query: String): List<StoreApp>? = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val url = "https://play.google.com/store/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .addQueryParameter("c", "apps")
            .addQueryParameter("hl", "en")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en")
            .build()
        runCatching {
            client.newCall(request).execute().use { r ->
                if (!r.isSuccessful) return@use null
                parse(r.body.string())
            }
        }.getOrNull()
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0 Mobile Safari/537.36"

        /** Reads the results out of a store search page. Pure, so it can be tested. */
        fun parse(html: String, limit: Int = 12): List<StoreApp> {
            val doc = Jsoup.parse(html, "https://play.google.com/")
            val seen = LinkedHashMap<String, StoreApp>()
            for (a in doc.select("a[href*=/store/apps/details?id=]")) {
                val pkg = a.attr("href").substringAfter("id=").substringBefore('&').trim()
                if (pkg.isEmpty() || pkg in seen) continue
                // The card around the link holds the name, the maker and the icon.
                var card: Element = a
                var name = a.attr("aria-label").trim()
                var texts = leafTexts(a)
                var icon = icon(a)
                var up = 0
                while ((icon == null || (name.isEmpty() && texts.isEmpty())) && up < 3) {
                    card = card.parent() ?: break
                    up++
                    if (icon == null) icon = icon(card)
                    if (texts.isEmpty()) texts = leafTexts(card)
                }
                if (name.isEmpty()) name = texts.firstOrNull().orEmpty()
                if (name.isEmpty()) continue
                val developer = texts.firstOrNull { it != name && !it.first().isDigit() && it != "star" }.orEmpty()
                seen[pkg] = StoreApp(pkg, name, developer, icon)
                if (seen.size >= limit) break
            }
            return seen.values.toList()
        }

        /** The app's icon, never a screenshot: the store marks which is which in the alt text. */
        private fun icon(e: Element): String? =
            (e.selectFirst("img[alt=Icon image]") ?: e.selectFirst("img[alt=Thumbnail image]"))
                ?.absUrl("src")?.takeIf { it.isNotEmpty() }

        private fun leafTexts(e: Element): List<String> =
            e.select("div, span").filter { it.children().isEmpty() }.map { it.text().trim() }.filter { it.length >= 2 }
    }
}

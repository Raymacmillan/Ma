package dev.ma.app.guard

import android.view.accessibility.AccessibilityNodeInfo
import dev.ma.app.sites.Domains

/**
 * Reads the address bar of common browsers. This is the second layer for sites:
 * it works even when another VPN is running or a browser uses its own encrypted DNS.
 */
object Browsers {
    private val chromium = listOf("url_bar")
    private val urlBars: Map<String, List<String>> = mapOf(
        "com.android.chrome" to chromium,
        "com.chrome.beta" to chromium,
        "com.chrome.dev" to chromium,
        "org.chromium.chrome" to chromium,
        "com.brave.browser" to chromium,
        "com.microsoft.emmx" to chromium,
        "com.vivaldi.browser" to chromium,
        "com.kiwibrowser.browser" to chromium,
        "org.mozilla.firefox" to listOf("mozac_browser_toolbar_url_view", "url_bar_title"),
        "org.mozilla.firefox_beta" to listOf("mozac_browser_toolbar_url_view", "url_bar_title"),
        "org.mozilla.fenix" to listOf("mozac_browser_toolbar_url_view", "url_bar_title"),
        "org.mozilla.focus" to listOf("display_url", "mozac_browser_toolbar_url_view"),
        "com.opera.browser" to listOf("url_field"),
        "com.opera.mini.native" to listOf("url_field"),
        "com.sec.android.app.sbrowser" to listOf("location_bar_edit_text"),
        "com.duckduckgo.mobile.android" to listOf("omnibarTextInput"),
        "com.mi.globalbrowser" to listOf("url", "title_bar_url", "search_url"),
        "com.android.browser" to listOf("url", "title_bar_url", "search_url"),
    )

    fun isBrowser(pkg: String): Boolean = pkg in urlBars

    fun host(root: AccessibilityNodeInfo?, pkg: String): String? {
        root ?: return null
        for (id in urlBars[pkg].orEmpty()) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId("$pkg:id/$id") }.getOrNull()
            nodes?.firstNotNullOfOrNull { it.text?.toString()?.let(::hostOf) }?.let { return it }
        }
        return hintedHost(root)
    }

    /** Fallback for browsers that change their ids: look for a node whose id mentions a url. */
    private fun hintedHost(root: AccessibilityNodeInfo): String? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < 160) {
            val n = queue.removeFirst()
            seen++
            val id = n.viewIdResourceName?.lowercase()
            if (id != null && ("url" in id || "omnibar" in id || "address" in id || "location" in id)) {
                n.text?.toString()?.let(::hostOf)?.let { return it }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
        }
        return null
    }

    fun hostOf(text: String): String? {
        val t = text.trim()
        if (t.isEmpty() || t.contains(' ')) return null
        val host = Domains.normalize(t) ?: return null
        return host.takeIf { '.' in it && it.substringAfterLast('.').length >= 2 }
    }
}

object Installers {
    val packages = setOf(
        "com.android.vending",
        "com.xiaomi.mipicks",
        "com.xiaomi.market",
        "com.miui.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.huawei.appmarket",
        "com.sec.android.app.samsungapps",
        "com.aurora.store",
        "org.fdroid.fdroid",
    )

    /** Gathers visible text on screen, bounded so it stays fast. */
    fun screenText(root: AccessibilityNodeInfo?, limit: Int = 260): String {
        root ?: return ""
        val sb = StringBuilder()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < limit) {
            val n = queue.removeFirst()
            seen++
            n.text?.let { sb.append(it).append('\n') }
            n.contentDescription?.let { sb.append(it).append('\n') }
            for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
        }
        return sb.toString().lowercase()
    }
}

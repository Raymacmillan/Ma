package dev.ma.app.guard

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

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
        "com.heytap.market",
        "com.oppo.market",
        "com.bbk.appstore",
        "com.transsion.phoenix",
        "com.aurora.store",
        "org.fdroid.fdroid",
    )

    /** The system's own "Do you want to install this app?" screens. They only ever show one app. */
    val dialogs = setOf(
        "com.miui.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
    )

    private val INSTALL_WORDS = setOf("install", "install anyway", "pre-register", "pre register")

    private class Seen(val node: AccessibilityNodeInfo, val text: String, val box: Rect)

    /**
     * The names on screen that an install button would bring in, or null when no install
     * button is showing. Store search results, suggestions and ads are left alone: only a
     * wide, primary install button counts, and only the titles just above it are read.
     * So browsing and searching the store always work.
     */
    fun installTitles(root: AccessibilityNodeInfo?, screenW: Int, screenH: Int, dialog: Boolean): List<String>? {
        root ?: return null
        val seen = gather(root, 420)
        val buttons = seen.filter { it.text in INSTALL_WORDS }.map { buttonBox(it) }
        val primary = if (dialog) buttons else buttons.filter { it.width() >= screenW * 0.4f }
        if (primary.isEmpty()) return null
        val titles = seen.filter { it.text.isNotEmpty() && it.text !in INSTALL_WORDS }
        if (dialog) return titles.map { it.text }
        val band = (screenH * 0.30f).toInt()
        return titles.filter { t ->
            primary.any { b -> t.box.centerY() in (b.top - band)..b.bottom }
        }.map { it.text }
    }

    /** True when a title is that name: "tiktok" matches "TikTok - Videos" but not "Apps like TikTok". */
    fun names(titles: List<String>, key: String): Boolean {
        val k = key.trim().lowercase()
        if (k.isEmpty()) return false
        return titles.any { t ->
            t.startsWith(k) && (t.length == k.length || !t[k.length].isLetterOrDigit())
        }
    }

    /** A button's text often sits inside a wider clickable frame: measure the frame. */
    private fun buttonBox(s: Seen): Rect {
        var n: AccessibilityNodeInfo? = s.node
        var depth = 0
        while (n != null && !n.isClickable && depth < 3) { n = n.parent; depth++ }
        val r = Rect()
        (n ?: s.node).getBoundsInScreen(r)
        return if (r.width() >= s.box.width()) r else s.box
    }

    private fun gather(root: AccessibilityNodeInfo, limit: Int): List<Seen> {
        val out = ArrayList<Seen>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var count = 0
        while (queue.isNotEmpty() && count < limit) {
            val n = queue.removeFirst()
            count++
            val text = (n.text ?: n.contentDescription)?.toString()?.trim()?.lowercase()
            if (!text.isNullOrEmpty() && n.isVisibleToUser) {
                val r = Rect()
                n.getBoundsInScreen(r)
                out += Seen(n, text, r)
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
        }
        return out
    }
}

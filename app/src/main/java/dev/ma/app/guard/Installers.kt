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

    /** The install button in the languages a phone is most often set to. */
    val INSTALL_WORDS = setOf(
        "install", "install anyway", "pre-register", "pre register",
        "instalar", "installer", "installieren", "installa", "instal", "pasang", "yükle", "cài đặt",
        "установить", "встановити", "تثبيت", "安装", "安裝", "インストール", "설치", "इंस्टॉल करें", "ติดตั้ง",
    )

    /** What a store shows while an app is downloading, to stop it. */
    private val CANCEL_WORDS = setOf("cancel", "cancel download", "stop download", "cancelar", "annuler", "abbrechen", "annulla", "batal", "отмена", "取消")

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
        val primary = if (dialog) buttons else buttons.filter { it.width() >= screenW * 0.3f }
        if (primary.isEmpty()) return null
        val titles = seen.filter { it.text.isNotEmpty() && it.text !in INSTALL_WORDS }
        if (dialog) return titles.map { it.text }
        val band = (screenH * 0.45f).toInt()
        return titles.filter { t ->
            primary.any { b -> t.box.centerY() in (b.top - band)..b.bottom }
        }.map { it.text }
    }

    /**
     * True when a title is that name: "tiktok" matches "TikTok - Videos" but not "Apps like TikTok".
     * Spaces and dots are not counted, so "Tik Tok" still finds "TikTok".
     */
    fun names(titles: List<String>, key: String, storeName: String? = null): Boolean {
        val k = squash(key)
        val full = storeName?.let(::squash)?.takeIf { it.length >= 2 }
        if (k.length < 2 && full == null) return false
        return titles.any { t ->
            val s = squash(t)
            (full != null && s == full) ||
                (k.length >= 2 && s.startsWith(k) && (s.length == k.length || !s[k.length].isLetterOrDigit() || startsWord(t, key)))
        }
    }

    /** Lower case with spaces, dots and dashes inside words taken out. */
    private fun squash(s: String): String {
        val t = s.trim().lowercase()
        val sb = StringBuilder()
        for ((i, ch) in t.withIndex()) {
            val inside = i > 0 && i < t.length - 1 && t[i - 1].isLetterOrDigit() && t[i + 1].isLetterOrDigit()
            if (inside && (ch == ' ' || ch == '.' || ch == '-' || ch == '_')) continue
            sb.append(ch)
        }
        return sb.toString()
    }

    /** "tiktok" at the start of "tiktok lite", followed by a separate word. */
    private fun startsWord(title: String, key: String): Boolean {
        val t = title.trim().lowercase()
        val k = key.trim().lowercase()
        return t.startsWith(k) && (t.length == k.length || !t[k.length].isLetterOrDigit())
    }

    /** Every line of text on screen. */
    fun allTexts(root: AccessibilityNodeInfo?): List<String> =
        root?.let { gather(it, 420).map { s -> s.text } }.orEmpty()

    /**
     * The names inside the card around a tapped install button: a search result, a
     * suggestion or the app's own page. Only that card is read, never the whole screen.
     */
    fun cardTitles(button: AccessibilityNodeInfo?): List<String> {
        var n = button ?: return emptyList()
        repeat(4) {
            val up = n.parent ?: return@repeat
            n = up
            val texts = gather(up, 80).map { it.text }.filter { it !in INSTALL_WORDS }
            if (texts.any { it.length >= 2 }) return texts
        }
        return emptyList()
    }

    /** True when the node, or something just inside it, is an install button. */
    fun isInstall(node: AccessibilityNodeInfo?): Boolean {
        node ?: return false
        return gather(node, 6).any { it.text in INSTALL_WORDS }
    }

    /** The control that stops a download in progress, if one is showing. */
    fun cancelControl(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        root ?: return null
        val hit = gather(root, 420).firstOrNull { it.text in CANCEL_WORDS } ?: return null
        var n: AccessibilityNodeInfo? = hit.node
        var depth = 0
        while (n != null && !n.isClickable && depth < 3) { n = n.parent; depth++ }
        return n?.takeIf { it.isClickable }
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

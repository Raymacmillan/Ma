package dev.ma.app.guard

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Being a device admin is what stops Android from uninstalling Ma. It asks for no
 * powers over the phone: the policy list is empty.
 */
class MaAdmin : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Ma is keeping itself in place. Free it from inside Ma, under Seal."
}

/**
 * Keeps Ma in place. Two layers: Android's own uninstall lock (device admin), and the
 * guard turning back any screen that would uninstall, stop, clear or switch off Ma.
 * Only the seal, from inside Ma, lets it go.
 */
object SelfGuard {
    fun component(context: Context) = ComponentName(context, MaAdmin::class.java)

    private fun dpm(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

    fun isAdmin(context: Context): Boolean = runCatching { dpm(context).isAdminActive(component(context)) }.getOrDefault(false)

    fun askIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "While this is on, Ma cannot be uninstalled. Ma asks for no other power over your phone. " +
                    "To remove Ma one day, turn off \"Keep Ma in place\" under Seal first.",
            )

    fun release(context: Context) {
        runCatching { dpm(context).removeActiveAdmin(component(context)) }
    }

    /** Where Ma could be uninstalled, stopped, cleared or switched off. */
    val settings = setOf(
        "com.android.settings",
        "com.miui.securitycenter",
        "com.miui.securityadd",
        "com.miui.cleanmaster",
        "com.samsung.android.lool",
        "com.samsung.android.sm.devicesecurity",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.iqoo.secure",
        "com.transsion.phonemaster",
        "com.huawei.systemmanager",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
    )

    enum class Where {
        /** A system install or uninstall dialog: it only ever speaks of one app. */
        DIALOG,
        /** A settings page: Ma's name must be its title, near the top. */
        SETTINGS,
        /** The home screen: one line must hold both Ma's name and the word "uninstall". */
        LAUNCHER,
    }

    private val ACTIONS = listOf(
        "uninstall", "deactivate", "force stop", "clear data", "clear storage", "clear all data", "delete data",
    )

    class Line(val text: String, val top: Int)

    /** True when [lines] are a screen that would take Ma away. [lines] are lower case. */
    fun threatens(where: Where, lines: List<Line>, label: String, screenH: Int, description: String): Boolean {
        val name = label.trim().lowercase()
        if (name.isEmpty()) return false
        val word = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(name)}(?![\\p{L}\\p{N}])")
        val acting = lines.any { l -> ACTIONS.any { it in l.text } }
        return when (where) {
            Where.DIALOG -> acting && lines.any { word.containsMatchIn(it.text) }
            Where.LAUNCHER -> lines.any { l -> word.containsMatchIn(l.text) && ("uninstall" in l.text || "remove" in l.text) }
            Where.SETTINGS -> {
                // Ma's own page in accessibility settings: its description is there and nowhere else.
                val own = description.isNotEmpty() && lines.any { description in it.text }
                own || (acting && lines.any { it.text == name && it.top < screenH * 0.35f })
            }
        }
    }

    fun lines(root: AccessibilityNodeInfo?, limit: Int = 300): List<Line> {
        root ?: return emptyList()
        val out = ArrayList<Line>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var count = 0
        val r = Rect()
        while (queue.isNotEmpty() && count < limit) {
            val n = queue.removeFirst()
            count++
            for (t in listOfNotNull(n.text, n.contentDescription)) {
                val s = t.toString().trim().lowercase()
                if (s.isNotEmpty()) { n.getBoundsInScreen(r); out += Line(s, r.top) }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
        }
        return out
    }
}

package dev.ma.app.guard

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import dev.ma.app.Graph
import dev.ma.app.graph
import dev.ma.app.sites.Domains
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Watches which app is in front. Blocked apps, blocked sites in a browser's address
 * bar, and refused installs all bring up the same quiet overlay.
 */
class GuardService : AccessibilityService() {

    private lateinit var g: Graph
    private lateinit var overlay: OverlayHost
    private val main = Handler(Looper.getMainLooper())
    private val scope = MainScope()
    private val allowances = HashMap<String, Long>()
    private var foreground: String? = null
    private var lastInspect = 0L
    private var keyboards: Set<String> = emptySet()

    override fun onServiceConnected() {
        g = graph
        GuardWatch.clear(this)
        overlay = OverlayHost(this, ::leave, ::allow, ::breathe)
        keyboards = runCatching {
            getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())

        ContextCompat.registerReceiver(
            this, packageAdded,
            IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") },
            ContextCompat.RECEIVER_EXPORTED,
        )
        // A rule added while its app is open takes effect at once.
        scope.launch { g.rules.blockedPackages.drop(1).collect { foreground?.let(::evaluate) } }
        // A lock made stricter takes back any minutes already given to that app.
        scope.launch {
            var last = g.rules.appLocks.value
            g.rules.appLocks.drop(1).collect { now ->
                now.forEach { (pkg, lock) ->
                    val was = last[pkg]
                    if (was == null || lock.ordinal > was.ordinal) allowances.remove("app:$pkg")
                }
                last = now
                foreground?.let(::evaluate)
            }
        }
        // Holding firm ends every open allowance at once.
        scope.launch {
            g.settings.flow.map { it.firmUntil }.distinctUntilChanged().drop(1).collect { until ->
                if (until > System.currentTimeMillis()) {
                    allowances.clear()
                    foreground?.let { evaluate(it); inspect(it, force = true) }
                }
            }
        }
        scope.launch { g.rules.veiled.drop(1).collect { foreground?.let { evaluate(it); inspect(it, force = true) } } }
        scope.launch { g.rules.blockedDomains.drop(1).collect { foreground?.let { inspect(it, force = true) } } }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!::g.isInitialized) return
        val pkg = event.packageName?.toString() ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg == packageName) {
                    // Our own screens (not the overlay) mean the person came to Ma itself.
                    if (event.className?.startsWith("dev.ma.app") == true) {
                        foreground = pkg
                        overlay.hide()
                    }
                    return
                }
                if (pkg in IGNORED || pkg in keyboards) return
                foreground = pkg
                evaluate(pkg)
                inspect(pkg, force = true)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (pkg == foreground) inspect(pkg, force = false)
            }
        }
    }

    private fun evaluate(pkg: String) {
        if (g.rules.appVeiled(pkg)) {
            overlay.show(Block.Veiled("app", pkg))
            return
        }
        val closed = g.rules.lockOf(pkg) == dev.ma.app.data.AppLock.CLOSED
        if (pkg in g.rules.blockedPackages.value && (closed || !allowed("app:$pkg"))) {
            overlay.show(Block.App(pkg, g.apps.label(pkg), g.rules.lockOf(pkg)))
            return
        }
        when (val r = overlay.reason) {
            is Block.App -> if (r.pkg != pkg) overlay.hide()
            is Block.Site -> if (r.browser != pkg) overlay.hide()
            is Block.Install -> if (r.installer != pkg) overlay.hide()
            is Block.Veiled -> if (r.where != pkg) overlay.hide()
            null -> Unit
        }
    }

    private fun inspect(pkg: String, force: Boolean) {
        val browser = Browsers.isBrowser(pkg)
        val installer = pkg in Installers.packages
        if (!browser && !installer) return
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastInspect < 350) return
        lastInspect = now
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return

        if (browser) {
            val host = Browsers.host(root, pkg) ?: return
            g.rules.siteVeil(host)?.let { overlay.show(Block.Veiled(it, pkg)); return }
            val rule = Domains.matchOf(host, g.rules.blockedDomains.value) ?: return
            if (!allowed("site:$rule")) overlay.show(Block.Site(host, rule, pkg))
        } else {
            val text = Installers.screenText(root)
            g.rules.installVeil(text)?.let { overlay.show(Block.Veiled(it, pkg)); return }
            if (allowed(Block.INSTALLS)) return
            val denied = g.rules.denied.value
            if (denied.isEmpty()) return
            val hit = denied.firstOrNull { it.key in text } ?: return
            overlay.show(Block.Install(hit.label, pkg))
        }
    }

    private fun allowed(key: String): Boolean {
        val until = allowances[key] ?: return false
        if (System.currentTimeMillis() < until) return true
        allowances.remove(key)
        return false
    }

    private fun leave(block: Block) {
        overlay.hide()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    /** From the block screen straight into Ma's wave: ride the urge instead of fighting the wall. */
    private fun breathe() {
        overlay.hide()
        runCatching {
            startActivity(
                Intent(this, dev.ma.app.ui.MainActivity::class.java)
                    .setAction(dev.ma.app.ui.MainActivity.ACTION_URGE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
    }

    private fun allow(block: Block, minutes: Int) {
        val ms = minutes * 60_000L
        allowances[block.allowanceKey] = System.currentTimeMillis() + ms
        overlay.hide()
        main.postDelayed({
            foreground?.let { evaluate(it); inspect(it, force = true) }
        }, ms + 500)
    }

    /** If a refused app slips in anyway, ask Android to remove it straight away. */
    private val packageAdded = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
            val pkg = intent.data?.schemeSpecificPart ?: return
            if (pkg == packageName) return
            val rawLabel = g.apps.label(pkg)
            val veiled = g.rules.appVeiled(pkg) || g.rules.installVeil(rawLabel) != null
            if (veiled) { uninstall(pkg); return }
            if (allowed(Block.INSTALLS)) return
            val label = rawLabel.lowercase()
            val hit = g.rules.denied.value.any { d ->
                d.packageName == pkg || d.key == label || (d.key.length >= 3 && d.key in label)
            }
            if (!hit) return
            uninstall(pkg)
        }
    }

    private fun uninstall(pkg: String) {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        // If the guard was switched off (not just restarted by Android), say so once.
        val app = applicationContext
        if (::g.isInitialized) g.scope.launch { kotlinx.coroutines.delay(2_000); GuardWatch.check(app) }
        runCatching { unregisterReceiver(packageAdded) }
        if (::overlay.isInitialized) overlay.hide()
        main.removeCallbacksAndMessages(null)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private val IGNORED = setOf("com.android.systemui", "android")

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val me = ComponentName(context, GuardService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}

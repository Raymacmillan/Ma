package dev.ma.app.guard

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import dev.ma.app.data.DeniedInstall
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import dev.ma.app.Graph
import dev.ma.app.graph
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Watches which app is in front. A blocked app brings up the quiet overlay. Sites are
 * closed by the DNS shield, and refused installs are turned back in the store.
 */
class GuardService : AccessibilityService() {

    private lateinit var g: Graph
    private lateinit var overlay: OverlayHost
    private val main = Handler(Looper.getMainLooper())
    private val scope = MainScope()
    private val allowances = HashMap<String, Long>()
    private var foreground: String? = null
    private var lastInspect = 0L
    private var lastTurn = 0L
    private var firmUntil = 0L
    private var selfGuard = false
    private var lastProtect = 0L
    private var launchers: Set<String> = emptySet()
    private val ownDescription by lazy { getString(dev.ma.app.R.string.guard_description).lowercase().take(48) }
    private val wake = Runnable { freeEnded() }
    // A screen still settling is read again once it stops changing, so its last state is never missed.
    private val lateInspect = Runnable { foreground?.let { inspect(it, force = true) } }
    private var protectPkg: String? = null
    private val lateProtect = Runnable { protectPkg?.let { protect(it, force = true) } }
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
        runCatching { packageManager.packageInstaller.registerSessionCallback(sessions, main) }
        launchers = runCatching {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                .map { it.activityInfo.packageName }.toSet()
        }.getOrDefault(emptySet())
        scope.launch { g.settings.flow.map { it.selfGuard }.distinctUntilChanged().collect { selfGuard = it } }
        scope.launch { g.settings.flow.map { it.firmUntil }.distinctUntilChanged().collect { firmUntil = it; freeEnded() } }
        // Wake when the next timed lock ends, so an app open at that moment is let go.
        scope.launch { g.rules.appEnds.collect { freeEnded() } }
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
                protect(pkg, force = true)
                if (pkg in IGNORED || pkg in keyboards) return
                foreground = pkg
                evaluate(pkg)
                inspect(pkg, force = true)
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                if (pkg in Installers.packages) clicked(pkg, event)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                protect(pkg, force = false)
                if (pkg == foreground) inspect(pkg, force = false)
            }
        }
    }

    private fun evaluate(pkg: String) {
        if (g.rules.appVeiled(pkg)) {
            overlay.show(Block.Veiled("app", pkg))
            return
        }
        // An app kept outside that got in anyway stays shut, and Android is asked to remove it.
        g.rules.deniedPackages.value[pkg]?.let { label ->
            overlay.show(Block.App(pkg, label, dev.ma.app.data.AppLock.CLOSED))
            return
        }
        val closed = g.rules.lockOf(pkg) == dev.ma.app.data.AppLock.CLOSED
        val ended = ended(pkg)
        if (ended) freeEnded()
        if (pkg in g.rules.blockedPackages.value && !ended && (closed || !allowed("app:$pkg"))) {
            overlay.show(Block.App(pkg, g.apps.label(pkg), g.rules.lockOf(pkg), g.rules.endOf(pkg)))
            return
        }
        when (val r = overlay.reason) {
            // Reaching here means this app is no longer closed: a timed lock ended, or it was freed.
            is Block.App -> overlay.hide()
            is Block.Site -> if (r.browser != pkg) overlay.hide()
            is Block.Install -> if (r.installer != pkg) overlay.hide()
            is Block.Veiled -> if (r.where != pkg) overlay.hide()
            null -> Unit
        }
    }

    /**
     * Stores and install screens. Browsers are never touched: the quiet web closes sites
     * in DNS, so a closed site simply fails to load and the browser stays free to use.
     * A refused install is met by stepping back once, never by a wall: the store stays
     * open for everything else.
     */
    private fun inspect(pkg: String, force: Boolean) {
        if (pkg !in Installers.packages) return
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastInspect < 350) {
            main.removeCallbacks(lateInspect)
            main.postDelayed(lateInspect, 400)
            return
        }
        if (now - lastTurn < 1_200) return
        lastInspect = now
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        if (root.packageName?.toString() != pkg) return
        val dm = resources.displayMetrics
        val titles = Installers.installTitles(root, dm.widthPixels, dm.heightPixels, pkg in Installers.dialogs)
        if (titles == null) {
            StoreSight.note("Watching the store. No install button on screen.")
            return
        }
        if (titles.isEmpty()) return
        val veiled = g.rules.installVeil(titles.joinToString("\n")) != null
        val hit = if (allowed(Block.INSTALLS)) null else g.rules.denied.value.firstOrNull { Installers.names(titles, it.key, it.storeName) }
        val read = titles.take(2).joinToString(", ") { "\"${it.take(40)}\"" }
        when {
            veiled -> { StoreSight.note("Stepped back from a store page.", acted = true); turnBack() }
            hit != null -> { StoreSight.note("Saw ${hit.label} offered and stepped back.", acted = true); turnBack() }
            else -> StoreSight.note("Read an install page: $read. Not one you keep out.")
        }
    }

    private fun refuses(d: DeniedInstall, pkg: String?, label: String?): Boolean =
        (pkg != null && d.packageName == pkg) ||
            (label != null && Installers.names(listOf(label), d.key, d.storeName))

    /** An install button tapped anyway: read the card it sits in, and stop it there. */
    private fun clicked(pkg: String, event: AccessibilityEvent) {
        val node = event.source ?: return
        if (!Installers.isInstall(node)) return
        val titles = Installers.cardTitles(node)
        if (titles.isEmpty() || allowed(Block.INSTALLS)) return
        val veiled = g.rules.installVeil(titles.joinToString("\n")) != null
        val hit = g.rules.denied.value.firstOrNull { Installers.names(titles, it.key, it.storeName) }
        if (!veiled && hit == null) return
        StoreSight.note(if (hit != null) "Stopped ${hit.label} as the install began." else "Stopped an install as it began.", acted = true)
        stopDownload(pkg)
    }

    /** Stop a download that has started, then step back out of the store. */
    private fun stopDownload(store: String) {
        lastTurn = SystemClock.uptimeMillis()
        var tries = 0
        val attempt = object : Runnable {
            override fun run() {
                val root = runCatching { rootInActiveWindow }.getOrNull()
                val cancel = root?.takeIf { it.packageName?.toString() == store }?.let(Installers::cancelControl)
                if (cancel != null) {
                    cancel.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    main.postDelayed({ turnBack() }, 300)
                } else if (++tries < 6) {
                    main.postDelayed(this, 350)
                } else {
                    turnBack()
                }
            }
        }
        main.postDelayed(attempt, 250)
    }

    /** Android's own record of every install in progress, from any store or file. */
    private val handled = HashSet<Int>()
    private val refusedPackages = HashSet<String>()
    private val sessions = object : PackageInstaller.SessionCallback() {
        override fun onCreated(sessionId: Int) = check(sessionId)
        override fun onBadgingChanged(sessionId: Int) = check(sessionId)
        override fun onActiveChanged(sessionId: Int, active: Boolean) = check(sessionId)
        override fun onProgressChanged(sessionId: Int, progress: Float) = check(sessionId)
        override fun onFinished(sessionId: Int, success: Boolean) { handled.remove(sessionId) }

        private fun check(id: Int) {
            if (id in handled || !::g.isInitialized) return
            val info = runCatching { packageManager.packageInstaller.getSessionInfo(id) }.getOrNull() ?: return
            val pkg = info.appPackageName
            val label = info.appLabel?.toString()
            if (pkg == null && label == null) return
            if (pkg == packageName) return
            val veiled = (pkg != null && g.rules.appVeiled(pkg)) || (label != null && g.rules.installVeil(label) != null)
            val hit = g.rules.denied.value.firstOrNull { refuses(it, pkg, label) }
            if (!veiled && (hit == null || allowed(Block.INSTALLS))) return
            handled += id
            pkg?.let { refusedPackages += it }
            StoreSight.note(if (hit != null) "Caught ${hit.label} installing and stopped it." else "Caught an install and stopped it.", acted = true)
            val store = foreground?.takeIf { it in Installers.packages }
            if (store != null && SystemClock.uptimeMillis() - lastTurn > 1_200) stopDownload(store)
            else main.post { runCatching { Toast.makeText(this@GuardService, "Not this one. Ma will ask to remove it.", Toast.LENGTH_SHORT).show() } }
        }
    }

    private fun turnBack(note: String = "Not this one.") {
        lastTurn = SystemClock.uptimeMillis()
        performGlobalAction(GLOBAL_ACTION_BACK)
        main.post { runCatching { Toast.makeText(this, note, Toast.LENGTH_SHORT).show() } }
    }

    /**
     * While Ma keeps itself in place, any screen that would uninstall, stop, clear or switch
     * it off is turned back. Only the seal, inside Ma, lets it go.
     */
    private fun protect(pkg: String, force: Boolean) {
        if (!selfGuard) return
        val where = when (pkg) {
            in Installers.dialogs -> SelfGuard.Where.DIALOG
            in SelfGuard.settings -> SelfGuard.Where.SETTINGS
            in launchers -> SelfGuard.Where.LAUNCHER
            else -> return
        }
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastProtect < 300) {
            protectPkg = pkg
            main.removeCallbacks(lateProtect)
            main.postDelayed(lateProtect, 350)
            return
        }
        if (now - lastTurn < 900) return
        lastProtect = now
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        if (root.packageName?.toString() != pkg) return
        val lines = SelfGuard.lines(root)
        val label = runCatching { applicationInfo.loadLabel(packageManager).toString() }.getOrDefault("Ma")
        if (SelfGuard.threatens(where, lines, label, resources.displayMetrics.heightPixels, ownDescription)) {
            turnBack("Ma stays in place. Free it from inside Ma, under Seal.")
        }
    }

    /** A timed lock whose day has come. Holding firm keeps it shut a little longer. */
    private fun ended(pkg: String): Boolean {
        val end = g.rules.endOf(pkg)
        val now = System.currentTimeMillis()
        return end in 1..now && now >= firmUntil
    }

    private fun freeEnded() {
        if (!::g.isInitialized) return
        g.scope.launch {
            if (g.rules.freeEnded(System.currentTimeMillis(), firmUntil) > 0) {
                main.post { foreground?.let(::evaluate) }
            }
        }
        // Long locks are checked again every few hours, so a far date is never missed.
        main.removeCallbacks(wake)
        val now = System.currentTimeMillis()
        val ends = g.rules.appEnds.value.values
        // An end held back by holding firm comes due when the hold lets go.
        val held = if (firmUntil > now && ends.any { it <= now }) listOf(firmUntil) else emptyList()
        val next = (ends.filter { it > now } + held).minOrNull() ?: return
        main.postDelayed(wake, (next - now + 1_000).coerceAtMost(6 * 3_600_000L))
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
            val hit = pkg in refusedPackages || g.rules.denied.value.any { d ->
                refuses(d, pkg, rawLabel) || d.key == label || (d.key.length >= 3 && d.key in label)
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
        runCatching { packageManager.packageInstaller.unregisterSessionCallback(sessions) }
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

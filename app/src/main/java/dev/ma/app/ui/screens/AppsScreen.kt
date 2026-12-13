package dev.ma.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import dev.ma.app.data.AppLock
import dev.ma.app.data.Settings
import dev.ma.app.security.PinSlot
import dev.ma.app.ui.components.AppPinDialog
import dev.ma.app.ui.components.Chip
import dev.ma.app.ui.components.PillButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.offset
import dev.ma.app.ui.components.QuietButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ma.app.apps.AppEntry
import dev.ma.app.apps.InstalledApps
import dev.ma.app.graph
import dev.ma.app.ui.components.QuietField
import dev.ma.app.ui.components.ScreenHeader
import dev.ma.app.ui.components.SealGate
import dev.ma.app.ui.components.Stone
import dev.ma.app.ui.components.untilText
import kotlinx.coroutines.launch

/** What a group of chosen apps can be given: one of the locks, or the veil. */
internal enum class Choice(val label: String, val line: String, val lock: AppLock?) {
    REST(AppLock.REST.label, AppLock.REST.line, AppLock.REST),
    KNOWN(AppLock.KNOWN.label, AppLock.KNOWN.line, AppLock.KNOWN),
    HIDDEN(AppLock.HIDDEN.label, AppLock.HIDDEN.line, AppLock.HIDDEN),
    CLOSED(AppLock.CLOSED.label, AppLock.CLOSED.line, AppLock.CLOSED),
    VEIL("Veiled", "Closed, and gone from every list in Ma. Not even the block screen names it.", null),
}

@Composable
fun AppsScreen(seal: SealGate, guardOn: Boolean, onOpenSetup: () -> Unit) {
    val g = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val installed by g.apps.list.collectAsStateWithLifecycle()
    val blocked by g.rules.blockedPackages.collectAsStateWithLifecycle()
    val locks by g.rules.appLocks.collectAsStateWithLifecycle()
    val ends by g.rules.appEnds.collectAsStateWithLifecycle()
    val veiled by g.rules.veiled.collectAsStateWithLifecycle()
    val settings by g.settings.flow.collectAsStateWithLifecycle(Settings())
    var query by rememberSaveable { mutableStateOf("") }
    // Apps chosen together. While any are chosen, a tap chooses instead of toggling.
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var pinFor by remember { mutableStateOf<Pair<PinSlot, () -> Unit>?>(null) }
    val choosing = chosen.isNotEmpty()

    LaunchedEffect(Unit) {
        g.rules.freeEnded(System.currentTimeMillis(), g.settings.current().firmUntil)
        g.apps.refresh()
    }
    BackHandler(enabled = choosing) { chosen = emptySet() }

    // Order is fixed when the screen opens, so rows do not jump under your finger.
    var order by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(installed != null) { if (installed != null && order == null) order = blocked }

    val shown = remember(installed, query, order, veiled) {
        val q = query.trim()
        installed.orEmpty()
            .filter { !g.rules.appVeiled(it.packageName) }
            .filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true) }
            .sortedWith(compareByDescending<AppEntry> { it.packageName in order.orEmpty() }.thenBy { it.label.lowercase() })
    }

    fun apply(choice: Choice, endsAt: Long) {
        val pkgs = chosen
        val labels = installed.orEmpty().filter { it.packageName in pkgs }.associate { it.packageName to it.label }
        val lock = choice.lock
        if (lock == null) {
            scope.launch { g.rules.veilApps(pkgs); chosen = emptySet() }
            return
        }
        val act = { scope.launch { g.rules.lockApps(labels, lock, endsAt); chosen = emptySet() }; Unit }
        val missing = when {
            lock == AppLock.KNOWN && !settings.knownPinSet -> PinSlot.KNOWN
            lock == AppLock.HIDDEN && !settings.hiddenPinSet -> PinSlot.HIDDEN
            else -> null
        }
        val go = { if (missing != null) pinFor = missing to act else act() }
        // A stricter lock is always free. Loosening one asks for the seal.
        // So is giving a lock an end, or an earlier one, than it had.
        val loosening = pkgs.any {
            val end = ends[it] ?: 0L
            it in blocked && ((locks[it] ?: AppLock.REST).ordinal > lock.ordinal || (endsAt > 0 && (end == 0L || endsAt < end)))
        }
        if (loosening) seal.guard(go) else go()
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = if (choosing) 500.dp else 0.dp),
        ) {
            item {
                val veiledApps = veiled[dev.ma.app.data.Veil.APP]?.size ?: 0
                ScreenHeader("Apps", "器", when {
                    blocked.isEmpty() && veiledApps == 0 -> "Choose what rests."
                    veiledApps == 0 -> "${blocked.size} resting."
                    else -> "${blocked.size} resting, $veiledApps veiled."
                })
                if (!guardOn) GuardNotice(onOpenSetup)
                QuietField(query, { query = it }, "Search apps")
                Spacer(Modifier.height(12.dp))
                if (installed == null) {
                    Text("Gathering your apps", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                } else if (shown.isEmpty()) {
                    Text(if (query.isBlank()) "No apps to show yet." else "Nothing by that name.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                }
            }
            items(shown, key = { it.packageName }) { app ->
                val pkg = app.packageName
                val on = pkg in blocked
                AppRow(
                    app, on, if (on) locks[pkg] ?: AppLock.REST else null, ends[pkg] ?: 0L, g.apps,
                    choosing = choosing, chosen = pkg in chosen,
                    onHold = { chosen = chosen + pkg },
                ) {
                    when {
                        choosing -> chosen = if (pkg in chosen) chosen - pkg else chosen + pkg
                        on -> seal.guard { scope.launch { g.rules.unblockApp(pkg) } }
                        else -> scope.launch { g.rules.blockApp(pkg, app.label) }
                    }
                }
            }
            item {
                Text(
                    "Tap an app to rest it. Hold one to choose several, then lock them with your PIN, " +
                        "with a PIN you do not know, or close them completely, for good or until a day you choose.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.padding(top = 16.dp),
                )
                Spacer(Modifier.height(32.dp))
            }
        }

        AnimatedVisibility(
            choosing, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            ChoosePanel(
                count = chosen.size,
                anyResting = chosen.any { it in blocked },
                sealed = settings.hasPin,
                onApply = ::apply,
                onFree = {
                    val pkgs = chosen.filter { it in blocked }
                    seal.guard { scope.launch { g.rules.unblockApps(pkgs); chosen = emptySet() } }
                },
                onCancel = { chosen = emptySet() },
            )
        }
    }

    pinFor?.let { (slot, then) ->
        AppPinDialog(g.vault, slot, onDone = { pinFor = null; then() }, onCancel = { pinFor = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChoosePanel(count: Int, anyResting: Boolean, sealed: Boolean, onApply: (Choice, Long) -> Unit, onFree: () -> Unit, onCancel: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var pick by remember { mutableStateOf(Choice.KNOWN) }
    var span by remember { mutableStateOf(Span.FOR_GOOD) }
    var date by remember { mutableStateOf<java.time.LocalDate?>(null) }
    var picking by remember { mutableStateOf(false) }
    val endsAt = if (pick == Choice.VEIL) 0L else span.endsAt(System.currentTimeMillis(), date)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.surfaceContainerHigh)
            .padding(20.dp)
    ) {
        Text("$count ${if (count == 1) "app" else "apps"} chosen", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice.entries.forEach { ch -> Chip(ch.label, pick == ch, { pick = ch }) }
        }
        Spacer(Modifier.height(12.dp))
        Text(pick.line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, minLines = 2)
        if (!sealed && pick != Choice.REST && pick != Choice.KNOWN) {
            Text("Set a seal too, or this can be undone here in a moment.",
                style = MaterialTheme.typography.bodySmall, color = c.tertiary, modifier = Modifier.padding(top = 4.dp))
        }
        if (pick != Choice.VEIL) {
            Spacer(Modifier.height(14.dp))
            Text("How long", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Span.entries.forEach { sp ->
                    val label = if (sp == Span.DATE && date != null) untilText(sp.endsAt(0, date)) else sp.label
                    Chip(label, span == sp, { if (sp == Span.DATE) picking = true else span = sp })
                }
            }
            Text(
                if (endsAt > 0) "Free again ${untilText(endsAt)}. Ending it sooner asks for the seal."
                else "Until you free them yourself.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        PillButton(
            when (pick) {
                Choice.REST -> "Rest them"
                Choice.KNOWN -> "Lock with my PIN"
                Choice.HIDDEN -> "Lock with an unknown PIN"
                Choice.CLOSED -> "Close them"
                Choice.VEIL -> "Veil them"
            },
            { onApply(pick, endsAt) }, Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (anyResting) QuietButton("Free them", onFree, color = c.onSurfaceVariant) else Spacer(Modifier)
            QuietButton("Cancel", onCancel, color = c.onSurfaceVariant)
        }
    }
    if (picking) {
        DayPicker(
            onPick = { d -> date = d; span = Span.DATE; picking = false },
            onCancel = { picking = false },
        )
    }
}

/** How long a lock lasts. A date means it ends as that day begins. */
internal enum class Span(val label: String, val days: Long) {
    FOR_GOOD("For good", 0), DAY("1 day", 1), WEEK("1 week", 7), TWO_WEEKS("2 weeks", 14), MONTH("1 month", 30), DATE("A date", -1);

    fun endsAt(now: Long, date: java.time.LocalDate?): Long = when {
        this == FOR_GOOD -> 0L
        this == DATE -> date?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: 0L
        else -> now + days * 86_400_000L
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(onPick: (java.time.LocalDate) -> Unit, onCancel: () -> Unit) {
    val tomorrow = java.time.LocalDate.now().plusDays(1)
    val utc = java.time.ZoneOffset.UTC
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = tomorrow.plusDays(6).atStartOfDay(utc).toInstant().toEpochMilli(),
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                !java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(utc).toLocalDate().isBefore(tomorrow)
            override fun isSelectableYear(year: Int) = year >= tomorrow.year
        },
    )
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onCancel,
        confirmButton = {
            QuietButton("Until this day", {
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate()) }
            })
        },
        dismissButton = { QuietButton("Cancel", onCancel, color = MaterialTheme.colorScheme.onSurfaceVariant) },
    ) {
        androidx.compose.material3.DatePicker(state, showModeToggle = false)
    }
}

@Composable
fun GuardNotice(onOpenSetup: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenSetup)
            .padding(vertical = 12.dp)
    ) {
        Text("The guard is asleep", style = MaterialTheme.typography.titleSmall, color = c.error)
        Text("Nothing is blocked until it is turned on. Tap to open setup.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
fun AppIcon(pkg: String, apps: InstalledApps, resting: Boolean = false, size: Int = 40) {
    val bitmap by produceState<ImageBitmap?>(apps.cachedIcon(pkg), pkg) { value = apps.icon(pkg) }
    Box(Modifier.size(size.dp)) {
        bitmap?.let {
            Image(
                it, contentDescription = null,
                colorFilter = if (resting) Grayscale else null,
                modifier = Modifier.fillMaxSize().alpha(if (resting) 0.55f else 1f),
            )
        }
    }
}

/** The quiet question before something disappears for good. */
@Composable
fun VeilAsk(onVeil: () -> Unit, onCancel: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceContainerHigh)
            .padding(16.dp)
    ) {
        Text("Veil it?", style = MaterialTheme.typography.titleSmall)
        Text(
            "It will be blocked and vanish from every list in Ma. Only a sealed fingerprint of it is kept, " +
                "never its name. To undo it, you would type its name in Seal.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
        Row(Modifier.offset(x = (-10).dp)) {
            QuietButton("Veil it", onVeil)
            QuietButton("Not now", onCancel, color = c.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppEntry,
    on: Boolean,
    lock: AppLock?,
    endsAt: Long,
    apps: InstalledApps,
    choosing: Boolean,
    chosen: Boolean,
    onHold: () -> Unit,
    onTap: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (chosen) Modifier.background(c.surfaceContainerHigh) else Modifier)
            .combinedClickable(role = if (choosing) Role.Checkbox else Role.Switch, onLongClick = onHold, onClick = onTap)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.packageName, apps, resting = on)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (lock != null) {
                val how = when (lock) {
                    AppLock.REST -> "resting"
                    AppLock.KNOWN -> "locked with my PIN"
                    AppLock.HIDDEN -> "locked with an unknown PIN"
                    AppLock.CLOSED -> "closed"
                }
                Text(
                    if (endsAt > 0) "$how until ${untilText(endsAt)}" else how,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (lock == AppLock.CLOSED) c.tertiary else c.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (choosing) ChosenMark(chosen) else Stone(on)
    }
}

/** A small square, so choosing never looks like resting. */
@Composable
private fun ChosenMark(on: Boolean) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(5.dp))
            .then(if (on) Modifier.background(c.primary) else Modifier.border(1.5.dp, c.outline, RoundedCornerShape(5.dp))),
        contentAlignment = Alignment.Center,
    ) {
        if (on) {
            val ink = c.onPrimary
            Canvas(Modifier.size(12.dp)) {
                val w = size.width
                val tick = Path().apply { moveTo(w * 0.1f, w * 0.52f); lineTo(w * 0.4f, w * 0.8f); lineTo(w * 0.92f, w * 0.22f) }
                drawPath(tick, ink, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

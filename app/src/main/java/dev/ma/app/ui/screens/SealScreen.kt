package dev.ma.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import dev.ma.app.data.PinMode
import dev.ma.app.security.PinSlot
import dev.ma.app.ui.components.AppPinDialog
import dev.ma.app.data.Settings
import dev.ma.app.data.SettingsStore
import dev.ma.app.data.ThemeMode
import dev.ma.app.graph
import dev.ma.app.ui.components.Hairline
import dev.ma.app.ui.components.OutlineButton
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.PinEntry
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.components.ScreenHeader
import dev.ma.app.ui.components.SealGate
import dev.ma.app.ui.components.SealMark
import dev.ma.app.ui.components.QuietField
import dev.ma.app.ui.components.SectionLabel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ma.app.ui.components.Stone
import dev.ma.app.ui.components.StoneRow
import dev.ma.app.ui.theme.Mono
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface SealStage {
    data object Overview : SealStage
    data object OwnFirst : SealStage
    data class OwnConfirm(val first: String) : SealStage
    data object HiddenIntro : SealStage
    data class HiddenShow(val pin: String) : SealStage
}

@Composable
fun SealScreen(seal: SealGate, settings: Settings, onOpenSetup: () -> Unit) {
    var stage by remember { mutableStateOf<SealStage>(SealStage.Overview) }
    val g = LocalContext.current.graph
    val scope = rememberCoroutineScope()

    BackHandler(enabled = stage != SealStage.Overview) { stage = SealStage.Overview }

    AnimatedContent(
        targetState = stage,
        transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
        label = "seal",
    ) { s ->
        when (s) {
            SealStage.Overview -> Overview(seal, settings, onOpenSetup,
                onOwn = { stage = SealStage.OwnFirst },
                onHidden = { stage = SealStage.HiddenIntro })

            SealStage.OwnFirst -> Centered {
                PinEntry("Choose a PIN", "Four to eight digits.", onSubmit = { stage = SealStage.OwnConfirm(it) }, submitLabel = "Next")
                QuietButton("Never mind", { stage = SealStage.Overview }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            is SealStage.OwnConfirm -> {
                var msg by remember { mutableStateOf<String?>("Once more, to be sure.") }
                Centered {
                    PinEntry("Again", msg, submitLabel = "Seal", onSubmit = { second ->
                        if (second == s.first) {
                            scope.launch { g.vault.setPin(second, PinMode.CUSTOM); stage = SealStage.Overview }
                        } else msg = "Those were different. Try once more."
                    })
                    QuietButton("Start over", { stage = SealStage.OwnFirst }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SealStage.HiddenIntro -> Centered {
                SealMark(size = 56.dp)
                Spacer(Modifier.height(28.dp))
                Text("A hidden seal", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ma draws eight random digits. Only a salted hash is kept, so not even Ma can tell you " +
                        "the number later. See it once to hand to someone you trust, or seal without looking.\n\n" +
                        "If it is lost, ask for the key on this screen. It arrives after ${settings.keyDelayHours} hours.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(32.dp))
                PillButton("Show it once", { stage = SealStage.HiddenShow(g.vault.generateHidden()) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlineButton("Seal without looking", {
                    scope.launch {
                        g.vault.setPin(g.vault.generateHidden(), PinMode.HIDDEN)
                        g.vault.closeSession()
                        stage = SealStage.Overview
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                QuietButton("Never mind", { stage = SealStage.Overview }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            is SealStage.HiddenShow -> Centered {
                Text("Pass it on", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                Text("This is the only time it appears.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(36.dp))
                Text(s.pin.chunked(4).joinToString("  "), fontFamily = Mono, fontSize = 34.sp, letterSpacing = 4.sp)
                Spacer(Modifier.height(40.dp))
                PillButton("It has been passed on", {
                    scope.launch {
                        g.vault.setPin(s.pin, PinMode.HIDDEN)
                        g.vault.closeSession()
                        stage = SealStage.Overview
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                QuietButton("Never mind", { stage = SealStage.Overview }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun Overview(
    seal: SealGate,
    settings: Settings,
    onOpenSetup: () -> Unit,
    onOwn: () -> Unit,
    onHidden: () -> Unit,
) {
    val g = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(settings.keyRequestedAt) {
        while (settings.keyRequestedAt > 0) { now = System.currentTimeMillis(); delay(30_000) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        ScreenHeader("Seal", "印", if (settings.hasPin) "Your word, kept." else "Nothing is sealed yet.")

        if (!settings.hasPin) {
            Text(
                "Without a seal, anything can be undone in a moment. A seal asks for a PIN before " +
                    "a door is opened again.",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            PillButton("Write my own PIN", onOwn, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlineButton("Seal with a hidden PIN", onHidden, Modifier.fillMaxWidth())
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SealMark(size = 40.dp)
                Spacer(Modifier.padding(start = 16.dp))
                Column {
                    Text(if (settings.pinMode == PinMode.HIDDEN) "Sealed with a hidden PIN" else "Sealed with your PIN",
                        style = MaterialTheme.typography.titleMedium)
                    Text("Opening anything asks for it first.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.offset(x = (-10).dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                QuietButton("Change PIN", { seal.guard(onOwn) })
                QuietButton("Hidden PIN", { seal.guard(onHidden) })
                QuietButton("Remove seal", { seal.guard { scope.launch { g.vault.removePin() } } }, color = c.onSurfaceVariant)
            }

            SectionLabel("Lost the PIN")
            val readyAt = settings.keyReadyAt
            when {
                settings.keyRequestedAt == 0L -> {
                    Text(
                        "Ask for the key. It arrives after ${settings.keyDelayHours} hours and opens the seal. " +
                            "You can cancel any time before then.",
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    QuietButton("Ask for the key", { scope.launch { g.vault.requestKey() } }, Modifier.offset(x = (-10).dp))
                }
                now < readyAt -> {
                    val left = (readyAt - now) / 60_000
                    Text("The key arrives in ${left / 60} h ${left % 60} min.", style = MaterialTheme.typography.bodyLarge)
                    QuietButton("Cancel the request", { scope.launch { g.vault.cancelKey() } }, Modifier.offset(x = (-10).dp), color = c.onSurfaceVariant)
                }
                else -> {
                    Text("The key has arrived.", style = MaterialTheme.typography.bodyLarge)
                    QuietButton("Open the seal", { if (settings.firm()) seal.guard {} else scope.launch { g.vault.useKey() } }, Modifier.offset(x = (-10).dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Waiting time", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            Row {
                listOf(6, 24, 72).forEach { h ->
                    Choice("$h h", settings.keyDelayHours == h) {
                        // Shortening the wait is itself sealed; lengthening it is free.
                        if (h >= settings.keyDelayHours) scope.launch { g.vault.setKeyDelay(h) }
                        else seal.guard { scope.launch { g.vault.setKeyDelay(h) } }
                    }
                }
            }
        }

        HoldFirm(settings)

        SectionLabel("App locks")
        Text(
            "Two more PINs, each for apps you lock with it. They open only those apps, never Ma itself.",
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
        )
        var pinFor by remember { mutableStateOf<PinSlot?>(null) }
        LockLine(
            "My PIN",
            if (settings.knownPinSet) "Set. Apps locked with it open when you enter it." else "Not set yet.",
            if (settings.knownPinSet) "Change" else "Set",
        ) { if (settings.knownPinSet) seal.guard { pinFor = PinSlot.KNOWN } else pinFor = PinSlot.KNOWN }
        LockLine(
            "Unknown PIN",
            if (settings.hiddenPinSet) "Drawn. Only whoever holds it can open those apps." else "Not drawn yet.",
            if (settings.hiddenPinSet) "Draw anew" else "Draw",
        ) { if (settings.hiddenPinSet) seal.guard { pinFor = PinSlot.HIDDEN } else pinFor = PinSlot.HIDDEN }
        pinFor?.let { slot -> AppPinDialog(g.vault, slot, onDone = { pinFor = null }, onCancel = { pinFor = null }) }

        SectionLabel("Appearance")
        Row {
            Choice("System", settings.themeMode == ThemeMode.SYSTEM) { scope.launch { g.settings.edit { it[SettingsStore.THEME] = ThemeMode.SYSTEM.name } } }
            Choice("Washi", settings.themeMode == ThemeMode.LIGHT) { scope.launch { g.settings.edit { it[SettingsStore.THEME] = ThemeMode.LIGHT.name } } }
            Choice("Sumi", settings.themeMode == ThemeMode.DARK) { scope.launch { g.settings.edit { it[SettingsStore.THEME] = ThemeMode.DARK.name } } }
        }

        SectionLabel("Guard")
        StoneRow(
            "Close side doors",
            "Also refuse the encrypted DNS services a browser could use to slip past the shield.",
            settings.blockDnsBypass,
            onToggle = {
                val next = !settings.blockDnsBypass
                val apply = { scope.launch { g.settings.edit { it[SettingsStore.BLOCK_BYPASS] = next } }; Unit }
                if (next) apply() else seal.guard(apply)
            },
        )
        KeepInPlace(seal, settings)
        QuietButton("Open the setup checklist", onOpenSetup, Modifier.offset(x = (-10).dp))

        val veiledCount by g.rules.veiledCount.collectAsStateWithLifecycle()
        if (veiledCount > 0) {
            SectionLabel("Veiled  $veiledCount")
            Text(
                "Veiled things are kept only as sealed fingerprints, so they cannot be listed. " +
                    "To lift one, type its name or address exactly.",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
            )
            var lift by remember { mutableStateOf("") }
            var liftNote by remember { mutableStateOf<String?>(null) }
            Row(verticalAlignment = Alignment.Bottom) {
                QuietField(lift, { lift = it; liftNote = null }, "Name or address", Modifier.weight(1f))
                QuietButton("Lift", {
                    val typed = lift.trim()
                    if (typed.length >= 2) seal.guard {
                        scope.launch {
                            g.apps.refresh()
                            val pkgs = g.apps.list.value.orEmpty().filter { it.label.equals(typed, ignoreCase = true) }.map { it.packageName }
                            val n = g.rules.lift(typed, pkgs)
                            liftNote = if (n > 0) "Lifted." else "Nothing veiled by that name."
                            if (n > 0) lift = ""
                        }
                    }
                })
            }
            liftNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)) }
        }

        Hairline(Modifier.padding(top = 28.dp, bottom = 20.dp))
        Text("間  ma", style = MaterialTheme.typography.titleLarge)
        Text(
            "The pause between things. The rest between two notes, the space between two stones.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Set in Zen Old Mincho and Zen Kaku Gothic New by Yoshimichi Ohira, and JetBrains Mono. " +
                "All under the SIL Open Font License. Everything stays on this phone.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant.copy(alpha = 0.8f),
        )
        Spacer(Modifier.height(40.dp))
    }
}

/**
 * A promise with a clock on it. For the hardest hours: until it ends nothing opens,
 * no PIN works, no rule loosens, not even with the seal. It can be lengthened, never cut short.
 */
@Composable
private fun HoldFirm(settings: Settings) {
    val g = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(settings.firmUntil) {
        while (true) { now = System.currentTimeMillis(); delay(30_000) }
    }
    val firm = settings.firmUntil > now
    var asking by remember { mutableStateOf<Long?>(null) }

    SectionLabel("Hold firm")
    if (firm) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SealMark(size = 40.dp, char = "堅")
            Spacer(Modifier.padding(start = 16.dp))
            Column {
                Text("Holding firm until ${dev.ma.app.ui.components.firmText(settings.firmUntil)}", style = MaterialTheme.typography.titleMedium)
                val left = (settings.firmUntil - now) / 60_000
                Text(if (left >= 60) "${left / 60} h ${left % 60} min to go." else "$left min to go.",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Lengthen it", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
    } else {
        Text(
            "For the hardest hours. Until the time is up, nothing in Ma opens or loosens: no PIN, no pause, " +
                "not even the seal. It cannot be ended early.",
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
        )
    }
    val from = if (firm) settings.firmUntil else now
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(Modifier.offset(x = (-10).dp)) {
        listOf(1 to "1 h", 3 to "3 h", 8 to "8 h", 24 to "1 day", 72 to "3 days").forEach { (h, label) ->
            QuietButton(if (firm) "+$label" else label, { asking = from + h * 3_600_000L })
        }
    }
    asking?.let { until ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceContainerHigh)
                .padding(16.dp)
        ) {
            Text("Hold firm until ${dev.ma.app.ui.components.firmText(until)}?", style = MaterialTheme.typography.titleSmall)
            Text("Every app, site and install stays shut until then. There is no way to end it sooner.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Row(Modifier.offset(x = (-10).dp)) {
                QuietButton("Hold firm", { scope.launch { g.vault.holdFirm(until) }; asking = null })
                QuietButton("Not now", { asking = null }, color = c.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LockLine(title: String, detail: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        QuietButton(action, onAction)
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
        Stone(selected, size = 14.dp)
        QuietButton(label, onClick, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Ma keeps itself in place: it cannot be uninstalled, stopped or cleared, and its guard
 * cannot be switched off. Turning it on is free. Turning it off asks for the seal.
 */
@Composable
private fun KeepInPlace(seal: SealGate, settings: Settings) {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var admin by remember { mutableStateOf(dev.ma.app.guard.SelfGuard.isAdmin(context)) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) {
        admin = dev.ma.app.guard.SelfGuard.isAdmin(context)
        scope.launch { g.settings.edit { it[SettingsStore.SELF_GUARD] = true } }
    }
    StoneRow(
        "Keep Ma in place",
        "Ma cannot be uninstalled, stopped or cleared, and its guard cannot be switched off. " +
            "Turning this off asks for the seal.",
        settings.selfGuard,
        onToggle = {
            if (!settings.selfGuard) {
                if (settings.hasPin) runCatching { ask.launch(dev.ma.app.guard.SelfGuard.askIntent(context)) }
            } else {
                seal.guard {
                    scope.launch {
                        g.settings.edit { it[SettingsStore.SELF_GUARD] = false }
                        dev.ma.app.guard.SelfGuard.release(context)
                        admin = false
                    }
                }
            }
        },
    )
    when {
        !settings.selfGuard && !settings.hasPin -> Text(
            "Set a seal first. Without one, this could be turned off in a moment.",
            style = MaterialTheme.typography.bodySmall, color = c.tertiary,
        )
        !settings.selfGuard -> Text(
            "Give Ma its autostart and battery settings first: while this is on, Ma's own settings page stays closed.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
        !admin -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Android's uninstall lock is off, so only the guard keeps Ma in place.",
                style = MaterialTheme.typography.bodySmall, color = c.tertiary, modifier = Modifier.weight(1f))
            QuietButton("Turn it on", { runCatching { ask.launch(dev.ma.app.guard.SelfGuard.askIntent(context)) } })
        }
        else -> Text("Held in place, by Android and by the guard.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

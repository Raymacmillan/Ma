package dev.ma.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.ma.app.security.PinSlot
import dev.ma.app.security.PinVault
import dev.ma.app.ui.theme.Mono
import kotlinx.coroutines.launch

private sealed interface PinStep {
    data object First : PinStep
    data class Confirm(val first: String) : PinStep
    data object HeldIntro : PinStep
    data class HeldShow(val pin: String) : PinStep
}

/**
 * Sets one of the two app PINs, full screen.
 * [PinSlot.KNOWN]: the person writes a PIN they will remember.
 * [PinSlot.HIDDEN]: Ma draws one; it is shown once to pass on, or never shown at all.
 */
@Composable
fun AppPinDialog(vault: PinVault, slot: PinSlot, onDone: () -> Unit, onCancel: () -> Unit) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp), contentAlignment = Alignment.Center) {
                AppPinSetup(vault, slot, onDone, onCancel)
            }
        }
    }
}

@Composable
fun AppPinSetup(vault: PinVault, slot: PinSlot, onDone: () -> Unit, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var step by remember { mutableStateOf(if (slot == PinSlot.HIDDEN) PinStep.HeldIntro else PinStep.First) }
    BackHandler(onBack = onCancel)

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        when (val s = step) {
            PinStep.First -> {
                PinEntry("A PIN for your apps", "Four to eight digits. It opens only apps locked with My PIN, never Ma itself.",
                    onSubmit = { step = PinStep.Confirm(it) }, submitLabel = "Next")
                QuietButton("Never mind", onCancel, color = c.onSurfaceVariant)
            }
            is PinStep.Confirm -> {
                var msg by remember { mutableStateOf<String?>("Once more, to be sure.") }
                PinEntry("Again", msg, submitLabel = "Keep it", onSubmit = { second ->
                    if (second == s.first) scope.launch { vault.setAppPin(PinSlot.KNOWN, second); onDone() }
                    else msg = "Those were different. Try once more."
                })
                QuietButton("Start over", { step = PinStep.First }, color = c.onSurfaceVariant)
            }
            PinStep.HeldIntro -> {
                SealMark(size = 56.dp, char = "預")
                Spacer(Modifier.height(28.dp))
                Text("An unknown PIN", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ma draws eight random digits for these apps. Only a sealed hash is kept, so it can never be shown again. " +
                        "See it once and hand it to someone you trust, or lock without looking and let no one hold it.",
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(32.dp))
                PillButton("Show it once", { step = PinStep.HeldShow(vault.generateHidden()) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlineButton("Lock without looking", {
                    scope.launch { vault.setAppPin(PinSlot.HIDDEN, vault.generateHidden()); onDone() }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                QuietButton("Never mind", onCancel, color = c.onSurfaceVariant)
            }
            is PinStep.HeldShow -> {
                Text("Pass it on", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                Text("This is the only time it appears.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                Spacer(Modifier.height(36.dp))
                Text(s.pin.chunked(4).joinToString("  "), fontFamily = Mono, fontSize = 34.sp, letterSpacing = 4.sp)
                Spacer(Modifier.height(40.dp))
                PillButton("It has been passed on", {
                    scope.launch { vault.setAppPin(PinSlot.HIDDEN, s.pin); onDone() }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                QuietButton("Never mind", onCancel, color = c.onSurfaceVariant)
            }
        }
    }
}

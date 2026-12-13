package dev.ma.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.ma.app.security.PinVault
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Enter digits, then submit. Used for setting, confirming and checking a PIN. */
@Composable
fun PinEntry(
    title: String,
    message: String?,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    submitLabel: String = "Enter",
    minLength: Int = 4,
    maxLength: Int = 8,
) {
    var pin by remember { mutableStateOf("") }
    Column(
        modifier.widthIn(max = 380.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            message ?: " ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            minLines = 2,
        )
        Spacer(Modifier.height(24.dp))
        PinDots(pin.length)
        Spacer(Modifier.height(28.dp))
        Keypad(
            onDigit = { if (pin.length < maxLength) pin += it },
            onBack = { pin = pin.dropLast(1) },
        )
        Spacer(Modifier.height(24.dp))
        PillButton(submitLabel, enabled = pin.length >= minLength, onClick = {
            val p = pin
            pin = ""
            onSubmit(p)
        })
    }
}

/** Checks the PIN against the vault, with calm wording for mistakes and pauses. */
@Composable
fun SealPrompt(
    vault: PinVault,
    onOpened: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Enter the seal",
    slot: dev.ma.app.security.PinSlot = dev.ma.app.security.PinSlot.SEAL,
    hint: String? = null,
) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf(hint) }
    var busy by remember { mutableStateOf(false) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PinEntry(
            title = title,
            message = if (busy) "Listening" else message,
            onSubmit = { pin ->
                if (!busy) {
                    busy = true
                    scope.launch {
                        when (val r = vault.verify(slot, pin)) {
                            PinVault.Check.Ok -> onOpened()
                            is PinVault.Check.Wrong ->
                                message = if (r.triesLeft > 0) "Not quite. ${r.triesLeft} more before a pause." else "Not quite."
                            is PinVault.Check.Resting ->
                                message = "Resting until ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(r.until))}."
                        }
                        busy = false
                    }
                }
            },
        )
        Spacer(Modifier.height(8.dp))
        QuietButton("Not now", onCancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Holds an action until the seal is opened, if there is a seal at all.
 * While holding firm, nothing passes, seal or not.
 */
class SealGate(
    private val vault: PinVault,
    private val firmUntil: () -> Long = { 0L },
    private val hasPin: () -> Boolean,
) {
    var pending by mutableStateOf<(() -> Unit)?>(null)
        private set
    var refusedUntil by mutableStateOf(0L)
        private set

    fun guard(action: () -> Unit) {
        val firm = firmUntil()
        when {
            firm > System.currentTimeMillis() -> refusedUntil = firm
            !hasPin() || vault.sessionOpen() -> action()
            else -> pending = action
        }
    }

    fun opened() {
        val a = pending
        pending = null
        a?.invoke()
    }

    fun dismiss() { pending = null; refusedUntil = 0L }

    @Composable
    fun Host() {
        if (pending == null && refusedUntil == 0L) return
        Dialog(onDismissRequest = ::dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
                    if (refusedUntil > 0L) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SealMark(size = 56.dp, char = "堅")
                            Spacer(Modifier.height(28.dp))
                            Text("Holding firm", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Until ${firmText(refusedUntil)}, nothing can be opened or loosened. You asked for this, " +
                                    "in a clearer hour. It will pass.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            Spacer(Modifier.height(28.dp))
                            PillButton("Keep it", ::dismiss)
                        }
                    } else {
                        SealPrompt(vault, onOpened = ::opened, onCancel = ::dismiss)
                    }
                }
            }
        }
    }
}

/** "18:40" today, or "Thu 18:40" on another day. */
fun firmText(until: Long): String {
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(until))
    val today = java.util.Calendar.getInstance()
    val then = java.util.Calendar.getInstance().apply { timeInMillis = until }
    val sameDay = today.get(java.util.Calendar.YEAR) == then.get(java.util.Calendar.YEAR) &&
        today.get(java.util.Calendar.DAY_OF_YEAR) == then.get(java.util.Calendar.DAY_OF_YEAR)
    return if (sameDay) time else java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(Date(until)) + " " + time
}

/** When a timed lock ends: "18:40" today, "Thu 18:40" this week, "20 Dec" further on. */
fun untilText(at: Long, now: Long = System.currentTimeMillis()): String {
    val zone = java.time.ZoneId.systemDefault()
    val then = java.time.Instant.ofEpochMilli(at).atZone(zone)
    val days = java.time.temporal.ChronoUnit.DAYS.between(java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), then.toLocalDate())
    val locale = java.util.Locale.getDefault()
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
    return when {
        days <= 0 -> time
        then.hour == 0 && then.minute == 0 -> then.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", locale))
        days < 7 -> then.format(java.time.format.DateTimeFormatter.ofPattern("EEE", locale)) + " " + time
        else -> then.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", locale))
    }
}

@Composable
fun VerticalGap(height: Int) = Spacer(Modifier.height(height.dp))


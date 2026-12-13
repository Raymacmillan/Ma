package dev.ma.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ma.app.content.Verse
import dev.ma.app.data.AppLock
import dev.ma.app.guard.Block
import dev.ma.app.security.PinSlot
import dev.ma.app.security.PinVault
import dev.ma.app.ui.components.OutlineButton
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.components.SealMark
import dev.ma.app.ui.components.SealPrompt
import dev.ma.app.ui.theme.Mincho
import kotlinx.coroutines.delay

private enum class Stage { Rest, Seal, Minutes }

/** Without a PIN, the way through is simply to wait. Long enough to change your mind. */
private const val PAUSE_SECONDS = 20

@Composable
fun BlockScreen(
    block: Block,
    verse: Verse,
    hasPin: Boolean,
    vault: PinVault,
    knownPinSet: Boolean = false,
    hiddenPinSet: Boolean = false,
    firmUntil: Long = 0L,
    onLeave: () -> Unit,
    onAllow: (Int) -> Unit,
    onBreathe: () -> Unit = {},
) {
    var stage by remember(block) { mutableStateOf(Stage.Rest) }
    val c = MaterialTheme.colorScheme
    // Which way through this block has, if any.
    val firm = firmUntil > System.currentTimeMillis()
    val way = if (firm) Way.None else wayThrough(block, hasPin, knownPinSet, hiddenPinSet)

    Box(Modifier.fillMaxSize().background(c.background).safeDrawingPadding().padding(horizontal = 28.dp)) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(220)) },
            label = "block",
        ) { s ->
            when (s) {
                Stage.Rest -> Rest(block, verse, way, if (firm) firmUntil else 0L, onLeave, onBreathe,
                    onSeal = {
                        stage = when (way) {
                            Way.Seal -> if (vault.sessionOpen()) Stage.Minutes else Stage.Seal
                            Way.Known, Way.Held -> Stage.Seal
                            else -> Stage.Minutes
                        }
                    })
                Stage.Seal -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when (way) {
                        Way.Known -> SealPrompt(vault, onOpened = { stage = Stage.Minutes }, onCancel = { stage = Stage.Rest },
                            title = "Your PIN", slot = PinSlot.KNOWN)
                        Way.Held -> SealPrompt(vault, onOpened = { stage = Stage.Minutes }, onCancel = { stage = Stage.Rest },
                            title = "The unknown PIN", slot = PinSlot.HIDDEN, hint = "Ask the one who holds it.")
                        else -> SealPrompt(vault, onOpened = { stage = Stage.Minutes }, onCancel = { stage = Stage.Rest })
                    }
                }
                Stage.Minutes -> Minutes(block, onAllow, onBack = { stage = Stage.Rest })
            }
        }
    }
}

/** The ways past a block screen. [None] means there is no way through from here at all. */
private enum class Way { Pause, Seal, Known, Held, None }

private fun wayThrough(block: Block, hasPin: Boolean, knownPinSet: Boolean, hiddenPinSet: Boolean): Way = when {
    block is Block.Veiled -> Way.None
    block is Block.App && block.lock == AppLock.CLOSED -> Way.None
    // A held PIN that was never set falls back to closed, never to open.
    block is Block.App && block.lock == AppLock.HIDDEN -> if (hiddenPinSet) Way.Held else Way.None
    block is Block.App && block.lock == AppLock.KNOWN && knownPinSet -> Way.Known
    hasPin -> Way.Seal
    else -> Way.Pause
}

@Composable
private fun Rest(block: Block, verse: Verse, way: Way, firmUntil: Long, onLeave: () -> Unit, onBreathe: () -> Unit, onSeal: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val (title, line) = when (block) {
        is Block.App -> when (block.lock) {
            AppLock.CLOSED -> "${block.label} is closed." to "No PIN opens it. You decided it stays shut."
            AppLock.HIDDEN -> "${block.label} is held." to "Its PIN is with someone else, or with no one."
            else -> "${block.label} is resting." to "You chose this in a clearer moment."
        }
        is Block.Site -> "${block.rule} is closed." to "This door stays shut for now."
        is Block.Install -> "${block.label} stays outside." to "You decided this one does not come in."
        is Block.Veiled -> "Not here." to "You chose to keep this out of sight. It stays that way."
    }
    var wait by remember(block) { mutableIntStateOf(PAUSE_SECONDS) }
    if (way == Way.Pause) {
        LaunchedEffect(block) {
            while (wait > 0) { delay(1_000); wait-- }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.Start,
        ) {
            Spacer(Modifier.height(56.dp))
            SealMark(size = 48.dp)
            Spacer(Modifier.height(40.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = c.onBackground)
            Spacer(Modifier.height(8.dp))
            Text(line, style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
            if (block is Block.App && block.endsAt > 0L) {
                Spacer(Modifier.height(6.dp))
                Text("Free again ${dev.ma.app.ui.components.untilText(block.endsAt)}.",
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
            if (firmUntil > 0L) {
                Spacer(Modifier.height(6.dp))
                Text("Holding firm until ${dev.ma.app.ui.components.firmText(firmUntil)}.",
                    style = MaterialTheme.typography.bodyMedium, color = c.tertiary)
            }

            Spacer(Modifier.height(48.dp))
            Box(Modifier.width(32.dp).height(1.dp).background(c.outline))
            Spacer(Modifier.height(28.dp))
            Text(verse.original, fontFamily = Mincho, fontSize = 22.sp, lineHeight = 36.sp, color = c.onBackground)
            verse.translation?.let {
                Spacer(Modifier.height(14.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            Text(verse.author, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant.copy(alpha = 0.8f))
            Spacer(Modifier.height(32.dp))
        }

        Column(Modifier.fillMaxWidth().padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PillButton("Go home", onLeave, Modifier.fillMaxWidth().widthIn(max = 420.dp))
            Spacer(Modifier.height(6.dp))
            when {
                way == Way.None -> QuietButton("Breathe through the urge", onBreathe, color = c.onSurfaceVariant)
                way == Way.Seal -> QuietButton("Open with the seal", onSeal, color = c.onSurfaceVariant)
                way == Way.Known -> QuietButton("Open with my PIN", onSeal, color = c.onSurfaceVariant)
                way == Way.Held -> QuietButton("Open with the unknown PIN", onSeal, color = c.onSurfaceVariant)
                wait > 0 -> Text(
                    "You may go in after a pause: $wait",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 10.dp),
                    textAlign = TextAlign.Center,
                )
                else -> QuietButton("Go in anyway", onSeal, color = c.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Minutes(block: Block, onAllow: (Int) -> Unit, onBack: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("For how long?", style = MaterialTheme.typography.headlineSmall, color = c.onBackground)
        Spacer(Modifier.height(8.dp))
        Text(
            if (block is Block.Install) "Installs stay open for this long." else "It will rest again after.",
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(5, 15, 30).forEach { m -> OutlineButton("$m min", { onAllow(m) }) }
        }
        Spacer(Modifier.height(24.dp))
        QuietButton("Never mind", onBack, color = c.onSurfaceVariant)
    }
}

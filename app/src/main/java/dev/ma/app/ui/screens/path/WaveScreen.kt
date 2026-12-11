package dev.ma.app.ui.screens.path

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path as GPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ma.app.graph
import dev.ma.app.path.EventType
import dev.ma.app.path.Habit
import dev.ma.app.path.Path
import dev.ma.app.ui.components.Chip
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.theme.Mincho
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private const val IN_MS = 4_000
private const val OUT_MS = 6_000

/**
 * Urge surfing, from mindfulness-based relapse prevention. An urge is a wave: it rises,
 * crests and falls, usually within minutes. You do not fight it or obey it, you watch it.
 * A slow breath (in four, out six) gives the eyes something to follow.
 */
@Composable
fun WaveScreen(habit: Habit?, habits: List<Habit>, nav: PathNav) {
    val g = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val started = remember { System.currentTimeMillis() }
    var elapsed by remember { mutableLongStateOf(0L) }
    var passed by remember { mutableStateOf(false) }
    var halt by remember { mutableIntStateOf(0) }
    var target by remember { mutableStateOf(habit ?: habits.singleOrNull()) }

    LaunchedEffect(Unit) {
        while (true) { elapsed = System.currentTimeMillis() - started; delay(250) }
    }

    val t = rememberInfiniteTransition(label = "breath")
    val breath by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes {
            durationMillis = IN_MS + OUT_MS
            0f at 0
            1f at IN_MS
            0f at IN_MS + OUT_MS
        }),
        label = "breath",
    )
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Restart), label = "sea")
    val inhaling = ((elapsed % (IN_MS + OUT_MS)) < IN_MS)

    val back = { nav.stage = habit?.let { PathStage.Detail(it.id) } ?: PathStage.Overview }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        BackRow(habit?.name ?: "Path", back)
        Spacer(Modifier.height(12.dp))

        if (!passed) {
            Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) {
                val ink = c.primary
                val faint = c.outline
                Canvas(Modifier.size(240.dp)) {
                    val r = size.minDimension / 2
                    drawCircle(faint, radius = r, style = Stroke(1.dp.toPx()))
                    drawCircle(ink.copy(alpha = 0.08f + 0.10f * breath), radius = r * (0.35f + 0.6f * breath))
                    drawCircle(ink, radius = r * (0.35f + 0.6f * breath), style = Stroke(1.5.dp.toPx()))
                }
                Text(if (inhaling) "in" else "out", fontFamily = Mincho, fontSize = 22.sp, color = c.onBackground)
            }
            Sea(phase)
            Spacer(Modifier.height(24.dp))
            val m = elapsed / 60_000
            val s = (elapsed / 1000) % 60
            Text("%d:%02d".format(m, s), fontFamily = Mincho, fontSize = 28.sp, color = c.onBackground,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Text(guidance(elapsed), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

            val words = (habit ?: target)?.why.orEmpty()
            if (words.isNotBlank()) {
                Spacer(Modifier.height(24.dp))
                Text("“$words”", fontFamily = Mincho, style = MaterialTheme.typography.bodyLarge,
                    color = c.onSurface, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }

            Spacer(Modifier.height(32.dp))
            PillButton("It has passed", { passed = true }, Modifier.fillMaxWidth())
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QuietButton("It is too strong. I need someone", { nav.stage = PathStage.Help }, color = c.onSurfaceVariant)
            }
        } else {
            Spacer(Modifier.height(48.dp))
            Text("You rode it.", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(10.dp))
            Text("One more wave that came and went without taking you. Each one makes the next a little smaller.",
                style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)

            if (habit == null && habits.size > 1) {
                Spacer(Modifier.height(24.dp))
                Text("Which path was it on?", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    habits.forEach { h -> Chip(h.name, target?.id == h.id, { target = h }) }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text("What was underneath? Optional", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Path.HUNGRY to "Hungry", Path.ANGRY to "Angry", Path.LONELY to "Lonely", Path.TIRED to "Tired").forEach { (bit, label) ->
                    Chip(label, halt and bit != 0, { halt = halt xor bit })
                }
            }
            Spacer(Modifier.height(32.dp))
            PillButton("Back to the day", {
                val h = target
                if (h != null) scope.launch { g.path.log(h, EventType.URGE, halt = halt) }
                back()
            }, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(40.dp))
    }
}

private fun guidance(ms: Long): String = when {
    ms < 60_000 -> "Notice it. Where in the body do you feel it?"
    ms < 4 * 60_000 -> "It is rising. You do not have to do anything about it. Only watch."
    ms < 10 * 60_000 -> "Waves crest and then fall. Most urges pass within fifteen to thirty minutes."
    ms < 20 * 60_000 -> "Still here. So are you. Let it be as big as it is."
    else -> "Long waves are still waves. When you are ready, stand up and change the room."
}

/** A line of sea, drawn like a single brushstroke. */
@Composable
private fun Sea(phase: Float) {
    val ink = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    Canvas(Modifier.fillMaxWidth().widthIn(max = 420.dp).height(28.dp)) {
        val p = GPath()
        val w = size.width
        val mid = size.height / 2
        var x = 0f
        p.moveTo(0f, mid)
        while (x <= w) {
            val y = mid + sin((x / w) * 4 * PI + phase * 2 * PI).toFloat() * mid * 0.6f
            p.lineTo(x, y)
            x += 4f
        }
        drawPath(p, ink, style = Stroke(1.2.dp.toPx()))
    }
}

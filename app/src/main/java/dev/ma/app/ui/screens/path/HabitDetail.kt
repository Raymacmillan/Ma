package dev.ma.app.ui.screens.path

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ma.app.graph
import dev.ma.app.path.EventType
import dev.ma.app.path.Habit
import dev.ma.app.path.HabitEvent
import dev.ma.app.path.Milestone
import dev.ma.app.path.Milestones
import dev.ma.app.path.Path
import dev.ma.app.path.PathAlarm
import dev.ma.app.ui.components.Chip
import dev.ma.app.ui.components.MedalSeal
import dev.ma.app.ui.components.OutlineButton
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.QuietArea
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.components.SectionLabel
import dev.ma.app.ui.components.StatusDot
import dev.ma.app.ui.components.metalColor
import dev.ma.app.ui.theme.Mincho
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitDetail(h: Habit, now: Long, nav: PathNav) {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val events by remember(h.id) { g.path.events(h.id) }.collectAsStateWithLifecycle(emptyList())
    val days = h.runDays(now)
    val next = Milestones.next(days)
    val safety = h.stay
    var note by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        BackRow { nav.stage = PathStage.Overview }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Top) {
            Text(h.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text(h.sign, fontFamily = Mincho, fontSize = 52.sp, color = c.onBackground.copy(alpha = 0.10f))
        }

        // The count. Big, unhurried, the heart of the screen.
        Spacer(Modifier.height(8.dp))
        if (days > 0) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$days", fontFamily = Mincho, fontSize = 88.sp, lineHeight = 92.sp, color = c.onBackground)
                Spacer(Modifier.width(12.dp))
                Text(dayWord(days), style = MaterialTheme.typography.titleLarge, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp))
            }
            Text("and ${hoursText(h.runMs(now) % Habit.DAY)}, ${sinceText(h.runStart)}",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        } else {
            Text(hoursText(h.runMs(now)), fontFamily = Mincho, fontSize = 52.sp, lineHeight = 64.sp, color = c.onBackground)
            Text(
                if (h.beginnings > 0) "A fresh start. The days you kept before are still yours."
                else "The first day is the hardest. Every hour of it counts.",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
            )
        }
        if (next != null) {
            Spacer(Modifier.height(20.dp))
            ThreadToSeal(h, now, next)
        }

        Spacer(Modifier.height(28.dp))
        PillButton("Ride an urge", { nav.stage = PathStage.Wave(h.id) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        val kept = Path.checkedInToday(events, now)
        if (kept) {
            Text("Today is kept.", style = MaterialTheme.typography.labelLarge, color = c.secondary,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp))
        } else {
            OutlineButton("I keep today", { scope.launch { g.path.log(h, EventType.CHECKIN) } }, Modifier.fillMaxWidth())
        }
        if (safety) {
            Spacer(Modifier.height(10.dp))
            OutlineButton("Reach someone", { nav.stage = PathStage.Help }, Modifier.fillMaxWidth())
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QuietButton("Record a hard day", {
                    scope.launch { g.path.log(h, EventType.HARD_DAY) }
                    note = "Noted. Having the thoughts is not failing. You are still here, and that counts."
                }, color = c.onSurfaceVariant)
            }
        }
        note?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = c.secondary, modifier = Modifier.padding(top = 8.dp))
        }

        // Seals, earned by the longest run ever. A slip never takes one back.
        val best = (h.bestMs(now) / Habit.DAY).toInt()
        val shown = Milestones.all.filter { it.days <= 365 || it.days <= best + 365 }
        SectionLabel("Seals  ${Milestones.reached(best).size}")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            shown.forEach { m ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(60.dp)) {
                    MedalSeal(m, earned = m.days <= best, size = 50.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(if (m.days < 365) "${m.days} ${dayWord(m.days)}" else "${m.days / 365} yr", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant,
                        textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }

        SectionLabel("Twelve weeks")
        Calendar(h, events, now)

        SectionLabel("So far")
        Row(Modifier.fillMaxWidth()) {
            Stat("longest", "${(h.bestMs(now) / Habit.DAY)}", Modifier.weight(1f))
            Stat("days kept", "${h.totalKeptMs(now) / Habit.DAY}", Modifier.weight(1f))
            Stat("urges ridden", "${events.count { it.eventType == EventType.URGE }}", Modifier.weight(1f))
            Stat("fresh starts", "${h.beginnings}", Modifier.weight(1f))
        }
        if (h.dailyCost > 0) {
            Spacer(Modifier.height(16.dp))
            val saved = h.dailyCost * h.totalKeptMs(now) / Habit.DAY
            Text("${NumberFormat.getNumberInstance().apply { maximumFractionDigits = 0 }.format(saved)} kept in your pocket.",
                style = MaterialTheme.typography.bodyLarge)
        }
        Patterns(events)

        SectionLabel("Why this matters")
        SavedArea(h.why, "In your own words. Ma shows them when it is hard.") { text -> scope.launch { g.path.edit(h.id) { it.copy(why = text) } } }

        SectionLabel("When it gets hard")
        SavedArea(h.plan, "If I feel the pull at night, then I put the phone in another room and make tea.") {
            text -> scope.launch { g.path.edit(h.id) { it.copy(plan = text) } }
        }
        Text("A plan in the form \"if this, then that\" is far more likely to hold than a resolution.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

        Spacer(Modifier.height(32.dp))
        Column(Modifier.offset(x = (-10).dp)) {
            QuietButton(if (safety) "Start the count again" else "I slipped. Begin again", { nav.stage = PathStage.Again(h.id) },
                color = c.onSurfaceVariant)
            if (!removing) {
                QuietButton("Remove this path", { removing = true }, color = c.onSurfaceVariant.copy(alpha = 0.7f))
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Remove it and its history?", style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp))
                    QuietButton("Remove", {
                        scope.launch { g.path.remove(h); PathAlarm.schedule(context) }
                        nav.stage = PathStage.Overview
                    }, color = c.error)
                    QuietButton("Keep", { removing = false })
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun SavedArea(initial: String, placeholder: String, save: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    LaunchedEffect(text) {
        if (text != initial) { delay(700); save(text) }
    }
    QuietArea(text, { text = it }, placeholder)
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, fontFamily = Mincho, fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What tends to come before an urge or a slip, from the HALT check. Patterns, not judgments. */
@Composable
private fun Patterns(events: List<HabitEvent>) {
    val tagged = events.filter { it.halt != 0 }
    if (tagged.size < 2) return
    val names = listOf(Path.HUNGRY to "hungry", Path.ANGRY to "angry", Path.LONELY to "lonely", Path.TIRED to "tired")
    val counts = names.map { (bit, n) -> n to tagged.count { it.halt and bit != 0 } }.filter { it.second > 0 }
        .sortedByDescending { it.second }
    if (counts.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    Text(
        "Hard moments often come when you are " + counts.joinToString(", ") { "${it.first} (${it.second})" } + ".",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Eighty four days as small stones: ink for a day kept, an open ring for a fresh start. */
@Composable
private fun Calendar(h: Habit, events: List<HabitEvent>, now: Long) {
    val c = MaterialTheme.colorScheme
    val lapseDays = events.filter { it.eventType == EventType.LAPSE }.map { Path.dayKey(it.at) }.toSet()
    val from = Path.dayKey(if (h.since > 0) h.since else h.createdAt)
    val today = Path.dayKey(now)
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (row in 0 until 6) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (col in 0 until 14) {
                    val back = 83 - (row * 14 + col)
                    val ms = now - back * Habit.DAY
                    val key = Path.dayKey(ms)
                    val dot = Modifier.size(12.dp).clip(CircleShape)
                    Box(
                        when {
                            key < from -> dot.background(c.outlineVariant.copy(alpha = 0.5f))
                            key in lapseDays -> dot.border(1.2.dp, c.onSurfaceVariant, CircleShape)
                            key == today -> dot.border(1.5.dp, c.primary, CircleShape)
                            else -> dot.background(c.primary)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun BeginAgain(h: Habit, now: Long, nav: PathNav) {
    val g = LocalContext.current.graph
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var halt by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    val safety = h.stay

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        BackRow(h.name) { nav.stage = PathStage.Detail(h.id) }
        Spacer(Modifier.height(28.dp))
        Text("七転び八起き", fontFamily = Mincho, fontSize = 26.sp, color = c.onBackground)
        Text("Fall seven times, rise eight.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))
        Text("A slip is a moment, not a verdict.", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        val kept = h.totalKeptMs(now) / Habit.DAY
        Text(
            "The days you kept are still yours: $kept of them. Your seals stay, and so does your longest run. " +
                "Only this count starts again, and it starts now.",
            style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
        )
        if (safety) {
            Spacer(Modifier.height(16.dp))
            Text(
                "If you have hurt yourself, please tell a doctor or someone you trust today. You deserve care, not blame.",
                style = MaterialTheme.typography.bodyLarge, color = c.onSurface,
            )
            QuietButton("Reach someone now", { nav.stage = PathStage.Help }, Modifier.offset(x = (-10).dp))
        }

        SectionLabel("What was happening? Only for you")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Path.HUNGRY to "Hungry", Path.ANGRY to "Angry", Path.LONELY to "Lonely", Path.TIRED to "Tired").forEach { (bit, label) ->
                Chip(label, halt and bit != 0, { halt = halt xor bit })
            }
        }
        Spacer(Modifier.height(14.dp))
        QuietArea(note, { note = it }, "Where were you, what came just before? Knowing is how the next one goes differently.")
        Spacer(Modifier.height(28.dp))
        PillButton("Begin again", {
            scope.launch {
                g.path.beginAgain(h, note, halt)
                PathAlarm.schedule(context)
                nav.stage = PathStage.Detail(h.id)
            }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            QuietButton("Not now. I am still going", { nav.stage = PathStage.Detail(h.id) }, color = c.onSurfaceVariant)
        }
        Spacer(Modifier.height(40.dp))
    }
}

/**
 * The reward. A seal is pressed onto the page: it lands a little large, settles with a
 * small tap you can feel, and stays. Then a line, and the count. Nothing loud.
 */
@Composable
fun Celebration(h: Habit, m: Milestone, onKeep: () -> Unit) {
    Dialog(onDismissRequest = onKeep, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CelebrationContent(h, m, onKeep)
    }
}

@Composable
fun CelebrationContent(h: Habit, m: Milestone, onKeep: () -> Unit, settled: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scale = remember { Animatable(if (settled) 1f else 1.6f) }
    val alpha = remember { Animatable(if (settled) 1f else 0f) }
    val words = remember { Animatable(if (settled) 1f else 0f) }
    LaunchedEffect(m) {
        if (settled) return@LaunchedEffect
        delay(350)
        launch { alpha.animateTo(1f, tween(260)) }
        scale.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        delay(250)
        words.animateTo(1f, tween(700))
    }
    run {
        Surface(Modifier.fillMaxSize(), color = c.background) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.scale(scale.value).alpha(alpha.value).rotate(-6f)) {
                    MedalSeal(m, earned = true, size = 148.dp)
                }
                Spacer(Modifier.height(44.dp))
                Column(Modifier.alpha(words.value), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("A ${m.metal.label} seal  ${m.metal.kanji}", style = MaterialTheme.typography.labelMedium,
                        color = metalColor(m.metal))
                    Spacer(Modifier.height(10.dp))
                    Text(m.title, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    Text(m.line, style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 340.dp))
                    if (h.why.isNotBlank()) {
                        Spacer(Modifier.height(24.dp))
                        Text("“${h.why}”", style = MaterialTheme.typography.bodyMedium, fontFamily = Mincho,
                            color = c.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 4,
                            modifier = Modifier.widthIn(max = 320.dp))
                    }
                    Spacer(Modifier.height(48.dp))
                    PillButton("Keep it", onKeep, Modifier.widthIn(min = 200.dp))
                }
            }
        }
    }
}

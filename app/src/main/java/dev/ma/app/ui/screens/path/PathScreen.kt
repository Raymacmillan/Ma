package dev.ma.app.ui.screens.path

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ma.app.data.Settings
import dev.ma.app.data.SettingsStore
import dev.ma.app.graph
import dev.ma.app.path.Habit
import dev.ma.app.path.Milestones
import dev.ma.app.path.PathAlarm
import dev.ma.app.path.Record
import dev.ma.app.ui.components.Hairline
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.components.ScreenHeader
import dev.ma.app.ui.components.SectionLabel
import dev.ma.app.ui.components.StoneRow
import dev.ma.app.ui.components.metalColor
import dev.ma.app.ui.theme.Mincho
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface PathStage {
    data object Overview : PathStage
    data object New : PathStage
    data class Detail(val id: Long) : PathStage
    data class Again(val id: Long) : PathStage
    data class Wave(val id: Long?) : PathStage
    data object Help : PathStage
}

/** Where the Path tab is. Lives above the tab so a notification or the block screen can point into it. */
class PathNav {
    var stage by mutableStateOf<PathStage>(PathStage.Overview)
}

@Composable
fun rememberNow(periodMs: Long = 30_000): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { delay(periodMs); value = System.currentTimeMillis() }
    }
    return now
}

@Composable
fun PathScreen(nav: PathNav, settings: Settings) {
    val g = LocalContext.current.graph
    val habits by g.path.habits.collectAsStateWithLifecycle()
    val now = rememberNow()

    BackHandler(enabled = nav.stage != PathStage.Overview) {
        nav.stage = when (val s = nav.stage) {
            is PathStage.Again -> PathStage.Detail(s.id)
            else -> PathStage.Overview
        }
    }

    AnimatedContent(
        targetState = nav.stage,
        transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(200)) },
        label = "path",
    ) { s ->
        val find = { id: Long -> habits?.firstOrNull { it.id == id } }
        when (s) {
            PathStage.Overview -> Overview(habits, now, settings, nav)
            PathStage.New -> NewPath(nav, settings)
            is PathStage.Detail -> find(s.id)?.let { HabitDetail(it, now, nav) } ?: Overview(habits, now, settings, nav)
            is PathStage.Again -> find(s.id)?.let { BeginAgain(it, now, nav) } ?: Overview(habits, now, settings, nav)
            is PathStage.Wave -> WaveScreen(s.id?.let(find), habits.orEmpty(), nav)
            PathStage.Help -> HelpScreen(nav)
        }
    }

    // A seal reached and not yet received: it is given here, with a little ceremony.
    val due = habits.orEmpty().firstNotNullOfOrNull { h ->
        Milestones.uncelebrated(h.runDays(now), h.celebratedDays)?.let { h to it }
    }
    if (due != null) {
        val scope = rememberCoroutineScope()
        Celebration(due.first, due.second) { scope.launch { g.path.celebrated(due.first, due.second.days) } }
    }
}

@Composable
private fun Overview(habits: List<Habit>?, now: Long, settings: Settings, nav: PathNav) {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme

    fun setReminder(on: Boolean, minute: Int = settings.reminderMinute) = scope.launch {
        g.settings.edit { it[SettingsStore.REMINDER_ON] = on; it[SettingsStore.REMINDER_MINUTE] = minute }
        PathAlarm.schedule(context)
    }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> setReminder(ok) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        ScreenHeader("Path", "道", "One day at a time.")

        val list = habits.orEmpty()
        if (habits != null && list.isEmpty()) {
            Text(
                "Name what you are walking away from. Ma counts the days, gives you a seal at every " +
                    "milestone, and stays gentle when a day goes wrong.",
                style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Nothing here leaves the phone. Name it anything you like.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(24.dp))
        }
        list.forEach { h ->
            HabitCard(h, now) { nav.stage = PathStage.Detail(h.id) }
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(8.dp))
        PillButton(if (list.isEmpty()) "Begin a path" else "Begin another path", { nav.stage = PathStage.New }, Modifier.fillMaxWidth())
        if (list.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QuietButton("An urge, right now", { nav.stage = PathStage.Wave(list.singleOrNull()?.id) })
            }

            SectionLabel("Evening check-in")
            StoneRow(
                "A quiet note each evening",
                "It never names what you are tracking.",
                settings.reminderOn,
                onToggle = {
                    when {
                        settings.reminderOn -> setReminder(false)
                        Build.VERSION.SDK_INT >= 33 -> askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else -> setReminder(true)
                    }
                },
            )
            if (settings.reminderOn) {
                Row(Modifier.offset(x = (-10).dp)) {
                    listOf(20, 21, 22).forEach { h ->
                        val sel = settings.reminderMinute == h * 60
                        QuietButton("$h:00", { setReminder(true, h * 60) }, color = if (sel) c.onSurface else c.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                }
            }
        }

        Hairline(Modifier.padding(top = 28.dp, bottom = 12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { nav.stage = PathStage.Help }
                .padding(vertical = 12.dp)
        ) {
            Text("If it is dark right now", style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            Text("Your plan, your people, and someone to call. One tap.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun HabitCard(h: Habit, now: Long, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val days = h.runDays(now)
    val next = Milestones.next(days)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceContainerHigh)
            .clickable(onClick = onOpen)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(h.sign, fontFamily = Mincho, fontSize = 28.sp, color = c.onSurface.copy(alpha = 0.35f))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(h.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sinceText(h.runStart), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (days > 0) "$days" else hoursText(h.runMs(now)), fontFamily = Mincho,
                    fontSize = if (days > 0) 34.sp else 20.sp, color = c.onSurface)
                Text(if (days > 0) dayWord(days) else "so far", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
        }
        if (next != null) {
            Spacer(Modifier.height(16.dp))
            ThreadToSeal(h, now, next)
        }
        val g = LocalContext.current.graph
        val events by remember(h.id) { g.path.events(h.id) }.collectAsStateWithLifecycle(emptyList())
        val record = remember(events, now / 60_000) { Record.of(h, events, now) }
        Spacer(Modifier.height(16.dp))
        WeekStrip(record)
    }
}

/** A thin line toward the next seal, in that seal's metal. */
@Composable
fun ThreadToSeal(h: Habit, now: Long, next: dev.ma.app.path.Milestone) {
    val c = MaterialTheme.colorScheme
    val prev = Milestones.reached(h.runDays(now)).lastOrNull()?.days ?: 0
    val span = (next.days - prev) * Habit.DAY
    val done = (h.runMs(now) - prev * Habit.DAY).toFloat() / span
    Box(Modifier.fillMaxWidth().height(2.dp).background(c.outlineVariant)) {
        Box(Modifier.fillMaxWidth(done.coerceIn(0.01f, 1f)).height(2.dp).background(metalColor(next.metal)))
    }
    Spacer(Modifier.height(8.dp))
    val leftMs = next.days * Habit.DAY - h.runMs(now)
    val left = if (leftMs >= Habit.DAY) "${leftMs / Habit.DAY} ${dayWord((leftMs / Habit.DAY).toInt())}" else hoursText(leftMs)
    Text("$left to the ${next.metal.label} seal, ${next.title.lowercase()}",
        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
}

fun dayWord(n: Int) = if (n == 1) "day" else "days"

fun hoursText(ms: Long): String {
    val m = ms / 60_000
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}

fun sinceText(ms: Long): String =
    "since " + java.text.SimpleDateFormat("d MMMM", java.util.Locale.getDefault()).format(java.util.Date(ms))

@Composable
fun BackRow(label: String = "Path", onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).offset(x = (-10).dp), horizontalArrangement = Arrangement.Start) {
        QuietButton("←  $label", onBack, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

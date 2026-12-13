package dev.ma.app.ui.screens.path

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ma.app.path.DayMark
import dev.ma.app.path.Record
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.theme.Mincho
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The colours of a day: ink for kept, an empty ring for not kept, vermilion for a fresh start. */
private data class DayLook(val fill: Color, val ring: Color, val text: Color)

@Composable
private fun lookOf(mark: DayMark, picked: Boolean = false): DayLook {
    val c = MaterialTheme.colorScheme
    val look = when (mark) {
        DayMark.KEPT -> DayLook(c.primary, Color.Transparent, c.onPrimary)
        DayMark.MISSED -> DayLook(Color.Transparent, c.onSurfaceVariant.copy(alpha = 0.45f), c.onSurfaceVariant)
        DayMark.SLIP -> DayLook(c.tertiary.copy(alpha = 0.16f), c.tertiary.copy(alpha = 0.7f), c.tertiary)
        DayMark.OPEN -> DayLook(Color.Transparent, c.primary, c.primary)
        DayMark.OUTSIDE -> DayLook(Color.Transparent, Color.Transparent, c.onSurfaceVariant.copy(alpha = 0.35f))
    }
    return if (picked) look.copy(ring = c.onSurface) else look
}

@Composable
fun DayDot(mark: DayMark, size: Dp, modifier: Modifier = Modifier) {
    val l = lookOf(mark)
    val ring = if (mark == DayMark.OUTSIDE) MaterialTheme.colorScheme.outlineVariant else l.ring
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(l.fill)
            .border(if (mark == DayMark.OPEN) 1.5.dp else 1.dp, ring, CircleShape)
    )
}

/** This week at a glance, for a path's card. */
@Composable
fun WeekStrip(record: Record) {
    val c = MaterialTheme.colorScheme
    val week = record.week()
    Row(verticalAlignment = Alignment.CenterVertically) {
        week.forEach { d ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(26.dp)) {
                Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant.copy(alpha = 0.8f))
                Spacer(Modifier.height(4.dp))
                DayDot(record.mark(d), 12.dp)
            }
        }
        Spacer(Modifier.weight(1f))
        val kept = week.count { record.mark(it) == DayMark.KEPT }
        val gone = week.count { !it.isAfter(record.today) && !it.isBefore(record.first) }
        Text("$kept of $gone kept", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
    }
}

/** The numbers that answer "how am I really doing". */
@Composable
fun RecordStats(record: Record) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth()) {
        Figure("${record.streak}", "in a row", Modifier.weight(1f))
        Figure("${record.bestStreak}", "best run", Modifier.weight(1f))
        Figure("${record.keptCount}", "kept", Modifier.weight(1f))
        Figure("${record.missedCount}", "not kept", Modifier.weight(1f))
    }
    val (kept, total) = record.rate(30)
    if (total > 0) {
        Spacer(Modifier.height(16.dp))
        val share = kept.toFloat() / total
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.outlineVariant)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0.005f, 1f)).height(2.dp).background(c.primary))
        }
        Spacer(Modifier.height(8.dp))
        val days = if (total >= 30) "the last 30 days" else "the last $total ${dayWord(total)}"
        Text("$kept of $days kept, ${(share * 100).toInt()}%.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, fontFamily = Mincho, fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A month of days, each one marked. Tap a day to mark it kept or take the mark away,
 * for the evenings when marking it was forgotten. Days to come cannot be marked.
 */
@Composable
fun MonthRecord(record: Record, onSet: (LocalDate, Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    val thisMonth = YearMonth.from(record.today)
    val firstMonth = YearMonth.from(record.first)
    var month by remember(record.first) { mutableStateOf(thisMonth) }
    var picked by remember { mutableStateOf<LocalDate?>(null) }

    Row(Modifier.fillMaxWidth().offset(x = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)), fontFamily = Mincho, fontSize = 20.sp,
            color = c.onSurface, modifier = Modifier.weight(1f).offset(x = (-10).dp))
        val canBack = month.isAfter(firstMonth)
        val canOn = month.isBefore(thisMonth)
        QuietButton("←", { if (canBack) { month = month.minusMonths(1); picked = null } },
            color = if (canBack) c.onSurface else c.outlineVariant)
        QuietButton("→", { if (canOn) { month = month.plusMonths(1); picked = null } },
            color = if (canOn) c.onSurface else c.outlineVariant)
    }
    Spacer(Modifier.height(8.dp))

    val week = record.week(locale)
    Row(Modifier.fillMaxWidth()) {
        week.forEach { d ->
            Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(6.dp))

    val firstDay = month.atDay(1)
    var lead = 0
    while (week[lead].dayOfWeek != firstDay.dayOfWeek) lead++
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    cells.chunked(7).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                val d = row.getOrNull(i)
                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                    if (d != null) {
                        val mark = record.mark(d)
                        val l = lookOf(mark, picked = d == picked)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(l.fill)
                                .border(if (mark == DayMark.OPEN || d == picked) 1.5.dp else 1.dp, l.ring, CircleShape)
                                .clickable(enabled = mark != DayMark.OUTSIDE) { picked = if (picked == d) null else d },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelMedium, color = l.text)
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    val p = picked
    if (p == null) {
        Legend()
    } else {
        val mark = record.mark(p)
        val name = p.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))
        val state = when (mark) {
            DayMark.KEPT -> "kept"
            DayMark.MISSED -> "not kept"
            DayMark.SLIP -> "you began again"
            DayMark.OPEN -> "not marked yet"
            DayMark.OUTSIDE -> ""
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$name, $state.", style = MaterialTheme.typography.bodySmall, color = c.onSurface, modifier = Modifier.weight(1f))
            when (mark) {
                DayMark.KEPT -> QuietButton("Unmark", { onSet(p, false); picked = null }, color = c.onSurfaceVariant)
                DayMark.MISSED, DayMark.OPEN -> QuietButton("Mark kept", { onSet(p, true); picked = null })
                else -> Unit
            }
        }
    }
}

@Composable
private fun Legend() {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(DayMark.KEPT to "kept", DayMark.MISSED to "not kept", DayMark.SLIP to "began again").forEach { (m, label) ->
            DayDot(m, 10.dp)
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp))
        }
    }
    Text("Tap a day to see it, or to mark one you forgot.", style = MaterialTheme.typography.labelSmall,
        color = c.onSurfaceVariant.copy(alpha = 0.8f), modifier = Modifier.padding(top = 4.dp))
}

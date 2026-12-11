package dev.ma.app.ui.screens.path

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ma.app.data.SettingsStore
import dev.ma.app.graph
import dev.ma.app.data.Settings
import dev.ma.app.path.PathMode
import dev.ma.app.path.Signs
import dev.ma.app.ui.components.Chip
import dev.ma.app.path.PathAlarm
import dev.ma.app.shield.ShieldVpnService
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.QuietArea
import dev.ma.app.ui.components.QuietField
import dev.ma.app.ui.components.SectionLabel
import dev.ma.app.ui.components.Stone
import dev.ma.app.ui.components.StoneRow
import dev.ma.app.ui.screens.rememberShieldWaker
import dev.ma.app.ui.theme.Mincho
import kotlinx.coroutines.launch

/**
 * Beginning a path. Ma never asks what it is about: no list of addictions, nothing a
 * passer-by could read. The person names it in their own words, gives it a sign from
 * nature, and chooses only how the count should behave.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewPath(nav: PathNav, settings: Settings) {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val wakeShield = rememberShieldWaker()
    val shieldRunning by ShieldVpnService.running.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf("") }
    var sign by remember { mutableStateOf(Signs.all.first()) }
    var mode by remember { mutableStateOf(PathMode.LEAVE) }
    var already by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var why by remember { mutableStateOf("") }
    var quietWeb by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        BackRow { nav.stage = PathStage.Overview }
        Spacer(Modifier.height(16.dp))
        Text("Begin a path", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Name what you are leaving in words only you understand. A line of poetry, a place, a secret key. " +
                "Ma never asks what it is, and never shows it.",
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
        )

        SectionLabel("Its name")
        QuietField(name, { name = it.take(40) }, "Clear morning")
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Signs.names.forEach { n -> Chip(n, name == n, { name = if (name == n) "" else n }) }
        }

        SectionLabel("Its sign")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Signs.all.forEach { k ->
                val sel = sign == k
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .then(if (sel) Modifier.background(c.surfaceContainerHigh).border(1.dp, c.primary, CircleShape) else Modifier)
                        .clickable { sign = k },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(k, fontFamily = Mincho, fontSize = 22.sp, color = c.onSurface.copy(alpha = if (sel) 0.9f else 0.4f))
                }
            }
        }

        SectionLabel("How it counts")
        ModeRow("Days away from it", "A slip begins the count again. Seals and days kept are never taken back.",
            mode == PathMode.LEAVE) { mode = PathMode.LEAVE }
        ModeRow("Days I stay", "For a weight you carry. Hard days are noted, never reset, and help is one tap away.",
            mode == PathMode.STAY) { mode = PathMode.STAY }
        if (mode == PathMode.STAY) {
            Text(
                "Ma is a companion, not care. If the weight is heavy, please also tell a doctor or someone you trust.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
        }

        SectionLabel("Already for")
        Row(verticalAlignment = Alignment.Bottom) {
            QuietField(already, { s -> already = s.filter(Char::isDigit).take(4) }, "0", Modifier.width(96.dp),
                keyboardType = KeyboardType.Number)
            Spacer(Modifier.width(12.dp))
            Text("days", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        }

        if (mode == PathMode.LEAVE) {
            SectionLabel("What it took from you a day")
            QuietField(cost, { s -> cost = s.filter { it.isDigit() || it == '.' || it == ',' }.take(8) }, "Money, optional",
                keyboardType = KeyboardType.Decimal)
        }

        SectionLabel("Why")
        QuietArea(why, { why = it }, "Why this matters to you. Ma shows these words back when it is hard.")

        if (!settings.adultFilter) {
            Spacer(Modifier.height(12.dp))
            StoneRow(
                "Also quiet the web",
                "Closes every unsafe place on the web, in every app. None is ever named.",
                quietWeb, onToggle = { quietWeb = !quietWeb },
            )
        }

        Spacer(Modifier.height(28.dp))
        PillButton("Begin", {
            scope.launch {
                val id = g.path.begin(name, sign, mode, already.toIntOrNull() ?: 0,
                    if (mode == PathMode.LEAVE) cost.replace(',', '.').toDoubleOrNull() ?: 0.0 else 0.0, why)
                if (quietWeb) {
                    g.settings.edit { it[SettingsStore.ADULT_FILTER] = true }
                    if (!shieldRunning) wakeShield()
                }
                PathAlarm.schedule(context)
                nav.stage = PathStage.Detail(id)
            }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun ModeRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (selected) Modifier.background(c.surfaceContainerHigh) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Stone(selected, size = 16.dp)
    }
}

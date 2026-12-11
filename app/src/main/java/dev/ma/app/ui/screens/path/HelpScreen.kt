package dev.ma.app.ui.screens.path

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ma.app.graph
import dev.ma.app.path.Contact
import dev.ma.app.path.PlanPart
import dev.ma.app.path.SafetyStore
import dev.ma.app.ui.components.OutlineButton
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.QuietArea
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.components.QuietField
import dev.ma.app.ui.components.ScreenHeader
import dev.ma.app.ui.components.SectionLabel
import dev.ma.app.ui.theme.Mono
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * For the darkest moments. Help that needs no thinking comes first; the plan the
 * person wrote on a calmer day comes after.
 */
@Composable
fun HelpScreen(nav: PathNav) {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val plan by g.safety.flow.collectAsStateWithLifecycle(initialValue = null)

    fun dial(number: String) = runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.filter { it.isDigit() || it == '+' })))
    }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        BackRow { nav.stage = PathStage.Overview }
        ScreenHeader("Help", "灯", "You do not have to carry this alone.")

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHigh).padding(20.dp)
        ) {
            Text("If you might act on it soon", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("Call emergency services now, or go to the nearest hospital. You deserve help tonight.",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            PillButton("Call 112", { dial("112") }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text("112 reaches emergency services from almost any mobile phone, in most countries.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            OutlineButton("Find a free crisis line near you", { open("https://findahelpline.com") }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text("Free, confidential lines in over 130 countries, by phone, text or chat.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }

        Spacer(Modifier.height(8.dp))
        QuietButton("Breathe with the wave first", { nav.stage = PathStage.Wave(null) }, Modifier.offset(x = (-10).dp))

        val p = plan ?: return@Column
        People(p.people, ::dial) { list -> scope.launch { g.safety.setPeople(list) } }

        SectionLabel("My plan")
        Text(
            "Written on a calmer day, for a harder one. Read it from the top and move down until something helps.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
        PlanPart.entries.forEach { part ->
            Spacer(Modifier.height(20.dp))
            Text(part.title, style = MaterialTheme.typography.titleSmall)
            Text(part.prompt, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            PlanArea(SafetyStore.text(p, part)) { scope.launch { g.safety.set(part, it) } }
        }
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun People(people: List<Contact>, dial: (String) -> Unit, save: (List<Contact>) -> Unit) {
    val c = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    SectionLabel("My people")
    if (people.isEmpty()) {
        Text("Two or three people you could call, even at night. Ask them first if you can.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
    people.forEach { p ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.bodyLarge)
                Text(p.number, fontFamily = Mono, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            QuietButton("Remove", { save(people - p) }, color = c.onSurfaceVariant.copy(alpha = 0.7f))
            QuietButton("Call", { dial(p.number) })
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        QuietField(name, { name = it }, "Name", Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        QuietField(number, { number = it }, "Number", Modifier.weight(1f), mono = true, keyboardType = KeyboardType.Phone)
        Spacer(Modifier.width(4.dp))
        QuietButton("Add", {
            if (name.isNotBlank() && number.any(Char::isDigit)) {
                save(people + Contact(name.trim(), number.trim()))
                name = ""; number = ""
            }
        })
    }
}

@Composable
private fun PlanArea(initial: String, save: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    LaunchedEffect(text) { if (text != initial) { delay(700); save(text) } }
    QuietArea(text, { text = it }, "")
}

package dev.ma.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ma.app.graph
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.components.QuietField
import dev.ma.app.ui.components.ScreenHeader
import dev.ma.app.ui.components.SealGate
import dev.ma.app.ui.components.SectionLabel
import dev.ma.app.ui.theme.Mono
import kotlinx.coroutines.launch

@Composable
fun InstallsScreen(seal: SealGate, guardOn: Boolean, onOpenSetup: () -> Unit) {
    val g = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val denied by g.rules.denied.collectAsStateWithLifecycle()
    val installed by g.apps.list.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { if (installed == null) g.apps.refresh() }

    val suggestions = remember(name, installed, denied) {
        val q = name.trim()
        if (q.length < 2) emptyList()
        else installed.orEmpty()
            .filter { it.label.contains(q, ignoreCase = true) && denied.none { d -> d.packageName == it.packageName } }
            .filter { !g.rules.appVeiled(it.packageName) }
            .take(4)
    }

    fun keepOut(label: String, pkg: String?) = scope.launch {
        g.rules.deny(label, pkg)
        name = ""
    }

    fun keepOutQuietly() = scope.launch {
        val typed = name.trim()
        val pkg = installed.orEmpty().firstOrNull { it.label.equals(typed, ignoreCase = true) }?.packageName
        if (g.rules.veilInstall(typed, pkg)) name = ""
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp)) {
        item {
            ScreenHeader("Installs", "関", "Keep some things outside.")
            if (!guardOn) GuardNotice(onOpenSetup)
            Text(
                "When a store or the installer shows one of these names, Ma steps in. " +
                    "If one slips through anyway, Ma asks Android to remove it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                QuietField(name, { name = it }, "An app's name, like TikTok", Modifier.weight(1f),
                    onAction = { if (name.trim().length >= 2) keepOut(name, null) })
                Spacer(Modifier.width(8.dp))
                QuietButton("Keep out", { if (name.trim().length >= 2) keepOut(name, null) })
            }
            if (name.trim().length >= 2) {
                QuietButton("Keep out quietly: veiled, never listed", { keepOutQuietly() },
                    Modifier.offset(x = (-10).dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (suggestions.isNotEmpty()) {
                SectionLabel("Installed now")
                suggestions.forEach { app ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { keepOut(app.label, app.packageName) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app.packageName, g.apps, size = 32)
                        Spacer(Modifier.width(14.dp))
                        Text(app.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("keep out", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    "It stays installed for now. Uninstall it yourself, and it will not come back.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (denied.isNotEmpty()) SectionLabel("Kept outside  ${denied.size}")
        }
        items(denied, key = { it.key }) { d ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    d.packageName?.let {
                        Text(it, fontFamily = Mono, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                QuietButton("Let in", { seal.guard { scope.launch { g.rules.allow(d.key) } } },
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

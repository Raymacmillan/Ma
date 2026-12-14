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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import coil3.compose.AsyncImage
import dev.ma.app.apps.StoreApp
import dev.ma.app.apps.StoreSearch
import dev.ma.app.ui.components.PillButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha

@Composable
fun InstallsScreen(
    seal: SealGate,
    guardOn: Boolean,
    /** Results to show at once, for previews. */
    preview: Pair<String, List<StoreApp>>? = null,
    onOpenSetup: () -> Unit,
) {
    val g = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val denied by g.rules.denied.collectAsStateWithLifecycle()
    val installed by g.apps.list.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(preview?.first ?: "") }
    val store = remember { StoreSearch() }
    var found by remember { mutableStateOf(preview?.second) }
    var searching by remember { mutableStateOf(false) }
    var unreachable by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<StoreApp?>(null) }

    LaunchedEffect(Unit) { if (installed == null) g.apps.refresh() }

    // Ask the store once typing settles, so a choice can be made by its icon.
    LaunchedEffect(name) {
        val q = name.trim()
        picked = null
        if (preview != null && q == preview.first) return@LaunchedEffect
        if (q.length < 2) { found = null; unreachable = false; searching = false; return@LaunchedEffect }
        delay(450)
        searching = true
        val r = store.search(q)
        searching = false
        unreachable = r == null
        found = r
    }

    val deniedPkgs = remember(denied) { denied.mapNotNull { it.packageName }.toSet() }
    val suggestions = remember(name, installed, denied) {
        val q = name.trim()
        if (q.length < 2) emptyList()
        else installed.orEmpty()
            .filter { it.label.contains(q, ignoreCase = true) && it.packageName !in deniedPkgs }
            .filter { !g.rules.appVeiled(it.packageName) }
            .take(4)
    }

    fun keepOut(label: String, pkg: String?, icon: String? = null, storeName: String? = null) = scope.launch {
        g.rules.deny(label, pkg, icon, storeName)
        name = ""
    }

    fun keepOutQuietly(label: String, pkg: String?) = scope.launch {
        if (g.rules.veilInstall(label, pkg)) name = ""
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp)) {
        item {
            ScreenHeader("Installs", "関", "Keep some things outside.")
            if (!guardOn) GuardNotice(onOpenSetup)
            Text(
                "Search for an app and choose it by its icon. When a store offers to install it, Ma steps back. " +
                    "If it gets in anyway, it stays closed and Ma asks Android to remove it.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant,
            )
            if (guardOn) StoreSightLine()
            Spacer(Modifier.height(16.dp))
            QuietField(name, { name = it }, "Search for an app, like TikTok", Modifier.fillMaxWidth())
            if (name.trim().length >= 2) {
                Text(
                    "Searching asks Google Play, the same as searching in the store.",
                    style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            picked?.let { app ->
                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHigh).padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StoreIcon(app.iconUrl, 44)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(app.developer, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    PillButton("Keep it out", { keepOut(app.shortName, app.packageName, app.iconUrl, app.name) }, Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth().offset(x = (-10).dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        QuietButton("Keep out quietly, never listed", { keepOutQuietly(app.shortName, app.packageName) },
                            color = c.onSurfaceVariant)
                        QuietButton("Back", { picked = null }, color = c.onSurfaceVariant)
                    }
                }
            }

            if (picked == null && suggestions.isNotEmpty()) {
                SectionLabel("On this phone")
                suggestions.forEach { app ->
                    ChoiceRow(onClick = { keepOut(app.label, app.packageName) }) {
                        AppIcon(app.packageName, g.apps, size = 36)
                        Spacer(Modifier.width(14.dp))
                        Text(app.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("keep out", style = MaterialTheme.typography.labelMedium, color = c.primary)
                    }
                }
                Text(
                    "It closes at once. Uninstall it, and it will not come back.",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                )
            }

            val results = found
            if (picked == null && name.trim().length >= 2) {
                SectionLabel("In the store")
                when {
                    searching && results == null -> Text("Looking", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    unreachable -> Text("The store could not be reached. You can still keep the name out as typed.",
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    results != null && results.isEmpty() -> Text("Nothing by that name in the store.",
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
                results.orEmpty().forEach { app ->
                    val out = app.packageName in deniedPkgs
                    ChoiceRow(enabled = !out, onClick = { picked = app }) {
                        StoreIcon(app.iconUrl, 40)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.developer, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                        if (out) Text("kept out", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    }
                }
                QuietButton("Keep out \"${name.trim()}\" as typed", { keepOut(name, null) },
                    Modifier.offset(x = (-10).dp).padding(top = 4.dp), color = c.onSurfaceVariant)
            }
            if (denied.isNotEmpty()) SectionLabel("Kept outside  ${denied.size}")
        }
        items(denied, key = { it.key }) { d ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val here = d.packageName != null && installed.orEmpty().any { it.packageName == d.packageName }
                when {
                    here -> AppIcon(d.packageName!!, g.apps, size = 36)
                    d.iconUrl != null -> StoreIcon(d.iconUrl, 36)
                    else -> Spacer(Modifier.width(36.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = d.storeName?.takeIf { it != d.label } ?: d.packageName ?: "matched by name"
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                QuietButton("Let in", { seal.guard { scope.launch { g.rules.allow(d.key) } } }, color = c.onSurfaceVariant)
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun ChoiceRow(enabled: Boolean = true, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A store icon, softly rounded like the phone's own. */
@Composable
internal fun StoreIcon(url: String?, size: Int) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.24f).dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) AsyncImage(model = url, contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

/** What the guard last made of a store, so it is plain whether Ma is seeing the store at all. */
@Composable
private fun StoreSightLine() {
    val sight by dev.ma.app.guard.StoreSight.last.collectAsStateWithLifecycle()
    val text = sight?.let { s ->
        val mins = ((System.currentTimeMillis() - s.at) / 60_000).toInt()
        val ago = when {
            mins < 1 -> "Just now"
            mins < 60 -> "$mins min ago"
            else -> "${mins / 60} h ago"
        }
        "$ago: ${s.what}"
    } ?: "Ma has not seen an install page since it last started."
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        modifier = Modifier.padding(top = 8.dp),
    )
}

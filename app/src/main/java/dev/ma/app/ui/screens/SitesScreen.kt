package dev.ma.app.ui.screens

import android.app.Activity
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.ma.app.data.Settings
import dev.ma.app.data.SettingsStore
import dev.ma.app.graph
import dev.ma.app.shield.ShieldVpnService
import dev.ma.app.sites.Lookup
import dev.ma.app.sites.SiteInfo
import dev.ma.app.ui.components.Hairline
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.components.QuietField
import dev.ma.app.ui.components.ScreenHeader
import dev.ma.app.ui.components.SealGate
import dev.ma.app.ui.components.SectionLabel
import dev.ma.app.ui.components.StoneRow
import dev.ma.app.ui.theme.Mono
import kotlinx.coroutines.launch
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

private sealed interface LookState {
    data object Idle : LookState
    data object Looking : LookState
    data class Done(val result: Lookup) : LookState
    /** Something unsafe was typed. It was closed at once; nothing about it is shown. */
    data object Hushed : LookState
}

@Composable
fun SitesScreen(seal: SealGate, settings: Settings) {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val sites by g.rules.sites.collectAsStateWithLifecycle()
    val shieldRunning by ShieldVpnService.running.collectAsStateWithLifecycle()
    val veiledMap by g.rules.veiled.collectAsStateWithLifecycle()
    val veiledSites = veiledMap[dev.ma.app.data.Veil.SITE]?.size ?: 0

    var input by rememberSaveable { mutableStateOf("") }
    var state by remember { mutableStateOf<LookState>(LookState.Idle) }

    fun setShield(on: Boolean) = scope.launch { g.settings.edit { it[SettingsStore.SHIELD_ON] = on } }

    val wakeShield = rememberShieldWaker()

    fun look() {
        val text = input.trim()
        if (text.isEmpty()) return
        focus.clearFocus()
        state = LookState.Looking
        scope.launch {
            when (val r = g.inspector.look(text)) {
                // Never shown, never named, never described: it is simply closed.
                is Lookup.Explicit -> {
                    g.rules.veilSite(r.domain)
                    input = ""
                    state = LookState.Hushed
                    if (!settings.shieldOn) wakeShield()
                }
                else -> state = LookState.Done(r)
            }
        }
    }

    val awake = settings.shieldOn && shieldRunning
    val strictPrivateDns = remember(awake) {
        runCatching { SystemSettings.Global.getString(context.contentResolver, "private_dns_mode") }.getOrNull() == "hostname"
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp)) {
        item {
            ScreenHeader("Sites", "門", "Close a door, quietly.")
            StoneRow(
                title = if (awake) "The shield is awake" else "The shield is resting",
                detail = if (awake) "Closed sites fail to open in every browser and app."
                else "Wake it to close sites everywhere. Android will show a small key icon.",
                on = awake,
                onToggle = {
                    if (awake) seal.guard { ShieldVpnService.stop(context); setShield(false) } else wakeShield()
                },
            )
            if (awake && strictPrivateDns) {
                Text(
                    "Private DNS is set to a specific provider, which lets sites slip past the shield. " +
                        "Set it to Automatic or Off in Settings, Connection and sharing, Private DNS.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Hairline(Modifier.padding(vertical = 8.dp))

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                QuietField(
                    input, { input = it; if (state is LookState.Done || state == LookState.Hushed) state = LookState.Idle },
                    "youtube.com, or just youtube",
                    Modifier.weight(1f),
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search,
                    onAction = ::look,
                )
                Spacer(Modifier.width(8.dp))
                QuietButton("Look", ::look)
            }

            Box(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                when (val s = state) {
                    LookState.Idle -> Unit
                    LookState.Looking -> Muted("Looking")
                    LookState.Hushed -> Muted("Closed, and out of sight.")
                    is LookState.Done -> when (val r = s.result) {
                        Lookup.Invalid -> Muted("That does not look like a place on the web.")
                        Lookup.NotFound -> Muted("Nothing answered at that name.")
                        is Lookup.Found -> {
                            val already = sites.any { it.domain == r.info.domain }
                            FoundCard(r.info, already, onVeil = {
                                scope.launch {
                                    g.rules.veilSite(r.info.domain)
                                    input = ""
                                    state = LookState.Idle
                                    if (!settings.shieldOn) wakeShield()
                                }
                            }) {
                                scope.launch {
                                    g.rules.blockSite(r.info.domain, r.info.name, r.info.iconUrl)
                                    input = ""
                                    state = LookState.Idle
                                    if (!settings.shieldOn) wakeShield()
                                }
                            }
                        }
                        is Lookup.Explicit -> Unit
                    }
                }
            }

            Hairline(Modifier.padding(vertical = 8.dp))
            StoneRow(
                "A quiet web",
                if (settings.adultFilter) "Unsafe places stay closed in every browser and app. None is ever named."
                else "Closes every place a family filter would close, without a list you ever see.",
                settings.adultFilter,
                onToggle = {
                    if (settings.adultFilter) seal.guard { scope.launch { g.settings.edit { it[SettingsStore.ADULT_FILTER] = false } } }
                    else scope.launch {
                        g.settings.edit { it[SettingsStore.ADULT_FILTER] = true }
                        if (!awake) wakeShield()
                    }
                },
            )
            if (veiledSites > 0) {
                Text("$veiledSites veiled ${if (veiledSites == 1) "door" else "doors"}, closed and never shown.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp))
            }
            if (sites.isNotEmpty()) SectionLabel("Closed doors  ${sites.size}")
        }
        items(sites, key = { it.domain }) { site ->
            SiteRow(site.name, site.domain, site.iconUrl) {
                seal.guard { scope.launch { g.rules.unblockSite(site.domain) } }
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FoundCard(info: SiteInfo, already: Boolean, onVeil: () -> Unit, onBlock: () -> Unit) {
    val c = MaterialTheme.colorScheme
    AnimatedVisibility(true, enter = fadeIn(), exit = fadeOut()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surfaceContainerHigh)
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SiteIcon(info.iconUrl, 48)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(info.name, style = MaterialTheme.typography.titleLarge, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(info.domain, fontFamily = Mono, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(20.dp))
            if (already) {
                Text("This door is already closed.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            } else {
                PillButton("Close this door", onBlock, Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    QuietButton("Close and veil it, never show it", onVeil, color = c.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SiteIcon(url: String?, size: Int) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(size.dp / 4)).background(c.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, modifier = Modifier.size((size * 0.7f).dp))
        }
    }
}

@Composable
private fun SiteRow(name: String, domain: String, iconUrl: String?, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SiteIcon(iconUrl, 40)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(domain, fontFamily = Mono, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        QuietButton("Open", onOpen, color = c.onSurfaceVariant)
    }
}

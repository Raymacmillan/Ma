package dev.ma.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.ma.app.data.Settings
import dev.ma.app.graph
import dev.ma.app.guard.GuardService
import dev.ma.app.ui.components.Hairline
import dev.ma.app.ui.components.SealGate
import dev.ma.app.ui.screens.AppsScreen
import dev.ma.app.ui.screens.InstallsScreen
import dev.ma.app.ui.screens.SealScreen
import dev.ma.app.ui.screens.SetupScreen
import dev.ma.app.ui.screens.SitesScreen
import dev.ma.app.ui.screens.path.PathNav
import dev.ma.app.ui.screens.path.PathScreen
import dev.ma.app.ui.screens.path.PathStage
import dev.ma.app.ui.theme.Mincho

private enum class Tab(val title: String, val kanji: String) {
    Path("Path", "道"),
    Apps("Apps", "器"),
    Sites("Sites", "門"),
    Installs("Installs", "関"),
    Seal("Seal", "印"),
}

@Composable
fun MaRoot(settings: Settings) {
    val context = LocalContext.current
    val g = context.graph
    val current by rememberUpdatedState(settings)
    val seal = remember { SealGate(g.vault, firmUntil = { current.firmUntil }) { current.hasPin } }

    var tab by rememberSaveable { mutableStateOf(Tab.Path) }
    val pathNav = remember { PathNav() }

    // Arrivals from outside: a seal notification, or "breathe" on the block screen.
    val route by MainActivity.route.collectAsState()
    LaunchedEffect(route) {
        when (route) {
            MainActivity.ACTION_URGE -> { tab = Tab.Path; pathNav.stage = PathStage.Wave(null) }
            MainActivity.ACTION_PATH -> { tab = Tab.Path; pathNav.stage = PathStage.Overview }
            else -> return@LaunchedEffect
        }
        MainActivity.route.value = null
    }
    var setup by rememberSaveable { mutableStateOf(!settings.setupSeen) }

    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val guardOn = remember(tick) { GuardService.isEnabled(context) }

    BackHandler(enabled = setup && settings.setupSeen) { setup = false }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = if (setup) null else tab,
                transitionSpec = { fadeIn(tween(280)) togetherWith fadeOut(tween(180)) },
                label = "tab",
            ) { t ->
                when (t) {
                    null -> SetupScreen(onDone = { setup = false }, onSeal = { setup = false; tab = Tab.Seal })
                    Tab.Path -> PathScreen(pathNav, settings)
                    Tab.Apps -> AppsScreen(seal, guardOn) { setup = true }
                    Tab.Sites -> SitesScreen(seal, settings)
                    Tab.Installs -> InstallsScreen(seal, guardOn) { setup = true }
                    Tab.Seal -> SealScreen(seal, settings) { setup = true }
                }
            }
        }
        if (!setup) {
            Hairline()
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
                Tab.entries.forEach { t -> TabItem(t, t == tab, Modifier.weight(1f)) { tab = t } }
            }
        }
    }
    seal.Host()
}

@Composable
private fun TabItem(t: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(t.kanji, fontFamily = Mincho, fontSize = 18.sp,
            color = if (selected) c.onSurface else c.onSurfaceVariant.copy(alpha = 0.55f))
        Text(t.title, style = MaterialTheme.typography.labelSmall,
            color = if (selected) c.onSurface else c.onSurfaceVariant.copy(alpha = 0.7f))
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(4.dp).clip(CircleShape).background(if (selected) c.tertiary else c.background))
    }
}

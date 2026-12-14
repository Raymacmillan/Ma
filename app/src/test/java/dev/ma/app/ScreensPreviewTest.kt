package dev.ma.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.ma.app.content.Verses
import dev.ma.app.data.Settings
import dev.ma.app.data.ThemeMode
import dev.ma.app.guard.Block
import dev.ma.app.ui.MaRoot
import dev.ma.app.ui.screens.BlockScreen
import dev.ma.app.ui.screens.SetupScreen
import dev.ma.app.ui.theme.MaTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreensPreviewTest {
    private val out = "build/previews"
    private val g get() = ApplicationProvider.getApplicationContext<MaApp>().graph

    private fun shot(name: String, mode: ThemeMode, content: @Composable () -> Unit) =
        captureRoboImage("$out/$name.png") {
            MaTheme(mode) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }

    @Test fun blockApp() = shot("block_app_washi", ThemeMode.LIGHT) {
        BlockScreen(Block.App("x", "Instagram"), Verses.all[1], hasPin = true, vault = g.vault, onLeave = {}, onAllow = {})
    }

    @Test fun blockSiteNight() = shot("block_site_sumi", ThemeMode.DARK) {
        BlockScreen(Block.Site("m.youtube.com", "youtube.com", "b"), Verses.all[7], hasPin = false, vault = g.vault, onLeave = {}, onAllow = {})
    }

    @Test fun blockSpanish() = shot("block_install_washi", ThemeMode.LIGHT) {
        BlockScreen(Block.Install("TikTok", "p"), Verses.all[11], hasPin = true, vault = g.vault, onLeave = {}, onAllow = {})
    }

    @Test fun appsTab() = shot("tab_apps_washi", ThemeMode.LIGHT) { MaRoot(Settings(setupSeen = true)) }

    @Test fun appsTabNight() = shot("tab_apps_sumi", ThemeMode.DARK) { MaRoot(Settings(setupSeen = true)) }

    @Test fun sealTab() = shot("tab_seal_washi", ThemeMode.LIGHT) {
        dev.ma.app.ui.screens.SealScreen(dev.ma.app.ui.components.SealGate(g.vault) { false }, Settings(setupSeen = true)) {}
    }

    @Test fun sitesTab() = shot("tab_sites_sumi", ThemeMode.DARK) {
        dev.ma.app.ui.screens.SitesScreen(dev.ma.app.ui.components.SealGate(g.vault) { false }, Settings(setupSeen = true))
    }

    private val sample get() = dev.ma.app.path.Habit(
        id = 1, name = "Clear morning", kind = "LEAVE", sign = "月", createdAt = System.currentTimeMillis() - 40 * 86_400_000L,
        runStart = System.currentTimeMillis() - (12 * 86_400_000L + 4 * 3_600_000L), bestRunMs = 31 * 86_400_000L,
        keptBeforeMs = 26 * 86_400_000L, beginnings = 2, celebratedDays = 7,
        why = "I want to look people in the eye again.", since = System.currentTimeMillis() - 40 * 86_400_000L,
    )

    @Test fun pathEmpty() = shot("tab_path_washi", ThemeMode.LIGHT) { MaRoot(Settings(setupSeen = true)) }

    @Test fun habitDetail() = shot("path_detail_washi", ThemeMode.LIGHT) {
        dev.ma.app.ui.screens.path.HabitDetail(sample, System.currentTimeMillis(), dev.ma.app.ui.screens.path.PathNav())
    }

    @Test fun habitDetailNight() = shot("path_detail_sumi", ThemeMode.DARK) {
        dev.ma.app.ui.screens.path.HabitDetail(sample, System.currentTimeMillis(), dev.ma.app.ui.screens.path.PathNav())
    }

    @Test fun celebration() = shot("path_seal_washi", ThemeMode.LIGHT) {
        dev.ma.app.ui.screens.path.CelebrationContent(sample, dev.ma.app.path.Milestones.all[3], {}, settled = true)
    }

    @Test fun celebrationNight() = shot("path_seal_sumi", ThemeMode.DARK) {
        dev.ma.app.ui.screens.path.CelebrationContent(sample, dev.ma.app.path.Milestones.all[6], {}, settled = true)
    }

    @Test fun beginAgain() = shot("path_again_washi", ThemeMode.LIGHT) {
        dev.ma.app.ui.screens.path.BeginAgain(sample, System.currentTimeMillis(), dev.ma.app.ui.screens.path.PathNav())
    }

    @Test fun help() = shot("path_help_washi", ThemeMode.LIGHT) {
        dev.ma.app.ui.screens.path.HelpScreen(dev.ma.app.ui.screens.path.PathNav())
    }

    @Test fun newPath() = shot("path_new_washi", ThemeMode.LIGHT) {
        dev.ma.app.ui.screens.path.NewPath(dev.ma.app.ui.screens.path.PathNav(), dev.ma.app.data.Settings())
    }

    @Test fun blockVeiled() = shot("block_veiled_sumi", ThemeMode.DARK) {
        BlockScreen(Block.Veiled("h", "b"), Verses.all[3], hasPin = false, vault = g.vault, onLeave = {}, onAllow = {})
    }

    @Test fun setup() = shot("setup_washi", ThemeMode.LIGHT) { SetupScreen(onDone = {}, onSeal = {}) }

    @Test fun blockClosed() = shot("block_closed_washi", ThemeMode.LIGHT) {
        BlockScreen(Block.App("x", "Instagram", dev.ma.app.data.AppLock.CLOSED), Verses.all[2], hasPin = true, vault = g.vault, onLeave = {}, onAllow = {})
    }

    @Test fun blockHeld() = shot("block_held_sumi", ThemeMode.DARK) {
        BlockScreen(Block.App("x", "YouTube", dev.ma.app.data.AppLock.HIDDEN), Verses.all[3], hasPin = true, vault = g.vault,
            hiddenPinSet = true, onLeave = {}, onAllow = {})
    }

    @Test fun choosePanel() = shot("apps_choose_washi", ThemeMode.LIGHT) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
            dev.ma.app.ui.screens.ChoosePanel(3, anyResting = true, sealed = false, onApply = { _, _ -> }, onFree = {}, onCancel = {})
        }
    }

    @Test fun heldPin() = shot("apps_heldpin_sumi", ThemeMode.DARK) {
        dev.ma.app.ui.components.AppPinSetup(g.vault, dev.ma.app.security.PinSlot.HIDDEN, onDone = {}, onCancel = {})
    }

    @Test fun blockFirm() = shot("block_firm_washi", ThemeMode.LIGHT) {
        BlockScreen(Block.App("x", "Instagram", dev.ma.app.data.AppLock.KNOWN), Verses.all[4], hasPin = true, vault = g.vault,
            knownPinSet = true, firmUntil = System.currentTimeMillis() + 3 * 3_600_000L, onLeave = {}, onAllow = {})
    }

    @Test fun sealFirm() = shot("tab_seal_firm_sumi", ThemeMode.DARK) {
        dev.ma.app.ui.screens.SealScreen(dev.ma.app.ui.components.SealGate(g.vault) { true },
            Settings(setupSeen = true, pinHash = "x", pinMode = dev.ma.app.data.PinMode.HIDDEN,
                firmUntil = System.currentTimeMillis() + 5 * 3_600_000L, knownPinSet = true)) {}
    }

    private val record get() = run {
        val today = java.time.LocalDate.now()
        val missed = setOf(3L, 9L, 10L, 17L)
        dev.ma.app.path.Record(
            first = today.minusDays(24), today = today,
            kept = (1L..24L).filter { it !in missed && it != 12L }.map { today.minusDays(it) }.toSet(),
            slips = setOf(today.minusDays(12)),
        )
    }

    @Test fun record() = shot("path_record_washi", ThemeMode.LIGHT) {
        androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
            dev.ma.app.ui.screens.path.WeekStrip(record)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(16.dp))
            dev.ma.app.ui.screens.path.RecordStats(record)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(12.dp))
            dev.ma.app.ui.screens.path.MonthRecord(record) { _, _ -> }
        }
    }

    @Test fun recordNight() = shot("path_record_sumi", ThemeMode.DARK) {
        androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
            dev.ma.app.ui.screens.path.RecordStats(record)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(12.dp))
            dev.ma.app.ui.screens.path.MonthRecord(record) { _, _ -> }
        }
    }

    @Test fun blockTimed() = shot("block_timed_washi", ThemeMode.LIGHT) {
        BlockScreen(Block.App("x", "Instagram", dev.ma.app.data.AppLock.CLOSED,
            endsAt = java.time.LocalDate.now().plusDays(9).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()),
            Verses.all[2], hasPin = true, vault = g.vault, onLeave = {}, onAllow = {})
    }

    @Test fun installsSearch() = shot("installs_search_washi", ThemeMode.LIGHT) {
        dev.ma.app.ui.screens.InstallsScreen(dev.ma.app.ui.components.SealGate(g.vault) { false }, guardOn = true, onOpenSetup = {},
            preview = "tiktok" to listOf(
                dev.ma.app.apps.StoreApp("com.zhiliaoapp.musically", "TikTok - Videos, Shop & LIVE", "TikTok Pte. Ltd.", null),
                dev.ma.app.apps.StoreApp("com.tiktok.lite.go", "TikTok Lite - Faster TikTok", "TikTok Pte. Ltd.", null),
                dev.ma.app.apps.StoreApp("com.ss.android.tt.creator", "TikTok Studio", "TikTok Pte. Ltd.", null),
            ))
    }
}

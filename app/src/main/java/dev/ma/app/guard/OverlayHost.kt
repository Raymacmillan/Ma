package dev.ma.app.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.ma.app.content.Verses
import dev.ma.app.data.Settings
import dev.ma.app.graph
import dev.ma.app.ui.screens.BlockScreen
import dev.ma.app.ui.theme.MaTheme

/**
 * A full screen window drawn by the accessibility service. Its type needs no
 * "draw over other apps" permission and sits above every app.
 */
class OverlayHost(
    private val service: AccessibilityService,
    private val onLeave: (Block) -> Unit,
    private val onAllow: (Block, Int) -> Unit,
    private val onBreathe: () -> Unit = {},
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null

    var reason by mutableStateOf<Block?>(null)
        private set
    private var verse by mutableStateOf(Verses.random())

    fun show(block: Block) {
        if (reason == block && view != null) return
        if (reason?.allowanceKey != block.allowanceKey) verse = Verses.random()
        reason = block
        if (view == null) attach()
    }

    fun hide() {
        reason = null
        detach()
    }

    private fun attach() {
        val o = OverlayOwner().also { it.start() }
        val g = service.graph
        val v = ComposeView(service).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewTreeViewModelStoreOwner(o)
            setContent {
                val settings by g.settings.flow.collectAsState(initial = Settings())
                val r = reason
                MaTheme(settings.themeMode) {
                    if (r != null) {
                        BlockScreen(
                            block = r,
                            verse = verse,
                            hasPin = settings.hasPin,
                            knownPinSet = settings.knownPinSet,
                            hiddenPinSet = settings.hiddenPinSet,
                            firmUntil = settings.firmUntil,
                            vault = g.vault,
                            onLeave = { onLeave(r) },
                            onAllow = { minutes -> onAllow(r, minutes) },
                            onBreathe = onBreathe,
                        )
                    }
                }
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        runCatching { wm.addView(v, lp) }.onSuccess {
            view = v
            owner = o
        }.onFailure { o.stop() }
    }

    private fun detach() {
        view?.let { runCatching { wm.removeView(it) } }
        owner?.stop()
        view = null
        owner = null
    }
}

private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    fun start() {
        saved.performAttach()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

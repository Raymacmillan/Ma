package dev.ma.app.ui

import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.ma.app.graph
import dev.ma.app.ui.theme.MaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) take(intent)
        val g = graph
        g.scope.launch { runCatching { dev.ma.app.path.PathAlarm.schedule(applicationContext) } }
        setContent {
            val settings by g.settings.flow.collectAsStateWithLifecycle(initialValue = null)
            val s = settings
            MaTheme(s?.themeMode ?: dev.ma.app.data.ThemeMode.SYSTEM) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    if (s != null) MaRoot(s)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        val a = intent?.action
        if (a == ACTION_URGE || a == ACTION_PATH) route.value = a
    }

    companion object {
        const val ACTION_URGE = "dev.ma.app.URGE"
        const val ACTION_PATH = "dev.ma.app.PATH"
        val route = MutableStateFlow<String?>(null)
    }
}

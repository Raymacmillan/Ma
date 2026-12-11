package dev.ma.app.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import dev.ma.app.data.SettingsStore
import dev.ma.app.graph
import dev.ma.app.shield.ShieldVpnService
import kotlinx.coroutines.launch

/** Returns a function that wakes the shield, asking Android for the VPN permission first if needed. */
@Composable
fun rememberShieldWaker(): () -> Unit {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    fun started() {
        ShieldVpnService.start(context)
        scope.launch { g.settings.edit { it[SettingsStore.SHIELD_ON] = true } }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) started()
    }
    return {
        val intent = ShieldVpnService.permissionIntent(context)
        if (intent != null) ask.launch(intent) else started()
    }
}

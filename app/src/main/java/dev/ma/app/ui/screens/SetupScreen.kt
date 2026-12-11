package dev.ma.app.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.ma.app.data.SettingsStore
import dev.ma.app.graph
import dev.ma.app.guard.GuardService
import dev.ma.app.shield.ShieldVpnService
import dev.ma.app.ui.components.PillButton
import dev.ma.app.ui.components.QuietButton
import dev.ma.app.ui.components.ScreenHeader
import dev.ma.app.ui.components.SealMark
import dev.ma.app.ui.components.SectionLabel
import dev.ma.app.ui.components.StatusDot
import kotlinx.coroutines.launch

private val isXiaomi: Boolean =
    Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
        Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco")

@Composable
fun SetupScreen(onDone: () -> Unit, onSeal: () -> Unit) {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme

    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    val guardOn = remember(tick) { GuardService.isEnabled(context) }
    val vpnReady = remember(tick) { ShieldVpnService.permissionIntent(context) == null }
    val batteryFree = remember(tick) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }

    val askVpn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            ShieldVpnService.start(context)
            scope.launch { g.settings.edit { it[SettingsStore.SHIELD_ON] = true } }
        }
        tick++
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(24.dp))
        SealMark(size = 44.dp)
        ScreenHeader("Setting up", "整", "A few permissions, once. Ma explains each one.")

        Step(
            "Let Ma see which app is open",
            "Settings, Accessibility, Downloaded apps (or Installed services), Ma, then turn it on. " +
                "If the switch is grey, open App info, tap the three dots at the top, and choose Allow restricted settings.",
            guardOn,
            actions = {
                QuietButton("Accessibility", { open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
                QuietButton("App info", { open(context, appInfo(context)) }, color = c.onSurfaceVariant)
            },
        )
        Step(
            "Let Ma hold the site shield",
            "A local VPN that only answers address lookups. Nothing leaves the phone through anyone else.",
            vpnReady,
            actions = {
                QuietButton(if (vpnReady) "Allowed" else "Allow", {
                    ShieldVpnService.permissionIntent(context)?.let(askVpn::launch)
                })
            },
        )
        Step(
            "Let Ma keep running",
            "Without this, Android may put Ma to sleep and the doors would open.",
            batteryFree,
            actions = {
                QuietButton("Battery", {
                    open(context, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                })
            },
        )

        if (isXiaomi) {
            SectionLabel("For Xiaomi phones")
            Step(
                "Autostart",
                "So the guard and the shield come back after a restart.",
                null,
                actions = {
                    QuietButton("Autostart", {
                        open(context, Intent().setComponent(ComponentName(
                            "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
                    })
                },
            )
            Step(
                "Battery saver: No restrictions",
                "App info, Battery saver, No restrictions. HyperOS is quick to close apps otherwise.",
                null,
                actions = { QuietButton("App info", { open(context, appInfo(context)) }) },
            )
            Step(
                "Pop-ups while in the background",
                "Other permissions, Display pop-up windows while running in the background.",
                null,
                actions = {
                    QuietButton("Permissions", {
                        open(context, Intent("miui.intent.action.APP_PERM_EDITOR")
                            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                            .putExtra("extra_pkgname", context.packageName))
                    })
                },
            )
            Step(
                "Lock Ma in recent apps",
                "Open recent apps, press and hold Ma, and tap the lock. Swiping everything away will leave it be.",
                null,
            )
        }

        SectionLabel("Optional")
        Step(
            "Always-on VPN",
            "Settings, VPN, Ma, Always-on. Android then restarts the shield on its own.",
            null,
            actions = { QuietButton("VPN settings", { open(context, Intent("android.settings.VPN_SETTINGS")) }) },
        )
        Step("Set a seal", "A PIN for opening doors again. Recommended.", null,
            actions = { QuietButton("Seal", onSeal) })

        Spacer(Modifier.height(28.dp))
        PillButton("Done for now", {
            scope.launch { g.settings.edit { it[SettingsStore.SETUP_SEEN] = true } }
            onDone()
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Step(
    title: String,
    detail: String,
    done: Boolean?,
    actions: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
        StatusDot(done, Modifier.padding(top = 7.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            if (actions != null) Row(Modifier.padding(top = 2.dp).offset(x = (-10).dp)) { actions() }
        }
    }
}

private fun appInfo(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

private fun open(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(appInfo(context))
    } catch (_: SecurityException) {
        context.startActivity(appInfo(context))
    }
}

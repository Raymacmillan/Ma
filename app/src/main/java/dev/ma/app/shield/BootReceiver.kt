package dev.ma.app.shield

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import dev.ma.app.graph
import kotlinx.coroutines.launch

/** Wakes the shield after a restart or an app update, if it was awake before. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            intent.action != "android.intent.action.QUICKBOOT_POWERON"
        ) return
        val pending = goAsync()
        val g = context.graph
        g.scope.launch {
            try {
                runCatching { dev.ma.app.path.PathAlarm.schedule(context) }
                runCatching { dev.ma.app.guard.GuardWatch.check(context) }
                if (g.settings.current().shieldOn && VpnService.prepare(context) == null) {
                    ShieldVpnService.start(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

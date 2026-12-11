package dev.ma.app.guard

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.ma.app.R
import dev.ma.app.ui.MainActivity

/**
 * Phones like Xiaomi's sometimes switch accessibility services off on their own, and
 * then nothing is blocked while the person believes it is. Ma says so, quietly, once.
 */
object GuardWatch {
    private const val CHANNEL = "guard"
    private const val ID = 300

    @SuppressLint("MissingPermission")
    fun check(context: Context) {
        if (GuardService.isEnabled(context)) { clear(context); return }
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.channel_guard), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, 30, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ma)
            .setContentTitle("The guard is asleep")
            .setContentText("Nothing is blocked until it wakes. Tap to wake it.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(ID, n) }
    }

    fun clear(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ID) }
    }
}

package dev.ma.app.path

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.ma.app.R
import dev.ma.app.graph
import dev.ma.app.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * One gentle alarm at a time: whichever comes first of the evening check-in or the next
 * seal on any path. Inexact on purpose, so it needs no special permission and costs
 * nothing in battery. Notifications never name the habit: the lock screen is public.
 */
object PathAlarm {
    private const val CHANNEL = "path"

    suspend fun schedule(context: Context) {
        val g = context.graph
        val settings = g.settings.current()
        val habits = g.path.habits.filterNotNull().first()
        val now = System.currentTimeMillis()

        val times = buildList {
            if (settings.reminderOn && habits.isNotEmpty()) add(nextReminder(now, settings.reminderMinute))
            habits.forEach { h ->
                Milestones.next(maxOf(h.runDays(now), h.celebratedDays))?.let { m -> add(h.runStart + m.days * Habit.DAY + 60_000) }
            }
        }
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context)
        val at = times.minOrNull()
        if (at == null) { am.cancel(pi); return }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun nextReminder(now: Long, minute: Int): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, minute / 60)
            set(Calendar.MINUTE, minute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= now + 30_000) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context, 11, Intent(context, PathReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal suspend fun fire(context: Context) {
        val g = context.graph
        val settings = g.settings.current()
        val habits = g.path.habits.filterNotNull().first()
        val now = System.currentTimeMillis()

        // A seal reached since the last look. The celebration itself waits inside the app.
        val sealed = habits.mapNotNull { h -> Milestones.uncelebrated(h.runDays(now), h.celebratedDays) }
            .maxByOrNull { it.days }
        if (sealed != null) {
            notify(context, 1, "${sealed.title}.", "A ${sealed.metal.label} seal is waiting for you in Ma.")
        } else if (settings.reminderOn && habits.isNotEmpty()) {
            val c = Calendar.getInstance()
            val mins = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
            // A day already kept on every path needs no nudge.
            if (kotlin.math.abs(mins - settings.reminderMinute) <= 90 && !g.path.allKeptToday(habits.size)) {
                notify(context, 2, "The day is closing.", "Take a breath and mark it in Ma.")
            }
        }
        runCatching { dev.ma.app.guard.GuardWatch.check(context) }
        schedule(context)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notify(context: Context, id: Int, title: String, text: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.channel_path), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, 12, Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_PATH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ma)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(100 + id, n) }
    }
}

class PathReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        context.graph.scope.launch {
            try { PathAlarm.fire(context) } finally { pending.finish() }
        }
    }
}

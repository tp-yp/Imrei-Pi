package com.siduri.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.siduri.app.MainActivity
import com.siduri.app.R
import com.siduri.app.data.SettingsRepo

/**
 * The buttons on every reminder: open the prayer, snooze, or remind again at another time.
 * A snoozed reminder comes back as the same notification (same id, title and text).
 */
object ReminderActions {
    const val ACTION_SNOOZE = "com.siduri.app.SNOOZE"
    const val ACTION_REPOST = "com.siduri.app.REPOST"
    const val EXTRA_NOTIF = "notif"

    private fun extras(i: Intent, id: Int, title: String, text: String, prayer: String?): Intent =
        i.putExtra(EXTRA_NOTIF, id).putExtra("title", title).putExtra("text", text).putExtra("prayer", prayer ?: "")

    /** Adds the three buttons to a reminder notification. */
    fun add(b: NotificationCompat.Builder, context: Context, id: Int, title: String, text: String, prayer: String?, snoozeMin: Int): NotificationCompat.Builder {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        if (!prayer.isNullOrBlank()) {
            val open = PendingIntent.getActivity(context, 3000 + id,
                MainActivity.intentFor(context, prayer).putExtra(EXTRA_NOTIF, id), flags)
            b.addAction(0, "פתיחת התפילה", open)
        }
        val snooze = PendingIntent.getBroadcast(context, 4000 + id,
            extras(Intent(context, AlarmReceiver::class.java).setAction(ACTION_SNOOZE)
                .setData(android.net.Uri.parse("siduri://snooze/$id")), id, title, text, prayer).putExtra("min", snoozeMin), flags)
        b.addAction(0, "נודניק $snoozeMin ד'", snooze)
        val other = PendingIntent.getActivity(context, 5000 + id,
            extras(Intent(context, SnoozeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .setData(android.net.Uri.parse("siduri://later/$id")), id, title, text, prayer), flags)
        b.addAction(0, "זמן אחר", other)
        return b
    }

    /** Hides the notification and brings it back at [at]. */
    fun later(context: Context, intent: Intent, at: Long) {
        val id = intent.getIntExtra(EXTRA_NOTIF, 0)
        NotificationManagerCompat.from(context).cancel(id)
        val repost = PendingIntent.getBroadcast(context, 6000 + id,
            extras(Intent(context, AlarmReceiver::class.java).setAction(ACTION_REPOST)
                .setData(android.net.Uri.parse("siduri://repost/$id")), id,
                intent.getStringExtra("title") ?: "", intent.getStringExtra("text") ?: "", intent.getStringExtra("prayer")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, repost)
        else am.setWindow(AlarmManager.RTC_WAKEUP, at, 60_000, repost)
    }

    fun handle(context: Context, intent: Intent): Boolean = when (intent.action) {
        ACTION_SNOOZE -> { later(context, intent, System.currentTimeMillis() + intent.getIntExtra("min", 10) * 60_000L); true }
        ACTION_REPOST -> { repost(context, intent); true }
        else -> false
    }

    private fun repost(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_NOTIF, 0)
        val title = intent.getStringExtra("title") ?: return
        val text = intent.getStringExtra("text") ?: ""
        val prayer = intent.getStringExtra("prayer")?.takeIf { it.isNotBlank() }
        val settings = SettingsRepo(context).getBlocking()
        val channel = Scheduler.channelFor(context, settings.reminderSound)
        val tap = PendingIntent.getActivity(context, 7000 + id,
            if (prayer != null) MainActivity.intentFor(context, prayer)
            else Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val sound = Scheduler.soundUri(settings.reminderSound)
        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .apply {
                if (sound != null) setSound(sound, if (settings.reminderSound == "notification") android.media.AudioManager.STREAM_NOTIFICATION else android.media.AudioManager.STREAM_ALARM)
                if (settings.reminderSound != "silent") setVibrate(longArrayOf(0, 400, 200, 400))
            }
        add(b, context, id, title, text, prayer, settings.snoozeMinutes)
        runCatching { NotificationManagerCompat.from(context).notify(id, b.build()) }
    }
}

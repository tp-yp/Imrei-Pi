package com.siduri.app.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.siduri.app.MainActivity
import com.siduri.app.R
import com.siduri.app.data.SettingsRepo
import com.siduri.app.widget.Widgets
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import com.siduri.app.zmanim.todayAt
import com.siduri.app.zmanim.sundayFirstDow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Keeps the system alarms in step with the settings: one alarm per enabled
 * reminder (its next occurrence), plus one alarm at the next point where the
 * current prayer changes, to refresh the widgets.
 */
object Scheduler {
    const val CHANNEL = "reminders"
    private const val ACTION_REMINDER = "com.siduri.app.REMINDER"
    private const val ACTION_TICK = "com.siduri.app.TICK"
    private const val ACTION_TEHILLIM = "com.siduri.app.TEHILLIM"
    private const val ACTION_OMER = "com.siduri.app.OMER"
    private const val ACTION_TEXT = "com.siduri.app.TEXT"
    private const val PREFS = "alarms"

    /** The sound for reminders: the alarm tone, the notification tone, a chosen ringtone, or none. */
    fun soundUri(sound: String): Uri? = when (sound) {
        "silent" -> null
        "notification" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        "alarm", "" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        else -> Uri.parse(sound)
    }

    private fun attrs(sound: String): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (sound == "notification" || sound == "silent") AudioAttributes.USAGE_NOTIFICATION else AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /**
     * A channel's sound cannot change after it is created, so each sound choice
     * gets its own channel, and channels for other choices are removed.
     */
    fun channelFor(context: Context, sound: String): String {
        val id = CHANNEL + "_" + Integer.toHexString(sound.hashCode())
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.notificationChannels.filter { it.id.startsWith(CHANNEL) && it.id != id }.forEach { nm.deleteNotificationChannel(it.id) }
            if (nm.getNotificationChannel(id) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(id, "תזכורות זמנים", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "תזכורת לפני זמן הלכתי"
                        setSound(soundUri(sound), attrs(sound))
                        enableVibration(sound != "silent")
                    },
                )
            }
        }
        return id
    }

    fun ensureChannel(context: Context) {
        channelFor(context, SettingsRepo(context).getBlocking().reminderSound)
    }

    /** Plays the chosen sound once, for the "test" button in settings. */
    fun preview(context: Context, sound: String): Ringtone? {
        val uri = soundUri(sound) ?: return null
        return runCatching {
            RingtoneManager.getRingtone(context, uri)?.apply { audioAttributes = attrs(sound); play() }
        }.getOrNull()
    }

    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val settings = SettingsRepo(app).getBlocking()
        val place = Place.from(settings)
        val now = Date()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // cancel what we scheduled last time
        prefs.getStringSet("ids", emptySet())!!.forEach { id ->
            am.cancel(reminderIntent(app, id, null, 0, 0L))
        }
        val scheduled = mutableSetOf<String>()
        for (r in settings.reminders.filter { it.enabled }) {
            val key = runCatching { ZmanKey.valueOf(r.zman) }.getOrNull() ?: continue
            val today = todayAt(place, now)
            val at = (0..8).asSequence()
                .map { d -> today.plusDays(d.toLong()) }
                .filter { it.sundayFirstDow() in r.days }
                .mapNotNull { date -> ZmanimCalc.time(date, place, key) }
                .map { Date(it.time - r.minutesBefore * 60_000L) to it }
                .firstOrNull { it.first.after(now) } ?: continue
            set(am, at.first.time, reminderIntent(app, r.id, key, r.minutesBefore, at.second.time))
            scheduled += r.id
        }
        prefs.edit().putStringSet("ids", scheduled).apply()

        // daily Tehillim reminder, on the next weekday at the chosen time
        am.cancel(tehillimIntent(app))
        if (settings.tehillimReminder) nextTehillim(place, settings.tehillimReminderMin, now)?.let { set(am, it, tehillimIntent(app)) }

        // Sefirat HaOmer, at the chosen time each evening of the Omer
        am.cancel(omerIntent(app, 0))
        if (settings.omerReminder) nextOmer(place, settings.omerReminderMin, now)?.let { (at, day) -> set(am, at, omerIntent(app, day)) }

        // פרשת המן (Tuesday of the week of בשלח) and תפילת השל"ה (ערב ראש חודש סיון)
        am.cancel(textIntent(app, 4, com.siduri.app.prayer.Prayers.HAMAN))
        if (settings.hamanReminder) nextSpecial(place, settings.hamanReminderMin, now, 400) { isHamanDay(it, place.israel) }
            ?.let { set(am, it, textIntent(app, 4, com.siduri.app.prayer.Prayers.HAMAN)) }
        am.cancel(textIntent(app, 5, com.siduri.app.prayer.Prayers.SHELAH))
        if (settings.shelahReminder) nextSpecial(place, settings.shelahReminderMin, now, 400) { isShelahDay(it, place.israel) }
            ?.let { set(am, it, textIntent(app, 5, com.siduri.app.prayer.Prayers.SHELAH)) }
        // קידוש לבנה: the last two nights it can be said, before the end of its time
        am.cancel(textIntent(app, 6, LEVANA))
        if (settings.levanaReminder) nextLevana(place, settings.levanaReminderMin, settings.levanaFrom, now)
            ?.let { set(am, it, textIntent(app, 6, LEVANA)) }

        // next prayer-change boundary for the widgets
        val today = todayAt(place, now)
        val keys = setOf(ZmanKey.ALOS, ZmanKey.CHATZOS, ZmanKey.SUNSET)
        val next = (ZmanimCalc.zmanim(today, place) + ZmanimCalc.zmanim(today.plusDays(1), place))
            .filter { it.key in keys && it.time.after(now) }
            .minByOrNull { it.time }?.time?.time
        val midnight = today.plusDays(1).atStartOfDay(place.zone).toInstant().toEpochMilli() + 60_000
        val tick = minOf(next ?: midnight, midnight) + 5_000
        am.set(AlarmManager.RTC, tick, tickIntent(app))
    }

    private fun set(am: AlarmManager, at: Long, pi: PendingIntent) {
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setWindow(AlarmManager.RTC_WAKEUP, at, 60_000, pi)
    }

    private fun reminderIntent(context: Context, id: String, key: ZmanKey?, minutes: Int, zmanTime: Long): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(ACTION_REMINDER)
            .setData(android.net.Uri.parse("siduri://reminder/$id"))
            .putExtra("id", id).putExtra("zman", key?.name).putExtra("min", minutes).putExtra("time", zmanTime)
        return PendingIntent.getBroadcast(context, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Next time at [minutes] past midnight that is not on Shabbat or Yom Tov (from candle lighting on the eve). */
    fun nextTehillim(place: Place, minutes: Int, now: Date): Long? {
        val today = todayAt(place, now)
        for (d in 0..10) {
            val date = today.plusDays(d.toLong())
            val at = date.atStartOfDay(place.zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()
            if (at <= now.time) continue
            if (com.siduri.app.prayer.isAssurBemelacha(date, place.israel)) continue
            if (com.siduri.app.prayer.isAssurBemelacha(date.plusDays(1), place.israel)) {
                val candles = ZmanimCalc.time(date, place, ZmanKey.CANDLES) ?: ZmanimCalc.time(date, place, ZmanKey.SUNSET)
                if (candles != null && at >= candles.time) continue
            }
            return at
        }
        return null
    }

    /**
     * Next time at [minutes] past midnight with an Omer count to say, and that count.
     * A time from noon on counts for the coming night. Never on Shabbat or Yom Tov.
     */
    fun nextOmer(place: Place, minutes: Int, now: Date): Pair<Long, Int>? {
        val today = todayAt(place, now)
        for (d in 0..60) {
            val date = today.plusDays(d.toLong())
            val at = date.atStartOfDay(place.zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()
            if (at <= now.time) continue
            val evening = minutes >= 12 * 60
            val count = ZmanimCalc.jewishCalendar(if (evening) date.plusDays(1) else date, place.israel).dayOfOmer
            if (count <= 0) continue
            if (evening) {
                if (com.siduri.app.prayer.isAssurBemelacha(date.plusDays(1), place.israel)) {
                    val candles = ZmanimCalc.time(date, place, ZmanKey.CANDLES) ?: ZmanimCalc.time(date, place, ZmanKey.SUNSET)
                    if (candles == null || at >= candles.time) continue
                }
                if (com.siduri.app.prayer.isAssurBemelacha(date, place.israel)) {
                    val out = ZmanimCalc.time(date, place, ZmanKey.TZEIT_RT) ?: ZmanimCalc.time(date, place, ZmanKey.TZEIT)
                    if (out == null || at < out.time) continue
                }
            } else if (com.siduri.app.prayer.isAssurBemelacha(date, place.israel)) continue
            return at to count
        }
        return null
    }

    /** Tuesday of the week whose Shabbat reads בשלח. */
    fun isHamanDay(date: java.time.LocalDate, israel: Boolean): Boolean =
        date.dayOfWeek == java.time.DayOfWeek.TUESDAY &&
            ZmanimCalc.jewishCalendar(date.plusDays(4), israel).parshah == com.kosherjava.zmanim.hebrewcalendar.JewishCalendar.Parsha.BESHALACH

    /** ערב ראש חודש סיון: כ״ט באייר; when it falls on Shabbat, the Thursday before (as יום כיפור קטן). */
    fun isShelahDay(date: java.time.LocalDate, israel: Boolean): Boolean {
        fun erev(d: java.time.LocalDate) = ZmanimCalc.jewishCalendar(d, israel).let {
            it.jewishMonth == com.kosherjava.zmanim.hebrewcalendar.JewishDate.IYAR && it.jewishDayOfMonth == 29
        }
        return (erev(date) && date.dayOfWeek != java.time.DayOfWeek.SATURDAY) ||
            (date.dayOfWeek == java.time.DayOfWeek.THURSDAY && erev(date.plusDays(2)))
    }

    /** Next time at [minutes] past midnight on a day that [isDay], not on Shabbat / Yom Tov (nor after candle lighting before them). */
    fun nextSpecial(place: Place, minutes: Int, now: Date, maxDays: Int, isDay: (java.time.LocalDate) -> Boolean): Long? {
        val today = todayAt(place, now)
        for (d in 0..maxDays) {
            val date = today.plusDays(d.toLong())
            if (!isDay(date)) continue
            val at = date.atStartOfDay(place.zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()
            if (at <= now.time || com.siduri.app.prayer.isAssurBemelacha(date, place.israel)) continue
            if (com.siduri.app.prayer.isAssurBemelacha(date.plusDays(1), place.israel)) {
                val candles = ZmanimCalc.time(date, place, ZmanKey.CANDLES) ?: ZmanimCalc.time(date, place, ZmanKey.SUNSET)
                if (candles != null && at >= candles.time) continue
            }
            return at
        }
        return null
    }

    const val LEVANA = "extra:kiddush_levana"

    /** A night (at the chosen time) when קידוש לבנה can be said: inside its time, not on Shabbat / Yom Tov
     *  (מוצאי שבת after nightfall is fine), and not on the eve of one. Returns (time, end of that window). */
    fun levanaNight(place: Place, date: java.time.LocalDate, minutes: Int, from: Int): Pair<Long, Long>? {
        val at = date.atStartOfDay(place.zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()
        // this month's window, or the coming month's when the molad falls at the end of this one
        val sof = listOf(date, date.plusDays(5)).firstNotNullOfOrNull { d ->
            com.siduri.app.prayer.SpecialToday.levanaWindow(d, place.israel, from)
                ?.takeIf { at > it.first.time && at < it.second.time }?.second?.time
        } ?: return null
        if (com.siduri.app.prayer.isAssurBemelacha(date.plusDays(1), place.israel)) return null
        if (com.siduri.app.prayer.isAssurBemelacha(date, place.israel)) {
            val tzeit = ZmanimCalc.time(date, place, ZmanKey.TZEIT) ?: return null
            if (at < tzeit.time) return null
        }
        return at to sof
    }

    /** The next reminder: on each of the last two good nights before the end of the time. */
    fun nextLevana(place: Place, minutes: Int, from: Int, now: Date): Long? {
        val today = todayAt(place, now)
        for (d in 0..62) {
            val date = today.plusDays(d.toLong())
            val (at, sof) = levanaNight(place, date, minutes, from) ?: continue
            if (at <= now.time) continue
            val later = (1..16).count { levanaNight(place, date.plusDays(it.toLong()), minutes, from)?.second == sof }
            if (later < 2) return at
        }
        return null
    }

    private fun textIntent(context: Context, code: Int, prayerId: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, code, Intent(context, AlarmReceiver::class.java).setAction(ACTION_TEXT).putExtra("prayer", prayerId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notifyText(context: Context, prayerId: String) {
        val p = com.siduri.app.prayer.Prayers.byId(prayerId) ?: return
        val settings = SettingsRepo(context).getBlocking()
        val channel = channelFor(context, settings.reminderSound)
        val tap = PendingIntent.getActivity(
            context, 97 + prayerId.hashCode() % 50, MainActivity.intentFor(context, prayerId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val sound = soundUri(settings.reminderSound)
        val place = Place.from(settings)
        val nid = when (prayerId) { com.siduri.app.prayer.Prayers.HAMAN -> 502; LEVANA -> 504; else -> 503 }
        val text = when (prayerId) {
            com.siduri.app.prayer.Prayers.HAMAN -> "היום יום ג' בשבוע פרשת בשלח: אומרים פרשת המן, שנים מקרא ואחד תרגום"
            LEVANA -> com.siduri.app.prayer.SpecialToday.levanaOpen(place, Date(), settings.levanaFrom)
                ?.let { "סוף זמן קידוש לבנה: " + com.siduri.app.prayer.SpecialToday.whenText(it, place) } ?: "קידוש לבנה"
            else -> "היום ערב ראש חודש סיון: זמן תפילת השל\"ה"
        }
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(p.title)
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
            .let { ReminderActions.add(it, context, nid, p.title, text, prayerId, settings.snoozeMinutes) }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(nid, n) }
    }

    private fun omerIntent(context: Context, day: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, 3, Intent(context, AlarmReceiver::class.java).setAction(ACTION_OMER).putExtra("day", day),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notifyOmer(context: Context, day: Int) {
        if (day !in 1..49) return
        val settings = SettingsRepo(context).getBlocking()
        val channel = channelFor(context, settings.reminderSound)
        val tap = PendingIntent.getActivity(
            context, 98, MainActivity.intentFor(context, "svc:omer"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val sound = soundUri(settings.reminderSound)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("ספירת העומר")
            .setContentText(Omer.text(context, day, settings.nusach))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .apply {
                if (sound != null) setSound(sound, if (settings.reminderSound == "notification") android.media.AudioManager.STREAM_NOTIFICATION else android.media.AudioManager.STREAM_ALARM)
                if (settings.reminderSound != "silent") setVibrate(longArrayOf(0, 400, 200, 400))
            }
            .let { ReminderActions.add(it, context, 501, "ספירת העומר", Omer.text(context, day, settings.nusach), "svc:omer", settings.snoozeMinutes) }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(501, n) }
    }

    private fun tehillimIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 2, Intent(context, AlarmReceiver::class.java).setAction(ACTION_TEHILLIM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notifyTehillim(context: Context) {
        val settings = SettingsRepo(context).getBlocking()
        val place = Place.from(settings)
        val label = runCatching {
            com.siduri.app.prayer.Tehillim.portion(settings, todayAt(place, Date()), place.israel).first
        }.getOrDefault("")
        val channel = channelFor(context, settings.reminderSound)
        val tap = PendingIntent.getActivity(
            context, 99, MainActivity.intentFor(context, com.siduri.app.prayer.Tehillim.ID_DAILY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val sound = soundUri(settings.reminderSound)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("תהילים יומי")
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .apply {
                if (sound != null) setSound(sound, if (settings.reminderSound == "notification") android.media.AudioManager.STREAM_NOTIFICATION else android.media.AudioManager.STREAM_ALARM)
                if (settings.reminderSound != "silent") setVibrate(longArrayOf(0, 400, 200, 400))
            }
            .let { ReminderActions.add(it, context, 500, "תהילים יומי", label, com.siduri.app.prayer.Tehillim.ID_DAILY, settings.snoozeMinutes) }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(500, n) }
    }

    private fun tickIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 1, Intent(context, AlarmReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Which prayer a reminder's notification opens. */
    fun prayerFor(key: ZmanKey): String? = when (key) {
        ZmanKey.ALOS, ZmanKey.MISHEYAKIR, ZmanKey.SUNRISE, ZmanKey.SOF_SHMA_MGA, ZmanKey.SOF_SHMA_GRA,
        ZmanKey.SOF_TFILA_MGA, ZmanKey.SOF_TFILA_GRA -> "svc:shacharit"
        ZmanKey.CHATZOS, ZmanKey.MINCHA_GEDOLA, ZmanKey.MINCHA_KETANA, ZmanKey.PLAG, ZmanKey.SUNSET -> "svc:mincha"
        ZmanKey.TZEIT, ZmanKey.TZEIT_RT, ZmanKey.CHATZOS_LAYLA -> "svc:maariv"
        ZmanKey.CANDLES -> null
    }

    internal fun handle(context: Context, intent: Intent) {
        if (ReminderActions.handle(context, intent)) return
        if (intent.action == ACTION_REMINDER) notify(context, intent)
        if (intent.action == ACTION_TEHILLIM) notifyTehillim(context)
        if (intent.action == ACTION_TEXT) notifyText(context, intent.getStringExtra("prayer") ?: "")
        if (intent.action == ACTION_OMER) notifyOmer(context, intent.getIntExtra("day", 0))
        rescheduleAll(context)
    }

    private fun notify(context: Context, intent: Intent) {
        val key = intent.getStringExtra("zman")?.let { runCatching { ZmanKey.valueOf(it) }.getOrNull() } ?: return
        val min = intent.getIntExtra("min", 0)
        val time = intent.getLongExtra("time", 0L)
        val settings = SettingsRepo(context).getBlocking()
        val tz = TimeZone.getTimeZone(Place.from(settings).tz)
        val hhmm = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }.format(Date(time))
        val text = if (min > 0) "${key.label} בעוד $min דקות ($hhmm)" else "${key.label} עכשיו ($hhmm)"
        val channel = channelFor(context, settings.reminderSound)
        val open = prayerFor(key)
        val tap = PendingIntent.getActivity(
            context, key.ordinal + 100,
            if (open != null) MainActivity.intentFor(context, open)
            else Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val sound = soundUri(settings.reminderSound)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(key.label)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .apply {
                // before Android 8 the sound is set on each notification
                if (sound != null) setSound(sound, if (settings.reminderSound == "notification") android.media.AudioManager.STREAM_NOTIFICATION else android.media.AudioManager.STREAM_ALARM)
                if (settings.reminderSound != "silent") setVibrate(longArrayOf(0, 400, 200, 400))
            }
            .let { ReminderActions.add(it, context, key.ordinal + 1, key.label, text, open, settings.snoozeMinutes) }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(key.ordinal + 1, n) }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                Scheduler.handle(context.applicationContext, intent)
                Widgets.updateAll(context.applicationContext)
            } finally { pending.finish() }
        }
    }
}

/** Boot, clock and time-zone changes, app update: alarms are lost or stale. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                Scheduler.rescheduleAll(context.applicationContext)
                Widgets.updateAll(context.applicationContext)
            } finally { pending.finish() }
        }
    }
}

package com.siduri.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.runtime.DisposableEffect
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.siduri.app.data.AppSettings
import com.siduri.app.data.Reminder
import com.siduri.app.data.SettingsRepo
import com.siduri.app.reminders.Scheduler
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import com.siduri.app.zmanim.todayAt
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun ZmanimScreen(settings: AppSettings, repo: SettingsRepo, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val place = Place.from(settings)
    var offset by remember { mutableStateOf(0L) }
    val date = todayAt(place).plusDays(offset)
    val list = remember(place, date) { ZmanimCalc.zmanim(date, place) }
    val fmt = remember(place) { SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(place.tz) } }
    val now = Date()
    var editing by remember { mutableStateOf<Reminder?>(null) }

    fun saveReminders(block: (List<Reminder>) -> List<Reminder>) = scope.launch {
        repo.update { it.copy(reminders = block(it.reminders)) }
        Scheduler.rescheduleAll(context)
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun ensureNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    ScreenScaffold("זמני היום · ${place.name}", onBack) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { offset-- }) { Text("▸ אתמול") }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(ZmanimCalc.hebrewDate(date, place.israel), fontWeight = FontWeight.Bold)
                            Text("$date".split("-").reversed().joinToString("/"), fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { offset++ }) { Text("מחר ◂") }
                    }
                    Divider()
                }
                item {
                    Text(
                        "הזמנים אינם מדוייקים ואין לסמוך עליהם בצמצום",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                    Divider()
                }
                items(list) { z ->
                    val past = offset == 0L && z.time.before(now)
                    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(z.key.label, modifier = Modifier.weight(1f),
                            color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        Text(fmt.format(z.time), fontWeight = FontWeight.Bold,
                            color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    }
                    Divider()
                }
                item { SectionHeader("תזכורות") }
                item { ReminderSoundRow(settings, repo) }
                items(settings.reminders, key = { it.id }) { r ->
                    val key = runCatching { ZmanKey.valueOf(r.zman) }.getOrNull()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { editing = r }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(key?.label ?: r.zman)
                            Text("${r.minutesBefore} דקות לפני · ${daysLabel(r.days)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = r.enabled, onCheckedChange = { on ->
                            if (on) ensureNotifications()
                            saveReminders { l -> l.map { if (it.id == r.id) it.copy(enabled = on) else it } }
                        })
                    }
                    Divider()
                }
                item {
                    TextButton(onClick = {
                        editing = Reminder("r" + System.currentTimeMillis(), ZmanKey.SUNSET.name, 15, true)
                    }, modifier = Modifier.padding(8.dp)) { Text("+ הוספת תזכורת") }
                }
    }

    editing?.let { r ->
        ReminderDialog(
            initial = r,
            isNew = settings.reminders.none { it.id == r.id },
            onDismiss = { editing = null },
            onDelete = { saveReminders { l -> l.filterNot { it.id == r.id } }; editing = null },
            onSave = { nr ->
                if (nr.enabled) ensureNotifications()
                saveReminders { l -> if (l.any { it.id == nr.id }) l.map { if (it.id == nr.id) nr else it } else l + nr }
                editing = null
            },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ReminderDialog(
    initial: Reminder,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (Reminder) -> Unit,
) {
    var zman by remember { mutableStateOf(runCatching { ZmanKey.valueOf(initial.zman) }.getOrDefault(ZmanKey.SUNSET)) }
    var minutes by remember { mutableStateOf(initial.minutesBefore) }
    var days by remember { mutableStateOf(initial.days) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "תזכורת חדשה" else "עריכת תזכורת") },
        text = {
            Column {
                StepperRow("דקות לפני", "$minutes", onMinus = { minutes = (minutes - 5).coerceAtLeast(0) }, onPlus = { minutes = (minutes + 5).coerceAtMost(180) })
                Text("ימים", modifier = Modifier.padding(top = 4.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                ) {
                    (1..7).forEach { d ->
                        Chip(DAY_NAMES[d - 1], d in days) { days = if (d in days) (days - d).ifEmpty { days } else days + d }
                    }
                }
                Text("לפני:", modifier = Modifier.padding(top = 6.dp))
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(ZmanKey.entries.toList()) { k ->
                        Text(
                            k.label + if (k == zman) "  ✓" else "",
                            fontWeight = if (k == zman) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.fillMaxWidth().clickable { zman = k }.padding(vertical = 7.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(zman = zman.name, minutesBefore = minutes, enabled = true, days = days)) }) { Text("שמירה") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text("מחיקה") }
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        },
    )
}

/** Sound for all reminders: alarm tone, notification tone, any ringtone on the device, or silent. */
@Composable
private fun ReminderSoundRow(settings: AppSettings, repo: SettingsRepo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cur = settings.reminderSound
    fun set(v: String) = scope.launch {
        repo.update { it.copy(reminderSound = v) }
        Scheduler.channelFor(context, v)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        @Suppress("DEPRECATION")
        val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (res.resultCode == Activity.RESULT_OK && uri != null) set(uri.toString())
    }
    val custom = cur !in listOf("alarm", "notification", "silent")
    val customName = remember(cur) {
        if (!custom) null else runCatching { RingtoneManager.getRingtone(context, Uri.parse(cur))?.getTitle(context) }.getOrNull() ?: "צליל שנבחר"
    }
    var playing by remember { mutableStateOf<Ringtone?>(null) }
    DisposableEffect(Unit) { onDispose { playing?.stop() } }
    ChoiceRow(
        "צליל תזכורת",
        listOf("alarm" to "שעון מעורר", "notification" to "התראה", "silent" to "שקט") + (if (custom) listOf(cur to (customName ?: "")) else emptyList()),
        cur,
        icon = Icons.Filled.NotificationsActive,
    ) { set(it) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = {
            val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_RINGTONE)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "צליל תזכורת")
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Scheduler.soundUri(cur))
            runCatching { picker.launch(i) }
        }) { Text("בחירת צליל…") }
        TextButton(onClick = {
            if (playing?.isPlaying == true) { playing?.stop(); playing = null }
            else playing = Scheduler.preview(context, cur)
        }, enabled = cur != "silent") { Text(if (playing?.isPlaying == true) "עצירה" else "השמעה") }
    }
    Divider()
}

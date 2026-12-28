package com.siduri.app.reminders

import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.siduri.app.data.SettingsRepo
import com.siduri.app.ui.SiduriTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** "זמן אחר" on a reminder: remind again in a few minutes or at a chosen time. */
class SnoozeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = SettingsRepo(this).getBlocking()
        val title = intent.getStringExtra("title") ?: ""
        fun done(at: Long) {
            ReminderActions.later(applicationContext, intent, at)
            val hhmm = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(at))
            android.widget.Toast.makeText(this, "התזכורת תחזור ב־$hhmm", android.widget.Toast.LENGTH_SHORT).show()
            finish()
        }
        setContent {
            SiduriTheme(settings.theme, settings.uiColor) {
                AlertDialog(
                    onDismissRequest = { finish() },
                    confirmButton = { TextButton(onClick = { finish() }) { Text("ביטול") } },
                    title = { Text("להזכיר שוב: $title") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            for (m in listOf(5, 10, 15, 30, 60, 120)) {
                                TextButton(onClick = { done(System.currentTimeMillis() + m * 60_000L) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(if (m < 60) "בעוד $m דקות" else if (m == 60) "בעוד שעה" else "בעוד שעתיים")
                                }
                            }
                            TextButton(onClick = {
                                val now = LocalTime.now()
                                TimePickerDialog(this@SnoozeActivity, { _, h, min ->
                                    val zone = ZoneId.systemDefault()
                                    var t = LocalDate.now().atTime(h, min).atZone(zone)
                                    if (!t.toInstant().isAfter(java.time.Instant.now())) t = t.plusDays(1)
                                    done(t.toInstant().toEpochMilli())
                                }, now.hour, now.minute, true).show()
                            }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text("בשעה מסוימת…") }
                        }
                    },
                )
            }
        }
    }
}

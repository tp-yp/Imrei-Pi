package com.siduri.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.lifecycleScope
import com.siduri.app.data.SettingsRepo
import com.siduri.app.prayer.DayModel
import com.siduri.app.ui.Divider
import com.siduri.app.ui.SiduriTheme
import com.siduri.app.zmanim.ZmanimCalc
import kotlinx.coroutines.launch

/** Shown when the Hebrew date widget is added: the day only, or the day and the month. */
class DateWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val settings = SettingsRepo(this).getBlocking()
        val day = DayModel.compute(settings)
        val options = listOf(
            "day" to "היום בחודש: " + ZmanimCalc.hebrewDay(day.hebrewDay, day.place.israel, false),
            "month" to "יום וחודש: " + ZmanimCalc.hebrewDay(day.hebrewDay, day.place.israel, true),
        )
        setContent {
            SiduriTheme("system", settings.uiColor) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.systemBarsPadding()) {
                        Text("מה יציג הווידג'ט?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(12.dp))
                        options.forEach { (key, label) ->
                            Text(label, modifier = Modifier.fillMaxWidth().clickable { pick(widgetId, key) }.padding(horizontal = 14.dp, vertical = 13.dp))
                            Divider()
                        }
                    }
                }
            }
        }
    }

    private fun pick(widgetId: Int, show: String) {
        lifecycleScope.launch {
            val glanceId = GlanceAppWidgetManager(this@DateWidgetConfigActivity).getGlanceIdBy(widgetId)
            updateAppWidgetState(this@DateWidgetConfigActivity, glanceId) { it[HebrewDateWidget.SHOW_KEY] = show }
            HebrewDateWidget().update(this@DateWidgetConfigActivity, glanceId)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}

package com.siduri.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siduri.app.data.AppSettings
import com.siduri.app.data.AutoRule
import com.siduri.app.data.SettingsRepo
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.allPrayers
import com.siduri.app.prayer.findPrayer
import kotlinx.coroutines.launch

internal val DAY_NAMES = listOf("א׳", "ב׳", "ג׳", "ד׳", "ה׳", "ו׳", "ש׳")

fun hm(min: Int) = "%02d:%02d".format(min / 60, min % 60)

fun daysLabel(days: Set<Int>): String = when {
    days.size == 7 -> "כל יום"
    days == setOf(1, 2, 3, 4, 5, 6) -> "א׳–ו׳"
    days == setOf(1, 2, 3, 4, 5) -> "א׳–ה׳"
    days.isEmpty() -> "אף יום"
    else -> days.sorted().joinToString(" ") { DAY_NAMES[it - 1] }
}

@Composable
fun RulesScreen(settings: AppSettings, repo: SettingsRepo, reader: ReaderWeb, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<AutoRule?>(null) }
    fun save(block: (List<AutoRule>) -> List<AutoRule>) = scope.launch { repo.update { it.copy(rules = block(it.rules)) } }

    ScreenScaffold("פתיחה אוטומטית", onBack) {
                item {
                    Text(
                        "בפתיחת האפליקציה בימים ובשעות שהוגדרו, התפילה תיפתח ישירות במצב התצוגה שנבחר.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                items(settings.rules, key = { it.id }) { r ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { editing = r }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(findPrayer(settings, r.prayerId)?.title ?: r.prayerId, fontWeight = FontWeight.SemiBold)
                            Text("${daysLabel(r.days)} · ${if (r.anyTime) "תמיד" else "${hm(r.startMin)}–${hm(r.endMin)}"}" + (r.section?.let { " · $it" } ?: ""), fontSize = 12.sp, maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = r.enabled, onCheckedChange = { on -> save { l -> l.map { if (it.id == r.id) it.copy(enabled = on) else it } } })
                    }
                    Divider()
                }
                item {
                    TextButton(onClick = {
                        editing = AutoRule("a" + System.currentTimeMillis(), "svc:shacharit", setOf(1, 2, 3, 4, 5, 6), 6 * 60, 9 * 60)
                    }, modifier = Modifier.padding(8.dp)) { Text("+ הוספת כלל") }
                }
    }

    editing?.let { r ->
        RuleDialog(
            settings = settings,
            reader = reader,
            initial = r,
            isNew = settings.rules.none { it.id == r.id },
            onDismiss = { editing = null },
            onDelete = { save { l -> l.filterNot { it.id == r.id } }; editing = null },
            onSave = { nr ->
                save { l -> if (l.any { it.id == nr.id }) l.map { if (it.id == nr.id) nr else it } else l + nr }
                editing = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleDialog(
    settings: AppSettings,
    reader: ReaderWeb,
    initial: AutoRule,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (AutoRule) -> Unit,
) {
    var r by remember { mutableStateOf(initial) }
    var pickPrayer by remember { mutableStateOf(false) }
    var pickSection by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "כלל חדש" else "עריכת כלל") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LinkRow("תפילה", findPrayer(settings, r.prayerId)?.title) { pickPrayer = true }
                LinkRow("פתיחה בקטע", r.section ?: "תחילת התפילה") { pickSection = true }
                Text("ימים", modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..7).forEach { d ->
                        Chip(DAY_NAMES[d - 1], d in r.days) { r = r.copy(days = if (d in r.days) r.days - d else r.days + d) }
                    }
                }
                ChoiceRow("מתי", listOf(false to "בשעות", true to "תמיד"), r.anyTime) { r = r.copy(anyTime = it) }
                if (r.anyTime) Text("בכל פתיחה של התפילה בימים אלה. כלל עם שעות לאותה תפילה גובר עליו.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else {
                    TimeRow("משעה", r.startMin) { r = r.copy(startMin = it) }
                    TimeRow("עד שעה", r.endMin) { r = r.copy(endMin = it) }
                }
                ChoiceRow("ערכת נושא", listOf<Pair<String?, String>>(null to "כרגיל", "light" to "בהיר", "dark" to "כהה"), r.theme) {
                    r = r.copy(theme = it)
                }
                StepperRow("גודל גופן", r.fontSize?.toString() ?: "כרגיל", onMinus = { r = r.copy(fontSize = r.fontSize?.let { if (it <= 14) null else it - 2 }) }, onPlus = { r = r.copy(fontSize = ((r.fontSize ?: 20) + 2).coerceAtMost(60)) })
                ChoiceRow("גלילה אוטומטית", listOf<Pair<Boolean?, String>>(null to "כרגיל", true to "פעילה", false to "כבויה"), r.autoScroll) {
                    r = r.copy(autoScroll = it)
                }
                StepperRow("בהירות המסך", r.brightness?.let { brightLabel(it) } ?: "כרגיל",
                    onMinus = { r = r.copy(brightness = r.brightness?.let { b -> if (b <= 5) null else brightStep(b, -1) }) },
                    onPlus = { r = r.copy(brightness = brightStep(r.brightness ?: 0, 1)) })
                StepperRow("עמעום נוסף", r.dim?.let { dimLabel(it) } ?: "כרגיל",
                    onMinus = { r = r.copy(dim = r.dim?.let { d -> if (d <= 0) null else dimStep(d, -1) }) },
                    onPlus = { r = r.copy(dim = dimStep(r.dim ?: 0, 1)) })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(r) }) { Text("שמירה") } },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text("מחיקה") }
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        },
    )
    if (pickPrayer) PrayerPicker(settings, onDismiss = { pickPrayer = false }) {
        if (it != r.prayerId) r = r.copy(prayerId = it, section = null)
        pickPrayer = false
    }
    if (pickSection) SectionPicker(settings, reader, r.prayerId, onDismiss = { pickSection = false }) {
        r = r.copy(section = it); pickSection = false
    }
}

/** Lists the headings of the chosen prayer, as it reads today, so the rule can open at one of them. */
@Composable
private fun SectionPicker(settings: AppSettings, reader: ReaderWeb, prayerId: String, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    var items by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    LaunchedEffect(prayerId) {
        val p = findPrayer(settings, prayerId) ?: run { items = emptyList(); return@LaunchedEffect }
        val day = DayModel.compute(settings)
        val c = readerColors(settings, false)
        reader.navFor(openJson(settings, c, p, day.dateFor(p), day.place.israel, false)) { items = it }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
        title = { Text("פתיחה בקטע") },
        text = {
            val list = items
            if (list == null) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else LazyColumn {
                item {
                    Text("תחילת התפילה", fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(null) }.padding(vertical = 9.dp))
                }
                if (list.isEmpty()) item {
                    Text("אין כותרות בתפילה זו", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 9.dp))
                }
                items(list) { (raw, shown) ->
                    Text(shown, modifier = Modifier.fillMaxWidth().clickable { onPick(raw.replace(Regex("[\u0591-\u05C7]"), "").trim()) }.padding(vertical = 9.dp))
                }
            }
        },
    )
}

@Composable
fun PrayerPicker(settings: AppSettings, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
        title = { Text("בחירת תפילה") },
        text = {
            LazyColumn {
                items(allPrayers(settings)) { p ->
                    Text(p.title, modifier = Modifier.fillMaxWidth().clickable { onPick(p.id) }.padding(vertical = 9.dp))
                }
            }
        },
    )
}

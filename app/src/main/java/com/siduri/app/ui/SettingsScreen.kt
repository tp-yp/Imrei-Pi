package com.siduri.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TouchApp
import com.siduri.app.prayer.Tehillim
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.FormatLineSpacing
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.siduri.app.data.AppSettings
import com.siduri.app.data.SettingsRepo
import com.siduri.app.reminders.Scheduler
import com.siduri.app.widget.Widgets
import com.siduri.app.zmanim.Cities
import com.siduri.app.zmanim.Place
import kotlinx.coroutines.launch
import java.io.File
import java.util.TimeZone

val TEXT_COLORS = listOf(
    0xFF000000.toInt(), 0xFF1B1B1B.toInt(), 0xFF3B2A14.toInt(), 0xFF0D2A4A.toInt(),
    0xFFFFFFFF.toInt(), 0xFFE8E6E3.toInt(), 0xFFF3E5C0.toInt(), 0xFFFFD27A.toInt(),
)
val INSTR_COLORS = listOf(
    0xFF6B5B3E.toInt(), 0xFF8A5A00.toInt(), 0xFF9E2B25.toInt(), 0xFF1F5F8B.toInt(),
    0xFF2E7D32.toInt(), 0xFF757575.toInt(), 0xFFB3A48A.toInt(), 0xFF7FB3D5.toInt(),
)

fun fontLabel(s: AppSettings): String = when {
    s.fontFile.isNotBlank() -> File(s.fontFile).nameWithoutExtension
    s.fontFamily.isBlank() -> "גופן המערכת"
    else -> BUNDLED_FONTS.firstOrNull { it.family == s.fontFamily }?.label ?: s.fontFamily
}

private val SETTINGS_TABS = listOf("תצוגה", "בזמן התפילה", "נוסח", "גלילה ומקשים", "כללים", "זמנים ותזכורות", "תהילים", "תפריט", "גיבוי ואודות")

/** Search index: every setting's label, plus a few other words people may type, and the tab it is on. */
private val SETTINGS_INDEX: List<Triple<String, Int, String>> = listOf(
    Triple("נודניק (דקות)", 5, "נודניק דחייה תזכורת שוב"),
    Triple("סימניות", 7, "סימנייה מיקום קטע"),
    Triple("המשך מהמקום שעצרת", 1, "המשך מיקום עצירה סימניה"), Triple("רשימת שמות לתפילה", 1, "חולים רפואה רפאנו שמות"),
    Triple("תזכורת לקידוש לבנה", 5, "ברכת הלבנה ירח"), Triple("מה מיוחד היום", 7, "יעלה ויבוא תחנון טל ומטר"),
    Triple("ערכת נושא", 0, "כהה בהיר לילה"), Triple("צבעי הממשק", 0, "צבע טפט ערכה"), Triple("צבע הטקסט", 0, ""),
    Triple("צבע הנחיות והערות", 0, "הוראות"), Triple("גודל גופן", 0, "גדול קטן"), Triple("גופן", 0, "פונט"),
    Triple("ריווח שורות", 0, ""), Triple("שוליים", 0, ""), Triple("יישור", 0, "ימין שני הצדדים"), Triple("ניקוד", 0, ""),
    Triple("טעמי המקרא", 0, "טעמים"), Triple("הצגת שם ה׳", 0, "שם השם"), Triple("הצגת הנחיות", 0, "הוראות הערות הסתרה"),
    Triple("מסך מלא בתפילה", 1, ""), Triple("שעון בפינה במסך מלא", 1, "שעה"), Triple("שורת המצב במקום השעון", 1, "שעה שעון סוללה התראות מסך מלא"), Triple("השארת המסך דלוק בתפילה", 1, "כיבוי מסך"),
    Triple("בהירות המסך בתפילה", 1, "תאורה חשוך"), Triple("עמעום נוסף בתפילה", 1, "חושך כהה תאורה בהירות"),
    Triple("מצב הטלפון בזמן תפילה", 1, "שקט רטט צלצול השתקה"),
    Triple("רטט כשאין תזוזה", 1, "ערנות שמירת ערנות"), Triple("גם בזמן גלילה אוטומטית", 1, "ערנות רטט"), Triple("באילו תפילות", 1, "ערנות"), Triple("אחרי כמה דקות", 1, "ערנות"),
    Triple("משך הרטט (שניות)", 1, "ערנות"),
    Triple("נוסח", 2, "אשכנז ספרד עדות המזרח ספרדי"), Triple("תפילה עם מניין / ביחידות", 2, "מנין יחיד"),
    Triple("נוסח המתפלל", 2, "איש אישה"), Triple("פורים", 2, "שושן פורים מוקפות ירושלים"), Triple("פסוקים עם טעמי המקרא", 2, "טעמים פסוקי דזמרא תיקון חצות קריאת שמע"),
    Triple("גלילה אוטומטית בפתיחת תפילה", 3, ""), Triple("מהירות גלילה", 3, ""), Triple("נגיעה עוצרת את הגלילה", 3, "השהיה גלילה אוטומטית מגע"),
    Triple("מקשי עוצמת הקול", 3, "ווליום דפדוף מהירות"), Triple("דפדוף בנגיעה במסך", 3, "מגע"),
    Triple("שורות בכל לחיצה", 3, "חצים"), Triple("מקשי המספרים לגלילה", 3, "ספרות"),
    Triple("כללים לפתיחה אוטומטית", 4, "כלל פתיחה אוטומטית קטע"),
    Triple("עיר", 5, "מיקום"), Triple("מיקום נוכחי (GPS)", 5, "מיקום"), Triple("זמני היום ותזכורות", 5, "צליל התראה תזכורת"),
    Triple("תזכורת לספירת העומר", 5, "עומר ספירה"), Triple("תזכורת לפרשת המן", 5, "בשלח פרנסה"), Triple("תזכורת לתפילת השל\"ה", 5, "של\"ה סיון שלה"),
    Triple("חלוקת תהילים", 6, "תהלים יומי חודשי שבועי ספרים פרקים"), Triple("תזכורת לתהילים היומי", 6, "תהלים"),
    Triple("סדר התפילות בתפריט", 7, "תפריט ראשי הסתרה"), Triple("תפילות אישיות", 7, "הוספת תפילה"),
    Triple("שמירת גיבוי לקובץ", 8, "גיבוי ייצוא העברה"), Triple("שחזור מקובץ גיבוי", 8, "גיבוי ייבוא העברה"),
    Triple("אודות", 8, "קרדיט גרסה יומן שינויים"),
)

private fun searchSettings(q: String): List<Pair<String, Int>> {
    val words = q.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    return SETTINGS_INDEX.filter { (label, _, extra) -> words.all { w -> label.contains(w) || extra.contains(w) } }.map { it.first to it.second }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    repo: SettingsRepo,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onZmanim: () -> Unit,
    onHomeOrder: () -> Unit,
    onCustom: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val s = settings
    fun save(block: (AppSettings) -> AppSettings) = scope.launch {
        repo.update(block)
        Widgets.updateAll(context)
    }
    var cityDialog by remember { mutableStateOf(false) }
    var namesDialog by remember { mutableStateOf(false) }
    var bookmarksDialog by remember { mutableStateOf(false) }
    var fontDialog by remember { mutableStateOf(false) }
    var showPreview by rememberSaveable { mutableStateOf(true) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { searchSettings(query) }
    val showTabs = !(searching && query.isNotBlank())
    var alertPick by remember { mutableStateOf(false) }

    val omerPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val backupOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = runCatching {
                val json = com.siduri.app.data.SettingsBackup.export(context)
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray()) }
            }.isSuccess
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                Toast.makeText(context, if (ok) "הגיבוי נשמר" else "שמירת הגיבוי נכשלה", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val backupIn = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ok = runCatching {
                val json = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                com.siduri.app.data.SettingsBackup.restore(context, json)
                Scheduler.rescheduleAll(context)
                Widgets.updateAll(context)
            }.isSuccess
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                Toast.makeText(context, if (ok) "ההגדרות שוחזרו" else "הקובץ אינו גיבוי של אמרי פי", Toast.LENGTH_LONG).show()
            }
        }
    }
    val locPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) locate(context) { loc -> save { it.withLocation(loc) }; scope.launch { Scheduler.rescheduleAll(context) } }
        else Toast.makeText(context, "אין הרשאת מיקום", Toast.LENGTH_SHORT).show()
    }

    ScreenScaffold(
        title = "הגדרות",
        onBack = onBack,
        actions = {
            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                Icon(if (searching) Icons.Filled.Close else Icons.Filled.Search, contentDescription = "חיפוש בהגדרות")
            }
            IconButton(onClick = { showPreview = !showPreview }) {
                Icon(if (showPreview) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "תצוגה מקדימה")
            }
        },
        top = {
            if (searching) {
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                androidx.compose.material3.OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("חיפוש בהגדרות") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                        .focusRequester(focus),
                )
            }
            if (showTabs) ScrollableTabRow(
                selectedTabIndex = tab,
                edgePadding = 4.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                SETTINGS_TABS.forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i },
                        text = { Text(t, maxLines = 1) })
                }
            }
            // the preview matters only where display and content are set
            if (showTabs && showPreview && (tab == 0 || tab == 2)) PreviewBox(s)
        },
    ) {
        if (!showTabs) {
            if (results.isEmpty()) item {
                Text("לא נמצאו הגדרות", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
            items(results) { (label, t) ->
                LinkRow(label, "בטאב ${SETTINGS_TABS[t]}") { tab = t; searching = false; query = "" }
            }
        }

        if (showTabs && tab == 0) group("צבעים וערכה", key = "t0-צבעים וערכה") {
            ChoiceRow("ערכת נושא", listOf("system" to "מערכת", "light" to "בהיר", "dark" to "כהה"), s.theme, Icons.Filled.Brightness6) { v ->
                save { it.copy(theme = v) }
            }
            Divider()
            UiColorRow(s.uiColor) { v -> save { it.copy(uiColor = v) } }
            Divider()
            ColorRow("צבע הטקסט", TEXT_COLORS, s.textColor, Icons.Filled.Palette) { v -> save { it.copy(textColor = v) } }
            Divider()
            ColorRow("צבע הנחיות והערות", INSTR_COLORS, s.instrColor, Icons.Filled.ColorLens) { v -> save { it.copy(instrColor = v) } }
        }

        if (showTabs && tab == 0) group("טקסט", key = "t0-טקסט") {
            StepperRow("גודל גופן", "${s.fontSize}", icon = Icons.Filled.FormatSize,
                onMinus = { save { it.copy(fontSize = (it.fontSize - 1).coerceAtLeast(12)) } },
                onPlus = { save { it.copy(fontSize = (it.fontSize + 1).coerceAtMost(60)) } })
            Divider()
            LinkRow("גופן", fontLabel(s), Icons.Filled.FontDownload) { fontDialog = true }
            Divider()
            StepperRow("ריווח שורות", String.format("%.1f", s.lineHeight), icon = Icons.Filled.FormatLineSpacing,
                onMinus = { save { it.copy(lineHeight = ((it.lineHeight * 10 + 0.5f).toInt() - 1).coerceAtLeast(10) / 10f) } },
                onPlus = { save { it.copy(lineHeight = ((it.lineHeight * 10 + 0.5f).toInt() + 1).coerceAtMost(30) / 10f) } })
            Divider()
            StepperRow("שוליים", "${s.margin}",
                onMinus = { save { it.copy(margin = (it.margin - 2).coerceAtLeast(0)) } },
                onPlus = { save { it.copy(margin = (it.margin + 2).coerceAtMost(40)) } })
            Divider()
            ChoiceRow("יישור", listOf("right" to "לימין", "justify" to "לשני הצדדים"), s.align, Icons.AutoMirrored.Filled.FormatAlignRight) { v ->
                save { it.copy(align = v) }
            }
            Divider()
            SwitchRow("ניקוד", s.nikud) { v -> save { it.copy(nikud = v) } }
            Divider()
            SwitchRow("טעמי המקרא", s.teamim && s.nikud, sub = "בפסוקים שיש בהם טעמים") { v -> save { it.copy(teamim = v) } }
            Divider()
            ChoiceRow("הצגת שם ה׳", listOf("yy" to "יְיָ", "yedovid" to "יְדֹוָד", "hashem" to "ה׳", "source" to "ככתוב"), s.divineName) { v ->
                save { it.copy(divineName = v) }
            }
            Divider()
            SwitchRow("הצגת הנחיות", !s.hideInstr, sub = "הוראות והערות בתוך התפילה, כמו \"אומרים בעמידה\"") { v -> save { it.copy(hideInstr = !v) } }
        }

        if (showTabs && tab == 1) group("מסך", key = "t1-מסך") {
            SwitchRow("מסך מלא בתפילה", s.fullScreen, sub = "הסתרת שורת המצב והניווט", icon = Icons.Filled.Fullscreen) { v ->
                save { it.copy(fullScreen = v) }
            }
            Divider()
            SwitchRow("שעון בפינה במסך מלא", s.clock, icon = Icons.Filled.AccessTime) { v -> save { it.copy(clock = v) } }
            Divider()
            SwitchRow("שורת המצב במקום השעון", s.statusBar,
                sub = "במסך מלא: השורה העליונה של המכשיר (שעון, סוללה והתראות) נשארת מוצגת, ורק סרגל הניווט מוסתר") { v ->
                save { it.copy(statusBar = v) }
            }
            Divider()
            SwitchRow("השארת המסך דלוק בתפילה", s.keepScreenOn, icon = Icons.Filled.LightMode) { v -> save { it.copy(keepScreenOn = v) } }
            Divider()
            StepperRow("בהירות המסך בתפילה", brightLabel(s.readerBrightness), sub = "100% = הבהירות המרבית של המסך, גם אם במכשיר נקבעה פחות",
                onMinus = { save { it.copy(readerBrightness = brightStep(it.readerBrightness, -1)) } },
                onPlus = { save { it.copy(readerBrightness = brightStep(it.readerBrightness, 1)) } })
            Divider()
            StepperRow("עמעום נוסף בתפילה", dimLabel(s.readerDim), sub = "מחשיך את התפילה יותר מהמינימום של המכשיר, לחדר חשוך",
                onMinus = { save { it.copy(readerDim = dimStep(it.readerDim, -1)) } },
                onPlus = { save { it.copy(readerDim = dimStep(it.readerDim, 1)) } })
        }

        if (showTabs && tab == 1) group("בתוך התפילה", key = "t1-בתוך") {
            SwitchRow("המשך מהמקום שעצרת", s.resumePlace,
                sub = "תפילה שיצאת באמצעה תיפתח באותה נקודה. תפילות היום: באותו יום ועד 3 שעות; טקסטים קבועים: תמיד",
                icon = Icons.Filled.Bookmark) { v -> save { it.copy(resumePlace = v) } }
            Divider()
            LinkRow("רשימת שמות לתפילה", s.sickNames.lines().map { it.trim() }.filter { it.isNotEmpty() }
                .joinToString(", ").ifBlank { "השמות יופיעו בברכת רפאנו ובתפילה לחולה" }, Icons.Filled.Favorite) { namesDialog = true }
        }

        if (showTabs && tab == 1) group("צלצול", key = "t1-צלצול") {
            ChoiceRow("מצב הטלפון בזמן תפילה", listOf("off" to "ללא שינוי", "vibrate" to "רטט", "silent" to "שקט"), s.quietMode,
                Icons.Filled.NotificationsActive) { v ->
                if (QuietMode.needsAccess(context, v)) {
                    Toast.makeText(context, "יש לאשר לאמרי פי גישה ל\"נא לא להפריע\"", Toast.LENGTH_LONG).show()
                    runCatching { context.startActivity(QuietMode.accessIntent()) }
                }
                save { it.copy(quietMode = v) }
            }
            Text("חוזר למצב הקודם כשיוצאים מהתפילה או מהאפליקציה", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }

        if (showTabs && tab == 1) group("שמירת ערנות", key = "t1-שמירת ערנות") {
            SwitchRow("רטט כשאין תזוזה", s.alert, sub = "אם לא גללת ולא נגעת זמן מה, הטלפון ירטוט עד שתזיז. אפשר גם להפעיל מהסרגל.",
                icon = Icons.Filled.Vibration) { v -> save { it.copy(alert = v) } }
            Divider()
            SwitchRow("גם בזמן גלילה אוטומטית", s.alertAuto, sub = "הגלילה עצמה אינה נחשבת תזוזה. נגיעה במסך או מקש מאפסים את הזמן") { v ->
                save { it.copy(alertAuto = v) }
            }
            Divider()
            ChoiceRow("באילו תפילות", listOf(true to "בכולן", false to "בתפילות נבחרות"), s.alertAll) { v -> save { it.copy(alertAll = v) } }
            if (!s.alertAll) {
                Divider()
                LinkRow("בחירת תפילות", if (s.alertPrayers.isEmpty()) "לא נבחרו" else
                    com.siduri.app.prayer.allPrayers(s).filter { it.id in s.alertPrayers }.joinToString(", ") { it.title }) { alertPick = true }
            }
            Divider()
            StepperRow("אחרי כמה דקות", "${s.alertMinutes}", icon = Icons.Filled.Timer,
                onMinus = { save { it.copy(alertMinutes = (it.alertMinutes - 1).coerceAtLeast(1)) } },
                onPlus = { save { it.copy(alertMinutes = (it.alertMinutes + 1).coerceAtMost(30)) } })
            Divider()
            StepperRow("משך הרטט (שניות)", "${s.alertSeconds}", sub = "נעצר מיד כשמזיזים", icon = Icons.Filled.Vibration,
                onMinus = { save { it.copy(alertSeconds = (it.alertSeconds - 1).coerceAtLeast(1)) } },
                onPlus = { save { it.copy(alertSeconds = (it.alertSeconds + 1).coerceAtMost(60)) } })
        }

        if (showTabs && tab == 2) group(null, key = "t2-main") {
            ChoiceRow("נוסח", listOf("ashkenaz" to "אשכנז", "sfard" to "ספרד", "edot_mizrach" to "עדות המזרח"), s.nusach) { v ->
                save { it.copy(nusach = v) }
            }
            Divider()
            ChoiceRow("תפילה", listOf(true to "עם מניין", false to "ביחידות"), s.withMinyan) { v -> save { it.copy(withMinyan = v) } }
            Divider()
            ChoiceRow("נוסח המתפלל", listOf("male" to "איש", "female" to "אישה"), s.gender) { v -> save { it.copy(gender = v) } }
            Divider()
            ChoiceRow("פורים", listOf("fourteenth" to "י״ד", "fifteenth" to "ט״ו (מוקפות)", "both" to "שניהם"), s.purimDate) { v ->
                save { it.copy(purimDate = v) }
            }
            Divider()
            SwitchRow("פסוקים עם טעמי המקרא", s.teamimPsukei,
                sub = "פסוקי דזמרא (בנוסח אשכנז), ובכל הנוסחים: קריאת שמע, תיקון חצות, העקדה, שיר של יום, מגילות ועוד") { v -> save { it.copy(teamimPsukei = v) } }
        }

        if (showTabs && tab == 3) group("גלילה אוטומטית", key = "t3-גלילה אוטומטית") {
            SwitchRow("גלילה אוטומטית בפתיחת תפילה", s.autoScroll) { v -> save { it.copy(autoScroll = v) } }
            Divider()
            StepperRow("מהירות גלילה", "${s.scrollSpeed}", icon = Icons.Filled.Speed,
                onMinus = { save { it.copy(scrollSpeed = (it.scrollSpeed - 1).coerceAtLeast(1)) } },
                onPlus = { save { it.copy(scrollSpeed = (it.scrollSpeed + 1).coerceAtMost(10)) } })
            Divider()
            SwitchRow("נגיעה עוצרת את הגלילה", s.tapPause,
                sub = "בגלילה אוטומטית: נגיעה במסך עוצרת, נגיעה נוספת ממשיכה. לחיצה ארוכה פותחת את הסרגל",
                icon = Icons.Filled.TouchApp) { v -> save { it.copy(tapPause = v) } }
        }

        if (showTabs && tab == 3) group("מקשים ומגע", key = "t3-מקשים ומגע") {
            ChoiceRow("מקשי עוצמת הקול", listOf("page" to "דפדוף", "speed" to "מהירות גלילה", "off" to "עוצמת קול"), s.volumeKeys,
                icon = Icons.AutoMirrored.Filled.VolumeUp) { v -> save { it.copy(volumeKeys = v) } }
            Divider()
            SwitchRow("דפדוף בנגיעה במסך", s.tapPage, sub = "נגיעה בחלק העליון / התחתון של המסך מדפדפת. כבוי: כל נגיעה פותחת את הסרגל",
                icon = Icons.Filled.TouchApp) { v -> save { it.copy(tapPage = v) } }
            Divider()
            StepperRow("שורות בכל לחיצה", "${s.keyScrollLines}", sub = "חץ למעלה/למטה", icon = Icons.Filled.SwapVert,
                onMinus = { save { it.copy(keyScrollLines = (it.keyScrollLines - 1).coerceAtLeast(1)) } },
                onPlus = { save { it.copy(keyScrollLines = (it.keyScrollLines + 1).coerceAtMost(30)) } })
            Divider()
            SwitchRow("מקשי המספרים לגלילה", s.digitSpeedKeys, sub = "1–9 מפעיל גלילה במהירות זו, 0 עוצר", icon = Icons.Filled.Keyboard) { v ->
                save { it.copy(digitSpeedKeys = v) }
            }
            Divider()
            KeyHelp(s)
        }

        if (showTabs && tab == 4) group(null, key = "t4-main") {
            Text("כלל פותח תפילה מעצמו כשנכנסים לאפליקציה בשעות שקבעתם, בקטע ובתצוגה שבחרתם. כלל \"תמיד\" חל בכל פתיחה של אותה תפילה.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp))
            Divider()
            LinkRow("כללים לפתיחה אוטומטית", "${s.rules.count { it.enabled }} כללים פעילים", Icons.Filled.Timer, onRules)
        }

        if (showTabs && tab == 5) group("מיקום", key = "t5-מיקום") {
            LinkRow("עיר", Place.from(s).name, Icons.Filled.LocationOn) { cityDialog = true }
            Divider()
            LinkRow("מיקום נוכחי (GPS)", "לחישוב זמנים מדויק לפי המכשיר", Icons.Filled.MyLocation) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    locate(context) { loc -> save { it.withLocation(loc) }; scope.launch { Scheduler.rescheduleAll(context) } }
                } else locPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }

        if (showTabs && tab == 5) group("זמנים ותזכורות", key = "t5-זמנים ותזכורות") {
            LinkRow("זמני היום ותזכורות", null, Icons.Filled.Schedule, onZmanim)
            Divider()
            StepperRow("נודניק (דקות)", "${s.snoozeMinutes}", sub = "בכל תזכורת יש כפתורים: פתיחת התפילה, נודניק וזמן אחר", icon = Icons.Filled.Timer,
                onMinus = { save { it.copy(snoozeMinutes = (it.snoozeMinutes - 5).coerceAtLeast(5)) } },
                onPlus = { save { it.copy(snoozeMinutes = (it.snoozeMinutes + 5).coerceAtMost(60)) } })
            Divider()
            SwitchRow("תזכורת לספירת העומר", s.omerReminder, sub = "בכל ערב בימי הספירה, עם נוסח הספירה. לא בשבת וביום טוב",
                icon = Icons.Filled.NotificationsActive) { v ->
                if (v && android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) omerPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(omerReminder = v) }; Scheduler.rescheduleAll(context) }
            }
            if (s.omerReminder) {
                Divider()
                TimeRow("שעת תזכורת העומר", s.omerReminderMin) { m -> scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(omerReminderMin = m) }; Scheduler.rescheduleAll(context) } }
            }
            Divider()
            SwitchRow("תזכורת לפרשת המן", s.hamanReminder, sub = "ביום ג' בשבוע פרשת בשלח", icon = Icons.Filled.NotificationsActive) { v ->
                if (v && android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) omerPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(hamanReminder = v) }; Scheduler.rescheduleAll(context) }
            }
            if (s.hamanReminder) {
                Divider()
                TimeRow("שעת התזכורת לפרשת המן", s.hamanReminderMin) { m -> scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(hamanReminderMin = m) }; Scheduler.rescheduleAll(context) } }
            }
            Divider()
            SwitchRow("תזכורת לתפילת השל\"ה", s.shelahReminder, sub = "בערב ראש חודש סיון", icon = Icons.Filled.NotificationsActive) { v ->
                if (v && android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) omerPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(shelahReminder = v) }; Scheduler.rescheduleAll(context) }
            }
            if (s.shelahReminder) {
                Divider()
                TimeRow("שעת התזכורת לתפילת השל\"ה", s.shelahReminderMin) { m -> scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(shelahReminderMin = m) }; Scheduler.rescheduleAll(context) } }
            }
            Divider()
            SwitchRow("תזכורת לקידוש לבנה", s.levanaReminder, sub = "בשני הלילות האחרונים שאפשר לקדש בהם, לפני סוף הזמן. לא בשבת ובערב שבת",
                icon = Icons.Filled.NotificationsActive) { v ->
                if (v && android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) omerPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(levanaReminder = v) }; Scheduler.rescheduleAll(context) }
            }
            if (s.levanaReminder) {
                Divider()
                TimeRow("שעת התזכורת לקידוש לבנה", s.levanaReminderMin) { m -> scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(levanaReminderMin = m) }; Scheduler.rescheduleAll(context) } }
            }
            Divider()
            ChoiceRow("קידוש לבנה מ־", listOf(3 to "3 ימים מהמולד", 7 to "7 ימים מהמולד"), s.levanaFrom) { v ->
                scope.launch(kotlinx.coroutines.Dispatchers.IO) { repo.update { it.copy(levanaFrom = v) }; Scheduler.rescheduleAll(context) }
            }
        }

        if (showTabs && tab == 6) group(null, key = "t6-main") {
            TehillimSettings(s) { block -> save(block); scope.launch { Scheduler.rescheduleAll(context) } }
        }

        if (showTabs && tab == 7) group(null, key = "t7-main") {
            LinkRow("סדר התפילות בתפריט", if (s.homeOrder.isEmpty() && s.homeHidden.isEmpty()) "אוטומטי" else "מותאם אישית",
                Icons.AutoMirrored.Filled.Sort, onHomeOrder)
            Divider()
            LinkRow("תפילות אישיות", "${s.customPrayers.size} תפילות", Icons.Filled.EditNote, onCustom)
            Divider()
            LinkRow("סימניות", if (s.bookmarks.isEmpty()) "מוסיפים מתוך התפילה, בכפתור הסימנייה שבסרגל" else "${s.bookmarks.size} סימניות",
                Icons.Filled.Bookmark) { bookmarksDialog = true }
            Divider()
            SwitchRow("מה מיוחד היום", s.specialToday, sub = "שורה במסך הראשי: יעלה ויבוא, אין תחנון, ותן טל ומטר, קידוש לבנה ועוד",
                icon = Icons.Filled.Info) { v -> save { it.copy(specialToday = v) } }
        }

        if (showTabs && tab == 8) group("גיבוי הגדרות", key = "גיבוי") {
            LinkRow("שמירת גיבוי לקובץ", "כל ההגדרות, הכללים, התזכורות והתפילות האישיות", Icons.Filled.Save) {
                backupOut.launch("imrei-pi-settings-${java.time.LocalDate.now()}.json")
            }
            Divider()
            LinkRow("שחזור מקובץ גיבוי", "ההגדרות שבקובץ יחליפו את הנוכחיות", Icons.Filled.Restore) {
                backupIn.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
            }
        }

        if (showTabs && tab == 8) group(null, key = "אודות") {
            Column(Modifier.padding(12.dp)) {
                Text("אמרי פי · גרסה ${com.siduri.app.BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold)
                Text(
                    "טקסטי התפילה והמנוע: פרויקט אוצריא",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    "(סידורון, smart-siddur, hebcal, KosherJava; מספריא: תנ\"ך עם טעמים, טקסטים של תורת אמת (CC-BY-NC), סידור דעת, ויקיטקסט (CC-BY-SA), שני לוחות הברית ונועם אלימלך; גופנים מ־Google Fonts ו־Culmus)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
                var changelog by remember { mutableStateOf(false) }
                Row(Modifier.padding(top = 8.dp)) {
                    TextButton(onClick = { changelog = true }) { Text("יומן שינויים") }
                }
                if (changelog) ChangelogDialog(since = 0) { changelog = false }
                val err = remember { com.siduri.app.widget.WidgetErrors.last(context) }
                if (err != null) {
                    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                    Text("שגיאה אחרונה (לחיצה מעתיקה):", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Text(err.take(600), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable { clip.setText(androidx.compose.ui.text.AnnotatedString(err)) })
                }
            }
        }

    }

    if (alertPick) AlertDialog(
        onDismissRequest = { alertPick = false },
        confirmButton = { TextButton(onClick = { alertPick = false }) { Text("סיום") } },
        title = { Text("שמירת ערנות בתפילות") },
        text = {
            LazyColumn {
                items(com.siduri.app.prayer.allPrayers(s)) { p ->
                    val on = p.id in s.alertPrayers
                    Row(Modifier.fillMaxWidth().clickable {
                        save { it.copy(alertPrayers = if (on) it.alertPrayers - p.id else it.alertPrayers + p.id) }
                    }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = on, onCheckedChange = null)
                        Text(p.title, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
    )
    if (bookmarksDialog) {
        AlertDialog(
            onDismissRequest = { bookmarksDialog = false },
            confirmButton = { TextButton(onClick = { bookmarksDialog = false }) { Text("סגירה") } },
            title = { Text("סימניות") },
            text = {
                LazyColumn {
                    if (s.bookmarks.isEmpty()) item {
                        Text("אין סימניות. בתוך תפילה, פותחים את הסרגל ולוחצים על סמל הסימנייה.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(s.bookmarks) { b ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(b.title, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { save { st -> st.copy(bookmarks = st.bookmarks.map { if (it.id == b.id) it.copy(onHome = !it.onHome) else it }) } }) {
                                Icon(Icons.Filled.Home, contentDescription = if (b.onHome) "הסרה מהתפריט הראשי" else "הוספה לתפריט הראשי",
                                    tint = if (b.onHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                            }
                            IconButton(onClick = { save { st -> st.copy(bookmarks = st.bookmarks.filterNot { it.id == b.id }) } }) {
                                Icon(Icons.Filled.Delete, contentDescription = "מחיקה")
                            }
                        }
                    }
                }
            },
        )
    }
    if (namesDialog) {
        var text by remember { mutableStateOf(s.sickNames) }
        AlertDialog(
            onDismissRequest = { namesDialog = false },
            confirmButton = { TextButton(onClick = { save { it.copy(sickNames = text.trim()) }; namesDialog = false }) { Text("שמירה") } },
            dismissButton = { TextButton(onClick = { namesDialog = false }) { Text("ביטול") } },
            title = { Text("רשימת שמות לתפילה") },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text("שם בכל שורה, למשל: ראובן בן לאה. השמות ייכנסו בברכת רפאנו שבשמונה עשרה ובתפילה לחולה.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    androidx.compose.material3.OutlinedTextField(text, { text = it }, minLines = 4, maxLines = 8,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            },
        )
    }
    if (cityDialog) {
        AlertDialog(
            onDismissRequest = { cityDialog = false },
            confirmButton = { TextButton(onClick = { cityDialog = false }) { Text("סגירה") } },
            title = { Text("בחירת עיר") },
            text = {
                LazyColumn {
                    items(Cities.all) { c ->
                        Text(
                            c.name + if (c.id == s.cityId) "  ✓" else "",
                            fontWeight = if (c.id == s.cityId) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.fillMaxWidth().clickable {
                                save { it.copy(cityId = c.id) }
                                scope.launch { Scheduler.rescheduleAll(context) }
                                cityDialog = false
                            }.padding(vertical = 9.dp),
                        )
                    }
                }
            },
        )
    }
    if (fontDialog) {
        FontPicker(
            settings = s,
            onDismiss = { fontDialog = false },
            onPickFamily = { fam -> save { it.copy(fontFamily = fam, fontFile = "") }; fontDialog = false },
            onPickFile = { path -> save { it.copy(fontFile = path) }; fontDialog = false },
        )
    }
}

/** Interface (menus) colors: presets, or the wallpaper colors on Android 12+. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun UiColorRow(selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text("צבעי הממשק", style = MaterialTheme.typography.bodyLarge)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp),
        ) {
            UI_PALETTES.forEach { p ->
                val sel = p.id == selected
                val c = androidx.compose.ui.graphics.Color(if (isDark("system")) p.primaryDark else p.primary)
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelect(p.id) }.padding(2.dp)) {
                    Box(
                        Modifier.size(34.dp)
                            .background(c, CircleShape)
                            .border(if (sel) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { if (sel) Icon(androidx.compose.material.icons.Icons.Filled.Check, null, tint = androidx.compose.ui.graphics.Color.White) }
                    Text(p.label, fontSize = 11.sp)
                }
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            Box(Modifier.padding(top = 4.dp)) { Chip("לפי הטפט (Material You)", selected == "system") { onSelect("system") } }
        }
    }
}

/** What each key does in the prayer screen, so the D-pad behaviour is visible. */
@Composable
private fun KeyHelp(s: AppSettings) {
    val lines = buildList {
        add("◀ חץ שמאלה: דף הבא · ▶ חץ ימינה: דף קודם")
        add("▲ ▼ חצים למעלה/למטה: ${s.keyScrollLines} שורות אחורה/קדימה")
        add("אישור או מקש תפריט: פתיחה/סגירה של סרגל הכלים")
        add("✱ / # / 0 כשהסרגל פתוח: סגירת הסרגל")
        add("✱: הפעלה/עצירה של גלילה אוטומטית")
        add("#: כותרת הבאה · לחיצה ארוכה: כותרת קודמת")
        if (s.digitSpeedKeys) add("1–9: גלילה אוטומטית במהירות המספר · 0: עצירה")
        else add("2 / 8: כותרת קודמת / הבאה · 4 / 6: דף הבא / קודם")
        when (s.volumeKeys) {
            "page" -> add("עוצמת קול: הנמכה = דף הבא · הגברה = דף קודם")
            "speed" -> add("עוצמת קול: הגברה מפעילה ומאיצה את הגלילה · הנמכה מאטה, ובמהירות 1 עוצרת")
            else -> add("עוצמת קול: משנים את עוצמת הקול כרגיל")
        }
        if (s.tapPage) add("במסך מגע: נגיעה למעלה = דף קודם · למטה = דף הבא · באמצע = סרגל הכלים")
        else add("במסך מגע: כל נגיעה פותחת את סרגל הכלים")
        if (s.tapPause) add("בגלילה אוטומטית: נגיעה עוצרת וממשיכה · לחיצה ארוכה = סרגל הכלים")
        else add("בגלילה אוטומטית: נגיעה פותחת את הסרגל · החזקת האצבע עוצרת לרגע")
        add("צביטה בשתי אצבעות: הגדלה והקטנה של הטקסט")
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Live preview of the reader with the current display settings. */
@Composable
private fun PreviewBox(s: AppSettings) {
    val context = LocalContext.current
    val web = remember { ReaderWeb(context) }
    DisposableEffect(Unit) { onDispose { web.detach(); web.view.destroy() } }
    val colors = readerColors(s, isDark(s.theme))
    LaunchedEffect(s, colors) {
        web.view.setBackgroundColor(colors.bg)
        web.setDisplay(displayJson(s, colors))
        web.showSample(SAMPLE_HTML)
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp))) {
            AndroidView(factory = { web.detach(); web.view }, modifier = Modifier.fillMaxWidth().height(130.dp))
        }
    }
}

private val typefaceCache = HashMap<String, FontFamily>()

private fun assetFont(context: Context, file: String): FontFamily = typefaceCache.getOrPut(file) {
    runCatching { FontFamily(Typeface.createFromAsset(context.assets, "siddur/fonts/$file")) }.getOrDefault(FontFamily.Serif)
}

private fun fileFont(path: String): FontFamily = typefaceCache.getOrPut(path) {
    runCatching { FontFamily(Typeface.createFromFile(path)) }.getOrDefault(FontFamily.Default)
}

private fun systemFonts(): List<File> =
    listOf(File("/system/fonts"), File("/product/fonts"))
        .flatMap { it.listFiles()?.toList() ?: emptyList() }
        .filter { it.isFile && (it.name.endsWith(".ttf", true) || it.name.endsWith(".otf", true)) }
        // Hebrew fonts first
        .sortedWith(compareBy({ !it.name.contains("Hebrew", true) && !it.name.contains("Heb", true) }, { it.name }))

@Composable
private fun FontPicker(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onPickFamily: (String) -> Unit,
    onPickFile: (String) -> Unit,
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    val imported = remember { File(context.filesDir, "fonts").listFiles()?.sortedBy { it.name } ?: emptyList() }
    val system = remember { systemFonts() }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val f = importFont(context, uri)
            if (f != null) onPickFile(f.path) else Toast.makeText(context, "לא ניתן לטעון את הקובץ", Toast.LENGTH_SHORT).show()
        }
    }
    val sample = "שָׁלוֹם עֲלֵיכֶם"
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("סגירה") } },
        title = {
            Row {
                Chip("מובנים", tab == 0) { tab = 0 }
                Box(Modifier.padding(4.dp))
                Chip("מהמכשיר", tab == 1) { tab = 1 }
            }
        },
        text = {
            LazyColumn {
                if (tab == 0) {
                    item {
                        FontRow("גופן המערכת", sample, FontFamily.Default, settings.fontFamily.isBlank() && settings.fontFile.isBlank()) {
                            onPickFamily("")
                        }
                    }
                    BUNDLED_FONTS.groupBy { it.category }.forEach { (cat, list) ->
                        item {
                            Text(cat, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                        items(list) { f ->
                            FontRow(f.label, sample, assetFont(context, f.file),
                                settings.fontFile.isBlank() && settings.fontFamily == f.family) { onPickFamily(f.family) }
                        }
                    }
                } else {
                    item {
                        TextButton(onClick = {
                            importer.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream"))
                        }) { Text("+ טעינת קובץ גופן (TTF/OTF)") }
                    }
                    if (imported.isNotEmpty()) {
                        item { Text("גופנים שנטענו", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        items(imported) { f ->
                            FontRow(f.nameWithoutExtension, sample, fileFont(f.path), settings.fontFile == f.path) { onPickFile(f.path) }
                        }
                    }
                    item {
                        Text("גופני המערכת", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp))
                    }
                    items(system) { f ->
                        FontRow(f.nameWithoutExtension, sample, fileFont(f.path), settings.fontFile == f.path) { onPickFile(f.path) }
                    }
                }
            }
        },
    )
}

@Composable
private fun FontRow(label: String, sample: String, family: FontFamily, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(sample, fontFamily = family, fontSize = 20.sp)
        }
    }
}

/** Copies a font the user picked into the app's files so it stays available. */
private fun importFont(context: Context, uri: Uri): File? = runCatching {
    var name = "font.ttf"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) name = c.getString(0) ?: name
    }
    name = name.replace(Regex("[^\\w.\\-א-ת ]"), "_")
    if (!name.endsWith(".ttf", true) && !name.endsWith(".otf", true)) name += ".ttf"
    val dir = File(context.filesDir, "fonts").apply { mkdirs() }
    val out = File(dir, name)
    context.contentResolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
    Typeface.createFromFile(out)  // throws if it is not a font
    out
}.getOrNull()

private fun AppSettings.withLocation(l: Location) = copy(
    cityId = "gps", gpsLat = l.latitude, gpsLon = l.longitude,
    gpsElevation = if (l.hasAltitude()) l.altitude else 0.0, gpsTz = TimeZone.getDefault().id,
)

@SuppressLint("MissingPermission")
private fun locate(context: Context, onLocation: (Location) -> Unit) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val last = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
        .maxByOrNull { it.time }
    if (last != null && System.currentTimeMillis() - last.time < 6 * 3600_000L) {
        onLocation(last); Toast.makeText(context, "המיקום עודכן", Toast.LENGTH_SHORT).show(); return
    }
    val provider = when {
        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        else -> null
    }
    if (provider == null) {
        if (last != null) onLocation(last)
        Toast.makeText(context, if (last != null) "נעשה שימוש במיקום האחרון הידוע" else "שירותי המיקום כבויים", Toast.LENGTH_SHORT).show()
        return
    }
    Toast.makeText(context, "מאתר מיקום…", Toast.LENGTH_SHORT).show()
    LocationManagerCompat.getCurrentLocation(lm, provider, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(context)) { loc: Location? ->
        val l = loc ?: last
        if (l != null) { onLocation(l); Toast.makeText(context, "המיקום עודכן", Toast.LENGTH_SHORT).show() }
        else Toast.makeText(context, "לא ניתן לאתר מיקום", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TehillimSettings(s: AppSettings, save: ((AppSettings) -> AppSettings) -> Unit) {
    val today = remember { java.time.LocalDate.now() }
    val israel = remember(s) { com.siduri.app.zmanim.Place.from(s).israel }
    val portion = remember(s.tehillimMode, s.tehillimPerDay, s.tehillimStart, israel) {
        runCatching { Tehillim.portion(s, today, israel).first }.getOrDefault("")
    }
    ChoiceRow("חלוקה", Tehillim.MODES, s.tehillimMode, icon = Icons.Filled.AutoStories) { v ->
        // books and chapters count from today when chosen
        save { it.copy(tehillimMode = v, tehillimStart = if (v == "books" || v == "chapters") today.toEpochDay() else it.tehillimStart) }
    }
    Divider()
    if (s.tehillimMode == "chapters") {
        StepperRow("פרקים בכל יום", "${s.tehillimPerDay}", icon = Icons.Filled.FormatListNumbered,
            onMinus = { save { it.copy(tehillimPerDay = (it.tehillimPerDay - 1).coerceAtLeast(1)) } },
            onPlus = { save { it.copy(tehillimPerDay = (it.tehillimPerDay + 1).coerceAtMost(150)) } })
        Divider()
    }
    if (s.tehillimMode == "chapters" || s.tehillimMode == "books") {
        Text("ימים שבהם אומרים", modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp))
        androidx.compose.foundation.layout.FlowRow(
            Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        ) {
            listOf("א׳", "ב׳", "ג׳", "ד׳", "ה׳", "ו׳", "שבת").forEachIndexed { i, name ->
                val d = i + 1
                Chip(name, d in s.tehillimDays) {
                    save { it.copy(tehillimDays = if (d in it.tehillimDays) (it.tehillimDays - d).ifEmpty { it.tehillimDays } else it.tehillimDays + d) }
                }
            }
        }
        SwitchRow("גם ביום טוב", s.tehillimYomTov, sub = "יום טוב שחל בימי החול") { v ->
            save { it.copy(tehillimYomTov = v) }
        }
        Divider()
        LinkRow("להתחיל מחדש מהיום", "רק הימים שנבחרו נספרים", icon = Icons.Filled.Replay) {
            save { it.copy(tehillimStart = today.toEpochDay()) }
        }
        Divider()
    }
    Text("היום: $portion", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    Divider()
    val context = LocalContext.current
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    SwitchRow("תזכורת לתהילים היומי", s.tehillimReminder, sub = "לא בשבת וביום טוב. הצליל לפי ההגדרה במסך הזמנים", icon = Icons.Filled.NotificationsActive) { v ->
        if (v && android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        save { it.copy(tehillimReminder = v) }
    }
    if (s.tehillimReminder) {
        Divider()
        TimeRow("שעת התזכורת", s.tehillimReminderMin) { m -> save { it.copy(tehillimReminderMin = m) } }
    }
}

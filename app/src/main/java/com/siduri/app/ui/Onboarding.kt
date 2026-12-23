package com.siduri.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private class IntroPage(val icon: ImageVector, val title: String, val lines: List<String>)

private val INTRO = listOf(
    IntroPage(Icons.Filled.AutoStories, "ברוכים הבאים לאמרי פי", listOf(
        "התפילה של השעה מופיעה ראשונה במסך הראשי, לפי הזמנים במקום שלכם.",
        "בשבת וביום טוב התפילות אינן מוצגות.",
        "נוסח, מניין או יחיד, גודל וגופן: בהגדרות, וגם חיפוש בהגדרות.",
    )),
    IntroPage(Icons.Filled.TouchApp, "קריאה בתפילה", listOf(
        "נגיעה בחלק העליון של המסך: דף קודם. בחלק התחתון: דף הבא.",
        "נגיעה באמצע פותחת את סרגל הכלים: כותרות, גלילה אוטומטית, גודל טקסט.",
        "צביטה בשתי אצבעות מגדילה ומקטינה את הטקסט.",
    )),
    IntroPage(Icons.Filled.Keyboard, "בטלפון מקשים", listOf(
        "חצים: גלילה ודפדוף. אישור: סרגל הכלים.",
        "#: מעבר לכותרת הבאה, לחיצה ארוכה לכותרת הקודמת.",
        "✱: גלילה אוטומטית. 1–9: מהירות הגלילה, 0: עצירה.",
        "ההסבר המלא: הגדרות ← מקשים.",
    )),
    IntroPage(Icons.Filled.Timer, "כללים: פתיחה אוטומטית", listOf(
        "כלל פותח תפילה מעצמו כשנכנסים לאפליקציה בשעות שקבעתם.",
        "לכל כלל אפשר לקבוע ימים, מניין או יחיד, גלילה אוטומטית ואפילו קטע שממנו להתחיל.",
        "לדוגמה: בימי חול בין 6:00 ל־9:00 שחרית נפתחת מיד, במניין.",
        "הגדרות ← זמנים ← פתיחה אוטומטית לפי זמנים.",
    )),
    IntroPage(Icons.Filled.Vibration, "שמירת ערנות", listOf(
        "אם התפילה עומדת כמה דקות בלי תזוזה, הטלפון רוטט כדי להזכיר להמשיך.",
        "קובעים אחרי כמה דקות, כמה זמן הרטט נמשך, ובאילו תפילות.",
        "בתוך התפילה אפשר להדליק ולכבות מסרגל הכלים.",
        "הגדרות ← ערנות.",
    )),
    IntroPage(Icons.Filled.Schedule, "זמנים, תזכורות ווידג'טים", listOf(
        "זמני היום לפי העיר או המיקום, עם תזכורות בצליל לבחירתכם.",
        "תהילים בחלוקה יומית, עם תזכורת.",
        "ווידג'טים למסך הבית: התפילה של עכשיו, תפילה לבחירה וזמני היום.",
    )),
)

/** First-run guide, up to six pages. Works with touch and with D-pad keys (the buttons take focus). */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val p = INTRO[page]
    val last = page == INTRO.lastIndex
    val nextFocus = remember { FocusRequester() }
    LaunchedEffect(page) { runCatching { nextFocus.requestFocus() } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (!last) TextButton(onClick = onDone) { Text("דילוג") }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(p.icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                Spacer(Modifier.height(12.dp))
                Text(p.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                p.lines.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
                INTRO.indices.forEach { i ->
                    Box(Modifier.padding(3.dp).size(if (i == page) 9.dp else 6.dp).background(
                        if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (page > 0) TextButton(onClick = { page-- }) { Text("הקודם") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { if (last) onDone() else page++ }, modifier = Modifier.focusRequester(nextFocus)) {
                    Text(if (last) "מתחילים" else "הבא")
                }
            }
        }
    }
}

class ChangelogEntry(val code: Int, val name: String, val points: List<String>)

/** Newest first. Add an entry with every release; the main points only. */
val CHANGELOG = listOf(
    ChangelogEntry(18, "0.8.0", listOf(
        "מסכי הדרכה בהפעלה הראשונה (אפשר לפתוח שוב מהגדרות ← אודות).",
        "יומן שינויים אחרי כל עדכון.",
    )),
    ChangelogEntry(17, "0.7.0", listOf(
        "הווידג'טים עובדים שוב.",
        "פסוקי דזמרא עם טעמי המקרא (נוסח אשכנז).",
        "הגדרה: נגיעה במסך עוצרת וממשיכה את הגלילה האוטומטית.",
        "הסבר המקשים בהגדרות תוקן.",
    )),
    ChangelogEntry(16, "0.6", listOf(
        "מקשי עוצמת הקול: דפדוף, מהירות גלילה או כבוי.",
        "אפשר לבטל דפדוף בנגיעה. הגדלה והקטנה בצביטה.",
        "חיפוש בהגדרות.",
    )),
)

/** What's new since [since] (a versionCode); all entries when [since] is 0. */
@Composable
fun ChangelogDialog(since: Int, onDismiss: () -> Unit) {
    val entries = CHANGELOG.filter { it.code > since }.ifEmpty { CHANGELOG.take(1) }.take(3)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.focusRequester(focus)) { Text("סגירה") } },
        title = { Text("מה חדש באמרי פי") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                entries.forEach { e ->
                    Text("גרסה ${e.name}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                    e.points.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        },
    )
}

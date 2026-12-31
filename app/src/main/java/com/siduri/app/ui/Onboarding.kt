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

class ChangelogEntry(val code: Int, val name: String, val points: List<String>)

/** Newest first. Add an entry with every release; the main points only. */
val CHANGELOG = listOf(
    ChangelogEntry(27, "0.16.0", listOf(
        "חזרה לאפליקציה באמצע תפילה: התפילה נשארת פתוחה (עד חצי שעה), והגלילה האוטומטית ממשיכה מאותו מקום.",
        "שמירת ערנות פועלת עכשיו גם בזמן גלילה אוטומטית. אפשר לכבות בהגדרות ← בזמן התפילה.",
        "טעמי המקרא בפרשיות ובמזמורים שלמים בכל הנוסחים: קריאת שמע, תיקון חצות, העקדה, שיר של יום, מגילות ועוד.",
        "רווח בין פסקאות שהוצגו צמודות.",
        "אפשרות חדשה במסך מלא: שורת המצב של המכשיר (שעון, סוללה והתראות) במקום השעון שבפינה.",
    )),
    ChangelogEntry(26, "0.15.0", listOf(
        "תיקון: כפתור הסימנייה זיהה תמיד \"אין כותרת\", וגם \"המשך מהמקום שעצרת\" לא עבד. שניהם עובדים עכשיו.",
        "תיקון: צבע טקסט שנבחר לערכה הכהה לא יוצג יותר על הרקע הבהיר (ולהפך), אלא הצבע הרגיל של הערכה.",
        "בכל תזכורת: כפתורי פתיחת התפילה, נודניק (משכו בהגדרות) וזמן אחר.",
        "ב־30 הימים הראשונים אחרי המעבר: משיב הרוח ותן טל ומטר צבועים בתכלת, ומוריד הטל ותן ברכה בכתום עדין (ובעדות המזרח: ברך עלינו / ברכנו).",
    )),
    ChangelogEntry(25, "0.14.0", listOf(
        "סימניות: בסרגל התפילה יש כפתור סימנייה ששומר את הקטע הנוכחי, ולחיצה על סימנייה מביאה אליו. בלחיצה על סמל הבית הסימנייה מופיעה גם בתפריט הראשי.",
        "התפילה מתחילה מעט מתחת לראש המסך, ולא צמוד אליו.",
    )),
    ChangelogEntry(24, "0.13.0", listOf(
        "תיקון: התפילות החדשות (נשמת, פרק שירה ועוד) מופיעות עכשיו בתפריט הראשי. פרשת המן, תפילת השל\"ה, ברכת האילנות וקידוש לבנה עולים לראש הרשימה בימים שלהם.",
        "\"מה מיוחד היום\": שורה במסך הראשי עם יעלה ויבוא, על הניסים, הלל, אין תחנון, עננו, משיב הרוח ותן טל ומטר בחודש הראשון, וזמן קידוש לבנה.",
        "תזכורת לקידוש לבנה בשני הלילות האחרונים לפני סוף הזמן (זמנים ותזכורות).",
        "רשימת שמות לתפילה: השמות נכנסים בברכת רפאנו ובתפילה לחולה (בזמן התפילה).",
        "המשך מהמקום שעצרת: אפשרות לפתוח תפילה באותה נקודה שיצאת ממנה (בזמן התפילה).",
    )),
    ChangelogEntry(23, "0.12.0", listOf(
        "תפילות חדשות: נשמת כל חי (אשכנז ועדות המזרח), פרק שירה, שיר השירים, סדר ברכת האילנות, אגרת הרמב\"ן וצעטיל קטן.",
    )),
    ChangelogEntry(22, "0.11.0", listOf(
        "פרשת המן, שנים מקרא ואחד תרגום, עם תזכורת ליום ג' בשבוע פרשת בשלח.",
        "תפילת השל\"ה, עם תזכורת לערב ראש חודש סיון.",
        "גיבוי ההגדרות לקובץ ושחזור ממנו (בטאב גיבוי ואודות).",
    )),
    ChangelogEntry(21, "0.10.0", listOf(
        "ההגדרות סודרו מחדש: תצוגה, בזמן התפילה, נוסח, גלילה ומקשים, כללים, זמנים ותזכורות.",
        "מעבר אוטומטי לרטט או לשקט בזמן התפילה, וחזרה למצב הקודם ביציאה.",
        "אפשר להסתיר את ההנחיות שבתוך התפילה.",
        "תוקן התחנון במנחה (באשכנז לא הוצג) ובסוף התחנון בנוסח ספרד.",
    )),
    ChangelogEntry(20, "0.9.1", listOf(
        "עמעום נוסף בתפילה: מחשיך יותר מהמינימום של המכשיר (גם בכללים).",
    )),
    ChangelogEntry(19, "0.9.0", listOf(
        "ווידג'ט תאריך עברי: היום בחודש, או יום וחודש.",
        "תזכורת לספירת העומר, עם נוסח הספירה.",
        "תזכורות לזמנים לפי ימים.",
        "כלל בלי שעות: תפילה נפתחת תמיד בקטע שבחרתם.",
        "בהירות המסך בתפילה, גם בכללים.",
        "הגלילה האוטומטית נעצרת כשרשימת הקטעים פתוחה או כשהאפליקציה ברקע.",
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

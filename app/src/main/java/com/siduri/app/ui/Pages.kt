package com.siduri.app.ui

import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.siduri.app.Catalog
import com.siduri.app.MainActivity
import com.siduri.app.R
import com.siduri.app.data.Mine
import com.siduri.app.prayer.Tehillim
import com.siduri.app.util.Gematria

/** A page of rows under a title bar, with soft keys at the bottom. */
abstract class ListPage(act: MainActivity, private val title: String) : Page(act) {
    open val sub: String? get() = null
    open val keys: Triple<String, String, String> get() = Triple("בחירה", "", "חזרה")
    abstract fun fill(c: LinearLayout)

    override fun build(): View {
        val (frame, content) = ui.page(title, sub, { back() }, keys = keys)
        fill(content)
        return frame
    }

    fun add(c: LinearLayout, v: View) = c.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(3) })
}

/**
 * Tehillim: the day's portion, where you stopped, the whole book, one chapter (by number or by
 * letters), and the five books. The letters of קי״ט are the sections of that chapter, and the
 * daily division is in the settings.
 */
class TehillimPage(act: MainActivity) : ListPage(act, "תהילים") {
    override fun fill(c: LinearLayout) {
        val today = runCatching { Tehillim.today(act.day(), p.tehillimMode).first }.getOrDefault("")
        add(c, ui.row("תהילים יומי", today, null, "t:today") { act.open("teh:today") })
        add(c, ui.row("המשך מהמקום שעצרת", "פרק ${Tehillim.hebNum(p.tehillimLast)}", null, "t:cont") { act.open("teh:all") })
        add(c, ui.row("ספר התהילים", "מההתחלה", null, "t:all") { act.open("teh:all", "פרק א") })
        add(c, ui.row("פרק מסוים", "לפי מספר או אותיות", null, "t:num") {
            ui.input("איזה פרק?", "", "113 או קיג", okLabel = "פתיחה", digits = true) { s ->
                val n = Gematria.parse(s)
                if (n == null || n !in 1..150) { ui.toast("פרק בין 1 ל-150, או בין א ל-קנ"); false }
                else { act.open("teh:ch:$n"); true }
            }
        })
        c.addView(ui.header("חמשת הספרים"))
        val names = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי")
        val ranges = listOf("א–מא", "מב–עב", "עג–פט", "צ–קו", "קז–קנ")
        for (b in 1..5) add(c, ui.row("ספר ${names[b - 1]}", "פרקים ${ranges[b - 1]}", null, "t:b$b") { act.open("teh:book:$b") })
    }
}

/** All the other prayers and blessings: those of the user first, then by category. */
class MorePage(act: MainActivity) : ListPage(act, "עוד תפילות וברכות") {
    override fun fill(c: LinearLayout) {
        add(c, ui.row("התפילות שלי", null, null, "x:mine") { act.go("page:mine") })
        val items = com.siduri.app.Siddur.extras.items
        items.groupBy { it.category }.forEach { (cat, list) ->
            c.addView(ui.header(cat))
            list.forEach { e ->
                val title = e.title.substringBefore(" (")
                val sub = e.title.substringAfter(" (", "").removeSuffix(")").ifEmpty { null }
                add(c, ui.row(title, sub, null, "x:${e.id}") { act.open("x:${e.id}") })
            }
        }
    }
}

/** The prayers of the user, to read only. They are added and changed in the settings ([MineEditPage]). */
class MinePage(act: MainActivity) : ListPage(act, "התפילות שלי") {
    override val keys get() = Triple("פתיחה", "", "חזרה")
    override fun fill(c: LinearLayout) {
        val all = Mine.all(act)
        if (all.isEmpty()) c.addView(ui.note("עוד אין כאן תפילות. מוסיפים אותן בהגדרות, תחת \"התפילות שלי\"."))
        all.forEach { e -> add(c, ui.row(e.title, firstLine(e), null, "mine:${e.id}") { act.open("mine:${e.id}") }) }
    }

    companion object {
        fun firstLine(e: Mine.Entry): String? = e.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#')?.trim()?.take(60)
    }
}

/** The user's prayers in the settings: add, open, change, move in the list, remove. */
class MineEditPage(act: MainActivity) : ListPage(act, "ניהול התפילות שלי") {
    override fun fill(c: LinearLayout) {
        add(c, ui.row("＋ הוספת תפילה חדשה", null, null, "mine:add") { edit(null) })
        val all = Mine.all(act)
        c.addView(ui.note(if (all.isEmpty()) "עוד לא הוספת תפילות. אפשר להוסיף כל תפילה או קטע שאומרים בקביעות." else "לחיצה על תפילה: צפייה, עריכה, שינוי מקום ומחיקה."))
        all.forEachIndexed { at, e ->
            add(c, ui.row("${at + 1}. ${e.title}", MinePage.firstLine(e), null, "mine:${e.id}") {
                val acts = ArrayList<Pair<String, () -> Unit>>()
                acts += "צפייה" to { act.open("mine:${e.id}") }
                acts += "עריכה" to { edit(e) }
                if (all.size > 1) acts += "שינוי המקום ברשימה" to { move(all, at) }
                acts += "מחיקה" to {
                    ui.confirm("מחיקה", "למחוק את \"${e.title}\"? אי אפשר לבטל.", "מחיקה") { Mine.remove(act, e.id); act.rebuild(this) }
                    Unit
                }
                ui.choose(e.title, acts.map { it.first }) { i -> acts[i].second() }
            })
        }
    }

    /** One pick puts the prayer in its new place, however long the list is. */
    private fun move(all: List<Mine.Entry>, from: Int) {
        val others = all.filterIndexed { i, _ -> i != from }
        val places = listOf("ראשונה ברשימה") + others.map { "אחרי: ${it.title}" }
        ui.choose("איפה תופיע \"${all[from].title}\"?", places, from) { to ->
            Mine.move(act, all[from].id, to)
            act.rebuild(this)
        }
    }

    private fun edit(e: Mine.Entry?) {
        ui.input("שם התפילה", e?.title ?: "", "למשל: תפילה לפרנסה", okLabel = "המשך") { title ->
            if (title.isBlank()) { ui.toast("צריך שם"); false } else {
                ui.input(title.trim(), e?.text ?: "", "הטקסט", multiline = true, help = "שורה שמתחילה ב-# היא כותרת") { text ->
                    if (text.isBlank()) { ui.toast("צריך טקסט"); false } else {
                        Mine.put(act, Mine.Entry(e?.id ?: Mine.newId(), title.trim(), text.trim()))
                        act.rebuild(this); true
                    }
                }
                true
            }
        }
    }
}

/** Choose what keys 1–9 open on the home page. */
class KeysPage(act: MainActivity) : ListPage(act, "מקשי קיצור") {
    override val sub get() = "מה כל מקש פותח במסך הראשי. 0 פותח תמיד את התפילה של עכשיו."
    override fun fill(c: LinearLayout) {
        val choices = Catalog.choices(act)
        for (d in 1..9) {
            val cur = p.homeKey(d)
            add(c, ui.row("מקש $d", null, cur?.let { Catalog.titleOf(act, it) } ?: "ללא", "key:$d") {
                val opts = listOf<Pair<String?, String>>(null to "ללא") + choices
                ui.choose("מקש $d", opts.map { it.second }, opts.indexOfFirst { it.first == cur }) { i -> p.setHomeKey(d, opts[i].first) }
            })
        }
        add(c, ui.row("חזרה לברירת המחדל", null, null, "key:reset") { p.homeKeys = com.siduri.app.data.Prefs.DEFAULT_KEYS })
    }
}

/** The app in a few words, what the keys do in a prayer, and the credits in a window of their own. */
class AboutPage(act: MainActivity) : ListPage(act, "אודות") {
    override val keys get() = Triple("פתיחה", "", "חזרה")

    override fun fill(c: LinearLayout) {
        val t = ui.t
        val v = runCatching { act.packageManager.getPackageInfo(act.packageName, 0).versionName }.getOrDefault("")
        val wide = LinearLayout.LayoutParams.MATCH_PARENT
        val high = LinearLayout.LayoutParams.WRAP_CONTENT

        val card = ui.vertical().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            background = ui.rounded(Ui.blend(t.surface, t.accent, if (t.dark) 0.16f else 0.08f), t.radius)
            setPadding(ui.dp(12), ui.dp(14), ui.dp(12), ui.dp(14))
        }
        card.addView(ImageView(act).apply { setImageResource(R.mipmap.ic_launcher) }, LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)))
        fun line(s: String, sp: Float, color: Int, bold: Boolean = false) = card.addView(ui.text(s, sp, color, bold = bold).apply {
            gravity = Gravity.CENTER; setPadding(0, ui.dp(5), 0, 0)
        }, LinearLayout.LayoutParams(wide, high))
        line("אמרי פי", ui.titleSp + 5, t.text, bold = true)
        line("גרסה $v", ui.subSp + 0.5f, t.sub)
        line("סידור לאנדרואיד, גם לטלפונים עם מקשים. עובד בלי אינטרנט.", ui.bodySp, t.text)
        c.addView(card, LinearLayout.LayoutParams(wide, high).apply { bottomMargin = ui.dp(6) })

        add(c, ui.row("קרדיטים", "מקורות התפילות, הזמנים והגופנים", "›", "about:credits") { credits() })

        c.addView(ui.header("המקשים בתפילה"))
        for ((key, what) in KEYS) {
            val r = ui.horizontal().apply { setPadding(ui.dp(ui.padH), ui.dp(3), ui.dp(ui.padH), ui.dp(3)) }
            r.addView(ui.text(key, ui.subSp + 0.5f, t.text, bold = true, lines = 1).apply {
                gravity = Gravity.CENTER
                background = ui.rounded(Ui.blend(t.surface, t.text, if (t.dark) 0.14f else 0.09f), 8)
                setPadding(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4))
            }, LinearLayout.LayoutParams(ui.dp(66), high))
            r.addView(ui.text(what, ui.bodySp, t.text).apply { setPadding(ui.dp(10), 0, ui.dp(10), 0) }, LinearLayout.LayoutParams(0, high, 1f))
            c.addView(r, LinearLayout.LayoutParams(wide, high))
        }
    }

    private fun credits() {
        val col = ui.vertical()
        col.addView(ui.note("האפליקציה חינמית, ללא מטרות רווח."))
        col.addView(ui.header("טקסטי התפילות"))
        col.addView(ui.text("אורי הולנדר, אתר תפילון. מכאן שחרית, מנחה וערבית של חול ורוב התוספות והברכות.", ui.bodySp - 1, ui.t.text).apply {
            setPadding(ui.dp(ui.padH), 0, ui.dp(ui.padH), ui.dp(4))
        })
        add(col, ui.row("כניסה לאתר תפילון", null, "tfilon.com", "credit:tfilon") { site("https://tfilon.com") })
        for ((title, text) in CREDITS) {
            col.addView(ui.header(title))
            col.addView(ui.text(text, ui.bodySp - 1, ui.t.text).apply { setPadding(ui.dp(ui.padH), 0, ui.dp(ui.padH), ui.dp(4)) })
        }
        ui.read("קרדיטים", col)
    }

    /** In the phone's browser. A phone without one: the address is on the row, to open elsewhere. */
    private fun site(url: String) {
        android.util.Log.i("siduri", "[siduri] site $url")
        runCatching { act.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
            .onFailure { ui.toast("אין במכשיר דפדפן. הכתובת: ${url.substringAfter("//")}") }
    }

    private companion object {
        val KEYS = listOf(
            "▲ ▼" to "גלילה. לחיצה ארוכה ממשיכה לגלול",
            "2 / 8" to "דף למעלה, דף למטה",
            "◀ או 4" to "הקטע הבא",
            "▶ או 6" to "הקטע הקודם",
            "5" to "רשימת הקטעים, גם במקש התפריט. בתוכה מספר פותח את הקטע שלו",
            "# *" to "הגדלה והקטנה של האותיות",
            "0" to "גלילה אוטומטית",
            "1" to "לתחילת התפילה",
        )

        /** The same as in README.md, in short. */
        val CREDITS = listOf(
            // an address or a Latin name has a line of its own: beside Hebrew its brackets change places
            "הקוד" to "האפליקציה התחילה כפורק של Imrei-Pi. רוב הקוד נכתב מחדש, וחלקים ממנו נשארו.\ngithub.com/tp-yp/Imrei-Pi",
            "איסוף הנוסחים וכללי הימים" to "\"סידורון\", תוסף לאוצריא, ודרכו הגיעו גם הטקסטים של תפילון.\ngithub.com/Y-PLONI/siduron_plugin\nשאר המקורות שלו: ספריית אוצריא וסידור של RefaelGamliel.\nsmart-siddur",
            "תהילים" to "תנ\"ך עם טעמי המקרא, דרך Sefaria, נחלת הכלל.\ntanach.us",
            "טעמי המקרא" to "בפסוקי התפילות: \"מקרא על פי המסורה\", ויקיטקסט, דרך Sefaria, ברישיון CC BY-SA. נבחרו רק הפסוקים שבתפילה.",
            "לוח השנה והזמנים" to "לוח השנה העברי, בזמן הבנייה, ברישיון GPLv2: hebcal.\nזמני היום, ברישיון LGPL 2.1: KosherJava Zmanim.",
            "גופנים ברישיון SIL OFL 1.1" to "David Libre: Ismar David, Meir Sadan and others\nFrank Ruhl Libre: Yanek Iontef\nNoto Serif Hebrew: Monotype\nNoto Rashi Hebrew: Borys Kosmynka\nEzra SIL: SIL International\nMiriam Libre: Michal Sahar\nArimo: Steve Matteson\nAlef: HaGilda, Mushon Zer-Aviv\nHeebo: Oded Ezer\nAssistant: Ben Nathan, Paul Hunt\nRubik: Hubert and Fischer",
            "גופנים ברישיון GPL 2 עם חריגת גופנים" to "הדסים, שופר וכתר. מאת Yoram Gnat, פרויקט Culmus.",
        )
    }
}

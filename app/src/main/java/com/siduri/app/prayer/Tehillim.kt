package com.siduri.app.prayer

import android.content.Context
import com.siduri.app.data.Prefs
import com.siduri.app.Day
import com.siduri.app.engine.Item
import com.siduri.app.engine.Rendered
import com.siduri.app.engine.Teamim
import com.siduri.app.zmanim.ZmanimCalc
import org.json.JSONArray
import com.siduri.app.util.LocalDate

/**
 * Daily Tehillim. Text: Sefaria "Tanach with Ta'amei Hamikra" (public domain), in assets/tehillim.
 * Divisions: the 30 days of the month, the 7 days of the week, the 5 books,
 * or a number of chapters a day counted from a start date (Shabbat and Yom Tov skipped).
 */
object Tehillim {
    const val ID_DAILY = "teh:daily"
    const val ID_ALL = "teh:all"
    const val GROUP = "תהילים"

    /** A run of verses: chapter, first verse, last verse (null = to the end), all 1-based. */
    data class Seg(val ch: Int, val from: Int = 1, val to: Int? = null)

    private fun chs(a: Int, b: Int) = (a..b).map { Seg(it) }

    /** The accepted division by days of the Hebrew month. */
    val MONTH: List<List<Seg>> = listOf(
        chs(1, 9), chs(10, 17), chs(18, 22), chs(23, 28), chs(29, 34), chs(35, 38), chs(39, 43), chs(44, 48),
        chs(49, 54), chs(55, 59), chs(60, 65), chs(66, 68), chs(69, 71), chs(72, 76), chs(77, 78), chs(79, 82),
        chs(83, 87), chs(88, 89), chs(90, 96), chs(97, 103), chs(104, 105), chs(106, 107), chs(108, 112),
        chs(113, 118), listOf(Seg(119, 1, 96)), listOf(Seg(119, 97, 176)), chs(120, 134), chs(135, 139),
        chs(140, 144), chs(145, 150),
    )

    /** By the days of the week, Sunday first. */
    val WEEK: List<List<Seg>> = listOf(chs(1, 29), chs(30, 50), chs(51, 72), chs(73, 89), chs(90, 106), chs(107, 119), chs(120, 150))
    private val WEEK_NAMES = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")

    /** The five books of Tehillim. */
    val BOOKS: List<List<Seg>> = listOf(chs(1, 41), chs(42, 72), chs(73, 89), chs(90, 106), chs(107, 150))
    private val BOOK_NAMES = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי")

    @Volatile private var cache: List<List<String>>? = null
    fun text(ctx: Context): List<List<String>> = cache ?: synchronized(this) {
        cache ?: run {
            val raw = ctx.applicationContext.assets.open("tehillim/tehillim.json").bufferedReader().use { it.readText() }
            val a = JSONArray(raw)
            (0 until a.length()).map { i -> a.getJSONArray(i).let { v -> (0 until v.length()).map { v.getString(it) } } }
        }.also { cache = it }
    }

    /** The day's portion: by the day of the Hebrew month, or of the week. */
    fun today(day: Day, mode: String): Pair<String, List<Seg>> {
        if (mode == "week") {
            val i = day.civil.dayOfWeek.value % 7  // Sunday = 0
            return "יום ${WEEK_NAMES[i]}" to WEEK[i]
        }
        val jc = ZmanimCalc.jewishCalendar(day.civil, day.place.israel)
        val d = jc.jewishDayOfMonth
        // in a 29-day month the 29th also takes the 30th's portion
        val segs = if (d == 29 && jc.daysInJewishMonth == 29) MONTH[28] + MONTH[29] else MONTH[d - 1]
        return "יום ${hebNum(d)} לחודש" to segs
    }

    /** Verses as prayer lines, with a header for each chapter (and for each letter of קי״ט). */
    fun render(ctx: Context, segs: List<Seg>, teamim: Boolean = true): Rendered {
        val t = text(ctx)
        val items = ArrayList<Item>()
        val nav = ArrayList<Int>()
        for (seg in segs) {
            val verses = t.getOrNull(seg.ch - 1) ?: continue
            val to = (seg.to ?: verses.size).coerceAtMost(verses.size)
            nav.add(items.size)
            items.add(Item(Item.HEADER, listOf("פרק ${hebNum(seg.ch)}")))
            for (v in seg.from..to) {
                if (seg.ch == 119 && (v - 1) % 8 == 0) { nav.add(items.size); items.add(Item(Item.INSTRUCTION, listOf("אות ${LETTERS[(v - 1) / 8]}"))) }
                items.add(Item(Item.PRAYER, listOf("(${hebNum(v)}) " + verses[v - 1].let { if (teamim) it else Teamim.strip(it) })))
            }
        }
        return Rendered(items, nav)
    }

    const val LETTERS = "אבגדהוזחטיכלמנסעפצקרשת"

    /** teh:today, teh:all, teh:book:<1-5>, teh:ch:<n> (one chapter). */
    fun open(ctx: Context, p: Prefs, day: Day, id: String): Pair<String, Rendered>? {
        val parts = id.split(':')
        val te = p.teamim != Teamim.NONE
        return when (parts.getOrNull(1)) {
            "today" -> today(day, p.tehillimMode).let { (label, segs) -> "תהילים · $label" to render(ctx, segs, te) }
            "all" -> "ספר תהילים" to render(ctx, chs(1, 150), te)
            "book" -> parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..5 }?.let { b ->
                "תהילים · ספר ${BOOK_NAMES[b - 1]}" to render(ctx, BOOKS[b - 1], te)
            }
            "ch" -> parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..150 }?.let { n ->
                "תהילים · פרק ${hebNum(n)}" to render(ctx, listOf(Seg(n)), te)
            }
            else -> null
        }
    }

    fun hebNum(n: Int): String = com.siduri.app.util.Gematria.format(n)

    val MODES = listOf("month" to "לפי ימי החודש", "week" to "לפי ימי השבוע")
}

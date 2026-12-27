package com.siduri.app.prayer

import com.siduri.app.data.AppSettings
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import com.siduri.app.zmanim.todayAt
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Date

/**
 * A prayer the app can open. id is "svc:<service>" for the daily services
 * (rendered by the siduron engine per day) or "extra:<id>" for the additional prayers.
 */
data class Prayer(val id: String, val title: String, val group: String) {
    val isService get() = id.startsWith("svc:")
    val isCustom get() = id.startsWith("custom:")
    val isTehillim get() = id.startsWith("teh:")
    val isText get() = id.startsWith("text:")      // a bundled text in assets/texts/<id>.txt
    val engineId get() = id.substringAfter(':')
}

const val GROUP_CUSTOM = "תפילות אישיות"

fun customPrayer(c: com.siduri.app.data.CustomPrayer) = Prayer("custom:${c.id}", c.title.ifBlank { "תפילה אישית" }, GROUP_CUSTOM)

/** All prayers, including the user's own. */
fun allPrayers(settings: AppSettings): List<Prayer> =
    Prayers.services + settings.customPrayers.map { customPrayer(it) } + Prayers.tehillim + Prayers.extras + Prayers.texts

fun findPrayer(settings: AppSettings, id: String): Prayer? =
    Prayers.byId(id) ?: settings.customPrayers.firstOrNull { "custom:${it.id}" == id }?.let { customPrayer(it) }
        ?: settings.bookmarks.firstOrNull { "bm:${it.id}" == id }?.let { bookmarkPrayer(it) }

const val GROUP_BOOKMARKS = "סימניות"

/** A bookmark shown in the main menu; opening it opens its prayer at the bookmarked section. */
fun bookmarkPrayer(b: com.siduri.app.data.Bookmark) = Prayer("bm:${b.id}", b.title, GROUP_BOOKMARKS)

/** The main menu's items: all prayers and the bookmarks chosen for the menu. */
fun homePrayers(settings: AppSettings): List<Prayer> =
    allPrayers(settings) + settings.bookmarks.filter { it.onHome }.map { bookmarkPrayer(it) }

object Prayers {
    const val GROUP_DAILY = "תפילות היום"

    val services = listOf(
        Prayer("svc:shacharit", "שחרית", GROUP_DAILY),
        Prayer("svc:mincha", "מנחה", GROUP_DAILY),
        Prayer("svc:maariv", "ערבית", GROUP_DAILY),
        Prayer("svc:omer", "ספירת העומר", GROUP_DAILY),
        Prayer("svc:slichot", "סליחות", GROUP_DAILY),
    )

    /** From siduron data/catalog.js (pinned engine version). */
    private val extraDefs = listOf(
        Triple("birkat_hamazon", "ברכת המזון", "ברכות הנהנין"),
        Triple("meein_shalosh", "ברכה מעין שלוש", "ברכות הנהנין"),
        Triple("borei_nefashot", "בורא נפשות", "ברכות הנהנין"),
        Triple("asher_yatzar", "אשר יצר", "ברכות הנהנין"),
        Triple("tefilat_haderech", "תפילת הדרך", "תפילות"),
        Triple("kriat_shema_al_hamita", "קריאת שמע שעל המיטה", "תפילות"),
        Triple("kiddush_levana", "קידוש לבנה", "תפילות"),
        Triple("tikkun_chatzot", "תיקון חצות", "תפילות"),
        Triple("avinu_malkenu", "אבינו מלכנו", "תפילות"),
        Triple("havdala", "הבדלה", "תפילות"),
        Triple("tefila_kenisa_beit_midrash", "תפילה בכניסה לבית המדרש", "תפילות"),
        Triple("tefila_yetzia_beit_midrash", "תפילה ביציאה מבית המדרש", "תפילות"),
        Triple("tefila_lecholeh", "תפילה לחולה", "תפילות"),
        Triple("vayiten_lecha", "ויתן לך", "תפילות"),
        Triple("hadlakat_ner_chanukah", "הדלקת נרות חנוכה", "מועדים ואירועים"),
        Triple("megillat_esther", "מגילת אסתר", "מועדים ואירועים"),
        Triple("megillat_eicha", "מגילת איכה", "מועדים ואירועים"),
        Triple("kinot_tisha_beav", "קינות לתשעה באב", "מועדים ואירועים"),
        Triple("sheva_brachot", "שבע ברכות", "מועדים ואירועים"),
        Triple("brit_milah", "סדר ברית מילה", "מועדים ואירועים"),
    )
    val extras = extraDefs.map { (id, t, g) -> Prayer("extra:$id", t, g) }

    val tehillim = listOf(
        Prayer(Tehillim.ID_DAILY, "תהילים יומי", Tehillim.GROUP),
        Prayer(Tehillim.ID_ALL, "ספר תהילים", Tehillim.GROUP),
    )

    /** Bundled texts (assets/texts): פרשת המן, תפילת השל"ה. */
    const val HAMAN = "text:parashat_haman"
    const val SHELAH = "text:tefilat_hashelah"
    val texts = listOf(
        Prayer(HAMAN, "פרשת המן", "תפילות"),
        Prayer(SHELAH, "תפילת השל\"ה", "תפילות"),
        Prayer("text:nishmat_ashkenaz", "נשמת כל חי (אשכנז)", "תפילות"),
        Prayer("text:nishmat_em", "נשמת כל חי (עדות המזרח)", "תפילות"),
        Prayer("text:perek_shira", "פרק שירה", "תפילות"),
        Prayer("text:shir_hashirim", "שיר השירים", "תפילות"),
        Prayer("text:birkat_hailanot", "סדר ברכת האילנות", "תפילות"),
        Prayer("text:igeret_haramban", "אגרת הרמב\"ן", "תפילות"),
        Prayer("text:tzetel_katan", "צעטיל קטן", "תפילות"),
    )

    val all = services + tehillim + extras + texts

    fun byId(id: String): Prayer? = all.firstOrNull { it.id == id }
}

/** Where we are in the halachic day, and which date each prayer is said for. */
data class DayModel(
    val place: Place,
    val civilToday: LocalDate,
    /** Date for שחרית/מנחה and for the day's additions (rolls over at sunset). */
    val dayDate: LocalDate,
    /** Date whose evening ערבית/ספירה belongs to (tonight's date). */
    val nightDate: LocalDate,
    val current: String,       // "svc:shacharit" | "svc:mincha" | "svc:maariv"
    val hebrewDate: String,
    val dayInfo: String,
    val hebrewDay: java.time.LocalDate = civilToday,   // the Hebrew date's civil day (the next one after sunset)
) {
    /**
     * Shabbat and Yom Tov prayers are left out of the app on purpose (no phone use then).
     * Chol HaMoed, Chanukah, Rosh Chodesh and fast days are ordinary days here.
     */
    fun isForbidden(prayer: Prayer): Boolean = isAssurBemelacha(dateFor(prayer), place.israel)

    /** It is now Shabbat / Yom Tov (between candle lighting time and nightfall is decided by sunset). */
    val restDay: Boolean get() = isAssurBemelacha(dayDate, place.israel)

    fun dateFor(prayer: Prayer): LocalDate = when (if (prayer.isService) prayer.engineId else "") {
        "maariv", "omer" -> nightDate
        "mincha" -> civilToday   // a late מנחה after sunset is still today's
        else -> dayDate
    }

    companion object {
        fun compute(settings: AppSettings, now: Date = Date()): DayModel {
            val place = Place.from(settings)
            val today = todayAt(place, now)
            val z = ZmanimCalc.zmanim(today, place).associate { it.key to it.time }
            val alos = z[ZmanKey.ALOS]
            val chatzos = z[ZmanKey.CHATZOS]
            val sunset = z[ZmanKey.SUNSET]
            val beforeAlos = alos != null && now.before(alos)
            val afterSunset = sunset != null && !now.before(sunset)
            val current = when {
                beforeAlos || afterSunset -> "svc:maariv"
                chatzos != null && now.before(chatzos) -> "svc:shacharit"
                else -> "svc:mincha"
            }
            val dayDate = if (afterSunset) today.plusDays(1) else today
            val nightDate = if (beforeAlos) today else today.plusDays(1)
            val hebDay = if (afterSunset) today.plusDays(1) else today
            return DayModel(
                place = place,
                civilToday = today,
                dayDate = dayDate,
                nightDate = nightDate,
                current = current,
                hebrewDate = ZmanimCalc.hebrewDate(hebDay, place.israel),
                dayInfo = ZmanimCalc.dayInfo(hebDay, place.israel),
                hebrewDay = hebDay,
            )
        }
    }
}

fun isAssurBemelacha(date: LocalDate, israel: Boolean): Boolean =
    ZmanimCalc.jewishCalendar(date, israel).isAssurBemelacha

/**
 * The home list: the current prayer first, then the rest of the day in order, then additions.
 * Empty on Shabbat / Yom Tov; prayers that fall on one are left out.
 */
fun orderedPrayers(settings: AppSettings, day: DayModel): List<Prayer> {
    if (day.restDay) return emptyList()
    val auto = allOrdered(settings, day).filterNot { day.isForbidden(it) }
    if (settings.homeOrder.isEmpty() && settings.homeHidden.isEmpty()) return auto
    val current = auto.firstOrNull()
    val rank = settings.homeOrder.withIndex().associate { (i, id) -> id to i }
    val ordered = if (settings.homeOrder.isEmpty()) auto
    else auto.withIndex().sortedWith(compareBy({ rank[it.value.id] ?: Int.MAX_VALUE }, { it.index })).map { it.value }
    val visible = ordered.filter { it.id !in settings.homeHidden || (settings.currentFirst && it == current) }
    return if (settings.currentFirst && current != null && current in visible) listOf(current) + (visible - current) else visible
}

private fun allOrdered(settings: AppSettings, day: DayModel): List<Prayer> {
    val main = when (day.current) {
        "svc:shacharit" -> listOf("svc:shacharit", "svc:mincha", "svc:maariv")
        "svc:mincha" -> listOf("svc:mincha", "svc:maariv", "svc:shacharit")
        else -> listOf("svc:maariv", "svc:shacharit", "svc:mincha")
    }.mapNotNull { Prayers.byId(it) }.toMutableList()

    if (isOmerTonight(day)) {
        val i = main.indexOfFirst { it.id == "svc:maariv" }
        main.add(i + 1, Prayers.byId("svc:omer")!!)
    }
    if (settings.nusach == "ashkenaz" && isSlichotDay(day.dayDate, day.place.israel)) {
        main.add(if (day.current == "svc:mincha") main.size else 0, Prayers.byId("svc:slichot")!!)
    }
    val custom = settings.customPrayers.map { customPrayer(it) } +
        settings.bookmarks.filter { it.onHome }.filter { b ->
            val p = Prayers.byId(b.prayerId) ?: settings.customPrayers.firstOrNull { "custom:${it.id}" == b.prayerId }?.let { customPrayer(it) }
            p != null && !day.isForbidden(p)
        }.map { bookmarkPrayer(it) }
    val seasonal = seasonalExtras(day, settings)
    return main + custom + Prayers.tehillim.take(1) + seasonal + (Prayers.extras + Prayers.texts).filterNot { it in seasonal } +
        Prayers.tehillim.drop(1)
}

fun isOmerTonight(day: DayModel): Boolean =
    ZmanimCalc.jewishCalendar(day.nightDate, day.place.israel).dayOfOmer > 0

/** Extras worth bringing to the top on their days. */
private fun seasonalExtras(day: DayModel, settings: AppSettings): List<Prayer> {
    val jc = ZmanimCalc.jewishCalendar(day.dayDate, day.place.israel)
    val night = ZmanimCalc.jewishCalendar(day.nightDate, day.place.israel)
    val ids = mutableListOf<String>()
    if (jc.isChanukah || night.isChanukah) ids += "extra:hadlakat_ner_chanukah"
    if (isPurimFor(jc, settings.purimDate) || isPurimFor(night, settings.purimDate)) ids += "extra:megillat_esther"
    if (jc.yomTovIndex == com.kosherjava.zmanim.hebrewcalendar.JewishCalendar.TISHA_BEAV) {
        ids += "extra:megillat_eicha"; ids += "extra:kinot_tisha_beav"
    }
    if (jc.isAseresYemeiTeshuva || jc.isTaanis) ids += "extra:avinu_malkenu"
    if (com.siduri.app.reminders.Scheduler.isHamanDay(day.dayDate, day.place.israel)) ids += Prayers.HAMAN
    if (com.siduri.app.reminders.Scheduler.isShelahDay(day.dayDate, day.place.israel)) ids += Prayers.SHELAH
    if (jc.jewishMonth == com.kosherjava.zmanim.hebrewcalendar.JewishDate.NISSAN) ids += "text:birkat_hailanot"
    if (SpecialToday.levanaOpen(day.place, Date(), settings.levanaFrom) != null) ids += "extra:kiddush_levana"
    return ids.mapNotNull { Prayers.byId(it) }
}

/**
 * Ashkenazi slichot: from the Sunday (Motzaei Shabbat) that leaves at least four days
 * before Rosh Hashana, until Yom Kippur, except Shabbat and Rosh Hashana.
 */
fun isSlichotDay(date: LocalDate, israel: Boolean): Boolean {
    val jc = ZmanimCalc.jewishCalendar(date, israel)
    val nextYear = if (jc.jewishMonth == com.kosherjava.zmanim.hebrewcalendar.JewishDate.TISHREI) jc.jewishYear else jc.jewishYear + 1
    val rh = com.kosherjava.zmanim.hebrewcalendar.JewishCalendar(nextYear, com.kosherjava.zmanim.hebrewcalendar.JewishDate.TISHREI, 1)
    val rhDate = LocalDate.of(rh.gregorianYear, rh.gregorianMonth + 1, rh.gregorianDayOfMonth)
    var start = rhDate.minusDays(4)
    while (start.dayOfWeek != DayOfWeek.SUNDAY) start = start.minusDays(1)
    val yk = rhDate.plusDays(9)
    if (date.isBefore(start) || date.isAfter(yk.minusDays(1))) return false
    if (date.dayOfWeek == DayOfWeek.SATURDAY) return false
    if (date == rhDate || date == rhDate.plusDays(1)) return false
    return true
}

/** Purim by the user's custom: the 14th, the 15th (walled cities), or both. Adar II in a leap year. */
fun isPurimFor(jc: com.kosherjava.zmanim.hebrewcalendar.JewishCalendar, purimDate: String): Boolean {
    val adar = if (jc.isJewishLeapYear) com.kosherjava.zmanim.hebrewcalendar.JewishDate.ADAR_II else com.kosherjava.zmanim.hebrewcalendar.JewishDate.ADAR
    if (jc.jewishMonth != adar) return false
    return when (jc.jewishDayOfMonth) {
        14 -> purimDate != "fifteenth"
        15 -> purimDate != "fourteenth"
        else -> false
    }
}

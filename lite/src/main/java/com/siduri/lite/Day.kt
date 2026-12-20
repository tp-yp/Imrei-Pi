package com.siduri.lite

import com.kosherjava.zmanim.ComplexZmanimCalendar
import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.hebrewcalendar.JewishDate
import com.kosherjava.zmanim.util.GeoLocation
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * The same day logic as the main app (prayer/Prayers.kt, zmanim/Zmanim.kt), written with
 * java.util.Calendar only: java.time does not exist on Android 4.4.
 */

/** A civil date. Arithmetic is done in UTC so no time zone can shift the day. */
data class Ymd(val y: Int, val m: Int, val d: Int) : Comparable<Ymd> {
    private fun utc(): GregorianCalendar = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { clear(); set(y, m - 1, d, 12, 0, 0) }
    fun plusDays(n: Int): Ymd = utc().apply { add(Calendar.DAY_OF_MONTH, n) }.let { Ymd(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
    /** 1 = Sunday … 7 = Shabbat. */
    val dow: Int get() = utc().get(Calendar.DAY_OF_WEEK)
    override fun compareTo(other: Ymd): Int = compareValuesBy(this, other, { it.y }, { it.m }, { it.d })
    override fun toString(): String = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m, d)

    companion object {
        fun of(date: Date, tz: TimeZone): Ymd = GregorianCalendar(tz).apply { time = date }
            .let { Ymd(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
    }
}

data class Place(val name: String, val lat: Double, val lon: Double, val elevation: Double, val tz: String, val israel: Boolean) {
    val zone: TimeZone get() = TimeZone.getTimeZone(tz)

    companion object {
        fun of(cityId: String): Place {
            val c = Cities.byId(cityId) ?: Cities.all.first()
            return Place(c.name, c.lat, c.lon, c.elevation, c.tz, c.israel)
        }
    }
}

object Cal {
    fun jewish(date: Ymd, israel: Boolean): JewishCalendar = JewishCalendar().apply {
        setGregorianDate(date.y, date.m - 1, date.d)
        inIsrael = israel
    }

    fun isAssurBemelacha(date: Ymd, israel: Boolean): Boolean = jewish(date, israel).isAssurBemelacha

    private fun zmanimCalendar(date: Ymd, place: Place): ComplexZmanimCalendar {
        val geo = GeoLocation(place.name, place.lat, place.lon, place.elevation, place.zone)
        val czc = ComplexZmanimCalendar(geo)
        czc.calendar = GregorianCalendar(place.zone).apply { clear(); set(date.y, date.m - 1, date.d, 12, 0, 0) }
        czc.isUseElevation = place.israel
        czc.candleLightingOffset = when {
            place.name == "ירושלים" -> 40.0
            place.israel -> 30.0
            else -> 18.0
        }
        return czc
    }

    /** label → time, in display order. */
    fun zmanim(date: Ymd, place: Place): List<Pair<String, Date>> {
        val c = zmanimCalendar(date, place)
        val jc = jewish(date, place.israel)
        val list = mutableListOf<Pair<String, Date?>>(
            "עלות השחר" to c.alosHashachar,
            "משיכיר (טלית ותפילין)" to c.misheyakir11Point5Degrees,
            "הנץ החמה" to c.sunrise,
            "סוף זמן ק״ש מג״א" to c.sofZmanShmaMGA,
            "סוף זמן ק״ש גר״א" to c.sofZmanShmaGRA,
            "סוף זמן תפילה מג״א" to c.sofZmanTfilaMGA,
            "סוף זמן תפילה גר״א" to c.sofZmanTfilaGRA,
            "חצות היום" to c.chatzos,
            "מנחה גדולה" to c.minchaGedola,
            "מנחה קטנה" to c.minchaKetana,
            "פלג המנחה" to c.plagHamincha,
        )
        if (jc.hasCandleLighting() && !jc.isAssurBemelacha) list += "הדלקת נרות" to c.candleLighting
        list += "שקיעה" to c.sunset
        list += "צאת הכוכבים" to c.tzaisGeonim8Point5Degrees
        list += "צאת הכוכבים ר״ת" to c.tzais72
        list += "חצות הלילה" to c.solarMidnight
        return list.mapNotNull { (k, d) -> d?.let { k to it } }
    }

    private val formatter = HebrewDateFormatter().apply {
        isHebrewFormat = true
        isUseGershGershayim = true
    }

    fun hebrewDate(date: Ymd, israel: Boolean): String = formatter.format(jewish(date, israel))

    fun dayInfo(date: Ymd, israel: Boolean): String {
        val jc = jewish(date, israel)
        val parts = mutableListOf<String>()
        formatter.formatYomTov(jc).takeIf { it.isNotBlank() }?.let { parts += it }
        if (jc.isRoshChodesh) formatter.formatRoshChodesh(jc).takeIf { it.isNotBlank() && it !in parts }?.let { parts += it }
        if (jc.dayOfOmer > 0) parts += formatter.formatOmer(jc)
        return parts.joinToString(" · ")
    }

    /** Ashkenazi slichot: from the Sunday leaving at least four days before Rosh Hashana, until Yom Kippur. */
    fun isSlichotDay(date: Ymd, israel: Boolean): Boolean {
        val jc = jewish(date, israel)
        val nextYear = if (jc.jewishMonth == JewishDate.TISHREI) jc.jewishYear else jc.jewishYear + 1
        val rh = JewishCalendar(nextYear, JewishDate.TISHREI, 1)
        val rhDate = Ymd(rh.gregorianYear, rh.gregorianMonth + 1, rh.gregorianDayOfMonth)
        var start = rhDate.plusDays(-4)
        while (start.dow != Calendar.SUNDAY) start = start.plusDays(-1)
        val yk = rhDate.plusDays(9)
        if (date < start || date > yk.plusDays(-1)) return false
        if (date.dow == Calendar.SATURDAY) return false
        if (date == rhDate || date == rhDate.plusDays(1)) return false
        return true
    }

    fun isPurimFor(jc: JewishCalendar, purimDate: String): Boolean {
        val adar = if (jc.isJewishLeapYear) JewishDate.ADAR_II else JewishDate.ADAR
        if (jc.jewishMonth != adar) return false
        return when (jc.jewishDayOfMonth) {
            14 -> purimDate != "fifteenth"
            15 -> purimDate != "fourteenth"
            else -> false
        }
    }
}

/** Where we are in the halachic day, and which prayers the home screen offers. */
class DayModel(val place: Place, now: Date, private val nusach: String, private val purimDate: String) {
    val civilToday: Ymd = Ymd.of(now, place.zone)
    val dayDate: Ymd
    val nightDate: Ymd
    val current: String

    init {
        val z = Cal.zmanim(civilToday, place).toMap()
        val alos = z["עלות השחר"]
        val chatzos = z["חצות היום"]
        val sunset = z["שקיעה"]
        val beforeAlos = alos != null && now.before(alos)
        val afterSunset = sunset != null && !now.before(sunset)
        current = when {
            beforeAlos || afterSunset -> "maariv"
            chatzos != null && now.before(chatzos) -> "shacharit"
            else -> "mincha"
        }
        dayDate = if (afterSunset) civilToday.plusDays(1) else civilToday
        nightDate = if (beforeAlos) civilToday else civilToday.plusDays(1)
    }

    /** Shabbat and Yom Tov: no prayers are shown (no phone use then). */
    val restDay: Boolean get() = Cal.isAssurBemelacha(dayDate, place.israel)

    fun dateFor(service: String): Ymd = when (service) {
        "maariv", "omer" -> nightDate
        "mincha" -> civilToday
        else -> dayDate
    }

    fun forbidden(service: String) = Cal.isAssurBemelacha(dateFor(service), place.israel)

    /** The daily services in order, the current one first, without those that fall on Shabbat / Yom Tov. */
    fun services(): List<String> {
        if (restDay) return emptyList()
        val main = when (current) {
            "shacharit" -> mutableListOf("shacharit", "mincha", "maariv")
            "mincha" -> mutableListOf("mincha", "maariv", "shacharit")
            else -> mutableListOf("maariv", "shacharit", "mincha")
        }
        if (Cal.jewish(nightDate, place.israel).dayOfOmer > 0) main.add(main.indexOf("maariv") + 1, "omer")
        if (nusach == "ashkenaz" && Cal.isSlichotDay(dayDate, place.israel)) main.add(if (current == "mincha") main.size else 0, "slichot")
        return main.filterNot { forbidden(it) }
    }

    /** Extras worth bringing to the top on their days. */
    fun seasonal(): List<String> {
        val jc = Cal.jewish(dayDate, place.israel)
        val night = Cal.jewish(nightDate, place.israel)
        val ids = mutableListOf<String>()
        if (jc.isChanukah || night.isChanukah) ids += "hadlakat_ner_chanukah"
        if (Cal.isPurimFor(jc, purimDate) || Cal.isPurimFor(night, purimDate)) ids += "megillat_esther"
        if (jc.yomTovIndex == JewishCalendar.TISHA_BEAV) { ids += "megillat_eicha"; ids += "kinot_tisha_beav" }
        if (jc.isAseresYemeiTeshuva || jc.isTaanis) ids += "avinu_malkenu"
        return ids
    }

    fun toJson(): JSONObject {
        val jc = Cal.jewish(dayDate, place.israel)
        return JSONObject()
            .put("place", place.name)
            .put("israel", place.israel)
            .put("civilToday", civilToday.toString())
            .put("dayDate", dayDate.toString())
            .put("nightDate", nightDate.toString())
            .put("current", current)
            .put("restDay", restDay)
            .put("shabbat", dayDate.dow == Calendar.SATURDAY)
            .put("hebrewDate", Cal.hebrewDate(dayDate, place.israel))
            .put("dayInfo", Cal.dayInfo(dayDate, place.israel))
            .put("services", JSONArray(services()))
            .put("dates", JSONObject().apply {
                for (s in listOf("shacharit", "mincha", "maariv", "omer", "slichot")) put(s, dateFor(s).toString())
            })
            .put("seasonal", JSONArray(seasonal()))
            .put("hebDay", jc.jewishDayOfMonth)
            .put("monthDays", jc.daysInJewishMonth)
    }
}

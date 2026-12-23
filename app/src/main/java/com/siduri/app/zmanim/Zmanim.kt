package com.siduri.app.zmanim

import com.kosherjava.zmanim.ComplexZmanimCalendar
import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.util.GeoLocation
import com.siduri.app.data.AppSettings
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.GregorianCalendar
import java.util.TimeZone

/** The zmanim the app shows and can remind about, in display order. */
enum class ZmanKey(val label: String) {
    ALOS("עלות השחר"),
    MISHEYAKIR("משיכיר (טלית ותפילין)"),
    SUNRISE("הנץ החמה"),
    SOF_SHMA_MGA("סוף זמן ק״ש מג״א"),
    SOF_SHMA_GRA("סוף זמן ק״ש גר״א"),
    SOF_TFILA_MGA("סוף זמן תפילה מג״א"),
    SOF_TFILA_GRA("סוף זמן תפילה גר״א"),
    CHATZOS("חצות היום"),
    MINCHA_GEDOLA("מנחה גדולה"),
    MINCHA_KETANA("מנחה קטנה"),
    PLAG("פלג המנחה"),
    CANDLES("הדלקת נרות"),
    SUNSET("שקיעה"),
    TZEIT("צאת הכוכבים"),
    TZEIT_RT("צאת הכוכבים ר״ת"),
    CHATZOS_LAYLA("חצות הלילה"),
}

data class Zman(val key: ZmanKey, val time: Date)

/** A resolved place for calculations. */
data class Place(
    val name: String,
    val lat: Double,
    val lon: Double,
    val elevation: Double,
    val tz: String,
    val israel: Boolean,
) {
    val zone: ZoneId get() = runCatching { ZoneId.of(tz) }.getOrDefault(ZoneId.systemDefault())

    companion object {
        fun from(s: AppSettings): Place {
            if (s.cityId != "gps") {
                val c = Cities.byId(s.cityId) ?: Cities.all.first()
                return Place(c.name, c.lat, c.lon, c.elevation, c.tz, c.israel)
            }
            val israel = s.gpsTz == "Asia/Jerusalem" || s.gpsTz == "Asia/Tel_Aviv" ||
                (s.gpsLat in 29.4..33.4 && s.gpsLon in 34.2..35.95)
            return Place("מיקום נוכחי", s.gpsLat, s.gpsLon, s.gpsElevation.coerceAtLeast(0.0), s.gpsTz, israel)
        }
    }
}

object ZmanimCalc {

    private fun calendarFor(date: LocalDate, place: Place): ComplexZmanimCalendar {
        val tz = TimeZone.getTimeZone(place.tz)
        val geo = GeoLocation(place.name, place.lat, place.lon, place.elevation, tz)
        val czc = ComplexZmanimCalendar(geo)
        val cal = GregorianCalendar(tz).apply {
            clear()
            set(date.year, date.monthValue - 1, date.dayOfMonth, 12, 0, 0)
        }
        czc.calendar = cal
        czc.isUseElevation = place.israel   // Israeli luachot account for elevation
        czc.candleLightingOffset = when {
            place.name == "ירושלים" -> 40.0
            place.israel -> 30.0
            else -> 18.0
        }
        return czc
    }

    fun jewishCalendar(date: LocalDate, israel: Boolean): JewishCalendar =
        JewishCalendar(date).apply { inIsrael = israel }

    fun zmanim(date: LocalDate, place: Place): List<Zman> {
        val c = calendarFor(date, place)
        val jc = jewishCalendar(date, place.israel)
        val list = mutableListOf<Pair<ZmanKey, Date?>>(
            ZmanKey.ALOS to c.alosHashachar,
            ZmanKey.MISHEYAKIR to c.misheyakir11Point5Degrees,
            ZmanKey.SUNRISE to c.sunrise,
            ZmanKey.SOF_SHMA_MGA to c.sofZmanShmaMGA,
            ZmanKey.SOF_SHMA_GRA to c.sofZmanShmaGRA,
            ZmanKey.SOF_TFILA_MGA to c.sofZmanTfilaMGA,
            ZmanKey.SOF_TFILA_GRA to c.sofZmanTfilaGRA,
            ZmanKey.CHATZOS to c.chatzos,
            ZmanKey.MINCHA_GEDOLA to c.minchaGedola,
            ZmanKey.MINCHA_KETANA to c.minchaKetana,
            ZmanKey.PLAG to c.plagHamincha,
        )
        if (jc.hasCandleLighting() && !jc.isAssurBemelacha) list += ZmanKey.CANDLES to c.candleLighting
        list += ZmanKey.SUNSET to c.sunset
        list += ZmanKey.TZEIT to c.tzaisGeonim8Point5Degrees
        list += ZmanKey.TZEIT_RT to c.tzais72
        list += ZmanKey.CHATZOS_LAYLA to c.solarMidnight
        return list.mapNotNull { (k, d) -> d?.let { Zman(k, it) } }
    }

    fun time(date: LocalDate, place: Place, key: ZmanKey): Date? = zmanim(date, place).firstOrNull { it.key == key }?.time

    private val formatter = HebrewDateFormatter().apply {
        isHebrewFormat = true
        isUseGershGershayim = true
    }

    /** "ט״ז כסלו תשפ״ז" */
    fun hebrewDate(date: LocalDate, israel: Boolean): String = formatter.format(jewishCalendar(date, israel))

    /** "כ״ד", or with the month "כ״ד אדר" (for the date widget). */
    fun hebrewDay(date: LocalDate, israel: Boolean, withMonth: Boolean): String {
        val jc = jewishCalendar(date, israel)
        val d = formatter.formatHebrewNumber(jc.jewishDayOfMonth)
        return if (withMonth) d + " " + formatter.formatMonth(jc) else d
    }

    /** Holiday / parsha / omer line, e.g. "חנוכה · נר ג׳", or "" on a plain weekday. */
    fun dayInfo(date: LocalDate, israel: Boolean): String {
        val jc = jewishCalendar(date, israel)
        val parts = mutableListOf<String>()
        formatter.formatYomTov(jc).takeIf { it.isNotBlank() }?.let { parts += it }
        if (jc.isRoshChodesh) formatter.formatRoshChodesh(jc).takeIf { it.isNotBlank() && it !in parts }?.let { parts += it }
        if (jc.dayOfOmer > 0) parts += formatter.formatOmer(jc)
        return parts.joinToString(" · ")
    }
}

/** Calendar date of "now" in the place's time zone. */
fun todayAt(place: Place, now: Date = Date()): LocalDate =
    now.toInstant().atZone(place.zone).toLocalDate()

fun Date.minutesOfDay(place: Place): Int {
    val z = toInstant().atZone(place.zone)
    return z.hour * 60 + z.minute
}

/** 1 = Sunday … 7 = Saturday, as in java.util.Calendar. */
fun LocalDate.sundayFirstDow(): Int = dayOfWeek.value % 7 + 1

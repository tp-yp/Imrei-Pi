package com.siduri.app.zmanim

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

/** The time that comes next for the prayer of this hour, shown under its name on the home page. */
object NextTime {
    /** What is shown after what, and the words for it. */
    private val DAY = mapOf(
        "shacharit" to listOf(
            ZmanKey.SOF_SHMA_MGA to "סוף זמן ק״ש מג״א", ZmanKey.SOF_SHMA_GRA to "סוף זמן ק״ש הגר״א",
            ZmanKey.SOF_TFILA_MGA to "סוף זמן תפילה מג״א", ZmanKey.SOF_TFILA_GRA to "סוף זמן תפילה הגר״א",
            ZmanKey.CHATZOS to "חצות היום"),
        "mincha" to listOf(ZmanKey.MINCHA_GEDOLA to "זמן מנחה גדולה", ZmanKey.PLAG to "פלג המנחה", ZmanKey.SUNSET to "שקיעת החמה"),
    )

    /**
     * [today] the zmanim of the civil day, [yesterday] and [tomorrow] of the days around it, in
     * milliseconds. After midnight the night belongs to yesterday ([beforeDawn]).
     * Null when nothing is left (a place and season with no such time).
     */
    fun of(service: String, now: Long, beforeDawn: Boolean,
           yesterday: Map<ZmanKey, Long>, today: Map<ZmanKey, Long>, tomorrow: Map<ZmanKey, Long>): Pair<String, Long>? {
        val night = if (beforeDawn) yesterday else today
        val morning = if (beforeDawn) today else tomorrow
        val list = DAY[service]?.map { (k, label) -> label to today[k] } ?: listOf(
            "צאת הכוכבים" to night[ZmanKey.TZEIT], "חצות הלילה" to night[ZmanKey.CHATZOS_LAYLA], "עלות השחר" to morning[ZmanKey.ALOS])
        for ((label, t) in list) if (t != null && t > now) return label to t
        return null
    }
}

object OmerTime {
    /**
     * When to remind of the Omer on the evening whose tzeit is [tzeit]: [after] minutes after it,
     * or at the hour [hour] (minutes of the day, -1 = none). An hour before noon is that of the
     * next morning ([nextDay] its start), and one before tzeit waits for tzeit.
     */
    fun at(hour: Int, after: Int, day: Long, nextDay: Long, tzeit: Long): Long =
        if (hour < 0) tzeit + after * 60_000L
        else maxOf(tzeit, (if (hour < 12 * 60) nextDay else day) + hour * 60_000L)
}

package com.siduri.app.util

/** Hebrew numerals, both ways. Plain Kotlin, so the unit tests run it. */
object Gematria {
    fun format(n: Int): String {
        if (n <= 0) return n.toString()
        val sb = StringBuilder()
        var x = n
        val hundreds = listOf(400 to "ת", 300 to "ש", 200 to "ר", 100 to "ק")
        for ((v, l) in hundreds) while (x >= v) { sb.append(l); x -= v }
        when (x) {
            15 -> { sb.append("טו"); x = 0 }
            16 -> { sb.append("טז"); x = 0 }
        }
        val tens = "יכלמנסעפצ"
        if (x >= 10) { sb.append(tens[x / 10 - 1]); x %= 10 }
        if (x > 0) sb.append("אבגדהוזחט"[x - 1])
        return sb.toString()
    }

    private val VALUES = mapOf('א' to 1, 'ב' to 2, 'ג' to 3, 'ד' to 4, 'ה' to 5, 'ו' to 6, 'ז' to 7, 'ח' to 8, 'ט' to 9,
        'י' to 10, 'כ' to 20, 'ך' to 20, 'ל' to 30, 'מ' to 40, 'ם' to 40, 'נ' to 50, 'ן' to 50, 'ס' to 60, 'ע' to 70,
        'פ' to 80, 'ף' to 80, 'צ' to 90, 'ץ' to 90, 'ק' to 100, 'ר' to 200, 'ש' to 300, 'ת' to 400)

    /**
     * A number typed as digits ("113") or as letters ("קיג", "קי״ג", "פרק קיג"), or null.
     * Letters count only in the order of a number, from the large to the small (טו and טז
     * included), so a word that is not a number is not taken for one.
     */
    fun parse(typed: String): Int? {
        val s = typed.trim().removePrefix("פרק ").filter { it.isDigit() || it in VALUES }
        if (s.isEmpty() || typed.any { it.isLetterOrDigit() && !it.isDigit() && it !in VALUES }) return null
        if (s.all { it.isDigit() }) return s.toIntOrNull()
        if (s.any { it.isDigit() }) return null
        var sum = 0
        var prev = Int.MAX_VALUE
        for (c in s) {
            val v = VALUES.getValue(c)
            // each letter smaller than the one before it, but ת may come twice
            if (v > prev || (v == prev && v != 400)) return null
            // one letter of each size: tens after tens or ones after ones only in טו, טז
            if (v < 10 && prev < 10 && !(prev == 9 && (v == 6 || v == 7))) return null
            if (v in 10..99 && prev in 10..99) return null
            sum += v; prev = v
        }
        return sum
    }
}

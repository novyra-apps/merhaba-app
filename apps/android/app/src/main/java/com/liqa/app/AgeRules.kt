package com.liqa.app

/**
 * Exact-age rules (no java.time: minSdk 24). Dates are "YYYY-MM-DD".
 * The server applies the same rule, so a phone with a wrong clock cannot
 * get an under-18 profile stored.
 */
object AgeRules {
    const val MIN_AGE = 18

    data class Ymd(val y: Int, val m: Int, val d: Int)

    private fun daysIn(y: Int, m: Int): Int = when (m) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        else -> if ((y % 4 == 0 && y % 100 != 0) || y % 400 == 0) 29 else 28
    }

    fun parse(s: String): Ymd? {
        val m = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").matchEntire(s) ?: return null
        val (ys, ms, ds) = m.destructured
        val y = ys.toInt(); val mo = ms.toInt(); val d = ds.toInt()
        if (y < 1 || mo !in 1..12 || d !in 1..daysIn(y, mo)) return null
        return Ymd(y, mo, d)
    }

    fun format(y: Int, m: Int, d: Int) = String.format(java.util.Locale.ROOT, "%04d-%02d-%02d", y, m, d)

    /** Whole years on [today]; -1 when [birthDate] is not a real date or lies in the future. */
    fun ageOn(birthDate: String, today: Ymd): Int {
        val b = parse(birthDate) ?: return -1
        var age = today.y - b.y
        if (today.m < b.m || (today.m == b.m && today.d < b.d)) age--
        return if (age < 0) -1 else age
    }

    fun isAdult(birthDate: String, today: Ymd) = ageOn(birthDate, today) >= MIN_AGE

    fun today(): Ymd {
        val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        return Ymd(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
    }
}

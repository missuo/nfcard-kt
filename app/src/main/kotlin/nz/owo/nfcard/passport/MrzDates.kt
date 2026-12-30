package nz.owo.nfcard.passport

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Adds the century that the dates in the MRZ (YYMMDD) leave out. */
object MrzDates {

    /** The latest date that is not in the future: nobody can be born tomorrow, and few holders are over 100. */
    fun birth(yymmdd: String, today: LocalDate = LocalDate.now()): String {
        if (!isDate(yymmdd)) return yymmdd
        // Unknown months and days are "<<"
        val isPast = yymmdd.replace('<', '0') <= today.format(YYMMDD)
        return (if (isPast) "20" else "19") + yymmdd
    }

    /** Always in this century, as there were no electronic passports before. */
    fun expiry(yymmdd: String): String = if (isDate(yymmdd)) "20$yymmdd" else yymmdd

    /** YYYYMMDD to YYYY-MM-DD. */
    fun withDashes(date: String): String =
        if (date.length == 8) "${date.take(4)}-${date.substring(4, 6)}-${date.substring(6)}" else date

    private fun isDate(text: String) = text.length == 6 && text.take(2).all { it in '0'..'9' }

    private val YYMMDD = DateTimeFormatter.ofPattern("yyMMdd", java.util.Locale.ROOT)
}

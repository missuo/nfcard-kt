package nz.owo.nfcard.passport

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class MrzDatesTest {

    private val today = LocalDate.of(2026, 12, 30)

    @Test
    fun bornInTheLastHundredYears() {
        assertEquals("19900115", MrzDates.birth("900115", today))
        assertEquals("19270101", MrzDates.birth("270101", today))
        assertEquals("20050607", MrzDates.birth("050607", today))
        assertEquals("20000229", MrzDates.birth("000229", today))
    }

    /** The day counts, not only the year. */
    @Test
    fun neverBornInTheFuture() {
        assertEquals("20261230", MrzDates.birth("261230", today))
        assertEquals("19261231", MrzDates.birth("261231", today))
    }

    @Test
    fun birthDateWithUnknownDay() {
        assertEquals("202612<<", MrzDates.birth("2612<<", today))
        assertEquals("1985<<<<", MrzDates.birth("85<<<<", today))
    }

    @Test
    fun expiresInThisCentury() {
        assertEquals("20350101", MrzDates.expiry("350101"))
        assertEquals("20181231", MrzDates.expiry("181231"))
        assertEquals("20500101", MrzDates.expiry("500101"))
    }

    @Test
    fun leavesOtherTextAlone() {
        assertEquals("", MrzDates.birth("", today))
        assertEquals("ABCDEF", MrzDates.expiry("ABCDEF"))
        assertEquals("2035-01-01", MrzDates.withDashes("20350101"))
        assertEquals("", MrzDates.withDashes(""))
    }
}

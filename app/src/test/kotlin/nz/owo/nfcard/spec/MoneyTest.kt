package nz.owo.nfcard.spec

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {

    @Test
    fun symbolGoesAfterTheSign() {
        assertEquals("JP¥1290", Spec.formatMoney(1290f, Spec.CUR.JPY))
        assertEquals("-HK$2.50", Spec.formatMoney(-2.5f, Spec.CUR.HKD))
        assertEquals("+₩46000", Spec.withSymbol("+46000", "₩"))
        assertEquals("5.00", Spec.formatMoney(5f, null))
    }

    @Test
    fun oldHistoryEntries() {
        assertEquals("JP¥77", Spec.modernizeMoney("77 日元"))
        assertEquals("CN¥1000.00", Spec.modernizeMoney("1000.00 元"))
        assertEquals("-HK$2.50", Spec.modernizeMoney("-2.50 HKD"))
        assertEquals("2021.01.01 - 2026.01.01", Spec.modernizeMoney("2021.01.01 - 2026.01.01"))
        assertEquals("12 trips", Spec.modernizeMoney("12 trips"))
        assertEquals("₩", Spec.currencySymbol("韩元"))
        assertEquals("₩", Spec.currencySymbol("₩"))
    }
}

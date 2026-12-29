package nz.owo.nfcard.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionLineTest {

    @Test
    fun transitCards() {
        assertEquals(
            TransactionLine(
                "2026.12.01", "08:31", "乘车", "-210", "1290",
                Route(StationName("新橋", "Shinbashi"), StationName("0199", null)), null, null,
            ),
            TransactionLine.parse("2026.12.01 08:31 乘车 -210 → 1290 [新橋 / Shinbashi → 0199]"),
        )
        assertEquals(
            TransactionLine(null, null, "Top-up", "+46000", "46000", null, null, null),
            TransactionLine.parse("----.--.-- Top-up +46000 → 46000"),
        )
        assertEquals(
            TransactionLine("2026.12.01", null, "Trip", null, null, null, null, null),
            TransactionLine.parse("2026.12.01 Trip"),
        )
        // Saved by older versions
        assertEquals("0103-010B", TransactionLine.parse("2026.12.01 乘车 -210 → 1290 [0103-010B]")?.note)
    }

    @Test
    fun koreanCards() {
        val line = TransactionLine.parse("2026.12.01 08:31 Trip -1550 → 9560 [no:20] [t:0720090020019137]")!!
        assertEquals("20", line.number)
        assertEquals("0720090020019137", line.terminal)
        assertEquals("11110", line.balanceBefore)
        assertNull(line.note)
    }

    @Test
    fun chineseCards() {
        assertEquals(
            TransactionLine("2026.12.01", "08:31", null, "-2.50", null, null, "1.00", "112233445566"),
            TransactionLine.parse("2026.12.01 08:31 -2.50 [o:1.00] [112233445566]"),
        )
        assertEquals(
            TransactionLine("2026.12.01", null, null, "+20.00", null, null, null, null),
            TransactionLine.parse("2026.12.01 **:** +20.00"),
        )
    }

    @Test
    fun otherTextIsLeftAlone() {
        assertNull(TransactionLine.parse("something else"))
    }
}

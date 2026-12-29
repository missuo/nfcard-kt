package nz.owo.nfcard.nfc.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class FelicaReaderTest {

    @Test
    fun octopusUsesTheOffsetSince2017() {
        assertEquals(17.5f, FelicaReader.parseBalance(FelicaReader.SYS_OCTOPUS, block(675)), 0f)
        // From Metrodroid's test2018Card
        assertEquals(-14.4f, FelicaReader.parseBalance(FelicaReader.SYS_OCTOPUS, block(0x164)), 0f)
    }

    @Test
    fun shenzhenTongKeepsTheOldOffset() {
        assertEquals(32.5f, FelicaReader.parseBalance(FelicaReader.SYS_SZT, block(675)), 0f)
    }

    private fun block(value: Int) = ByteArray(16).also {
        it[2] = (value shr 8).toByte()
        it[3] = value.toByte()
    }
}

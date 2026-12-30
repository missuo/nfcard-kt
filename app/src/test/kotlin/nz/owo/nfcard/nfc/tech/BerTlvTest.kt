package nz.owo.nfcard.nfc.tech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BerTlvTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun primitives(s: String): List<String> {
        val out = Iso7816.BerHouse()
        Iso7816.BerTLV.extractPrimitives(out, hex(s))
        return out.tlvs.map { "${it.t}=${it.v}" }
    }

    @Test
    fun readsNestedValues() {
        assertEquals(listOf("5A=1234", "9F79=000000000300"), primitives("700D5A0212349F7906000000000300"))
    }

    @Test
    fun ignoresPlainData() {
        assertEquals(emptyList<String>(), primitives("3F84FFFFFFFF000031010000FFFF"))
        assertEquals(emptyList<String>(), primitives("FFFFFFFFFFFFFFFFFFFF"))
        assertEquals(emptyList<String>(), primitives("5A847FFFFFFF00000000"))
    }

    @Test
    fun keepsValuesBeforePlainData() {
        assertEquals(listOf("5A=1234"), primitives("5A021234FFFFFFFFFFFF"))
    }

    @Test
    fun acceptsAnEmptyAnswer() {
        assertNull(Iso7816.BerTLV.readOrNull(Iso7816.Response(hex("9000")).getBytes(), 0))
    }
}

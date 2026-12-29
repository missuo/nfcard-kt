package nz.owo.nfcard.passport

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.EOFException

class PassportProgressTest {

    private val content = ByteArray(1000) { it.toByte() }

    // Returns at most 223 bytes at a time, like the passport chip
    private fun chipStream() = object : ByteArrayInputStream(content) {
        override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 223))
    }

    @Test
    fun readsEverythingAndReportsEachBlock() {
        val fractions = mutableListOf<Float>()
        val result = chipStream().readWithProgress(content.size) { fractions += it }
        assertArrayEquals(content, result.readBytes())
        assertEquals(listOf(0.223f, 0.446f, 0.669f, 0.892f, 1f), fractions)
    }

    @Test
    fun failsOnTruncatedFile() {
        assertThrows(EOFException::class.java) { chipStream().readWithProgress(1001) {} }
    }
}

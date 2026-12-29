package nz.owo.nfcard.passport

import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.InputStream

enum class PassportStep { CONNECTING, DETAILS, CERTIFICATE, PHOTO }

/** Reading progress; [fraction] runs from 0 to 1. */
data class PassportProgress(val step: PassportStep, val fraction: Float)

/** Reads [length] bytes into memory, reporting the fraction read after each block from the chip. */
internal fun InputStream.readWithProgress(length: Int, onFraction: (Float) -> Unit): ByteArrayInputStream {
    val bytes = ByteArray(length)
    var count = 0
    while (count < length) {
        val n = read(bytes, count, length - count)
        if (n < 0) throw EOFException("File ended after $count of $length bytes")
        count += n
        onFraction(count.toFloat() / length)
    }
    return ByteArrayInputStream(bytes)
}

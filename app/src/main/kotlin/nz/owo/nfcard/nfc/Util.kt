package nz.owo.nfcard.nfc

object Util {
    private val HEX = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'A', 'B', 'C', 'D', 'E', 'F'
    )

    fun toBytes(a: Int): ByteArray = byteArrayOf(
        (a ushr 24 and 0xFF).toByte(),
        (a ushr 16 and 0xFF).toByte(),
        (a ushr 8 and 0xFF).toByte(),
        (a and 0xFF).toByte()
    )

    fun testBit(data: Byte, bit: Int): Boolean {
        val mask = ((1 shl bit) and 0xFF).toByte()
        return (data.toInt() and mask.toInt()) == mask.toInt()
    }

    fun toInt(b: ByteArray, s: Int, n: Int): Int {
        var ret = 0
        val e = s + n
        for (i in s until e) {
            ret = ret shl 8
            ret = ret or (b[i].toInt() and 0xFF)
        }
        return ret
    }

    fun toIntR(b: ByteArray, s: Int, n: Int): Int {
        var ret = 0
        var i = s
        var remaining = n
        while (i >= 0 && remaining > 0) {
            ret = ret shl 8
            ret = ret or (b[i].toInt() and 0xFF)
            i--
            remaining--
        }
        return ret
    }

    fun toInt(vararg b: Byte): Int {
        var ret = 0
        for (a in b) {
            ret = ret shl 8
            ret = ret or (a.toInt() and 0xFF)
        }
        return ret
    }

    fun toIntR(vararg b: Byte): Int = toIntR(b, b.size - 1, b.size)

    fun toHexString(vararg d: Byte): String =
        if (d.isEmpty()) "" else toHexString(d, 0, d.size)

    fun toHexString(d: ByteArray, s: Int, n: Int): String {
        val ret = CharArray(n * 2)
        val e = s + n
        var x = 0
        for (i in s until e) {
            val v = d[i]
            ret[x++] = HEX[0x0F and (v.toInt() shr 4)]
            ret[x++] = HEX[0x0F and v.toInt()]
        }
        return String(ret)
    }

    fun toHexStringR(d: ByteArray, s: Int, n: Int): String {
        val ret = CharArray(n * 2)
        var x = 0
        for (i in s + n - 1 downTo s) {
            val v = d[i]
            ret[x++] = HEX[0x0F and (v.toInt() shr 4)]
            ret[x++] = HEX[0x0F and v.toInt()]
        }
        return String(ret)
    }

    // PR #33 fix: pad zero when remainder < 10
    fun toStringR(n: Int): String {
        val ret = StringBuilder(16).append('0')
        var big = n.toLong() and 0xFFFFFFFFL
        while (big != 0L) {
            val temp = (big % 100).toInt()
            if (temp < 10) {
                ret.append("0").append(temp)
            } else {
                ret.append(temp)
            }
            big /= 100
        }
        return ret.toString()
    }

    fun parseInt(txt: String, radix: Int, def: Int): Int {
        return try {
            txt.toInt(radix)
        } catch (e: Exception) {
            def
        }
    }

    fun BCDtoInt(b: ByteArray, s: Int, n: Int): Int {
        var ret = 0
        val e = s + n
        for (i in s until e) {
            val h = (b[i].toInt() shr 4) and 0x0F
            val l = b[i].toInt() and 0x0F
            if (h > 9 || l > 9) return -1
            ret = ret * 100 + h * 10 + l
        }
        return ret
    }

    fun BCDtoInt(vararg b: Byte): Int = BCDtoInt(b, 0, b.size)
}

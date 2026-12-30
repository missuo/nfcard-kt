package nz.owo.nfcard.nfc.tech

import android.nfc.tech.IsoDep
import nz.owo.nfcard.nfc.Util
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Arrays

open class Iso7816 {
    companion object {
        val EMPTY = byteArrayOf(0)

        const val SW_NO_ERROR: Short = 0x9000.toShort()
        const val SW_DESFIRE_NO_ERROR: Short = 0x9100.toShort()
        const val SW_BYTES_REMAINING_00: Short = 0x6100
        const val SW_WRONG_LENGTH: Short = 0x6700
        const val SW_SECURITY_STATUS_NOT_SATISFIED: Short = 0x6982
        const val SW_FILE_INVALID: Short = 0x6983.toShort()
        const val SW_DATA_INVALID: Short = 0x6984.toShort()
        const val SW_CONDITIONS_NOT_SATISFIED: Short = 0x6985.toShort()
        const val SW_COMMAND_NOT_ALLOWED: Short = 0x6986.toShort()
        const val SW_APPLET_SELECT_FAILED: Short = 0x6999.toShort()
        const val SW_WRONG_DATA: Short = 0x6A80.toShort()
        const val SW_FUNC_NOT_SUPPORTED: Short = 0x6A81.toShort()
        const val SW_FILE_NOT_FOUND: Short = 0x6A82.toShort()
        const val SW_RECORD_NOT_FOUND: Short = 0x6A83.toShort()
        const val SW_INCORRECT_P1P2: Short = 0x6A86.toShort()
        const val SW_WRONG_P1P2: Short = 0x6B00.toShort()
        const val SW_CORRECT_LENGTH_00: Short = 0x6C00.toShort()
        const val SW_INS_NOT_SUPPORTED: Short = 0x6D00.toShort()
        const val SW_CLA_NOT_SUPPORTED: Short = 0x6E00.toShort()
        const val SW_UNKNOWN: Short = 0x6F00.toShort()
        const val SW_FILE_FULL: Short = 0x6A84.toShort()
    }

    protected var data: ByteArray = EMPTY

    protected constructor() {
        data = EMPTY
    }

    protected constructor(bytes: ByteArray?) {
        data = bytes ?: EMPTY
    }

    fun match(bytes: ByteArray): Boolean = match(bytes, 0)

    fun match(bytes: ByteArray, start: Int): Boolean {
        var s = start
        if (data.size <= bytes.size - s) {
            for (v in data) {
                if (v != bytes[s++]) return false
            }
        } else {
            return false
        }
        return true
    }

    fun match(tag: Byte): Boolean = data.size == 1 && data[0] == tag

    fun match(tag: Short): Boolean {
        if (data.size == 2) {
            val d0 = (tag.toInt() shr 8 and 0xFF).toByte()
            val d1 = (tag.toInt() and 0xFF).toByte()
            return data[0] == d0 && data[1] == d1
        }
        return if (tag in 0..255) match(tag.toByte()) else false
    }

    open fun size(): Int = data.size

    open fun getBytes(): ByteArray = data

    fun getBytes(start: Int, count: Int): ByteArray =
        Arrays.copyOfRange(data, start, start + count)

    open fun toInt(): Int = Util.toInt(*getBytes())

    fun toIntR(): Int = Util.toIntR(*getBytes())

    override fun toString(): String = Util.toHexString(data, 0, data.size)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || other !is Iso7816) return false
        return match(other.getBytes(), 0)
    }

    override fun hashCode(): Int = data.contentHashCode()

    class ID(vararg bytes: Byte) : Iso7816(bytes)

    open class Response(bytes: ByteArray?) : Iso7816(
        if (bytes == null || bytes.size < 2) ERROR else bytes
    ) {
        companion object {
            val EMPTY = byteArrayOf()
            val ERROR = byteArrayOf(0x6F, 0x00)
        }

        fun getSw1(): Byte = data[data.size - 2]
        fun getSw2(): Byte = data[data.size - 1]

        fun getSw12String(): String {
            val sw1 = getSw1().toInt() and 0xFF
            val sw2 = getSw2().toInt() and 0xFF
            return String.format("0x%02X%02X", sw1, sw2)
        }

        fun getSw12(): Short {
            val n = data.size
            return ((data[n - 2].toInt() shl 8) or (data[n - 1].toInt() and 0xFF)).toShort()
        }

        fun isOkey(): Boolean = equalsSw12(SW_NO_ERROR)

        fun equalsSw12(value: Short): Boolean = getSw12() == value

        override fun size(): Int = data.size - 2

        override fun getBytes(): ByteArray =
            if (isOkey()) Arrays.copyOfRange(data, 0, size()) else Response.EMPTY
    }

    class BerT : Iso7816 {
        companion object {
            const val TMPL_FCP: Byte = 0x62
            const val TMPL_FMD: Byte = 0x64
            const val TMPL_FCI: Byte = 0x6F

            val CLASS_PRI = BerT(0xA5.toByte())
            val CLASS_SFI = BerT(0x88.toByte())
            val CLASS_DFN = BerT(0x84.toByte())
            val CLASS_ADO = BerT(0x61.toByte())
            val CLASS_AID = BerT(0x4F.toByte())

            fun test(bytes: ByteArray, start: Int): Int {
                var len = 1
                if ((bytes[start].toInt() and 0x1F) == 0x1F) {
                    while ((bytes[start + len].toInt() and 0x80) == 0x80) ++len
                    ++len
                }
                return len
            }

            fun read(bytes: ByteArray, start: Int): BerT =
                BerT(Arrays.copyOfRange(bytes, start, start + test(bytes, start)))
        }

        constructor(tag: Byte) : super(byteArrayOf(tag))
        constructor(tag: Short) : super(
            byteArrayOf(
                (tag.toInt() shr 8 and 0xFF).toByte(),
                (tag.toInt() and 0xFF).toByte()
            )
        )

        constructor(bytes: ByteArray) : super(bytes)

        fun hasChild(): Boolean = (data[0].toInt() and 0x20) == 0x20

        fun toShort(): Short {
            return if (size() <= 2) Util.toInt(*data).toShort() else 0
        }
    }

    class BerL : Iso7816 {
        private val value: Int

        companion object {
            fun test(bytes: ByteArray, start: Int): Int {
                var len = 1
                if ((bytes[start].toInt() and 0x80) == 0x80) {
                    len += bytes[start].toInt() and 0x07
                }
                return len
            }

            fun calc(bytes: ByteArray, start: Int): Int {
                if ((bytes[start].toInt() and 0x80) == 0x80) {
                    var v = 0
                    val e = start + (bytes[start].toInt() and 0x07)
                    var s = start
                    while (++s <= e) {
                        v = v shl 8
                        v = v or (bytes[s].toInt() and 0xFF)
                    }
                    return v
                }
                return bytes[start].toInt() and 0xFF
            }

            fun read(bytes: ByteArray, start: Int): BerL =
                BerL(Arrays.copyOfRange(bytes, start, start + test(bytes, start)))
        }

        constructor(bytes: ByteArray) : super(bytes) {
            value = calc(bytes, 0)
        }

        constructor(len: Int) : super(null) {
            value = len
        }

        override fun toInt(): Int = value
    }

    class BerV(bytes: ByteArray) : Iso7816(bytes) {
        companion object {
            fun read(bytes: ByteArray, start: Int, len: Int): BerV =
                BerV(Arrays.copyOfRange(bytes, start, start + len))
        }
    }

    class BerTLV(val t: BerT, val l: BerL, val v: BerV?) : Iso7816() {
        companion object {
            fun test(bytes: ByteArray, start: Int): Int {
                val lt = BerT.test(bytes, start)
                val ll = BerL.test(bytes, start + lt)
                val lv = BerL.calc(bytes, start + lt)
                return lt + ll + lv
            }

            fun getValue(tlv: BerTLV?): ByteArray? {
                if (tlv == null || tlv.length() == 0) return null
                return tlv.v?.getBytes()
            }

            fun read(obj: Iso7816): BerTLV = read(obj.getBytes(), 0)

            fun read(bytes: ByteArray, start: Int): BerTLV {
                var s = start
                val t = BerT.read(bytes, s)
                s += t.size()
                val l = BerL.read(bytes, s)
                s += l.size()
                val v = BerV.read(bytes, s, l.toInt())
                s += v.size()
                val tlv = BerTLV(t, l, v)
                tlv.data = Arrays.copyOfRange(bytes, start, s)
                return tlv
            }

            /** Returns null if there is no valid TLV at [start], as in files that hold plain data. */
            fun readOrNull(bytes: ByteArray, start: Int): BerTLV? = try {
                val length = BerL.calc(bytes, start + BerT.test(bytes, start))
                if (length in 0..bytes.size) read(bytes, start) else null
            } catch (_: IndexOutOfBoundsException) {
                null
            }

            fun extractChildren(out: ArrayList<BerTLV>, obj: Iso7816) =
                extractChildren(out, obj.getBytes())

            fun extractChildren(out: ArrayList<BerTLV>, data: ByteArray) {
                var start = 0
                val end = data.size - 3
                while (start <= end) {
                    val tlv = readOrNull(data, start) ?: return
                    out.add(tlv)
                    start += tlv.size()
                }
            }

            fun extractPrimitives(out: BerHouse, obj: Iso7816) =
                extractPrimitives(out.tlvs, obj.getBytes())

            fun extractPrimitives(out: ArrayList<BerTLV>, obj: Iso7816) =
                extractPrimitives(out, obj.getBytes())

            fun extractPrimitives(out: BerHouse, data: ByteArray) =
                extractPrimitives(out.tlvs, data)

            fun extractPrimitives(out: ArrayList<BerTLV>, data: ByteArray) {
                var start = 0
                val end = data.size - 3
                while (start <= end) {
                    val tlv = readOrNull(data, start) ?: return
                    if (tlv.t.hasChild())
                        extractPrimitives(out, tlv.v!!.getBytes())
                    else
                        out.add(tlv)
                    start += tlv.size()
                }
            }

            fun extractOptionList(data: ByteArray): ArrayList<BerTLV> {
                val ret = ArrayList<BerTLV>()
                var start = 0
                val end = data.size
                while (start < end) {
                    val t = BerT.read(data, start)
                    start += t.size()
                    if (start < end) {
                        val l = BerL.read(data, start)
                        start += l.size()
                        if (start <= end) ret.add(BerTLV(t, l, null))
                    }
                }
                return ret
            }
        }

        fun length(): Int = l.toInt()
    }

    class BerHouse {
        val tlvs = ArrayList<BerTLV>()

        fun count(): Int = tlvs.size

        fun add(t: Short, v: Response) {
            tlvs.add(BerTLV(BerT(t), BerL(v.size()), BerV(v.getBytes())))
        }

        fun add(t: Short, v: ByteArray) {
            tlvs.add(BerTLV(BerT(t), BerL(v.size), BerV(v)))
        }

        fun add(t: BerT, v: ByteArray) {
            tlvs.add(BerTLV(t, BerL(v.size), BerV(v)))
        }

        fun add(tlv: BerTLV) {
            tlvs.add(tlv)
        }

        operator fun get(index: Int): BerTLV = tlvs[index]

        fun findFirst(tag: Byte): BerTLV? = tlvs.firstOrNull { it.t.match(tag) }

        fun findFirst(vararg tag: Byte): BerTLV? = tlvs.firstOrNull { it.t.match(tag) }

        fun findFirst(tag: Short): BerTLV? = tlvs.firstOrNull { it.t.match(tag) }

        fun findFirst(tag: BerT): BerTLV? = tlvs.firstOrNull { it.t.match(tag.getBytes()) }

        fun findAll(tag: Byte): ArrayList<BerTLV> =
            ArrayList(tlvs.filter { it.t.match(tag) })

        fun findAll(vararg tag: Byte): ArrayList<BerTLV> =
            ArrayList(tlvs.filter { it.t.match(tag) })

        fun findAll(tag: Short): ArrayList<BerTLV> =
            ArrayList(tlvs.filter { it.t.match(tag) })

        fun findAll(tag: BerT): ArrayList<BerTLV> =
            ArrayList(tlvs.filter { it.t.match(tag.getBytes()) })

        override fun toString(): String {
            val ret = StringBuilder()
            for (t in tlvs) {
                ret.append(t.t.toString()).append(' ')
                ret.append(t.l.toInt()).append(' ')
                ret.append(t.v.toString()).append('\n')
            }
            return ret.toString()
        }
    }

    class StdTag internal constructor(
        private val open: () -> Unit,
        private val shut: () -> Unit,
        private val exchange: (ByteArray) -> ByteArray?,
    ) {
        constructor(tag: IsoDep) : this(tag::connect, tag::close, tag::transceive)

        fun getBalance(p1: Int, isEP: Boolean): Response {
            val cmd = byteArrayOf(
                0x80.toByte(), 0x5C.toByte(),
                p1.toByte(), (if (isEP) 2 else 1).toByte(),
                0x04.toByte()
            )
            return Response(transceive(cmd))
        }

        fun readRecord(sfi: Int, index: Int): Response {
            val cmd = byteArrayOf(
                0x00.toByte(), 0xB2.toByte(),
                index.toByte(), ((sfi shl 3) or 0x04).toByte(),
                0x00.toByte()
            )
            return Response(transceive(cmd))
        }

        fun readRecord(sfi: Int): Response {
            val cmd = byteArrayOf(
                0x00.toByte(), 0xB2.toByte(),
                0x01.toByte(), ((sfi shl 3) or 0x05).toByte(),
                0x00.toByte()
            )
            return Response(transceive(cmd))
        }

        fun readBinary(sfi: Int): Response {
            val cmd = byteArrayOf(
                0x00.toByte(), 0xB0.toByte(),
                (0x80 or (sfi and 0x1F)).toByte(), 0x00.toByte(),
                0x00.toByte()
            )
            return Response(transceive(cmd))
        }

        fun readData(sfi: Int): Response {
            val cmd = byteArrayOf(
                0x80.toByte(), 0xCA.toByte(),
                0x00.toByte(), (sfi and 0x1F).toByte(),
                0x00.toByte()
            )
            return Response(transceive(cmd))
        }

        fun getData(tag: Short): Response {
            val cmd = byteArrayOf(
                0x80.toByte(), 0xCA.toByte(),
                (tag.toInt() shr 8 and 0xFF).toByte(),
                (tag.toInt() and 0xFF).toByte(),
                0x00.toByte()
            )
            return Response(transceive(cmd))
        }

        fun selectByID(vararg id: Byte): Response {
            val buff = ByteBuffer.allocate(id.size + 6)
            buff.put(0x00.toByte()).put(0xA4.toByte())
                .put(0x00.toByte()).put(0x00.toByte())
                .put(id.size.toByte()).put(id).put(0x00.toByte())
            return Response(transceive(buff.array()))
        }

        fun selectByName(vararg name: Byte): Response {
            val buff = ByteBuffer.allocate(name.size + 6)
            buff.put(0x00.toByte()).put(0xA4.toByte())
                .put(0x04.toByte()).put(0x00.toByte())
                .put(name.size.toByte()).put(name).put(0x00.toByte())
            return Response(transceive(buff.array()))
        }

        fun getProcessingOptions(vararg pdol: Byte): Response {
            val buff = ByteBuffer.allocate(pdol.size + 6)
            buff.put(0x80.toByte()).put(0xA8.toByte())
                .put(0x00.toByte()).put(0x00.toByte())
                .put(pdol.size.toByte()).put(pdol).put(0x00.toByte())
            return Response(transceive(buff.array()))
        }

        @Throws(IOException::class)
        fun connect() {
            open()
        }

        @Throws(IOException::class)
        fun close() {
            shut()
        }

        fun transceive(cmd: ByteArray): ByteArray {
            try {
                var rsp: ByteArray? = null
                var c = cmd
                while (true) {
                    val r = exchange(c) ?: break
                    val n = r.size - 2
                    if (n < 0) {
                        rsp = r
                        break
                    }
                    if (r[n] == CH_STA_LE) {
                        c[c.size - 1] = r[n + 1]
                        continue
                    }
                    if (rsp == null) {
                        rsp = r
                    } else {
                        val oldLen = rsp.size
                        val newLen = n + oldLen
                        rsp = Arrays.copyOf(rsp, newLen)
                        var pos = oldLen - 2
                        for (i in r) rsp[pos++] = i
                    }
                    if (r[n] != CH_STA_MORE) break
                    // SW=61xx: xx bytes remaining, send GET RESPONSE with Le=xx
                    // SW=6100: unknown remaining length, send GET RESPONSE with Le=00
                    c = CMD_GETRESPONSE.clone()
                    c[c.size - 1] = r[n + 1]  // Le = SW2 (0x00 means max)
                }
                return rsp ?: Response.ERROR
            } catch (e: Exception) {
                return Response.ERROR
            }
        }

        companion object {
            private const val CH_STA_OK = 0x90.toByte()
            private const val CH_STA_MORE = 0x61.toByte()
            private const val CH_STA_LE = 0x6C.toByte()
            private val CMD_GETRESPONSE = byteArrayOf(0, 0xC0.toByte(), 0, 0, 0)
        }
    }
}

package nz.owo.nfcard.nfc.tech

import android.nfc.tech.NfcF
import nz.owo.nfcard.nfc.Util
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Arrays

open class FeliCa {
    companion object {
        val EMPTY = byteArrayOf()

        const val CMD_POLLING: Byte = 0x00
        const val RSP_POLLING: Byte = 0x01
        const val CMD_REQUEST_SERVICE: Byte = 0x02
        const val CMD_REQUEST_RESPONSE: Byte = 0x04
        const val CMD_READ_WO_ENCRYPTION: Byte = 0x06
        const val CMD_WRITE_WO_ENCRYPTION: Byte = 0x08
        const val CMD_SEARCH_SERVICECODE: Byte = 0x0a
        const val CMD_REQUEST_SYSTEMCODE: Byte = 0x0c

        const val SYS_ANY = 0xFFFF
        const val SYS_FELICA_LITE = 0x88B4
        const val SYS_COMMON = 0xFE00

        const val SRV_FELICA_LITE_READONLY = 0x0B00
        const val SRV_FELICA_LITE_READWRITE = 0x0900

        const val STA1_NORMAL = 0x00
        const val STA1_ERROR = 0xFF
    }

    protected var data: ByteArray = EMPTY

    protected constructor()
    protected constructor(bytes: ByteArray?) {
        data = bytes ?: EMPTY
    }

    fun size(): Int = data.size
    open fun getBytes(): ByteArray = data
    override fun toString(): String = Util.toHexString(data, 0, data.size)

    class IDm(bytes: ByteArray?) : FeliCa(
        if (bytes == null || bytes.size < 8) byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0) else bytes
    ) {
        fun getManufactureCode(): String = Util.toHexString(data, 0, 2)
        fun getCardIdentification(): String = Util.toHexString(data, 2, 6)
        fun isEmpty(): Boolean = data.all { it == 0.toByte() }
    }

    class PMm(bytes: ByteArray?) : FeliCa(
        if (bytes == null || bytes.size < 8) byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0) else bytes
    ) {
        fun getIcCode(): String = Util.toHexString(data, 0, 2)
        fun getMaximumResponseTime(): String = Util.toHexString(data, 2, 6)
    }

    class SystemCode(sc: ByteArray?) : FeliCa(
        if (sc == null || sc.size < 2) byteArrayOf(0, 0) else sc
    ) {
        fun toInt(): Int = toInt(data)
        companion object {
            fun toInt(data: ByteArray): Int =
                0x0000FFFF and ((data[0].toInt() shl 8) or (data[1].toInt() and 0xFF))
        }
    }

    class ServiceCode : FeliCa {
        companion object {
            const val T_UNKNOWN = 0
            const val T_RANDOM = 1
            const val T_CYCLIC = 2
            const val T_PURSE = 3
        }

        constructor(sc: ByteArray?) : super(
            if (sc == null || sc.size < 2) byteArrayOf(0, 0) else sc
        )

        constructor(code: Int) : this(byteArrayOf((code and 0xFF).toByte(), (code shr 8).toByte()))

        fun toInt(): Int =
            0x0000FFFF and ((data[1].toInt() shl 8) or (data[0].toInt() and 0xFF))
    }

    class Command : FeliCa {
        private val length: Int
        private val code: Byte
        private val idm: IDm?

        constructor(code: Byte, vararg bytes: Byte) {
            this.code = code
            if (bytes.size >= 8) {
                idm = IDm(Arrays.copyOfRange(bytes, 0, 8))
                data = Arrays.copyOfRange(bytes, 8, bytes.size)
            } else {
                idm = null
                data = bytes
            }
            length = bytes.size + 2
        }

        constructor(code: Byte, idm: IDm, vararg bytes: Byte) {
            this.code = code
            this.idm = idm
            this.data = bytes
            this.length = idm.getBytes().size + data.size + 2
        }

        constructor(code: Byte, idm: ByteArray, vararg bytes: Byte) {
            this.code = code
            this.idm = IDm(idm)
            this.data = bytes
            this.length = idm.size + data.size + 2
        }

        override fun getBytes(): ByteArray {
            val buff = ByteBuffer.allocate(length)
            val len = length.toByte()
            if (idm != null) {
                buff.put(len).put(code).put(idm.getBytes()).put(data)
            } else {
                buff.put(len).put(code).put(data)
            }
            return buff.array()
        }
    }

    open class Response(bytes: ByteArray?) : FeliCa() {
        val length: Int
        val code: Byte
        val idm: IDm

        init {
            if (bytes != null && bytes.size >= 10) {
                length = bytes[0].toInt() and 0xFF
                code = bytes[1]
                idm = IDm(Arrays.copyOfRange(bytes, 2, 10))
                data = bytes
            } else {
                length = 0
                code = 0
                idm = IDm(null)
                data = EMPTY
            }
        }

    }

    class PollingResponse(bytes: ByteArray?) : Response(bytes) {
        val pmm: PMm = if (size() >= 18) {
            PMm(Arrays.copyOfRange(data, 10, 18))
        } else {
            PMm(null)
        }
    }

    class ReadResponse(rsp: ByteArray?) : Response(
        if (rsp == null || rsp.size < 12)
            byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte())
        else rsp
    ) {
        val blockData: ByteArray

        init {
            blockData = if (getStatusFlag1() == STA1_NORMAL && getBlockCount() > 0) {
                Arrays.copyOfRange(data, 13, data.size)
            } else {
                EMPTY
            }
        }

        fun getStatusFlag1(): Int = data[10].toInt() and 0xFF
        fun getStatusFlag2(): Int = data[11].toInt() and 0xFF
        fun getBlockCount(): Int = if (data.size > 12) (data[12].toInt() and 0xFF) else 0
        fun isOkey(): Boolean = getStatusFlag1() == STA1_NORMAL
    }

    class WriteResponse(rsp: ByteArray?) : Response(
        if (rsp == null || rsp.size < 12)
            byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte())
        else rsp
    ) {
        fun getStatusFlag1(): Int = data[10].toInt() and 0xFF
        fun getStatusFlag2(): Int = data[11].toInt() and 0xFF
        fun isOkey(): Boolean = getStatusFlag1() == STA1_NORMAL
    }

    class Tag(tag: NfcF) {
        private val nfcTag: NfcF = tag
        private var sys: ByteArray = tag.systemCode
        var idm: IDm = IDm(tag.tag.id)
            private set
        var pmm: PMm = PMm(tag.manufacturer)
            private set

        fun getSystemCode(): Int = SystemCode.toInt(sys)

        @Throws(IOException::class)
        fun polling(systemCode: Int): PollingResponse {
            val cmd = Command(
                CMD_POLLING,
                (systemCode shr 8).toByte(),
                (systemCode and 0xFF).toByte(),
                0x01.toByte(), 0x00.toByte()
            )
            val rsp = PollingResponse(transceive(cmd.getBytes()))
            idm = rsp.idm
            pmm = rsp.pmm
            return rsp
        }

        @Throws(IOException::class)
        fun getSystemCodeList(): Array<SystemCode> {
            val cmd = Command(CMD_REQUEST_SYSTEMCODE, idm)
            val r = transceive(cmd.getBytes())
            val num = if (r.size < 12 || r[1] != 0x0d.toByte()) 0
            else r[10].toInt() and 0xFF
            return Array(num) { i ->
                SystemCode(Arrays.copyOfRange(r, 11 + i * 2, 13 + i * 2))
            }
        }

        /** Returns the services that exist on the card, whether or not they need a key. */
        @Throws(IOException::class)
        fun requestServices(services: List<Int>): List<Int> {
            val codes = services.flatMap { ServiceCode(it).getBytes().toList() }.toByteArray()
            val cmd = Command(CMD_REQUEST_SERVICE, idm, services.size.toByte(), *codes)
            val r = transceive(cmd.getBytes())
            // Header (length, code, IDm), count, then a two-byte key version per service; FFFF means none
            if (r.size < 11 + services.size * 2 || r[1] != (CMD_REQUEST_SERVICE + 1).toByte()) return emptyList()
            return services.filterIndexed { i, _ ->
                r[11 + i * 2] != 0xFF.toByte() || r[12 + i * 2] != 0xFF.toByte()
            }
        }

        @Throws(IOException::class)
        fun readWithoutEncryption(addr: Byte, vararg service: Byte): ReadResponse {
            val cmd = Command(
                CMD_READ_WO_ENCRYPTION, idm,
                0x01.toByte(), service[0], service[1],
                0x01.toByte(), 0x80.toByte(), addr
            )
            return ReadResponse(transceive(cmd.getBytes()))
        }

        @Throws(IOException::class)
        fun readWithoutEncryption(code: ServiceCode, addr: Byte): ReadResponse =
            readWithoutEncryption(addr, *code.getBytes())

        @Throws(IOException::class)
        fun connect() {
            nfcTag.connect()
        }

        @Throws(IOException::class)
        fun close() {
            nfcTag.close()
        }

        @Throws(IOException::class)
        fun transceive(cmd: ByteArray): ByteArray = nfcTag.transceive(cmd)
    }
}

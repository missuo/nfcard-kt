/*
 * Japanese FeliCa cards. Service codes and block layouts are ported from CoreExtendedNFC,
 * Copyright (c) 2026 @Lakr233, MIT License (licenses/CoreExtendedNFC-MIT.txt).
 */
package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.spec.Spec
import java.io.IOException
import java.time.LocalDateTime

/** Unencrypted reads from the FeliCa system that was polled last. */
interface FelicaLink {
    val idm: String

    /** Returns the 16-byte block, or null if it does not exist or needs a key. */
    @Throws(IOException::class)
    fun readBlock(service: Int, block: Int): ByteArray?
}

private fun FelicaLink.readBlocks(service: Int, count: Int): List<ByteArray> =
    (0 until count).asSequence().map { readBlock(service, it) }.takeWhile { it != null }.filterNotNull().toList()

/** Suica, PASMO, ICOCA and the other compatible cards (system 0x0003). */
object JapanIC {
    const val SYSTEM = 0x0003
    private const val BALANCE = 0x008B
    private const val HISTORY = 0x090F
    private const val HISTORY_BLOCKS = 20

    private const val CONSOLE_BUS = 0x05
    private const val PROCESS_CHARGE = 0x02
    private val PRODUCT_SALE_CONSOLES = setOf(0xC7, 0xC8)
    private val TICKET_MACHINE_CONSOLES = setOf(0x03, 0x07, 0x08, 0x12, 0x13, 0x14, 0x15)
    private val TOPUP_PROCESSES = setOf(0x02, 0x07, 0x14, 0x15, 0x17, 0x1F, 0x48, 0x49)
    private val PURCHASE_PROCESSES = setOf(0x46, 0x4A, 0x4B)

    @Throws(IOException::class)
    fun read(link: FelicaLink): TransitCard? {
        val balance = link.readBlock(BALANCE, 0)?.uintLE(0x0B, 2) ?: return null

        // Unused slots have a zero date field but are not always blank
        val records = link.readBlocks(HISTORY, HISTORY_BLOCKS).filter { it.uintBE(4, 2) != 0L }
        val logs = records.mapIndexed { i, record ->
            // Records hold only the balance, so the amount is the difference to the older record
            parse(record, records.getOrNull(i + 1)?.uintLE(0x0A, 2))
        }
        return TransitCard(Spec.APP.JAPANIC, Spec.CUR.JPY, link.idm, balance, logs = logs)
    }

    private fun parse(record: ByteArray, balanceBefore: Long?): TransitLog {
        val console = record.u8(0)
        val process = record.u8(1) and 0x7F
        val isProductSale = console in PRODUCT_SALE_CONSOLES
        val kind = when {
            process in TOPUP_PROCESSES -> LogKind.TOPUP
            isProductSale || process in PURCHASE_PROCESSES -> LogKind.PURCHASE
            else -> LogKind.TRIP
        }

        val date = record.uintBE(4, 2).toInt()
        // Product sales store the time where trips store the entry station
        val time = if (isProductSale) record.uintBE(6, 2).toInt() else 0
        val balance = record.uintLE(0x0A, 2)
        return TransitLog(
            time = dateTimeOrNull(
                2000 + (date shr 9), (date shr 5) and 0x0F, date and 0x1F, time shr 11, (time shr 5) and 0x3F,
            ),
            kind = kind,
            change = balanceBefore?.let { balance - it },
            balanceAfter = balance,
            detail = when {
                isProductSale || process == PROCESS_CHARGE -> ""
                console == CONSOLE_BUS -> "BUS ${record.hex(6, 2)}"
                console in TICKET_MACHINE_CONSOLES -> if (record.uintBE(6, 2) == 0L) "" else record.hex(6, 2)
                else -> "${record.hex(6, 2)}-${record.hex(8, 2)}"
            },
            hasTime = isProductSale,
        )
    }
}

/** Prepaid cards in the FeliCa common area (system 0xFE00). One card can hold several of them. */
object JapanEMoney {
    const val SYSTEM = 0xFE00

    @Throws(IOException::class)
    fun read(link: FelicaLink): List<TransitCard> =
        listOfNotNull(readEdy(link), readNanaco(link), readWaon(link))

    private fun FelicaLink.printedNumber(service: Int) = readBlock(service, 0)?.hex(0, 8) ?: idm

    private fun readEdy(link: FelicaLink): TransitCard? {
        val balance = link.readBlock(0x1317, 0) ?: return null
        val info = link.readBlock(0x110B, 0)
        return TransitCard(
            app = Spec.APP.EDY,
            currency = Spec.CUR.JPY,
            serial = info?.hex(2, 8) ?: link.idm,
            balance = balance.uintLE(0, 4),
            validFrom = info?.let { edyTime(it.uintBE(10, 4)) }?.toLocalDate(),
            logs = link.readBlocks(0x170F, 6).filterNot { it.isBlank() }.map { block ->
                val kind = when (block.u8(0)) {
                    0x20 -> LogKind.PURCHASE
                    0x02, 0x04 -> LogKind.TOPUP
                    else -> LogKind.OTHER
                }
                TransitLog(edyTime(block.uintBE(4, 4)), kind, signed(kind, block.uintBE(8, 4)), block.uintBE(12, 4))
            },
        )
    }

    /** 15 bits of days since 2000-01-01, then 17 bits of seconds since midnight. */
    private fun edyTime(raw: Long): LocalDateTime? {
        val seconds = raw and 0x1FFFF
        if (raw == 0L || seconds >= 86400) return null
        return LocalDateTime.of(2000, 1, 1, 0, 0).plusDays(raw shr 17).plusSeconds(seconds)
    }

    private fun readNanaco(link: FelicaLink): TransitCard? {
        val balance = link.readBlock(0x5597, 0) ?: return null
        return TransitCard(
            app = Spec.APP.NANACO,
            currency = Spec.CUR.JPY,
            serial = link.printedNumber(0x558B),
            balance = balance.uintLE(0, 4),
            validFrom = link.readBlock(0x55CB, 0)?.uintBE(4, 2)?.toInt()?.let {
                dateTimeOrNull(2000 + (it shr 9), (it shr 5) and 0x0F, it and 0x1F)
            }?.toLocalDate(),
            logs = link.readBlocks(0x564F, 5).filterNot { it.isBlank() }.map { block ->
                val kind = when (block.u8(0)) {
                    0x47 -> LogKind.PURCHASE
                    0x5C, 0x6F, 0x70, 0x83 -> LogKind.TOPUP // 0x83: points exchanged for money
                    else -> LogKind.OTHER
                }
                val time = dateTimeOrNull(
                    2000 + block.bits(72, 11).toInt(), block.bits(83, 4).toInt(), block.bits(87, 5).toInt(),
                    block.bits(92, 6).toInt(), block.bits(98, 6).toInt(),
                )
                TransitLog(time, kind, signed(kind, block.uintBE(1, 4)), block.uintBE(5, 4))
            },
        )
    }

    private fun readWaon(link: FelicaLink): TransitCard? {
        val balance = link.readBlock(0x6817, 0) ?: return null
        // Each record spans two blocks, in fixed slots that are not in time order
        val records = link.readBlocks(0x680B, 6).chunked(2).filter { it.size == 2 }.map { it[0] + it[1] }
        return TransitCard(
            app = Spec.APP.WAON,
            currency = Spec.CUR.JPY,
            serial = link.printedNumber(0x684F),
            balance = balance.uintLE(0, 2),
            logs = records.filterNot { it.isBlank() }.map { record ->
                val base = 18 * 8
                val kind = when (record.u8(17)) {
                    0x04 -> LogKind.PURCHASE
                    0x0C, 0x10 -> LogKind.TOPUP
                    else -> LogKind.OTHER
                }
                val time = dateTimeOrNull(
                    2005 + record.bits(base, 5).toInt(), record.bits(base + 5, 4).toInt(),
                    record.bits(base + 9, 5).toInt(), record.bits(base + 14, 5).toInt(),
                    record.bits(base + 19, 6).toInt(),
                )
                val amount = if (kind == LogKind.TOPUP) record.bits(base + 61, 17) else record.bits(base + 43, 18)
                TransitLog(time, kind, signed(kind, amount), record.bits(base + 25, 18))
            }.sortedByDescending { it.time },
        )
    }

    /** Other record types are not understood well enough to tell the direction. */
    private fun signed(kind: LogKind, amount: Long): Long? = when (kind) {
        LogKind.PURCHASE -> -amount
        LogKind.TOPUP -> amount
        else -> null
    }
}

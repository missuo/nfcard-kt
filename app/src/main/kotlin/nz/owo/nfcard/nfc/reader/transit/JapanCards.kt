/*
 * Japanese FeliCa cards. Service codes and block layouts are ported from CoreExtendedNFC,
 * Copyright (c) 2026 @Lakr233, MIT License (licenses/CoreExtendedNFC-MIT.txt).
 *
 * Telling the issuers apart and reading the gate times are ported from Metrodroid,
 * GNU General Public License version 3 or later.
 */
package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.spec.Spec
import java.io.IOException
import java.time.LocalDateTime
import java.util.Locale

/** Unencrypted reads from the FeliCa system that was polled last. */
interface FelicaLink {
    val idm: String

    /** Returns the 16-byte block, or null if it does not exist or needs a key. */
    @Throws(IOException::class)
    fun readBlock(service: Int, block: Int): ByteArray?

    /** Returns which of the services exist, including those that need a key. */
    @Throws(IOException::class)
    fun existingServices(services: List<Int>): Set<Int>
}

private fun FelicaLink.readBlocks(service: Int, count: Int): List<ByteArray> =
    buildList {
        try {
            for (block in 0 until count) add(readBlock(service, block) ?: break)
        } catch (_: IOException) {
            // Taken away too early: show what was read
        }
    }

/** Suica, PASMO, ICOCA and the other compatible cards (system 0x0003). */
object JapanIC {
    const val SYSTEM = 0x0003
    private const val BALANCE = 0x008B
    private const val HISTORY = 0x090F
    private const val HISTORY_BLOCKS = 20
    private const val GATE_LOG = 0x108F
    private const val GATE_LOG_BLOCKS = 3

    /** Services that only the cards of one issuer have. */
    private val ISSUER_SERVICES = mapOf(
        Spec.APP.SUICA to listOf(0x1808, 0x180A, 0x18C8, 0x18CA),
        Spec.APP.PASMO to listOf(0x1CC8, 0x1CCA, 0x1D08),
        Spec.APP.ICOCA to listOf(0x1A48, 0x1A88, 0x9608),
        Spec.APP.KITACA to listOf(0x2088, 0x20C8, 0x2108),
        Spec.APP.TOICA to listOf(0x1E08, 0x1E48, 0x1E88),
        Spec.APP.MANACA to listOf(0x9888, 0x98CC, 0x9908),
        Spec.APP.PITAPA to listOf(0x1B88, 0x1B8A, 0x9748),
        Spec.APP.SUGOCA to listOf(0x21C8, 0x2208, 0x2248),
        Spec.APP.NIMOCA to listOf(0x1F48, 0x1FC8, 0x2008),
        Spec.APP.HAYAKAKEN to listOf(0x2448, 0x2488, 0x24C8),
    )

    private val GATE_CONSOLES = setOf(0x16, 0x17, 0x1A)

    private const val CONSOLE_BUS = 0x05
    private const val PROCESS_EXIT_AUTO_CHARGE = 0x15
    private const val PROCESS_REGISTER_DEPOSIT = 0x49
    private val PRODUCT_SALE_CONSOLES = setOf(0xC7, 0xC8, 0xCA)
    private val SINGLE_STATION_CONSOLES = setOf(
        0x03, 0x07, 0x08, 0x09, 0x12, 0x13, 0x14, 0x15, 0x19, 0x1B, 0x1F, 0x21, 0x46, 0x48,
    )
    private val BUS_PROCESSES = setOf(0x0D, 0x0F, 0x1F, 0x23)
    // Two-source verified 16-bit vehicle-terminal operator codes (bytes 6-7) that are not buses
    private val TRAM_OPERATORS = setOf(
        0x05D1, // Hiroden Streetcar (Hiroden Bus is 0x0F14)
        0x05E1, // Okayama Electric Tramway (Okayama Bus is 0x0F0F)
        0x0C85, // Tokyu Setagaya Line (Tokyu Bus is 0x0C4B)
    )
    private val FERRY_OPERATORS = setOf(
        0x0FC8, // Miyajima Matsudai Kisen
        0x0FC9, // Setonaikai Kisen
        0x0FCB, // JR West Miyajima Ferry
    )
    private const val ROPEWAY_OPERATOR = 0x0FCA // Miyajima Ropeway
    private val TOPUP_PROCESSES = setOf(0x02, 0x07, 0x14, 0x15, 0x17, 0x1F, 0x48, 0x49)
    private val PURCHASE_PROCESSES = setOf(0x46, 0x4A, 0x4B)

    /** [stationName] looks up an area, line and station code joined into 18 bits. */
    @Throws(IOException::class)
    fun read(link: FelicaLink, stationName: (Int) -> String? = { null }): TransitCard? {
        val balance = link.readBlock(BALANCE, 0)?.uintLE(0x0B, 2) ?: return null
        // Before the history, which takes longest
        val issuer = findIssuer(link)

        // Unused slots have a zero date field but are not always blank
        val records = link.readBlocks(HISTORY, HISTORY_BLOCKS).filter { it.uintBE(4, 2) != 0L }
        val logs = records.mapIndexed { i, record ->
            // Records hold only the balance, so the amount is the difference to the older record
            parse(record, records.getOrNull(i + 1)?.uintLE(0x0A, 2), stationName)
        }
        val timed = addGateTimes(records, logs, link.readBlocks(GATE_LOG, GATE_LOG_BLOCKS))
        return TransitCard(issuer, Spec.CUR.JPY, link.idm, balance, logs = timed)
    }

    private fun findIssuer(link: FelicaLink): Spec.APP {
        val existing = try {
            link.existingServices(ISSUER_SERVICES.values.flatten())
        } catch (_: IOException) {
            emptySet()
        }
        return ISSUER_SERVICES.filterValues { codes -> codes.any { it in existing } }.keys.singleOrNull()
            ?: Spec.APP.JAPANIC
    }

    /** The card keeps the time only for the last few gates. Uses the exit time, or else the entry time. */
    private fun addGateTimes(
        records: List<ByteArray>,
        logs: List<TransitLog>,
        gates: List<ByteArray>,
    ): List<TransitLog> {
        val unused = gates.filterNot { it.isBlank() }.toMutableList()

        fun takeTime(isEntry: Boolean, record: ByteArray, stationOffset: Int, fare: Long?): Pair<Int, Int>? {
            val gate = unused.firstOrNull {
                (it.u8(0) and 0x80 != 0) == isEntry &&
                    it.uintBE(2, 2) == record.uintBE(stationOffset, 2) &&
                    it.uintBE(6, 2) == record.uintBE(4, 2) &&
                    (fare == null || it.uintLE(10, 2) == fare)
            } ?: return null
            unused.remove(gate)
            val hour = gate.hex(8, 1).toIntOrNull() ?: return null
            val minute = gate.hex(9, 1).toIntOrNull() ?: return null
            return hour to minute
        }

        return logs.mapIndexed { i, log ->
            val record = records[i]
            if (record.u8(0) !in GATE_CONSOLES || log.time == null || log.hasTime) return@mapIndexed log
            val exit = log.change?.let { takeTime(false, record, 8, -it) }
            val entry = takeTime(true, record, 6, null)
            val (hour, minute) = exit ?: entry ?: return@mapIndexed log
            val date = log.time
            val time = dateTimeOrNull(date.year, date.monthValue, date.dayOfMonth, hour, minute)
            if (time == null) log else log.copy(time = time, hasTime = true)
        }
    }

    private fun parse(record: ByteArray, balanceBefore: Long?, stationName: (Int) -> String?): TransitLog {
        val console = record.u8(0)
        val process = record.u8(1) and 0x7F
        val isPosTransaction = console in PRODUCT_SALE_CONSOLES ||
            process in PURCHASE_PROCESSES ||
            process == PROCESS_REGISTER_DEPOSIT
        val isBus = console == CONSOLE_BUS || process in BUS_PROCESSES
        val kind = when {
            process in TOPUP_PROCESSES -> LogKind.TOPUP
            isPosTransaction -> LogKind.PURCHASE
            else -> LogKind.TRIP
        }

        val date = record.uintBE(4, 2).toInt()
        val year = 2000 + (date shr 9)
        val month = (date shr 5) and 0x0F
        val day = date and 0x1F
        // Product sales and register deposits store the time where trips store the entry station
        val saleTime = if (isPosTransaction) {
            val rawTime = record.uintBE(6, 2).toInt()
            dateTimeOrNull(year, month, day, rawTime shr 11, (rawTime shr 5) and 0x3F)
        } else {
            null
        }
        val balance = record.uintLE(0x0A, 2)
        return TransitLog(
            time = saleTime ?: dateTimeOrNull(year, month, day),
            kind = kind,
            change = balanceBefore?.let { balance - it },
            balanceAfter = balance,
            detail = when {
                isPosTransaction -> ""
                isBus -> vehicleDetail(record)
                // Phones and some machines store other data here, so show a top-up station only if it is known
                process in TOPUP_PROCESSES -> when {
                    record.uintBE(6, 2) != 0L -> stationName(record.stationCode(6, 6)).orEmpty()
                    process == PROCESS_EXIT_AUTO_CHARGE && record.uintBE(8, 2) != 0L ->
                        stationName(record.stationCode(8, 4)).orEmpty()
                    else -> ""
                }
                else -> listOf(6 to 6, 8 to 4)
                    .take(if (console in SINGLE_STATION_CONSOLES) 1 else 2)
                    .filter { (offset, _) -> record.uintBE(offset, 2) != 0L }
                    .map { (offset, shift) ->
                        val code = record.stationCode(offset, shift)
                        stationName(code) ?: "%06X".format(Locale.ROOT, code)
                    }
                    .joinToString(ROUTE_ARROW)
            },
            hasTime = saleTime != null,
        )
    }

    /** Classifies vehicle-mounted terminal records (console 0x05) using the 16-bit operator code in bytes 6-7. */
    private fun vehicleDetail(record: ByteArray): String = when (record.uintBE(6, 2).toInt()) {
        in TRAM_OPERATORS -> "TRAM"
        in FERRY_OPERATORS -> "FERRY"
        ROPEWAY_OPERATOR -> "ROPEWAY"
        else -> "BUS"
    }

    /** Joins the area, stored as two bits of the last byte, with the line and station codes. */
    private fun ByteArray.stationCode(offset: Int, areaShift: Int): Int =
        (((u8(15) shr areaShift) and 3) shl 16) or uintBE(offset, 2).toInt()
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

/*
 * MIFARE DESFire transit cards with files that can be read without a key.
 * File layouts are ported from Metrodroid (https://github.com/metrodroid/metrodroid):
 *
 * Copyright 2011-2015 Eric Butler <eric@codebutler.com>
 * Copyright 2015-2019 Michael Farrell <micolous+git@gmail.com>
 * Copyright 2018-2019 Google
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.spec.Spec
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

object DesfireTransit {
    private const val AID_OPAL = 0x314553
    private const val AID_CLIPPER = 0x9011F2
    private const val AID_ORCA = 0x3010F2
    private const val AID_NFC_SERIAL = 0xFFFFFF

    private const val SELECT = 0x5A
    private const val READ_DATA = 0xBD
    private const val READ_RECORDS = 0xBB
    private const val NEXT_FRAME = 0xAF
    private const val STATUS_OK = 0x9100
    private const val STATUS_MORE = 0x91AF

    private val PACIFIC = ZoneId.of("America/Los_Angeles")
    private const val SECONDS_1900_TO_1970 = 2_208_988_800L

    @Throws(IOException::class)
    fun read(link: CardLink): TransitCard? = when {
        select(link, AID_OPAL) -> readOpal(link)
        select(link, AID_CLIPPER) -> readClipper(link)
        select(link, AID_ORCA) -> readOrca(link)
        else -> null
    }

    // Opal, Sydney

    private fun readOpal(link: CardLink): TransitCard? {
        val data = readFile(link, 0x07)?.takeIf { it.size >= 16 }?.copyOf(16)?.reversedArray() ?: return null
        val number = 3085_2200_0000_0000L + data.bits(96, 32) * 10 + data.bits(92, 4)
        val balance = data.bits(54, 21).let { if (it >= 1L shl 20) it - (1L shl 21) else it }
        // Days and minutes since 1980 in Sydney time
        val lastUse = LocalDateTime.of(1980, 1, 1, 0, 0).plusDays(data.bits(39, 15)).plusMinutes(data.bits(28, 11))
        return TransitCard(
            app = Spec.APP.OPAL,
            currency = Spec.CUR.AUD,
            serial = number.toString().chunked(4).joinToString(" "),
            balance = balance,
            logs = listOf(TransitLog(lastUse, LogKind.TRIP)),
        )
    }

    // Clipper, San Francisco Bay Area

    private fun readClipper(link: CardLink): TransitCard? {
        val balance = readFile(link, 0x02)?.takeIf { it.size >= 20 }?.intBE(18, 2)
        val serial = readFile(link, 0x08)?.takeIf { it.size >= 5 }?.uintBE(1, 4)?.toString()
        if (balance == null && serial == null) return null

        // A trip can have a temporary record with the same start time; keep the one with an exit time
        val trips = readFile(link, 0x0E).records().filter { it.uintBE(2, 2) != 0L }
            .groupBy { it.uintBE(12, 4) }.values
            .map { same -> same.lastOrNull { it.uintBE(16, 4) != 0L } ?: same.first() }.map {
            TransitLog(clipperTime(it.uintBE(12, 4)), LogKind.TRIP, -it.uintBE(6, 2))
        }
        val refills = readFile(link, 0x04).records().filter { it.uintBE(4, 4) != 0L }.map {
            TransitLog(clipperTime(it.uintBE(4, 4)), LogKind.TOPUP, it.uintBE(14, 2))
        }
        return TransitCard(
            app = Spec.APP.CLIPPER,
            currency = Spec.CUR.USD,
            serial = serial ?: "",
            balance = balance,
            logs = (trips + refills).sortedByDescending { it.time },
        )
    }

    private fun ByteArray?.records(): List<ByteArray> =
        if (this == null) emptyList() else (0..size - 32 step 32).map { copyOfRange(it, it + 32) }

    private fun clipperTime(seconds: Long): LocalDateTime? =
        if (seconds == 0L) null else pacificTime(seconds - SECONDS_1900_TO_1970)

    // ORCA, Seattle

    private fun readOrca(link: CardLink): TransitCard? {
        val balance = readFile(link, 0x04)?.takeIf { it.size >= 43 }?.uintBE(41, 2) ?: return null
        val logs = readFile(link, 0x02, READ_RECORDS).orcaLogs(false) +
            readFile(link, 0x03, READ_RECORDS).orcaLogs(true)
        val serial = if (select(link, AID_NFC_SERIAL)) {
            readFile(link, 0x0F)?.takeIf { it.size >= 8 }?.uintBE(4, 4)?.toString()
        } else null
        return TransitCard(
            app = Spec.APP.ORCA,
            currency = Spec.CUR.USD,
            serial = serial ?: "",
            balance = balance,
            logs = logs.sortedByDescending { it.time },
        )
    }

    private fun ByteArray?.orcaLogs(isTopup: Boolean): List<TransitLog> {
        if (this == null) return emptyList()
        return (0..size - 48 step 48).map { copyOfRange(it, it + 48) }.map { record ->
            val time = record.bits(28, 32)
            val fare = record.bits(120, 15)
            val isTapOut = record.u8(17) == 0x07 // the unused part of the fare is returned
            TransitLog(
                time = if (time == 0L) null else pacificTime(time),
                kind = if (isTopup) LogKind.TOPUP else LogKind.TRIP,
                change = if (isTopup || isTapOut) fare else -fare,
            )
        }
    }

    private fun pacificTime(seconds: Long): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochSecond(seconds), PACIFIC)

    // DESFire commands, wrapped in ISO 7816 APDUs

    private fun select(link: CardLink, aid: Int): Boolean =
        send(link, SELECT, byteArrayOf((aid shr 16).toByte(), (aid shr 8).toByte(), aid.toByte())).sw == STATUS_OK

    /** Reads a whole file, or returns null if it does not exist, is empty or needs a key. */
    private fun readFile(link: CardLink, file: Int, command: Int = READ_DATA): ByteArray? {
        // Offset and length are zero: read from the start to the end
        var response = send(link, command, byteArrayOf(file.toByte(), 0, 0, 0, 0, 0, 0))
        var data = response.data
        while (response.sw == STATUS_MORE) {
            response = send(link, NEXT_FRAME, ByteArray(0))
            data += response.data
        }
        return data.takeIf { response.sw == STATUS_OK }
    }

    private fun send(link: CardLink, command: Int, parameters: ByteArray): ApduResponse {
        val body = if (parameters.isEmpty()) parameters else byteArrayOf(parameters.size.toByte()) + parameters
        return ApduResponse(link.transceive(byteArrayOf(0x90.toByte(), command.toByte(), 0, 0) + body + 0x00))
    }
}

/*
 * StationTableReaderImpl.kt
 * Reader for Metrodroid Station Table (MdST) files.
 *
 * Copyright 2018 Michael Farrell <micolous+git@gmail.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *
 * Changed for NFCard: reads the messages with kotlinx.serialization.
 */
package au.id.micolous.metrodroid.util

import au.id.micolous.metrodroid.multi.Log
import au.id.micolous.metrodroid.transit.TransitName
import au.id.micolous.metrodroid.transit.Trip
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

internal actual fun stationTableReaderGet(name: String): StationTableReader? = StationTableReaderImpl.getSTR(name)

internal actual fun stationTableReaderList(): List<String> = ResourceAccessor.stationTableReaderList()

/**
 * The file starts with "MdST", the version and the total length of the stations. After that come the
 * [StationsProto.StationDb], the stations and the index. Each message starts with its length as a varint.
 */
@OptIn(ExperimentalSerializationApi::class)
class StationTableReaderImpl private constructor(private val file: ByteArray) : StationTableReader {
    private val stationDb: StationsProto.StationDb
    private val operators: Map<Int, StationsProto.Operator>
    private val lines: Map<Int, StationsProto.Line>
    private val stationsStart: Int
    private val stationIndex: Map<Int, Int> by lazy {
        read(StationsProto.StationIndex.serializer(), stationsStart + stationsLength).first
            .stationMap.associate { it.key to it.value }
    }
    private val stationsLength: Int

    init {
        val header = ByteBuffer.wrap(file)
        require(header.getInt() == MAGIC && header.getInt() == VERSION) { "Not a station table" }
        stationsLength = header.getInt()
        val (db, end) = read(StationsProto.StationDb.serializer(), header.position())
        stationDb = db
        operators = db.operators.associate { it.key to it.value }
        lines = db.lines.associate { it.key to it.value }
        stationsStart = end
    }

    /** Returns the message at [offset] and the offset after it. */
    private fun <T> read(message: DeserializationStrategy<T>, offset: Int): Pair<T, Int> {
        var position = offset
        var length = 0
        var shift = 0
        do {
            val byte = file[position++].toInt()
            length = length or ((byte and 0x7F) shl shift)
            shift += 7
        } while (byte and 0x80 != 0)
        val end = position + length
        return ProtoBuf.decodeFromByteArray(message, file.copyOfRange(position, end)) to end
    }

    override val notice: String? get() = stationDb.licenseNotice.ifEmpty { null }

    override fun getOperatorDefaultMode(oper: Int): Trip.Mode? = mode(operators[oper]?.defaultTransport)

    override fun getOperatorName(oper: Int): TransitName? = operators[oper]?.name?.let(::makeTransitName)

    override fun getLineName(id: Int): TransitName? = lines[id]?.name?.let(::makeTransitName)

    override fun getLineMode(id: Int): Trip.Mode? = mode(lines[id]?.transport)

    private fun mode(transport: Int?): Trip.Mode? =
        if (transport == null || transport == 0) null
        else StationsProto.TRANSPORT_TYPES.getOrNull(transport)?.let(Trip.Mode::valueOf)

    override fun getStationById(id: Int, humanReadableID: String): ProtoStation? {
        val offset = stationIndex[id] ?: return null
        val station = read(StationsProto.Station.serializer(), stationsStart + offset).first
        return ProtoStation(
            name = makeTransitName(station.name),
            latitude = station.latitude,
            longitude = station.longitude,
            lineIdList = station.lineId,
            operatorId = station.operatorId,
        )
    }

    private fun makeTransitName(name: StationsProto.Names) = TransitName(
        englishFull = name.english,
        englishShort = name.englishShort,
        localFull = name.local,
        localShort = name.localShort,
        localLanguagesList = stationDb.localLanguages,
        ttsHintLanguage = stationDb.ttsHintLanguage,
    )

    companion object {
        private const val MAGIC = 0x4D645354
        private const val VERSION = 1
        private const val TAG = "StationTableReader"

        private val tables = ConcurrentHashMap<String, StationTableReader>()

        internal fun getSTR(name: String?): StationTableReader? {
            if (name == null) return null
            tables[name]?.let { return it }
            return try {
                val file = ResourceAccessor.openMdstFile(name)?.use { it.readBytes() } ?: return null
                StationTableReaderImpl(file).also { tables[name] = it }
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't open DB $name", e)
                null
            }
        }
    }
}

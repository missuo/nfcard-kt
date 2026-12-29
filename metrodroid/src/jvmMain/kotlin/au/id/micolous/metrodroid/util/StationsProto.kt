package au.id.micolous.metrodroid.util

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import kotlinx.serialization.protobuf.ProtoPacked

/** The messages of Metrodroid's stations.proto. */
@OptIn(ExperimentalSerializationApi::class)
internal object StationsProto {
    @Serializable
    data class StationDb(
        @ProtoNumber(1) val version: Long = 0,
        @ProtoNumber(2) val localLanguages: List<String> = emptyList(),
        @ProtoNumber(3) val operators: List<OperatorEntry> = emptyList(),
        @ProtoNumber(4) val lines: List<LineEntry> = emptyList(),
        @ProtoNumber(5) val ttsHintLanguage: String = "",
        @ProtoNumber(6) val licenseNotice: String = "",
    )

    // Entries of maps. Not declared as maps, because those do not allow the file to leave out a zero.

    @Serializable
    data class OperatorEntry(@ProtoNumber(1) val key: Int = 0, @ProtoNumber(2) val value: Operator = Operator())

    @Serializable
    data class LineEntry(@ProtoNumber(1) val key: Int = 0, @ProtoNumber(2) val value: Line = Line())

    @Serializable
    data class StationEntry(@ProtoNumber(1) val key: Int = 0, @ProtoNumber(2) val value: Int = 0)

    @Serializable
    data class Names(
        @ProtoNumber(1) val english: String = "",
        @ProtoNumber(2) val local: String = "",
        @ProtoNumber(3) val englishShort: String = "",
        @ProtoNumber(4) val localShort: String = "",
    )

    @Serializable
    data class Operator(
        @ProtoNumber(3) val name: Names = Names(),
        @ProtoNumber(4) val defaultTransport: Int = 0,
    )

    @Serializable
    data class Line(
        @ProtoNumber(3) val name: Names = Names(),
        @ProtoNumber(4) val transport: Int = 0,
    )

    @Serializable
    data class Station(
        @ProtoNumber(1) val id: Int = 0,
        @ProtoNumber(8) val name: Names = Names(),
        @ProtoNumber(4) val latitude: Float = 0f,
        @ProtoNumber(5) val longitude: Float = 0f,
        @ProtoNumber(6) val operatorId: Int = 0,
        @ProtoNumber(7) @ProtoPacked val lineId: List<Int> = emptyList(),
    )

    @Serializable
    data class StationIndex(
        @ProtoNumber(1) val stationMap: List<StationEntry> = emptyList(),
    )

    /** The transport types, in the order of their numbers. */
    val TRANSPORT_TYPES = listOf(
        "UNKNOWN", "BUS", "TRAIN", "TRAM", "METRO", "FERRY", "TICKET_MACHINE", "VENDING_MACHINE", "POS", "OTHER",
        "BANNED", "TROLLEYBUS", "TOLL_ROAD", "MONORAIL",
    )
}

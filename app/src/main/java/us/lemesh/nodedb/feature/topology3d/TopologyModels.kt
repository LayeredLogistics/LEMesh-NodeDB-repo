package us.lemesh.nodedb.feature.topology3d

internal enum class TopologyTransport { BLE, MQTT, DEMO, REPLAY }

internal enum class TopologyEvidence { MEASURED, ESTIMATED, MQTT }

internal enum class TopologyTraceState {
    PENDING,
    COMPLETE,
    RETURN_NOT_OBSERVED,
    FORWARD_UNKNOWN,
    PARTIAL_MEASUREMENTS
}

internal data class TopologyPacketObservation(
    val originNodeNum: Int,
    val packetId: Int,
    val destinationNodeNum: Int,
    val portNum: Int,
    val receiverNodeNum: Int?,
    val transport: TopologyTransport,
    val gatewayId: String?,
    val hopStart: Int?,
    val hopLimit: Int?,
    val snrDb: Float?,
    val rssiDbm: Int?,
    val relayNodeByte: Int?,
    val viaMqtt: Boolean,
    val receivedAtMs: Long,
    val traceroute: TopologyDecodedTrace? = null,
    val isSystemAlert: Boolean = false
) {
    val hopsUsed: Int?
        get() = if (hopStart != null && hopLimit != null && hopStart > 0 && hopStart >= hopLimit) {
            hopStart - hopLimit
        } else {
            null
        }
}

internal data class TopologyHop(
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float?,
    val isReturn: Boolean,
    val hopIndex: Int,
    val unknownFrom: Boolean = TopologyIds.isUnknown(fromNodeNum),
    val unknownTo: Boolean = TopologyIds.isUnknown(toNodeNum)
)

internal data class TopologyDecodedTrace(
    val packetId: Int,
    val requestId: Int,
    val timestampMs: Long,
    val requesterNodeNum: Int,
    val responderNodeNum: Int,
    val isReply: Boolean,
    val forwardHops: List<TopologyHop>,
    val returnHops: List<TopologyHop>,
    val hasReturnPath: Boolean,
    val rawRoute: List<Int> = emptyList(),
    val rawSnrTowards: List<Int> = emptyList(),
    val rawRouteBack: List<Int> = emptyList(),
    val rawSnrBack: List<Int> = emptyList()
) {
    val hasUnknownHops: Boolean
        get() = (forwardHops + returnHops).any { it.unknownFrom || it.unknownTo || it.snrDb == null }
}

internal data class TopologySceneNode(
    val nodeNum: Int,
    val hexId: String,
    val shortName: String,
    val longName: String,
    val latitude: Double?,
    val longitude: Double?,
    val altitudeMeters: Double?,
    val groundElevationMeters: Double?,
    val antennaHeightMeters: Double,
    val role: String?,
    val isSelf: Boolean,
    val isFavorite: Boolean,
    val isInfrastructure: Boolean,
    val viaMqtt: Boolean,
    val stale: Boolean,
    val hopsAway: Int?,
    val snrDb: Float?,
    val masked: Boolean,
    val lastHeardMs: Long?
)

internal data class TopologySceneLink(
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float?,
    val evidence: TopologyEvidence,
    val lastObservedMs: Long,
    val source: String
)

internal data class TopologyDrawnHop(
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float?,
    val evidence: TopologyEvidence,
    val hopIndex: Int,
    val isReturn: Boolean
)

internal data class TopologyPacketDraw(
    val id: String,
    val originNodeNum: Int,
    val hops: List<TopologyDrawnHop>,
    val snrDb: Float?,
    val evidence: TopologyEvidence,
    val viaMqtt: Boolean,
    val traceroute: Boolean,
    val receivedAtMs: Long,
    val label: String
)

internal data class TopologyTraceSession(
    val key: String,
    val requesterNodeNum: Int,
    val responderNodeNum: Int,
    val requestPacketId: Int,
    val state: TopologyTraceState,
    val forwardHops: List<TopologyHop>,
    val returnHops: List<TopologyHop>,
    val estimatedReturnHops: List<TopologyHop>,
    val diagnosis: TopologyDiagnosis?,
    val updatedAtMs: Long
)

internal data class TopologyDiagnosis(
    val summary: String,
    val suspectFrom: Int?,
    val suspectTo: Int?,
    val confidence: String,
    val marginDb: Float?,
    val dropDb: Float?,
    val evidenceNotes: List<String>
)

internal data class TopologyLayerState(
    val showLinks: Boolean = true,
    val showPackets: Boolean = true,
    val showTraceroutes: Boolean = true,
    val showLabels: Boolean = true,
    val exaggeration: Float = 1.5f,
    val privacy: Boolean = false
)

internal data class TopologyCameraState(
    val lat: Double = 42.1292,
    val lon: Double = -80.0851,
    val zoom: Double = 10.4,
    val bearing: Double = -18.0,
    val pitch: Double = 54.0
)

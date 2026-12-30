package us.lemesh.nodedb.feature.topology3d

internal object TopologyPathResolver {
    fun resolve(
        observation: TopologyPacketObservation,
        knownNodes: Collection<Int>,
        neighborHints: Map<Int, Set<Int>> = emptyMap()
    ): TopologyPacketDraw? {
        if (observation.isSystemAlert) return null
        observation.traceroute?.let { trace ->
            val hops = (trace.forwardHops + trace.returnHops).map { hop ->
                TopologyDrawnHop(
                    fromNodeNum = hop.fromNodeNum,
                    toNodeNum = hop.toNodeNum,
                    snrDb = hop.snrDb,
                    evidence = if (hop.unknownFrom || hop.unknownTo || hop.snrDb == null) {
                        TopologyEvidence.ESTIMATED
                    } else {
                        TopologyEvidence.MEASURED
                    },
                    hopIndex = hop.hopIndex,
                    isReturn = hop.isReturn
                )
            }
            if (hops.isNotEmpty()) {
                return TopologyPacketDraw(
                    id = "tr-${trace.packetId}-${observation.receivedAtMs}",
                    originNodeNum = trace.requesterNodeNum,
                    hops = hops,
                    snrDb = hops.mapNotNull { it.snrDb }.minOrNull(),
                    evidence = if (trace.hasUnknownHops) TopologyEvidence.ESTIMATED else TopologyEvidence.MEASURED,
                    viaMqtt = observation.viaMqtt,
                    traceroute = true,
                    receivedAtMs = observation.receivedAtMs,
                    label = "Traceroute"
                )
            }
        }

        val origin = observation.originNodeNum
        val receiver = observation.receiverNodeNum
        if (TopologyIds.isUnknown(origin)) return null

        if (observation.viaMqtt && observation.transport == TopologyTransport.MQTT && receiver == null) {
            return TopologyPacketDraw(
                id = packetKey(observation),
                originNodeNum = origin,
                hops = emptyList(),
                snrDb = observation.snrDb,
                evidence = TopologyEvidence.MQTT,
                viaMqtt = true,
                traceroute = false,
                receivedAtMs = observation.receivedAtMs,
                label = "MQTT"
            )
        }

        if (receiver == null || TopologyIds.isUnknown(receiver) || receiver == origin) {
            return TopologyPacketDraw(
                id = packetKey(observation),
                originNodeNum = origin,
                hops = emptyList(),
                snrDb = observation.snrDb,
                evidence = if (observation.viaMqtt) TopologyEvidence.MQTT else TopologyEvidence.ESTIMATED,
                viaMqtt = observation.viaMqtt,
                traceroute = false,
                receivedAtMs = observation.receivedAtMs,
                label = "Heard"
            )
        }

        val hopsUsed = observation.hopsUsed
        val evidence = when {
            observation.viaMqtt -> TopologyEvidence.MQTT
            hopsUsed == 0 -> TopologyEvidence.MEASURED
            else -> TopologyEvidence.ESTIMATED
        }

        if (hopsUsed == 0 || hopsUsed == null && observation.relayNodeByte == null) {
            val hopEvidence = if (hopsUsed == 0 && !observation.viaMqtt) {
                TopologyEvidence.MEASURED
            } else {
                evidence
            }
            return TopologyPacketDraw(
                id = packetKey(observation),
                originNodeNum = origin,
                hops = listOf(
                    TopologyDrawnHop(origin, receiver, observation.snrDb, hopEvidence, 0, false)
                ),
                snrDb = observation.snrDb,
                evidence = hopEvidence,
                viaMqtt = observation.viaMqtt,
                traceroute = false,
                receivedAtMs = observation.receivedAtMs,
                label = if (hopEvidence == TopologyEvidence.MEASURED) "Direct" else "Logical"
            )
        }

        val relay = resolveRelay(
            relayByte = observation.relayNodeByte,
            receiver = receiver,
            origin = origin,
            knownNodes = knownNodes,
            neighborHints = neighborHints
        )
        val hops = mutableListOf<TopologyDrawnHop>()
        if (relay != null && relay != origin && relay != receiver) {
            hops += TopologyDrawnHop(origin, relay, null, TopologyEvidence.ESTIMATED, 0, false)
            hops += TopologyDrawnHop(
                relay,
                receiver,
                observation.snrDb,
                if (observation.viaMqtt) TopologyEvidence.MQTT else TopologyEvidence.MEASURED,
                1,
                false
            )
        } else {
            hops += TopologyDrawnHop(
                origin,
                receiver,
                observation.snrDb,
                if (observation.viaMqtt) TopologyEvidence.MQTT else TopologyEvidence.ESTIMATED,
                0,
                false
            )
        }
        return TopologyPacketDraw(
            id = packetKey(observation),
            originNodeNum = origin,
            hops = hops,
            snrDb = observation.snrDb,
            evidence = hops.last().evidence,
            viaMqtt = observation.viaMqtt,
            traceroute = false,
            receivedAtMs = observation.receivedAtMs,
            label = if (relay != null) "Relay" else "Estimated"
        )
    }

    fun resolveRelay(
        relayByte: Int?,
        receiver: Int,
        origin: Int,
        knownNodes: Collection<Int>,
        neighborHints: Map<Int, Set<Int>>
    ): Int? {
        if (relayByte == null) return null
        if (relayByte == 0 && knownNodes.none { TopologyIds.lastByte(it) == 0 && it != receiver }) {
            return origin.takeIf { TopologyIds.lastByte(it) == 0 }
        }
        val matches = knownNodes.filter { node ->
            node != receiver && TopologyIds.lastByte(node) == (relayByte and 0xFF)
        }
        if (matches.isEmpty()) return null
        if (matches.size == 1) return matches.first()
        val neighbors = neighborHints[receiver].orEmpty()
        val neighborMatches = matches.filter { it in neighbors }
        if (neighborMatches.size == 1) return neighborMatches.first()
        return null
    }

    private fun packetKey(observation: TopologyPacketObservation): String {
        return "${observation.transport}-${observation.originNodeNum}-${observation.packetId}-${observation.receiverNodeNum}-${observation.receivedAtMs}"
    }
}

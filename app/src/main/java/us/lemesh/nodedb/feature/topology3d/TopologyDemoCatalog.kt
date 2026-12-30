package us.lemesh.nodedb.feature.topology3d

internal object TopologyDemoCatalog {
    const val LABEL = "Demo"

    fun nodes(): List<TopologySceneNode> = listOf(
        node(0xE41E0001.toInt(), "HOME", "Home Node", 42.1292, -80.0851, 210.0, self = true, favorite = true, infra = false),
        node(0xE41E0002.toInt(), "HRBR", "Harbor Relay", 42.1540, -80.0780, 198.0, infra = true, favorite = true),
        node(0xE41E0003.toInt(), "MILL", "Millcreek", 42.1020, -80.1120, 232.0, infra = true),
        node(0xE41E0004.toInt(), "PRES", "Presque Isle", 42.1605, -80.0950, 176.0, infra = true),
        node(0xE41E0005.toInt(), "FRNT", "Front Street", 42.1368, -80.0859, 205.0, infra = true),
        node(0xE41E0006.toInt(), "EDIN", "Edinboro Ridge", 41.8742, -80.1317, 368.0, infra = true),
        node(0xE41E0007.toInt(), "MCKN", "McKean", 41.9960, -80.1470, 355.0, infra = true),
        node(0xE41E0008.toInt(), "HRBC", "Harborcreek", 42.1700, -79.9900, 230.0, infra = true),
        node(0xE41E0009.toInt(), "FAIR", "Fairview", 42.0310, -80.2550, 220.0, infra = true),
        node(0xE41E000A.toInt(), "GNON", "Girard", 42.0003, -80.3181, 215.0),
        node(0xE41E000B.toInt(), "WQLF", "Waterford", 41.9420, -79.9840, 360.0),
        node(0xE41E000C.toInt(), "CRRY", "Corry Hill", 41.9200, -79.6400, 440.0, infra = true),
        node(0xE41E000D.toInt(), "NORT", "North East", 42.2156, -79.8340, 250.0, infra = true),
        node(0xE41E000E.toInt(), "UNIN", "Union City", 41.8995, -79.8453, 400.0),
        node(0xE41E000F.toInt(), "MOBL", "Mobile Scout", 42.0900, -80.0500, 200.0, stale = false),
        node(0xE41E0010.toInt(), "SITE", "Proposed Site", 42.0780, -80.0200, 245.0, favorite = true)
    )

    fun links(): List<TopologySceneLink> {
        val now = 1_735_000_000_000L
        fun link(a: Int, b: Int, snr: Float, estimated: Boolean = false) = TopologySceneLink(
            fromNodeNum = a,
            toNodeNum = b,
            snrDb = snr,
            evidence = if (estimated) TopologyEvidence.ESTIMATED else TopologyEvidence.MEASURED,
            lastObservedMs = now,
            source = if (estimated) "estimate" else "traceroute"
        )
        val n = nodes()
        return listOf(
            link(n[0].nodeNum, n[1].nodeNum, 8.5f),
            link(n[1].nodeNum, n[0].nodeNum, 7.2f),
            link(n[0].nodeNum, n[2].nodeNum, 4.0f),
            link(n[2].nodeNum, n[4].nodeNum, 6.5f),
            link(n[4].nodeNum, n[1].nodeNum, 9.0f),
            link(n[1].nodeNum, n[3].nodeNum, 5.5f),
            link(n[3].nodeNum, n[7].nodeNum, 3.2f),
            link(n[2].nodeNum, n[8].nodeNum, 2.0f),
            link(n[8].nodeNum, n[9].nodeNum, 7.8f),
            link(n[2].nodeNum, n[6].nodeNum, 1.5f),
            link(n[6].nodeNum, n[5].nodeNum, 6.0f),
            link(n[6].nodeNum, n[10].nodeNum, 4.4f),
            link(n[10].nodeNum, n[13].nodeNum, 5.1f),
            link(n[13].nodeNum, n[11].nodeNum, 3.8f),
            link(n[7].nodeNum, n[12].nodeNum, 8.8f),
            link(n[0].nodeNum, n[14].nodeNum, -2.0f, estimated = true),
            link(n[4].nodeNum, n[15].nodeNum, 6.8f, estimated = true)
        )
    }

    fun traceroute(): TopologyDecodedTrace {
        val n = nodes()
        return TopologyDecodedTrace(
            packetId = 42,
            requestId = 41,
            timestampMs = 1_735_000_000_000L,
            requesterNodeNum = n[0].nodeNum,
            responderNodeNum = n[5].nodeNum,
            isReply = true,
            forwardHops = listOf(
                TopologyHop(n[0].nodeNum, n[2].nodeNum, 4.0f, false, 0),
                TopologyHop(n[2].nodeNum, n[6].nodeNum, 1.5f, false, 1),
                TopologyHop(n[6].nodeNum, n[5].nodeNum, 6.0f, false, 2)
            ),
            returnHops = listOf(
                TopologyHop(n[5].nodeNum, n[6].nodeNum, 5.2f, true, 0),
                TopologyHop(n[6].nodeNum, n[4].nodeNum, 3.0f, true, 1),
                TopologyHop(n[4].nodeNum, n[0].nodeNum, 7.5f, true, 2)
            ),
            hasReturnPath = true
        )
    }

    fun samplePackets(nowMs: Long): List<TopologyPacketObservation> {
        val n = nodes()
        return listOf(
            TopologyPacketObservation(
                originNodeNum = n[1].nodeNum,
                packetId = 1001,
                destinationNodeNum = -1,
                portNum = 3,
                receiverNodeNum = n[0].nodeNum,
                transport = TopologyTransport.DEMO,
                gatewayId = n[0].hexId,
                hopStart = 3,
                hopLimit = 3,
                snrDb = 8.5f,
                rssiDbm = -92,
                relayNodeByte = null,
                viaMqtt = false,
                receivedAtMs = nowMs
            ),
            TopologyPacketObservation(
                originNodeNum = n[5].nodeNum,
                packetId = 1002,
                destinationNodeNum = -1,
                portNum = 67,
                receiverNodeNum = n[0].nodeNum,
                transport = TopologyTransport.DEMO,
                gatewayId = n[0].hexId,
                hopStart = 3,
                hopLimit = 1,
                snrDb = 2.0f,
                rssiDbm = -108,
                relayNodeByte = TopologyIds.lastByte(n[6].nodeNum),
                viaMqtt = false,
                receivedAtMs = nowMs + 80
            ),
            TopologyPacketObservation(
                originNodeNum = n[12].nodeNum,
                packetId = 1003,
                destinationNodeNum = -1,
                portNum = 4,
                receiverNodeNum = n[1].nodeNum,
                transport = TopologyTransport.MQTT,
                gatewayId = n[1].hexId,
                hopStart = 3,
                hopLimit = 2,
                snrDb = 5.0f,
                rssiDbm = -101,
                relayNodeByte = TopologyIds.lastByte(n[7].nodeNum),
                viaMqtt = true,
                receivedAtMs = nowMs + 160
            )
        )
    }

    private fun node(
        num: Int,
        shortName: String,
        longName: String,
        lat: Double,
        lon: Double,
        elev: Double,
        self: Boolean = false,
        favorite: Boolean = false,
        infra: Boolean = false,
        stale: Boolean = false
    ) = TopologySceneNode(
        nodeNum = num,
        hexId = TopologyIds.hex(num),
        shortName = shortName,
        longName = longName,
        latitude = lat,
        longitude = lon,
        altitudeMeters = elev + 8.0,
        groundElevationMeters = elev,
        antennaHeightMeters = if (infra) 12.0 else 3.0,
        role = if (infra) "ROUTER" else "CLIENT",
        isSelf = self,
        isFavorite = favorite,
        isInfrastructure = infra,
        viaMqtt = false,
        stale = stale,
        hopsAway = if (self) 0 else 2,
        snrDb = 6f,
        masked = false,
        lastHeardMs = 1_735_000_000_000L
    )
}

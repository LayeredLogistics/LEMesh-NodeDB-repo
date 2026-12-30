package us.lemesh.nodedb.feature.topology3d

import us.lemesh.nodedb.data.DirectedNeighborEdgeUi
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.TracerouteRecordEntity
import kotlin.math.round

internal object TopologySceneMapper {
    private const val STALE_MS = 2L * 60L * 60L * 1000L

    fun nodesFromMesh(
        nodes: List<MeshNode>,
        privacy: Boolean,
        nowMs: Long
    ): List<TopologySceneNode> {
        return nodes.mapNotNull { node ->
            val num = node.num?.toInt() ?: TopologyIds.parseHex(node.id) ?: return@mapNotNull null
            val masked = privacy && (node.maskLocationOnExport || (!node.isFavorite && !isInfrastructure(node) && !node.isSelf))
            val lat = node.latitude
            val lon = node.longitude
            val displayLat = if (masked && lat != null) round(lat * 100.0) / 100.0 else lat
            val displayLon = if (masked && lon != null) round(lon * 100.0) / 100.0 else lon
            val lastHeardMs = node.lastHeard?.let { raw ->
                if (raw > 10_000_000_000L) raw else raw * 1000L
            }
            TopologySceneNode(
                nodeNum = num,
                hexId = if (privacy) node.displayShortName else TopologyIds.hex(num),
                shortName = node.displayShortName,
                longName = if (privacy && masked) node.displayShortName else node.displayLongName,
                latitude = displayLat,
                longitude = displayLon,
                altitudeMeters = node.altitude?.toDouble(),
                groundElevationMeters = node.groundElevationMeters,
                antennaHeightMeters = ((node.antennaHeightFeet ?: 10.0) * 0.3048),
                role = node.role,
                isSelf = node.isSelf,
                isFavorite = node.isFavorite,
                isInfrastructure = isInfrastructure(node),
                viaMqtt = node.viaMqtt,
                stale = lastHeardMs != null && nowMs - lastHeardMs > STALE_MS,
                hopsAway = node.hopsAway,
                snrDb = node.snr?.toFloat(),
                masked = masked,
                lastHeardMs = lastHeardMs
            )
        }
    }

    fun linksFromNeighbors(edges: List<DirectedNeighborEdgeUi>): List<TopologySceneLink> {
        return edges.map { edge ->
            // NeighborInfo SNR is measured by the reporter when hearing the neighbor,
            // so the physical direction is neighbor → reporter.
            TopologySceneLink(
                fromNodeNum = edge.toNodeNum,
                toNodeNum = edge.fromNodeNum,
                snrDb = edge.snrDb,
                evidence = TopologyEvidence.MEASURED,
                lastObservedMs = edge.lastObservedMs,
                source = "neighbor"
            )
        }
    }

    fun tracesFromHistory(records: List<TracerouteRecordEntity>): List<TopologyDecodedTrace> {
        return records.mapNotNull { record ->
            val decoded = record.toDecodedTraceroute() ?: return@mapNotNull null
            TopologyDecodedTrace(
                packetId = decoded.packetId,
                requestId = 0,
                timestampMs = decoded.timestampMs,
                requesterNodeNum = decoded.requesterNodeNum,
                responderNodeNum = decoded.responderNodeNum,
                isReply = decoded.hasReturnPath,
                forwardHops = decoded.forwardHops.map {
                    TopologyHop(it.fromNodeNum, it.toNodeNum, it.snrDb, false, it.hopIndex)
                },
                returnHops = decoded.returnHops.map {
                    TopologyHop(it.fromNodeNum, it.toNodeNum, it.snrDb, true, it.hopIndex)
                },
                hasReturnPath = decoded.hasReturnPath
            )
        }
    }

    fun unmappedCount(nodes: List<TopologySceneNode>): Int =
        nodes.count { !MeshGeoUtils.isValidGps(it.latitude, it.longitude) }

    private fun isInfrastructure(node: MeshNode): Boolean {
        val role = node.role.orEmpty().uppercase()
        return role.contains("ROUTER") || role.contains("REPEATER") || role.contains("CLIENT_BASE")
    }
}

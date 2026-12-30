package us.lemesh.nodedb.feature.topology3d

import org.json.JSONArray
import org.json.JSONObject

internal object TopologyJson {
    const val PROTOCOL = 1

    fun initMessage(
        nodes: List<TopologySceneNode>,
        links: List<TopologySceneLink>,
        camera: TopologyCameraState,
        layers: TopologyLayerState,
        cartoEnabled: Boolean,
        demo: Boolean,
        presentation: Boolean,
        modemPreset: String?,
        unmappedCount: Int,
        branding: Boolean = true,
        brandText: String = "Lake Effect Mesh · lemesh.us",
        quality: String = "auto"
    ): String {
        return JSONObject()
            .put("v", PROTOCOL)
            .put("type", "init")
            .put("cartoEnabled", cartoEnabled)
            .put("demo", demo)
            .put("presentation", presentation)
            .put("branding", branding)
            .put("brandText", brandText)
            .put("quality", quality)
            .put("modemPreset", modemPreset ?: "LongFast")
            .put("unmappedCount", unmappedCount)
            .put("camera", cameraJson(camera))
            .put("layers", layersJson(layers))
            .put("nodes", nodesJson(nodes))
            .put("links", linksJson(links))
            .toString()
    }

    fun nodesDelta(nodes: List<TopologySceneNode>, unmappedCount: Int): String {
        return JSONObject()
            .put("v", PROTOCOL)
            .put("type", "nodes.delta")
            .put("unmappedCount", unmappedCount)
            .put("nodes", nodesJson(nodes))
            .toString()
    }

    fun linksDelta(links: List<TopologySceneLink>): String {
        return JSONObject()
            .put("v", PROTOCOL)
            .put("type", "links.delta")
            .put("links", linksJson(links))
            .toString()
    }

    fun packets(draws: List<TopologyPacketDraw>): String {
        val arr = JSONArray()
        draws.forEach { draw ->
            arr.put(
                JSONObject()
                    .put("id", draw.id)
                    .put("origin", TopologyIds.hex(draw.originNodeNum))
                    .put("snr", draw.snrDb?.toDouble() ?: JSONObject.NULL)
                    .put("color", TopologySnr.colorHex(draw.snrDb))
                    .put("evidence", draw.evidence.name.lowercase())
                    .put("viaMqtt", draw.viaMqtt)
                    .put("traceroute", draw.traceroute)
                    .put("label", draw.label)
                    .put("hops", hopsJson(draw.hops))
            )
        }
        return JSONObject()
            .put("v", PROTOCOL)
            .put("type", "packets")
            .put("packets", arr)
            .toString()
    }

    fun traceroute(
        trace: TopologyDecodedTrace,
        estimatedReturn: List<TopologyHop>,
        diagnosis: TopologyDiagnosis?
    ): String {
        val diagnosisJson = diagnosis?.let {
            JSONObject()
                .put("summary", it.summary)
                .put("confidence", it.confidence)
                .put("suspectFrom", it.suspectFrom?.let(TopologyIds::hex) ?: JSONObject.NULL)
                .put("suspectTo", it.suspectTo?.let(TopologyIds::hex) ?: JSONObject.NULL)
                .put("marginDb", it.marginDb?.toDouble() ?: JSONObject.NULL)
        } ?: JSONObject.NULL
        return JSONObject()
            .put("v", PROTOCOL)
            .put("type", "traceroute")
            .put("packetId", trace.packetId)
            .put("requester", TopologyIds.hex(trace.requesterNodeNum))
            .put("responder", TopologyIds.hex(trace.responderNodeNum))
            .put("forward", hopsJson(trace.forwardHops.map {
                TopologyDrawnHop(it.fromNodeNum, it.toNodeNum, it.snrDb, evidenceFor(it), it.hopIndex, false)
            }))
            .put("returned", hopsJson(trace.returnHops.map {
                TopologyDrawnHop(it.fromNodeNum, it.toNodeNum, it.snrDb, evidenceFor(it), it.hopIndex, true)
            }))
            .put("estimatedReturn", hopsJson(estimatedReturn.map {
                TopologyDrawnHop(it.fromNodeNum, it.toNodeNum, it.snrDb, TopologyEvidence.ESTIMATED, it.hopIndex, true)
            }))
            .put("diagnosis", diagnosisJson)
            .toString()
    }

    fun viewSet(
        camera: TopologyCameraState? = null,
        layers: TopologyLayerState? = null,
        presentation: Boolean? = null,
        command: String? = null,
        branding: Boolean? = null,
        quality: String? = null,
        showViewshed: Boolean? = null
    ): String {
        val obj = JSONObject().put("v", PROTOCOL).put("type", "view.set")
        camera?.let { obj.put("camera", cameraJson(it)) }
        layers?.let { obj.put("layers", layersJson(it)) }
        presentation?.let { obj.put("presentation", it) }
        command?.let { obj.put("command", it) }
        branding?.let { obj.put("branding", it) }
        quality?.let { obj.put("quality", it) }
        showViewshed?.let { obj.put("showViewshed", it) }
        return obj.toString()
    }

    fun viewshedMessage(url: String, north: Double, south: Double, west: Double, east: Double): String {
        return JSONObject()
            .put("v", PROTOCOL)
            .put("type", "viewshed")
            .put("url", url)
            .put("north", north)
            .put("south", south)
            .put("west", west)
            .put("east", east)
            .toString()
    }

    fun captureRequest(): String = JSONObject().put("v", PROTOCOL).put("type", "capture").toString()

    private fun evidenceFor(hop: TopologyHop): TopologyEvidence {
        return if (hop.unknownFrom || hop.unknownTo || hop.snrDb == null) {
            TopologyEvidence.ESTIMATED
        } else {
            TopologyEvidence.MEASURED
        }
    }

    private fun cameraJson(camera: TopologyCameraState) = JSONObject()
        .put("lat", camera.lat)
        .put("lon", camera.lon)
        .put("zoom", camera.zoom)
        .put("bearing", camera.bearing)
        .put("pitch", camera.pitch)

    private fun layersJson(layers: TopologyLayerState) = JSONObject()
        .put("showLinks", layers.showLinks)
        .put("showPackets", layers.showPackets)
        .put("showTraceroutes", layers.showTraceroutes)
        .put("showLabels", layers.showLabels)
        .put("exaggeration", layers.exaggeration.toDouble())
        .put("privacy", layers.privacy)

    private fun nodesJson(nodes: List<TopologySceneNode>): JSONArray {
        val arr = JSONArray()
        nodes.forEach { node ->
            arr.put(
                JSONObject()
                    .put("id", TopologyIds.hex(node.nodeNum))
                    .put("shortName", node.shortName)
                    .put("longName", node.longName)
                    .put("lat", node.latitude ?: JSONObject.NULL)
                    .put("lon", node.longitude ?: JSONObject.NULL)
                    .put("alt", node.altitudeMeters ?: JSONObject.NULL)
                    .put("ground", node.groundElevationMeters ?: JSONObject.NULL)
                    .put("antennaM", node.antennaHeightMeters)
                    .put("role", node.role ?: JSONObject.NULL)
                    .put("self", node.isSelf)
                    .put("favorite", node.isFavorite)
                    .put("infra", node.isInfrastructure)
                    .put("viaMqtt", node.viaMqtt)
                    .put("stale", node.stale)
                    .put("masked", node.masked)
                    .put("snr", node.snrDb?.toDouble() ?: JSONObject.NULL)
            )
        }
        return arr
    }

    private fun linksJson(links: List<TopologySceneLink>): JSONArray {
        val arr = JSONArray()
        links.forEach { link ->
            arr.put(
                JSONObject()
                    .put("from", TopologyIds.hex(link.fromNodeNum))
                    .put("to", TopologyIds.hex(link.toNodeNum))
                    .put("snr", link.snrDb?.toDouble() ?: JSONObject.NULL)
                    .put("color", TopologySnr.colorHex(link.snrDb))
                    .put("evidence", link.evidence.name.lowercase())
                    .put("source", link.source)
            )
        }
        return arr
    }

    private fun hopsJson(hops: List<TopologyDrawnHop>): JSONArray {
        val arr = JSONArray()
        hops.forEach { hop ->
            arr.put(
                JSONObject()
                    .put("from", TopologyIds.hex(hop.fromNodeNum))
                    .put("to", TopologyIds.hex(hop.toNodeNum))
                    .put("snr", hop.snrDb?.toDouble() ?: JSONObject.NULL)
                    .put("color", TopologySnr.colorHex(hop.snrDb))
                    .put("evidence", hop.evidence.name.lowercase())
                    .put("hopIndex", hop.hopIndex)
                    .put("isReturn", hop.isReturn)
            )
        }
        return arr
    }
}

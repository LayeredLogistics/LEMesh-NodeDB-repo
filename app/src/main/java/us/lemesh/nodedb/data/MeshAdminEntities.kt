package us.lemesh.nodedb.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class TelemetryPollType(
    val label: String,
    val shortLabel: String
) {
    DEVICE("Device Metrics", "Device"),
    ENVIRONMENT("Environment Sensors", "Env"),
    POWER("Power / INA219", "INA219"),
    LOCAL_STATS("LocalStats / Noise Floor", "Noise Floor");

    companion object {
        val DEVICE_METRICS: TelemetryPollType get() = DEVICE
        val ENVIRONMENT_METRICS: TelemetryPollType get() = ENVIRONMENT
        val POWER_METRICS: TelemetryPollType get() = POWER
    }
}

data class PowerMetricsSnapshot(
    val ch1Voltage: Float? = null,
    val ch1CurrentMa: Float? = null,
    val ch2Voltage: Float? = null,
    val ch2CurrentMa: Float? = null,
    val ch3Voltage: Float? = null,
    val ch3CurrentMa: Float? = null,
    val ch4Voltage: Float? = null,
    val ch4CurrentMa: Float? = null,
    val ch5Voltage: Float? = null,
    val ch5CurrentMa: Float? = null,
    val ch6Voltage: Float? = null,
    val ch6CurrentMa: Float? = null,
    val ch7Voltage: Float? = null,
    val ch7CurrentMa: Float? = null,
    val ch8Voltage: Float? = null,
    val ch8CurrentMa: Float? = null,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val hasAnyChannel: Boolean
        get() = listOfNotNull(
            ch1Voltage, ch1CurrentMa,
            ch2Voltage, ch2CurrentMa,
            ch3Voltage, ch3CurrentMa,
            ch4Voltage, ch4CurrentMa,
            ch5Voltage, ch5CurrentMa,
            ch6Voltage, ch6CurrentMa,
            ch7Voltage, ch7CurrentMa,
            ch8Voltage, ch8CurrentMa
        ).isNotEmpty()

    val primaryRailVoltage: Float?
        get() = ch1Voltage ?: ch2Voltage ?: ch3Voltage

    val primaryRailCurrentMa: Float?
        get() = ch1CurrentMa ?: ch2CurrentMa ?: ch3CurrentMa
}

@Entity(
    tableName = "neighbor_edges",
    primaryKeys = ["fromNodeNum", "toNodeNum"],
    indices = [
        Index(value = ["fromNodeNum"]),
        Index(value = ["toNodeNum"]),
        Index(value = ["lastObservedMs"])
    ]
)
data class NeighborEdgeEntity(
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float,
    val lastObservedMs: Long
)

data class DirectedNeighborEdgeUi(
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float,
    val reverseSnrDb: Float?,
    val isOneWay: Boolean,
    val isAsymmetric: Boolean,
    val asymmetryDeltaDb: Float?,
    val lastObservedMs: Long
)

object NeighborLinkAsymmetry {
    const val ASYMMETRY_THRESHOLD_DB = 10.0f

    fun evaluate(edges: List<NeighborEdgeEntity>): List<DirectedNeighborEdgeUi> {
        if (edges.isEmpty()) return emptyList()
        val byPair = HashMap<Pair<Int, Int>, NeighborEdgeEntity>(edges.size * 2)
        edges.forEach { edge ->
            if (edge.fromNodeNum != edge.toNodeNum && edge.fromNodeNum != 0 && edge.toNodeNum != 0) {
                val existing = byPair[edge.fromNodeNum to edge.toNodeNum]
                if (existing == null || edge.lastObservedMs >= existing.lastObservedMs) {
                    byPair[edge.fromNodeNum to edge.toNodeNum] = edge
                }
            }
        }
        return byPair.values.map { edge ->
            val reverse = byPair[edge.toNodeNum to edge.fromNodeNum]
            val delta = reverse?.let { abs(edge.snrDb - it.snrDb) }
            val oneWay = reverse == null
            val asymmetric = oneWay || (delta != null && delta > ASYMMETRY_THRESHOLD_DB)
            DirectedNeighborEdgeUi(
                fromNodeNum = edge.fromNodeNum,
                toNodeNum = edge.toNodeNum,
                snrDb = edge.snrDb,
                reverseSnrDb = reverse?.snrDb,
                isOneWay = oneWay,
                isAsymmetric = asymmetric,
                asymmetryDeltaDb = delta,
                lastObservedMs = edge.lastObservedMs
            )
        }
    }
}

@Dao
interface NeighborEdgeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEdges(edges: List<NeighborEdgeEntity>)

    @Query("SELECT * FROM neighbor_edges ORDER BY lastObservedMs DESC")
    fun observeAllEdges(): Flow<List<NeighborEdgeEntity>>

    @Query("SELECT * FROM neighbor_edges ORDER BY lastObservedMs DESC")
    suspend fun getAllEdgesOnce(): List<NeighborEdgeEntity>

    @Query("DELETE FROM neighbor_edges")
    suspend fun deleteAllEdges()
}

@Entity(
    tableName = "traceroute_records",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["responderNodeNum"])
    ]
)
data class TracerouteRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packetId: Int,
    val timestampMs: Long,
    val requesterNodeNum: Int,
    val responderNodeNum: Int,
    val hasReturnPath: Boolean,
    val hopsJson: String,
    val sourceNodeNum: Int = requesterNodeNum,
    val targetNodeNum: Int = responderNodeNum,
    val targetNodeName: String = "",
    val targetShortName: String = "",
    val forwardHopNodeNumsJson: String = "[]",
    val forwardHopSnrsJson: String = "[]",
    val returnHopNodeNumsJson: String = "[]",
    val returnHopSnrsJson: String = "[]",
    val roundTripMs: Long? = null,
    val isComplete: Boolean = true
) {
    fun toDecodedTraceroute(): DecodedTraceroute? {
        val root = runCatching { JSONObject(hopsJson) }.getOrNull() ?: return null
        val fwd = parseHopArray(root.optJSONArray("forward"), isReturn = false)
        val ret = parseHopArray(root.optJSONArray("return"), isReturn = true)
        return DecodedTraceroute(
            packetId = packetId,
            timestampMs = timestampMs,
            requesterNodeNum = requesterNodeNum,
            responderNodeNum = responderNodeNum,
            forwardHops = fwd,
            returnHops = ret,
            hasReturnPath = hasReturnPath,
            roundTripMs = roundTripMs,
            isComplete = isComplete
        )
    }

    companion object {
        fun fromDecodedTraceroute(
            trace: DecodedTraceroute,
            targetNodeName: String = "",
            targetShortName: String = "",
            roundTripMs: Long? = trace.roundTripMs,
            isComplete: Boolean = trace.isComplete
        ): TracerouteRecordEntity {
            val root = JSONObject().apply {
                put("forward", encodeHopArray(trace.forwardHops))
                put("return", encodeHopArray(trace.returnHops))
            }
            val fwdNodeNums = JSONArray().apply {
                if (trace.forwardHops.isNotEmpty()) {
                    put(trace.forwardHops.first().fromNodeNum)
                    trace.forwardHops.forEach { put(it.toNodeNum) }
                }
            }.toString()
            val fwdSnrs = JSONArray().apply {
                trace.forwardHops.forEach { hop ->
                    put(hop.snrDb?.toDouble() ?: JSONObject.NULL)
                }
            }.toString()
            val retNodeNums = JSONArray().apply {
                if (trace.returnHops.isNotEmpty()) {
                    put(trace.returnHops.first().fromNodeNum)
                    trace.returnHops.forEach { put(it.toNodeNum) }
                }
            }.toString()
            val retSnrs = JSONArray().apply {
                trace.returnHops.forEach { hop ->
                    put(hop.snrDb?.toDouble() ?: JSONObject.NULL)
                }
            }.toString()

            return TracerouteRecordEntity(
                packetId = trace.packetId,
                timestampMs = trace.timestampMs,
                requesterNodeNum = trace.requesterNodeNum,
                responderNodeNum = trace.responderNodeNum,
                hasReturnPath = trace.hasReturnPath,
                hopsJson = root.toString(),
                sourceNodeNum = trace.requesterNodeNum,
                targetNodeNum = trace.responderNodeNum,
                targetNodeName = targetNodeName,
                targetShortName = targetShortName,
                forwardHopNodeNumsJson = fwdNodeNums,
                forwardHopSnrsJson = fwdSnrs,
                returnHopNodeNumsJson = retNodeNums,
                returnHopSnrsJson = retSnrs,
                roundTripMs = roundTripMs,
                isComplete = isComplete
            )
        }

        fun fromTimedOutTraceroute(
            requesterNodeNum: Int,
            targetNodeNum: Int,
            targetNodeName: String = "",
            targetShortName: String = "",
            timestampMs: Long = System.currentTimeMillis(),
            roundTripMs: Long = 30_000L,
            packetId: Int = 0
        ): TracerouteRecordEntity {
            val emptyRoot = JSONObject().apply {
                put("forward", JSONArray())
                put("return", JSONArray())
            }.toString()
            return TracerouteRecordEntity(
                packetId = packetId,
                timestampMs = timestampMs,
                requesterNodeNum = requesterNodeNum,
                responderNodeNum = targetNodeNum,
                hasReturnPath = false,
                hopsJson = emptyRoot,
                sourceNodeNum = requesterNodeNum,
                targetNodeNum = targetNodeNum,
                targetNodeName = targetNodeName,
                targetShortName = targetShortName,
                forwardHopNodeNumsJson = "[]",
                forwardHopSnrsJson = "[]",
                returnHopNodeNumsJson = "[]",
                returnHopSnrsJson = "[]",
                roundTripMs = roundTripMs,
                isComplete = false
            )
        }

        private fun encodeHopArray(hops: List<TracerouteHopLeg>): JSONArray = JSONArray().apply {
            hops.forEach { hop ->
                put(
                    JSONObject().apply {
                        put("from", hop.fromNodeNum)
                        put("to", hop.toNodeNum)
                        if (hop.snrDb != null) put("snr", hop.snrDb.toDouble())
                        put("idx", hop.hopIndex)
                    }
                )
            }
        }

        private fun parseHopArray(array: JSONArray?, isReturn: Boolean): List<TracerouteHopLeg> {
            if (array == null) return emptyList()
            val out = ArrayList<TracerouteHopLeg>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val snr = if (obj.has("snr") && !obj.isNull("snr")) {
                    obj.optDouble("snr", Double.NaN).takeIf { it.isFinite() }?.toFloat()
                } else {
                    null
                }
                out += TracerouteHopLeg(
                    fromNodeNum = obj.optInt("from"),
                    toNodeNum = obj.optInt("to"),
                    snrDb = snr,
                    isReturnLeg = isReturn,
                    hopIndex = obj.optInt("idx", i)
                )
            }
            return out
        }
    }
}

@Dao
interface TracerouteRecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: TracerouteRecordEntity): Long

    @Query("SELECT * FROM traceroute_records ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecentRecords(limit: Int = 100): Flow<List<TracerouteRecordEntity>>

    @Query("SELECT COUNT(*) FROM traceroute_records")
    fun observeRecordCount(): Flow<Int>

    @Query("SELECT * FROM traceroute_records ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun getRecentRecordsOnce(limit: Int = 100): List<TracerouteRecordEntity>

    @Query("DELETE FROM traceroute_records WHERE id = :recordId")
    suspend fun deleteRecordById(recordId: Long)

    @Query("DELETE FROM traceroute_records")
    suspend fun deleteAllRecords()
}

data class RadioChannelProfileItem(
    val index: Int,
    val name: String,
    val role: String,
    val pskBase64: String,
    val uplinkEnabled: Boolean = false,
    val downlinkEnabled: Boolean = false
)

@Entity(
    tableName = "radio_profiles",
    indices = [Index(value = ["createdAtMs"])]
)
data class RadioProfileEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val createdAtMs: Long,
    val firmwareVersion: String? = null,
    val hwModel: String? = null,
    val role: String? = null,
    val modemPreset: String? = null,
    val hopLimit: Int? = null,
    val txPowerDbm: Int? = null,
    val region: String? = null,
    val telemetryDeviceIntervalSec: Int? = null,
    val telemetryEnvIntervalSec: Int? = null,
    val channelsJson: String = "[]",
    val configBlobBase64: String = "",
    val moduleConfigBlobBase64: String = "",
    val meshtasticUrl: String = ""
) {
    fun decodeChannels(): List<RadioChannelProfileItem> {
        val arr = runCatching { JSONArray(channelsJson) }.getOrNull() ?: return emptyList()
        val out = ArrayList<RadioChannelProfileItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out += RadioChannelProfileItem(
                index = obj.optInt("index", i),
                name = obj.optString("name", ""),
                role = obj.optString("role", "DISABLED"),
                pskBase64 = obj.optString("pskBase64", ""),
                uplinkEnabled = obj.optBoolean("uplink", false),
                downlinkEnabled = obj.optBoolean("downlink", false)
            )
        }
        return out
    }

    companion object {
        fun encodeChannelsJson(channels: List<RadioChannelProfileItem>): String {
            val arr = JSONArray()
            channels.forEach { ch ->
                arr.put(
                    JSONObject().apply {
                        put("index", ch.index)
                        put("name", ch.name)
                        put("role", ch.role)
                        put("pskBase64", ch.pskBase64)
                        put("uplink", ch.uplinkEnabled)
                        put("downlink", ch.downlinkEnabled)
                    }
                )
            }
            return arr.toString()
        }
    }
}

@Dao
interface RadioProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: RadioProfileEntity): Long

    @Query("SELECT * FROM radio_profiles ORDER BY createdAtMs DESC")
    fun observeAllProfiles(): Flow<List<RadioProfileEntity>>

    @Query("SELECT * FROM radio_profiles ORDER BY createdAtMs DESC")
    suspend fun getAllProfilesOnce(): List<RadioProfileEntity>

    @Query("DELETE FROM radio_profiles WHERE id = :profileId")
    suspend fun deleteProfileById(profileId: Long)
}

@Entity(
    tableName = "node_templates",
    indices = [Index(value = ["createdAtMs"])]
)
data class NodeTemplateEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val hwModel: String = BoardPowerPreset.RAK4631.hwModelId,
    val mastHeightFeet: Double = 30.0,
    val txPowerDbm: Double = 22.0,
    val antennaGainDbi: Double = 3.0,
    val cableLossDb: Double = 0.5,
    val hasScreen: Boolean = false,
    val hasGps: Boolean = false,
    val batteryCapacityMah: Int = 9600,
    val avgCurrentDrawMa: Float = 14.0f,
    val solarPanelWatts: Float = 6.0f,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface NodeTemplateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: NodeTemplateEntity): Long

    @Query("SELECT * FROM node_templates ORDER BY createdAtMs DESC")
    fun observeAllTemplates(): Flow<List<NodeTemplateEntity>>

    @Query("SELECT * FROM node_templates ORDER BY createdAtMs DESC")
    suspend fun getAllTemplatesOnce(): List<NodeTemplateEntity>

    @Query("DELETE FROM node_templates WHERE id = :templateId")
    suspend fun deleteTemplateById(templateId: Long)
}


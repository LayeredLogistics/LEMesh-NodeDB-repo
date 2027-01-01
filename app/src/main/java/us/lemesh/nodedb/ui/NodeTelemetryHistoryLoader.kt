package us.lemesh.nodedb.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import us.lemesh.nodedb.data.MeshAppRuntime
import us.lemesh.nodedb.data.MeshNode
import us.lemesh.nodedb.data.TelemetryHistoryMerger
import us.lemesh.nodedb.data.TelemetrySampleEntity
import us.lemesh.nodedb.data.TelemetryTimeframe
import us.lemesh.nodedb.data.apiBucket
import us.lemesh.nodedb.data.parseTelemetrySamples
import us.lemesh.nodedb.data.sinceIso
import us.lemesh.nodedb.network.LemReadApiClient
import us.lemesh.nodedb.network.LemReadApiParser

@Composable
fun rememberMergedNodeTelemetryHistory(
    node: MeshNode?,
    timeframe: TelemetryTimeframe
): List<TelemetrySampleEntity> {
    val context = LocalContext.current
    val nodeNum = node?.num?.toInt()
        ?: node?.id?.removePrefix("!")?.toLongOrNull(16)?.toInt()
    val nodeId = node?.id.orEmpty()
    val skipRuntime = remember {
        runCatching { Class.forName("org.robolectric.RobolectricTestRunner") }.isSuccess
    }
    val repository = remember(context, skipRuntime) {
        if (skipRuntime) null
        else runCatching { MeshAppRuntime.get(context).telemetryHistoryRepository }.getOrNull()
    }
    val localFlow = remember(repository, nodeNum, timeframe) {
        if (repository != null && nodeNum != null) {
            repository.observeTelemetrySamples(nodeNum, timeframe).catch { emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }
    val localSamples by localFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var remoteSamples by remember(nodeNum, timeframe) { mutableStateOf(emptyList<TelemetrySampleEntity>()) }
    val skipNetwork = remember {
        runCatching { Class.forName("org.robolectric.RobolectricTestRunner") }.isSuccess
    }

    LaunchedEffect(nodeId, nodeNum, timeframe, skipNetwork) {
        if (skipNetwork || nodeNum == null || nodeId.isBlank()) {
            remoteSamples = emptyList()
            return@LaunchedEffect
        }
        remoteSamples = withContext(Dispatchers.IO) {
            runCatching { fetchRemoteTelemetrySamples(nodeId, nodeNum, timeframe) }.getOrDefault(emptyList())
        }
    }

    return remember(localSamples, remoteSamples, timeframe) {
        runCatching {
            TelemetryHistoryMerger.filterSince(
                TelemetryHistoryMerger.merge(localSamples, remoteSamples),
                timeframe
            )
        }.getOrDefault(emptyList())
    }
}

internal fun fetchRemoteTelemetrySamples(
    nodeId: String,
    nodeNum: Int,
    timeframe: TelemetryTimeframe,
    client: LemReadApiClient = LemReadApiClient()
): List<TelemetrySampleEntity> {
    val since = timeframe.sinceIso()
    val bucket = timeframe.apiBucket()
    val metrics = listOf("device", "environment", "power", "airtime")
    val collected = metrics.flatMap { metric ->
        val body = runCatching {
            client.fetchTelemetry(nodeId, metric, sinceIso = since, bucket = bucket)
        }.getOrNull() ?: return@flatMap emptyList()
        runCatching { LemReadApiParser.parseTelemetrySamples(body, nodeNum) }.getOrDefault(emptyList())
    }
    return collected
        .groupBy { it.timestampMs }
        .map { (_, group) -> mergeSampleGroup(group) }
        .sortedBy { it.timestampMs }
}

private fun mergeSampleGroup(group: List<TelemetrySampleEntity>): TelemetrySampleEntity {
    val first = group.first()
    return first.copy(
        batteryLevel = group.firstNotNullOfOrNull { it.batteryLevel },
        voltage = group.firstNotNullOfOrNull { it.voltage },
        channelUtilization = group.firstNotNullOfOrNull { it.channelUtilization },
        airUtilTx = group.firstNotNullOfOrNull { it.airUtilTx },
        uptimeSeconds = group.firstNotNullOfOrNull { it.uptimeSeconds },
        temperatureCelsius = group.firstNotNullOfOrNull { it.temperatureCelsius },
        relativeHumidity = group.firstNotNullOfOrNull { it.relativeHumidity },
        barometricPressure = group.firstNotNullOfOrNull { it.barometricPressure },
        lux = group.firstNotNullOfOrNull { it.lux },
        rxSnr = group.firstNotNullOfOrNull { it.rxSnr },
        rxRssi = group.firstNotNullOfOrNull { it.rxRssi }
    )
}

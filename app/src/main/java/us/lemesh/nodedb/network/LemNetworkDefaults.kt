package us.lemesh.nodedb.network

/**
 * Lake Effect Mesh network defaults from the app/backend contract.
 * Other networks can override host, topic root, and API base in Network settings.
 */
object LemNetworkDefaults {
    const val NETWORK_NAME = "Lake Effect Mesh"
    const val WEBSITE_URL = "https://lemesh.us"
    const val PREVIEW_WEBSITE_URL = "https://refined-greenyellow-cassowary-06.hostingersite.com"
    const val MQTT_HOST = "id36098d.aka.us-east-1.emqxsl.com"
    const val MQTT_TLS_PORT = 8883
    const val MQTT_WSS_PORT = 8084
    const val MQTT_WSS_PATH = "/mqtt"
    const val MQTT_TOPIC_ROOT = "msh/US/PA/Erie"
    const val MQTT_SUBSCRIBE_FILTER = "msh/US/PA/Erie/#"
    const val APP_TOPIC_PREFIX = "lemesh/app"
    const val SNAPSHOT_PATH = "/data/mesh.json"
    const val API_V1_PREFIX = "/api/v1"
    const val CA_NAME = "DigiCert Global Root G2"
    const val MAP_LAT = 42.1292
    const val MAP_LON = -80.0851
    const val PAYLOAD_VERSION = 1
    const val COVERAGE_BATCH_MAX_POINTS = 200
    const val COVERAGE_BATCH_MAX_MS = 60_000L
    const val DEFAULT_CHANNEL_NAME = "LongFast"

    fun mqttTlsUri(): String = "mqtts://$MQTT_HOST:$MQTT_TLS_PORT"
    fun mqttWssUri(): String = "wss://$MQTT_HOST:$MQTT_WSS_PORT$MQTT_WSS_PATH"
}

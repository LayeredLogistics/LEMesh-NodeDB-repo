package us.lemesh.nodedb.data

/**
 * User-facing export branding. Lake Effect Mesh / lemesh.us is the default
 * identity for this app. Other networks can still customize the name, site,
 * and backdrop in branding settings.
 */
enum class BrandingBackdrop(val id: String, val label: String) {
    NONE("none", "No backdrop"),
    SLATE("slate", "Neutral slate"),
    PAPER("paper", "Neutral paper"),
    FOREST("forest", "Neutral forest"),
    CUSTOM("custom", "My photo"),
    DEVELOPER_LEMESH("developer_lemesh", "Lake Effect Mesh");

    companion object {
        fun fromId(raw: String?): BrandingBackdrop =
            entries.firstOrNull { it.id == raw } ?: NONE
    }
}

data class BrandingConfig(
    val developerModeEnabled: Boolean = true,
    val brandingEnabled: Boolean = true,
    val networkName: String = DEVELOPER_NETWORK_NAME,
    val websiteUrl: String = DEVELOPER_WEBSITE_URL,
    val backdrop: BrandingBackdrop = BrandingBackdrop.DEVELOPER_LEMESH,
    val customBackdropPath: String? = null
) {
    fun attributionLine(): String {
        if (!brandingEnabled) return ""
        val site = websiteUrl.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
        return listOf(networkName.trim(), site).filter { it.isNotBlank() }.joinToString(" • ")
    }

    companion object {
        const val DEVELOPER_NETWORK_NAME = "Lake Effect Mesh"
        const val DEVELOPER_WEBSITE_URL = "https://lemesh.us"
        const val DEVELOPER_MAP_LAT = 42.1292
        const val DEVELOPER_MAP_LON = -80.0851
        const val NEUTRAL_MAP_LAT = 20.0
        const val NEUTRAL_MAP_LON = 0.0
        const val DEVELOPER_MQTT_TOPIC = "msh/US/PA/Erie/#"
        const val NEUTRAL_MQTT_TOPIC = "msh/#"
        fun lakeEffectDefaults(): BrandingConfig = developerDefaults()

        fun developerDefaults(): BrandingConfig = BrandingConfig(
            developerModeEnabled = true,
            brandingEnabled = true,
            networkName = DEVELOPER_NETWORK_NAME,
            websiteUrl = DEVELOPER_WEBSITE_URL,
            backdrop = BrandingBackdrop.DEVELOPER_LEMESH
        )
    }
}

object BrandingRuntime {
    @Volatile
    var snapshot: BrandingConfig = BrandingConfig.lakeEffectDefaults()
        private set

    fun update(config: BrandingConfig) {
        snapshot = config
    }

    fun attributionOrAppName(): String {
        val line = snapshot.attributionLine()
        return line.ifBlank { "Mesh Horizon" }
    }

    fun defaultMapCenter(): Pair<Double, Double> =
        if (snapshot.brandingEnabled && snapshot.networkName.contains("Lake Effect", ignoreCase = true)) {
            BrandingConfig.DEVELOPER_MAP_LAT to BrandingConfig.DEVELOPER_MAP_LON
        } else if (snapshot.developerModeEnabled) {
            BrandingConfig.DEVELOPER_MAP_LAT to BrandingConfig.DEVELOPER_MAP_LON
        } else {
            BrandingConfig.NEUTRAL_MAP_LAT to BrandingConfig.NEUTRAL_MAP_LON
        }

    fun defaultMqttTopic(): String =
        if (snapshot.brandingEnabled || snapshot.developerModeEnabled) BrandingConfig.DEVELOPER_MQTT_TOPIC
        else BrandingConfig.NEUTRAL_MQTT_TOPIC
}

package us.lemesh.nodedb.network

object LemMqttTopics {
    fun meshUplink(
        channelName: String,
        gatewayNodeId: String,
        topicRoot: String = LemNetworkDefaults.MQTT_TOPIC_ROOT
    ): String {
        val channel = sanitizeChannel(channelName)
        val gateway = LemNodeIds.normalize(gatewayNodeId)
            ?: throw IllegalArgumentException("gateway node id must be !xxxxxxxx")
        val root = topicRoot.trim().trimEnd('/')
        return "$root/2/e/$channel/$gateway"
    }

    fun subscribeFilter(topicRoot: String = LemNetworkDefaults.MQTT_TOPIC_ROOT): String {
        val root = topicRoot.trim().trimEnd('/')
        return "$root/#"
    }

    fun appTopic(
        mqttUsername: String,
        kind: AppTopicKind,
        prefix: String = LemNetworkDefaults.APP_TOPIC_PREFIX
    ): String {
        val user = mqttUsername.trim()
        require(user.isNotEmpty()) { "mqtt username required" }
        require(!user.contains('/') && !user.contains('+') && !user.contains('#')) {
            "mqtt username cannot contain topic separators"
        }
        return "${prefix.trim().trimEnd('/')}/$user/${kind.segment}"
    }

    fun sanitizeChannel(channelName: String): String {
        val trimmed = channelName.trim()
        return trimmed.ifBlank { LemNetworkDefaults.DEFAULT_CHANNEL_NAME }
            .replace("/", "_")
            .replace("+", "_")
            .replace("#", "_")
    }

    fun isMeshEnvelopeTopic(topic: String, topicRoot: String = LemNetworkDefaults.MQTT_TOPIC_ROOT): Boolean {
        val root = topicRoot.trim().trimEnd('/')
        return topic.startsWith("$root/2/e/")
    }

    fun isJsonMeshTopic(topic: String): Boolean = topic.contains("/2/json/")
}

enum class AppTopicKind(val segment: String) {
    COVERAGE("coverage"),
    TRACEROUTE("traceroute"),
    NEIGHBORS("neighbors"),
    STATUS("status")
}

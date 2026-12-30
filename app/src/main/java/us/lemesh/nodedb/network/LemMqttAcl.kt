package us.lemesh.nodedb.network

/**
 * Live broker ACL (backend owner, Dec 30 2026):
 * - pub/sub `msh/US/PA/Erie/#`
 * - publish only `lemesh/app/${username}/#` (evaluated before deny-all)
 * - subscribe `lemesh/app/#` is dashboard-only; the phone app must never subscribe there
 */
object LemMqttAcl {
    fun subscribeFilters(topicRoot: String = LemNetworkDefaults.MQTT_TOPIC_ROOT): List<String> =
        listOf(LemMqttTopics.subscribeFilter(topicRoot))

    fun isForbiddenSubscribe(filter: String): Boolean {
        val normalized = filter.trim().lowercase()
        return normalized == "lemesh/#" ||
            normalized == "lemesh/app/#" ||
            normalized.startsWith("lemesh/app/") ||
            normalized.startsWith("lemesh/")
    }

    fun canPublish(topic: String, mqttUsername: String, topicRoot: String = LemNetworkDefaults.MQTT_TOPIC_ROOT): Boolean {
        val t = topic.trim()
        val root = topicRoot.trim().trimEnd('/')
        if (t.startsWith("$root/")) return true
        val user = mqttUsername.trim()
        if (user.isEmpty()) return false
        val ownPrefix = "${LemNetworkDefaults.APP_TOPIC_PREFIX}/$user/"
        return t.startsWith(ownPrefix)
    }

    fun assertPublishAllowed(topic: String, mqttUsername: String, topicRoot: String = LemNetworkDefaults.MQTT_TOPIC_ROOT) {
        require(canPublish(topic, mqttUsername, topicRoot)) {
            "Refusing to publish outside msh topic root or this user's lemesh/app subtree"
        }
    }
}

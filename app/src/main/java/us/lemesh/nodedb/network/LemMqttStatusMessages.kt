package us.lemesh.nodedb.network

object LemMqttStatusMessages {
    fun connAck(code: Int): String = when (code) {
        1 -> "Broker refused the connection: unsupported MQTT protocol."
        2 -> "Broker refused the connection: client ID rejected."
        3 -> "Broker unavailable. Retrying…"
        4 -> "Broker refused the username or password."
        5 -> "Broker refused the connection: not authorized."
        else -> "Broker rejected the connection (CONNACK $code)."
    }

    fun subAckFailure(filter: String, code: Int = 0x80): String =
        "Subscribe to $filter was denied by the broker (SUBACK $code). Check that this login may read msh/US/PA/Erie/#."

    fun pubAckTimeout(topic: String): String =
        "Broker did not acknowledge publish to $topic (PUBACK missing). The ACL may have denied it."

    fun publishDenied(topic: String): String =
        "Publish to $topic was not authorized. App data may only go to your own lemesh/app/<username>/ topics."

    fun disconnectedAfterPublish(topic: String): String =
        "Broker closed the connection after publishing to $topic. This often means the publish was not authorized."
}

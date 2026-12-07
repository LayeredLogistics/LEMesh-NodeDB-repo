package us.lemesh.nodedb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MeshMessageDao {
    @Query(
        "SELECT * FROM mesh_messages " +
            "WHERE conversationKey = :conversationKey " +
            "ORDER BY timestampMs ASC, id ASC"
    )
    fun observeMessagesForConversation(conversationKey: String): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages ORDER BY timestampMs DESC, id DESC")
    fun observeAllMessagesDesc(): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE packetId = :packetId LIMIT 1")
    suspend fun getMessageByPacketId(packetId: Long): MeshMessageEntity?

    @Query(
        "SELECT * FROM mesh_messages " +
            "WHERE packetId = :packetId AND isOutgoing = 1 " +
            "ORDER BY id DESC LIMIT 1"
    )
    suspend fun getOutgoingByPacketId(packetId: Long): MeshMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(entity: MeshMessageEntity): Long

    @Query(
        "UPDATE mesh_messages SET isRead = 1 " +
            "WHERE conversationKey = :conversationKey AND isRead = 0"
    )
    suspend fun markConversationRead(conversationKey: String)

    @Query(
        "SELECT * FROM (" +
            "SELECT * FROM mesh_messages " +
            "WHERE conversationKey = :conversationKey AND isOutgoing = 0 AND isRead = 0 " +
            "ORDER BY timestampMs DESC, id DESC LIMIT :limit" +
            ") ORDER BY timestampMs ASC, id ASC"
    )
    suspend fun getUnreadIncomingForConversation(
        conversationKey: String,
        limit: Int = 8
    ): List<MeshMessageEntity>

    @Query(
        "SELECT * FROM mesh_messages " +
            "WHERE isOutgoing = 0 AND isRead = 0 " +
            "ORDER BY timestampMs ASC, id ASC"
    )
    suspend fun getAllUnreadIncomingMessages(): List<MeshMessageEntity>

    @Query(
        "UPDATE mesh_messages " +
            "SET deliveryStatus = :deliveryStatus, " +
            "routingError = :routingError, " +
            "rxSnr = COALESCE(:rxSnr, rxSnr), " +
            "rxRssi = COALESCE(:rxRssi, rxRssi), " +
            "hopsUsed = COALESCE(:hopsUsed, hopsUsed) " +
            "WHERE packetId = :packetId AND isOutgoing = 1"
    )
    suspend fun updateDeliveryReceipt(
        packetId: Long,
        deliveryStatus: String,
        routingError: String?,
        rxSnr: Float?,
        rxRssi: Int?,
        hopsUsed: Int?
    )

    @Query(
        "UPDATE mesh_messages " +
            "SET deliveryStatus = 'FAILED', routingError = :routingError " +
            "WHERE packetId = :packetId AND isOutgoing = 1 AND deliveryStatus = 'SENDING'"
    )
    suspend fun failSendingMessageIfPending(
        packetId: Long,
        routingError: String = MeshMessageEntity.ERROR_NO_ACK_TIMEOUT
    ): Int

    @Query(
        "UPDATE mesh_messages " +
            "SET deliveryStatus = 'FAILED', routingError = 'NO_ACK_TIMEOUT' " +
            "WHERE isOutgoing = 1 AND deliveryStatus = 'SENDING' AND timestampMs <= :cutoffTimestampMs"
    )
    suspend fun failTimedOutSendingMessages(cutoffTimestampMs: Long): Int

    @Query("DELETE FROM mesh_messages WHERE conversationKey = :conversationKey")
    suspend fun clearConversation(conversationKey: String)

    @Query("DELETE FROM mesh_messages")
    suspend fun clearAllMessages()
}

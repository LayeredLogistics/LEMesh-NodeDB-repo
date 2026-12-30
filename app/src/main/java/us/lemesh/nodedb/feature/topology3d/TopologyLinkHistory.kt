package us.lemesh.nodedb.feature.topology3d

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(
    tableName = "topology_link_observations",
    indices = [Index(value = ["fromNodeNum", "toNodeNum", "observedAtMs"])]
)
data class TopologyLinkObservationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fromNodeNum: Int,
    val toNodeNum: Int,
    val snrDb: Float,
    val source: String,
    val observedAtMs: Long
)

@Dao
interface TopologyLinkObservationDao {
    @Insert
    suspend fun insert(row: TopologyLinkObservationEntity)

    @Query("SELECT * FROM topology_link_observations WHERE observedAtMs >= :sinceMs ORDER BY observedAtMs DESC LIMIT :limit")
    suspend fun recent(sinceMs: Long, limit: Int = 2000): List<TopologyLinkObservationEntity>

    @Query("DELETE FROM topology_link_observations WHERE observedAtMs < :cutoffMs")
    suspend fun pruneOlderThan(cutoffMs: Long)

    @Query("SELECT COUNT(*) FROM topology_link_observations")
    suspend fun count(): Int
}

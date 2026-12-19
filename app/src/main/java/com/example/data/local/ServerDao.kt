package com.example.data.local

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerDao {

    @RawQuery(observedEntities = [ServerEntity::class])
    fun pagingServers(query: SupportSQLiteQuery): PagingSource<Int, ServerEntity>

    @Query("SELECT * FROM servers ORDER BY score DESC, CASE WHEN pingMs > 0 THEN pingMs ELSE 999999 END ASC")
    suspend fun getAllServersOnce(): List<ServerEntity>

    @Query("SELECT * FROM servers WHERE id = :id LIMIT 1")
    suspend fun getServerById(id: Long): ServerEntity?

    @Query("SELECT * FROM servers WHERE id = :id LIMIT 1")
    fun observeServerById(id: Long): Flow<ServerEntity?>

    @Query(
        """
        SELECT * FROM servers
        WHERE (:excludeId IS NULL OR id != :excludeId)
        AND (:preferredProtocol IS NULL OR protocol = :preferredProtocol)
        ORDER BY
            CASE WHEN pingMs > 0 AND failCount < 3 THEN 0 ELSE 1 END ASC,
            score DESC,
            CASE WHEN pingMs > 0 THEN pingMs ELSE 999999 END ASC
        LIMIT 1
        """
    )
    suspend fun getBestServer(excludeId: Long? = null, preferredProtocol: String? = null): ServerEntity?

    @Query("SELECT COUNT(*) FROM servers")
    fun observeServerCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM servers WHERE pingMs > 0 AND pingMs < 150")
    fun observeFastServerCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM servers")
    suspend fun getServerCountOnce(): Int

    @Query("SELECT COUNT(*) FROM servers WHERE lastTestedAt > 0")
    suspend fun getTestedServerCountOnce(): Int

    @Query("SELECT COUNT(*) FROM servers WHERE pingMs > 0 AND failCount < 3")
    suspend fun getReachableServerCountOnce(): Int

    @Query("SELECT COUNT(*) FROM servers WHERE failCount >= 3")
    suspend fun getDeadServerCountOnce(): Int

    @Query("SELECT AVG(pingMs) FROM servers WHERE pingMs > 0 AND failCount < 3")
    suspend fun getAveragePingOnce(): Double?

    @Query("SELECT MIN(pingMs) FROM servers WHERE pingMs > 0 AND failCount < 3")
    suspend fun getMinPingOnce(): Int?

    @Query("SELECT DISTINCT countryCode FROM servers WHERE countryCode != '' ORDER BY countryCode ASC")
    fun observeCountries(): Flow<List<String>>

    @Query("SELECT DISTINCT protocol FROM servers WHERE protocol != '' ORDER BY protocol ASC")
    fun observeProtocols(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(server: ServerEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(servers: List<ServerEntity>): List<Long>

    @Query("UPDATE servers SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query(
        """
        UPDATE servers SET
            pingMs = :pingMs,
            jitterMs = :jitterMs,
            packetLossPercent = :packetLossPercent,
            downloadMbps = :downloadMbps,
            uploadMbps = :uploadMbps,
            stabilityScore = :stabilityScore,
            score = :score,
            lastTestedAt = :testedAt,
            failCount = :failCount
        WHERE id = :id
        """
    )
    suspend fun updateTestMetrics(
        id: Long,
        pingMs: Int,
        jitterMs: Int,
        packetLossPercent: Int,
        downloadMbps: Float,
        uploadMbps: Float,
        stabilityScore: Float,
        score: Float,
        testedAt: Long,
        failCount: Int
    )

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM servers WHERE subscriptionId = :subId AND isFavorite = 0")
    suspend fun deleteBySubscription(subId: Long)

    @Query("DELETE FROM servers WHERE failCount >= 3 AND isFavorite = 0")
    suspend fun deleteDeadServers(): Int

    @Query(
        """
        DELETE FROM servers
        WHERE isFavorite = 0
        AND id NOT IN (
            SELECT MIN(id) FROM servers GROUP BY host, port, protocol
        )
        """
    )
    suspend fun deleteDuplicateEndpoints(): Int

    @Query("SELECT COUNT(*) FROM servers WHERE subscriptionId = :subId")
    suspend fun countBySubscription(subId: Long): Int
}

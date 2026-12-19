package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SubscriptionDao {

    @Query("SELECT * FROM subscriptions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE isEnabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabledOnce(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SubscriptionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(subscription: SubscriptionEntity): Long

    @Query("UPDATE subscriptions SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query(
        """
        UPDATE subscriptions
        SET name = :name, url = :url
        WHERE id = :id
        """
    )
    suspend fun updateInfo(id: Long, name: String, url: String)

    @Query(
        """
        UPDATE subscriptions
        SET serverCount = :count,
            lastUpdatedAt = :updatedAt,
            lastStatus = :status,
            lastError = :error
        WHERE id = :id
        """
    )
    suspend fun updateSyncResult(
        id: Long,
        count: Int,
        updatedAt: Long,
        status: String,
        error: String?
    )

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

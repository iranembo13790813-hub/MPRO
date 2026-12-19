package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "subscriptions",
    indices = [Index(value = ["url"], unique = true)]
)
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    val isEnabled: Boolean = true,
    val serverCount: Int = 0,
    val lastUpdatedAt: Long = 0L,
    val lastStatus: String = "هنوز همگام‌سازی نشده",
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "servers",
    indices = [
        Index(value = ["endpointHash"], unique = true),
        Index(value = ["countryCode"]),
        Index(value = ["protocol"]),
        Index(value = ["pingMs"]),
        Index(value = ["score"]),
        Index(value = ["isFavorite"]),
        Index(value = ["subscriptionId"])
    ]
)
data class ServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val rawUri: String,
    val endpointHash: String,
    val countryCode: String = "UN",
    val countryNameFa: String = "نامشخص",
    val transport: String = "tcp",
    val security: String = "none",
    val sni: String = "",
    val pathOrService: String = "",
    val pingMs: Int = -1,
    val jitterMs: Int = -1,
    val packetLossPercent: Int = 0,
    val downloadMbps: Float = 0f,
    val uploadMbps: Float = 0f,
    val stabilityScore: Float = 0f,
    val score: Float = 0f,
    val lastTestedAt: Long = 0L,
    val failCount: Int = 0,
    val isFavorite: Boolean = false,
    val subscriptionId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

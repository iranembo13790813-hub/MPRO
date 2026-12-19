package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudServer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val protocol: String = "",
    val host: String = "",
    val port: Long = 443L,
    val rawUri: String = "",
    val countryCode: String = "UN",
    val countryNameFa: String = "",
    val favorite: Boolean = false,
    val pingMs: Long = -1L,
    val score: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudSubscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val url: String = "",
    val enabled: Boolean = true,
    val serverCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val themeMode: String = "DARK",
    val dnsProvider: String = "CLOUDFLARE_DOH",
    val customDnsUrl: String = "https://1.1.1.1/dns-query",
    val preferredProtocol: String = "",
    val killSwitch: Boolean = true,
    val blockIpv6Leak: Boolean = true,
    val autoFailover: Boolean = true,
    val fragmentEnabled: Boolean = true,
    val fragmentLength: String = "100-200",
    val testConcurrency: Long = 80L,
    val testTimeoutMs: Long = 4000L,
    val testUrl: String = "https://www.gstatic.com/generate_204",
    val autoUpdateHours: Long = 6L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CloudSyncSummary(
    val uploadedServers: Int,
    val uploadedSubscriptions: Int,
    val uploadedPreferences: Boolean
)

data class CloudRestoreBundle(
    val servers: List<CloudServer>,
    val subscriptions: List<CloudSubscription>,
    val preferences: CloudPreferences?
)

package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.ServerEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.model.AppSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: error("User must be signed in with Google before accessing cloud sync.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    fun observeServers(userId: String): Flow<List<CloudServer>> =
        db.collection("users").document(userId).collection("servers")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudServer::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    fun observeSubscriptions(userId: String): Flow<List<CloudSubscription>> =
        db.collection("users").document(userId).collection("subscriptions")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudSubscription::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    fun observePreferences(userId: String): Flow<CloudPreferences?> =
        db.collection("users").document(userId)
            .collection("settings").document(PREFERENCES_DOC_ID)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(
                    CloudPreferences::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    suspend fun syncToCloud(
        userId: String,
        servers: List<ServerEntity>,
        subscriptions: List<SubscriptionEntity>,
        settings: AppSettings
    ): Result<CloudSyncSummary> = try {
        val uid = requireUserId(userId)
        val userDoc = db.collection("users").document(uid)

        // Prioritize favorites and top fastest reachable IPs (capped to 40 docs per sync for speed)
        val candidates = (servers.filter { it.isFavorite } +
            servers.filter { !it.isFavorite && it.pingMs > 0 }.sortedBy { it.pingMs })
            .distinctBy { it.endpointHash }
            .take(MAX_SYNC_SERVERS)

        var uploadedServers = 0
        for (server in candidates) {
            val docId = sanitizeDocId(server.endpointHash.ifBlank { "${server.host}_${server.port}_${server.protocol}" })
            val ref = userDoc.collection("servers").document(docId)
            val exists = ref.get().await().exists()
            val payload = serverPayload(uid, server, includeImmutable = !exists)
            if (exists) {
                ref.update(payload).await()
            } else {
                ref.set(payload).await()
            }
            uploadedServers++
        }

        var uploadedSubs = 0
        for (sub in subscriptions.take(MAX_SYNC_SUBSCRIPTIONS)) {
            val url = sub.url.trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue
            val docId = sha256Hex(url).take(64)
            val ref = userDoc.collection("subscriptions").document(docId)
            val exists = ref.get().await().exists()
            val payload = subscriptionPayload(uid, sub, includeImmutable = !exists)
            if (exists) {
                ref.update(payload).await()
            } else {
                ref.set(payload).await()
            }
            uploadedSubs++
        }

        val prefsRef = userDoc.collection("settings").document(PREFERENCES_DOC_ID)
        val prefsExist = prefsRef.get().await().exists()
        val prefsPayload = preferencesPayload(uid, settings, includeImmutable = !prefsExist)
        if (prefsExist) {
            prefsRef.update(prefsPayload).await()
        } else {
            prefsRef.set(prefsPayload).await()
        }

        Result.success(
            CloudSyncSummary(
                uploadedServers = uploadedServers,
                uploadedSubscriptions = uploadedSubs,
                uploadedPreferences = true
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId")
        Result.failure(e)
    }

    suspend fun restoreFromCloud(userId: String): Result<CloudRestoreBundle> = try {
        val uid = requireUserId(userId)
        val userDoc = db.collection("users").document(uid)

        val servers = userDoc.collection("servers").get().await()
            .toObjects(CloudServer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val subscriptions = userDoc.collection("subscriptions").get().await()
            .toObjects(CloudSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val prefs = userDoc.collection("settings").document(PREFERENCES_DOC_ID).get().await()
            .toObject(CloudPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

        Result.success(CloudRestoreBundle(servers, subscriptions, prefs))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "users/$userId")
        Result.failure(e)
    }

    private fun serverPayload(
        userId: String,
        server: ServerEntity,
        includeImmutable: Boolean
    ): Map<String, Any> {
        val map = mutableMapOf<String, Any?>(
            "name" to server.name.trim().ifEmpty { server.host }.take(120),
            "protocol" to server.protocol.trim().ifEmpty { "VLESS" }.take(32),
            "host" to server.host.trim().ifEmpty { "unknown" }.take(255),
            "port" to server.port.coerceIn(1, 65535).toLong(),
            "rawUri" to server.rawUri.trim().ifEmpty { "${server.host}:${server.port}" }.take(4096),
            "countryCode" to server.countryCode.trim().ifEmpty { "UN" }.padEnd(2, 'X').take(4),
            "countryNameFa" to server.countryNameFa.trim().take(80),
            "favorite" to server.isFavorite,
            "pingMs" to server.pingMs.coerceIn(-1, 60000).toLong(),
            "score" to server.score.toDouble().coerceIn(0.0, 1000.0),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeImmutable) {
            map["userId"] = userId
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map.filterValues { it != null }.mapValues { it.value!! }
    }

    private fun subscriptionPayload(
        userId: String,
        sub: SubscriptionEntity,
        includeImmutable: Boolean
    ): Map<String, Any> {
        val url = sub.url.trim().take(1024)
        val map = mutableMapOf<String, Any?>(
            "name" to sub.name.trim().ifEmpty { "Subscription" }.take(120),
            "url" to url,
            "enabled" to sub.isEnabled,
            "serverCount" to sub.serverCount.coerceIn(0, 100000).toLong(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeImmutable) {
            map["userId"] = userId
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map.filterValues { it != null }.mapValues { it.value!! }
    }

    private fun preferencesPayload(
        userId: String,
        settings: AppSettings,
        includeImmutable: Boolean
    ): Map<String, Any> {
        val map = mutableMapOf<String, Any?>(
            "themeMode" to settings.themeMode.name,
            "dnsProvider" to settings.dnsProvider.name,
            "customDnsUrl" to settings.customDnsUrl.trim().take(512),
            "preferredProtocol" to (settings.preferredProtocol?.name ?: "").take(32),
            "killSwitch" to settings.killSwitch,
            "blockIpv6Leak" to settings.blockIpv6Leak,
            "autoFailover" to settings.autoFailover,
            "fragmentEnabled" to settings.fragmentEnabled,
            "fragmentLength" to settings.fragmentLength.trim().take(32),
            "testConcurrency" to settings.testConcurrency.coerceIn(50, 200).toLong(),
            "testTimeoutMs" to settings.testTimeoutMs.coerceIn(1500, 10000).toLong(),
            "testUrl" to settings.testUrl.trim().ifEmpty { "https://www.gstatic.com/generate_204" }.take(512),
            "autoUpdateHours" to settings.autoUpdateHours.coerceIn(0, 72).toLong(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeImmutable) {
            map["userId"] = userId
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map.filterValues { it != null }.mapValues { it.value!! }
    }

    companion object {
        const val PREFERENCES_DOC_ID = "preferences"
        private const val MAX_SYNC_SERVERS = 40
        private const val MAX_SYNC_SUBSCRIPTIONS = 30

        fun sanitizeDocId(raw: String): String {
            val cleaned = raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128)
            return if (cleaned.isNotBlank()) cleaned else sha256Hex(raw).take(64)
        }

        fun sha256Hex(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}

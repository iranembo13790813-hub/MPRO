package com.example.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.sqlite.db.SimpleSQLiteQuery
import com.example.data.local.ServerDao
import com.example.data.local.ServerEntity
import com.example.data.local.SubscriptionDao
import com.example.data.local.SubscriptionEntity
import com.example.data.model.DelayTestResult
import com.example.data.model.ServerFilter
import com.example.data.model.ServerSortOrder
import com.example.data.parser.IpPoolManager
import com.example.data.parser.IpPoolProvider
import com.example.data.parser.ServerUriParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ImportResult(
    val parsedCount: Int,
    val insertedCount: Int,
    val error: String? = null
)

data class CleanupResult(
    val deadRemoved: Int,
    val duplicatesRemoved: Int
)

class ServerRepository(
    private val serverDao: ServerDao,
    private val subscriptionDao: SubscriptionDao,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    fun observePagedServers(filter: ServerFilter): Flow<PagingData<ServerEntity>> {
        return Pager(
            config = PagingConfig(
                pageSize = 60,
                prefetchDistance = 20,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                serverDao.pagingServers(buildFilterQuery(filter))
            }
        ).flow
    }

    fun observeServerCount(): Flow<Int> = serverDao.observeServerCount()
    fun observeFastServerCount(): Flow<Int> = serverDao.observeFastServerCount()
    fun observeCountries(): Flow<List<String>> = serverDao.observeCountries()
    fun observeProtocols(): Flow<List<String>> = serverDao.observeProtocols()
    fun observeServerById(id: Long): Flow<ServerEntity?> = serverDao.observeServerById(id)
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>> = subscriptionDao.observeAll()

    suspend fun getAllServersOnce(): List<ServerEntity> = serverDao.getAllServersOnce()
    suspend fun getAllSubscriptionsOnce(): List<SubscriptionEntity> = subscriptionDao.getAllOnce()
    suspend fun getServerById(id: Long): ServerEntity? = serverDao.getServerById(id)

    suspend fun getBestServer(excludeId: Long? = null, preferredProtocol: String? = null): ServerEntity? {
        return serverDao.getBestServer(excludeId, preferredProtocol)
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) = serverDao.setFavorite(id, favorite)
    suspend fun deleteServer(id: Long) = serverDao.deleteById(id)

    suspend fun insertServersFromCloud(servers: List<ServerEntity>): Int = withContext(Dispatchers.IO) {
        if (servers.isEmpty()) return@withContext 0
        val inserted = serverDao.insertAllIgnore(servers)
        inserted.count { it > 0L }
    }

    suspend fun upsertSubscriptionFromCloud(name: String, url: String, enabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val normalizedUrl = url.trim()
            if (!normalizedUrl.startsWith("http://") && !normalizedUrl.startsWith("https://")) {
                return@withContext false
            }
            val existing = subscriptionDao.getAllOnce().firstOrNull { it.url == normalizedUrl }
            if (existing != null) {
                subscriptionDao.updateInfo(existing.id, name.ifBlank { existing.name }, normalizedUrl)
                subscriptionDao.setEnabled(existing.id, enabled)
                false
            } else {
                runCatching {
                    subscriptionDao.insert(
                        SubscriptionEntity(
                            name = name.trim().ifEmpty { normalizedUrl.substringAfter("://").substringBefore("/") },
                            url = normalizedUrl,
                            isEnabled = enabled
                        )
                    )
                }.isSuccess
            }
        }

    suspend fun getServerCountOnce(): Int = serverDao.getServerCountOnce()
    suspend fun getTestedServerCountOnce(): Int = serverDao.getTestedServerCountOnce()
    suspend fun getReachableServerCountOnce(): Int = serverDao.getReachableServerCountOnce()
    suspend fun getDeadServerCountOnce(): Int = serverDao.getDeadServerCountOnce()
    suspend fun getAveragePingOnce(): Double? = serverDao.getAveragePingOnce()
    suspend fun getMinPingOnce(): Int? = serverDao.getMinPingOnce()

    suspend fun importFromText(rawText: String, subscriptionId: Long? = null): ImportResult =
        withContext(Dispatchers.IO) {
            val parsed = ServerUriParser.parseBulkContent(rawText, subscriptionId)
                .ifEmpty { IpPoolManager.parseRawIpsOrCidrs(rawText) }
            if (parsed.isEmpty()) {
                return@withContext ImportResult(0, 0, "هیچ سرور، IP یا CIDR معتبری یافت نشد")
            }
            val insertedIds = serverDao.insertAllIgnore(parsed)
            val inserted = insertedIds.count { it > 0L }
            ImportResult(parsed.size, inserted)
        }

    suspend fun generateAndInsertIpPool(
        provider: com.example.data.parser.IpPoolProvider = com.example.data.parser.IpPoolProvider.ALL,
        count: Int = 200,
        port: Int = 443,
        protocolLabel: String = "VLESS",
        sni: String = ""
    ): ImportResult = withContext(Dispatchers.IO) {
        val generated = IpPoolManager.generateCandidates(
            provider = provider,
            count = count,
            port = port,
            protocolLabel = protocolLabel,
            sni = sni
        )
        val insertedIds = serverDao.insertAllIgnore(generated)
        val inserted = insertedIds.count { it > 0L }
        ImportResult(generated.size, inserted)
    }

    suspend fun insertValidatedIpBatch(
        cidrsOrIps: List<String>,
        targetCount: Int = 80,
        port: Int = 443,
        protocolLabel: String = "VLESS",
        labelPrefix: String = "AI تأییدشده"
    ): Pair<ImportResult, Int> = withContext(Dispatchers.IO) {
        val batch = IpPoolManager.generateValidatedFromCidrs(
            cidrsOrIps = cidrsOrIps,
            targetCount = targetCount,
            port = port,
            protocolLabel = protocolLabel,
            labelPrefix = labelPrefix
        )
        if (batch.entities.isEmpty()) {
            return@withContext ImportResult(0, 0, "هیچ IP عمومی معتبری از رنج‌های پیشنهادی تأیید نشد.") to batch.rejectedCount
        }
        val insertedIds = serverDao.insertAllIgnore(batch.entities)
        val inserted = insertedIds.count { it > 0L }
        ImportResult(batch.entities.size, inserted) to batch.rejectedCount
    }

    suspend fun ensureInitialIpPool(): Int = withContext(Dispatchers.IO) {
        if (serverDao.getServerCountOnce() == 0) {
            generateAndInsertIpPool(
                provider = com.example.data.parser.IpPoolProvider.ALL,
                count = 180,
                port = 443
            ).insertedCount
        } else 0
    }

    suspend fun saveTestResult(result: DelayTestResult, existingFailCount: Int) {
        val nextFailCount = if (result.isReachable) 0 else existingFailCount + 1
        serverDao.updateTestMetrics(
            id = result.serverId,
            pingMs = result.avgPingMs,
            jitterMs = result.jitterMs,
            packetLossPercent = result.packetLossPercent,
            downloadMbps = result.downloadMbps,
            uploadMbps = result.uploadMbps,
            stabilityScore = result.stabilityScore,
            score = result.compositeScore,
            testedAt = System.currentTimeMillis(),
            failCount = nextFailCount
        )
    }

    suspend fun addSubscription(name: String, url: String): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalizedUrl = url.trim()
                require(normalizedUrl.startsWith("http://") || normalizedUrl.startsWith("https://")) {
                    "آدرس اشتراک باید با http:// یا https:// شروع شود"
                }
                val entity = SubscriptionEntity(
                    name = name.trim().ifEmpty { normalizedUrl.substringAfter("://").substringBefore("/") },
                    url = normalizedUrl
                )
                subscriptionDao.insert(entity)
            }
        }

    suspend fun toggleSubscription(id: Long, enabled: Boolean) =
        subscriptionDao.setEnabled(id, enabled)

    suspend fun deleteSubscription(id: Long) {
        serverDao.deleteBySubscription(id)
        subscriptionDao.deleteById(id)
    }

    suspend fun syncSubscription(subscription: SubscriptionEntity): ImportResult =
        withContext(Dispatchers.IO) {
            val body = fetchWithBackoff(subscription.url)
                .getOrElse { ex ->
                    val message = ex.localizedMessage ?: "خطا در دریافت اشتراک"
                    subscriptionDao.updateSyncResult(
                        id = subscription.id,
                        count = subscription.serverCount,
                        updatedAt = System.currentTimeMillis(),
                        status = "خطا در به‌روزرسانی",
                        error = message
                    )
                    return@withContext ImportResult(0, 0, message)
                }

            val parsed = ServerUriParser.parseBulkContent(body, subscription.id)
            if (parsed.isNotEmpty()) {
                serverDao.insertAllIgnore(parsed)
            }
            val totalForSub = serverDao.countBySubscription(subscription.id)
            val statusText = if (parsed.isEmpty()) {
                "پاسخ بدون سرور معتبر"
            } else {
                "${parsed.size} سرور دریافت شد"
            }
            subscriptionDao.updateSyncResult(
                id = subscription.id,
                count = totalForSub,
                updatedAt = System.currentTimeMillis(),
                status = statusText,
                error = null
            )
            ImportResult(parsed.size, parsed.size)
        }

    suspend fun syncAllEnabledSubscriptions(): Int = withContext(Dispatchers.IO) {
        val subs = subscriptionDao.getEnabledOnce()
        var totalParsed = 0
        for (sub in subs) {
            totalParsed += syncSubscription(sub).parsedCount
        }
        totalParsed
    }

    suspend fun cleanupDeadAndDuplicates(): CleanupResult = withContext(Dispatchers.IO) {
        val dead = serverDao.deleteDeadServers()
        val duplicates = serverDao.deleteDuplicateEndpoints()
        CleanupResult(dead, duplicates)
    }

    private suspend fun fetchWithBackoff(url: String, maxAttempts: Int = 3): Result<String> {
        var lastError: Throwable? = null
        var backoffMs = 600L
        repeat(maxAttempts) { attempt ->
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "RahaVPN/1.0 (sing-box; clash)")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("کد خطای سرور: ${response.code}")
                    }
                    val text = response.body?.string().orEmpty()
                    return Result.success(text)
                }
            } catch (ex: Exception) {
                lastError = ex
                if (attempt < maxAttempts - 1) {
                    delay(backoffMs)
                    backoffMs *= 2
                }
            }
        }
        return Result.failure(lastError ?: IOException("خطای نامشخص شبکه"))
    }

    private fun buildFilterQuery(filter: ServerFilter): SimpleSQLiteQuery {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<Any>()

        if (filter.query.isNotBlank()) {
            val like = "%${filter.query.trim()}%"
            clauses.add("(name LIKE ? OR host LIKE ? OR protocol LIKE ? OR countryNameFa LIKE ? OR countryCode LIKE ?)")
            repeat(5) { args.add(like) }
        }
        if (filter.favoritesOnly) {
            clauses.add("isFavorite = 1")
        }
        if (filter.fastOnly) {
            clauses.add("pingMs > 0 AND pingMs < 150")
        }
        if (!filter.countryCode.isNullOrBlank()) {
            clauses.add("countryCode = ?")
            args.add(filter.countryCode)
        }
        if (!filter.protocol.isNullOrBlank()) {
            clauses.add("protocol = ?")
            args.add(filter.protocol)
        }

        val whereSql = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
        val orderSql = when (filter.sortOrder) {
            ServerSortOrder.SCORE -> "ORDER BY score DESC, CASE WHEN pingMs > 0 THEN pingMs ELSE 999999 END ASC"
            ServerSortOrder.PING -> "ORDER BY CASE WHEN pingMs > 0 THEN pingMs ELSE 999999 END ASC, score DESC"
            ServerSortOrder.SPEED -> "ORDER BY downloadMbps DESC, score DESC"
        }

        val sql = "SELECT * FROM servers $whereSql $orderSql"
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }
    }
}

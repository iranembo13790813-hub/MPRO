package com.example.domain

import com.example.data.local.ServerEntity
import com.example.data.model.DelayTestResult
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin scoring and server selection logic for Real Delay tests,
 * packet loss, jitter/stability, and speed metrics.
 */
object ServerScorer {

    fun evaluateSamples(
        serverId: Long,
        samplePingsMs: List<Int>,
        totalAttempts: Int,
        downloadMbps: Float = 0f,
        uploadMbps: Float = 0f
    ): DelayTestResult {
        val safeAttempts = max(1, totalAttempts)
        val valid = samplePingsMs.filter { it > 0 }
        if (valid.isEmpty()) {
            return DelayTestResult(
                serverId = serverId,
                avgPingMs = -1,
                minPingMs = -1,
                maxPingMs = -1,
                jitterMs = -1,
                packetLossPercent = 100,
                downloadMbps = 0f,
                uploadMbps = 0f,
                stabilityScore = 0f,
                compositeScore = 0f,
                isReachable = false
            )
        }

        val minPing = valid.minOrNull() ?: 0
        val maxPing = valid.maxOrNull() ?: 0
        val avgPing = valid.average().toInt()

        val jitter = if (valid.size >= 2) {
            valid.zipWithNext { a, b -> abs(a - b) }.average().toInt()
        } else {
            0
        }

        val lossPercent = (((safeAttempts - valid.size).toFloat() / safeAttempts) * 100f)
            .toInt()
            .coerceIn(0, 100)

        // Stability 0..100: penalize packet loss heavily and jitter moderately
        val stabilityScore = (100f - (lossPercent * 0.7f) - min(30f, jitter * 0.25f))
            .coerceIn(0f, 100f)

        // Latency 0..100: <40ms ~ 96-100, 150ms ~ 70, 500ms ~ 25, >1500ms ~ 0
        val latencyScore = (100f - (avgPing / 12f)).coerceIn(0f, 100f)

        // Speed 0..100: optional boost when bandwidth probe ran
        val speedScore = if (downloadMbps > 0f || uploadMbps > 0f) {
            min(100f, downloadMbps * 2.2f + uploadMbps * 1.1f)
        } else {
            latencyScore * 0.8f
        }

        // Composite score: 45% latency + 35% stability + 20% speed
        val compositeScore = (latencyScore * 0.45f + stabilityScore * 0.35f + speedScore * 0.20f)
            .coerceIn(0f, 100f)

        return DelayTestResult(
            serverId = serverId,
            avgPingMs = avgPing,
            minPingMs = minPing,
            maxPingMs = maxPing,
            jitterMs = jitter,
            packetLossPercent = lossPercent,
            downloadMbps = downloadMbps,
            uploadMbps = uploadMbps,
            stabilityScore = stabilityScore,
            compositeScore = compositeScore,
            isReachable = true
        )
    }

    fun selectBestServer(
        candidates: List<ServerEntity>,
        excludeId: Long? = null,
        preferredProtocol: String? = null
    ): ServerEntity? {
        val filtered = candidates.filter { it.id != excludeId }
        if (filtered.isEmpty()) return null

        val protocolFiltered = if (!preferredProtocol.isNullOrBlank()) {
            filtered.filter { it.protocol.equals(preferredProtocol, ignoreCase = true) }
                .ifEmpty { filtered }
        } else {
            filtered
        }

        return protocolFiltered.maxWithOrNull(
            compareBy<ServerEntity> { it.pingMs > 0 && it.failCount < 3 }
                .thenBy { it.score }
                .thenByDescending { if (it.pingMs > 0) it.pingMs else Int.MAX_VALUE }
                .thenBy { it.isFavorite }
        )
    }

    enum class PingTier { EXCELLENT, MODERATE, POOR, UNTESTED }

    fun pingTier(pingMs: Int): PingTier = when {
        pingMs <= 0 -> PingTier.UNTESTED
        pingMs < 150 -> PingTier.EXCELLENT
        pingMs <= 400 -> PingTier.MODERATE
        else -> PingTier.POOR
    }
}

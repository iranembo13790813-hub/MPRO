package com.example.ai

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.parser.IpPoolManager
import com.example.data.parser.IpPoolProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import kotlin.math.roundToInt

private val Context.learningDataStore: DataStore<Preferences> by preferencesDataStore(name = "raha_ai_learning")

data class ProviderLearningStat(
    val providerName: String,
    val displayNameFa: String,
    val totalTests: Int = 0,
    val reachableCount: Int = 0,
    val emaPingMs: Double = 0.0,
    val bestPingMs: Int = -1
) {
    val successRatePercent: Int
        get() = if (totalTests <= 0) 0 else ((reachableCount.toDouble() / totalTests) * 100.0).roundToInt()

    val learnedScore: Double
        get() {
            if (totalTests == 0) return 40.0
            val reliability = (reachableCount.toDouble() / totalTests) * 65.0
            val speed = if (emaPingMs > 0.0) {
                (35.0 * (1.0 - (emaPingMs / 800.0).coerceIn(0.0, 1.0)))
            } else 0.0
            return (reliability + speed).coerceIn(0.0, 100.0)
        }
}

data class NetworkLearningSummary(
    val trainingSamples: Int = 0,
    val appliedFixesCount: Int = 0,
    val providerStats: List<ProviderLearningStat> = emptyList(),
    val lastTrainedAtMs: Long = 0L
) {
    val bestProvider: ProviderLearningStat?
        get() = providerStats.filter { it.totalTests > 0 }.maxByOrNull { it.learnedScore }

    fun toPromptContext(): String = buildString {
        append("trainingSamples=$trainingSamples, appliedFixes=$appliedFixesCount")
        val ranked = providerStats.filter { it.totalTests > 0 }.sortedByDescending { it.learnedScore }
        if (ranked.isNotEmpty()) {
            append(", providerStats=[")
            append(
                ranked.joinToString("; ") {
                    "${it.providerName}:ok=${it.successRatePercent}%,emaPing=${it.emaPingMs.roundToInt()}ms,best=${it.bestPingMs}ms,n=${it.totalTests}"
                }
            )
            append("]")
        }
    }
}

/**
 * On-device adaptive feedback store ("training memory") that tracks aggregated per-CDN/provider
 * Real Delay outcomes (zero browsing or traffic data) so both offline & cloud AI models improve
 * IP selection, CIDR generation, and parameter tuning for the user's actual ISP.
 */
class NetworkLearningStore(private val context: Context) {

    private object Keys {
        val STATS_JSON = stringPreferencesKey("provider_stats_json")
        val TRAINING_SAMPLES = intPreferencesKey("training_samples")
        val APPLIED_FIXES = intPreferencesKey("applied_fixes")
        val LAST_TRAINED_AT = longPreferencesKey("last_trained_at")
    }

    private val trackableProviders = listOf(
        IpPoolProvider.CLOUDFLARE,
        IpPoolProvider.GCORE,
        IpPoolProvider.FASTLY,
        IpPoolProvider.CLOUDFRONT,
        IpPoolProvider.ANYCAST_DNS
    )

    val summaryFlow: Flow<NetworkLearningSummary> = context.learningDataStore.data.map { prefs ->
        val raw = prefs[Keys.STATS_JSON].orEmpty()
        val parsed = parseStats(raw)
        NetworkLearningSummary(
            trainingSamples = prefs[Keys.TRAINING_SAMPLES] ?: 0,
            appliedFixesCount = prefs[Keys.APPLIED_FIXES] ?: 0,
            providerStats = parsed,
            lastTrainedAtMs = prefs[Keys.LAST_TRAINED_AT] ?: 0L
        )
    }

    suspend fun currentSummary(): NetworkLearningSummary = summaryFlow.first()

    suspend fun recordTestOutcome(host: String, reachable: Boolean, pingMs: Int) {
        val provider = IpPoolManager.matchProvider(host) ?: return
        context.learningDataStore.edit { prefs ->
            val currentMap = parseStatsMap(prefs[Keys.STATS_JSON].orEmpty())
            val prev = currentMap[provider.name] ?: ProviderLearningStat(
                providerName = provider.name,
                displayNameFa = provider.displayNameFa
            )
            val nextTotal = prev.totalTests + 1
            val nextReachable = prev.reachableCount + if (reachable) 1 else 0
            val nextEma = when {
                !reachable || pingMs <= 0 -> prev.emaPingMs
                prev.emaPingMs <= 0.0 -> pingMs.toDouble()
                else -> prev.emaPingMs * 0.72 + pingMs * 0.28
            }
            val nextBest = when {
                !reachable || pingMs <= 0 -> prev.bestPingMs
                prev.bestPingMs <= 0 -> pingMs
                else -> minOf(prev.bestPingMs, pingMs)
            }
            currentMap[provider.name] = prev.copy(
                totalTests = nextTotal,
                reachableCount = nextReachable,
                emaPingMs = nextEma,
                bestPingMs = nextBest
            )
            prefs[Keys.STATS_JSON] = encodeStatsMap(currentMap)
            prefs[Keys.TRAINING_SAMPLES] = (prefs[Keys.TRAINING_SAMPLES] ?: 0) + 1
            prefs[Keys.LAST_TRAINED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun recordFixApplied() {
        context.learningDataStore.edit { prefs ->
            prefs[Keys.APPLIED_FIXES] = (prefs[Keys.APPLIED_FIXES] ?: 0) + 1
            prefs[Keys.LAST_TRAINED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun recommendedProvider(): IpPoolProvider {
        val best = currentSummary().bestProvider ?: return IpPoolProvider.ALL
        return runCatching { IpPoolProvider.valueOf(best.providerName) }.getOrDefault(IpPoolProvider.ALL)
    }

    suspend fun resetLearning() {
        context.learningDataStore.edit { it.clear() }
    }

    private fun parseStats(rawJson: String): List<ProviderLearningStat> {
        val map = parseStatsMap(rawJson)
        return trackableProviders.map { p ->
            map[p.name] ?: ProviderLearningStat(p.name, p.displayNameFa)
        }
    }

    private fun parseStatsMap(rawJson: String): MutableMap<String, ProviderLearningStat> {
        val map = mutableMapOf<String, ProviderLearningStat>()
        if (rawJson.isBlank()) return map
        runCatching {
            val root = JSONObject(rawJson)
            trackableProviders.forEach { p ->
                val obj = root.optJSONObject(p.name) ?: return@forEach
                map[p.name] = ProviderLearningStat(
                    providerName = p.name,
                    displayNameFa = p.displayNameFa,
                    totalTests = obj.optInt("t", 0),
                    reachableCount = obj.optInt("r", 0),
                    emaPingMs = obj.optDouble("e", 0.0),
                    bestPingMs = obj.optInt("b", -1)
                )
            }
        }
        return map
    }

    private fun encodeStatsMap(map: Map<String, ProviderLearningStat>): String {
        val root = JSONObject()
        map.forEach { (key, stat) ->
            root.put(
                key,
                JSONObject().apply {
                    put("t", stat.totalTests)
                    put("r", stat.reachableCount)
                    put("e", stat.emaPingMs)
                    put("b", stat.bestPingMs)
                }
            )
        }
        return root.toString()
    }
}

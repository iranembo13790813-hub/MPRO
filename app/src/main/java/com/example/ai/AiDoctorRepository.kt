package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.IOException

private const val TAG = "AiDoctorRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val SYSTEM_PROMPT_DIAGNOSTICS = """
تو دستیار مهندس شبکه و عیب‌یاب داخلی اپلیکیشن اندرویدی «رها VPN» هستی.
وظیفه تو بررسی دقیق وضعیت فنی فعلی اپ (پرمیشن‌ها، استخر IP، آمار یادگیری واقعی، پینگ، لگ، DNS، Kill Switch، Fragment، هم‌زمانی تست، باتری و هسته بومی) و پیشنهاد دقیق‌ترین اصلاحات خودکار است.
پاسخ‌ها باید کاملاً به زبان فارسی روان، دقیق، کوتاه و فنی باشند.
فقط از actionTypeهای مجاز زیر استفاده کن:
CLEANUP_DEAD_DUPLICATES, REPLENISH_IP_POOL, IMPORT_AI_VERIFIED_IPS, TEST_AND_CONNECT_FASTEST, RETRAIN_AND_OPTIMIZE, ENABLE_FRAGMENT, OPTIMIZE_DNS_CLOUDFLARE, OPTIMIZE_DNS_QUAD9, OPTIMIZE_CONCURRENCY_TIMEOUT, ENABLE_FAILOVER_AND_KILLSWITCH, RESET_PROTOCOL_TO_AUTO, REQUEST_BATTERY_EXEMPTION, REQUEST_NOTIFICATION_PERMISSION, REQUEST_VPN_PERMISSION, NONE
اگر isNativeCoreLoaded=false بود یک مورد با severity=INFO و actionType=NONE ثبت کن که یادآور شود فایل libbox.aar باید در app/libs/ اضافه شود.
اگر totalIps کمتر از 50 بود actionType=IMPORT_AI_VERIFIED_IPS پیشنهاد بده.
اگر testedIps == 0 یا reachableIps == 0 بود actionType=TEST_AND_CONNECT_FASTEST پیشنهاد بده.
اگر avgPingMs > 280 بود actionType=RETRAIN_AND_OPTIMIZE پیشنهاد بده.
اگر deadIps > 0 بود actionType=CLEANUP_DEAD_DUPLICATES پیشنهاد بده.
اگر fragmentEnabled == false بود actionType=ENABLE_FRAGMENT پیشنهاد بده.
اگر killSwitch == false یا autoFailover == false یا blockIpv6Leak == false بود actionType=ENABLE_FAILOVER_AND_KILLSWITCH پیشنهاد بده.
اگر testConcurrency < 80 یا testTimeoutMs > 6000 بود actionType=OPTIMIZE_CONCURRENCY_TIMEOUT پیشنهاد بده.
"""

private const val SYSTEM_PROMPT_IP_DISCOVERY = """
تو متخصص شبکه‌های Anycast و CDN در اپلیکیشن «رها VPN» هستی.
بر اساس آمار واقعی یادگیری شبکه کاربر (learnedTelemetry)، مجموعه‌ای از رنج‌های عمومی، مستند و معتبر IPv4 (CIDR) متعلق به CDNهای عمومی مثل Cloudflare (104.16.0.0/13, 172.64.0.0/13, 162.159.128.0/17, 188.114.96.0/20, 141.101.64.0/18), Fastly (151.101.0.0/16, 199.232.0.0/16, 146.75.0.0/16), Gcore (92.223.80.0/20, 92.223.96.0/20, 5.188.24.0/22), CloudFront (13.32.0.0/15, 13.224.0.0/14, 99.84.0.0/16) یا Anycast DNS (1.1.1.0/24, 1.0.0.0/24, 8.8.8.0/24, 9.9.9.0/24) را پیشنهاد بده.
هرگز IP خصوصی (10.x, 172.16-31.x, 192.168.x, 127.x, 100.64.x) یا رنج ساختگی نده.
خروجی را دقیقاً مطابق اسکیمای JSON برگردان و دلیل فنی انتخاب را کوتاه به فارسی بنویس.
"""

private const val SYSTEM_PROMPT_CHAT = """
تو دستیار فنی داخلی اپلیکیشن «رها VPN» هستی. به کاربر به زبان فارسی ساده، دقیق و کاربردی کمک می‌کنی تا مشکلات اتصال، دریافت و تست واقعی IP، کاهش پینگ و لگ، تنظیمات DNS/DoH/DoT، Fragment، Kill Switch، Split Tunneling، آموزش تطبیقی استخر IP و هسته sing-box/Xray را برطرف کند. پاسخ‌ها کوتاه، مرتب و بدون حاشیه باشند. هیچ اطلاعات ترافیکی یا شخصی از کاربر ذخیره نمی‌شود.
"""

class AiDoctorRepository {

    private val reportSchema = Schema.obj(
        properties = mapOf(
            "healthScore" to Schema.integer(description = "امتیاز سلامت فنی اپ بین 0 تا 100"),
            "summary" to Schema.string(description = "جمع‌بندی کوتاه فارسی از وضعیت فعلی اپ"),
            "issues" to Schema.array(
                description = "فهرست اشکالات و پیشنهادهای بهینه‌سازی فنی",
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "شناسه کوتاه انگلیسی مثل low_ip_pool"),
                        "title" to Schema.string(description = "عنوان کوتاه فارسی مشکل"),
                        "severity" to Schema.enumeration(
                            values = listOf("CRITICAL", "WARNING", "INFO"),
                            description = "شدت مشکل"
                        ),
                        "explanation" to Schema.string(description = "توضیح کوتاه فارسی علت و راه‌حل"),
                        "actionType" to Schema.enumeration(
                            values = AutoFixAction.entries.map { it.name },
                            description = "اکشن اصلاح خودکار قابل اجرا داخل اپ"
                        )
                    )
                )
            )
        )
    )

    private val ipDiscoverySchema = Schema.obj(
        properties = mapOf(
            "cidrs" to Schema.array(
                description = "فهرست ۴ تا ۱۰ رنج معتبر عمومی IPv4 CIDR برای اسکن پینگ واقعی",
                items = Schema.string()
            ),
            "port" to Schema.integer(description = "پورت پیشنهادی TLS مثل 443 یا 8443"),
            "rationale" to Schema.string(description = "توضیح کوتاه فارسی علت انتخاب این رنج‌ها")
        )
    )

    private fun reportConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = reportSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun ipConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = ipDiscoverySchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun buildModel(
        modelId: String,
        level: ThinkingLevel,
        systemText: String,
        configBuilder: (ThinkingLevel) -> com.google.firebase.ai.type.GenerationConfig
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelId,
        generationConfig = configBuilder(level),
        systemInstruction = content { text(systemText) }
    )

    // Lazy model instances matching Firebase AI Logic supported ThinkingLevels:
    // - gemini-4-hydrogen & gemini-3.8-flash: ThinkingLevel.LOW (MINIMAL throws HTTP 400)
    // - gemini-3.5-flash-lite: ThinkingLevel.MINIMAL (ultra-fast fallback & direct mode)
    private val hydrogenReport by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, SYSTEM_PROMPT_DIAGNOSTICS, ::reportConfig) }
    private val flashReport by lazy { buildModel("gemini-3.8-flash", ThinkingLevel.LOW, SYSTEM_PROMPT_DIAGNOSTICS, ::reportConfig) }
    private val flashLiteReport by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, SYSTEM_PROMPT_DIAGNOSTICS, ::reportConfig) }

    private val hydrogenIp by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, SYSTEM_PROMPT_IP_DISCOVERY, ::ipConfig) }
    private val flashIp by lazy { buildModel("gemini-3.8-flash", ThinkingLevel.LOW, SYSTEM_PROMPT_IP_DISCOVERY, ::ipConfig) }
    private val flashLiteIp by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, SYSTEM_PROMPT_IP_DISCOVERY, ::ipConfig) }

    private val hydrogenChat by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, SYSTEM_PROMPT_CHAT, ::chatConfig) }
    private val flashChat by lazy { buildModel("gemini-3.8-flash", ThinkingLevel.LOW, SYSTEM_PROMPT_CHAT, ::chatConfig) }
    private val flashLiteChat by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, SYSTEM_PROMPT_CHAT, ::chatConfig) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    fun isNetworkOfflineError(e: Exception): Boolean {
        if (e is IOException) return true
        val msg = e.message.orEmpty().lowercase()
        return "unable to resolve host" in msg ||
            "no address associated" in msg ||
            "network is unreachable" in msg ||
            "failed to connect" in msg ||
            "connection refused" in msg
    }

    private suspend fun <T> runWithFallback(
        selectedEngine: AiEngineModel,
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): Pair<T, String> {
        val primaryLabel = selectedEngine.displayNameFa
        if (selectedEngine == AiEngineModel.GEMINI_FLASH_LITE) {
            val res = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
            return res to primaryLabel
        }
        try {
            val res = withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
            return res to primaryLabel
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$primaryLabel timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to Flash-Lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "$primaryLabel hit transient error; falling back to Flash-Lite", e)
        }
        val fallbackRes = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        return fallbackRes to "${AiEngineModel.GEMINI_FLASH_LITE.displayNameFa} (Failover)"
    }

    suspend fun runDiagnostics(
        engine: AiEngineModel,
        snapshot: AppDiagnosticsSnapshot,
        learning: NetworkLearningSummary
    ): DiagnosticReport {
        if (engine.isOffline) {
            return OfflineDoctorEngine.runDiagnostics(snapshot, learning)
        }

        val primary = when (engine) {
            AiEngineModel.GEMINI_HYDROGEN -> hydrogenReport
            AiEngineModel.GEMINI_FLASH -> flashReport
            AiEngineModel.GEMINI_FLASH_LITE -> flashLiteReport
            AiEngineModel.OFFLINE_SMART_ENGINE -> return OfflineDoctorEngine.runDiagnostics(snapshot, learning)
        }

        val prompt = buildString {
            appendLine("وضعیت فنی فعلی اپلیکیشن رها VPN را بررسی کن و گزارش JSON بده:")
            appendLine(snapshot.toCompactPromptText())
        }

        val (jsonText, usedLabel) = runWithFallback(engine, primary, flashLiteReport) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("پاسخ هوش مصنوعی خالی بود. دوباره تلاش کنید.")
        }

        return parseReportJson(jsonText, usedLabel)
    }

    suspend fun discoverVerifiedIps(
        engine: AiEngineModel,
        snapshot: AppDiagnosticsSnapshot,
        learning: NetworkLearningSummary
    ): AiIpDiscoveryResult {
        if (engine.isOffline) {
            return OfflineDoctorEngine.discoverIps(learning)
        }

        val primary = when (engine) {
            AiEngineModel.GEMINI_HYDROGEN -> hydrogenIp
            AiEngineModel.GEMINI_FLASH -> flashIp
            AiEngineModel.GEMINI_FLASH_LITE -> flashLiteIp
            AiEngineModel.OFFLINE_SMART_ENGINE -> return OfflineDoctorEngine.discoverIps(learning)
        }

        val prompt = buildString {
            appendLine("بهترین رنج‌های عمومی IPv4 CIDR را برای تست پینگ واقعی روی شبکه کاربر پیشنهاد بده:")
            appendLine(snapshot.toCompactPromptText())
        }

        val (jsonText, usedLabel) = runWithFallback(engine, primary, flashLiteIp) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("پاسخ کشف IP خالی بود.")
        }

        val root = JSONObject(jsonText)
        val cidrsArr = root.optJSONArray("cidrs")
        val cidrs = buildList {
            if (cidrsArr != null) {
                for (i in 0 until cidrsArr.length()) {
                    val value = cidrsArr.optString(i).trim()
                    if (value.isNotBlank()) add(value)
                }
            }
        }
        val port = root.optInt("port", 443).coerceIn(1, 65535)
        val rationale = root.optString("rationale", "رنج‌های عمومی پیشنهادی هوش مصنوعی بر پایه آمار واقعی شبکه.")
        return AiIpDiscoveryResult(
            engineLabel = usedLabel,
            cidrs = cidrs,
            port = port,
            rationale = rationale
        )
    }

    suspend fun sendTroubleshootingMessage(
        engine: AiEngineModel,
        userMessage: String,
        snapshot: AppDiagnosticsSnapshot,
        learning: NetworkLearningSummary,
        history: List<AiChatMessage>,
        onPartial: (String) -> Unit
    ): Pair<String, String> {
        if (engine.isOffline) {
            val reply = OfflineDoctorEngine.answerQuestion(userMessage, snapshot, learning)
            onPartial(reply)
            return reply to AiEngineModel.OFFLINE_SMART_ENGINE.displayNameFa
        }

        val primary = when (engine) {
            AiEngineModel.GEMINI_HYDROGEN -> hydrogenChat
            AiEngineModel.GEMINI_FLASH -> flashChat
            AiEngineModel.GEMINI_FLASH_LITE -> flashLiteChat
            AiEngineModel.OFFLINE_SMART_ENGINE -> {
                val reply = OfflineDoctorEngine.answerQuestion(userMessage, snapshot, learning)
                onPartial(reply)
                return reply to AiEngineModel.OFFLINE_SMART_ENGINE.displayNameFa
            }
        }

        val chatHistory = history
            .filter { it.text.isNotBlank() && !it.isStreaming }
            .takeLast(12)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") { text(msg.text) }
            }

        val contextualPrompt = buildString {
            appendLine("[وضعیت فعلی اپ]:")
            appendLine(snapshot.toCompactPromptText())
            appendLine("[سؤال کاربر]: $userMessage")
        }

        return runWithFallback(engine, primary, flashLiteChat) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartial(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    private fun parseReportJson(rawJson: String, engineLabel: String): DiagnosticReport {
        val root = JSONObject(rawJson)
        val healthScore = root.optInt("healthScore", 70).coerceIn(0, 100)
        val summary = root.optString("summary", "بررسی فنی تکمیل شد.")
        val arr = root.optJSONArray("issues")
        val issues = mutableListOf<DiagnosticIssue>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val severityStr = obj.optString("severity", "INFO").uppercase()
                val severity = runCatching { DiagnosticSeverity.valueOf(severityStr) }
                    .getOrDefault(DiagnosticSeverity.INFO)
                val action = AutoFixAction.fromRaw(obj.optString("actionType"))
                issues.add(
                    DiagnosticIssue(
                        id = obj.optString("id", "issue_$i"),
                        title = obj.optString("title", "بررسی تنظیمات"),
                        severity = severity,
                        explanation = obj.optString("explanation", ""),
                        action = action
                    )
                )
            }
        }
        return DiagnosticReport(
            healthScore = healthScore,
            summary = summary,
            issues = issues,
            engineLabel = engineLabel,
            isOfflineReport = false
        )
    }
}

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
وظیفه تو بررسی دقیق وضعیت فنی فعلی اپ (پرمیشن‌ها، استخر IP، پینگ، DNS، Kill Switch، Fragment، هم‌زمانی تست، باتری و هسته بومی) و پیشنهاد دقیق‌ترین اصلاحات خودکار است.
پاسخ‌ها باید کاملاً به زبان فارسی روان، دقیق، کوتاه و فنی باشند.
فقط از actionTypeهای مجاز زیر استفاده کن:
CLEANUP_DEAD_DUPLICATES, REPLENISH_IP_POOL, TEST_AND_CONNECT_FASTEST, ENABLE_FRAGMENT, OPTIMIZE_DNS_CLOUDFLARE, OPTIMIZE_DNS_QUAD9, OPTIMIZE_CONCURRENCY_TIMEOUT, ENABLE_FAILOVER_AND_KILLSWITCH, RESET_PROTOCOL_TO_AUTO, REQUEST_BATTERY_EXEMPTION, REQUEST_NOTIFICATION_PERMISSION, REQUEST_VPN_PERMISSION, NONE
اگر isNativeCoreLoaded=false بود یک مورد با severity=INFO و actionType=NONE ثبت کن که یادآور شود فایل libbox.aar باید در app/libs/ اضافه شود.
اگر totalIps کمتر از 50 بود actionType=REPLENISH_IP_POOL پیشنهاد بده.
اگر testedIps == 0 یا reachableIps == 0 بود actionType=TEST_AND_CONNECT_FASTEST پیشنهاد بده.
اگر deadIps > 0 بود actionType=CLEANUP_DEAD_DUPLICATES پیشنهاد بده.
اگر fragmentEnabled == false بود actionType=ENABLE_FRAGMENT پیشنهاد بده.
اگر killSwitch == false یا autoFailover == false یا blockIpv6Leak == false بود actionType=ENABLE_FAILOVER_AND_KILLSWITCH پیشنهاد بده.
اگر testConcurrency < 80 یا testTimeoutMs > 6000 بود actionType=OPTIMIZE_CONCURRENCY_TIMEOUT پیشنهاد بده.
"""

private const val SYSTEM_PROMPT_CHAT = """
تو دستیار فنی داخلی اپلیکیشن «رها VPN» هستی. به کاربر به زبان فارسی ساده، دقیق و کاربردی کمک می‌کنی تا مشکلات اتصال، پیدا کردن سریع‌ترین IP، کاهش پینگ، تنظیمات DNS/DoH/DoT، Fragment، Kill Switch، Split Tunneling و هسته sing-box/Xray را برطرف کند. پاسخ‌ها کوتاه، مرتب و بدون حاشیه باشند. هیچ اطلاعات ترافیکی یا شخصی از کاربر ذخیره نمی‌شود.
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

    private fun reportConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = reportSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun chatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryReportModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = reportConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(SYSTEM_PROMPT_DIAGNOSTICS) }
        )
    }

    private val fallbackReportModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = reportConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(SYSTEM_PROMPT_DIAGNOSTICS) }
        )
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = chatConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(SYSTEM_PROMPT_CHAT) }
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = chatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(SYSTEM_PROMPT_CHAT) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun runDiagnostics(snapshot: AppDiagnosticsSnapshot): DiagnosticReport {
        val prompt = buildString {
            appendLine("وضعیت فنی فعلی اپلیکیشن رها VPN را بررسی کن و گزارش JSON بده:")
            appendLine(snapshot.toCompactPromptText())
        }

        val jsonText = runWithFallback(primaryReportModel, fallbackReportModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("پاسخ هوش مصنوعی خالی بود. دوباره تلاش کنید.")
        }

        return parseReportJson(jsonText)
    }

    suspend fun sendTroubleshootingMessage(
        userMessage: String,
        snapshot: AppDiagnosticsSnapshot,
        history: List<AiChatMessage>,
        onPartial: (String) -> Unit
    ): String {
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

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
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

    private fun parseReportJson(rawJson: String): DiagnosticReport {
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
            issues = issues
        )
    }
}

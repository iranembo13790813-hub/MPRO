package com.example.ai

enum class AiEngineModel(
    val modelId: String,
    val displayNameFa: String,
    val badgeFa: String,
    val isOffline: Boolean,
    val descriptionFa: String
) {
    GEMINI_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayNameFa = "Gemini Hydrogen",
        badgeFa = "آنلاین • هوشمندترین",
        isOffline = false,
        descriptionFa = "تحلیل عمیق فنی، کشف رنج IP و گفت‌وگو (با Fallback خودکار)"
    ),
    GEMINI_FLASH(
        modelId = "gemini-3.8-flash",
        displayNameFa = "Gemini Flash",
        badgeFa = "آنلاین • متعادل",
        isOffline = false,
        descriptionFa = "تحلیل سریع و دقیق مشکلات اتصال و بهینه‌سازی تنظیمات"
    ),
    GEMINI_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayNameFa = "Gemini Flash-Lite",
        badgeFa = "آنلاین • فوق‌سریع",
        isOffline = false,
        descriptionFa = "پاسخ فوری با مصرف بسیار کم داده و تأخیر حداقل"
    ),
    OFFLINE_SMART_ENGINE(
        modelId = "local-adaptive-v2",
        displayNameFa = "موتور آفلاین هوشمند",
        badgeFa = "آفلاین • بدون اینترنت",
        isOffline = true,
        descriptionFa = "تحلیل و رفع مشکلات بر پایه قوانین فنی و یادگیری آمار واقعی شبکه"
    )
}

enum class DiagnosticSeverity {
    CRITICAL,
    WARNING,
    INFO
}

enum class AutoFixAction(val labelFa: String) {
    CLEANUP_DEAD_DUPLICATES("حذف IPهای مرده و تکراری"),
    REPLENISH_IP_POOL("افزودن ۲۰۰ IP عمومی تأییدشده"),
    IMPORT_AI_VERIFIED_IPS("دریافت و اعتبارسنجی IPهای جدید با AI"),
    TEST_AND_CONNECT_FASTEST("تست واقعی و اتصال به سریع‌ترین IP"),
    RETRAIN_AND_OPTIMIZE("آموزش و بهینه‌سازی از تست واقعی"),
    ENABLE_FRAGMENT("فعال‌سازی Fragment بهینه"),
    OPTIMIZE_DNS_CLOUDFLARE("تنظیم DNS امن Cloudflare DoH"),
    OPTIMIZE_DNS_QUAD9("تنظیم DNS امن Quad9 DoT"),
    OPTIMIZE_CONCURRENCY_TIMEOUT("بهینه‌سازی هم‌زمانی و تایم‌اوت"),
    ENABLE_FAILOVER_AND_KILLSWITCH("فعال‌سازی Kill Switch و Failover"),
    RESET_PROTOCOL_TO_AUTO("تنظیم پروتکل روی حالت خودکار"),
    REQUEST_BATTERY_EXEMPTION("معافیت از بهینه‌سازی باتری"),
    REQUEST_NOTIFICATION_PERMISSION("درخواست مجوز نوتیفیکیشن"),
    REQUEST_VPN_PERMISSION("درخواست مجوز VPN"),
    NONE("اطلاع‌رسانی");

    val isExecutableAutomatically: Boolean
        get() = this != NONE

    companion object {
        fun fromRaw(raw: String?): AutoFixAction {
            val norm = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == norm } ?: NONE
        }
    }
}

data class AiIpDiscoveryResult(
    val engineLabel: String,
    val cidrs: List<String>,
    val port: Int,
    val rationale: String
)

data class AppDiagnosticsSnapshot(
    val vpnPhase: String,
    val lastVpnError: String?,
    val vpnPermissionGranted: Boolean,
    val notificationPermissionGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val networkType: String,
    val isNativeCoreLoaded: Boolean,
    val coreName: String,
    val totalIps: Int,
    val testedIps: Int,
    val reachableIps: Int,
    val deadIps: Int,
    val avgPingMs: Int,
    val minPingMs: Int,
    val dnsProvider: String,
    val killSwitch: Boolean,
    val blockIpv6Leak: Boolean,
    val autoFailover: Boolean,
    val fragmentEnabled: Boolean,
    val fragmentLength: String,
    val preferredProtocol: String,
    val testConcurrency: Int,
    val testTimeoutMs: Int,
    val testUrl: String,
    val splitTunnelCount: Int,
    val learningContext: String = "",
    val recentEvents: List<String>
) {
    fun toCompactPromptText(): String = buildString {
        appendLine("vpnPhase=$vpnPhase")
        if (!lastVpnError.isNullOrBlank()) appendLine("lastVpnError=$lastVpnError")
        appendLine("vpnPermissionGranted=$vpnPermissionGranted")
        appendLine("notificationPermissionGranted=$notificationPermissionGranted")
        appendLine("batteryOptimizationIgnored=$batteryOptimizationIgnored")
        appendLine("networkType=$networkType")
        appendLine("isNativeCoreLoaded=$isNativeCoreLoaded ($coreName)")
        appendLine("totalIps=$totalIps, testedIps=$testedIps, reachableIps=$reachableIps, deadIps=$deadIps")
        appendLine("avgPingMs=$avgPingMs, minPingMs=$minPingMs")
        appendLine("dnsProvider=$dnsProvider")
        appendLine("killSwitch=$killSwitch, blockIpv6Leak=$blockIpv6Leak, autoFailover=$autoFailover")
        appendLine("fragmentEnabled=$fragmentEnabled, fragmentLength=$fragmentLength")
        appendLine("preferredProtocol=$preferredProtocol")
        appendLine("testConcurrency=$testConcurrency, testTimeoutMs=$testTimeoutMs, testUrl=$testUrl")
        appendLine("splitTunnelCount=$splitTunnelCount")
        if (learningContext.isNotBlank()) {
            appendLine("learnedTelemetry=($learningContext)")
        }
        if (recentEvents.isNotEmpty()) {
            appendLine("recentEvents=${recentEvents.joinToString(" | ")}")
        }
    }
}

data class DiagnosticIssue(
    val id: String,
    val title: String,
    val severity: DiagnosticSeverity,
    val explanation: String,
    val action: AutoFixAction,
    val isApplied: Boolean = false
)

data class DiagnosticReport(
    val healthScore: Int,
    val summary: String,
    val issues: List<DiagnosticIssue>,
    val engineLabel: String = AiEngineModel.GEMINI_HYDROGEN.displayNameFa,
    val isOfflineReport: Boolean = false,
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val engineLabel: String = ""
)

sealed interface AiDoctorUiState {
    data object Idle : AiDoctorUiState
    data object Scanning : AiDoctorUiState
    data class ReportReady(val report: DiagnosticReport) : AiDoctorUiState
    data class Error(val message: String, val canRunOfflineFallback: Boolean = false) : AiDoctorUiState
}

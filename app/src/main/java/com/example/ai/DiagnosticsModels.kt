package com.example.ai

enum class DiagnosticSeverity {
    CRITICAL,
    WARNING,
    INFO
}

enum class AutoFixAction(val labelFa: String) {
    CLEANUP_DEAD_DUPLICATES("حذف IPهای مرده و تکراری"),
    REPLENISH_IP_POOL("افزودن ۲۰۰ IP عمومی جدید"),
    TEST_AND_CONNECT_FASTEST("تست واقعی و اتصال به سریع‌ترین IP"),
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
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)

sealed interface AiDoctorUiState {
    data object Idle : AiDoctorUiState
    data object Scanning : AiDoctorUiState
    data class ReportReady(val report: DiagnosticReport) : AiDoctorUiState
    data class Error(val message: String) : AiDoctorUiState
}

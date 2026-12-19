package com.example.data.model

enum class VpnProtocol(val displayName: String, val schemePrefix: String) {
    VLESS("VLESS", "vless://"),
    VMESS("VMess", "vmess://"),
    TROJAN("Trojan", "trojan://"),
    SHADOWSOCKS("Shadowsocks", "ss://"),
    HYSTERIA2("Hysteria2", "hysteria2://"),
    TUIC("TUIC", "tuic://"),
    WIREGUARD("WireGuard", "wg://"),
    UNKNOWN("ناشناخته", "");

    companion object {
        fun fromString(raw: String?): VpnProtocol {
            val normalized = raw?.trim()?.lowercase() ?: return UNKNOWN
            return when (normalized) {
                "vless" -> VLESS
                "vmess" -> VMESS
                "trojan" -> TROJAN
                "ss", "shadowsocks" -> SHADOWSOCKS
                "hy2", "hysteria2", "hysteria" -> HYSTERIA2
                "tuic" -> TUIC
                "wg", "wireguard" -> WIREGUARD
                else -> UNKNOWN
            }
        }
    }
}

enum class DnsProvider(
    val displayNameFa: String,
    val primaryIp: String,
    val secureEndpoint: String,
    val protocolLabel: String
) {
    CLOUDFLARE_DOH(
        displayNameFa = "Cloudflare (DoH)",
        primaryIp = "1.1.1.1",
        secureEndpoint = "https://1.1.1.1/dns-query",
        protocolLabel = "DoH"
    ),
    GOOGLE_DOH(
        displayNameFa = "Google (DoH)",
        primaryIp = "8.8.8.8",
        secureEndpoint = "https://dns.google/dns-query",
        protocolLabel = "DoH"
    ),
    QUAD9_DOT(
        displayNameFa = "Quad9 (DoT)",
        primaryIp = "9.9.9.9",
        secureEndpoint = "tls://dns.quad9.net",
        protocolLabel = "DoT"
    ),
    ADGUARD_DOH(
        displayNameFa = "AdGuard (DoH)",
        primaryIp = "94.140.14.14",
        secureEndpoint = "https://dns.adguard-dns.com/dns-query",
        protocolLabel = "DoH"
    ),
    CUSTOM(
        displayNameFa = "DNS سفارشی",
        primaryIp = "1.1.1.1",
        secureEndpoint = "",
        protocolLabel = "Custom"
    )
}

enum class ThemeMode(val displayNameFa: String) {
    DARK("تیره"),
    LIGHT("روشن"),
    SYSTEM("سیستم")
}

enum class ServerSortOrder(val displayNameFa: String) {
    SCORE("بهترین امتیاز"),
    PING("کمترین پینگ"),
    SPEED("بیشترین سرعت")
}

enum class SplitTunnelMode(val displayNameFa: String) {
    BYPASS_SELECTED("عبور مستقیم اپ‌های انتخابی"),
    PROXY_ONLY_SELECTED("فقط اپ‌های انتخابی از VPN")
}

enum class ConnectionPhase {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTING,
    ERROR
}

data class TrafficPoint(
    val downloadBps: Long,
    val uploadBps: Long,
    val timestampMs: Long = System.currentTimeMillis()
)

data class VpnRuntimeState(
    val phase: ConnectionPhase = ConnectionPhase.DISCONNECTED,
    val activeServerId: Long? = null,
    val activeServerName: String = "",
    val activeCountryCode: String = "",
    val activeProtocol: String = "",
    val activeIpAddress: String = "",
    val currentPingMs: Int = -1,
    val downloadBps: Long = 0L,
    val uploadBps: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val connectedSinceMs: Long = 0L,
    val isNativeCoreLoaded: Boolean = false,
    val coreName: String = "TUN Local Engine",
    val errorMessage: String? = null,
    val trafficHistory: List<TrafficPoint> = emptyList()
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val autoMode: Boolean = true,
    val autoConnectOnOpen: Boolean = false,
    val autoFailover: Boolean = true,
    val connectOnBoot: Boolean = false,
    val killSwitch: Boolean = true,
    val blockIpv6Leak: Boolean = true,
    val dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE_DOH,
    val customDnsUrl: String = "https://1.1.1.1/dns-query",
    val preferredProtocol: VpnProtocol? = null,
    val fragmentEnabled: Boolean = true,
    val fragmentPackets: String = "tlshello",
    val fragmentLength: String = "100-200",
    val fragmentInterval: String = "10-20",
    val splitTunnelMode: SplitTunnelMode = SplitTunnelMode.BYPASS_SELECTED,
    val splitTunnelPackages: Set<String> = emptySet(),
    val testConcurrency: Int = 80,
    val testTimeoutMs: Int = 4000,
    val testUrl: String = "https://www.gstatic.com/generate_204",
    val autoUpdateHours: Int = 6,
    val selectedServerId: Long? = null
)

data class DelayTestResult(
    val serverId: Long,
    val avgPingMs: Int,
    val minPingMs: Int,
    val maxPingMs: Int,
    val jitterMs: Int,
    val packetLossPercent: Int,
    val downloadMbps: Float,
    val uploadMbps: Float,
    val stabilityScore: Float,
    val compositeScore: Float,
    val isReachable: Boolean
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

data class ServerFilter(
    val query: String = "",
    val favoritesOnly: Boolean = false,
    val fastOnly: Boolean = false,
    val countryCode: String? = null,
    val protocol: String? = null,
    val sortOrder: ServerSortOrder = ServerSortOrder.SCORE
)

data class BatchTestProgress(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val reachableCount: Int = 0,
    val failedCount: Int = 0
)

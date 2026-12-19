package com.example

import com.example.data.local.ServerEntity
import com.example.data.parser.GeoCountryHelper
import com.example.data.parser.ServerUriParser
import com.example.domain.ServerScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VpnCoreLogicUnitTest {

    @Test
    fun `evaluateSamples marks unreachable when all pings fail`() {
        val result = ServerScorer.evaluateSamples(
            serverId = 1L,
            samplePingsMs = emptyList(),
            totalAttempts = 3
        )
        assertFalse(result.isReachable)
        assertEquals(-1, result.avgPingMs)
        assertEquals(100, result.packetLossPercent)
        assertEquals(0f, result.compositeScore, 0.001f)
    }

    @Test
    fun `evaluateSamples computes jitter packet loss and composite score`() {
        val fastStable = ServerScorer.evaluateSamples(
            serverId = 10L,
            samplePingsMs = listOf(80, 84, 82),
            totalAttempts = 3,
            downloadMbps = 45f,
            uploadMbps = 18f
        )
        val slowLossy = ServerScorer.evaluateSamples(
            serverId = 20L,
            samplePingsMs = listOf(420, 650),
            totalAttempts = 4,
            downloadMbps = 4f,
            uploadMbps = 1f
        )
        assertTrue(fastStable.isReachable)
        assertEquals(0, fastStable.packetLossPercent)
        assertEquals(3, fastStable.jitterMs)
        assertEquals(50, slowLossy.packetLossPercent)
        assertTrue(fastStable.compositeScore > slowLossy.compositeScore)
    }

    @Test
    fun `pingTier classifies green amber red and untested`() {
        assertEquals(ServerScorer.PingTier.UNTESTED, ServerScorer.pingTier(-1))
        assertEquals(ServerScorer.PingTier.EXCELLENT, ServerScorer.pingTier(95))
        assertEquals(ServerScorer.PingTier.MODERATE, ServerScorer.pingTier(250))
        assertEquals(ServerScorer.PingTier.POOR, ServerScorer.pingTier(650))
    }

    @Test
    fun `selectBestServer skips excluded server and respects preferred protocol`() {
        val candidates = listOf(
            ServerEntity(
                id = 1L, name = "DE Fast", protocol = "VLESS", host = "de.example.com", port = 443,
                rawUri = "vless://u@de.example.com:443", endpointHash = "h1", pingMs = 70, score = 92f
            ),
            ServerEntity(
                id = 2L, name = "NL Trojan", protocol = "Trojan", host = "nl.example.com", port = 443,
                rawUri = "trojan://p@nl.example.com:443", endpointHash = "h2", pingMs = 95, score = 85f
            ),
            ServerEntity(
                id = 3L, name = "US Dead", protocol = "VLESS", host = "us.example.com", port = 443,
                rawUri = "vless://u@us.example.com:443", endpointHash = "h3", pingMs = -1, score = 0f, failCount = 4
            )
        )
        val best = ServerScorer.selectBestServer(candidates)
        assertEquals(1L, best?.id)

        val failover = ServerScorer.selectBestServer(candidates, excludeId = 1L)
        assertEquals(2L, failover?.id)

        val preferred = ServerScorer.selectBestServer(candidates, preferredProtocol = "Trojan")
        assertEquals(2L, preferred?.id)

        val singleExcluded = ServerScorer.selectBestServer(listOf(candidates[0]), excludeId = 1L)
        assertNull(singleExcluded)
    }

    @Test
    fun `parseBulkContent handles base64 VLESS Trojan SS Hysteria2 and deduplicates`() {
        val rawLinks = listOf(
            "vless://uuid-1@frankfurt.example.com:443?type=ws&security=tls&sni=cdn.example.com&path=%2Fws#DE%20Frankfurt",
            "vless://uuid-1@frankfurt.example.com:443?type=ws&security=tls&sni=cdn.example.com&path=%2Fws#DE%20Duplicate",
            "trojan://pass@amsterdam.example.com:443?security=tls&sni=am.example.com#NL%20Node",
            "hy2://secret@helsinki.example.com:8443?sni=fi.example.com#FI%20Hysteria",
            "tuic://id:pass@london.example.com:443?sni=uk.example.com#UK%20TUIC",
            "ss://YWVzLTI1Ni1nY206cGFzcw==@tokyo.example.com:8388#JP%20SS"
        ).joinToString("\n")

        val base64Sub = Base64.getEncoder().encodeToString(rawLinks.toByteArray(Charsets.UTF_8))
        val parsed = ServerUriParser.parseBulkContent(base64Sub)

        assertEquals(5, parsed.size)
        val de = parsed.find { it.protocol == "VLESS" }
        assertNotNull(de)
        assertEquals("DE", de?.countryCode)
        assertEquals("ws", de?.transport)
        assertEquals("tls", de?.security)
    }

    @Test
    fun `parseBulkContent handles sing-box JSON and Clash YAML`() {
        val singBoxJson = """
            {
              "outbounds": [
                {
                  "type": "vless",
                  "tag": "SE Stockholm Reality",
                  "server": "se.example.com",
                  "server_port": 443,
                  "tls": { "enabled": true, "server_name": "www.example.com", "reality": { "enabled": true } }
                }
              ]
            }
        """.trimIndent()
        val fromJson = ServerUriParser.parseBulkContent(singBoxJson)
        assertEquals(1, fromJson.size)
        assertEquals("SE", fromJson[0].countryCode)
        assertEquals("reality", fromJson[0].security)

        val clashYaml = """
            proxies:
              - name: SG Fast Node
                type: trojan
                server: sg.example.com
                port: 443
                tls: true
                network: grpc
        """.trimIndent()
        val fromYaml = ServerUriParser.parseBulkContent(clashYaml)
        assertEquals(1, fromYaml.size)
        assertEquals("SG", fromYaml[0].countryCode)
        assertEquals("grpc", fromYaml[0].transport)
    }

    @Test
    fun `GeoCountryHelper detects flags and produces Persian names`() {
        val de = GeoCountryHelper.detect("🇩🇪 Fast Server", "1.2.3.4")
        assertEquals("DE", de.code)
        assertEquals("آلمان", de.nameFa)
        assertEquals("🇩🇪", GeoCountryHelper.flagEmoji("DE"))
    }

    @Test
    fun `IpPoolManager generates diverse public CDN IPs and parses custom CIDR lists`() {
        val generated = com.example.data.parser.IpPoolManager.generateCandidates(
            provider = com.example.data.parser.IpPoolProvider.ALL,
            count = 120,
            port = 443,
            seed = 42L
        )
        assertEquals(120, generated.size)
        assertEquals(120, generated.map { it.host }.toSet().size)
        assertTrue(generated.all { it.pingMs == -1 && it.port == 443 })

        val custom = com.example.data.parser.IpPoolManager.parseRawIpsOrCidrs(
            input = """
                # sample
                1.1.1.1
                104.16.132.229:8443
                172.64.155.0/24
            """.trimIndent(),
            defaultPort = 443,
            maxPerCidr = 10
        )
        assertEquals(12, custom.size)
        assertTrue(custom.any { it.host == "1.1.1.1" && it.port == 443 })
        assertTrue(custom.any { it.host == "104.16.132.229" && it.port == 8443 })
    }

    @Test
    fun `AutoFixAction maps known and unknown names safely`() {
        assertEquals(
            com.example.ai.AutoFixAction.CLEANUP_DEAD_DUPLICATES,
            com.example.ai.AutoFixAction.fromRaw("cleanup_dead_duplicates")
        )
        assertEquals(
            com.example.ai.AutoFixAction.TEST_AND_CONNECT_FASTEST,
            com.example.ai.AutoFixAction.fromRaw("TEST_AND_CONNECT_FASTEST")
        )
        assertEquals(
            com.example.ai.AutoFixAction.NONE,
            com.example.ai.AutoFixAction.fromRaw("UNKNOWN_THING")
        )
    }

    @Test
    fun `IpPoolManager strictly rejects private loopback and reserved IPv4 addresses`() {
        val manager = com.example.data.parser.IpPoolManager
        assertTrue(manager.isValidPublicRoutableIpv4("1.1.1.1"))
        assertTrue(manager.isValidPublicRoutableIpv4("104.16.132.229"))
        assertTrue(manager.isValidPublicRoutableIpv4("151.101.65.69"))

        assertFalse(manager.isValidPublicRoutableIpv4("10.0.0.1"))
        assertFalse(manager.isValidPublicRoutableIpv4("172.16.5.4"))
        assertFalse(manager.isValidPublicRoutableIpv4("192.168.1.1"))
        assertFalse(manager.isValidPublicRoutableIpv4("127.0.0.1"))
        assertFalse(manager.isValidPublicRoutableIpv4("100.64.0.10"))
        assertFalse(manager.isValidPublicRoutableIpv4("169.254.1.1"))
        assertFalse(manager.isValidPublicRoutableIpv4("224.0.0.1"))
        assertFalse(manager.isValidPublicRoutableIpv4("198.51.100.42"))
        assertFalse(manager.isValidPublicRoutableIpv4("not-an-ip"))

        val batch = manager.generateValidatedFromCidrs(
            cidrsOrIps = listOf(
                "10.0.0.0/24",        // rejected (private)
                "192.168.1.5",        // rejected (private)
                "1.0.0.0/8",          // rejected (too broad < /12)
                "104.16.132.0/24",    // valid Cloudflare public CIDR
                "151.101.1.0/24"      // valid Fastly public CIDR
            ),
            targetCount = 24,
            port = 443,
            seed = 7L
        )
        assertEquals(24, batch.entities.size)
        assertEquals(3, batch.rejectedCount)
        assertTrue(batch.entities.all { manager.isValidPublicRoutableIpv4(it.host) })
        assertEquals(
            com.example.data.parser.IpPoolProvider.CLOUDFLARE,
            manager.matchProvider("104.16.132.229")
        )
    }

    @Test
    fun `OfflineDoctorEngine diagnoses lag and recommends learned best provider`() {
        val learning = com.example.ai.NetworkLearningSummary(
            trainingSamples = 45,
            appliedFixesCount = 3,
            providerStats = listOf(
                com.example.ai.ProviderLearningStat(
                    providerName = "CLOUDFLARE",
                    displayNameFa = "Cloudflare",
                    totalTests = 25,
                    reachableCount = 23,
                    emaPingMs = 74.0,
                    bestPingMs = 58
                ),
                com.example.ai.ProviderLearningStat(
                    providerName = "FASTLY",
                    displayNameFa = "Fastly Anycast",
                    totalTests = 20,
                    reachableCount = 6,
                    emaPingMs = 420.0,
                    bestPingMs = 290
                )
            )
        )
        assertEquals("CLOUDFLARE", learning.bestProvider?.providerName)

        val snapshot = com.example.ai.AppDiagnosticsSnapshot(
            vpnPhase = "DISCONNECTED",
            lastVpnError = null,
            vpnPermissionGranted = false,
            notificationPermissionGranted = true,
            batteryOptimizationIgnored = false,
            networkType = "Wi-Fi",
            isNativeCoreLoaded = false,
            coreName = "TUN Local Engine",
            totalIps = 20,
            testedIps = 15,
            reachableIps = 4,
            deadIps = 11,
            avgPingMs = 340,
            minPingMs = 110,
            dnsProvider = "CLOUDFLARE_DOH",
            killSwitch = false,
            blockIpv6Leak = true,
            autoFailover = false,
            fragmentEnabled = false,
            fragmentLength = "100-200",
            preferredProtocol = "AUTO",
            testConcurrency = 60,
            testTimeoutMs = 7000,
            testUrl = "https://www.gstatic.com/generate_204",
            splitTunnelCount = 0,
            learningContext = learning.toPromptContext(),
            recentEvents = emptyList()
        )

        val report = com.example.ai.OfflineDoctorEngine.runDiagnostics(snapshot, learning)
        assertTrue(report.isOfflineReport)
        assertTrue(report.healthScore < 60)
        assertTrue(report.issues.any { it.action == com.example.ai.AutoFixAction.REQUEST_VPN_PERMISSION })
        assertTrue(report.issues.any { it.action == com.example.ai.AutoFixAction.IMPORT_AI_VERIFIED_IPS })
        assertTrue(report.issues.any { it.action == com.example.ai.AutoFixAction.RETRAIN_AND_OPTIMIZE })
        assertTrue(report.issues.any { it.action == com.example.ai.AutoFixAction.CLEANUP_DEAD_DUPLICATES })

        val discovery = com.example.ai.OfflineDoctorEngine.discoverIps(learning)
        assertTrue(discovery.cidrs.isNotEmpty())
        assertTrue(discovery.rationale.contains("Cloudflare"))

        val reply = com.example.ai.OfflineDoctorEngine.answerQuestion("چرا پینگ و لگ بالاست؟", snapshot, learning)
        assertTrue(reply.contains("340ms"))
    }
}

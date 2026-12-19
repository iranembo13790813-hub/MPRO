package com.example.data.parser

import com.example.data.local.ServerEntity
import kotlin.random.Random

enum class IpPoolProvider(
    val displayNameFa: String,
    val countryHint: String,
    val cidrs: List<String>
) {
    ALL(
        displayNameFa = "همه منابع CDN",
        countryHint = "UN",
        cidrs = emptyList()
    ),
    CLOUDFLARE(
        displayNameFa = "Cloudflare",
        countryHint = "US",
        cidrs = listOf(
            "104.16.0.0/13",
            "104.24.0.0/14",
            "172.64.0.0/13",
            "162.159.128.0/17",
            "188.114.96.0/20",
            "198.41.128.0/17",
            "141.101.64.0/18",
            "108.162.192.0/18"
        )
    ),
    GCORE(
        displayNameFa = "Gcore CDN",
        countryHint = "LU",
        cidrs = listOf(
            "92.223.80.0/20",
            "92.223.96.0/20",
            "5.188.24.0/22",
            "193.149.176.0/22"
        )
    ),
    FASTLY(
        displayNameFa = "Fastly Anycast",
        countryHint = "DE",
        cidrs = listOf(
            "151.101.0.0/16",
            "199.232.0.0/16",
            "146.75.0.0/16"
        )
    ),
    CLOUDFRONT(
        displayNameFa = "CloudFront",
        countryHint = "NL",
        cidrs = listOf(
            "13.32.0.0/15",
            "13.224.0.0/14",
            "54.182.0.0/16",
            "99.84.0.0/16"
        )
    ),
    ANYCAST_DNS(
        displayNameFa = "Anycast DNS / Edge",
        countryHint = "CH",
        cidrs = listOf(
            "1.1.1.0/24",
            "1.0.0.0/24",
            "8.8.8.0/24",
            "8.8.4.0/24",
            "9.9.9.0/24",
            "208.67.222.0/24"
        )
    )
}

/**
 * Generates real public IPv4 candidate endpoints from documented Anycast/CDN CIDR ranges
 * or parses user-provided raw IP / CIDR lists for concurrent Real Delay scanning.
 */
object IpPoolManager {

    private val IPV4_REGEX = Regex("""^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)$""")
    private val CIDR_REGEX = Regex("""^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)/([8-9]|[12]\d|3[0-2])$""")

    fun generateCandidates(
        provider: IpPoolProvider = IpPoolProvider.ALL,
        count: Int = 200,
        port: Int = 443,
        protocolLabel: String = "VLESS",
        sni: String = "",
        seed: Long = System.currentTimeMillis()
    ): List<ServerEntity> {
        val safeCount = count.coerceIn(10, 1000)
        val safePort = if (port in 1..65535) port else 443
        val random = Random(seed)

        val pools = if (provider == IpPoolProvider.ALL) {
            listOf(
                IpPoolProvider.CLOUDFLARE,
                IpPoolProvider.GCORE,
                IpPoolProvider.FASTLY,
                IpPoolProvider.CLOUDFRONT,
                IpPoolProvider.ANYCAST_DNS
            )
        } else {
            listOf(provider)
        }

        val usedIps = LinkedHashSet<String>()
        val result = ArrayList<ServerEntity>(safeCount)

        // Distribute evenly across selected providers for broad geographic/network diversity
        var attempts = 0
        val maxAttempts = safeCount * 8
        while (result.size < safeCount && attempts < maxAttempts) {
            val pool = pools[attempts % pools.size]
            val cidr = pool.cidrs[random.nextInt(pool.cidrs.size)]
            val ip = sampleIpFromCidr(cidr, random)
            attempts++
            if (ip != null && usedIps.add(ip)) {
                val geoCode = pool.countryHint
                val name = "${pool.displayNameFa} • $ip"
                val rawUri = "${protocolLabel.lowercase()}://auto@$ip:$safePort?security=tls&type=ws#${pool.displayNameFa}-$ip"
                result.add(
                    ServerEntity(
                        name = name,
                        protocol = protocolLabel,
                        host = ip,
                        port = safePort,
                        rawUri = rawUri,
                        endpointHash = ServerUriParser.sha256("IPPOOL|$protocolLabel|$ip|$safePort"),
                        countryCode = geoCode,
                        countryNameFa = GeoCountryHelper.countryNameFa(geoCode),
                        transport = "tcp",
                        security = if (safePort == 443 || safePort == 8443 || safePort == 2053 || safePort == 2083 || safePort == 2096) "tls" else "none",
                        sni = sni.trim(),
                        pingMs = -1,
                        score = 0f
                    )
                )
            }
        }
        return result
    }

    /**
     * Parses raw IP lists (`1.1.1.1`, `104.16.12.5:443`) and CIDR blocks (`104.16.0.0/24`).
     */
    fun parseRawIpsOrCidrs(
        input: String,
        defaultPort: Int = 443,
        maxPerCidr: Int = 40,
        protocolLabel: String = "VLESS"
    ): List<ServerEntity> {
        val random = Random(System.currentTimeMillis())
        val out = mutableListOf<ServerEntity>()
        val seen = HashSet<String>()

        input.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { rawLine ->
                val token = rawLine.substringBefore(" ").substringBefore("\t").trim()
                when {
                    CIDR_REGEX.matches(token) -> {
                        val samples = sampleManyFromCidr(token, maxPerCidr, random)
                        samples.forEach { ip ->
                            if (isValidPublicRoutableIpv4(ip) && seen.add("$ip:$defaultPort")) {
                                out.add(buildIpEntity(ip, defaultPort, matchProvider(ip)?.displayNameFa ?: "CIDR", protocolLabel))
                            }
                        }
                    }
                    token.contains(":") && !token.contains("://") -> {
                        val hostPart = token.substringBefore(":")
                        val portPart = token.substringAfter(":").toIntOrNull() ?: defaultPort
                        if (isValidPublicRoutableIpv4(hostPart) && portPart in 1..65535 && seen.add("$hostPart:$portPart")) {
                            out.add(buildIpEntity(hostPart, portPart, matchProvider(hostPart)?.displayNameFa ?: "IP سفارشی", protocolLabel))
                        }
                    }
                    isValidPublicRoutableIpv4(token) -> {
                        if (seen.add("$token:$defaultPort")) {
                            out.add(buildIpEntity(token, defaultPort, matchProvider(token)?.displayNameFa ?: "IP سفارشی", protocolLabel))
                        }
                    }
                }
            }
        return out
    }

    data class ValidatedIpBatch(
        val entities: List<ServerEntity>,
        val rejectedCount: Int
    )

    /**
     * Validates AI-suggested or external CIDR blocks/IPs, strictly rejecting any private,
     * loopback, link-local, CGNAT, multicast, documentation, or overly broad (< /12) ranges.
     */
    fun generateValidatedFromCidrs(
        cidrsOrIps: List<String>,
        targetCount: Int = 80,
        port: Int = 443,
        protocolLabel: String = "VLESS",
        labelPrefix: String = "AI تأییدشده",
        seed: Long = System.currentTimeMillis()
    ): ValidatedIpBatch {
        val safePort = if (port in 1..65535) port else 443
        val safeCount = targetCount.coerceIn(10, 400)
        val random = Random(seed)
        val validCidrs = mutableListOf<String>()
        val directIps = mutableListOf<String>()
        var rejected = 0

        for (raw in cidrsOrIps) {
            val token = raw.trim()
            when {
                CIDR_REGEX.matches(token) -> {
                    val prefix = token.substringAfter("/").toIntOrNull() ?: 0
                    val baseIp = token.substringBefore("/")
                    if (prefix in 12..32 && isValidPublicRoutableIpv4(baseIp)) {
                        validCidrs.add(token)
                    } else {
                        rejected++
                    }
                }
                isValidPublicRoutableIpv4(token) -> directIps.add(token)
                else -> rejected++
            }
        }

        val seen = LinkedHashSet<String>()
        val entities = mutableListOf<ServerEntity>()

        for (ip in directIps) {
            if (entities.size >= safeCount) break
            if (seen.add("$ip:$safePort")) {
                val provider = matchProvider(ip)
                val label = provider?.displayNameFa ?: labelPrefix
                entities.add(buildIpEntity(ip, safePort, label, protocolLabel, provider?.countryHint ?: "UN"))
            }
        }

        if (validCidrs.isNotEmpty()) {
            var tries = 0
            val maxTries = safeCount * 10
            while (entities.size < safeCount && tries < maxTries) {
                val cidr = validCidrs[tries % validCidrs.size]
                val ip = sampleIpFromCidr(cidr, random)
                tries++
                if (ip != null && isValidPublicRoutableIpv4(ip) && seen.add("$ip:$safePort")) {
                    val provider = matchProvider(ip)
                    val label = provider?.displayNameFa ?: labelPrefix
                    entities.add(buildIpEntity(ip, safePort, label, protocolLabel, provider?.countryHint ?: "UN"))
                } else if (ip != null && !isValidPublicRoutableIpv4(ip)) {
                    rejected++
                }
            }
        }
        return ValidatedIpBatch(entities = entities, rejectedCount = rejected)
    }

    /**
     * Checks that an IPv4 string is syntactically valid and globally routable (public).
     */
    fun isValidPublicRoutableIpv4(ip: String): Boolean {
        if (!IPV4_REGEX.matches(ip)) return false
        val octets = ip.split(".").map { it.toIntOrNull() ?: return false }
        if (octets.size != 4) return false
        val a = octets[0]
        val b = octets[1]
        val c = octets[2]
        val d = octets[3]

        return when {
            a == 0 -> false // 0.0.0.0/8 "this network"
            a == 10 -> false // 10.0.0.0/8 RFC1918 private
            a == 100 && b in 64..127 -> false // 100.64.0.0/10 CGNAT
            a == 127 -> false // 127.0.0.0/8 loopback
            a == 169 && b == 254 -> false // 169.254.0.0/16 link-local
            a == 172 && b in 16..31 -> false // 172.16.0.0/12 RFC1918 private
            a == 192 && b == 0 && c == 0 -> false // 192.0.0.0/24 IETF protocol
            a == 192 && b == 0 && c == 2 -> false // 192.0.2.0/24 TEST-NET-1
            a == 192 && b == 168 -> false // 192.168.0.0/16 RFC1918 private
            a == 198 && b in 18..19 -> false // 198.18.0.0/15 benchmarking
            a == 198 && b == 51 && c == 100 -> false // 198.51.100.0/24 TEST-NET-2
            a == 203 && b == 0 && c == 113 -> false // 203.0.113.0/24 TEST-NET-3
            a >= 224 -> false // Multicast & Reserved (224.0.0.0+)
            d == 255 -> false // Broadcast edge
            else -> true
        }
    }

    fun matchProvider(ip: String): IpPoolProvider? {
        val value = ipv4ToLong(ip) ?: return null
        return listOf(
            IpPoolProvider.CLOUDFLARE,
            IpPoolProvider.GCORE,
            IpPoolProvider.FASTLY,
            IpPoolProvider.CLOUDFRONT,
            IpPoolProvider.ANYCAST_DNS
        ).firstOrNull { provider ->
            provider.cidrs.any { cidr -> isIpInCidr(value, cidr) }
        }
    }

    private fun ipv4ToLong(ip: String): Long? {
        val octets = ip.split(".").map { it.toIntOrNull() ?: return null }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return null
        return (octets[0].toLong() shl 24) or
            (octets[1].toLong() shl 16) or
            (octets[2].toLong() shl 8) or
            octets[3].toLong()
    }

    private fun isIpInCidr(ipValue: Long, cidr: String): Boolean {
        val parts = cidr.split("/")
        if (parts.size != 2) return false
        val prefix = parts[1].toIntOrNull() ?: return false
        val base = ipv4ToLong(parts[0]) ?: return false
        val hostBits = 32 - prefix
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl hostBits) and 0xFFFFFFFFL
        return (ipValue and mask) == (base and mask)
    }

    private fun buildIpEntity(
        ip: String,
        port: Int,
        label: String,
        protocolLabel: String,
        countryCode: String = "UN"
    ): ServerEntity {
        val sec = if (port == 443 || port == 8443 || port == 2053 || port == 2083 || port == 2096) "tls" else "none"
        return ServerEntity(
            name = "$label • $ip",
            protocol = protocolLabel,
            host = ip,
            port = port,
            rawUri = "${protocolLabel.lowercase()}://auto@$ip:$port?security=$sec#$label-$ip",
            endpointHash = ServerUriParser.sha256("IPPOOL|$protocolLabel|$ip|$port"),
            countryCode = countryCode,
            countryNameFa = GeoCountryHelper.countryNameFa(countryCode),
            transport = "tcp",
            security = sec,
            pingMs = -1,
            score = 0f
        )
    }

    fun sampleIpFromCidr(cidr: String, random: Random = Random.Default): String? {
        val parts = cidr.split("/")
        if (parts.size != 2) return null
        val prefixLen = parts[1].toIntOrNull() ?: return null
        if (prefixLen !in 8..32) return null
        val baseIp = ipv4ToLong(parts[0]) ?: return null

        val hostBits = 32 - prefixLen
        val mask = if (prefixLen == 0) 0L else (0xFFFFFFFFL shl hostBits) and 0xFFFFFFFFL
        val network = baseIp and mask
        val size = 1L shl hostBits

        val offset = when {
            size <= 2L -> 0L
            else -> 1L + random.nextLong(size - 2L)
        }
        val chosen = (network + offset) and 0xFFFFFFFFL
        val a = (chosen shr 24) and 0xFF
        val b = (chosen shr 16) and 0xFF
        val c = (chosen shr 8) and 0xFF
        val d = chosen and 0xFF
        if (d == 0L || d == 255L) return "$a.$b.$c.1"
        return "$a.$b.$c.$d"
    }

    private fun sampleManyFromCidr(cidr: String, count: Int, random: Random): List<String> {
        val set = LinkedHashSet<String>()
        var tries = 0
        while (set.size < count && tries < count * 5) {
            sampleIpFromCidr(cidr, random)?.let { set.add(it) }
            tries++
        }
        return set.toList()
    }
}

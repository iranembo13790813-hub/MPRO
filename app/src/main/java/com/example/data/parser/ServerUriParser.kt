package com.example.data.parser

import com.example.data.local.ServerEntity
import com.example.data.model.VpnProtocol
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64

object ServerUriParser {

    fun parseBulkContent(rawContent: String, subscriptionId: Long? = null): List<ServerEntity> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return emptyList()

        val collected = mutableListOf<ServerEntity>()

        // 1. JSON (sing-box / Xray outbounds array)
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            collected.addAll(parseJsonConfigs(trimmed, subscriptionId))
            if (collected.isNotEmpty()) return deduplicate(collected)
        }

        // 2. Clash YAML proxies block
        if (trimmed.contains("proxies:", ignoreCase = true)) {
            collected.addAll(parseClashYaml(trimmed, subscriptionId))
            if (collected.isNotEmpty()) return deduplicate(collected)
        }

        // 3. Base64 encoded subscription list
        val decodedText = if (!containsKnownScheme(trimmed)) {
            decodeBase64Safe(trimmed) ?: trimmed
        } else {
            trimmed
        }

        // 4. Line-by-line URI list
        decodedText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                parseSingleUri(line, subscriptionId)?.let { collected.add(it) }
            }

        return deduplicate(collected)
    }

    fun parseSingleUri(rawLine: String, subscriptionId: Long? = null): ServerEntity? {
        val line = rawLine.trim()
        val lower = line.lowercase()
        return when {
            lower.startsWith("vless://") -> parseStandardUri(line, VpnProtocol.VLESS, subscriptionId)
            lower.startsWith("trojan://") -> parseStandardUri(line, VpnProtocol.TROJAN, subscriptionId)
            lower.startsWith("hysteria2://") || lower.startsWith("hy2://") ->
                parseStandardUri(line, VpnProtocol.HYSTERIA2, subscriptionId)
            lower.startsWith("tuic://") -> parseStandardUri(line, VpnProtocol.TUIC, subscriptionId)
            lower.startsWith("wg://") || lower.startsWith("wireguard://") ->
                parseStandardUri(line, VpnProtocol.WIREGUARD, subscriptionId)
            lower.startsWith("vmess://") -> parseVmessUri(line, subscriptionId)
            lower.startsWith("ss://") -> parseShadowsocksUri(line, subscriptionId)
            else -> null
        }
    }

    private fun parseStandardUri(
        rawUri: String,
        protocol: VpnProtocol,
        subscriptionId: Long?
    ): ServerEntity? {
        return runCatching {
            val uri = URI(rawUri)
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val port = if (uri.port in 1..65535) uri.port else 443
            val queryParams = parseQuery(uri.rawQuery)
            val remark = uri.rawFragment?.let { decodeUrl(it) }?.takeIf { it.isNotBlank() }
                ?: "${protocol.displayName} $host:$port"
            val transport = queryParams["type"] ?: queryParams["net"] ?: when (protocol) {
                VpnProtocol.HYSTERIA2, VpnProtocol.TUIC -> "quic"
                VpnProtocol.WIREGUARD -> "udp"
                else -> "tcp"
            }
            val security = queryParams["security"] ?: when (protocol) {
                VpnProtocol.TROJAN, VpnProtocol.HYSTERIA2, VpnProtocol.TUIC -> "tls"
                else -> "none"
            }
            val sni = queryParams["sni"] ?: queryParams["peer"] ?: queryParams["host"] ?: ""
            val pathOrService = queryParams["path"] ?: queryParams["serviceName"] ?: ""
            val geo = GeoCountryHelper.detect(remark, host)
            ServerEntity(
                name = remark.take(80),
                protocol = protocol.displayName,
                host = host,
                port = port,
                rawUri = rawUri,
                endpointHash = sha256("${protocol.name}|$host|$port|$transport|$security|$pathOrService|$sni"),
                countryCode = geo.code,
                countryNameFa = geo.nameFa,
                transport = transport.lowercase(),
                security = security.lowercase(),
                sni = sni,
                pathOrService = pathOrService,
                subscriptionId = subscriptionId
            )
        }.getOrNull()
    }

    private fun parseVmessUri(rawUri: String, subscriptionId: Long?): ServerEntity? {
        return runCatching {
            val encoded = rawUri.substringAfter("vmess://").substringBefore("#").trim()
            val jsonStr = decodeBase64Safe(encoded) ?: return null
            val obj = JSONObject(jsonStr)
            val host = obj.optString("add").trim().takeIf { it.isNotEmpty() } ?: return null
            val port = obj.optString("port").toIntOrNull() ?: obj.optInt("port", 443)
            if (port !in 1..65535) return null
            val remark = obj.optString("ps").trim().ifEmpty { "VMess $host:$port" }
            val transport = obj.optString("net", "tcp").lowercase()
            val security = obj.optString("tls", "none").ifBlank { "none" }.lowercase()
            val sni = obj.optString("sni").ifBlank { obj.optString("host") }
            val path = obj.optString("path")
            val geo = GeoCountryHelper.detect(remark, host)

            ServerEntity(
                name = remark.take(80),
                protocol = VpnProtocol.VMESS.displayName,
                host = host,
                port = port,
                rawUri = rawUri,
                endpointHash = sha256("VMESS|$host|$port|$transport|$security|$path|$sni"),
                countryCode = geo.code,
                countryNameFa = geo.nameFa,
                transport = transport,
                security = security,
                sni = sni,
                pathOrService = path,
                subscriptionId = subscriptionId
            )
        }.getOrNull()
    }

    private fun parseShadowsocksUri(rawUri: String, subscriptionId: Long?): ServerEntity? {
        return runCatching {
            val fragment = if (rawUri.contains("#")) decodeUrl(rawUri.substringAfter("#")) else ""
            val body = rawUri.substringAfter("ss://").substringBefore("#").substringBefore("?")

            val serverPart = if (body.contains("@")) {
                body.substringAfter("@")
            } else {
                val decoded = decodeBase64Safe(body) ?: return null
                decoded.substringAfterLast("@")
            }

            val host: String
            val port: Int
            if (serverPart.startsWith("[")) {
                host = serverPart.substringAfter("[").substringBefore("]")
                port = serverPart.substringAfter("]:").toIntOrNull() ?: return null
            } else {
                host = serverPart.substringBeforeLast(":")
                port = serverPart.substringAfterLast(":").toIntOrNull() ?: return null
            }
            if (host.isBlank() || port !in 1..65535) return null

            val remark = fragment.ifBlank { "Shadowsocks $host:$port" }
            val geo = GeoCountryHelper.detect(remark, host)
            ServerEntity(
                name = remark.take(80),
                protocol = VpnProtocol.SHADOWSOCKS.displayName,
                host = host,
                port = port,
                rawUri = rawUri,
                endpointHash = sha256("SHADOWSOCKS|$host|$port|tcp|none"),
                countryCode = geo.code,
                countryNameFa = geo.nameFa,
                transport = "tcp",
                security = "none",
                subscriptionId = subscriptionId
            )
        }.getOrNull()
    }

    private fun parseJsonConfigs(jsonText: String, subscriptionId: Long?): List<ServerEntity> {
        val result = mutableListOf<ServerEntity>()
        runCatching {
            val outbounds: JSONArray = if (jsonText.startsWith("[")) {
                JSONArray(jsonText)
            } else {
                val root = JSONObject(jsonText)
                root.optJSONArray("outbounds") ?: return emptyList()
            }

            for (i in 0 until outbounds.length()) {
                val ob = outbounds.optJSONObject(i) ?: continue
                val type = ob.optString("type").ifBlank { ob.optString("protocol") }
                val protocol = VpnProtocol.fromString(type)
                if (protocol == VpnProtocol.UNKNOWN) continue

                val host = ob.optString("server").ifBlank {
                    ob.optJSONObject("settings")
                        ?.optJSONArray("vnext")?.optJSONObject(0)?.optString("address")
                        ?: ob.optJSONObject("settings")
                            ?.optJSONArray("servers")?.optJSONObject(0)?.optString("address")
                        ?: ""
                }
                if (host.isBlank()) continue

                val port = ob.optInt("server_port", 0).takeIf { it in 1..65535 }
                    ?: ob.optJSONObject("settings")
                        ?.optJSONArray("vnext")?.optJSONObject(0)?.optInt("port", 443)
                    ?: ob.optJSONObject("settings")
                        ?.optJSONArray("servers")?.optJSONObject(0)?.optInt("port", 443)
                    ?: 443

                val tag = ob.optString("tag").ifBlank { "${protocol.displayName} $host:$port" }
                val transport = ob.optJSONObject("transport")?.optString("type")
                    ?: ob.optJSONObject("streamSettings")?.optString("network")
                    ?: "tcp"
                val tlsObj = ob.optJSONObject("tls")
                    ?: ob.optJSONObject("streamSettings")?.optJSONObject("tlsSettings")
                val sni = tlsObj?.optString("server_name")
                    ?.ifBlank { tlsObj.optString("serverName") } ?: ""
                val security = when {
                    ob.optJSONObject("tls")?.optJSONObject("reality")?.optBoolean("enabled") == true -> "reality"
                    ob.optJSONObject("tls")?.optBoolean("enabled") == true -> "tls"
                    ob.optJSONObject("streamSettings")?.optString("security")?.isNotBlank() == true ->
                        ob.optJSONObject("streamSettings")!!.optString("security")
                    else -> "none"
                }

                val geo = GeoCountryHelper.detect(tag, host)
                result.add(
                    ServerEntity(
                        name = tag.take(80),
                        protocol = protocol.displayName,
                        host = host,
                        port = port,
                        rawUri = ob.toString(),
                        endpointHash = sha256("${protocol.name}|$host|$port|$transport|$security|$sni"),
                        countryCode = geo.code,
                        countryNameFa = geo.nameFa,
                        transport = transport.lowercase(),
                        security = security.lowercase(),
                        sni = sni,
                        subscriptionId = subscriptionId
                    )
                )
            }
        }
        return result
    }

    private fun parseClashYaml(yamlText: String, subscriptionId: Long?): List<ServerEntity> {
        val result = mutableListOf<ServerEntity>()
        val lines = yamlText.lines()
        var inProxies = false
        val currentMap = mutableMapOf<String, String>()

        fun flushCurrent() {
            if (currentMap.isEmpty()) return
            val protocol = VpnProtocol.fromString(currentMap["type"])
            val host = currentMap["server"]?.trim().orEmpty()
            val port = currentMap["port"]?.toIntOrNull() ?: 443
            if (protocol != VpnProtocol.UNKNOWN && host.isNotEmpty() && port in 1..65535) {
                val name = currentMap["name"]?.trim().orEmpty()
                    .ifEmpty { "${protocol.displayName} $host:$port" }
                val transport = currentMap["network"]?.lowercase() ?: "tcp"
                val sni = currentMap["servername"] ?: currentMap["sni"] ?: ""
                val security = if (currentMap["tls"].equals("true", ignoreCase = true)) "tls" else "none"
                val geo = GeoCountryHelper.detect(name, host)
                result.add(
                    ServerEntity(
                        name = name.take(80),
                        protocol = protocol.displayName,
                        host = host,
                        port = port,
                        rawUri = "${protocol.schemePrefix}$host:$port#$name",
                        endpointHash = sha256("${protocol.name}|$host|$port|$transport|$security|$sni"),
                        countryCode = geo.code,
                        countryNameFa = geo.nameFa,
                        transport = transport,
                        security = security,
                        sni = sni,
                        subscriptionId = subscriptionId
                    )
                )
            }
            currentMap.clear()
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.equals("proxies:", ignoreCase = true)) {
                inProxies = true
                continue
            }
            if (!inProxies) continue
            if (rawLine.isNotEmpty() && !rawLine[0].isWhitespace() && !trimmed.startsWith("-")) {
                flushCurrent()
                break
            }
            if (trimmed.startsWith("- {") && trimmed.endsWith("}")) {
                flushCurrent()
                val inner = trimmed.removePrefix("- {").removeSuffix("}")
                inner.split(",").forEach { pair ->
                    val k = pair.substringBefore(":").trim()
                    val v = pair.substringAfter(":", "").trim().trim('"', '\'')
                    if (k.isNotEmpty()) currentMap[k] = v
                }
                flushCurrent()
            } else if (trimmed.startsWith("- ")) {
                flushCurrent()
                val afterDash = trimmed.removePrefix("- ").trim()
                if (afterDash.contains(":")) {
                    val k = afterDash.substringBefore(":").trim()
                    val v = afterDash.substringAfter(":").trim().trim('"', '\'')
                    currentMap[k] = v
                }
            } else if (trimmed.contains(":")) {
                val k = trimmed.substringBefore(":").trim()
                val v = trimmed.substringAfter(":").trim().trim('"', '\'')
                currentMap[k] = v
            }
        }
        flushCurrent()
        return result
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&")
            .mapNotNull { part ->
                val idx = part.indexOf("=")
                if (idx <= 0) null
                else decodeUrl(part.substring(0, idx)) to decodeUrl(part.substring(idx + 1))
            }.toMap()
    }

    private fun decodeUrl(value: String): String {
        return runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)
    }

    private fun containsKnownScheme(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("vless://") ||
            lower.contains("vmess://") ||
            lower.contains("trojan://") ||
            lower.contains("ss://") ||
            lower.contains("hysteria2://") ||
            lower.contains("hy2://") ||
            lower.contains("tuic://") ||
            lower.contains("wg://") ||
            lower.contains("wireguard://")
    }

    fun decodeBase64Safe(input: String): String? {
        return runCatching {
            val cleaned = input.replace("\n", "").replace("\r", "").replace(" ", "")
                .replace('-', '+').replace('_', '/')
            val padded = when (cleaned.length % 4) {
                2 -> "$cleaned=="
                3 -> "$cleaned="
                else -> cleaned
            }
            String(Base64.getDecoder().decode(padded), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun deduplicate(list: List<ServerEntity>): List<ServerEntity> {
        return list.distinctBy { it.endpointHash }
    }
}

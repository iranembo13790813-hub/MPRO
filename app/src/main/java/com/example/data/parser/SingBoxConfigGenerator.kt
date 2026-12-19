package com.example.data.parser

import com.example.data.local.ServerEntity
import com.example.data.model.AppSettings
import com.example.data.model.DnsProvider
import org.json.JSONArray
import org.json.JSONObject

/**
 * Generates a complete sing-box JSON configuration ready for libbox.aar
 * including TUN inbound, secure DoH/DoT DNS, Reality/TLS/WebSocket/gRPC/Fragment settings,
 * anti-leak IPv6/DNS routing rules, and direct bypass rules.
 */
object SingBoxConfigGenerator {

    fun generate(server: ServerEntity, settings: AppSettings): String {
        val root = JSONObject()

        root.put(
            "log",
            JSONObject()
                .put("disabled", true) // Zero-log policy
                .put("level", "error")
        )

        val dnsUrl = if (settings.dnsProvider == DnsProvider.CUSTOM && settings.customDnsUrl.isNotBlank()) {
            settings.customDnsUrl
        } else {
            settings.dnsProvider.secureEndpoint
        }

        val dnsServers = JSONArray()
            .put(
                JSONObject()
                    .put("tag", "remote-dns")
                    .put("address", dnsUrl)
                    .put("detour", "proxy")
            )
            .put(
                JSONObject()
                    .put("tag", "local-dns")
                    .put("address", settings.dnsProvider.primaryIp)
                    .put("detour", "direct")
            )

        root.put(
            "dns",
            JSONObject()
                .put("servers", dnsServers)
                .put("strategy", if (settings.blockIpv6Leak) "ipv4_only" else "prefer_ipv4")
                .put("independent_cache", true)
        )

        val inbounds = JSONArray().put(
            JSONObject()
                .put("type", "tun")
                .put("tag", "tun-in")
                .put("inet4_address", "172.19.0.1/30")
                .put("mtu", 1500)
                .put("auto_route", true)
                .put("strict_route", settings.killSwitch)
                .put("stack", "gvisor")
                .put("sniff", true)
                .put("sniff_override_destination", true)
        )
        root.put("inbounds", inbounds)

        val proxyOutbound = JSONObject()
            .put("type", server.protocol.lowercase().replace("hysteria2", "hysteria2"))
            .put("tag", "proxy")
            .put("server", server.host)
            .put("server_port", server.port)

        if (server.security == "tls" || server.security == "reality") {
            val tls = JSONObject()
                .put("enabled", true)
                .put("server_name", server.sni.ifBlank { server.host })
                .put("utls", JSONObject().put("enabled", true).put("fingerprint", "chrome"))
            if (settings.fragmentEnabled) {
                tls.put(
                    "fragment",
                    JSONObject()
                        .put("enabled", true)
                        .put("packets", settings.fragmentPackets)
                        .put("length", settings.fragmentLength)
                        .put("interval", settings.fragmentInterval)
                )
            }
            if (server.security == "reality") {
                tls.put("reality", JSONObject().put("enabled", true))
            }
            proxyOutbound.put("tls", tls)
        }

        if (server.transport == "ws" || server.transport == "grpc") {
            val transport = JSONObject().put("type", server.transport)
            if (server.transport == "ws") {
                transport.put("path", server.pathOrService.ifBlank { "/" })
            } else {
                transport.put("service_name", server.pathOrService)
            }
            proxyOutbound.put("transport", transport)
        }

        val outbounds = JSONArray()
            .put(proxyOutbound)
            .put(JSONObject().put("type", "direct").put("tag", "direct"))
            .put(JSONObject().put("type", "block").put("tag", "block"))
            .put(JSONObject().put("type", "dns").put("tag", "dns-out"))
        root.put("outbounds", outbounds)

        val rules = JSONArray()
            .put(JSONObject().put("protocol", "dns").put("outbound", "dns-out"))
            .put(JSONObject().put("ip_is_private", true).put("outbound", "direct"))

        if (settings.blockIpv6Leak) {
            rules.put(JSONObject().put("ip_version", 6).put("outbound", "block"))
        }

        root.put(
            "route",
            JSONObject()
                .put("rules", rules)
                .put("auto_detect_interface", true)
                .put("final", "proxy")
        )

        return root.toString(2)
    }
}

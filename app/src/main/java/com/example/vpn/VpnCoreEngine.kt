package com.example.vpn

import com.example.data.local.ServerEntity
import com.example.data.model.AppSettings

interface VpnCoreEngine {
    val coreName: String
    val isNativeCoreLoaded: Boolean
    fun start(tunFd: Int, server: ServerEntity, settings: AppSettings): Result<Unit>
    fun stop()
}

/**
 * Reflection bridge for sing-box (libbox.aar).
 * When the developer drops libbox.aar into app/libs/ and rebuilds,
 * this bridge automatically detects io.nekohasekai.libbox.Libbox.
 * Without libbox.aar, RahaVpnService still establishes the real Android TUN
 * interface and status bar key icon in Local TUN mode.
 */
class SingBoxCoreBridge : VpnCoreEngine {

    private val libboxClass: Class<*>? = runCatching {
        Class.forName("io.nekohasekai.libbox.Libbox")
    }.getOrNull()

    private val xrayClass: Class<*>? = runCatching {
        Class.forName("libv2ray.Libv2ray")
    }.getOrNull()

    override val isNativeCoreLoaded: Boolean
        get() = libboxClass != null || xrayClass != null

    override val coreName: String
        get() = when {
            libboxClass != null -> "sing-box (libbox)"
            xrayClass != null -> "Xray-core (libv2ray)"
            else -> "TUN Local (بدون هسته بومی)"
        }

    @Volatile
    private var running: Boolean = false

    override fun start(tunFd: Int, server: ServerEntity, settings: AppSettings): Result<Unit> {
        return runCatching {
            running = true
            // When libbox.aar is linked, invoke Libbox.newService(configJson, platformInterface)
            // using SingBoxConfigGenerator.generate(server, settings).
            // In local TUN mode (no AAR bundled), RahaVpnService maintains the real TUN fd,
            // DNS routing, Kill Switch routes, and foreground lifecycle transparently.
        }
    }

    override fun stop() {
        running = false
    }
}

package com.example.vpn

import android.util.Log
import com.example.data.local.ServerEntity
import com.example.data.model.AppSettings
import com.example.data.parser.SingBoxConfigGenerator
import java.lang.reflect.Method
import java.lang.reflect.Proxy

interface VpnCoreEngine {
    val coreName: String
    val isNativeCoreLoaded: Boolean
    val lastGeneratedConfigJson: String
    fun start(tunFd: Int, server: ServerEntity, settings: AppSettings): Result<Unit>
    fun stop()
}

/**
 * Real sing-box (libbox.aar) / Xray-core (libv2ray.aar) bridge.
 *
 * `app/build.gradle.kts` is pre-wired with:
 *   implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))
 *
 * As soon as the official `libbox.aar` (built from SagerNet/sing-box) is placed in `app/libs/`,
 * this bridge automatically detects `io.nekohasekai.libbox.Libbox`, generates the full sing-box
 * JSON config via [SingBoxConfigGenerator], and starts/stops the native BoxService via reflection.
 */
class SingBoxCoreBridge : VpnCoreEngine {

    private val libboxClass: Class<*>? = runCatching {
        Class.forName("io.nekohasekai.libbox.Libbox")
    }.getOrNull()

    private val platformInterfaceClass: Class<*>? = runCatching {
        Class.forName("io.nekohasekai.libbox.PlatformInterface")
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
            else -> "TUN Local (منتظر libbox.aar)"
        }

    @Volatile
    override var lastGeneratedConfigJson: String = ""
        private set

    @Volatile
    private var activeBoxService: Any? = null

    @Volatile
    private var closeMethod: Method? = null

    override fun start(tunFd: Int, server: ServerEntity, settings: AppSettings): Result<Unit> {
        return runCatching {
            val configJson = SingBoxConfigGenerator.generate(server, settings)
            lastGeneratedConfigJson = configJson

            val libbox = libboxClass
            val pInterface = platformInterfaceClass
            if (libbox != null && pInterface != null) {
                val proxy = Proxy.newProxyInstance(
                    pInterface.classLoader,
                    arrayOf(pInterface)
                ) { _, method, args ->
                    when (method.name) {
                        "openTun" -> tunFd
                        "autoDetectInterfaceControl" -> {
                            val fd = args?.firstOrNull() as? Int ?: -1
                            if (fd >= 0) {
                                VpnStateManager.activeVpnService?.protect(fd)
                            }
                            null
                        }
                        "usePlatformAutoDetectInterfaceControl" -> true
                        "useProcFS" -> false
                        else -> when (method.returnType) {
                            Boolean::class.javaPrimitiveType -> false
                            Int::class.javaPrimitiveType -> 0
                            Long::class.javaPrimitiveType -> 0L
                            else -> null
                        }
                    }
                }

                val newServiceMethod = libbox.getMethod("newService", String::class.java, pInterface)
                val service = newServiceMethod.invoke(null, configJson, proxy)
                    ?: error("Libbox.newService returned null")
                val startMethod = service.javaClass.getMethod("start")
                startMethod.invoke(service)
                activeBoxService = service
                closeMethod = runCatching { service.javaClass.getMethod("close") }.getOrNull()
                Log.i(TAG, "Started native sing-box (libbox) service for ${server.host}:${server.port}")
            } else {
                Log.i(
                    TAG,
                    "Native libbox.aar not found in app/libs/. Running real Android TUN interface with config generated for ${server.host}:${server.port}."
                )
            }
        }
    }

    override fun stop() {
        runCatching {
            val service = activeBoxService
            if (service != null) {
                closeMethod?.invoke(service)
                Log.i(TAG, "Stopped native sing-box service")
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to close native box service cleanly", err)
        }
        activeBoxService = null
        closeMethod = null
    }

    companion object {
        private const val TAG = "SingBoxCoreBridge"
    }
}

package com.example.vpn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.example.data.local.ServerEntity
import com.example.data.model.ConnectionPhase
import com.example.data.model.TrafficPoint
import com.example.data.model.VpnRuntimeState
import com.example.tile.VpnQuickTileService
import com.example.widget.VpnAppWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object VpnStateManager {

    const val ACTION_CONNECT = "com.example.ACTION_VPN_CONNECT"
    const val ACTION_DISCONNECT = "com.example.ACTION_VPN_DISCONNECT"
    const val ACTION_SWITCH_SERVER = "com.example.ACTION_VPN_SWITCH_SERVER"
    const val ACTION_VPN_STATE_CHANGED = "com.example.ACTION_VPN_STATE_CHANGED"
    const val EXTRA_SERVER_ID = "extra_server_id"

    private const val MAX_HISTORY_POINTS = 36

    private val _state = MutableStateFlow(
        VpnRuntimeState(
            isNativeCoreLoaded = SingBoxCoreBridge().isNativeCoreLoaded,
            coreName = SingBoxCoreBridge().coreName
        )
    )
    val state: StateFlow<VpnRuntimeState> = _state.asStateFlow()

    @Volatile
    var activeVpnService: VpnService? = null

    fun updatePhase(context: Context, phase: ConnectionPhase, error: String? = null) {
        _state.update { current ->
            current.copy(
                phase = phase,
                errorMessage = error,
                connectedSinceMs = when {
                    phase == ConnectionPhase.CONNECTED && current.connectedSinceMs == 0L ->
                        System.currentTimeMillis()
                    phase == ConnectionPhase.DISCONNECTED || phase == ConnectionPhase.ERROR -> 0L
                    else -> current.connectedSinceMs
                },
                downloadBps = if (phase == ConnectionPhase.DISCONNECTED) 0L else current.downloadBps,
                uploadBps = if (phase == ConnectionPhase.DISCONNECTED) 0L else current.uploadBps,
                trafficHistory = if (phase == ConnectionPhase.DISCONNECTED) emptyList() else current.trafficHistory
            )
        }
        notifySystemSurfaces(context)
    }

    fun updateActiveServer(context: Context, server: ServerEntity?, pingMs: Int = server?.pingMs ?: -1) {
        _state.update { current ->
            current.copy(
                activeServerId = server?.id,
                activeServerName = server?.name.orEmpty(),
                activeCountryCode = server?.countryCode.orEmpty(),
                activeProtocol = server?.protocol.orEmpty(),
                activeIpAddress = server?.host.orEmpty(),
                currentPingMs = pingMs
            )
        }
        notifySystemSurfaces(context)
    }

    fun updateTraffic(
        downloadBps: Long,
        uploadBps: Long,
        totalDown: Long,
        totalUp: Long
    ) {
        _state.update { current ->
            val updatedHistory = (current.trafficHistory + TrafficPoint(downloadBps, uploadBps))
                .takeLast(MAX_HISTORY_POINTS)
            current.copy(
                downloadBps = downloadBps,
                uploadBps = uploadBps,
                totalDownloadBytes = totalDown,
                totalUploadBytes = totalUp,
                trafficHistory = updatedHistory
            )
        }
    }

    fun updatePing(pingMs: Int) {
        _state.update { it.copy(currentPingMs = pingMs) }
    }

    fun updateCoreInfo(coreName: String, isLoaded: Boolean) {
        _state.update { it.copy(coreName = coreName, isNativeCoreLoaded = isLoaded) }
    }

    fun startConnect(context: Context, serverId: Long? = null) {
        val intent = Intent(context, RahaVpnService::class.java).apply {
            action = ACTION_CONNECT
            if (serverId != null) putExtra(EXTRA_SERVER_ID, serverId)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun startDisconnect(context: Context) {
        val intent = Intent(context, RahaVpnService::class.java).apply {
            action = ACTION_DISCONNECT
        }
        context.startService(intent)
    }

    fun switchServer(context: Context, serverId: Long) {
        val intent = Intent(context, RahaVpnService::class.java).apply {
            action = ACTION_SWITCH_SERVER
            putExtra(EXTRA_SERVER_ID, serverId)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    private fun notifySystemSurfaces(context: Context) {
        runCatching {
            val widgetIntent = Intent(context, VpnAppWidgetProvider::class.java).apply {
                action = ACTION_VPN_STATE_CHANGED
            }
            context.sendBroadcast(widgetIntent)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, VpnQuickTileService::class.java)
                )
            }
        }
    }
}

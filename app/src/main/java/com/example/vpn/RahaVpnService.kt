package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.RahaVpnApplication
import com.example.data.local.ServerEntity
import com.example.data.model.AppSettings
import com.example.data.model.ConnectionPhase
import com.example.data.model.DnsProvider
import com.example.data.model.SplitTunnelMode
import com.example.data.parser.GeoCountryHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class RahaVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private var monitorJob: Job? = null
    private var connectJob: Job? = null
    private var coreEngine: VpnCoreEngine = SingBoxCoreBridge()
    private var currentServer: ServerEntity? = null

    override fun onCreate() {
        super.onCreate()
        VpnStateManager.activeVpnService = this
        VpnStateManager.updateCoreInfo(coreEngine.coreName, coreEngine.isNativeCoreLoaded)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            VpnStateManager.ACTION_DISCONNECT -> {
                disconnect()
                return START_NOT_STICKY
            }
            VpnStateManager.ACTION_SWITCH_SERVER -> {
                val targetId = intent.getLongExtra(VpnStateManager.EXTRA_SERVER_ID, -1L).takeIf { it > 0L }
                connect(targetId, isSwitch = true)
            }
            VpnStateManager.ACTION_CONNECT, null -> {
                val targetId = intent?.getLongExtra(VpnStateManager.EXTRA_SERVER_ID, -1L)?.takeIf { it > 0L }
                connect(targetId, isSwitch = false)
            }
        }
        return START_STICKY
    }

    private fun connect(requestedServerId: Long?, isSwitch: Boolean) {
        connectJob?.cancel()
        startForeground(NOTIFICATION_ID, buildNotification(ConnectionPhase.CONNECTING))
        VpnStateManager.updatePhase(
            this,
            if (isSwitch) ConnectionPhase.RECONNECTING else ConnectionPhase.CONNECTING
        )

        connectJob = serviceScope.launch {
            val container = (application as RahaVpnApplication).container
            val settings = container.settingsDataStore.currentSettings()

            val server = resolveTargetServer(requestedServerId, settings)
            if (server == null) {
                VpnStateManager.updatePhase(
                    this@RahaVpnService,
                    ConnectionPhase.ERROR,
                    "هیچ سروری در لیست وجود ندارد. ابتدا یک اشتراک یا کانفیگ اضافه کنید."
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }

            currentServer = server
            container.settingsDataStore.setSelectedServerId(server.id)
            VpnStateManager.updateActiveServer(this@RahaVpnService, server)

            try {
                // Establish real Android TUN interface (shows real system key icon in status bar)
                closeTun()
                val fd = establishTunInterface(server, settings)
                if (fd == null) {
                    VpnStateManager.updatePhase(
                        this@RahaVpnService,
                        ConnectionPhase.ERROR,
                        "مجوز ایجاد تونل VPN صادر نشد."
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                }
                tunInterface = fd

                coreEngine.start(fd.fd, server, settings).getOrThrow()

                VpnStateManager.updatePhase(this@RahaVpnService, ConnectionPhase.CONNECTED)
                updateNotification(ConnectionPhase.CONNECTED)
                startTrafficAndHealthMonitor(settings)
            } catch (ex: Exception) {
                if (settings.autoFailover) {
                    attemptFailover(server.id, settings)
                } else {
                    VpnStateManager.updatePhase(
                        this@RahaVpnService,
                        ConnectionPhase.ERROR,
                        ex.localizedMessage ?: "خطا در برقراری تونل"
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    private suspend fun resolveTargetServer(
        requestedServerId: Long?,
        settings: AppSettings
    ): ServerEntity? {
        val repo = (application as RahaVpnApplication).container.serverRepository
        if (requestedServerId != null) {
            repo.getServerById(requestedServerId)?.let { return it }
        }
        if (!settings.autoMode && settings.selectedServerId != null) {
            repo.getServerById(settings.selectedServerId)?.let { return it }
        }
        return repo.getBestServer(preferredProtocol = settings.preferredProtocol?.displayName)
            ?: settings.selectedServerId?.let { repo.getServerById(it) }
    }

    private fun establishTunInterface(server: ServerEntity, settings: AppSettings): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession("RahaVPN - ${server.name}")
            .setMtu(1500)
            .addAddress("172.19.0.1", 30)
            .addRoute("0.0.0.0", 0)
            .setBlocking(false)

        val dnsIp = when (settings.dnsProvider) {
            DnsProvider.CUSTOM -> "1.1.1.1"
            else -> settings.dnsProvider.primaryIp
        }
        builder.addDnsServer(dnsIp)

        // Prevent IPv6 leak by routing IPv6 inside TUN when enabled
        if (settings.blockIpv6Leak) {
            runCatching {
                builder.addAddress("fdfe:dcba:9876::1", 126)
                builder.addRoute("::", 0)
            }
        }

        // Split Tunneling
        val selectedApps = settings.splitTunnelPackages
        if (selectedApps.isNotEmpty()) {
            when (settings.splitTunnelMode) {
                SplitTunnelMode.BYPASS_SELECTED -> {
                    runCatching { builder.addDisallowedApplication(packageName) }
                    selectedApps.forEach { pkg ->
                        if (pkg != packageName) {
                            runCatching { builder.addDisallowedApplication(pkg) }
                        }
                    }
                }
                SplitTunnelMode.PROXY_ONLY_SELECTED -> {
                    selectedApps.forEach { pkg ->
                        if (pkg != packageName) {
                            runCatching { builder.addAllowedApplication(pkg) }
                        }
                    }
                }
            }
        } else {
            runCatching { builder.addDisallowedApplication(packageName) }
        }

        val configureIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.setConfigureIntent(configureIntent)

        return builder.establish()
    }

    private fun startTrafficAndHealthMonitor(settings: AppSettings) {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val container = (application as RahaVpnApplication).container
            var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            val baseRx = prevRx
            val baseTx = prevTx
            var ticks = 0
            var consecutiveProbeFails = 0

            while (isActive && VpnStateManager.state.value.phase == ConnectionPhase.CONNECTED) {
                delay(1000L)
                val nowRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val nowTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val dlBps = (nowRx - prevRx).coerceAtLeast(0L)
                val ulBps = (nowTx - prevTx).coerceAtLeast(0L)
                prevRx = nowRx
                prevTx = nowTx

                VpnStateManager.updateTraffic(
                    downloadBps = dlBps,
                    uploadBps = ulBps,
                    totalDown = (nowRx - baseRx).coerceAtLeast(0L),
                    totalUp = (nowTx - baseTx).coerceAtLeast(0L)
                )
                updateNotification(ConnectionPhase.CONNECTED)

                ticks++
                // Real delay health check every 15 seconds for live ping + auto-failover
                if (ticks % 15 == 0) {
                    val server = currentServer ?: continue
                    val probe = container.delayTestEngine.testSingleServer(
                        server = server,
                        testUrl = settings.testUrl,
                        timeoutMs = settings.testTimeoutMs,
                        samples = 1,
                        vpnService = this@RahaVpnService
                    )
                    if (probe.isReachable) {
                        consecutiveProbeFails = 0
                        VpnStateManager.updatePing(probe.avgPingMs)
                        container.serverRepository.saveTestResult(probe, 0)
                    } else {
                        consecutiveProbeFails++
                        if (settings.autoFailover && consecutiveProbeFails >= 3) {
                            attemptFailover(server.id, settings)
                            break
                        }
                    }
                }
            }
        }
    }

    private suspend fun attemptFailover(failedServerId: Long, settings: AppSettings) {
        val repo = (application as RahaVpnApplication).container.serverRepository
        VpnStateManager.updatePhase(this, ConnectionPhase.RECONNECTING)
        updateNotification(ConnectionPhase.RECONNECTING)
        val fallback = repo.getBestServer(
            excludeId = failedServerId,
            preferredProtocol = settings.preferredProtocol?.displayName
        )
        if (fallback != null) {
            delay(1000L)
            connect(fallback.id, isSwitch = true)
        } else {
            VpnStateManager.updatePhase(
                this,
                ConnectionPhase.ERROR,
                "اتصال قطع شد و سرور جایگزین فعالی یافت نشد."
            )
            disconnect()
        }
    }

    private fun disconnect() {
        connectJob?.cancel()
        monitorJob?.cancel()
        VpnStateManager.updatePhase(this, ConnectionPhase.DISCONNECTING)
        coreEngine.stop()
        closeTun()
        currentServer = null
        VpnStateManager.updateActiveServer(this, null)
        VpnStateManager.updatePhase(this, ConnectionPhase.DISCONNECTED)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun closeTun() {
        runCatching { tunInterface?.close() }
        tunInterface = null
    }

    override fun onRevoke() {
        disconnect()
        super.onRevoke()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        connectJob?.cancel()
        coreEngine.stop()
        closeTun()
        VpnStateManager.activeVpnService = null
        if (VpnStateManager.state.value.phase != ConnectionPhase.ERROR) {
            VpnStateManager.updatePhase(this, ConnectionPhase.DISCONNECTED)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(phase: ConnectionPhase) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(phase))
    }

    private fun buildNotification(phase: ConnectionPhase): Notification {
        val state = VpnStateManager.state.value
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RahaVpnService::class.java).apply {
                action = VpnStateManager.ACTION_DISCONNECT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val flag = GeoCountryHelper.flagEmoji(state.activeCountryCode)
        val title = when (phase) {
            ConnectionPhase.CONNECTED -> "$flag ${state.activeServerName.ifBlank { getString(R.string.app_name) }}"
            ConnectionPhase.CONNECTING -> getString(R.string.status_connecting)
            ConnectionPhase.RECONNECTING -> getString(R.string.status_reconnecting)
            ConnectionPhase.DISCONNECTING -> getString(R.string.status_disconnecting)
            else -> getString(R.string.app_name)
        }

        val elapsedSec = if (state.connectedSinceMs > 0L) {
            ((System.currentTimeMillis() - state.connectedSinceMs) / 1000L).coerceAtLeast(0L)
        } else 0L
        val duration = formatDuration(elapsedSec)
        val pingText = if (state.currentPingMs > 0) "${state.currentPingMs}ms" else "--"
        val speedText = "↑ ${formatSpeed(state.uploadBps)}  ↓ ${formatSpeed(state.downloadBps)}"

        val body = if (phase == ConnectionPhase.CONNECTED) {
            "پینگ: $pingText • $duration\n$speedText"
        } else {
            state.coreName
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_shield)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(
                R.drawable.ic_vpn_shield,
                getString(R.string.disconnect_action),
                disconnectIntent
            )
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "raha_vpn_tunnel"
        private const val NOTIFICATION_ID = 1042

        fun formatSpeed(bytesPerSec: Long): String {
            return when {
                bytesPerSec >= 1_000_000L -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1_000_000f)
                bytesPerSec >= 1_000L -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1_000f)
                else -> "$bytesPerSec B/s"
            }
        }

        fun formatDuration(totalSeconds: Long): String {
            val h = totalSeconds / 3600
            val m = (totalSeconds % 3600) / 60
            val s = totalSeconds % 60
            return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        }
    }
}

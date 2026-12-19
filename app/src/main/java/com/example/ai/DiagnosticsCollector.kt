package com.example.ai

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.data.model.AppSettings
import com.example.data.repository.ServerRepository
import com.example.vpn.VpnStateManager
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Collects zero-log technical diagnostics inside the app (no traffic/browsing data).
 */
class DiagnosticsCollector(
    private val context: Context,
    private val repository: ServerRepository,
    private val learningStore: NetworkLearningStore
) {

    private val recentEvents = CopyOnWriteArrayList<String>()

    fun recordEvent(event: String) {
        recentEvents.add(event.take(140))
        while (recentEvents.size > MAX_EVENTS) {
            recentEvents.removeAt(0)
        }
    }

    suspend fun collect(settings: AppSettings): AppDiagnosticsSnapshot {
        val state = VpnStateManager.state.value
        val vpnPermGranted = VpnService.prepare(context) == null
        val notifPermGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        val pm = context.getSystemService(PowerManager::class.java)
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false

        val cm = context.getSystemService(ConnectivityManager::class.java)
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val networkType = when {
            caps == null -> "بدون اینترنت"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "دیتای موبایل"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "اترنت"
            else -> "شبکه دیگر"
        }

        val total = repository.getServerCountOnce()
        val tested = repository.getTestedServerCountOnce()
        val reachable = repository.getReachableServerCountOnce()
        val dead = repository.getDeadServerCountOnce()
        val avgPing = repository.getAveragePingOnce()?.toInt() ?: -1
        val minPing = repository.getMinPingOnce() ?: -1

        return AppDiagnosticsSnapshot(
            vpnPhase = state.phase.name,
            lastVpnError = state.errorMessage,
            vpnPermissionGranted = vpnPermGranted,
            notificationPermissionGranted = notifPermGranted,
            batteryOptimizationIgnored = batteryIgnored,
            networkType = networkType,
            isNativeCoreLoaded = state.isNativeCoreLoaded,
            coreName = state.coreName,
            totalIps = total,
            testedIps = tested,
            reachableIps = reachable,
            deadIps = dead,
            avgPingMs = avgPing,
            minPingMs = minPing,
            dnsProvider = settings.dnsProvider.name,
            killSwitch = settings.killSwitch,
            blockIpv6Leak = settings.blockIpv6Leak,
            autoFailover = settings.autoFailover,
            fragmentEnabled = settings.fragmentEnabled,
            fragmentLength = settings.fragmentLength,
            preferredProtocol = settings.preferredProtocol?.displayName ?: "AUTO",
            testConcurrency = settings.testConcurrency,
            testTimeoutMs = settings.testTimeoutMs,
            testUrl = settings.testUrl,
            splitTunnelCount = settings.splitTunnelPackages.size,
            learningContext = learningStore.currentSummary().toPromptContext(),
            recentEvents = recentEvents.toList()
        )
    }

    companion object {
        private const val MAX_EVENTS = 12
    }
}

package com.example.ui.auth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ServerEntity
import com.example.data.model.AppSettings
import com.example.data.model.DnsProvider
import com.example.data.model.ThemeMode
import com.example.data.model.VpnProtocol
import com.example.data.preferences.SettingsDataStore
import com.example.data.remote.CloudPreferences
import com.example.data.remote.CloudServer
import com.example.data.remote.CloudSubscription
import com.example.data.remote.CloudSyncRepository
import com.example.data.repository.ServerRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

class CloudSyncViewModel(
    private val cloudRepository: CloudSyncRepository,
    private val serverRepository: ServerRepository,
    private val settingsStore: SettingsDataStore,
    private val currentUserId: String
) : ViewModel() {

    val cloudServers: StateFlow<CloudUiState<List<CloudServer>>> =
        cloudRepository.observeServers(currentUserId)
            .map<List<CloudServer>, CloudUiState<List<CloudServer>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud servers", rootError)
                emit(CloudUiState.Error(rootError.localizedMessage ?: "خطا در خواندن سرورهای ابری"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    val cloudSubscriptions: StateFlow<CloudUiState<List<CloudSubscription>>> =
        cloudRepository.observeSubscriptions(currentUserId)
            .map<List<CloudSubscription>, CloudUiState<List<CloudSubscription>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud subscriptions", rootError)
                emit(CloudUiState.Error(rootError.localizedMessage ?: "خطا در خواندن اشتراک‌های ابری"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    val cloudPreferences: StateFlow<CloudUiState<CloudPreferences?>> =
        cloudRepository.observePreferences(currentUserId)
            .map<CloudPreferences?, CloudUiState<CloudPreferences?>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud preferences", rootError)
                emit(CloudUiState.Error(rootError.localizedMessage ?: "خطا در خواندن تنظیمات ابری"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudUiState.Loading
            )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun syncToCloud(currentSettings: AppSettings) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = null
            try {
                val localServers = serverRepository.getAllServersOnce()
                val localSubs = serverRepository.getAllSubscriptionsOnce()
                val result = cloudRepository.syncToCloud(
                    userId = currentUserId,
                    servers = localServers,
                    subscriptions = localSubs,
                    settings = currentSettings
                )
                result.onSuccess { summary ->
                    _statusMessage.value =
                        "${summary.uploadedServers} سرور، ${summary.uploadedSubscriptions} اشتراک و تنظیمات در Firebase ذخیره شد."
                }.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "خطا در همگام‌سازی با Firebase"
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun restoreFromCloud() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = null
            try {
                val result = cloudRepository.restoreFromCloud(currentUserId)
                result.onSuccess { bundle ->
                    val entities = bundle.servers.map { cs ->
                        ServerEntity(
                            name = cs.name.ifBlank { cs.host },
                            protocol = cs.protocol.ifBlank { "VLESS" },
                            host = cs.host,
                            port = cs.port.toInt().coerceIn(1, 65535),
                            rawUri = cs.rawUri.ifBlank { "${cs.host}:${cs.port}" },
                            endpointHash = CloudSyncRepository.sha256Hex("${cs.protocol}|${cs.host}|${cs.port}|${cs.rawUri}"),
                            countryCode = cs.countryCode.ifBlank { "UN" },
                            countryNameFa = cs.countryNameFa.ifBlank { "نامشخص" },
                            pingMs = cs.pingMs.toInt(),
                            score = cs.score.toFloat(),
                            isFavorite = cs.favorite
                        )
                    }
                    val addedServers = serverRepository.insertServersFromCloud(entities)

                    var addedSubs = 0
                    for (sub in bundle.subscriptions) {
                        if (serverRepository.upsertSubscriptionFromCloud(sub.name, sub.url, sub.enabled)) {
                            addedSubs++
                        }
                    }

                    bundle.preferences?.let { prefs ->
                        val theme = enumValues<ThemeMode>().firstOrNull { it.name == prefs.themeMode } ?: ThemeMode.DARK
                        val dns = enumValues<DnsProvider>().firstOrNull { it.name == prefs.dnsProvider } ?: DnsProvider.CLOUDFLARE_DOH
                        val proto = if (prefs.preferredProtocol.isBlank()) null else {
                            enumValues<VpnProtocol>().firstOrNull { it.name == prefs.preferredProtocol }
                        }
                        settingsStore.setThemeMode(theme)
                        settingsStore.setDnsProvider(dns)
                        settingsStore.setCustomDnsUrl(prefs.customDnsUrl)
                        settingsStore.setPreferredProtocol(proto)
                        settingsStore.setKillSwitch(prefs.killSwitch)
                        settingsStore.setBlockIpv6Leak(prefs.blockIpv6Leak)
                        settingsStore.setAutoFailover(prefs.autoFailover)
                        settingsStore.setFragmentEnabled(prefs.fragmentEnabled)
                        settingsStore.setFragmentLength(prefs.fragmentLength)
                        settingsStore.setTestConcurrency(prefs.testConcurrency.toInt().coerceIn(50, 200))
                        settingsStore.setTestTimeoutMs(prefs.testTimeoutMs.toInt().coerceIn(1500, 10000))
                        settingsStore.setTestUrl(prefs.testUrl)
                        settingsStore.setAutoUpdateHours(prefs.autoUpdateHours.toInt().coerceIn(0, 72))
                    }

                    val prefsText = if (bundle.preferences != null) "و تنظیمات" else ""
                    _statusMessage.value = "بازیابی انجام شد: $addedServers سرور جدید، $addedSubs اشتراک $prefsText"
                }.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "خطا در بازیابی اطلاعات ابری"
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
            }
        }
    }

    private companion object {
        const val TAG = "CloudSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

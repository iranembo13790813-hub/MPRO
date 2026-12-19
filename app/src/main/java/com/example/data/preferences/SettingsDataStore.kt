package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.DnsProvider
import com.example.data.model.SplitTunnelMode
import com.example.data.model.ThemeMode
import com.example.data.model.VpnProtocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.rahaDataStore: DataStore<Preferences> by preferencesDataStore(name = "raha_vpn_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_MODE = booleanPreferencesKey("auto_mode")
        val AUTO_CONNECT_ON_OPEN = booleanPreferencesKey("auto_connect_on_open")
        val AUTO_FAILOVER = booleanPreferencesKey("auto_failover")
        val CONNECT_ON_BOOT = booleanPreferencesKey("connect_on_boot")
        val KILL_SWITCH = booleanPreferencesKey("kill_switch")
        val BLOCK_IPV6_LEAK = booleanPreferencesKey("block_ipv6_leak")
        val DNS_PROVIDER = stringPreferencesKey("dns_provider")
        val CUSTOM_DNS_URL = stringPreferencesKey("custom_dns_url")
        val PREFERRED_PROTOCOL = stringPreferencesKey("preferred_protocol")
        val FRAGMENT_ENABLED = booleanPreferencesKey("fragment_enabled")
        val FRAGMENT_PACKETS = stringPreferencesKey("fragment_packets")
        val FRAGMENT_LENGTH = stringPreferencesKey("fragment_length")
        val FRAGMENT_INTERVAL = stringPreferencesKey("fragment_interval")
        val SPLIT_TUNNEL_MODE = stringPreferencesKey("split_tunnel_mode")
        val SPLIT_TUNNEL_PACKAGES = stringSetPreferencesKey("split_tunnel_packages")
        val TEST_CONCURRENCY = intPreferencesKey("test_concurrency")
        val TEST_TIMEOUT_MS = intPreferencesKey("test_timeout_ms")
        val TEST_URL = stringPreferencesKey("test_url")
        val AUTO_UPDATE_HOURS = intPreferencesKey("auto_update_hours")
        val SELECTED_SERVER_ID = longPreferencesKey("selected_server_id")
    }

    val settingsFlow: Flow<AppSettings> = context.rahaDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.DARK
        val dns = prefs[Keys.DNS_PROVIDER]?.let { runCatching { DnsProvider.valueOf(it) }.getOrNull() }
            ?: DnsProvider.CLOUDFLARE_DOH
        val splitMode = prefs[Keys.SPLIT_TUNNEL_MODE]?.let {
            runCatching { SplitTunnelMode.valueOf(it) }.getOrNull()
        } ?: SplitTunnelMode.BYPASS_SELECTED
        val protocolRaw = prefs[Keys.PREFERRED_PROTOCOL]
        val preferredProtocol = if (protocolRaw.isNullOrBlank() || protocolRaw == "AUTO") {
            null
        } else {
            VpnProtocol.fromString(protocolRaw).takeIf { it != VpnProtocol.UNKNOWN }
        }
        val selectedId = prefs[Keys.SELECTED_SERVER_ID]?.takeIf { it > 0L }

        AppSettings(
            themeMode = theme,
            autoMode = prefs[Keys.AUTO_MODE] ?: true,
            autoConnectOnOpen = prefs[Keys.AUTO_CONNECT_ON_OPEN] ?: false,
            autoFailover = prefs[Keys.AUTO_FAILOVER] ?: true,
            connectOnBoot = prefs[Keys.CONNECT_ON_BOOT] ?: false,
            killSwitch = prefs[Keys.KILL_SWITCH] ?: true,
            blockIpv6Leak = prefs[Keys.BLOCK_IPV6_LEAK] ?: true,
            dnsProvider = dns,
            customDnsUrl = prefs[Keys.CUSTOM_DNS_URL] ?: "https://1.1.1.1/dns-query",
            preferredProtocol = preferredProtocol,
            fragmentEnabled = prefs[Keys.FRAGMENT_ENABLED] ?: true,
            fragmentPackets = prefs[Keys.FRAGMENT_PACKETS] ?: "tlshello",
            fragmentLength = prefs[Keys.FRAGMENT_LENGTH] ?: "100-200",
            fragmentInterval = prefs[Keys.FRAGMENT_INTERVAL] ?: "10-20",
            splitTunnelMode = splitMode,
            splitTunnelPackages = prefs[Keys.SPLIT_TUNNEL_PACKAGES] ?: emptySet(),
            testConcurrency = (prefs[Keys.TEST_CONCURRENCY] ?: 80).coerceIn(50, 200),
            testTimeoutMs = (prefs[Keys.TEST_TIMEOUT_MS] ?: 4000).coerceIn(1500, 10000),
            testUrl = prefs[Keys.TEST_URL] ?: "https://www.gstatic.com/generate_204",
            autoUpdateHours = (prefs[Keys.AUTO_UPDATE_HOURS] ?: 6).coerceIn(0, 72),
            selectedServerId = selectedId
        )
    }

    suspend fun currentSettings(): AppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.rahaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoMode(enabled: Boolean) {
        context.rahaDataStore.edit { it[Keys.AUTO_MODE] = enabled }
    }

    suspend fun setAutoConnectOnOpen(enabled: Boolean) {
        context.rahaDataStore.edit { it[Keys.AUTO_CONNECT_ON_OPEN] = enabled }
    }

    suspend fun setAutoFailover(enabled: Boolean) {
        context.rahaDataStore.edit { it[Keys.AUTO_FAILOVER] = enabled }
    }

    suspend fun setConnectOnBoot(enabled: Boolean) {
        context.rahaDataStore.edit { it[Keys.CONNECT_ON_BOOT] = enabled }
    }

    suspend fun setKillSwitch(enabled: Boolean) {
        context.rahaDataStore.edit { it[Keys.KILL_SWITCH] = enabled }
    }

    suspend fun setBlockIpv6Leak(enabled: Boolean) {
        context.rahaDataStore.edit { it[Keys.BLOCK_IPV6_LEAK] = enabled }
    }

    suspend fun setDnsProvider(provider: DnsProvider) {
        context.rahaDataStore.edit { it[Keys.DNS_PROVIDER] = provider.name }
    }

    suspend fun setCustomDnsUrl(url: String) {
        context.rahaDataStore.edit { it[Keys.CUSTOM_DNS_URL] = url.trim() }
    }

    suspend fun setPreferredProtocol(protocol: VpnProtocol?) {
        context.rahaDataStore.edit {
            it[Keys.PREFERRED_PROTOCOL] = protocol?.name ?: "AUTO"
        }
    }

    suspend fun setFragmentEnabled(enabled: Boolean) {
        context.rahaDataStore.edit { it[Keys.FRAGMENT_ENABLED] = enabled }
    }

    suspend fun setFragmentLength(length: String) {
        context.rahaDataStore.edit { it[Keys.FRAGMENT_LENGTH] = length.trim() }
    }

    suspend fun setFragmentInterval(interval: String) {
        context.rahaDataStore.edit { it[Keys.FRAGMENT_INTERVAL] = interval.trim() }
    }

    suspend fun setSplitTunnelMode(mode: SplitTunnelMode) {
        context.rahaDataStore.edit { it[Keys.SPLIT_TUNNEL_MODE] = mode.name }
    }

    suspend fun setSplitTunnelPackages(packages: Set<String>) {
        context.rahaDataStore.edit { it[Keys.SPLIT_TUNNEL_PACKAGES] = packages }
    }

    suspend fun setTestConcurrency(value: Int) {
        context.rahaDataStore.edit { it[Keys.TEST_CONCURRENCY] = value.coerceIn(50, 200) }
    }

    suspend fun setTestTimeoutMs(value: Int) {
        context.rahaDataStore.edit { it[Keys.TEST_TIMEOUT_MS] = value.coerceIn(1500, 10000) }
    }

    suspend fun setTestUrl(url: String) {
        context.rahaDataStore.edit { it[Keys.TEST_URL] = url.trim() }
    }

    suspend fun setAutoUpdateHours(hours: Int) {
        context.rahaDataStore.edit { it[Keys.AUTO_UPDATE_HOURS] = hours.coerceIn(0, 72) }
    }

    suspend fun setSelectedServerId(id: Long?) {
        context.rahaDataStore.edit {
            if (id == null) it.remove(Keys.SELECTED_SERVER_ID)
            else it[Keys.SELECTED_SERVER_ID] = id
        }
    }
}

package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.DnsProvider
import com.example.data.model.InstalledAppInfo
import com.example.data.model.SplitTunnelMode
import com.example.data.model.ThemeMode
import com.example.data.model.VpnProtocol
import com.example.ui.components.CloudAccountCard
import com.example.ui.theme.LocalRahaColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    installedApps: List<InstalledAppInfo>,
    onLoadInstalledApps: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAutoConnect: (Boolean) -> Unit,
    onSetAutoFailover: (Boolean) -> Unit,
    onSetConnectOnBoot: (Boolean) -> Unit,
    onSetKillSwitch: (Boolean) -> Unit,
    onSetBlockIpv6: (Boolean) -> Unit,
    onSetDnsProvider: (DnsProvider) -> Unit,
    onSetCustomDnsUrl: (String) -> Unit,
    onSetPreferredProtocol: (VpnProtocol?) -> Unit,
    onSetFragmentEnabled: (Boolean) -> Unit,
    onSetFragmentLength: (String) -> Unit,
    onSetSplitTunnelMode: (SplitTunnelMode) -> Unit,
    onToggleSplitApp: (String) -> Unit,
    onSetTestConcurrency: (Int) -> Unit,
    onSetTestTimeoutMs: (Int) -> Unit,
    onSetTestUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rahaColors = LocalRahaColors.current
    var showSplitSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium
            )
        }

        // Firebase Cloud Sync & Google Sign-In
        item {
            CloudAccountCard(settings = settings)
        }

        // Appearance
        item {
            SettingsCard(title = stringResource(R.string.section_appearance)) {
                Text(
                    text = stringResource(R.string.theme_mode),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.displayNameFa) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Connection & Security
        item {
            SettingsCard(title = stringResource(R.string.section_connection)) {
                SettingSwitchRow(
                    title = stringResource(R.string.auto_connect_label),
                    checked = settings.autoConnectOnOpen,
                    onCheckedChange = onSetAutoConnect
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = rahaColors.cardBorder)
                SettingSwitchRow(
                    title = stringResource(R.string.auto_failover_label),
                    checked = settings.autoFailover,
                    onCheckedChange = onSetAutoFailover
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = rahaColors.cardBorder)
                SettingSwitchRow(
                    title = stringResource(R.string.connect_on_boot_label),
                    checked = settings.connectOnBoot,
                    onCheckedChange = onSetConnectOnBoot
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = rahaColors.cardBorder)
                SettingSwitchRow(
                    title = stringResource(R.string.kill_switch_label),
                    checked = settings.killSwitch,
                    onCheckedChange = onSetKillSwitch
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = rahaColors.cardBorder)
                SettingSwitchRow(
                    title = stringResource(R.string.ipv6_leak_label),
                    checked = settings.blockIpv6Leak,
                    onCheckedChange = onSetBlockIpv6
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = rahaColors.cardBorder)
                SettingSwitchRow(
                    title = stringResource(R.string.fragment_enabled_label),
                    checked = settings.fragmentEnabled,
                    onCheckedChange = onSetFragmentEnabled
                )
                if (settings.fragmentEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.fragmentLength,
                        onValueChange = onSetFragmentLength,
                        label = { Text(stringResource(R.string.fragment_length_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.dns_provider_label),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DnsProvider.entries.forEach { dns ->
                        FilterChip(
                            selected = settings.dnsProvider == dns,
                            onClick = { onSetDnsProvider(dns) },
                            label = { Text(dns.displayNameFa) }
                        )
                    }
                }
                if (settings.dnsProvider == DnsProvider.CUSTOM) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.customDnsUrl,
                        onValueChange = onSetCustomDnsUrl,
                        label = { Text("https://... / tls://...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.preferred_protocol_label),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = settings.preferredProtocol == null,
                        onClick = { onSetPreferredProtocol(null) },
                        label = { Text("همه (خودکار)") }
                    )
                    listOf(
                        VpnProtocol.VLESS,
                        VpnProtocol.VMESS,
                        VpnProtocol.TROJAN,
                        VpnProtocol.SHADOWSOCKS,
                        VpnProtocol.HYSTERIA2,
                        VpnProtocol.TUIC,
                        VpnProtocol.WIREGUARD
                    ).forEach { proto ->
                        FilterChip(
                            selected = settings.preferredProtocol == proto,
                            onClick = { onSetPreferredProtocol(proto) },
                            label = { Text(proto.displayName) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = rahaColors.cardBorder)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onLoadInstalledApps()
                            showSplitSheet = true
                        }
                        .padding(vertical = 8.dp)
                        .testTag("open_split_tunneling_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.split_tunneling_label),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = stringResource(R.string.split_tunneling_desc, settings.splitTunnelPackages.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = null)
                }
            }
        }

        // Real Delay Testing
        item {
            SettingsCard(title = stringResource(R.string.section_testing)) {
                Text(
                    text = "${stringResource(R.string.concurrency_label)}: ${settings.testConcurrency} رشته هم‌زمان",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.testConcurrency.toFloat(),
                    onValueChange = { onSetTestConcurrency(it.roundToInt()) },
                    valueRange = 50f..200f,
                    steps = 14
                )

                Text(
                    text = "${stringResource(R.string.timeout_label)}: ${settings.testTimeoutMs} میلی‌ثانیه",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.testTimeoutMs.toFloat(),
                    onValueChange = { onSetTestTimeoutMs((it / 500f).roundToInt() * 500) },
                    valueRange = 1500f..10000f,
                    steps = 16
                )

                OutlinedTextField(
                    value = settings.testUrl,
                    onValueChange = onSetTestUrl,
                    label = { Text(stringResource(R.string.test_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Battery & Zero-Log Privacy
        item {
            SettingsCard(title = stringResource(R.string.section_system)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            runCatching {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            }
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.BatteryChargingFull,
                        contentDescription = null,
                        tint = rahaColors.connected
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.battery_opt_label),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = stringResource(R.string.battery_opt_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = null)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = rahaColors.cardBorder)

                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = rahaColors.connected,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.zero_log_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = rahaColors.connected
                        )
                        Text(
                            text = stringResource(R.string.zero_log_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showSplitSheet) {
        var searchQuery by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showSplitSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.split_tunneling_label),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SplitTunnelMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.splitTunnelMode == mode,
                            onClick = { onSetSplitTunnelMode(mode) },
                            label = { Text(mode.displayNameFa) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("جست‌وجوی برنامه…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                val filteredApps = remember(installedApps, searchQuery) {
                    if (searchQuery.isBlank()) installedApps
                    else installedApps.filter {
                        it.label.contains(searchQuery, ignoreCase = true) ||
                            it.packageName.contains(searchQuery, ignoreCase = true)
                    }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(filteredApps, key = { it.packageName }) { appInfo ->
                        val checked = settings.splitTunnelPackages.contains(appInfo.packageName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleSplitApp(appInfo.packageName) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleSplitApp(appInfo.packageName) }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(appInfo.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    appInfo.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { showSplitSheet = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("بستن")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    val rahaColors = LocalRahaColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, rahaColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

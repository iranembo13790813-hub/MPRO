package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.R
import com.example.data.model.ThemeMode
import com.example.ui.screens.AiDoctorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.theme.RahaVpnTheme

private enum class RahaTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME(R.string.nav_home, Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_tab_home"),
    SERVERS(R.string.nav_servers, Icons.Rounded.Public, Icons.Outlined.Public, "nav_tab_servers"),
    AI_DOCTOR(R.string.nav_ai, Icons.Rounded.Psychology, Icons.Outlined.Psychology, "nav_tab_ai"),
    SUBSCRIPTIONS(R.string.nav_subscriptions, Icons.Rounded.CloudSync, Icons.Outlined.CloudSync, "nav_tab_subs"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_settings")
}

@Composable
fun RahaVpnApp(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val selectedServer by viewModel.selectedServer.collectAsStateWithLifecycle()
    val serverCount by viewModel.serverCount.collectAsStateWithLifecycle()
    val fastServerCount by viewModel.fastServerCount.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val countries by viewModel.countries.collectAsStateWithLifecycle()
    val protocols by viewModel.protocols.collectAsStateWithLifecycle()
    val testProgress by viewModel.testProgress.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val isSyncingSubs by viewModel.isSyncingSubs.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val selectedAiEngine by viewModel.selectedAiEngine.collectAsStateWithLifecycle()
    val learningSummary by viewModel.learningSummary.collectAsStateWithLifecycle()
    val isAiDiscoveringIps by viewModel.isAiDiscoveringIps.collectAsStateWithLifecycle()
    val lastAiDiscoveryNote by viewModel.lastAiDiscoveryNote.collectAsStateWithLifecycle()
    val aiDoctorState by viewModel.aiDoctorState.collectAsStateWithLifecycle()
    val aiChatMessages by viewModel.aiChatMessages.collectAsStateWithLifecycle()
    val isAiChatBusy by viewModel.isAiChatBusy.collectAsStateWithLifecycle()
    val aiChatError by viewModel.aiChatError.collectAsStateWithLifecycle()
    val pagedServers = viewModel.pagedServers.collectAsLazyPagingItems()

    var currentTab by rememberSaveable { mutableStateOf(RahaTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = currentTab != RahaTab.HOME) {
        currentTab = RahaTab.HOME
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.connectAfterPermissionGranted()
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val darkTheme = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    RahaVpnTheme(darkTheme = darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 840.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            RahaTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            RahaTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }

                    when (currentTab) {
                        RahaTab.HOME -> HomeScreen(
                            vpnState = vpnState,
                            settings = settings,
                            selectedServer = selectedServer,
                            totalServers = serverCount,
                            fastServers = fastServerCount,
                            testProgress = testProgress,
                            onToggleConnect = {
                                viewModel.toggleConnection { vpnPermissionLauncher.launch(it) }
                            },
                            onScanAndConnectFastest = {
                                viewModel.scanAndConnectFastestIp { vpnPermissionLauncher.launch(it) }
                            },
                            onOpenServers = { currentTab = RahaTab.SERVERS },
                            onOpenAiDoctor = { currentTab = RahaTab.AI_DOCTOR },
                            onToggleAutoMode = { viewModel.setAutoMode(!settings.autoMode) },
                            onQuickTest = { viewModel.testActiveOrBestServer() }
                        )
                        RahaTab.SERVERS -> ServersScreen(
                            pagedServers = pagedServers,
                            filter = filter,
                            countries = countries,
                            protocols = protocols,
                            activeServerId = vpnState.activeServerId,
                            testProgress = testProgress,
                            onQueryChange = viewModel::updateFilterQuery,
                            onToggleFavorites = viewModel::toggleFavoritesFilter,
                            onToggleFast = viewModel::toggleFastFilter,
                            onSelectCountry = viewModel::setCountryFilter,
                            onSelectProtocol = viewModel::setProtocolFilter,
                            onSelectSort = viewModel::setSortOrder,
                            onStartOrStopBatchTest = viewModel::startBatchTest,
                            onConnectServer = { server ->
                                viewModel.selectAndConnectServer(server) {
                                    vpnPermissionLauncher.launch(it)
                                }
                                currentTab = RahaTab.HOME
                            },
                            onTestSingle = viewModel::testSingleServer,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onDeleteServer = viewModel::deleteServer,
                            onImportText = viewModel::importConfigText,
                            onGenerateIpPool = viewModel::generateIpPool
                        )
                        RahaTab.AI_DOCTOR -> AiDoctorScreen(
                            uiState = aiDoctorState,
                            selectedEngine = selectedAiEngine,
                            learningSummary = learningSummary,
                            isDiscoveringIps = isAiDiscoveringIps,
                            lastDiscoveryNote = lastAiDiscoveryNote,
                            chatMessages = aiChatMessages,
                            isChatBusy = isAiChatBusy,
                            chatError = aiChatError,
                            onSelectEngine = viewModel::selectAiEngine,
                            onRunScan = viewModel::runAiDiagnostics,
                            onRunOfflineFallback = viewModel::runOfflineDiagnosticsFallback,
                            onDiscoverIps = {
                                viewModel.discoverAndTestIpsWithAi { vpnPermissionLauncher.launch(it) }
                            },
                            onResetLearning = viewModel::resetAiLearning,
                            onApplyIssueFix = { issue ->
                                viewModel.applyDiagnosticFix(
                                    issue = issue,
                                    onNeedVpnPermission = { vpnPermissionLauncher.launch(it) },
                                    onNeedNotifPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                )
                            },
                            onApplyAllFixes = {
                                viewModel.applyAllDiagnosticFixes(
                                    onNeedVpnPermission = { vpnPermissionLauncher.launch(it) },
                                    onNeedNotifPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                )
                            },
                            onSendChat = viewModel::sendAiChatMessage
                        )
                        RahaTab.SUBSCRIPTIONS -> SubscriptionsScreen(
                            subscriptions = subscriptions,
                            settings = settings,
                            isSyncing = isSyncingSubs,
                            isNativeCoreLoaded = vpnState.isNativeCoreLoaded,
                            coreName = vpnState.coreName,
                            onAddSubscription = viewModel::addSubscription,
                            onToggleSubscription = viewModel::toggleSubscription,
                            onSyncSubscription = viewModel::syncSubscription,
                            onSyncAll = viewModel::syncAllSubscriptions,
                            onDeleteSubscription = viewModel::deleteSubscription,
                            onCleanupServers = viewModel::cleanupServers,
                            onSetAutoUpdateHours = viewModel::setAutoUpdateHours,
                            onGenerateConfigPreview = viewModel::generateActiveSingBoxConfigJson
                        )
                        RahaTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            installedApps = installedApps,
                            onLoadInstalledApps = viewModel::loadInstalledAppsIfNeeded,
                            onSetThemeMode = viewModel::setThemeMode,
                            onSetAutoConnect = viewModel::setAutoConnectOnOpen,
                            onSetAutoFailover = viewModel::setAutoFailover,
                            onSetConnectOnBoot = viewModel::setConnectOnBoot,
                            onSetKillSwitch = viewModel::setKillSwitch,
                            onSetBlockIpv6 = viewModel::setBlockIpv6Leak,
                            onSetDnsProvider = viewModel::setDnsProvider,
                            onSetCustomDnsUrl = viewModel::setCustomDnsUrl,
                            onSetPreferredProtocol = viewModel::setPreferredProtocol,
                            onSetFragmentEnabled = viewModel::setFragmentEnabled,
                            onSetFragmentLength = viewModel::setFragmentLength,
                            onSetSplitTunnelMode = viewModel::setSplitTunnelMode,
                            onToggleSplitApp = viewModel::toggleSplitApp,
                            onSetTestConcurrency = viewModel::setTestConcurrency,
                            onSetTestTimeoutMs = viewModel::setTestTimeoutMs,
                            onSetTestUrl = viewModel::setTestUrl
                        )
                    }
                }
            }
        }
    }
}

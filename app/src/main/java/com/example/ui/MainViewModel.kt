package com.example.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.RahaVpnApplication
import com.example.ai.AiChatMessage
import com.example.ai.AiDoctorUiState
import com.example.ai.AiEngineModel
import com.example.ai.AutoFixAction
import com.example.ai.DiagnosticIssue
import com.example.ai.NetworkLearningSummary
import com.example.ai.OfflineDoctorEngine
import com.example.data.local.ServerEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.model.AppSettings
import com.example.data.model.BatchTestProgress
import com.example.data.model.ConnectionPhase
import com.example.data.model.DnsProvider
import com.example.data.model.InstalledAppInfo
import com.example.data.model.ServerFilter
import com.example.data.model.ServerSortOrder
import com.example.data.model.SplitTunnelMode
import com.example.data.model.ThemeMode
import com.example.data.model.VpnProtocol
import com.example.data.model.VpnRuntimeState
import com.example.data.parser.IpPoolProvider
import com.example.vpn.VpnStateManager
import com.example.worker.SubscriptionSyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "MainViewModel"

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RahaVpnApplication
    private val repo = app.container.serverRepository
    private val settingsStore = app.container.settingsDataStore
    private val delayEngine = app.container.delayTestEngine
    private val learningStore = app.container.learningStore
    private val diagnosticsCollector = app.container.diagnosticsCollector
    private val aiDoctorRepo = app.container.aiDoctorRepository

    private val _filter = MutableStateFlow(ServerFilter())
    val filter: StateFlow<ServerFilter> = _filter.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val vpnState: StateFlow<VpnRuntimeState> = VpnStateManager.state

    val testProgress: StateFlow<BatchTestProgress> = delayEngine.progress

    val pagedServers: Flow<PagingData<ServerEntity>> = _filter
        .flatMapLatest { repo.observePagedServers(it) }
        .cachedIn(viewModelScope)

    val serverCount: StateFlow<Int> = repo.observeServerCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val fastServerCount: StateFlow<Int> = repo.observeFastServerCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val countries: StateFlow<List<String>> = repo.observeCountries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val protocols: StateFlow<List<String>> = repo.observeProtocols()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subscriptions: StateFlow<List<SubscriptionEntity>> = repo.observeSubscriptions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedServer: StateFlow<ServerEntity?> = settings
        .flatMapLatest { s ->
            val id = vpnState.value.activeServerId ?: s.selectedServerId
            if (id != null) repo.observeServerById(id) else kotlinx.coroutines.flow.flowOf(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isSyncingSubs = MutableStateFlow(false)
    val isSyncingSubs: StateFlow<Boolean> = _isSyncingSubs.asStateFlow()

    // AI Doctor & Adaptive Learning state
    private val _selectedAiEngine = MutableStateFlow(AiEngineModel.GEMINI_HYDROGEN)
    val selectedAiEngine: StateFlow<AiEngineModel> = _selectedAiEngine.asStateFlow()

    val learningSummary: StateFlow<NetworkLearningSummary> = learningStore.summaryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NetworkLearningSummary())

    private val _isAiDiscoveringIps = MutableStateFlow(false)
    val isAiDiscoveringIps: StateFlow<Boolean> = _isAiDiscoveringIps.asStateFlow()

    private val _lastAiDiscoveryNote = MutableStateFlow<String?>(null)
    val lastAiDiscoveryNote: StateFlow<String?> = _lastAiDiscoveryNote.asStateFlow()

    private val _aiDoctorState = MutableStateFlow<AiDoctorUiState>(AiDoctorUiState.Idle)
    val aiDoctorState: StateFlow<AiDoctorUiState> = _aiDoctorState.asStateFlow()

    private val _aiChatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiChatMessages: StateFlow<List<AiChatMessage>> = _aiChatMessages.asStateFlow()

    private val _isAiChatBusy = MutableStateFlow(false)
    val isAiChatBusy: StateFlow<Boolean> = _isAiChatBusy.asStateFlow()

    private val _aiChatError = MutableStateFlow<String?>(null)
    val aiChatError: StateFlow<String?> = _aiChatError.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var batchTestJob: Job? = null

    init {
        // Seed real public CDN/Anycast IPv4 pool (untested, pingMs=-1) on first launch so user immediately has IPs to scan
        viewModelScope.launch {
            val seeded = repo.ensureInitialIpPool()
            if (seeded > 0) {
                diagnosticsCollector.recordEvent("استخر اولیه با $seeded IP عمومی بارگذاری شد.")
            }
        }
    }

    fun toggleConnection(onNeedPermission: (Intent) -> Unit) {
        val currentPhase = vpnState.value.phase
        val isActive = currentPhase == ConnectionPhase.CONNECTED ||
            currentPhase == ConnectionPhase.CONNECTING ||
            currentPhase == ConnectionPhase.RECONNECTING

        if (isActive) {
            VpnStateManager.startDisconnect(app)
            diagnosticsCollector.recordEvent("کاربر اتصال VPN را قطع کرد.")
            return
        }

        val prepare = VpnService.prepare(app)
        if (prepare != null) {
            onNeedPermission(prepare)
            return
        }

        viewModelScope.launch {
            if (repo.getServerCountOnce() == 0) {
                repo.ensureInitialIpPool()
            }
            val currentSettings = settingsStore.currentSettings()
            val targetId = if (currentSettings.autoMode) null else currentSettings.selectedServerId
            VpnStateManager.startConnect(app, targetId)
            diagnosticsCollector.recordEvent("شروع اتصال به بهترین IP/سرور")
        }
    }

    fun connectAfterPermissionGranted() {
        viewModelScope.launch {
            if (repo.getServerCountOnce() == 0) {
                repo.ensureInitialIpPool()
            }
            val currentSettings = settingsStore.currentSettings()
            val targetId = if (currentSettings.autoMode) null else currentSettings.selectedServerId
            VpnStateManager.startConnect(app, targetId)
        }
    }

    /**
     * Generates/ensures a rich pool of real public Anycast/CDN IPs, runs concurrent Real Delay probing,
     * ranks them, selects the #1 fastest reachable IP, and automatically connects to it!
     */
    fun scanAndConnectFastestIp(onNeedPermission: (Intent) -> Unit) {
        if (batchTestJob?.isActive == true) {
            batchTestJob?.cancel()
            emitMessage("اسکن IP متوقف شد.")
            return
        }
        batchTestJob = viewModelScope.launch {
            val existingCount = repo.getServerCountOnce()
            if (existingCount < 50) {
                val added = repo.generateAndInsertIpPool(IpPoolProvider.ALL, count = 200, port = 443)
                emitMessage("${added.insertedCount} IP عمومی جدید برای اسکن اضافه شد.")
            }

            val allServers = repo.getAllServersOnce()
            if (allServers.isEmpty()) {
                emitMessage("هیچ IPی برای تست پیدا نشد.")
                return@launch
            }

            val currentSettings = settingsStore.currentSettings()
            emitMessage("در حال تست واقعی ${allServers.size} IP با ${currentSettings.testConcurrency} رشته…")
            diagnosticsCollector.recordEvent("اسکن واقعی ${allServers.size} IP آغاز شد.")

            delayEngine.testBatch(
                servers = allServers,
                concurrency = currentSettings.testConcurrency,
                testUrl = currentSettings.testUrl,
                timeoutMs = currentSettings.testTimeoutMs,
                samplesPerServer = 2
            ) { server, result ->
                repo.saveTestResult(result, server.failCount)
                learningStore.recordTestOutcome(server.host, result.isReachable, result.avgPingMs)
            }

            val best = repo.getBestServer(preferredProtocol = currentSettings.preferredProtocol?.displayName)
                ?: repo.getBestServer()

            if (best == null || best.pingMs <= 0) {
                val msg = "هیچ IP فعالی در این شبکه پاسخ نداد. اتصال اینترنت یا تایم‌اوت را بررسی کنید."
                diagnosticsCollector.recordEvent(msg)
                emitMessage(msg)
                return@launch
            }

            settingsStore.setAutoMode(true)
            settingsStore.setSelectedServerId(best.id)
            VpnStateManager.updateActiveServer(app, best, best.pingMs)
            emitMessage("سریع‌ترین IP یافت شد: ${best.host} (${best.pingMs}ms)")
            diagnosticsCollector.recordEvent("اتصال به سریع‌ترین IP: ${best.host} (${best.pingMs}ms)")

            val prepare = VpnService.prepare(app)
            if (prepare != null) {
                onNeedPermission(prepare)
            } else if (vpnState.value.phase == ConnectionPhase.CONNECTED) {
                VpnStateManager.switchServer(app, best.id)
            } else {
                VpnStateManager.startConnect(app, best.id)
            }
        }
    }

    fun generateIpPool(
        provider: IpPoolProvider,
        count: Int,
        port: Int,
        sni: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repo.generateAndInsertIpPool(
                provider = provider,
                count = count,
                port = port,
                sni = sni
            )
            emitMessage("${res.insertedCount} IP جدید از ${provider.displayNameFa} اضافه شد.")
            diagnosticsCollector.recordEvent("تولید ${res.insertedCount} IP از ${provider.displayNameFa}")
            onDone()
        }
    }

    suspend fun generateActiveSingBoxConfigJson(): String {
        val currentSettings = settingsStore.currentSettings()
        val server = vpnState.value.activeServerId?.let { repo.getServerById(it) }
            ?: currentSettings.selectedServerId?.let { repo.getServerById(it) }
            ?: repo.getBestServer()
            ?: return "// هنوز هیچ IP یا سروری انتخاب نشده است."
        return com.example.data.parser.SingBoxConfigGenerator.generate(server, currentSettings)
    }

    fun selectAndConnectServer(server: ServerEntity, onNeedPermission: (Intent) -> Unit) {
        viewModelScope.launch {
            settingsStore.setAutoMode(false)
            settingsStore.setSelectedServerId(server.id)
            VpnStateManager.updateActiveServer(app, server)

            val prepare = VpnService.prepare(app)
            if (prepare != null) {
                onNeedPermission(prepare)
                return@launch
            }
            if (vpnState.value.phase == ConnectionPhase.CONNECTED ||
                vpnState.value.phase == ConnectionPhase.CONNECTING
            ) {
                VpnStateManager.switchServer(app, server.id)
            } else {
                VpnStateManager.startConnect(app, server.id)
            }
        }
    }

    // AI Doctor: Multi-Model Online (Firebase AI Logic) + Offline Smart Engine
    fun selectAiEngine(engine: AiEngineModel) {
        _selectedAiEngine.value = engine
        _aiChatError.value = null
    }

    fun runAiDiagnostics() {
        val engine = _selectedAiEngine.value
        viewModelScope.launch {
            _aiDoctorState.value = AiDoctorUiState.Scanning
            try {
                val snapshot = diagnosticsCollector.collect(settingsStore.currentSettings())
                val learning = learningStore.currentSummary()
                val report = aiDoctorRepo.runDiagnostics(engine, snapshot, learning)
                _aiDoctorState.value = AiDoctorUiState.ReportReady(report)
                diagnosticsCollector.recordEvent("اسکن ${report.engineLabel} کامل شد (سلامت: ${report.healthScore})")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI diagnostics timed out", e)
                _aiDoctorState.value = AiDoctorUiState.Error(
                    message = "زمان بررسی مدل ابری به پایان رسید. می‌توانید همین تحلیل را آفلاین اجرا کنید.",
                    canRunOfflineFallback = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI diagnostics failed", e)
                val canFallback = aiDoctorRepo.isNetworkOfflineError(e)
                _aiDoctorState.value = AiDoctorUiState.Error(
                    message = e.localizedMessage ?: "خطا در ارتباط با هوش مصنوعی.",
                    canRunOfflineFallback = canFallback
                )
            }
        }
    }

    fun runOfflineDiagnosticsFallback() {
        viewModelScope.launch {
            _aiDoctorState.value = AiDoctorUiState.Scanning
            val snapshot = diagnosticsCollector.collect(settingsStore.currentSettings())
            val learning = learningStore.currentSummary()
            val report = OfflineDoctorEngine.runDiagnostics(snapshot, learning)
            _aiDoctorState.value = AiDoctorUiState.ReportReady(report)
            diagnosticsCollector.recordEvent("تحلیل آفلاین هوشمند اجرا شد (سلامت: ${report.healthScore})")
        }
    }

    fun discoverAndTestIpsWithAi(onNeedPermission: (Intent) -> Unit) {
        if (_isAiDiscoveringIps.value) return
        val engine = _selectedAiEngine.value
        viewModelScope.launch {
            _isAiDiscoveringIps.value = true
            _lastAiDiscoveryNote.value = null
            try {
                val snapshot = diagnosticsCollector.collect(settingsStore.currentSettings())
                val learning = learningStore.currentSummary()
                val discovery = aiDoctorRepo.discoverVerifiedIps(engine, snapshot, learning)
                val (importRes, rejectedCount) = repo.insertValidatedIpBatch(
                    cidrsOrIps = discovery.cidrs,
                    targetCount = 80,
                    port = discovery.port,
                    labelPrefix = "AI تأییدشده"
                )
                val note = "${discovery.engineLabel}: ${importRes.insertedCount} IP عمومی معتبر افزوده شد" +
                    (if (rejectedCount > 0) " ($rejectedCount مورد نامعتبر/خصوصی رد شد)" else "") +
                    " — ${discovery.rationale}"
                _lastAiDiscoveryNote.value = note
                emitMessage("${importRes.insertedCount} IP معتبر جدید دریافت شد. در حال تست واقعی…")
                diagnosticsCollector.recordEvent(note)
                if (importRes.parsedCount > 0) {
                    scanAndConnectFastestIp(onNeedPermission)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI IP discovery timed out", e)
                _lastAiDiscoveryNote.value = "زمان دریافت IP با مدل ابری تمام شد؛ از موتور آفلاین برای تولید IP تأییدشده استفاده کنید."
                emitMessage("زمان دریافت IP تمام شد.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI IP discovery failed", e)
                if (aiDoctorRepo.isNetworkOfflineError(e)) {
                    val learning = learningStore.currentSummary()
                    val offlineDiscovery = OfflineDoctorEngine.discoverIps(learning)
                    val (importRes, rejectedCount) = repo.insertValidatedIpBatch(
                        cidrsOrIps = offlineDiscovery.cidrs,
                        targetCount = 80,
                        port = offlineDiscovery.port,
                        labelPrefix = "آفلاین تأییدشده"
                    )
                    val note = "${offlineDiscovery.engineLabel} (آفلاین): ${importRes.insertedCount} IP عمومی افزوده شد" +
                        (if (rejectedCount > 0) " ($rejectedCount مورد رد شد)" else "") +
                        " — ${offlineDiscovery.rationale}"
                    _lastAiDiscoveryNote.value = note
                    emitMessage("${importRes.insertedCount} IP عمومی توسط موتور آفلاین افزوده شد.")
                } else {
                    val errText = e.localizedMessage ?: "خطا در دریافت IP با هوش مصنوعی."
                    _lastAiDiscoveryNote.value = errText
                    emitMessage(errText)
                }
            } finally {
                _isAiDiscoveringIps.value = false
            }
        }
    }

    fun resetAiLearning() {
        viewModelScope.launch {
            learningStore.resetLearning()
            _lastAiDiscoveryNote.value = null
            emitMessage("حافظه آموزشی شبکه بازنشانی شد.")
        }
    }

    fun applyDiagnosticFix(
        issue: DiagnosticIssue,
        onNeedVpnPermission: (Intent) -> Unit,
        onNeedNotifPermission: () -> Unit
    ) {
        viewModelScope.launch {
            executeAutoFix(issue.action, onNeedVpnPermission, onNeedNotifPermission)
            markIssueApplied(issue.id)
        }
    }

    fun applyAllDiagnosticFixes(
        onNeedVpnPermission: (Intent) -> Unit,
        onNeedNotifPermission: () -> Unit
    ) {
        val current = _aiDoctorState.value as? AiDoctorUiState.ReportReady ?: return
        viewModelScope.launch {
            var appliedCount = 0
            for (issue in current.report.issues) {
                if (!issue.isApplied && issue.action.isExecutableAutomatically) {
                    executeAutoFix(issue.action, onNeedVpnPermission, onNeedNotifPermission)
                    markIssueApplied(issue.id)
                    appliedCount++
                }
            }
            if (appliedCount > 0) {
                emitMessage("$appliedCount اصلاح خودکار با موفقیت اعمال شد.")
            }
        }
    }

    private suspend fun executeAutoFix(
        action: AutoFixAction,
        onNeedVpnPermission: (Intent) -> Unit,
        onNeedNotifPermission: () -> Unit
    ) {
        when (action) {
            AutoFixAction.CLEANUP_DEAD_DUPLICATES -> {
                val res = repo.cleanupDeadAndDuplicates()
                emitMessage("${res.deadRemoved} IP مرده و ${res.duplicatesRemoved} تکراری حذف شد.")
            }
            AutoFixAction.REPLENISH_IP_POOL -> {
                val preferred = learningStore.recommendedProvider()
                val res = repo.generateAndInsertIpPool(preferred, count = 200, port = 443)
                emitMessage("${res.insertedCount} IP عمومی تأییدشده (${preferred.displayNameFa}) اضافه شد.")
            }
            AutoFixAction.IMPORT_AI_VERIFIED_IPS -> {
                discoverAndTestIpsWithAi(onNeedVpnPermission)
            }
            AutoFixAction.TEST_AND_CONNECT_FASTEST -> {
                scanAndConnectFastestIp(onNeedVpnPermission)
            }
            AutoFixAction.RETRAIN_AND_OPTIMIZE -> {
                val preferred = learningStore.recommendedProvider()
                repo.generateAndInsertIpPool(preferred, count = 80, port = 443)
                settingsStore.setFragmentEnabled(true)
                settingsStore.setTestConcurrency(120)
                settingsStore.setTestTimeoutMs(3500)
                scanAndConnectFastestIp(onNeedVpnPermission)
            }
            AutoFixAction.ENABLE_FRAGMENT -> {
                settingsStore.setFragmentEnabled(true)
                settingsStore.setFragmentLength("100-200")
                settingsStore.setFragmentInterval("10-20")
                emitMessage("Fragment بهینه (100-200 / 10-20) فعال شد.")
            }
            AutoFixAction.OPTIMIZE_DNS_CLOUDFLARE -> {
                settingsStore.setDnsProvider(DnsProvider.CLOUDFLARE_DOH)
                emitMessage("DNS امن Cloudflare DoH فعال شد.")
            }
            AutoFixAction.OPTIMIZE_DNS_QUAD9 -> {
                settingsStore.setDnsProvider(DnsProvider.QUAD9_DOT)
                emitMessage("DNS امن Quad9 DoT فعال شد.")
            }
            AutoFixAction.OPTIMIZE_CONCURRENCY_TIMEOUT -> {
                settingsStore.setTestConcurrency(120)
                settingsStore.setTestTimeoutMs(3500)
                emitMessage("هم‌زمانی روی 120 و تایم‌اوت روی 3500ms تنظیم شد.")
            }
            AutoFixAction.ENABLE_FAILOVER_AND_KILLSWITCH -> {
                settingsStore.setAutoFailover(true)
                settingsStore.setKillSwitch(true)
                settingsStore.setBlockIpv6Leak(true)
                emitMessage("Kill Switch، Failover و مسدودسازی نشت IPv6 فعال شد.")
            }
            AutoFixAction.RESET_PROTOCOL_TO_AUTO -> {
                settingsStore.setPreferredProtocol(null)
                settingsStore.setAutoMode(true)
                emitMessage("پروتکل روی حالت خودکار قرار گرفت.")
            }
            AutoFixAction.REQUEST_BATTERY_EXEMPTION -> {
                runCatching {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${app.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    app.startActivity(intent)
                }.onFailure {
                    emitMessage("باز کردن تنظیمات باتری ناموفق بود.")
                }
            }
            AutoFixAction.REQUEST_NOTIFICATION_PERMISSION -> {
                onNeedNotifPermission()
            }
            AutoFixAction.REQUEST_VPN_PERMISSION -> {
                VpnService.prepare(app)?.let { onNeedVpnPermission(it) }
                    ?: emitMessage("مجوز VPN از قبل فعال است.")
            }
            AutoFixAction.NONE -> Unit
        }
        if (action.isExecutableAutomatically) {
            learningStore.recordFixApplied()
        }
        diagnosticsCollector.recordEvent("اصلاح خودکار اجرا شد: ${action.name}")
    }

    private fun markIssueApplied(issueId: String) {
        _aiDoctorState.update { state ->
            if (state is AiDoctorUiState.ReportReady) {
                state.copy(
                    report = state.report.copy(
                        issues = state.report.issues.map {
                            if (it.id == issueId) it.copy(isApplied = true) else it
                        }
                    )
                )
            } else state
        }
    }

    fun sendAiChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isAiChatBusy.value) return

        val engine = _selectedAiEngine.value
        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed
        )
        val assistantId = UUID.randomUUID().toString()
        val historySnapshot = _aiChatMessages.value
        _aiChatMessages.value = historySnapshot + userMsg + AiChatMessage(
            id = assistantId,
            isUser = false,
            text = "",
            isStreaming = true,
            engineLabel = engine.displayNameFa
        )
        _aiChatError.value = null
        _isAiChatBusy.value = true

        viewModelScope.launch {
            try {
                val snapshot = diagnosticsCollector.collect(settingsStore.currentSettings())
                val learning = learningStore.currentSummary()
                val (finalReply, usedLabel) = aiDoctorRepo.sendTroubleshootingMessage(
                    engine = engine,
                    userMessage = trimmed,
                    snapshot = snapshot,
                    learning = learning,
                    history = historySnapshot,
                    onPartial = { partial ->
                        _aiChatMessages.update { list ->
                            list.map {
                                if (it.id == assistantId) it.copy(text = partial, isStreaming = true) else it
                            }
                        }
                    }
                )
                _aiChatMessages.update { list ->
                    list.map {
                        if (it.id == assistantId) it.copy(text = finalReply, isStreaming = false, engineLabel = usedLabel) else it
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                _aiChatMessages.update { list -> list.filterNot { it.id == assistantId && it.text.isBlank() } }
                _aiChatError.value = "زمان پاسخ‌گویی مدل ابری تمام شد. می‌توانید «موتور آفلاین هوشمند» را انتخاب کنید."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _aiChatMessages.update { list -> list.filterNot { it.id == assistantId && it.text.isBlank() } }
                _aiChatError.value = e.localizedMessage ?: "خطا در ارتباط با هوش مصنوعی."
            } finally {
                _isAiChatBusy.value = false
            }
        }
    }

    fun updateFilterQuery(query: String) {
        _filter.update { it.copy(query = query) }
    }

    fun toggleFavoritesFilter() {
        _filter.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    }

    fun toggleFastFilter() {
        _filter.update { it.copy(fastOnly = !it.fastOnly) }
    }

    fun setCountryFilter(code: String?) {
        _filter.update { it.copy(countryCode = code) }
    }

    fun setProtocolFilter(protocol: String?) {
        _filter.update { it.copy(protocol = protocol) }
    }

    fun setSortOrder(order: ServerSortOrder) {
        _filter.update { it.copy(sortOrder = order) }
    }

    fun toggleFavorite(server: ServerEntity) {
        viewModelScope.launch {
            repo.setFavorite(server.id, !server.isFavorite)
        }
    }

    fun deleteServer(server: ServerEntity) {
        viewModelScope.launch {
            repo.deleteServer(server.id)
            emitMessage("سرور «${server.name}» حذف شد.")
        }
    }

    fun importConfigText(rawText: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repo.importFromText(rawText)
            if (result.insertedCount > 0) {
                emitMessage("${result.insertedCount} سرور/IP جدید با موفقیت اضافه شد.")
                onDone()
            } else if (result.parsedCount > 0) {
                emitMessage("همه موارد قبلاً در لیست وجود داشتند.")
                onDone()
            } else {
                emitMessage(result.error ?: "فرمت لینک، IP یا CIDR نامعتبر است.")
            }
        }
    }

    fun testSingleServer(server: ServerEntity) {
        viewModelScope.launch {
            val currentSettings = settingsStore.currentSettings()
            val result = delayEngine.testSingleServer(
                server = server,
                testUrl = currentSettings.testUrl,
                timeoutMs = currentSettings.testTimeoutMs,
                samples = 3,
                measureThroughput = true
            )
            repo.saveTestResult(result, server.failCount)
            learningStore.recordTestOutcome(server.host, result.isReachable, result.avgPingMs)
            if (vpnState.value.activeServerId == server.id && result.isReachable) {
                VpnStateManager.updatePing(result.avgPingMs)
            }
            if (result.isReachable) {
                emitMessage("${server.name}: پینگ ${result.avgPingMs}ms (پایداری ${result.stabilityScore.toInt()}%)")
            } else {
                emitMessage("${server.name}: پاسخی دریافت نشد (تایم‌اوت)")
            }
        }
    }

    fun testActiveOrBestServer() {
        viewModelScope.launch {
            val target = vpnState.value.activeServerId?.let { repo.getServerById(it) }
                ?: settings.value.selectedServerId?.let { repo.getServerById(it) }
                ?: repo.getBestServer()
            if (target == null) {
                emitMessage("سروری برای تست موجود نیست.")
                return@launch
            }
            testSingleServer(target)
        }
    }

    fun startBatchTest() {
        if (batchTestJob?.isActive == true) {
            batchTestJob?.cancel()
            emitMessage("تست هم‌زمان متوقف شد.")
            return
        }
        batchTestJob = viewModelScope.launch {
            val allServers = repo.getAllServersOnce()
            if (allServers.isEmpty()) {
                repo.ensureInitialIpPool()
            }
            val listToTest = repo.getAllServersOnce()
            val currentSettings = settingsStore.currentSettings()
            emitMessage("شروع تست هم‌زمان ${listToTest.size} IP با ${currentSettings.testConcurrency} رشته…")
            delayEngine.testBatch(
                servers = listToTest,
                concurrency = currentSettings.testConcurrency,
                testUrl = currentSettings.testUrl,
                timeoutMs = currentSettings.testTimeoutMs,
                samplesPerServer = 2
            ) { server, result ->
                repo.saveTestResult(result, server.failCount)
                learningStore.recordTestOutcome(server.host, result.isReachable, result.avgPingMs)
            }
            val prog = testProgress.value
            emitMessage("تست پایان یافت: ${prog.reachableCount} فعال، ${prog.failedCount} بدون پاسخ")
        }
    }

    fun addSubscription(name: String, url: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addSubscription(name, url)
                .onSuccess { id ->
                    emitMessage("اشتراک ثبت شد. در حال دریافت سرورها…")
                    onDone()
                    val sub = subscriptions.value.find { it.id == id }
                        ?: SubscriptionEntity(id = id, name = name, url = url)
                    syncSubscription(sub)
                }
                .onFailure { ex ->
                    emitMessage(ex.localizedMessage ?: "خطا در افزودن اشتراک")
                }
        }
    }

    fun toggleSubscription(sub: SubscriptionEntity) {
        viewModelScope.launch { repo.toggleSubscription(sub.id, !sub.isEnabled) }
    }

    fun deleteSubscription(sub: SubscriptionEntity) {
        viewModelScope.launch {
            repo.deleteSubscription(sub.id)
            emitMessage("اشتراک «${sub.name}» حذف شد.")
        }
    }

    fun syncSubscription(sub: SubscriptionEntity) {
        viewModelScope.launch {
            _isSyncingSubs.value = true
            val res = repo.syncSubscription(sub)
            _isSyncingSubs.value = false
            if (res.error != null) {
                emitMessage("خطا در «${sub.name}»: ${res.error}")
            } else {
                emitMessage("«${sub.name}»: ${res.parsedCount} سرور همگام‌سازی شد.")
            }
        }
    }

    fun syncAllSubscriptions() {
        viewModelScope.launch {
            _isSyncingSubs.value = true
            val count = repo.syncAllEnabledSubscriptions()
            _isSyncingSubs.value = false
            emitMessage("به‌روزرسانی پایان یافت ($count سرور پردازش شد).")
        }
    }

    fun cleanupServers() {
        viewModelScope.launch {
            val res = repo.cleanupDeadAndDuplicates()
            emitMessage("${res.deadRemoved} IP/سرور مرده و ${res.duplicatesRemoved} مورد تکراری حذف شد.")
        }
    }

    fun loadInstalledAppsIfNeeded() {
        if (_installedApps.value.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val pm = app.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            val apps = resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == app.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
                    InstalledAppInfo(pkg, label)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
            withContext(Dispatchers.Main) {
                _installedApps.value = apps
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsStore.setThemeMode(mode) }
    fun setAutoMode(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoMode(enabled) }
    fun setAutoConnectOnOpen(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoConnectOnOpen(enabled) }
    fun setAutoFailover(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoFailover(enabled) }
    fun setConnectOnBoot(enabled: Boolean) = viewModelScope.launch { settingsStore.setConnectOnBoot(enabled) }
    fun setKillSwitch(enabled: Boolean) = viewModelScope.launch { settingsStore.setKillSwitch(enabled) }
    fun setBlockIpv6Leak(enabled: Boolean) = viewModelScope.launch { settingsStore.setBlockIpv6Leak(enabled) }
    fun setDnsProvider(provider: DnsProvider) = viewModelScope.launch { settingsStore.setDnsProvider(provider) }
    fun setCustomDnsUrl(url: String) = viewModelScope.launch { settingsStore.setCustomDnsUrl(url) }
    fun setPreferredProtocol(protocol: VpnProtocol?) = viewModelScope.launch { settingsStore.setPreferredProtocol(protocol) }
    fun setFragmentEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setFragmentEnabled(enabled) }
    fun setFragmentLength(length: String) = viewModelScope.launch { settingsStore.setFragmentLength(length) }
    fun setSplitTunnelMode(mode: SplitTunnelMode) = viewModelScope.launch { settingsStore.setSplitTunnelMode(mode) }
    fun toggleSplitApp(packageName: String) = viewModelScope.launch {
        val current = settingsStore.currentSettings().splitTunnelPackages
        val updated = if (current.contains(packageName)) current - packageName else current + packageName
        settingsStore.setSplitTunnelPackages(updated)
    }
    fun setTestConcurrency(value: Int) = viewModelScope.launch { settingsStore.setTestConcurrency(value) }
    fun setTestTimeoutMs(value: Int) = viewModelScope.launch { settingsStore.setTestTimeoutMs(value) }
    fun setTestUrl(url: String) = viewModelScope.launch { settingsStore.setTestUrl(url) }
    fun setAutoUpdateHours(hours: Int) = viewModelScope.launch {
        settingsStore.setAutoUpdateHours(hours)
        SubscriptionSyncWorker.schedule(app, hours)
        emitMessage(
            if (hours <= 0) "به‌روزرسانی خودکار غیرفعال شد."
            else "به‌روزرسانی خودکار هر $hours ساعت تنظیم شد."
        )
    }

    private fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }
}

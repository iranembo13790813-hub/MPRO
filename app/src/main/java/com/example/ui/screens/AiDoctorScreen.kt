package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.AiChatMessage
import com.example.ai.AiDoctorUiState
import com.example.ai.AiEngineModel
import com.example.ai.DiagnosticIssue
import com.example.ai.DiagnosticSeverity
import com.example.ai.NetworkLearningSummary
import com.example.ui.components.BadgeChip
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.LocalRahaColors
import kotlin.math.roundToInt

@Composable
fun AiDoctorScreen(
    uiState: AiDoctorUiState,
    selectedEngine: AiEngineModel,
    learningSummary: NetworkLearningSummary,
    isDiscoveringIps: Boolean,
    lastDiscoveryNote: String?,
    chatMessages: List<AiChatMessage>,
    isChatBusy: Boolean,
    chatError: String?,
    onSelectEngine: (AiEngineModel) -> Unit,
    onRunScan: () -> Unit,
    onRunOfflineFallback: () -> Unit,
    onDiscoverIps: () -> Unit,
    onResetLearning: () -> Unit,
    onApplyIssueFix: (DiagnosticIssue) -> Unit,
    onApplyAllFixes: () -> Unit,
    onSendChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val rahaColors = LocalRahaColors.current
    var chatInput by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ai_doctor_title),
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = stringResource(R.string.ai_doctor_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (selectedEngine.isOffline) {
                            rahaColors.connecting.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (selectedEngine.isOffline) Icons.Rounded.Memory else Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = if (selectedEngine.isOffline) rahaColors.connecting else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }

            // Multi-Model Selector Strip
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, rahaColors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "انتخاب مدل هوش مصنوعی",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            BadgeChip(
                                text = selectedEngine.badgeFa,
                                containerColor = if (selectedEngine.isOffline) {
                                    rahaColors.connecting.copy(alpha = 0.14f)
                                } else {
                                    rahaColors.connected.copy(alpha = 0.14f)
                                },
                                contentColor = if (selectedEngine.isOffline) rahaColors.connecting else rahaColors.connected
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AiEngineModel.entries.forEach { engine ->
                                val selected = engine == selectedEngine
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectEngine(engine) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (engine.isOffline) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(engine.displayNameFa, maxLines = 1) },
                                    modifier = Modifier.testTag("ai_engine_chip_${engine.name.lowercase()}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = selectedEngine.descriptionFa,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Primary Actions Card: Scan & Fix + Discover & Verify IPs
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRunScan,
                            enabled = uiState !is AiDoctorUiState.Scanning,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_run_scan_button")
                        ) {
                            if (uiState is AiDoctorUiState.Scanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("در حال تحلیل فنی (${selectedEngine.displayNameFa})…")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.ai_scan_now))
                            }
                        }

                        OutlinedButton(
                            onClick = onDiscoverIps,
                            enabled = !isDiscoveringIps,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_discover_ips_button")
                        ) {
                            if (isDiscoveringIps) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("در حال دریافت و اعتبارسنجی IP عمومی…")
                            } else {
                                Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("دریافت، اعتبارسنجی و تست واقعی IP با AI")
                            }
                        }

                        AnimatedVisibility(visible = !lastDiscoveryNote.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = rahaColors.connected.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, rahaColors.connected.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = lastDiscoveryNote.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Adaptive Learning Telemetry Card
            item {
                LearningTelemetryCard(
                    summary = learningSummary,
                    onReset = onResetLearning
                )
            }

            // Diagnostic Report / Error state
            when (uiState) {
                is AiDoctorUiState.Idle -> {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, rahaColors.cardBorder)
                        ) {
                            Text(
                                text = "مدل دلخواه را انتخاب کنید (آنلاین یا آفلاین)، دکمه «اسکن و عیب‌یابی هوشمند» یا «دریافت و تست IP» را بزنید تا بررسی فنی و اصلاح خودکار انجام شود.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                is AiDoctorUiState.Scanning -> {
                    item {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
                is AiDoctorUiState.Error -> {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = rahaColors.danger.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, rahaColors.danger.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = rahaColors.danger,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "خطا در بررسی هوش مصنوعی",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = rahaColors.danger
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = uiState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                if (uiState.canRunOfflineFallback) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = onRunOfflineFallback,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = rahaColors.connecting,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("ai_run_offline_fallback_button")
                                    ) {
                                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("اجرای فوری تحلیل آفلاین")
                                    }
                                }
                            }
                        }
                    }
                }
                is AiDoctorUiState.ReportReady -> {
                    val report = uiState.report
                    val scoreColor = when {
                        report.healthScore >= 80 -> rahaColors.connected
                        report.healthScore >= 50 -> rahaColors.connecting
                        else -> rahaColors.danger
                    }
                    val hasPendingFixes = report.issues.any { !it.isApplied && it.action.isExecutableAutomatically }

                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    HealthArcGauge(
                                        score = report.healthScore,
                                        accentColor = scoreColor
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "گزارش سلامت اپ",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        BadgeChip(
                                            text = report.engineLabel,
                                            containerColor = if (report.isOfflineReport) {
                                                rahaColors.connecting.copy(alpha = 0.14f)
                                            } else {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            },
                                            contentColor = if (report.isOfflineReport) rahaColors.connecting else MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = report.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                AnimatedVisibility(visible = hasPendingFixes) {
                                    Button(
                                        onClick = onApplyAllFixes,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = rahaColors.connected,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 12.dp)
                                            .testTag("ai_apply_all_fixes_button")
                                    ) {
                                        Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.ai_apply_all_fixes))
                                    }
                                }
                            }
                        }
                    }

                    items(report.issues, key = { it.id }) { issue ->
                        DiagnosticIssueCard(
                            issue = issue,
                            onApply = { onApplyIssueFix(issue) }
                        )
                    }
                }
            }

            // Chat section title
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "گفت‌وگو و پشتیبانی فنی هوشمند",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (selectedEngine.isOffline) "آفلاین" else "زنده",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(chatMessages, key = { it.id }) { msg ->
                ChatBubble(message = msg)
            }

            if (chatError != null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = rahaColors.danger.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, rahaColors.danger.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = chatError,
                            style = MaterialTheme.typography.bodySmall,
                            color = rahaColors.danger,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }

        // Chat Input Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(0.5.dp, rahaColors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = chatInput,
                    onValueChange = { chatInput = it },
                    placeholder = { Text(stringResource(R.string.ai_chat_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (chatInput.isNotBlank() && !isChatBusy) {
                            onSendChat(chatInput)
                            chatInput = ""
                        }
                    },
                    enabled = chatInput.isNotBlank() && !isChatBusy,
                    modifier = Modifier.testTag("ai_send_chat_button")
                ) {
                    if (isChatBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "ارسال پیام",
                            tint = if (chatInput.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LearningTelemetryCard(
    summary: NetworkLearningSummary,
    onReset: () -> Unit
) {
    val rahaColors = LocalRahaColors.current
    val best = summary.bestProvider
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, rahaColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "حافظه آموزشی و بهینه‌سازی تطبیقی",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (summary.trainingSamples > 0) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("ai_reset_learning_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("بازنشانی")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("تست‌های آموخته‌شده", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LtrMonoText(text = "${summary.trainingSamples}", fontSizeSp = 16, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("اصلاحات خودکار", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LtrMonoText(text = "${summary.appliedFixesCount}", fontSizeSp = 16, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (best != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "برترین منبع: ${best.displayNameFa}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    LtrMonoText(
                        text = "${best.successRatePercent}% • ${best.emaPingMs.roundToInt()}ms",
                        fontSizeSp = 12,
                        color = rahaColors.connected
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (best.successRatePercent / 100f).coerceIn(0f, 1f) },
                    color = rahaColors.connected,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "با انجام اولین تست واقعی پینگ، سیستم بهترین رنج CDN را برای اینترنت شما یاد می‌گیرد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HealthArcGauge(
    score: Int,
    accentColor: Color
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f) * 260f,
        animationSpec = tween(durationMillis = 700),
        label = "health_arc"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = Modifier.size(82.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = accentColor,
                startAngle = 140f,
                sweepAngle = animatedSweep,
                useCenter = false,
                style = stroke
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LtrMonoText(
                text = "$score",
                fontSizeSp = 20,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = "از ۱۰۰",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DiagnosticIssueCard(
    issue: DiagnosticIssue,
    onApply: () -> Unit
) {
    val rahaColors = LocalRahaColors.current
    val (accent, icon) = when (issue.severity) {
        DiagnosticSeverity.CRITICAL -> rahaColors.danger to Icons.Rounded.ErrorOutline
        DiagnosticSeverity.WARNING -> rahaColors.connecting to Icons.Rounded.WarningAmber
        DiagnosticSeverity.INFO -> MaterialTheme.colorScheme.primary to Icons.Rounded.Info
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (issue.isApplied) rahaColors.connected.copy(alpha = 0.45f) else rahaColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (issue.isApplied) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (issue.isApplied) rahaColors.connected else accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = issue.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (issue.isApplied) {
                    BadgeChip(
                        text = "برطرف شد",
                        containerColor = rahaColors.connected.copy(alpha = 0.14f),
                        contentColor = rahaColors.connected
                    )
                }
            }
            if (issue.explanation.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = issue.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!issue.isApplied && issue.action.isExecutableAutomatically) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onApply,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(issue.action.labelFa)
                }
            } else if (!issue.action.isExecutableAutomatically) {
                Spacer(modifier = Modifier.height(6.dp))
                LtrMonoText(
                    text = "app/libs/libbox.aar",
                    fontSizeSp = 11,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(message: AiChatMessage) {
    val bgColor = if (message.isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val textColor = if (message.isUser) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.Start else Arrangement.End
    ) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(0.9f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!message.isUser && message.engineLabel.isNotBlank()) {
                    Text(
                        text = message.engineLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = message.text.ifBlank { if (message.isStreaming) "در حال نوشتن…" else "" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor
                )
            }
        }
    }
}

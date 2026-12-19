package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.AiChatMessage
import com.example.ai.AiDoctorUiState
import com.example.ai.DiagnosticIssue
import com.example.ai.DiagnosticSeverity
import com.example.ui.components.BadgeChip
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.LocalRahaColors

@Composable
fun AiDoctorScreen(
    uiState: AiDoctorUiState,
    chatMessages: List<AiChatMessage>,
    isChatBusy: Boolean,
    chatError: String?,
    onRunScan: () -> Unit,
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
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }

            // Scan Hero Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "بررسی کامل سلامت شبکه، IPها، DNS، Fragment، Kill Switch و مجوزها با هوش مصنوعی و ارائه دکمه‌های اصلاح خودکار واقعی داخل اپ.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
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
                                Text("در حال تحلیل فنی توسط هوش مصنوعی…")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.ai_scan_now))
                            }
                        }
                    }
                }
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
                                text = "برای شروع، دکمه «اسکن و عیب‌یابی هوشمند» را بزنید یا سؤال فنی خود را در پایین همین صفحه بپرسید.",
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
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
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
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "گزارش سلامت اپ",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    BadgeChip(
                                        text = "${report.healthScore}/100",
                                        containerColor = scoreColor.copy(alpha = 0.16f),
                                        contentColor = scoreColor,
                                        isMono = true
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = report.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                Text(
                    text = "گفت‌وگو و پشتیبانی فنی هوشمند",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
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
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .background(androidx.compose.ui.graphics.Color.Transparent)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = message.text.ifBlank { if (message.isStreaming) "در حال نوشتن…" else "" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor
                )
            }
        }
    }
}

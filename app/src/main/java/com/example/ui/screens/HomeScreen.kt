package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ServerEntity
import com.example.data.model.AppSettings
import com.example.data.model.BatchTestProgress
import com.example.data.model.ConnectionPhase
import com.example.data.model.VpnRuntimeState
import com.example.data.parser.GeoCountryHelper
import com.example.ui.components.BadgeChip
import com.example.ui.components.ConnectOrb
import com.example.ui.components.LtrMonoText
import com.example.ui.components.TrafficSparklineChart
import com.example.ui.components.pingStatusColor
import com.example.ui.theme.LocalRahaColors
import com.example.vpn.RahaVpnService
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    vpnState: VpnRuntimeState,
    settings: AppSettings,
    selectedServer: ServerEntity?,
    totalServers: Int,
    fastServers: Int,
    testProgress: BatchTestProgress,
    onToggleConnect: () -> Unit,
    onScanAndConnectFastest: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenAiDoctor: () -> Unit,
    onToggleAutoMode: () -> Unit,
    onQuickTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rahaColors = LocalRahaColors.current
    var elapsedSeconds by remember { mutableLongStateOf(0L) }

    LaunchedEffect(vpnState.phase, vpnState.connectedSinceMs) {
        if (vpnState.phase == ConnectionPhase.CONNECTED && vpnState.connectedSinceMs > 0L) {
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - vpnState.connectedSinceMs) / 1000L)
                    .coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    val statusText = when (vpnState.phase) {
        ConnectionPhase.CONNECTED -> stringResource(R.string.status_connected)
        ConnectionPhase.CONNECTING -> stringResource(R.string.status_connecting)
        ConnectionPhase.RECONNECTING -> stringResource(R.string.status_reconnecting)
        ConnectionPhase.DISCONNECTING -> stringResource(R.string.status_disconnecting)
        ConnectionPhase.ERROR -> vpnState.errorMessage ?: stringResource(R.string.status_error)
        ConnectionPhase.DISCONNECTED -> stringResource(R.string.status_disconnected)
    }

    val statusColor = when (vpnState.phase) {
        ConnectionPhase.CONNECTED -> rahaColors.connected
        ConnectionPhase.CONNECTING, ConnectionPhase.RECONNECTING -> rahaColors.connecting
        ConnectionPhase.ERROR -> rahaColors.danger
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle atmospheric mesh backdrop in dark mode
        if (rahaColors.isDark) {
            Image(
                painter = painterResource(R.drawable.bg_hero_mesh),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .alpha(0.5f)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.2f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Brand Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.app_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BadgeChip(
                    text = "${settings.dnsProvider.protocolLabel} • ${if (settings.killSwitch) "KS" else "Open"}",
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                    isMono = true
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Mode & Quick test pill bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (settings.autoMode) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (settings.autoMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        else rahaColors.cardBorder
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onToggleAutoMode)
                        .testTag("toggle_auto_mode_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (settings.autoMode) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (settings.autoMode) stringResource(R.string.mode_auto)
                            else stringResource(R.string.mode_manual),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (settings.autoMode) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                TextButton(
                    onClick = onQuickTest,
                    modifier = Modifier.testTag("quick_test_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.quick_test_action),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Animated Connect Orb
            ConnectOrb(
                phase = vpnState.phase,
                onClick = onToggleConnect
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Status pill + timer
            Surface(
                shape = RoundedCornerShape(50),
                color = statusColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                LtrMonoText(
                    text = RahaVpnService.formatDuration(elapsedSeconds),
                    fontSizeSp = 17,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Primary action: Scan hundreds of IPs with Real Delay & connect to fastest
            androidx.compose.material3.Button(
                onClick = onScanAndConnectFastest,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("scan_connect_fastest_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (testProgress.isRunning) {
                        "تست واقعی ${testProgress.completed}/${testProgress.total} (توقف)"
                    } else {
                        stringResource(R.string.scan_and_connect_fastest)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            AnimatedVisibility(visible = testProgress.isRunning && testProgress.total > 0) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = {
                        (testProgress.completed.toFloat() / testProgress.total.coerceAtLeast(1))
                            .coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Shortcut to built-in AI diagnostics
            androidx.compose.material3.OutlinedButton(
                onClick = onOpenAiDoctor,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_ai_doctor_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("بررسی و رفع مشکلات اپ با هوش مصنوعی")
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Selected Server Card
            val displayServerName = vpnState.activeServerName.ifBlank { selectedServer?.name.orEmpty() }
            val displayCountry = vpnState.activeCountryCode.ifBlank { selectedServer?.countryCode ?: "UN" }
            val displayProtocol = vpnState.activeProtocol.ifBlank { selectedServer?.protocol.orEmpty() }
            val displayIp = vpnState.activeIpAddress.ifBlank { selectedServer?.host.orEmpty() }
            val displayPing = if (vpnState.currentPingMs > 0) vpnState.currentPingMs else (selectedServer?.pingMs ?: -1)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onOpenServers)
                    .testTag("selected_server_card"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, rahaColors.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (displayServerName.isNotBlank()) GeoCountryHelper.flagEmoji(displayCountry) else "🌐",
                        fontSize = 30.sp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayServerName.ifBlank { stringResource(R.string.no_server_selected) },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (displayProtocol.isNotBlank()) {
                                BadgeChip(
                                    text = displayProtocol,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    isMono = true
                                )
                            }
                            if (displayIp.isNotBlank()) {
                                LtrMonoText(
                                    text = displayIp,
                                    fontSizeSp = 11,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = "$totalServers سرور ذخیره شده ($fastServers پرسرعت)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        LtrMonoText(
                            text = if (displayPing > 0) "${displayPing}ms" else "--",
                            fontSizeSp = 14,
                            fontWeight = FontWeight.Bold,
                            color = pingStatusColor(displayPing)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Live Throughput Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, rahaColors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.live_traffic_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$totalServers سرور • $fastServers سبز",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = stringResource(R.string.speed_download),
                                tint = rahaColors.connected,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.speed_download),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LtrMonoText(
                                    text = RahaVpnService.formatSpeed(vpnState.downloadBps),
                                    fontSizeSp = 13,
                                    fontWeight = FontWeight.Bold,
                                    color = rahaColors.connected
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = stringResource(R.string.speed_upload),
                                tint = rahaColors.upload,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.speed_upload),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LtrMonoText(
                                    text = RahaVpnService.formatSpeed(vpnState.uploadBps),
                                    fontSizeSp = 13,
                                    fontWeight = FontWeight.Bold,
                                    color = rahaColors.upload
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                    ) {
                        TrafficSparklineChart(history = vpnState.trafficHistory)
                    }
                }
            }

            // Native core transparency notice when libbox.aar is not yet bundled
            AnimatedVisibility(visible = !vpnState.isNativeCoreLoaded) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, rahaColors.connecting.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = rahaColors.connecting,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.core_notice_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = rahaColors.connecting
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.core_notice_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SubscriptionEntity
import com.example.data.model.AppSettings
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.LocalRahaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubscriptionsScreen(
    subscriptions: List<SubscriptionEntity>,
    settings: AppSettings,
    isSyncing: Boolean,
    isNativeCoreLoaded: Boolean,
    coreName: String,
    onAddSubscription: (String, String, () -> Unit) -> Unit,
    onToggleSubscription: (SubscriptionEntity) -> Unit,
    onSyncSubscription: (SubscriptionEntity) -> Unit,
    onSyncAll: () -> Unit,
    onDeleteSubscription: (SubscriptionEntity) -> Unit,
    onCleanupServers: () -> Unit,
    onSetAutoUpdateHours: (Int) -> Unit,
    onGenerateConfigPreview: suspend () -> String,
    modifier: Modifier = Modifier
) {
    val rahaColors = LocalRahaColors.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var showAddDialog by remember { mutableStateOf(false) }
    var configPreviewJson by remember { mutableStateOf<String?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.subscriptions_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    OutlinedButton(
                        onClick = onSyncAll,
                        enabled = !isSyncing && subscriptions.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sync_all_subs_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("همگام‌سازی")
                    }
                }
            }

            if (isSyncing) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            // Cleanup & WorkManager Interval card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, rahaColors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.auto_update_interval),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to "خاموش", 6 to "۶ ساعت", 12 to "۱۲ ساعت", 24 to "۲۴ ساعت").forEach { (hours, label) ->
                                FilterChip(
                                    selected = settings.autoUpdateHours == hours,
                                    onClick = { onSetAutoUpdateHours(hours) },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onCleanupServers,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cleanup_servers_button")
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.cleanup_dead_action))
                        }
                    }
                }
            }

            if (subscriptions.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, rahaColors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.empty_subs_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.empty_subs_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(subscriptions, key = { it.id }) { sub ->
                    SubscriptionCard(
                        subscription = sub,
                        onToggle = { onToggleSubscription(sub) },
                        onSync = { onSyncSubscription(sub) },
                        onDelete = { onDeleteSubscription(sub) }
                    )
                }
            }

            // Native core integration card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, rahaColors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = if (isNativeCoreLoaded) rahaColors.connected else rahaColors.connecting,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.core_integration_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "هسته فعلی: $coreName",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isNativeCoreLoaded) rahaColors.connected else rahaColors.connecting
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "پل اتصال خودکار به libbox.aar فعال است و app/build.gradle.kts آماده است. با قرار دادن libbox.aar رسمی (از SagerNet/sing-box) در مسیر app/libs/، هسته به‌صورت خودکار شناسایی و فعال می‌شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { configPreviewJson = "" },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("preview_singbox_config_button")
                        ) {
                            Text("مشاهده و کپی کانفیگ sing-box (JSON)")
                        }
                    }
                }
            }
        }

        if (configPreviewJson != null) {
            androidx.compose.runtime.LaunchedEffect(configPreviewJson) {
                if (configPreviewJson!!.isEmpty()) {
                    configPreviewJson = onGenerateConfigPreview()
                }
            }
            AlertDialog(
                onDismissRequest = { configPreviewJson = null },
                title = { Text("کانفیگ زنده sing-box (JSON)") },
                text = {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(280.dp)
                    ) {
                        item {
                            LtrMonoText(
                                text = configPreviewJson.orEmpty().ifBlank { "در حال تولید…" },
                                fontSizeSp = 10,
                                maxLines = 200
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(configPreviewJson.orEmpty()))
                        configPreviewJson = null
                    }) {
                        Text("کپی و بستن")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { configPreviewJson = null }) {
                        Text("بستن")
                    }
                }
            )
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp)
                .testTag("add_subscription_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_subscription))
        }
    }

    if (showAddDialog) {
        AddSubscriptionDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, url ->
                onAddSubscription(name, url) { showAddDialog = false }
            }
        )
    }
}

@Composable
private fun SubscriptionCard(
    subscription: SubscriptionEntity,
    onToggle: () -> Unit,
    onSync: () -> Unit,
    onDelete: () -> Unit
) {
    val rahaColors = LocalRahaColors.current
    val dateLabel = remember(subscription.lastUpdatedAt) {
        if (subscription.lastUpdatedAt <= 0L) "هنوز دریافت نشده"
        else SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(subscription.lastUpdatedAt))
    }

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subscription.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    LtrMonoText(
                        text = subscription.url,
                        fontSizeSp = 11,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Switch(
                    checked = subscription.isEnabled,
                    onCheckedChange = { onToggle() }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${subscription.serverCount} سرور • ${subscription.lastStatus}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (subscription.lastError != null) rahaColors.danger
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "آخرین به‌روزرسانی: $dateLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onSync) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_item),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSubscriptionDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_subscription)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.sub_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.sub_url_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subscription_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, url) },
                enabled = url.startsWith("http://") || url.startsWith("https://"),
                modifier = Modifier.testTag("save_subscription_button")
            ) {
                Text(stringResource(R.string.save_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

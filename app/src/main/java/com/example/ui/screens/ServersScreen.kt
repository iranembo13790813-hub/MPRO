package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.example.R
import com.example.data.local.ServerEntity
import com.example.data.model.BatchTestProgress
import com.example.data.model.ServerFilter
import com.example.data.model.ServerSortOrder
import com.example.data.parser.GeoCountryHelper
import com.example.data.parser.IpPoolProvider
import com.example.ui.components.BadgeChip
import com.example.ui.components.LtrMonoText
import com.example.ui.components.pingStatusColor
import com.example.ui.theme.LocalRahaColors

@Composable
fun ServersScreen(
    pagedServers: LazyPagingItems<ServerEntity>,
    filter: ServerFilter,
    countries: List<String>,
    protocols: List<String>,
    activeServerId: Long?,
    testProgress: BatchTestProgress,
    onQueryChange: (String) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleFast: () -> Unit,
    onSelectCountry: (String?) -> Unit,
    onSelectProtocol: (String?) -> Unit,
    onSelectSort: (ServerSortOrder) -> Unit,
    onStartOrStopBatchTest: () -> Unit,
    onConnectServer: (ServerEntity) -> Unit,
    onTestSingle: (ServerEntity) -> Unit,
    onToggleFavorite: (ServerEntity) -> Unit,
    onDeleteServer: (ServerEntity) -> Unit,
    onImportText: (String, () -> Unit) -> Unit,
    onGenerateIpPool: (IpPoolProvider, Int, Int, String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val rahaColors = LocalRahaColors.current
    val clipboard = LocalClipboardManager.current
    var showAddDialog by remember { mutableStateOf(false) }
    var showIpPoolDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header + Batch Test Action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.nav_servers),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "${pagedServers.itemCount} سرور بارگذاری‌شده",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onStartOrStopBatchTest,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("batch_test_button")
                ) {
                    Icon(
                        imageVector = if (testProgress.isRunning) Icons.Rounded.Stop else Icons.Rounded.Speed,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (testProgress.isRunning) R.string.stop_testing else R.string.test_all_servers
                        )
                    )
                }
            }

            // Live batch test progress bar
            AnimatedVisibility(visible = testProgress.isRunning && testProgress.total > 0) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, rahaColors.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val frac = (testProgress.completed.toFloat() / testProgress.total.coerceAtLeast(1))
                            .coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "تست واقعی: ${testProgress.completed} از ${testProgress.total}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "فعال: ${testProgress.reachableCount} • قطع: ${testProgress.failedCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }

            // Search bar
            OutlinedTextField(
                value = filter.query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.search_servers_hint)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.cd_search))
                },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close_dialog))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("server_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Horizontal filter & sort chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { showIpPoolDialog = true },
                    label = { Text(stringResource(R.string.generate_ip_pool)) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Public,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                FilterChip(
                    selected = filter.favoritesOnly,
                    onClick = onToggleFavorites,
                    label = { Text(stringResource(R.string.filter_favorites)) },
                    leadingIcon = {
                        Icon(
                            if (filter.favoritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                FilterChip(
                    selected = filter.fastOnly,
                    onClick = onToggleFast,
                    label = { Text(stringResource(R.string.filter_fast)) }
                )
                ServerSortOrder.entries.forEach { order ->
                    FilterChip(
                        selected = filter.sortOrder == order,
                        onClick = { onSelectSort(order) },
                        label = { Text(order.displayNameFa) }
                    )
                }
                protocols.forEach { proto ->
                    FilterChip(
                        selected = filter.protocol == proto,
                        onClick = { onSelectProtocol(if (filter.protocol == proto) null else proto) },
                        label = { Text(proto) }
                    )
                }
                countries.take(15).forEach { code ->
                    FilterChip(
                        selected = filter.countryCode == code,
                        onClick = { onSelectCountry(if (filter.countryCode == code) null else code) },
                        label = { Text("${GeoCountryHelper.flagEmoji(code)} ${GeoCountryHelper.countryNameFa(code)}") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (pagedServers.itemCount == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.empty_servers_title),
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.empty_servers_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { showAddDialog = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.add_server))
                            }
                            OutlinedButton(
                                onClick = {
                                    val clip = clipboard.getText()?.text.orEmpty()
                                    if (clip.isNotBlank()) onImportText(clip) {}
                                }
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("کلیپ‌بورد")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        count = pagedServers.itemCount,
                        key = pagedServers.itemKey { it.id }
                    ) { index ->
                        val server = pagedServers[index]
                        if (server != null) {
                            ServerItemCard(
                                server = server,
                                isActive = server.id == activeServerId,
                                onConnect = { onConnectServer(server) },
                                onTest = { onTestSingle(server) },
                                onFavorite = { onToggleFavorite(server) },
                                onDelete = { onDeleteServer(server) }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp)
                .testTag("add_server_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_server))
        }
    }

    if (showAddDialog) {
        AddServerDialog(
            onDismiss = { showAddDialog = false },
            onImport = { text ->
                onImportText(text) { showAddDialog = false }
            }
        )
    }

    if (showIpPoolDialog) {
        IpPoolGeneratorDialog(
            onDismiss = { showIpPoolDialog = false },
            onGenerate = { provider, count, port, sni ->
                onGenerateIpPool(provider, count, port, sni) { showIpPoolDialog = false }
            }
        )
    }
}

@Composable
private fun ServerItemCard(
    server: ServerEntity,
    isActive: Boolean,
    onConnect: () -> Unit,
    onTest: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val rahaColors = LocalRahaColors.current
    val pingColor = pingStatusColor(server.pingMs)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onConnect)
            .testTag("server_card_${server.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isActive) {
            rahaColors.connected.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) rahaColors.connected else rahaColors.cardBorder
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = GeoCountryHelper.flagEmoji(server.countryCode),
                    fontSize = 26.sp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = rahaColors.connected,
                                modifier = Modifier
                                    .size(16.dp)
                                    .padding(end = 4.dp)
                            )
                        }
                        Text(
                            text = server.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    LtrMonoText(
                        text = "${server.host}:${server.port}",
                        fontSizeSp = 11,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    LtrMonoText(
                        text = if (server.pingMs > 0) "${server.pingMs}ms" else "--",
                        fontSizeSp = 14,
                        fontWeight = FontWeight.Bold,
                        color = pingColor
                    )
                    if (server.score > 0f) {
                        Text(
                            text = "امتیاز ${server.score.toInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BadgeChip(
                        text = server.protocol,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        isMono = true
                    )
                    BadgeChip(
                        text = server.transport.uppercase(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        isMono = true
                    )
                    if (server.security != "none") {
                        BadgeChip(
                            text = server.security.uppercase(),
                            containerColor = rahaColors.connected.copy(alpha = 0.14f),
                            contentColor = rahaColors.connected,
                            isMono = true
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTest) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = stringResource(R.string.cd_test_ping),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onFavorite) {
                        Icon(
                            imageVector = if (server.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_favorite_toggle),
                            tint = if (server.isFavorite) rahaColors.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_item),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddServerDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_manual_link)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.manual_link_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.qr_payload_hint)) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_server_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) text = clip
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("کلیپ‌بورد")
                    }
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) text = clip
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("متن QR")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onImport(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("confirm_import_server_button")
            ) {
                Text(stringResource(R.string.import_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

@Composable
private fun IpPoolGeneratorDialog(
    onDismiss: () -> Unit,
    onGenerate: (IpPoolProvider, Int, Int, String) -> Unit
) {
    var selectedProvider by remember { mutableStateOf(IpPoolProvider.ALL) }
    var selectedCount by remember { mutableStateOf(200) }
    var selectedPort by remember { mutableStateOf(443) }
    var sni by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.generate_ip_pool)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "منبع رنج‌های عمومی CDN / Anycast:",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IpPoolProvider.entries.forEach { provider ->
                        FilterChip(
                            selected = selectedProvider == provider,
                            onClick = { selectedProvider = provider },
                            label = { Text(provider.displayNameFa) }
                        )
                    }
                }

                Text(
                    text = "تعداد IP تولیدی:",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(100, 200, 350, 500).forEach { count ->
                        FilterChip(
                            selected = selectedCount == count,
                            onClick = { selectedCount = count },
                            label = { Text("$count IP") }
                        )
                    }
                }

                Text(
                    text = "پورت مقصد:",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(443, 80, 8443, 2053, 2083, 2096).forEach { port ->
                        FilterChip(
                            selected = selectedPort == port,
                            onClick = { selectedPort = port },
                            label = { Text(port.toString()) }
                        )
                    }
                }

                OutlinedTextField(
                    value = sni,
                    onValueChange = { sni = it },
                    label = { Text("SNI / Host (اختیاری)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(selectedProvider, selectedCount, selectedPort, sni) },
                modifier = Modifier.testTag("confirm_generate_ip_pool_button")
            ) {
                Text("تولید و افزودن")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

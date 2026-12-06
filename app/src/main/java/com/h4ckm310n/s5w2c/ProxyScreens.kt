package com.h4ckm310n.s5w2c

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import kotlinx.coroutines.launch

@Composable
internal fun ProxyHomeScreen(state: ProxyState, traffic: ProxyTraffic, port: String?, onToggle: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ProxyStatusCard(state, onToggle)
            val onlineDevices = if (state == ProxyState.RUNNING) traffic.onlineDevices else null
            ProxyConnectionCard(onlineDevices, port)
            ProxyTrafficCard(traffic)
            ProjectCopyrightCard()
        }
    }
}

@Composable
private fun ProjectCopyrightCard() {
    val context = LocalContext.current
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                stringResource(R.string.project_copyright_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.project_copyright),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.project_maintainer),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.update_installed_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = { context.openProjectLink(PROJECT_URL) }) {
                Text(stringResource(R.string.project_open))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProxyStatusCard(state: ProxyState, onToggle: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineText = { Text(stringResource(state.status)) },
            overlineText = { Text(stringResource(R.string.proxy_home_status)) },
            leadingContent = {
                when (state) {
                    ProxyState.STOPPED -> Icon(Icons.Filled.Info, contentDescription = null)
                    ProxyState.STARTING -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    ProxyState.RUNNING -> Icon(Icons.Filled.CheckCircle, contentDescription = null)
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
        Button(
            onClick = onToggle,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
            Text(stringResource(state.action))
        }
    }
}

@Composable
private fun ProxyConnectionCard(onlineDevices: Int?, port: String?) {
    val context = LocalContext.current
    val addresses by remember(context) { context.observeWifiIpv4Addresses() }
        .collectAsState(initial = emptyList())
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onlineDevices != null) {
                val locale = LocalConfiguration.current.locales[0]
                val count = NumberFormat.getIntegerInstance(locale).format(onlineDevices)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.proxy_online_devices),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(count, style = MaterialTheme.typography.headlineSmall)
                }
                Divider()
            }
            ConnectionInfoRow(stringResource(R.string.proxy_local_ip), addresses.joinToString("\n").ifEmpty { "—" })
            ConnectionInfoRow(stringResource(R.string.proxy_setting_port), port ?: "—")
        }
    }
}

@Composable
private fun ConnectionInfoRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ProxyTrafficCard(traffic: ProxyTraffic) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.proxy_traffic_title),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium
        )
        TrafficMetric(
            label = stringResource(R.string.proxy_traffic_download),
            icon = Icons.Filled.KeyboardArrowDown,
            bytesPerSecond = traffic.downloadBytesPerSecond,
            totalBytes = traffic.downloadedBytes
        )
        Divider(modifier = Modifier.padding(horizontal = 16.dp))
        TrafficMetric(
            label = stringResource(R.string.proxy_traffic_upload),
            icon = Icons.Filled.KeyboardArrowUp,
            bytesPerSecond = traffic.uploadBytesPerSecond,
            totalBytes = traffic.uploadedBytes
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrafficMetric(label: String, icon: ImageVector, bytesPerSecond: Long, totalBytes: Long) {
    val context = LocalContext.current
    val rate = Formatter.formatShortFileSize(context, bytesPerSecond)
    val total = Formatter.formatShortFileSize(context, totalBytes)
    ListItem(
        headlineText = { Text(stringResource(R.string.proxy_traffic_rate, rate)) },
        overlineText = { Text(label) },
        supportingText = { Text(stringResource(R.string.proxy_traffic_total, total)) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ProxyLogsScreen(
    listState: LazyListState,
    filter: LogLevel?,
    onFilterChange: (LogLevel?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val filteredLogs by remember(filter) {
        derivedStateOf {
            val logs = Logger.items.toList()
            (if (filter == null) logs else logs.filter { it.level == filter }).asReversed()
        }
    }
    Column(Modifier.fillMaxSize()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(null, LogLevel.DEBUG, LogLevel.ERROR).forEach { level ->
                FilterChip(
                    selected = filter == level,
                    onClick = {
                        if (filter != level) {
                            scope.launch {
                                listState.scrollToItem(0)
                                onFilterChange(level)
                            }
                        }
                    },
                    label = { Text(stringResource(level.label)) }
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                reverseLayout = true,
                verticalArrangement = Arrangement.Top,
                contentPadding = PaddingValues(top = 4.dp)
            ) {
                // Keep a stable bottom item so new logs do not move a reader away from either anchor.
                item(key = "bottom") { Spacer(Modifier.height(8.dp)) }
                items(filteredLogs, key = { it.id }) { item ->
                    ListItem(
                        headlineText = { Text(item.content, fontFamily = FontFamily.Monospace) },
                        overlineText = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    stringResource(item.level.label),
                                    color = if (item.level == LogLevel.ERROR) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(onClick = { clipboard.setText(AnnotatedString(item.content)) }) {
                                    Icon(
                                        painterResource(R.drawable.ic_content_copy),
                                        contentDescription = stringResource(R.string.proxy_log_copy)
                                    )
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                    Divider(Modifier.padding(horizontal = 16.dp))
                }
            }
            if (filteredLogs.isEmpty()) {
                Text(
                    stringResource(if (Logger.items.isEmpty()) R.string.proxy_logs_empty else R.string.proxy_logs_filter_empty),
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (listState.canScrollBackward) {
                SmallFloatingActionButton(
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.proxy_logs_bottom))
                }
            }
        }
    }
}

private val LogLevel?.label: Int
    get() = when (this) {
        null -> R.string.proxy_logs_all
        LogLevel.DEBUG -> R.string.proxy_log_debug
        LogLevel.ERROR -> R.string.proxy_log_error
    }

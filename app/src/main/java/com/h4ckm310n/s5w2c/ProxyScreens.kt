package com.h4ckm310n.s5w2c

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProxyHomeScreen(state: ProxyState, onToggle: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProxyLogsScreen(listState: LazyListState) {
    if (Logger.items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.proxy_logs_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(Logger.items) { item ->
                val isDebug = item.type == 1
                ListItem(
                    headlineText = { Text(item.content, fontFamily = FontFamily.Monospace) },
                    overlineText = {
                        Text(
                            stringResource(if (isDebug) R.string.proxy_log_debug else R.string.proxy_log_error),
                            color = if (isDebug) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                Divider(Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

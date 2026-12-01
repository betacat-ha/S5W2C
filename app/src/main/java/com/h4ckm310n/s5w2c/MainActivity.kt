package com.h4ckm310n.s5w2c

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    private val configReady = mutableStateOf(false)
    private var selectedTab by mutableStateOf(ProxyTab.HOME)
    private val settingsNavigation =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                selectedTab = if (result.data?.getBooleanExtra(SHOW_LOGS, false) == true) {
                    ProxyTab.LOGS
                } else {
                    ProxyTab.HOME
                }
            }
        }
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) ProxyService.refreshNotification(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState?.getBoolean(SHOW_LOGS) == true) selectedTab = ProxyTab.LOGS
        ProxyWidgetProvider.updateAll(this)
        lifecycleScope.launch {
            try {
                ConfigManager.initConfig(configDataStore)
                configReady.value = true
            } catch (e: IOException) {
                Logger.err(getString(R.string.proxy_log_settings_load_failed, e.stackTraceToString()))
            }
        }
        setContent {
            val state by ProxyService.state.collectAsState()
            val logListState = rememberLazyListState()
            var logFilter by rememberSaveable { mutableStateOf<LogLevel?>(null) }
            LaunchedEffect(state) {
                if (state != ProxyState.STOPPED) requestNotificationPermission()
            }
            BackHandler(enabled = selectedTab == ProxyTab.LOGS) { selectedTab = ProxyTab.HOME }
            ProxyNavigationLayout(
                selectedTab = selectedTab,
                settingsEnabled = configReady.value,
                onSwitchTab = ::selectTab,
                actions = {
                    if (selectedTab == ProxyTab.LOGS) {
                        IconButton(onClick = Logger::clearLogs, enabled = Logger.items.isNotEmpty()) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.proxy_logs_clear))
                        }
                    }
                }
            ) {
                when (selectedTab) {
                    ProxyTab.HOME -> {
                        val traffic by ProxyService.traffic.collectAsState()
                        ProxyHomeScreen(state, traffic, onToggle = ::toggleProxy)
                    }
                    ProxyTab.LOGS -> ProxyLogsScreen(logListState, logFilter, onFilterChange = { logFilter = it })
                    ProxyTab.SETTINGS -> Unit
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        selectedTab = ProxyTab.HOME
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(SHOW_LOGS, selectedTab == ProxyTab.LOGS)
        super.onSaveInstanceState(outState)
    }

    private fun selectTab(tab: ProxyTab) {
        if (tab == ProxyTab.SETTINGS) {
            settingsNavigation.launch(Intent(this, SettingsActivity::class.java))
        } else {
            selectedTab = tab
        }
    }

    private fun toggleProxy() {
        if (ProxyService.state.value == ProxyState.STOPPED) {
            if (!ProxyService.start(this)) {
                Toast.makeText(this, R.string.proxy_policy_stop, Toast.LENGTH_SHORT).show()
            }
        } else {
            ProxyService.stop(this)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) return
        val preferences = getPreferences(MODE_PRIVATE)
        if (preferences.getBoolean("notification_permission_requested", false)) return
        preferences.edit().putBoolean("notification_permission_requested", true).apply()
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

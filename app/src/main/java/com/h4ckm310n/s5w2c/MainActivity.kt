package com.h4ckm310n.s5w2c

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : LocalizedActivity() {
    private val configReady = mutableStateOf(false)
    private var selectedTab by mutableStateOf(ProxyTab.HOME)
    private var settingsReturnTab = ProxyTab.HOME
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) ProxyService.refreshNotification(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val restoredTab = savedInstanceState?.getString(SELECTED_TAB)
            ?: ProxyTab.LOGS.name.takeIf { savedInstanceState?.getBoolean(LEGACY_SHOW_LOGS) == true }
        selectedTab = ProxyTab.values().firstOrNull { it.name == restoredTab } ?: ProxyTab.HOME
        if (savedInstanceState?.getBoolean(SETTINGS_RETURN_TO_LOGS) == true) settingsReturnTab = ProxyTab.LOGS
        ProxyWidgetProvider.updateAll(this)
        if (savedInstanceState == null && AppUpdates.autoCheckEnabled(this)) {
            AppUpdates.check(this, manual = false)
        }
        lifecycleScope.launch {
            try {
                ConfigManager.initConfig(configDataStore)
                configReady.value = true
            } catch (e: IOException) {
                Logger.err(getString(R.string.proxy_log_settings_load_failed, e.stackTraceToString()))
                if (selectedTab == ProxyTab.SETTINGS) selectedTab = settingsReturnTab
            }
        }
        setContent {
            val state by ProxyService.state.collectAsState()
            val updateCheck by AppUpdates.state.collectAsState()
            val logListState = rememberLazyListState()
            var logFilter by rememberSaveable { mutableStateOf<LogLevel?>(null) }
            LaunchedEffect(state) {
                if (state != ProxyState.STOPPED) requestNotificationPermission()
            }
            BackHandler(enabled = selectedTab != ProxyTab.HOME) {
                selectedTab = if (selectedTab == ProxyTab.SETTINGS) settingsReturnTab else ProxyTab.HOME
            }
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
                        val port = if (configReady.value) ConfigManager.getConfig("port") as String else null
                        ProxyHomeScreen(state, traffic, port, onToggle = ::toggleProxy)
                    }
                    ProxyTab.LOGS -> ProxyLogsScreen(logListState, logFilter, onFilterChange = { logFilter = it })
                    ProxyTab.SETTINGS -> if (configReady.value) {
                        ProxySettingsScreen(
                            updateCheck = updateCheck,
                            onSelectLanguage = ::selectLanguage,
                            onCancel = { selectedTab = settingsReturnTab }
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                UpdatePrompt(updateCheck)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        selectedTab = ProxyTab.HOME
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(SELECTED_TAB, selectedTab.name)
        outState.putBoolean(SETTINGS_RETURN_TO_LOGS, settingsReturnTab == ProxyTab.LOGS)
        super.onSaveInstanceState(outState)
    }

    private fun selectTab(tab: ProxyTab) {
        if (tab == ProxyTab.SETTINGS) settingsReturnTab = selectedTab
        selectedTab = tab
    }

    private fun selectLanguage(selection: AppLanguage) {
        AppLanguage.select(this, selection)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            ProxyWidgetProvider.updateAll(applicationContext)
            ProxyService.refreshNotification(this)
            recreate()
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

    private companion object {
        const val SELECTED_TAB = "selected_tab"
        const val SETTINGS_RETURN_TO_LOGS = "settings_return_to_logs"
        const val LEGACY_SHOW_LOGS = "com.h4ckm310n.s5w2c.SHOW_LOGS"
    }
}

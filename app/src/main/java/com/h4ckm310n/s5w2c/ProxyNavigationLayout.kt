package com.h4ckm310n.s5w2c

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.h4ckm310n.s5w2c.ui.theme.S5W2CTheme

internal enum class ProxyTab(@StringRes val label: Int, val icon: ImageVector) {
    HOME(R.string.proxy_nav_home, Icons.Filled.Home),
    LOGS(R.string.proxy_nav_logs, Icons.Filled.List),
    SETTINGS(R.string.proxy_nav_settings, Icons.Filled.Settings)
}

internal const val SHOW_LOGS = "com.h4ckm310n.s5w2c.SHOW_LOGS"

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ProxyNavigationLayout(
    selectedTab: ProxyTab,
    onSwitchTab: (ProxyTab) -> Unit,
    settingsEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    S5W2CTheme {
        val background = MaterialTheme.colorScheme.background
        val noInsets = WindowInsets(0, 0, 0, 0)
        Scaffold(
            containerColor = background,
            contentWindowInsets = noInsets,
            topBar = {
                val title = when (selectedTab) {
                    ProxyTab.HOME -> R.string.app_name
                    ProxyTab.LOGS -> R.string.proxy_logs_title
                    ProxyTab.SETTINGS -> R.string.proxy_nav_settings
                }
                TopAppBar(
                    title = { Text(stringResource(title)) },
                    actions = actions,
                    windowInsets = noInsets,
                    colors = TopAppBarDefaults.smallTopAppBarColors(containerColor = background)
                )
            },
            bottomBar = {
                NavigationBar(windowInsets = noInsets) {
                    ProxyTab.values().forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { if (selectedTab != tab) onSwitchTab(tab) },
                            enabled = tab != ProxyTab.SETTINGS || settingsEnabled,
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.label)) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                content()
            }
        }
    }
}

package com.h4ckm310n.s5w2c

import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.isDigitsOnly
import com.h4ckm310n.s5w2c.ui.theme.S5W2CTheme
import kotlinx.coroutines.runBlocking

class SettingsActivity : ComponentActivity() {
    private var notificationsEnabled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProxyNotificationSettings.ensureChannel(this)
        notificationsEnabled = ProxyNotificationSettings.notificationsEnabled(this)
        setContent {
            S5W2CTheme {
                val configs = remember { ConfigManager.getConfigs() }
                var startOnBoot by remember { mutableStateOf(ProxyBootSettings.isStartOnBootEnabled(this)) }
                var liveActivity by remember {
                    mutableStateOf(ProxyNotificationSettings.liveActivityEnabled(this))
                }
                val supportsLiveActivity = ProxyNotificationSettings.supportsLiveActivity
                LazyColumn(modifier = Modifier.padding(horizontal = 10.dp)) {
                    item {
                        SettingsSwitch(
                            title = R.string.proxy_start_on_boot,
                            description = R.string.proxy_start_on_boot_description,
                            checked = startOnBoot,
                            onCheckedChange = { enabled ->
                                ProxyBootSettings.setStartOnBootEnabled(this@SettingsActivity, enabled)
                                startOnBoot = enabled
                            }
                        )
                    }
                    item {
                        Button(
                            onClick = ::addDesktopWidget,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(stringResource(R.string.proxy_add_widget))
                        }
                    }
                    item {
                        SettingsSwitch(
                            title = R.string.proxy_notifications,
                            description = R.string.proxy_notifications_description,
                            checked = notificationsEnabled,
                            onCheckedChange = { openNotificationSettings() }
                        )
                    }
                    item {
                        SettingsSwitch(
                            title = R.string.proxy_live_activity,
                            description = when {
                                !supportsLiveActivity -> R.string.proxy_live_activity_unsupported
                                !notificationsEnabled -> R.string.proxy_live_activity_notifications_required
                                else -> R.string.proxy_live_activity_description
                            },
                            checked = liveActivity,
                            enabled = supportsLiveActivity && (notificationsEnabled || liveActivity),
                            onCheckedChange = { enabled ->
                                ProxyNotificationSettings.setLiveActivityEnabled(this@SettingsActivity, enabled)
                                liveActivity = enabled
                                ProxyService.refreshNotification(this@SettingsActivity)
                            }
                        )
                    }
                    item {
                        Divider()
                        Row(modifier = Modifier.padding(10.dp)) {
                            Button(onClick = {
                                runBlocking { ConfigManager.update(configs) }
                                ProxyService.stop(applicationContext)
                            }) { Text("保存") }
                            Spacer(modifier = Modifier.padding(10.dp))
                            Button(onClick = { finish() }) { Text("取消") }
                            Spacer(modifier = Modifier.padding(10.dp))
                            Button(onClick = {
                                configs.clear()
                                configs.addAll(ConfigManager.getDefaultConfigs())
                            }) { Text("恢复默认") }
                        }
                    }
                    items(configs.size) {
                        SettingInputItem(configs[it])
                        Spacer(modifier = Modifier.padding(10.dp))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val enabled = ProxyNotificationSettings.notificationsEnabled(this)
        if (enabled && !notificationsEnabled) ProxyService.refreshNotification(this)
        notificationsEnabled = enabled
    }

    private fun addDesktopWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, ProxyWidgetProvider::class.java)
        try {
            if (manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(provider, null, null)) return
        } catch (_: IllegalStateException) {
            // The launcher can reject requests if this activity is no longer in the foreground.
        }
        Toast.makeText(this, R.string.proxy_add_widget_manually, Toast.LENGTH_LONG).show()
    }

    private fun openNotificationSettings() {
        val appSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            if (getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
                val channelSettings = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, ProxyNotificationSettings.CHANNEL_ID)
                try {
                    startActivity(channelSettings)
                    return
                } catch (_: ActivityNotFoundException) {
                    // Fall back to the app's notification settings on this device.
                }
            }
            startActivity(appSettings)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.proxy_notifications_settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun SettingsSwitch(
    @StringRes title: Int,
    @StringRes description: Int,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val label = stringResource(title)
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = label }
            )
        }
        Text(
            text = stringResource(description),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingInputItem(item: MutableState<SettingItem>) {
    OutlinedTextField(
        label = {
            Text(ConfigManager.getDisplayName(item.value.name), color=Color.Black, fontSize=15.sp)
        },
        value = item.value.value as String,
        onValueChange = { newValue ->
            if (newValue.isDigitsOnly())
                item.value = item.value.copy(value=newValue)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        textStyle = TextStyle(color = Color.Black)
    )
}

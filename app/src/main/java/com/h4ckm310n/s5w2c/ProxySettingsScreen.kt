package com.h4ckm310n.s5w2c

import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.isDigitsOnly
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.runBlocking

private const val TIMEOUT_KEY = "timeout"
private const val BUFFER_SIZE_KEY = "forward_buff_size"

private val numericSettingRanges = mapOf(
    TIMEOUT_KEY to 0..(Int.MAX_VALUE / 1000),
    "port" to 1..65535,
    BUFFER_SIZE_KEY to 1..(Int.MAX_VALUE / 1024)
)
private val bufferSizePresets = listOf(16, 32, 64)
private val settingsDraftSaver = listSaver<MutableList<MutableState<SettingItem>>, Any>(
    save = { items -> items.flatMap { listOf(it.value.name, it.value.value) } },
    restore = { values ->
        values.chunked(2).map { (name, value) ->
            mutableStateOf(SettingItem(name as String, value))
        }.toMutableStateList()
    }
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProxySettingsScreen(
    updateCheck: UpdateCheck,
    onSelectLanguage: (AppLanguage) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var notificationsEnabled by remember(context) {
        mutableStateOf(ProxyNotificationSettings.notificationsEnabled(context))
    }
    var language by remember(context) { mutableStateOf(AppLanguage.selected(context)) }
    DisposableEffect(context, lifecycle) {
        ProxyNotificationSettings.ensureChannel(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val enabled = ProxyNotificationSettings.notificationsEnabled(context)
                if (enabled && !notificationsEnabled) ProxyService.refreshNotification(context)
                notificationsEnabled = enabled
                language = AppLanguage.selected(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val configs = rememberSaveable(saver = settingsDraftSaver) { ConfigManager.getConfigs() }
    var autoCheck by remember { mutableStateOf(AppUpdates.autoCheckEnabled(context)) }
    var updateChannel by remember { mutableStateOf(AppUpdates.channel(context)) }
    var startOnBoot by remember { mutableStateOf(ProxyBootSettings.isStartOnBootEnabled(context)) }
    var liveActivity by remember {
        mutableStateOf(ProxyNotificationSettings.liveActivityEnabled(context))
    }
    var liveSpeed by remember {
        mutableStateOf(ProxyNotificationSettings.liveActivitySpeed(context))
    }
    val supportsLiveActivity = ProxyNotificationSettings.supportsLiveActivity
    LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
        item {
            SettingsChoice(R.string.language_title, language, AppLanguage.values(), AppLanguage::label) { selection ->
                if (selection != language) {
                    onSelectLanguage(selection)
                    language = selection
                }
            }
        }
        item {
            Divider(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            SettingsGroupHeading(R.string.proxy_group_startup)
        }
        item {
            SettingsSwitch(
                title = R.string.proxy_start_on_boot,
                description = R.string.proxy_start_on_boot_description,
                checked = startOnBoot,
                onCheckedChange = { enabled ->
                    ProxyBootSettings.setStartOnBootEnabled(context, enabled)
                    startOnBoot = enabled
                }
            )
        }
        item {
            Button(
                onClick = { context.addDesktopWidget() },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(stringResource(R.string.proxy_add_widget))
            }
        }
        item {
            Divider(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            SettingsGroupHeading(R.string.proxy_group_notifications)
        }
        item {
            SettingsSwitch(
                title = R.string.proxy_notifications,
                description = R.string.proxy_notifications_description,
                checked = notificationsEnabled,
                onCheckedChange = { context.openNotificationSettings() }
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
                    ProxyNotificationSettings.setLiveActivityEnabled(context, enabled)
                    liveActivity = enabled
                    ProxyService.refreshNotification(context)
                }
            )
        }
        if (supportsLiveActivity) {
            item {
                LiveActivitySpeedSetting(liveSpeed) { speed ->
                    if (speed != liveSpeed) {
                        ProxyNotificationSettings.setLiveActivitySpeed(context, speed)
                        liveSpeed = speed
                        if (liveActivity) ProxyService.refreshNotification(context)
                    }
                }
            }
        }
        item {
            Divider(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            SettingsGroupHeading(R.string.update_settings_title)
        }
        item {
            SettingsChoice(
                R.string.update_channel,
                updateChannel,
                UpdateChannel.values(),
                UpdateChannel::label
            ) { selection ->
                AppUpdates.setChannel(context, selection)
                updateChannel = selection
            }
        }
        item {
            SettingsSwitch(
                title = R.string.update_auto_check,
                checked = autoCheck,
                onCheckedChange = { enabled ->
                    AppUpdates.setAutoCheckEnabled(context, enabled)
                    autoCheck = enabled
                }
            )
        }
        item {
            Button(
                onClick = { AppUpdates.check(context, manual = true) },
                enabled = updateCheck != UpdateCheck.Checking,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                val label = if (updateCheck == UpdateCheck.Checking) {
                    R.string.update_checking
                } else {
                    R.string.update_check_button
                }
                Text(stringResource(label))
            }
        }
        item {
            Divider(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            SettingsGroupHeading(R.string.proxy_group_parameters)
        }
        items(configs, key = { it.value.name }) { config ->
            Column(Modifier.padding(horizontal = 16.dp)) {
                SettingInputItem(config)
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
        item {
            val canSave = configs.all { state ->
                val config = state.value
                val number = (config.value as String).toIntOrNull()
                number != null && number in numericSettingRanges.getValue(config.name)
            }
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(enabled = canSave, onClick = {
                    runBlocking { ConfigManager.update(configs) }
                    ProxyService.stop(context.applicationContext)
                }) { Text(stringResource(R.string.proxy_settings_save)) }
                Button(onClick = onCancel) { Text(stringResource(R.string.proxy_settings_cancel)) }
                Button(onClick = {
                    configs.clear()
                    configs.addAll(ConfigManager.getDefaultConfigs())
                }) { Text(stringResource(R.string.proxy_settings_reset)) }
            }
        }
    }
}

private fun Context.addDesktopWidget() {
    val manager = AppWidgetManager.getInstance(this)
    val provider = ComponentName(this, ProxyWidgetProvider::class.java)
    try {
        if (manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(provider, null, null)) return
    } catch (_: IllegalStateException) {
        // The launcher can reject requests if this activity is no longer in the foreground.
    }
    Toast.makeText(this, R.string.proxy_add_widget_manually, Toast.LENGTH_LONG).show()
}

private fun Context.openNotificationSettings() {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SettingsChoice(
    @StringRes titleRes: Int,
    current: T,
    choices: Array<T>,
    optionLabel: (T) -> Int,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val title = stringResource(titleRes)
    ListItem(
        headlineText = { Text(title) },
        trailingContent = {
            Box {
                val currentLabel = stringResource(optionLabel(current))
                TextButton(
                    onClick = { expanded = true },
                    modifier = Modifier.semantics { contentDescription = "$title, $currentLabel" }
                ) {
                    Text(currentLabel)
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    choices.forEach { choice ->
                        DropdownMenuItem(
                            text = { Text(stringResource(optionLabel(choice))) },
                            modifier = Modifier.semantics { selected = choice == current },
                            onClick = {
                                expanded = false
                                onSelect(choice)
                            }
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@Composable
private fun SettingsGroupHeading(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
            .semantics { heading() },
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveActivitySpeedSetting(current: LiveActivitySpeed, onSelect: (LiveActivitySpeed) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        headlineText = { Text(stringResource(R.string.proxy_live_activity_speed)) },
        trailingContent = {
            Box {
                TextButton(onClick = { menuOpen = true }) {
                    Text(stringResource(current.label))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    LiveActivitySpeed.values().forEach { speed ->
                        DropdownMenuItem(
                            text = { Text(stringResource(speed.label)) },
                            modifier = Modifier.semantics { selected = speed == current },
                            onClick = {
                                menuOpen = false
                                onSelect(speed)
                            }
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSwitch(
    @StringRes title: Int,
    @StringRes description: Int? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val label = stringResource(title)
    ListItem(
        headlineText = { Text(label) },
        supportingText = description?.let { { Text(stringResource(it)) } },
        trailingContent = {
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = label }
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SettingInputItem(item: MutableState<SettingItem>) {
    val name = item.value.name
    val value = item.value.value as String
    val range = numericSettingRanges.getValue(name)
    val number = value.toIntOrNull()?.takeIf { it in range }
    val hasError = number == null
    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(),
        label = {
            Text(stringResource(ConfigManager.getDisplayNameRes(name)), fontSize = 15.sp)
        },
        value = value,
        onValueChange = { newValue ->
            if (newValue.isDigitsOnly())
                item.value = item.value.copy(value = newValue)
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        singleLine = true,
        isError = hasError,
        trailingIcon = if (name == TIMEOUT_KEY) {
            {
                Row {
                    TimeoutStepButton(
                        icon = Icons.Filled.KeyboardArrowDown,
                        description = R.string.proxy_timeout_decrease,
                        enabled = number != null && number > range.first,
                        onClick = { number?.let { item.value = item.value.copy(value = (it - 1).toString()) } }
                    )
                    TimeoutStepButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        description = R.string.proxy_timeout_increase,
                        enabled = number != null && number < range.last,
                        onClick = { number?.let { item.value = item.value.copy(value = (it + 1).toString()) } }
                    )
                }
            }
        } else null,
        supportingText = if (hasError) {
            { Text(stringResource(R.string.proxy_numeric_setting_invalid, range.first, range.last)) }
        } else null
    )
    if (name == BUFFER_SIZE_KEY) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            bufferSizePresets.forEach { preset ->
                FilterChip(
                    selected = number == preset,
                    onClick = { item.value = item.value.copy(value = preset.toString()) },
                    label = { Text(stringResource(R.string.proxy_buffer_size_preset, preset)) }
                )
            }
        }
    }
}

@Composable
private fun TimeoutStepButton(
    icon: ImageVector,
    @StringRes description: Int,
    enabled: Boolean,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, contentDescription = stringResource(description))
    }
}

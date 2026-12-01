package com.h4ckm310n.s5w2c

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.h4ckm310n.s5w2c.ui.theme.S5W2CTheme
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    private val configReady = mutableStateOf(false)
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) ProxyService.refreshNotification(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProxyWidgetProvider.updateAll(this)
        lifecycleScope.launch {
            try {
                ConfigManager.initConfig(configDataStore)
                configReady.value = true
            } catch (e: IOException) {
                Logger.err("Unable to load settings\n${e.stackTraceToString()}")
            }
        }
        setContent {
            val state by ProxyService.state.collectAsState()
            LaunchedEffect(state) {
                if (state != ProxyState.STOPPED) requestNotificationPermission()
            }
            S5W2CTheme {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(modifier = Modifier.padding(10.dp)) {
                        Button(onClick = {
                            if (state == ProxyState.STOPPED) {
                                if (!ProxyService.start(this@MainActivity)) {
                                    Toast.makeText(this@MainActivity, R.string.proxy_policy_stop, Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                ProxyService.stop(this@MainActivity)
                            }
                        }) {
                            Text(stringResource(state.action))
                        }
                        Spacer(modifier = Modifier.padding(10.dp))
                        Button(onClick = { Logger.clearLogs() }) {
                            Text(text = "清空日志")
                        }
                        Spacer(modifier = Modifier.padding(10.dp))
                        Button(enabled = configReady.value, onClick = {
                            val intent = Intent(baseContext, SettingsActivity::class.java)
                            startActivity(intent)
                        }) {
                            Text(text = "设置")
                        }
                    }

                    Text(stringResource(state.status))
                    Text(text = "运行日志")
                    Spacer(modifier = Modifier.padding(5.dp))
                    LazyColumn {
                        items(Logger.items.size) {
                            LogUIItem(type = Logger.items[it].type, content = Logger.items[it].content)
                        }
                    }
                }
            }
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

@Composable
fun LogUIItem(type: Int, content: String) {
    Row(modifier = Modifier.padding(10.dp)) {
        Text(text = if (type == 1) "Debug" else "Error")
        Spacer(modifier = Modifier.padding(10.dp))
        Text(text = content)
    }
}



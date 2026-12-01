package com.h4ckm310n.s5w2c

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ProxyState(val status: Int, val action: Int) {
    STOPPED(R.string.proxy_stopped, R.string.proxy_start),
    STARTING(R.string.proxy_starting, R.string.proxy_stop),
    RUNNING(R.string.proxy_running, R.string.proxy_stop)
}

class ProxyService : Service() {
    private val scope = MainScope()
    private var server: ProxyServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (state.value != ProxyState.STOPPED) {
            if (intent?.action == REFRESH_NOTIFICATION) {
                startForeground(NOTIFICATION_ID, notification(state.value))
            }
            return START_STICKY
        }
        if (intent?.action == REFRESH_NOTIFICATION) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        ProxyNotificationSettings.ensureChannel(this)
        try {
            startForeground(NOTIFICATION_ID, notification(ProxyState.STARTING))
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Logger.err(getString(R.string.proxy_policy_stop))
            stopSelf()
            return START_NOT_STICKY
        }
        publish(ProxyState.STARTING)
        Logger.clearLogs()

        scope.launch {
            try {
                ConfigManager.initConfig(configDataStore)
                val proxy = ProxyServer(NetworkManager(applicationContext)) { error ->
                    scope.launch { fail(error) }
                }
                server = proxy
                withContext(Dispatchers.IO) { proxy.startServer() }
                startForeground(NOTIFICATION_ID, notification(ProxyState.RUNNING))
                publish(ProxyState.RUNNING)
                Logger.log("Service start")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        server?.stopServer()
        stopForeground(STOP_FOREGROUND_REMOVE)
        publish(ProxyState.STOPPED)
        Logger.log("Service stop")
        super.onDestroy()
    }

    private fun fail(error: Exception) {
        Logger.err("Server failed\n${error.stackTraceToString()}")
        stopSelf()
    }

    private fun publish(value: ProxyState) {
        _state.value = value
        ProxyWidgetProvider.updateAll(this)
    }

    private fun notification(value: ProxyState): Notification =
        Notification.Builder(this, ProxyNotificationSettings.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_proxy)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(value.status))
            .setContentIntent(ProxyControlReceiver.openApp(this))
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (value == ProxyState.RUNNING && ProxyNotificationSettings.liveActivityEnabled(this@ProxyService)) {
                    addExtras(Bundle().apply {
                        putBoolean(ProxyNotificationSettings.REQUEST_PROMOTED_ONGOING, true)
                    })
                }
            }
            .addAction(
                Notification.Action.Builder(
                    null,
                    getString(R.string.proxy_stop),
                    ProxyControlReceiver.pendingAction(this, ProxyControlReceiver.STOP)
                ).build()
            )
            .build()

    companion object {
        private const val NOTIFICATION_ID = 1
        private const val REFRESH_NOTIFICATION = "com.h4ckm310n.s5w2c.action.REFRESH_NOTIFICATION"
        private val _state = MutableStateFlow(ProxyState.STOPPED)
        val state = _state.asStateFlow()

        fun start(context: Context): Boolean {
            if (!requestStart(context)) return false
            ProxyBootSettings.setProxyEnabled(context, true)
            return true
        }

        fun restoreOnBoot(context: Context) {
            val shouldRestore = ProxyBootSettings.shouldRestoreOnNewBoot(context) ?: return
            ProxyBootSettings.setProxyEnabled(context, shouldRestore && requestStart(context))
        }

        private fun requestStart(context: Context): Boolean {
            return try {
                context.startForegroundService(Intent(context, ProxyService::class.java))
                true
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Logger.err(context.getString(R.string.proxy_policy_stop))
                false
            }
        }

        fun stop(context: Context) {
            ProxyBootSettings.setProxyEnabled(context, false)
            context.stopService(Intent(context, ProxyService::class.java))
        }

        fun refreshNotification(context: Context) {
            if (state.value == ProxyState.STOPPED) return
            context.startService(Intent(context, ProxyService::class.java).setAction(REFRESH_NOTIFICATION))
        }
    }
}

package com.h4ckm310n.s5w2c

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.IBinder
import android.os.LocaleList
import android.os.SystemClock
import android.text.format.Formatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ProxyState(val status: Int, val action: Int) {
    STOPPED(R.string.proxy_stopped, R.string.proxy_start),
    STARTING(R.string.proxy_starting, R.string.proxy_stop),
    RUNNING(R.string.proxy_running, R.string.proxy_stop)
}

class ProxyService : Service() {
    private data class LiveRate(val title: String, val chip: String)

    private val scope = MainScope()
    private var server: ProxyServer? = null
    private var trafficCounter: ProxyTrafficCounter? = null
    private var liveSpeed: LiveActivitySpeed? = null
    private var postedLiveRate: LiveRate? = null
    private var notificationLocales = LocaleList.getEmptyLocaleList()
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val locales = AppLanguage.localizedContext(this).resources.configuration.locales
        if (locales == notificationLocales) return
        notificationLocales = locales
        ProxyNotificationSettings.ensureChannel(this)
        if (notificationManager.activeNotifications.any { it.id == NOTIFICATION_ID && it.tag == null }) {
            val rate = liveSpeed?.let { liveRate(it, _traffic.value) }
            notificationManager.notify(NOTIFICATION_ID, notification(state.value, rate))
            postedLiveRate = rate
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (state.value != ProxyState.STOPPED) {
            if (intent?.action == REFRESH_NOTIFICATION) {
                showForegroundNotification(state.value)
            }
            return START_STICKY
        }
        if (intent?.action == REFRESH_NOTIFICATION) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        ProxyNotificationSettings.ensureChannel(this)
        try {
            showForegroundNotification(ProxyState.STARTING)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Logger.err(appString(R.string.proxy_policy_stop))
            stopSelf()
            return START_NOT_STICKY
        }
        val counter = ProxyTrafficCounter()
        trafficCounter = counter
        _traffic.value = counter.snapshot()
        publish(ProxyState.STARTING)
        Logger.clearLogs()
        sampleTraffic(counter)

        scope.launch {
            try {
                ConfigManager.initConfig(configDataStore)
                val proxy = ProxyServer(applicationContext, NetworkManager(applicationContext), counter) { error ->
                    scope.launch { fail(error) }
                }
                server = proxy
                withContext(Dispatchers.IO) { proxy.startServer() }
                showForegroundNotification(ProxyState.RUNNING)
                publish(ProxyState.RUNNING)
                Logger.log(appString(R.string.proxy_log_service_started))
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
        trafficCounter?.let { _traffic.value = it.snapshot() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        publish(ProxyState.STOPPED)
        Logger.log(appString(R.string.proxy_log_service_stopped))
        super.onDestroy()
    }

    private fun fail(error: Exception) {
        Logger.err(appString(R.string.proxy_log_server_failed, error.stackTraceToString()))
        stopSelf()
    }

    private fun sampleTraffic(counter: ProxyTrafficCounter) {
        scope.launch {
            var previous = counter.snapshot()
            var previousTime = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(1_000)
                val sample = counter.snapshot()
                val now = SystemClock.elapsedRealtime()
                val traffic = sample.withRatesSince(previous, now - previousTime)
                _traffic.value = traffic
                updateLiveRate(traffic)
                previous = sample
                previousTime = now
            }
        }
    }

    private fun publish(value: ProxyState) {
        _state.value = value
        ProxyWidgetProvider.updateAll(this)
    }

    private fun showForegroundNotification(value: ProxyState) {
        liveSpeed = if (value == ProxyState.RUNNING && ProxyNotificationSettings.liveActivityEnabled(this)) {
            ProxyNotificationSettings.liveActivitySpeed(this)
        } else {
            null
        }
        val rate = liveSpeed?.let { liveRate(it, _traffic.value) }
        startForeground(NOTIFICATION_ID, notification(value, rate))
        notificationLocales = AppLanguage.localizedContext(this).resources.configuration.locales
        postedLiveRate = rate
    }

    private fun updateLiveRate(traffic: ProxyTraffic) {
        if (state.value != ProxyState.RUNNING) return
        val speed = liveSpeed ?: return
        val rate = liveRate(speed, traffic)
        if (rate == postedLiveRate) return
        // Leave a dismissed notification alone until the user explicitly refreshes it.
        if (notificationManager.activeNotifications.none { it.id == NOTIFICATION_ID && it.tag == null }) {
            liveSpeed = null
            return
        }
        notificationManager.notify(NOTIFICATION_ID, notification(ProxyState.RUNNING, rate))
        postedLiveRate = rate
    }

    private fun liveRate(speed: LiveActivitySpeed, traffic: ProxyTraffic): LiveRate {
        val bytesPerSecond = speed.bytesPerSecond(traffic)
        val rate = getString(R.string.proxy_traffic_rate, Formatter.formatShortFileSize(this, bytesPerSecond))
        return LiveRate(
            title = getString(R.string.proxy_live_activity_rate_title, getString(speed.label), rate),
            chip = formatLiveActivityChip(bytesPerSecond, resources.configuration.locales[0])
        )
    }

    private fun notification(value: ProxyState, liveRate: LiveRate?): Notification =
        Notification.Builder(this, ProxyNotificationSettings.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_proxy)
            .setContentTitle(liveRate?.title ?: getString(R.string.app_name))
            .setContentText(appString(value.status))
            .setContentIntent(ProxyControlReceiver.openApp(this))
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (liveRate != null) {
                    addExtras(Bundle().apply {
                        putBoolean(ProxyNotificationSettings.REQUEST_PROMOTED_ONGOING, true)
                        putString(ProxyNotificationSettings.SHORT_CRITICAL_TEXT, liveRate.chip)
                    })
                }
            }
            .addAction(
                Notification.Action.Builder(
                    null,
                    appString(R.string.proxy_stop),
                    ProxyControlReceiver.pendingAction(this, ProxyControlReceiver.STOP)
                ).build()
            )
            .build()

    companion object {
        private const val NOTIFICATION_ID = 1
        private const val REFRESH_NOTIFICATION = "com.h4ckm310n.s5w2c.action.REFRESH_NOTIFICATION"
        private val _state = MutableStateFlow(ProxyState.STOPPED)
        val state = _state.asStateFlow()
        private val _traffic = MutableStateFlow(ProxyTraffic())
        internal val traffic = _traffic.asStateFlow()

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
                Logger.err(context.appString(R.string.proxy_policy_stop))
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

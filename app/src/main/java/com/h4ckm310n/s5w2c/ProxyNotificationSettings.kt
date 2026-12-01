package com.h4ckm310n.s5w2c

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

internal object ProxyNotificationSettings {
    const val CHANNEL_ID = "proxy_service"
    // Public notification extra introduced in SDK 36.1.
    const val REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    // The same extra used by Notification.Builder.setShortCriticalText on newer SDKs.
    const val SHORT_CRITICAL_TEXT = "android.shortCriticalText"
    private const val LIVE_ACTIVITY = "live_activity"
    private const val LIVE_ACTIVITY_SPEED = "live_activity_speed"
    private const val ANDROID_16_QPR2 = 3600001

    val supportsLiveActivity: Boolean by lazy {
        Build.VERSION.SDK_INT > 36 || (Build.VERSION.SDK_INT == 36 && runCatching {
            Build.VERSION::class.java.getField("SDK_INT_FULL").getInt(null) >= ANDROID_16_QPR2
        }.getOrDefault(false))
    }

    fun ensureChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.proxy_notification_channel), NotificationManager.IMPORTANCE_LOW)
        )
    }

    fun notificationsEnabled(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun liveActivityEnabled(context: Context): Boolean =
        supportsLiveActivity && preferences(context).getBoolean(LIVE_ACTIVITY, false)

    fun setLiveActivityEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(LIVE_ACTIVITY, enabled).apply()
    }

    fun liveActivitySpeed(context: Context): LiveActivitySpeed {
        val saved = preferences(context).getString(LIVE_ACTIVITY_SPEED, null)
        return LiveActivitySpeed.values().firstOrNull { it.name == saved } ?: LiveActivitySpeed.DOWNLOAD
    }

    fun setLiveActivitySpeed(context: Context, speed: LiveActivitySpeed) {
        preferences(context).edit().putString(LIVE_ACTIVITY_SPEED, speed.name).apply()
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences("proxy_notifications", Context.MODE_PRIVATE)
}

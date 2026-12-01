package com.h4ckm310n.s5w2c

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings

internal object ProxyBootSettings {
    private const val FILE_NAME = "proxy_boot"
    private const val START_ON_BOOT = "start_on_boot"
    private const val PROXY_ENABLED = "proxy_enabled"
    private const val RECORDED_BOOT = "recorded_boot"
    private const val UNKNOWN_BOOT = -1

    fun isStartOnBootEnabled(context: Context): Boolean =
        preferences(context).getBoolean(START_ON_BOOT, false)

    fun setStartOnBootEnabled(context: Context, enabled: Boolean) {
        save(context, preferences(context).edit().putBoolean(START_ON_BOOT, enabled))
    }

    fun setProxyEnabled(context: Context, enabled: Boolean) {
        save(
            context,
            preferences(context).edit()
                .putBoolean(PROXY_ENABLED, enabled)
                .putInt(RECORDED_BOOT, bootCount(context))
        )
    }

    fun shouldRestoreOnNewBoot(context: Context): Boolean? {
        val preferences = preferences(context)
        val currentBoot = bootCount(context)
        val recordedBoot = preferences.getInt(RECORDED_BOOT, UNKNOWN_BOOT)
        val bootCountsKnown = currentBoot != UNKNOWN_BOOT && recordedBoot != UNKNOWN_BOOT

        // Android can deliver BOOT_COMPLETED again when the app leaves the stopped state.
        if (bootCountsKnown && currentBoot == recordedBoot) return null
        return preferences.getBoolean(START_ON_BOOT, false) &&
            preferences.getBoolean(PROXY_ENABLED, false) &&
            (!bootCountsKnown || recordedBoot == currentBoot - 1)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, UNKNOWN_BOOT)

    private fun save(context: Context, editor: SharedPreferences.Editor) {
        // Finish the write before returning so an immediate device restart sees the choice.
        if (!editor.commit()) {
            Logger.err(context.getString(R.string.proxy_boot_save_failed))
        }
    }
}

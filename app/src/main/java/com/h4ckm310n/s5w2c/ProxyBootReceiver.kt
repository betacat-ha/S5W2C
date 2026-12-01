package com.h4ckm310n.s5w2c

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ProxyBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ProxyService.restoreOnBoot(context)
        }
    }
}

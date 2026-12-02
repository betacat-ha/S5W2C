package com.h4ckm310n.s5w2c

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class ProxyControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            START -> if (!ProxyService.start(context)) {
                Toast.makeText(context, context.appString(R.string.proxy_start_blocked), Toast.LENGTH_SHORT).show()
            }
            STOP -> {
                ProxyService.stop(context)
                if (ProxyService.state.value == ProxyState.STOPPED) {
                    ProxyWidgetProvider.updateAll(context)
                }
            }
        }
    }

    companion object {
        const val START = "com.h4ckm310n.s5w2c.action.START_PROXY"
        const val STOP = "com.h4ckm310n.s5w2c.action.STOP_PROXY"

        fun pendingAction(context: Context, action: String): PendingIntent =
            PendingIntent.getBroadcast(
                context, 0, Intent(context, ProxyControlReceiver::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE
            )

        fun appIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun openApp(context: Context): PendingIntent =
            PendingIntent.getActivity(context, 0, appIntent(context), PendingIntent.FLAG_IMMUTABLE)
    }
}

package com.h4ckm310n.s5w2c

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class ProxyWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        update(context, manager, appWidgetIds)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ProxyWidgetProvider::class.java))
            update(context, manager, ids)
        }

        private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val state = ProxyService.state.value
            val action = if (state == ProxyState.STOPPED) ProxyControlReceiver.START else ProxyControlReceiver.STOP
            val views = RemoteViews(context.packageName, R.layout.proxy_widget).apply {
                setTextViewText(R.id.widget_status, context.appString(state.status))
                setTextViewText(R.id.widget_toggle, context.appString(state.action))
                setOnClickPendingIntent(R.id.widget_toggle, ProxyControlReceiver.pendingAction(context, action))
                setOnClickPendingIntent(R.id.widget_title, ProxyControlReceiver.openApp(context))
            }
            manager.updateAppWidget(ids, views)
        }
    }
}

package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.model.ConnectionPhase
import com.example.data.parser.GeoCountryHelper
import com.example.vpn.VpnStateManager

class VpnAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_VPN -> {
                val state = VpnStateManager.state.value
                val active = state.phase == ConnectionPhase.CONNECTED ||
                    state.phase == ConnectionPhase.CONNECTING
                if (active) {
                    VpnStateManager.startDisconnect(context)
                } else {
                    if (VpnService.prepare(context) == null) {
                        VpnStateManager.startConnect(context)
                    } else {
                        val open = Intent(context, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(open)
                    }
                }
            }
            VpnStateManager.ACTION_VPN_STATE_CHANGED -> {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, VpnAppWidgetProvider::class.java))
                ids.forEach { updateWidget(context, mgr, it) }
            }
        }
    }

    private fun updateWidget(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_vpn)
        val state = VpnStateManager.state.value
        val isConnected = state.phase == ConnectionPhase.CONNECTED

        val statusText = when (state.phase) {
            ConnectionPhase.CONNECTED -> context.getString(R.string.status_connected)
            ConnectionPhase.CONNECTING -> context.getString(R.string.status_connecting)
            ConnectionPhase.RECONNECTING -> context.getString(R.string.status_reconnecting)
            ConnectionPhase.DISCONNECTING -> context.getString(R.string.status_disconnecting)
            ConnectionPhase.ERROR -> context.getString(R.string.status_error)
            ConnectionPhase.DISCONNECTED -> context.getString(R.string.status_disconnected)
        }

        val serverText = if (state.activeServerName.isNotBlank()) {
            val flag = GeoCountryHelper.flagEmoji(state.activeCountryCode)
            val ping = if (state.currentPingMs > 0) " • ${state.currentPingMs}ms" else ""
            "$flag ${state.activeServerName}$ping"
        } else {
            context.getString(R.string.widget_tap_to_connect)
        }

        views.setTextViewText(R.id.widget_status, statusText)
        views.setTextViewText(R.id.widget_server, serverText)
        views.setInt(
            R.id.widget_toggle_button,
            "setBackgroundResource",
            if (isConnected) R.drawable.bg_widget_btn_on else R.drawable.bg_widget_btn_off
        )

        val toggleIntent = Intent(context, VpnAppWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE_VPN
        }
        val togglePi = PendingIntent.getBroadcast(
            context,
            0,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_toggle_button, togglePi)

        val openAppPi = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppPi)

        manager.updateAppWidget(widgetId, views)
    }

    companion object {
        const val ACTION_TOGGLE_VPN = "com.example.ACTION_WIDGET_TOGGLE_VPN"
    }
}

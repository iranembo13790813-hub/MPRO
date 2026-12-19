package com.example.tile

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.data.model.ConnectionPhase
import com.example.vpn.VpnStateManager

class VpnQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val state = VpnStateManager.state.value
        val isActive = state.phase == ConnectionPhase.CONNECTED ||
            state.phase == ConnectionPhase.CONNECTING ||
            state.phase == ConnectionPhase.RECONNECTING

        if (isActive) {
            VpnStateManager.startDisconnect(this)
        } else {
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                val appIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pi = android.app.PendingIntent.getActivity(
                        this,
                        0,
                        appIntent,
                        android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                    startActivityAndCollapse(pi)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(appIntent)
                }
            } else {
                VpnStateManager.startConnect(this)
            }
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val state = VpnStateManager.state.value
        tile.label = getString(R.string.tile_label)
        when (state.phase) {
            ConnectionPhase.CONNECTED -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val ping = if (state.currentPingMs > 0) "${state.currentPingMs}ms" else "متصل"
                    tile.subtitle = state.activeServerName.ifBlank { ping }
                }
            }
            ConnectionPhase.CONNECTING, ConnectionPhase.RECONNECTING -> {
                tile.state = Tile.STATE_UNAVAILABLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.status_connecting)
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.status_disconnected)
                }
            }
        }
        tile.updateTile()
    }
}

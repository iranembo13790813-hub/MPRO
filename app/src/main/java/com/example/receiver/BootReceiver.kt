package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.example.RahaVpnApplication
import com.example.vpn.VpnStateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? RahaVpnApplication ?: return@launch
                val settings = app.container.settingsDataStore.currentSettings()
                if (settings.connectOnBoot && VpnService.prepare(context) == null) {
                    VpnStateManager.startConnect(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

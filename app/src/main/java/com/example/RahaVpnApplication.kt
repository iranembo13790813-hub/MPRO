package com.example

import android.app.Application
import com.example.di.AppContainer
import com.example.worker.SubscriptionSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class RahaVpnApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            val settings = container.settingsDataStore.settingsFlow.first()
            SubscriptionSyncWorker.schedule(this@RahaVpnApplication, settings.autoUpdateHours)
        }
    }
}

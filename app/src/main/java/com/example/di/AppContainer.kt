package com.example.di

import android.content.Context
import com.example.ai.AiDoctorRepository
import com.example.ai.DiagnosticsCollector
import com.example.data.local.RahaVpnDatabase
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.ServerRepository
import com.example.vpn.DelayTestEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: RahaVpnDatabase = RahaVpnDatabase.getInstance(appContext)
    val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)
    val serverRepository: ServerRepository = ServerRepository(
        serverDao = database.serverDao(),
        subscriptionDao = database.subscriptionDao()
    )
    val delayTestEngine: DelayTestEngine = DelayTestEngine()
    val diagnosticsCollector: DiagnosticsCollector = DiagnosticsCollector(appContext, serverRepository)
    val aiDoctorRepository: AiDoctorRepository = AiDoctorRepository()
}

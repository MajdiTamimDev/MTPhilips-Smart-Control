package com.example

import android.app.Application
import com.example.audio.Tat3020AudioEngine
import com.example.ble.Tat3020BleManager
import com.example.data.AppPreferencesRepository
import com.example.system.DeviceActionsHelper

class Tat3020App : Application() {
  lateinit var preferencesRepository: AppPreferencesRepository
    private set

  lateinit var bleManager: Tat3020BleManager
    private set

  lateinit var audioEngine: Tat3020AudioEngine
    private set

  lateinit var deviceActions: DeviceActionsHelper
    private set

  override fun onCreate() {
    super.onCreate()
    preferencesRepository = AppPreferencesRepository(this)
    bleManager = Tat3020BleManager(this, preferencesRepository)
    audioEngine = Tat3020AudioEngine(this)
    deviceActions = DeviceActionsHelper(this)
  }
}

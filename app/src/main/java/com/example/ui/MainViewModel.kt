package com.example.ui

import android.app.Application
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.Tat3020App
import com.example.audio.EqPresetsCatalog
import com.example.ble.RcspProtocol
import com.example.ble.Tat3020BleService
import com.example.model.AncMode
import com.example.model.AppLanguage
import com.example.model.AppTab
import com.example.model.AudioDiagnostics
import com.example.model.BatteryState
import com.example.model.BleConnectionState
import com.example.model.BleDiagnostics
import com.example.model.DisplayMode
import com.example.model.HexLogEntry
import com.example.model.RefreshRateOption
import com.example.model.SavedLocation
import com.example.model.ThemePreset
import com.example.model.TransportType
import com.example.model.UserPreferences
import com.example.system.PermissionStatusItem
import com.example.ui.i18n.resolveStrings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HardwareCheckReport(
  val bluetoothOn: Boolean = false,
  val earbudsPaired: Boolean = false,
  val bleConnected: Boolean = false,
  val rcspServiceFound: Boolean = false,
  val notificationsEnabled: Boolean = false,
  val packetsReceived: Boolean = false,
  val batteryParsed: Boolean = false,
  val equalizerOk: Boolean = false,
  val bassBoostOk: Boolean = false,
  val loudnessBoostOk: Boolean = false,
  val locationPermOk: Boolean = false,
  val callControlPermOk: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as Tat3020App
  private val prefsRepo = app.preferencesRepository
  private val ble = app.bleManager
  private val audio = app.audioEngine
  private val actions = app.deviceActions

  val preferences: StateFlow<UserPreferences> =
    prefsRepo.preferencesFlow.stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      UserPreferences(),
    )

  val connectionState: StateFlow<BleConnectionState> = ble.connectionState
  val activeTransport: StateFlow<TransportType> = ble.activeTransport
  val batteryState: StateFlow<BatteryState> = ble.batteryState
  val ancMode: StateFlow<AncMode> = ble.ancMode
  val gameMode: StateFlow<Boolean> = ble.gameMode
  val ringState: StateFlow<Boolean> = ble.ringState
  val deviceName: StateFlow<String> = ble.deviceName
  val hexLog: StateFlow<List<HexLogEntry>> = ble.hexLog
  val bleDiagnostics: StateFlow<BleDiagnostics> = ble.diagnostics
  val audioDiagnostics: StateFlow<AudioDiagnostics> = audio.diagnostics
  val isMicMuted: StateFlow<Boolean> = audio.isMicMuted

  private val _currentTab = MutableStateFlow(AppTab.CALLS)
  val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

  private val _toastMessage = MutableStateFlow<String?>(null)
  val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

  private val _hardwareReport = MutableStateFlow(HardwareCheckReport())
  val hardwareReport: StateFlow<HardwareCheckReport> = _hardwareReport.asStateFlow()

  private val _permissionStatuses = MutableStateFlow<List<PermissionStatusItem>>(emptyList())
  val permissionStatuses: StateFlow<List<PermissionStatusItem>> = _permissionStatuses.asStateFlow()

  init {
    refreshHardwareCheck()
    // Apply saved audio levels gracefully on startup
    viewModelScope.launch {
      prefsRepo.preferencesFlow.collect { p ->
        audio.setVolumePercent(p.volumePercent)
        audio.applyFiveBandLevels(p.eqBandLevelsMillibels)
        audio.setBassBoostStrength(p.bassBoostStrength)
      }
    }
  }

  private fun currentStrings() = resolveStrings(preferences.value.language)

  fun selectTab(tab: AppTab) {
    _currentTab.value = tab
  }

  fun clearToast() {
    _toastMessage.value = null
  }

  fun showToast(msg: String) {
    _toastMessage.value = msg
  }

  fun onPermissionsResult() {
    refreshHardwareCheck()
    if (ble.hasConnectPermission()) {
      Tat3020BleService.startIfPermitted(app, ble)
    }
  }

  fun reconnectBle() {
    if (ble.hasConnectPermission()) {
      Tat3020BleService.startIfPermitted(app, ble)
      ble.connectOrScan(manualTap = true)
    } else {
      ble.connectOrScan(manualTap = true)
    }
  }

  fun disconnectBle() {
    ble.disconnect()
  }

  // Calls page actions
  fun onCallButton() {
    actions.answerOrOpenDialer()
  }

  fun onToggleMicMute() {
    audio.toggleMicMute()
  }

  fun onEndCall() {
    actions.endActiveCall()
  }

  // Media & Audio actions
  fun sendPrevTrack() = actions.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

  fun sendPlayPause() = actions.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)

  fun sendNextTrack() = actions.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)

  fun openMusicApp() {
    if (!actions.openMusicApp()) showToast(currentStrings().msgAppNotFound)
  }

  fun openCamera() {
    if (!actions.openCamera()) showToast(currentStrings().msgAppNotFound)
  }

  fun openTimer() {
    if (!actions.openTimer()) showToast(currentStrings().msgAppNotFound)
  }

  fun setVolumePercent(percent: Int) {
    val clamped = percent.coerceIn(0, 150)
    audio.setVolumePercent(clamped)
    val p = preferences.value
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(clamped, p.eqPresetIndex, p.eqBandLevelsMillibels, p.bassBoostStrength)
    }
  }

  fun selectCustomEqPreset(index: Int) {
    val preset = EqPresetsCatalog.customPresets.getOrNull(index) ?: return
    audio.applyFiveBandLevels(preset.bandsMb)
    val p = preferences.value
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(p.volumePercent, index, preset.bandsMb, p.bassBoostStrength)
    }
  }

  fun selectDeviceEqPreset(devicePresetIndex: Int) {
    val mapped = audio.applyDevicePreset(devicePresetIndex) ?: return
    val p = preferences.value
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(p.volumePercent, -1, mapped, p.bassBoostStrength)
    }
  }

  fun setEqBand(bandIndex: Int, millibels: Int) {
    val p = preferences.value
    val updated = p.eqBandLevelsMillibels.toMutableList()
    if (bandIndex in updated.indices) {
      updated[bandIndex] = millibels.coerceIn(-1200, 1200)
      audio.applyFiveBandLevels(updated)
      viewModelScope.launch {
        prefsRepo.saveAudioSettings(p.volumePercent, -1, updated, p.bassBoostStrength)
      }
    }
  }

  fun setBassBoost(strength: Int) {
    val clamped = strength.coerceIn(0, 1000)
    audio.setBassBoostStrength(clamped)
    val p = preferences.value
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(p.volumePercent, p.eqPresetIndex, p.eqBandLevelsMillibels, clamped)
    }
  }

  // Verified RCSP actions
  fun setAncMode(mode: AncMode) {
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(currentStrings().notConnectedWarning)
      return
    }
    ble.setAncMode(mode)
  }

  fun toggleGameMode(enabled: Boolean) {
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(currentStrings().notConnectedWarning)
      return
    }
    ble.setGameMode(enabled)
  }

  fun setFindRing(enabled: Boolean) {
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(currentStrings().notConnectedWarning)
      return
    }
    ble.setFindRing(enabled)
  }

  // Unlock case screen (requires custom saved hex if not yet mapped)
  fun unlockCaseScreen() {
    val cmd = preferences.value.savedUnlockCommand
    if (cmd.isBlank()) {
      showToast(currentStrings().commandNotSet)
      return
    }
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(currentStrings().notConnectedWarning)
      return
    }
    if (!ble.sendHexCommand(cmd, "Unlock case screen")) {
      showToast(currentStrings().msgInvalidHex)
    }
  }

  fun setLeftTouch(enabled: Boolean) {
    val s = currentStrings()
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(s.notConnectedWarning)
      return
    }
    val p = preferences.value
    val customHex = if (enabled) p.savedLeftTouchOnCmd else p.savedLeftTouchOffCmd
    val usingCustom = customHex.isNotBlank()
    val hexToSend =
      if (usingCustom) customHex
      else if (enabled) RcspProtocol.DEFAULT_LEFT_TOUCH_ON_HEX
      else RcspProtocol.DEFAULT_LEFT_TOUCH_OFF_HEX

    val label = "${s.leftTouchLabel} ${if (enabled) s.on else s.off}"
    val sourceNote = if (usingCustom) "Custom Hex" else "Default RCSP"
    if (ble.sendHexCommand(hexToSend, "Left Touch -> $enabled [$sourceNote]")) {
      viewModelScope.launch { prefsRepo.setLeftTouchEnabled(enabled) }
      val msgTemplate = if (usingCustom) s.msgTouchSentCustom else s.msgTouchSentDefault
      showToast(String.format(msgTemplate, label))
    } else {
      showToast(s.msgInvalidHex)
    }
  }

  fun setRightTouch(enabled: Boolean) {
    val s = currentStrings()
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(s.notConnectedWarning)
      return
    }
    val p = preferences.value
    val customHex = if (enabled) p.savedRightTouchOnCmd else p.savedRightTouchOffCmd
    val usingCustom = customHex.isNotBlank()
    val hexToSend =
      if (usingCustom) customHex
      else if (enabled) RcspProtocol.DEFAULT_RIGHT_TOUCH_ON_HEX
      else RcspProtocol.DEFAULT_RIGHT_TOUCH_OFF_HEX

    val label = "${s.rightTouchLabel} ${if (enabled) s.on else s.off}"
    val sourceNote = if (usingCustom) "Custom Hex" else "Default RCSP"
    if (ble.sendHexCommand(hexToSend, "Right Touch -> $enabled [$sourceNote]")) {
      viewModelScope.launch { prefsRepo.setRightTouchEnabled(enabled) }
      val msgTemplate = if (usingCustom) s.msgTouchSentCustom else s.msgTouchSentDefault
      showToast(String.format(msgTemplate, label))
    } else {
      showToast(s.msgInvalidHex)
    }
  }

  fun setTouchControls(enabled: Boolean) {
    val s = currentStrings()
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(s.notConnectedWarning)
      return
    }
    val p = preferences.value
    val leftHex =
      (if (enabled) p.savedLeftTouchOnCmd else p.savedLeftTouchOffCmd).ifBlank {
        if (enabled) RcspProtocol.DEFAULT_LEFT_TOUCH_ON_HEX else RcspProtocol.DEFAULT_LEFT_TOUCH_OFF_HEX
      }
    val rightHex =
      (if (enabled) p.savedRightTouchOnCmd else p.savedRightTouchOffCmd).ifBlank {
        if (enabled) RcspProtocol.DEFAULT_RIGHT_TOUCH_ON_HEX else RcspProtocol.DEFAULT_RIGHT_TOUCH_OFF_HEX
      }
    val usingCustom =
      if (enabled) p.savedLeftTouchOnCmd.isNotBlank() || p.savedRightTouchOnCmd.isNotBlank()
      else p.savedLeftTouchOffCmd.isNotBlank() || p.savedRightTouchOffCmd.isNotBlank()

    val okLeft = ble.sendHexCommand(leftHex, "Master Left Touch -> $enabled")
    val okRight = ble.sendHexCommand(rightHex, "Master Right Touch -> $enabled")
    if (okLeft && okRight) {
      viewModelScope.launch { prefsRepo.setTouchControlsEnabled(enabled) }
      val label = "${s.masterTouchLabel} ${if (enabled) s.on else s.off}"
      val msgTemplate = if (usingCustom) s.msgTouchSentCustom else s.msgTouchSentDefault
      showToast(String.format(msgTemplate, label))
    } else {
      showToast(s.msgInvalidHex)
    }
  }

  fun saveUnverifiedCommands(
    unlockHex: String,
    leftOnHex: String,
    leftOffHex: String,
    rightOnHex: String,
    rightOffHex: String,
  ) {
    val inputs = listOf(unlockHex, leftOnHex, leftOffHex, rightOnHex, rightOffHex).filter { it.isNotBlank() }
    if (inputs.any { RcspProtocol.hexToBytes(it) == null }) {
      showToast(currentStrings().msgInvalidHex)
      return
    }
    viewModelScope.launch {
      prefsRepo.setSavedCommands(unlockHex, leftOnHex, leftOffHex, rightOnHex, rightOffHex)
      showToast(currentStrings().msgCommandsSaved)
    }
  }

  fun sendCustomHex(hex: String) {
    if (RcspProtocol.hexToBytes(hex) == null) {
      showToast(currentStrings().msgInvalidHex)
      return
    }
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(currentStrings().notConnectedWarning)
      return
    }
    ble.sendHexCommand(hex, "Manual hex injection")
  }

  fun queryNow() {
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(currentStrings().notConnectedWarning)
      return
    }
    ble.queryNow()
  }

  fun formatHexLogForCopy(): String {
    return hexLog.value.joinToString("\n") { entry ->
      "${entry.timestamp} [${entry.direction.name}] ${entry.hex} (${entry.note})"
    }
  }

  fun clearHexLog() = ble.clearHexLog()

  fun renameEarbuds(newName: String) {
    if (connectionState.value != BleConnectionState.CONNECTED) {
      showToast(currentStrings().notConnectedWarning)
      return
    }
    if (!ble.renameEarbuds(newName)) {
      showToast(currentStrings().msgRenameRequiresBle)
    }
  }

  // Location / Find earbuds
  fun saveCurrentLocationNow(): SavedLocation? {
    val loc = ble.saveLastKnownLocationSnapshot()
    showToast(
      if (loc != null) currentStrings().msgLocationSaved else currentStrings().msgLocationFailed,
    )
    return loc
  }

  fun openSavedLocationInMaps(location: SavedLocation) {
    if (!actions.openMapsAt(location.latitude, location.longitude)) {
      showToast(currentStrings().msgAppNotFound)
    }
  }

  // Settings actions
  fun setLanguage(lang: AppLanguage) {
    viewModelScope.launch { prefsRepo.setLanguage(lang) }
  }

  fun setDisplayMode(mode: DisplayMode) {
    viewModelScope.launch { prefsRepo.setDisplayMode(mode) }
  }

  fun setRefreshRate(option: RefreshRateOption) {
    viewModelScope.launch { prefsRepo.setRefreshRate(option) }
  }

  fun setThemePreset(preset: ThemePreset) {
    viewModelScope.launch { prefsRepo.setThemePreset(preset) }
  }

  fun setCustomRgb(r: Int, g: Int, b: Int) {
    viewModelScope.launch { prefsRepo.setCustomRgb(r, g, b) }
  }

  fun setLauncherIcon(preset: ThemePreset) {
    actions.switchLauncherIcon(preset)
    viewModelScope.launch { prefsRepo.setLauncherIcon(preset.id) }
    showToast(currentStrings().msgIconUpdated)
  }

  fun clearCache() {
    val kb = actions.clearAppCache()
    showToast(String.format(currentStrings().msgCacheClearedKb, kb))
  }

  fun openAppSettings() = actions.openAppSettings()

  fun openBatteryOptimizationSettings() = actions.openBatteryOptimizationSettings()

  fun requiredPermissions(): List<String> = actions.requiredRuntimePermissions()

  fun refreshHardwareCheck() {
    audio.reinitializeEffects()
    audio.refreshMicMuteState()
    val bleDiag = ble.diagnostics.value
    val audDiag = audio.diagnostics.value
    val connected = ble.connectionState.value == BleConnectionState.CONNECTED
    val isSpp = connected && ble.activeTransport.value == TransportType.SPP

    _hardwareReport.value =
      HardwareCheckReport(
        bluetoothOn = ble.isBluetoothEnabled(),
        earbudsPaired = ble.hasPairedTat3020(),
        bleConnected = connected,
        rcspServiceFound = isSpp || bleDiag.serviceFound,
        notificationsEnabled = isSpp || bleDiag.notificationsEnabled,
        packetsReceived = bleDiag.packetCount > 0,
        batteryParsed = bleDiag.batteryParsed,
        equalizerOk = audDiag.equalizerAvailable,
        bassBoostOk = audDiag.bassBoostAvailable,
        loudnessBoostOk = audDiag.loudnessEnhancerAvailable,
        locationPermOk = actions.hasLocationPermission(),
        callControlPermOk = actions.hasCallControlPermission(),
      )

    _permissionStatuses.value =
      actions.requiredRuntimePermissions().map { perm ->
        PermissionStatusItem(
          permission = perm,
          key = perm.substringAfterLast('.'),
          granted = actions.isPermissionGranted(perm),
        )
      }
  }
}

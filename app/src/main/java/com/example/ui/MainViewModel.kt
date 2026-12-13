package com.example.ui

import android.app.Application
import android.net.Uri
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
import com.example.model.BleConnectionState
import com.example.model.BleDiagnostics
import com.example.model.CallAudioRoute
import com.example.model.DisplayMode
import com.example.model.HexLogEntry
import com.example.model.RefreshRateOption
import com.example.model.SavedLocation
import com.example.model.ThemePreset
import com.example.model.TransportType
import com.example.model.UiSkin
import com.example.model.UserPreferences
import com.example.system.PermissionStatusItem
import com.example.ui.i18n.resolveStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class HardwareCheckReport(
  val bluetoothOn: Boolean = false,
  val earbudsPaired: Boolean = false,
  val bleConnected: Boolean = false,
  val rcspServiceFound: Boolean = false,
  val notificationsEnabled: Boolean = false,
  val packetsReceived: Boolean = false,
  val equalizerOk: Boolean = false,
  val bassBoostOk: Boolean = false,
  val loudnessBoostOk: Boolean = false,
  val virtualizerOk: Boolean = false,
  val locationPermOk: Boolean = false,
  val callPermOk: Boolean = false,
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
  val ancMode: StateFlow<AncMode> = ble.ancMode
  val gameMode: StateFlow<Boolean> = ble.gameMode
  val ringState: StateFlow<Boolean> = ble.ringState
  val deviceName: StateFlow<String> = ble.deviceName
  val hexLog: StateFlow<List<HexLogEntry>> = ble.hexLog
  val bleDiagnostics: StateFlow<BleDiagnostics> = ble.diagnostics
  val audioDiagnostics: StateFlow<AudioDiagnostics> = audio.diagnostics
  val isMicMuted: StateFlow<Boolean> = audio.isMicMuted
  val isCallAudioActive: StateFlow<Boolean> = audio.isCallAudioActive
  val localTrackTitle: StateFlow<String?> = audio.localTrackTitle
  val isLocalPlaying: StateFlow<Boolean> = audio.isLocalPlaying
  val isPlaying: StateFlow<Boolean> = audio.isMediaPlaying

  private val _currentTab = MutableStateFlow(AppTab.CALLS)
  val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

  private val _callAudioRoute = MutableStateFlow(actions.currentAudioRoute())
  val callAudioRoute: StateFlow<CallAudioRoute> = _callAudioRoute.asStateFlow()

  private val _toastMessage = MutableStateFlow<String?>(null)
  val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

  private val _hardwareReport = MutableStateFlow(HardwareCheckReport())
  val hardwareReport: StateFlow<HardwareCheckReport> = _hardwareReport.asStateFlow()

  private val _permissionStatuses = MutableStateFlow<List<PermissionStatusItem>>(emptyList())
  val permissionStatuses: StateFlow<List<PermissionStatusItem>> = _permissionStatuses.asStateFlow()

  private data class AudioConfigSnapshot(
    val bandsMb: List<Int>,
    val presetIndex: Int,
    val bassBoost: Int,
    val hearingBoost: Boolean,
    val deEss: Boolean,
    val spatialAudio: Boolean,
  )

  private var lastSyncedVolumePercent: Int? = null
  private var lastAppliedAudioConfig: AudioConfigSnapshot? = null

  init {
    refreshHardwareCheck(reinitAudio = true)
    // Apply persisted volume only on initial load or actual volume changes; never reset streams on EQ edits
    viewModelScope.launch {
      prefsRepo.preferencesFlow.collect { p ->
        val volumeChanged = lastSyncedVolumePercent == null || lastSyncedVolumePercent != p.volumePercent
        if (volumeChanged) {
          lastSyncedVolumePercent = p.volumePercent
          audio.setVolumePercent(p.volumePercent, updateSystemStreams = true)
        }

        val config =
          AudioConfigSnapshot(
            bandsMb = p.eqBandLevelsMillibels,
            presetIndex = p.eqPresetIndex,
            bassBoost = p.bassBoostStrength,
            hearingBoost = p.hearingBoostEnabled,
            deEss = p.deEssEnabled,
            spatialAudio = p.spatialAudioEnabled,
          )
        if (config != lastAppliedAudioConfig) {
          lastAppliedAudioConfig = config
          audio.applyAudioProfile(
            mediaBandsMb = config.bandsMb,
            selectedPresetIndex = config.presetIndex,
            bassBoostStrength = config.bassBoost,
            hearingBoostEnabled = config.hearingBoost,
            deEssEnabled = config.deEss,
            spatialAudioEnabled = config.spatialAudio,
          )
        }
      }
    }
    // Lightweight monitor to keep Call/Media EQ switching, call audio route, & playback synced
    viewModelScope.launch {
      while (isActive) {
        val prevCall = audio.isCallAudioActive.value
        val nowCall = audio.refreshCallState()
        audio.refreshMicMuteState()
        audio.refreshPlaybackState()
        _callAudioRoute.value = actions.currentAudioRoute()
        if (prevCall != nowCall) {
          refreshHardwareCheck(reinitAudio = false)
        }
        delay(1_000L)
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    audio.stopLocalAudio()
  }

  private fun currentStrings() = resolveStrings(preferences.value.language)

  fun selectTab(tab: AppTab) {
    _currentTab.value = tab
    audio.refreshCallState()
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

  // Calls page actions & Call Utilities
  fun onCallButton() {
    actions.answerOrOpenDialer()
    audio.refreshCallState()
  }

  fun onDialNumber(number: String) {
    if (!actions.dialNumber(number)) {
      showToast(currentStrings().msgAppNotFound)
    }
    audio.refreshCallState()
  }

  fun onOpenCallLog() {
    if (!actions.openCallLog()) {
      showToast(currentStrings().msgAppNotFound)
    }
  }

  fun onOpenContacts() {
    if (!actions.openContacts()) {
      showToast(currentStrings().msgAppNotFound)
    }
  }

  fun onCycleAudioRoute() {
    _callAudioRoute.value = actions.cycleAudioRoute()
  }

  fun onToggleMicMute() {
    audio.toggleMicMute()
  }

  fun onEndCall() {
    actions.endActiveCall()
    audio.refreshCallState()
  }

  // Media & Local Audio actions
  fun onLocalAudioPicked(uri: Uri) {
    if (!audio.playLocalAudioUri(uri)) {
      showToast(currentStrings().msgAppNotFound)
    } else {
      refreshHardwareCheck(reinitAudio = false)
    }
  }

  fun sendPrevTrack() {
    actions.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    viewModelScope.launch {
      delay(250L)
      audio.refreshPlaybackState()
    }
  }

  fun sendPlayPause() {
    if (!audio.toggleLocalPlayPause()) {
      actions.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
      audio.notifyExternalPlayPauseToggle()
      viewModelScope.launch {
        delay(350L)
        audio.refreshPlaybackState()
      }
    }
  }

  fun sendNextTrack() {
    actions.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    viewModelScope.launch {
      delay(250L)
      audio.refreshPlaybackState()
    }
  }

  fun openMusicApp() {
    if (!actions.openMusicAppChooser(currentStrings().musicChooserTitle)) {
      showToast(currentStrings().msgNoMusicAppFound)
    }
  }

  fun setVolumePercent(percent: Int) {
    val clamped = percent.coerceIn(0, 150)
    lastSyncedVolumePercent = clamped
    audio.setVolumePercent(clamped, updateSystemStreams = true)
    val p = preferences.value
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(clamped, p.eqPresetIndex, p.eqBandLevelsMillibels, p.bassBoostStrength)
    }
  }

  private fun applyAudioConfigImmediately(
    bandsMb: List<Int>,
    presetIndex: Int,
    bassBoost: Int,
    hearingBoost: Boolean,
    deEss: Boolean,
    spatialAudio: Boolean,
  ) {
    lastAppliedAudioConfig =
      AudioConfigSnapshot(
        bandsMb = bandsMb,
        presetIndex = presetIndex,
        bassBoost = bassBoost,
        hearingBoost = hearingBoost,
        deEss = deEss,
        spatialAudio = spatialAudio,
      )
    audio.applyAudioProfile(
      mediaBandsMb = bandsMb,
      selectedPresetIndex = presetIndex,
      bassBoostStrength = bassBoost,
      hearingBoostEnabled = hearingBoost,
      deEssEnabled = deEss,
      spatialAudioEnabled = spatialAudio,
    )
  }

  fun selectPhilipsEqPreset(index: Int) {
    val preset = EqPresetsCatalog.philipsPresets.getOrNull(index) ?: return
    val p = preferences.value
    applyAudioConfigImmediately(
      bandsMb = preset.bandsMb,
      presetIndex = index,
      bassBoost = p.bassBoostStrength,
      hearingBoost = p.hearingBoostEnabled,
      deEss = p.deEssEnabled,
      spatialAudio = p.spatialAudioEnabled,
    )
    if (audio.isCallAudioActive.value && index == EqPresetsCatalog.DANCE_PRESET_INDEX) {
      showToast(currentStrings().danceBlockedCallNote)
    }
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(p.volumePercent, index, preset.bandsMb, p.bassBoostStrength)
    }
  }

  fun resetEqualizer() {
    val flat = EqPresetsCatalog.philipsPresets[0].bandsMb
    val p = preferences.value
    applyAudioConfigImmediately(
      bandsMb = flat,
      presetIndex = 0,
      bassBoost = 0,
      hearingBoost = p.hearingBoostEnabled,
      deEss = p.deEssEnabled,
      spatialAudio = p.spatialAudioEnabled,
    )
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(p.volumePercent, 0, flat, 0)
    }
    showToast(currentStrings().msgEqReset)
  }

  fun selectProDspPreset(proIndex: Int) {
    val preset = EqPresetsCatalog.proDspPresets.getOrNull(proIndex) ?: return
    val p = preferences.value
    val presetId = EqPresetsCatalog.PRO_DSP_OFFSET + proIndex
    applyAudioConfigImmediately(
      bandsMb = preset.bandsMb,
      presetIndex = presetId,
      bassBoost = p.bassBoostStrength,
      hearingBoost = p.hearingBoostEnabled,
      deEss = p.deEssEnabled,
      spatialAudio = p.spatialAudioEnabled,
    )
    if (audio.isCallAudioActive.value && EqPresetsCatalog.isHeavyBassPreset(presetId)) {
      showToast(currentStrings().danceBlockedCallNote)
    }
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(p.volumePercent, presetId, preset.bandsMb, p.bassBoostStrength)
    }
  }

  fun selectCustomSlotPreset(slotIndex: Int) {
    val p = preferences.value
    val slot = p.customPresets.getOrNull(slotIndex) ?: return
    val presetId = 6 + slotIndex
    applyAudioConfigImmediately(
      bandsMb = slot.bandsMb,
      presetIndex = presetId,
      bassBoost = p.bassBoostStrength,
      hearingBoost = p.hearingBoostEnabled,
      deEss = p.deEssEnabled,
      spatialAudio = p.spatialAudioEnabled,
    )
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(p.volumePercent, presetId, slot.bandsMb, p.bassBoostStrength)
    }
  }

  fun saveCurrentEqToSlot(slotIndex: Int, slotName: String) {
    val p = preferences.value
    viewModelScope.launch {
      prefsRepo.saveCustomPresetSlot(slotIndex, slotName, p.eqBandLevelsMillibels)
      showToast(currentStrings().msgPresetSaved)
    }
  }

  fun renameCustomSlot(slotIndex: Int, newName: String) {
    val p = preferences.value
    val slot = p.customPresets.getOrNull(slotIndex) ?: return
    viewModelScope.launch {
      prefsRepo.saveCustomPresetSlot(slotIndex, newName, slot.bandsMb)
      showToast(currentStrings().msgPresetSaved)
    }
  }

  fun setEqBand(bandIndex: Int, millibels: Int) {
    val p = preferences.value
    val updated = EqPresetsCatalog.normalizeTenBands(p.eqBandLevelsMillibels).toMutableList()
    if (bandIndex in updated.indices) {
      updated[bandIndex] = millibels.coerceIn(-1200, 1200)
      applyAudioConfigImmediately(
        bandsMb = updated,
        presetIndex = -1,
        bassBoost = p.bassBoostStrength,
        hearingBoost = p.hearingBoostEnabled,
        deEss = p.deEssEnabled,
        spatialAudio = p.spatialAudioEnabled,
      )
      viewModelScope.launch {
        prefsRepo.saveAudioSettings(p.volumePercent, -1, updated, p.bassBoostStrength)
      }
    }
  }

  fun setBassBoost(strength: Int) {
    val clamped = strength.coerceIn(0, 1000)
    val p = preferences.value
    applyAudioConfigImmediately(
      bandsMb = p.eqBandLevelsMillibels,
      presetIndex = p.eqPresetIndex,
      bassBoost = clamped,
      hearingBoost = p.hearingBoostEnabled,
      deEss = p.deEssEnabled,
      spatialAudio = p.spatialAudioEnabled,
    )
    viewModelScope.launch {
      prefsRepo.saveAudioSettings(p.volumePercent, p.eqPresetIndex, p.eqBandLevelsMillibels, clamped)
    }
  }

  fun toggleHearingBoost() {
    val p = preferences.value
    val next = !p.hearingBoostEnabled
    applyAudioConfigImmediately(
      bandsMb = p.eqBandLevelsMillibels,
      presetIndex = p.eqPresetIndex,
      bassBoost = p.bassBoostStrength,
      hearingBoost = next,
      deEss = p.deEssEnabled,
      spatialAudio = p.spatialAudioEnabled,
    )
    viewModelScope.launch {
      prefsRepo.setAudioEnhancements(next, p.deEssEnabled, p.spatialAudioEnabled)
    }
  }

  fun toggleDeEss() {
    val p = preferences.value
    val next = !p.deEssEnabled
    applyAudioConfigImmediately(
      bandsMb = p.eqBandLevelsMillibels,
      presetIndex = p.eqPresetIndex,
      bassBoost = p.bassBoostStrength,
      hearingBoost = p.hearingBoostEnabled,
      deEss = next,
      spatialAudio = p.spatialAudioEnabled,
    )
    viewModelScope.launch {
      prefsRepo.setAudioEnhancements(p.hearingBoostEnabled, next, p.spatialAudioEnabled)
    }
  }

  fun toggleSpatialAudio() {
    val p = preferences.value
    val next = !p.spatialAudioEnabled
    applyAudioConfigImmediately(
      bandsMb = p.eqBandLevelsMillibels,
      presetIndex = p.eqPresetIndex,
      bassBoost = p.bassBoostStrength,
      hearingBoost = p.hearingBoostEnabled,
      deEss = p.deEssEnabled,
      spatialAudio = next,
    )
    viewModelScope.launch {
      prefsRepo.setAudioEnhancements(p.hearingBoostEnabled, p.deEssEnabled, next)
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

  fun saveTouchCommands(
    leftOnHex: String,
    leftOffHex: String,
    rightOnHex: String,
    rightOffHex: String,
  ) {
    val inputs = listOf(leftOnHex, leftOffHex, rightOnHex, rightOffHex).filter { it.isNotBlank() }
    if (inputs.any { RcspProtocol.hexToBytes(it) == null }) {
      showToast(currentStrings().msgInvalidHex)
      return
    }
    viewModelScope.launch {
      prefsRepo.setSavedTouchCommands(leftOnHex, leftOffHex, rightOnHex, rightOffHex)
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
  fun setUiSkin(skin: UiSkin) {
    viewModelScope.launch { prefsRepo.setUiSkin(skin) }
  }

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

  fun refreshHardwareCheck(reinitAudio: Boolean = true) {
    if (reinitAudio) {
      audio.reinitializeEffects()
    } else {
      audio.ensureEffectsInitialized()
    }
    audio.refreshMicMuteState()
    audio.refreshCallState()
    _callAudioRoute.value = actions.currentAudioRoute()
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
        equalizerOk = audDiag.equalizerAvailable,
        bassBoostOk = audDiag.bassBoostAvailable,
        loudnessBoostOk = audDiag.loudnessEnhancerAvailable,
        virtualizerOk = audDiag.virtualizerAvailable,
        locationPermOk = actions.hasLocationPermission(),
        callPermOk = actions.hasCallControlPermission(),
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

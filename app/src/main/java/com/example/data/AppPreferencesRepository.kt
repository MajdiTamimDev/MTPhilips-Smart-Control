package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.EqPresetsCatalog
import com.example.ble.RcspProtocol
import com.example.model.AppLanguage
import com.example.model.CustomPresetSlot
import com.example.model.DisplayMode
import com.example.model.RefreshRateOption
import com.example.model.SavedLocation
import com.example.model.ThemePreset
import com.example.model.UiSkin
import com.example.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tat3020_prefs")

class AppPreferencesRepository(private val context: Context) {

  private object Keys {
    val UI_SKIN = stringPreferencesKey("ui_skin")
    val LANGUAGE = stringPreferencesKey("language")
    val DISPLAY_MODE = stringPreferencesKey("display_mode")
    val REFRESH_RATE = stringPreferencesKey("refresh_rate")
    val THEME_ID = stringPreferencesKey("theme_id")
    val CUSTOM_R = intPreferencesKey("custom_r")
    val CUSTOM_G = intPreferencesKey("custom_g")
    val CUSTOM_B = intPreferencesKey("custom_b")
    val LAUNCHER_ICON_ID = stringPreferencesKey("launcher_icon_id")
    val SAVED_TOUCH_ON_CMD = stringPreferencesKey("saved_touch_on_cmd")
    val SAVED_TOUCH_OFF_CMD = stringPreferencesKey("saved_touch_off_cmd")
    val SAVED_LEFT_TOUCH_ON_CMD = stringPreferencesKey("saved_left_touch_on_cmd")
    val SAVED_LEFT_TOUCH_OFF_CMD = stringPreferencesKey("saved_left_touch_off_cmd")
    val SAVED_RIGHT_TOUCH_ON_CMD = stringPreferencesKey("saved_right_touch_on_cmd")
    val SAVED_RIGHT_TOUCH_OFF_CMD = stringPreferencesKey("saved_right_touch_off_cmd")
    val TOUCH_CONTROLS_ENABLED = booleanPreferencesKey("touch_controls_enabled")
    val LEFT_TOUCH_ENABLED = booleanPreferencesKey("left_touch_enabled")
    val RIGHT_TOUCH_ENABLED = booleanPreferencesKey("right_touch_enabled")
    val LAST_LAT = doublePreferencesKey("last_lat")
    val LAST_LON = doublePreferencesKey("last_lon")
    val LAST_LOC_TIME = longPreferencesKey("last_loc_time")
    val VOLUME_PERCENT = intPreferencesKey("volume_percent")
    val EQ_PRESET_INDEX = intPreferencesKey("eq_preset_index")
    val EQ_BANDS = stringPreferencesKey("eq_bands")
    val BASS_BOOST = intPreferencesKey("bass_boost")
    val HEARING_BOOST = booleanPreferencesKey("hearing_boost")
    val DE_ESS = booleanPreferencesKey("de_ess")
    val SPATIAL_AUDIO = booleanPreferencesKey("spatial_audio")

    fun customPresetNameKey(slot: Int) = stringPreferencesKey("custom_eq_name_$slot")
    fun customPresetBandsKey(slot: Int) = stringPreferencesKey("custom_eq_bands_$slot")
  }

  val preferencesFlow: Flow<UserPreferences> =
    context.dataStore.data.map { prefs ->
      val lat = prefs[Keys.LAST_LAT]
      val lon = prefs[Keys.LAST_LON]
      val locTime = prefs[Keys.LAST_LOC_TIME]
      val savedLoc =
        if (lat != null && lon != null && locTime != null) {
          SavedLocation(lat, lon, locTime)
        } else {
          null
        }
      val bandList =
        EqPresetsCatalog.normalizeTenBands(
          prefs[Keys.EQ_BANDS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            .orEmpty(),
        )

      val defaultSlots = CustomPresetSlot.defaults()
      val customSlots =
        defaultSlots.map { def ->
          val savedName = prefs[Keys.customPresetNameKey(def.index)]?.takeIf { it.isNotBlank() } ?: def.name
          val rawSlotBands =
            prefs[Keys.customPresetBandsKey(def.index)]
              ?.split(",")
              ?.mapNotNull { it.trim().toIntOrNull() }
              .orEmpty()
          val savedBands =
            if (rawSlotBands.size == EqPresetsCatalog.BAND_COUNT || rawSlotBands.size == 5) {
              EqPresetsCatalog.normalizeTenBands(rawSlotBands)
            } else {
              def.bandsMb
            }
          CustomPresetSlot(index = def.index, name = savedName, bandsMb = savedBands)
        }

      val resolvedIcon =
        ThemePreset.fromId(prefs[Keys.LAUNCHER_ICON_ID] ?: ThemePreset.SPECTRAL_CYAN_VIOLET.id).id

      UserPreferences(
        uiSkin =
          prefs[Keys.UI_SKIN]?.let { runCatching { UiSkin.valueOf(it) }.getOrNull() }
            ?: UiSkin.SPECTRAL_GLOSSY,
        language =
          prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.SYSTEM,
        displayMode =
          prefs[Keys.DISPLAY_MODE]?.let { runCatching { DisplayMode.valueOf(it) }.getOrNull() }
            ?: DisplayMode.SYSTEM,
        refreshRate =
          prefs[Keys.REFRESH_RATE]?.let {
            runCatching { RefreshRateOption.valueOf(it) }.getOrNull()
          } ?: RefreshRateOption.AUTO,
        themePreset = ThemePreset.fromId(prefs[Keys.THEME_ID] ?: ThemePreset.SPECTRAL_CYAN_VIOLET.id),
        customRed = prefs[Keys.CUSTOM_R] ?: 6,
        customGreen = prefs[Keys.CUSTOM_G] ?: 182,
        customBlue = prefs[Keys.CUSTOM_B] ?: 212,
        launcherIconId = resolvedIcon,
        savedTouchOnCommand = prefs[Keys.SAVED_TOUCH_ON_CMD] ?: "",
        savedTouchOffCommand = prefs[Keys.SAVED_TOUCH_OFF_CMD] ?: "",
        savedLeftTouchOnCmd =
          prefs[Keys.SAVED_LEFT_TOUCH_ON_CMD]?.let { RcspProtocol.normalizeHexString(it) } ?: "",
        savedLeftTouchOffCmd =
          prefs[Keys.SAVED_LEFT_TOUCH_OFF_CMD]?.let { RcspProtocol.normalizeHexString(it) } ?: "",
        savedRightTouchOnCmd =
          prefs[Keys.SAVED_RIGHT_TOUCH_ON_CMD]?.let { RcspProtocol.normalizeHexString(it) } ?: "",
        savedRightTouchOffCmd =
          prefs[Keys.SAVED_RIGHT_TOUCH_OFF_CMD]?.let { RcspProtocol.normalizeHexString(it) } ?: "",
        touchControlsEnabled = prefs[Keys.TOUCH_CONTROLS_ENABLED] ?: true,
        leftTouchEnabled = prefs[Keys.LEFT_TOUCH_ENABLED] ?: true,
        rightTouchEnabled = prefs[Keys.RIGHT_TOUCH_ENABLED] ?: true,
        savedLocation = savedLoc,
        volumePercent = (prefs[Keys.VOLUME_PERCENT] ?: 70).coerceIn(0, 150),
        eqPresetIndex = prefs[Keys.EQ_PRESET_INDEX] ?: 0,
        eqBandLevelsMillibels = bandList,
        bassBoostStrength = (prefs[Keys.BASS_BOOST] ?: 0).coerceIn(0, 1000),
        hearingBoostEnabled = prefs[Keys.HEARING_BOOST] ?: false,
        deEssEnabled = prefs[Keys.DE_ESS] ?: false,
        spatialAudioEnabled = prefs[Keys.SPATIAL_AUDIO] ?: false,
        customPresets = customSlots,
      )
    }

  suspend fun setUiSkin(skin: UiSkin) {
    context.dataStore.edit { it[Keys.UI_SKIN] = skin.name }
  }

  suspend fun setLanguage(language: AppLanguage) {
    context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
  }

  suspend fun setDisplayMode(mode: DisplayMode) {
    context.dataStore.edit { it[Keys.DISPLAY_MODE] = mode.name }
  }

  suspend fun setRefreshRate(option: RefreshRateOption) {
    context.dataStore.edit { it[Keys.REFRESH_RATE] = option.name }
  }

  suspend fun setThemePreset(preset: ThemePreset) {
    context.dataStore.edit { it[Keys.THEME_ID] = preset.id }
  }

  suspend fun setCustomRgb(r: Int, g: Int, b: Int) {
    context.dataStore.edit {
      it[Keys.THEME_ID] = ThemePreset.CUSTOM.id
      it[Keys.CUSTOM_R] = r.coerceIn(0, 255)
      it[Keys.CUSTOM_G] = g.coerceIn(0, 255)
      it[Keys.CUSTOM_B] = b.coerceIn(0, 255)
    }
  }

  suspend fun setLauncherIcon(iconId: String) {
    context.dataStore.edit { it[Keys.LAUNCHER_ICON_ID] = iconId }
  }

  suspend fun setSavedTouchCommands(
    leftTouchOn: String,
    leftTouchOff: String,
    rightTouchOn: String,
    rightTouchOff: String,
  ) {
    val normLeftOn = if (leftTouchOn.isBlank()) "" else RcspProtocol.normalizeHexString(leftTouchOn)
    val normLeftOff = if (leftTouchOff.isBlank()) "" else RcspProtocol.normalizeHexString(leftTouchOff)
    val normRightOn = if (rightTouchOn.isBlank()) "" else RcspProtocol.normalizeHexString(rightTouchOn)
    val normRightOff = if (rightTouchOff.isBlank()) "" else RcspProtocol.normalizeHexString(rightTouchOff)

    context.dataStore.edit {
      if (normLeftOn != null) it[Keys.SAVED_LEFT_TOUCH_ON_CMD] = normLeftOn
      if (normLeftOff != null) it[Keys.SAVED_LEFT_TOUCH_OFF_CMD] = normLeftOff
      if (normRightOn != null) it[Keys.SAVED_RIGHT_TOUCH_ON_CMD] = normRightOn
      if (normRightOff != null) it[Keys.SAVED_RIGHT_TOUCH_OFF_CMD] = normRightOff
    }
  }

  suspend fun setTouchControlsEnabled(enabled: Boolean) {
    context.dataStore.edit {
      it[Keys.TOUCH_CONTROLS_ENABLED] = enabled
      it[Keys.LEFT_TOUCH_ENABLED] = enabled
      it[Keys.RIGHT_TOUCH_ENABLED] = enabled
    }
  }

  suspend fun setLeftTouchEnabled(enabled: Boolean) {
    context.dataStore.edit {
      it[Keys.LEFT_TOUCH_ENABLED] = enabled
      val right = it[Keys.RIGHT_TOUCH_ENABLED] ?: true
      it[Keys.TOUCH_CONTROLS_ENABLED] = enabled || right
    }
  }

  suspend fun setRightTouchEnabled(enabled: Boolean) {
    context.dataStore.edit {
      it[Keys.RIGHT_TOUCH_ENABLED] = enabled
      val left = it[Keys.LEFT_TOUCH_ENABLED] ?: true
      it[Keys.TOUCH_CONTROLS_ENABLED] = enabled || left
    }
  }

  suspend fun saveLocation(location: SavedLocation) {
    context.dataStore.edit {
      it[Keys.LAST_LAT] = location.latitude
      it[Keys.LAST_LON] = location.longitude
      it[Keys.LAST_LOC_TIME] = location.timestampMillis
    }
  }

  suspend fun saveAudioSettings(
    volumePercent: Int,
    eqPresetIndex: Int,
    bandLevels: List<Int>,
    bassBoost: Int,
  ) {
    val normalized = EqPresetsCatalog.normalizeTenBands(bandLevels)
    context.dataStore.edit {
      it[Keys.VOLUME_PERCENT] = volumePercent.coerceIn(0, 150)
      it[Keys.EQ_PRESET_INDEX] = eqPresetIndex
      it[Keys.EQ_BANDS] = normalized.joinToString(",")
      it[Keys.BASS_BOOST] = bassBoost.coerceIn(0, 1000)
    }
  }

  suspend fun setBassBoostStrength(strength: Int) {
    context.dataStore.edit {
      it[Keys.BASS_BOOST] = strength.coerceIn(0, 1000)
    }
  }

  suspend fun setAudioEnhancements(
    hearingBoost: Boolean,
    deEss: Boolean,
    spatialAudio: Boolean,
  ) {
    context.dataStore.edit {
      it[Keys.HEARING_BOOST] = hearingBoost
      it[Keys.DE_ESS] = deEss
      it[Keys.SPATIAL_AUDIO] = spatialAudio
    }
  }

  suspend fun saveCustomPresetSlot(slotIndex: Int, name: String, bandsMb: List<Int>) {
    if (slotIndex !in 0..5) return
    val normalized = EqPresetsCatalog.normalizeTenBands(bandsMb)
    val cleanName = name.trim().ifEmpty { "Preset ${slotIndex + 1}" }
    context.dataStore.edit {
      it[Keys.customPresetNameKey(slotIndex)] = cleanName
      it[Keys.customPresetBandsKey(slotIndex)] = normalized.joinToString(",")
      it[Keys.EQ_PRESET_INDEX] = 6 + slotIndex
      it[Keys.EQ_BANDS] = normalized.joinToString(",")
    }
  }
}

package com.example.model

enum class AppLanguage { SYSTEM, ENGLISH, ARABIC }

enum class DisplayMode { SYSTEM, DARK, LIGHT }

enum class RefreshRateOption { AUTO, HZ_120, HZ_60 }

enum class UiSkin { CURRENT_APP, SPECTRAL_GLOSSY }

enum class AppTab { CALLS, MEDIA }

enum class CallAudioRoute { BLUETOOTH, EARPIECE, SPEAKER }

enum class AudioProfileMode { MEDIA, CALLS }

enum class PlaybackVisualState {
  IDLE,
  PLAYING,
  PAUSED,
}

enum class BleConnectionState {
  DISCONNECTED,
  SCANNING,
  CONNECTING,
  CONNECTED,
}

enum class AncMode {
  UNKNOWN,
  OFF,
  ANC,
  TRANSPARENCY,
}

enum class TransportType { NONE, SPP, BLE }

data class BleDiagnostics(
  val activeTransport: TransportType = TransportType.NONE,
  val serviceFound: Boolean = false,
  val notificationsEnabled: Boolean = false,
  val packetCount: Int = 0,
  val ancResponseSeen: Boolean = false,
  val mtu: Int = 23,
  val deviceAddress: String = "--",
  val lastError: String? = null,
)

enum class HexDirection { TX, RX, SYS }

data class HexLogEntry(
  val id: Long,
  val timestamp: String,
  val direction: HexDirection,
  val hex: String,
  val note: String = "",
)

data class SavedLocation(
  val latitude: Double,
  val longitude: Double,
  val timestampMillis: Long,
)

data class CustomPresetSlot(
  val index: Int,
  val name: String,
  val bandsMb: List<Int>,
) {
  companion object {
    fun defaults(): List<CustomPresetSlot> =
      listOf(
        CustomPresetSlot(0, "Preset 1", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
        CustomPresetSlot(1, "Preset 2", listOf(400, 350, 200, 100, 0, 50, 150, 200, 300, 350)),
        CustomPresetSlot(2, "Preset 3", listOf(-200, -100, 100, 250, 450, 450, 350, 200, 100, 50)),
        CustomPresetSlot(3, "Preset 4", listOf(600, 500, 350, 150, 50, 50, 100, 200, 250, 300)),
        CustomPresetSlot(4, "Preset 5", listOf(100, 50, 0, 100, 200, 300, 450, 550, 600, 550)),
        CustomPresetSlot(5, "Preset 6", listOf(200, 200, 150, 100, 100, 0, -150, -250, -300, -350)),
      )
  }
}

data class AudioDiagnostics(
  val equalizerAvailable: Boolean = false,
  val bassBoostAvailable: Boolean = false,
  val loudnessEnhancerAvailable: Boolean = false,
  val virtualizerAvailable: Boolean = false,
  val activeAudioProfile: AudioProfileMode = AudioProfileMode.MEDIA,
  val blockedDanceDuringCall: Boolean = false,
  val globalSessionError: String? = null,
  val equalizerBandCount: Int = 10,
  val equalizerBandFreqHz: List<Int> = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000),
  val devicePresets: List<String> = emptyList(),
)

enum class ThemePreset(
  val id: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val aliasClassSuffix: String,
) {
  SPECTRAL_CYAN_VIOLET("spectral_cyan_violet", 0xFF06B6D4, 0xFF8B5CF6, "LauncherSapphire"),
  MAGENTA_AMBER("magenta_amber", 0xFFEC4899, 0xFFF59E0B, "LauncherCrimson"),
  EMERALD_CYAN("emerald_cyan", 0xFF10B981, 0xFF06B6D4, "LauncherEmerald"),
  ULTRAVIOLET_ROSE("ultraviolet_rose", 0xFF7C3AED, 0xFFFB7185, "LauncherViolet"),
  GOLD_CRIMSON("gold_crimson", 0xFFF59E0B, 0xFFE11D48, "LauncherAmber"),
  COBALT_MINT("cobalt_mint", 0xFF2563EB, 0xFF34D399, "LauncherCyan"),
  CORAL_INDIGO("coral_indigo", 0xFFF43F5E, 0xFF6366F1, "LauncherRose"),
  LIME_TEAL("lime_teal", 0xFF84CC16, 0xFF14B8A6, "LauncherObsidian"),
  CUSTOM("custom", 0xFF06B6D4, 0xFF8B5CF6, "LauncherSapphire");

  companion object {
    val selectableThemes: List<ThemePreset> =
      listOf(
        SPECTRAL_CYAN_VIOLET,
        MAGENTA_AMBER,
        EMERALD_CYAN,
        ULTRAVIOLET_ROSE,
        GOLD_CRIMSON,
        COBALT_MINT,
        CORAL_INDIGO,
        LIME_TEAL,
      )

    fun fromId(id: String): ThemePreset =
      when (id) {
        "sapphire" -> SPECTRAL_CYAN_VIOLET
        "crimson" -> MAGENTA_AMBER
        "emerald" -> EMERALD_CYAN
        "violet" -> ULTRAVIOLET_ROSE
        "amber" -> GOLD_CRIMSON
        "cyan" -> COBALT_MINT
        "rose" -> CORAL_INDIGO
        "obsidian" -> LIME_TEAL
        else -> entries.firstOrNull { it.id == id } ?: SPECTRAL_CYAN_VIOLET
      }
  }
}

data class UserPreferences(
  val uiSkin: UiSkin = UiSkin.SPECTRAL_GLOSSY,
  val language: AppLanguage = AppLanguage.SYSTEM,
  val displayMode: DisplayMode = DisplayMode.SYSTEM,
  val refreshRate: RefreshRateOption = RefreshRateOption.AUTO,
  val themePreset: ThemePreset = ThemePreset.SPECTRAL_CYAN_VIOLET,
  val customRed: Int = 6,
  val customGreen: Int = 182,
  val customBlue: Int = 212,
  val launcherIconId: String = ThemePreset.SPECTRAL_CYAN_VIOLET.id,
  val savedTouchOnCommand: String = "",
  val savedTouchOffCommand: String = "",
  val savedLeftTouchOnCmd: String = "",
  val savedLeftTouchOffCmd: String = "",
  val savedRightTouchOnCmd: String = "",
  val savedRightTouchOffCmd: String = "",
  val touchControlsEnabled: Boolean = true,
  val leftTouchEnabled: Boolean = true,
  val rightTouchEnabled: Boolean = true,
  val savedLocation: SavedLocation? = null,
  val volumePercent: Int = 70,
  // 0..5 = Philips presets, 6..11 = Custom Slots 1..6, 12..17 = Pro DSP presets, -1 = Manual
  val eqPresetIndex: Int = 0,
  val eqBandLevelsMillibels: List<Int> = listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
  val bassBoostStrength: Int = 0,
  val hearingBoostEnabled: Boolean = false,
  val deEssEnabled: Boolean = false,
  val spatialAudioEnabled: Boolean = false,
  val customPresets: List<CustomPresetSlot> = CustomPresetSlot.defaults(),
)

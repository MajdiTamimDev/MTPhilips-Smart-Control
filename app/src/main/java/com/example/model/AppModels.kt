package com.example.model

enum class AppLanguage { SYSTEM, ENGLISH, ARABIC }

enum class DisplayMode { SYSTEM, DARK, LIGHT }

enum class RefreshRateOption { AUTO, HZ_120, HZ_60 }

enum class AppTab { CALLS, MEDIA, CASE }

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

data class BatteryState(
  val leftPercent: Int? = null,
  val rightPercent: Int? = null,
  val casePercent: Int? = null,
  val leftCharging: Boolean = false,
  val rightCharging: Boolean = false,
  val caseCharging: Boolean = false,
)

enum class TransportType { NONE, SPP, BLE }

data class BleDiagnostics(
  val activeTransport: TransportType = TransportType.NONE,
  val serviceFound: Boolean = false,
  val notificationsEnabled: Boolean = false,
  val packetCount: Int = 0,
  val batteryParsed: Boolean = false,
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

data class AudioDiagnostics(
  val equalizerAvailable: Boolean = false,
  val bassBoostAvailable: Boolean = false,
  val loudnessEnhancerAvailable: Boolean = false,
  val globalSessionError: String? = null,
  val equalizerBandCount: Int = 5,
  val equalizerBandFreqHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
  val devicePresets: List<String> = emptyList(),
)

enum class ThemePreset(
  val id: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val aliasClassSuffix: String,
) {
  SAPPHIRE("sapphire", 0xFF2563EB, 0xFF38BDF8, "LauncherSapphire"),
  EMERALD("emerald", 0xFF059669, 0xFF34D399, "LauncherEmerald"),
  CRIMSON("crimson", 0xFFE11D48, 0xFFFB7185, "LauncherCrimson"),
  AMBER("amber", 0xFFD97706, 0xFFFBBF24, "LauncherAmber"),
  VIOLET("violet", 0xFF7C3AED, 0xFFA78BFA, "LauncherViolet"),
  CYAN("cyan", 0xFF0891B2, 0xFF22D3EE, "LauncherCyan"),
  ROSE("rose", 0xFFDB2777, 0xFFF472B6, "LauncherRose"),
  OBSIDIAN("obsidian", 0xFF475569, 0xFF94A3B8, "LauncherObsidian"),
  CUSTOM("custom", 0xFF2563EB, 0xFF38BDF8, "LauncherSapphire");

  companion object {
    val selectableThemes: List<ThemePreset> =
      listOf(SAPPHIRE, EMERALD, CRIMSON, AMBER, VIOLET, CYAN, ROSE, OBSIDIAN)

    fun fromId(id: String): ThemePreset = entries.firstOrNull { it.id == id } ?: SAPPHIRE
  }
}

data class UserPreferences(
  val language: AppLanguage = AppLanguage.SYSTEM,
  val displayMode: DisplayMode = DisplayMode.SYSTEM,
  val refreshRate: RefreshRateOption = RefreshRateOption.AUTO,
  val themePreset: ThemePreset = ThemePreset.SAPPHIRE,
  val customRed: Int = 37,
  val customGreen: Int = 99,
  val customBlue: Int = 235,
  val launcherIconId: String = ThemePreset.SAPPHIRE.id,
  val savedUnlockCommand: String = "",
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
  val eqPresetIndex: Int = 0,
  val eqBandLevelsMillibels: List<Int> = listOf(0, 0, 0, 0, 0),
  val bassBoostStrength: Int = 0,
)

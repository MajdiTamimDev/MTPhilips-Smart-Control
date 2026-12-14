package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.AppLanguage
import com.example.model.AudioDiagnostics
import com.example.model.BleDiagnostics
import com.example.model.DisplayMode
import com.example.model.HexDirection
import com.example.model.HexLogEntry
import com.example.model.RefreshRateOption
import com.example.model.ThemePreset
import com.example.model.UiSkin
import com.example.model.UserPreferences
import com.example.system.PermissionStatusItem
import com.example.ui.HardwareCheckReport
import com.example.ui.HexFieldState
import com.example.ui.TouchOverridesFeedback
import com.example.ui.components.GlossyCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.LocalGlossyPalette

@Composable
fun SettingsScreen(
  strings: AppStrings,
  prefs: UserPreferences,
  onBack: () -> Unit,
  onSetUiSkin: (UiSkin) -> Unit,
  onSetLanguage: (AppLanguage) -> Unit,
  onSetDisplayMode: (DisplayMode) -> Unit,
  onSetRefreshRate: (RefreshRateOption) -> Unit,
  onToggleTouchControls: (Boolean) -> Unit,
  onToggleLeftTouch: (Boolean) -> Unit,
  onToggleRightTouch: (Boolean) -> Unit,
  onSetThemePreset: (ThemePreset) -> Unit,
  onSetCustomRgb: (Int, Int, Int) -> Unit,
  onSetLauncherIcon: (ThemePreset) -> Unit,
  onClearCache: () -> Unit,
  onOpenPermissions: () -> Unit,
  onOpenBatteryOpt: () -> Unit,
  onOpenHardwareCheck: () -> Unit,
  onOpenAdvanced: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val palette = LocalGlossyPalette.current
  var showRgbDialog by remember { mutableStateOf(false) }
  var showAboutDialog by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    SettingsTopHeader(title = strings.settingsTitle, onBack = onBack)

    // 1. UI Skin Switcher, Language, Display Mode, Refresh Rate
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.34f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
      ) {
        CompactSegmentRow(
          label = strings.uiSkinLabel,
          options =
            listOf(
              Triple(strings.skinCurrentApp, prefs.uiSkin == UiSkin.CURRENT_APP) {
                onSetUiSkin(UiSkin.CURRENT_APP)
              },
              Triple(strings.skinSpectralGlass, prefs.uiSkin == UiSkin.SPECTRAL_GLOSSY) {
                onSetUiSkin(UiSkin.SPECTRAL_GLOSSY)
              },
            ),
          testTagPrefix = "skin_option",
        )
        CompactSegmentRow(
          label = strings.languageLabel,
          options =
            listOf(
              Triple(strings.langSystem, prefs.language == AppLanguage.SYSTEM) {
                onSetLanguage(AppLanguage.SYSTEM)
              },
              Triple(strings.langEnglish, prefs.language == AppLanguage.ENGLISH) {
                onSetLanguage(AppLanguage.ENGLISH)
              },
              Triple(strings.langArabic, prefs.language == AppLanguage.ARABIC) {
                onSetLanguage(AppLanguage.ARABIC)
              },
            ),
        )
        CompactSegmentRow(
          label = strings.displayModeLabel,
          options =
            listOf(
              Triple(strings.modeSystem, prefs.displayMode == DisplayMode.SYSTEM) {
                onSetDisplayMode(DisplayMode.SYSTEM)
              },
              Triple(strings.modeDark, prefs.displayMode == DisplayMode.DARK) {
                onSetDisplayMode(DisplayMode.DARK)
              },
              Triple(strings.modeLight, prefs.displayMode == DisplayMode.LIGHT) {
                onSetDisplayMode(DisplayMode.LIGHT)
              },
            ),
        )
        CompactSegmentRow(
          label = strings.refreshRateLabel,
          options =
            listOf(
              Triple(strings.hzAuto, prefs.refreshRate == RefreshRateOption.AUTO) {
                onSetRefreshRate(RefreshRateOption.AUTO)
              },
              Triple(strings.hz120, prefs.refreshRate == RefreshRateOption.HZ_120) {
                onSetRefreshRate(RefreshRateOption.HZ_120)
              },
              Triple(strings.hz60, prefs.refreshRate == RefreshRateOption.HZ_60) {
                onSetRefreshRate(RefreshRateOption.HZ_60)
              },
            ),
        )
      }
    }

    // 2. Separate Isolated Master Touch Card (Independent Left & Right controls)
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.18f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.touchControlsLabel,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Switch(
            checked = prefs.touchControlsEnabled,
            onCheckedChange = onToggleTouchControls,
            modifier = Modifier.testTag("settings_touch_controls_switch"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CompactTouchChip(
            label = "${strings.leftBud}: ${if (prefs.leftTouchEnabled) strings.on else strings.off}",
            active = prefs.leftTouchEnabled,
            onClick = { onToggleLeftTouch(!prefs.leftTouchEnabled) },
            testTagName = "settings_left_touch_toggle",
            modifier = Modifier.weight(1f),
          )
          CompactTouchChip(
            label = "${strings.rightBud}: ${if (prefs.rightTouchEnabled) strings.on else strings.off}",
            active = prefs.rightTouchEnabled,
            onClick = { onToggleRightTouch(!prefs.rightTouchEnabled) },
            testTagName = "settings_right_touch_toggle",
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    // 3. Separate Card: 8 Dual-Tone Spectral Themes + Custom RGB + 8 Launcher Icon Aliases
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.20f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = strings.themeColorLabel,
            color = palette.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(82.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ThemePreset.selectableThemes.forEach { preset ->
              val selected = prefs.themePreset == preset
              Box(
                modifier =
                  Modifier.size(22.dp)
                    .clip(CircleShape)
                    .background(
                      Brush.linearGradient(
                        listOf(Color(preset.primaryHex), Color(preset.secondaryHex)),
                      ),
                    )
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) Color.White else palette.rimLight,
                      shape = CircleShape,
                    )
                    .clickable { onSetThemePreset(preset) },
              )
            }
            Box(
              modifier =
                Modifier.size(24.dp)
                  .clip(CircleShape)
                  .background(Color(prefs.customRed, prefs.customGreen, prefs.customBlue))
                  .border(
                    width = if (prefs.themePreset == ThemePreset.CUSTOM) 2.5.dp else 1.dp,
                    color = Color.White,
                    shape = CircleShape,
                  )
                  .clickable { showRgbDialog = true }
                  .testTag("custom_rgb_button"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = strings.customRgbLabel,
                tint = Color.White,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = strings.launcherIconLabel,
            color = palette.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(82.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ThemePreset.selectableThemes.forEach { preset ->
              val selected = prefs.launcherIconId == preset.id
              Box(
                modifier =
                  Modifier.size(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                      Brush.linearGradient(
                        listOf(Color(preset.primaryHex), Color(preset.secondaryHex)),
                      ),
                    )
                    .border(
                      width = if (selected) 2.dp else 1.dp,
                      color = if (selected) Color.White else palette.rimLight,
                      shape = RoundedCornerShape(7.dp),
                    )
                    .clickable { onSetLauncherIcon(preset) },
              )
            }
          }
        }
      }
    }

    // 4. Tools & Diagnostics Grid (2 rows x 3 buttons)
    Column(
      modifier = Modifier.fillMaxWidth().weight(0.28f),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SettingsTileButton(
          label = strings.clearCache,
          icon = Icons.Rounded.DeleteSweep,
          onClick = onClearCache,
          modifier = Modifier.weight(1f),
          testTagName = "settings_clear_cache",
        )
        SettingsTileButton(
          label = strings.permissionsBtn,
          icon = Icons.Rounded.Security,
          onClick = onOpenPermissions,
          modifier = Modifier.weight(1f),
          testTagName = "settings_permissions",
        )
        SettingsTileButton(
          label = strings.batteryOptBtn,
          icon = Icons.Rounded.BatteryChargingFull,
          onClick = onOpenBatteryOpt,
          modifier = Modifier.weight(1f),
          testTagName = "settings_battery_opt",
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SettingsTileButton(
          label = strings.hardwareCheckBtn,
          icon = Icons.Rounded.Build,
          onClick = onOpenHardwareCheck,
          modifier = Modifier.weight(1f),
          testTagName = "settings_hardware_check",
        )
        SettingsTileButton(
          label = strings.advancedBtn,
          icon = Icons.Rounded.Terminal,
          onClick = onOpenAdvanced,
          modifier = Modifier.weight(1f),
          testTagName = "settings_advanced_hex",
        )
        SettingsTileButton(
          label = strings.aboutBtn,
          icon = Icons.Rounded.Info,
          onClick = { showAboutDialog = true },
          modifier = Modifier.weight(1f),
          testTagName = "settings_about",
        )
      }
    }
  }

  if (showRgbDialog) {
    var r by remember(prefs.customRed) { mutableIntStateOf(prefs.customRed) }
    var g by remember(prefs.customGreen) { mutableIntStateOf(prefs.customGreen) }
    var b by remember(prefs.customBlue) { mutableIntStateOf(prefs.customBlue) }
    AlertDialog(
      onDismissRequest = { showRgbDialog = false },
      title = { Text(strings.customRgbLabel) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(r, g, b)),
          )
          Text("R: $r")
          Slider(value = r.toFloat(), onValueChange = { r = it.toInt() }, valueRange = 0f..255f)
          Text("G: $g")
          Slider(value = g.toFloat(), onValueChange = { g = it.toInt() }, valueRange = 0f..255f)
          Text("B: $b")
          Slider(value = b.toFloat(), onValueChange = { b = it.toInt() }, valueRange = 0f..255f)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onSetCustomRgb(r, g, b)
            showRgbDialog = false
          },
        ) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showRgbDialog = false }) { Text(strings.close) } },
    )
  }

  if (showAboutDialog) {
    Dialog(
      onDismissRequest = { showAboutDialog = false },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      GlossyCard(
        modifier =
          Modifier.fillMaxWidth(0.92f)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .border(1.5.dp, palette.spectralBrush, RoundedCornerShape(28.dp)),
        cornerRadius = 28.dp,
        testTagName = "about_dialog_card",
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(84.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(palette.spectralBrush)
                .border(1.5.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_launcher_fg_vector),
              contentDescription = strings.appTitle,
              modifier = Modifier.size(72.dp),
            )
          }

          Spacer(Modifier.height(4.dp))

          Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Philips Smart Control",
              color = palette.textPrimary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 19.sp,
              textAlign = TextAlign.Center,
            )
            Text(
              text = "V1.0 Build 0.1",
              color = palette.accentSecondary,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              textAlign = TextAlign.Center,
            )
            Text(
              text = "Development : Majdi Tamim",
              color = palette.textPrimary,
              fontWeight = FontWeight.Medium,
              fontSize = 14.sp,
              textAlign = TextAlign.Center,
            )
            Text(
              text = "MTProducts",
              color = palette.accentPrimary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 15.sp,
              textAlign = TextAlign.Center,
            )
            Text(
              text = "©️2027",
              color = palette.textSecondary,
              fontWeight = FontWeight.SemiBold,
              fontSize = 13.sp,
              textAlign = TextAlign.Center,
            )
          }

          Spacer(Modifier.height(6.dp))

          Button(
            onClick = { showAboutDialog = false },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("about_close_button"),
          ) {
            Text(strings.close, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
fun HardwareCheckScreen(
  strings: AppStrings,
  report: HardwareCheckReport,
  bleDiagnostics: BleDiagnostics,
  audioDiagnostics: AudioDiagnostics,
  onRecheck: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val palette = LocalGlossyPalette.current

  val items =
    listOf(
      strings.hwBluetoothOn to report.bluetoothOn,
      strings.hwEarbudsPaired to report.earbudsPaired,
      strings.hwBleConnected to report.bleConnected,
      strings.hwServiceFound to report.rcspServiceFound,
      strings.hwNotifyEnabled to report.notificationsEnabled,
      strings.hwPacketsReceived to report.packetsReceived,
      strings.hwEqualizer to report.equalizerOk,
      strings.hwBassBoost to report.bassBoostOk,
      strings.hwLoudness to report.loudnessBoostOk,
      strings.hwVirtualizer to report.virtualizerOk,
      strings.hwLocationPerm to report.locationPermOk,
      strings.hwCallPerm to report.callPermOk,
    )

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    SettingsTopHeader(title = strings.hwTitle, onBack = onBack)

    // 12-item compact 2-column grid (6 rows)
    Column(
      modifier = Modifier.fillMaxWidth().weight(1f),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      for (row in 0 until 6) {
        Row(
          modifier = Modifier.fillMaxWidth().weight(1f),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          for (col in 0 until 2) {
            val (label, ok) = items[row * 2 + col]
            GlossyCard(
              modifier = Modifier.weight(1f).fillMaxSize(),
              cornerRadius = 14.dp,
              accentTint = if (ok) palette.success else palette.danger,
            ) {
              Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = label,
                  color = palette.textPrimary,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                  imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                  contentDescription = if (ok) strings.hwPass else strings.hwFail,
                  tint = if (ok) palette.success else palette.danger,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    }

    GlossyCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text =
            "${bleDiagnostics.activeTransport.name} · MTU ${bleDiagnostics.mtu} · RX=${bleDiagnostics.packetCount} · EQ=${audioDiagnostics.equalizerBandCount}b (${audioDiagnostics.activeAudioProfile.name}) · ${bleDiagnostics.deviceAddress}",
          color = palette.textSecondary,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!audioDiagnostics.globalSessionError.isNullOrBlank()) {
          Text(
            text = audioDiagnostics.globalSessionError,
            color = palette.warning,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = strings.hwUnverifiedNote,
          color = palette.textSecondary,
          fontSize = 10.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Button(
      onClick = onRecheck,
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("hw_recheck_button"),
    ) {
      Icon(Icons.Rounded.Refresh, contentDescription = null)
      Spacer(Modifier.width(8.dp))
      Text(strings.hwRecheck, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
fun AdvancedHexScreen(
  strings: AppStrings,
  prefs: UserPreferences,
  touchOverridesFeedback: TouchOverridesFeedback,
  hexLog: List<HexLogEntry>,
  rxPacketCount: Int,
  onSaveCommands: (String, String, String, String) -> Unit,
  onSendHex: (String) -> Unit,
  onQueryNow: () -> Unit,
  onCopyLog: () -> String,
  onShowToast: (String) -> Unit,
  onClearLog: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val palette = LocalGlossyPalette.current
  val context = LocalContext.current

  var leftOnCmd by remember(prefs.savedLeftTouchOnCmd) { mutableStateOf(prefs.savedLeftTouchOnCmd) }
  var leftOffCmd by remember(prefs.savedLeftTouchOffCmd) { mutableStateOf(prefs.savedLeftTouchOffCmd) }
  var rightOnCmd by remember(prefs.savedRightTouchOnCmd) { mutableStateOf(prefs.savedRightTouchOnCmd) }
  var rightOffCmd by remember(prefs.savedRightTouchOffCmd) { mutableStateOf(prefs.savedRightTouchOffCmd) }
  var customHex by remember { mutableStateOf("") }
  var showSavedEditor by remember { mutableStateOf(false) }
  var rxOnlyFilter by remember { mutableStateOf(false) }
  var hidePollFilter by remember { mutableStateOf(true) }

  val latestRx = remember(hexLog) { hexLog.firstOrNull { it.direction == HexDirection.RX } }
  val visibleLog =
    remember(hexLog, rxOnlyFilter, hidePollFilter) {
      hexLog.filter { entry ->
        val matchesDirection = !rxOnlyFilter || entry.direction == HexDirection.RX
        val matchesPoll =
          !hidePollFilter || !entry.note.contains("Periodic 30s poll", ignoreCase = true)
        matchesDirection && matchesPoll
      }
    }

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    SettingsTopHeader(title = strings.advTitle, onBack = onBack)

    GlossyCard(
      modifier = Modifier.fillMaxWidth(),
      cornerRadius = 16.dp,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .clickable { showSavedEditor = !showSavedEditor }
              .padding(vertical = 4.dp)
              .testTag("toggle_saved_hex_editor"),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.advSavedCommandsTitle,
            color = palette.accentSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = if (showSavedEditor) "▲" else "▼",
            color = palette.accentSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
        }
        if (showSavedEditor) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            HexOverrideField(
              value = leftOnCmd,
              onValueChange = { leftOnCmd = it },
              label = strings.advLeftTouchOnCmd,
              fieldState = touchOverridesFeedback.leftOn,
              strings = strings,
              testTagName = "hex_input_left_on",
              modifier = Modifier.weight(1f),
            )
            HexOverrideField(
              value = leftOffCmd,
              onValueChange = { leftOffCmd = it },
              label = strings.advLeftTouchOffCmd,
              fieldState = touchOverridesFeedback.leftOff,
              strings = strings,
              testTagName = "hex_input_left_off",
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            HexOverrideField(
              value = rightOnCmd,
              onValueChange = { rightOnCmd = it },
              label = strings.advRightTouchOnCmd,
              fieldState = touchOverridesFeedback.rightOn,
              strings = strings,
              testTagName = "hex_input_right_on",
              modifier = Modifier.weight(1f),
            )
            HexOverrideField(
              value = rightOffCmd,
              onValueChange = { rightOffCmd = it },
              label = strings.advRightTouchOffCmd,
              fieldState = touchOverridesFeedback.rightOff,
              strings = strings,
              testTagName = "hex_input_right_off",
              modifier = Modifier.weight(1f),
            )
          }
          Button(
            onClick = { onSaveCommands(leftOnCmd, leftOffCmd, rightOnCmd, rightOffCmd) },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_unverified_cmds_button"),
          ) { Text(strings.save, fontWeight = FontWeight.Bold) }
        }
      }
    }

    GlossyCard(modifier = Modifier.fillMaxWidth().weight(1f), cornerRadius = 16.dp) {
      Column(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        // Console Row 1: Title + Poll Filter Toggle + RX/ALL Toggle
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.advConsoleTitle,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(8.dp))
                  .background(if (hidePollFilter) palette.accentPrimary else palette.gaugeTrack)
                  .border(
                    width = 1.dp,
                    color = if (hidePollFilter) Color.White.copy(alpha = 0.45f) else palette.rimLight,
                    shape = RoundedCornerShape(8.dp),
                  )
                  .clickable { hidePollFilter = !hidePollFilter }
                  .padding(horizontal = 8.dp, vertical = 5.dp)
                  .testTag("poll_filter_button"),
            ) {
              Text(
                text = if (hidePollFilter) strings.advFilterHidePoll else strings.advFilterShowPoll,
                color = if (hidePollFilter) Color.White else palette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(8.dp))
                  .background(if (rxOnlyFilter) palette.success else palette.gaugeTrack)
                  .border(
                    width = 1.dp,
                    color = if (rxOnlyFilter) Color.White.copy(alpha = 0.45f) else palette.rimLight,
                    shape = RoundedCornerShape(8.dp),
                  )
                  .clickable { rxOnlyFilter = !rxOnlyFilter }
                  .padding(horizontal = 8.dp, vertical = 5.dp)
                  .testTag("rx_filter_button"),
            ) {
              Text(
                text = if (rxOnlyFilter) "RX" else "ALL",
                color = if (rxOnlyFilter) Color.White else palette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        // Console Row 2: Query Now / Copy Log / Clear Log
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onQueryNow,
            modifier = Modifier.weight(1f).height(36.dp).testTag("query_now_button"),
          ) {
            Text(strings.advQueryNow, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              cm?.setPrimaryClip(ClipData.newPlainText("RCSP Log", onCopyLog()))
              onShowToast(strings.msgLogCopied)
            },
            modifier = Modifier.weight(1f).height(36.dp).testTag("copy_log_button"),
          ) {
            Text(strings.advCopyLog, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = onClearLog,
            modifier = Modifier.weight(0.75f).height(36.dp).testTag("clear_log_button"),
          ) {
            Text(strings.clear, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        Box(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(palette.success.copy(alpha = 0.12f))
              .border(1.dp, palette.success.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
              .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
          Text(
            text =
              if (latestRx != null) {
                "LAST RX (RX=$rxPacketCount): ${latestRx.hex}"
              } else {
                "LAST RX (RX=$rxPacketCount): --"
              },
            color = palette.success,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = customHex,
            onValueChange = { customHex = it },
            placeholder = { Text(strings.advHexHint, fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = { onSendHex(customHex) },
            modifier = Modifier.height(48.dp).testTag("send_custom_hex_button"),
          ) { Text(strings.send) }
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          if (visibleLog.isEmpty()) {
            item {
              Text(text = strings.advNoFrames, color = palette.textSecondary, fontSize = 11.sp)
            }
          } else {
            items(visibleLog, key = { it.id }) { entry ->
              val dirColor =
                when (entry.direction) {
                  HexDirection.TX -> palette.accentSecondary
                  HexDirection.RX -> palette.success
                  HexDirection.SYS -> palette.warning
                }
              Text(
                text = "[${entry.direction.name}] ${entry.hex} (${entry.note})",
                color = dirColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HexOverrideField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  fieldState: HexFieldState,
  strings: AppStrings,
  testTagName: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val (statusText, statusColor) =
    when (fieldState) {
      HexFieldState.SAVED -> strings.hexStatusSaved to palette.success
      HexFieldState.REJECTED -> strings.hexStatusRejected to palette.danger
      HexFieldState.DEFAULT -> strings.hexStatusDefault to palette.textSecondary
    }
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = { Text(label, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
      isError = fieldState == HexFieldState.REJECTED,
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag(testTagName),
    )
    Text(
      text = statusText,
      color = statusColor,
      fontSize = 9.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 4.dp),
    )
  }
}

@Composable
fun PermissionsScreen(
  strings: AppStrings,
  permissions: List<PermissionStatusItem>,
  onRequestAll: () -> Unit,
  onOpenAppSettings: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val palette = LocalGlossyPalette.current

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    SettingsTopHeader(title = strings.permTitle, onBack = onBack)

    Column(
      modifier = Modifier.fillMaxWidth().weight(1f),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      permissions.forEach { item ->
        GlossyCard(
          modifier = Modifier.fillMaxWidth().weight(1f),
          cornerRadius = 14.dp,
          accentTint = if (item.granted) palette.success else palette.warning,
        ) {
          Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = item.key,
              color = palette.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = if (item.granted) strings.permGranted else strings.permMissing,
              color = if (item.granted) palette.success else palette.warning,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onRequestAll,
        modifier = Modifier.weight(1f).height(48.dp).testTag("perm_grant_button"),
      ) { Text(strings.permRequestAll, maxLines = 1, overflow = TextOverflow.Ellipsis) }
      OutlinedButton(
        onClick = onOpenAppSettings,
        modifier = Modifier.weight(1f).height(48.dp).testTag("perm_open_settings_button"),
      ) { Text(strings.permOpenSettings, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
  }
}

@Composable
private fun SettingsTopHeader(title: String, onBack: () -> Unit) {
  val palette = LocalGlossyPalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(
      onClick = onBack,
      modifier = Modifier.size(48.dp).testTag("subscreen_back_button"),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = "Back",
        tint = palette.textPrimary,
      )
    }
    Text(
      text = title,
      color = palette.textPrimary,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 18.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun CompactSegmentRow(
  label: String,
  options: List<Triple<String, Boolean, () -> Unit>>,
  testTagPrefix: String? = null,
) {
  val palette = LocalGlossyPalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = label,
      color = palette.textSecondary,
      fontSize = 11.5.sp,
      modifier = Modifier.width(68.dp),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Row(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      options.forEachIndexed { idx, (title, selected, onClick) ->
        Box(
          modifier =
            Modifier.weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .background(if (selected) palette.accentPrimary else palette.gaugeTrack)
              .clickable(onClick = onClick)
              .padding(vertical = 5.dp, horizontal = 4.dp)
              .then(if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_$idx") else Modifier),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = title,
            color = if (selected) Color.White else palette.textPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsTileButton(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTagName: String,
) {
  val palette = LocalGlossyPalette.current
  GlossyCard(
    modifier = modifier.fillMaxSize(),
    cornerRadius = 16.dp,
    onClick = onClick,
    testTagName = testTagName,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = palette.accentSecondary,
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = label,
        color = palette.textPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CompactTouchChip(
  label: String,
  active: Boolean,
  onClick: () -> Unit,
  testTagName: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val shape = RoundedCornerShape(12.dp)
  val bgBrush =
    if (active) {
      palette.spectralBrush
    } else {
      Brush.verticalGradient(listOf(palette.cardBottom, palette.bgBottom))
    }

  Box(
    modifier =
      modifier
        .height(40.dp)
        .clip(shape)
        .background(bgBrush)
        .border(
          width = if (active) 1.2.dp else 1.dp,
          color = if (active) Color.White.copy(alpha = 0.65f) else palette.rimLight,
          shape = shape,
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 8.dp)
        .testTag(testTagName),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = if (active) Color.White else palette.textSecondary,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

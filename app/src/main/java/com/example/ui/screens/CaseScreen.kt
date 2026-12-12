package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.audio.EqPresetsCatalog
import com.example.model.AncMode
import com.example.model.AudioDiagnostics
import com.example.model.BatteryState
import com.example.model.BleConnectionState
import com.example.model.SavedLocation
import com.example.ui.components.GlossyCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.LocalGlossyPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CaseDialogType {
  UNLOCK,
  VOLUME,
  MEDIA,
  NOISE,
  EQUALIZER,
  FIND,
  GAME,
}

@Composable
fun CaseScreen(
  strings: AppStrings,
  battery: BatteryState,
  connectionState: BleConnectionState,
  volumePercent: Int,
  ancMode: AncMode,
  gameMode: Boolean,
  ringState: Boolean,
  eqPresetIndex: Int,
  eqBandsMb: List<Int>,
  bassBoost: Int,
  audioDiagnostics: AudioDiagnostics,
  savedLocation: SavedLocation?,
  savedUnlockCmdSet: Boolean,
  leftTouchEnabled: Boolean,
  rightTouchEnabled: Boolean,
  masterTouchEnabled: Boolean,
  hasCustomLeftTouchHex: Boolean,
  hasCustomRightTouchHex: Boolean,
  onSetLeftTouch: (Boolean) -> Unit,
  onSetRightTouch: (Boolean) -> Unit,
  onSetMasterTouch: (Boolean) -> Unit,
  onUnlockScreen: () -> Unit,
  onVolumeChange: (Int) -> Unit,
  onPrev: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  onOpenMusicApp: () -> Unit,
  onAncSelect: (AncMode) -> Unit,
  onSelectCustomEq: (Int) -> Unit,
  onSelectDeviceEq: (Int) -> Unit,
  onSetEqBand: (Int, Int) -> Unit,
  onSetBassBoost: (Int) -> Unit,
  onSaveLocationNow: () -> Unit,
  onOpenMaps: (SavedLocation) -> Unit,
  onRingOn: () -> Unit,
  onRingOff: () -> Unit,
  onOpenCamera: () -> Unit,
  onOpenTimer: () -> Unit,
  onGameModeToggle: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val isConnected = connectionState == BleConnectionState.CONNECTED
  var activeDialog by remember { mutableStateOf<CaseDialogType?>(null) }

  // Outer Smart Case Bezel Mock
  GlossyCard(
    modifier = modifier.fillMaxSize(),
    cornerRadius = 30.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Case Top Status Bar
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = if (palette.isDark) 0.35f else 0.08f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "TAT3020 CASE",
          color = palette.accentSecondary,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 13.sp,
          letterSpacing = 1.sp,
        )
        Text(
          text =
            "L:${battery.leftPercent ?: "--"}% · C:${battery.casePercent ?: "--"}% · R:${battery.rightPercent ?: "--"}%",
          color = palette.textPrimary,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp,
        )
      }

      // 3x3 Tiles Matrix filling remaining space
      Column(
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().weight(1f),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CaseTile(
            label = strings.tileUnlock,
            icon = Icons.Rounded.LockOpen,
            highlighted = savedUnlockCmdSet || !leftTouchEnabled || !rightTouchEnabled,
            onClick = { activeDialog = CaseDialogType.UNLOCK },
            testTagName = "case_tile_unlock",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          CaseTile(
            label = strings.tileVolume,
            icon = Icons.Rounded.VolumeUp,
            highlighted = volumePercent > 100,
            onClick = { activeDialog = CaseDialogType.VOLUME },
            testTagName = "case_tile_volume",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          CaseTile(
            label = strings.tileMedia,
            icon = Icons.Rounded.PlayArrow,
            highlighted = false,
            onClick = { activeDialog = CaseDialogType.MEDIA },
            testTagName = "case_tile_media",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth().weight(1f),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CaseTile(
            label = strings.tileNoise,
            icon = Icons.Rounded.Headset,
            highlighted = isConnected && (ancMode == AncMode.ANC || ancMode == AncMode.TRANSPARENCY),
            onClick = { activeDialog = CaseDialogType.NOISE },
            testTagName = "case_tile_noise",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          CaseTile(
            label = strings.tileEqualizer,
            icon = Icons.Rounded.Equalizer,
            highlighted = audioDiagnostics.equalizerAvailable,
            onClick = { activeDialog = CaseDialogType.EQUALIZER },
            testTagName = "case_tile_equalizer",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          CaseTile(
            label = strings.tileFind,
            icon = Icons.Rounded.LocationSearching,
            highlighted = isConnected && ringState,
            onClick = { activeDialog = CaseDialogType.FIND },
            testTagName = "case_tile_find",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth().weight(1f),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CaseTile(
            label = strings.tileCamera,
            icon = Icons.Rounded.CameraAlt,
            highlighted = false,
            onClick = onOpenCamera,
            testTagName = "case_tile_camera",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          CaseTile(
            label = strings.tileTimer,
            icon = Icons.Rounded.Timer,
            highlighted = false,
            onClick = onOpenTimer,
            testTagName = "case_tile_timer",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          CaseTile(
            label = strings.tileGame,
            icon = Icons.Rounded.SportsEsports,
            highlighted = isConnected && gameMode,
            onClick = { activeDialog = CaseDialogType.GAME },
            testTagName = "case_tile_game",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }
      }
    }
  }

  activeDialog?.let { dialog ->
    Dialog(onDismissRequest = { activeDialog = null }) {
      GlossyCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          when (dialog) {
            CaseDialogType.UNLOCK -> {
              Text(
                text = strings.touchSectionTitle,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
              )
              if (!isConnected) {
                Text(
                  text = strings.notConnectedWarning,
                  color = palette.danger,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              TouchControlRow(
                label = strings.leftTouchLabel,
                sourceTag = if (hasCustomLeftTouchHex) strings.sourceCustomHex else strings.sourceDefaultRcsp,
                checked = leftTouchEnabled,
                onCheckedChange = onSetLeftTouch,
                testTagName = "case_left_touch_switch",
              )
              TouchControlRow(
                label = strings.rightTouchLabel,
                sourceTag = if (hasCustomRightTouchHex) strings.sourceCustomHex else strings.sourceDefaultRcsp,
                checked = rightTouchEnabled,
                onCheckedChange = onSetRightTouch,
                testTagName = "case_right_touch_switch",
              )
              TouchControlRow(
                label = strings.masterTouchLabel,
                sourceTag =
                  if (hasCustomLeftTouchHex || hasCustomRightTouchHex) strings.sourceCustomHex
                  else strings.sourceDefaultRcsp,
                checked = masterTouchEnabled,
                onCheckedChange = onSetMasterTouch,
                testTagName = "case_master_touch_switch",
              )
              Text(
                text = if (savedUnlockCmdSet) "Unlock Hex Ready" else strings.commandNotSetHint,
                color = if (savedUnlockCmdSet) palette.success else palette.warning,
                fontSize = 11.sp,
              )
              Button(
                onClick = { onUnlockScreen() },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dialog_unlock_send"),
              ) { Text(strings.advUnlockCmd.substringBefore(" (")) }
            }

            CaseDialogType.VOLUME -> {
              Text(
                text = "${strings.volumeLabel}: $volumePercent%",
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
              )
              Slider(
                value = volumePercent.toFloat(),
                onValueChange = { onVolumeChange(it.toInt()) },
                valueRange = 0f..150f,
              )
              Text(
                text = strings.loudnessBoostNote,
                color = if (volumePercent > 100) palette.warning else palette.textSecondary,
                fontSize = 12.sp,
              )
            }

            CaseDialogType.MEDIA -> {
              Text(
                text = strings.tileMedia,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
              ) {
                OutlinedButton(onClick = onPrev) {
                  Icon(Icons.Rounded.SkipPrevious, contentDescription = strings.prevTrack)
                }
                Button(onClick = onPlayPause) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = strings.playPause)
                }
                OutlinedButton(onClick = onNext) {
                  Icon(Icons.Rounded.SkipNext, contentDescription = strings.nextTrack)
                }
              }
              OutlinedButton(
                onClick = onOpenMusicApp,
                modifier = Modifier.fillMaxWidth(),
              ) { Text(strings.openMusicApp) }
            }

            CaseDialogType.NOISE -> {
              Text(
                text = strings.ancLabel,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
              )
              if (!isConnected) {
                Text(
                  text = strings.notConnectedWarning,
                  color = palette.danger,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                AncSegmentButton(
                  label = strings.ancOn,
                  selected = isConnected && ancMode == AncMode.ANC,
                  enabled = isConnected,
                  onClick = { onAncSelect(AncMode.ANC) },
                  modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                AncSegmentButton(
                  label = strings.ancAmbient,
                  selected = isConnected && ancMode == AncMode.TRANSPARENCY,
                  enabled = isConnected,
                  onClick = { onAncSelect(AncMode.TRANSPARENCY) },
                  modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                AncSegmentButton(
                  label = strings.ancOff,
                  selected = isConnected && ancMode == AncMode.OFF,
                  enabled = isConnected,
                  onClick = { onAncSelect(AncMode.OFF) },
                  modifier = Modifier.weight(1f).fillMaxHeight(),
                )
              }
              Text(
                text = strings.micNoiseNoteTitle,
                color = palette.accentSecondary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
              )
              Text(
                text = strings.micNoiseNoteBody,
                color = palette.textSecondary,
                fontSize = 12.sp,
              )
            }

            CaseDialogType.EQUALIZER -> {
              CompactEqualizerContent(
                strings = strings,
                eqPresetIndex = eqPresetIndex,
                eqBandsMb = eqBandsMb,
                bassBoost = bassBoost,
                audioDiagnostics = audioDiagnostics,
                onSelectCustomEq = onSelectCustomEq,
                onSelectDeviceEq = onSelectDeviceEq,
                onSetEqBand = onSetEqBand,
                onSetBassBoost = onSetBassBoost,
              )
            }

            CaseDialogType.FIND -> {
              Text(
                text = strings.tileFind,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
              )
              if (connectionState != BleConnectionState.CONNECTED) {
                Text(
                  text = strings.notConnectedWarning,
                  color = palette.danger,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(onClick = onRingOn, modifier = Modifier.weight(1f)) {
                  Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(strings.ringEarbudsOn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = onRingOff, modifier = Modifier.weight(1f)) {
                  Text(strings.ringEarbudsOff, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              val locText =
                if (savedLocation != null) {
                  val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(savedLocation.timestampMillis))
                  String.format(
                    Locale.US,
                    "%.5f, %.5f (%s)",
                    savedLocation.latitude,
                    savedLocation.longitude,
                    fmt,
                  )
                } else {
                  strings.noLocationSaved
                }
              Text(text = "${strings.lastLocationLabel}: $locText", color = palette.textSecondary, fontSize = 12.sp)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(onClick = onSaveLocationNow, modifier = Modifier.weight(1f)) {
                  Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(strings.saveCurrentLocation, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                  onClick = { savedLocation?.let(onOpenMaps) },
                  enabled = savedLocation != null,
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(strings.openInMaps, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }

            CaseDialogType.GAME -> {
              Text(
                text = strings.gameMode,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
              )
              if (!isConnected) {
                Text(
                  text = strings.notConnectedWarning,
                  color = palette.danger,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = if (isConnected && gameMode) strings.on else strings.off,
                  color = palette.textPrimary,
                  fontWeight = FontWeight.SemiBold,
                )
                Switch(checked = isConnected && gameMode, onCheckedChange = onGameModeToggle)
              }
            }
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { activeDialog = null }) { Text(strings.close) }
          }
        }
      }
    }
  }
}

@Composable
private fun CaseTile(
  label: String,
  icon: ImageVector,
  highlighted: Boolean,
  onClick: () -> Unit,
  testTagName: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val shape = RoundedCornerShape(18.dp)
  Box(
    modifier =
      modifier
        .testTag(testTagName)
        .clip(shape)
        .background(
          if (highlighted) {
            Brush.verticalGradient(listOf(palette.accentSecondary.copy(alpha = 0.35f), palette.accentPrimary.copy(alpha = 0.25f)))
          } else {
            Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom))
          },
        )
        .border(
          width = 1.dp,
          color = if (highlighted) palette.accentSecondary else palette.rimLight,
          shape = shape,
        )
        .clickable(onClick = onClick)
        .padding(8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (highlighted) palette.accentSecondary else palette.textPrimary,
        modifier = Modifier.size(30.dp),
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = label,
        color = palette.textPrimary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CompactEqualizerContent(
  strings: AppStrings,
  eqPresetIndex: Int,
  eqBandsMb: List<Int>,
  bassBoost: Int,
  audioDiagnostics: AudioDiagnostics,
  onSelectCustomEq: (Int) -> Unit,
  onSelectDeviceEq: (Int) -> Unit,
  onSetEqBand: (Int, Int) -> Unit,
  onSetBassBoost: (Int) -> Unit,
) {
  val palette = LocalGlossyPalette.current
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = palette.accentSecondary)
      Spacer(Modifier.width(6.dp))
      Text(
        text = strings.tileEqualizer,
        color = palette.textPrimary,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
      )
    }
    if (!audioDiagnostics.equalizerAvailable) {
      Text(
        text = strings.globalEqUnavailableNote,
        color = palette.warning,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
      )
    }
    // 9 Custom Presets in a crisp 3x3 compact grid (no scrolling)
    Text(strings.eqPresetLabel, color = palette.textSecondary, fontSize = 11.sp)
    val presets = EqPresetsCatalog.customPresets
    for (row in 0 until 3) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        for (col in 0 until 3) {
          val idx = row * 3 + col
          val preset = presets[idx]
          val selected = eqPresetIndex == idx
          Box(
            modifier =
              Modifier.weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(
                  if (selected) palette.accentPrimary else palette.gaugeTrack,
                )
                .clickable { onSelectCustomEq(idx) }
                .padding(vertical = 5.dp, horizontal = 4.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = if (strings.isRtl) preset.nameAr else preset.nameEn,
              color = if (selected) Color.White else palette.textPrimary,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // Device-reported presets (first 4 shown as compact chips if reported)
    if (audioDiagnostics.devicePresets.isNotEmpty()) {
      Text(strings.devicePresetsLabel, color = palette.textSecondary, fontSize = 11.sp)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        audioDiagnostics.devicePresets.take(4).forEachIndexed { idx, name ->
          Box(
            modifier =
              Modifier.weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.gaugeTrack)
                .clickable { onSelectDeviceEq(idx) }
                .padding(vertical = 4.dp, horizontal = 4.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = name,
              color = palette.textPrimary,
              fontSize = 10.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // 5-band compact sliders
    val labels = listOf("60", "230", "910", "3.6k", "14k")
    eqBandsMb.forEachIndexed { i, level ->
      Row(
        modifier = Modifier.fillMaxWidth().height(26.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = labels.getOrElse(i) { "" },
          color = palette.textSecondary,
          fontSize = 10.sp,
          modifier = Modifier.width(34.dp),
        )
        Slider(
          value = level.toFloat(),
          onValueChange = { onSetEqBand(i, it.toInt()) },
          valueRange = -1200f..1200f,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = "${level / 100}",
          color = palette.textPrimary,
          fontSize = 10.sp,
          modifier = Modifier.width(26.dp),
          textAlign = TextAlign.End,
        )
      }
    }

    // Bass Boost 0 - 1000
    Row(
      modifier = Modifier.fillMaxWidth().height(28.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${strings.bassBoostLabel} ($bassBoost)",
        color = palette.textPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.width(105.dp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Slider(
        value = bassBoost.toFloat(),
        onValueChange = { onSetBassBoost(it.toInt()) },
        valueRange = 0f..1000f,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun TouchControlRow(
  label: String,
  sourceTag: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTagName: String,
) {
  val palette = LocalGlossyPalette.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(palette.gaugeTrack)
        .border(1.dp, palette.rimLight, RoundedCornerShape(12.dp))
        .padding(horizontal = 10.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = label,
        color = palette.textPrimary,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = sourceTag,
        color = palette.textSecondary,
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTagName),
    )
  }
}

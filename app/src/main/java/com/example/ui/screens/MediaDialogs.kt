package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.EqPresetsCatalog
import com.example.model.AudioDiagnostics
import com.example.model.BleConnectionState
import com.example.model.CustomPresetSlot
import com.example.model.SavedLocation
import com.example.ui.components.GlossyCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.LocalGlossyPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DialpadDialog(
  strings: AppStrings,
  onDialNumber: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalGlossyPalette.current
  var number by remember { mutableStateOf("") }
  val keys =
    listOf(
      listOf("1", "2", "3"),
      listOf("4", "5", "6"),
      listOf("7", "8", "9"),
      listOf("*", "0", "#"),
    )

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    GlossyCard(
      modifier = Modifier.fillMaxWidth(0.92f).windowInsetsPadding(WindowInsets.safeDrawing),
      cornerRadius = 26.dp,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = strings.dialpadTitle,
          color = palette.textPrimary,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 18.sp,
        )

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(palette.gaugeTrack)
              .border(1.dp, palette.rimLight, RoundedCornerShape(14.dp))
              .padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = number.ifEmpty { strings.dialHint },
            color = if (number.isEmpty()) palette.textSecondary else palette.textPrimary,
            fontSize = if (number.isEmpty()) 14.sp else 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { if (number.isNotEmpty()) number = number.dropLast(1) },
            modifier = Modifier.size(48.dp).testTag("dialpad_backspace"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Backspace,
              contentDescription = "Backspace",
              tint = palette.textPrimary,
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          keys.forEach { row ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              row.forEach { digit ->
                Box(
                  modifier =
                    Modifier.weight(1f)
                      .height(50.dp)
                      .minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(14.dp))
                      .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
                      .border(1.dp, palette.rimLight, RoundedCornerShape(14.dp))
                      .clickable {
                        if (number.length < 22) number += digit
                      }
                      .testTag("dialpad_key_$digit"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = digit,
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { if (number.length < 22) number += "+" },
            modifier = Modifier.height(48.dp).testTag("dialpad_key_plus"),
          ) { Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
          Button(
            onClick = {
              onDialNumber(number)
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(containerColor = palette.success),
            modifier = Modifier.weight(1f).height(48.dp).testTag("dialpad_call_now"),
          ) {
            Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings.dialAction, color = Color.White, fontWeight = FontWeight.Bold)
          }
          TextButton(
            onClick = onDismiss,
            modifier = Modifier.height(48.dp),
          ) { Text(strings.close) }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EqualizerDialog(
  strings: AppStrings,
  eqPresetIndex: Int,
  eqBandsMb: List<Int>,
  bassBoost: Int,
  customPresets: List<CustomPresetSlot>,
  isCallAudioActive: Boolean,
  audioDiagnostics: AudioDiagnostics,
  onSelectPhilipsEq: (Int) -> Unit,
  onSelectCustomSlot: (Int) -> Unit,
  onSaveCurrentToSlot: (Int, String) -> Unit,
  onRenameCustomSlot: (Int, String) -> Unit,
  onSetEqBand: (Int, Int) -> Unit,
  onSetBassBoost: (Int) -> Unit,
  onResetEq: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalGlossyPalette.current
  var renameSlotIndex by remember { mutableIntStateOf(-1) }
  val activeSlotIndex = if (eqPresetIndex in 6..11) eqPresetIndex - 6 else 0

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    GlossyCard(
      modifier = Modifier.fillMaxWidth(0.94f).windowInsetsPadding(WindowInsets.safeDrawing),
      cornerRadius = 24.dp,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = palette.accentSecondary)
            Spacer(Modifier.width(6.dp))
            Text(
              text = strings.equalizerTitle,
              color = palette.textPrimary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 17.sp,
            )
          }
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(10.dp))
                .background(
                  if (isCallAudioActive) palette.warning.copy(alpha = 0.22f)
                  else palette.accentPrimary.copy(alpha = 0.22f),
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Text(
              text = if (isCallAudioActive) strings.danceBlockedCallNote else strings.activeProfileMedia,
              color = if (isCallAudioActive) palette.warning else palette.accentSecondary,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (!audioDiagnostics.equalizerAvailable) {
          Text(
            text = strings.globalEqUnavailableNote,
            color = palette.warning,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
          )
        }

        // 6 Standard Philips Presets (2 rows x 3 cols)
        Text(strings.philipsPresetsLabel, color = palette.textSecondary, fontSize = 10.5.sp)
        val presets = EqPresetsCatalog.philipsPresets
        for (row in 0 until 2) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            for (col in 0 until 3) {
              val idx = row * 3 + col
              val preset = presets[idx]
              val selected = eqPresetIndex == idx
              val blocked = isCallAudioActive && idx == EqPresetsCatalog.DANCE_PRESET_INDEX
              Box(
                modifier =
                  Modifier.weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                      when {
                        blocked -> palette.danger.copy(alpha = 0.16f)
                        selected -> palette.accentPrimary
                        else -> palette.gaugeTrack
                      },
                    )
                    .border(
                      width = 1.dp,
                      color = if (selected) palette.accentSecondary else palette.rimLight,
                      shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { onSelectPhilipsEq(idx) }
                    .padding(horizontal = 6.dp)
                    .testTag("eq_philips_$idx"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = if (strings.isRtl) preset.nameAr else preset.nameEn,
                  color =
                    when {
                      blocked -> palette.danger
                      selected -> Color.White
                      else -> palette.textPrimary
                    },
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // 6 User-Saveable & Renamable Custom Presets (2 rows x 3 cols)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.customSlotsLabel,
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(8.dp))
                .background(palette.accentPrimary.copy(alpha = 0.20f))
                .clickable {
                  val slot = customPresets.getOrNull(activeSlotIndex)
                  onSaveCurrentToSlot(activeSlotIndex, slot?.name ?: "Preset ${activeSlotIndex + 1}")
                }
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .testTag("eq_save_to_slot_button"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Rounded.BookmarkAdd,
                contentDescription = strings.saveToSlotBtn,
                tint = palette.accentSecondary,
                modifier = Modifier.size(13.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = strings.saveToSlotBtn,
                color = palette.accentSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        for (row in 0 until 2) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            for (col in 0 until 3) {
              val idx = row * 3 + col
              val slot = customPresets.getOrElse(idx) { CustomPresetSlot(idx, "Preset ${idx + 1}", listOf(0, 0, 0, 0, 0)) }
              val selected = eqPresetIndex == 6 + idx
              Row(
                modifier =
                  Modifier.weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) palette.accentSecondary else palette.gaugeTrack)
                    .border(
                      width = 1.dp,
                      color = if (selected) Color.White.copy(alpha = 0.5f) else palette.rimLight,
                      shape = RoundedCornerShape(10.dp),
                    )
                    .combinedClickable(
                      onClick = { onSelectCustomSlot(idx) },
                      onLongClick = { renameSlotIndex = idx },
                    )
                    .padding(horizontal = 6.dp)
                    .testTag("eq_custom_slot_$idx"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = slot.name,
                  color = if (selected) Color.White else palette.textPrimary,
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Icon(
                  imageVector = Icons.Rounded.Edit,
                  contentDescription = strings.renameSlotTitle,
                  tint = if (selected) Color.White else palette.textSecondary,
                  modifier =
                    Modifier.size(14.dp).clickable {
                      renameSlotIndex = idx
                    },
                )
              }
            }
          }
        }

        // 5-band compact sliders
        val labels = listOf("60", "230", "910", "3.6k", "14k")
        eqBandsMb.forEachIndexed { i, level ->
          Row(
            modifier = Modifier.fillMaxWidth().height(25.dp),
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
              colors =
                SliderDefaults.colors(
                  thumbColor = palette.accentSecondary,
                  activeTrackColor = palette.accentPrimary,
                ),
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
            text = "${strings.bassBoostLabel} (${if (isCallAudioActive) 0 else bassBoost})",
            color = if (isCallAudioActive) palette.textSecondary else palette.textPrimary,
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
            enabled = !isCallAudioActive,
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onResetEq,
            modifier = Modifier.height(40.dp).testTag("eq_dialog_reset_button"),
          ) { Text(strings.eqResetBtn, fontWeight = FontWeight.Bold) }
          TextButton(onClick = onDismiss, modifier = Modifier.height(40.dp)) { Text(strings.close) }
        }
      }
    }
  }

  if (renameSlotIndex in 0..5) {
    val slot = customPresets.getOrNull(renameSlotIndex)
    var draftName by remember(renameSlotIndex, slot?.name) {
      mutableStateOf(slot?.name ?: "Preset ${renameSlotIndex + 1}")
    }
    AlertDialog(
      onDismissRequest = { renameSlotIndex = -1 },
      title = { Text(strings.renameSlotTitle) },
      text = {
        OutlinedTextField(
          value = draftName,
          onValueChange = { draftName = it },
          singleLine = true,
          placeholder = { Text(strings.slotNameHint) },
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameCustomSlot(renameSlotIndex, draftName)
            renameSlotIndex = -1
          },
        ) { Text(strings.save) }
      },
      dismissButton = {
        TextButton(onClick = { renameSlotIndex = -1 }) { Text(strings.close) }
      },
    )
  }
}

@Composable
fun FindEarbudsDialog(
  strings: AppStrings,
  connectionState: BleConnectionState,
  savedLocation: SavedLocation?,
  onRingOn: () -> Unit,
  onRingOff: () -> Unit,
  onSaveLocationNow: () -> Unit,
  onOpenMaps: (SavedLocation) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalGlossyPalette.current

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    GlossyCard(
      modifier = Modifier.fillMaxWidth(0.92f).windowInsetsPadding(WindowInsets.safeDrawing),
      cornerRadius = 24.dp,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.LocationSearching, contentDescription = null, tint = palette.accentSecondary)
          Spacer(Modifier.width(8.dp))
          Text(
            text = strings.findEarbudsLabel,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
          )
        }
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
          Button(onClick = onRingOn, modifier = Modifier.weight(1f).height(48.dp)) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.ringEarbudsOn, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(onClick = onRingOff, modifier = Modifier.weight(1f).height(48.dp)) {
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
          OutlinedButton(onClick = onSaveLocationNow, modifier = Modifier.weight(1f).height(48.dp)) {
            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.saveCurrentLocation, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          Button(
            onClick = { savedLocation?.let(onOpenMaps) },
            enabled = savedLocation != null,
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.openInMaps, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text(strings.close) }
        }
      }
    }
  }
}

@Composable
fun MusicSourceDialog(
  strings: AppStrings,
  onChooseMusicApp: () -> Unit,
  onChooseFiles: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalGlossyPalette.current

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    GlossyCard(
      modifier = Modifier.fillMaxWidth(0.90f).windowInsetsPadding(WindowInsets.safeDrawing),
      cornerRadius = 26.dp,
      testTagName = "music_source_dialog",
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = strings.musicChooserTitle,
          color = palette.textPrimary,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 18.sp,
        )

        // Primary action: Pick local audio files directly via SAF (OpenDocument)
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(18.dp))
              .background(palette.spectralBrush)
              .border(1.2.dp, Color.White.copy(alpha = 0.50f), RoundedCornerShape(18.dp))
              .clickable {
                onDismiss()
                onChooseFiles()
              }
              .padding(horizontal = 16.dp, vertical = 14.dp)
              .testTag("music_chooser_files_button"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.FolderOpen,
              contentDescription = strings.pickAudioBtn,
              tint = Color.White,
              modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings.pickAudioBtn,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = strings.filesBrowseHint,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // Secondary action: Installed music players chooser
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .height(52.dp)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(16.dp))
              .background(palette.gaugeTrack)
              .border(1.dp, palette.rimLight, RoundedCornerShape(16.dp))
              .clickable {
                onDismiss()
                onChooseMusicApp()
              }
              .padding(horizontal = 16.dp)
              .testTag("music_chooser_apps_button"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = strings.chooseAppBtn,
            tint = palette.accentSecondary,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = strings.chooseAppBtn,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text(strings.close) }
        }
      }
    }
  }
}

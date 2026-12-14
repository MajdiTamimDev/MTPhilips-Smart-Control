package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.example.audio.EqPresetsCatalog
import com.example.model.AudioDiagnostics
import com.example.model.BleConnectionState
import com.example.model.CustomPresetSlot
import com.example.model.SavedLocation
import com.example.system.InstalledMediaApp
import com.example.ui.components.GlossyCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.LocalGlossyPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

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
  onSelectProDsp: (Int) -> Unit,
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
  val normalizedBands = remember(eqBandsMb) { EqPresetsCatalog.normalizeTenBands(eqBandsMb) }
  val dialogScrollState = rememberScrollState()

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    GlossyCard(
      modifier = Modifier.fillMaxWidth(0.95f).windowInsetsPadding(WindowInsets.safeDrawing),
      cornerRadius = 24.dp,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(dialogScrollState)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        // Header row: Title + 10-Band DSP badge + Profile indicator
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              Icons.Rounded.GraphicEq,
              contentDescription = null,
              tint = palette.accentSecondary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
              text = strings.equalizerTitle,
              color = palette.textPrimary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 16.sp,
            )
            Spacer(Modifier.width(6.dp))
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(8.dp))
                  .background(palette.themeStep2.copy(alpha = 0.22f))
                  .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
              Text(
                text = strings.eqTenBandBadge,
                color = palette.themeStep2,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(9.dp))
                .background(
                  if (isCallAudioActive) palette.warning.copy(alpha = 0.22f)
                  else palette.accentPrimary.copy(alpha = 0.22f),
                )
                .padding(horizontal = 7.dp, vertical = 3.dp),
          ) {
            Text(
              text = if (isCallAudioActive) strings.danceBlockedCallNote else strings.activeProfileMedia,
              color = if (isCallAudioActive) palette.warning else palette.accentSecondary,
              fontSize = 9.5.sp,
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
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
          )
        }

        // 1. Standard Philips Presets (2 rows x 3 cols)
        Text(strings.philipsPresetsLabel, color = palette.textSecondary, fontSize = 10.sp)
        val presets = EqPresetsCatalog.philipsPresets
        for (row in 0 until 2) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            for (col in 0 until 3) {
              val idx = row * 3 + col
              val preset = presets[idx]
              val selected = eqPresetIndex == idx
              val blocked = isCallAudioActive && idx == EqPresetsCatalog.DANCE_PRESET_INDEX
              Box(
                modifier =
                  Modifier.weight(1f)
                    .height(27.dp)
                    .clip(RoundedCornerShape(9.dp))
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
                      shape = RoundedCornerShape(9.dp),
                    )
                    .clickable { onSelectPhilipsEq(idx) }
                    .padding(horizontal = 4.dp)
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
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // 2. Studio DSP Presets (Android Multi-Band curves, honest DSP labeling, 2 rows x 3 cols)
        Text(strings.proDspPresetsLabel, color = palette.textSecondary, fontSize = 10.sp)
        val proPresets = EqPresetsCatalog.proDspPresets
        for (row in 0 until 2) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            for (col in 0 until 3) {
              val idx = row * 3 + col
              val preset = proPresets[idx]
              val globalIdx = EqPresetsCatalog.PRO_DSP_OFFSET + idx
              val selected = eqPresetIndex == globalIdx
              val blocked = isCallAudioActive && EqPresetsCatalog.isHeavyBassPreset(globalIdx)
              Box(
                modifier =
                  Modifier.weight(1f)
                    .height(27.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                      when {
                        blocked -> palette.danger.copy(alpha = 0.16f)
                        selected -> palette.themeStep3
                        else -> palette.gaugeTrack
                      },
                    )
                    .border(
                      width = 1.dp,
                      color = if (selected) Color.White.copy(alpha = 0.55f) else palette.rimLight,
                      shape = RoundedCornerShape(9.dp),
                    )
                    .clickable { onSelectProDsp(idx) }
                    .padding(horizontal = 4.dp)
                    .testTag("eq_pro_dsp_$idx"),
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
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // 3. 6 User-Saveable & Renamable Custom Presets (2 rows x 3 cols)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.customSlotsLabel,
            color = palette.textSecondary,
            fontSize = 10.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(8.dp))
                .background(palette.accentPrimary.copy(alpha = 0.22f))
                .clickable {
                  val slot = customPresets.getOrNull(activeSlotIndex)
                  onSaveCurrentToSlot(activeSlotIndex, slot?.name ?: "Preset ${activeSlotIndex + 1}")
                }
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .testTag("eq_save_to_slot_button"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Rounded.BookmarkAdd,
                contentDescription = strings.saveToSlotBtn,
                tint = palette.accentSecondary,
                modifier = Modifier.size(12.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = strings.saveToSlotBtn,
                color = palette.accentSecondary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        for (row in 0 until 2) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            for (col in 0 until 3) {
              val idx = row * 3 + col
              val slot =
                customPresets.getOrElse(idx) {
                  CustomPresetSlot(idx, "Preset ${idx + 1}", List(EqPresetsCatalog.BAND_COUNT) { 0 })
                }
              val selected = eqPresetIndex == 6 + idx
              Row(
                modifier =
                  Modifier.weight(1f)
                    .height(27.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) palette.accentSecondary else palette.gaugeTrack)
                    .border(
                      width = 1.dp,
                      color = if (selected) Color.White.copy(alpha = 0.55f) else palette.rimLight,
                      shape = RoundedCornerShape(9.dp),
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
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Icon(
                  imageVector = Icons.Rounded.Edit,
                  contentDescription = strings.renameSlotTitle,
                  tint = if (selected) Color.White else palette.textSecondary,
                  modifier = Modifier.size(13.dp).clickable { renameSlotIndex = idx },
                )
              }
            }
          }
        }

        // 4. 10-Band Vertical Graphic Equalizer + Visible dB Scale (always LTR: 31Hz -> 16kHz)
        TenBandVerticalEqualizerDeck(
          bandsMb = normalizedBands,
          onSetBand = onSetEqBand,
        )

        // 5. Graduated Bass Boost (0 - 1000) with Long-Press Inline Numeric Input + OK
        GraduatedBassBoostControl(
          strings = strings,
          bassBoost = bassBoost,
          isCallAudioActive = isCallAudioActive,
          onInlineEditorOpened = {
            dialogScrollState.animateScrollTo(dialogScrollState.maxValue)
          },
          onSetBassBoost = onSetBassBoost,
        )

        // Bottom actions
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onResetEq,
            modifier = Modifier.height(40.dp).testTag("eq_dialog_reset_button"),
          ) { Text(strings.eqResetBtn, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
          TextButton(onClick = onDismiss, modifier = Modifier.height(40.dp)) {
            Text(strings.close, fontWeight = FontWeight.SemiBold)
          }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GraduatedBassBoostControl(
  strings: AppStrings,
  bassBoost: Int,
  isCallAudioActive: Boolean,
  onInlineEditorOpened: suspend () -> Unit,
  onSetBassBoost: (Int) -> Unit,
) {
  val palette = LocalGlossyPalette.current
  val haptics = LocalHapticFeedback.current
  val clampedProp = bassBoost.coerceIn(0, 1000)
  val currentAppliedState by rememberUpdatedState(clampedProp)

  var isDraggingSlider by remember { mutableStateOf(false) }
  var suppressSliderUntilRelease by remember { mutableStateOf(false) }
  var sliderDraft by remember { mutableFloatStateOf(clampedProp.toFloat()) }
  var isInlineEditorOpen by remember { mutableStateOf(false) }
  var draftInput by remember { mutableStateOf(TextFieldValue(text = clampedProp.toString())) }
  val focusRequester = remember { FocusRequester() }

  LaunchedEffect(clampedProp, isDraggingSlider) {
    if (!isDraggingSlider) {
      sliderDraft = clampedProp.toFloat()
    }
  }

  LaunchedEffect(isInlineEditorOpen) {
    if (isInlineEditorOpen) {
      onInlineEditorOpened()
      runCatching { focusRequester.requestFocus() }
    }
  }

  fun normalizeAsciiDigits(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
      val digit = Character.digit(ch, 10)
      if (digit in 0..9) {
        sb.append(('0'.code + digit).toChar())
      }
    }
    return sb.toString()
  }

  fun openInlineEditor(initialValue: Int = currentAppliedState) {
    if (isCallAudioActive) return
    val initialText = initialValue.coerceIn(0, 1000).toString()
    draftInput = TextFieldValue(text = initialText, selection = TextRange(0, initialText.length))
    isInlineEditorOpen = true
  }

  fun confirmInlineInput() {
    val parsed = normalizeAsciiDigits(draftInput.text).toIntOrNull()
    if (parsed != null) {
      val clamped = parsed.coerceIn(0, 1000)
      isDraggingSlider = false
      sliderDraft = clamped.toFloat()
      onSetBassBoost(clamped)
    }
    isInlineEditorOpen = false
  }

  val displayedValue = if (isCallAudioActive) 0 else clampedProp

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(palette.gaugeTrack)
        .border(1.dp, palette.rimLight, RoundedCornerShape(14.dp))
        .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    // Inline numeric input positioned directly ABOVE the last applied value when long-pressed
    if (isInlineEditorOpen) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = draftInput,
          onValueChange = { next ->
            val digitsOnly = normalizeAsciiDigits(next.text).take(4)
            draftInput =
              next.copy(
                text = digitsOnly,
                selection = TextRange(digitsOnly.length),
              )
          },
          singleLine = true,
          label = { Text("0 - 1000", fontSize = 10.sp) },
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Number,
              imeAction = ImeAction.Done,
            ),
          keyboardActions = KeyboardActions(onDone = { confirmInlineInput() }),
          modifier =
            Modifier.weight(1f)
              .focusRequester(focusRequester)
              .testTag("eq_bass_boost_input"),
        )
        Button(
          onClick = { confirmInlineInput() },
          enabled = !isCallAudioActive,
          colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
          modifier = Modifier.height(48.dp).testTag("eq_bass_boost_ok_button"),
        ) {
          Text(
            text = strings.okAction,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
          )
        }
        IconButton(
          onClick = { isInlineEditorOpen = false },
          modifier = Modifier.size(48.dp).testTag("eq_bass_boost_cancel_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = strings.close,
            tint = palette.textSecondary,
          )
        }
      }
    }

    // Long-pressable control surface (header + last applied value + graduated slider + scale marks)
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .pointerInput(isCallAudioActive) {
            if (isCallAudioActive) return@pointerInput
            val touchSlop = viewConfiguration.touchSlop
            val longPressMs = viewConfiguration.longPressTimeoutMillis
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
              val startPos = down.position
              val prePressValue = currentAppliedState
              val deadline = System.currentTimeMillis() + longPressMs
              var longPressed = false

              while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) {
                  longPressed = true
                  break
                }
                val event =
                  withTimeoutOrNull(remaining) {
                    awaitPointerEvent(pass = PointerEventPass.Initial)
                  }
                if (event == null) {
                  longPressed = true
                  break
                }
                if (event.changes.all { !it.pressed }) {
                  suppressSliderUntilRelease = false
                  isDraggingSlider = false
                  break
                }
                val movedTooFar =
                  event.changes.any { (it.position - startPos).getDistance() > touchSlop }
                if (movedTooFar) {
                  break
                }
              }

              if (longPressed) {
                suppressSliderUntilRelease = true
                isDraggingSlider = false
                if (currentAppliedState != prePressValue) {
                  onSetBassBoost(prePressValue)
                }
                sliderDraft = prePressValue.toFloat()
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                openInlineEditor(prePressValue)

                while (true) {
                  val releaseEvent = awaitPointerEvent(pass = PointerEventPass.Initial)
                  if (releaseEvent.changes.all { !it.pressed }) {
                    suppressSliderUntilRelease = false
                    isDraggingSlider = false
                    break
                  }
                }
              } else {
                // Wait for pointer lift/cancel to guarantee isDraggingSlider can never stay stuck true
                while (true) {
                  val tailEvent = awaitPointerEvent(pass = PointerEventPass.Final)
                  if (tailEvent.changes.all { !it.pressed }) {
                    isDraggingSlider = false
                    suppressSliderUntilRelease = false
                    break
                  }
                }
              }
            }
          },
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      // Label + Hold hint + Last applied value badge (directly below inline input)
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .combinedClickable(
              enabled = !isCallAudioActive,
              onClick = {},
              onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                openInlineEditor()
              },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = strings.bassBoostLabel,
            color = if (isCallAudioActive) palette.textSecondary else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!isCallAudioActive) {
            Text(
              text = strings.bassBoostHoldHint,
              color = palette.textSecondary,
              fontSize = 9.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .background(
                if (isCallAudioActive) palette.cardBottom
                else palette.accentPrimary.copy(alpha = 0.22f),
              )
              .border(
                1.dp,
                if (isCallAudioActive) palette.rimLight else palette.accentSecondary.copy(alpha = 0.55f),
                RoundedCornerShape(8.dp),
              )
              .padding(horizontal = 8.dp, vertical = 2.dp)
              .testTag("eq_bass_boost_value"),
        ) {
          Text(
            text = String.format(strings.bassBoostLastAppliedFmt, displayedValue),
            color = if (isCallAudioActive) palette.textSecondary else palette.accentSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
          )
        }
      }

      // Graduated 0-1000 Slider + Scale Ticks + Numeric Labels (LTR for consistent 0 -> 1000 axis)
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Slider(
            value = if (isCallAudioActive) 0f else sliderDraft.coerceIn(0f, 1000f),
            onValueChange = { raw ->
              if (!suppressSliderUntilRelease) {
                val next = raw.roundToInt().coerceIn(0, 1000)
                isDraggingSlider = true
                sliderDraft = next.toFloat()
                onSetBassBoost(next)
              }
            },
            onValueChangeFinished = {
              isDraggingSlider = false
            },
            valueRange = 0f..1000f,
            steps = 19,
            enabled = !isCallAudioActive,
            colors =
              SliderDefaults.colors(
                thumbColor = palette.accentSecondary,
                activeTrackColor = palette.accentPrimary,
                inactiveTrackColor = palette.rimLight.copy(alpha = 0.35f),
                activeTickColor = Color.White.copy(alpha = 0.78f),
                inactiveTickColor = palette.textSecondary.copy(alpha = 0.55f),
              ),
            modifier = Modifier.fillMaxWidth().height(34.dp).testTag("eq_bass_boost_slider"),
          )

          // Graduation tick ruler (20 intervals of 50; major ticks at 0, 250, 500, 750, 1000)
          Canvas(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(10.dp),
          ) {
            val steps = 20
            val w = size.width
            for (i in 0..steps) {
              val x = (i.toFloat() / steps.toFloat()) * w
              val isMajor = i % 5 == 0
              val tickTop = if (isMajor) 0f else 3.dp.toPx()
              val tickBottom = size.height
              drawLine(
                color =
                  if (isMajor) palette.accentSecondary.copy(alpha = 0.85f)
                  else palette.textSecondary.copy(alpha = 0.45f),
                start = Offset(x, tickTop),
                end = Offset(x, tickBottom),
                strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.9.dp.toPx(),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            listOf("0", "250", "500", "750", "1000").forEach { mark ->
              Text(
                text = mark,
                color = if (mark == "500") palette.accentSecondary else palette.textSecondary,
                fontSize = 8.5.sp,
                fontWeight =
                  if (mark == "0" || mark == "500" || mark == "1000") FontWeight.Bold
                  else FontWeight.Medium,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TenBandVerticalEqualizerDeck(
  bandsMb: List<Int>,
  onSetBand: (Int, Int) -> Unit,
) {
  val palette = LocalGlossyPalette.current
  val freqLabels = EqPresetsCatalog.BAND_SHORT_LABELS

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(palette.gaugeTrack)
          .border(1.dp, palette.rimLight, RoundedCornerShape(14.dp))
          .padding(horizontal = 6.dp, vertical = 7.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      // Top dB value labels row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "dB",
          color = palette.textSecondary,
          fontSize = 8.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.width(28.dp),
          textAlign = TextAlign.Center,
        )
        bandsMb.forEach { mb ->
          val dbText = formatDbCompact(mb)
          val valueColor =
            when {
              mb > 0 -> palette.accentSecondary
              mb < 0 -> palette.themeStep4
              else -> palette.textSecondary
            }
          Text(
            text = dbText,
            color = valueColor,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Main dB Scale + 10 Vertical Slider Tracks
      Row(
        modifier = Modifier.fillMaxWidth().height(114.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Vertical dB Scale (+12 / +6 / 0 / -6 / -12)
        Column(
          modifier = Modifier.width(28.dp).fillMaxHeight(),
          verticalArrangement = Arrangement.SpaceBetween,
          horizontalAlignment = Alignment.End,
        ) {
          listOf("+12", "+6", "0", "-6", "-12").forEach { mark ->
            Text(
              text = mark,
              color = if (mark == "0") palette.accentSecondary else palette.textSecondary,
              fontSize = 8.sp,
              fontWeight = if (mark == "0") FontWeight.Bold else FontWeight.Medium,
              maxLines = 1,
              modifier = Modifier.padding(end = 4.dp),
            )
          }
        }

        // Background reference gridlines + 10 interactive vertical faders
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val levels = floatArrayOf(0.06f, 0.28f, 0.50f, 0.72f, 0.94f)
            levels.forEachIndexed { idx, frac ->
              val y = h * frac
              val isZero = idx == 2
              drawLine(
                color =
                  if (isZero) palette.accentSecondary.copy(alpha = 0.45f)
                  else palette.rimLight.copy(alpha = 0.22f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (isZero) 1.3.dp.toPx() else 0.8.dp.toPx(),
              )
            }
          }

          Row(modifier = Modifier.fillMaxSize()) {
            bandsMb.forEachIndexed { index, levelMb ->
              val ratio = index / 9f
              val bandColor =
                when {
                  ratio < 0.34f -> lerp(palette.themeStep1, palette.themeStep2, ratio / 0.34f)
                  ratio < 0.67f -> lerp(palette.themeStep2, palette.themeStep3, (ratio - 0.34f) / 0.33f)
                  else -> lerp(palette.themeStep3, palette.themeStep4, (ratio - 0.67f) / 0.33f)
                }
              VerticalEqFader(
                levelMb = levelMb,
                accentColor = bandColor,
                onChangeMb = { onSetBand(index, it) },
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("eq_band_slider_$index"),
              )
            }
          }
        }
      }

      // Bottom Frequency labels row (31Hz -> 16kHz)
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Hz",
          color = palette.textSecondary,
          fontSize = 8.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.width(28.dp),
          textAlign = TextAlign.Center,
        )
        freqLabels.forEach { hzLabel ->
          Text(
            text = hzLabel,
            color = palette.textSecondary,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun VerticalEqFader(
  levelMb: Int,
  accentColor: Color,
  onChangeMb: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  var heightPx by remember { mutableIntStateOf(1) }

  fun updateFromY(y: Float) {
    val usablePad = heightPx * 0.06f
    val usableSpan = (heightPx - usablePad * 2f).coerceAtLeast(1f)
    val frac = ((y - usablePad) / usableSpan).coerceIn(0f, 1f)
    val mb = ((1f - frac * 2f) * 1200f).roundToInt().coerceIn(-1200, 1200)
    // Snap cleanly to 50 mB (0.5 dB) increments for crisp precision
    val snapped = ((mb / 50f).roundToInt() * 50).coerceIn(-1200, 1200)
    onChangeMb(snapped)
  }

  Box(
    modifier =
      modifier
        .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
        .pointerInput(Unit) {
          detectTapGestures { offset -> updateFromY(offset.y) }
        }
        .pointerInput(Unit) {
          detectVerticalDragGestures(
            onVerticalDrag = { change, _ ->
              change.consume()
              updateFromY(change.position.y)
            },
          )
        },
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val pad = size.height * 0.06f
      val span = (size.height - pad * 2f).coerceAtLeast(1f)
      val cx = size.width / 2f
      val midY = pad + span * 0.5f
      val fracFromTop = (1f - (levelMb.coerceIn(-1200, 1200) / 1200f)) * 0.5f
      val thumbY = pad + span * fracFromTop

      // Background rail
      val railW = 3.dp.toPx()
      drawRoundRect(
        color = palette.rimLight.copy(alpha = 0.28f),
        topLeft = Offset(cx - railW / 2f, pad),
        size = Size(railW, span),
        cornerRadius = CornerRadius(railW / 2f, railW / 2f),
      )

      // Active bidirectional gain bar from 0 dB center line
      val barTop = minOf(midY, thumbY)
      val barHeight = kotlin.math.abs(thumbY - midY).coerceAtLeast(2.dp.toPx())
      val barW = 5.dp.toPx()
      drawRoundRect(
        brush = Brush.verticalGradient(listOf(accentColor, palette.accentSecondary)),
        topLeft = Offset(cx - barW / 2f, barTop),
        size = Size(barW, barHeight),
        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
      )

      // Tactile glowing thumb knob
      val thumbW = 14.dp.toPx().coerceAtMost(size.width * 0.78f)
      val thumbH = 9.dp.toPx()
      drawRoundRect(
        color = Color.White,
        topLeft = Offset(cx - thumbW / 2f - 1.dp.toPx(), thumbY - thumbH / 2f - 1.dp.toPx()),
        size = Size(thumbW + 2.dp.toPx(), thumbH + 2.dp.toPx()),
        cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f),
      )
      drawRoundRect(
        color = accentColor,
        topLeft = Offset(cx - thumbW / 2f, thumbY - thumbH / 2f),
        size = Size(thumbW, thumbH),
        cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f),
      )
    }
  }
}

private fun formatDbCompact(mb: Int): String {
  if (mb == 0) return "0"
  return if (mb % 100 == 0) {
    val d = mb / 100
    if (d > 0) "+$d" else "$d"
  } else {
    String.format(Locale.US, "%+.1f", mb / 100f)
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
  installedMediaAppsCount: Int,
  onChooseMusicApp: () -> Unit,
  onChooseFiles: () -> Unit,
  onChooseFolder: () -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = strings.musicChooserTitle,
          color = palette.textPrimary,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 18.sp,
        )

        // Primary action 1: Pick single local audio file via SAF (OpenDocument)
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
              .padding(horizontal = 16.dp, vertical = 12.dp)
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
              modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings.pickAudioBtn,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = strings.filesBrowseHint,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // Primary action 2: Import entire audio folder via SAF (OpenDocumentTree) with auto-next queue
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(18.dp))
              .background(
                Brush.linearGradient(
                  listOf(palette.themeStep2, palette.themeStep3),
                ),
              )
              .border(1.2.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
              .clickable {
                onDismiss()
                onChooseFolder()
              }
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .testTag("music_chooser_folder_button"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.CreateNewFolder,
              contentDescription = strings.pickFolderBtn,
              tint = Color.White,
              modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings.pickFolderBtn,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = strings.folderBrowseHint,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // Dedicated action 3: All Installed Media Apps (full in-app launcher beyond restricted system chooser)
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(18.dp))
              .background(
                Brush.linearGradient(
                  listOf(
                    lerp(palette.cardTop, palette.themeStep1, 0.34f),
                    lerp(palette.cardBottom, palette.themeStep2, 0.24f),
                  ),
                ),
              )
              .border(1.2.dp, palette.accentSecondary.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
              .clickable {
                onDismiss()
                onChooseMusicApp()
              }
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .testTag("music_chooser_apps_button"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.LibraryMusic,
              contentDescription = strings.chooseAppBtn,
              tint = palette.accentSecondary,
              modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = strings.chooseAppBtn,
                  color = palette.textPrimary,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 15.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (installedMediaAppsCount > 0) {
                  Box(
                    modifier =
                      Modifier.clip(RoundedCornerShape(8.dp))
                        .background(palette.accentPrimary.copy(alpha = 0.24f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                  ) {
                    Text(
                      text = "$installedMediaAppsCount",
                      color = palette.accentSecondary,
                      fontSize = 10.5.sp,
                      fontWeight = FontWeight.ExtraBold,
                    )
                  }
                }
              }
              Spacer(Modifier.height(2.dp))
              Text(
                text = strings.allMediaAppsFallbackHint,
                color = palette.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text(strings.close) }
        }
      }
    }
  }
}

@Composable
fun AllMediaAppsDialog(
  strings: AppStrings,
  apps: List<InstalledMediaApp>,
  onRefresh: () -> Unit,
  onSelectApp: (InstalledMediaApp) -> Unit,
  onOpenSystemChooser: () -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = LocalGlossyPalette.current
  val context = LocalContext.current
  val pm = remember(context) { context.packageManager }

  LaunchedEffect(Unit) { onRefresh() }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    GlossyCard(
      modifier = Modifier.fillMaxWidth(0.92f).windowInsetsPadding(WindowInsets.safeDrawing),
      cornerRadius = 26.dp,
      testTagName = "all_media_apps_dialog",
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Rounded.Apps,
              contentDescription = strings.allMediaAppsTitle,
              tint = palette.accentSecondary,
              modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column {
              Text(
                text = strings.allMediaAppsTitle,
                color = palette.textPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = String.format(strings.allMediaAppsHint, apps.size),
                color = palette.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = onRefresh,
            modifier = Modifier.size(48.dp).testTag("all_media_apps_refresh"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = strings.hwRecheck,
              tint = palette.accentSecondary,
            )
          }
        }

        if (apps.isEmpty()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.gaugeTrack)
                .border(1.dp, palette.rimLight, RoundedCornerShape(16.dp))
                .padding(18.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = strings.allMediaAppsEmpty,
              color = palette.textSecondary,
              fontSize = 13.sp,
              textAlign = TextAlign.Center,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(apps, key = { it.packageName }) { app ->
              val iconBitmap =
                remember(app.packageName) {
                  runCatching { pm.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap() }
                    .getOrNull()
                }
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
                    .border(1.dp, palette.rimLight, RoundedCornerShape(16.dp))
                    .clickable {
                      onDismiss()
                      onSelectApp(app)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("media_app_item_${app.packageName}"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (iconBitmap != null) {
                  Image(
                    bitmap = iconBitmap,
                    contentDescription = app.label,
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)),
                  )
                } else {
                  Box(
                    modifier =
                      Modifier.size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accentPrimary.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.LibraryMusic,
                      contentDescription = app.label,
                      tint = palette.accentSecondary,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = app.label,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = app.packageName,
                    color = palette.textSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                  contentDescription = app.label,
                  tint = palette.accentSecondary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = {
              onDismiss()
              onOpenSystemChooser()
            },
            modifier = Modifier.height(48.dp).testTag("all_media_apps_system_chooser"),
          ) {
            Text(strings.systemChooserBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
            Text(strings.close)
          }
        }
      }
    }
  }
}

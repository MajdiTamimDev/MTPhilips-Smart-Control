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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.EqPresetsCatalog
import com.example.model.AncMode
import com.example.model.AudioDiagnostics
import com.example.model.BleConnectionState
import com.example.model.CallAudioRoute
import com.example.model.CustomPresetSlot
import com.example.model.SavedLocation
import com.example.model.TransportType
import com.example.model.UiSkin
import com.example.ui.components.AnimatedAudioVisualizer
import com.example.ui.components.GlossyBigButton
import com.example.ui.components.GlossyCard
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.LocalGlossyPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun CallsScreen(
  strings: AppStrings,
  connectionState: BleConnectionState,
  activeTransport: TransportType,
  deviceName: String,
  isMicMuted: Boolean,
  isCallAudioActive: Boolean,
  callAudioRoute: CallAudioRoute,
  volumePercent: Int,
  ancMode: AncMode,
  onReconnect: () -> Unit,
  onRenameEarbuds: (String) -> Unit,
  onDialNumber: (String) -> Unit,
  onOpenCallLog: () -> Unit,
  onOpenContacts: () -> Unit,
  onCycleAudioRoute: () -> Unit,
  onCall: () -> Unit,
  onToggleMute: () -> Unit,
  onEndCall: () -> Unit,
  onVolumeChange: (Int) -> Unit,
  onAncSelect: (AncMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val isConnected = connectionState == BleConnectionState.CONNECTED
  var showRenameDialog by remember { mutableStateOf(false) }
  var showDialpadDialog by remember { mutableStateOf(false) }
  var currentTime by remember { mutableStateOf(Date()) }

  LaunchedEffect(Unit) {
    while (true) {
      currentTime = Date()
      delay(1_000L)
    }
  }

  val locale = if (strings.isRtl) Locale("ar") else Locale.ENGLISH
  val timeText = remember(currentTime, locale) { SimpleDateFormat("HH:mm", locale).format(currentTime) }
  val dateText = remember(currentTime, locale) { SimpleDateFormat("EEE, d MMM", locale).format(currentTime) }

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Top Card: Device name, connection status, live time/date & Auto Call/Media EQ indicator (no battery UI)
    GlossyCard(
      modifier = Modifier.fillMaxWidth().weight(0.24f),
      onClick = onReconnect,
      testTagName = "ble_status_card",
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = deviceName,
                color = palette.textPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              IconButton(
                onClick = { showRenameDialog = true },
                modifier = Modifier.size(34.dp).testTag("rename_earbuds_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Edit,
                  contentDescription = strings.renameEarbuds,
                  tint = palette.accentSecondary,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              val connectedLabel =
                when (activeTransport) {
                  TransportType.SPP -> strings.statusConnectedSpp
                  TransportType.BLE -> strings.statusConnectedBle
                  TransportType.NONE -> strings.statusConnected
                }
              val (btIcon, btColor, btText) =
                when (connectionState) {
                  BleConnectionState.CONNECTED ->
                    Triple(Icons.Rounded.BluetoothConnected, palette.success, connectedLabel)
                  BleConnectionState.CONNECTING ->
                    Triple(Icons.Rounded.BluetoothSearching, palette.warning, strings.statusConnecting)
                  BleConnectionState.SCANNING ->
                    Triple(Icons.Rounded.BluetoothSearching, palette.accentSecondary, strings.statusScanning)
                  BleConnectionState.DISCONNECTED ->
                    Triple(Icons.Rounded.Bluetooth, palette.danger, strings.statusDisconnectedTap)
                }
              Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(btColor))
              Spacer(Modifier.width(6.dp))
              Icon(
                imageVector = btIcon,
                contentDescription = btText,
                tint = btColor,
                modifier = Modifier.size(14.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text = btText,
                color = btColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = timeText,
              color = palette.textPrimary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 24.sp,
              maxLines = 1,
            )
            Text(
              text = dateText,
              color = palette.textSecondary,
              fontWeight = FontWeight.Medium,
              fontSize = 11.sp,
              maxLines = 1,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(10.dp))
                .background(
                  if (isCallAudioActive) palette.warning.copy(alpha = 0.22f)
                  else palette.accentPrimary.copy(alpha = 0.18f),
                )
                .border(
                  width = 1.dp,
                  color =
                    if (isCallAudioActive) palette.warning.copy(alpha = 0.45f)
                    else palette.accentSecondary.copy(alpha = 0.35f),
                  shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Text(
              text = if (isCallAudioActive) strings.activeProfileCalls else strings.activeProfileMedia,
              color = if (isCallAudioActive) palette.warning else palette.accentSecondary,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          val routePillText =
            when (callAudioRoute) {
              CallAudioRoute.BLUETOOTH -> strings.routeBtShort
              CallAudioRoute.EARPIECE -> strings.routeEarShort
              CallAudioRoute.SPEAKER -> strings.routeSpeakerShort
            }
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(10.dp))
                .background(palette.gaugeTrack)
                .border(1.dp, palette.rimLight, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Text(
              text = "${strings.utilSpeakers}: $routePillText",
              color = palette.textSecondary,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // 2. Call Utility Strip: Keypad, Recent calls, Contacts, Speakers
    Row(
      modifier = Modifier.fillMaxWidth().weight(0.16f),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      CallUtilityButton(
        label = strings.utilKeypad,
        icon = Icons.Rounded.Dialpad,
        active = false,
        onClick = { showDialpadDialog = true },
        testTagName = "call_util_dialpad",
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
      CallUtilityButton(
        label = strings.utilRecentCalls,
        icon = Icons.Rounded.History,
        active = false,
        onClick = onOpenCallLog,
        testTagName = "call_util_call_log",
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
      CallUtilityButton(
        label = strings.utilContacts,
        icon = Icons.Rounded.Contacts,
        active = false,
        onClick = onOpenContacts,
        testTagName = "call_util_contacts",
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
      val (routeIcon, routeShort) =
        when (callAudioRoute) {
          CallAudioRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio to strings.utilSpeakers
          CallAudioRoute.EARPIECE -> Icons.Rounded.PhoneInTalk to strings.routeEarShort
          CallAudioRoute.SPEAKER -> Icons.Rounded.VolumeUp to strings.routeSpeakerShort
        }
      CallUtilityButton(
        label = routeShort,
        icon = routeIcon,
        active = callAudioRoute != CallAudioRoute.EARPIECE,
        onClick = onCycleAudioRoute,
        testTagName = "call_util_audio_route",
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
    }

    // 3. Three Main Call Controls (Call / Mute Mic / End Call)
    Row(
      modifier = Modifier.fillMaxWidth().weight(0.26f),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      GlossyBigButton(
        label = strings.callAction,
        icon = Icons.Rounded.Call,
        gradientTop = Color(0xFF10B981),
        gradientBottom = Color(0xFF047857),
        onClick = onCall,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        testTagName = "call_answer_button",
      )
      GlossyBigButton(
        label = if (isMicMuted) strings.unmuteMic else strings.muteMic,
        icon = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
        gradientTop = if (isMicMuted) Color(0xFFF59E0B) else palette.accentPrimary,
        gradientBottom = if (isMicMuted) Color(0xFFB45309) else palette.accentSecondary,
        onClick = onToggleMute,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        testTagName = "mic_mute_button",
      )
      GlossyBigButton(
        label = strings.endCall,
        icon = Icons.Rounded.CallEnd,
        gradientTop = Color(0xFFF43F5E),
        gradientBottom = Color(0xFFBE123C),
        onClick = onEndCall,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        testTagName = "call_end_button",
      )
    }

    // 4. Bottom Volume + Noise Control (Moved exclusively here from Media)
    GlossyCard(
      modifier = Modifier.fillMaxWidth().weight(0.34f),
      accentTint = if (volumePercent > 100) palette.warning else null,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = Icons.Rounded.VolumeUp,
                contentDescription = strings.volumeLabel,
                tint = if (volumePercent > 100) palette.warning else palette.accentSecondary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = strings.volumeLabel,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
              )
              if (volumePercent > 100) {
                Spacer(Modifier.width(6.dp))
                Text(
                  text = strings.loudnessBoostNote,
                  color = palette.warning,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Text(
              text = "$volumePercent%",
              color = if (volumePercent > 100) palette.warning else palette.accentSecondary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 15.sp,
            )
          }
          Slider(
            value = volumePercent.toFloat(),
            onValueChange = { onVolumeChange(it.toInt()) },
            valueRange = 0f..150f,
            colors =
              SliderDefaults.colors(
                thumbColor = if (volumePercent > 100) palette.warning else palette.accentSecondary,
                activeTrackColor = if (volumePercent > 100) palette.warning else palette.accentPrimary,
              ),
            modifier = Modifier.fillMaxWidth().height(30.dp).testTag("calls_volume_slider"),
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.ancLabel,
              color = palette.textSecondary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
            )
            if (!isConnected) {
              Text(
                text = strings.notConnectedWarning,
                color = palette.danger,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AncSegmentButton(
              label = strings.ancOn,
              selected = isConnected && ancMode == AncMode.ANC,
              enabled = isConnected,
              onClick = { onAncSelect(AncMode.ANC) },
              modifier = Modifier.weight(1f).fillMaxHeight().testTag("calls_anc_on"),
            )
            AncSegmentButton(
              label = strings.ancAmbient,
              selected = isConnected && ancMode == AncMode.TRANSPARENCY,
              enabled = isConnected,
              onClick = { onAncSelect(AncMode.TRANSPARENCY) },
              modifier = Modifier.weight(1f).fillMaxHeight().testTag("calls_anc_ambient"),
            )
            AncSegmentButton(
              label = strings.ancOff,
              selected = isConnected && ancMode == AncMode.OFF,
              enabled = isConnected,
              onClick = { onAncSelect(AncMode.OFF) },
              modifier = Modifier.weight(1f).fillMaxHeight().testTag("calls_anc_off"),
            )
          }
        }
      }
    }
  }

  if (showDialpadDialog) {
    DialpadDialog(
      strings = strings,
      onDialNumber = onDialNumber,
      onDismiss = { showDialpadDialog = false },
    )
  }

  if (showRenameDialog) {
    var draftName by remember(deviceName) { mutableStateOf(deviceName) }
    AlertDialog(
      onDismissRequest = { showRenameDialog = false },
      title = { Text(strings.renameEarbuds) },
      text = {
        OutlinedTextField(
          value = draftName,
          onValueChange = { draftName = it },
          singleLine = true,
          placeholder = { Text(strings.renameHint) },
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameEarbuds(draftName)
            showRenameDialog = false
          },
          modifier = Modifier.testTag("rename_save_button"),
        ) { Text(strings.save) }
      },
      dismissButton = {
        TextButton(onClick = { showRenameDialog = false }) { Text(strings.close) }
      },
    )
  }
}

@Composable
fun MediaScreen(
  strings: AppStrings,
  connectionState: BleConnectionState,
  volumePercent: Int,
  gameMode: Boolean,
  ringState: Boolean,
  leftTouchEnabled: Boolean,
  rightTouchEnabled: Boolean,
  eqPresetIndex: Int,
  eqBandsMb: List<Int>,
  bassBoost: Int,
  hearingBoostEnabled: Boolean,
  deEssEnabled: Boolean,
  spatialAudioEnabled: Boolean,
  customPresets: List<CustomPresetSlot>,
  isCallAudioActive: Boolean,
  localTrackTitle: String?,
  isLocalPlaying: Boolean,
  audioDiagnostics: AudioDiagnostics,
  savedLocation: SavedLocation?,
  onPrev: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  onOpenMusicApp: () -> Unit,
  onPickAudioFile: () -> Unit,
  onVolumeChange: (Int) -> Unit,
  onSelectPhilipsEq: (Int) -> Unit,
  onSelectCustomSlot: (Int) -> Unit,
  onSaveCurrentToSlot: (Int, String) -> Unit,
  onRenameCustomSlot: (Int, String) -> Unit,
  onSetEqBand: (Int, Int) -> Unit,
  onSetBassBoost: (Int) -> Unit,
  onResetEq: () -> Unit,
  onToggleHearingBoost: () -> Unit,
  onToggleDeEss: () -> Unit,
  onToggleSpatialAudio: () -> Unit,
  onToggleLeftTouch: (Boolean) -> Unit,
  onToggleRightTouch: (Boolean) -> Unit,
  onGameModeToggle: (Boolean) -> Unit,
  onRingOn: () -> Unit,
  onRingOff: () -> Unit,
  onSaveLocationNow: () -> Unit,
  onOpenMaps: (SavedLocation) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val isConnected = connectionState == BleConnectionState.CONNECTED
  var showEqDialog by remember { mutableStateOf(false) }
  var showFindDialog by remember { mutableStateOf(false) }

  val activePresetTitle =
    when {
      isCallAudioActive -> strings.danceBlockedCallNote
      eqPresetIndex in 0..5 -> {
        val p = EqPresetsCatalog.philipsPresets[eqPresetIndex]
        if (strings.isRtl) p.nameAr else p.nameEn
      }
      eqPresetIndex in 6..11 -> customPresets.getOrNull(eqPresetIndex - 6)?.name ?: "Preset"
      else -> "Custom"
    }

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Compact Spectral Visualizer + SAF Audio File Picker + Active Profile Badge
    Box(modifier = Modifier.fillMaxWidth().weight(0.16f)) {
      AnimatedAudioVisualizer(
        isActive = isConnected || isLocalPlaying,
        modifier = Modifier.fillMaxSize(),
      )
      Row(
        modifier =
          Modifier.align(Alignment.TopStart)
            .padding(6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.50f))
            .border(1.dp, palette.rimLight.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .clickable { onPickAudioFile() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("media_pick_files_button"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.FolderOpen,
          contentDescription = strings.pickAudioBtn,
          tint = palette.accentSecondary,
          modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
          text = localTrackTitle ?: strings.pickAudioBtn,
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.width(110.dp),
        )
      }
      Box(
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.50f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
      ) {
        Text(
          text = if (isCallAudioActive) strings.activeProfileCalls else strings.activeProfileMedia,
          color = if (isCallAudioActive) palette.warning else palette.accentSecondary,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // 2. Playback Row (Prev / Play-Pause / Next / Music App) + Volume Slider (0-150%)
    GlossyCard(
      modifier = Modifier.fillMaxWidth().weight(0.32f),
      accentTint = if (volumePercent > 100) palette.warning else null,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().weight(1f),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GlossyBigButton(
            label = strings.prevTrack,
            icon = Icons.Rounded.SkipPrevious,
            gradientTop = palette.cardTop,
            gradientBottom = palette.cardBottom,
            contentColor = palette.textPrimary,
            onClick = onPrev,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            testTagName = "media_prev_button",
          )
          GlossyBigButton(
            label = strings.playPause,
            icon = if (isLocalPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            gradientTop = palette.accentPrimary,
            gradientBottom = palette.accentSecondary,
            onClick = onPlayPause,
            modifier = Modifier.weight(1.15f).fillMaxHeight(),
            testTagName = "media_play_pause_button",
          )
          GlossyBigButton(
            label = strings.nextTrack,
            icon = Icons.Rounded.SkipNext,
            gradientTop = palette.cardTop,
            gradientBottom = palette.cardBottom,
            contentColor = palette.textPrimary,
            onClick = onNext,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            testTagName = "media_next_button",
          )
          GlossyBigButton(
            label = strings.openMusicApp,
            icon = Icons.Rounded.LibraryMusic,
            gradientTop = palette.cardTop,
            gradientBottom = palette.cardBottom,
            contentColor = palette.accentSecondary,
            onClick = onOpenMusicApp,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            testTagName = "open_music_app_button",
          )
        }

        Spacer(Modifier.height(4.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Rounded.VolumeUp,
              contentDescription = strings.volumeLabel,
              tint = if (volumePercent > 100) palette.warning else palette.accentSecondary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = strings.volumeLabel,
              color = palette.textPrimary,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            )
            if (volumePercent > 100) {
              Spacer(Modifier.width(6.dp))
              Text(
                text = strings.loudnessBoostNote,
                color = palette.warning,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Text(
            text = "$volumePercent%",
            color = if (volumePercent > 100) palette.warning else palette.accentSecondary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
          )
        }
        Slider(
          value = volumePercent.toFloat(),
          onValueChange = { onVolumeChange(it.toInt()) },
          valueRange = 0f..150f,
          colors =
            SliderDefaults.colors(
              thumbColor = if (volumePercent > 100) palette.warning else palette.accentSecondary,
              activeTrackColor = if (volumePercent > 100) palette.warning else palette.accentPrimary,
            ),
          modifier = Modifier.fillMaxWidth().height(28.dp).testTag("media_volume_slider"),
        )
      }
    }

    // 3. Equalizer (EQ + Reset + Active Preset) & Audio Enhancements (Hearing Boost, De-Ess, Spatial)
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.29f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = strings.equalizerTitle,
              color = palette.textPrimary,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
            )
            Text(
              text = activePresetTitle,
              color = if (isCallAudioActive) palette.warning else palette.accentSecondary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier.height(48.dp)
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(14.dp))
                  .background(palette.gaugeTrack)
                  .border(1.dp, palette.rimLight, RoundedCornerShape(14.dp))
                  .clickable { onResetEq() }
                  .padding(horizontal = 10.dp)
                  .testTag("media_eq_reset_button"),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  Icons.Rounded.RestartAlt,
                  contentDescription = strings.eqResetBtn,
                  tint = palette.textPrimary,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                  strings.eqResetBtn,
                  color = palette.textPrimary,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                )
              }
            }

            Box(
              modifier =
                Modifier.height(48.dp)
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(14.dp))
                  .background(palette.spectralBrush)
                  .clickable { showEqDialog = true }
                  .padding(horizontal = 14.dp)
                  .testTag("media_open_eq_button"),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  Icons.Rounded.Equalizer,
                  contentDescription = strings.eqOpenBtn,
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  strings.eqOpenBtn,
                  color = Color.White,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 13.sp,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().height(48.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MediaToggleChip(
            label = strings.hearingBoostLabel,
            icon = Icons.Rounded.Hearing,
            active = hearingBoostEnabled,
            onClick = onToggleHearingBoost,
            testTagName = "media_hearing_boost_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.deEssLabel,
            icon = Icons.Rounded.GraphicEq,
            active = deEssEnabled,
            onClick = onToggleDeEss,
            testTagName = "media_de_ess_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.spatialAudioLabel,
            icon = Icons.Rounded.SpatialAudio,
            active = spatialAudioEnabled && !isCallAudioActive,
            onClick = onToggleSpatialAudio,
            testTagName = "media_spatial_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }
      }
    }

    // 4. Merged Quick Controls (L Touch, R Touch, Game Mode, Find Buds) - NO ANC on Media
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.23f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.touchSectionTitle,
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
          if (!isConnected) {
            Text(
              text = strings.notConnectedWarning,
              color = palette.danger,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          MediaToggleChip(
            label = strings.leftTouchShort,
            icon = Icons.Rounded.TouchApp,
            active = leftTouchEnabled,
            onClick = { onToggleLeftTouch(!leftTouchEnabled) },
            testTagName = "media_left_touch_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.rightTouchShort,
            icon = Icons.Rounded.TouchApp,
            active = rightTouchEnabled,
            onClick = { onToggleRightTouch(!rightTouchEnabled) },
            testTagName = "media_right_touch_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.gameMode,
            icon = Icons.Rounded.SportsEsports,
            active = isConnected && gameMode,
            onClick = { onGameModeToggle(!gameMode) },
            testTagName = "media_game_mode_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.findEarbudsLabel,
            icon = Icons.Rounded.LocationSearching,
            active = isConnected && ringState,
            onClick = { showFindDialog = true },
            testTagName = "media_find_buds_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }
      }
    }
  }

  if (showEqDialog) {
    EqualizerDialog(
      strings = strings,
      eqPresetIndex = eqPresetIndex,
      eqBandsMb = eqBandsMb,
      bassBoost = bassBoost,
      customPresets = customPresets,
      isCallAudioActive = isCallAudioActive,
      audioDiagnostics = audioDiagnostics,
      onSelectPhilipsEq = onSelectPhilipsEq,
      onSelectCustomSlot = onSelectCustomSlot,
      onSaveCurrentToSlot = onSaveCurrentToSlot,
      onRenameCustomSlot = onRenameCustomSlot,
      onSetEqBand = onSetEqBand,
      onSetBassBoost = onSetBassBoost,
      onResetEq = onResetEq,
      onDismiss = { showEqDialog = false },
    )
  }

  if (showFindDialog) {
    FindEarbudsDialog(
      strings = strings,
      connectionState = connectionState,
      savedLocation = savedLocation,
      onRingOn = onRingOn,
      onRingOff = onRingOff,
      onSaveLocationNow = onSaveLocationNow,
      onOpenMaps = onOpenMaps,
      onDismiss = { showFindDialog = false },
    )
  }
}

@Composable
private fun CallUtilityButton(
  label: String,
  icon: ImageVector,
  active: Boolean,
  onClick: () -> Unit,
  testTagName: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val isClassic = palette.uiSkin == UiSkin.CURRENT_APP
  val shape = RoundedCornerShape(if (isClassic) 14.dp else 16.dp)
  Column(
    modifier =
      modifier
        .testTag(testTagName)
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(
          if (active) palette.spectralBrush
          else Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)),
        )
        .border(1.dp, if (active) Color.White.copy(alpha = 0.5f) else palette.rimLight, shape)
        .clickable(onClick = onClick)
        .padding(horizontal = 4.dp, vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (active) Color.White else palette.accentSecondary,
      modifier = Modifier.size(20.dp),
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = label,
      color = if (active) Color.White else palette.textPrimary,
      fontSize = 10.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun MediaToggleChip(
  label: String,
  icon: ImageVector,
  active: Boolean,
  onClick: () -> Unit,
  testTagName: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val shape = RoundedCornerShape(12.dp)
  Row(
    modifier =
      modifier
        .testTag(testTagName)
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(
          if (active) palette.spectralBrush
          else Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)),
        )
        .border(1.dp, if (active) Color.White.copy(alpha = 0.5f) else palette.rimLight, shape)
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (active) Color.White else palette.accentSecondary,
      modifier = Modifier.size(15.dp),
    )
    Spacer(Modifier.width(4.dp))
    Text(
      text = label,
      color = if (active) Color.White else palette.textPrimary,
      fontSize = 10.5.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun AncSegmentButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val palette = LocalGlossyPalette.current
  val shape = RoundedCornerShape(14.dp)
  val isSelected = selected && enabled
  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(
          if (isSelected) {
            palette.spectralBrush
          } else {
            Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom))
          },
        )
        .border(
          width = 1.dp,
          color = if (isSelected) Color.White.copy(alpha = 0.5f) else palette.rimLight,
          shape = shape,
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color =
        when {
          isSelected -> Color.White
          enabled -> palette.textPrimary
          else -> palette.textSecondary
        },
      fontWeight = FontWeight.Bold,
      fontSize = 12.5.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

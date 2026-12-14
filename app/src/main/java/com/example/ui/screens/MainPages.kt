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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.ui.graphics.lerp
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
import com.example.model.PlaybackVisualState
import com.example.model.SavedLocation
import com.example.model.TransportType
import com.example.model.UiSkin
import com.example.system.InstalledMediaApp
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
    // 1. Top Card: Device name, connection status, live time/date & Auto Call/Media EQ indicator (zero battery UI)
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

    // 2. Call Utility Strip: Keypad, Recent calls, Contacts, Speakers — each with distinct theme-derived color
    Row(
      modifier = Modifier.fillMaxWidth().weight(0.16f),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      CallUtilityButton(
        label = strings.utilKeypad,
        icon = Icons.Rounded.Dialpad,
        accentColor = palette.themeStep1,
        active = false,
        onClick = { showDialpadDialog = true },
        testTagName = "call_util_dialpad",
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
      CallUtilityButton(
        label = strings.utilRecentCalls,
        icon = Icons.Rounded.History,
        accentColor = palette.themeStep2,
        active = false,
        onClick = onOpenCallLog,
        testTagName = "call_util_call_log",
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
      CallUtilityButton(
        label = strings.utilContacts,
        icon = Icons.Rounded.Contacts,
        accentColor = palette.themeStep3,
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
        accentColor = palette.themeStep4,
        active = callAudioRoute != CallAudioRoute.EARPIECE,
        onClick = onCycleAudioRoute,
        testTagName = "call_util_audio_route",
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
    }

    // 3. Three Main Call Controls (Call / Mute Mic / End Call)
    Row(
      modifier = Modifier.fillMaxWidth().weight(0.24f),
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

    // 4. Bottom Volume + Larger Well-Proportioned Noise Control Buttons (ANC, Ambient, Off)
    GlossyCard(
      modifier = Modifier.fillMaxWidth().weight(0.36f),
      accentTint = if (volumePercent > 100) palette.warning else null,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
            modifier = Modifier.fillMaxWidth().height(28.dp).testTag("calls_volume_slider"),
          )
        }

        Column(
          modifier = Modifier.fillMaxWidth().weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.ancLabel,
              color = palette.textSecondary,
              fontSize = 12.sp,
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
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AncSegmentButton(
              label = strings.ancOn,
              accentColor = palette.themeStep1,
              selected = isConnected && ancMode == AncMode.ANC,
              enabled = isConnected,
              onClick = { onAncSelect(AncMode.ANC) },
              modifier = Modifier.weight(1f).fillMaxHeight().testTag("calls_anc_on"),
            )
            AncSegmentButton(
              label = strings.ancAmbient,
              accentColor = palette.themeStep2,
              selected = isConnected && ancMode == AncMode.TRANSPARENCY,
              enabled = isConnected,
              onClick = { onAncSelect(AncMode.TRANSPARENCY) },
              modifier = Modifier.weight(1f).fillMaxHeight().testTag("calls_anc_ambient"),
            )
            AncSegmentButton(
              label = strings.ancOff,
              accentColor = palette.themeStep3,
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
  playbackState: PlaybackVisualState,
  installedMediaApps: List<InstalledMediaApp>,
  audioDiagnostics: AudioDiagnostics,
  savedLocation: SavedLocation?,
  onPrev: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  onOpenMusicChooser: () -> Unit,
  onRefreshMediaApps: () -> Unit,
  onSelectMediaApp: (InstalledMediaApp) -> Unit,
  onPickAudioFile: () -> Unit,
  onPickAudioFolder: () -> Unit,
  onVolumeChange: (Int) -> Unit,
  onSelectPhilipsEq: (Int) -> Unit,
  onSelectProDsp: (Int) -> Unit,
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
  val isTransportPlaying = playbackState == PlaybackVisualState.PLAYING
  var showEqDialog by remember { mutableStateOf(false) }
  var showFindDialog by remember { mutableStateOf(false) }
  var showMusicSourceDialog by remember { mutableStateOf(false) }
  var showAllMediaAppsDialog by remember { mutableStateOf(false) }

  val proDspRange =
    EqPresetsCatalog.PRO_DSP_OFFSET until
      (EqPresetsCatalog.PRO_DSP_OFFSET + EqPresetsCatalog.proDspPresets.size)
  val activePresetTitle =
    when {
      isCallAudioActive -> strings.danceBlockedCallNote
      eqPresetIndex in 0..5 -> {
        val p = EqPresetsCatalog.philipsPresets[eqPresetIndex]
        if (strings.isRtl) p.nameAr else p.nameEn
      }
      eqPresetIndex in 6..11 -> customPresets.getOrNull(eqPresetIndex - 6)?.name ?: "Preset"
      eqPresetIndex in proDspRange -> {
        val p = EqPresetsCatalog.proDspPresets[eqPresetIndex - EqPresetsCatalog.PRO_DSP_OFFSET]
        if (strings.isRtl) p.nameAr else p.nameEn
      }
      else -> "Custom"
    }

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Clean Active Profile Header ABOVE the waveform card (outside waveform)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.clip(RoundedCornerShape(10.dp))
            .background(
              if (isCallAudioActive) palette.warning.copy(alpha = 0.20f)
              else palette.accentPrimary.copy(alpha = 0.18f),
            )
            .border(
              width = 1.dp,
              color =
                if (isCallAudioActive) palette.warning.copy(alpha = 0.50f)
                else palette.accentSecondary.copy(alpha = 0.45f),
              shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("media_profile_header_pill"),
      ) {
        Text(
          text = if (isCallAudioActive) strings.activeProfileCalls else strings.activeProfileMedia,
          color = if (isCallAudioActive) palette.warning else palette.accentSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (!localTrackTitle.isNullOrBlank()) {
        Row(
          modifier =
            Modifier.padding(start = 8.dp)
              .weight(1f, fill = false)
              .clip(RoundedCornerShape(10.dp))
              .background(palette.gaugeTrack)
              .border(1.dp, palette.rimLight, RoundedCornerShape(10.dp))
              .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = palette.themeStep3,
            modifier = Modifier.size(13.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = localTrackTitle,
            color = palette.textPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    // 2. Clean Interactive Dual-Tone Spectral Waveform (zero buttons or badges inside)
    AnimatedAudioVisualizer(
      isActive = isConnected || isTransportPlaying,
      onClick = onPlayPause,
      modifier = Modifier.fillMaxWidth().weight(0.15f),
    )

    // 3. Playback Row (Prev / Play-Pause / Next / Music) + Compact Volume Slider (0-150%)
    GlossyCard(
      modifier = Modifier.fillMaxWidth().weight(0.33f),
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
          val hasLocalTrack = !localTrackTitle.isNullOrBlank()
          GlossyBigButton(
            label = strings.prevTrack,
            icon = Icons.Rounded.SkipPrevious,
            gradientTop = lerp(palette.cardTop, palette.themeStep1, 0.34f),
            gradientBottom = lerp(palette.cardBottom, palette.themeStep1, 0.18f),
            contentColor = palette.textPrimary,
            iconTint = palette.themeStep1,
            onClick = onPrev,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            testTagName = "media_prev_button",
          )
          val playButtonLabel =
            when (playbackState) {
              PlaybackVisualState.IDLE -> strings.playPause
              PlaybackVisualState.PLAYING -> strings.playPause
              PlaybackVisualState.PAUSED -> strings.stopPauseAction
            }
          val playButtonIcon =
            when (playbackState) {
              PlaybackVisualState.IDLE -> Icons.Rounded.PlayArrow
              PlaybackVisualState.PLAYING -> Icons.Rounded.PlayArrow
              PlaybackVisualState.PAUSED -> Icons.Rounded.Stop
            }
          val (playTopColor, playBottomColor) =
            when (playbackState) {
              // Before playback / idle: strict Light Blue Play button
              PlaybackVisualState.IDLE -> Color(0xFF38BDF8) to Color(0xFF0284C7)
              // Actively playing: strict Green Play button
              PlaybackVisualState.PLAYING -> Color(0xFF22C55E) to Color(0xFF15803D)
              // Stopped / paused by user: strict Red Stop square button
              PlaybackVisualState.PAUSED -> Color(0xFFEF4444) to Color(0xFFB91C1C)
            }
          GlossyBigButton(
            label = playButtonLabel,
            icon = playButtonIcon,
            gradientTop = playTopColor,
            gradientBottom = playBottomColor,
            contentColor = Color.White,
            iconTint = Color.White,
            active = playbackState != PlaybackVisualState.IDLE,
            onClick = onPlayPause,
            modifier = Modifier.weight(1.15f).fillMaxHeight(),
            testTagName = "media_play_pause_button",
          )
          GlossyBigButton(
            label = strings.nextTrack,
            icon = Icons.Rounded.SkipNext,
            gradientTop = lerp(palette.cardTop, palette.themeStep2, 0.34f),
            gradientBottom = lerp(palette.cardBottom, palette.themeStep2, 0.18f),
            contentColor = palette.textPrimary,
            iconTint = palette.themeStep2,
            onClick = onNext,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            testTagName = "media_next_button",
          )
          GlossyBigButton(
            label = strings.openMusicApp,
            icon = Icons.Rounded.LibraryMusic,
            gradientTop =
              if (hasLocalTrack) palette.themeStep3
              else lerp(palette.cardTop, palette.themeStep3, 0.36f),
            gradientBottom =
              if (hasLocalTrack) lerp(palette.themeStep3, palette.themeStep4, 0.45f)
              else lerp(palette.cardBottom, palette.themeStep4, 0.20f),
            contentColor = if (hasLocalTrack) Color.White else palette.textPrimary,
            iconTint = if (hasLocalTrack) Color.White else palette.themeStep3,
            active = hasLocalTrack,
            onClick = { showMusicSourceDialog = true },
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
          modifier = Modifier.fillMaxWidth().height(26.dp).testTag("media_volume_slider"),
        )
      }
    }

    // 4. Equalizer (Larger EQ button, NO external Reset button) & Audio Enhancements
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.30f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().weight(1f),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalArrangement = Arrangement.Center,
          ) {
            Text(
              text = strings.equalizerTitle,
              color = palette.textPrimary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 15.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = activePresetTitle,
              color = if (isCallAudioActive) palette.warning else palette.accentSecondary,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Box(
            modifier =
              Modifier.height(54.dp)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.spectralBrush)
                .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .clickable { showEqDialog = true }
                .padding(horizontal = 24.dp)
                .testTag("media_open_eq_button"),
            contentAlignment = Alignment.Center,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Rounded.Equalizer,
                contentDescription = strings.eqOpenBtn,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                strings.eqOpenBtn,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
              )
            }
          }
        }

        Spacer(Modifier.height(8.dp))

        Row(
          modifier = Modifier.fillMaxWidth().height(50.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MediaToggleChip(
            label = strings.hearingBoostLabel,
            icon = Icons.Rounded.Hearing,
            accentColor = palette.themeStep1,
            active = hearingBoostEnabled,
            onClick = onToggleHearingBoost,
            testTagName = "media_hearing_boost_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.deEssLabel,
            icon = Icons.Rounded.GraphicEq,
            accentColor = palette.themeStep2,
            active = deEssEnabled,
            onClick = onToggleDeEss,
            testTagName = "media_de_ess_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.spatialAudioLabel,
            icon = Icons.Rounded.SpatialAudio,
            accentColor = palette.themeStep3,
            active = spatialAudioEnabled && !isCallAudioActive,
            onClick = onToggleSpatialAudio,
            testTagName = "media_spatial_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }
      }
    }

    // 5. Merged Quick Controls (L Touch, R Touch, Game Mode, Find Buds) - NO ANC on Media
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.22f)) {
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
            accentColor = palette.themeStep1,
            active = leftTouchEnabled,
            onClick = { onToggleLeftTouch(!leftTouchEnabled) },
            testTagName = "media_left_touch_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.rightTouchShort,
            icon = Icons.Rounded.TouchApp,
            accentColor = palette.themeStep2,
            active = rightTouchEnabled,
            onClick = { onToggleRightTouch(!rightTouchEnabled) },
            testTagName = "media_right_touch_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.gameMode,
            icon = Icons.Rounded.SportsEsports,
            accentColor = palette.themeStep3,
            active = isConnected && gameMode,
            onClick = { onGameModeToggle(!gameMode) },
            testTagName = "media_game_mode_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
          MediaToggleChip(
            label = strings.findEarbudsLabel,
            icon = Icons.Rounded.LocationSearching,
            accentColor = palette.themeStep4,
            active = isConnected && ringState,
            onClick = { showFindDialog = true },
            testTagName = "media_find_buds_chip",
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }
      }
    }
  }

  if (showMusicSourceDialog) {
    MusicSourceDialog(
      strings = strings,
      installedMediaAppsCount = installedMediaApps.size,
      onChooseMusicApp = { showAllMediaAppsDialog = true },
      onChooseFiles = onPickAudioFile,
      onChooseFolder = onPickAudioFolder,
      onDismiss = { showMusicSourceDialog = false },
    )
  }

  if (showAllMediaAppsDialog) {
    AllMediaAppsDialog(
      strings = strings,
      apps = installedMediaApps,
      onRefresh = onRefreshMediaApps,
      onSelectApp = onSelectMediaApp,
      onOpenSystemChooser = onOpenMusicChooser,
      onDismiss = { showAllMediaAppsDialog = false },
    )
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
      onSelectProDsp = onSelectProDsp,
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
  accentColor: Color,
  active: Boolean,
  onClick: () -> Unit,
  testTagName: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val isClassic = palette.uiSkin == UiSkin.CURRENT_APP
  val shape = RoundedCornerShape(if (isClassic) 14.dp else 16.dp)
  val bgBrush =
    if (active) {
      Brush.verticalGradient(listOf(accentColor, lerp(accentColor, palette.accentSecondary, 0.35f)))
    } else {
      Brush.verticalGradient(
        listOf(
          lerp(palette.cardTop, accentColor, if (isClassic) 0.24f else 0.34f),
          lerp(palette.cardBottom, accentColor, if (isClassic) 0.14f else 0.20f),
        ),
      )
    }

  Column(
    modifier =
      modifier
        .testTag(testTagName)
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(bgBrush)
        .border(
          width = 1.dp,
          color = if (active) Color.White.copy(alpha = 0.65f) else accentColor.copy(alpha = 0.55f),
          shape = shape,
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 4.dp, vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (active) Color.White else accentColor,
      modifier = Modifier.size(20.dp),
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = label,
      color = if (active) Color.White else palette.textPrimary,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun MediaToggleChip(
  label: String,
  icon: ImageVector,
  accentColor: Color,
  active: Boolean,
  onClick: () -> Unit,
  testTagName: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val shape = RoundedCornerShape(12.dp)
  val bgBrush =
    if (active) {
      Brush.linearGradient(listOf(accentColor, lerp(accentColor, palette.accentSecondary, 0.45f)))
    } else {
      Brush.verticalGradient(
        listOf(
          lerp(palette.gaugeTrack, accentColor, 0.09f),
          lerp(palette.cardBottom, accentColor, 0.04f),
        ),
      )
    }

  Row(
    modifier =
      modifier
        .testTag(testTagName)
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(bgBrush)
        .border(
          width = if (active) 1.4.dp else 1.dp,
          color = if (active) Color.White.copy(alpha = 0.72f) else accentColor.copy(alpha = 0.28f),
          shape = shape,
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (active) Color.White else accentColor.copy(alpha = 0.85f),
      modifier = Modifier.size(15.dp),
    )
    Spacer(Modifier.width(4.dp))
    Text(
      text = label,
      color = if (active) Color.White else palette.textSecondary,
      fontSize = 10.5.sp,
      fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun AncSegmentButton(
  label: String,
  accentColor: Color,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val palette = LocalGlossyPalette.current
  val shape = RoundedCornerShape(16.dp)
  val isSelected = selected && enabled
  val bgBrush =
    if (isSelected) {
      Brush.linearGradient(listOf(accentColor, lerp(accentColor, palette.accentSecondary, 0.45f)))
    } else {
      Brush.verticalGradient(
        listOf(
          lerp(palette.cardTop, accentColor, 0.16f),
          lerp(palette.cardBottom, accentColor, 0.08f),
        ),
      )
    }

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(bgBrush)
        .border(
          width = if (isSelected) 1.4.dp else 1.dp,
          color = if (isSelected) Color.White.copy(alpha = 0.6f) else accentColor.copy(alpha = 0.38f),
          shape = shape,
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 8.dp),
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
      fontWeight = FontWeight.ExtraBold,
      fontSize = 14.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

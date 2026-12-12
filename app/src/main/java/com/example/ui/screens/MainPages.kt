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
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AncMode
import com.example.model.BatteryState
import com.example.model.BleConnectionState
import com.example.model.TransportType
import com.example.ui.components.AnimatedAudioVisualizer
import com.example.ui.components.CarDialGauge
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
  battery: BatteryState,
  connectionState: BleConnectionState,
  activeTransport: TransportType,
  deviceName: String,
  isMicMuted: Boolean,
  onReconnect: () -> Unit,
  onRenameEarbuds: (String) -> Unit,
  onCall: () -> Unit,
  onToggleMute: () -> Unit,
  onEndCall: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  var showRenameDialog by remember { mutableStateOf(false) }
  var currentTime by remember { mutableStateOf(Date()) }

  LaunchedEffect(Unit) {
    while (true) {
      currentTime = Date()
      delay(1_000L)
    }
  }

  val locale = if (strings.isRtl) Locale("ar") else Locale.ENGLISH
  val timeText = remember(currentTime, locale) { SimpleDateFormat("HH:mm", locale).format(currentTime) }
  val dateText =
    remember(currentTime, locale) { SimpleDateFormat("EEE, d MMM", locale).format(currentTime) }

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // 1. Three Car-style Dial Gauges
    Row(
      modifier = Modifier.fillMaxWidth().weight(0.32f),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      CarDialGauge(
        label = strings.leftBud,
        percent = battery.leftPercent,
        isCharging = battery.leftCharging,
        modifier = Modifier.weight(1f).fillMaxHeight().testTag("gauge_left"),
      )
      CarDialGauge(
        label = strings.caseLabel,
        percent = battery.casePercent,
        isCharging = battery.caseCharging,
        modifier = Modifier.weight(1f).fillMaxHeight().testTag("gauge_case"),
      )
      CarDialGauge(
        label = strings.rightBud,
        percent = battery.rightPercent,
        isCharging = battery.rightCharging,
        modifier = Modifier.weight(1f).fillMaxHeight().testTag("gauge_right"),
      )
    }

    // 2. Earbud Info + Transport Status + Live Clock
    GlossyCard(
      modifier = Modifier.fillMaxWidth().weight(0.18f),
      onClick = onReconnect,
      testTagName = "ble_status_card",
    ) {
      Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = deviceName,
              color = palette.textPrimary,
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(
              onClick = { showRenameDialog = true },
              modifier = Modifier.size(32.dp).testTag("rename_earbuds_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = strings.renameEarbuds,
                tint = palette.accentSecondary,
                modifier = Modifier.size(16.dp),
              )
            }
          }
          Spacer(Modifier.height(2.dp))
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
            Box(
              modifier =
                Modifier.size(8.dp).clip(CircleShape).background(btColor),
            )
            Spacer(Modifier.width(6.dp))
            Icon(
              imageVector = btIcon,
              contentDescription = btText,
              tint = btColor,
              modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = btText,
              color = btColor,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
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
    }

    // 3. Three Very Large Call Control Buttons filling remaining space
    Column(
      modifier = Modifier.fillMaxWidth().weight(0.50f),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      GlossyBigButton(
        label = strings.callAction,
        icon = Icons.Rounded.Call,
        gradientTop = Color(0xFF10B981),
        gradientBottom = Color(0xFF047857),
        onClick = onCall,
        modifier = Modifier.fillMaxWidth().weight(1f),
        testTagName = "call_answer_button",
        horizontalLayout = true,
      )

      GlossyBigButton(
        label = if (isMicMuted) strings.unmuteMic else strings.muteMic,
        icon = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
        gradientTop = if (isMicMuted) Color(0xFFF59E0B) else palette.accentSecondary,
        gradientBottom = if (isMicMuted) Color(0xFFB45309) else palette.accentPrimary,
        onClick = onToggleMute,
        modifier = Modifier.fillMaxWidth().weight(1f),
        testTagName = "mic_mute_button",
        horizontalLayout = true,
      )

      GlossyBigButton(
        label = strings.endCall,
        icon = Icons.Rounded.CallEnd,
        gradientTop = Color(0xFFF43F5E),
        gradientBottom = Color(0xFFBE123C),
        onClick = onEndCall,
        modifier = Modifier.fillMaxWidth().weight(1f),
        testTagName = "call_end_button",
        horizontalLayout = true,
      )
    }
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
  volumePercent: Int,
  ancMode: AncMode,
  gameMode: Boolean,
  isConnected: Boolean,
  onPrev: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  onOpenMusicApp: () -> Unit,
  onVolumeChange: (Int) -> Unit,
  onAncSelect: (AncMode) -> Unit,
  onGameModeToggle: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current

  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // 1. Animated Visualizer
    AnimatedAudioVisualizer(
      isActive = isConnected,
      modifier = Modifier.fillMaxWidth().weight(0.24f),
    )

    // 2. Media Transport + Music App Launcher
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.24f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().weight(1f),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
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
            icon = Icons.Rounded.PlayArrow,
            gradientTop = palette.accentSecondary,
            gradientBottom = palette.accentPrimary,
            onClick = onPlayPause,
            modifier = Modifier.weight(1.2f).fillMaxHeight(),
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
        }
        Spacer(Modifier.height(6.dp))
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onOpenMusicApp)
              .padding(vertical = 4.dp, horizontal = 8.dp)
              .testTag("open_music_app_button"),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = strings.openMusicApp,
            tint = palette.accentSecondary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = strings.openMusicApp,
            color = palette.accentSecondary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
          )
        }
      }
    }

    // 3. Volume 0 - 150%
    GlossyCard(
      modifier = Modifier.fillMaxWidth().weight(0.24f),
      accentTint = if (volumePercent > 100) palette.warning else null,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.VolumeUp,
              contentDescription = strings.volumeLabel,
              tint = if (volumePercent > 100) palette.warning else palette.accentSecondary,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = strings.volumeLabel,
              color = palette.textPrimary,
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
            )
          }
          Text(
            text = "$volumePercent%",
            color = if (volumePercent > 100) palette.warning else palette.accentSecondary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
          )
        }
        Slider(
          value = volumePercent.toFloat(),
          onValueChange = { onVolumeChange(it.toInt()) },
          valueRange = 0f..150f,
          colors =
            SliderDefaults.colors(
              thumbColor = if (volumePercent > 100) palette.warning else palette.accentSecondary,
              activeTrackColor =
                if (volumePercent > 100) palette.warning else palette.accentPrimary,
            ),
          modifier = Modifier.fillMaxWidth().testTag("media_volume_slider"),
        )
        if (volumePercent > 100) {
          Text(
            text = strings.loudnessBoostNote,
            color = palette.warning,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    // 4. ANC Segmented Control + Game Mode (synced with real BLE connection state)
    GlossyCard(modifier = Modifier.fillMaxWidth().weight(0.28f)) {
      Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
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
          modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AncSegmentButton(
            label = strings.ancOn,
            selected = isConnected && ancMode == AncMode.ANC,
            enabled = isConnected,
            onClick = { onAncSelect(AncMode.ANC) },
            modifier = Modifier.weight(1f).fillMaxHeight().testTag("anc_on_button"),
          )
          AncSegmentButton(
            label = strings.ancAmbient,
            selected = isConnected && ancMode == AncMode.TRANSPARENCY,
            enabled = isConnected,
            onClick = { onAncSelect(AncMode.TRANSPARENCY) },
            modifier = Modifier.weight(1f).fillMaxHeight().testTag("anc_ambient_button"),
          )
          AncSegmentButton(
            label = strings.ancOff,
            selected = isConnected && ancMode == AncMode.OFF,
            enabled = isConnected,
            onClick = { onAncSelect(AncMode.OFF) },
            modifier = Modifier.weight(1f).fillMaxHeight().testTag("anc_off_button"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.SportsEsports,
              contentDescription = strings.gameMode,
              tint = if (isConnected && gameMode) palette.accentSecondary else palette.textSecondary,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = strings.gameMode,
              color = if (isConnected) palette.textPrimary else palette.textSecondary,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
            )
          }
          Switch(
            checked = isConnected && gameMode,
            onCheckedChange = onGameModeToggle,
            modifier = Modifier.testTag("media_game_mode_switch"),
          )
        }
      }
    }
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
        .clip(shape)
        .background(
          if (isSelected) {
            Brush.verticalGradient(listOf(palette.accentSecondary, palette.accentPrimary))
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
      fontSize = 13.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

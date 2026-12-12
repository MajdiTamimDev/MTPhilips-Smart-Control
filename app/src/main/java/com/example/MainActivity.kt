package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppTab
import com.example.model.BleConnectionState
import com.example.model.RefreshRateOption
import com.example.ui.MainViewModel
import com.example.ui.i18n.resolveStrings
import com.example.ui.screens.AdvancedHexScreen
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.CaseScreen
import com.example.ui.screens.HardwareCheckScreen
import com.example.ui.screens.MediaScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalGlossyPalette
import com.example.ui.theme.Tat3020Theme

private enum class OverlayRoute {
  NONE,
  SETTINGS,
  HARDWARE_CHECK,
  ADVANCED_HEX,
  PERMISSIONS,
}

class MainActivity : ComponentActivity() {
  private val viewModel: MainViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    setContent {
      val prefs by viewModel.preferences.collectAsStateWithLifecycle()
      val strings = remember(prefs.language) { resolveStrings(prefs.language) }
      val layoutDirection = if (strings.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

      // Apply user-selected refresh rate
      LaunchedEffect(prefs.refreshRate) {
        val lp = window.attributes
        lp.preferredRefreshRate =
          when (prefs.refreshRate) {
            RefreshRateOption.AUTO -> 0f
            RefreshRateOption.HZ_120 -> 120f
            RefreshRateOption.HZ_60 -> 60f
          }
        window.attributes = lp
      }

      val permissionLauncher =
        rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) {
          viewModel.onPermissionsResult()
        }

      LaunchedEffect(Unit) {
        val perms = viewModel.requiredPermissions().toTypedArray()
        permissionLauncher.launch(perms)
      }

      CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Tat3020Theme(prefs = prefs) {
          MainAppRoot(
            viewModel = viewModel,
            onRequestPermissions = {
              permissionLauncher.launch(viewModel.requiredPermissions().toTypedArray())
            },
          )
        }
      }
    }
  }
}

@Composable
private fun MainAppRoot(
  viewModel: MainViewModel,
  onRequestPermissions: () -> Unit,
) {
  val prefs by viewModel.preferences.collectAsStateWithLifecycle()
  val strings = remember(prefs.language) { resolveStrings(prefs.language) }
  val palette = LocalGlossyPalette.current

  val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
  val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
  val activeTransport by viewModel.activeTransport.collectAsStateWithLifecycle()
  val battery by viewModel.batteryState.collectAsStateWithLifecycle()
  val ancMode by viewModel.ancMode.collectAsStateWithLifecycle()
  val gameMode by viewModel.gameMode.collectAsStateWithLifecycle()
  val ringState by viewModel.ringState.collectAsStateWithLifecycle()
  val deviceName by viewModel.deviceName.collectAsStateWithLifecycle()
  val hexLog by viewModel.hexLog.collectAsStateWithLifecycle()
  val bleDiag by viewModel.bleDiagnostics.collectAsStateWithLifecycle()
  val audioDiag by viewModel.audioDiagnostics.collectAsStateWithLifecycle()
  val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
  val hardwareReport by viewModel.hardwareReport.collectAsStateWithLifecycle()
  val permissionStatuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
  val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

  var overlayRoute by remember { mutableStateOf(OverlayRoute.NONE) }
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(toastMessage) {
    val msg = toastMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearToast()
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 14.dp, vertical = 10.dp),
  ) {
    when (overlayRoute) {
      OverlayRoute.SETTINGS -> {
        SettingsScreen(
          strings = strings,
          prefs = prefs,
          onBack = { overlayRoute = OverlayRoute.NONE },
          onSetLanguage = viewModel::setLanguage,
          onSetDisplayMode = viewModel::setDisplayMode,
          onSetRefreshRate = viewModel::setRefreshRate,
          onToggleTouchControls = viewModel::setTouchControls,
          onToggleLeftTouch = viewModel::setLeftTouch,
          onToggleRightTouch = viewModel::setRightTouch,
          onSetThemePreset = viewModel::setThemePreset,
          onSetCustomRgb = viewModel::setCustomRgb,
          onSetLauncherIcon = viewModel::setLauncherIcon,
          onClearCache = viewModel::clearCache,
          onOpenPermissions = {
            viewModel.refreshHardwareCheck()
            overlayRoute = OverlayRoute.PERMISSIONS
          },
          onOpenBatteryOpt = viewModel::openBatteryOptimizationSettings,
          onOpenHardwareCheck = {
            viewModel.refreshHardwareCheck()
            overlayRoute = OverlayRoute.HARDWARE_CHECK
          },
          onOpenAdvanced = { overlayRoute = OverlayRoute.ADVANCED_HEX },
        )
      }

      OverlayRoute.HARDWARE_CHECK -> {
        LaunchedEffect(connectionState, activeTransport, bleDiag) {
          viewModel.refreshHardwareCheck()
        }
        HardwareCheckScreen(
          strings = strings,
          report = hardwareReport,
          bleDiagnostics = bleDiag,
          audioDiagnostics = audioDiag,
          onRecheck = viewModel::refreshHardwareCheck,
          onBack = { overlayRoute = OverlayRoute.SETTINGS },
        )
      }

      OverlayRoute.ADVANCED_HEX -> {
        AdvancedHexScreen(
          strings = strings,
          prefs = prefs,
          hexLog = hexLog,
          rxPacketCount = bleDiag.packetCount,
          onSaveCommands = viewModel::saveUnverifiedCommands,
          onSendHex = viewModel::sendCustomHex,
          onQueryNow = viewModel::queryNow,
          onCopyLog = viewModel::formatHexLogForCopy,
          onShowToast = viewModel::showToast,
          onClearLog = viewModel::clearHexLog,
          onBack = { overlayRoute = OverlayRoute.SETTINGS },
        )
      }

      OverlayRoute.PERMISSIONS -> {
        PermissionsScreen(
          strings = strings,
          permissions = permissionStatuses,
          onRequestAll = onRequestPermissions,
          onOpenAppSettings = viewModel::openAppSettings,
          onBack = { overlayRoute = OverlayRoute.SETTINGS },
        )
      }

      OverlayRoute.NONE -> {
        Column(modifier = Modifier.fillMaxSize()) {
          // Title bar with gear icon
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.appTitle,
              color = palette.textPrimary,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 20.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = { overlayRoute = OverlayRoute.SETTINGS },
              modifier = Modifier.size(48.dp).testTag("open_settings_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = strings.settingsTitle,
                tint = palette.textPrimary,
              )
            }
          }

          // Top Tab Switcher under title bar (Calls / Media / Case)
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.gaugeTrack)
                .border(1.dp, palette.rimLight, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            TopTabItem(
              label = strings.tabCalls,
              icon = Icons.Rounded.Call,
              selected = currentTab == AppTab.CALLS,
              onClick = { viewModel.selectTab(AppTab.CALLS) },
              modifier = Modifier.weight(1f).testTag("tab_calls"),
            )
            TopTabItem(
              label = strings.tabMedia,
              icon = Icons.Rounded.MusicNote,
              selected = currentTab == AppTab.MEDIA,
              onClick = { viewModel.selectTab(AppTab.MEDIA) },
              modifier = Modifier.weight(1f).testTag("tab_media"),
            )
            TopTabItem(
              label = strings.tabCase,
              icon = Icons.Rounded.Headphones,
              selected = currentTab == AppTab.CASE,
              onClick = { viewModel.selectTab(AppTab.CASE) },
              modifier = Modifier.weight(1f).testTag("tab_case"),
            )
          }

          Spacer(Modifier.height(10.dp))

          // Viewport-fitted Tab Page
          Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (currentTab) {
              AppTab.CALLS ->
                CallsScreen(
                  strings = strings,
                  battery = battery,
                  connectionState = connectionState,
                  activeTransport = activeTransport,
                  deviceName = deviceName,
                  isMicMuted = isMicMuted,
                  onReconnect = viewModel::reconnectBle,
                  onRenameEarbuds = viewModel::renameEarbuds,
                  onCall = viewModel::onCallButton,
                  onToggleMute = viewModel::onToggleMicMute,
                  onEndCall = viewModel::onEndCall,
                )

              AppTab.MEDIA ->
                MediaScreen(
                  strings = strings,
                  volumePercent = prefs.volumePercent,
                  ancMode = ancMode,
                  gameMode = gameMode,
                  isConnected = connectionState == BleConnectionState.CONNECTED,
                  onPrev = viewModel::sendPrevTrack,
                  onPlayPause = viewModel::sendPlayPause,
                  onNext = viewModel::sendNextTrack,
                  onOpenMusicApp = viewModel::openMusicApp,
                  onVolumeChange = viewModel::setVolumePercent,
                  onAncSelect = viewModel::setAncMode,
                  onGameModeToggle = viewModel::toggleGameMode,
                )

              AppTab.CASE ->
                CaseScreen(
                  strings = strings,
                  battery = battery,
                  connectionState = connectionState,
                  volumePercent = prefs.volumePercent,
                  ancMode = ancMode,
                  gameMode = gameMode,
                  ringState = ringState,
                  eqPresetIndex = prefs.eqPresetIndex,
                  eqBandsMb = prefs.eqBandLevelsMillibels,
                  bassBoost = prefs.bassBoostStrength,
                  audioDiagnostics = audioDiag,
                  savedLocation = prefs.savedLocation,
                  savedUnlockCmdSet = prefs.savedUnlockCommand.isNotBlank(),
                  leftTouchEnabled = prefs.leftTouchEnabled,
                  rightTouchEnabled = prefs.rightTouchEnabled,
                  masterTouchEnabled = prefs.touchControlsEnabled,
                  hasCustomLeftTouchHex =
                    prefs.savedLeftTouchOnCmd.isNotBlank() || prefs.savedLeftTouchOffCmd.isNotBlank(),
                  hasCustomRightTouchHex =
                    prefs.savedRightTouchOnCmd.isNotBlank() || prefs.savedRightTouchOffCmd.isNotBlank(),
                  onSetLeftTouch = viewModel::setLeftTouch,
                  onSetRightTouch = viewModel::setRightTouch,
                  onSetMasterTouch = viewModel::setTouchControls,
                  onUnlockScreen = viewModel::unlockCaseScreen,
                  onVolumeChange = viewModel::setVolumePercent,
                  onPrev = viewModel::sendPrevTrack,
                  onPlayPause = viewModel::sendPlayPause,
                  onNext = viewModel::sendNextTrack,
                  onOpenMusicApp = viewModel::openMusicApp,
                  onAncSelect = viewModel::setAncMode,
                  onSelectCustomEq = viewModel::selectCustomEqPreset,
                  onSelectDeviceEq = viewModel::selectDeviceEqPreset,
                  onSetEqBand = viewModel::setEqBand,
                  onSetBassBoost = viewModel::setBassBoost,
                  onSaveLocationNow = { viewModel.saveCurrentLocationNow() },
                  onOpenMaps = viewModel::openSavedLocationInMaps,
                  onRingOn = { viewModel.setFindRing(true) },
                  onRingOff = { viewModel.setFindRing(false) },
                  onOpenCamera = viewModel::openCamera,
                  onOpenTimer = viewModel::openTimer,
                  onGameModeToggle = viewModel::toggleGameMode,
                )
            }
          }
        }
      }
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier = Modifier.align(Alignment.BottomCenter),
    )
  }
}

@Composable
private fun TopTabItem(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalGlossyPalette.current
  val shape = RoundedCornerShape(12.dp)
  Row(
    modifier =
      modifier
        .fillMaxSize()
        .clip(shape)
        .background(
          if (selected) {
            Brush.verticalGradient(listOf(palette.accentSecondary, palette.accentPrimary))
          } else {
            Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
          },
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (selected) Color.White else palette.textSecondary,
      modifier = Modifier.size(16.dp),
    )
    Spacer(Modifier.size(4.dp))
    Text(
      text = label,
      color = if (selected) Color.White else palette.textSecondary,
      fontWeight = FontWeight.Bold,
      fontSize = 13.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

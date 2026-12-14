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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import com.example.model.RefreshRateOption
import com.example.model.UiSkin
import com.example.ui.MainViewModel
import com.example.ui.i18n.resolveStrings
import com.example.ui.screens.AdvancedHexScreen
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.HardwareCheckScreen
import com.example.ui.screens.MediaScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalGlossyPalette
import com.example.ui.theme.Tat3020Theme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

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
  val ancMode by viewModel.ancMode.collectAsStateWithLifecycle()
  val gameMode by viewModel.gameMode.collectAsStateWithLifecycle()
  val ringState by viewModel.ringState.collectAsStateWithLifecycle()
  val deviceName by viewModel.deviceName.collectAsStateWithLifecycle()
  val hexLog by viewModel.hexLog.collectAsStateWithLifecycle()
  val bleDiag by viewModel.bleDiagnostics.collectAsStateWithLifecycle()
  val audioDiag by viewModel.audioDiagnostics.collectAsStateWithLifecycle()
  val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
  val isCallAudioActive by viewModel.isCallAudioActive.collectAsStateWithLifecycle()
  val callAudioRoute by viewModel.callAudioRoute.collectAsStateWithLifecycle()
  val localTrackTitle by viewModel.localTrackTitle.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val effectiveBassBoost by viewModel.effectiveBassBoost.collectAsStateWithLifecycle()
  val installedMediaApps by viewModel.installedMediaApps.collectAsStateWithLifecycle()
  val touchOverridesFeedback by viewModel.touchOverridesFeedback.collectAsStateWithLifecycle()
  val hardwareReport by viewModel.hardwareReport.collectAsStateWithLifecycle()
  val permissionStatuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
  val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

  var overlayRoute by remember { mutableStateOf(OverlayRoute.NONE) }
  val snackbarHostState = remember { SnackbarHostState() }
  val pagerState = rememberPagerState(initialPage = if (currentTab == AppTab.CALLS) 0 else 1, pageCount = { 2 })
  val coroutineScope = rememberCoroutineScope()

  // Storage Access Framework (SAF) picker for one or multiple local audio files without storage permissions
  val audioPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.onLocalAudioFilesPicked(uris)
      }
    }

  // SAF folder tree picker for full folder import with auto-next queue
  val audioFolderLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
      if (treeUri != null) {
        viewModel.onLocalFolderPicked(treeUri)
      }
    }

  LaunchedEffect(pagerState) {
    snapshotFlow { pagerState.settledPage }
      .distinctUntilChanged()
      .collect { page ->
        val tab = if (page == 0) AppTab.CALLS else AppTab.MEDIA
        if (currentTab != tab) {
          viewModel.selectTab(tab)
        }
      }
  }

  LaunchedEffect(currentTab) {
    if (currentTab == AppTab.MEDIA) {
      val missing =
        viewModel.requiredPermissions().filter { perm ->
          !permissionStatuses.any { it.permission == perm && it.granted }
        }
      if (missing.isNotEmpty()) {
        onRequestPermissions()
      }
    }
  }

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
          onSetUiSkin = viewModel::setUiSkin,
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
          touchOverridesFeedback = touchOverridesFeedback,
          hexLog = hexLog,
          rxPacketCount = bleDiag.packetCount,
          onSaveCommands = viewModel::saveTouchCommands,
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

          // Top 2-Tab Switcher under title bar (Calls / Media only)
          val tabCorner = if (palette.uiSkin == UiSkin.CURRENT_APP) 12.dp else 16.dp
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(tabCorner))
                .background(palette.gaugeTrack)
                .border(1.dp, palette.rimLight, RoundedCornerShape(tabCorner))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            TopTabItem(
              label = strings.tabCalls,
              icon = Icons.Rounded.Call,
              selected = currentTab == AppTab.CALLS,
              onClick = {
                viewModel.selectTab(AppTab.CALLS)
                coroutineScope.launch { pagerState.animateScrollToPage(0) }
              },
              modifier = Modifier.weight(1f).testTag("tab_calls"),
            )
            TopTabItem(
              label = strings.tabMedia,
              icon = Icons.Rounded.MusicNote,
              selected = currentTab == AppTab.MEDIA,
              onClick = {
                viewModel.selectTab(AppTab.MEDIA)
                coroutineScope.launch { pagerState.animateScrollToPage(1) }
              },
              modifier = Modifier.weight(1f).testTag("tab_media"),
            )
          }

          Spacer(Modifier.height(10.dp))

          // Horizontal-Swipeable 2-Tab Viewport (Calls / Media)
          HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
          ) { page ->
            when (page) {
              0 ->
                CallsScreen(
                  strings = strings,
                  connectionState = connectionState,
                  activeTransport = activeTransport,
                  deviceName = deviceName,
                  isMicMuted = isMicMuted,
                  isCallAudioActive = isCallAudioActive,
                  callAudioRoute = callAudioRoute,
                  volumePercent = prefs.volumePercent,
                  ancMode = ancMode,
                  onReconnect = viewModel::reconnectBle,
                  onRenameEarbuds = viewModel::renameEarbuds,
                  onDialNumber = viewModel::onDialNumber,
                  onOpenCallLog = viewModel::onOpenCallLog,
                  onOpenContacts = viewModel::onOpenContacts,
                  onCycleAudioRoute = viewModel::onCycleAudioRoute,
                  onCall = viewModel::onCallButton,
                  onToggleMute = viewModel::onToggleMicMute,
                  onEndCall = viewModel::onEndCall,
                  onVolumeChange = viewModel::setVolumePercent,
                  onAncSelect = viewModel::setAncMode,
                )

              else ->
                MediaScreen(
                  strings = strings,
                  connectionState = connectionState,
                  volumePercent = prefs.volumePercent,
                  gameMode = gameMode,
                  ringState = ringState,
                  leftTouchEnabled = prefs.leftTouchEnabled,
                  rightTouchEnabled = prefs.rightTouchEnabled,
                  eqPresetIndex = prefs.eqPresetIndex,
                  eqBandsMb = prefs.eqBandLevelsMillibels,
                  bassBoost = effectiveBassBoost,
                  hearingBoostEnabled = prefs.hearingBoostEnabled,
                  deEssEnabled = prefs.deEssEnabled,
                  spatialAudioEnabled = prefs.spatialAudioEnabled,
                  customPresets = prefs.customPresets,
                  isCallAudioActive = isCallAudioActive,
                  localTrackTitle = localTrackTitle,
                  playbackState = playbackState,
                  installedMediaApps = installedMediaApps,
                  audioDiagnostics = audioDiag,
                  savedLocation = prefs.savedLocation,
                  onPrev = viewModel::sendPrevTrack,
                  onPlayPause = viewModel::sendPlayPause,
                  onNext = viewModel::sendNextTrack,
                  onOpenMusicChooser = viewModel::openMusicApp,
                  onRefreshMediaApps = viewModel::refreshInstalledMediaApps,
                  onSelectMediaApp = viewModel::launchMediaApp,
                  onPickAudioFile = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                  onPickAudioFolder = { audioFolderLauncher.launch(null) },
                  onVolumeChange = viewModel::setVolumePercent,
                  onSelectPhilipsEq = viewModel::selectPhilipsEqPreset,
                  onSelectProDsp = viewModel::selectProDspPreset,
                  onSelectCustomSlot = viewModel::selectCustomSlotPreset,
                  onSaveCurrentToSlot = viewModel::saveCurrentEqToSlot,
                  onRenameCustomSlot = viewModel::renameCustomSlot,
                  onSetEqBand = viewModel::setEqBand,
                  onSetBassBoost = viewModel::setBassBoost,
                  onResetEq = viewModel::resetEqualizer,
                  onToggleHearingBoost = viewModel::toggleHearingBoost,
                  onToggleDeEss = viewModel::toggleDeEss,
                  onToggleSpatialAudio = viewModel::toggleSpatialAudio,
                  onToggleLeftTouch = viewModel::setLeftTouch,
                  onToggleRightTouch = viewModel::setRightTouch,
                  onGameModeToggle = viewModel::toggleGameMode,
                  onRingOn = { viewModel.setFindRing(true) },
                  onRingOff = { viewModel.setFindRing(false) },
                  onSaveLocationNow = { viewModel.saveCurrentLocationNow() },
                  onOpenMaps = viewModel::openSavedLocationInMaps,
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
  val shape = RoundedCornerShape(if (palette.uiSkin == UiSkin.CURRENT_APP) 9.dp else 12.dp)
  Row(
    modifier =
      modifier
        .fillMaxSize()
        .clip(shape)
        .background(
          if (selected) {
            palette.spectralBrush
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

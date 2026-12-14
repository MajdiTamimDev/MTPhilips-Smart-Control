package com.example.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.CallAudioRoute
import com.example.model.ThemePreset
import java.io.File
import java.util.Locale

data class PermissionStatusItem(
  val permission: String,
  val key: String,
  val granted: Boolean,
)

data class InstalledMediaApp(
  val packageName: String,
  val label: String,
  val launchIntent: Intent,
)

class DeviceActionsHelper(private val context: Context) {

  private val audioManager: AudioManager?
    get() = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  fun requiredRuntimePermissions(): List<String> {
    val list = mutableListOf<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      list.add(Manifest.permission.BLUETOOTH_CONNECT)
      list.add(Manifest.permission.BLUETOOTH_SCAN)
    }
    list.add(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      list.add(Manifest.permission.POST_NOTIFICATIONS)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      list.add(Manifest.permission.ANSWER_PHONE_CALLS)
    }
    list.add(Manifest.permission.READ_PHONE_STATE)
    return list
  }

  fun isPermissionGranted(permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun hasLocationPermission(): Boolean {
    return isPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
      isPermissionGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
  }

  fun hasCallControlPermission(): Boolean {
    val answerOk =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        isPermissionGranted(Manifest.permission.ANSWER_PHONE_CALLS)
      } else {
        true
      }
    return answerOk && isPermissionGranted(Manifest.permission.READ_PHONE_STATE)
  }

  @SuppressLint("MissingPermission")
  fun answerOrOpenDialer(): String {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    val canReadPhone = isPermissionGranted(Manifest.permission.READ_PHONE_STATE)
    val canAnswer =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        isPermissionGranted(Manifest.permission.ANSWER_PHONE_CALLS)

    if (canReadPhone && canAnswer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      @Suppress("DEPRECATION")
      val callState = runCatching { tm?.callState }.getOrNull()
      if (callState == TelephonyManager.CALL_STATE_RINGING) {
        val ok = runCatching { telecom?.acceptRingingCall(); true }.getOrDefault(false)
        if (ok) return "answered"
      }
    }

    val dialIntent =
      Intent(Intent.ACTION_DIAL).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(dialIntent) }
    return "dialer"
  }

  fun dialNumber(phoneNumber: String): Boolean {
    val clean = phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
    val uri = if (clean.isNotEmpty()) Uri.parse("tel:${Uri.encode(clean)}") else Uri.parse("tel:")
    val intent = Intent(Intent.ACTION_DIAL, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    return runCatching { context.startActivity(intent); true }.getOrDefault(false)
  }

  fun openCallLog(): Boolean {
    val typedIntent =
      Intent(Intent.ACTION_VIEW).apply {
        type = CallLog.Calls.CONTENT_TYPE
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    if (runCatching { context.startActivity(typedIntent); true }.getOrDefault(false)) {
      return true
    }
    val uriIntent =
      Intent(Intent.ACTION_VIEW, CallLog.Calls.CONTENT_URI).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    if (runCatching { context.startActivity(uriIntent); true }.getOrDefault(false)) {
      return true
    }
    val dialFallback =
      Intent(Intent.ACTION_DIAL).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    return runCatching { context.startActivity(dialFallback); true }.getOrDefault(false)
  }

  fun openContacts(): Boolean {
    val intent =
      Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return runCatching { context.startActivity(intent); true }.getOrDefault(false)
  }

  @SuppressLint("MissingPermission")
  fun endActiveCall(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    if (!isPermissionGranted(Manifest.permission.ANSWER_PHONE_CALLS)) return false
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
    @Suppress("DEPRECATION")
    return runCatching { telecom.endCall() }.getOrDefault(false)
  }

  fun currentAudioRoute(): CallAudioRoute {
    val am = audioManager ?: return CallAudioRoute.EARPIECE
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val active = runCatching { am.communicationDevice }.getOrNull()
      return when (active?.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_HEARING_AID -> CallAudioRoute.BLUETOOTH
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> CallAudioRoute.SPEAKER
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> CallAudioRoute.EARPIECE
        else -> {
          val hasBt =
            runCatching { am.availableCommunicationDevices }.getOrNull()?.any {
              it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            } == true
          if (hasBt) CallAudioRoute.BLUETOOTH else CallAudioRoute.EARPIECE
        }
      }
    }
    @Suppress("DEPRECATION")
    return when {
      am.isSpeakerphoneOn -> CallAudioRoute.SPEAKER
      am.isBluetoothScoOn -> CallAudioRoute.BLUETOOTH
      else -> CallAudioRoute.EARPIECE
    }
  }

  fun cycleAudioRoute(): CallAudioRoute {
    val am = audioManager ?: return CallAudioRoute.EARPIECE
    val next =
      when (currentAudioRoute()) {
        CallAudioRoute.BLUETOOTH -> CallAudioRoute.SPEAKER
        CallAudioRoute.SPEAKER -> CallAudioRoute.EARPIECE
        CallAudioRoute.EARPIECE -> CallAudioRoute.BLUETOOTH
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val devices = runCatching { am.availableCommunicationDevices }.getOrNull().orEmpty()
      val target =
        when (next) {
          CallAudioRoute.BLUETOOTH ->
            devices.firstOrNull {
              it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
          CallAudioRoute.SPEAKER ->
            devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
          CallAudioRoute.EARPIECE ->
            devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        }
      if (target != null) {
        runCatching { am.setCommunicationDevice(target) }
        return next
      }
      // If requested route (e.g. Bluetooth) isn't currently an active communication device, pick next available
      val fallback =
        devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
          ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
      if (fallback != null) {
        runCatching { am.setCommunicationDevice(fallback) }
        return if (fallback.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
          CallAudioRoute.SPEAKER
        } else {
          CallAudioRoute.EARPIECE
        }
      }
      runCatching { am.clearCommunicationDevice() }
      return currentAudioRoute()
    } else {
      @Suppress("DEPRECATION")
      runCatching {
        when (next) {
          CallAudioRoute.BLUETOOTH -> {
            am.isSpeakerphoneOn = false
            am.startBluetoothSco()
            am.isBluetoothScoOn = true
          }
          CallAudioRoute.SPEAKER -> {
            am.stopBluetoothSco()
            am.isBluetoothScoOn = false
            am.isSpeakerphoneOn = true
          }
          CallAudioRoute.EARPIECE -> {
            am.stopBluetoothSco()
            am.isBluetoothScoOn = false
            am.isSpeakerphoneOn = false
          }
        }
      }
      return next
    }
  }

  fun sendMediaKey(keyCode: Int) {
    val am = audioManager ?: return
    val now = SystemClock.uptimeMillis()
    runCatching {
      am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
      am.dispatchMediaKeyEvent(KeyEvent(now, now + 10, KeyEvent.ACTION_UP, keyCode, 0))
    }
  }

  fun queryInstalledMediaApps(): List<InstalledMediaApp> {
    val pm = context.packageManager
    val discovered = linkedMapOf<String, InstalledMediaApp>()

    fun tryAddPackage(pkg: String, preferredLabel: String? = null, filterUtilities: Boolean = true) {
      if (pkg.isBlank() || pkg == context.packageName) return
      if (pkg in discovered) return

      val appLabel =
        preferredLabel?.takeIf { it.isNotBlank() }
          ?: runCatching {
              val info = pm.getApplicationInfo(pkg, 0)
              pm.getApplicationLabel(info).toString()
            }
            .getOrNull()
          ?: pkg

      if (filterUtilities && isLikelyNonPlayerUtility(pkg, appLabel)) return

      val launchIntent = resolveLaunchComponentIntent(pm, pkg) ?: return
      discovered[pkg] =
        InstalledMediaApp(
          packageName = pkg,
          label = appLabel.trim(),
          launchIntent = launchIntent,
        )
    }

    fun collectActivities(queryIntent: Intent, filterUtilities: Boolean = true) {
      val resolved = runCatching { pm.queryIntentActivities(queryIntent, 0) }.getOrDefault(emptyList())
      for (info in resolved) {
        val actInfo = info.activityInfo ?: continue
        val pkg = actInfo.packageName ?: continue
        val label =
          runCatching {
              actInfo.applicationInfo?.let { pm.getApplicationLabel(it).toString() }
                ?: info.loadLabel(pm).toString()
            }
            .getOrNull()
        tryAddPackage(pkg, label, filterUtilities)
      }
    }

    fun collectServices(action: String) {
      val resolved =
        runCatching { pm.queryIntentServices(Intent(action), 0) }.getOrDefault(emptyList())
      for (info in resolved) {
        val svcInfo = info.serviceInfo ?: continue
        val pkg = svcInfo.packageName ?: continue
        val label =
          runCatching { svcInfo.applicationInfo?.let { pm.getApplicationLabel(it).toString() } }
            .getOrNull()
        tryAddPackage(pkg, label, filterUtilities = true)
      }
    }

    fun collectReceivers(action: String) {
      val resolved =
        runCatching { pm.queryBroadcastReceivers(Intent(action), 0) }.getOrDefault(emptyList())
      for (info in resolved) {
        val actInfo = info.activityInfo ?: continue
        val pkg = actInfo.packageName ?: continue
        val label =
          runCatching { actInfo.applicationInfo?.let { pm.getApplicationLabel(it).toString() } }
            .getOrNull()
        tryAddPackage(pkg, label, filterUtilities = true)
      }
    }

    // 1. Dedicated Music Player category & standard player actions
    collectActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC))
    collectActivities(Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER))
    collectActivities(Intent("android.intent.action.MUSIC_PLAYER"))
    collectActivities(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH))

    // 2. Modern Android MediaBrowserService / Media3 Session apps (all Bluetooth-ready media players)
    collectServices("android.media.browse.MediaBrowserService")
    collectServices("androidx.media3.session.MediaSessionService")
    collectServices("androidx.media3.session.MediaLibraryService")

    // 3. Hardware media-button / Bluetooth AVRCP receivers
    collectReceivers(Intent.ACTION_MEDIA_BUTTON)

    // 4. Known media & music packages declared in <queries>
    for (knownPkg in KNOWN_MUSIC_PACKAGES) {
      tryAddPackage(knownPkg, preferredLabel = null, filterUtilities = false)
    }

    // 5. Audio & cross-format media viewers (excluding file managers, editors, galleries, & browsers)
    collectActivities(Intent(Intent.ACTION_VIEW).setType("audio/*"))
    collectActivities(Intent(Intent.ACTION_VIEW).setType("video/*"))

    return discovered.values.sortedWith(
      compareBy<InstalledMediaApp> { it.label.lowercase(Locale.US) }
        .thenBy { it.packageName.lowercase(Locale.US) },
    )
  }

  fun launchMediaApp(app: InstalledMediaApp): Boolean {
    val intent =
      Intent(app.launchIntent).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
      }
    return runCatching { context.startActivity(intent); true }.getOrDefault(false)
  }

  fun openMusicAppChooser(chooserTitle: String): Boolean {
    val apps = queryInstalledMediaApps()
    val candidateIntents = apps.map { it.launchIntent }
    val primaryTarget = candidateIntents.firstOrNull() ?: return false
    val chooser =
      Intent.createChooser(primaryTarget, chooserTitle).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (candidateIntents.size > 1) {
          putExtra(Intent.EXTRA_INITIAL_INTENTS, candidateIntents.drop(1).toTypedArray())
        }
      }
    return runCatching { context.startActivity(chooser); true }.getOrDefault(false)
  }

  private fun resolveLaunchComponentIntent(pm: PackageManager, pkg: String): Intent? {
    val launcherQuery =
      Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setPackage(pkg)
    val actInfo =
      runCatching { pm.queryIntentActivities(launcherQuery, 0) }
        .getOrNull()
        ?.firstOrNull()
        ?.activityInfo
    if (actInfo != null) {
      return Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
        component = ComponentName(actInfo.packageName, actInfo.name)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
      }
    }
    val fallback = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()
    if (fallback?.component != null) {
      return Intent(fallback).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
      }
    }
    return null
  }

  fun openMapsAt(lat: Double, lon: Double): Boolean {
    val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(Philips+TAT3020)")
    val intent = Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    return runCatching { context.startActivity(intent); true }.getOrDefault(false)
  }

  fun openAppSettings() {
    val intent =
      Intent(
          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
          Uri.fromParts("package", context.packageName, null),
        )
        .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(intent) }
  }

  fun openBatteryOptimizationSettings() {
    val intent =
      Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    runCatching { context.startActivity(intent) }
  }

  fun clearAppCache(): Long {
    var bytesFreed = 0L
    listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
      bytesFreed += deleteChildren(dir)
    }
    return bytesFreed / 1024L
  }

  private fun deleteChildren(file: File): Long {
    var freed = 0L
    val children = file.listFiles() ?: return 0L
    for (child in children) {
      if (child.isDirectory) {
        freed += deleteChildren(child)
        runCatching { child.delete() }
      } else {
        val len = child.length()
        if (runCatching { child.delete() }.getOrDefault(false)) {
          freed += len
        }
      }
    }
    return freed
  }

  fun switchLauncherIcon(preset: ThemePreset) {
    val pm = context.packageManager
    val pkg = context.packageName
    val targetSuffix = preset.aliasClassSuffix

    // Enable the new alias first so launcher always sees an enabled component
    runCatching {
      pm.setComponentEnabledSetting(
        ComponentName(pkg, "com.example.$targetSuffix"),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        PackageManager.DONT_KILL_APP,
      )
    }

    ThemePreset.selectableThemes
      .filter { it.aliasClassSuffix != targetSuffix }
      .forEach { other ->
        runCatching {
          pm.setComponentEnabledSetting(
            ComponentName(pkg, "com.example.${other.aliasClassSuffix}"),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
          )
        }
      }
  }

  companion object {
    val KNOWN_MUSIC_PACKAGES: List<String> =
      listOf(
        "com.sec.android.app.music",
        "com.samsung.android.videolist",
        "com.spotify.music",
        "com.spotify.lite",
        "com.google.android.apps.youtube.music",
        "com.apple.android.music",
        "com.amazon.mp3",
        "com.soundcloud.android",
        "com.anghami",
        "deezer.android.app",
        "com.aspiro.tidal",
        "org.videolan.vlc",
        "com.maxmpz.audioplayer",
        "in.krosbits.musicolet",
        "com.aimp.player",
        "com.rhmsoft.pulsar",
        "com.rhmsoft.pulsar.pro",
        "com.piyush.music",
        "code.name.monkey.retromusic",
        "com.dywx.larkplayer",
        "com.miui.player",
        "com.oppo.music",
        "com.heytap.music",
        "com.sonyericsson.music",
        "com.foobar2000.foobar2000",
        "com.neutroncode.mp",
        "com.extreamsd.usbaudioplayerpro",
        "com.jetappfactory.jetaudio",
        "com.jetappfactory.jetaudioplus",
        "com.musicplayer.blackplayerfree",
        "com.kodarkooperativet.blackplayerex",
        "com.yandex.music",
        "com.pandora.android",
        "com.bandcamp.android",
        "tv.plex.labs.plexamp",
        "com.plexapp.android",
        "tunein.player",
        "com.google.android.music",
        "com.audiomack",
        "com.afmobi.boomplayer",
        "com.jio.media.jiobeats",
        "com.gaana",
        "com.bsbportal.music",
        "com.mxtech.videoplayer.ad",
        "com.mxtech.videoplayer.pro",
        "com.kmplayer",
        "com.hiby.music",
        "com.fiio.music",
        "com.ventismedia.android.mediamonkey",
        "gonemad.gmmp",
        "another.music.player",
        "com.tbig.playerpro",
        "com.jrtstudio.AnotherMusicPlayer",
        "com.kabouzeid.gramophone",
        "com.moriafly.salt.music",
        "app.symfonik.music.player",
        "com.n7mobile.nplayer",
        "com.itunestoppodcastplayer.app",
        "au.com.shiftyjelly.pocketcasts",
        "de.danoeh.antennapod",
        "com.audible.application",
        "fm.castbox.audiobook.radio.podcast",
        "com.bambuna.podcastaddict",
        "com.shazam.android",
      )

    private val EXCLUDED_PACKAGE_TOKENS =
      listOf(
        "termux",
        "audiolab",
        "hitrolab",
        "audioeditor",
        "soundeditor",
        "waveeditor",
        "ringtone",
        "cutter",
        "voicenote",
        "voicerecorder",
        "soundrecorder",
        "audiorecorder",
        "myfiles",
        "nbu.files",
        "documentsui",
        "filemanager",
        "solidexplorer",
        "mixplorer",
        "whatsapp",
        "telegram",
        "discord",
        "slack",
        "viber",
        "bluetooth",
        "chrome",
        "firefox",
        "gallery",
        "photos",
        "camera",
        "packageinstaller",
      )

    private val EXCLUDED_LABEL_TOKENS =
      listOf(
        "termux",
        "audiolab",
        "ringtone",
        "cutter",
        "trimmer",
        "audio editor",
        "sound recorder",
        "voice recorder",
        "my files",
        "files by google",
        "file manager",
        "gallery",
        "camera",
      )

    fun isLikelyNonPlayerUtility(packageName: String, appLabel: String = ""): Boolean {
      val pkgLower = packageName.lowercase(Locale.US)
      if (pkgLower in KNOWN_MUSIC_PACKAGES) return false
      if (pkgLower == "com.android.browser" || pkgLower.endsWith(".browser")) return true
      if (EXCLUDED_PACKAGE_TOKENS.any { token -> pkgLower.contains(token) }) {
        return true
      }
      val labelLower = appLabel.lowercase(Locale.US)
      if (labelLower.isNotBlank() && EXCLUDED_LABEL_TOKENS.any { token -> labelLower.contains(token) }) {
        return true
      }
      return false
    }
  }
}

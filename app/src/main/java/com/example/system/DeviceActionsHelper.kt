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

data class PermissionStatusItem(
  val permission: String,
  val key: String,
  val granted: Boolean,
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

  fun openMusicAppChooser(chooserTitle: String): Boolean {
    val pm = context.packageManager
    val musicCategoryIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
    val musicPlayerIntent = Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER)
    val audioViewIntent = Intent(Intent.ACTION_VIEW).setType("audio/*")

    val candidateIntents = mutableListOf<Intent>()
    val seenPackages = mutableSetOf<String>()

    fun collectActivities(baseIntent: Intent) {
      val resolved = runCatching { pm.queryIntentActivities(baseIntent, 0) }.getOrDefault(emptyList())
      for (info in resolved) {
        val pkg = info.activityInfo?.packageName ?: continue
        val cls = info.activityInfo?.name ?: continue
        if (pkg == context.packageName) continue
        if (seenPackages.add(pkg)) {
          val target =
            Intent(baseIntent).apply {
              component = ComponentName(pkg, cls)
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          candidateIntents.add(target)
        }
      }
    }

    collectActivities(musicCategoryIntent)
    collectActivities(musicPlayerIntent)
    collectActivities(audioViewIntent)

    val primaryTarget =
      candidateIntents.firstOrNull()
        ?: Intent(Intent.ACTION_MAIN).apply {
          addCategory(Intent.CATEGORY_APP_MUSIC)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    val chooser =
      Intent.createChooser(primaryTarget, chooserTitle).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (candidateIntents.size > 1) {
          putExtra(Intent.EXTRA_INITIAL_INTENTS, candidateIntents.drop(1).toTypedArray())
        }
      }
    return runCatching { context.startActivity(chooser); true }.getOrDefault(false)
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
}

package com.example.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.ThemePreset
import java.io.File

data class PermissionStatusItem(
  val permission: String,
  val key: String,
  val granted: Boolean,
)

class DeviceActionsHelper(private val context: Context) {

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

  @SuppressLint("MissingPermission")
  fun endActiveCall(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    if (!isPermissionGranted(Manifest.permission.ANSWER_PHONE_CALLS)) return false
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
    @Suppress("DEPRECATION")
    return runCatching { telecom.endCall() }.getOrDefault(false)
  }

  fun sendMediaKey(keyCode: Int) {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    val now = SystemClock.uptimeMillis()
    runCatching {
      am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
      am.dispatchMediaKeyEvent(KeyEvent(now, now + 10, KeyEvent.ACTION_UP, keyCode, 0))
    }
  }

  fun openCamera(): Boolean {
    val intents =
      listOf(
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        Intent(MediaStore.ACTION_IMAGE_CAPTURE),
      )
    for (intent in intents) {
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
        return true
      }
    }
    return false
  }

  fun openTimer(): Boolean {
    val intents =
      listOf(
        Intent(AlarmClock.ACTION_SHOW_TIMERS),
        Intent(AlarmClock.ACTION_SET_TIMER),
      )
    for (intent in intents) {
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
        return true
      }
    }
    return false
  }

  fun openMusicApp(): Boolean {
    val selector =
      Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    if (runCatching { context.startActivity(selector); true }.getOrDefault(false)) {
      return true
    }
    val legacy =
      Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return runCatching { context.startActivity(legacy); true }.getOrDefault(false)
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

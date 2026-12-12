package com.example.ble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.Tat3020App
import com.example.model.BleConnectionState
import com.example.model.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class Tat3020BleService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var observerJob: Job? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val app = application as? Tat3020App
    val ble = app?.bleManager
    if (ble == null || !ble.hasConnectPermission()) {
      stopSelf()
      return START_NOT_STICKY
    }

    val notification =
      buildNotification(BleConnectionState.DISCONNECTED, TransportType.NONE, null, null, null)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }

    observerJob?.cancel()
    observerJob =
      serviceScope.launch {
        combine(ble.connectionState, ble.activeTransport, ble.batteryState) { conn, tr, bat ->
          Triple(conn, tr, bat)
        }.collect { (conn, tr, bat) ->
          val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
          nm.notify(
            NOTIFICATION_ID,
            buildNotification(conn, tr, bat.leftPercent, bat.rightPercent, bat.casePercent),
          )
        }
      }

    if (ble.connectionState.value == BleConnectionState.DISCONNECTED) {
      ble.connectOrScan()
    }
    return START_STICKY
  }

  override fun onDestroy() {
    observerJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            "TAT3020 Link",
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply { description = "Keeps Philips TAT3020 RCSP link active" }
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.createNotificationChannel(channel)
    }
  }

  private fun buildNotification(
    state: BleConnectionState,
    transport: TransportType,
    left: Int?,
    right: Int?,
    case: Int?,
  ): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val stateText =
      when (state) {
        BleConnectionState.CONNECTED ->
          when (transport) {
            TransportType.SPP -> "Connected · SPP"
            TransportType.BLE -> "Connected · BLE"
            TransportType.NONE -> "Connected"
          }
        BleConnectionState.CONNECTING -> "Connecting…"
        BleConnectionState.SCANNING -> "Scanning…"
        BleConnectionState.DISCONNECTED -> "Disconnected"
      }
    val batText =
      if (left != null || right != null || case != null) {
        "L:${left ?: "--"}%  C:${case ?: "--"}%  R:${right ?: "--"}%"
      } else {
        "Philips TAT3020"
      }

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_fg_vector)
      .setContentTitle("Philips Smart Control · $stateText")
      .setContentText(batText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .build()
  }

  companion object {
    const val CHANNEL_ID = "tat3020_connection"
    const val NOTIFICATION_ID = 3020
    const val ACTION_STOP = "com.example.ble.STOP"

    fun startIfPermitted(context: Context, bleManager: Tat3020BleManager) {
      if (!bleManager.hasConnectPermission()) return
      val intent = Intent(context, Tat3020BleService::class.java)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }
  }
}

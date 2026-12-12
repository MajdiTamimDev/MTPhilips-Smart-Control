package com.example.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.AppPreferencesRepository
import com.example.model.AncMode
import com.example.model.BatteryState
import com.example.model.BleConnectionState
import com.example.model.BleDiagnostics
import com.example.model.HexDirection
import com.example.model.HexLogEntry
import com.example.model.SavedLocation
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class Tat3020BleManager(
  private val context: Context,
  private val preferencesRepository: AppPreferencesRepository,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val bluetoothManager: BluetoothManager? =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val bluetoothAdapter: BluetoothAdapter?
    get() = bluetoothManager?.adapter

  private val reassembler = RcspStreamReassembler()
  private val logCounter = AtomicLong(0)
  private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

  private data class WriteRequest(val data: ByteArray, val note: String)

  private val writeQueue = Channel<WriteRequest>(Channel.UNLIMITED)

  private var bluetoothGatt: BluetoothGatt? = null
  private var txCharacteristic: BluetoothGattCharacteristic? = null
  private var deviceNameCharacteristic: BluetoothGattCharacteristic? = null
  private var activeScanner: BluetoothLeScanner? = null
  private var scanTimeoutJob: Job? = null
  private var connectTimeoutJob: Job? = null
  private var pollJob: Job? = null
  private var reconnectJob: Job? = null
  private var userDisconnected = false
  private var reconnectAttempt = 0
  private var lastDevice: BluetoothDevice? = null

  private val _connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
  val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

  private val _batteryState = MutableStateFlow(BatteryState())
  val batteryState: StateFlow<BatteryState> = _batteryState.asStateFlow()

  private val _ancMode = MutableStateFlow(AncMode.UNKNOWN)
  val ancMode: StateFlow<AncMode> = _ancMode.asStateFlow()

  private val _gameMode = MutableStateFlow(false)
  val gameMode: StateFlow<Boolean> = _gameMode.asStateFlow()

  private val _ringState = MutableStateFlow(false)
  val ringState: StateFlow<Boolean> = _ringState.asStateFlow()

  private val _deviceName = MutableStateFlow(RcspProtocol.DEFAULT_DEVICE_NAME)
  val deviceName: StateFlow<String> = _deviceName.asStateFlow()

  private val _hexLog = MutableStateFlow<List<HexLogEntry>>(emptyList())
  val hexLog: StateFlow<List<HexLogEntry>> = _hexLog.asStateFlow()

  private val _diagnostics = MutableStateFlow(BleDiagnostics())
  val diagnostics: StateFlow<BleDiagnostics> = _diagnostics.asStateFlow()

  init {
    startWriteWorker()
  }

  private fun startWriteWorker() {
    scope.launch {
      for (req in writeQueue) {
        val gatt = bluetoothGatt
        val tx = txCharacteristic
        if (
          gatt != null &&
            tx != null &&
            _connectionState.value == BleConnectionState.CONNECTED &&
            hasConnectPermission()
        ) {
          performCharacteristicWrite(gatt, tx, req.data, noResponse = true)
          appendHexLog(HexDirection.TX, RcspProtocol.bytesToHex(req.data), req.note)
        }
        delay(90L)
      }
    }
  }

  fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

  fun hasPairedTat3020(): Boolean {
    if (!hasConnectPermission()) return false
    return findBondedTat3020() != null
  }

  fun hasConnectPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
        PackageManager.PERMISSION_GRANTED
    }
  }

  fun hasScanPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
          PackageManager.PERMISSION_GRANTED
    }
  }

  @SuppressLint("MissingPermission")
  private fun findBondedTat3020(): BluetoothDevice? {
    if (!hasConnectPermission()) return null
    val bonded = runCatching { bluetoothAdapter?.bondedDevices }.getOrNull() ?: return null
    return bonded.firstOrNull { dev ->
      val name = runCatching { dev.name }.getOrNull() ?: ""
      name.contains(RcspProtocol.TARGET_NAME_KEYWORD, ignoreCase = true)
    }
  }

  @SuppressLint("MissingPermission")
  fun connectOrScan() {
    userDisconnected = false
    reconnectJob?.cancel()

    val adapter = bluetoothAdapter
    if (adapter == null || !adapter.isEnabled) {
      _diagnostics.update { it.copy(lastError = "Bluetooth disabled") }
      appendHexLog(HexDirection.SYS, "--", "Bluetooth adapter unavailable or disabled")
      return
    }
    if (!hasConnectPermission()) {
      _diagnostics.update { it.copy(lastError = "Missing BLUETOOTH_CONNECT permission") }
      appendHexLog(HexDirection.SYS, "--", "Missing BLUETOOTH_CONNECT permission")
      return
    }

    if (
      _connectionState.value == BleConnectionState.CONNECTED ||
        _connectionState.value == BleConnectionState.CONNECTING
    ) {
      return
    }

    val bonded = findBondedTat3020()
    if (bonded != null) {
      val name = runCatching { bonded.name }.getOrNull()
      if (!name.isNullOrBlank()) _deviceName.value = name
      appendHexLog(HexDirection.SYS, bonded.address, "Connecting to bonded device")
      connectToDevice(bonded)
      return
    }

    startLeScan(adapter)
  }

  @SuppressLint("MissingPermission")
  private fun startLeScan(adapter: BluetoothAdapter) {
    if (!hasScanPermission()) {
      _diagnostics.update { it.copy(lastError = "Missing BLUETOOTH_SCAN permission") }
      appendHexLog(HexDirection.SYS, "--", "Missing BLUETOOTH_SCAN permission")
      return
    }

    val scanner = adapter.bluetoothLeScanner
    if (scanner == null) {
      _diagnostics.update { it.copy(lastError = "BLE Scanner unavailable") }
      return
    }

    stopScanInternal()
    activeScanner = scanner
    _connectionState.value = BleConnectionState.SCANNING
    _diagnostics.update { it.copy(lastError = null) }
    appendHexLog(HexDirection.SYS, "0x05D6", "Scanning 15s for Philips TAT3020")

    val filters =
      listOf(
        ScanFilter.Builder().setManufacturerData(RcspProtocol.MANUFACTURER_ID, byteArrayOf()).build(),
        ScanFilter.Builder().setDeviceName(RcspProtocol.DEFAULT_DEVICE_NAME).build(),
      )
    val settings =
      ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()

    runCatching { scanner.startScan(filters, settings, scanCallback) }
      .onFailure { err ->
        _connectionState.value = BleConnectionState.DISCONNECTED
        _diagnostics.update { it.copy(lastError = err.message) }
        appendHexLog(HexDirection.SYS, "--", "Scan start failed: ${err.message}")
        return
      }

    scanTimeoutJob =
      scope.launch {
        delay(15_000L)
        if (_connectionState.value == BleConnectionState.SCANNING) {
          stopScanInternal()
          _connectionState.value = BleConnectionState.DISCONNECTED
          appendHexLog(HexDirection.SYS, "--", "Scan timeout (15s), device not found")
          scheduleReconnect()
        }
      }
  }

  private val scanCallback =
    object : ScanCallback() {
      @SuppressLint("MissingPermission")
      override fun onScanResult(callbackType: Int, result: ScanResult) {
        val dev = result.device ?: return
        val name =
          result.scanRecord?.deviceName
            ?: (if (hasConnectPermission()) runCatching { dev.name }.getOrNull() else null)
            ?: ""
        val hasManufacturer =
          result.scanRecord?.getManufacturerSpecificData(RcspProtocol.MANUFACTURER_ID) != null
        if (hasManufacturer || name.contains(RcspProtocol.TARGET_NAME_KEYWORD, ignoreCase = true)) {
          stopScanInternal()
          if (name.isNotBlank()) _deviceName.value = name
          appendHexLog(HexDirection.SYS, dev.address, "Found via BLE scan ($name)")
          connectToDevice(dev)
        }
      }

      override fun onScanFailed(errorCode: Int) {
        stopScanInternal()
        _connectionState.value = BleConnectionState.DISCONNECTED
        _diagnostics.update { it.copy(lastError = "Scan failed ($errorCode)") }
        appendHexLog(HexDirection.SYS, "--", "Scan failed code=$errorCode")
      }
    }

  @SuppressLint("MissingPermission")
  private fun stopScanInternal() {
    scanTimeoutJob?.cancel()
    scanTimeoutJob = null
    val scanner = activeScanner
    activeScanner = null
    if (scanner != null && hasScanPermission()) {
      runCatching { scanner.stopScan(scanCallback) }
    }
  }

  @SuppressLint("MissingPermission")
  private fun connectToDevice(device: BluetoothDevice) {
    if (!hasConnectPermission()) return
    closeGattInternal()
    lastDevice = device
    reassembler.clear()
    _connectionState.value = BleConnectionState.CONNECTING
    _diagnostics.update {
      BleDiagnostics(
        serviceFound = false,
        notificationsEnabled = false,
        packetCount = it.packetCount,
        batteryParsed = it.batteryParsed,
        ancResponseSeen = it.ancResponseSeen,
        mtu = 23,
        deviceAddress = device.address,
        lastError = null,
      )
    }

    connectTimeoutJob?.cancel()
    connectTimeoutJob =
      scope.launch {
        delay(12_000L)
        if (_connectionState.value == BleConnectionState.CONNECTING) {
          appendHexLog(HexDirection.SYS, device.address, "Connect timeout")
          handleDisconnection("Connect timeout")
        }
      }

    bluetoothGatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
  }

  private val gattCallback =
    object : BluetoothGattCallback() {
      @SuppressLint("MissingPermission")
      override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
          connectTimeoutJob?.cancel()
          reconnectAttempt = 0
          _connectionState.value = BleConnectionState.CONNECTED
          appendHexLog(HexDirection.SYS, gatt.device.address, "GATT connected, requesting MTU 517")
          saveLastKnownLocationSnapshot()
          if (hasConnectPermission()) {
            val mtuRequested = runCatching { gatt.requestMtu(517) }.getOrDefault(false)
            if (!mtuRequested) {
              gatt.discoverServices()
            }
          }
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
          connectTimeoutJob?.cancel()
          saveLastKnownLocationSnapshot()
          handleDisconnection("Disconnected (status=$status)")
        }
      }

      @SuppressLint("MissingPermission")
      override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
        _diagnostics.update { it.copy(mtu = mtu) }
        appendHexLog(HexDirection.SYS, "$mtu", "MTU changed (status=$status)")
        if (hasConnectPermission()) {
          gatt.discoverServices()
        }
      }

      @SuppressLint("MissingPermission")
      override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        if (status != BluetoothGatt.GATT_SUCCESS) {
          _diagnostics.update { it.copy(lastError = "Service discovery failed ($status)") }
          return
        }

        // Generic Access 0x1800 -> Device Name 0x2A00
        val gapService = gatt.getService(RcspProtocol.SERVICE_GENERIC_ACCESS)
        deviceNameCharacteristic = gapService?.getCharacteristic(RcspProtocol.CHAR_DEVICE_NAME)
        if (deviceNameCharacteristic != null && hasConnectPermission()) {
          runCatching { gatt.readCharacteristic(deviceNameCharacteristic) }
        }

        val controlService = gatt.getService(RcspProtocol.SERVICE_CONTROL)
        val tx = controlService?.getCharacteristic(RcspProtocol.CHAR_TX_WRITE)
        val rx = controlService?.getCharacteristic(RcspProtocol.CHAR_RX_NOTIFY)

        txCharacteristic = tx
        val serviceOk = controlService != null && tx != null && rx != null
        _diagnostics.update { it.copy(serviceFound = serviceOk) }

        if (!serviceOk || rx == null) {
          _diagnostics.update { it.copy(lastError = "RCSP service 0xAE00 not found") }
          appendHexLog(HexDirection.SYS, "--", "Control service 0xAE00/0xAE01/0xAE02 missing")
          return
        }

        appendHexLog(HexDirection.SYS, "0xAE00", "RCSP service found; enabling 0xAE02 notify")
        if (hasConnectPermission()) {
          gatt.setCharacteristicNotification(rx, true)
          val cccd = rx.getDescriptor(RcspProtocol.DESC_CCCD)
          if (cccd != null) {
            writeDescriptorCompat(gatt, cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
          } else {
            // Proceed even if CCCD descriptor missing
            onNotificationsReady()
          }
        }
      }

      override fun onDescriptorWrite(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        status: Int,
      ) {
        if (descriptor.uuid == RcspProtocol.DESC_CCCD) {
          val ok = status == BluetoothGatt.GATT_SUCCESS
          _diagnostics.update { it.copy(notificationsEnabled = ok) }
          appendHexLog(
            HexDirection.SYS,
            "0x2902",
            if (ok) "Notifications enabled" else "CCCD write failed ($status)",
          )
          if (ok) {
            onNotificationsReady()
          }
        }
      }

      @Deprecated("Deprecated in API 33")
      override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        status: Int,
      ) {
        @Suppress("DEPRECATION")
        handleCharacteristicRead(characteristic, characteristic.value ?: byteArrayOf(), status)
      }

      override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int,
      ) {
        handleCharacteristicRead(characteristic, value, status)
      }

      @Deprecated("Deprecated in API 33")
      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
      ) {
        @Suppress("DEPRECATION")
        handleCharacteristicNotify(characteristic.value ?: byteArrayOf())
      }

      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
      ) {
        handleCharacteristicNotify(value)
      }
    }

  private fun handleCharacteristicRead(
    characteristic: BluetoothGattCharacteristic,
    value: ByteArray,
    status: Int,
  ) {
    if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == RcspProtocol.CHAR_DEVICE_NAME) {
      val name = value.toString(Charsets.UTF_8).trim()
      if (name.isNotEmpty()) {
        _deviceName.value = name
      }
    }
  }

  private fun handleCharacteristicNotify(chunk: ByteArray) {
    if (chunk.isEmpty()) return
    appendHexLog(HexDirection.RX, RcspProtocol.bytesToHex(chunk), "Chunk (${chunk.size}B)")
    val frames = reassembler.appendAndExtract(chunk)
    for (frame in frames) {
      _diagnostics.update { it.copy(packetCount = it.packetCount + 1) }
      val effect = RcspProtocol.inspectFrame(frame)
      if (effect.battery != null && effect.batteryParsed) {
        _batteryState.value = effect.battery
        _diagnostics.update { it.copy(batteryParsed = true) }
      }
      if (effect.ancResponseSeen) {
        _diagnostics.update { it.copy(ancResponseSeen = true) }
      }
      if (effect.detectedAncMode != null) {
        _ancMode.value = effect.detectedAncMode
      }
    }
  }

  private fun onNotificationsReady() {
    enqueueCommand(RcspProtocol.CMD_STATUS_QUERY, "Initial status query")
    enqueueCommand(RcspProtocol.CMD_SYSTEM_INFO, "Initial system info")
    startPeriodicPolling()
  }

  private fun startPeriodicPolling() {
    pollJob?.cancel()
    pollJob =
      scope.launch {
        while (isActive && _connectionState.value == BleConnectionState.CONNECTED) {
          delay(30_000L)
          if (_connectionState.value == BleConnectionState.CONNECTED) {
            enqueueCommand(RcspProtocol.CMD_STATUS_QUERY, "Periodic 30s poll")
          }
        }
      }
  }

  private fun handleDisconnection(reason: String) {
    pollJob?.cancel()
    connectTimeoutJob?.cancel()
    closeGattInternal()
    _connectionState.value = BleConnectionState.DISCONNECTED
    _diagnostics.update {
      it.copy(serviceFound = false, notificationsEnabled = false, lastError = reason)
    }
    appendHexLog(HexDirection.SYS, "--", reason)
    if (!userDisconnected) {
      scheduleReconnect()
    }
  }

  private fun scheduleReconnect() {
    if (userDisconnected || !isBluetoothEnabled() || !hasConnectPermission()) return
    reconnectJob?.cancel()
    val delays = longArrayOf(2_000L, 4_000L, 8_000L, 15_000L, 30_000L)
    val delayMs = delays[reconnectAttempt.coerceAtMost(delays.lastIndex)]
    reconnectAttempt++
    reconnectJob =
      scope.launch {
        delay(delayMs)
        if (!userDisconnected && _connectionState.value == BleConnectionState.DISCONNECTED) {
          val target = lastDevice ?: findBondedTat3020()
          if (target != null) {
            connectToDevice(target)
          }
        }
      }
  }

  fun disconnect() {
    userDisconnected = true
    reconnectJob?.cancel()
    pollJob?.cancel()
    stopScanInternal()
    closeGattInternal()
    _connectionState.value = BleConnectionState.DISCONNECTED
    _diagnostics.update { it.copy(serviceFound = false, notificationsEnabled = false) }
    appendHexLog(HexDirection.SYS, "--", "User disconnected")
  }

  @SuppressLint("MissingPermission")
  private fun closeGattInternal() {
    val gatt = bluetoothGatt
    bluetoothGatt = null
    txCharacteristic = null
    deviceNameCharacteristic = null
    if (gatt != null && hasConnectPermission()) {
      runCatching { gatt.disconnect() }
      runCatching { gatt.close() }
    }
  }

  @SuppressLint("MissingPermission")
  private fun performCharacteristicWrite(
    gatt: BluetoothGatt,
    char: BluetoothGattCharacteristic,
    data: ByteArray,
    noResponse: Boolean,
  ) {
    val writeType =
      if (noResponse) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
      else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      runCatching { gatt.writeCharacteristic(char, data, writeType) }
    } else {
      @Suppress("DEPRECATION")
      runCatching {
        char.writeType = writeType
        char.value = data
        gatt.writeCharacteristic(char)
      }
    }
  }

  @SuppressLint("MissingPermission")
  private fun writeDescriptorCompat(
    gatt: BluetoothGatt,
    descriptor: BluetoothGattDescriptor,
    value: ByteArray,
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      runCatching { gatt.writeDescriptor(descriptor, value) }
    } else {
      @Suppress("DEPRECATION")
      runCatching {
        descriptor.value = value
        gatt.writeDescriptor(descriptor)
      }
    }
  }

  fun enqueueCommand(data: ByteArray, note: String) {
    if (_connectionState.value != BleConnectionState.CONNECTED) {
      appendHexLog(HexDirection.SYS, RcspProtocol.bytesToHex(data), "Not connected: $note")
      return
    }
    writeQueue.trySend(WriteRequest(data, note))
  }

  fun setAncMode(mode: AncMode) {
    val cmd =
      when (mode) {
        AncMode.ANC -> RcspProtocol.CMD_ANC_ON
        AncMode.TRANSPARENCY -> RcspProtocol.CMD_ANC_TRANSPARENCY
        AncMode.OFF -> RcspProtocol.CMD_ANC_OFF
        AncMode.UNKNOWN -> return
      }
    _ancMode.value = mode
    enqueueCommand(cmd, "ANC -> ${mode.name}")
  }

  fun setGameMode(enabled: Boolean) {
    _gameMode.value = enabled
    enqueueCommand(
      if (enabled) RcspProtocol.CMD_GAME_MODE_ON else RcspProtocol.CMD_GAME_MODE_OFF,
      "Game mode -> $enabled",
    )
  }

  fun setFindRing(enabled: Boolean) {
    _ringState.value = enabled
    enqueueCommand(
      if (enabled) RcspProtocol.CMD_RING_ON else RcspProtocol.CMD_RING_OFF,
      "Find ring -> $enabled",
    )
  }

  fun queryStatus() {
    enqueueCommand(RcspProtocol.CMD_STATUS_QUERY, "Manual status query")
  }

  fun sendHexCommand(hex: String, note: String = "Custom hex"): Boolean {
    val bytes = RcspProtocol.hexToBytes(hex) ?: return false
    enqueueCommand(bytes, note)
    return true
  }

  @SuppressLint("MissingPermission")
  fun renameEarbuds(newName: String): Boolean {
    val trimmed = newName.trim()
    if (trimmed.isEmpty()) return false
    val gatt = bluetoothGatt ?: return false
    val nameChar = deviceNameCharacteristic ?: return false
    if (!hasConnectPermission()) return false
    performCharacteristicWrite(gatt, nameChar, trimmed.toByteArray(Charsets.UTF_8), noResponse = false)
    _deviceName.value = trimmed
    appendHexLog(HexDirection.TX, trimmed, "Renamed 0x2A00")
    return true
  }

  fun clearHexLog() {
    _hexLog.value = emptyList()
  }

  @SuppressLint("MissingPermission")
  fun saveLastKnownLocationSnapshot(): SavedLocation? {
    val hasFine =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val hasCoarse =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return null

    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers =
      listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
      )
    var best: Location? = null
    for (p in providers) {
      val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull()
      if (loc != null && (best == null || loc.time > best.time)) {
        best = loc
      }
    }
    val found = best ?: return null
    val saved = SavedLocation(found.latitude, found.longitude, System.currentTimeMillis())
    scope.launch { preferencesRepository.saveLocation(saved) }
    return saved
  }

  private fun appendHexLog(direction: HexDirection, hex: String, note: String) {
    val entry =
      HexLogEntry(
        id = logCounter.incrementAndGet(),
        timestamp = timeFormat.format(Date()),
        direction = direction,
        hex = hex,
        note = note,
      )
    _hexLog.update { current -> (listOf(entry) + current).take(100) }
  }
}

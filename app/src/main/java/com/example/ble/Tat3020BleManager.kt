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
  private val gattLock = Any()

  @Volatile private var bluetoothGatt: BluetoothGatt? = null
  @Volatile private var txCharacteristic: BluetoothGattCharacteristic? = null
  @Volatile private var deviceNameCharacteristic: BluetoothGattCharacteristic? = null
  @Volatile private var activeScanner: BluetoothLeScanner? = null

  private var scanTimeoutJob: Job? = null
  private var connectJob: Job? = null
  private var connectTimeoutJob: Job? = null
  private var mtuFallbackJob: Job? = null
  private var cccdFallbackJob: Job? = null
  private var pollJob: Job? = null
  private var reconnectJob: Job? = null

  @Volatile private var userDisconnected = false
  private var reconnectAttempt = 0
  private var consecutiveBondedFailures = 0
  private var lastScannedBleDevice: BluetoothDevice? = null
  private var lastDevice: BluetoothDevice? = null
  private var lastAttemptWasBonded = false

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
        delay(120L)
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

  @Volatile private var scanBondedAddress: String? = null
  private var scanPhaseTwoJob: Job? = null

  @SuppressLint("MissingPermission")
  fun connectOrScan(forceScan: Boolean = false, manualTap: Boolean = false) {
    synchronized(gattLock) {
      userDisconnected = false
      reconnectJob?.cancel()
      reconnectJob = null
      if (manualTap) {
        reconnectAttempt = 0
      }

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

      val state = _connectionState.value
      if (
        state == BleConnectionState.CONNECTED ||
          state == BleConnectionState.CONNECTING ||
          state == BleConnectionState.SCANNING
      ) {
        return
      }

      if (!forceScan) {
        val scanned = lastScannedBleDevice
        if (scanned != null) {
          lastAttemptWasBonded = false
          appendHexLog(HexDirection.SYS, scanned.address, "Connecting to last scanned BLE address")
          connectToDevice(scanned)
          return
        }

        val bonded = findBondedTat3020()
        if (bonded != null && consecutiveBondedFailures < 1) {
          val name = runCatching { bonded.name }.getOrNull()
          if (!name.isNullOrBlank()) _deviceName.value = name
          lastAttemptWasBonded = true
          appendHexLog(HexDirection.SYS, bonded.address, "Connecting to bonded device (TRANSPORT_LE)")
          connectToDevice(bonded)
          return
        }
      }

      startLeScan(adapter)
    }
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
    closeGattInternal()
    activeScanner = scanner
    scanBondedAddress = findBondedTat3020()?.address
    _connectionState.value = BleConnectionState.SCANNING
    _diagnostics.update { it.copy(lastError = null) }
    appendHexLog(
      HexDirection.SYS,
      scanBondedAddress ?: "0x05D6",
      "BLE scan (15s LOW_LATENCY) for 0x05D6 / TAT3020 / Philips",
    )

    val filters = mutableListOf(
      ScanFilter.Builder()
        .setManufacturerData(RcspProtocol.MANUFACTURER_ID, byteArrayOf(), byteArrayOf())
        .build(),
      ScanFilter.Builder().setDeviceName(RcspProtocol.DEFAULT_DEVICE_NAME).build(),
    )
    scanBondedAddress?.let { addr ->
      filters.add(ScanFilter.Builder().setDeviceAddress(addr).build())
    }
    val settings =
      ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()

    runCatching { scanner.startScan(filters, settings, scanCallback) }
      .onFailure { err ->
        activeScanner = null
        _connectionState.value = BleConnectionState.DISCONNECTED
        _diagnostics.update { it.copy(lastError = err.message) }
        appendHexLog(HexDirection.SYS, "--", "Scan start failed: ${err.message}")
        return
      }

    // Phase 2 at 7s: widen to unfiltered LOW_LATENCY matching in callback if hardware filters missed
    scanPhaseTwoJob =
      scope.launch {
        delay(7_000L)
        if (_connectionState.value == BleConnectionState.SCANNING && hasScanPermission()) {
          runCatching { scanner.stopScan(scanCallback) }
          delay(120L)
          if (_connectionState.value == BleConnectionState.SCANNING && hasScanPermission()) {
            appendHexLog(HexDirection.SYS, "SCAN", "Widening BLE scan (unfiltered match)")
            runCatching { scanner.startScan(null, settings, scanCallback) }
          }
        }
      }

    scanTimeoutJob =
      scope.launch {
        delay(15_000L)
        if (_connectionState.value == BleConnectionState.SCANNING) {
          stopScanInternal()
          _connectionState.value = BleConnectionState.DISCONNECTED
          // Allow alternating back to bonded device on future manual/backoff attempt
          consecutiveBondedFailures = 0
          appendHexLog(HexDirection.SYS, "--", "Scan timeout (15s), device not found")
          scheduleReconnect(preferScan = false)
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
        val matchesBondedAddr =
          scanBondedAddress != null && dev.address.equals(scanBondedAddress, ignoreCase = true)
        val matchesName =
          name.contains(RcspProtocol.TARGET_NAME_KEYWORD, ignoreCase = true) ||
            name.contains("Philips", ignoreCase = true)

        if (hasManufacturer || matchesBondedAddr || matchesName) {
          stopScanInternal()
          if (name.isNotBlank()) _deviceName.value = name
          lastScannedBleDevice = dev
          lastAttemptWasBonded = false
          consecutiveBondedFailures = 0
          appendHexLog(HexDirection.SYS, dev.address, "Found BLE ad ($name), connecting")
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
    scanPhaseTwoJob?.cancel()
    scanPhaseTwoJob = null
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
    connectJob?.cancel()
    connectTimeoutJob?.cancel()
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

    // Pace GATT open after closing any prior instance so One UI frees the client slot cleanly
    connectJob =
      scope.launch {
        delay(450L)
        if (userDisconnected || _connectionState.value != BleConnectionState.CONNECTING) {
          return@launch
        }
        if (!hasConnectPermission()) return@launch

        connectTimeoutJob?.cancel()
        connectTimeoutJob =
          scope.launch {
            delay(12_000L)
            if (_connectionState.value == BleConnectionState.CONNECTING) {
              appendHexLog(HexDirection.SYS, device.address, "Connect timeout (12s)")
              handleDisconnection(bluetoothGatt, "Connect timeout", likelyAddressMismatch = true)
            }
          }

        val gatt =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
          } else {
            device.connectGatt(context, false, gattCallback)
          }

        synchronized(gattLock) {
          if (gatt == null) {
            handleDisconnection(null, "connectGatt returned null", likelyAddressMismatch = true)
          } else {
            bluetoothGatt = gatt
          }
        }
      }
  }

  private val gattCallback =
    object : BluetoothGattCallback() {
      @SuppressLint("MissingPermission")
      override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (gatt !== bluetoothGatt) {
          // Ignore stale callbacks from previously closed GATT handles
          runCatching { gatt.close() }
          return
        }

        if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
          connectTimeoutJob?.cancel()
          reconnectAttempt = 0
          consecutiveBondedFailures = 0
          _connectionState.value = BleConnectionState.CONNECTED
          appendHexLog(HexDirection.SYS, gatt.device.address, "GATT connected -> pacing MTU 517")
          saveLastKnownLocationSnapshot()

          mtuFallbackJob?.cancel()
          scope.launch {
            delay(300L)
            if (gatt !== bluetoothGatt || !hasConnectPermission()) return@launch
            val mtuRequested = runCatching { gatt.requestMtu(517) }.getOrDefault(false)
            if (!mtuRequested) {
              appendHexLog(HexDirection.SYS, "--", "requestMtu returned false -> discoverServices()")
              gatt.discoverServices()
            } else {
              mtuFallbackJob =
                scope.launch {
                  delay(3_000L)
                  if (gatt === bluetoothGatt && _diagnostics.value.mtu == 23 && hasConnectPermission()) {
                    appendHexLog(HexDirection.SYS, "--", "MTU callback timeout -> discoverServices()")
                    gatt.discoverServices()
                  }
                }
            }
          }
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
          connectTimeoutJob?.cancel()
          saveLastKnownLocationSnapshot()
          val mismatch = status == 147 || status == 133 || status == 8 || status == 19
          handleDisconnection(
            gatt,
            "Disconnected (status=$status, state=$newState)",
            likelyAddressMismatch = mismatch,
          )
        }
      }

      @SuppressLint("MissingPermission")
      override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
        if (gatt !== bluetoothGatt) return
        mtuFallbackJob?.cancel()
        _diagnostics.update { it.copy(mtu = mtu) }
        appendHexLog(HexDirection.SYS, "$mtu", "MTU=$mtu (status=$status) -> discoverServices()")
        scope.launch {
          delay(150L)
          if (gatt === bluetoothGatt && hasConnectPermission()) {
            gatt.discoverServices()
          }
        }
      }

      @SuppressLint("MissingPermission")
      override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        if (gatt !== bluetoothGatt) return
        if (status != BluetoothGatt.GATT_SUCCESS) {
          _diagnostics.update { it.copy(lastError = "Service discovery failed ($status)") }
          appendHexLog(HexDirection.SYS, "--", "Service discovery failed status=$status")
          return
        }

        val gapService = gatt.getService(RcspProtocol.SERVICE_GENERIC_ACCESS)
        deviceNameCharacteristic = gapService?.getCharacteristic(RcspProtocol.CHAR_DEVICE_NAME)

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
            cccdFallbackJob?.cancel()
            cccdFallbackJob =
              scope.launch {
                delay(3_000L)
                if (gatt === bluetoothGatt && !_diagnostics.value.notificationsEnabled) {
                  appendHexLog(HexDirection.SYS, "0x2902", "CCCD callback timeout; proceeding")
                  onNotificationsReady(gatt)
                }
              }
          } else {
            onNotificationsReady(gatt)
          }
        }
      }

      override fun onDescriptorWrite(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        status: Int,
      ) {
        if (gatt !== bluetoothGatt) return
        if (descriptor.uuid == RcspProtocol.DESC_CCCD) {
          cccdFallbackJob?.cancel()
          val ok = status == BluetoothGatt.GATT_SUCCESS
          _diagnostics.update { it.copy(notificationsEnabled = ok) }
          appendHexLog(
            HexDirection.SYS,
            "0x2902",
            if (ok) "Notifications enabled" else "CCCD write failed ($status)",
          )
          if (ok) {
            onNotificationsReady(gatt)
          }
        }
      }

      @Deprecated("Deprecated in API 33")
      override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        status: Int,
      ) {
        if (gatt !== bluetoothGatt) return
        @Suppress("DEPRECATION")
        handleCharacteristicRead(characteristic, characteristic.value ?: byteArrayOf(), status)
      }

      override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int,
      ) {
        if (gatt !== bluetoothGatt) return
        handleCharacteristicRead(characteristic, value, status)
      }

      @Deprecated("Deprecated in API 33")
      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
      ) {
        if (gatt !== bluetoothGatt) return
        @Suppress("DEPRECATION")
        handleCharacteristicNotify(characteristic.value ?: byteArrayOf())
      }

      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
      ) {
        if (gatt !== bluetoothGatt) return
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
    val rawHex = RcspProtocol.bytesToHex(chunk)
    val frames = reassembler.appendAndExtract(chunk)
    if (frames.isEmpty()) {
      appendHexLog(HexDirection.RX, rawHex, "Raw chunk (${chunk.size}B)")
      return
    }
    for (frame in frames) {
      val frameHex = RcspProtocol.bytesToHex(frame.rawBytes)
      appendHexLog(
        HexDirection.RX,
        frameHex,
        String.format(Locale.US, "Frame op=0x%02X len=%d", frame.opcode, frame.payload.size),
      )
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

  @SuppressLint("MissingPermission")
  private fun onNotificationsReady(gatt: BluetoothGatt) {
    scope.launch {
      delay(150L)
      if (gatt !== bluetoothGatt || _connectionState.value != BleConnectionState.CONNECTED) {
        return@launch
      }
      val nameChar = deviceNameCharacteristic
      if (nameChar != null && hasConnectPermission()) {
        runCatching { gatt.readCharacteristic(nameChar) }
        delay(150L)
      }
      enqueueCommand(RcspProtocol.CMD_STATUS_QUERY, "Initial status query")
      enqueueCommand(RcspProtocol.CMD_SYSTEM_INFO, "Initial system info")
      startPeriodicPolling()
    }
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

  private fun handleDisconnection(
    sourceGatt: BluetoothGatt?,
    reason: String,
    likelyAddressMismatch: Boolean = false,
  ) {
    synchronized(gattLock) {
      if (sourceGatt != null && bluetoothGatt != null && sourceGatt !== bluetoothGatt) {
        return
      }
      pollJob?.cancel()
      connectJob?.cancel()
      connectTimeoutJob?.cancel()
      mtuFallbackJob?.cancel()
      cccdFallbackJob?.cancel()
      closeGattInternal()

      _connectionState.value = BleConnectionState.DISCONNECTED
      _ancMode.value = AncMode.UNKNOWN
      _gameMode.value = false
      _ringState.value = false
      _batteryState.value = BatteryState()
      _diagnostics.update {
        it.copy(serviceFound = false, notificationsEnabled = false, lastError = reason)
      }

      if (likelyAddressMismatch && lastAttemptWasBonded) {
        consecutiveBondedFailures++
        lastScannedBleDevice = null
        appendHexLog(
          HexDirection.SYS,
          "--",
          "$reason -> switching to BLE scan fallback",
        )
      } else {
        if (likelyAddressMismatch) {
          lastScannedBleDevice = null
        }
        appendHexLog(HexDirection.SYS, "--", reason)
      }

      if (!userDisconnected) {
        scheduleReconnect(preferScan = likelyAddressMismatch)
      }
    }
  }

  private fun scheduleReconnect(preferScan: Boolean = false) {
    if (userDisconnected || !isBluetoothEnabled() || !hasConnectPermission()) return
    reconnectJob?.cancel()
    val delays = longArrayOf(1_500L, 3_000L, 5_000L, 10_000L, 15_000L)
    val delayMs = delays[reconnectAttempt.coerceAtMost(delays.lastIndex)]
    reconnectAttempt++
    reconnectJob =
      scope.launch {
        delay(delayMs)
        if (!userDisconnected && _connectionState.value == BleConnectionState.DISCONNECTED) {
          if (preferScan || consecutiveBondedFailures > 0) {
            connectOrScan(forceScan = true)
          } else {
            connectOrScan(forceScan = false)
          }
        }
      }
  }

  fun disconnect() {
    synchronized(gattLock) {
      userDisconnected = true
      reconnectJob?.cancel()
      pollJob?.cancel()
      connectJob?.cancel()
      connectTimeoutJob?.cancel()
      mtuFallbackJob?.cancel()
      cccdFallbackJob?.cancel()
      stopScanInternal()
      closeGattInternal()
      _connectionState.value = BleConnectionState.DISCONNECTED
      _ancMode.value = AncMode.UNKNOWN
      _gameMode.value = false
      _ringState.value = false
      _batteryState.value = BatteryState()
      _diagnostics.update { it.copy(serviceFound = false, notificationsEnabled = false) }
      appendHexLog(HexDirection.SYS, "--", "User disconnected")
    }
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

  fun enqueueCommand(data: ByteArray, note: String): Boolean {
    if (_connectionState.value != BleConnectionState.CONNECTED) {
      appendHexLog(HexDirection.SYS, RcspProtocol.bytesToHex(data), "Not connected: $note")
      return false
    }
    writeQueue.trySend(WriteRequest(data, note))
    return true
  }

  fun setAncMode(mode: AncMode): Boolean {
    if (_connectionState.value != BleConnectionState.CONNECTED) {
      appendHexLog(HexDirection.SYS, "--", "ANC ${mode.name} ignored (BLE disconnected)")
      return false
    }
    val cmd =
      when (mode) {
        AncMode.ANC -> RcspProtocol.CMD_ANC_ON
        AncMode.TRANSPARENCY -> RcspProtocol.CMD_ANC_TRANSPARENCY
        AncMode.OFF -> RcspProtocol.CMD_ANC_OFF
        AncMode.UNKNOWN -> return false
      }
    _ancMode.value = mode
    return enqueueCommand(cmd, "ANC -> ${mode.name}")
  }

  fun setGameMode(enabled: Boolean): Boolean {
    if (_connectionState.value != BleConnectionState.CONNECTED) {
      appendHexLog(HexDirection.SYS, "--", "Game mode ignored (BLE disconnected)")
      return false
    }
    _gameMode.value = enabled
    return enqueueCommand(
      if (enabled) RcspProtocol.CMD_GAME_MODE_ON else RcspProtocol.CMD_GAME_MODE_OFF,
      "Game mode -> $enabled",
    )
  }

  fun setFindRing(enabled: Boolean): Boolean {
    if (_connectionState.value != BleConnectionState.CONNECTED) {
      appendHexLog(HexDirection.SYS, "--", "Find ring ignored (BLE disconnected)")
      return false
    }
    _ringState.value = enabled
    return enqueueCommand(
      if (enabled) RcspProtocol.CMD_RING_ON else RcspProtocol.CMD_RING_OFF,
      "Find ring -> $enabled",
    )
  }

  fun queryStatus() {
    enqueueCommand(RcspProtocol.CMD_STATUS_QUERY, "Manual status query")
  }

  fun queryNow() {
    enqueueCommand(RcspProtocol.CMD_STATUS_QUERY, "Query Now: Status (0x03)")
    enqueueCommand(RcspProtocol.CMD_SYSTEM_INFO, "Query Now: SysInfo (0x07)")
  }

  fun sendHexCommand(hex: String, note: String = "Custom hex"): Boolean {
    val bytes = RcspProtocol.hexToBytes(hex) ?: return false
    return enqueueCommand(bytes, note)
  }

  @SuppressLint("MissingPermission")
  fun renameEarbuds(newName: String): Boolean {
    val trimmed = newName.trim()
    if (trimmed.isEmpty()) return false
    if (_connectionState.value != BleConnectionState.CONNECTED) return false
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

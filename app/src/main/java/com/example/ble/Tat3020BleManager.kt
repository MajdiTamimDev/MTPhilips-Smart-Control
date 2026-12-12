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
import android.bluetooth.BluetoothSocket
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
import com.example.model.TransportType
import java.io.IOException
import java.io.OutputStream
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

/**
 * Dual-Transport RCSP Engine for Philips TAT3020:
 * 1. Primary: Classic Bluetooth RFCOMM / SPP (UUID 00001101-...) with channel-1 reflection fallback.
 *    Avoids BR/EDR + BLE single-radio coexistence disconnects (status=147 / status=19) on One UI.
 * 2. Secondary: Clean, non-looping BLE GATT (0xAE00 / 0xAE01 / 0xAE02) fallback with zero thrashing.
 */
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
  private val transportLock = Any()

  @Volatile private var sppSocket: BluetoothSocket? = null
  @Volatile private var sppOut: OutputStream? = null
  @Volatile private var bluetoothGatt: BluetoothGatt? = null
  @Volatile private var txCharacteristic: BluetoothGattCharacteristic? = null
  @Volatile private var deviceNameCharacteristic: BluetoothGattCharacteristic? = null
  @Volatile private var activeScanner: BluetoothLeScanner? = null
  @Volatile private var scanBondedAddress: String? = null
  @Volatile private var userDisconnected = false

  private var connectOrchestratorJob: Job? = null
  private var sppReaderJob: Job? = null
  private var scanTimeoutJob: Job? = null
  private var connectTimeoutJob: Job? = null
  private var mtuFallbackJob: Job? = null
  private var cccdFallbackJob: Job? = null
  private var pollJob: Job? = null

  private val _connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
  val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

  private val _activeTransport = MutableStateFlow(TransportType.NONE)
  val activeTransport: StateFlow<TransportType> = _activeTransport.asStateFlow()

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
        if (_connectionState.value == BleConnectionState.CONNECTED) {
          when (_activeTransport.value) {
            TransportType.SPP -> {
              val out = sppOut
              val sock = sppSocket
              if (out != null && sock != null && sock.isConnected) {
                val writeRes =
                  runCatching {
                    synchronized(out) {
                      out.write(req.data)
                      out.flush()
                    }
                  }
                if (writeRes.isSuccess) {
                  appendHexLog(HexDirection.TX, RcspProtocol.bytesToHex(req.data), "${req.note} [SPP]")
                } else {
                  val err = writeRes.exceptionOrNull()?.message ?: "SPP write failed"
                  appendHexLog(HexDirection.SYS, "--", err)
                  handleDisconnection(reason = err)
                }
              }
            }

            TransportType.BLE -> {
              val gatt = bluetoothGatt
              val tx = txCharacteristic
              if (gatt != null && tx != null && hasConnectPermission()) {
                performCharacteristicWrite(gatt, tx, req.data, noResponse = true)
                appendHexLog(HexDirection.TX, RcspProtocol.bytesToHex(req.data), "${req.note} [BLE]")
              }
            }

            TransportType.NONE -> Unit
          }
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
      ?: bonded.firstOrNull { dev ->
        val name = runCatching { dev.name }.getOrNull() ?: ""
        name.contains("Philips", ignoreCase = true)
      }
  }

  @SuppressLint("MissingPermission")
  fun connectOrScan(forceScan: Boolean = false, @Suppress("UNUSED_PARAMETER") manualTap: Boolean = false) {
    synchronized(transportLock) {
      userDisconnected = false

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

      stopScanInternal()
      closeSppInternal()
      closeGattInternal()
      reassembler.clear()

      _connectionState.value = BleConnectionState.CONNECTING
      _activeTransport.value = TransportType.NONE

      val bonded = findBondedTat3020()
      if (bonded != null) {
        val bondedName = runCatching { bonded.name }.getOrNull()
        if (!bondedName.isNullOrBlank()) _deviceName.value = bondedName
      }

      connectOrchestratorJob?.cancel()
      connectOrchestratorJob =
        scope.launch {
          if (!forceScan && bonded != null) {
            appendHexLog(
              HexDirection.SYS,
              bonded.address,
              "Primary transport: trying Classic RFCOMM/SPP",
            )
            val sppOk = tryConnectSpp(adapter, bonded)
            if (sppOk) return@launch

            if (userDisconnected) return@launch
            appendHexLog(
              HexDirection.SYS,
              bonded.address,
              "SPP unavailable -> falling back once to clean BLE GATT",
            )
          }

          // Secondary transport: check already-connected GATT profile devices first
          val connectedGattDev = findAlreadyConnectedGattDevice(bonded?.address)
          if (connectedGattDev != null) {
            appendHexLog(
              HexDirection.SYS,
              connectedGattDev.address,
              "Found active GATT profile device -> opening clean LE link",
            )
            openSingleBleGatt(connectedGattDev)
            return@launch
          }

          if (!forceScan && bonded != null) {
            openSingleBleGatt(bonded)
          } else {
            startSingleBleScan(adapter, bonded?.address)
          }
        }
    }
  }

  @SuppressLint("MissingPermission")
  private suspend fun tryConnectSpp(adapter: BluetoothAdapter, device: BluetoothDevice): Boolean {
    if (!hasConnectPermission() || userDisconnected) return false
    // Required before RFCOMM connect: cancel any ongoing discovery, never startDiscovery()
    runCatching { adapter.cancelDiscovery() }
    delay(100L)

    _diagnostics.update {
      BleDiagnostics(
        activeTransport = TransportType.NONE,
        serviceFound = false,
        notificationsEnabled = false,
        packetCount = it.packetCount,
        batteryParsed = it.batteryParsed,
        ancResponseSeen = it.ancResponseSeen,
        mtu = 512,
        deviceAddress = device.address,
        lastError = null,
      )
    }

    var socket: BluetoothSocket? = null
    var sppMethod = "SPP Secure"
    var lastErr: String? = null

    // Attempt 1: Standard secure SPP UUID RFCOMM socket
    try {
      socket = device.createRfcommSocketToServiceRecord(RcspProtocol.SPP_UUID)
      socket.connect()
    } catch (e: Exception) {
      lastErr = e.message ?: "SPP secure connect failed"
      runCatching { socket?.close() }
      socket = null
    }

    // Attempt 2: Insecure SPP UUID RFCOMM socket (handles One UI SDP/auth quirks)
    if (socket == null && !userDisconnected) {
      appendHexLog(HexDirection.SYS, device.address, "SPP secure failed ($lastErr) -> trying SPP insecure")
      try {
        socket = device.createInsecureRfcommSocketToServiceRecord(RcspProtocol.SPP_UUID)
        socket.connect()
        sppMethod = "SPP Insecure"
      } catch (e: Exception) {
        lastErr = e.message ?: "SPP insecure connect failed"
        runCatching { socket?.close() }
        socket = null
      }
    }

    // Attempt 3: Reflection fallback to RFCOMM channel 1
    if (socket == null && !userDisconnected) {
      appendHexLog(HexDirection.SYS, device.address, "SPP insecure failed ($lastErr) -> trying ch1 fallback")
      try {
        val method =
          device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        val fallback = method.invoke(device, 1) as? BluetoothSocket
        if (fallback != null) {
          fallback.connect()
          socket = fallback
          sppMethod = "RFCOMM ch1"
        }
      } catch (e: Exception) {
        lastErr = e.cause?.message ?: e.message ?: "RFCOMM ch1 failed"
        runCatching { socket?.close() }
        socket = null
      }
    }

    val connectedSocket = socket
    if (connectedSocket == null || !connectedSocket.isConnected || userDisconnected) {
      runCatching { connectedSocket?.close() }
      _diagnostics.update { it.copy(lastError = lastErr) }
      return false
    }

    val outStream =
      runCatching { connectedSocket.outputStream }.getOrNull()
    val inStream =
      runCatching { connectedSocket.inputStream }.getOrNull()
    if (outStream == null || inStream == null) {
      runCatching { connectedSocket.close() }
      return false
    }

    synchronized(transportLock) {
      if (userDisconnected) {
        runCatching { connectedSocket.close() }
        return false
      }
      sppSocket = connectedSocket
      sppOut = outStream
      _activeTransport.value = TransportType.SPP
      _connectionState.value = BleConnectionState.CONNECTED
      _diagnostics.update {
        it.copy(
          activeTransport = TransportType.SPP,
          serviceFound = true,
          notificationsEnabled = true,
          mtu = 512,
          deviceAddress = device.address,
          lastError = null,
        )
      }
    }

    appendHexLog(HexDirection.SYS, device.address, "Connected via Classic SPP ($sppMethod)")
    saveLastKnownLocationSnapshot()

    startSppReaderLoop(connectedSocket, inStream)
    delay(150L)
    if (_connectionState.value == BleConnectionState.CONNECTED && _activeTransport.value == TransportType.SPP) {
      enqueueCommand(RcspProtocol.CMD_STATUS_QUERY, "Initial status query")
      enqueueCommand(RcspProtocol.CMD_SYSTEM_INFO, "Initial system info")
      startPeriodicPolling()
    }
    return true
  }

  private fun isFatalSocketCloseError(msg: String?): Boolean {
    val m = msg.orEmpty().lowercase(Locale.US)
    return m.contains("closed") ||
      m.contains("broken pipe") ||
      m.contains("connection reset") ||
      m.contains("bad file") ||
      m.contains("not connected") ||
      m.contains("read return: -1")
  }

  private fun startSppReaderLoop(socket: BluetoothSocket, inStream: java.io.InputStream) {
    sppReaderJob?.cancel()
    sppReaderJob =
      scope.launch {
        val buffer = ByteArray(1024)
        var consecutiveEof = 0
        var transientLogged = false
        try {
          while (isActive && !userDisconnected && socket === sppSocket && socket.isConnected) {
            try {
              val bytesRead = inStream.read(buffer)
              if (bytesRead > 0) {
                consecutiveEof = 0
                transientLogged = false
                val chunk = buffer.copyOf(bytesRead)
                handleIncomingBytes(chunk, sourceTag = "SPP")
              } else if (bytesRead == 0) {
                // Non-fatal 0-byte read; keep SPP link alive
                delay(25L)
              } else {
                // bytesRead < 0 (-1): only tear down if socket disconnected or repeated EOF
                consecutiveEof++
                if (!socket.isConnected || consecutiveEof >= 3) {
                  appendHexLog(HexDirection.SYS, "--", "SPP stream EOF (connected=${socket.isConnected})")
                  break
                }
                delay(120L)
              }
            } catch (e: IOException) {
              if (userDisconnected || socket !== sppSocket) break
              val msg = e.message ?: "IO error"
              if (!socket.isConnected || isFatalSocketCloseError(msg)) {
                appendHexLog(HexDirection.SYS, "--", "SPP closed: $msg")
                break
              }
              // Transient timeout / non-fatal read hiccup while socket stays connected
              if (!transientLogged) {
                transientLogged = true
                appendHexLog(HexDirection.SYS, "--", "SPP transient read notice: $msg")
              }
              delay(150L)
            }
          }
        } finally {
          if (!userDisconnected && socket === sppSocket && _activeTransport.value == TransportType.SPP) {
            handleDisconnection(reason = "SPP connection closed")
          }
        }
      }
  }

  @SuppressLint("MissingPermission")
  private fun findAlreadyConnectedGattDevice(bondedAddress: String?): BluetoothDevice? {
    if (!hasConnectPermission()) return null
    val gattDevices = runCatching { bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT) }.getOrNull()
      ?: return null
    return gattDevices.firstOrNull { dev ->
      val name = runCatching { dev.name }.getOrNull() ?: ""
      val matchAddr = bondedAddress != null && dev.address.equals(bondedAddress, ignoreCase = true)
      val matchName =
        name.contains(RcspProtocol.TARGET_NAME_KEYWORD, ignoreCase = true) ||
          name.contains("Philips", ignoreCase = true)
      matchAddr || matchName
    }
  }

  @SuppressLint("MissingPermission")
  private fun startSingleBleScan(adapter: BluetoothAdapter, bondedAddress: String?) {
    if (!hasScanPermission()) {
      _connectionState.value = BleConnectionState.DISCONNECTED
      _activeTransport.value = TransportType.NONE
      _diagnostics.update { it.copy(lastError = "Missing BLUETOOTH_SCAN permission") }
      appendHexLog(HexDirection.SYS, "--", "Missing BLUETOOTH_SCAN permission")
      return
    }
    val scanner = adapter.bluetoothLeScanner
    if (scanner == null) {
      _connectionState.value = BleConnectionState.DISCONNECTED
      _activeTransport.value = TransportType.NONE
      _diagnostics.update { it.copy(lastError = "BLE Scanner unavailable") }
      return
    }

    stopScanInternal()
    closeGattInternal()
    activeScanner = scanner
    scanBondedAddress = bondedAddress
    _connectionState.value = BleConnectionState.SCANNING
    _activeTransport.value = TransportType.NONE
    _diagnostics.update { it.copy(lastError = null) }
    appendHexLog(
      HexDirection.SYS,
      bondedAddress ?: "0x05D6",
      "Clean BLE scan (10s LOW_LATENCY) for TAT3020",
    )

    val filters = mutableListOf(
      ScanFilter.Builder()
        .setManufacturerData(RcspProtocol.MANUFACTURER_ID, byteArrayOf(), byteArrayOf())
        .build(),
      ScanFilter.Builder().setDeviceName(RcspProtocol.DEFAULT_DEVICE_NAME).build(),
    )
    bondedAddress?.let { addr ->
      filters.add(ScanFilter.Builder().setDeviceAddress(addr).build())
    }
    val settings =
      ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()

    runCatching { scanner.startScan(filters, settings, scanCallback) }
      .onFailure { err ->
        activeScanner = null
        _connectionState.value = BleConnectionState.DISCONNECTED
        _diagnostics.update { it.copy(lastError = err.message) }
        appendHexLog(HexDirection.SYS, "--", "BLE scan start failed: ${err.message}")
        return
      }

    scanTimeoutJob =
      scope.launch {
        delay(10_000L)
        if (_connectionState.value == BleConnectionState.SCANNING) {
          stopScanInternal()
          _connectionState.value = BleConnectionState.DISCONNECTED
          _activeTransport.value = TransportType.NONE
          _diagnostics.update { it.copy(lastError = "BLE scan timeout (10s)") }
          appendHexLog(HexDirection.SYS, "--", "BLE scan timeout (10s) -> waiting for tap")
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
          appendHexLog(HexDirection.SYS, dev.address, "BLE found ($name) -> opening single LE GATT")
          scope.launch { openSingleBleGatt(dev) }
        }
      }

      override fun onScanFailed(errorCode: Int) {
        stopScanInternal()
        _connectionState.value = BleConnectionState.DISCONNECTED
        _activeTransport.value = TransportType.NONE
        _diagnostics.update { it.copy(lastError = "BLE scan failed ($errorCode)") }
        appendHexLog(HexDirection.SYS, "--", "BLE scan failed code=$errorCode")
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
  private suspend fun openSingleBleGatt(device: BluetoothDevice) {
    if (!hasConnectPermission() || userDisconnected) return
    connectTimeoutJob?.cancel()
    closeGattInternal()
    reassembler.clear()

    _connectionState.value = BleConnectionState.CONNECTING
    _activeTransport.value = TransportType.NONE
    _diagnostics.update {
      BleDiagnostics(
        activeTransport = TransportType.NONE,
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

    delay(350L)
    if (userDisconnected || _connectionState.value != BleConnectionState.CONNECTING) return
    if (!hasConnectPermission()) return

    connectTimeoutJob =
      scope.launch {
        delay(10_000L)
        if (_connectionState.value == BleConnectionState.CONNECTING) {
          appendHexLog(HexDirection.SYS, device.address, "BLE GATT connect timeout (10s) -> stopped")
          handleDisconnection(sourceGatt = bluetoothGatt, reason = "BLE connect timeout")
        }
      }

    val gatt =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
      } else {
        device.connectGatt(context, false, gattCallback)
      }

    synchronized(transportLock) {
      if (gatt == null) {
        handleDisconnection(sourceGatt = null, reason = "connectGatt returned null")
      } else {
        bluetoothGatt = gatt
      }
    }
  }

  private val gattCallback =
    object : BluetoothGattCallback() {
      @SuppressLint("MissingPermission")
      override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (gatt !== bluetoothGatt) {
          runCatching { gatt.disconnect() }
          runCatching { gatt.close() }
          return
        }

        if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
          connectTimeoutJob?.cancel()
          _activeTransport.value = TransportType.BLE
          _connectionState.value = BleConnectionState.CONNECTED
          _diagnostics.update { it.copy(activeTransport = TransportType.BLE, lastError = null) }
          appendHexLog(HexDirection.SYS, gatt.device.address, "BLE GATT connected -> MTU 517")
          saveLastKnownLocationSnapshot()

          mtuFallbackJob?.cancel()
          scope.launch {
            delay(250L)
            if (gatt !== bluetoothGatt || !hasConnectPermission()) return@launch
            val mtuRequested = runCatching { gatt.requestMtu(517) }.getOrDefault(false)
            if (!mtuRequested) {
              gatt.discoverServices()
            } else {
              mtuFallbackJob =
                scope.launch {
                  delay(3_000L)
                  if (gatt === bluetoothGatt && _diagnostics.value.mtu == 23 && hasConnectPermission()) {
                    gatt.discoverServices()
                  }
                }
            }
          }
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
          connectTimeoutJob?.cancel()
          saveLastKnownLocationSnapshot()
          // Clean close once with zero thrashing loops
          handleDisconnection(
            sourceGatt = gatt,
            reason = "BLE disconnected (status=$status, state=$newState) · tap to retry",
          )
        }
      }

      @SuppressLint("MissingPermission")
      override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
        if (gatt !== bluetoothGatt) return
        mtuFallbackJob?.cancel()
        _diagnostics.update { it.copy(mtu = mtu) }
        appendHexLog(HexDirection.SYS, "$mtu", "BLE MTU=$mtu (status=$status)")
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
          appendHexLog(HexDirection.SYS, "--", "Control service 0xAE00 missing")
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
                delay(2_500L)
                if (gatt === bluetoothGatt && !_diagnostics.value.notificationsEnabled) {
                  onBleNotificationsReady(gatt)
                }
              }
          } else {
            onBleNotificationsReady(gatt)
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
            if (ok) "BLE Notifications enabled" else "CCCD write failed ($status)",
          )
          if (ok) {
            onBleNotificationsReady(gatt)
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
        handleIncomingBytes(characteristic.value ?: byteArrayOf(), sourceTag = "BLE")
      }

      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
      ) {
        if (gatt !== bluetoothGatt) return
        handleIncomingBytes(value, sourceTag = "BLE")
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

  private fun handleIncomingBytes(chunk: ByteArray, sourceTag: String) {
    if (chunk.isEmpty()) return
    val rawHex = RcspProtocol.bytesToHex(chunk)
    appendHexLog(HexDirection.RX, rawHex, "$sourceTag ${chunk.size}B")

    val frames = reassembler.appendAndExtract(chunk)
    // Count every incoming RX chunk (even partial or non-FE DC BA bytes) so RX count & LAST RX always surface activity
    _diagnostics.update { it.copy(packetCount = it.packetCount + frames.size.coerceAtLeast(1)) }

    for (frame in frames) {
      val frameHex = RcspProtocol.bytesToHex(frame.rawBytes)
      if (frameHex != rawHex) {
        appendHexLog(
          HexDirection.RX,
          frameHex,
          String.format(Locale.US, "$sourceTag Frame op=0x%02X len=%d", frame.opcode, frame.payload.size),
        )
      }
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
  private fun onBleNotificationsReady(gatt: BluetoothGatt) {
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
    sourceGatt: BluetoothGatt? = null,
    reason: String,
  ) {
    synchronized(transportLock) {
      if (sourceGatt != null && bluetoothGatt != null && sourceGatt !== bluetoothGatt) {
        return
      }
      pollJob?.cancel()
      connectTimeoutJob?.cancel()
      mtuFallbackJob?.cancel()
      cccdFallbackJob?.cancel()
      sppReaderJob?.cancel()
      closeSppInternal()
      closeGattInternal()

      _connectionState.value = BleConnectionState.DISCONNECTED
      _activeTransport.value = TransportType.NONE
      _ancMode.value = AncMode.UNKNOWN
      _gameMode.value = false
      _ringState.value = false
      _batteryState.value = BatteryState()
      _diagnostics.update {
        it.copy(
          activeTransport = TransportType.NONE,
          serviceFound = false,
          notificationsEnabled = false,
          lastError = reason,
        )
      }
      appendHexLog(HexDirection.SYS, "--", reason)
    }
  }

  fun disconnect() {
    synchronized(transportLock) {
      userDisconnected = true
      connectOrchestratorJob?.cancel()
      pollJob?.cancel()
      connectTimeoutJob?.cancel()
      mtuFallbackJob?.cancel()
      cccdFallbackJob?.cancel()
      sppReaderJob?.cancel()
      stopScanInternal()
      closeSppInternal()
      closeGattInternal()
      _connectionState.value = BleConnectionState.DISCONNECTED
      _activeTransport.value = TransportType.NONE
      _ancMode.value = AncMode.UNKNOWN
      _gameMode.value = false
      _ringState.value = false
      _batteryState.value = BatteryState()
      _diagnostics.update {
        it.copy(
          activeTransport = TransportType.NONE,
          serviceFound = false,
          notificationsEnabled = false,
        )
      }
      appendHexLog(HexDirection.SYS, "--", "User disconnected")
    }
  }

  private fun closeSppInternal() {
    val out = sppOut
    val sock = sppSocket
    sppOut = null
    sppSocket = null
    if (out != null) runCatching { out.close() }
    if (sock != null) runCatching { sock.close() }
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
    if (_connectionState.value != BleConnectionState.CONNECTED || _activeTransport.value == TransportType.NONE) {
      appendHexLog(HexDirection.SYS, RcspProtocol.bytesToHex(data), "Not connected: $note")
      return false
    }
    writeQueue.trySend(WriteRequest(data, note))
    return true
  }

  fun setAncMode(mode: AncMode): Boolean {
    if (_connectionState.value != BleConnectionState.CONNECTED) {
      appendHexLog(HexDirection.SYS, "--", "ANC ${mode.name} ignored (disconnected)")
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
      appendHexLog(HexDirection.SYS, "--", "Game mode ignored (disconnected)")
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
      appendHexLog(HexDirection.SYS, "--", "Find ring ignored (disconnected)")
      return false
    }
    _ringState.value = enabled
    return enqueueCommand(
      if (enabled) RcspProtocol.CMD_RING_ON else RcspProtocol.CMD_RING_OFF,
      "Find ring -> $enabled",
    )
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
    val gatt = bluetoothGatt
    val nameChar = deviceNameCharacteristic
    if (gatt == null || nameChar == null || !hasConnectPermission()) {
      appendHexLog(HexDirection.SYS, trimmed, "Rename 0x2A00 requires active BLE GATT handle")
      return false
    }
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

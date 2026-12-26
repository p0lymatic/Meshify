package com.polymatic.meshify.mesh

import android.annotation.SuppressLint
import android.Manifest
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.polymatic.meshify.debug.BleDebugLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

// Prefer acknowledged writes. MeshCore ESP32 and RP2040 only advertise PROPERTY_WRITE.
internal fun nusWriteType(properties: Int): Int? = when {
    properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0 ->
        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0 ->
        BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
    else -> null
}

data class BleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val hasNordicUart: Boolean,
    val hasKnownName: Boolean,
    val advertisedServices: String,
    val device: BluetoothDevice,
) {
    /** Device is likely MeshCore-compatible (advertises NUS or has a known firmware name prefix). */
    val isMeshCore: Boolean get() = hasNordicUart || hasKnownName
}

sealed interface BleState {
    data object Idle : BleState
    data object Scanning : BleState
    data class Connecting(val name: String) : BleState
    data class Connected(val name: String) : BleState
    data class Failed(val reason: String) : BleState
}

class BleMeshClient(private val context: Context, private val onFrame: (ByteArray) -> Unit) {
    private val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private val scanner get() = adapter?.bluetoothLeScanner
    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null
    private val _state = MutableStateFlow<BleState>(BleState.Idle)
    val state: StateFlow<BleState> = _state
    private val _devices = MutableStateFlow<List<BleDevice>>(emptyList())
    val devices: StateFlow<List<BleDevice>> = _devices
    private val found = linkedMapOf<String, BleDevice>()
    private val handler = Handler(Looper.getMainLooper())
    private var scanActive = false
    private var scanTimeoutMs = 10_000L
    private val writeQueue = ArrayDeque<ByteArray>()
    private var writeInFlight = false
    private var awaitingWriteResponse = false
    private val writeResponseTimeout = Runnable {
        disconnect()
        _state.value = BleState.Failed("Bluetooth write was not acknowledged")
    }
    private val addressConnectionTimeout = Runnable {
        if (_state.value is BleState.Connecting) {
            disconnect()
            _state.value = BleState.Failed("Bluetooth connection timed out")
        }
    }
    private var serviceDiscoveryStarted = false
    private var mtuFallback: Runnable? = null
    private val stopScanTask = Runnable { stopScan("${scanTimeoutMs / 1000}s timeout"); _state.value = BleState.Idle }

    // ── Scan callbacks ─────────────────────────────────────────────────────

    /** Callback shared by both the NUS-filtered scan and the unfiltered fallback. */
    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val record = result.scanRecord
            val services = record?.serviceUuids?.joinToString { it.uuid.toString() } ?: "none"
            val nus = record?.serviceUuids?.any { it.uuid == NUS_SERVICE } == true
            val deviceName = (if (hasConnectPermission()) {
                try { device.name } catch (_: SecurityException) { null }
            } else null) ?: record?.deviceName ?: ""
            val displayName = deviceName.ifBlank { "Unknown device" }
            val knownName = isKnownMeshCoreName(deviceName)
            val item = BleDevice(displayName, device.address, result.rssi, nus, knownName, services, device)
            val old = found[item.address]
            if (old == null || old.rssi != item.rssi || old.name != item.name || old.hasNordicUart != nus) {
                BleDebugLog.add("ADV ${item.address} name='${item.name}' RSSI=${item.rssi} NUS=$nus knownName=$knownName services=$services")
            }
            found[item.address] = item
            publishDeviceList()
        }
        override fun onScanFailed(errorCode: Int) {
            BleDebugLog.add("SCAN FAILED code=$errorCode (${scanError(errorCode)})")
            // Error 1 (ALREADY_STARTED) is benign — just log and keep going.
            if (errorCode != ScanCallback.SCAN_FAILED_ALREADY_STARTED) {
                _state.value = BleState.Failed("BLE scan error $errorCode: ${scanError(errorCode)}")
            }
        }
    }

    /**
     * Sorts discovered devices: MeshCore-identified first (NUS or known name prefix), then by RSSI.
     * Matches MCOA's approach where NUS-advertising devices are shown prominently.
     */
    private fun publishDeviceList() {
        _devices.value = found.values.sortedWith(
            compareByDescending<BleDevice> { it.isMeshCore }
                .thenByDescending { it.rssi }
        )
    }

    // ── GATT callback ──────────────────────────────────────────────────────

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) = onCurrentGatt(gatt) {
            BleDebugLog.add("GATT state address=${gatt.device.address} status=$status newState=$newState")
            if (!hasConnectPermission()) {
                _state.value = BleState.Failed("Bluetooth permission was revoked")
                return@onCurrentGatt
            }
            try {
                if (status != BluetoothGatt.GATT_SUCCESS || newState != BluetoothProfile.STATE_CONNECTED) {
                    _state.value = BleState.Failed("Connection failed ($status)")
                    this@BleMeshClient.gatt = null
                    rx = null
                    handler.removeCallbacksAndMessages(null)
                    writeQueue.clear()
                    writeInFlight = false
                    awaitingWriteResponse = false
                    gatt.close()
                    return@onCurrentGatt
                }
                serviceDiscoveryStarted = false
                if (!gatt.requestMtu(185)) {
                    BleDebugLog.add("MTU request was rejected; using the default MTU")
                    discoverServices(gatt)
                } else {
                    val fallback = Runnable {
                        BleDebugLog.add("MTU callback timed out; continuing with the default MTU")
                        discoverServices(gatt)
                    }
                    mtuFallback = fallback
                    handler.postDelayed(fallback, MTU_NEGOTIATION_TIMEOUT_MS)
                }
            } catch (_: SecurityException) {
                _state.value = BleState.Failed("Bluetooth permission was revoked")
            }
        }
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) = onCurrentGatt(gatt) {
            mtuFallback?.let(handler::removeCallbacks)
            mtuFallback = null
            BleDebugLog.add("MTU negotiated=$mtu status=$status")
            discoverServices(gatt)
        }
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = onCurrentGatt(gatt) {
            BleDebugLog.add("Services discovered status=$status: ${gatt.services.joinToString { it.uuid.toString() }}")
            val service = gatt.getService(NUS_SERVICE)
            rx = service?.getCharacteristic(NUS_RX)
            val tx = service?.getCharacteristic(NUS_TX)
            if (status != BluetoothGatt.GATT_SUCCESS || rx == null || tx == null) { _state.value = BleState.Failed("Nordic UART service not found"); BleDebugLog.add("NUS missing. Expected service=$NUS_SERVICE"); return@onCurrentGatt }
            if (nusWriteType(rx?.properties ?: 0) == null) {
                _state.value = BleState.Failed("Nordic UART RX is not writable")
                return@onCurrentGatt
            }
            if (!hasConnectPermission()) {
                _state.value = BleState.Failed("Bluetooth permission was revoked")
                return@onCurrentGatt
            }
            try {
                gatt.setCharacteristicNotification(tx, true)
                tx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                tx.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                val cccd = tx.getDescriptor(CCCD)
                if (cccd == null) { _state.value = BleState.Failed("Notifications unavailable"); return@onCurrentGatt }
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                gatt.writeDescriptor(cccd)
            } catch (_: SecurityException) {
                _state.value = BleState.Failed("Bluetooth permission was revoked")
            }
        }
        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) = onCurrentGatt(gatt) {
            BleDebugLog.add("Descriptor write ${descriptor.uuid} status=$status")
            if (descriptor.uuid == CCCD && status == BluetoothGatt.GATT_SUCCESS) {
                val displayName = if (hasConnectPermission()) {
                    try { gatt.device.name } catch (_: SecurityException) { null }
                } else null
                handler.removeCallbacks(addressConnectionTimeout)
                _state.value = BleState.Connected(displayName ?: gatt.device.address)
            }
        }
        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) =
            onCurrentGatt(gatt) {
                if (characteristic.uuid != NUS_RX || !awaitingWriteResponse) return@onCurrentGatt
                handler.removeCallbacks(writeResponseTimeout)
                awaitingWriteResponse = false
                if (status != BluetoothGatt.GATT_SUCCESS) BleDebugLog.add("NUS write rejected by peer: status=$status")
                finishWrite()
            }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            characteristic.value?.let { receive(gatt, it) }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            receive(gatt, value)
        }
    }

    private fun onCurrentGatt(connection: BluetoothGatt, action: () -> Unit) {
        handler.post { if (connection === gatt) action() }
    }

    @SuppressLint("MissingPermission")
    private fun discoverServices(connection: BluetoothGatt) {
        if (serviceDiscoveryStarted) return
        serviceDiscoveryStarted = true
        mtuFallback?.let(handler::removeCallbacks)
        mtuFallback = null
        try {
            if (!connection.discoverServices()) {
                _state.value = BleState.Failed("Service discovery could not be started")
                BleDebugLog.add("Service discovery request was rejected")
            }
        } catch (_: SecurityException) {
            _state.value = BleState.Failed("Bluetooth permission was revoked")
        }
    }

    // ── Public API ─────────────────────────────────────────────────────────

    /**
     * Toggle scan: starts if idle, stops if already scanning.
     * Mirrors MCOA's _toggleScan() pattern.
     */
    @SuppressLint("MissingPermission") fun toggleScan() {
        if (scanActive || _state.value is BleState.Scanning) stopScanAndIdle("user toggled off")
        else scan()
    }

    /**
     * Start BLE scan. Uses the same strategy as MCOA:
     *
     * The scan runs **unfiltered** so that Heltec and other boards whose firmware does not advertise
     * the NUS service UUID still appear. Each advertisement is checked for:
     * 1. NUS service UUID in the advertisement data → [BleDevice.hasNordicUart]
     * 2. Known MeshCore firmware name prefix → [BleDevice.hasKnownName]
     *
     * Devices matching either heuristic are sorted to the top of the list.
     */
    @SuppressLint("MissingPermission") fun scan() {
        if (adapter?.isEnabled != true) {
            _state.value = BleState.Failed("Turn on Bluetooth to scan")
            BleDebugLog.add("Scan refused: Bluetooth adapter disabled")
            return
        }
        // Stop any prior scan cleanly before starting a new one.
        stopScan("restart")
        found.clear()
        _devices.value = emptyList()
        _state.value = BleState.Scanning
        BleDebugLog.add("Starting BLE scan (unfiltered, NUS + name heuristics applied to results)")
        // Small delay before starting (avoids SCAN_FAILED_ALREADY_STARTED race).
        handler.postDelayed({
            try {
                scanner?.startScan(
                    null, // No service filter — same reasoning as MCOA for Heltec compatibility.
                    ScanSettings.Builder()
                        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY) // matches MCOA's androidScanMode.lowLatency
                        .build(),
                    scanCallback,
                )
                scanActive = true
                handler.postDelayed(stopScanTask, scanTimeoutMs)
            } catch (error: SecurityException) {
                _state.value = BleState.Failed("Bluetooth permission denied")
                BleDebugLog.add("Scan security error: ${error.message}")
            }
        }, 250)
    }

    @SuppressLint("MissingPermission")
    private fun stopScan(reason: String) {
        handler.removeCallbacks(stopScanTask)
        if (scanActive) {
            try { scanner?.stopScan(scanCallback) } catch (_: SecurityException) {}
            scanActive = false
            BleDebugLog.add("Stopped BLE scan: $reason")
        }
    }

    private fun stopScanAndIdle(reason: String) {
        stopScan(reason)
        if (_state.value is BleState.Scanning) _state.value = BleState.Idle
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BleDevice) {
        if (gatt != null) disconnect()
        stopScan("connecting")
        _state.value = BleState.Connecting(device.name)
        BleDebugLog.add("Connecting to ${device.address} '${device.name}', NUS=${device.hasNordicUart} knownName=${device.hasKnownName}")
        gatt = device.device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    fun connectByAddress(address: String) {
        val mac = address.trim().uppercase()
        if (!BluetoothAdapter.checkBluetoothAddress(mac)) { _state.value = BleState.Failed("Invalid MAC address: $mac"); BleDebugLog.add("Connect refused: invalid MAC '$mac'"); return }
        try {
            if (!hasConnectPermission()) {
                _state.value = BleState.Failed("Bluetooth permission is required")
                return
            }
            if (adapter?.isEnabled != true) {
                _state.value = BleState.Failed("Turn on Bluetooth")
                BleDebugLog.add("Connect refused: Bluetooth adapter disabled")
                return
            }
            if (gatt != null) disconnect()
            stopScan("connect by address")
            val device = adapter.getRemoteDevice(mac)
            val name = device.name
            _state.value = BleState.Connecting(name ?: mac)
            BleDebugLog.add("Connecting to $mac (name=${name ?: "unknown"})")
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            if (gatt == null) {
                _state.value = BleState.Failed("Bluetooth connection could not be started")
            } else {
                handler.postDelayed(addressConnectionTimeout, ADDRESS_CONNECTION_TIMEOUT_MS)
            }
        } catch (_: SecurityException) {
            _state.value = BleState.Failed("Bluetooth permission was revoked")
        }
    }

    @SuppressLint("MissingPermission")
    fun write(frame: ByteArray) {
        handler.post {
            writeQueue.addLast(frame.copyOf())
            drainWriteQueue()
        }
    }

    @SuppressLint("MissingPermission")
    private fun drainWriteQueue() {
        if (writeInFlight) return
        val characteristic = rx ?: run {
            if (writeQueue.isNotEmpty()) BleDebugLog.add("TX skipped: NUS RX is unavailable")
            writeQueue.clear()
            return
        }
        val connection = gatt ?: return
        val writeType = nusWriteType(characteristic.properties) ?: return
        val frame = writeQueue.removeFirstOrNull() ?: return
        val withResponse = writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        writeInFlight = true
        val accepted = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val status = connection.writeCharacteristic(characteristic, frame, writeType)
                if (status != BluetoothStatusCodes.SUCCESS) BleDebugLog.add("NUS write could not start: status=$status")
                status == BluetoothStatusCodes.SUCCESS
            } else {
                characteristic.writeType = writeType
                characteristic.value = frame
                connection.writeCharacteristic(characteristic)
            }
        } catch (_: SecurityException) {
            BleDebugLog.add("TX failed: Bluetooth permission was revoked")
            false
        }
        BleDebugLog.add("TX ${frame.hex()} accepted=$accepted withResponse=$withResponse queue=${writeQueue.size}")
        if (accepted && withResponse) {
            awaitingWriteResponse = true
            handler.postDelayed(writeResponseTimeout, 4_000L)
        } else {
            finishWrite()
        }
    }

    private fun finishWrite() {
        // Keep the existing pacing even after the ATT response so firmware can drain its RX queue.
        handler.postDelayed({
            writeInFlight = false
            drainWriteQueue()
        }, 65L)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScan("disconnect")
        handler.removeCallbacksAndMessages(null)
        writeQueue.clear()
        writeInFlight = false
        awaitingWriteResponse = false
        serviceDiscoveryStarted = false
        mtuFallback = null
        val connection = gatt
        gatt = null
        rx = null
        try {
            connection?.disconnect()
            connection?.close()
        } catch (_: SecurityException) {
            BleDebugLog.add("GATT cleanup failed: Bluetooth permission was revoked")
        }
        _state.value = BleState.Idle
        BleDebugLog.add("Disconnected")
    }

    // ── Internal helpers ───────────────────────────────────────────────────

    private fun receive(connection: BluetoothGatt, value: ByteArray) {
        val frame = value.copyOf()
        onCurrentGatt(connection) {
            BleDebugLog.add("RX ${frame.hex()}")
            onFrame(frame)
        }
    }
    internal fun hasConnectPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    private fun ByteArray.hex() = joinToString(" ") { "%02X".format(it) }
    private fun scanError(code: Int) = when (code) { 1 -> "already started"; 2 -> "application registration failed"; 3 -> "internal error"; 4 -> "feature unsupported"; 5 -> "out of hardware resources"; 6 -> "too frequent"; else -> "unknown" }

    companion object {
        private const val ADDRESS_CONNECTION_TIMEOUT_MS = 15_000L
        private val NUS_SERVICE = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        private val NUS_RX = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        private val NUS_TX = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
        private val CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val MTU_NEGOTIATION_TIMEOUT_MS = 1_500L

        /**
         * Known advertised-name prefixes used by stock MeshCore firmware builds.
         * Sourced from MCOA's [MeshCoreUuids.deviceNamePrefixes].
         */
        private val KNOWN_NAME_PREFIXES = listOf(
            "MeshCore-",
            "Whisper-",
            "WisCore-",
            "Seeed",
            "Lilygo",
            "HT-",
            "LowMesh_MC_",
            "NRF52",
        )

        /** Returns true if the BLE device name starts with any known MeshCore firmware prefix. */
        fun isKnownMeshCoreName(name: String): Boolean =
            name.isNotBlank() && KNOWN_NAME_PREFIXES.any { name.startsWith(it, ignoreCase = true) }
    }
}

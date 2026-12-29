package com.example.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.core.model.PrintError
import com.example.core.model.PrintJobState
import com.example.core.model.UserSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

data class BlePrinterDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val isLikelyCatPrinter: Boolean,
)

/**
 * Handles Bluetooth Low Energy (BLE) scanning and GATT chunked printing for pocket BLE
 * mini thermal printers (MX06, MX05, MX08, MX10, GB01, GB02, GT01) targeting service `ae30` / char `ae01`.
 */
class BlePrinterManager(
    private val context: Context,
) {
    private val bluetoothAdapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isBleSupported(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) &&
            bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Scans nearby BLE advertisements and emits an updated list sorted with likely Cat Printers first.
     */
    @SuppressLint("MissingPermission")
    fun scanNearbyPrinters(): Flow<List<BlePrinterDevice>> = callbackFlow {
        val adapter = bluetoothAdapter
        val scanner = adapter?.bluetoothLeScanner
        if (adapter == null || scanner == null || !adapter.isEnabled || !hasBlePermissions()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val discovered = linkedMapOf<String, BlePrinterDevice>()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val advertisedName = result.scanRecord?.deviceName
                    ?: runCatching { device.name }.getOrNull()
                val hasPrinterService = result.scanRecord?.serviceUuids?.any { parcelUuid ->
                    val short = parcelUuid.uuid.toString().lowercase()
                    short.startsWith("0000ae30") || short.startsWith("0000af30") || short.startsWith("000018f0")
                } == true

                val name = advertisedName?.takeIf { it.isNotBlank() }
                    ?: if (hasPrinterService) "BLE Thermal Printer" else return

                val isLikely = hasPrinterService || isLikelyCatPrinterName(name)
                discovered[device.address] = BlePrinterDevice(
                    name = name,
                    address = device.address,
                    rssi = result.rssi,
                    isLikelyCatPrinter = isLikely,
                )

                val sorted = discovered.values.sortedWith(
                    compareByDescending<BlePrinterDevice> { it.isLikelyCatPrinter }
                        .thenByDescending { it.rssi },
                )
                trySend(sorted)
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        runCatching {
            scanner.startScan(null, settings, callback)
        }.onFailure {
            close()
        }

        awaitClose {
            runCatching { scanner.stopScan(callback) }
        }
    }

    /**
     * Connects to [deviceAddress] over BLE GATT, locates the write characteristic (`ae01` or fallback),
     * and streams [payload] in MTU-safe chunks with configurable inter-chunk pacing.
     */
    @SuppressLint("MissingPermission")
    fun sendPayload(
        deviceAddress: String,
        payload: ByteArray,
        chunkSizeBytes: Int = UserSettings.DEFAULT_CHUNK_SIZE_BYTES,
        chunkDelayMs: Long = UserSettings.DEFAULT_CHUNK_DELAY_MS,
    ): Flow<PrintJobState> = flow {
        val adapter = bluetoothAdapter
        if (adapter == null || !isBleSupported()) {
            emit(PrintJobState.Error(PrintError.BluetoothUnsupported))
            return@flow
        }
        if (!hasBlePermissions()) {
            emit(PrintJobState.Error(PrintError.PermissionDenied))
            return@flow
        }
        if (!adapter.isEnabled) {
            emit(PrintJobState.Error(PrintError.BluetoothDisabled))
            return@flow
        }
        if (deviceAddress.isBlank()) {
            emit(PrintJobState.Error(PrintError.NoPrinterSelected))
            return@flow
        }

        emit(PrintJobState.Connecting)

        val servicesReady = CompletableDeferred<Result<BluetoothGattCharacteristic>>()
        var negotiatedMtu = 23
        var activeGatt: BluetoothGatt? = null

        val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    servicesReady.complete(
                        Result.failure(IllegalStateException("BLE connection failed (status $status).")),
                    )
                    return
                }
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    if (!gatt.requestMtu(247)) {
                        gatt.discoverServices()
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    if (!servicesReady.isCompleted) {
                        servicesReady.complete(
                            Result.failure(IllegalStateException("BLE printer disconnected.")),
                        )
                    }
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS && mtu > 23) {
                    negotiatedMtu = mtu
                }
                gatt.discoverServices()
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    servicesReady.complete(
                        Result.failure(IllegalStateException("BLE service discovery failed.")),
                    )
                    return
                }
                val writeChar = findWriteCharacteristic(gatt)
                if (writeChar != null) {
                    servicesReady.complete(Result.success(writeChar))
                } else {
                    servicesReady.complete(
                        Result.failure(IllegalStateException("Printer write characteristic (ae01) not found.")),
                    )
                }
            }
        }

        try {
            val remoteDevice = adapter.getRemoteDevice(deviceAddress)
            activeGatt = remoteDevice.connectGatt(
                context,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE,
            )

            val discoveryResult = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
                servicesReady.await()
            }

            if (discoveryResult == null) {
                emit(PrintJobState.Error(PrintError.ConnectionFailed("BLE connection timed out. Is the printer on?")))
                return@flow
            }

            val characteristic = discoveryResult.getOrElse { err ->
                emit(PrintJobState.Error(PrintError.ConnectionFailed(err.message ?: "BLE error")))
                return@flow
            }

            val gatt = activeGatt ?: run {
                emit(PrintJobState.Error(PrintError.ConnectionFailed("GATT session unavailable.")))
                return@flow
            }

            val maxBlePayload = (negotiatedMtu - 3).coerceIn(20, 180)
            val safeChunkSize = minOf(maxBlePayload, chunkSizeBytes.coerceIn(20, 180))
            val safeDelay = chunkDelayMs.coerceIn(8L, 120L)

            val writeType = if ((characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }

            val totalBytes = payload.size
            var bytesSent = 0
            emit(PrintJobState.Printing(progress = 0f, bytesSent = 0, totalBytes = totalBytes))

            while (bytesSent < totalBytes) {
                currentCoroutineContext().ensureActive()
                val remaining = totalBytes - bytesSent
                val count = minOf(safeChunkSize, remaining)
                val slice = payload.copyOfRange(bytesSent, bytesSent + count)

                val ok = writeChunkCompat(gatt, characteristic, slice, writeType)
                if (!ok) {
                    // Brief retry once if BLE write queue momentarily saturates
                    delay(35L)
                    if (!writeChunkCompat(gatt, characteristic, slice, writeType)) {
                        emit(PrintJobState.Error(PrintError.TransmissionFailed("BLE write queue failed.")))
                        return@flow
                    }
                }

                bytesSent += count
                val progress = if (totalBytes > 0) bytesSent.toFloat() / totalBytes.toFloat() else 1f
                emit(PrintJobState.Printing(progress.coerceIn(0f, 1f), bytesSent, totalBytes))

                if (bytesSent < totalBytes) {
                    delay(safeDelay)
                }
            }

            delay(350L)
            emit(PrintJobState.Success)
        } catch (e: SecurityException) {
            emit(PrintJobState.Error(PrintError.PermissionDenied))
        } catch (e: IllegalArgumentException) {
            emit(PrintJobState.Error(PrintError.ConnectionFailed("Invalid BLE MAC address.")))
        } catch (e: Exception) {
            emit(PrintJobState.Error(PrintError.TransmissionFailed(e.localizedMessage ?: "BLE transfer error.")))
        } finally {
            runCatching {
                activeGatt?.disconnect()
                activeGatt?.close()
            }
        }
    }.flowOn(Dispatchers.IO)

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun writeChunkCompat(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        chunk: ByteArray,
        writeType: Int,
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(characteristic, chunk, writeType) ==
                android.bluetooth.BluetoothStatusCodes.SUCCESS
        } else {
            characteristic.writeType = writeType
            characteristic.value = chunk
            gatt.writeCharacteristic(characteristic)
        }
    }

    private fun findWriteCharacteristic(gatt: BluetoothGatt): BluetoothGattCharacteristic? {
        // 1. Exact Cat Printer AE30 / AE01 service & characteristic
        gatt.getService(CAT_SERVICE_UUID)?.getCharacteristic(CAT_WRITE_CHAR_UUID)?.let { return it }

        // 2. Fallback: scan all services for known thermal write UUID prefixes (ae01, ff02, 2af1)
        val allWritable = gatt.services.flatMap { it.characteristics }.filter { ch ->
            (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 ||
                (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
        }
        return allWritable.firstOrNull { ch ->
            val u = ch.uuid.toString().lowercase()
            u.startsWith("0000ae01") || u.startsWith("0000ff02") || u.startsWith("00002af1")
        } ?: allWritable.firstOrNull()
    }

    private fun isLikelyCatPrinterName(name: String): Boolean {
        val upper = name.uppercase()
        return CAT_PRINTER_PREFIXES.any { upper.startsWith(it) || upper.contains(it) }
    }

    companion object {
        private val CAT_SERVICE_UUID: UUID = UUID.fromString("0000ae30-0000-1000-8000-00805f9b34fb")
        private val CAT_WRITE_CHAR_UUID: UUID = UUID.fromString("0000ae01-0000-1000-8000-00805f9b34fb")
        private const val CONNECT_TIMEOUT_MS = 10_000L

        private val CAT_PRINTER_PREFIXES = listOf(
            "MX06", "MX05", "MX08", "MX09", "MX10", "MX11",
            "GB01", "GB02", "GB03", "GT01", "YT01", "CAT", "PRINT", "PERIPAGE", "X6",
        )
    }
}

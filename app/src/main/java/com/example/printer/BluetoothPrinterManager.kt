package com.example.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.core.model.PrintError
import com.example.core.model.PrintJobState
import com.example.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.IOException
import java.util.UUID

/**
 * Paired Classic Bluetooth device entry shown in Settings.
 */
data class PairedPrinter(
    val name: String,
    val address: String,
    val isLikelyPrinter: Boolean,
)

/**
 * Manages Android Classic Bluetooth SPP (RFCOMM) connections and safe chunked transmission
 * to 58mm/80mm ESC/POS thermal printers across Android 10–14+.
 */
class BluetoothPrinterManager(
    private val context: Context,
) {
    private val bluetoothAdapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isBluetoothSupported(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasBluetoothScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Lists paired Classic Bluetooth devices, sorting likely thermal printers first.
     */
    @SuppressLint("MissingPermission")
    fun getPairedPrinters(): Result<List<PairedPrinter>> {
        val adapter = bluetoothAdapter
            ?: return Result.failure(PrintException(PrintError.BluetoothUnsupported))

        if (!hasBluetoothConnectPermission()) {
            return Result.failure(PrintException(PrintError.PermissionDenied))
        }
        if (!adapter.isEnabled) {
            return Result.failure(PrintException(PrintError.BluetoothDisabled))
        }

        return try {
            val bonded = adapter.bondedDevices.orEmpty()
            val mapped = bonded.map { device ->
                val displayName = device.name?.takeIf { it.isNotBlank() } ?: "Unknown Device"
                PairedPrinter(
                    name = displayName,
                    address = device.address,
                    isLikelyPrinter = isLikelyThermalPrinter(device, displayName),
                )
            }.sortedWith(
                compareByDescending<PairedPrinter> { it.isLikelyPrinter }
                    .thenBy { it.name.lowercase() },
            )
            Result.success(mapped)
        } catch (e: SecurityException) {
            Result.failure(PrintException(PrintError.PermissionDenied))
        }
    }

    /**
     * Connects to [deviceAddress] over Classic Bluetooth SPP and streams [payload] in safe chunks
     * of [chunkSizeBytes] separated by [chunkDelayMs] to protect budget thermal printer buffers.
     */
    @SuppressLint("MissingPermission")
    fun sendEscPosPayload(
        deviceAddress: String,
        payload: ByteArray,
        chunkSizeBytes: Int = UserSettings.DEFAULT_CHUNK_SIZE_BYTES,
        chunkDelayMs: Long = UserSettings.DEFAULT_CHUNK_DELAY_MS,
    ): Flow<PrintJobState> = flow {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            emit(PrintJobState.Error(PrintError.BluetoothUnsupported))
            return@flow
        }
        if (!hasBluetoothConnectPermission()) {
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

        val safeChunkSize = chunkSizeBytes.coerceIn(MIN_CHUNK_SIZE_BYTES, MAX_CHUNK_SIZE_BYTES)
        val safeChunkDelay = chunkDelayMs.coerceIn(MIN_CHUNK_DELAY_MS, MAX_CHUNK_DELAY_MS)

        emit(PrintJobState.Connecting)

        var socket: BluetoothSocket? = null
        try {
            val device = adapter.getRemoteDevice(deviceAddress)

            // Canceling active discovery avoids RFCOMM connection stalls on Android Classic BT
            if (hasBluetoothScanPermission() && adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }

            socket = connectWithFallback(device)

            val outputStream = socket.outputStream
            val totalBytes = payload.size
            var bytesSent = 0

            emit(PrintJobState.Printing(progress = 0f, bytesSent = 0, totalBytes = totalBytes))

            while (bytesSent < totalBytes) {
                currentCoroutineContext().ensureActive()
                val remaining = totalBytes - bytesSent
                val count = minOf(safeChunkSize, remaining)

                outputStream.write(payload, bytesSent, count)
                outputStream.flush()

                bytesSent += count
                val progress = if (totalBytes > 0) bytesSent.toFloat() / totalBytes.toFloat() else 1f
                emit(
                    PrintJobState.Printing(
                        progress = progress.coerceIn(0f, 1f),
                        bytesSent = bytesSent,
                        totalBytes = totalBytes,
                    ),
                )

                if (bytesSent < totalBytes && safeChunkDelay > 0L) {
                    delay(safeChunkDelay)
                }
            }

            // Brief drain wait so the printer reads the trailing paper-feed bytes before disconnect
            delay(FINAL_DRAIN_DELAY_MS)
            emit(PrintJobState.Success)
        } catch (e: SecurityException) {
            emit(PrintJobState.Error(PrintError.PermissionDenied))
        } catch (e: IllegalArgumentException) {
            emit(PrintJobState.Error(PrintError.ConnectionFailed("Invalid Bluetooth address.")))
        } catch (e: IOException) {
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Make sure the thermal printer is powered on and nearby."
            if (socket?.isConnected == true) {
                emit(PrintJobState.Error(PrintError.TransmissionFailed(detail)))
            } else {
                emit(PrintJobState.Error(PrintError.ConnectionFailed(detail)))
            }
        } finally {
            try {
                socket?.close()
            } catch (_: IOException) {
                // Best-effort socket cleanup
            }
        }
    }.flowOn(Dispatchers.IO)

    @SuppressLint("MissingPermission")
    private fun connectWithFallback(device: BluetoothDevice): BluetoothSocket {
        val secureSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
        return try {
            secureSocket.connect()
            secureSocket
        } catch (secureFailure: IOException) {
            try {
                secureSocket.close()
            } catch (_: IOException) {
            }
            // Many low-cost ESC/POS mini thermal printers accept insecure SPP more reliably
            val insecureSocket = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            try {
                insecureSocket.connect()
                insecureSocket
            } catch (insecureFailure: IOException) {
                try {
                    insecureSocket.close()
                } catch (_: IOException) {
                }
                throw insecureFailure
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun isLikelyThermalPrinter(device: BluetoothDevice, name: String): Boolean {
        val majorClass = device.bluetoothClass?.majorDeviceClass
        if (majorClass == BluetoothClass.Device.Major.IMAGING) {
            return true
        }
        val upper = name.uppercase()
        return PRINTER_NAME_HINTS.any { hint -> upper.contains(hint) }
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString(UserSettings.SPP_UUID_STRING)
        const val MIN_CHUNK_SIZE_BYTES = 32
        const val MAX_CHUNK_SIZE_BYTES = 1024
        const val MIN_CHUNK_DELAY_MS = 0L
        const val MAX_CHUNK_DELAY_MS = 200L
        private const val FINAL_DRAIN_DELAY_MS = 250L

        private val PRINTER_NAME_HINTS = listOf(
            "PRINT", "PRINTER", "POS", "MPT", "RPP", "PT-", "GP-", "XP-", "MTP",
            "THERMAL", "PERIPAGE", "PAPERANG", "PHOMEMO", "CAT", "MX0", "GB0",
        )
    }
}

class PrintException(val printError: PrintError) : Exception(printError.message)

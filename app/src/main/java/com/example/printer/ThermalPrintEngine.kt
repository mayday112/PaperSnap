package com.example.printer

import android.graphics.Bitmap
import com.example.core.model.DitherMode
import com.example.core.model.PaperWidth
import com.example.core.model.PrintError
import com.example.core.model.PrintJobState
import com.example.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/**
 * High-level orchestrator for PaperSnap's Thermal Print Engine.
 * Combines bitmap resizing, 1-bit dithering, ESC/POS `GS v 0` encoding, and chunked Bluetooth SPP I/O.
 */
class ThermalPrintEngine(
    val bluetoothManager: BluetoothPrinterManager,
) {
    /**
     * Generates a true 1-bit monochrome thermal preview [Bitmap] at exact printer dot width
     * so users see the exact dither pattern before pulling the print lever.
     */
    suspend fun renderThermalPreview(
        source: Bitmap,
        paperWidth: PaperWidth,
        ditherMode: DitherMode,
        threshold: Int = 128,
    ): Bitmap = withContext(Dispatchers.Default) {
        val raster = ThermalDitheringEngine.ditherBitmap(
            bitmap = source,
            paperWidth = paperWidth,
            mode = ditherMode,
            threshold = threshold,
        )
        ThermalBitmapProcessor.createPreviewBitmap(raster)
    }

    /**
     * Full thermal print pipeline:
     * 1. Resize [source] to [settings.paperWidth] preserving aspect ratio
     * 2. Convert to grayscale and apply [ditherMode]
     * 3. Pack into 1-bit ESC/POS `GS v 0` bytes + trailing paper feed
     * 4. Stream asynchronously in safe chunks over Classic Bluetooth SPP
     */
    fun printBitmap(
        source: Bitmap,
        settings: UserSettings,
        ditherMode: DitherMode,
        threshold: Int = 128,
        feedLines: Int = EscPosEncoder.DEFAULT_FEED_LINES,
    ): Flow<PrintJobState> = flow {
        val address = settings.printerAddress
        if (address.isNullOrBlank()) {
            emit(PrintJobState.Error(PrintError.NoPrinterSelected))
            return@flow
        }

        val payload = withContext(Dispatchers.Default) {
            val raster = ThermalDitheringEngine.ditherBitmap(
                bitmap = source,
                paperWidth = settings.paperWidth,
                mode = ditherMode,
                threshold = threshold,
            )
            EscPosEncoder.encodeRaster(
                raster = raster,
                feedLines = feedLines,
            )
        }

        emitAll(
            bluetoothManager.sendEscPosPayload(
                deviceAddress = address,
                payload = payload,
                chunkSizeBytes = settings.chunkSizeBytes,
                chunkDelayMs = settings.chunkDelayMs,
            ),
        )
    }

    /**
     * Sends a diagnostic ESC/POS + `GS v 0` calibration test strip to the saved thermal printer.
     */
    fun printTestPage(settings: UserSettings): Flow<PrintJobState> = flow {
        val address = settings.printerAddress
        if (address.isNullOrBlank()) {
            emit(PrintJobState.Error(PrintError.NoPrinterSelected))
            return@flow
        }

        val payload = withContext(Dispatchers.Default) {
            EscPosEncoder.buildTestPrintPayload(
                paperWidth = settings.paperWidth,
                printerName = settings.printerName,
                chunkSizeBytes = settings.chunkSizeBytes,
                chunkDelayMs = settings.chunkDelayMs,
            )
        }

        emitAll(
            bluetoothManager.sendEscPosPayload(
                deviceAddress = address,
                payload = payload,
                chunkSizeBytes = settings.chunkSizeBytes,
                chunkDelayMs = settings.chunkDelayMs,
            ),
        )
    }
}

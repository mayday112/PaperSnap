package com.example.printer

import android.graphics.Bitmap
import com.example.core.model.DitherMode
import com.example.core.model.PaperWidth
import com.example.core.model.PrintError
import com.example.core.model.PrintJobState
import com.example.core.model.PrinterProtocol
import com.example.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/**
 * High-level multi-protocol orchestrator for PaperSnap's Thermal Print Engine.
 * Supports:
 *  - ESC/POS `GS v 0` over Classic Bluetooth SPP (58mm / 80mm / 100mm)
 *  - TSPL2 `BITMAP` over Classic Bluetooth SPP (100mm / 80mm / 58mm label printers)
 *  - BLE Cat Printer (`0x51 0x78` + CRC8) over Android BLE GATT (MX06 / GB01 / GT01)
 */
class ThermalPrintEngine(
    val bluetoothManager: BluetoothPrinterManager,
    val blePrinterManager: BlePrinterManager,
) {
    /**
     * Encodes an already-dithered 1-bit [MonochromeRaster] for the user's configured protocol
     * and streams it over Classic Bluetooth SPP or BLE GATT.
     */
    fun printRaster(
        raster: MonochromeRaster,
        settings: UserSettings,
        feedLines: Int = EscPosEncoder.DEFAULT_FEED_LINES,
    ): Flow<PrintJobState> = flow {
        val address = settings.printerAddress
        if (address.isNullOrBlank()) {
            emit(PrintJobState.Error(PrintError.NoPrinterSelected))
            return@flow
        }

        val payload = withContext(Dispatchers.Default) {
            when (settings.printerProtocol) {
                PrinterProtocol.ESC_POS_SPP -> EscPosEncoder.encodeRaster(
                    raster = raster,
                    feedLines = feedLines,
                )
                PrinterProtocol.TSPL_SPP -> TsplEncoder.encodeRaster(
                    raster = raster,
                    paperWidth = settings.effectivePaperWidth,
                    darknessLevel = settings.darknessLevel,
                    invertBits = settings.tsplInvertBits,
                )
                PrinterProtocol.BLE_CAT_PRINTER -> CatPrinterEncoder.encodeRaster(
                    raster = raster,
                    darknessLevel = settings.darknessLevel,
                )
            }
        }

        emitAll(dispatchPayload(address, payload, settings))
    }

    /**
     * Convenience bitmap print pipeline for direct bitmap inputs.
     */
    fun printBitmap(
        source: Bitmap,
        settings: UserSettings,
        ditherMode: DitherMode,
        feedLines: Int = EscPosEncoder.DEFAULT_FEED_LINES,
    ): Flow<PrintJobState> = flow {
        val raster = withContext(Dispatchers.Default) {
            ThermalDitheringEngine.ditherBitmap(
                bitmap = source,
                paperWidth = settings.effectivePaperWidth,
                mode = ditherMode,
                threshold = settings.ditherThreshold,
            )
        }
        emitAll(printRaster(raster = raster, settings = settings, feedLines = feedLines))
    }

    /**
     * Sends a protocol-specific calibration test strip to verify paper width, darkness, and transport.
     */
    fun printTestPage(settings: UserSettings): Flow<PrintJobState> = flow {
        val address = settings.printerAddress
        if (address.isNullOrBlank()) {
            emit(PrintJobState.Error(PrintError.NoPrinterSelected))
            return@flow
        }

        val payload = withContext(Dispatchers.Default) {
            when (settings.printerProtocol) {
                PrinterProtocol.ESC_POS_SPP -> EscPosEncoder.buildTestPrintPayload(
                    paperWidth = settings.effectivePaperWidth,
                    printerName = settings.printerName,
                    chunkSizeBytes = settings.chunkSizeBytes,
                    chunkDelayMs = settings.chunkDelayMs,
                )
                PrinterProtocol.TSPL_SPP -> TsplEncoder.buildTestPrintPayload(
                    paperWidth = settings.effectivePaperWidth,
                    darknessLevel = settings.darknessLevel,
                    invertBits = settings.tsplInvertBits,
                )
                PrinterProtocol.BLE_CAT_PRINTER -> CatPrinterEncoder.buildTestPrintPayload(
                    darknessLevel = settings.darknessLevel,
                )
            }
        }

        emitAll(dispatchPayload(address, payload, settings))
    }

    private fun dispatchPayload(
        address: String,
        payload: ByteArray,
        settings: UserSettings,
    ): Flow<PrintJobState> {
        return when (settings.printerProtocol) {
            PrinterProtocol.ESC_POS_SPP,
            PrinterProtocol.TSPL_SPP -> bluetoothManager.sendEscPosPayload(
                deviceAddress = address,
                payload = payload,
                chunkSizeBytes = settings.chunkSizeBytes,
                chunkDelayMs = settings.chunkDelayMs,
            )
            PrinterProtocol.BLE_CAT_PRINTER -> blePrinterManager.sendPayload(
                deviceAddress = address,
                payload = payload,
                chunkSizeBytes = settings.chunkSizeBytes,
                chunkDelayMs = settings.chunkDelayMs,
            )
        }
    }
}

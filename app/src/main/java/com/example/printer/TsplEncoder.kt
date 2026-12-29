package com.example.printer

import com.example.core.model.DitherMode
import com.example.core.model.PaperWidth
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.ceil

/**
 * Encodes 1-bit [MonochromeRaster] images into TSPL / TSPL2 commands for 100mm (4-inch)
 * shipping/label thermal printers (Xprinter, TSC, Munbyn, Blueprint, etc.) over Bluetooth SPP.
 *
 * Standard TSPL2 `BITMAP` polarity uses `0 = Black dot (burn)` and `1 = White paper (skip)`.
 * Set [invertBits] = `true` for non-standard clone firmware that expects `1 = Black`.
 */
object TsplEncoder {

    private const val DOTS_PER_MM = 8.0 // 203 DPI thermal head

    fun encodeRaster(
        raster: MonochromeRaster,
        paperWidth: PaperWidth,
        darknessLevel: Int = -1,
        invertBits: Boolean = false,
    ): ByteArray {
        val bytesPerRow = (raster.width + 7) / 8
        val widthMm = paperWidth.widthMm
        val heightMm = ceil(raster.height / DOTS_PER_MM).toInt().coerceAtLeast(20) + 4
        val tsplDensity = mapDarknessToTsplDensity(darknessLevel)

        val header = buildString {
            append("SIZE $widthMm mm,$heightMm mm\r\n")
            append("GAP 0,0\r\n")
            append("DENSITY $tsplDensity\r\n")
            append("SPEED 4\r\n")
            append("DIRECTION 1\r\n")
            append("CLS\r\n")
            append("BITMAP 0,16,$bytesPerRow,${raster.height},0,")
        }

        val footer = "\r\nPRINT 1,1\r\n"
        val estimated = header.length + (bytesPerRow * raster.height) + footer.length
        val out = ByteArrayOutputStream(estimated)

        out.write(header.toByteArray(StandardCharsets.US_ASCII))
        writeTsplBitmapBytes(
            out = out,
            raster = raster,
            bytesPerRow = bytesPerRow,
            invertBits = invertBits,
        )
        out.write(footer.toByteArray(StandardCharsets.US_ASCII))
        return out.toByteArray()
    }

    fun buildTestPrintPayload(
        paperWidth: PaperWidth,
        darknessLevel: Int,
        invertBits: Boolean,
    ): ByteArray {
        val width = paperWidth.pixelWidth
        val height = 120
        val luma = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            val border = x < 6 || x >= width - 6 || y < 6 || y >= height - 6
            when {
                border -> 0
                y in 16..56 -> (x * 255) / (width - 1)
                y in 66..104 -> if (((x / 16) + (y / 16)) % 2 == 0) 20 else 245
                else -> 255
            }
        }
        val raster = ThermalDitheringEngine.ditherLuma(
            luma = luma,
            width = width,
            height = height,
            mode = DitherMode.ATKINSON,
            threshold = (128 + darknessLevel * 12).coerceIn(80, 176),
        )
        return encodeRaster(
            raster = raster,
            paperWidth = paperWidth,
            darknessLevel = darknessLevel,
            invertBits = invertBits,
        )
    }

    fun mapDarknessToTsplDensity(darknessLevel: Int): Int {
        // Maps -3..+3 -> TSPL DENSITY 4..14 (standard range is 0..15)
        return (9 + darknessLevel.coerceIn(-3, 3) * 2).coerceIn(3, 15)
    }

    private fun writeTsplBitmapBytes(
        out: ByteArrayOutputStream,
        raster: MonochromeRaster,
        bytesPerRow: Int,
        invertBits: Boolean,
    ) {
        val width = raster.width
        val dots = raster.dots
        val rowBuffer = ByteArray(bytesPerRow)

        for (y in 0 until raster.height) {
            val rowOffset = y * width
            for (byteIdx in 0 until bytesPerRow) {
                var packed = 0
                val baseX = byteIdx shl 3
                for (bit in 0 until 8) {
                    val x = baseX + bit
                    val isBlack = x < width && dots[rowOffset + x]
                    // Standard TSPL2: 0 = burn black, 1 = leave white; inverted flips this
                    val bitValue = if (invertBits) {
                        if (isBlack) 1 else 0
                    } else {
                        if (isBlack) 0 else 1
                    }
                    if (bitValue == 1) {
                        packed = packed or (1 shl (7 - bit))
                    }
                }
                rowBuffer[byteIdx] = packed.toByte()
            }
            out.write(rowBuffer)
        }
    }
}

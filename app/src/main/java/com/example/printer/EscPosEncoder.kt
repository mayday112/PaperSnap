package com.example.printer

import com.example.core.model.PaperWidth
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Encodes 1-bit [MonochromeRaster] images into ESC/POS `GS v 0` raster bit-image byte streams.
 *
 * Command specification:
 *   GS  v  0  m  xL xH yL yH [d1 ... dk]
 *   1D 76 30 00  xL xH yL yH [packed MSB-first monochrome bits]
 *
 * Tall images are automatically sliced into horizontal bands of [DEFAULT_MAX_BAND_HEIGHT] rows
 * so inexpensive pocket thermal printers with small line buffers print without garbling.
 */
object EscPosEncoder {

    private val CMD_INIT = byteArrayOf(0x1B, 0x40)              // ESC @  — Initialize printer
    private val CMD_ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01) // ESC a 1 — Center align
    private val CMD_ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)   // ESC a 0 — Left align
    private val CMD_BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)      // ESC E 1 — Bold on
    private val CMD_BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)     // ESC E 0 — Bold off

    const val DEFAULT_FEED_LINES: Int = 4
    const val DEFAULT_MAX_BAND_HEIGHT: Int = 255

    /**
     * Packs [raster] into a complete ESC/POS print payload:
     * initialize -> center align -> one or more `GS v 0` raster bands -> paper feed.
     */
    fun encodeRaster(
        raster: MonochromeRaster,
        feedLines: Int = DEFAULT_FEED_LINES,
        maxBandHeight: Int = DEFAULT_MAX_BAND_HEIGHT,
    ): ByteArray {
        require(maxBandHeight in 1..65535) { "maxBandHeight must be between 1 and 65535." }

        val bytesPerRow = (raster.width + 7) / 8
        val xL = (bytesPerRow and 0xFF).toByte()
        val xH = ((bytesPerRow shr 8) and 0xFF).toByte()

        val estimatedSize = 16 + (bytesPerRow * raster.height) + ((raster.height / maxBandHeight + 1) * 8)
        val out = ByteArrayOutputStream(estimatedSize)

        out.write(CMD_INIT)
        out.write(CMD_ALIGN_CENTER)

        var startY = 0
        while (startY < raster.height) {
            val bandHeight = minOf(maxBandHeight, raster.height - startY)
            val yL = (bandHeight and 0xFF).toByte()
            val yH = ((bandHeight shr 8) and 0xFF).toByte()

            // GS v 0 m=0 xL xH yL yH
            out.write(0x1D)
            out.write(0x76)
            out.write(0x30)
            out.write(0x00)
            out.write(xL.toInt())
            out.write(xH.toInt())
            out.write(yL.toInt())
            out.write(yH.toInt())

            writePackedBand(
                out = out,
                raster = raster,
                startY = startY,
                bandHeight = bandHeight,
                bytesPerRow = bytesPerRow,
            )

            startY += bandHeight
        }

        if (feedLines > 0) {
            out.write(buildFeedLinesCommand(feedLines))
        }

        return out.toByteArray()
    }

    /**
     * Generates a PaperSnap calibration test print exercising both ESC/POS text and `GS v 0`
     * 1-bit raster graphics (dither gradient bar + alignment frame) for Settings -> Test Print.
     */
    fun buildTestPrintPayload(
        paperWidth: PaperWidth,
        printerName: String?,
        chunkSizeBytes: Int,
        chunkDelayMs: Long,
    ): ByteArray {
        val out = ByteArrayOutputStream(4096)
        out.write(CMD_INIT)
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        out.write("PAPERSNAP THERMAL TEST\n".toByteArray(StandardCharsets.US_ASCII))
        out.write(CMD_BOLD_OFF)

        val subtitle = "${paperWidth.label} | ${chunkSizeBytes}B / ${chunkDelayMs}ms\n"
        out.write(subtitle.toByteArray(StandardCharsets.US_ASCII))
        if (!printerName.isNullOrBlank()) {
            out.write("PRINTER: $printerName\n".toByteArray(StandardCharsets.US_ASCII))
        }
        out.write("--------------------------------\n".toByteArray(StandardCharsets.US_ASCII))

        // Build a 1-bit calibration raster strip (ordered halftone gradient + crisp registration frame)
        val width = paperWidth.pixelWidth
        val height = 96
        val luma = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            val onBorder = x < 4 || x >= width - 4 || y < 4 || y >= height - 4
            when {
                onBorder -> 0 // Crisp black outer calibration frame
                y in 12..44 -> (x * 255) / (width - 1) // Smooth horizontal 0..255 gradient
                y in 52..84 -> if (((x / 12) + (y / 12)) % 2 == 0) 20 else 245 // Checkerboard dots
                else -> 255
            }
        }
        val calibrationRaster = ThermalDitheringEngine.ditherLuma(
            luma = luma,
            width = width,
            height = height,
            mode = com.example.core.model.DitherMode.ATKINSON,
        )

        // Append GS v 0 calibration raster directly
        val bytesPerRow = (width + 7) / 8
        out.write(byteArrayOf(
            0x1D, 0x76, 0x30, 0x00,
            (bytesPerRow and 0xFF).toByte(),
            ((bytesPerRow shr 8) and 0xFF).toByte(),
            (height and 0xFF).toByte(),
            ((height shr 8) and 0xFF).toByte(),
        ))
        writePackedBand(out, calibrationRaster, startY = 0, bandHeight = height, bytesPerRow = bytesPerRow)

        out.write("\n".toByteArray(StandardCharsets.US_ASCII))
        out.write(CMD_ALIGN_LEFT)
        out.write("GS v 0 RASTER OK  [1-BIT READY]\n".toByteArray(StandardCharsets.US_ASCII))
        out.write(buildFeedLinesCommand(DEFAULT_FEED_LINES))

        return out.toByteArray()
    }

    fun buildFeedLinesCommand(lines: Int): ByteArray {
        val clamped = lines.coerceIn(1, 255)
        return byteArrayOf(0x1B, 0x64, clamped.toByte()) // ESC d n
    }

    private fun writePackedBand(
        out: ByteArrayOutputStream,
        raster: MonochromeRaster,
        startY: Int,
        bandHeight: Int,
        bytesPerRow: Int,
    ) {
        val width = raster.width
        val dots = raster.dots
        val rowBuffer = ByteArray(bytesPerRow)

        for (localY in 0 until bandHeight) {
            val y = startY + localY
            val rowOffset = y * width
            rowBuffer.fill(0)

            for (byteIdx in 0 until bytesPerRow) {
                var packed = 0
                val baseX = byteIdx shl 3
                for (bit in 0 until 8) {
                    val x = baseX + bit
                    if (x < width && dots[rowOffset + x]) {
                        packed = packed or (1 shl (7 - bit))
                    }
                }
                rowBuffer[byteIdx] = packed.toByte()
            }
            out.write(rowBuffer)
        }
    }
}

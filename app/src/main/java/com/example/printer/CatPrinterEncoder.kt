package com.example.printer

import com.example.core.model.DitherMode
import java.io.ByteArrayOutputStream

/**
 * Encodes 1-bit [MonochromeRaster] images (384px / 48 bytes per row) into the BLE Cat Printer
 * packet protocol (`0x51 0x78` framing + CRC-8 polynomial `0x07`) used by MX06, MX05, MX08,
 * MX10, GB01, GB02, and GT01 mini pocket thermal printers.
 */
object CatPrinterEncoder {

    const val HEAD_WIDTH_PX = 384
    private const val BYTES_PER_ROW = HEAD_WIDTH_PX / 8 // 48

    private const val CMD_FEED_PAPER = 0xA1
    private const val CMD_PRINT_ROW = 0xA2
    private const val CMD_DRAWING_MODE = 0xA3
    private const val CMD_LATTICE = 0xA6
    private const val CMD_SET_ENERGY = 0xAF
    private const val CMD_SET_SPEED = 0xBD

    private val LATTICE_START = byteArrayOf(
        0xAA.toByte(), 0x55, 0x17, 0x38, 0x44, 0x5F, 0x5F, 0x5F, 0x44, 0x38, 0x2C,
    )
    private val LATTICE_FINISH = byteArrayOf(
        0xAA.toByte(), 0x55, 0x17, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x17,
    )

    fun encodeRaster(
        raster: MonochromeRaster,
        darknessLevel: Int = -1,
        feedLines: Int = 64,
    ): ByteArray {
        val estimatedSize = 256 + (raster.height * (BYTES_PER_ROW + 8))
        val out = ByteArrayOutputStream(estimatedSize)

        // 1. Configure thermal head energy (16-bit LE) and speed/drawing mode
        val energy = mapDarknessToEnergy(darknessLevel)
        out.write(
            buildPacket(
                command = CMD_SET_ENERGY,
                payload = byteArrayOf(
                    (energy and 0xFF).toByte(),
                    ((energy shr 8) and 0xFF).toByte(),
                ),
            ),
        )
        out.write(buildPacket(command = CMD_DRAWING_MODE, payload = byteArrayOf(0x00)))
        out.write(buildPacket(command = CMD_SET_SPEED, payload = byteArrayOf(0x19)))
        out.write(buildPacket(command = CMD_LATTICE, payload = LATTICE_START))

        // 2. Emit 384px uncompressed scanlines (LSB-first bit order per Cat Printer firmware)
        val rowBytes = ByteArray(BYTES_PER_ROW)
        val dots = raster.dots
        val srcWidth = raster.width

        for (y in 0 until raster.height) {
            val rowOffset = y * srcWidth
            rowBytes.fill(0)

            for (byteIdx in 0 until BYTES_PER_ROW) {
                var packed = 0
                val baseX = byteIdx shl 3
                for (bit in 0 until 8) {
                    val x = baseX + bit
                    if (x < srcWidth && dots[rowOffset + x]) {
                        // Cat Printer expects LSB-first (bit 0 = leftmost dot in byte)
                        packed = packed or (1 shl bit)
                    }
                }
                rowBytes[byteIdx] = packed.toByte()
            }
            out.write(buildPacket(command = CMD_PRINT_ROW, payload = rowBytes))
        }

        // 3. Feed paper past tear bar and close lattice
        val clampedFeed = feedLines.coerceIn(16, 200)
        out.write(
            buildPacket(
                command = CMD_FEED_PAPER,
                payload = byteArrayOf(
                    (clampedFeed and 0xFF).toByte(),
                    ((clampedFeed shr 8) and 0xFF).toByte(),
                ),
            ),
        )
        out.write(buildPacket(command = CMD_LATTICE, payload = LATTICE_FINISH))

        return out.toByteArray()
    }

    fun buildTestPrintPayload(darknessLevel: Int): ByteArray {
        val width = HEAD_WIDTH_PX
        val height = 96
        val luma = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            val border = x < 4 || x >= width - 4 || y < 4 || y >= height - 4
            when {
                border -> 0
                y in 12..44 -> (x * 255) / (width - 1)
                y in 52..84 -> if (((x / 12) + (y / 12)) % 2 == 0) 20 else 245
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
        return encodeRaster(raster = raster, darknessLevel = darknessLevel)
    }

    fun mapDarknessToEnergy(darknessLevel: Int): Int {
        // Maps -3..+3 -> 0x3500..0x9500 thermal head energy
        return (0x6500 + darknessLevel.coerceIn(-3, 3) * 0x1000).coerceIn(0x2500, 0xA500)
    }

    /**
     * Wraps [payload] into a Cat Printer frame:
     * `[0x51, 0x78, command, 0x00, lenLo, lenHi, ...payload, crc8, 0xFF]`
     */
    fun buildPacket(command: Int, payload: ByteArray): ByteArray {
        val len = payload.size
        val packet = ByteArray(len + 8)
        packet[0] = 0x51
        packet[1] = 0x78
        packet[2] = (command and 0xFF).toByte()
        packet[3] = 0x00
        packet[4] = (len and 0xFF).toByte()
        packet[5] = ((len shr 8) and 0xFF).toByte()
        System.arraycopy(payload, 0, packet, 6, len)
        packet[6 + len] = computeCrc8(payload)
        packet[7 + len] = 0xFF.toByte()
        return packet
    }

    /**
     * Standard CRC-8 (polynomial 0x07, init 0x00, MSB-first, no final XOR) over payload bytes.
     */
    fun computeCrc8(data: ByteArray): Byte {
        var crc = 0
        for (byte in data) {
            crc = crc xor (byte.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) {
                    ((crc shl 1) xor 0x07) and 0xFF
                } else {
                    (crc shl 1) and 0xFF
                }
            }
        }
        return crc.toByte()
    }
}

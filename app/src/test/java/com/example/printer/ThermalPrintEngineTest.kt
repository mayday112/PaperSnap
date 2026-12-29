package com.example.printer

import com.example.core.model.DitherMode
import com.example.core.model.PaperWidth
import com.example.core.model.PrinterProtocol
import com.example.core.model.UserSettings
import com.example.editor.ThermalImagePipeline
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class ThermalPrintEngineTest {

    @Test
    fun `all dithering modes produce solid black for luma 0 and solid white for luma 255`() {
        val width = 16
        val height = 16
        val allBlackLuma = IntArray(width * height) { 0 }
        val allWhiteLuma = IntArray(width * height) { 255 }

        DitherMode.entries.forEach { mode ->
            val blackRaster = ThermalDitheringEngine.ditherLuma(allBlackLuma, width, height, mode)
            assertTrue("Expected all black dots for $mode", blackRaster.dots.all { it })

            val whiteRaster = ThermalDitheringEngine.ditherLuma(allWhiteLuma, width, height, mode)
            assertTrue("Expected all white dots for $mode", whiteRaster.dots.none { it })
        }
    }

    @Test
    fun `error diffusion and ordered halftone produce balanced midgray density`() {
        val width = 64
        val height = 64
        val midGray = IntArray(width * height) { 128 }

        listOf(
            DitherMode.FLOYD_STEINBERG,
            DitherMode.ATKINSON,
            DitherMode.ORDERED_HALFTONE,
        ).forEach { mode ->
            val raster = ThermalDitheringEngine.ditherLuma(midGray, width, height, mode)
            val blackRatio = raster.dots.count { it }.toFloat() / raster.dots.size
            assertTrue(
                "Expected balanced midgray black ratio for $mode, got $blackRatio",
                blackRatio in 0.35f..0.65f,
            )
        }
    }

    @Test
    fun `esc pos GS v 0 packs MSB-first bits with exact header and feed bytes`() {
        val dots = booleanArrayOf(
            true, false, true, false, false, false, false, true,
            false, true, false, true, true, true, true, false,
        )
        val raster = MonochromeRaster(width = 8, height = 2, dots = dots)
        val bytes = EscPosEncoder.encodeRaster(raster, feedLines = 3)

        val expected = byteArrayOf(
            0x1B, 0x40,                   // ESC @
            0x1B, 0x61, 0x01,             // ESC a 1 (Center)
            0x1D, 0x76, 0x30, 0x00,       // GS v 0 m=0
            0x01, 0x00,                   // xL=1, xH=0 (1 byte/row)
            0x02, 0x00,                   // yL=2, yH=0 (2 rows)
            0xA1.toByte(),                // Row 0
            0x5E.toByte(),                // Row 1
            0x1B, 0x64, 0x03,             // ESC d 3 (Feed 3 lines)
        )
        assertArrayEquals(expected, bytes)
    }

    @Test
    fun `esc pos slices tall 58mm 80mm and 100mm rasters into safe GS v 0 bands`() {
        assertEquals(800, PaperWidth.MM_100.pixelWidth)

        for (paper in PaperWidth.entries) {
            val width = paper.pixelWidth
            val height = 300 // > 255 -> 2 bands (255 + 45)
            val raster = MonochromeRaster(width, height, BooleanArray(width * height) { false })
            val payload = EscPosEncoder.encodeRaster(raster, feedLines = 4, maxBandHeight = 255)

            val bytesPerRow = width / 8
            val expectedLength =
                2 + // ESC @
                    3 + // ESC a 1
                    (8 + bytesPerRow * 255) + // Band 1
                    (8 + bytesPerRow * 45) +  // Band 2
                    3 // ESC d 4

            assertEquals("Unexpected payload length for ${paper.label}", expectedLength, payload.size)

            // Verify xL for 100mm is 100 (0x64)
            if (paper == PaperWidth.MM_100) {
                assertEquals(100.toByte(), payload[9])
                assertEquals(0.toByte(), payload[10])
            }

            // Verify second GS v 0 band header starts immediately after first band
            val secondBandOffset = 5 + 8 + bytesPerRow * 255
            assertEquals(0x1D.toByte(), payload[secondBandOffset])
            assertEquals(0x76.toByte(), payload[secondBandOffset + 1])
            assertEquals(0x30.toByte(), payload[secondBandOffset + 2])
            assertEquals(45.toByte(), payload[secondBandOffset + 6]) // yL = 45
            assertFalse("Unexpected non-zero yH for 45-row band", payload[secondBandOffset + 7] != 0.toByte())
        }
    }

    @Test
    fun `tspl encoder generates 100mm TSPL2 header with standard 0-is-black polarity and optional inversion`() {
        // 8px wide x 1px tall: [black, white, black, white, white, white, white, black]
        // 1=black byte: 0b10100001 = 0xA1
        // 0=black byte (standard TSPL2): 0b01011110 = 0x5E
        val dots = booleanArrayOf(true, false, true, false, false, false, false, true)
        val raster = MonochromeRaster(width = 8, height = 1, dots = dots)

        val standardPayload = TsplEncoder.encodeRaster(
            raster = raster,
            paperWidth = PaperWidth.MM_100,
            darknessLevel = -1,
            invertBits = false,
        )
        val standardText = String(standardPayload, StandardCharsets.US_ASCII)
        assertTrue(standardText.startsWith("SIZE 100 mm,"))
        assertTrue(standardText.contains("GAP 0,0\r\n"))
        assertTrue(standardText.contains("DENSITY 7\r\n"))
        assertTrue(standardText.contains("CLS\r\n"))
        assertTrue(standardText.contains("BITMAP 0,16,1,1,0,"))
        assertTrue(standardText.endsWith("\r\nPRINT 1,1\r\n"))

        val bitmapMarker = "BITMAP 0,16,1,1,0,".toByteArray(StandardCharsets.US_ASCII)
        val bitmapStart = indexOfSubarray(standardPayload, bitmapMarker) + bitmapMarker.size
        assertEquals(0x5E.toByte(), standardPayload[bitmapStart])

        val invertedPayload = TsplEncoder.encodeRaster(
            raster = raster,
            paperWidth = PaperWidth.MM_100,
            darknessLevel = -1,
            invertBits = true,
        )
        val invertedStart = indexOfSubarray(invertedPayload, bitmapMarker) + bitmapMarker.size
        assertEquals(0xA1.toByte(), invertedPayload[invertedStart])
    }

    @Test
    fun `cat printer encoder computes CRC-8 poly 0x07 and packs LSB-first 384px scanlines`() {
        // Standard CRC-8/SMBUS (poly 0x07) check vector for ASCII "123456789" is 0xF4
        val checkBytes = "123456789".toByteArray(StandardCharsets.US_ASCII)
        assertEquals(0xF4.toByte(), CatPrinterEncoder.computeCrc8(checkBytes))

        // Verify packet framing [0x51, 0x78, cmd, 0x00, lenLo, lenHi, ...payload, crc8, 0xFF]
        val packet = CatPrinterEncoder.buildPacket(command = 0xA3, payload = byteArrayOf(0x00))
        assertEquals(9, packet.size)
        assertEquals(0x51.toByte(), packet[0])
        assertEquals(0x78.toByte(), packet[1])
        assertEquals(0xA3.toByte(), packet[2])
        assertEquals(0x00.toByte(), packet[3])
        assertEquals(0x01.toByte(), packet[4])
        assertEquals(0x00.toByte(), packet[5])
        assertEquals(0x00.toByte(), packet[6])
        assertEquals(0x00.toByte(), packet[7]) // CRC-8 of [0x00] is 0x00
        assertEquals(0xFF.toByte(), packet[8])

        // Verify LSB-first scanline bit packing: dot 0 (leftmost) -> bit 0 (0x01), dot 2 -> bit 2 (0x04) => 0x05
        val dots = BooleanArray(384) { false }
        dots[0] = true
        dots[2] = true
        val raster = MonochromeRaster(width = 384, height = 1, dots = dots)
        val payload = CatPrinterEncoder.encodeRaster(raster = raster, darknessLevel = -1)

        // Locate 0xA2 print row header: [0x51, 0x78, 0xA2, 0x00, 0x30, 0x00] (48 bytes = 0x30)
        val rowHeader = byteArrayOf(0x51, 0x78, 0xA2.toByte(), 0x00, 0x30, 0x00)
        val rowIndex = indexOfSubarray(payload, rowHeader)
        assertTrue("Expected 0xA2 Cat Printer row packet", rowIndex >= 0)
        val firstRowByte = payload[rowIndex + rowHeader.size]
        assertEquals(0x05.toByte(), firstRowByte)
    }

    @Test
    fun `gamma lift opens midtones for thermal dot-gain compensation and auto-contrast stretches range`() {
        val sample = intArrayOf(0, 64, 128, 192, 255)
        val lifted = ThermalImagePipeline.applyGammaLift(sample, gammaLift = 1.35f)
        assertEquals(0, lifted[0])
        assertTrue("Expected dark shadow 64 lifted brighter, got ${lifted[1]}", lifted[1] > 64)
        assertTrue("Expected midtone 128 lifted brighter, got ${lifted[2]}", lifted[2] > 128)
        assertEquals(255, lifted[4])

        // Verify darknessLevel=-1 produces a lighter threshold (< 128) and BLE Cat locks width to 58mm
        val calibratedSettings = UserSettings(
            printerProtocol = PrinterProtocol.BLE_CAT_PRINTER,
            paperWidth = PaperWidth.MM_100,
            darknessLevel = -1,
        )
        assertEquals(PaperWidth.MM_58, calibratedSettings.effectivePaperWidth)
        assertTrue(calibratedSettings.ditherThreshold < 128)

        // Verify auto-contrast stretches muddy narrow gray range [70..170] across [0..255]
        val muddy = IntArray(100) { idx -> 70 + idx }
        val stretched = ThermalImagePipeline.applyAutoContrast(muddy)
        assertEquals(0, stretched.first())
        assertEquals(255, stretched.last())
    }

    private fun indexOfSubarray(source: ByteArray, target: ByteArray): Int {
        outer@ for (i in 0..(source.size - target.size)) {
            for (j in target.indices) {
                if (source[i + j] != target[j]) continue@outer
            }
            return i
        }
        return -1
    }
}

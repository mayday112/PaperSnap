package com.example.printer

import com.example.core.model.DitherMode
import com.example.core.model.PaperWidth
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
        // 8px wide x 2px tall:
        // Row 0: [1, 0, 1, 0, 0, 0, 0, 1] -> 0b10100001 = 0xA1
        // Row 1: [0, 1, 0, 1, 1, 1, 1, 0] -> 0b01011110 = 0x5E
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
    fun `esc pos slices tall 58mm and 80mm rasters into safe GS v 0 bands`() {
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

            // Verify second GS v 0 band header starts immediately after first band
            val secondBandOffset = 5 + 8 + bytesPerRow * 255
            assertEquals(0x1D.toByte(), payload[secondBandOffset])
            assertEquals(0x76.toByte(), payload[secondBandOffset + 1])
            assertEquals(0x30.toByte(), payload[secondBandOffset + 2])
            assertEquals(45.toByte(), payload[secondBandOffset + 6]) // yL = 45
            assertFalse("Unexpected non-zero yH for 45-row band", payload[secondBandOffset + 7] != 0.toByte())
        }
    }
}

package com.example.printer

import android.graphics.Bitmap
import com.example.core.model.DitherMode
import com.example.core.model.PaperWidth

/**
 * 1-bit monochrome thermal print raster.
 * [dots] is row-major (`y * width + x`) where `true` = burn black thermal dot (bit 1),
 * and `false` = leave thermal paper white (bit 0).
 */
data class MonochromeRaster(
    val width: Int,
    val height: Int,
    val dots: BooleanArray,
) {
    init {
        require(width > 0 && height > 0) { "Raster dimensions must be positive." }
        require(dots.size == width * height) {
            "Dot buffer size (${dots.size}) must match width * height (${width * height})."
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MonochromeRaster) return false
        return width == other.width && height == other.height && dots.contentEquals(other.dots)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + dots.contentHashCode()
        return result
    }
}

/**
 * Pure-Kotlin 1-bit dithering engine tailored for monochrome thermal printers.
 * Supports Floyd-Steinberg, Atkinson, 8x8 Bayer Ordered Halftone, and Pure B&W Threshold.
 */
object ThermalDitheringEngine {

    // Normalized 8x8 Bayer threshold matrix (values 0..63)
    private val BAYER_8X8 = arrayOf(
        intArrayOf(0, 32, 8, 40, 2, 34, 10, 42),
        intArrayOf(48, 16, 56, 24, 50, 18, 58, 26),
        intArrayOf(12, 44, 4, 36, 14, 46, 6, 38),
        intArrayOf(60, 28, 52, 20, 62, 30, 54, 22),
        intArrayOf(3, 35, 11, 43, 1, 33, 9, 41),
        intArrayOf(51, 19, 59, 27, 49, 17, 57, 25),
        intArrayOf(15, 47, 7, 39, 13, 45, 5, 37),
        intArrayOf(63, 31, 55, 23, 61, 29, 53, 21),
    )

    /**
     * Convenience pipeline: resize [bitmap] to [paperWidth], extract luminance, and apply [mode].
     */
    fun ditherBitmap(
        bitmap: Bitmap,
        paperWidth: PaperWidth,
        mode: DitherMode,
        threshold: Int = 128,
    ): MonochromeRaster {
        val scaled = ThermalBitmapProcessor.resizeForPaperWidth(bitmap, paperWidth)
        val luma = ThermalBitmapProcessor.extractGrayscaleLuma(scaled)
        val width = scaled.width
        val height = scaled.height
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return ditherLuma(luma = luma, width = width, height = height, mode = mode, threshold = threshold)
    }

    /**
     * Converts a row-major grayscale luminance array ([0, 255]) into a 1-bit [MonochromeRaster].
     */
    fun ditherLuma(
        luma: IntArray,
        width: Int,
        height: Int,
        mode: DitherMode,
        threshold: Int = 128,
    ): MonochromeRaster {
        require(width > 0 && height > 0) { "Dimensions must be positive." }
        require(luma.size == width * height) { "Luma size must equal width * height." }
        val clampedThreshold = threshold.coerceIn(1, 254)

        val dots = when (mode) {
            DitherMode.FLOYD_STEINBERG -> applyFloydSteinberg(luma, width, height, clampedThreshold)
            DitherMode.ATKINSON -> applyAtkinson(luma, width, height, clampedThreshold)
            DitherMode.ORDERED_HALFTONE -> applyOrderedBayer(luma, width, height, clampedThreshold)
            DitherMode.THRESHOLD_BW -> applyPureThreshold(luma, clampedThreshold)
        }
        return MonochromeRaster(width = width, height = height, dots = dots)
    }

    private fun applyFloydSteinberg(
        luma: IntArray,
        width: Int,
        height: Int,
        threshold: Int,
    ): BooleanArray {
        val buffer = FloatArray(luma.size) { luma[it].toFloat() }
        val dots = BooleanArray(luma.size)

        for (y in 0 until height) {
            val rowOffset = y * width
            val nextRowOffset = (y + 1) * width
            val hasNextRow = y + 1 < height

            for (x in 0 until width) {
                val idx = rowOffset + x
                val oldPixel = buffer[idx].coerceIn(0f, 255f)
                val isBlack = oldPixel < threshold
                dots[idx] = isBlack

                val newPixel = if (isBlack) 0f else 255f
                val err = oldPixel - newPixel

                if (x + 1 < width) {
                    buffer[idx + 1] += err * (7f / 16f)
                }
                if (hasNextRow) {
                    if (x > 0) {
                        buffer[nextRowOffset + x - 1] += err * (3f / 16f)
                    }
                    buffer[nextRowOffset + x] += err * (5f / 16f)
                    if (x + 1 < width) {
                        buffer[nextRowOffset + x + 1] += err * (1f / 16f)
                    }
                }
            }
        }
        return dots
    }

    /**
     * Atkinson dithering diffuses 6/8 (75%) of quantization error, preserving crisp highlights
     * and punchy mid-tone contrast that reads exceptionally well on 203 DPI thermal paper.
     */
    private fun applyAtkinson(
        luma: IntArray,
        width: Int,
        height: Int,
        threshold: Int,
    ): BooleanArray {
        val buffer = FloatArray(luma.size) { luma[it].toFloat() }
        val dots = BooleanArray(luma.size)

        for (y in 0 until height) {
            val row0 = y * width
            val row1 = (y + 1) * width
            val row2 = (y + 2) * width
            val hasRow1 = y + 1 < height
            val hasRow2 = y + 2 < height

            for (x in 0 until width) {
                val idx = row0 + x
                val oldPixel = buffer[idx].coerceIn(0f, 255f)
                val isBlack = oldPixel < threshold
                dots[idx] = isBlack

                val newPixel = if (isBlack) 0f else 255f
                val eighthErr = (oldPixel - newPixel) / 8f

                if (x + 1 < width) buffer[idx + 1] += eighthErr
                if (x + 2 < width) buffer[idx + 2] += eighthErr

                if (hasRow1) {
                    if (x > 0) buffer[row1 + x - 1] += eighthErr
                    buffer[row1 + x] += eighthErr
                    if (x + 1 < width) buffer[row1 + x + 1] += eighthErr
                }

                if (hasRow2) {
                    buffer[row2 + x] += eighthErr
                }
            }
        }
        return dots
    }

    /**
     * 8x8 Bayer ordered halftone matrix producing clean, regular retro dot patterns.
     */
    private fun applyOrderedBayer(
        luma: IntArray,
        width: Int,
        height: Int,
        threshold: Int,
    ): BooleanArray {
        val dots = BooleanArray(luma.size)
        // Bias lets threshold shifts still lighten or darken the halftone grid
        val bias = threshold - 128

        for (y in 0 until height) {
            val bayerRow = BAYER_8X8[y and 7]
            val rowOffset = y * width
            for (x in 0 until width) {
                val idx = rowOffset + x
                // Map matrix cell [0..63] to [2..254]
                val cellThreshold = ((bayerRow[x and 7] * 255) / 64 + bias).coerceIn(1, 254)
                dots[idx] = luma[idx] < cellThreshold
            }
        }
        return dots
    }

    private fun applyPureThreshold(
        luma: IntArray,
        threshold: Int,
    ): BooleanArray {
        val dots = BooleanArray(luma.size)
        for (i in luma.indices) {
            dots[i] = luma[i] < threshold
        }
        return dots
    }
}

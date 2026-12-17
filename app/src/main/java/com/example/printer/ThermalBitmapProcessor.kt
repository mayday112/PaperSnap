package com.example.printer

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.model.PaperWidth
import kotlin.math.roundToInt

/**
 * Prepares bitmaps for 1-bit thermal printing:
 * - Aspect-ratio-preserving scaling to 384px (58mm) or 576px (80mm)
 * - Perceptual grayscale luminance extraction with white-paper alpha compositing
 * - High-contrast 1-bit monochrome preview bitmap generation
 */
object ThermalBitmapProcessor {

    const val DEFAULT_PAPER_COLOR: Int = 0xFFF5F3EE.toInt()
    const val DEFAULT_INK_COLOR: Int = 0xFF141414.toInt()

    /**
     * Scales [source] to match the configured [paperWidth] dot width while preserving aspect ratio.
     */
    fun resizeForPaperWidth(
        source: Bitmap,
        paperWidth: PaperWidth,
    ): Bitmap {
        val targetWidth = paperWidth.pixelWidth
        require(source.width > 0 && source.height > 0) { "Source bitmap must have positive dimensions." }
        if (source.width == targetWidth) {
            return source
        }
        val aspectRatio = source.height.toFloat() / source.width.toFloat()
        val targetHeight = (targetWidth * aspectRatio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
    }

    /**
     * Converts [bitmap] pixels into perceptual grayscale luminance values in [0, 255].
     * Transparent pixels are alpha-blended onto white thermal paper (255) so transparent
     * regions never print as solid black blocks.
     */
    fun extractGrayscaleLuma(bitmap: Bitmap): IntArray {
        val width = bitmap.width
        val height = bitmap.height
        val count = width * height
        val pixels = IntArray(count)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val luma = IntArray(count)
        for (i in 0 until count) {
            val argb = pixels[i]
            val a = Color.alpha(argb)
            if (a == 0) {
                luma[i] = 255
                continue
            }
            var r = Color.red(argb)
            var g = Color.green(argb)
            var b = Color.blue(argb)

            if (a < 255) {
                // Blend onto white thermal paper background
                val invAlpha = 255 - a
                r = (r * a + 255 * invAlpha) / 255
                g = (g * a + 255 * invAlpha) / 255
                b = (b * a + 255 * invAlpha) / 255
            }

            // Standard BT.601 perceptual luminance
            luma[i] = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255)
        }
        return luma
    }

    /**
     * Materializes a 1-bit [MonochromeRaster] back into an ARGB_8888 [Bitmap] for live previewing.
     */
    fun createPreviewBitmap(
        raster: MonochromeRaster,
        paperColor: Int = DEFAULT_PAPER_COLOR,
        inkColor: Int = DEFAULT_INK_COLOR,
    ): Bitmap {
        val count = raster.width * raster.height
        val pixels = IntArray(count)
        val dots = raster.dots
        for (i in 0 until count) {
            pixels[i] = if (dots[i]) inkColor else paperColor
        }
        return Bitmap.createBitmap(raster.width, raster.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, raster.width, 0, 0, raster.width, raster.height)
        }
    }
}

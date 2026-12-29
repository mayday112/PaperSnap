package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import com.example.core.model.CreativeEffect
import com.example.core.model.CropAspectRatio
import com.example.core.model.DitherMode
import com.example.core.model.PaperWidth
import com.example.printer.MonochromeRaster
import com.example.printer.ThermalBitmapProcessor
import com.example.printer.ThermalDitheringEngine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ThermalEditParams(
    val aspectRatio: CropAspectRatio = CropAspectRatio.INSTAX_3_4,
    val cropScale: Float = 1.0f, // 1.0f..3.0f pinch-to-zoom framing
    val cropPanX: Float = 0f,    // -1.0f..1.0f normalized horizontal framing offset
    val cropPanY: Float = 0f,    // -1.0f..1.0f normalized vertical framing offset
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val autoContrast: Boolean = false,
    val gammaLift: Float = DEFAULT_GAMMA_LIFT, // >1.0 lifts midtones/shadows to counter thermal dot gain
    val brightness: Float = 0f, // -0.6f..+0.6f
    val contrast: Float = 1.0f, // 0.5f..1.8f
    val sharpness: Float = 0.25f, // 0.0f..1.0f
    val ditherMode: DitherMode = DitherMode.FLOYD_STEINBERG,
    val creativeEffect: CreativeEffect = CreativeEffect.NONE,
    val polaroidFrameEnabled: Boolean = true,
    val captionText: String = "",
    val dateStampEnabled: Boolean = true,
) {
    val isCustomFramed: Boolean
        get() = cropScale > 1.01f || kotlin.math.abs(cropPanX) > 0.01f || kotlin.math.abs(cropPanY) > 0.01f

    companion object {
        const val DEFAULT_GAMMA_LIFT = 1.35f
        const val MIN_GAMMA_LIFT = 0.70f
        const val MAX_GAMMA_LIFT = 2.20f
        const val MIN_CROP_SCALE = 1.0f
        const val MAX_CROP_SCALE = 3.0f
    }
}

data class ThermalRenderResult(
    val raster: MonochromeRaster,
    val previewBitmap: Bitmap,
)

/**
 * Pure-Kotlin + Android Graphics pipeline that transforms a captured/picked photo into an
 * exact 1-bit monochrome thermal print raster + WYSIWYG preview bitmap with thermal dot-gain
 * gamma compensation and interactive pinch/drag crop framing.
 */
object ThermalImagePipeline {

    private const val MAX_DECODE_DIMENSION = 1440
    private val DATE_STAMP_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("''yy MM dd")

    fun currentAnalogDateStamp(): String = LocalDate.now().format(DATE_STAMP_FORMATTER)

    fun decodeSourceBitmap(context: Context, uri: Uri): Result<Bitmap> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > MAX_DECODE_DIMENSION) {
                    val scale = MAX_DECODE_DIMENSION.toFloat() / maxSide.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / sampleSize > MAX_DECODE_DIMENSION) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Unable to open image stream.")
        }
    }

    /**
     * Executes the full thermal pipeline:
     * Rotate/Flip -> Interactive Pinch/Pan Aspect Crop -> Scale to paper dot width ->
     * Auto-Contrast -> Thermal Dot-Gain Gamma Lift -> Sharpness/Tone/Effects ->
     * 1-Bit Dither (with global darkness threshold bias) -> Crisp Date Stamp & Polaroid Frame.
     */
    fun renderThermalOutput(
        source: Bitmap,
        params: ThermalEditParams,
        paperWidth: PaperWidth,
        ditherThreshold: Int = 128,
        captionTypeface: Typeface?,
        dateStampTypeface: Typeface?,
    ): ThermalRenderResult {
        val totalWidth = paperWidth.pixelWidth

        // 1. Rotate & Horizontal Flip
        val transformed = applyTransform(source, params.rotationDegrees, params.flipHorizontal)

        // 2. Interactive Aspect Ratio Crop + Pinch Zoom + Drag Pan
        val cropped = applyCrop(
            source = transformed,
            aspectRatio = params.aspectRatio,
            cropScale = params.cropScale,
            cropPanX = params.cropPanX,
            cropPanY = params.cropPanY,
        )
        if (transformed !== source && transformed !== cropped) {
            transformed.recycle()
        }

        // 3. Scale photo content width (accounting for Polaroid white side border if enabled)
        val sideBorderPx = if (params.polaroidFrameEnabled) (totalWidth * 0.055f).roundToInt() else 0
        val photoTargetWidth = (totalWidth - sideBorderPx * 2).coerceAtLeast(64)
        val photoAspect = cropped.height.toFloat() / cropped.width.toFloat()
        val photoTargetHeight = (photoTargetWidth * photoAspect).roundToInt().coerceAtLeast(64)

        val scaledPhoto = Bitmap.createScaledBitmap(cropped, photoTargetWidth, photoTargetHeight, true)
        if (cropped !== source && cropped !== scaledPhoto) {
            cropped.recycle()
        }

        // 4. Extract perceptual grayscale luma
        var luma = ThermalBitmapProcessor.extractGrayscaleLuma(scaledPhoto)
        if (scaledPhoto !== source) {
            scaledPhoto.recycle()
        }

        // 5. Optional Auto-Contrast (2nd..98th percentile stretch)
        if (params.autoContrast) {
            luma = applyAutoContrast(luma)
        }

        // 6. Thermal Dot-Gain Compensation (Gamma Lift)
        luma = applyGammaLift(luma, params.gammaLift)

        // 7. Soft Focus / Unsharp Mask Sharpness
        if (params.creativeEffect == CreativeEffect.SOFT_FOCUS) {
            luma = applySoftFocus(luma, photoTargetWidth, photoTargetHeight)
        }
        if (params.sharpness > 0.01f && params.creativeEffect != CreativeEffect.SOFT_FOCUS) {
            luma = applyUnsharpMask(luma, photoTargetWidth, photoTargetHeight, params.sharpness)
        }

        // 8. Brightness, Contrast, and Creative Effects
        luma = applyToneAndEffects(
            luma = luma,
            width = photoTargetWidth,
            height = photoTargetHeight,
            brightness = params.brightness,
            contrast = params.contrast,
            effect = params.creativeEffect,
        )

        // 9. 1-bit Thermal Dithering with calibrated darkness threshold bias
        val photoRaster = ThermalDitheringEngine.ditherLuma(
            luma = luma,
            width = photoTargetWidth,
            height = photoTargetHeight,
            mode = params.ditherMode,
            threshold = ditherThreshold,
        )

        // 10. Crisp 1-bit Date Stamp & Polaroid Frame + Caption
        val finalRaster = composeOverlaysAndFrame(
            photoRaster = photoRaster,
            totalWidth = totalWidth,
            sideBorderPx = sideBorderPx,
            polaroidFrameEnabled = params.polaroidFrameEnabled,
            captionText = params.captionText,
            dateStampEnabled = params.dateStampEnabled,
            captionTypeface = captionTypeface,
            dateStampTypeface = dateStampTypeface,
        )

        val previewBitmap = ThermalBitmapProcessor.createPreviewBitmap(finalRaster)
        return ThermalRenderResult(
            raster = finalRaster,
            previewBitmap = previewBitmap,
        )
    }

    /**
     * Applies power-law gamma lift (`out = 255 * (in / 255)^(1 / gamma)`).
     * Values > 1.0 open up dark shadows and midtones to counter physical thermal dot bloom.
     */
    fun applyGammaLift(luma: IntArray, gammaLift: Float): IntArray {
        val clampedGamma = gammaLift.coerceIn(
            ThermalEditParams.MIN_GAMMA_LIFT,
            ThermalEditParams.MAX_GAMMA_LIFT,
        )
        if (kotlin.math.abs(clampedGamma - 1.0f) < 0.01f) return luma

        val invGamma = 1.0 / clampedGamma.toDouble()
        val lut = IntArray(256) { v ->
            (255.0 * (v / 255.0).pow(invGamma)).roundToInt().coerceIn(0, 255)
        }
        return IntArray(luma.size) { i -> lut[luma[i].coerceIn(0, 255)] }
    }

    /**
     * Stretches luminance between the 2nd and 98th histogram percentiles so low-contrast
     * or underexposed photos gain crisp highlights and defined shadows before dithering.
     */
    fun applyAutoContrast(luma: IntArray): IntArray {
        if (luma.isEmpty()) return luma
        val histogram = IntArray(256)
        for (v in luma) {
            histogram[v.coerceIn(0, 255)]++
        }

        val total = luma.size
        val lowTarget = (total * 0.02f).roundToInt()
        val highTarget = (total * 0.98f).roundToInt()

        var cumulative = 0
        var low = 0
        var high = 255
        for (i in 0..255) {
            cumulative += histogram[i]
            if (cumulative >= lowTarget) {
                low = i
                break
            }
        }
        cumulative = 0
        for (i in 0..255) {
            cumulative += histogram[i]
            if (cumulative >= highTarget) {
                high = i
                break
            }
        }

        val span = (high - low).coerceAtLeast(16)
        return IntArray(luma.size) { i ->
            (((luma[i] - low) * 255f) / span).roundToInt().coerceIn(0, 255)
        }
    }

    private fun applyTransform(
        source: Bitmap,
        rotationDegrees: Int,
        flipHorizontal: Boolean,
    ): Bitmap {
        val normalizedRot = ((rotationDegrees % 360) + 360) % 360
        if (normalizedRot == 0 && !flipHorizontal) return source

        val matrix = Matrix().apply {
            if (normalizedRot != 0) {
                postRotate(normalizedRot.toFloat())
            }
            if (flipHorizontal) {
                postScale(-1f, 1f)
            }
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun applyCrop(
        source: Bitmap,
        aspectRatio: CropAspectRatio,
        cropScale: Float,
        cropPanX: Float,
        cropPanY: Float,
    ): Bitmap {
        val srcW = source.width
        val srcH = source.height
        val targetRatio = aspectRatio.ratio

        val baseW: Int
        val baseH: Int
        if (targetRatio == null) {
            baseW = srcW
            baseH = srcH
        } else {
            val currentRatio = srcW.toFloat() / srcH.toFloat()
            if (currentRatio > targetRatio) {
                baseH = srcH
                baseW = (srcH * targetRatio).roundToInt().coerceIn(1, srcW)
            } else {
                baseW = srcW
                baseH = (srcW / targetRatio).roundToInt().coerceIn(1, srcH)
            }
        }

        val clampedScale = cropScale.coerceIn(
            ThermalEditParams.MIN_CROP_SCALE,
            ThermalEditParams.MAX_CROP_SCALE,
        )
        val cropW = (baseW / clampedScale).roundToInt().coerceIn(32, srcW)
        val cropH = (baseH / clampedScale).roundToInt().coerceIn(32, srcH)

        // Pan moves the photo inside the frame: dragging right (+panX) reveals more of the left side
        val maxShiftX = ((srcW - cropW) / 2f).coerceAtLeast(0f)
        val maxShiftY = ((srcH - cropH) / 2f).coerceAtLeast(0f)
        val centerX = (srcW / 2f) - (cropPanX.coerceIn(-1f, 1f) * maxShiftX)
        val centerY = (srcH / 2f) - (cropPanY.coerceIn(-1f, 1f) * maxShiftY)

        val left = (centerX - cropW / 2f).roundToInt().coerceIn(0, (srcW - cropW).coerceAtLeast(0))
        val top = (centerY - cropH / 2f).roundToInt().coerceIn(0, (srcH - cropH).coerceAtLeast(0))

        if (left == 0 && top == 0 && cropW == srcW && cropH == srcH) {
            return source
        }
        return Bitmap.createBitmap(source, left, top, cropW, cropH)
    }

    private fun applyUnsharpMask(
        luma: IntArray,
        width: Int,
        height: Int,
        amount: Float,
    ): IntArray {
        val out = IntArray(luma.size)
        val strength = amount.coerceIn(0f, 1f) * 1.35f

        for (y in 0 until height) {
            val row = y * width
            val prevRow = (y - 1).coerceAtLeast(0) * width
            val nextRow = (y + 1).coerceAtMost(height - 1) * width
            for (x in 0 until width) {
                val left = (x - 1).coerceAtLeast(0)
                val right = (x + 1).coerceAtMost(width - 1)
                val center = luma[row + x]
                val avg = (
                    luma[prevRow + left] + luma[prevRow + x] + luma[prevRow + right] +
                        luma[row + left] + center + luma[row + right] +
                        luma[nextRow + left] + luma[nextRow + x] + luma[nextRow + right]
                    ) / 9
                val sharpened = center + ((center - avg) * strength).roundToInt()
                out[row + x] = sharpened.coerceIn(0, 255)
            }
        }
        return out
    }

    private fun applySoftFocus(
        luma: IntArray,
        width: Int,
        height: Int,
    ): IntArray {
        val temp = IntArray(luma.size)
        val blurred = IntArray(luma.size)
        val radius = 3

        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                var sum = 0
                var count = 0
                val xStart = (x - radius).coerceAtLeast(0)
                val xEnd = (x + radius).coerceAtMost(width - 1)
                for (nx in xStart..xEnd) {
                    sum += luma[row + nx]
                    count++
                }
                temp[row + x] = sum / count
            }
        }

        for (y in 0 until height) {
            val row = y * width
            val yStart = (y - radius).coerceAtLeast(0)
            val yEnd = (y + radius).coerceAtMost(height - 1)
            for (x in 0 until width) {
                var sum = 0
                var count = 0
                for (ny in yStart..yEnd) {
                    sum += temp[ny * width + x]
                    count++
                }
                val glow = sum / count
                val orig = luma[row + x]
                blurred[row + x] = ((orig * 45 + glow * 55) / 100).coerceIn(0, 255)
            }
        }
        return blurred
    }

    private fun applyToneAndEffects(
        luma: IntArray,
        width: Int,
        height: Int,
        brightness: Float,
        contrast: Float,
        effect: CreativeEffect,
    ): IntArray {
        val out = IntArray(luma.size)
        val brightOffset = brightness * 255f
        val halfW = width * 0.5f
        val halfH = height * 0.5f
        val maxDist = hypot(halfW.toDouble(), halfH.toDouble()).toFloat().coerceAtLeast(1f)

        for (y in 0 until height) {
            val row = y * width
            val dy = y - halfH
            for (x in 0 until width) {
                val idx = row + x
                var v = ((luma[idx] - 128f) * contrast) + 128f + brightOffset

                when (effect) {
                    CreativeEffect.VIGNETTE -> {
                        val dx = x - halfW
                        val normDist = sqrt(dx * dx + dy * dy) / maxDist
                        val falloff = ((normDist - 0.42f) / 0.58f).coerceIn(0f, 1f)
                        v *= (1f - falloff * falloff * 0.68f)
                    }
                    CreativeEffect.FILM_GRAIN -> {
                        val hash = ((x * 374761393) xor (y * 668265263)) * 1274126177
                        val noise = (((hash ushr 24) and 0xFF) - 128) * 0.34f
                        v += noise
                    }
                    CreativeEffect.INVERT -> {
                        v = 255f - v.coerceIn(0f, 255f)
                    }
                    CreativeEffect.NONE,
                    CreativeEffect.SOFT_FOCUS -> Unit
                }

                out[idx] = v.roundToInt().coerceIn(0, 255)
            }
        }
        return out
    }

    private fun composeOverlaysAndFrame(
        photoRaster: MonochromeRaster,
        totalWidth: Int,
        sideBorderPx: Int,
        polaroidFrameEnabled: Boolean,
        captionText: String,
        dateStampEnabled: Boolean,
        captionTypeface: Typeface?,
        dateStampTypeface: Typeface?,
    ): MonochromeRaster {
        val topBorderPx = if (polaroidFrameEnabled) sideBorderPx else 0
        val bottomChinPx = if (polaroidFrameEnabled) (totalWidth * 0.21f).roundToInt() else 0
        val finalHeight = topBorderPx + photoRaster.height + bottomChinPx

        val composedDots = BooleanArray(totalWidth * finalHeight) { false }

        for (py in 0 until photoRaster.height) {
            val dstRow = (topBorderPx + py) * totalWidth + sideBorderPx
            val srcRow = py * photoRaster.width
            System.arraycopy(photoRaster.dots, srcRow, composedDots, dstRow, photoRaster.width)
        }

        if (polaroidFrameEnabled) {
            val left = sideBorderPx
            val right = sideBorderPx + photoRaster.width - 1
            val top = topBorderPx
            val bottom = topBorderPx + photoRaster.height - 1
            for (x in left..right) {
                composedDots[top * totalWidth + x] = true
                composedDots[bottom * totalWidth + x] = true
            }
            for (y in top..bottom) {
                composedDots[y * totalWidth + left] = true
                composedDots[y * totalWidth + right] = true
            }
        }

        val hasCaption = polaroidFrameEnabled && captionText.isNotBlank()
        if (!dateStampEnabled && !hasCaption) {
            return MonochromeRaster(width = totalWidth, height = finalHeight, dots = composedDots)
        }

        val overlayBitmap = Bitmap.createBitmap(totalWidth, finalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlayBitmap)

        if (dateStampEnabled) {
            val stamp = currentAnalogDateStamp()
            val textSizePx = (totalWidth * 0.044f).coerceAtLeast(15f)
            val stampRight = (sideBorderPx + photoRaster.width - (totalWidth * 0.03f))
            val stampBaseline = (topBorderPx + photoRaster.height - (totalWidth * 0.03f))

            val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = textSizePx
                textAlign = Paint.Align.RIGHT
                style = Paint.Style.STROKE
                strokeWidth = (totalWidth * 0.012f).coerceAtLeast(4f)
                typeface = dateStampTypeface ?: Typeface.MONOSPACE
                isFakeBoldText = true
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = textSizePx
                textAlign = Paint.Align.RIGHT
                style = Paint.Style.FILL
                typeface = dateStampTypeface ?: Typeface.MONOSPACE
                isFakeBoldText = true
            }
            canvas.drawText(stamp, stampRight, stampBaseline, outlinePaint)
            canvas.drawText(stamp, stampRight, stampBaseline, fillPaint)
        }

        if (hasCaption) {
            val cleanCaption = captionText.trim().take(36)
            val captionSizePx = (totalWidth * 0.072f).coerceAtLeast(24f)
            val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = captionSizePx
                textAlign = Paint.Align.CENTER
                typeface = captionTypeface ?: Typeface.SERIF
            }
            val chinCenterY = topBorderPx + photoRaster.height + (bottomChinPx * 0.54f)
            val fm = captionPaint.fontMetrics
            val baseline = chinCenterY - (fm.ascent + fm.descent) / 2f
            canvas.drawText(cleanCaption, totalWidth / 2f, baseline, captionPaint)
        }

        val overlayPixels = IntArray(totalWidth * finalHeight)
        overlayBitmap.getPixels(overlayPixels, 0, totalWidth, 0, 0, totalWidth, finalHeight)
        overlayBitmap.recycle()

        for (i in overlayPixels.indices) {
            val argb = overlayPixels[i]
            val alpha = Color.alpha(argb)
            if (alpha > 110) {
                val r = Color.red(argb)
                val g = Color.green(argb)
                val b = Color.blue(argb)
                val lum = (299 * r + 587 * g + 114 * b) / 1000
                composedDots[i] = lum < 128
            }
        }

        return MonochromeRaster(width = totalWidth, height = finalHeight, dots = composedDots)
    }
}

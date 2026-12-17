package com.example.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import com.example.core.model.LensCategory
import com.example.core.model.PhysicalLens
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Inspects device cameras via Camera2 [CameraManager] to discover addressable physical lenses
 * (Ultrawide, Wide/Main, Telephoto, Front) with 35mm-equivalent focal length heuristics and
 * zoom-ratio fallback support for logical multi-camera devices.
 */
class PhysicalLensDiscovery(
    private val context: Context,
) {
    private data class CandidateLens(
        val cameraId: String,
        val facing: Int,
        val focalLengthMm: Float?,
        val equivalent35mm: Float?,
        val zoomRatioFallback: Float? = null,
    )

    fun discoverLenses(): List<PhysicalLens> {
        val cameraManager = context.getSystemService(CameraManager::class.java) ?: return emptyList()
        val cameraIds = try {
            cameraManager.cameraIdList
        } catch (_: Exception) {
            return emptyList()
        }

        val backCandidates = mutableListOf<CandidateLens>()
        val frontCandidates = mutableListOf<CandidateLens>()

        for (id in cameraIds) {
            val chars = try {
                cameraManager.getCameraCharacteristics(id)
            } catch (_: Exception) {
                continue
            }

            val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: continue
            if (facing != CameraCharacteristics.LENS_FACING_BACK &&
                facing != CameraCharacteristics.LENS_FACING_FRONT
            ) {
                continue
            }

            val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            val eq35 = computeEquivalent35mm(chars, focal)
            val candidate = CandidateLens(
                cameraId = id,
                facing = facing,
                focalLengthMm = focal,
                equivalent35mm = eq35,
            )

            if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                backCandidates += candidate
                // Also probe logical multi-camera zoom range for devices that hide ultrawide/tele
                // behind a single logical rear camera ID
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val zoomRange = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                    if (zoomRange != null) {
                        if (zoomRange.lower <= 0.75f && backCandidates.none { (it.equivalent35mm ?: 26f) < 20f }) {
                            backCandidates += CandidateLens(
                                cameraId = id,
                                facing = facing,
                                focalLengthMm = focal?.let { it * zoomRange.lower },
                                equivalent35mm = (eq35 ?: 26f) * zoomRange.lower,
                                zoomRatioFallback = zoomRange.lower.coerceIn(0.5f, 0.7f),
                            )
                        }
                    }
                }
            } else {
                frontCandidates += candidate
            }
        }

        val discovered = mutableListOf<PhysicalLens>()

        // Classify rear cameras into Ultrawide, Wide (Main), and Telephoto
        val sortedBack = backCandidates
            .distinctBy { "${it.cameraId}_${it.zoomRatioFallback ?: 1f}" }
            .sortedBy { it.equivalent35mm ?: 26f }

        // Main wide is the first non-fallback lens closest to ~24-28mm equivalent
        val mainWide = sortedBack
            .filter { it.zoomRatioFallback == null }
            .minByOrNull { kotlin.math.abs((it.equivalent35mm ?: 26f) - 26f) }
            ?: sortedBack.firstOrNull()

        val mainEq = mainWide?.equivalent35mm ?: 26f

        val ultrawide = sortedBack
            .filter { it !== mainWide }
            .filter { candidate ->
                val eq = candidate.equivalent35mm
                (eq != null && eq < mainEq * 0.78f) || candidate.zoomRatioFallback != null
            }
            .minByOrNull { it.equivalent35mm ?: 14f }

        val telephoto = sortedBack
            .filter { it !== mainWide && it !== ultrawide && it.zoomRatioFallback == null }
            .filter { candidate ->
                val eq = candidate.equivalent35mm
                eq != null && eq > mainEq * 1.45f
            }
            .maxByOrNull { it.equivalent35mm ?: 70f }

        ultrawide?.let { uw ->
            val ratio = uw.zoomRatioFallback ?: ((uw.equivalent35mm ?: 13f) / mainEq)
            discovered += PhysicalLens(
                id = "rear_uw_${uw.cameraId}_${uw.zoomRatioFallback ?: "phys"}",
                cameraId = uw.cameraId,
                label = "${formatZoomFactor(ratio.coerceIn(0.5f, 0.8f))} UW",
                category = LensCategory.ULTRAWIDE,
                focalLengthMm = uw.focalLengthMm,
                zoomRatioFallback = uw.zoomRatioFallback,
            )
        }

        mainWide?.let { wide ->
            discovered += PhysicalLens(
                id = "rear_wide_${wide.cameraId}",
                cameraId = wide.cameraId,
                label = "1× WIDE",
                category = LensCategory.WIDE,
                focalLengthMm = wide.focalLengthMm,
                zoomRatioFallback = null,
            )
        }

        telephoto?.let { tele ->
            val ratio = ((tele.equivalent35mm ?: (mainEq * 2f)) / mainEq).coerceIn(1.8f, 10f)
            discovered += PhysicalLens(
                id = "rear_tele_${tele.cameraId}",
                cameraId = tele.cameraId,
                label = "${formatZoomFactor(ratio)} TELE",
                category = LensCategory.TELEPHOTO,
                focalLengthMm = tele.focalLengthMm,
                zoomRatioFallback = null,
            )
        }

        frontCandidates.firstOrNull()?.let { front ->
            discovered += PhysicalLens(
                id = "front_${front.cameraId}",
                cameraId = front.cameraId,
                label = "FRONT",
                category = LensCategory.FRONT,
                focalLengthMm = front.focalLengthMm,
                zoomRatioFallback = null,
            )
        }

        return discovered
    }

    private fun computeEquivalent35mm(
        chars: CameraCharacteristics,
        focalLengthMm: Float?,
    ): Float? {
        if (focalLengthMm == null || focalLengthMm <= 0f) return null
        val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
        val sensorDiagonal = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble()).toFloat()
        if (sensorDiagonal <= 0f) return null
        // 35mm full-frame diagonal = 43.266mm
        return focalLengthMm * (43.266f / sensorDiagonal)
    }

    private fun formatZoomFactor(value: Float): String {
        val roundedHalf = (value * 2f).roundToInt() / 2f
        return if (roundedHalf % 1f == 0f) {
            "${roundedHalf.toInt()}×"
        } else {
            "${roundedHalf}×"
        }
    }
}

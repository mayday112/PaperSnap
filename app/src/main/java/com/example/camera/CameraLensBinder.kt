package com.example.camera

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraFilter
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.core.model.LensCategory
import com.example.core.model.PhysicalLens
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Bridges CameraX lifecycle binding with Camera2Interop physical camera ID selection
 * so users can switch cleanly across Ultrawide, Wide/Main, Telephoto, and Front lenses.
 */
object CameraLensBinder {

    @OptIn(ExperimentalCamera2Interop::class)
    fun buildCameraSelector(lens: PhysicalLens): CameraSelector {
        val targetCameraId = lens.cameraId
        val fallbackFacing = if (lens.category == LensCategory.FRONT) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }

        val physicalIdFilter = CameraFilter { cameraInfos: List<CameraInfo> ->
            val matched = cameraInfos.filter { info ->
                runCatching { Camera2CameraInfo.from(info).cameraId == targetCameraId }
                    .getOrDefault(false)
            }
            if (matched.isNotEmpty()) {
                matched
            } else {
                // Safe fallback if the physical sub-camera isn't directly bindable by CameraX
                cameraInfos.filter { info ->
                    runCatching { info.lensFacing == fallbackFacing }.getOrDefault(false)
                }.ifEmpty { cameraInfos.take(1) }
            }
        }

        return CameraSelector.Builder()
            .addCameraFilter(physicalIdFilter)
            .build()
    }

    fun bindLens(
        cameraProvider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lens: PhysicalLens,
        flashMode: Int,
    ): Pair<Camera, ImageCapture> {
        val preview = Preview.Builder()
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        val imageCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(flashMode)
            .build()

        val selector = buildCameraSelector(lens)

        cameraProvider.unbindAll()
        val camera = cameraProvider.bindToLifecycle(
            lifecycleOwner,
            selector,
            preview,
            imageCapture,
        )

        // Apply logical zoom-ratio fallback if this lens is exposed through a logical multi-camera
        val zoomState = camera.cameraInfo.zoomState.value
        val desiredZoom = lens.zoomRatioFallback ?: 1.0f
        if (zoomState != null) {
            val clamped = desiredZoom.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
            camera.cameraControl.setZoomRatio(clamped)
        } else {
            camera.cameraControl.setZoomRatio(desiredZoom)
        }

        return camera to imageCapture
    }

    fun triggerTapToFocus(
        camera: Camera?,
        previewView: PreviewView,
        x: Float,
        y: Float,
    ) {
        if (camera == null) return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
        )
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        camera.cameraControl.startFocusAndMetering(action)
    }

    fun captureToCache(
        context: Context,
        imageCapture: ImageCapture,
        onSaved: (Uri) -> Unit,
        onError: (String) -> Unit,
    ) {
        val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
        // Clean old temporary captures so app cache stays tiny
        capturesDir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(5)
            ?.forEach { it.delete() }

        val photoFile = File(capturesDir, "papersnap_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = outputFileResults.savedUri ?: Uri.fromFile(photoFile)
                    onSaved(savedUri)
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(
                        exception.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Unable to capture photo. Please try again.",
                    )
                }
            },
        )
    }
}

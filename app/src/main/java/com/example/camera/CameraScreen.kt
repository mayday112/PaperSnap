package com.example.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.ImageCapture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.LocalVolumeShutterController
import com.example.R
import com.example.core.model.CropAspectRatio
import com.example.core.model.LensCategory
import com.example.core.model.PhysicalLens
import com.example.ui.theme.BrassHighlight
import com.example.ui.theme.BrassInk
import com.example.ui.theme.GraphiteChassis
import com.example.ui.theme.GraphiteDeck
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteRecessed
import com.example.ui.theme.HairlineSeam
import com.example.ui.theme.MachinedBrass
import com.example.ui.theme.ShutterRed
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.ThermalPaperWhite
import com.example.ui.theme.TitaniumSilver
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onPhotoReady: (Uri, CropAspectRatio) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val volumeShutterController = LocalVolumeShutterController.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            viewModel.refreshLenses()
        }
    }

    // Zero-permission Android Photo Picker (compliant with Android 10-14 & Google Play Policy)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onPhotoReady(uri, uiState.aspectGuide)
        }
    }

    val launchGalleryPicker: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    // CameraX controller references scoped to this screen
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var focusRingOffset by remember { mutableStateOf<Offset?>(null) }

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val canCapture = hasCameraPermission && imageCapture != null && !uiState.isCapturing

    val triggerShutterCapture: () -> Unit = {
        val capture = imageCapture
        if (canCapture && capture != null) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.onCaptureStarted()
            CameraLensBinder.captureToCache(
                context = context,
                imageCapture = capture,
                onSaved = { uri ->
                    viewModel.onCaptureComplete()
                    onPhotoReady(uri, uiState.aspectGuide)
                },
                onError = { err ->
                    viewModel.onCaptureError(err)
                },
            )
        }
    }

    val latestShutterAction by rememberUpdatedState(triggerShutterCapture)

    // Register hardware Volume Up / Volume Down physical shutter while viewfinder is active
    DisposableEffect(volumeShutterController, hasCameraPermission) {
        if (hasCameraPermission) {
            volumeShutterController.onVolumeShutter = { latestShutterAction() }
        } else {
            volumeShutterController.onVolumeShutter = null
        }
        onDispose {
            volumeShutterController.onVolumeShutter = null
        }
    }

    // Apply live monochrome preview effect directly on PreviewView (does not alter JPEG capture)
    LaunchedEffect(previewView, uiState.isMonochromePreview) {
        applyMonochromePreviewFilter(
            previewView = previewView,
            enabled = uiState.isMonochromePreview,
        )
    }

    // Acquire ProcessCameraProvider once camera permission is granted
    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { provider ->
                        cameraProvider = provider
                        viewModel.refreshLenses()
                    }
                    .onFailure { err ->
                        viewModel.onCaptureError(
                            err.localizedMessage ?: "Camera initialization failed.",
                        )
                    }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    // Rebind CameraX whenever the selected physical lens or provider changes
    LaunchedEffect(cameraProvider, uiState.activeLens, hasCameraPermission) {
        val provider = cameraProvider ?: return@LaunchedEffect
        val lens = uiState.activeLens ?: return@LaunchedEffect
        if (!hasCameraPermission) return@LaunchedEffect

        runCatching {
            CameraLensBinder.bindLens(
                cameraProvider = provider,
                lifecycleOwner = lifecycleOwner,
                previewView = previewView,
                lens = lens,
                flashMode = uiState.flashMode.imageCaptureFlashMode,
            )
        }.onSuccess { (camera, capture) ->
            boundCamera = camera
            imageCapture = capture
            val expState = camera.cameraInfo.exposureState
            if (expState.isExposureCompensationSupported) {
                val range = expState.exposureCompensationRange
                viewModel.updateExposureCapabilities(
                    minIndex = range.lower,
                    maxIndex = range.upper,
                    stepEv = expState.exposureCompensationStep.toFloat(),
                    currentIndex = expState.exposureCompensationIndex,
                )
            } else {
                viewModel.updateExposureCapabilities(0, 0, 0f, 0)
            }
            viewModel.clearError()
        }.onFailure { err ->
            viewModel.onCaptureError(
                err.localizedMessage ?: "Could not switch to ${lens.label}.",
            )
        }
    }

    // Sync hardware CameraX exposure compensation live as the EV slider moves
    LaunchedEffect(boundCamera, uiState.exposureIndex, uiState.supportsExposureControl) {
        if (uiState.supportsExposureControl) {
            runCatching {
                boundCamera?.cameraControl?.setExposureCompensationIndex(uiState.exposureIndex)
            }
        }
    }

    // Sync flash mode immediately without rebinding the camera session
    LaunchedEffect(imageCapture, uiState.flashMode) {
        imageCapture?.flashMode = uiState.flashMode.imageCaptureFlashMode
    }

    // Fade out focus reticle after brief display
    LaunchedEffect(focusRingOffset) {
        if (focusRingOffset != null) {
            delay(950L)
            focusRingOffset = null
        }
    }

    DisposableEffect(cameraProvider) {
        onDispose {
            cameraProvider?.unbindAll()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // TOP HARDWARE RAIL: Brand / Printer Telemetry + Mono + Flash + Aspect + Settings
                CameraTopHardwareRail(
                    uiState = uiState,
                    onToggleMono = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleMonochromePreview()
                    },
                    onToggleFlash = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.cycleFlashMode()
                    },
                    onCycleAspect = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.cycleAspectGuide()
                    },
                    onOpenSettings = onOpenSettings,
                )

                Spacer(modifier = Modifier.height(10.dp))

                // LIVE VIEWFINDER OR CAMERA PERMISSION CARD
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(GraphiteDeck)
                        .border(1.dp, HairlineSeam, RoundedCornerShape(16.dp)),
                ) {
                    if (hasCameraPermission) {
                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(boundCamera) {
                                    detectTapGestures { offset ->
                                        focusRingOffset = offset
                                        CameraLensBinder.triggerTapToFocus(
                                            camera = boundCamera,
                                            previewView = previewView,
                                            x = offset.x,
                                            y = offset.y,
                                        )
                                    }
                                },
                        )

                        // Machined brass aspect framing guide overlay (3:4, 1:1, FREE)
                        AspectRatioGuideOverlay(
                            aspectGuide = uiState.aspectGuide,
                            focusOffset = focusRingOffset,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Active lens & viewfinder mode engraved badge inside top-left viewfinder
                        uiState.activeLens?.let { lens ->
                            val viewTag = if (uiState.isMonochromePreview) {
                                stringResource(R.string.camera_mono_label)
                            } else {
                                stringResource(R.string.camera_color_label)
                            }
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp),
                                color = GraphiteChassis.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, MachinedBrass.copy(alpha = 0.45f)),
                            ) {
                                Text(
                                    text = "${lens.label} · ${uiState.aspectGuide.label} · $viewTag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MachinedBrass,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        // Brief tactile shutter flash feedback
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.shutterFlashVisible,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ThermalPaperWhite.copy(alpha = 0.78f)),
                            )
                        }
                    } else {
                        CameraPermissionGate(
                            onGrantCamera = {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            onPickFromGallery = launchGalleryPicker,
                        )
                    }

                    // Non-blocking inline error banner if capture or lens switch fails
                    uiState.errorMessage?.let { errorMsg ->
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(12.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = GraphiteChassis.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, ShutterRed.copy(alpha = 0.75f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = ShutterRed,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ThermalPaperWhite,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // HARDWARE EV EXPOSURE COMPENSATION STRIP
                if (hasCameraPermission && uiState.supportsExposureControl) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ExposureCompensationStrip(
                        exposureIndex = uiState.exposureIndex,
                        minIndex = uiState.exposureMin,
                        maxIndex = uiState.exposureMax,
                        evValue = uiState.exposureEvValue,
                        onExposureChange = { idx ->
                            if (idx != uiState.exposureIndex) {
                                viewModel.setExposureIndex(idx)
                            }
                        },
                        onResetExposure = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.resetExposure()
                        },
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // PHYSICAL LENS SELECTOR BAR
                if (hasCameraPermission && uiState.availableLenses.isNotEmpty()) {
                    PhysicalLensSelectorBar(
                        lenses = uiState.availableLenses,
                        activeLensId = uiState.activeLens?.id,
                        onSelectLens = { lens ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.selectLens(lens)
                        },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // BOTTOM TACTILE CAMERA DECK (Gallery Picker · Machined Shutter · Flip Lens)
                CameraBottomDeck(
                    canCapture = canCapture,
                    isCapturing = uiState.isCapturing,
                    canFlipFrontBack = hasCameraPermission && uiState.canFlipFrontBack,
                    onGalleryClick = launchGalleryPicker,
                    onShutterClick = triggerShutterCapture,
                    onFlipClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleFrontBackLens()
                    },
                )
            }
        }
    }
}

private fun applyMonochromePreviewFilter(
    previewView: PreviewView,
    enabled: Boolean,
) {
    if (!enabled) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            previewView.setRenderEffect(null)
        } else {
            previewView.setLayerType(View.LAYER_TYPE_NONE, null)
        }
        return
    }

    // Perceptual grayscale + subtle thermal contrast boost for realistic B&W composition
    val desatMatrix = ColorMatrix().apply { setSaturation(0f) }
    val contrast = 1.12f
    val translate = (-0.5f * contrast + 0.5f) * 255f
    val contrastMatrix = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    desatMatrix.postConcat(contrastMatrix)
    val filter = ColorMatrixColorFilter(desatMatrix)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        previewView.setRenderEffect(RenderEffect.createColorFilterEffect(filter))
    } else {
        previewView.setLayerType(
            View.LAYER_TYPE_HARDWARE,
            Paint().apply { colorFilter = filter },
        )
    }
}

@Composable
private fun CameraTopHardwareRail(
    uiState: CameraUiState,
    onToggleMono: () -> Unit,
    onToggleFlash: () -> Unit,
    onCycleAspect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val isFrontLens = uiState.activeLens?.category == LensCategory.FRONT

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left: PaperSnap emblem + tappable printer/paper telemetry pill
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenSettings)
                .padding(vertical = 4.dp, horizontal = 4.dp)
                .testTag("camera_printer_status_chip"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (uiState.printerName != null) StatusEmerald else ShutterRed),
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = ThermalPaperWhite,
                    maxLines = 1,
                )
                val printerSummary = uiState.printerName ?: stringResource(R.string.camera_no_printer_short)
                Text(
                    text = "${uiState.paperWidth.widthMm}MM · ${uiState.printerProtocol.shortLabel} · $printerSummary",
                    style = MaterialTheme.typography.labelSmall,
                    color = TitaniumSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Right: MONO/CLR + Flash + Aspect Guide + Settings Gear (all >= 48.dp touch targets)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val monoCd = stringResource(R.string.camera_mono_toggle_cd)
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleMono)
                    .semantics { contentDescription = monoCd }
                    .testTag("camera_mono_toggle_button"),
                shape = RoundedCornerShape(8.dp),
                color = if (uiState.isMonochromePreview) MachinedBrass else GraphiteRecessed,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (uiState.isMonochromePreview) MachinedBrass else HairlineSeam,
                ),
            ) {
                Text(
                    text = if (uiState.isMonochromePreview) {
                        stringResource(R.string.camera_mono_label)
                    } else {
                        stringResource(R.string.camera_color_label)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (uiState.isMonochromePreview) BrassInk else TitaniumSilver,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            IconButton(
                onClick = onToggleFlash,
                enabled = !isFrontLens,
                modifier = Modifier.testTag("camera_flash_button"),
            ) {
                val flashIcon = when (uiState.flashMode) {
                    CameraFlashMode.OFF -> Icons.Filled.FlashOff
                    CameraFlashMode.AUTO -> Icons.Filled.FlashAuto
                    CameraFlashMode.ON -> Icons.Filled.FlashOn
                }
                Icon(
                    imageVector = flashIcon,
                    contentDescription = stringResource(R.string.camera_flash_cd),
                    tint = when {
                        isFrontLens -> TitaniumSilver.copy(alpha = 0.35f)
                        uiState.flashMode == CameraFlashMode.OFF -> TitaniumSilver
                        else -> MachinedBrass
                    },
                    modifier = Modifier.size(22.dp),
                )
            }

            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCycleAspect)
                    .testTag("camera_aspect_guide_button"),
                shape = RoundedCornerShape(8.dp),
                color = GraphiteRecessed,
                border = BorderStroke(1.dp, HairlineSeam),
            ) {
                Text(
                    text = uiState.aspectGuide.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MachinedBrass,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("open_settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.camera_open_settings_cd),
                    tint = MachinedBrass,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun ExposureCompensationStrip(
    exposureIndex: Int,
    minIndex: Int,
    maxIndex: Int,
    evValue: Float,
    onExposureChange: (Int) -> Unit,
    onResetExposure: () -> Unit,
) {
    val evFormatted = String.format(Locale.US, "%+.1f", evValue)
    val resetCd = stringResource(R.string.camera_ev_reset_cd)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = GraphiteDeck,
        border = BorderStroke(1.dp, HairlineSeam),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onResetExposure)
                    .semantics { contentDescription = resetCd }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("camera_ev_reset_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Exposure,
                    contentDescription = null,
                    tint = if (exposureIndex != 0) MachinedBrass else TitaniumSilver,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "${stringResource(R.string.camera_ev_label)} $evFormatted",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (exposureIndex != 0) MachinedBrass else TitaniumSilver,
                )
            }

            Slider(
                value = exposureIndex.coerceIn(minIndex, maxIndex).toFloat(),
                onValueChange = { raw ->
                    onExposureChange(raw.roundToInt().coerceIn(minIndex, maxIndex))
                },
                valueRange = minIndex.toFloat()..maxIndex.toFloat(),
                modifier = Modifier
                    .weight(1f)
                    .testTag("camera_ev_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = MachinedBrass,
                    activeTrackColor = MachinedBrass,
                    inactiveTrackColor = GraphiteElevated,
                ),
            )
        }
    }
}

@Composable
private fun PhysicalLensSelectorBar(
    lenses: List<PhysicalLens>,
    activeLensId: String?,
    onSelectLens: (PhysicalLens) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = GraphiteDeck,
        border = BorderStroke(1.dp, HairlineSeam),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lenses.forEach { lens ->
                val isSelected = lens.id == activeLensId
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectLens(lens) }
                        .testTag("lens_chip_${lens.id}"),
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) MachinedBrass else Color.Transparent,
                ) {
                    Text(
                        text = lens.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) BrassInk else TitaniumSilver,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraBottomDeck(
    canCapture: Boolean,
    isCapturing: Boolean,
    canFlipFrontBack: Boolean,
    onGalleryClick: () -> Unit,
    onShutterClick: () -> Unit,
    onFlipClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        shape = RoundedCornerShape(20.dp),
        color = GraphiteDeck,
        border = BorderStroke(1.dp, HairlineSeam),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Zero-permission Android Photo Picker button
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onGalleryClick)
                    .testTag("camera_gallery_button"),
                shape = RoundedCornerShape(14.dp),
                color = GraphiteRecessed,
                border = BorderStroke(1.dp, HairlineSeam),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = stringResource(R.string.camera_gallery_cd),
                        tint = ThermalPaperWhite,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            // Signature Machined-Brass & Graphite Tactile Shutter Button
            TactileShutterButton(
                enabled = canCapture,
                isCapturing = isCapturing,
                onClick = onShutterClick,
            )

            // Front/Rear quick flip (or balanced spacer if device only exposes one camera facing)
            if (canFlipFrontBack) {
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(52.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onFlipClick)
                        .testTag("camera_flip_lens_button"),
                    shape = CircleShape,
                    color = GraphiteRecessed,
                    border = BorderStroke(1.dp, HairlineSeam),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Cameraswitch,
                            contentDescription = stringResource(R.string.camera_flip_cd),
                            tint = MachinedBrass,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.size(52.dp))
            }
        }
    }
}

@Composable
private fun TactileShutterButton(
    enabled: Boolean,
    isCapturing: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val innerScale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "shutter_scale",
    )
    val shutterCd = stringResource(R.string.camera_shutter_cd)

    Box(
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(BrassHighlight, MachinedBrass),
                ),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .semantics { contentDescription = shutterCd }
            .testTag("camera_shutter_button"),
        contentAlignment = Alignment.Center,
    ) {
        // Recessed graphite moat
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(GraphiteChassis),
            contentAlignment = Alignment.Center,
        ) {
            // Tactile metallic shutter plunger
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .scale(innerScale)
                    .clip(CircleShape)
                    .background(
                        if (enabled) ThermalPaperWhite else GraphiteElevated,
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (enabled) MachinedBrass.copy(alpha = 0.5f) else HairlineSeam,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = BrassInk,
                        strokeWidth = 2.5.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AspectRatioGuideOverlay(
    aspectGuide: CropAspectRatio,
    focusOffset: Offset?,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val ratio = aspectGuide.ratio
        val frameRect = if (ratio != null) {
            val containerRatio = size.width / size.height
            if (containerRatio > ratio) {
                val frameWidth = size.height * ratio
                val left = (size.width - frameWidth) / 2f
                Rect(left, 0f, left + frameWidth, size.height)
            } else {
                val frameHeight = size.width / ratio
                val top = (size.height - frameHeight) / 2f
                Rect(0f, top, size.width, top + frameHeight)
            }
        } else {
            val inset = 18.dp.toPx()
            Rect(inset, inset, size.width - inset, size.height - inset)
        }

        // Subtle matte letterbox curtains outside the target thermal framing ratio
        val maskColor = GraphiteChassis.copy(alpha = 0.56f)
        if (ratio != null) {
            if (frameRect.top > 0f) {
                drawRect(maskColor, Offset.Zero, Size(size.width, frameRect.top))
                drawRect(
                    maskColor,
                    Offset(0f, frameRect.bottom),
                    Size(size.width, size.height - frameRect.bottom),
                )
            }
            if (frameRect.left > 0f) {
                drawRect(maskColor, Offset.Zero, Size(frameRect.left, size.height))
                drawRect(
                    maskColor,
                    Offset(frameRect.right, 0f),
                    Size(size.width - frameRect.right, size.height),
                )
            }
        }

        // Rule-of-thirds subtle hairlines inside the framing guide
        val gridColor = ThermalPaperWhite.copy(alpha = 0.16f)
        val gridStroke = 1.dp.toPx()
        val thirdW = frameRect.width / 3f
        val thirdH = frameRect.height / 3f
        drawLine(gridColor, Offset(frameRect.left + thirdW, frameRect.top), Offset(frameRect.left + thirdW, frameRect.bottom), gridStroke)
        drawLine(gridColor, Offset(frameRect.left + thirdW * 2f, frameRect.top), Offset(frameRect.left + thirdW * 2f, frameRect.bottom), gridStroke)
        drawLine(gridColor, Offset(frameRect.left, frameRect.top + thirdH), Offset(frameRect.right, frameRect.top + thirdH), gridStroke)
        drawLine(gridColor, Offset(frameRect.left, frameRect.top + thirdH * 2f), Offset(frameRect.right, frameRect.top + thirdH * 2f), gridStroke)

        // Machined brass corner framing brackets
        val bracketStroke = 2.dp.toPx()
        val bracketLen = 20.dp.toPx()
        val bracketColor = MachinedBrass.copy(alpha = 0.9f)

        // Top-left
        drawLine(bracketColor, Offset(frameRect.left, frameRect.top), Offset(frameRect.left + bracketLen, frameRect.top), bracketStroke)
        drawLine(bracketColor, Offset(frameRect.left, frameRect.top), Offset(frameRect.left, frameRect.top + bracketLen), bracketStroke)
        // Top-right
        drawLine(bracketColor, Offset(frameRect.right - bracketLen, frameRect.top), Offset(frameRect.right, frameRect.top), bracketStroke)
        drawLine(bracketColor, Offset(frameRect.right, frameRect.top), Offset(frameRect.right, frameRect.top + bracketLen), bracketStroke)
        // Bottom-left
        drawLine(bracketColor, Offset(frameRect.left, frameRect.bottom), Offset(frameRect.left + bracketLen, frameRect.bottom), bracketStroke)
        drawLine(bracketColor, Offset(frameRect.left, frameRect.bottom - bracketLen), Offset(frameRect.left, frameRect.bottom), bracketStroke)
        // Bottom-right
        drawLine(bracketColor, Offset(frameRect.right - bracketLen, frameRect.bottom), Offset(frameRect.right, frameRect.bottom), bracketStroke)
        drawLine(bracketColor, Offset(frameRect.right, frameRect.bottom - bracketLen), Offset(frameRect.right, frameRect.bottom), bracketStroke)

        // Tap-to-focus brass reticle
        if (focusOffset != null) {
            drawCircle(
                color = MachinedBrass,
                radius = 28.dp.toPx(),
                center = focusOffset,
                style = Stroke(width = 1.8.dp.toPx()),
            )
            drawCircle(
                color = MachinedBrass.copy(alpha = 0.85f),
                radius = 3.dp.toPx(),
                center = focusOffset,
            )
        }
    }
}

@Composable
private fun CameraPermissionGate(
    onGrantCamera: () -> Unit,
    onPickFromGallery: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.CameraAlt,
            contentDescription = null,
            tint = MachinedBrass,
            modifier = Modifier.size(44.dp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.camera_permission_title),
            style = MaterialTheme.typography.headlineSmall,
            color = ThermalPaperWhite,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.camera_permission_body),
            style = MaterialTheme.typography.bodyMedium,
            color = TitaniumSilver,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = onGrantCamera,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("grant_camera_permission_button"),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MachinedBrass,
                contentColor = BrassInk,
            ),
        ) {
            Text(
                text = stringResource(R.string.camera_grant_permission_cta),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onPickFromGallery,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("permission_gate_gallery_button"),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, HairlineSeam),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ThermalPaperWhite),
        ) {
            Icon(
                imageVector = Icons.Filled.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.camera_import_gallery_cta),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

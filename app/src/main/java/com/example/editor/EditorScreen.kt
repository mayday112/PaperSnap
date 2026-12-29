package com.example.editor

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.CreativeEffect
import com.example.core.model.CropAspectRatio
import com.example.core.model.DitherMode
import com.example.core.model.PrinterProtocol
import com.example.ui.theme.BrassInk
import com.example.ui.theme.GraphiteChassis
import com.example.ui.theme.GraphiteDeck
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteRecessed
import com.example.ui.theme.HairlineSeam
import com.example.ui.theme.MachinedBrass
import com.example.ui.theme.ShutterRed
import com.example.ui.theme.ThermalPaperEdge
import com.example.ui.theme.ThermalPaperWhite
import com.example.ui.theme.TitaniumSilver
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var showOriginalCompare by remember { mutableStateOf(false) }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (viewModel.hasRequiredPrintPermissions()) {
            viewModel.printCurrentPhoto()
        }
    }

    val triggerPrint: () -> Unit = {
        if (!viewModel.hasRequiredPrintPermissions()) {
            val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                )
            } else if (uiState.settings.printerProtocol == PrinterProtocol.BLE_CAT_PRINTER) {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            } else {
                emptyArray()
            }
            if (perms.isNotEmpty()) {
                bluetoothPermissionLauncher.launch(perms)
            } else {
                viewModel.printCurrentPhoto()
            }
        } else {
            viewModel.printCurrentPhoto()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.editor_shell_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val activeWidth = uiState.settings.effectivePaperWidth
                            val proto = uiState.settings.printerProtocol.shortLabel
                            val printerLabel = uiState.settings.printerName
                                ?: stringResource(R.string.camera_no_printer_short)
                            Text(
                                text = "${activeWidth.widthMm}MM · $proto · $printerLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = TitaniumSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("editor_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.editor_back_cd),
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showOriginalCompare = !showOriginalCompare },
                            enabled = uiState.sourcePreviewBitmap != null,
                            modifier = Modifier.testTag("editor_compare_toggle_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Compare,
                                contentDescription = stringResource(R.string.editor_compare_cd),
                                tint = if (showOriginalCompare) MachinedBrass else TitaniumSilver,
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("editor_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.camera_open_settings_cd),
                                tint = MachinedBrass,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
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
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 1. LIVE 1-BIT THERMAL PREVIEW STAGE WITH INTERACTIVE PINCH & DRAG FRAMING
                    ThermalPreviewStage(
                        uiState = uiState,
                        showOriginal = showOriginalCompare,
                        onCropGesture = { zoom, dxNorm, dyNorm ->
                            viewModel.applyCropGesture(zoom, dxNorm, dyNorm)
                        },
                    )

                    // 2. SIGNATURE HARDWARE DECK: Dual Rotary Dials + Pull-to-Print Lever
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = GraphiteDeck,
                        border = BorderStroke(1.dp, HairlineSeam),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            KnurledRotaryDial(
                                title = stringResource(R.string.editor_dither_dial_label),
                                items = DitherMode.entries,
                                selectedItem = uiState.editParams.ditherMode,
                                shortCodeProvider = { it.shortCode },
                                displayNameProvider = { it.displayName },
                                onSelect = viewModel::selectDitherMode,
                                testTag = "dither_rotary_dial",
                                modifier = Modifier.weight(1f),
                            )

                            KnurledRotaryDial(
                                title = stringResource(R.string.editor_effect_dial_label),
                                items = CreativeEffect.entries,
                                selectedItem = uiState.editParams.creativeEffect,
                                shortCodeProvider = { it.shortCode },
                                displayNameProvider = { it.displayName },
                                onSelect = viewModel::selectCreativeEffect,
                                testTag = "effect_rotary_dial",
                                modifier = Modifier.weight(1f),
                            )

                            PullToPrintLever(
                                enabled = uiState.previewBitmap != null && !uiState.isLoadingSource,
                                onTriggerPrint = triggerPrint,
                                modifier = Modifier.weight(0.95f),
                            )
                        }
                    }

                    // 3. PRECISION DARKROOM TOOLS DECK (Crop & Frame · Tone · Border & Stamp)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = GraphiteDeck,
                        border = BorderStroke(1.dp, HairlineSeam),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(GraphiteChassis)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                EditorToolTab.entries.forEach { tab ->
                                    val selected = tab == uiState.activeTab
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.selectToolTab(tab)
                                            }
                                            .testTag("editor_tab_${tab.name.lowercase()}"),
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) MachinedBrass else Color.Transparent,
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = tab.label.uppercase(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) BrassInk else TitaniumSilver,
                                            )
                                        }
                                    }
                                }
                            }

                            when (uiState.activeTab) {
                                EditorToolTab.TRANSFORM -> TransformToolsPanel(
                                    params = uiState.editParams,
                                    onSelectAspect = viewModel::selectAspectRatio,
                                    onResetFraming = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.resetCropFraming()
                                    },
                                    onRotate90 = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.rotate90()
                                    },
                                    onFlipHorizontal = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.toggleFlipHorizontal()
                                    },
                                )

                                EditorToolTab.TONE -> ToneToolsPanel(
                                    params = uiState.editParams,
                                    darknessLevel = uiState.settings.darknessLevel,
                                    onToggleAutoContrast = { enabled ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.toggleAutoContrast(enabled)
                                    },
                                    onGammaLiftChange = viewModel::updateGammaLift,
                                    onBrightnessChange = viewModel::updateBrightness,
                                    onContrastChange = viewModel::updateContrast,
                                    onSharpnessChange = viewModel::updateSharpness,
                                    onResetTone = viewModel::resetTone,
                                )

                                EditorToolTab.FRAME -> FrameToolsPanel(
                                    params = uiState.editParams,
                                    onTogglePolaroid = viewModel::togglePolaroidFrame,
                                    onCaptionChange = viewModel::updateCaptionText,
                                    onToggleDateStamp = viewModel::toggleDateStamp,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        // 4. INSTAX MINI EVO UPWARD PRINT EJECTION OVERLAY
        if (uiState.isPrintOverlayVisible) {
            PrintEjectionOverlay(
                printJobState = uiState.printJobState,
                previewBitmap = uiState.previewBitmap,
                onCancel = viewModel::cancelPrint,
                onDismiss = viewModel::dismissPrintOverlay,
                onRetry = triggerPrint,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

@Composable
private fun ThermalPreviewStage(
    uiState: EditorUiState,
    showOriginal: Boolean,
    onCropGesture: (zoomFactor: Float, panDeltaXNormalized: Float, panDeltaYNormalized: Float) -> Unit,
) {
    val activeBitmap = if (showOriginal) uiState.sourcePreviewBitmap else uiState.previewBitmap
    var stageSize by remember { mutableStateOf(IntSize(1, 1)) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(324.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(GraphiteChassis)
            .border(1.dp, HairlineSeam, RoundedCornerShape(16.dp))
            .onSizeChanged { stageSize = it }
            .pointerInput(showOriginal) {
                if (showOriginal) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    val w = stageSize.width.coerceAtLeast(1).toFloat()
                    val h = stageSize.height.coerceAtLeast(1).toFloat()
                    val panXNorm = (pan.x / (w * 0.45f))
                    val panYNorm = (pan.y / (h * 0.45f))
                    if (zoom != 1f || pan.x != 0f || pan.y != 0f) {
                        onCropGesture(zoom, panXNorm, panYNorm)
                    }
                }
            }
            .padding(14.dp)
            .testTag("thermal_preview_stage"),
        contentAlignment = Alignment.Center,
    ) {
        when {
            uiState.sourceError != null -> {
                Text(
                    text = uiState.sourceError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ShutterRed,
                    textAlign = TextAlign.Center,
                )
            }

            uiState.isLoadingSource || activeBitmap == null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        color = MachinedBrass,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        text = stringResource(R.string.editor_rendering_thermal),
                        style = MaterialTheme.typography.labelSmall,
                        color = TitaniumSilver,
                    )
                }
            }

            else -> {
                val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = ThermalPaperWhite,
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.dp, ThermalPaperEdge),
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.editor_thermal_preview_cd),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(292.dp)
                            .testTag("thermal_live_preview_image"),
                    )
                }
            }
        }

        // Top-left live mode readout
        Surface(
            modifier = Modifier.align(Alignment.TopStart),
            color = GraphiteDeck.copy(alpha = 0.85f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, HairlineSeam),
        ) {
            Text(
                text = if (showOriginal) {
                    stringResource(R.string.editor_badge_original)
                } else {
                    "1-BIT · ${uiState.editParams.ditherMode.shortCode} · γ${String.format("%.2f", uiState.editParams.gammaLift)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (showOriginal) TitaniumSilver else MachinedBrass,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        // Bottom-right pinch/drag framing telemetry badge
        if (!showOriginal && activeBitmap != null) {
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd),
                color = GraphiteDeck.copy(alpha = 0.82f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, HairlineSeam),
            ) {
                val label = if (uiState.editParams.isCustomFramed) {
                    String.format("%.2f× FRAMED", uiState.editParams.cropScale)
                } else {
                    stringResource(R.string.editor_pinch_drag_hint)
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.editParams.isCustomFramed) MachinedBrass else TitaniumSilver,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        if (uiState.isRenderingPreview && !uiState.isLoadingSource) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp),
                color = MachinedBrass,
                strokeWidth = 2.dp,
            )
        }
    }
}

@Composable
private fun TransformToolsPanel(
    params: ThermalEditParams,
    onSelectAspect: (CropAspectRatio) -> Unit,
    onResetFraming: () -> Unit,
    onRotate90: () -> Unit,
    onFlipHorizontal: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.editor_crop_ratio_label),
                style = MaterialTheme.typography.labelSmall,
                color = TitaniumSilver,
            )
            if (params.isCustomFramed) {
                TextButton(
                    onClick = onResetFraming,
                    modifier = Modifier.testTag("editor_reset_framing_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CropFree,
                        contentDescription = null,
                        tint = MachinedBrass,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.editor_reset_framing_cta),
                        style = MaterialTheme.typography.labelSmall,
                        color = MachinedBrass,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CropAspectRatio.entries.forEach { ratio ->
                val isSelected = params.aspectRatio == ratio
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectAspect(ratio) }
                        .testTag("crop_ratio_${ratio.name.lowercase()}"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) GraphiteElevated else GraphiteRecessed,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MachinedBrass else HairlineSeam,
                    ),
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ratio.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MachinedBrass else ThermalPaperWhite,
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.editor_pinch_drag_guide),
            style = MaterialTheme.typography.bodySmall,
            color = TitaniumSilver,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onRotate90,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("editor_rotate_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HairlineSeam),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.RotateRight,
                    contentDescription = null,
                    tint = MachinedBrass,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Rotate ${params.rotationDegrees}°",
                    style = MaterialTheme.typography.labelMedium,
                    color = ThermalPaperWhite,
                )
            }

            OutlinedButton(
                onClick = onFlipHorizontal,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("editor_flip_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (params.flipHorizontal) MachinedBrass else HairlineSeam,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Flip,
                    contentDescription = null,
                    tint = if (params.flipHorizontal) MachinedBrass else TitaniumSilver,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.editor_flip_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (params.flipHorizontal) MachinedBrass else ThermalPaperWhite,
                )
            }
        }
    }
}

@Composable
private fun ToneToolsPanel(
    params: ThermalEditParams,
    darknessLevel: Int,
    onToggleAutoContrast: (Boolean) -> Unit,
    onGammaLiftChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onSharpnessChange: (Float) -> Unit,
    onResetTone: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // One-tap Auto-Contrast brass pill
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onToggleAutoContrast(!params.autoContrast) }
                    .testTag("editor_auto_contrast_chip"),
                shape = RoundedCornerShape(10.dp),
                color = if (params.autoContrast) MachinedBrass else GraphiteRecessed,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (params.autoContrast) MachinedBrass else HairlineSeam,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoFixHigh,
                        contentDescription = null,
                        tint = if (params.autoContrast) BrassInk else MachinedBrass,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.editor_auto_contrast_cta),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (params.autoContrast) BrassInk else ThermalPaperWhite,
                    )
                }
            }

            TextButton(
                onClick = onResetTone,
                modifier = Modifier.testTag("editor_reset_tone_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = MachinedBrass,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.editor_reset_tone_cta),
                    style = MaterialTheme.typography.labelSmall,
                    color = MachinedBrass,
                )
            }
        }

        // Thermal Dot-Gain Gamma Lift slider (cures physical prints printing darker than screen)
        ToneSliderRow(
            label = stringResource(R.string.editor_gamma_lift_label),
            valueText = String.format("γ %.2f", params.gammaLift),
            value = params.gammaLift,
            valueRange = ThermalEditParams.MIN_GAMMA_LIFT..ThermalEditParams.MAX_GAMMA_LIFT,
            onValueChange = onGammaLiftChange,
            testTag = "gamma_lift_slider",
        )
        Text(
            text = stringResource(R.string.editor_gamma_lift_hint, darknessLevel),
            style = MaterialTheme.typography.bodySmall,
            color = TitaniumSilver,
        )

        ToneSliderRow(
            label = stringResource(R.string.editor_brightness_label),
            valueText = String.format("%+d", (params.brightness * 100f).roundToInt()),
            value = params.brightness,
            valueRange = -0.6f..0.6f,
            onValueChange = onBrightnessChange,
            testTag = "brightness_slider",
        )

        ToneSliderRow(
            label = stringResource(R.string.editor_contrast_label),
            valueText = "${(params.contrast * 100f).roundToInt()}%",
            value = params.contrast,
            valueRange = 0.5f..1.8f,
            onValueChange = onContrastChange,
            testTag = "contrast_slider",
        )

        ToneSliderRow(
            label = stringResource(R.string.editor_sharpness_label),
            valueText = "${(params.sharpness * 100f).roundToInt()}%",
            value = params.sharpness,
            valueRange = 0f..1f,
            onValueChange = onSharpnessChange,
            testTag = "sharpness_slider",
        )
    }
}

@Composable
private fun FrameToolsPanel(
    params: ThermalEditParams,
    onTogglePolaroid: (Boolean) -> Unit,
    onCaptionChange: (String) -> Unit,
    onToggleDateStamp: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.editor_polaroid_frame_label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ThermalPaperWhite,
                )
                Text(
                    text = stringResource(R.string.editor_polaroid_frame_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = TitaniumSilver,
                )
            }
            Switch(
                checked = params.polaroidFrameEnabled,
                onCheckedChange = onTogglePolaroid,
                modifier = Modifier.testTag("polaroid_frame_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BrassInk,
                    checkedTrackColor = MachinedBrass,
                    uncheckedThumbColor = TitaniumSilver,
                    uncheckedTrackColor = GraphiteRecessed,
                ),
            )
        }

        if (params.polaroidFrameEnabled) {
            OutlinedTextField(
                value = params.captionText,
                onValueChange = onCaptionChange,
                label = { Text(stringResource(R.string.editor_caption_label)) },
                placeholder = { Text(stringResource(R.string.editor_caption_placeholder)) },
                singleLine = true,
                supportingText = {
                    Text(
                        text = "${params.captionText.length}/36",
                        style = MaterialTheme.typography.labelSmall,
                        color = TitaniumSilver,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("polaroid_caption_input"),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MachinedBrass,
                    unfocusedBorderColor = HairlineSeam,
                    focusedLabelColor = MachinedBrass,
                    unfocusedLabelColor = TitaniumSilver,
                    focusedTextColor = ThermalPaperWhite,
                    unfocusedTextColor = ThermalPaperWhite,
                    cursorColor = MachinedBrass,
                ),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.editor_date_stamp_label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ThermalPaperWhite,
                )
                Text(
                    text = "Imprint ${ThermalImagePipeline.currentAnalogDateStamp()} in corner",
                    style = MaterialTheme.typography.labelSmall,
                    color = MachinedBrass,
                )
            }
            Switch(
                checked = params.dateStampEnabled,
                onCheckedChange = onToggleDateStamp,
                modifier = Modifier.testTag("date_stamp_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BrassInk,
                    checkedTrackColor = MachinedBrass,
                    uncheckedThumbColor = TitaniumSilver,
                    uncheckedTrackColor = GraphiteRecessed,
                ),
            )
        }
    }
}

@Composable
private fun ToneSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = ThermalPaperWhite,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MachinedBrass,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = MachinedBrass,
                activeTrackColor = MachinedBrass,
                inactiveTrackColor = GraphiteElevated,
            ),
        )
    }
}

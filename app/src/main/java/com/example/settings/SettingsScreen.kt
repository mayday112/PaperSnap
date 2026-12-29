package com.example.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.LensCategory
import com.example.core.model.PaperWidth
import com.example.core.model.PhysicalLens
import com.example.core.model.PrinterProtocol
import com.example.core.model.UserSettings
import com.example.ui.theme.BrassInk
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteRecessed
import com.example.ui.theme.HairlineSeam
import com.example.ui.theme.MachinedBrass
import com.example.ui.theme.ThermalPaperWhite
import com.example.ui.theme.TitaniumSilver
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh Bluetooth state on resume and halt BLE scans on pause/dispose
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.refreshBluetoothPrinters()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopBleScan()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.stopBleScan()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshBluetoothPrinters()
    }

    val requestBluetoothPermissions: () -> Unit = {
        val isBle = uiState.settings.printerProtocol == PrinterProtocol.BLE_CAT_PRINTER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bluetoothPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                ),
            )
        } else if (isBle) {
            bluetoothPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
            )
        } else {
            viewModel.refreshBluetoothPrinters()
        }
    }

    val openSystemBluetoothSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_shell_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = stringResource(R.string.settings_subtitle_specs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back_cd),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.refreshBluetoothPrinters()
                            viewModel.refreshAvailableLenses()
                        },
                        modifier = Modifier.testTag("settings_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.settings_refresh_cd),
                            tint = MaterialTheme.colorScheme.primary,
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
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // MODULE 1: Multi-Protocol Printer (ESC/POS SPP · TSPL SPP · BLE Cat MX06) & Test Print
                PrinterSelectionModule(
                    uiState = uiState,
                    onSelectProtocol = viewModel::selectProtocol,
                    onRequestPermission = requestBluetoothPermissions,
                    onOpenBluetoothSettings = openSystemBluetoothSettings,
                    onSelectPrinter = viewModel::selectPrinter,
                    onStartBleScan = {
                        if (uiState.bleStatus == BluetoothStatus.NEEDS_PERMISSION) {
                            requestBluetoothPermissions()
                        } else {
                            viewModel.startBleScan()
                        }
                    },
                    onStopBleScan = viewModel::stopBleScan,
                    onSelectBlePrinter = viewModel::selectBlePrinter,
                    onClearPrinter = viewModel::clearSelectedPrinter,
                    onRunTestPrint = {
                        if (uiState.activeTransportStatus == BluetoothStatus.NEEDS_PERMISSION) {
                            requestBluetoothPermissions()
                        } else {
                            viewModel.runTestPrint()
                        }
                    },
                    onCancelTestPrint = viewModel::cancelTestPrint,
                    onDismissStatus = viewModel::dismissTestPrintStatus,
                )

                // MODULE 2: Paper Width (58/80/100mm), Darkness Calibration, TSPL Polarity & Buffer Pacing
                PaperAndBufferModule(
                    settings = uiState.settings,
                    onSelectPaperWidth = viewModel::selectPaperWidth,
                    onDarknessChange = viewModel::selectDarknessLevel,
                    onTsplInvertChange = viewModel::setTsplInvertBits,
                    onApplyPreset = viewModel::applyBufferPreset,
                    onChunkSizeChange = viewModel::updateChunkSize,
                    onChunkDelayChange = viewModel::updateChunkDelay,
                )

                // MODULE 3: Default Physical Camera Lens
                DefaultLensModule(
                    lenses = uiState.availableLenses,
                    selectedLensId = uiState.settings.defaultLensId,
                    onSelectLens = viewModel::selectDefaultLens,
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PaperAndBufferModule(
    settings: UserSettings,
    onSelectPaperWidth: (PaperWidth) -> Unit,
    onDarknessChange: (Int) -> Unit,
    onTsplInvertChange: (Boolean) -> Unit,
    onApplyPreset: (BufferPreset) -> Unit,
    onChunkSizeChange: (Int) -> Unit,
    onChunkDelayChange: (Long) -> Unit,
) {
    val effectiveWidth = settings.effectivePaperWidth
    val isBleCat = settings.printerProtocol == PrinterProtocol.BLE_CAT_PRINTER
    val isTspl = settings.printerProtocol == PrinterProtocol.TSPL_SPP

    InstrumentModuleCard(
        icon = Icons.Filled.Tune,
        title = stringResource(R.string.settings_section_paper_buffer),
        trailingBadge = {
            StatusPill(
                text = "${effectiveWidth.widthMm}MM · ${effectiveWidth.pixelWidth}PX",
                accentColor = MachinedBrass,
            )
        },
    ) {
        // 58mm / 80mm / 100mm Paper Width Selector
        Text(
            text = stringResource(R.string.settings_paper_width_label),
            style = MaterialTheme.typography.labelSmall,
            color = TitaniumSilver,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PaperWidth.entries.forEach { widthOption ->
                val enabled = !isBleCat || widthOption == PaperWidth.MM_58
                val selected = widthOption == effectiveWidth
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .alpha(if (enabled) 1f else 0.42f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = enabled) { onSelectPaperWidth(widthOption) }
                        .testTag("paper_width_${widthOption.widthMm}"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) GraphiteElevated else GraphiteRecessed,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MachinedBrass else HairlineSeam,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "${widthOption.widthMm}mm",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MachinedBrass else ThermalPaperWhite,
                        )
                        Text(
                            text = "${widthOption.pixelWidth}px",
                            style = MaterialTheme.typography.labelSmall,
                            color = TitaniumSilver,
                        )
                    }
                }
            }
        }

        if (isBleCat) {
            Text(
                text = stringResource(R.string.settings_ble_head_locked_note),
                style = MaterialTheme.typography.bodySmall,
                color = MachinedBrass,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Thermal Darkness / Density Calibration (-3..+3)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_darkness_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = TitaniumSilver,
                )
                val darknessDescriptor = when {
                    settings.darknessLevel <= -2 -> stringResource(R.string.settings_darkness_very_light)
                    settings.darknessLevel == -1 -> stringResource(R.string.settings_darkness_calibrated)
                    settings.darknessLevel == 0 -> stringResource(R.string.settings_darkness_neutral)
                    settings.darknessLevel == 1 -> stringResource(R.string.settings_darkness_darker)
                    else -> stringResource(R.string.settings_darkness_heavy)
                }
                Text(
                    text = "${String.format(Locale.US, "%+d", settings.darknessLevel)} · $darknessDescriptor",
                    style = MaterialTheme.typography.labelMedium,
                    color = MachinedBrass,
                )
            }
            Text(
                text = stringResource(R.string.settings_darkness_hint),
                style = MaterialTheme.typography.bodySmall,
                color = TitaniumSilver,
            )
            Slider(
                value = settings.darknessLevel.toFloat(),
                onValueChange = { raw ->
                    onDarknessChange(
                        raw.roundToInt().coerceIn(
                            UserSettings.MIN_DARKNESS_LEVEL,
                            UserSettings.MAX_DARKNESS_LEVEL,
                        ),
                    )
                },
                valueRange = UserSettings.MIN_DARKNESS_LEVEL.toFloat()..UserSettings.MAX_DARKNESS_LEVEL.toFloat(),
                steps = 5,
                modifier = Modifier.testTag("darkness_level_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = MachinedBrass,
                    activeTrackColor = MachinedBrass,
                    inactiveTrackColor = GraphiteElevated,
                ),
            )
        }

        // TSPL Bit Polarity Toggle (visible only in TSPL Label mode)
        if (isTspl) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_tspl_invert_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ThermalPaperWhite,
                    )
                    Text(
                        text = stringResource(R.string.settings_tspl_invert_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = TitaniumSilver,
                    )
                }
                Switch(
                    checked = settings.tsplInvertBits,
                    onCheckedChange = onTsplInvertChange,
                    modifier = Modifier.testTag("tspl_invert_bits_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BrassInk,
                        checkedTrackColor = MachinedBrass,
                        uncheckedThumbColor = TitaniumSilver,
                        uncheckedTrackColor = GraphiteRecessed,
                    ),
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Chunked Data Transmission Presets & Sliders
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.settings_buffer_tuning_label),
                style = MaterialTheme.typography.labelSmall,
                color = TitaniumSilver,
            )
            Text(
                text = stringResource(R.string.settings_buffer_tuning_hint),
                style = MaterialTheme.typography.bodySmall,
                color = TitaniumSilver,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BufferPreset.entries.forEach { preset ->
                    val isMatching = settings.chunkSizeBytes == preset.chunkSizeBytes &&
                        settings.chunkDelayMs == preset.chunkDelayMs
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onApplyPreset(preset) }
                            .testTag("buffer_preset_${preset.name.lowercase()}"),
                        shape = RoundedCornerShape(8.dp),
                        color = if (isMatching) GraphiteElevated else GraphiteRecessed,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isMatching) MachinedBrass else HairlineSeam,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = preset.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isMatching) MachinedBrass else ThermalPaperWhite,
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = TitaniumSilver,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Chunk Size Slider (64..512 bytes in steps of 32)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_chunk_size_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = ThermalPaperWhite,
                )
                Text(
                    text = "${settings.chunkSizeBytes} bytes",
                    style = MaterialTheme.typography.labelMedium,
                    color = MachinedBrass,
                )
            }
            Slider(
                value = settings.chunkSizeBytes.coerceIn(64, 512).toFloat(),
                onValueChange = { raw ->
                    val snapped = ((raw / 32f).roundToInt() * 32).coerceIn(64, 512)
                    onChunkSizeChange(snapped)
                },
                valueRange = 64f..512f,
                steps = 13,
                modifier = Modifier.testTag("chunk_size_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = MachinedBrass,
                    activeTrackColor = MachinedBrass,
                    inactiveTrackColor = GraphiteElevated,
                ),
            )

            // Inter-Chunk Delay Slider (0..100ms in steps of 5ms)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_chunk_delay_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = ThermalPaperWhite,
                )
                Text(
                    text = "${settings.chunkDelayMs} ms",
                    style = MaterialTheme.typography.labelMedium,
                    color = MachinedBrass,
                )
            }
            Slider(
                value = settings.chunkDelayMs.coerceIn(0L, 100L).toFloat(),
                onValueChange = { raw ->
                    val snapped = ((raw / 5f).roundToInt() * 5L).coerceIn(0L, 100L)
                    onChunkDelayChange(snapped)
                },
                valueRange = 0f..100f,
                steps = 19,
                modifier = Modifier.testTag("chunk_delay_slider"),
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
private fun DefaultLensModule(
    lenses: List<PhysicalLens>,
    selectedLensId: String?,
    onSelectLens: (String) -> Unit,
) {
    val effectiveSelectedId = selectedLensId
        ?.takeIf { id -> lenses.any { it.id == id } }
        ?: lenses.firstOrNull { it.category == LensCategory.WIDE }?.id
        ?: lenses.firstOrNull()?.id

    InstrumentModuleCard(
        icon = Icons.Filled.CameraAlt,
        title = stringResource(R.string.settings_section_default_lens),
        trailingBadge = {
            val activeLabel = lenses.firstOrNull { it.id == effectiveSelectedId }?.label
                ?: stringResource(R.string.badge_lens_default)
            StatusPill(text = activeLabel, accentColor = MachinedBrass)
        },
    ) {
        Text(
            text = stringResource(R.string.settings_default_lens_hint),
            style = MaterialTheme.typography.bodySmall,
            color = TitaniumSilver,
        )

        if (lenses.isEmpty()) {
            InlineHardwareNotice(
                icon = Icons.Filled.CameraAlt,
                title = stringResource(R.string.settings_no_lenses_title),
                body = stringResource(R.string.settings_no_lenses_body),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lenses.forEach { lens ->
                    val isSelected = lens.id == effectiveSelectedId
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectLens(lens.id) }
                            .testTag("default_lens_${lens.id}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) GraphiteElevated else GraphiteRecessed,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) MachinedBrass else HairlineSeam,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isSelected) MachinedBrass else TitaniumSilver,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${lens.label} · ${lens.category.displayName}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = ThermalPaperWhite,
                                )
                                val focalNote = lens.focalLengthMm?.let {
                                    String.format(Locale.US, "%.1fmm lens · ID %s", it, lens.cameraId)
                                } ?: "Camera ID ${lens.cameraId}"
                                Text(
                                    text = focalNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TitaniumSilver,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun InstrumentModuleCard(
    icon: ImageVector,
    title: String,
    trailingBadge: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MachinedBrass,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = ThermalPaperWhite,
                    )
                }
                trailingBadge()
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            content()
        }
    }
}

@Composable
internal fun InlineHardwareNotice(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = GraphiteRecessed,
        border = BorderStroke(1.dp, HairlineSeam),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MachinedBrass,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = ThermalPaperWhite,
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = TitaniumSilver,
            )
            if (actionLabel != null && onAction != null) {
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier
                        .height(48.dp)
                        .let { mod -> if (actionTestTag != null) mod.testTag(actionTestTag) else mod },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MachinedBrass),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MachinedBrass),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatusPill(
    text: String,
    accentColor: Color,
) {
    Surface(
        color = accentColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

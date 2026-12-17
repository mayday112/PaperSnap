package com.example.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsBluetooth
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.PaperWidth
import com.example.core.model.PhysicalLens
import com.example.core.model.PrintJobState
import com.example.printer.PairedPrinter
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteRecessed
import com.example.ui.theme.HairlineSeam
import com.example.ui.theme.MachinedBrass
import com.example.ui.theme.ShutterRed
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.ThermalPaperWhite
import com.example.ui.theme.TitaniumSilver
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

    // Refresh paired Bluetooth devices whenever returning from system Bluetooth settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshBluetoothPrinters()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshBluetoothPrinters()
    }

    val requestBluetoothPermissions: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bluetoothPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                ),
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
                // MODULE 1: Bluetooth Thermal Printer & Test Print
                PrinterSelectionModule(
                    uiState = uiState,
                    onRequestPermission = requestBluetoothPermissions,
                    onOpenBluetoothSettings = openSystemBluetoothSettings,
                    onSelectPrinter = viewModel::selectPrinter,
                    onClearPrinter = viewModel::clearSelectedPrinter,
                    onRunTestPrint = {
                        if (uiState.bluetoothStatus == BluetoothStatus.NEEDS_PERMISSION) {
                            requestBluetoothPermissions()
                        } else {
                            viewModel.runTestPrint()
                        }
                    },
                    onCancelTestPrint = viewModel::cancelTestPrint,
                    onDismissStatus = viewModel::dismissTestPrintStatus,
                )

                // MODULE 2: Thermal Paper Width & Chunked Stream Buffer Config
                PaperAndBufferModule(
                    selectedPaperWidth = uiState.settings.paperWidth,
                    chunkSizeBytes = uiState.settings.chunkSizeBytes,
                    chunkDelayMs = uiState.settings.chunkDelayMs,
                    onSelectPaperWidth = viewModel::selectPaperWidth,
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
private fun PrinterSelectionModule(
    uiState: SettingsUiState,
    onRequestPermission: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onSelectPrinter: (PairedPrinter) -> Unit,
    onClearPrinter: () -> Unit,
    onRunTestPrint: () -> Unit,
    onCancelTestPrint: () -> Unit,
    onDismissStatus: () -> Unit,
) {
    val isPrinting = uiState.testPrintState is PrintJobState.Connecting ||
        uiState.testPrintState is PrintJobState.Printing

    InstrumentModuleCard(
        icon = Icons.Filled.Bluetooth,
        title = stringResource(R.string.settings_section_printer),
        trailingBadge = {
            val (badgeText, badgeColor) = when (uiState.bluetoothStatus) {
                BluetoothStatus.READY -> {
                    if (uiState.settings.printerAddress != null) {
                        stringResource(R.string.settings_bt_badge_selected) to StatusEmerald
                    } else {
                        stringResource(R.string.settings_bt_badge_ready) to MachinedBrass
                    }
                }
                BluetoothStatus.NEEDS_PERMISSION -> stringResource(R.string.settings_bt_badge_permission) to MachinedBrass
                BluetoothStatus.BLUETOOTH_OFF -> stringResource(R.string.settings_bt_badge_off) to ShutterRed
                BluetoothStatus.UNSUPPORTED -> stringResource(R.string.settings_bt_badge_unsupported) to TitaniumSilver
            }
            StatusPill(text = badgeText, accentColor = badgeColor)
        },
    ) {
        // Selected default printer summary bar
        if (uiState.settings.printerAddress != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = GraphiteRecessed,
                border = BorderStroke(1.dp, MachinedBrass.copy(alpha = 0.55f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_default_printer_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MachinedBrass,
                        )
                        Text(
                            text = uiState.settings.printerName ?: stringResource(R.string.settings_unknown_printer),
                            style = MaterialTheme.typography.titleMedium,
                            color = ThermalPaperWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = uiState.settings.printerAddress,
                            style = MaterialTheme.typography.labelSmall,
                            color = TitaniumSilver,
                        )
                    }
                    IconButton(
                        onClick = onClearPrinter,
                        modifier = Modifier.testTag("clear_printer_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.settings_clear_printer_cd),
                            tint = TitaniumSilver,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Bluetooth permission / state / paired devices list
        when (uiState.bluetoothStatus) {
            BluetoothStatus.UNSUPPORTED -> {
                InlineHardwareNotice(
                    icon = Icons.Filled.BluetoothDisabled,
                    title = stringResource(R.string.settings_bt_unsupported_title),
                    body = stringResource(R.string.settings_bt_unsupported_body),
                )
            }
            BluetoothStatus.NEEDS_PERMISSION -> {
                InlineHardwareNotice(
                    icon = Icons.Filled.SettingsBluetooth,
                    title = stringResource(R.string.settings_bt_permission_title),
                    body = stringResource(R.string.settings_bt_permission_body),
                    actionLabel = stringResource(R.string.settings_bt_grant_cta),
                    actionTestTag = "grant_bluetooth_permission_button",
                    onAction = onRequestPermission,
                )
            }
            BluetoothStatus.BLUETOOTH_OFF -> {
                InlineHardwareNotice(
                    icon = Icons.Filled.BluetoothDisabled,
                    title = stringResource(R.string.settings_bt_off_title),
                    body = stringResource(R.string.settings_bt_off_body),
                    actionLabel = stringResource(R.string.settings_open_bt_settings_cta),
                    actionTestTag = "open_bluetooth_settings_button",
                    onAction = onOpenBluetoothSettings,
                )
            }
            BluetoothStatus.READY -> {
                if (uiState.pairedPrinters.isEmpty()) {
                    InlineHardwareNotice(
                        icon = Icons.Filled.Print,
                        title = stringResource(R.string.settings_no_paired_title),
                        body = stringResource(R.string.settings_no_paired_body),
                        actionLabel = stringResource(R.string.settings_pair_device_cta),
                        actionTestTag = "pair_printer_settings_button",
                        onAction = onOpenBluetoothSettings,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.settings_paired_devices_heading),
                            style = MaterialTheme.typography.labelSmall,
                            color = TitaniumSilver,
                        )
                        uiState.pairedPrinters.forEach { device ->
                            val isSelected = device.address == uiState.settings.printerAddress
                            PairedPrinterRow(
                                printer = device,
                                isSelected = isSelected,
                                onClick = { onSelectPrinter(device) },
                            )
                        }
                    }
                }
            }
        }

        // Test print live feedback banner
        AnimatedVisibility(visible = uiState.testPrintState !is PrintJobState.Idle) {
            TestPrintStatusBanner(
                state = uiState.testPrintState,
                onDismiss = onDismissStatus,
            )
        }

        // Primary Test Print CTA row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isPrinting) {
                OutlinedButton(
                    onClick = onCancelTestPrint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cancel_test_print_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ShutterRed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ShutterRed),
                ) {
                    Text(
                        text = stringResource(R.string.settings_cancel_print_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                Button(
                    onClick = onRunTestPrint,
                    enabled = uiState.settings.printerAddress != null,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("test_print_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = GraphiteElevated,
                        disabledContentColor = TitaniumSilver.copy(alpha = 0.55f),
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Print,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_test_print_cta),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedButton(
                    onClick = onOpenBluetoothSettings,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("bluetooth_system_pair_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineSeam),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TitaniumSilver),
                ) {
                    Text(
                        text = stringResource(R.string.settings_bt_pair_short),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun PairedPrinterRow(
    printer: PairedPrinter,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("paired_printer_${printer.address}"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = printer.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = ThermalPaperWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (printer.isLikelyPrinter) {
                        StatusPill(
                            text = stringResource(R.string.settings_printer_tag),
                            accentColor = MachinedBrass,
                        )
                    }
                }
                Text(
                    text = printer.address,
                    style = MaterialTheme.typography.labelSmall,
                    color = TitaniumSilver,
                )
            }
        }
    }
}

@Composable
private fun TestPrintStatusBanner(
    state: PrintJobState,
    onDismiss: () -> Unit,
) {
    val (accent, headline, detail, progress) = when (state) {
        PrintJobState.Connecting -> Quadruple(
            MachinedBrass,
            stringResource(R.string.print_status_connecting),
            stringResource(R.string.print_status_connecting_detail),
            null,
        )
        is PrintJobState.Printing -> {
            val pct = (state.progress * 100f).roundToInt()
            Quadruple(
                MachinedBrass,
                stringResource(R.string.print_status_streaming, pct),
                "${state.bytesSent} / ${state.totalBytes} B",
                state.progress,
            )
        }
        PrintJobState.Success -> Quadruple(
            StatusEmerald,
            stringResource(R.string.print_status_test_success),
            stringResource(R.string.print_status_test_success_detail),
            1f,
        )
        is PrintJobState.Error -> Quadruple(
            ShutterRed,
            stringResource(R.string.print_status_error_title),
            state.error.message,
            null,
        )
        PrintJobState.Idle -> return
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = GraphiteRecessed,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = when (state) {
                            PrintJobState.Success -> Icons.Filled.CheckCircle
                            is PrintJobState.Error -> Icons.Filled.ErrorOutline
                            else -> Icons.Filled.Print
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall,
                        color = ThermalPaperWhite,
                    )
                }
                if (state is PrintJobState.Success || state is PrintJobState.Error) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("dismiss_print_status_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_ok),
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                        )
                    }
                }
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = TitaniumSilver,
            )
            if (state is PrintJobState.Connecting) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = MachinedBrass,
                    trackColor = GraphiteElevated,
                )
            } else if (progress != null && state is PrintJobState.Printing) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = MachinedBrass,
                    trackColor = GraphiteElevated,
                )
            }
        }
    }
}

@Composable
private fun PaperAndBufferModule(
    selectedPaperWidth: PaperWidth,
    chunkSizeBytes: Int,
    chunkDelayMs: Long,
    onSelectPaperWidth: (PaperWidth) -> Unit,
    onApplyPreset: (BufferPreset) -> Unit,
    onChunkSizeChange: (Int) -> Unit,
    onChunkDelayChange: (Long) -> Unit,
) {
    InstrumentModuleCard(
        icon = Icons.Filled.Tune,
        title = stringResource(R.string.settings_section_paper_buffer),
        trailingBadge = {
            StatusPill(
                text = "${selectedPaperWidth.widthMm}MM · ${selectedPaperWidth.pixelWidth}PX",
                accentColor = MachinedBrass,
            )
        },
    ) {
        // 58mm vs 80mm Paper Width Selector
        Text(
            text = stringResource(R.string.settings_paper_width_label),
            style = MaterialTheme.typography.labelSmall,
            color = TitaniumSilver,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PaperWidth.entries.forEach { widthOption ->
                val selected = widthOption == selectedPaperWidth
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectPaperWidth(widthOption) }
                        .testTag("paper_width_${widthOption.widthMm}"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) GraphiteElevated else GraphiteRecessed,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MachinedBrass else HairlineSeam,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "${widthOption.widthMm}mm Roll",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) MachinedBrass else ThermalPaperWhite,
                        )
                        Text(
                            text = "${widthOption.pixelWidth}px · ${widthOption.pixelWidth / 8} B/row",
                            style = MaterialTheme.typography.labelSmall,
                            color = TitaniumSilver,
                        )
                    }
                }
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
                    val isMatching = chunkSizeBytes == preset.chunkSizeBytes &&
                        chunkDelayMs == preset.chunkDelayMs
                    Surface(
                        modifier = Modifier
                            .weight(1f)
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
                    text = "$chunkSizeBytes bytes",
                    style = MaterialTheme.typography.labelMedium,
                    color = MachinedBrass,
                )
            }
            Slider(
                value = chunkSizeBytes.coerceIn(64, 512).toFloat(),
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
                    text = "${chunkDelayMs} ms",
                    style = MaterialTheme.typography.labelMedium,
                    color = MachinedBrass,
                )
            }
            Slider(
                value = chunkDelayMs.coerceIn(0L, 100L).toFloat(),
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
        ?: lenses.firstOrNull { it.category == com.example.core.model.LensCategory.WIDE }?.id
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
                                    String.format("%.1fmm lens · ID %s", it, lens.cameraId)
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
private fun InstrumentModuleCard(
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
private fun InlineHardwareNotice(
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
private fun StatusPill(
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

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)

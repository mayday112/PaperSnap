package com.example.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SettingsBluetooth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.PrintJobState
import com.example.core.model.PrinterProtocol
import com.example.printer.BlePrinterDevice
import com.example.printer.PairedPrinter
import com.example.ui.theme.BrassInk
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteRecessed
import com.example.ui.theme.HairlineSeam
import com.example.ui.theme.MachinedBrass
import com.example.ui.theme.ShutterRed
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.ThermalPaperWhite
import com.example.ui.theme.TitaniumSilver
import kotlin.math.roundToInt

@Composable
internal fun PrinterSelectionModule(
    uiState: SettingsUiState,
    onSelectProtocol: (PrinterProtocol) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onSelectPrinter: (PairedPrinter) -> Unit,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onSelectBlePrinter: (BlePrinterDevice) -> Unit,
    onClearPrinter: () -> Unit,
    onRunTestPrint: () -> Unit,
    onCancelTestPrint: () -> Unit,
    onDismissStatus: () -> Unit,
) {
    val isBleMode = uiState.settings.printerProtocol == PrinterProtocol.BLE_CAT_PRINTER
    val transportStatus = uiState.activeTransportStatus
    val isPrinting = uiState.testPrintState is PrintJobState.Connecting ||
        uiState.testPrintState is PrintJobState.Printing

    InstrumentModuleCard(
        icon = if (isBleMode) Icons.Filled.BluetoothSearching else Icons.Filled.Bluetooth,
        title = stringResource(R.string.settings_section_printer),
        trailingBadge = {
            val (badgeText, badgeColor) = when (transportStatus) {
                BluetoothStatus.READY -> {
                    if (uiState.settings.printerAddress != null) {
                        stringResource(R.string.settings_bt_badge_selected) to StatusEmerald
                    } else if (isBleMode && uiState.isScanningBle) {
                        stringResource(R.string.settings_ble_badge_scanning) to MachinedBrass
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
        // Protocol Switcher (ESC/POS SPP · TSPL SPP · BLE CAT MX06)
        Text(
            text = stringResource(R.string.settings_protocol_label),
            style = MaterialTheme.typography.labelSmall,
            color = TitaniumSilver,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrinterProtocol.entries.forEach { protocol ->
                val isSelected = protocol == uiState.settings.printerProtocol
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectProtocol(protocol) }
                        .testTag("protocol_option_${protocol.name.lowercase()}"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) GraphiteElevated else GraphiteRecessed,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MachinedBrass else HairlineSeam,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = protocol.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) MachinedBrass else ThermalPaperWhite,
                            maxLines = 1,
                        )
                        Text(
                            text = protocol.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = TitaniumSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_default_printer_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MachinedBrass,
                            )
                            StatusPill(
                                text = uiState.settings.printerProtocol.shortLabel,
                                accentColor = StatusEmerald,
                            )
                        }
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

        // Bluetooth transport status + device discovery list
        when (transportStatus) {
            BluetoothStatus.UNSUPPORTED -> {
                InlineHardwareNotice(
                    icon = Icons.Filled.BluetoothDisabled,
                    title = stringResource(R.string.settings_bt_unsupported_title),
                    body = stringResource(
                        if (isBleMode) R.string.settings_ble_unsupported_body else R.string.settings_bt_unsupported_body,
                    ),
                )
            }
            BluetoothStatus.NEEDS_PERMISSION -> {
                InlineHardwareNotice(
                    icon = Icons.Filled.SettingsBluetooth,
                    title = stringResource(R.string.settings_bt_permission_title),
                    body = stringResource(
                        if (isBleMode) R.string.settings_ble_permission_body else R.string.settings_bt_permission_body,
                    ),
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
                if (isBleMode) {
                    BleDiscoverySection(
                        devices = uiState.blePrinters,
                        selectedAddress = uiState.settings.printerAddress,
                        isScanning = uiState.isScanningBle,
                        onStartScan = onStartBleScan,
                        onStopScan = onStopBleScan,
                        onSelectDevice = onSelectBlePrinter,
                    )
                } else {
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
        }

        // Test print live feedback banner
        AnimatedVisibility(visible = uiState.testPrintState !is PrintJobState.Idle) {
            TestPrintStatusBanner(
                state = uiState.testPrintState,
                protocol = uiState.settings.printerProtocol,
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

                if (!isBleMode) {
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
}

@Composable
private fun BleDiscoverySection(
    devices: List<BlePrinterDevice>,
    selectedAddress: String?,
    isScanning: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelectDevice: (BlePrinterDevice) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.settings_ble_devices_heading),
                style = MaterialTheme.typography.labelSmall,
                color = TitaniumSilver,
            )
            OutlinedButton(
                onClick = if (isScanning) onStopScan else onStartScan,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("ble_scan_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isScanning) ShutterRed else MachinedBrass),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (isScanning) ShutterRed else MachinedBrass,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.BluetoothSearching,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        if (isScanning) R.string.settings_ble_stop_scan_cta else R.string.settings_ble_scan_cta,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        if (isScanning) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = MachinedBrass,
                trackColor = GraphiteElevated,
            )
        }

        if (devices.isEmpty()) {
            InlineHardwareNotice(
                icon = Icons.Filled.BluetoothSearching,
                title = stringResource(
                    if (isScanning) R.string.settings_ble_scanning else R.string.settings_ble_empty_title,
                ),
                body = stringResource(R.string.settings_ble_empty_body),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                devices.forEach { device ->
                    val isSelected = device.address == selectedAddress
                    BlePrinterRow(
                        device = device,
                        isSelected = isSelected,
                        onClick = { onSelectDevice(device) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BlePrinterRow(
    device: BlePrinterDevice,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("ble_printer_${device.address}"),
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
                        text = device.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = ThermalPaperWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (device.isLikelyCatPrinter) {
                        StatusPill(
                            text = stringResource(R.string.settings_cat_printer_tag),
                            accentColor = MachinedBrass,
                        )
                    }
                }
                Text(
                    text = "${device.address} · ${device.rssi} dBm",
                    style = MaterialTheme.typography.labelSmall,
                    color = TitaniumSilver,
                )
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
            .minimumInteractiveComponentSize()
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
    protocol: PrinterProtocol,
    onDismiss: () -> Unit,
) {
    val isBle = protocol == PrinterProtocol.BLE_CAT_PRINTER
    val (accent, headline, detail, progress) = when (state) {
        PrintJobState.Connecting -> BannerQuad(
            MachinedBrass,
            stringResource(if (isBle) R.string.print_status_connecting_ble else R.string.print_status_connecting),
            stringResource(if (isBle) R.string.print_status_connecting_ble_detail else R.string.print_status_connecting_detail),
            null,
        )
        is PrintJobState.Printing -> {
            val pct = (state.progress * 100f).roundToInt()
            BannerQuad(
                MachinedBrass,
                stringResource(R.string.print_status_streaming, pct),
                "${state.bytesSent} / ${state.totalBytes} B",
                state.progress,
            )
        }
        PrintJobState.Success -> BannerQuad(
            StatusEmerald,
            stringResource(R.string.print_status_test_success),
            stringResource(R.string.print_status_test_success_protocol, protocol.displayName),
            1f,
        )
        is PrintJobState.Error -> BannerQuad(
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

private data class BannerQuad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)

package com.example.editor

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.PrintError
import com.example.core.model.PrintJobState
import com.example.ui.theme.BrassHighlight
import com.example.ui.theme.BrassInk
import com.example.ui.theme.BrassMuted
import com.example.ui.theme.GraphiteChassis
import com.example.ui.theme.GraphiteDeck
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteRecessed
import com.example.ui.theme.HairlineSeam
import com.example.ui.theme.MachinedBrass
import com.example.ui.theme.ShutterRed
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.ThermalPaperEdge
import com.example.ui.theme.ThermalPaperWhite
import com.example.ui.theme.TitaniumSilver
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Instax Mini Evo inspired knurled graphite-and-brass rotary dial.
 * Drag horizontally or tap to step cleanly through modes with spring rotation and haptic detents.
 */
@Composable
fun <T> KnurledRotaryDial(
    title: String,
    items: List<T>,
    selectedItem: T,
    shortCodeProvider: (T) -> String,
    displayNameProvider: (T) -> String,
    onSelect: (T) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    val stepAngle = 360f / items.size.coerceAtLeast(1)

    val wheelRotation by animateFloatAsState(
        targetValue = -selectedIndex * stepAngle,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "rotary_dial_$title",
    )

    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    val stepThresholdPx = with(LocalDensity.current) { 30.dp.toPx() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = TitaniumSilver,
            maxLines = 1,
        )

        // Brass top alignment pip
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MachinedBrass),
        )

        // Knurled tactile wheel (>= 66.dp touch target)
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .pointerInput(items, selectedIndex) {
                    detectHorizontalDragGestures(
                        onDragEnd = { dragAccumulator = 0f },
                        onDragCancel = { dragAccumulator = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccumulator += dragAmount
                            if (dragAccumulator >= stepThresholdPx) {
                                dragAccumulator -= stepThresholdPx
                                val nextIdx = (selectedIndex + 1) % items.size
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(items[nextIdx])
                            } else if (dragAccumulator <= -stepThresholdPx) {
                                dragAccumulator += stepThresholdPx
                                val prevIdx = (selectedIndex - 1 + items.size) % items.size
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(items[prevIdx])
                            }
                        },
                    )
                }
                .clickable {
                    val nextIdx = (selectedIndex + 1) % items.size
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelect(items[nextIdx])
                }
                .testTag(testTag),
            contentAlignment = Alignment.Center,
        ) {
            // Rotating knurled metallic rim
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = wheelRotation },
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.minDimension / 2f - 2.dp.toPx()
                val innerRadius = outerRadius - 8.dp.toPx()

                // Recessed anodized dial body
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(GraphiteElevated, GraphiteChassis),
                        center = center,
                        radius = outerRadius,
                    ),
                    radius = outerRadius,
                    center = center,
                )

                // Outer brass chamfer ring
                drawCircle(
                    color = MachinedBrass.copy(alpha = 0.65f),
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx()),
                )

                // 24 machined knurling notches around the perimeter
                val knurlCount = 24
                for (i in 0 until knurlCount) {
                    val rad = (i * (360.0 / knurlCount) - 90.0) * PI / 180.0
                    val isDetent = (i % (knurlCount / items.size.coerceAtLeast(1)).coerceAtLeast(1)) == 0
                    val startR = if (isDetent) innerRadius - 1.dp.toPx() else innerRadius + 2.dp.toPx()
                    val endR = outerRadius - 2.dp.toPx()
                    drawLine(
                        color = if (isDetent) BrassHighlight else HairlineSeam,
                        start = Offset(
                            center.x + (startR * cos(rad)).toFloat(),
                            center.y + (startR * sin(rad)).toFloat(),
                        ),
                        end = Offset(
                            center.x + (endR * cos(rad)).toFloat(),
                            center.y + (endR * sin(rad)).toFloat(),
                        ),
                        strokeWidth = if (isDetent) 1.8.dp.toPx() else 1.dp.toPx(),
                    )
                }

                // Active brass dot indicator at 0 deg on dial face
                val indicatorAngle = -90.0 * PI / 180.0
                val dotRadius = innerRadius - 5.dp.toPx()
                drawCircle(
                    color = MachinedBrass,
                    radius = 2.6.dp.toPx(),
                    center = Offset(
                        center.x + (dotRadius * cos(indicatorAngle)).toFloat(),
                        center.y + (dotRadius * sin(indicatorAngle)).toFloat(),
                    ),
                )
            }

            // Center etched readout pill
            Surface(
                shape = CircleShape,
                color = GraphiteDeck,
                border = BorderStroke(1.dp, HairlineSeam),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = shortCodeProvider(selectedItem),
                        style = MaterialTheme.typography.labelMedium,
                        color = MachinedBrass,
                        maxLines = 1,
                    )
                }
            }
        }

        Text(
            text = displayNameProvider(selectedItem),
            style = MaterialTheme.typography.labelSmall,
            color = ThermalPaperWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Signature Instax Mini Evo inspired machined-brass Pull-to-Print Lever.
 * Pull downward past the detent (or tap for quick actuation) to trigger thermal printing.
 */
@Composable
fun PullToPrintLever(
    enabled: Boolean,
    onTriggerPrint: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val trackHeightDp = 92.dp
    val handleHeightDp = 38.dp
    val maxTravelPx = with(density) { (trackHeightDp - handleHeightDp - 8.dp).toPx() }
    val leverOffset = remember { Animatable(0f) }
    var triggeredThisPull by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.editor_lever_short),
            style = MaterialTheme.typography.labelSmall,
            color = MachinedBrass,
        )

        Box(
            modifier = Modifier
                .width(68.dp)
                .height(trackHeightDp)
                .clip(RoundedCornerShape(14.dp))
                .background(GraphiteChassis)
                .border(
                    width = 1.dp,
                    color = if (enabled) MachinedBrass.copy(alpha = 0.65f) else HairlineSeam,
                    shape = RoundedCornerShape(14.dp),
                )
                .pointerInput(enabled, maxTravelPx) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { triggeredThisPull = false },
                        onVerticalDrag = { _, dragAmount ->
                            scope.launch {
                                val next = (leverOffset.value + dragAmount).coerceIn(0f, maxTravelPx)
                                leverOffset.snapTo(next)
                                if (!triggeredThisPull && next >= maxTravelPx * 0.75f) {
                                    triggeredThisPull = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTriggerPrint()
                                }
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                leverOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch { leverOffset.animateTo(0f) }
                        },
                    )
                }
                .clickable(enabled = enabled) {
                    scope.launch {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        leverOffset.animateTo(maxTravelPx, tween(130))
                        onTriggerPrint()
                        leverOffset.animateTo(
                            0f,
                            spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        )
                    }
                }
                .testTag("pull_to_print_lever"),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Slotted vertical track rail
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(6.dp)
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(GraphiteRecessed),
            )

            // Bottom pull indicator chevron
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MachinedBrass.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .size(16.dp),
            )

            // Machined brass lever handle
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .offset { IntOffset(0, leverOffset.value.roundToInt()) }
                    .width(56.dp)
                    .height(handleHeightDp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (enabled) {
                            Brush.verticalGradient(listOf(BrassHighlight, MachinedBrass, BrassMuted))
                        } else {
                            Brush.verticalGradient(listOf(GraphiteElevated, GraphiteRecessed))
                        },
                    )
                    .border(
                        width = 1.dp,
                        color = if (enabled) BrassHighlight else HairlineSeam,
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Print,
                    contentDescription = stringResource(R.string.editor_lever_label),
                    tint = if (enabled) BrassInk else TitaniumSilver,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Text(
            text = stringResource(R.string.editor_lever_pull_hint),
            style = MaterialTheme.typography.labelSmall,
            color = TitaniumSilver,
        )
    }
}

/**
 * Instax Mini Evo inspired upward thermal print ejection animation synchronized
 * to live Classic Bluetooth SPP transmission progress.
 */
@Composable
fun PrintEjectionOverlay(
    printJobState: PrintJobState,
    previewBitmap: Bitmap?,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val targetProgress = when (printJobState) {
        PrintJobState.Connecting -> 0.08f
        is PrintJobState.Printing -> 0.12f + (printJobState.progress * 0.88f)
        PrintJobState.Success -> 1.0f
        is PrintJobState.Error -> 0.08f
        PrintJobState.Idle -> 0f
    }

    val animatedEjection by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "print_ejection_progress",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GraphiteChassis.copy(alpha = 0.94f))
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Virtual anodized thermal paper ejection slot bezel
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = GraphiteDeck,
                border = BorderStroke(1.dp, HairlineSeam),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Machined metal paper slot mouth
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(GraphiteChassis)
                            .border(1.dp, MachinedBrass.copy(alpha = 0.45f), RoundedCornerShape(7.dp)),
                    )

                    // Clipped stage where the thermal print slides upward out of the slot
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp)
                            .clipToBounds(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (previewBitmap != null) {
                            val imageBitmap = remember(previewBitmap) { previewBitmap.asImageBitmap() }
                            Surface(
                                modifier = Modifier
                                    .widthIn(max = 210.dp)
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        // Slide upward from bottom of deck toward top slot as bytes stream
                                        translationY = (1f - animatedEjection) * 180f - (animatedEjection * 36f)
                                        alpha = 0.45f + (animatedEjection * 0.55f)
                                    },
                                shape = RoundedCornerShape(3.dp),
                                color = ThermalPaperWhite,
                                shadowElevation = 10.dp,
                                border = BorderStroke(1.dp, ThermalPaperEdge),
                            ) {
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = stringResource(R.string.editor_ejection_preview_cd),
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            // Live status telemetry & recovery controls
            when (printJobState) {
                PrintJobState.Connecting -> {
                    Text(
                        text = stringResource(R.string.print_status_connecting),
                        style = MaterialTheme.typography.titleMedium,
                        color = MachinedBrass,
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = MachinedBrass,
                        trackColor = GraphiteElevated,
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_ejection_print_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ShutterRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ShutterRed),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_cancel_print_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                is PrintJobState.Printing -> {
                    val pct = (printJobState.progress * 100f).roundToInt()
                    Text(
                        text = stringResource(R.string.editor_ejecting_status, pct),
                        style = MaterialTheme.typography.titleMedium,
                        color = MachinedBrass,
                    )
                    Text(
                        text = "${printJobState.bytesSent} / ${printJobState.totalBytes} bytes · GS v 0",
                        style = MaterialTheme.typography.labelSmall,
                        color = TitaniumSilver,
                    )
                    LinearProgressIndicator(
                        progress = { printJobState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = MachinedBrass,
                        trackColor = GraphiteElevated,
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_ejection_print_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ShutterRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ShutterRed),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_cancel_print_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                PrintJobState.Success -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = StatusEmerald,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.editor_print_success_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusEmerald,
                        )
                    }
                    Text(
                        text = stringResource(R.string.editor_print_success_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = TitaniumSilver,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("done_ejection_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MachinedBrass,
                            contentColor = BrassInk,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.editor_print_done_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                is PrintJobState.Error -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = ShutterRed,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.print_status_error_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = ShutterRed,
                        )
                    }
                    Text(
                        text = printJobState.error.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = ThermalPaperWhite,
                        textAlign = TextAlign.Center,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dismiss_error_ejection_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineSeam),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TitaniumSilver),
                        ) {
                            Text(
                                text = stringResource(R.string.editor_close_cta),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        if (printJobState.error is PrintError.NoPrinterSelected) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenSettings()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ejection_open_settings_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MachinedBrass,
                                    contentColor = BrassInk,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.nav_settings),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        } else {
                            Button(
                                onClick = onRetry,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("retry_ejection_print_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MachinedBrass,
                                    contentColor = BrassInk,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_retry_print_cta),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }

                PrintJobState.Idle -> Unit
            }
        }
    }
}

package com.example.core.model

/**
 * Supported thermal paper roll widths mapped to exact 203 DPI horizontal dot counts.
 * All values are multiples of 8 (required by 1-bit byte packing).
 */
enum class PaperWidth(
    val widthMm: Int,
    val pixelWidth: Int,
    val label: String,
) {
    MM_58(widthMm = 58, pixelWidth = 384, label = "58mm (384px)"),
    MM_80(widthMm = 80, pixelWidth = 576, label = "80mm (576px)"),
    MM_100(widthMm = 100, pixelWidth = 800, label = "100mm (800px)"),
}

/**
 * Supported thermal printer wire protocols & Bluetooth transports.
 */
enum class PrinterProtocol(
    val displayName: String,
    val shortLabel: String,
    val subtitle: String,
) {
    ESC_POS_SPP(
        displayName = "ESC/POS (SPP)",
        shortLabel = "ESC/POS",
        subtitle = "58 / 80 / 100mm Classic BT",
    ),
    TSPL_SPP(
        displayName = "TSPL Label (SPP)",
        shortLabel = "TSPL",
        subtitle = "100mm Label Printers",
    ),
    BLE_CAT_PRINTER(
        displayName = "BLE Cat (MX06)",
        shortLabel = "BLE CAT",
        subtitle = "MX06 / GB01 / GT01 BLE",
    ),
}

/**
 * 1-bit monochrome thermal dithering algorithms supported by the print engine.
 */
enum class DitherMode(val displayName: String, val shortCode: String) {
    FLOYD_STEINBERG(displayName = "Floyd-Steinberg", shortCode = "FS"),
    ATKINSON(displayName = "Atkinson", shortCode = "ATK"),
    ORDERED_HALFTONE(displayName = "Ordered Halftone", shortCode = "ORD"),
    THRESHOLD_BW(displayName = "Pure B&W", shortCode = "BW"),
}

/**
 * Instax Mini Evo inspired creative film/lens effects applied before 1-bit dithering.
 */
enum class CreativeEffect(val displayName: String, val shortCode: String) {
    NONE(displayName = "Standard", shortCode = "STD"),
    VIGNETTE(displayName = "Vignette", shortCode = "VIG"),
    FILM_GRAIN(displayName = "Film Grain", shortCode = "GRN"),
    SOFT_FOCUS(displayName = "Soft Focus", shortCode = "SFT"),
    INVERT(displayName = "Negative Invert", shortCode = "INV"),
}

/**
 * Framing & crop aspect ratios for the camera guide and photo editor.
 */
enum class CropAspectRatio(val label: String, val ratio: Float?) {
    INSTAX_3_4(label = "3:4", ratio = 3f / 4f),
    SQUARE_1_1(label = "1:1", ratio = 1f),
    FREE(label = "FREE", ratio = null),
}

enum class LensCategory(val displayName: String) {
    ULTRAWIDE("Ultrawide"),
    WIDE("Wide"),
    TELEPHOTO("Telephoto"),
    FRONT("Front"),
}

/**
 * Represents an addressable physical or logical camera lens discovered via CameraManager.
 */
data class PhysicalLens(
    val id: String,
    val cameraId: String,
    val label: String,
    val category: LensCategory,
    val focalLengthMm: Float? = null,
    val zoomRatioFallback: Float? = null,
)

/**
 * Persisted hardware & printing preferences stored in Jetpack DataStore.
 */
data class UserSettings(
    val printerName: String? = null,
    val printerAddress: String? = null,
    val printerProtocol: PrinterProtocol = PrinterProtocol.ESC_POS_SPP,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val darknessLevel: Int = DEFAULT_DARKNESS_LEVEL,
    val tsplInvertBits: Boolean = false,
    val chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES,
    val chunkDelayMs: Long = DEFAULT_CHUNK_DELAY_MS,
    val defaultLensId: String? = null,
) {
    /**
     * Effective printable paper width accounting for fixed 384px BLE Cat Printer print heads.
     */
    val effectivePaperWidth: PaperWidth
        get() = if (printerProtocol == PrinterProtocol.BLE_CAT_PRINTER) {
            PaperWidth.MM_58
        } else {
            paperWidth
        }

    /**
     * Quantization threshold bias derived from [darknessLevel] (-3 lighter .. +3 darker).
     * Negative values lower the threshold so fewer pixels burn black, countering thermal dot gain.
     */
    val ditherThreshold: Int
        get() = (128 + darknessLevel.coerceIn(MIN_DARKNESS_LEVEL, MAX_DARKNESS_LEVEL) * 12)
            .coerceIn(80, 176)

    companion object {
        const val SPP_UUID_STRING = "00001101-0000-1000-8000-00805F9B34FB"
        const val DEFAULT_CHUNK_SIZE_BYTES = 256
        const val DEFAULT_CHUNK_DELAY_MS = 25L
        const val MIN_DARKNESS_LEVEL = -3
        const val MAX_DARKNESS_LEVEL = 3
        const val DEFAULT_DARKNESS_LEVEL = -1
    }
}

sealed class PrintError(val message: String) {
    data object BluetoothUnsupported : PrintError("Bluetooth is not supported on this device.")
    data object BluetoothDisabled : PrintError("Bluetooth is turned off. Enable Bluetooth to print.")
    data object PermissionDenied : PrintError("Bluetooth permission is required to scan and print.")
    data object NoPrinterSelected : PrintError("No thermal printer selected. Pick a printer in Settings.")
    data class ConnectionFailed(val detail: String) : PrintError("Could not connect to printer: $detail")
    data class TransmissionFailed(val detail: String) : PrintError("Print interrupted: $detail")
}

sealed interface PrintJobState {
    data object Idle : PrintJobState
    data object Connecting : PrintJobState
    data class Printing(
        val progress: Float,
        val bytesSent: Int,
        val totalBytes: Int,
    ) : PrintJobState
    data object Success : PrintJobState
    data class Error(val error: PrintError) : PrintJobState
}

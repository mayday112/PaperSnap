package com.example.core.model

/**
 * Supported thermal paper roll widths mapped to exact ESC/POS horizontal dot counts.
 * Both values are multiples of 8 (required by GS v 0 1-bit byte packing).
 */
enum class PaperWidth(
    val widthMm: Int,
    val pixelWidth: Int,
    val label: String,
) {
    MM_58(widthMm = 58, pixelWidth = 384, label = "58mm (384px)"),
    MM_80(widthMm = 80, pixelWidth = 576, label = "80mm (576px)"),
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
 * Persisted hardware & printing preferences stored in Jetpack DataStore (Step 3).
 */
data class UserSettings(
    val printerName: String? = null,
    val printerAddress: String? = null,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES,
    val chunkDelayMs: Long = DEFAULT_CHUNK_DELAY_MS,
    val defaultLensId: String? = null,
) {
    companion object {
        const val SPP_UUID_STRING = "00001101-0000-1000-8000-00805F9B34FB"
        const val DEFAULT_CHUNK_SIZE_BYTES = 256
        const val DEFAULT_CHUNK_DELAY_MS = 25L
    }
}

sealed class PrintError(val message: String) {
    data object BluetoothUnsupported : PrintError("Bluetooth is not supported on this device.")
    data object BluetoothDisabled : PrintError("Bluetooth is turned off. Enable Bluetooth to print.")
    data object PermissionDenied : PrintError("Bluetooth Connect permission is required to print.")
    data object NoPrinterSelected : PrintError("No thermal printer selected. Pick a paired printer in Settings.")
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

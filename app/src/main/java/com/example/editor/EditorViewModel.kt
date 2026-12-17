package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.model.CreativeEffect
import com.example.core.model.CropAspectRatio
import com.example.core.model.DitherMode
import com.example.core.model.PrintError
import com.example.core.model.PrintJobState
import com.example.core.model.UserSettings
import com.example.data.settings.SettingsRepository
import com.example.printer.EscPosEncoder
import com.example.printer.MonochromeRaster
import com.example.printer.ThermalPrintEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class EditorToolTab(val label: String) {
    TRANSFORM("Crop"),
    TONE("Tone"),
    FRAME("Frame"),
}

data class EditorUiState(
    val isLoadingSource: Boolean = true,
    val isRenderingPreview: Boolean = false,
    val sourceError: String? = null,
    val editParams: ThermalEditParams = ThermalEditParams(),
    val activeTab: EditorToolTab = EditorToolTab.TONE,
    val previewBitmap: Bitmap? = null,
    val sourcePreviewBitmap: Bitmap? = null,
    val settings: UserSettings = UserSettings(),
    val printJobState: PrintJobState = PrintJobState.Idle,
) {
    val isPrintOverlayVisible: Boolean
        get() = printJobState !is PrintJobState.Idle
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class EditorViewModel(
    private val appContext: Context,
    private val photoUri: Uri?,
    initialAspectRatio: CropAspectRatio,
    private val settingsRepository: SettingsRepository,
    private val thermalPrintEngine: ThermalPrintEngine,
) : ViewModel() {

    private val sourceBitmapFlow = MutableStateFlow<Bitmap?>(null)
    private val editParamsFlow = MutableStateFlow(
        ThermalEditParams(aspectRatio = initialAspectRatio),
    )
    private var latestRaster: MonochromeRaster? = null
    private var activePrintJob: Job? = null

    private val captionTypeface: Typeface? = runCatching {
        ResourcesCompat.getFont(appContext, R.font.instrument_serif)
    }.getOrNull()

    private val dateStampTypeface: Typeface? = runCatching {
        ResourcesCompat.getFont(appContext, R.font.jetbrains_mono)
    }.getOrNull()

    private val _uiState = MutableStateFlow(
        EditorUiState(
            isLoadingSource = photoUri != null,
            sourceError = if (photoUri == null) "No photo selected. Capture or pick an image first." else null,
            editParams = ThermalEditParams(aspectRatio = initialAspectRatio),
        ),
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    init {
        observeSettings()
        loadSourceImage()
        observeLivePreviewPipeline()
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { userSettings ->
                _uiState.update { it.copy(settings = userSettings) }
            }
        }
    }

    private fun loadSourceImage() {
        val uri = photoUri ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSource = true, sourceError = null) }
            val decoded = withContext(Dispatchers.IO) {
                ThermalImagePipeline.decodeSourceBitmap(appContext, uri)
            }
            decoded.onSuccess { bitmap ->
                sourceBitmapFlow.value = bitmap
                _uiState.update {
                    it.copy(
                        isLoadingSource = false,
                        sourcePreviewBitmap = bitmap,
                        sourceError = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingSource = false,
                        sourceError = err.localizedMessage ?: "Failed to decode photo.",
                    )
                }
            }
        }
    }

    private fun observeLivePreviewPipeline() {
        viewModelScope.launch {
            combine(
                sourceBitmapFlow,
                editParamsFlow,
                settingsRepository.settingsFlow,
            ) { source, params, settings ->
                Triple(source, params, settings.paperWidth)
            }
                .debounce(40L)
                .collectLatest { (source, params, paperWidth) ->
                    if (source == null) return@collectLatest
                    _uiState.update { it.copy(isRenderingPreview = true) }

                    val result = withContext(Dispatchers.Default) {
                        ThermalImagePipeline.renderThermalOutput(
                            source = source,
                            params = params,
                            paperWidth = paperWidth,
                            captionTypeface = captionTypeface,
                            dateStampTypeface = dateStampTypeface,
                        )
                    }

                    latestRaster = result.raster
                    _uiState.update {
                        it.copy(
                            isRenderingPreview = false,
                            previewBitmap = result.previewBitmap,
                        )
                    }
                }
        }
    }

    fun selectToolTab(tab: EditorToolTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectAspectRatio(aspectRatio: CropAspectRatio) {
        updateEditParams {
            it.copy(
                aspectRatio = aspectRatio,
                freeCropZoom = if (aspectRatio == CropAspectRatio.FREE) it.freeCropZoom else 1.0f,
            )
        }
    }

    fun updateFreeCropZoom(zoom: Float) {
        updateEditParams { it.copy(freeCropZoom = zoom.coerceIn(1.0f, 2.0f)) }
    }

    fun rotate90() {
        updateEditParams { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    }

    fun toggleFlipHorizontal() {
        updateEditParams { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun updateBrightness(value: Float) {
        updateEditParams { it.copy(brightness = value.coerceIn(-0.6f, 0.6f)) }
    }

    fun updateContrast(value: Float) {
        updateEditParams { it.copy(contrast = value.coerceIn(0.5f, 1.8f)) }
    }

    fun updateSharpness(value: Float) {
        updateEditParams { it.copy(sharpness = value.coerceIn(0f, 1f)) }
    }

    fun resetTone() {
        updateEditParams {
            it.copy(brightness = 0f, contrast = 1.0f, sharpness = 0.25f)
        }
    }

    fun selectDitherMode(mode: DitherMode) {
        updateEditParams { it.copy(ditherMode = mode) }
    }

    fun selectCreativeEffect(effect: CreativeEffect) {
        updateEditParams { it.copy(creativeEffect = effect) }
    }

    fun togglePolaroidFrame(enabled: Boolean) {
        updateEditParams { it.copy(polaroidFrameEnabled = enabled) }
    }

    fun updateCaptionText(text: String) {
        updateEditParams { it.copy(captionText = text.take(36)) }
    }

    fun toggleDateStamp(enabled: Boolean) {
        updateEditParams { it.copy(dateStampEnabled = enabled) }
    }

    fun hasBluetoothConnectPermission(): Boolean =
        thermalPrintEngine.bluetoothManager.hasBluetoothConnectPermission()

    fun printCurrentPhoto() {
        val currentSettings = _uiState.value.settings
        val address = currentSettings.printerAddress
        if (address.isNullOrBlank()) {
            _uiState.update { it.copy(printJobState = PrintJobState.Error(PrintError.NoPrinterSelected)) }
            return
        }

        val source = sourceBitmapFlow.value ?: return
        activePrintJob?.cancel()
        activePrintJob = viewModelScope.launch {
            _uiState.update { it.copy(printJobState = PrintJobState.Connecting) }

            val payload = withContext(Dispatchers.Default) {
                val raster = latestRaster ?: ThermalImagePipeline.renderThermalOutput(
                    source = source,
                    params = editParamsFlow.value,
                    paperWidth = currentSettings.paperWidth,
                    captionTypeface = captionTypeface,
                    dateStampTypeface = dateStampTypeface,
                ).raster
                EscPosEncoder.encodeRaster(
                    raster = raster,
                    feedLines = EscPosEncoder.DEFAULT_FEED_LINES,
                )
            }

            thermalPrintEngine.bluetoothManager
                .sendEscPosPayload(
                    deviceAddress = address,
                    payload = payload,
                    chunkSizeBytes = currentSettings.chunkSizeBytes,
                    chunkDelayMs = currentSettings.chunkDelayMs,
                )
                .collect { jobState ->
                    _uiState.update { it.copy(printJobState = jobState) }
                }
        }
    }

    fun cancelPrint() {
        activePrintJob?.cancel()
        activePrintJob = null
        _uiState.update { it.copy(printJobState = PrintJobState.Idle) }
    }

    fun dismissPrintOverlay() {
        val state = _uiState.value.printJobState
        if (state is PrintJobState.Success || state is PrintJobState.Error) {
            _uiState.update { it.copy(printJobState = PrintJobState.Idle) }
        }
    }

    private fun updateEditParams(transform: (ThermalEditParams) -> ThermalEditParams) {
        val updated = transform(editParamsFlow.value)
        editParamsFlow.value = updated
        _uiState.update { it.copy(editParams = updated) }
    }

    override fun onCleared() {
        activePrintJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
        private val photoUri: Uri?,
        private val initialAspectRatio: CropAspectRatio,
        private val settingsRepository: SettingsRepository,
        private val thermalPrintEngine: ThermalPrintEngine,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditorViewModel(
                appContext = appContext,
                photoUri = photoUri,
                initialAspectRatio = initialAspectRatio,
                settingsRepository = settingsRepository,
                thermalPrintEngine = thermalPrintEngine,
            ) as T
        }
    }
}

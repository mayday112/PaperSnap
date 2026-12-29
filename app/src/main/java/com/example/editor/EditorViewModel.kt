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
import com.example.core.model.PrinterProtocol
import com.example.core.model.UserSettings
import com.example.data.settings.SettingsRepository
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
                Triple(source, params, settings)
            }
                .debounce(45L)
                .collectLatest { (source, params, settings) ->
                    if (source == null) return@collectLatest
                    _uiState.update { it.copy(isRenderingPreview = true) }

                    val result = withContext(Dispatchers.Default) {
                        ThermalImagePipeline.renderThermalOutput(
                            source = source,
                            params = params,
                            paperWidth = settings.effectivePaperWidth,
                            ditherThreshold = settings.ditherThreshold,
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
                cropScale = 1.0f,
                cropPanX = 0f,
                cropPanY = 0f,
            )
        }
    }

    fun applyCropGesture(zoomFactor: Float, panDeltaXNormalized: Float, panDeltaYNormalized: Float) {
        updateEditParams { current ->
            val nextScale = (current.cropScale * zoomFactor).coerceIn(
                ThermalEditParams.MIN_CROP_SCALE,
                ThermalEditParams.MAX_CROP_SCALE,
            )
            val nextPanX = (current.cropPanX + panDeltaXNormalized).coerceIn(-1f, 1f)
            val nextPanY = (current.cropPanY + panDeltaYNormalized).coerceIn(-1f, 1f)
            current.copy(
                cropScale = nextScale,
                cropPanX = nextPanX,
                cropPanY = nextPanY,
            )
        }
    }

    fun resetCropFraming() {
        updateEditParams {
            it.copy(cropScale = 1.0f, cropPanX = 0f, cropPanY = 0f)
        }
    }

    fun rotate90() {
        updateEditParams { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    }

    fun toggleFlipHorizontal() {
        updateEditParams { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun toggleAutoContrast(enabled: Boolean) {
        updateEditParams { it.copy(autoContrast = enabled) }
    }

    fun updateGammaLift(value: Float) {
        updateEditParams {
            it.copy(
                gammaLift = value.coerceIn(
                    ThermalEditParams.MIN_GAMMA_LIFT,
                    ThermalEditParams.MAX_GAMMA_LIFT,
                ),
            )
        }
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
            it.copy(
                autoContrast = false,
                gammaLift = ThermalEditParams.DEFAULT_GAMMA_LIFT,
                brightness = 0f,
                contrast = 1.0f,
                sharpness = 0.25f,
            )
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

    fun hasRequiredPrintPermissions(): Boolean {
        return when (_uiState.value.settings.printerProtocol) {
            PrinterProtocol.BLE_CAT_PRINTER -> thermalPrintEngine.blePrinterManager.hasBlePermissions()
            PrinterProtocol.ESC_POS_SPP,
            PrinterProtocol.TSPL_SPP -> thermalPrintEngine.bluetoothManager.hasBluetoothConnectPermission()
        }
    }

    fun printCurrentPhoto() {
        val currentSettings = _uiState.value.settings
        if (currentSettings.printerAddress.isNullOrBlank()) {
            _uiState.update { it.copy(printJobState = PrintJobState.Error(PrintError.NoPrinterSelected)) }
            return
        }

        val source = sourceBitmapFlow.value ?: return
        activePrintJob?.cancel()
        activePrintJob = viewModelScope.launch {
            _uiState.update { it.copy(printJobState = PrintJobState.Connecting) }

            val raster = latestRaster ?: withContext(Dispatchers.Default) {
                ThermalImagePipeline.renderThermalOutput(
                    source = source,
                    params = editParamsFlow.value,
                    paperWidth = currentSettings.effectivePaperWidth,
                    ditherThreshold = currentSettings.ditherThreshold,
                    captionTypeface = captionTypeface,
                    dateStampTypeface = dateStampTypeface,
                ).raster
            }

            thermalPrintEngine.printRaster(raster = raster, settings = currentSettings)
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

package com.example.camera

import androidx.camera.core.ImageCapture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.CropAspectRatio
import com.example.core.model.LensCategory
import com.example.core.model.PaperWidth
import com.example.core.model.PhysicalLens
import com.example.core.model.PrinterProtocol
import com.example.core.model.UserSettings
import com.example.data.settings.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CameraFlashMode(val label: String, val imageCaptureFlashMode: Int) {
    OFF("OFF", ImageCapture.FLASH_MODE_OFF),
    AUTO("AUTO", ImageCapture.FLASH_MODE_AUTO),
    ON("ON", ImageCapture.FLASH_MODE_ON),
}

data class ExposureControlState(
    val index: Int = 0,
    val minIndex: Int = 0,
    val maxIndex: Int = 0,
    val stepEv: Float = 0f,
)

data class CameraUiState(
    val availableLenses: List<PhysicalLens> = emptyList(),
    val activeLens: PhysicalLens? = null,
    val flashMode: CameraFlashMode = CameraFlashMode.OFF,
    val aspectGuide: CropAspectRatio = CropAspectRatio.INSTAX_3_4,
    val isMonochromePreview: Boolean = true,
    val exposureIndex: Int = 0,
    val exposureMin: Int = 0,
    val exposureMax: Int = 0,
    val exposureStepEv: Float = 0f,
    val isCapturing: Boolean = false,
    val shutterFlashVisible: Boolean = false,
    val errorMessage: String? = null,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val printerProtocol: PrinterProtocol = PrinterProtocol.ESC_POS_SPP,
    val printerName: String? = null,
) {
    val canFlipFrontBack: Boolean
        get() = availableLenses.any { it.category == LensCategory.FRONT } &&
            availableLenses.any { it.category != LensCategory.FRONT }

    val supportsExposureControl: Boolean
        get() = exposureMax > exposureMin && exposureStepEv > 0f

    val exposureEvValue: Float
        get() = exposureIndex * exposureStepEv
}

class CameraViewModel(
    private val settingsRepository: SettingsRepository,
    private val lensDiscovery: PhysicalLensDiscovery,
) : ViewModel() {

    private val discoveredLenses = MutableStateFlow<List<PhysicalLens>>(emptyList())
    private val manualSelectedLensId = MutableStateFlow<String?>(null)
    private val lastRearLensId = MutableStateFlow<String?>(null)
    private val flashModeFlow = MutableStateFlow(CameraFlashMode.OFF)
    private val aspectGuideFlow = MutableStateFlow(CropAspectRatio.INSTAX_3_4)
    private val monochromePreviewFlow = MutableStateFlow(true)
    private val exposureControlFlow = MutableStateFlow(ExposureControlState())
    private val captureStateFlow = MutableStateFlow(CaptureTransientState())

    val uiState: StateFlow<CameraUiState> = combine(
        settingsRepository.settingsFlow,
        discoveredLenses,
        manualSelectedLensId,
        flashModeFlow,
        aspectGuideFlow,
        monochromePreviewFlow,
        exposureControlFlow,
        captureStateFlow,
    ) { values ->
        val settings = values[0] as UserSettings
        @Suppress("UNCHECKED_CAST")
        val lenses = values[1] as List<PhysicalLens>
        val manualId = values[2] as String?
        val flashMode = values[3] as CameraFlashMode
        val aspectGuide = values[4] as CropAspectRatio
        val isMonochrome = values[5] as Boolean
        val exposure = values[6] as ExposureControlState
        val captureState = values[7] as CaptureTransientState

        val activeLens = resolveActiveLens(
            lenses = lenses,
            manualSelectedId = manualId,
            defaultLensId = settings.defaultLensId,
        )

        CameraUiState(
            availableLenses = lenses,
            activeLens = activeLens,
            flashMode = flashMode,
            aspectGuide = aspectGuide,
            isMonochromePreview = isMonochrome,
            exposureIndex = exposure.index,
            exposureMin = exposure.minIndex,
            exposureMax = exposure.maxIndex,
            exposureStepEv = exposure.stepEv,
            isCapturing = captureState.isCapturing,
            shutterFlashVisible = captureState.shutterFlashVisible,
            errorMessage = captureState.errorMessage,
            paperWidth = settings.effectivePaperWidth,
            printerProtocol = settings.printerProtocol,
            printerName = settings.printerName,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CameraUiState(),
    )

    init {
        refreshLenses()
    }

    fun refreshLenses() {
        discoveredLenses.value = lensDiscovery.discoverLenses()
    }

    fun selectLens(lens: PhysicalLens) {
        manualSelectedLensId.value = lens.id
        if (lens.category != LensCategory.FRONT) {
            lastRearLensId.value = lens.id
        }
        exposureControlFlow.value = ExposureControlState()
        clearError()
    }

    fun toggleFrontBackLens() {
        val lenses = discoveredLenses.value
        val current = uiState.value.activeLens ?: return
        if (current.category == LensCategory.FRONT) {
            val preferredRear = lenses.firstOrNull { it.id == lastRearLensId.value }
                ?: lenses.firstOrNull { it.category == LensCategory.WIDE }
                ?: lenses.firstOrNull { it.category != LensCategory.FRONT }
            preferredRear?.let { selectLens(it) }
        } else {
            lastRearLensId.value = current.id
            lenses.firstOrNull { it.category == LensCategory.FRONT }?.let { selectLens(it) }
        }
    }

    fun cycleFlashMode() {
        val modes = CameraFlashMode.entries
        val nextIndex = (modes.indexOf(flashModeFlow.value) + 1) % modes.size
        flashModeFlow.value = modes[nextIndex]
    }

    fun cycleAspectGuide() {
        val guides = CropAspectRatio.entries
        val nextIndex = (guides.indexOf(aspectGuideFlow.value) + 1) % guides.size
        aspectGuideFlow.value = guides[nextIndex]
    }

    fun toggleMonochromePreview() {
        monochromePreviewFlow.value = !monochromePreviewFlow.value
    }

    fun updateExposureCapabilities(
        minIndex: Int,
        maxIndex: Int,
        stepEv: Float,
        currentIndex: Int,
    ) {
        if (maxIndex <= minIndex || stepEv <= 0f) {
            exposureControlFlow.value = ExposureControlState()
        } else {
            exposureControlFlow.value = ExposureControlState(
                index = currentIndex.coerceIn(minIndex, maxIndex),
                minIndex = minIndex,
                maxIndex = maxIndex,
                stepEv = stepEv,
            )
        }
    }

    fun setExposureIndex(index: Int) {
        val current = exposureControlFlow.value
        if (current.maxIndex <= current.minIndex) return
        exposureControlFlow.value = current.copy(
            index = index.coerceIn(current.minIndex, current.maxIndex),
        )
    }

    fun resetExposure() {
        val current = exposureControlFlow.value
        if (current.maxIndex <= current.minIndex) return
        exposureControlFlow.value = current.copy(
            index = 0.coerceIn(current.minIndex, current.maxIndex),
        )
    }

    fun onCaptureStarted() {
        captureStateFlow.value = CaptureTransientState(
            isCapturing = true,
            shutterFlashVisible = true,
            errorMessage = null,
        )
        viewModelScope.launch {
            delay(130L)
            captureStateFlow.value = captureStateFlow.value.copy(shutterFlashVisible = false)
        }
    }

    fun onCaptureComplete() {
        captureStateFlow.value = CaptureTransientState(
            isCapturing = false,
            shutterFlashVisible = false,
            errorMessage = null,
        )
    }

    fun onCaptureError(message: String) {
        captureStateFlow.value = CaptureTransientState(
            isCapturing = false,
            shutterFlashVisible = false,
            errorMessage = message,
        )
    }

    fun clearError() {
        if (captureStateFlow.value.errorMessage != null) {
            captureStateFlow.value = captureStateFlow.value.copy(errorMessage = null)
        }
    }

    private fun resolveActiveLens(
        lenses: List<PhysicalLens>,
        manualSelectedId: String?,
        defaultLensId: String?,
    ): PhysicalLens? {
        if (lenses.isEmpty()) return null
        manualSelectedId?.let { id ->
            lenses.firstOrNull { it.id == id }?.let { return it }
        }
        defaultLensId?.let { id ->
            lenses.firstOrNull { it.id == id }?.let { return it }
        }
        return lenses.firstOrNull { it.category == LensCategory.WIDE } ?: lenses.first()
    }

    private data class CaptureTransientState(
        val isCapturing: Boolean = false,
        val shutterFlashVisible: Boolean = false,
        val errorMessage: String? = null,
    )

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val lensDiscovery: PhysicalLensDiscovery,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CameraViewModel(
                settingsRepository = settingsRepository,
                lensDiscovery = lensDiscovery,
            ) as T
        }
    }
}

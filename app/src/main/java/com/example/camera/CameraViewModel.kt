package com.example.camera

import androidx.camera.core.ImageCapture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.CropAspectRatio
import com.example.core.model.LensCategory
import com.example.core.model.PaperWidth
import com.example.core.model.PhysicalLens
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

data class CameraUiState(
    val availableLenses: List<PhysicalLens> = emptyList(),
    val activeLens: PhysicalLens? = null,
    val flashMode: CameraFlashMode = CameraFlashMode.OFF,
    val aspectGuide: CropAspectRatio = CropAspectRatio.INSTAX_3_4,
    val isCapturing: Boolean = false,
    val shutterFlashVisible: Boolean = false,
    val errorMessage: String? = null,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val printerName: String? = null,
) {
    val canFlipFrontBack: Boolean
        get() = availableLenses.any { it.category == LensCategory.FRONT } &&
            availableLenses.any { it.category != LensCategory.FRONT }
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
    private val captureStateFlow = MutableStateFlow(CaptureTransientState())

    val uiState: StateFlow<CameraUiState> = combine(
        settingsRepository.settingsFlow,
        discoveredLenses,
        manualSelectedLensId,
        flashModeFlow,
        aspectGuideFlow,
        captureStateFlow,
    ) { values ->
        val settings = values[0] as com.example.core.model.UserSettings
        @Suppress("UNCHECKED_CAST")
        val lenses = values[1] as List<PhysicalLens>
        val manualId = values[2] as String?
        val flashMode = values[3] as CameraFlashMode
        val aspectGuide = values[4] as CropAspectRatio
        val captureState = values[5] as CaptureTransientState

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
            isCapturing = captureState.isCapturing,
            shutterFlashVisible = captureState.shutterFlashVisible,
            errorMessage = captureState.errorMessage,
            paperWidth = settings.paperWidth,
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

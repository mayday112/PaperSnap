package com.example.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.camera.PhysicalLensDiscovery
import com.example.core.model.PaperWidth
import com.example.core.model.PhysicalLens
import com.example.core.model.PrintError
import com.example.core.model.PrintJobState
import com.example.core.model.UserSettings
import com.example.data.settings.SettingsRepository
import com.example.printer.PairedPrinter
import com.example.printer.PrintException
import com.example.printer.ThermalPrintEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BluetoothStatus {
    READY,
    NEEDS_PERMISSION,
    BLUETOOTH_OFF,
    UNSUPPORTED,
}

enum class BufferPreset(
    val label: String,
    val subtitle: String,
    val chunkSizeBytes: Int,
    val chunkDelayMs: Long,
) {
    SAFE_MINI(
        label = "Safe",
        subtitle = "128B · 40ms",
        chunkSizeBytes = 128,
        chunkDelayMs = 40L,
    ),
    BALANCED(
        label = "Balanced",
        subtitle = "256B · 25ms",
        chunkSizeBytes = 256,
        chunkDelayMs = 25L,
    ),
    FAST_PRO(
        label = "Fast",
        subtitle = "512B · 10ms",
        chunkSizeBytes = 512,
        chunkDelayMs = 10L,
    ),
}

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val pairedPrinters: List<PairedPrinter> = emptyList(),
    val bluetoothStatus: BluetoothStatus = BluetoothStatus.READY,
    val availableLenses: List<PhysicalLens> = emptyList(),
    val testPrintState: PrintJobState = PrintJobState.Idle,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val thermalPrintEngine: ThermalPrintEngine,
    private val lensDiscovery: PhysicalLensDiscovery,
) : ViewModel() {

    private val pairedPrintersFlow = MutableStateFlow<List<PairedPrinter>>(emptyList())
    private val bluetoothStatusFlow = MutableStateFlow(BluetoothStatus.READY)
    private val availableLensesFlow = MutableStateFlow<List<PhysicalLens>>(emptyList())
    private val testPrintStateFlow = MutableStateFlow<PrintJobState>(PrintJobState.Idle)

    private var activeTestPrintJob: Job? = null

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settingsFlow,
        pairedPrintersFlow,
        bluetoothStatusFlow,
        availableLensesFlow,
        testPrintStateFlow,
    ) { settings, printers, btStatus, lenses, testPrintState ->
        SettingsUiState(
            settings = settings,
            pairedPrinters = printers,
            bluetoothStatus = btStatus,
            availableLenses = lenses,
            testPrintState = testPrintState,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(),
    )

    init {
        refreshBluetoothPrinters()
        refreshAvailableLenses()
    }

    fun refreshBluetoothPrinters() {
        val bt = thermalPrintEngine.bluetoothManager
        if (!bt.isBluetoothSupported()) {
            bluetoothStatusFlow.value = BluetoothStatus.UNSUPPORTED
            pairedPrintersFlow.value = emptyList()
            return
        }
        if (!bt.hasBluetoothConnectPermission()) {
            bluetoothStatusFlow.value = BluetoothStatus.NEEDS_PERMISSION
            pairedPrintersFlow.value = emptyList()
            return
        }
        if (!bt.isBluetoothEnabled()) {
            bluetoothStatusFlow.value = BluetoothStatus.BLUETOOTH_OFF
            pairedPrintersFlow.value = emptyList()
            return
        }

        bt.getPairedPrinters()
            .onSuccess { devices ->
                bluetoothStatusFlow.value = BluetoothStatus.READY
                pairedPrintersFlow.value = devices
            }
            .onFailure { failure ->
                val error = (failure as? PrintException)?.printError
                bluetoothStatusFlow.value = when (error) {
                    PrintError.BluetoothUnsupported -> BluetoothStatus.UNSUPPORTED
                    PrintError.PermissionDenied -> BluetoothStatus.NEEDS_PERMISSION
                    PrintError.BluetoothDisabled -> BluetoothStatus.BLUETOOTH_OFF
                    else -> BluetoothStatus.READY
                }
                pairedPrintersFlow.value = emptyList()
            }
    }

    fun refreshAvailableLenses() {
        availableLensesFlow.value = lensDiscovery.discoverLenses()
    }

    fun selectPrinter(printer: PairedPrinter) {
        viewModelScope.launch {
            settingsRepository.setPrinter(name = printer.name, address = printer.address)
            if (testPrintStateFlow.value is PrintJobState.Error) {
                testPrintStateFlow.value = PrintJobState.Idle
            }
        }
    }

    fun clearSelectedPrinter() {
        viewModelScope.launch {
            settingsRepository.clearPrinter()
        }
    }

    fun selectPaperWidth(paperWidth: PaperWidth) {
        viewModelScope.launch {
            settingsRepository.setPaperWidth(paperWidth)
        }
    }

    fun applyBufferPreset(preset: BufferPreset) {
        viewModelScope.launch {
            settingsRepository.setChunkConfig(
                chunkSizeBytes = preset.chunkSizeBytes,
                chunkDelayMs = preset.chunkDelayMs,
            )
        }
    }

    fun updateChunkSize(chunkSizeBytes: Int) {
        val currentDelay = uiState.value.settings.chunkDelayMs
        viewModelScope.launch {
            settingsRepository.setChunkConfig(
                chunkSizeBytes = chunkSizeBytes,
                chunkDelayMs = currentDelay,
            )
        }
    }

    fun updateChunkDelay(chunkDelayMs: Long) {
        val currentSize = uiState.value.settings.chunkSizeBytes
        viewModelScope.launch {
            settingsRepository.setChunkConfig(
                chunkSizeBytes = currentSize,
                chunkDelayMs = chunkDelayMs,
            )
        }
    }

    fun selectDefaultLens(lensId: String) {
        viewModelScope.launch {
            settingsRepository.setDefaultLensId(lensId)
        }
    }

    fun runTestPrint() {
        val currentSettings = uiState.value.settings
        activeTestPrintJob?.cancel()
        activeTestPrintJob = viewModelScope.launch {
            thermalPrintEngine.printTestPage(currentSettings).collect { jobState ->
                testPrintStateFlow.value = jobState
            }
        }
    }

    fun cancelTestPrint() {
        activeTestPrintJob?.cancel()
        activeTestPrintJob = null
        testPrintStateFlow.value = PrintJobState.Idle
    }

    fun dismissTestPrintStatus() {
        if (testPrintStateFlow.value is PrintJobState.Success || testPrintStateFlow.value is PrintJobState.Error) {
            testPrintStateFlow.value = PrintJobState.Idle
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val thermalPrintEngine: ThermalPrintEngine,
        private val lensDiscovery: PhysicalLensDiscovery,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                settingsRepository = settingsRepository,
                thermalPrintEngine = thermalPrintEngine,
                lensDiscovery = lensDiscovery,
            ) as T
        }
    }
}

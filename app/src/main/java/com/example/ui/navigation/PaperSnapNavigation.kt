package com.example.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.camera.CameraScreen
import com.example.camera.CameraViewModel
import com.example.camera.PhysicalLensDiscovery
import com.example.core.model.CropAspectRatio
import com.example.data.settings.SettingsRepository
import com.example.editor.EditorScreen
import com.example.editor.EditorViewModel
import com.example.printer.BlePrinterManager
import com.example.printer.BluetoothPrinterManager
import com.example.printer.ThermalPrintEngine
import com.example.settings.SettingsScreen
import com.example.settings.SettingsViewModel

object PaperSnapRoutes {
    const val ROUTE_CAMERA = "camera"
    const val ROUTE_EDITOR = "editor"
    const val ROUTE_SETTINGS = "settings"
}

@Composable
fun PaperSnapNavHost() {
    val navController = rememberNavController()
    val appContext = LocalContext.current.applicationContext

    val settingsRepository = remember(appContext) { SettingsRepository(appContext) }
    val bluetoothManager = remember(appContext) { BluetoothPrinterManager(appContext) }
    val blePrinterManager = remember(appContext) { BlePrinterManager(appContext) }
    val thermalPrintEngine = remember(bluetoothManager, blePrinterManager) {
        ThermalPrintEngine(
            bluetoothManager = bluetoothManager,
            blePrinterManager = blePrinterManager,
        )
    }
    val lensDiscovery = remember(appContext) { PhysicalLensDiscovery(appContext) }

    var pendingPhotoUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingAspectName by rememberSaveable { mutableStateOf(CropAspectRatio.INSTAX_3_4.name) }

    NavHost(
        navController = navController,
        startDestination = PaperSnapRoutes.ROUTE_CAMERA,
    ) {
        composable(PaperSnapRoutes.ROUTE_CAMERA) {
            val cameraViewModel: CameraViewModel = viewModel(
                factory = CameraViewModel.Factory(
                    settingsRepository = settingsRepository,
                    lensDiscovery = lensDiscovery,
                ),
            )
            CameraScreen(
                viewModel = cameraViewModel,
                onPhotoReady = { uri, aspect ->
                    pendingPhotoUriString = uri.toString()
                    pendingAspectName = aspect.name
                    navController.navigate(PaperSnapRoutes.ROUTE_EDITOR)
                },
                onOpenSettings = {
                    navController.navigate(PaperSnapRoutes.ROUTE_SETTINGS)
                },
            )
        }
        composable(PaperSnapRoutes.ROUTE_EDITOR) {
            val photoUri = remember(pendingPhotoUriString) {
                pendingPhotoUriString?.let { Uri.parse(it) }
            }
            val initialAspect = remember(pendingAspectName) {
                CropAspectRatio.entries.firstOrNull { it.name == pendingAspectName }
                    ?: CropAspectRatio.INSTAX_3_4
            }
            val editorViewModel: EditorViewModel = viewModel(
                key = "editor_${pendingPhotoUriString ?: "empty"}",
                factory = EditorViewModel.Factory(
                    appContext = appContext,
                    photoUri = photoUri,
                    initialAspectRatio = initialAspect,
                    settingsRepository = settingsRepository,
                    thermalPrintEngine = thermalPrintEngine,
                ),
            )
            EditorScreen(
                viewModel = editorViewModel,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(PaperSnapRoutes.ROUTE_SETTINGS) },
            )
        }
        composable(PaperSnapRoutes.ROUTE_SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(
                    settingsRepository = settingsRepository,
                    thermalPrintEngine = thermalPrintEngine,
                    lensDiscovery = lensDiscovery,
                ),
            )
            SettingsScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
            )
        }
    }
}

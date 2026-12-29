package com.example

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import com.example.ui.navigation.PaperSnapNavHost
import com.example.ui.theme.PaperSnapTheme

/**
 * Allows the active Camera viewfinder screen to claim hardware Volume Up / Volume Down
 * button presses as a tactile physical camera shutter without popping up the Android volume HUD.
 */
class VolumeShutterController {
    var onVolumeShutter: (() -> Unit)? = null
}

val LocalVolumeShutterController = compositionLocalOf { VolumeShutterController() }

class MainActivity : ComponentActivity() {

    private val volumeShutterController = VolumeShutterController()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            CompositionLocalProvider(
                LocalVolumeShutterController provides volumeShutterController,
            ) {
                PaperSnapTheme {
                    PaperSnapNavHost()
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isVolumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        val shutterCallback = volumeShutterController.onVolumeShutter
        if (isVolumeKey && shutterCallback != null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                shutterCallback.invoke()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

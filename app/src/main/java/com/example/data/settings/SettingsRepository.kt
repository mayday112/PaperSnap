package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.PaperWidth
import com.example.core.model.UserSettings
import com.example.printer.BluetoothPrinterManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.paperSnapDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "papersnap_settings",
)

/**
 * Persists thermal printer selection, paper width, chunked streaming buffer settings,
 * and default physical camera lens locally using Jetpack DataStore Preferences.
 */
class SettingsRepository(
    private val context: Context,
) {
    private object Keys {
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_ADDRESS = stringPreferencesKey("printer_address")
        val PAPER_WIDTH = stringPreferencesKey("paper_width")
        val CHUNK_SIZE_BYTES = intPreferencesKey("chunk_size_bytes")
        val CHUNK_DELAY_MS = longPreferencesKey("chunk_delay_ms")
        val DEFAULT_LENS_ID = stringPreferencesKey("default_lens_id")
    }

    val settingsFlow: Flow<UserSettings> = context.paperSnapDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val paperWidthName = prefs[Keys.PAPER_WIDTH]
            val paperWidth = PaperWidth.entries.firstOrNull { it.name == paperWidthName }
                ?: PaperWidth.MM_58

            val chunkSize = (prefs[Keys.CHUNK_SIZE_BYTES] ?: UserSettings.DEFAULT_CHUNK_SIZE_BYTES)
                .coerceIn(
                    BluetoothPrinterManager.MIN_CHUNK_SIZE_BYTES,
                    BluetoothPrinterManager.MAX_CHUNK_SIZE_BYTES,
                )

            val chunkDelay = (prefs[Keys.CHUNK_DELAY_MS] ?: UserSettings.DEFAULT_CHUNK_DELAY_MS)
                .coerceIn(
                    BluetoothPrinterManager.MIN_CHUNK_DELAY_MS,
                    BluetoothPrinterManager.MAX_CHUNK_DELAY_MS,
                )

            UserSettings(
                printerName = prefs[Keys.PRINTER_NAME],
                printerAddress = prefs[Keys.PRINTER_ADDRESS],
                paperWidth = paperWidth,
                chunkSizeBytes = chunkSize,
                chunkDelayMs = chunkDelay,
                defaultLensId = prefs[Keys.DEFAULT_LENS_ID],
            )
        }

    suspend fun setPrinter(name: String, address: String) {
        context.paperSnapDataStore.edit { prefs ->
            prefs[Keys.PRINTER_NAME] = name
            prefs[Keys.PRINTER_ADDRESS] = address
        }
    }

    suspend fun clearPrinter() {
        context.paperSnapDataStore.edit { prefs ->
            prefs.remove(Keys.PRINTER_NAME)
            prefs.remove(Keys.PRINTER_ADDRESS)
        }
    }

    suspend fun setPaperWidth(paperWidth: PaperWidth) {
        context.paperSnapDataStore.edit { prefs ->
            prefs[Keys.PAPER_WIDTH] = paperWidth.name
        }
    }

    suspend fun setChunkConfig(chunkSizeBytes: Int, chunkDelayMs: Long) {
        context.paperSnapDataStore.edit { prefs ->
            prefs[Keys.CHUNK_SIZE_BYTES] = chunkSizeBytes.coerceIn(
                BluetoothPrinterManager.MIN_CHUNK_SIZE_BYTES,
                BluetoothPrinterManager.MAX_CHUNK_SIZE_BYTES,
            )
            prefs[Keys.CHUNK_DELAY_MS] = chunkDelayMs.coerceIn(
                BluetoothPrinterManager.MIN_CHUNK_DELAY_MS,
                BluetoothPrinterManager.MAX_CHUNK_DELAY_MS,
            )
        }
    }

    suspend fun setDefaultLensId(lensId: String?) {
        context.paperSnapDataStore.edit { prefs ->
            if (lensId.isNullOrBlank()) {
                prefs.remove(Keys.DEFAULT_LENS_ID)
            } else {
                prefs[Keys.DEFAULT_LENS_ID] = lensId
            }
        }
    }
}

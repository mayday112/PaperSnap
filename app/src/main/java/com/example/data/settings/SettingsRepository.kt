package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.PaperWidth
import com.example.core.model.PrinterProtocol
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
 * Persists thermal printer selection, protocol, paper width, darkness calibration,
 * chunked streaming buffer settings, and default physical camera lens locally via DataStore.
 */
class SettingsRepository(
    private val context: Context,
) {
    private object Keys {
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_ADDRESS = stringPreferencesKey("printer_address")
        val PRINTER_PROTOCOL = stringPreferencesKey("printer_protocol")
        val PAPER_WIDTH = stringPreferencesKey("paper_width")
        val DARKNESS_LEVEL = intPreferencesKey("darkness_level")
        val TSPL_INVERT_BITS = booleanPreferencesKey("tspl_invert_bits")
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

            val protocolName = prefs[Keys.PRINTER_PROTOCOL]
            val protocol = PrinterProtocol.entries.firstOrNull { it.name == protocolName }
                ?: PrinterProtocol.ESC_POS_SPP

            val darknessLevel = (prefs[Keys.DARKNESS_LEVEL] ?: UserSettings.DEFAULT_DARKNESS_LEVEL)
                .coerceIn(UserSettings.MIN_DARKNESS_LEVEL, UserSettings.MAX_DARKNESS_LEVEL)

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
                printerProtocol = protocol,
                paperWidth = paperWidth,
                darknessLevel = darknessLevel,
                tsplInvertBits = prefs[Keys.TSPL_INVERT_BITS] ?: false,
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

    suspend fun setPrinterProtocol(protocol: PrinterProtocol) {
        context.paperSnapDataStore.edit { prefs ->
            val previous = prefs[Keys.PRINTER_PROTOCOL]
            prefs[Keys.PRINTER_PROTOCOL] = protocol.name
            // Switching between Classic SPP and BLE clears mismatched address types cleanly
            val wasBle = previous == PrinterProtocol.BLE_CAT_PRINTER.name
            val isBle = protocol == PrinterProtocol.BLE_CAT_PRINTER
            if (wasBle != isBle) {
                prefs.remove(Keys.PRINTER_NAME)
                prefs.remove(Keys.PRINTER_ADDRESS)
            }
        }
    }

    suspend fun setPaperWidth(paperWidth: PaperWidth) {
        context.paperSnapDataStore.edit { prefs ->
            prefs[Keys.PAPER_WIDTH] = paperWidth.name
        }
    }

    suspend fun setDarknessLevel(level: Int) {
        context.paperSnapDataStore.edit { prefs ->
            prefs[Keys.DARKNESS_LEVEL] = level.coerceIn(
                UserSettings.MIN_DARKNESS_LEVEL,
                UserSettings.MAX_DARKNESS_LEVEL,
            )
        }
    }

    suspend fun setTsplInvertBits(invert: Boolean) {
        context.paperSnapDataStore.edit { prefs ->
            prefs[Keys.TSPL_INVERT_BITS] = invert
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

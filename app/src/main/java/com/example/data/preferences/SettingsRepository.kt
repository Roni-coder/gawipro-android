package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ExportQuality
import com.example.model.PdfPageSizeOption
import com.example.model.StudioSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "begawi_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val SHOW_GRID_GUIDES = booleanPreferencesKey("show_grid_guides")
        val SHOW_COORDINATE_HUD = booleanPreferencesKey("show_coordinate_hud")
        val DEFAULT_PAGE_SIZE = stringPreferencesKey("default_page_size")
        val EXPORT_QUALITY = stringPreferencesKey("export_quality")
        val AUTO_SAVE_EDITS = booleanPreferencesKey("auto_save_edits")
    }

    val settingsFlow: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        StudioSettings(
            showGridGuides = prefs[Keys.SHOW_GRID_GUIDES] ?: true,
            showCoordinateHud = prefs[Keys.SHOW_COORDINATE_HUD] ?: true,
            defaultPageSize = prefs[Keys.DEFAULT_PAGE_SIZE]?.let {
                runCatching { PdfPageSizeOption.valueOf(it) }.getOrNull()
            } ?: PdfPageSizeOption.A4_PORTRAIT,
            exportQuality = prefs[Keys.EXPORT_QUALITY]?.let {
                runCatching { ExportQuality.valueOf(it) }.getOrNull()
            } ?: ExportQuality.HIGH,
            autoSaveEdits = prefs[Keys.AUTO_SAVE_EDITS] ?: true
        )
    }

    suspend fun setShowGridGuides(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.SHOW_GRID_GUIDES] = enabled }
    }

    suspend fun setShowCoordinateHud(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.SHOW_COORDINATE_HUD] = enabled }
    }

    suspend fun setDefaultPageSize(option: PdfPageSizeOption) {
        context.studioDataStore.edit { it[Keys.DEFAULT_PAGE_SIZE] = option.name }
    }

    suspend fun setExportQuality(quality: ExportQuality) {
        context.studioDataStore.edit { it[Keys.EXPORT_QUALITY] = quality.name }
    }

    suspend fun setAutoSaveEdits(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_SAVE_EDITS] = enabled }
    }
}

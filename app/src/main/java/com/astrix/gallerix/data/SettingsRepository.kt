package com.astrix.gallerix.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class AppSettings(
    val theme: String = "system",      // system, light, dark
    val gridColumns: Int = 4,
    val loopVideo: Boolean = true,
    val saveFormat: String = "JPEG",   // JPEG, PNG, WEBP
    val saveQuality: Int = 92
)

class SettingsRepository(private val context: Context) {
    private val theme = stringPreferencesKey("theme")
    private val grid = intPreferencesKey("grid")
    private val loop = booleanPreferencesKey("loop")
    private val format = stringPreferencesKey("format")
    private val quality = intPreferencesKey("quality")

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            theme = p[theme] ?: "system",
            gridColumns = p[grid] ?: 4,
            loopVideo = p[loop] ?: true,
            saveFormat = p[format] ?: "JPEG",
            saveQuality = p[quality] ?: 92
        )
    }

    suspend fun setTheme(v: String) { context.dataStore.edit { it[theme] = v } }
    suspend fun setGrid(v: Int) { context.dataStore.edit { it[grid] = v } }
    suspend fun setLoop(v: Boolean) { context.dataStore.edit { it[loop] = v } }
    suspend fun setFormat(v: String) { context.dataStore.edit { it[format] = v } }
    suspend fun setQuality(v: Int) { context.dataStore.edit { it[quality] = v } }
}
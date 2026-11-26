package com.astrix.gallerix.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SettingsRepository(app)

    val settings: StateFlow<AppSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setTheme(v: String) { viewModelScope.launch { repo.setTheme(v) } }
    fun setGrid(v: Int) { viewModelScope.launch { repo.setGrid(v) } }
    fun setLoop(v: Boolean) { viewModelScope.launch { repo.setLoop(v) } }
    fun setFormat(v: String) { viewModelScope.launch { repo.setFormat(v) } }
    fun setQuality(v: Int) { viewModelScope.launch { repo.setQuality(v) } }
}
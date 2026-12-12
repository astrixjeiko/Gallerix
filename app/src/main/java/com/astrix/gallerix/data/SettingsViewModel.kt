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
    fun setSortBy(v: String) { viewModelScope.launch { repo.setSortBy(v) } }
    fun setSortDescending(v: Boolean) { viewModelScope.launch { repo.setSortDescending(v) } }
    fun setSort(by: String, descending: Boolean) { viewModelScope.launch { repo.setSort(by, descending) } }
    fun setFavorite(ids: Collection<Long>, favorite: Boolean) { viewModelScope.launch { repo.setFavorite(ids, favorite) } }
    fun setGroupBy(v: String) { viewModelScope.launch { repo.setGroupBy(v) } }
    fun setGroupAlbums(v: Boolean) { viewModelScope.launch { repo.setGroupAlbums(v) } }
    fun setMute(v: Boolean) { viewModelScope.launch { repo.setMute(v) } }
    fun setPreserveExif(v: Boolean) { viewModelScope.launch { repo.setPreserveExif(v) } }
    fun setPinnedOrder(order: List<String>) { viewModelScope.launch { repo.setPinnedOrder(order) } }
    fun setPinned(paths: Collection<String>, pinned: Boolean) { viewModelScope.launch { repo.setPinned(paths, pinned) } }
}
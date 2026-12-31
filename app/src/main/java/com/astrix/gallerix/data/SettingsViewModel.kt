package com.astrix.gallerix.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Something that can be taken back: the text for the bar at the bottom and what Undo does. */
class UndoEvent(val text: String, val undo: () -> Unit)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val _undo = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    /** Shown by the Undo bar. */
    val undoEvents: SharedFlow<UndoEvent> = _undo.asSharedFlow()

    private val repo = SettingsRepository(app)

    val settings: StateFlow<AppSettings> =
        repo.settings
            .onEach { LaunchTheme.remember(getApplication(), it.theme) }
            // until the file has been read, start from the remembered theme
            .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings(theme = LaunchTheme.stored(app)))

    fun setTheme(v: String) { viewModelScope.launch { repo.setTheme(v) } }
    fun setGrid(v: Int) { viewModelScope.launch { repo.setGrid(v) } }
    fun setLoop(v: Boolean) { viewModelScope.launch { repo.setLoop(v) } }
    fun setFormat(v: String) { viewModelScope.launch { repo.setFormat(v) } }
    fun setQuality(v: Int) { viewModelScope.launch { repo.setQuality(v) } }
    fun setSortBy(v: String) { viewModelScope.launch { repo.setSortBy(v) } }
    fun setSortDescending(v: Boolean) { viewModelScope.launch { repo.setSortDescending(v) } }
    fun setSort(by: String, descending: Boolean) { viewModelScope.launch { repo.setSort(by, descending) } }
    fun setFavorite(ids: Collection<Long>, favorite: Boolean) {
        viewModelScope.launch { repo.setFavorite(ids, favorite) }
        // taking hearts away can be undone from the bar at the bottom
        if (!favorite && ids.isNotEmpty()) {
            _undo.tryEmit(
                UndoEvent(if (ids.size == 1) "Removed from Favorites" else "Removed ${ids.size} from Favorites") {
                    setFavorite(ids, true)
                }
            )
        }
    }
    fun setGroupBy(v: String) { viewModelScope.launch { repo.setGroupBy(v) } }
    fun setGroupAlbums(v: Boolean) { viewModelScope.launch { repo.setGroupAlbums(v) } }
    fun setMute(v: Boolean) { viewModelScope.launch { repo.setMute(v) } }
    fun setHoldFor2x(v: Boolean) { viewModelScope.launch { repo.setHoldFor2x(v) } }
    fun setViewerBlack(v: Boolean) { viewModelScope.launch { repo.setViewerBlack(v) } }
    fun setViewerBlackOnlyHidden(v: Boolean) { viewModelScope.launch { repo.setViewerBlackOnlyHidden(v) } }
    fun setPreserveExif(v: Boolean) { viewModelScope.launch { repo.setPreserveExif(v) } }
    fun setPinnedOrder(order: List<String>) { viewModelScope.launch { repo.setPinnedOrder(order) } }
    fun setPinned(paths: Collection<String>, pinned: Boolean) {
        viewModelScope.launch { repo.setPinned(paths, pinned) }
        if (!pinned && paths.isNotEmpty()) {
            _undo.tryEmit(
                UndoEvent(if (paths.size == 1) "Unpinned album" else "Unpinned ${paths.size} albums") {
                    setPinned(paths, true)
                }
            )
        }
    }
    fun setSlideshow(v: SlideshowSettings) { viewModelScope.launch { repo.setSlideshow(v) } }
}
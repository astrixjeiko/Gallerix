package com.astrix.gallerix.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class VaultViewModel(app: Application) : AndroidViewModel(app) {
    val store = VaultStore(app)
    val lock = VaultLock(app)
    private val mutex = Mutex()

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked

    private val _items = MutableStateFlow<List<VaultItem>>(emptyList())
    val items: StateFlow<List<VaultItem>> = _items

    // What the vault viewer is showing
    var viewerStart: Int = 0
        private set
    fun openViewer(index: Int) { viewerStart = index }

    fun unlock() {
        _unlocked.value = true
        reload()
    }

    /** Forget everything that was decrypted and require the lock again. */
    fun relock() {
        _unlocked.value = false
        _items.value = emptyList()
        store.clearCaches()
    }

    fun reload() {
        viewModelScope.launch(Dispatchers.IO) {
            _items.value = store.loadIndex().sortedByDescending { it.addedAt }
        }
    }

    /** Encrypts the items. Returns those that were safely copied, so the caller can delete the originals. */
    suspend fun hide(items: List<GalleryItem>, onProgress: (Int) -> Unit): List<GalleryItem> =
        withContext(Dispatchers.IO) { mutex.withLock { store.addAll(items, onProgress) } }

    fun unhide(items: List<VaultItem>, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                mutex.withLock {
                    val restored = items.filter { store.restore(it) }
                    store.remove(restored.map { it.id })
                    restored.size
                }
            }
            reload()
            onDone(count)
        }
    }

    fun deleteForever(items: List<VaultItem>) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { mutex.withLock { store.remove(items.map { it.id }) } }
            reload()
        }
    }
}
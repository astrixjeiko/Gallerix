package com.astrix.gallerix.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

data class VaultItem(
    val id: String,
    val name: String,
    val mime: String,
    val isVideo: Boolean,
    val originalPath: String,   // folder it came from, used when unhiding
    val addedAt: Long
)

@Suppress("DEPRECATION")
class VaultStore(private val context: Context) {
    private val dir = File(context.filesDir, "vault").apply { mkdirs() }
    private val indexFile = File(dir, "index.bin")
    private val aad = "gallerix-vault".toByteArray()
    private val thumbs = LruCache<String, Bitmap>(300)

    // The key is created once and protected by the Android Keystore
    private val aead: StreamingAead by lazy {
        StreamingAeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, "vault_keyset", "vault_keyset_prefs")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
            .withMasterKeyUri("android-keystore://gallerix_vault_master_key")
            .build()
            .keysetHandle
            .getPrimitive(StreamingAead::class.java)
    }

    // ---------- index (itself encrypted, so file names are private too) ----------

    @Synchronized
    fun loadIndex(): List<VaultItem> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val text = aead.newDecryptingStream(indexFile.inputStream(), aad)
                .use { it.readBytes().decodeToString() }
            val arr = JSONArray(text)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                VaultItem(
                    o.getString("id"), o.getString("name"), o.getString("mime"),
                    o.getBoolean("video"), o.getString("path"), o.getLong("added")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveIndex(list: List<VaultItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("mime", it.mime)
                    .put("video", it.isVideo).put("path", it.originalPath).put("added", it.addedAt)
            )
        }
        // Write to a temp file first so a crash cannot leave a half-written index
        val tmp = File(dir, "index.tmp")
        aead.newEncryptingStream(tmp.outputStream(), aad).use { it.write(arr.toString().toByteArray()) }
        tmp.renameTo(indexFile)
    }

    // ---------- hiding ----------

    /** Encrypts the items into the vault. Returns the ones that succeeded. */
    @Synchronized
    fun addAll(items: List<GalleryItem>, onProgress: (Int) -> Unit): List<GalleryItem> {
        val index = loadIndex().toMutableList()
        val done = ArrayList<GalleryItem>()
        items.forEachIndexed { i, item ->
            val added = addOne(item)
            if (added != null) {
                index += added
                done += item
                if (done.size % 20 == 0) saveIndex(index)
            }
            onProgress(i + 1)
        }
        saveIndex(index)
        return done
    }

    private fun addOne(item: GalleryItem): VaultItem? {
        val id = UUID.randomUUID().toString()
        val resolver = context.contentResolver
        return try {
            val name = resolver.query(
                item.uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "file_$id"

            val data = File(dir, "$id.bin")
            resolver.openInputStream(item.uri)!!.use { input ->
                aead.newEncryptingStream(data.outputStream(), aad).use { input.copyTo(it) }
            }
            if (data.length() <= 0L) throw IllegalStateException("empty")

            // A small encrypted thumbnail so the vault grid is fast
            try {
                val bmp = resolver.loadThumbnail(item.uri, Size(320, 320), null)
                val bytes = ByteArrayOutputStream()
                    .also { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                aead.newEncryptingStream(File(dir, "$id.thumb").outputStream(), aad)
                    .use { it.write(bytes) }
            } catch (_: Exception) {
                // no thumbnail is fine; the grid shows a placeholder
            }
            VaultItem(id, name, item.mime, item.isVideo, item.relativePath, System.currentTimeMillis())
        } catch (_: Exception) {
            File(dir, "$id.bin").delete()
            File(dir, "$id.thumb").delete()
            null
        }
    }

    // ---------- reading ----------

    fun open(id: String): InputStream =
        aead.newDecryptingStream(File(dir, "$id.bin").inputStream(), aad)

    fun thumbnail(id: String): Bitmap? {
        thumbs.get(id)?.let { return it }
        val f = File(dir, "$id.thumb")
        if (!f.exists()) return null
        return try {
            val bytes = aead.newDecryptingStream(f.inputStream(), aad).use { it.readBytes() }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { thumbs.put(id, it) }
        } catch (_: Exception) {
            null
        }
    }

    fun clearCaches() {
        thumbs.evictAll()
        File(context.cacheDir, "vault_play").deleteRecursively()
    }

    // ---------- removing and restoring ----------

    @Synchronized
    fun remove(ids: List<String>) {
        val keep = loadIndex().filter { it.id !in ids }
        saveIndex(keep)
        ids.forEach {
            File(dir, "$it.bin").delete()
            File(dir, "$it.thumb").delete()
            thumbs.remove(it)
        }
    }

    /** Decrypts a vault item back into a normal gallery folder. */
    fun restore(item: VaultItem): Boolean {
        val resolver = context.contentResolver
        val collection = if (item.isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val fallback = if (item.isVideo) "Movies/Gallerix/" else "Pictures/Gallerix/"

        fun insert(path: String) = resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.name)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, path)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        })

        val uri = try {
            insert(item.originalPath.ifBlank { fallback })
        } catch (_: IllegalArgumentException) {
            insert(fallback)   // original folder is not allowed for this type
        } ?: return false

        return try {
            resolver.openOutputStream(uri)!!.use { out -> open(item.id).use { it.copyTo(out) } }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }
}
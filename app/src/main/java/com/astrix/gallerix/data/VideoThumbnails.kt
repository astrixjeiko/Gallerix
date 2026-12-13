package com.astrix.gallerix.data

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.content.edit

/**
 * The video frames you picked as thumbnails ("Set as thumbnail" in the video viewer). Saved on the phone, in Gallerix
 * only: Android does not let an app change the thumbnail other apps show. A video is remembered by its MediaStore id,
 * so renaming or moving it keeps the choice. The list is a Compose state map, so every thumbnail that shows a
 * video changes the moment you pick or reset a frame.
 */
object VideoThumbnails {
    private const val PREFS = "gallerix_video_thumbs"
    private const val KEY = "frames"
    private val frames = mutableStateMapOf<Long, Long>()      // video id -> milliseconds into the video
    private var loaded = false

    @Synchronized
    private fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, emptySet()).orEmpty()
        for (entry in saved) {
            val id = entry.substringBefore(':').toLongOrNull()
            val ms = entry.substringAfter(':', "").toLongOrNull()
            if (id != null && ms != null) frames[id] = ms
        }
    }

    /** The chosen frame (in milliseconds) of this video, or null for the normal thumbnail. */
    fun frameFor(context: Context, id: Long): Long? {
        ensureLoaded(context)
        return frames[id]
    }

    fun set(context: Context, id: Long, ms: Long) {
        ensureLoaded(context)
        frames[id] = ms.coerceAtLeast(0L)
        save(context)
    }

    /** Back to the normal thumbnail. */
    fun clear(context: Context, id: Long) {
        ensureLoaded(context)
        frames.remove(id)
        save(context)
    }

    private fun save(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putStringSet(KEY, frames.map { "${it.key}:${it.value}" }.toSet())
        }
    }
}
package com.astrix.gallerix.ui.components

import android.net.Uri
import android.os.CancellationSignal
import android.util.Size
import androidx.core.graphics.scale
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * A request for the small picture Android keeps for a photo or video. Android makes it once, stores it on the
 * phone and hands it back almost at once, even after Gallerix was closed. Making a thumbnail ourselves means
 * opening the whole photo (or finding a frame in the video) every time it scrolls into view.
 */
data class FastThumb(val uri: Uri, val size: Int)

/** Only pictures and videos from Android's own library can use it (not a trashed one, which has a flag in its address). */
internal fun fastThumbEligible(uri: Uri): Boolean =
    uri.scheme == "content" && uri.authority == "media" && uri.query == null

/** The name a finished thumbnail is remembered by in the memory cache. */
class FastThumbKeyer : Keyer<FastThumb> {
    override fun key(data: FastThumb, options: Options): String = "fast|${data.uri}|${data.size}"
}

class FastThumbFactory : Fetcher.Factory<FastThumb> {
    override fun create(data: FastThumb, options: Options, imageLoader: ImageLoader): Fetcher = FastThumbFetcher(data, options)
}

class FastThumbFetcher(private val data: FastThumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val signal = CancellationSignal()
        // Scrolled past before it finished: stop the work
        val watcher = currentCoroutineContext()[Job]?.invokeOnCompletion { cause -> if (cause != null) signal.cancel() }
        try {
            var bitmap = options.context.contentResolver.loadThumbnail(data.uri, Size(data.size, data.size), signal)
            // Android may hand back a bigger picture than asked for. Keep the memory cache small.
            val limit = (data.size * 3) / 2
            val longest = max(bitmap.width, bitmap.height)
            if (longest > limit) {
                val k = limit / longest.toFloat()
                val smaller = bitmap.scale(
                    (bitmap.width * k).toInt().coerceAtLeast(1),
                    (bitmap.height * k).toInt().coerceAtLeast(1)
                )
                if (smaller !== bitmap) {
                    bitmap.recycle()
                    bitmap = smaller
                }
            }
            ImageFetchResult(image = bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
        } finally {
            watcher?.dispose()
        }
    }
}
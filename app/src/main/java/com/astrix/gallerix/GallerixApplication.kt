package com.astrix.gallerix

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.astrix.gallerix.ui.components.FastThumbFactory
import com.astrix.gallerix.ui.components.FastThumbKeyer

class GallerixApplication : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                // Animated GIFs (they loop by default)
                add(AnimatedImageDecoder.Factory())
                // Thumbnails for videos
                add(VideoFrameDecoder.Factory())
                // Grid thumbnails come from the small pictures Android keeps on the phone (see FastThumbs.kt)
                add(FastThumbKeyer())
                add(FastThumbFactory())
            }
            // Keep up to 25% of the app's memory for recently shown thumbnails
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            // No fade-in: thumbnails appear immediately, which feels faster
            .crossfade(false)
            .build()

    override fun onCreate() {
        super.onCreate()
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads().detectDiskWrites().detectNetwork()
                    .penaltyLog()
                    .build()
            )
        }
    }
}
package com.astrix.gallerix

import android.app.Application
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder

class GallerixApplication : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                // Animated GIFs (they loop by default)
                if (Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory())
                else add(GifDecoder.Factory())
                // Thumbnails for videos
                add(VideoFrameDecoder.Factory())
            }
            // Keep up to 25% of the app's memory for recently shown thumbnails
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            // No fade-in: thumbnails appear immediately, which feels faster
            .crossfade(false)
            .build()
}
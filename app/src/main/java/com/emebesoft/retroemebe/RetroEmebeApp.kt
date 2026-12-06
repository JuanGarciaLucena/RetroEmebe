package com.emebesoft.retroemebe

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import dagger.hilt.android.HiltAndroidApp

/** Hilt creates the app's shared objects from here (see di/AppModule.kt). */
@HiltAndroidApp
class RetroEmebeApp : Application(), SingletonImageLoader.Factory {
    /**
     * Coil's loader for the whole app. Images are local files (covers on the USB or in the
     * scraper's cache), so no disk cache; a modest memory cache, as TV boxes are short of RAM.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.15).build() }
            .diskCache(null)
            .crossfade(true)
            .build()

    override fun onCreate() {
        super.onCreate()
        installCrashLog(this)
    }
}

package com.sift.gallery

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.sift.gallery.data.SettingsDataStore
import com.sift.gallery.database.SiftDatabase
import com.sift.gallery.media.DuplicateDetector
import com.sift.gallery.media.FilesDataSource
import com.sift.gallery.media.MediaDeleteController
import com.sift.gallery.media.MediaStoreDataSource
import com.sift.gallery.repository.SiftRepository
import okio.Path.Companion.toOkioPath

class SiftApplication : Application(), SingletonImageLoader.Factory {

    lateinit var repository: SiftRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = SiftDatabase.getInstance(this)
        val settings = SettingsDataStore(this)
        val mediaSource = MediaStoreDataSource(this)
        val filesSource = FilesDataSource(this)
        val deleteController = MediaDeleteController(this)
        val duplicateDetector = DuplicateDetector(this)
        repository = SiftRepository(
            context = this,
            dao = database.siftDao(),
            settingsDataStore = settings,
            mediaStoreDataSource = mediaSource,
            filesDataSource = filesSource,
            deleteController = deleteController,
            duplicateDetector = duplicateDetector
        )
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("sift_thumb_cache").toOkioPath())
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .crossfade(160)
            .build()
    }
}

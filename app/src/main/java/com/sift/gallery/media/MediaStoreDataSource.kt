package com.sift.gallery.media

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.sift.gallery.domain.model.MediaAlbum
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.MediaMetadataDetail
import com.sift.gallery.permissions.GalleryPermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

class MediaStoreDataSource(private val context: Context) {

    suspend fun loadAllMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val hasImages = GalleryPermissionHelper.hasImageAccess(context)
        val hasVideos = GalleryPermissionHelper.hasVideoAccess(context)
        if (!hasImages && !hasVideos) return@withContext emptyList()

        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri("external")

        val projection = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.MEDIA_TYPE)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.Video.VideoColumns.DURATION)
            add(MediaStore.Images.Media.BUCKET_ID)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            add(MediaStore.Images.Media.ORIENTATION)
        }.toTypedArray()

        val typeClauses = mutableListOf<String>()
        if (hasImages) typeClauses.add("${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}")
        if (hasVideos) typeClauses.add("${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}")

        val selectionParts = mutableListOf("(${typeClauses.joinToString(" OR ")})")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            selectionParts.add("${MediaStore.MediaColumns.IS_PENDING} = 0")
            selectionParts.add("${MediaStore.MediaColumns.IS_TRASHED} = 0")
        } else {
            selectionParts.add("${MediaStore.MediaColumns.IS_PENDING} = 0")
        }

        val selection = selectionParts.joinToString(" AND ")
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC, ${MediaStore.Files.FileColumns._ID} DESC"

        val items = ArrayList<MediaItem>(512)
        runCatching {
            resolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val typeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val takenCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val addedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val modifiedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val relativePathCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                val orientationCol = cursor.getColumnIndex(MediaStore.Images.Media.ORIENTATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val mediaType = cursor.getInt(typeCol)
                    val isVideo = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val contentUri = ContentUris.withAppendedId(
                        if (isVideo) {
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        } else {
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        },
                        id
                    )
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val rawPath = if (relativePathCol >= 0) cursor.getString(relativePathCol).orEmpty() else ""
                    val rawBucketName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol) else null
                    val bucketName = rawBucketName?.takeIf { it.isNotBlank() }
                        ?: rawPath.trim('/').substringAfterLast('/').ifBlank { "Internal Storage" }
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                        ?: if (isVideo) "video/*" else "image/*"
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null)
                        ?: if (isVideo) "Video $id" else "Photo $id"

                    items.add(
                        MediaItem(
                            id = id,
                            contentUri = contentUri.toString(),
                            displayName = name,
                            mimeType = mime,
                            isVideo = isVideo,
                            dateTakenMs = if (takenCol >= 0) cursor.getLong(takenCol) else 0L,
                            dateAddedSec = if (addedCol >= 0) cursor.getLong(addedCol) else 0L,
                            dateModifiedSec = if (modifiedCol >= 0) cursor.getLong(modifiedCol) else 0L,
                            sizeBytes = size,
                            width = if (widthCol >= 0) cursor.getInt(widthCol) else 0,
                            height = if (heightCol >= 0) cursor.getInt(heightCol) else 0,
                            durationMs = if (isVideo && durationCol >= 0) cursor.getLong(durationCol) else 0L,
                            bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else 0L,
                            bucketName = bucketName,
                            relativePath = rawPath,
                            orientation = if (!isVideo && orientationCol >= 0) cursor.getInt(orientationCol) else 0
                        )
                    )
                }
            }
        }
        items
    }

    fun buildAlbums(items: List<MediaItem>): List<MediaAlbum> {
        if (items.isEmpty()) return emptyList()
        return items.groupBy { it.bucketId }
            .map { (bucketId, group) ->
                val sorted = group.sortedByDescending { it.effectiveDateMs }
                val cover = sorted.first()
                MediaAlbum(
                    bucketId = bucketId,
                    name = cover.bucketName,
                    coverUri = cover.contentUri,
                    coverIsVideo = cover.isVideo,
                    totalCount = group.size,
                    photoCount = group.count { !it.isVideo },
                    videoCount = group.count { it.isVideo },
                    totalSizeBytes = group.sumOf { it.sizeBytes },
                    latestDateMs = cover.effectiveDateMs
                )
            }
            .sortedByDescending { it.totalCount }
    }

    suspend fun findExistingIds(ids: Set<Long>): Set<Long> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptySet()
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri("external")
        val existing = mutableSetOf<Long>()
        val idList = ids.toList()
        // Query in chunks to stay below SQLite bind-parameter limits.
        idList.chunked(400).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val selectionParts = mutableListOf("${MediaStore.Files.FileColumns._ID} IN ($placeholders)")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                selectionParts.add("${MediaStore.MediaColumns.IS_TRASHED} = 0")
            }
            val args = chunk.map { it.toString() }.toTypedArray()
            runCatching {
                resolver.query(
                    collection,
                    arrayOf(MediaStore.Files.FileColumns._ID),
                    selectionParts.joinToString(" AND "),
                    args,
                    null
                )?.use { cursor ->
                    val col = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                    while (cursor.moveToNext()) {
                        existing.add(cursor.getLong(col))
                    }
                }
            }
        }
        existing
    }

    suspend fun loadMetadataDetail(item: MediaItem): MediaMetadataDetail = withContext(Dispatchers.IO) {
        if (item.isVideo) {
            return@withContext MediaMetadataDetail(item = item)
        }
        runCatching {
            val uri = Uri.parse(item.contentUri)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
                val camera = when {
                    !model.isNullOrEmpty() && !make.isNullOrEmpty() && !model.startsWith(make, ignoreCase = true) ->
                        "$make $model"
                    !model.isNullOrEmpty() -> model
                    !make.isNullOrEmpty() -> make
                    else -> null
                }
                val aperture = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" }
                val exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.toDoubleOrNull()?.let { sec ->
                    if (sec >= 1.0) "${"%.1f".format(sec)} s"
                    else if (sec > 0.0) "1/${(1.0 / sec).toInt().coerceAtLeast(1)} s"
                    else null
                }
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { "ISO $it" }
                val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
                    .takeIf { it > 0.0 }
                    ?.let { "${"%.1f".format(it)} mm" }
                val hasLocation = exif.latLong != null
                MediaMetadataDetail(
                    item = item,
                    cameraModel = camera,
                    aperture = aperture,
                    shutterSpeed = exposure,
                    iso = iso,
                    focalLength = focal,
                    hasLocationTag = hasLocation
                )
            }
        }.getOrNull() ?: MediaMetadataDetail(item = item)
    }

    fun observeMediaChanges(): Flow<Unit> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val resolver = context.contentResolver
        resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        awaitClose {
            resolver.unregisterContentObserver(observer)
        }
    }
}

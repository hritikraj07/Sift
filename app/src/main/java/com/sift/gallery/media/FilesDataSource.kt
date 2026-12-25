package com.sift.gallery.media

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.FileCategory
import com.sift.gallery.domain.model.FileSource
import com.sift.gallery.domain.model.SafFolder
import com.sift.gallery.domain.model.StorageOverview
import com.sift.gallery.permissions.GalleryPermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class SafDeleteBatchResult(
    val deletedUris: Set<String>,
    val failedNames: List<String>
)

sealed class SafGrantResult {
    data class Granted(val folder: SafFolder, val alreadyConnected: Boolean) : SafGrantResult()
    data class Failed(val message: String) : SafGrantResult()
}

class FilesDataSource(private val context: Context) {

    fun getStorageOverview(): StorageOverview {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            StorageOverview(
                totalBytes = stat.totalBytes,
                availableBytes = stat.availableBytes
            )
        }.getOrDefault(StorageOverview())
    }

    fun hasPersistedTreeAccess(treeUri: String): Boolean {
        val target = runCatching { treeUri.toUri() }.getOrNull() ?: return false
        val hasPerm = context.contentResolver.persistedUriPermissions.any {
            it.uri == target && it.isReadPermission
        }
        if (!hasPerm) return false
        return runCatching {
            val rootDocId = DocumentsContract.getTreeDocumentId(target)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(target, rootDocId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { cursor -> cursor.moveToFirst() } == true
        }.getOrDefault(false)
    }

    fun takeTreePermission(treeUri: Uri, existingUris: Set<String> = emptySet()): SafGrantResult {
        val uriStr = treeUri.toString()
        val alreadyConnected = uriStr in existingUris && hasPersistedTreeAccess(uriStr)
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            } catch (_: SecurityException) {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val doc = DocumentFile.fromTreeUri(context, treeUri)
            val title = doc?.name?.takeIf { it.isNotBlank() }
                ?: DocumentsContract.getTreeDocumentId(treeUri).substringAfterLast(':').substringAfterLast('/')
                    .ifBlank { "Selected Folder" }
            SafGrantResult.Granted(
                folder = SafFolder(
                    treeUri = uriStr,
                    displayName = title,
                    addedAtMs = System.currentTimeMillis(),
                    isAccessible = true
                ),
                alreadyConnected = alreadyConnected
            )
        }.getOrElse {
            SafGrantResult.Failed(
                "Android restricts access to certain protected folders such as the storage root or Android/data. Try choosing a subfolder inside Documents, Pictures, Music, or Download."
            )
        }
    }

    fun releaseTreePermission(treeUri: String) {
        runCatching {
            val uri = treeUri.toUri()
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        }
    }

    suspend fun loadAllAccessibleFiles(
        safFolders: List<SafFolder>,
        keptKeys: Set<String>
    ): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        val collected = ArrayList<DeviceFileItem>(256)
        val seenKeys = HashSet<String>()

        // 1. Accessible SAF document trees granted by the user.
        // Deduplicate overlapping parent/child trees via canonical document keys.
        for (folder in safFolders) {
            if (!folder.isAccessible || !hasPersistedTreeAccess(folder.treeUri)) continue
            val treeUri = runCatching { folder.treeUri.toUri() }.getOrNull() ?: continue
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: continue
            collectSafTreeFiles(
                treeUri = treeUri,
                documentId = rootDocId,
                folderLabel = folder.displayName,
                relativePath = folder.displayName,
                depth = 0,
                maxDepth = 4,
                keptKeys = keptKeys,
                out = collected,
                seenKeys = seenKeys
            )
        }

        // 2. MediaStore Audio (accessible via READ_MEDIA_AUDIO on API 33+ or READ_EXTERNAL_STORAGE).
        if (GalleryPermissionHelper.hasAudioAccess(context)) {
            loadMediaStoreAudio(keptKeys, collected, seenKeys)
        }

        // 3. MediaStore Files/Downloads (returns non-media files owned/visible on scoped storage or all on API <= 32).
        loadMediaStoreNonMediaFiles(keptKeys, collected, seenKeys)

        collected
    }

    suspend fun listSafDirectory(
        treeUriString: String,
        parentDocumentId: String?,
        folderLabel: String,
        keptKeys: Set<String>
    ): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        val treeUri = runCatching { treeUriString.toUri() }.getOrNull() ?: return@withContext emptyList()
        if (!hasPersistedTreeAccess(treeUriString)) return@withContext emptyList()
        val docId = parentDocumentId ?: runCatching {
            DocumentsContract.getTreeDocumentId(treeUri)
        }.getOrNull() ?: return@withContext emptyList()

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )

        val entries = mutableListOf<DeviceFileItem>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

                while (cursor.moveToNext()) {
                    val childId = cursor.getString(idCol) ?: continue
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: "Unnamed"
                    if (name.startsWith(".")) continue
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null) ?: "application/octet-stream"
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val size = if (!isDir && sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val lastMod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val flags = if (flagsCol >= 0) cursor.getInt(flagsCol) else 0
                    val canDel = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val itemKey = "saf:$childUri"

                    entries.add(
                        DeviceFileItem(
                            id = if (isDir) "dir:$childId" else itemKey,
                            mediaStoreId = null,
                            uri = childUri,
                            treeUri = treeUriString,
                            name = name,
                            mimeType = mime,
                            extension = ext,
                            sizeBytes = size,
                            lastModifiedMs = lastMod,
                            folderName = folderLabel,
                            relativePath = childId,
                            category = if (isDir) FileCategory.OTHER else classifyCategory(name, mime, folderLabel, folderLabel),
                            source = FileSource.SAF,
                            isDirectory = isDir,
                            canDelete = canDel,
                            isKept = itemKey in keptKeys
                        )
                    )
                }
            }
        }
        entries.sortedWith(compareBy<DeviceFileItem> { !it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    private fun collectSafTreeFiles(
        treeUri: Uri,
        documentId: String,
        folderLabel: String,
        relativePath: String,
        depth: Int,
        maxDepth: Int,
        keptKeys: Set<String>,
        out: MutableList<DeviceFileItem>,
        seenKeys: MutableSet<String>
    ) {
        if (depth > maxDepth || out.size >= 4000) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )

        val subdirs = mutableListOf<Pair<String, String>>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

                while (cursor.moveToNext() && out.size < 4000) {
                    val childId = cursor.getString(idCol) ?: continue
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: continue
                    if (name.startsWith(".")) continue
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null) ?: "application/octet-stream"
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        subdirs.add(childId to name)
                        continue
                    }
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val lastMod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val flags = if (flagsCol >= 0) cursor.getInt(flagsCol) else 0
                    val canDel = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                    val key = "saf:$docUri"
                    val canonicalKey = "safdoc:${treeUri.authority.orEmpty()}:$childId"
                    if (!seenKeys.add(canonicalKey)) continue
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val resolvedMime = if (mime == "application/octet-stream" && ext.isNotEmpty()) {
                        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: mime
                    } else {
                        mime
                    }
                    out.add(
                        DeviceFileItem(
                            id = key,
                            mediaStoreId = null,
                            uri = docUri,
                            treeUri = treeUri.toString(),
                            name = name,
                            mimeType = resolvedMime,
                            extension = ext,
                            sizeBytes = size,
                            lastModifiedMs = lastMod,
                            folderName = folderLabel,
                            relativePath = relativePath,
                            category = classifyCategory(name, resolvedMime, relativePath, folderLabel),
                            source = FileSource.SAF,
                            isDirectory = false,
                            canDelete = canDel,
                            isKept = key in keptKeys
                        )
                    )
                }
            }
        }
        for ((subId, subName) in subdirs) {
            if (out.size >= 4000) break
            collectSafTreeFiles(
                treeUri = treeUri,
                documentId = subId,
                folderLabel = subName,
                relativePath = "$relativePath/$subName",
                depth = depth + 1,
                maxDepth = maxDepth,
                keptKeys = keptKeys,
                out = out,
                seenKeys = seenKeys
            )
        }
    }

    private fun loadMediaStoreAudio(
        keptKeys: Set<String>,
        out: MutableList<DeviceFileItem>,
        seenKeys: MutableSet<String>
    ) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val selection = buildList {
            add("${MediaStore.MediaColumns.IS_PENDING} = 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add("${MediaStore.MediaColumns.IS_TRASHED} = 0")
            }
        }.joinToString(" AND ")

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val relCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: "Audio $id"
                    val uri = ContentUris.withAppendedId(collection, id).toString()
                    val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    val folder = rel.trim('/').substringAfterLast('/').ifBlank { "Music" }
                    val dedupSig = "sig:${name.lowercase(Locale.ROOT)}:${if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L}"
                    val key = "ms:$id"
                    if (!seenKeys.add(key) || !seenKeys.add(dedupSig)) continue
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val modMs = (if (modCol >= 0) cursor.getLong(modCol) else 0L) * 1000L
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null) ?: "audio/*"
                    out.add(
                        DeviceFileItem(
                            id = key,
                            mediaStoreId = id,
                            uri = uri,
                            treeUri = null,
                            name = name,
                            mimeType = mime,
                            extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT),
                            sizeBytes = size,
                            lastModifiedMs = modMs,
                            folderName = folder,
                            relativePath = rel,
                            category = FileCategory.AUDIO,
                            source = FileSource.MEDIASTORE,
                            isDirectory = false,
                            canDelete = true,
                            isKept = key in keptKeys
                        )
                    )
                }
            }
        }
    }

    private fun loadMediaStoreNonMediaFiles(
        keptKeys: Set<String>,
        out: MutableList<DeviceFileItem>,
        seenKeys: MutableSet<String>
    ) {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val selection = buildList {
            add("${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_NONE}")
            add("${MediaStore.MediaColumns.SIZE} > 0")
            add("${MediaStore.MediaColumns.IS_PENDING} = 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add("${MediaStore.MediaColumns.IS_TRASHED} = 0")
            }
        }.joinToString(" AND ")

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val relCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: continue
                    if (name.startsWith(".")) continue
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                        ?: "application/octet-stream"
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    val folder = rel.trim('/').substringAfterLast('/').ifBlank { "Shared Storage" }
                    val dedupSig = "sig:${name.lowercase(Locale.ROOT)}:$size"
                    val key = "ms:$id"
                    if (!seenKeys.add(key) || !seenKeys.add(dedupSig)) continue

                    val uri = ContentUris.withAppendedId(collection, id).toString()
                    val modMs = (if (modCol >= 0) cursor.getLong(modCol) else 0L) * 1000L
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    out.add(
                        DeviceFileItem(
                            id = key,
                            mediaStoreId = id,
                            uri = uri,
                            treeUri = null,
                            name = name,
                            mimeType = mime,
                            extension = ext,
                            sizeBytes = size,
                            lastModifiedMs = modMs,
                            folderName = folder,
                            relativePath = rel,
                            category = classifyCategory(name, mime, rel, folder),
                            source = FileSource.MEDIASTORE,
                            isDirectory = false,
                            canDelete = true,
                            isKept = key in keptKeys
                        )
                    )
                }
            }
        }
    }

    suspend fun deleteSafFiles(items: List<DeviceFileItem>): SafDeleteBatchResult = withContext(Dispatchers.IO) {
        val deleted = mutableSetOf<String>()
        val failed = mutableListOf<String>()
        for (item in items) {
            if (!item.canDelete) {
                failed.add(item.name)
                continue
            }
            val ok = runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, item.uri.toUri())
            }.getOrDefault(false)
            if (ok) {
                deleted.add(item.uri)
            } else {
                failed.add(item.name)
            }
        }
        SafDeleteBatchResult(deletedUris = deleted, failedNames = failed)
    }

    companion object {
        private val DOC_EXTENSIONS = setOf(
            "doc", "docx", "txt", "rtf", "odt", "ods", "odp", "xls", "xlsx",
            "ppt", "pptx", "csv", "md", "epub", "pages", "numbers", "key"
        )
        private val AUDIO_EXTENSIONS = setOf(
            "mp3", "m4a", "wav", "flac", "ogg", "opus", "aac", "wma", "amr"
        )
        private val ARCHIVE_EXTENSIONS = setOf(
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz"
        )

        fun matchesCategory(item: DeviceFileItem, category: FileCategory): Boolean {
            if (category == FileCategory.ALL) return true
            if (category == FileCategory.DOWNLOADS) {
                val inDownloads = item.relativePath.contains("download", ignoreCase = true) ||
                    item.folderName.equals("Download", ignoreCase = true) ||
                    item.folderName.equals("Downloads", ignoreCase = true)
                return item.category == FileCategory.DOWNLOADS || inDownloads
            }
            return item.category == category
        }

        fun classifyCategory(
            name: String,
            mimeType: String,
            relativePath: String,
            folderName: String
        ): FileCategory {
            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mime = mimeType.lowercase(Locale.ROOT)
            return when {
                mime == "application/pdf" || ext == "pdf" -> FileCategory.PDFS
                mime.startsWith("audio/") || ext in AUDIO_EXTENSIONS -> FileCategory.AUDIO
                ext in ARCHIVE_EXTENSIONS ||
                    mime.contains("zip") ||
                    mime.contains("compressed") ||
                    mime.contains("tar") ||
                    mime.contains("rar") -> FileCategory.ARCHIVES
                ext in DOC_EXTENSIONS ||
                    mime.startsWith("text/") ||
                    mime.contains("word") ||
                    mime.contains("document") ||
                    mime.contains("spreadsheet") ||
                    mime.contains("presentation") -> FileCategory.DOCUMENTS
                relativePath.contains("download", ignoreCase = true) ||
                    folderName.equals("Download", ignoreCase = true) ||
                    folderName.equals("Downloads", ignoreCase = true) -> FileCategory.DOWNLOADS
                else -> FileCategory.OTHER
            }
        }
    }
}

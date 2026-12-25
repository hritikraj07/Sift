package com.sift.gallery.domain.model

data class MediaItem(
    val id: Long,
    val contentUri: String,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val dateTakenMs: Long,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String,
    val orientation: Int
) {
    val effectiveDateMs: Long
        get() = if (dateTakenMs > 0L) dateTakenMs else dateAddedSec * 1000L
}

data class MediaMetadataDetail(
    val item: MediaItem,
    val cameraModel: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val iso: String? = null,
    val focalLength: String? = null,
    val hasLocationTag: Boolean = false
)

data class MediaAlbum(
    val bucketId: Long,
    val name: String,
    val coverUri: String,
    val coverIsVideo: Boolean,
    val totalCount: Int,
    val photoCount: Int,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val latestDateMs: Long
)

sealed class SortScope(
    val key: String,
    val label: String,
    val bucketId: Long? = null
) {
    val isFileScope: Boolean get() = key.startsWith("files:")

    data object All : SortScope(key = "all", label = "All Media")
    data object Recents : SortScope(key = "recents", label = "Recents")
    data object Videos : SortScope(key = "videos", label = "Videos")
    data object Photos : SortScope(key = "photos", label = "Photos")
    data class Album(val id: Long, val albumName: String) :
        SortScope(key = "album:$id", label = albumName, bucketId = id)

    data object FilesAll : SortScope(key = "files:all", label = "All Files")
    data class FilesCategory(val category: FileCategory) :
        SortScope(key = "files:cat:${category.name}", label = category.label)
    data class FilesFolder(val treeUri: String, val folderName: String) :
        SortScope(key = "files:dir:$treeUri", label = folderName)

    companion object {
        fun fromKey(key: String, fallbackLabel: String = "All Media"): SortScope = when {
            key == "all" -> All
            key == "recents" -> Recents
            key == "videos" -> Videos
            key == "photos" -> Photos
            key == "files:all" -> FilesAll
            key.startsWith("files:cat:") -> {
                val raw = key.removePrefix("files:cat:")
                val cat = FileCategory.entries.firstOrNull { it.name == raw } ?: FileCategory.ALL
                if (cat == FileCategory.ALL) FilesAll else FilesCategory(cat)
            }
            key.startsWith("files:dir:") -> {
                val uri = key.removePrefix("files:dir:")
                FilesFolder(treeUri = uri, folderName = fallbackLabel.ifBlank { "Folder" })
            }
            key.startsWith("album:") -> {
                val id = key.removePrefix("album:").toLongOrNull()
                if (id != null) Album(id, fallbackLabel) else All
            }
            else -> Recents
        }
    }
}

enum class SortDecision {
    KEEP,
    DELETE
}

enum class PermissionAccessState {
    NOT_REQUESTED,
    FULL,
    PARTIAL,
    DENIED
}

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class SortOrder(val label: String) {
    NEWEST_FIRST("Newest first"),
    OLDEST_FIRST("Oldest first")
}

enum class MediaFilterMode(val label: String) {
    BOTH("Photos and videos"),
    PHOTOS_ONLY("Photos only"),
    VIDEOS_ONLY("Videos only")
}

enum class UndoDuration(val label: String, val timeoutMs: Long) {
    SHORT("4 seconds", 4_000L),
    NORMAL("6 seconds", 6_000L),
    LONG("10 seconds", 10_000L),
    MANUAL("Stay until dismissed", Long.MAX_VALUE)
}

enum class DuplicateSensitivity(
    val label: String,
    val pHashMaxDistance: Int,
    val dHashMaxDistance: Int,
    val colorMaxDistance: Int
) {
    STRICT("Strict", pHashMaxDistance = 5, dHashMaxDistance = 8, colorMaxDistance = 28),
    BALANCED("Balanced", pHashMaxDistance = 8, dHashMaxDistance = 12, colorMaxDistance = 42),
    BROAD("Broad", pHashMaxDistance = 11, dHashMaxDistance = 15, colorMaxDistance = 54)
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val sortOrder: SortOrder = SortOrder.NEWEST_FIRST,
    val mediaFilterMode: MediaFilterMode = MediaFilterMode.BOTH,
    val rememberLastPosition: Boolean = true,
    val includeScreenshots: Boolean = true,
    val includeDownloads: Boolean = true,
    val includeVideos: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = false,
    val reduceAnimations: Boolean = false,
    val undoDuration: UndoDuration = UndoDuration.NORMAL,
    val scanSimilarDuplicates: Boolean = true,
    val duplicateSensitivity: DuplicateSensitivity = DuplicateSensitivity.BALANCED,
    val permissionRequestedOnce: Boolean = false,
    val audioPermissionRequestedOnce: Boolean = false,
    val lastActiveScopeKey: String = "recents",
    val lastActiveScopeLabel: String = "Recents"
)

data class PendingDeleteItem(
    val mediaId: Long,
    val contentUri: String,
    val displayName: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val durationMs: Long,
    val bucketName: String,
    val decidedAtMs: Long
)

data class SessionSummary(
    val scopeKey: String,
    val scopeLabel: String,
    val bucketId: Long?,
    val lastMediaId: Long?,
    val currentIndex: Int,
    val reviewedCount: Int,
    val totalCount: Int,
    val updatedAtMs: Long,
    val isCompleted: Boolean
)

enum class DuplicateKind {
    EXACT,
    SIMILAR
}

data class DuplicateGroup(
    val key: String,
    val kind: DuplicateKind,
    val items: List<MediaItem>,
    val recommendedKeepId: Long,
    val recommendationReason: String,
    val totalSizeBytes: Long,
    val reclaimableBytes: Long,
    val matchReason: String
)

data class DuplicateScanProgress(
    val fraction: Float = 0f,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val groupsFound: Int = 0,
    val statusText: String = ""
)

data class MonthlyActivitySummary(
    val yearMonth: String,
    val reviewedCount: Int,
    val keptCount: Int,
    val markedDeleteCount: Int,
    val bytesMarkedDelete: Long
)

data class ActivityStats(
    val photosReviewed: Int = 0,
    val videosReviewed: Int = 0,
    val itemsKept: Int = 0,
    val itemsMarkedDelete: Int = 0,
    val itemsConfirmedDeleted: Int = 0,
    val sessionsCompleted: Int = 0,
    val pendingDeleteBytes: Long = 0L,
    val confirmedDeletedBytes: Long = 0L,
    val totalGalleryCount: Int = 0,
    val monthlyRecap: List<MonthlyActivitySummary> = emptyList(),
    val sessions: List<SessionSummary> = emptyList()
) {
    val totalReviewed: Int get() = photosReviewed + videosReviewed
}

sealed interface DeleteOutcome {
    data class Success(val removedIds: Set<Long>, val movedToTrash: Boolean) : DeleteOutcome
    data object Cancelled : DeleteOutcome
    data class Error(val message: String) : DeleteOutcome
}

enum class FileCategory(val label: String) {
    ALL("All"),
    DOCUMENTS("Documents"),
    PDFS("PDFs"),
    DOWNLOADS("Downloads"),
    AUDIO("Audio"),
    ARCHIVES("Archives"),
    OTHER("Other files")
}

enum class FileSortBy(val label: String) {
    DATE("Date"),
    NAME("Name"),
    SIZE("Size")
}

enum class FileViewMode {
    LIST,
    GRID
}

enum class FileSource {
    MEDIASTORE,
    SAF,
    FILESYSTEM
}

data class DeviceFileItem(
    val id: String,
    val mediaStoreId: Long?,
    val uri: String,
    val treeUri: String?,
    val name: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val folderName: String,
    val relativePath: String,
    val category: FileCategory,
    val source: FileSource,
    val isDirectory: Boolean = false,
    val canDelete: Boolean = true,
    val isKept: Boolean = false
)

data class PendingFileDeleteItem(
    val fileKey: String,
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val folderName: String,
    val source: FileSource,
    val mediaStoreId: Long? = null,
    val treeUri: String? = null,
    val decidedAtMs: Long = 0L
) {
    fun toDeviceFileItem(): DeviceFileItem = DeviceFileItem(
        id = fileKey,
        mediaStoreId = mediaStoreId,
        uri = uri,
        treeUri = treeUri,
        name = displayName,
        mimeType = mimeType,
        extension = extension,
        sizeBytes = sizeBytes,
        lastModifiedMs = decidedAtMs,
        folderName = folderName,
        relativePath = folderName,
        category = FileCategory.OTHER,
        source = source
    )
}

data class SafFolder(
    val treeUri: String,
    val displayName: String,
    val addedAtMs: Long,
    val isAccessible: Boolean = true
)

data class SafFolderNavigationNode(
    val documentId: String,
    val uri: String,
    val title: String
)

data class StorageOverview(
    val totalBytes: Long = 0L,
    val availableBytes: Long = 0L
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
}

enum class SwipeItemKind {
    IMAGE,
    VIDEO,
    PDF,
    TEXT,
    AUDIO,
    ARCHIVE,
    OTHER
}

data class SwipeItem(
    val id: String,
    val displayName: String,
    val contentUri: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val dateMs: Long,
    val folderName: String,
    val kind: SwipeItemKind,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val mediaItem: MediaItem? = null,
    val fileItem: DeviceFileItem? = null
) {
    val isFileMode: Boolean get() = fileItem != null
    val isVideo: Boolean get() = kind == SwipeItemKind.VIDEO
    val isImage: Boolean get() = kind == SwipeItemKind.IMAGE
}

private val TEXT_PREVIEW_EXTENSIONS = setOf(
    "txt", "md", "csv", "tsv", "json", "xml", "log", "ini", "cfg", "conf",
    "yaml", "yml", "kt", "kts", "java", "py", "js", "ts", "html", "htm", "css",
    "sql", "sh", "gradle", "properties", "rtf", "docx", "doc", "odt",
    "toml", "cpp", "c", "h", "cs", "go", "rs", "rb", "php", "swift", "dart"
)

private val ARCHIVE_PREVIEW_EXTENSIONS = setOf(
    "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz"
)

private val DOCUMENT_MIME_TYPES = setOf(
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/msword",
    "application/vnd.oasis.opendocument.text",
    "application/rtf",
    "text/rtf",
    "application/json",
    "application/xml"
)

fun MediaItem.toSwipeItem(): SwipeItem {
    val ext = displayName.substringAfterLast('.', "").lowercase()
    return SwipeItem(
        id = "media:$id",
        displayName = displayName,
        contentUri = contentUri,
        mimeType = mimeType,
        extension = ext,
        sizeBytes = if (sizeBytes > 0L) sizeBytes else -1L,
        dateMs = effectiveDateMs,
        folderName = bucketName,
        kind = if (isVideo) SwipeItemKind.VIDEO else SwipeItemKind.IMAGE,
        width = width,
        height = height,
        durationMs = durationMs,
        mediaItem = this,
        fileItem = null
    )
}

fun DeviceFileItem.toSwipeItem(): SwipeItem {
    val ext = extension.lowercase()
    val mime = mimeType.lowercase()
    val kind = when {
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp") ->
            SwipeItemKind.IMAGE
        mime.startsWith("video/") || ext in setOf("mp4", "mov", "mkv", "webm", "avi", "3gp", "m4v") ->
            SwipeItemKind.VIDEO
        mime == "application/pdf" || ext == "pdf" ->
            SwipeItemKind.PDF
        mime.startsWith("audio/") || category == FileCategory.AUDIO ->
            SwipeItemKind.AUDIO
        ext in ARCHIVE_PREVIEW_EXTENSIONS || category == FileCategory.ARCHIVES ||
            mime.contains("zip") && ext != "docx" && ext != "odt" ||
            mime.contains("compressed") || mime.contains("tar") || mime.contains("rar") ->
            SwipeItemKind.ARCHIVE
        ext in TEXT_PREVIEW_EXTENSIONS || mime.startsWith("text/") || mime in DOCUMENT_MIME_TYPES ->
            SwipeItemKind.TEXT
        else -> SwipeItemKind.OTHER
    }
    return SwipeItem(
        id = "file:$id",
        displayName = name,
        contentUri = uri,
        mimeType = mimeType,
        extension = ext,
        sizeBytes = if (sizeBytes > 0L) sizeBytes else -1L,
        dateMs = lastModifiedMs,
        folderName = folderName,
        kind = kind,
        mediaItem = null,
        fileItem = this
    )
}

package com.sift.gallery.repository

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.sift.gallery.data.SettingsDataStore
import com.sift.gallery.database.ActionLogEntity
import com.sift.gallery.database.KeptFileEntity
import com.sift.gallery.database.MediaDecisionEntity
import com.sift.gallery.database.PendingFileDeleteEntity
import com.sift.gallery.database.SafFolderEntity
import com.sift.gallery.database.SiftDao
import com.sift.gallery.database.SortingSessionEntity
import com.sift.gallery.domain.model.ActivityStats
import com.sift.gallery.domain.model.DeleteOutcome
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.DuplicateGroup
import com.sift.gallery.domain.model.DuplicateScanProgress
import com.sift.gallery.domain.model.DuplicateSensitivity
import com.sift.gallery.domain.model.FileSource
import com.sift.gallery.domain.model.MediaAlbum
import com.sift.gallery.domain.model.MediaFilterMode
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.MediaMetadataDetail
import com.sift.gallery.domain.model.MonthlyActivitySummary
import com.sift.gallery.domain.model.PendingDeleteItem
import com.sift.gallery.domain.model.PendingFileDeleteItem
import com.sift.gallery.domain.model.PermissionAccessState
import com.sift.gallery.domain.model.SafFolder
import com.sift.gallery.domain.model.SessionSummary
import com.sift.gallery.domain.model.SortDecision
import com.sift.gallery.domain.model.SortOrder
import com.sift.gallery.domain.model.SortScope
import com.sift.gallery.domain.model.StorageOverview
import com.sift.gallery.domain.model.ThemeMode
import com.sift.gallery.domain.model.UndoDuration
import com.sift.gallery.domain.model.UserPreferences
import com.sift.gallery.media.DeleteRequestPlan
import com.sift.gallery.media.DuplicateDetector
import com.sift.gallery.media.FilesDataSource
import com.sift.gallery.media.MediaDeleteController
import com.sift.gallery.media.MediaStoreDataSource
import com.sift.gallery.media.SafDeleteBatchResult
import com.sift.gallery.media.SafGrantResult
import com.sift.gallery.permissions.GalleryPermissionHelper
import com.sift.gallery.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SiftRepository(
    private val context: Context,
    private val dao: SiftDao,
    private val settingsDataStore: SettingsDataStore,
    private val mediaStoreDataSource: MediaStoreDataSource,
    private val filesDataSource: FilesDataSource,
    private val deleteController: MediaDeleteController,
    private val duplicateDetector: DuplicateDetector
) {
    private val _mediaItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val mediaItems: StateFlow<List<MediaItem>> = _mediaItems.asStateFlow()

    private val _albums = MutableStateFlow<List<MediaAlbum>>(emptyList())
    val albums: StateFlow<List<MediaAlbum>> = _albums.asStateFlow()

    private val _isLoadingMedia = MutableStateFlow(false)
    val isLoadingMedia: StateFlow<Boolean> = _isLoadingMedia.asStateFlow()

    private val _mediaError = MutableStateFlow<String?>(null)
    val mediaError: StateFlow<String?> = _mediaError.asStateFlow()

    private val _deviceFiles = MutableStateFlow<List<DeviceFileItem>>(emptyList())
    val deviceFiles: StateFlow<List<DeviceFileItem>> = _deviceFiles.asStateFlow()

    private val _isLoadingFiles = MutableStateFlow(false)
    val isLoadingFiles: StateFlow<Boolean> = _isLoadingFiles.asStateFlow()

    private val _filesError = MutableStateFlow<String?>(null)
    val filesError: StateFlow<String?> = _filesError.asStateFlow()

    val preferencesFlow: Flow<UserPreferences> = settingsDataStore.preferencesFlow
    val supportsTrash: Boolean get() = deleteController.supportsTrash
    val cachedHashCountFlow: Flow<Int> = dao.observeCachedHashCount()

    val safFoldersFlow: Flow<List<SafFolder>> = dao.observeSafFolders().map { rows ->
        rows.map {
            SafFolder(
                treeUri = it.treeUri,
                displayName = it.displayName,
                addedAtMs = it.addedAtMs,
                isAccessible = filesDataSource.hasPersistedTreeAccess(it.treeUri)
            )
        }
    }

    val keptFileKeysFlow: Flow<Set<String>> = dao.observeKeptFileKeys().map { it.toSet() }

    val pendingFileDeletionsFlow: Flow<List<PendingFileDeleteItem>> =
        dao.observePendingFileDeletions().map { list ->
            list.map {
                PendingFileDeleteItem(
                    fileKey = it.fileKey,
                    uri = it.uri,
                    displayName = it.displayName,
                    mimeType = it.mimeType,
                    extension = it.extension,
                    sizeBytes = it.sizeBytes,
                    folderName = it.folderName,
                    source = runCatching { FileSource.valueOf(it.source) }.getOrDefault(FileSource.MEDIASTORE),
                    mediaStoreId = it.mediaStoreId,
                    treeUri = it.treeUri,
                    decidedAtMs = it.decidedAtMs
                )
            }
        }

    val pendingDeletionsFlow: Flow<List<PendingDeleteItem>> = dao.observePendingDeletions().map { list ->
        list.map {
            PendingDeleteItem(
                mediaId = it.mediaId,
                contentUri = it.contentUri,
                displayName = it.displayName,
                isVideo = it.isVideo,
                sizeBytes = it.sizeBytes,
                durationMs = it.durationMs,
                bucketName = it.bucketName,
                decidedAtMs = it.decidedAtMs
            )
        }
    }

    val sessionsFlow: Flow<List<SessionSummary>> = dao.observeSessions().map { rows ->
        rows.map { it.toDomain() }
    }

    val activityStatsFlow: Flow<ActivityStats> = combine(
        combine(
            dao.observePhotosReviewed(),
            dao.observeVideosReviewed(),
            dao.observeKeptCount(),
            dao.observeMarkedDeleteCount(),
            dao.observeConfirmedDeletedCount()
        ) { photos, videos, kept, markedDel, confirmedDel ->
            arrayOf(photos, videos, kept, markedDel, confirmedDel)
        },
        combine(
            dao.observeCompletedSessionsCount(),
            dao.observePendingDeleteBytes(),
            dao.observeConfirmedDeletedBytes(),
            dao.observeMonthlySummary()
        ) { completed, pendingBytes, confirmedBytes, monthly ->
            ActivityTail(completed, pendingBytes, confirmedBytes, monthly)
        },
        sessionsFlow,
        mediaItems
    ) { counts, tail, sessions, items ->
        val monthly = tail.monthly.map {
            MonthlyActivitySummary(
                yearMonth = it.yearMonth,
                reviewedCount = it.reviewedCount,
                keptCount = it.keptCount,
                markedDeleteCount = it.markedDeleteCount,
                bytesMarkedDelete = it.bytesMarkedDelete
            )
        }
        ActivityStats(
            photosReviewed = counts[0],
            videosReviewed = counts[1],
            itemsKept = counts[2],
            itemsMarkedDelete = counts[3],
            itemsConfirmedDeleted = counts[4],
            sessionsCompleted = tail.completed,
            pendingDeleteBytes = tail.pendingBytes,
            confirmedDeletedBytes = tail.confirmedBytes,
            totalGalleryCount = items.size,
            monthlyRecap = monthly,
            sessions = sessions
        )
    }

    fun observeMediaChanges(): Flow<Unit> = mediaStoreDataSource.observeMediaChanges()

    fun checkPermissionState(requestedOnce: Boolean): PermissionAccessState =
        GalleryPermissionHelper.checkAccessState(context, requestedOnce)

    fun checkAudioPermissionState(requestedOnce: Boolean): PermissionAccessState =
        GalleryPermissionHelper.checkAudioAccessState(context, requestedOnce)

    fun getStorageOverview(): StorageOverview = filesDataSource.getStorageOverview()

    suspend fun refreshMediaIndex() = withContext(Dispatchers.IO) {
        if (!GalleryPermissionHelper.hasAnyMediaAccess(context)) {
            _mediaItems.value = emptyList()
            _albums.value = emptyList()
            _mediaError.value = null
            return@withContext
        }
        _isLoadingMedia.value = true
        _mediaError.value = null
        runCatching {
            val loaded = mediaStoreDataSource.loadAllMedia()
            _mediaItems.value = loaded
            _albums.value = mediaStoreDataSource.buildAlbums(loaded)
            pruneMissingPendingDeletions(loaded)
        }.onFailure { err ->
            _mediaError.value = err.localizedMessage ?: "Could not load media from your gallery."
        }
        _isLoadingMedia.value = false
    }

    suspend fun refreshFilesIndex() = withContext(Dispatchers.IO) {
        _isLoadingFiles.value = true
        _filesError.value = null
        runCatching {
            val folders = dao.getSafFoldersOnce().map {
                SafFolder(
                    treeUri = it.treeUri,
                    displayName = it.displayName,
                    addedAtMs = it.addedAtMs,
                    isAccessible = filesDataSource.hasPersistedTreeAccess(it.treeUri)
                )
            }
            val validFolders = folders.filter { it.isAccessible }
            val keptKeys = dao.observeKeptFileKeys().first().toSet()
            _deviceFiles.value = filesDataSource.loadAllAccessibleFiles(validFolders, keptKeys)
        }.onFailure { err ->
            _filesError.value = err.localizedMessage ?: "Could not read accessible files."
        }
        _isLoadingFiles.value = false
    }

    suspend fun addSafFolder(treeUri: Uri): SafGrantResult = withContext(Dispatchers.IO) {
        val existing = dao.getSafFoldersOnce().mapTo(HashSet()) { it.treeUri }
        val result = filesDataSource.takeTreePermission(treeUri, existing)
        if (result is SafGrantResult.Granted) {
            dao.upsertSafFolder(
                SafFolderEntity(
                    treeUri = result.folder.treeUri,
                    displayName = result.folder.displayName,
                    addedAtMs = result.folder.addedAtMs
                )
            )
            refreshFilesIndex()
        }
        result
    }

    suspend fun removeSafFolder(treeUri: String) = withContext(Dispatchers.IO) {
        filesDataSource.releaseTreePermission(treeUri)
        dao.deleteSafFolder(treeUri)
        refreshFilesIndex()
    }

    suspend fun listSafDirectory(
        treeUri: String,
        parentDocumentId: String?,
        folderLabel: String
    ): List<DeviceFileItem> = withContext(Dispatchers.IO) {
        val keptKeys = dao.observeKeptFileKeys().first().toSet()
        filesDataSource.listSafDirectory(treeUri, parentDocumentId, folderLabel, keptKeys)
    }

    suspend fun keepFiles(items: List<DeviceFileItem>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertKeptFiles(
            items.map {
                KeptFileEntity(
                    fileKey = it.id,
                    uri = it.uri,
                    displayName = it.name,
                    sizeBytes = it.sizeBytes,
                    keptAtMs = now
                )
            }
        )
        val keptSet = items.mapTo(HashSet()) { it.id }
        _deviceFiles.value = _deviceFiles.value.map { file ->
            if (file.id in keptSet) file.copy(isKept = true) else file
        }
    }

    fun hasAllFilesAccess(): Boolean = GalleryPermissionHelper.hasAllFilesAccess(context)

    suspend fun deleteSafFiles(items: List<DeviceFileItem>): SafDeleteBatchResult =
        filesDataSource.deleteSafFiles(items)

    suspend fun deleteFilesystemFiles(items: List<DeviceFileItem>): SafDeleteBatchResult =
        filesDataSource.deleteFilesystemFiles(items)

    suspend fun queueFilesForDeletion(items: List<DeviceFileItem>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        dao.upsertPendingFileDeletions(
            items.map {
                PendingFileDeleteEntity(
                    fileKey = it.id,
                    uri = it.uri,
                    displayName = it.name,
                    mimeType = it.mimeType,
                    extension = it.extension,
                    sizeBytes = it.sizeBytes,
                    folderName = it.folderName,
                    source = it.source.name,
                    mediaStoreId = it.mediaStoreId,
                    treeUri = it.treeUri,
                    decidedAtMs = now
                )
            }
        )
    }

    suspend fun removePendingFileDeletions(fileKeys: List<String>) = withContext(Dispatchers.IO) {
        if (fileKeys.isEmpty()) return@withContext
        dao.deletePendingFilesByKeys(fileKeys)
    }

    suspend fun clearPendingFileDeletions() = withContext(Dispatchers.IO) {
        dao.clearPendingFileDeletions()
    }

    suspend fun pruneMissingPendingFileDeletions() = withContext(Dispatchers.IO) {
        val pending = dao.getPendingFileDeletionsOnce()
        if (pending.isEmpty()) return@withContext
        val goneKeys = pending.mapNotNull { row ->
            val src = runCatching { FileSource.valueOf(row.source) }.getOrDefault(FileSource.MEDIASTORE)
            val model = PendingFileDeleteItem(
                fileKey = row.fileKey,
                uri = row.uri,
                displayName = row.displayName,
                mimeType = row.mimeType,
                extension = row.extension,
                sizeBytes = row.sizeBytes,
                folderName = row.folderName,
                source = src,
                mediaStoreId = row.mediaStoreId,
                treeUri = row.treeUri,
                decidedAtMs = row.decidedAtMs
            ).toDeviceFileItem()
            if (!filesDataSource.fileExists(model)) row.fileKey else null
        }
        if (goneKeys.isNotEmpty()) {
            dao.deletePendingFilesByKeys(goneKeys)
        }
    }

    suspend fun prepareFileMediaStoreDeletePlan(
        items: List<DeviceFileItem>,
        preferTrash: Boolean
    ): DeleteRequestPlan {
        val pairs = items.mapNotNull { file ->
            val id = file.mediaStoreId ?: return@mapNotNull null
            runCatching { id to file.uri.toUri() }.getOrNull()
        }
        return deleteController.createDeletePlanForPairs(pairs, preferTrash)
    }

    private suspend fun pruneMissingPendingDeletions(currentItems: List<MediaItem>) {
        val pending = dao.getPendingDeletionsOnce()
        if (pending.isEmpty()) return
        val loadedIds = currentItems.mapTo(HashSet(currentItems.size)) { it.id }
        val potentiallyMissing = pending.map { it.mediaId }.filterNot { it in loadedIds }.toSet()
        if (potentiallyMissing.isEmpty()) return
        val stillOnDevice = mediaStoreDataSource.findExistingIds(potentiallyMissing)
        val gone = potentiallyMissing - stillOnDevice
        if (gone.isNotEmpty()) {
            dao.deletePendingByMediaIds(gone.toList())
        }
    }

    fun filterForScope(
        allItems: List<MediaItem>,
        scope: SortScope,
        prefs: UserPreferences
    ): List<MediaItem> {
        val filtered = allItems.asSequence().filter { item ->
            when (scope) {
                is SortScope.Videos -> item.isVideo
                is SortScope.Photos -> !item.isVideo
                is SortScope.Album -> item.bucketId == scope.id
                is SortScope.FilesAll, is SortScope.FilesCategory, is SortScope.FilesFolder -> false
                is SortScope.All, is SortScope.Recents -> {
                    val allowedByFilter = when (prefs.mediaFilterMode) {
                        MediaFilterMode.BOTH -> true
                        MediaFilterMode.PHOTOS_ONLY -> !item.isVideo
                        MediaFilterMode.VIDEOS_ONLY -> item.isVideo
                    }
                    val allowedVideoPref = if (item.isVideo) prefs.includeVideos else true
                    val isScreenshot = item.bucketName.contains("screenshot", ignoreCase = true) ||
                        item.relativePath.contains("screenshot", ignoreCase = true)
                    val isDownload = item.bucketName.contains("download", ignoreCase = true) ||
                        item.relativePath.contains("download", ignoreCase = true)
                    val allowedScreenshot = if (isScreenshot) prefs.includeScreenshots else true
                    val allowedDownload = if (isDownload) prefs.includeDownloads else true
                    allowedByFilter && allowedVideoPref && allowedScreenshot && allowedDownload
                }
            }
        }.toList()

        return when (prefs.sortOrder) {
            SortOrder.NEWEST_FIRST -> filtered.sortedByDescending { it.effectiveDateMs }
            SortOrder.OLDEST_FIRST -> filtered.sortedBy { it.effectiveDateMs }
        }
    }

    fun filterFilesForScope(
        allFiles: List<DeviceFileItem>,
        scope: SortScope
    ): List<DeviceFileItem> {
        val base = allFiles.filterNot { it.isDirectory }
        return when (scope) {
            is SortScope.FilesCategory -> base.filter { FilesDataSource.matchesCategory(it, scope.category) }
            is SortScope.FilesFolder -> base.filter { it.treeUri == scope.treeUri }
            is SortScope.FilesAll -> base
            else -> emptyList()
        }.sortedByDescending { it.lastModifiedMs }
    }

    suspend fun getSession(scopeKey: String): SessionSummary? = withContext(Dispatchers.IO) {
        dao.getSession(scopeKey)?.toDomain()
    }

    suspend fun recordDecision(
        item: MediaItem,
        decision: SortDecision,
        scope: SortScope,
        nextIndex: Int,
        reviewedCount: Int,
        totalCount: Int,
        nextMediaId: Long?,
        isCompleted: Boolean
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val previous = dao.getDecisionByMediaId(item.id)
        dao.upsertDecision(
            MediaDecisionEntity(
                mediaId = item.id,
                decision = decision.name,
                scopeKey = scope.key,
                isVideo = item.isVideo,
                sizeBytes = item.sizeBytes,
                contentUri = item.contentUri,
                displayName = item.displayName,
                durationMs = item.durationMs,
                bucketName = item.bucketName,
                decidedAtMs = now,
                isConfirmedDeleted = false
            )
        )
        dao.insertActionLog(
            ActionLogEntity(
                mediaId = item.id,
                scopeKey = scope.key,
                previousDecision = previous?.decision,
                decision = decision.name,
                isVideo = item.isVideo,
                sizeBytes = item.sizeBytes,
                contentUri = item.contentUri,
                displayName = item.displayName,
                durationMs = item.durationMs,
                bucketName = item.bucketName,
                timestampMs = now,
                dayEpoch = FormatUtils.dayEpochNow(),
                yearMonth = FormatUtils.yearMonthFromMillis(now),
                isReverted = false
            )
        )
        dao.upsertSession(
            SortingSessionEntity(
                scopeKey = scope.key,
                scopeLabel = scope.label,
                bucketId = scope.bucketId,
                lastMediaId = nextMediaId,
                currentIndex = nextIndex,
                reviewedCount = reviewedCount,
                totalCount = totalCount,
                updatedAtMs = now,
                isCompleted = isCompleted
            )
        )
        settingsDataStore.setLastActiveScope(scope.key, scope.label)
    }

    suspend fun updateSessionProgress(
        scope: SortScope,
        currentIndex: Int,
        reviewedCount: Int,
        totalCount: Int,
        lastMediaId: Long?,
        isCompleted: Boolean
    ) = withContext(Dispatchers.IO) {
        dao.upsertSession(
            SortingSessionEntity(
                scopeKey = scope.key,
                scopeLabel = scope.label,
                bucketId = scope.bucketId,
                lastMediaId = lastMediaId,
                currentIndex = currentIndex,
                reviewedCount = reviewedCount,
                totalCount = totalCount,
                updatedAtMs = System.currentTimeMillis(),
                isCompleted = isCompleted
            )
        )
        settingsDataStore.setLastActiveScope(scope.key, scope.label)
    }

    suspend fun undoLastAction(scope: SortScope): Long? = withContext(Dispatchers.IO) {
        val last = dao.getRecentActionsForScope(scope.key, limit = 1).firstOrNull() ?: return@withContext null
        dao.markActionReverted(last.id)
        if (last.previousDecision == null) {
            dao.deleteDecisionByMediaId(last.mediaId)
        } else {
            dao.upsertDecision(
                MediaDecisionEntity(
                    mediaId = last.mediaId,
                    decision = last.previousDecision,
                    scopeKey = scope.key,
                    isVideo = last.isVideo,
                    sizeBytes = last.sizeBytes,
                    contentUri = last.contentUri,
                    displayName = last.displayName,
                    durationMs = last.durationMs,
                    bucketName = last.bucketName,
                    decidedAtMs = System.currentTimeMillis(),
                    isConfirmedDeleted = false
                )
            )
        }
        last.mediaId
    }

    suspend fun markItemsForDeletion(items: List<MediaItem>, scopeKey: String = "duplicates") =
        withContext(Dispatchers.IO) {
            if (items.isEmpty()) return@withContext
            val now = System.currentTimeMillis()
            val day = FormatUtils.dayEpochNow()
            val ym = FormatUtils.yearMonthFromMillis(now)
            val entities = items.map { item ->
                MediaDecisionEntity(
                    mediaId = item.id,
                    decision = SortDecision.DELETE.name,
                    scopeKey = scopeKey,
                    isVideo = item.isVideo,
                    sizeBytes = item.sizeBytes,
                    contentUri = item.contentUri,
                    displayName = item.displayName,
                    durationMs = item.durationMs,
                    bucketName = item.bucketName,
                    decidedAtMs = now,
                    isConfirmedDeleted = false
                )
            }
            dao.upsertDecisions(entities)
            items.forEach { item ->
                dao.insertActionLog(
                    ActionLogEntity(
                        mediaId = item.id,
                        scopeKey = scopeKey,
                        previousDecision = null,
                        decision = SortDecision.DELETE.name,
                        isVideo = item.isVideo,
                        sizeBytes = item.sizeBytes,
                        contentUri = item.contentUri,
                        displayName = item.displayName,
                        durationMs = item.durationMs,
                        bucketName = item.bucketName,
                        timestampMs = now,
                        dayEpoch = day,
                        yearMonth = ym,
                        isReverted = false
                    )
                )
            }
        }

    suspend fun keepDuplicateItems(items: List<MediaItem>, scopeKey: String = "duplicates") =
        withContext(Dispatchers.IO) {
            if (items.isEmpty()) return@withContext
            val now = System.currentTimeMillis()
            val day = FormatUtils.dayEpochNow()
            val ym = FormatUtils.yearMonthFromMillis(now)
            val entities = items.map { item ->
                MediaDecisionEntity(
                    mediaId = item.id,
                    decision = SortDecision.KEEP.name,
                    scopeKey = scopeKey,
                    isVideo = item.isVideo,
                    sizeBytes = item.sizeBytes,
                    contentUri = item.contentUri,
                    displayName = item.displayName,
                    durationMs = item.durationMs,
                    bucketName = item.bucketName,
                    decidedAtMs = now,
                    isConfirmedDeleted = false
                )
            }
            dao.upsertDecisions(entities)
            items.forEach { item ->
                dao.insertActionLog(
                    ActionLogEntity(
                        mediaId = item.id,
                        scopeKey = scopeKey,
                        previousDecision = null,
                        decision = SortDecision.KEEP.name,
                        isVideo = item.isVideo,
                        sizeBytes = item.sizeBytes,
                        contentUri = item.contentUri,
                        displayName = item.displayName,
                        durationMs = item.durationMs,
                        bucketName = item.bucketName,
                        timestampMs = now,
                        dayEpoch = day,
                        yearMonth = ym,
                        isReverted = false
                    )
                )
            }
        }

    suspend fun removeFromPendingDeletion(mediaId: Long) = withContext(Dispatchers.IO) {
        dao.deleteDecisionByMediaId(mediaId)
    }

    suspend fun undoAllPendingDeletions() = withContext(Dispatchers.IO) {
        dao.clearPendingDeletions()
    }

    suspend fun prepareDeletePlan(
        items: List<PendingDeleteItem>,
        preferTrash: Boolean
    ): DeleteRequestPlan = deleteController.createDeletePlan(items, preferTrash)

    suspend fun prepareMediaItemsDeletePlan(
        items: List<MediaItem>,
        preferTrash: Boolean
    ): DeleteRequestPlan {
        val pairs = items.mapNotNull { item ->
            runCatching { item.id to item.contentUri.toUri() }.getOrNull()
        }
        return deleteController.createDeletePlanForPairs(pairs, preferTrash)
    }

    suspend fun finalizeDeleteSuccess(
        requestedIds: List<Long>,
        movedToTrash: Boolean
    ): DeleteOutcome = withContext(Dispatchers.IO) {
        val stillPresent = mediaStoreDataSource.findExistingIds(requestedIds.toSet())
        val removed = requestedIds.filterNot { it in stillPresent }.toSet()
        if (removed.isEmpty()) {
            return@withContext DeleteOutcome.Error(
                "No files were removed. You can review your selection and try again."
            )
        }
        dao.markConfirmedDeleted(removed.toList())
        refreshMediaIndex()
        refreshFilesIndex()
        DeleteOutcome.Success(removedIds = removed, movedToTrash = movedToTrash)
    }

    suspend fun loadMetadataDetail(item: MediaItem): MediaMetadataDetail =
        mediaStoreDataSource.loadMetadataDetail(item)

    suspend fun findDuplicates(
        onProgress: (DuplicateScanProgress) -> Unit
    ): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        // Ensure we always scan the latest accessible gallery across all folders.
        if (GalleryPermissionHelper.hasAnyMediaAccess(context) && _mediaItems.value.isEmpty()) {
            refreshMediaIndex()
        }
        val prefs = settingsDataStore.preferencesFlow.first()
        val cacheMap = dao.getAllCachedHashes().associateBy { it.mediaId }
        val output = duplicateDetector.findDuplicates(
            items = _mediaItems.value,
            cachedHashes = cacheMap,
            scanSimilar = prefs.scanSimilarDuplicates,
            sensitivity = prefs.duplicateSensitivity,
            onProgress = onProgress
        )
        if (output.updatedCacheEntries.isNotEmpty()) {
            dao.upsertCachedHashes(output.updatedCacheEntries)
        }
        output.groups
    }

    suspend fun clearHashCache() = withContext(Dispatchers.IO) {
        dao.clearHashCache()
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dao.clearUnconfirmedDecisions()
        dao.clearSessions()
        dao.clearActionLogs()
    }

    suspend fun setThemeMode(mode: ThemeMode) = settingsDataStore.setThemeMode(mode)
    suspend fun setSortOrder(order: SortOrder) = settingsDataStore.setSortOrder(order)
    suspend fun setMediaFilterMode(mode: MediaFilterMode) = settingsDataStore.setMediaFilterMode(mode)
    suspend fun setRememberLastPosition(enabled: Boolean) = settingsDataStore.setRememberLastPosition(enabled)
    suspend fun setIncludeScreenshots(enabled: Boolean) = settingsDataStore.setIncludeScreenshots(enabled)
    suspend fun setIncludeDownloads(enabled: Boolean) = settingsDataStore.setIncludeDownloads(enabled)
    suspend fun setIncludeVideos(enabled: Boolean) = settingsDataStore.setIncludeVideos(enabled)
    suspend fun setHapticsEnabled(enabled: Boolean) = settingsDataStore.setHapticsEnabled(enabled)
    suspend fun setSoundEnabled(enabled: Boolean) = settingsDataStore.setSoundEnabled(enabled)
    suspend fun setReduceAnimations(enabled: Boolean) = settingsDataStore.setReduceAnimations(enabled)
    suspend fun setUndoDuration(duration: UndoDuration) = settingsDataStore.setUndoDuration(duration)
    suspend fun setScanSimilarDuplicates(enabled: Boolean) = settingsDataStore.setScanSimilarDuplicates(enabled)
    suspend fun setDuplicateSensitivity(sensitivity: DuplicateSensitivity) =
        settingsDataStore.setDuplicateSensitivity(sensitivity)
    suspend fun markPermissionRequested() = settingsDataStore.markPermissionRequested()
    suspend fun markAudioPermissionRequested() = settingsDataStore.markAudioPermissionRequested()

    private fun SortingSessionEntity.toDomain() = SessionSummary(
        scopeKey = scopeKey,
        scopeLabel = scopeLabel,
        bucketId = bucketId,
        lastMediaId = lastMediaId,
        currentIndex = currentIndex,
        reviewedCount = reviewedCount,
        totalCount = totalCount,
        updatedAtMs = updatedAtMs,
        isCompleted = isCompleted
    )

    private data class ActivityTail(
        val completed: Int,
        val pendingBytes: Long,
        val confirmedBytes: Long,
        val monthly: List<com.sift.gallery.database.MonthStatRow>
    )
}

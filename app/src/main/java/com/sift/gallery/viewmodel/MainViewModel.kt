package com.sift.gallery.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sift.gallery.domain.model.ActivityStats
import com.sift.gallery.domain.model.DeleteOutcome
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.DuplicateSensitivity
import com.sift.gallery.domain.model.MediaAlbum
import com.sift.gallery.domain.model.MediaFilterMode
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.MediaMetadataDetail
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
import com.sift.gallery.media.SafGrantResult
import com.sift.gallery.repository.SiftRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class MainViewModel(val repository: SiftRepository) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val mediaItems: StateFlow<List<MediaItem>> = repository.mediaItems
    val albums: StateFlow<List<MediaAlbum>> = repository.albums
    val isLoadingMedia: StateFlow<Boolean> = repository.isLoadingMedia
    val mediaError: StateFlow<String?> = repository.mediaError

    val pendingDeletions: StateFlow<List<PendingDeleteItem>> = repository.pendingDeletionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingFileDeletions: StateFlow<List<PendingFileDeleteItem>> = repository.pendingFileDeletionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessions: StateFlow<List<SessionSummary>> = repository.sessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activityStats: StateFlow<ActivityStats> = repository.activityStatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityStats())

    val safFolders: StateFlow<List<SafFolder>> = repository.safFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cachedHashCount: StateFlow<Int> = repository.cachedHashCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _permissionState = MutableStateFlow(PermissionAccessState.NOT_REQUESTED)
    val permissionState: StateFlow<PermissionAccessState> = _permissionState.asStateFlow()

    private val _audioPermissionState = MutableStateFlow(PermissionAccessState.NOT_REQUESTED)
    val audioPermissionState: StateFlow<PermissionAccessState> = _audioPermissionState.asStateFlow()

    private val _allFilesAccessGranted = MutableStateFlow(false)
    val allFilesAccessGranted: StateFlow<Boolean> = _allFilesAccessGranted.asStateFlow()

    private val _storageOverview = MutableStateFlow(StorageOverview())
    val storageOverview: StateFlow<StorageOverview> = _storageOverview.asStateFlow()

    private val _deleteMessage = MutableStateFlow<String?>(null)
    val deleteMessage: StateFlow<String?> = _deleteMessage.asStateFlow()

    private val _safMessage = MutableStateFlow<String?>(null)
    val safMessage: StateFlow<String?> = _safMessage.asStateFlow()

    private val _metadataDetail = MutableStateFlow<MediaMetadataDetail?>(null)
    val metadataDetail: StateFlow<MediaMetadataDetail?> = _metadataDetail.asStateFlow()

    private var pendingSystemDeleteIds: List<Long> = emptyList()
    private var pendingSystemDeleteIsTrash: Boolean = true
    private var postDeleteCallback: ((Set<Long>) -> Unit)? = null

    val supportsTrash: Boolean get() = repository.supportsTrash

    init {
        viewModelScope.launch {
            val prefs = repository.preferencesFlow.first()
            val state = repository.checkPermissionState(prefs.permissionRequestedOnce)
            _permissionState.value = state
            _audioPermissionState.value = repository.checkAudioPermissionState(prefs.audioPermissionRequestedOnce)
            _allFilesAccessGranted.value = repository.hasAllFilesAccess()
            _storageOverview.value = repository.getStorageOverview()
            if (state == PermissionAccessState.FULL || state == PermissionAccessState.PARTIAL) {
                repository.refreshMediaIndex()
            }
            repository.pruneMissingPendingFileDeletions()
            repository.refreshFilesIndex()
        }
        viewModelScope.launch {
            repository.observeMediaChanges()
                .debounce(600L)
                .collect {
                    val current = _permissionState.value
                    if (current == PermissionAccessState.FULL || current == PermissionAccessState.PARTIAL) {
                        repository.refreshMediaIndex()
                    }
                    repository.refreshFilesIndex()
                    _storageOverview.value = repository.getStorageOverview()
                }
        }
    }

    fun onPermissionCheckNeeded(fromLauncherResult: Boolean = false) {
        viewModelScope.launch {
            if (fromLauncherResult) {
                repository.markPermissionRequested()
            }
            val prefs = repository.preferencesFlow.first()
            val requestedOnce = fromLauncherResult || prefs.permissionRequestedOnce
            val state = repository.checkPermissionState(requestedOnce)
            _permissionState.value = state
            _audioPermissionState.value = repository.checkAudioPermissionState(prefs.audioPermissionRequestedOnce)
            _allFilesAccessGranted.value = repository.hasAllFilesAccess()
            _storageOverview.value = repository.getStorageOverview()
            repository.pruneMissingPendingFileDeletions()
            repository.refreshMediaIndex()
            repository.refreshFilesIndex()
        }
    }

    fun onAudioPermissionResult() {
        viewModelScope.launch {
            repository.markAudioPermissionRequested()
            _audioPermissionState.value = repository.checkAudioPermissionState(requestedOnce = true)
            repository.refreshFilesIndex()
        }
    }

    fun onSafTreeSelected(treeUri: Uri?) {
        if (treeUri == null) return
        viewModelScope.launch {
            val message = when (val result = repository.addSafFolder(treeUri)) {
                is SafGrantResult.Granted -> {
                    if (result.alreadyConnected) {
                        "${result.folder.displayName} is already connected."
                    } else {
                        "Connected ${result.folder.displayName}."
                    }
                }
                is SafGrantResult.Failed -> result.message
            }
            _safMessage.value = message
            _deleteMessage.value = message
        }
    }

    fun consumeSafMessage() {
        _safMessage.value = null
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch {
            repository.removeSafFolder(treeUri)
            val msg = "Disconnected folder from Sift. Your files remain on the device."
            _safMessage.value = msg
            _deleteMessage.value = msg
        }
    }

    fun refreshGallery() {
        viewModelScope.launch {
            val prefs = repository.preferencesFlow.first()
            _permissionState.value = repository.checkPermissionState(prefs.permissionRequestedOnce)
            _audioPermissionState.value = repository.checkAudioPermissionState(prefs.audioPermissionRequestedOnce)
            _storageOverview.value = repository.getStorageOverview()
            repository.refreshMediaIndex()
            repository.refreshFilesIndex()
        }
    }

    fun loadMetadata(item: MediaItem) {
        _metadataDetail.value = MediaMetadataDetail(item = item)
        viewModelScope.launch {
            _metadataDetail.value = repository.loadMetadataDetail(item)
        }
    }

    fun clearMetadata() {
        _metadataDetail.value = null
    }

    fun removeFromPendingDeletion(mediaId: Long) {
        viewModelScope.launch {
            repository.removeFromPendingDeletion(mediaId)
        }
    }

    fun undoAllPendingDeletions() {
        viewModelScope.launch {
            repository.undoAllPendingDeletions()
            _deleteMessage.value = "Cleared all pending deletions."
        }
    }

    fun queueFilesForDeletion(items: List<DeviceFileItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            repository.queueFilesForDeletion(items)
        }
    }

    fun removePendingFileDeletion(fileKey: String) {
        viewModelScope.launch {
            repository.removePendingFileDeletions(listOf(fileKey))
        }
    }

    fun clearPendingFileDeletions() {
        viewModelScope.launch {
            repository.clearPendingFileDeletions()
            _deleteMessage.value = "Cleared all pending file deletions."
        }
    }

    suspend fun confirmDeleteDirectFiles(items: List<PendingFileDeleteItem>): Pair<Int, List<String>> {
        val fsTargets = items.filter { it.source == com.sift.gallery.domain.model.FileSource.FILESYSTEM }
            .map { it.toDeviceFileItem() }
        val safTargets = items.filter { it.source == com.sift.gallery.domain.model.FileSource.SAF }
            .map { it.toDeviceFileItem() }

        val removedKeys = mutableListOf<String>()
        val failedNames = mutableListOf<String>()

        if (fsTargets.isNotEmpty()) {
            val res = repository.deleteFilesystemFiles(fsTargets)
            val removedUriSet = res.deletedUris
            fsTargets.filter { it.uri in removedUriSet }.forEach { removedKeys.add(it.id) }
            failedNames.addAll(res.failedNames)
        }
        if (safTargets.isNotEmpty()) {
            val res = repository.deleteSafFiles(safTargets)
            val removedUriSet = res.deletedUris
            safTargets.filter { it.uri in removedUriSet }.forEach { removedKeys.add(it.id) }
            failedNames.addAll(res.failedNames)
        }

        if (removedKeys.isNotEmpty()) {
            repository.removePendingFileDeletions(removedKeys)
            repository.refreshFilesIndex()
        }

        _deleteMessage.value = buildString {
            if (removedKeys.isNotEmpty()) {
                val noun = if (removedKeys.size == 1) "file" else "files"
                append("Deleted ${removedKeys.size} $noun.")
            }
            if (failedNames.isNotEmpty()) {
                if (isNotEmpty()) append(" ")
                append("Could not delete: ${failedNames.joinToString()}.")
            }
        }.ifBlank { null }

        return removedKeys.size to failedNames
    }

    fun markMediaStoreFilesRemoved(removedIds: Set<Long>, targets: List<PendingFileDeleteItem>) {
        if (removedIds.isEmpty()) return
        val keys = targets.filter { it.mediaStoreId != null && it.mediaStoreId in removedIds }.map { it.fileKey }
        if (keys.isEmpty()) return
        viewModelScope.launch {
            repository.removePendingFileDeletions(keys)
            repository.refreshFilesIndex()
        }
    }

    fun markSingleDecision(item: MediaItem, decision: SortDecision) {
        viewModelScope.launch {
            if (decision == SortDecision.DELETE) {
                repository.markItemsForDeletion(listOf(item), scopeKey = "preview")
            } else {
                repository.recordDecision(
                    item = item,
                    decision = SortDecision.KEEP,
                    scope = SortScope.All,
                    nextIndex = 0,
                    reviewedCount = 0,
                    totalCount = mediaItems.value.size,
                    nextMediaId = null,
                    isCompleted = false
                )
            }
        }
    }

    suspend fun requestDeletePlan(
        items: List<PendingDeleteItem>,
        preferTrash: Boolean
    ): DeleteRequestPlan {
        val plan = repository.prepareDeletePlan(items, preferTrash)
        registerPlanOutcome(plan, null)
        return plan
    }

    suspend fun requestMediaItemsDeletePlan(
        items: List<MediaItem>,
        preferTrash: Boolean,
        onCompleted: (Set<Long>) -> Unit
    ): DeleteRequestPlan {
        val plan = repository.prepareMediaItemsDeletePlan(items, preferTrash)
        registerPlanOutcome(plan, onCompleted)
        return plan
    }

    suspend fun requestFileMediaStoreDeletePlan(
        items: List<DeviceFileItem>,
        preferTrash: Boolean,
        onCompleted: (Set<Long>) -> Unit
    ): DeleteRequestPlan {
        val plan = repository.prepareFileMediaStoreDeletePlan(items, preferTrash)
        registerPlanOutcome(plan, onCompleted)
        return plan
    }

    private suspend fun registerPlanOutcome(
        plan: DeleteRequestPlan,
        onCompleted: ((Set<Long>) -> Unit)?
    ) {
        when (plan) {
            is DeleteRequestPlan.SystemAuthorization -> {
                pendingSystemDeleteIds = plan.mediaIds
                pendingSystemDeleteIsTrash = plan.isTrash
                postDeleteCallback = onCompleted
            }
            is DeleteRequestPlan.CompletedDirectly -> {
                val outcome = repository.finalizeDeleteSuccess(plan.removedIds.toList(), movedToTrash = false)
                handleDeleteOutcome(outcome)
                if (outcome is DeleteOutcome.Success) {
                    onCompleted?.invoke(outcome.removedIds)
                } else {
                    onCompleted?.invoke(emptySet())
                }
            }
            is DeleteRequestPlan.Failed -> {
                _deleteMessage.value = plan.message
                onCompleted?.invoke(emptySet())
            }
        }
    }

    fun onSystemDeleteResult(approved: Boolean) {
        val ids = pendingSystemDeleteIds
        val isTrash = pendingSystemDeleteIsTrash
        val callback = postDeleteCallback
        pendingSystemDeleteIds = emptyList()
        postDeleteCallback = null
        if (!approved) {
            _deleteMessage.value = "Removal cancelled. Files remain untouched."
            callback?.invoke(emptySet())
            return
        }
        if (ids.isEmpty()) {
            callback?.invoke(emptySet())
            return
        }
        viewModelScope.launch {
            val outcome = repository.finalizeDeleteSuccess(ids, movedToTrash = isTrash)
            handleDeleteOutcome(outcome)
            if (outcome is DeleteOutcome.Success) {
                callback?.invoke(outcome.removedIds)
            } else {
                callback?.invoke(emptySet())
            }
        }
    }

    private fun handleDeleteOutcome(outcome: DeleteOutcome) {
        _deleteMessage.value = when (outcome) {
            is DeleteOutcome.Success -> {
                val verb = if (outcome.movedToTrash) "Moved" else "Deleted"
                val suffix = if (outcome.movedToTrash) " to trash." else "."
                val noun = if (outcome.removedIds.size == 1) "item" else "items"
                "$verb ${outcome.removedIds.size} $noun$suffix"
            }
            DeleteOutcome.Cancelled -> "Removal cancelled."
            is DeleteOutcome.Error -> outcome.message
        }
    }

    fun consumeDeleteMessage() {
        _deleteMessage.value = null
    }

    fun findMediaById(mediaId: Long): MediaItem? = mediaItems.value.firstOrNull { it.id == mediaId }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { repository.setThemeMode(mode) }

    fun setExplicitDarkTheme(isDark: Boolean) {
        setThemeMode(if (isDark) ThemeMode.DARK else ThemeMode.LIGHT)
    }

    fun setSortOrder(order: SortOrder) = viewModelScope.launch { repository.setSortOrder(order) }
    fun setMediaFilterMode(mode: MediaFilterMode) = viewModelScope.launch { repository.setMediaFilterMode(mode) }
    fun setRememberLastPosition(enabled: Boolean) = viewModelScope.launch { repository.setRememberLastPosition(enabled) }
    fun setIncludeScreenshots(enabled: Boolean) = viewModelScope.launch { repository.setIncludeScreenshots(enabled) }
    fun setIncludeDownloads(enabled: Boolean) = viewModelScope.launch { repository.setIncludeDownloads(enabled) }
    fun setIncludeVideos(enabled: Boolean) = viewModelScope.launch { repository.setIncludeVideos(enabled) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    fun setSoundEnabled(enabled: Boolean) = viewModelScope.launch { repository.setSoundEnabled(enabled) }
    fun setReduceAnimations(enabled: Boolean) = viewModelScope.launch { repository.setReduceAnimations(enabled) }
    fun setUndoDuration(duration: UndoDuration) = viewModelScope.launch { repository.setUndoDuration(duration) }
    fun setScanSimilarDuplicates(enabled: Boolean) = viewModelScope.launch { repository.setScanSimilarDuplicates(enabled) }
    fun setDuplicateSensitivity(sensitivity: DuplicateSensitivity) =
        viewModelScope.launch { repository.setDuplicateSensitivity(sensitivity) }

    fun clearHashCache() = viewModelScope.launch {
        repository.clearHashCache()
        _deleteMessage.value = "Duplicate hash cache cleared."
    }

    fun clearHistory() = viewModelScope.launch {
        repository.clearHistory()
        _deleteMessage.value = "Sorting history cleared."
    }

    class Factory(private val repository: SiftRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}

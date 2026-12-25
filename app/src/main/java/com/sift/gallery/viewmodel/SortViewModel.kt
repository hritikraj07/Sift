package com.sift.gallery.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.FileSource
import com.sift.gallery.domain.model.SortDecision
import com.sift.gallery.domain.model.SortScope
import com.sift.gallery.domain.model.SwipeItem
import com.sift.gallery.domain.model.toSwipeItem
import com.sift.gallery.repository.SiftRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class UndoBannerState(
    val itemId: String,
    val displayName: String,
    val decision: SortDecision,
    val token: Long
)

data class UndoEntranceState(
    val itemId: String,
    val fromDecision: SortDecision,
    val token: Long
)

data class SortUiState(
    val scope: SortScope = SortScope.Recents,
    val queue: List<SwipeItem> = emptyList(),
    val currentIndex: Int = 0,
    val sessionReviewedCount: Int = 0,
    val sessionKeptCount: Int = 0,
    val sessionDeletedCount: Int = 0,
    val canUndo: Boolean = false,
    val isLoading: Boolean = true,
    val isDeckComplete: Boolean = false,
    val lastUndoBanner: UndoBannerState? = null,
    val undoEntrance: UndoEntranceState? = null,
    val videoPositionMsById: Map<String, Long> = emptyMap(),
    val pendingFileDelete: SwipeItem? = null,
    val statusMessage: String? = null,
    val snapBackNonce: Int = 0
) {
    val currentItem: SwipeItem? get() = queue.getOrNull(currentIndex)
    val nextItem: SwipeItem? get() = queue.getOrNull(currentIndex + 1)
    val remainingCount: Int get() = (queue.size - currentIndex).coerceAtLeast(0)
    val progress: Float
        get() = if (queue.isEmpty()) 0f else (currentIndex.toFloat() / queue.size.toFloat()).coerceIn(0f, 1f)
}

class SortViewModel(
    private val repository: SiftRepository,
    initialScope: SortScope
) : ViewModel() {

    private val _uiState = MutableStateFlow(SortUiState(scope = initialScope))
    val uiState: StateFlow<SortUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<UndoEntry>()
    private var bannerTokenCounter = 0L
    private var undoEntranceTokenCounter = 0L

    private data class UndoEntry(
        val itemId: String,
        val mediaId: Long?,
        val previousIndex: Int,
        val decision: SortDecision
    )

    init {
        loadScope(initialScope, forceReload = true)
        if (!initialScope.isFileScope) {
            viewModelScope.launch {
                repository.mediaItems.collect { items ->
                    val state = _uiState.value
                    if (!state.isLoading && items.isNotEmpty()) {
                        if (state.queue.isEmpty()) {
                            loadScope(state.scope, forceReload = true)
                            return@collect
                        }
                        val liveIds = items.mapTo(HashSet(items.size)) { "media:${it.id}" }
                        val stillValid = state.queue.filter { it.id in liveIds }
                        if (stillValid.size != state.queue.size) {
                            val currentId = state.currentItem?.id
                            val newIdx = if (currentId != null) {
                                stillValid.indexOfFirst { it.id == currentId }
                                    .takeIf { it >= 0 }
                                    ?: state.currentIndex.coerceAtMost(stillValid.size)
                            } else {
                                stillValid.size
                            }
                            _uiState.value = state.copy(
                                queue = stillValid,
                                currentIndex = newIdx,
                                isDeckComplete = newIdx >= stillValid.size
                            )
                        }
                    }
                }
            }
        }
    }

    fun loadScope(scope: SortScope, forceReload: Boolean = false) {
        if (!forceReload && _uiState.value.scope.key == scope.key && !_uiState.value.isLoading) {
            return
        }
        viewModelScope.launch {
            _uiState.value = SortUiState(scope = scope, isLoading = true)
            undoStack.clear()

            if (scope.isFileScope) {
                val queuedKeys = repository.pendingFileDeletionsFlow.first().mapTo(HashSet()) { it.fileKey }
                val files = when (scope) {
                    is SortScope.FilesFolder -> {
                        val allDirect = repository.listSafDirectory(
                            treeUri = scope.treeUri,
                            parentDocumentId = null,
                            folderLabel = scope.folderName
                        ).filterNot { it.isDirectory }
                        if (allDirect.isNotEmpty()) allDirect
                        else repository.filterFilesForScope(repository.deviceFiles.value, scope)
                    }
                    else -> repository.filterFilesForScope(repository.deviceFiles.value, scope)
                }.filterNot { it.id in queuedKeys }
                val items = files.map { it.toSwipeItem() }
                _uiState.value = SortUiState(
                    scope = scope,
                    queue = items,
                    currentIndex = 0,
                    sessionReviewedCount = 0,
                    canUndo = false,
                    isLoading = false,
                    isDeckComplete = items.isEmpty()
                )
                return@launch
            }

            val prefs = repository.preferencesFlow.first()
            val allItems = repository.mediaItems.value
            val ordered = repository.filterForScope(allItems, scope, prefs)
            val savedSession = if (prefs.rememberLastPosition) {
                repository.getSession(scope.key)
            } else {
                null
            }

            val startIndex = if (savedSession != null && !savedSession.isCompleted) {
                val matchedIdx = savedSession.lastMediaId?.let { targetId ->
                    ordered.indexOfFirst { it.id == targetId }
                } ?: -1
                if (matchedIdx >= 0) matchedIdx else savedSession.currentIndex.coerceIn(0, ordered.size)
            } else {
                0
            }

            val isDone = ordered.isNotEmpty() && startIndex >= ordered.size
            _uiState.value = SortUiState(
                scope = scope,
                queue = ordered.map { it.toSwipeItem() },
                currentIndex = startIndex,
                sessionReviewedCount = if (isDone) ordered.size else startIndex,
                canUndo = false,
                isLoading = false,
                isDeckComplete = isDone
            )
        }
    }

    fun saveVideoPosition(itemId: String, positionMs: Long) {
        val currentMap = _uiState.value.videoPositionMsById
        if (currentMap[itemId] == positionMs) return
        _uiState.value = _uiState.value.copy(
            videoPositionMsById = currentMap + (itemId to positionMs)
        )
    }

    fun decide(decision: SortDecision) {
        val state = _uiState.value
        val item = state.currentItem ?: return

        if (item.isFileMode) {
            val file = item.fileItem ?: return
            if (decision == SortDecision.KEEP) {
                viewModelScope.launch {
                    repository.removePendingFileDeletions(listOf(file.id))
                    repository.keepFiles(listOf(file))
                }
                advanceAfterDecision(item, SortDecision.KEEP)
            } else {
                // Safe queue-first behavior: swipe left NEVER immediately deletes a file.
                viewModelScope.launch {
                    repository.queueFilesForDeletion(listOf(file))
                }
                advanceAfterDecision(item, SortDecision.DELETE)
            }
            return
        }

        val media = item.mediaItem ?: return
        val nextIndex = state.currentIndex + 1
        val isComplete = nextIndex >= state.queue.size
        val nextMediaId = state.queue.getOrNull(nextIndex)?.mediaItem?.id

        undoStack.addLast(
            UndoEntry(
                itemId = item.id,
                mediaId = media.id,
                previousIndex = state.currentIndex,
                decision = decision
            )
        )
        if (undoStack.size > 50) undoStack.removeFirst()

        val nextReviewed = (state.sessionReviewedCount + 1).coerceAtMost(state.queue.size)
        bannerTokenCounter++

        _uiState.value = state.copy(
            currentIndex = nextIndex,
            sessionReviewedCount = nextReviewed,
            sessionKeptCount = state.sessionKeptCount + if (decision == SortDecision.KEEP) 1 else 0,
            sessionDeletedCount = state.sessionDeletedCount + if (decision == SortDecision.DELETE) 1 else 0,
            canUndo = true,
            isDeckComplete = isComplete,
            videoPositionMsById = state.videoPositionMsById - item.id,
            lastUndoBanner = UndoBannerState(
                itemId = item.id,
                displayName = item.displayName,
                decision = decision,
                token = bannerTokenCounter
            )
        )

        viewModelScope.launch {
            repository.recordDecision(
                item = media,
                decision = decision,
                scope = state.scope,
                nextIndex = nextIndex,
                reviewedCount = nextReviewed,
                totalCount = state.queue.size,
                nextMediaId = nextMediaId,
                isCompleted = isComplete
            )
        }
    }

    private fun advanceAfterDecision(item: SwipeItem, decision: SortDecision) {
        val state = _uiState.value
        val nextIndex = state.currentIndex + 1
        val isComplete = nextIndex >= state.queue.size
        val nextReviewed = (state.sessionReviewedCount + 1).coerceAtMost(state.queue.size)
        bannerTokenCounter++

        undoStack.addLast(
            UndoEntry(
                itemId = item.id,
                mediaId = null,
                previousIndex = state.currentIndex,
                decision = decision
            )
        )
        if (undoStack.size > 50) undoStack.removeFirst()

        _uiState.value = state.copy(
            currentIndex = nextIndex,
            sessionReviewedCount = nextReviewed,
            sessionKeptCount = state.sessionKeptCount + if (decision == SortDecision.KEEP) 1 else 0,
            sessionDeletedCount = state.sessionDeletedCount + if (decision == SortDecision.DELETE) 1 else 0,
            canUndo = true,
            isDeckComplete = isComplete,
            pendingFileDelete = null,
            videoPositionMsById = state.videoPositionMsById - item.id,
            lastUndoBanner = UndoBannerState(
                itemId = item.id,
                displayName = item.displayName,
                decision = decision,
                token = bannerTokenCounter
            )
        )
    }

    fun dismissPendingFileDelete(status: String? = null) {
        val state = _uiState.value
        _uiState.value = state.copy(
            pendingFileDelete = null,
            statusMessage = status,
            snapBackNonce = state.snapBackNonce + 1
        )
    }

    suspend fun confirmSafFileDelete(file: DeviceFileItem, swipeItem: SwipeItem): Boolean {
        val res = repository.deleteSafFiles(listOf(file))
        return if (res.deletedUris.isNotEmpty()) {
            removeFileItemAndAdvance(swipeItem)
            repository.refreshFilesIndex()
            true
        } else {
            dismissPendingFileDelete("Could not delete ${file.name}. Permission may be missing.")
            false
        }
    }

    fun onMediaStoreFileDeleteConfirmed(swipeItem: SwipeItem) {
        removeFileItemAndAdvance(swipeItem)
        viewModelScope.launch { repository.refreshFilesIndex() }
    }

    fun onMediaStoreFileDeleteCancelled(message: String = "Deletion cancelled. File kept.") {
        dismissPendingFileDelete(message)
    }

    private fun removeFileItemAndAdvance(item: SwipeItem) {
        val state = _uiState.value
        val updatedQueue = state.queue.filterNot { it.id == item.id }
        val nextIndex = state.currentIndex.coerceAtMost(updatedQueue.size)
        _uiState.value = state.copy(
            queue = updatedQueue,
            currentIndex = nextIndex,
            sessionReviewedCount = state.sessionReviewedCount + 1,
            sessionDeletedCount = state.sessionDeletedCount + 1,
            isDeckComplete = updatedQueue.isNotEmpty() && nextIndex >= updatedQueue.size,
            pendingFileDelete = null,
            videoPositionMsById = state.videoPositionMsById - item.id,
            statusMessage = "Deleted ${item.displayName}."
        )
    }

    fun isSafFile(item: SwipeItem): Boolean = item.fileItem?.source == FileSource.SAF

    fun consumeStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }

    fun consumeUndoEntrance(token: Long) {
        val current = _uiState.value.undoEntrance
        if (current != null && current.token == token) {
            _uiState.value = _uiState.value.copy(undoEntrance = null)
        }
    }

    fun undo() {
        val state = _uiState.value
        if (state.scope.isFileScope) {
            val entry = undoStack.removeLastOrNull() ?: return
            val restoreIndex = entry.previousIndex.coerceIn(0, state.queue.size)
            val restoredItem = state.queue.getOrNull(restoreIndex)
            val restoredId = restoredItem?.id ?: entry.itemId
            if (entry.decision == SortDecision.DELETE) {
                restoredItem?.fileItem?.let { f ->
                    viewModelScope.launch {
                        repository.removePendingFileDeletions(listOf(f.id))
                    }
                }
            }
            val nextKept = if (entry.decision == SortDecision.KEEP) {
                (state.sessionKeptCount - 1).coerceAtLeast(0)
            } else {
                state.sessionKeptCount
            }
            val nextDeleted = if (entry.decision == SortDecision.DELETE) {
                (state.sessionDeletedCount - 1).coerceAtLeast(0)
            } else {
                state.sessionDeletedCount
            }
            undoEntranceTokenCounter++
            _uiState.value = state.copy(
                currentIndex = restoreIndex,
                sessionReviewedCount = (state.sessionReviewedCount - 1).coerceAtLeast(0),
                sessionKeptCount = nextKept,
                sessionDeletedCount = nextDeleted,
                canUndo = undoStack.isNotEmpty(),
                isDeckComplete = false,
                lastUndoBanner = null,
                undoEntrance = UndoEntranceState(
                    itemId = restoredId,
                    fromDecision = entry.decision,
                    token = undoEntranceTokenCounter
                )
            )
            return
        }

        viewModelScope.launch {
            val undoneMediaId = repository.undoLastAction(state.scope) ?: return@launch
            val entry = if (undoStack.lastOrNull()?.mediaId == undoneMediaId) {
                undoStack.removeLast()
            } else {
                null
            }
            val restoreIndex = entry?.previousIndex
                ?: state.queue.indexOfFirst { it.mediaItem?.id == undoneMediaId }.takeIf { it >= 0 }
                ?: (state.currentIndex - 1).coerceAtLeast(0)

            val restoredId = state.queue.getOrNull(restoreIndex)?.id ?: "media:$undoneMediaId"
            val fromDecision = entry?.decision ?: SortDecision.DELETE

            val nextKept = if (entry?.decision == SortDecision.KEEP) {
                (state.sessionKeptCount - 1).coerceAtLeast(0)
            } else {
                state.sessionKeptCount
            }
            val nextDeleted = if (entry?.decision == SortDecision.DELETE) {
                (state.sessionDeletedCount - 1).coerceAtLeast(0)
            } else {
                state.sessionDeletedCount
            }
            val nextReviewed = (state.sessionReviewedCount - 1).coerceAtLeast(0)
            undoEntranceTokenCounter++

            _uiState.value = state.copy(
                currentIndex = restoreIndex,
                sessionReviewedCount = nextReviewed,
                sessionKeptCount = nextKept,
                sessionDeletedCount = nextDeleted,
                canUndo = undoStack.isNotEmpty() || restoreIndex > 0,
                isDeckComplete = false,
                lastUndoBanner = null,
                undoEntrance = UndoEntranceState(
                    itemId = restoredId,
                    fromDecision = fromDecision,
                    token = undoEntranceTokenCounter
                )
            )

            repository.updateSessionProgress(
                scope = state.scope,
                currentIndex = restoreIndex,
                reviewedCount = nextReviewed,
                totalCount = state.queue.size,
                lastMediaId = state.queue.getOrNull(restoreIndex)?.mediaItem?.id,
                isCompleted = false
            )
        }
    }

    fun dismissUndoBanner() {
        _uiState.value = _uiState.value.copy(lastUndoBanner = null)
    }

    fun restartScope() {
        val state = _uiState.value
        undoStack.clear()
        if (state.scope.isFileScope) {
            loadScope(state.scope, forceReload = true)
            return
        }
        _uiState.value = state.copy(
            currentIndex = 0,
            sessionReviewedCount = 0,
            sessionKeptCount = 0,
            sessionDeletedCount = 0,
            canUndo = false,
            isDeckComplete = false,
            videoPositionMsById = emptyMap(),
            lastUndoBanner = null
        )
        viewModelScope.launch {
            repository.updateSessionProgress(
                scope = state.scope,
                currentIndex = 0,
                reviewedCount = 0,
                totalCount = state.queue.size,
                lastMediaId = state.queue.firstOrNull()?.mediaItem?.id,
                isCompleted = false
            )
        }
    }

    class Factory(
        private val repository: SiftRepository,
        private val initialScope: SortScope
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SortViewModel(repository, initialScope) as T
        }
    }
}

package com.sift.gallery.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sift.gallery.domain.model.DuplicateGroup
import com.sift.gallery.domain.model.DuplicateScanProgress
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.repository.SiftRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DuplicatesUiState(
    val isScanning: Boolean = false,
    val hasScanned: Boolean = false,
    val scanProgress: DuplicateScanProgress = DuplicateScanProgress(),
    val groups: List<DuplicateGroup> = emptyList(),
    val selectedIdsByGroup: Map<String, Set<Long>> = emptyMap(),
    val statusBanner: String? = null,
    val error: String? = null
) {
    val totalSelectedCount: Int get() = selectedIdsByGroup.values.sumOf { it.size }
    val allSelectedItems: List<MediaItem>
        get() = groups.flatMap { group ->
            val sel = selectedIdsByGroup[group.key].orEmpty()
            group.items.filter { it.id in sel }
        }
}

class DuplicatesViewModel(private val repository: SiftRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(DuplicatesUiState())
    val uiState: StateFlow<DuplicatesUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            repository.mediaItems.collect { liveItems ->
                val state = _uiState.value
                if (state.groups.isEmpty()) return@collect
                val liveIds = liveItems.mapTo(HashSet(liveItems.size)) { it.id }
                val prunedGroups = state.groups.mapNotNull { group ->
                    val remaining = group.items.filter { it.id in liveIds }
                    if (remaining.size < 2) {
                        null
                    } else {
                        val recommended = remaining.firstOrNull { it.id == group.recommendedKeepId }
                            ?: remaining.first()
                        val totalBytes = remaining.sumOf { it.sizeBytes }
                        group.copy(
                            items = remaining,
                            recommendedKeepId = recommended.id,
                            totalSizeBytes = totalBytes,
                            reclaimableBytes = (totalBytes - recommended.sizeBytes).coerceAtLeast(0L)
                        )
                    }
                }
                if (prunedGroups != state.groups) {
                    val validGroupKeys = prunedGroups.mapTo(HashSet()) { it.key }
                    val cleanedSelection = state.selectedIdsByGroup
                        .filterKeys { it in validGroupKeys }
                        .mapValues { (key, selected) ->
                            val itemIds = prunedGroups.first { it.key == key }.items.mapTo(HashSet()) { it.id }
                            selected.intersect(itemIds)
                        }
                    _uiState.value = state.copy(
                        groups = prunedGroups,
                        selectedIdsByGroup = cleanedSelection
                    )
                }
            }
        }
    }

    fun startScan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.value = DuplicatesUiState(
                isScanning = true,
                scanProgress = DuplicateScanProgress(
                    fraction = 0.02f,
                    statusText = "Preparing full-gallery scan..."
                )
            )
            runCatching {
                repository.findDuplicates { progress ->
                    _uiState.value = _uiState.value.copy(scanProgress = progress)
                }
            }.onSuccess { found ->
                val initialSelection = found.associate { group ->
                    val nonRecommended = group.items
                        .filter { it.id != group.recommendedKeepId }
                        .mapTo(HashSet()) { it.id }
                    group.key to nonRecommended
                }
                _uiState.value = DuplicatesUiState(
                    isScanning = false,
                    hasScanned = true,
                    scanProgress = DuplicateScanProgress(
                        fraction = 1f,
                        scannedCount = _uiState.value.scanProgress.totalCount,
                        totalCount = _uiState.value.scanProgress.totalCount,
                        groupsFound = found.size,
                        statusText = if (found.isEmpty()) "No duplicates found" else "Scan complete"
                    ),
                    groups = found,
                    selectedIdsByGroup = initialSelection
                )
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) {
                    _uiState.value = _uiState.value.copy(
                        isScanning = false,
                        statusBanner = "Scan cancelled."
                    )
                } else {
                    _uiState.value = DuplicatesUiState(
                        isScanning = false,
                        hasScanned = true,
                        error = err.localizedMessage ?: "Duplicate scan did not finish."
                    )
                }
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        _uiState.value = _uiState.value.copy(
            isScanning = false,
            statusBanner = "Scan cancelled."
        )
    }

    fun toggleItemSelection(groupKey: String, mediaId: Long) {
        val currentMap = _uiState.value.selectedIdsByGroup.toMutableMap()
        val currentSet = currentMap[groupKey].orEmpty().toMutableSet()
        if (mediaId in currentSet) currentSet.remove(mediaId) else currentSet.add(mediaId)
        currentMap[groupKey] = currentSet
        _uiState.value = _uiState.value.copy(selectedIdsByGroup = currentMap)
    }

    fun selectAllInGroup(groupKey: String) {
        val group = _uiState.value.groups.firstOrNull { it.key == groupKey } ?: return
        val currentMap = _uiState.value.selectedIdsByGroup.toMutableMap()
        currentMap[groupKey] = group.items.mapTo(HashSet()) { it.id }
        _uiState.value = _uiState.value.copy(selectedIdsByGroup = currentMap)
    }

    fun selectRecommendedExtras(groupKey: String) {
        val group = _uiState.value.groups.firstOrNull { it.key == groupKey } ?: return
        val currentMap = _uiState.value.selectedIdsByGroup.toMutableMap()
        currentMap[groupKey] = group.items
            .filter { it.id != group.recommendedKeepId }
            .mapTo(HashSet()) { it.id }
        _uiState.value = _uiState.value.copy(selectedIdsByGroup = currentMap)
    }

    fun clearGroupSelection(groupKey: String) {
        val currentMap = _uiState.value.selectedIdsByGroup.toMutableMap()
        currentMap[groupKey] = emptySet()
        _uiState.value = _uiState.value.copy(selectedIdsByGroup = currentMap)
    }

    fun keepPreferredAndDismissGroup(group: DuplicateGroup) {
        val selected = _uiState.value.selectedIdsByGroup[group.key].orEmpty()
        val toKeep = group.items.filter { it.id !in selected }
        viewModelScope.launch {
            if (toKeep.isNotEmpty()) {
                repository.keepDuplicateItems(toKeep, scopeKey = "duplicates")
            }
            val updated = _uiState.value.groups.filterNot { it.key == group.key }
            val updatedSelection = _uiState.value.selectedIdsByGroup - group.key
            _uiState.value = _uiState.value.copy(
                groups = updated,
                selectedIdsByGroup = updatedSelection,
                statusBanner = "Kept ${toKeep.size} photo(s) untouched."
            )
        }
    }

    fun queueSelectedInGroup(group: DuplicateGroup) {
        val selectedIds = _uiState.value.selectedIdsByGroup[group.key].orEmpty()
        val toDelete = group.items.filter { it.id in selectedIds }
        if (toDelete.isEmpty()) return
        val toKeep = group.items.filter { it.id !in selectedIds }
        viewModelScope.launch {
            repository.markItemsForDeletion(toDelete, scopeKey = "duplicates")
            if (toKeep.isNotEmpty()) {
                repository.keepDuplicateItems(toKeep, scopeKey = "duplicates")
            }
            val updated = _uiState.value.groups.filterNot { it.key == group.key }
            val updatedSelection = _uiState.value.selectedIdsByGroup - group.key
            val copyNoun = if (toDelete.size == 1) "copy" else "copies"
            _uiState.value = _uiState.value.copy(
                groups = updated,
                selectedIdsByGroup = updatedSelection,
                statusBanner = "Queued ${toDelete.size} $copyNoun for review."
            )
        }
    }

    fun onDirectDeleteCompleted(removedIds: Set<Long>) {
        if (removedIds.isEmpty()) return
        val copyNoun = if (removedIds.size == 1) "copy" else "copies"
        _uiState.value = _uiState.value.copy(
            statusBanner = "Removed ${removedIds.size} duplicate $copyNoun."
        )
    }

    fun consumeBanner() {
        _uiState.value = _uiState.value.copy(statusBanner = null)
    }

    override fun onCleared() {
        scanJob?.cancel()
        super.onCleared()
    }

    class Factory(private val repository: SiftRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DuplicatesViewModel(repository) as T
        }
    }
}

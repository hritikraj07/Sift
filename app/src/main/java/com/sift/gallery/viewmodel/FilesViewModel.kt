package com.sift.gallery.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.FileCategory
import com.sift.gallery.domain.model.FileSortBy
import com.sift.gallery.domain.model.FileSource
import com.sift.gallery.domain.model.FileViewMode
import com.sift.gallery.domain.model.SafFolder
import com.sift.gallery.domain.model.SafFolderNavigationNode
import com.sift.gallery.media.FilesDataSource
import com.sift.gallery.repository.SiftRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FilesBrowserState(
    val activeTreeUri: String? = null,
    val activeFolderName: String = "",
    val breadcrumbs: List<SafFolderNavigationNode> = emptyList(),
    val directoryItems: List<DeviceFileItem> = emptyList(),
    val isLoadingDirectory: Boolean = false
)

data class FilesUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val selectedCategory: FileCategory = FileCategory.ALL,
    val sortBy: FileSortBy = FileSortBy.DATE,
    val sortAscending: Boolean = false,
    val viewMode: FileViewMode = FileViewMode.LIST,
    val selectionMode: Boolean = false,
    val selectedFileIds: Set<String> = emptySet(),
    val categoryCounts: Map<FileCategory, Int> = emptyMap(),
    val allFiles: List<DeviceFileItem> = emptyList(),
    val displayedFiles: List<DeviceFileItem> = emptyList(),
    val safFolders: List<SafFolder> = emptyList(),
    val browserState: FilesBrowserState = FilesBrowserState(),
    val detailItem: DeviceFileItem? = null,
    val statusBanner: String? = null,
    val setupDismissed: Boolean = false
) {
    val isBrowsingFolder: Boolean get() = browserState.activeTreeUri != null
    val hasRevokedFolders: Boolean get() = safFolders.any { !it.isAccessible }
    val showAccessSetup: Boolean
        get() = !isLoading &&
            !isBrowsingFolder &&
            safFolders.isEmpty() &&
            allFiles.isEmpty() &&
            !setupDismissed
    val selectedItems: List<DeviceFileItem>
        get() {
            val source = if (isBrowsingFolder) browserState.directoryItems else allFiles
            return source.filter { it.id in selectedFileIds && !it.isDirectory }
        }
    val selectedTotalBytes: Long get() = selectedItems.sumOf { it.sizeBytes }
    val canDeleteSelected: Boolean get() = selectedItems.any { it.canDelete }
    val allVisibleSelected: Boolean
        get() {
            val visible = (if (isBrowsingFolder) browserState.directoryItems else displayedFiles)
                .filterNot { it.isDirectory }
            return visible.isNotEmpty() && visible.all { it.id in selectedFileIds }
        }
}

class FilesViewModel(private val repository: SiftRepository) : ViewModel() {

    private val queryParams = MutableStateFlow(QueryParams())
    private val browserState = MutableStateFlow(FilesBrowserState())
    private val selectionState = MutableStateFlow(SelectionState())
    private val detailItem = MutableStateFlow<DeviceFileItem?>(null)
    private val statusBanner = MutableStateFlow<String?>(null)
    private val setupDismissed = MutableStateFlow(false)

    private data class QueryParams(
        val searchQuery: String = "",
        val isSearchActive: Boolean = false,
        val category: FileCategory = FileCategory.ALL,
        val sortBy: FileSortBy = FileSortBy.DATE,
        val sortAscending: Boolean = false,
        val viewMode: FileViewMode = FileViewMode.LIST
    )

    private data class SelectionState(
        val active: Boolean = false,
        val ids: Set<String> = emptySet()
    )

    val uiState: StateFlow<FilesUiState> = combine(
        combine(
            repository.deviceFiles,
            repository.isLoadingFiles,
            repository.filesError,
            repository.safFoldersFlow
        ) { files, loading, err, folders ->
            DataTuple(files, loading, err, folders)
        },
        queryParams,
        browserState,
        selectionState,
        combine(detailItem, statusBanner, setupDismissed) { detail, banner, dismissed ->
            Triple(detail, banner, dismissed)
        }
    ) { data, params, browser, selection, detailTriple ->
        val counts = FileCategory.entries.associateWith { category ->
            if (category == FileCategory.ALL) {
                data.files.size
            } else {
                data.files.count { FilesDataSource.matchesCategory(it, category) }
            }
        }

        val filtered = data.files
            .asSequence()
            .filter { FilesDataSource.matchesCategory(it, params.category) }
            .filter { file ->
                val q = params.searchQuery.trim()
                q.isEmpty() ||
                    file.name.contains(q, ignoreCase = true) ||
                    file.folderName.contains(q, ignoreCase = true) ||
                    file.extension.contains(q, ignoreCase = true)
            }
            .toList()
            .sortFiles(params.sortBy, params.sortAscending)

        val sortedBrowser = browser.copy(
            directoryItems = browser.directoryItems
                .filter { item ->
                    val q = params.searchQuery.trim()
                    q.isEmpty() || item.name.contains(q, ignoreCase = true)
                }
                .let { items ->
                    val dirs = items.filter { it.isDirectory }
                    val files = items.filter { !it.isDirectory }.sortFiles(params.sortBy, params.sortAscending)
                    dirs + files
                }
        )

        FilesUiState(
            isLoading = data.isLoading,
            error = data.error,
            searchQuery = params.searchQuery,
            isSearchActive = params.isSearchActive,
            selectedCategory = params.category,
            sortBy = params.sortBy,
            sortAscending = params.sortAscending,
            viewMode = params.viewMode,
            selectionMode = selection.active,
            selectedFileIds = selection.ids,
            categoryCounts = counts,
            allFiles = data.files,
            displayedFiles = filtered,
            safFolders = data.folders,
            browserState = sortedBrowser,
            detailItem = detailTriple.first,
            statusBanner = detailTriple.second,
            setupDismissed = detailTriple.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FilesUiState(isLoading = true))

    private data class DataTuple(
        val files: List<DeviceFileItem>,
        val isLoading: Boolean,
        val error: String?,
        val folders: List<SafFolder>
    )

    fun refresh() {
        viewModelScope.launch {
            repository.refreshFilesIndex()
            val active = browserState.value
            if (active.activeTreeUri != null) {
                loadDirectory(
                    treeUri = active.activeTreeUri,
                    parentDocId = active.breadcrumbs.lastOrNull()?.documentId,
                    folderLabel = active.activeFolderName
                )
            }
        }
    }

    fun setSearchActive(active: Boolean) {
        queryParams.value = queryParams.value.copy(
            isSearchActive = active,
            searchQuery = if (active) queryParams.value.searchQuery else ""
        )
    }

    fun setSearchQuery(query: String) {
        queryParams.value = queryParams.value.copy(searchQuery = query)
    }

    fun selectCategory(category: FileCategory) {
        // Preserve multi-file selection across category switches.
        queryParams.value = queryParams.value.copy(category = category)
    }

    fun dismissAccessSetup() {
        setupDismissed.value = true
    }

    fun onFolderRemoved(treeUri: String) {
        if (browserState.value.activeTreeUri == treeUri) {
            exitFolderBrowser()
        }
    }

    fun setSortBy(sortBy: FileSortBy) {
        val cur = queryParams.value
        val nextAsc = if (cur.sortBy == sortBy) !cur.sortAscending else (sortBy == FileSortBy.NAME)
        queryParams.value = cur.copy(sortBy = sortBy, sortAscending = nextAsc)
    }

    fun toggleViewMode() {
        val cur = queryParams.value
        val next = if (cur.viewMode == FileViewMode.LIST) FileViewMode.GRID else FileViewMode.LIST
        queryParams.value = cur.copy(viewMode = next)
    }

    fun toggleSelectionMode() {
        val cur = selectionState.value
        selectionState.value = if (cur.active) {
            SelectionState(active = false, ids = emptySet())
        } else {
            SelectionState(active = true, ids = emptySet())
        }
    }

    fun startSelectionWith(file: DeviceFileItem) {
        if (file.isDirectory) return
        selectionState.value = SelectionState(active = true, ids = setOf(file.id))
    }

    fun toggleFileSelected(file: DeviceFileItem) {
        if (file.isDirectory) return
        val cur = selectionState.value.ids.toMutableSet()
        if (file.id in cur) cur.remove(file.id) else cur.add(file.id)
        selectionState.value = SelectionState(active = cur.isNotEmpty() || selectionState.value.active, ids = cur)
    }

    fun toggleSelectAllVisible() {
        val current = uiState.value
        val visibleIds = (if (current.isBrowsingFolder) current.browserState.directoryItems else current.displayedFiles)
            .filterNot { it.isDirectory }
            .mapTo(HashSet()) { it.id }
        if (visibleIds.isEmpty()) return
        val curIds = selectionState.value.ids.toMutableSet()
        if (visibleIds.all { it in curIds }) {
            curIds.removeAll(visibleIds)
        } else {
            curIds.addAll(visibleIds)
        }
        selectionState.value = SelectionState(active = true, ids = curIds)
    }

    fun selectAllVisible() {
        val current = uiState.value
        val source = if (current.isBrowsingFolder) current.browserState.directoryItems else current.displayedFiles
        val ids = source.filterNot { it.isDirectory }.mapTo(HashSet()) { it.id }
        selectionState.value = SelectionState(active = true, ids = selectionState.value.ids + ids)
    }

    fun deselectAll() {
        selectionState.value = selectionState.value.copy(ids = emptySet())
    }

    fun clearSelection() {
        selectionState.value = SelectionState(active = false, ids = emptySet())
    }

    fun openSafFolderRoot(folder: SafFolder) {
        clearSelection()
        browserState.value = FilesBrowserState(
            activeTreeUri = folder.treeUri,
            activeFolderName = folder.displayName,
            breadcrumbs = listOf(
                SafFolderNavigationNode(
                    documentId = "",
                    uri = folder.treeUri,
                    title = folder.displayName
                )
            ),
            isLoadingDirectory = true
        )
        loadDirectory(folder.treeUri, parentDocId = null, folderLabel = folder.displayName)
    }

    fun openSubfolder(dir: DeviceFileItem) {
        val activeTree = browserState.value.activeTreeUri ?: return
        val crumbs = browserState.value.breadcrumbs + SafFolderNavigationNode(
            documentId = dir.relativePath,
            uri = dir.uri,
            title = dir.name
        )
        clearSelection()
        browserState.value = browserState.value.copy(
            breadcrumbs = crumbs,
            isLoadingDirectory = true
        )
        loadDirectory(activeTree, parentDocId = dir.relativePath, folderLabel = dir.name)
    }

    fun navigateBreadcrumb(index: Int) {
        val cur = browserState.value
        val tree = cur.activeTreeUri ?: return
        if (index < 0) {
            exitFolderBrowser()
            return
        }
        val targetCrumbs = cur.breadcrumbs.take(index + 1)
        val node = targetCrumbs.lastOrNull() ?: return
        clearSelection()
        browserState.value = cur.copy(breadcrumbs = targetCrumbs, isLoadingDirectory = true)
        loadDirectory(
            treeUri = tree,
            parentDocId = node.documentId.ifBlank { null },
            folderLabel = node.title
        )
    }

    fun exitFolderBrowser() {
        clearSelection()
        browserState.value = FilesBrowserState()
    }

    private fun loadDirectory(treeUri: String, parentDocId: String?, folderLabel: String) {
        viewModelScope.launch {
            val items = repository.listSafDirectory(
                treeUri = treeUri,
                parentDocumentId = parentDocId?.ifBlank { null },
                folderLabel = folderLabel
            )
            browserState.value = browserState.value.copy(
                directoryItems = items,
                isLoadingDirectory = false
            )
        }
    }

    fun showFileDetails(file: DeviceFileItem) {
        detailItem.value = file
    }

    fun dismissFileDetails() {
        detailItem.value = null
    }

    fun keepSelectedFiles() {
        val items = uiState.value.selectedItems
        keepFiles(items)
    }

    fun keepFiles(items: List<DeviceFileItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            repository.keepFiles(items)
            val keptIds = items.mapTo(HashSet()) { it.id }
            if (browserState.value.activeTreeUri != null) {
                browserState.value = browserState.value.copy(
                    directoryItems = browserState.value.directoryItems.map {
                        if (it.id in keptIds) it.copy(isKept = true) else it
                    }
                )
            }
            detailItem.value = detailItem.value?.let { d ->
                if (d.id in keptIds) d.copy(isKept = true) else d
            }
            clearSelection()
            statusBanner.value = null
        }
    }

    suspend fun deleteFilesSafPart(items: List<DeviceFileItem>): Pair<Int, List<String>> {
        val safItems = items.filter { it.source == FileSource.SAF }
        if (safItems.isEmpty()) return 0 to emptyList()
        val result = repository.deleteSafFiles(safItems)
        if (result.deletedUris.isNotEmpty()) {
            refresh()
        }
        return result.deletedUris.size to result.failedNames
    }

    fun postStatus(message: String) {
        statusBanner.value = message
    }

    fun consumeStatus() {
        statusBanner.value = null
    }

    private fun List<DeviceFileItem>.sortFiles(sortBy: FileSortBy, ascending: Boolean): List<DeviceFileItem> {
        val comparator = when (sortBy) {
            FileSortBy.NAME -> compareBy<DeviceFileItem> { it.name.lowercase() }
            FileSortBy.SIZE -> compareBy<DeviceFileItem> { it.sizeBytes }.thenBy { it.name.lowercase() }
            FileSortBy.DATE -> compareBy<DeviceFileItem> { it.lastModifiedMs }.thenBy { it.name.lowercase() }
        }
        return if (ascending) sortedWith(comparator) else sortedWith(comparator.reversed())
    }

    class Factory(private val repository: SiftRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FilesViewModel(repository) as T
        }
    }
}

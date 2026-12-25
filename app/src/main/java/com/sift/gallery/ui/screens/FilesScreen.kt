package com.sift.gallery.ui.screens

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import com.sift.gallery.R
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.FileCategory
import com.sift.gallery.domain.model.FileSortBy
import com.sift.gallery.domain.model.FileSource
import com.sift.gallery.domain.model.FileViewMode
import com.sift.gallery.domain.model.PermissionAccessState
import com.sift.gallery.domain.model.SafFolder
import com.sift.gallery.domain.model.SortScope
import com.sift.gallery.domain.model.StorageOverview
import com.sift.gallery.ui.components.EmptyStateCard
import com.sift.gallery.ui.components.LoadingStateView
import com.sift.gallery.ui.theme.LocalReduceMotion
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils
import com.sift.gallery.viewmodel.FilesUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
    uiState: FilesUiState,
    audioPermissionState: PermissionAccessState,
    storageOverview: StorageOverview,
    onRequestAudioPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onAddSafFolder: () -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onRefresh: () -> Unit,
    onSetSearchActive: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (FileCategory) -> Unit,
    onSetSortBy: (FileSortBy) -> Unit,
    onToggleViewMode: () -> Unit,
    onToggleSelectionMode: () -> Unit,
    onStartSelectionWith: (DeviceFileItem) -> Unit,
    onToggleFileSelected: (DeviceFileItem) -> Unit,
    onSelectAllVisible: () -> Unit,
    onDeselectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenSafFolderRoot: (SafFolder) -> Unit,
    onOpenSubfolder: (DeviceFileItem) -> Unit,
    onNavigateBreadcrumb: (Int) -> Unit,
    onExitFolderBrowser: () -> Unit,
    onShowFileDetails: (DeviceFileItem) -> Unit,
    onDismissFileDetails: () -> Unit,
    onOpenFile: (DeviceFileItem) -> Unit,
    onShareFiles: (List<DeviceFileItem>) -> Unit,
    onKeepFiles: (List<DeviceFileItem>) -> Unit,
    onDeleteFiles: (List<DeviceFileItem>) -> Unit,
    onSwipeFiles: (SortScope) -> Unit,
    onDismissBanner: () -> Unit
) {
    val colors = LocalSiftColors.current
    val reduceMotion = LocalReduceMotion.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var pendingConfirmDelete by remember { mutableStateOf<List<DeviceFileItem>?>(null) }

    val activeItems = if (uiState.isBrowsingFolder) {
        uiState.browserState.directoryItems
    } else {
        uiState.displayedFiles
    }
    val swipeScope = remember(
        uiState.isBrowsingFolder,
        uiState.browserState.activeTreeUri,
        uiState.browserState.activeFolderName,
        uiState.selectedCategory
    ) {
        val treeUri = uiState.browserState.activeTreeUri
        if (uiState.isBrowsingFolder && treeUri != null) {
            SortScope.FilesFolder(
                treeUri = treeUri,
                folderName = uiState.browserState.activeFolderName.ifBlank { "Folder" }
            )
        } else if (uiState.selectedCategory != FileCategory.ALL) {
            SortScope.FilesCategory(uiState.selectedCategory)
        } else {
            SortScope.FilesAll
        }
    }
    val canSwipe = activeItems.any { !it.isDirectory }
    val showSelectionDock = uiState.selectedItems.isNotEmpty()
    val listBottomPad = if (showSelectionDock) 178.dp else 112.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Title + Search + Sort + Grid/List + Selection mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.isBrowsingFolder) {
                            uiState.browserState.activeFolderName.ifBlank { "Folder" }
                        } else {
                            "Files"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val totalAccessible = uiState.categoryCounts[FileCategory.ALL] ?: 0
                    Text(
                        text = if (uiState.isBrowsingFolder) {
                            "${FormatUtils.formatCount(activeItems.size, "item")} in connected folder"
                        } else {
                            FormatUtils.formatCount(totalAccessible, "accessible file")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.heroCardMuted
                    )
                }

                IconButton(
                    onClick = { onSetSearchActive(!uiState.isSearchActive) },
                    modifier = Modifier.semantics { contentDescription = "Search files" }
                ) {
                    Icon(
                        painter = painterResource(
                            if (uiState.isSearchActive) R.drawable.ic_close else R.drawable.ic_search
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.semantics { contentDescription = "Sort files" }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sort),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        FileSortBy.entries.forEach { option ->
                            val isSelected = uiState.sortBy == option
                            val dirLabel = if (isSelected) {
                                if (uiState.sortAscending) " (Asc)" else " (Desc)"
                            } else {
                                ""
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${option.label}$dirLabel",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) colors.accentText else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSetSortBy(option)
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleViewMode,
                    modifier = Modifier.semantics {
                        contentDescription = if (uiState.viewMode == FileViewMode.LIST) {
                            "Switch to grid view"
                        } else {
                            "Switch to list view"
                        }
                    }
                ) {
                    Icon(
                        painter = painterResource(
                            if (uiState.viewMode == FileViewMode.LIST) R.drawable.ic_grid else R.drawable.ic_list
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                IconButton(
                    onClick = onToggleSelectionMode,
                    modifier = Modifier.semantics { contentDescription = "Toggle multi-select" }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_select_all),
                        contentDescription = null,
                        tint = if (uiState.selectionMode) colors.accent else MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            AnimatedVisibility(visible = uiState.isSearchActive) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    placeholder = { Text("Search name, folder, or extension") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 10.dp)
                )
            }

            AnimatedVisibility(visible = uiState.selectionMode) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceSoft,
                    border = BorderStroke(1.dp, colors.subtleDivider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${uiState.selectedItems.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.heroCardContent,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onSelectAllVisible) {
                            Text("Select all")
                        }
                        TextButton(onClick = onDeselectAll) {
                            Text("Deselect all")
                        }
                        TextButton(onClick = onClearSelection) {
                            Text("Done")
                        }
                    }
                }
            }

            AnimatedVisibility(visible = uiState.statusBanner != null) {
                uiState.statusBanner?.let { banner ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.heroCardBackground,
                        border = BorderStroke(1.dp, colors.subtleDivider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = banner,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.heroCardContent,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissBanner) {
                                Text("OK")
                            }
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = uiState.viewMode,
                transitionSpec = {
                    val ms = if (reduceMotion) 0 else 180
                    fadeIn(animationSpec = androidx.compose.animation.core.tween(ms)) togetherWith
                        fadeOut(animationSpec = androidx.compose.animation.core.tween(ms))
                },
                label = "filesViewModeTransition",
                modifier = Modifier.weight(1f)
            ) { mode ->
                if (mode == FileViewMode.LIST) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = listBottomPad),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "files_header_block", contentType = "files_header") {
                            FilesHeaderSection(
                                uiState = uiState,
                                audioPermissionState = audioPermissionState,
                                storageOverview = storageOverview,
                                onRequestAudioPermission = onRequestAudioPermission,
                                onOpenAppSettings = onOpenAppSettings,
                                onAddSafFolder = onAddSafFolder,
                                onRemoveSafFolder = onRemoveSafFolder,
                                onSelectCategory = onSelectCategory,
                                onOpenSafFolderRoot = onOpenSafFolderRoot,
                                onNavigateBreadcrumb = onNavigateBreadcrumb,
                                onExitFolderBrowser = onExitFolderBrowser,
                                canSwipe = canSwipe,
                                onSwipeClick = { onSwipeFiles(swipeScope) }
                            )
                        }

                        if (uiState.isLoading || (uiState.isBrowsingFolder && uiState.browserState.isLoadingDirectory)) {
                            item(key = "files_loading", contentType = "state") {
                                LoadingStateView(message = "Reading accessible files...")
                            }
                        } else if (uiState.error != null) {
                            item(key = "files_error", contentType = "state") {
                                EmptyStateCard(
                                    title = "Could not load files",
                                    message = uiState.error,
                                    iconRes = R.drawable.ic_warning,
                                    actionLabel = "Retry",
                                    onAction = onRefresh
                                )
                            }
                        } else if (activeItems.isEmpty()) {
                            item(key = "files_empty", contentType = "state") {
                                FilesEmptySection(
                                    uiState = uiState,
                                    onAddSafFolder = onAddSafFolder,
                                    onExitFolderBrowser = onExitFolderBrowser
                                )
                            }
                        } else {
                            items(
                                items = activeItems,
                                key = { it.id },
                                contentType = { "file_row" }
                            ) { item ->
                                FileListRow(
                                    item = item,
                                    selectionMode = uiState.selectionMode,
                                    isSelected = item.id in uiState.selectedFileIds,
                                    onClick = {
                                        when {
                                            item.isDirectory -> onOpenSubfolder(item)
                                            uiState.selectionMode -> onToggleFileSelected(item)
                                            else -> onShowFileDetails(item)
                                        }
                                    },
                                    onLongClick = {
                                        if (!item.isDirectory) {
                                            onStartSelectionWith(item)
                                        }
                                    }
                                )
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 152.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = listBottomPad),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(
                            key = "files_header_block_grid",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "files_header"
                        ) {
                            FilesHeaderSection(
                                uiState = uiState,
                                audioPermissionState = audioPermissionState,
                                storageOverview = storageOverview,
                                onRequestAudioPermission = onRequestAudioPermission,
                                onOpenAppSettings = onOpenAppSettings,
                                onAddSafFolder = onAddSafFolder,
                                onRemoveSafFolder = onRemoveSafFolder,
                                onSelectCategory = onSelectCategory,
                                onOpenSafFolderRoot = onOpenSafFolderRoot,
                                onNavigateBreadcrumb = onNavigateBreadcrumb,
                                onExitFolderBrowser = onExitFolderBrowser,
                                canSwipe = canSwipe,
                                onSwipeClick = { onSwipeFiles(swipeScope) }
                            )
                        }

                        if (uiState.isLoading || (uiState.isBrowsingFolder && uiState.browserState.isLoadingDirectory)) {
                            item(
                                key = "files_loading_grid",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "state"
                            ) {
                                LoadingStateView(message = "Reading accessible files...")
                            }
                        } else if (uiState.error != null) {
                            item(
                                key = "files_error_grid",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "state"
                            ) {
                                EmptyStateCard(
                                    title = "Could not load files",
                                    message = uiState.error,
                                    iconRes = R.drawable.ic_warning,
                                    actionLabel = "Retry",
                                    onAction = onRefresh
                                )
                            }
                        } else if (activeItems.isEmpty()) {
                            item(
                                key = "files_empty_grid",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "state"
                            ) {
                                FilesEmptySection(
                                    uiState = uiState,
                                    onAddSafFolder = onAddSafFolder,
                                    onExitFolderBrowser = onExitFolderBrowser
                                )
                            }
                        } else {
                            gridItems(
                                items = activeItems,
                                key = { it.id },
                                contentType = { "file_grid_card" }
                            ) { item ->
                                FileGridCard(
                                    item = item,
                                    selectionMode = uiState.selectionMode,
                                    isSelected = item.id in uiState.selectedFileIds,
                                    onClick = {
                                        when {
                                            item.isDirectory -> onOpenSubfolder(item)
                                            uiState.selectionMode -> onToggleFileSelected(item)
                                            else -> onShowFileDetails(item)
                                        }
                                    },
                                    onLongClick = {
                                        if (!item.isDirectory) {
                                            onStartSelectionWith(item)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Multi-select bottom action bar resting cleanly above FloatingBottomNav
        AnimatedVisibility(
            visible = showSelectionDock,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${uiState.selectedItems.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.heroCardContent
                        )
                        Text(
                            text = FormatUtils.formatBytes(uiState.selectedTotalBytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.heroCardMuted
                        )
                    }
                    OutlinedButton(
                        onClick = { onKeepFiles(uiState.selectedItems) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Keep")
                    }
                    OutlinedButton(
                        onClick = { onShareFiles(uiState.selectedItems) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Share")
                    }
                    Button(
                        onClick = { pendingConfirmDelete = uiState.selectedItems },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.deleteColor,
                            contentColor = colors.deleteOnFill
                        )
                    ) {
                        Text("Delete")
                    }
                }
            }
        }
    }

    // Single-file inspection & action sheet
    uiState.detailItem?.let { item ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissFileDetails,
            sheetState = sheetState,
            containerColor = colors.heroCardBackground
        ) {
            FileDetailsSheetContent(
                item = item,
                onOpen = {
                    onDismissFileDetails()
                    onOpenFile(item)
                },
                onShare = {
                    onDismissFileDetails()
                    onShareFiles(listOf(item))
                },
                onKeep = {
                    onKeepFiles(listOf(item))
                    onDismissFileDetails()
                },
                onDelete = {
                    onDismissFileDetails()
                    pendingConfirmDelete = listOf(item)
                }
            )
        }
    }

    // Explicit deletion confirmation dialog
    pendingConfirmDelete?.let { targets ->
        val totalBytes = targets.sumOf { it.sizeBytes }
        val hasSaf = targets.any { it.source == FileSource.SAF }
        val hasMediaStore = targets.any { it.source == FileSource.MEDIASTORE }
        val detailNote = buildString {
            append("Remove ${targets.size} file")
            if (targets.size != 1) append("s")
            append(" (${FormatUtils.formatBytes(totalBytes)})?")
            if (hasSaf && hasMediaStore) {
                append("\n\nFolder files granted via SAF will be deleted immediately, and Android will ask before removing shared media items.")
            } else if (hasSaf) {
                append("\n\nFiles inside your connected SAF folder will be permanently deleted.")
            } else {
                append("\n\nAndroid will display a system confirmation before removing shared files.")
            }
        }
        AlertDialog(
            onDismissRequest = { pendingConfirmDelete = null },
            title = {
                Text(
                    text = if (targets.size == 1) "Delete ${targets.first().name}?" else "Delete ${targets.size} files?",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = detailNote,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    targets.take(3).forEach { file ->
                        Text(
                            text = "${file.name} (${FormatUtils.formatBytes(file.sizeBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.heroCardMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (targets.size > 3) {
                        Text(
                            text = "+ ${targets.size - 3} more",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.heroCardMuted
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmDelete = null
                        onDeleteFiles(targets)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.deleteColor,
                        contentColor = colors.deleteOnFill
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FilesHeaderSection(
    uiState: FilesUiState,
    audioPermissionState: PermissionAccessState,
    storageOverview: StorageOverview,
    onRequestAudioPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onAddSafFolder: () -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onSelectCategory: (FileCategory) -> Unit,
    onOpenSafFolderRoot: (SafFolder) -> Unit,
    onNavigateBreadcrumb: (Int) -> Unit,
    onExitFolderBrowser: () -> Unit,
    canSwipe: Boolean,
    onSwipeClick: () -> Unit
) {
    val colors = LocalSiftColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Real internal storage summary + Add folder CTA
        if (storageOverview.totalBytes > 0L) {
            val fraction = (storageOverview.usedBytes.toFloat() / storageOverview.totalBytes.toFloat())
                .coerceIn(0f, 1f)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${FormatUtils.formatBytes(storageOverview.usedBytes)} used of ${FormatUtils.formatBytes(storageOverview.totalBytes)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.heroCardContent
                            )
                            Text(
                                text = "${FormatUtils.formatBytes(storageOverview.availableBytes)} free on internal storage",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.heroCardMuted
                            )
                        }
                        OutlinedButton(
                            onClick = onAddSafFolder,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add_folder),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Folder", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = colors.accent,
                        trackColor = colors.surfaceSoft,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }
            }
        }

        // Honest Audio permission notice when Audio is not granted
        if (audioPermissionState != PermissionAccessState.FULL &&
            (uiState.selectedCategory == FileCategory.ALL || uiState.selectedCategory == FileCategory.AUDIO)
        ) {
            val denied = audioPermissionState == PermissionAccessState.DENIED
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceSoft,
                border = BorderStroke(1.dp, colors.subtleDivider)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_file_audio),
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (denied) "Audio permission turned off" else "Audio library needs access",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.heroCardContent
                        )
                        Text(
                            text = if (denied) {
                                "Open Settings to include audio files alongside documents and downloads."
                            } else {
                                "Allow audio permission to list music and voice recordings cleanly."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.heroCardMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = if (denied) onOpenAppSettings else onRequestAudioPermission
                    ) {
                        Text(if (denied) "Settings" else "Allow")
                    }
                }
            }
        }

        // Connected SAF folders strip
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Accessible Folders",
                style = MaterialTheme.typography.titleSmall,
                color = colors.heroCardMuted
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = uiState.safFolders,
                    key = { it.treeUri }
                ) { folder ->
                    val isActive = uiState.browserState.activeTreeUri == folder.treeUri
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isActive) MaterialTheme.colorScheme.primary else colors.heroCardBackground,
                        border = BorderStroke(
                            1.dp,
                            if (isActive) MaterialTheme.colorScheme.primary else colors.subtleDivider
                        ),
                        modifier = Modifier.clickable { onOpenSafFolderRoot(folder) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_folder),
                                contentDescription = null,
                                tint = if (isActive) MaterialTheme.colorScheme.onPrimary else colors.heroCardContent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isActive) MaterialTheme.colorScheme.onPrimary else colors.heroCardContent
                            )
                            if (isActive) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "Remove folder access",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onRemoveSafFolder(folder.treeUri) }
                                )
                            }
                        }
                    }
                }
                item(key = "add_saf_folder_chip") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceSoft,
                        border = BorderStroke(1.dp, colors.subtleDivider),
                        modifier = Modifier.clickable { onAddSafFolder() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add_folder),
                                contentDescription = null,
                                tint = colors.accentText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.safFolders.isEmpty()) "Grant Folder Access" else "Add Folder",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.heroCardContent
                            )
                        }
                    }
                }
            }
        }

        if (uiState.isBrowsingFolder) {
            // Breadcrumbs when inside a SAF folder
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "crumb_exit") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceSoft,
                        border = BorderStroke(1.dp, colors.subtleDivider),
                        modifier = Modifier.clickable(onClick = onExitFolderBrowser)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_back),
                                contentDescription = null,
                                tint = colors.heroCardContent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Categories",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.heroCardContent
                            )
                        }
                    }
                }
                items(
                    count = uiState.browserState.breadcrumbs.size,
                    key = { index -> "${uiState.browserState.breadcrumbs[index].uri}_$index" }
                ) { index ->
                    val node = uiState.browserState.breadcrumbs[index]
                    val isLast = index == uiState.browserState.breadcrumbs.lastIndex
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isLast) colors.heroCardBackground else colors.surfaceSoft,
                        border = BorderStroke(1.dp, if (isLast) colors.accent else colors.subtleDivider),
                        modifier = Modifier.clickable { onNavigateBreadcrumb(index) }
                    ) {
                        Text(
                            text = node.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.heroCardContent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
            if (canSwipe) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = uiState.browserState.activeFolderName.ifBlank { "Folder files" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = onSwipeClick,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_sort),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Swipe", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else {
            // File categories (All + 6 explicit categories with real counts)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Categories",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.heroCardMuted
                    )
                    if (uiState.selectedCategory != FileCategory.ALL) {
                        Text(
                            text = "Show All (${uiState.categoryCounts[FileCategory.ALL] ?: 0})",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accentText,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectCategory(FileCategory.ALL) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                val categoryCards = listOf(
                    FileCategory.DOCUMENTS,
                    FileCategory.PDFS,
                    FileCategory.DOWNLOADS,
                    FileCategory.AUDIO,
                    FileCategory.ARCHIVES,
                    FileCategory.OTHER
                )
                categoryCards.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { category ->
                            val isSelected = uiState.selectedCategory == category
                            val count = uiState.categoryCounts[category] ?: 0
                            CategoryTile(
                                category = category,
                                count = count,
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        onSelectCategory(FileCategory.ALL)
                                    } else {
                                        onSelectCategory(category)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.selectedCategory == FileCategory.ALL) {
                            "All accessible files"
                        } else {
                            uiState.selectedCategory.label
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${uiState.displayedFiles.size} shown",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.heroCardMuted
                    )
                }
                if (canSwipe) {
                    Button(
                        onClick = onSwipeClick,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_sort),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Swipe", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(
    category: FileCategory,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else colors.heroCardBackground,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else colors.subtleDivider
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(iconForCategory(category)),
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else colors.accentText,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else colors.heroCardContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = FormatUtils.formatCount(count, "item"),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                    } else {
                        colors.heroCardMuted
                    }
                )
            }
        }
    }
}

@Composable
private fun FileListRow(
    item: DeviceFileItem,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalSiftColors.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) colors.surfaceSoft else colors.heroCardBackground,
        border = BorderStroke(
            1.dp,
            if (isSelected) colors.accent else colors.subtleDivider
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileThumbnailBox(item = item, modifier = Modifier.size(44.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.heroCardContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (item.isDirectory) {
                        "Folder"
                    } else {
                        buildMetaLine(item)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.heroCardMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (selectionMode && !item.isDirectory) {
                SelectionCircle(isSelected = isSelected)
            } else if (item.isDirectory) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = "Open folder",
                    tint = colors.heroCardMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun FileGridCard(
    item: DeviceFileItem,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalSiftColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) colors.surfaceSoft else colors.heroCardBackground,
        border = BorderStroke(
            1.dp,
            if (isSelected) colors.accent else colors.subtleDivider
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.35f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceSoft),
                contentAlignment = Alignment.Center
            ) {
                FileThumbnailBox(item = item, modifier = Modifier.fillMaxSize())
                if (selectionMode && !item.isDirectory) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        SelectionCircle(isSelected = isSelected)
                    }
                }
            }
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.heroCardContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (item.isDirectory) {
                    "Folder"
                } else {
                    "${item.extension.uppercase().ifBlank { "FILE" }} - ${FormatUtils.formatBytes(item.sizeBytes)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.heroCardMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FileThumbnailBox(
    item: DeviceFileItem,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    val context = LocalContext.current
    val isPreviewableMedia = !item.isDirectory &&
        (item.mimeType.startsWith("image/") || item.mimeType.startsWith("video/"))

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceSoft),
        contentAlignment = Alignment.Center
    ) {
        if (isPreviewableMedia) {
            val request = remember(item.uri) {
                ImageRequest.Builder(context)
                    .data(item.uri)
                    .size(Size(256, 256))
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val iconRes = if (item.isDirectory) {
                R.drawable.ic_folder
            } else {
                iconForCategory(item.category)
            }
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (item.isDirectory) colors.accentText else colors.heroCardContent,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun SelectionCircle(isSelected: Boolean) {
    val colors = LocalSiftColors.current
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (isSelected) colors.accent else colors.heroCardBackground)
            .border(
                width = 1.5.dp,
                color = if (isSelected) colors.accent else colors.heroCardMuted,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = "Selected",
                tint = colors.deleteOnFill,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun FileDetailsSheetContent(
    item: DeviceFileItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onKeep: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalSiftColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FileThumbnailBox(item = item, modifier = Modifier.size(52.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.heroCardContent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.category.label} - ${FormatUtils.formatBytes(item.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.heroCardMuted
                )
            }
        }

        HorizontalDivider(color = colors.subtleDivider)

        DetailLine("Type", item.mimeType.ifBlank { item.extension.uppercase().ifBlank { "File" } })
        DetailLine("Folder", item.folderName)
        DetailLine(
            "Access",
            if (item.source == FileSource.SAF) "Connected folder (SAF)" else "Shared storage (MediaStore)"
        )
        DetailLine(
            "Modified",
            if (item.lastModifiedMs > 0L) FormatUtils.formatDateTime(item.lastModifiedMs) else "Unknown"
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onOpen,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_open_in_new),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open")
            }
            OutlinedButton(
                onClick = onShare,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onKeep,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.keepColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Keep untouched", color = colors.keepColor)
            }
            Button(
                onClick = onDelete,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.deleteColor,
                    contentColor = colors.deleteOnFill
                )
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_trash),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Delete")
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val colors = LocalSiftColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.heroCardMuted
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = colors.heroCardContent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FilesEmptySection(
    uiState: FilesUiState,
    onAddSafFolder: () -> Unit,
    onExitFolderBrowser: () -> Unit
) {
    when {
        uiState.searchQuery.isNotBlank() -> {
            EmptyStateCard(
                title = "No matching files",
                message = "Nothing matches \"${uiState.searchQuery.trim()}\" in this view.",
                iconRes = R.drawable.ic_search
            )
        }
        uiState.isBrowsingFolder -> {
            EmptyStateCard(
                title = "This folder is empty",
                message = "No readable files were returned by Android in this folder.",
                iconRes = R.drawable.ic_folder,
                actionLabel = "Back to Categories",
                onAction = onExitFolderBrowser
            )
        }
        uiState.selectedCategory != FileCategory.ALL -> {
            EmptyStateCard(
                title = "No ${uiState.selectedCategory.label.lowercase()} found",
                message = "Connect Downloads or Documents via Folder Access if your files live in a scoped directory.",
                iconRes = iconForCategory(uiState.selectedCategory),
                actionLabel = "Grant Folder Access",
                onAction = onAddSafFolder
            )
        }
        else -> {
            EmptyStateCard(
                title = "No accessible files yet",
                message = "Grant folder access to Downloads or Documents, or allow Audio permission to browse your device files safely.",
                iconRes = R.drawable.ic_nav_files,
                actionLabel = "Grant Folder Access",
                onAction = onAddSafFolder
            )
        }
    }
}

private fun iconForCategory(category: FileCategory): Int = when (category) {
    FileCategory.ALL -> R.drawable.ic_nav_files
    FileCategory.DOCUMENTS -> R.drawable.ic_file_doc
    FileCategory.PDFS -> R.drawable.ic_file_pdf
    FileCategory.DOWNLOADS -> R.drawable.ic_file_download
    FileCategory.AUDIO -> R.drawable.ic_file_audio
    FileCategory.ARCHIVES -> R.drawable.ic_file_archive
    FileCategory.OTHER -> R.drawable.ic_file_generic
}

private fun buildMetaLine(item: DeviceFileItem): String {
    val ext = item.extension.uppercase().ifBlank {
        item.mimeType.substringAfterLast('/').uppercase().ifBlank { "FILE" }
    }
    val size = FormatUtils.formatBytes(item.sizeBytes)
    val date = if (item.lastModifiedMs > 0L) {
        DateUtils.getRelativeTimeSpanString(
            item.lastModifiedMs,
            System.currentTimeMillis(),
            DateUtils.DAY_IN_MILLIS
        ).toString()
    } else {
        item.folderName
    }
    val source = if (item.source == FileSource.SAF) "SAF" else item.folderName
    return "$ext - $size - $date - $source"
}

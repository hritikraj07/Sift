package com.sift.gallery.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import com.sift.gallery.R
import com.sift.gallery.domain.model.DuplicateGroup
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.PermissionAccessState
import com.sift.gallery.ui.components.EmptyStateCard
import com.sift.gallery.ui.components.PermissionRequestCard
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils
import com.sift.gallery.viewmodel.DuplicatesUiState

@Composable
fun DuplicatesScreen(
    uiState: DuplicatesUiState,
    permissionState: PermissionAccessState,
    supportsTrash: Boolean,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onToggleItemSelection: (String, Long) -> Unit,
    onSelectAllInGroup: (String) -> Unit,
    onClearGroupSelection: (String) -> Unit,
    onKeepPreferredAndDismiss: (DuplicateGroup) -> Unit,
    onDeleteSelectedItems: (List<MediaItem>) -> Unit,
    onPreviewMedia: (MediaItem) -> Unit,
    onDismissBanner: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val colors = LocalSiftColors.current
    var pendingDeleteConfirm by remember { mutableStateOf<List<MediaItem>?>(null) }

    val hasGalleryAccess = permissionState == PermissionAccessState.FULL ||
        permissionState == PermissionAccessState.PARTIAL

    LaunchedEffect(hasGalleryAccess) {
        if (hasGalleryAccess && !uiState.hasScanned && !uiState.isScanning) {
            onStartScan()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Duplicates",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (uiState.groups.isNotEmpty() && !uiState.isScanning) {
                        val totalCopies = uiState.groups.sumOf { it.items.size }
                        val extraBytes = uiState.groups.sumOf { it.reclaimableBytes }
                        Text(
                            text = "${FormatUtils.formatCount(uiState.groups.size, "group")} · $totalCopies photos · ${FormatUtils.formatFileSizeDisplay(extraBytes)} extra",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.heroCardMuted
                        )
                    }
                }
                if (hasGalleryAccess) {
                    TextButton(
                        onClick = if (uiState.isScanning) onCancelScan else onStartScan
                    ) {
                        Text(if (uiState.isScanning) "Cancel" else "Rescan")
                    }
                }
            }

            AnimatedVisibility(visible = uiState.statusBanner != null) {
                uiState.statusBanner?.let { banner ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.heroCardBackground,
                        border = BorderStroke(1.dp, colors.subtleDivider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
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

            when {
                !hasGalleryAccess -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PermissionRequestCard(
                            accessState = permissionState,
                            onRequestPermission = onRequestPermission,
                            onOpenSettings = onOpenAppSettings
                        )
                    }
                }

                uiState.isScanning -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = colors.heroCardBackground,
                            border = BorderStroke(1.dp, colors.subtleDivider)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Scanning gallery",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.heroCardContent
                                )
                                LinearProgressIndicator(
                                    progress = { uiState.scanProgress.fraction.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = colors.accent,
                                    trackColor = colors.surfaceSoft,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${uiState.scanProgress.scannedCount} / ${uiState.scanProgress.totalCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.heroCardMuted
                                    )
                                    Text(
                                        text = FormatUtils.formatCount(uiState.scanProgress.groupsFound, "group"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.accentText
                                    )
                                }
                                OutlinedButton(
                                    onClick = onCancelScan,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }
                }

                uiState.error != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateCard(
                            title = "Scan stopped",
                            message = uiState.error,
                            iconRes = R.drawable.ic_warning,
                            actionLabel = "Retry",
                            onAction = onStartScan
                        )
                    }
                }

                uiState.groups.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateCard(
                            title = "No duplicates found",
                            message = "All accessible folders were scanned with no matching copies.",
                            iconRes = R.drawable.ic_cat_duplicates,
                            actionLabel = "Scan Again",
                            onAction = onStartScan
                        )
                    }
                }

                else -> {
                    val bottomSpace = if (uiState.totalSelectedCount > 0) 108.dp else 28.dp
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = bottomSpace
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = uiState.groups,
                            key = { it.key },
                            contentType = { "duplicate_group" }
                        ) { group ->
                            DuplicateGroupCard(
                                group = group,
                                selectedIds = uiState.selectedIdsByGroup[group.key].orEmpty(),
                                supportsTrash = supportsTrash,
                                onToggleItem = { mediaId -> onToggleItemSelection(group.key, mediaId) },
                                onSelectAll = { onSelectAllInGroup(group.key) },
                                onClearSelection = { onClearGroupSelection(group.key) },
                                onKeepPreferred = { onKeepPreferredAndDismiss(group) },
                                onDeleteSelectedInGroup = { targets -> pendingDeleteConfirm = targets },
                                onPreviewMedia = onPreviewMedia
                            )
                        }
                    }
                }
            }
        }

        // Essential bottom action bar for selected duplicates
        AnimatedVisibility(
            visible = uiState.totalSelectedCount > 0 && !uiState.isScanning,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            val selectedItems = uiState.allSelectedItems
            val selectedBytes = selectedItems.sumOf { it.sizeBytes }
            val copyNoun = if (selectedItems.size == 1) "copy" else "copies"
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedItems.size} $copyNoun selected",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.heroCardContent
                        )
                        Text(
                            text = FormatUtils.formatFileSizeDisplay(selectedBytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.heroCardMuted
                        )
                    }
                    Button(
                        onClick = { pendingDeleteConfirm = selectedItems },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.deleteColor,
                            contentColor = colors.deleteOnFill
                        )
                    ) {
                        Text(if (supportsTrash) "Trash" else "Delete")
                    }
                }
            }
        }
    }

    pendingDeleteConfirm?.let { targets ->
        val totalBytes = targets.sumOf { it.sizeBytes }
        val copyNoun = if (targets.size == 1) "copy" else "copies"
        AlertDialog(
            onDismissRequest = { pendingDeleteConfirm = null },
            title = {
                Text(
                    if (supportsTrash) {
                        "Move ${targets.size} $copyNoun to Trash?"
                    } else {
                        "Delete ${targets.size} $copyNoun?"
                    }
                )
            },
            text = {
                Text(
                    text = "${FormatUtils.formatFileSizeDisplay(totalBytes)} selected. Android will ask to confirm next.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteConfirm = null
                        onDeleteSelectedItems(targets)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.deleteColor,
                        contentColor = colors.deleteOnFill
                    )
                ) {
                    Text(if (supportsTrash) "Move to Trash" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteConfirm = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    selectedIds: Set<Long>,
    supportsTrash: Boolean,
    onToggleItem: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onKeepPreferred: () -> Unit,
    onDeleteSelectedInGroup: (List<MediaItem>) -> Unit,
    onPreviewMedia: (MediaItem) -> Unit
) {
    val colors = LocalSiftColors.current
    val selectedItems = group.items.filter { it.id in selectedIds }
    val allSelected = selectedIds.size == group.items.size && group.items.isNotEmpty()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.heroCardBackground,
        border = BorderStroke(1.dp, colors.subtleDivider)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${group.items.size} copies · ${FormatUtils.formatFileSizeDisplay(group.totalSizeBytes)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.heroCardContent,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = if (allSelected) onClearSelection else onSelectAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (allSelected) "Clear" else "Select all",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            // Show ALL matching copies (2, 3, 4, 5+) inside 2-column rows.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                group.items.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { item ->
                            DuplicateCopyTile(
                                item = item,
                                isPreferred = item.id == group.recommendedKeepId,
                                isSelected = item.id in selectedIds,
                                onToggleSelect = { onToggleItem(item.id) },
                                onPreview = { onPreviewMedia(item) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onKeepPreferred,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Keep Preferred", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(modifier = Modifier.weight(1f))
                if (selectedItems.isNotEmpty()) {
                    Button(
                        onClick = { onDeleteSelectedInGroup(selectedItems) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.deleteColor,
                            contentColor = colors.deleteOnFill
                        )
                    ) {
                        Text(
                            text = if (supportsTrash) "Trash (${selectedItems.size})" else "Delete (${selectedItems.size})",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicateCopyTile(
    item: MediaItem,
    isPreferred: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    val context = LocalContext.current
    val request = remember(item.contentUri) {
        ImageRequest.Builder(context)
            .data(item.contentUri)
            .size(Size(360, 360))
            .crossfade(true)
            .build()
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) colors.deleteSoftBg.copy(alpha = 0.45f) else colors.surfaceSoft,
        border = BorderStroke(
            width = if (isSelected || isPreferred) 1.5.dp else 1.dp,
            color = when {
                isSelected -> colors.deleteColor
                isPreferred -> colors.keepColor
                else -> colors.subtleDivider
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.1f)
                    .clickable(onClick = onPreview)
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isPreferred) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = colors.keepSoftBg
                    ) {
                        Text(
                            text = "Keep",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.keepColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleSelect)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = FormatUtils.formatFileSizeDisplay(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.heroCardContent,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.deleteColor else colors.heroCardBackground)
                        .border(
                            1.5.dp,
                            if (isSelected) colors.deleteColor else colors.heroCardMuted,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = "Selected",
                            tint = colors.deleteOnFill,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

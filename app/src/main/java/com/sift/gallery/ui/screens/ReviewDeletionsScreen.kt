package com.sift.gallery.ui.screens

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import coil3.video.videoFrameMillis
import com.sift.gallery.R
import com.sift.gallery.domain.model.PendingDeleteItem
import com.sift.gallery.domain.model.PendingFileDeleteItem
import com.sift.gallery.ui.components.EmptyStateCard
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils

private enum class ReviewTab {
    MEDIA,
    FILES
}

@Composable
fun ReviewDeletionsScreen(
    pendingItems: List<PendingDeleteItem>,
    pendingFileItems: List<PendingFileDeleteItem> = emptyList(),
    supportsTrash: Boolean,
    statusMessage: String?,
    onBack: () -> Unit,
    onPreviewItem: (PendingDeleteItem) -> Unit,
    onRestoreItem: (Long) -> Unit,
    onUndoAll: () -> Unit,
    onConfirmRemoval: (List<PendingDeleteItem>, Boolean) -> Unit,
    onPreviewFile: (PendingFileDeleteItem) -> Unit = {},
    onRestoreFile: (String) -> Unit = {},
    onUndoAllFiles: () -> Unit = {},
    onConfirmDeleteFiles: (List<PendingFileDeleteItem>) -> Unit = {},
    onDismissStatus: () -> Unit
) {
    val colors = LocalSiftColors.current
    val context = LocalContext.current

    var activeTab by rememberSaveable {
        mutableStateOf(
            if (pendingItems.isEmpty() && pendingFileItems.isNotEmpty()) ReviewTab.FILES else ReviewTab.MEDIA
        )
    }
    LaunchedEffect(pendingItems.isEmpty(), pendingFileItems.isEmpty()) {
        if (activeTab == ReviewTab.MEDIA && pendingItems.isEmpty() && pendingFileItems.isNotEmpty()) {
            activeTab = ReviewTab.FILES
        } else if (activeTab == ReviewTab.FILES && pendingFileItems.isEmpty() && pendingItems.isNotEmpty()) {
            activeTab = ReviewTab.MEDIA
        }
    }

    var selectedMediaIds by remember { mutableStateOf(emptySet<Long>()) }
    var selectedFileKeys by remember { mutableStateOf(emptySet<String>()) }
    var preferTrash by rememberSaveable { mutableStateOf(supportsTrash) }
    var showUndoAllConfirm by remember { mutableStateOf(false) }
    var showDeleteFilesConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(pendingItems) {
        val validIds = pendingItems.mapTo(HashSet()) { it.mediaId }
        val kept = selectedMediaIds.intersect(validIds)
        selectedMediaIds = if (kept.isEmpty() && pendingItems.isNotEmpty() && selectedMediaIds.isEmpty()) {
            validIds
        } else {
            kept.ifEmpty { validIds }
        }
    }

    LaunchedEffect(pendingFileItems) {
        val validKeys = pendingFileItems.mapTo(HashSet()) { it.fileKey }
        val kept = selectedFileKeys.intersect(validKeys)
        selectedFileKeys = if (kept.isEmpty() && pendingFileItems.isNotEmpty() && selectedFileKeys.isEmpty()) {
            validKeys
        } else {
            kept.ifEmpty { validKeys }
        }
    }

    val selectedMediaItems = remember(pendingItems, selectedMediaIds) {
        pendingItems.filter { it.mediaId in selectedMediaIds }
    }
    val selectedMediaBytes = remember(selectedMediaItems) { selectedMediaItems.sumOf { it.sizeBytes } }
    val allMediaSelected = pendingItems.isNotEmpty() && selectedMediaIds.size == pendingItems.size

    val selectedFileItems = remember(pendingFileItems, selectedFileKeys) {
        pendingFileItems.filter { it.fileKey in selectedFileKeys }
    }
    val selectedFileBytes = remember(selectedFileItems) { selectedFileItems.sumOf { it.sizeBytes } }
    val allFilesSelected = pendingFileItems.isNotEmpty() && selectedFileKeys.size == pendingFileItems.size

    val totalQueuedCount = pendingItems.size + pendingFileItems.size
    val totalQueuedBytes = pendingItems.sumOf { it.sizeBytes } + pendingFileItems.sumOf { it.sizeBytes }
    val showTabSwitch = pendingItems.isNotEmpty() && pendingFileItems.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(46.dp),
                shape = CircleShape,
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Back",
                        tint = colors.heroCardContent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (activeTab == ReviewTab.FILES && !showTabSwitch) {
                        "Files selected for deletion"
                    } else {
                        "Review Deletions"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (totalQueuedCount == 0) {
                        "Queue is empty"
                    } else {
                        "${FormatUtils.formatCount(totalQueuedCount, "item")} queued (${FormatUtils.formatBytes(totalQueuedBytes)})"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.heroCardMuted
                )
            }
            if ((activeTab == ReviewTab.MEDIA && pendingItems.isNotEmpty()) ||
                (activeTab == ReviewTab.FILES && pendingFileItems.isNotEmpty())
            ) {
                TextButton(onClick = { showUndoAllConfirm = true }) {
                    Text(
                        text = if (activeTab == ReviewTab.FILES) "Cancel all" else "Undo All",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        if (statusMessage != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.heroCardContent,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissStatus,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "Dismiss message",
                            tint = colors.heroCardMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (totalQueuedCount == 0) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    title = "Nothing queued for deletion",
                    message = "Swipe left while sorting photos, videos, or files. Items wait here safely until you explicitly confirm.",
                    iconRes = R.drawable.ic_trash,
                    actionLabel = "Go Back",
                    onAction = onBack
                )
            }
            return@Column
        }

        if (showTabSwitch) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        ReviewTab.MEDIA to "Media (${pendingItems.size})",
                        ReviewTab.FILES to "Files (${pendingFileItems.size})"
                    ).forEach { (tab, label) ->
                        val active = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                                )
                                .clickable(role = Role.Tab) { activeTab = tab }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else colors.heroCardContent
                            )
                        }
                    }
                }
            }
        }

        if (activeTab == ReviewTab.FILES) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${selectedFileItems.size} selected (${FormatUtils.formatBytes(selectedFileBytes)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (allFilesSelected) "Deselect All" else "Select All",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) {
                            selectedFileKeys = if (allFilesSelected) {
                                emptySet()
                            } else {
                                pendingFileItems.mapTo(HashSet()) { it.fileKey }
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listItems(
                    items = pendingFileItems,
                    key = { it.fileKey }
                ) { file ->
                    val isSelected = file.fileKey in selectedFileKeys
                    PendingFileDeleteRow(
                        item = file,
                        isSelected = isSelected,
                        onToggleSelect = {
                            selectedFileKeys = if (isSelected) {
                                selectedFileKeys - file.fileKey
                            } else {
                                selectedFileKeys + file.fileKey
                            }
                        },
                        onPreview = { onPreviewFile(file) },
                        onKeep = {
                            selectedFileKeys = selectedFileKeys - file.fileKey
                            onRestoreFile(file.fileKey)
                        }
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "Original files stay untouched until you confirm permanent deletion below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.heroCardMuted
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { showDeleteFilesConfirm = true },
                        enabled = selectedFileItems.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.deleteColor,
                            contentColor = colors.deleteOnFill
                        )
                    ) {
                        Text(
                            text = "Delete ${FormatUtils.formatCount(selectedFileItems.size, "File")} Permanently",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${selectedMediaItems.size} selected (${FormatUtils.formatBytes(selectedMediaBytes)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (allMediaSelected) "Deselect All" else "Select All",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) {
                            selectedMediaIds = if (allMediaSelected) {
                                emptySet()
                            } else {
                                pendingItems.mapTo(HashSet()) { it.mediaId }
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            if (supportsTrash) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.heroCardBackground,
                    border = BorderStroke(1.dp, colors.subtleDivider)
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val options = listOf(true to "Move to Trash", false to "Delete Permanently")
                        options.forEach { (isTrash, label) ->
                            val active = preferTrash == isTrash
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                                    )
                                    .clickable(role = Role.Tab) { preferTrash = isTrash }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else colors.heroCardContent
                                )
                            }
                        }
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = 16.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = pendingItems,
                    key = { it.mediaId },
                    contentType = { "pending_item" }
                ) { item ->
                    val isSelected = item.mediaId in selectedMediaIds
                    PendingDeleteTile(
                        item = item,
                        isSelected = isSelected,
                        context = context,
                        onToggleSelect = {
                            selectedMediaIds = if (isSelected) {
                                selectedMediaIds - item.mediaId
                            } else {
                                selectedMediaIds + item.mediaId
                            }
                        },
                        onPreview = { onPreviewItem(item) },
                        onRestore = {
                            selectedMediaIds = selectedMediaIds - item.mediaId
                            onRestoreItem(item.mediaId)
                        }
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = if (preferTrash && supportsTrash) {
                            "Android will ask to move these items to Trash (recoverable for 30 days)."
                        } else {
                            "Android will ask to permanently delete these items. This cannot be undone."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.heroCardMuted
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onConfirmRemoval(selectedMediaItems, preferTrash && supportsTrash) },
                        enabled = selectedMediaItems.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.deleteColor,
                            contentColor = colors.deleteOnFill
                        )
                    ) {
                        Text(
                            text = if (preferTrash && supportsTrash) {
                                "Move ${FormatUtils.formatCount(selectedMediaItems.size, "Item")} to Trash"
                            } else {
                                "Delete ${FormatUtils.formatCount(selectedMediaItems.size, "Item")} Permanently"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    }
                }
            }
        }
    }

    if (showUndoAllConfirm) {
        val isFiles = activeTab == ReviewTab.FILES
        AlertDialog(
            onDismissRequest = { showUndoAllConfirm = false },
            title = { Text(if (isFiles) "Cancel file cleanup?" else "Clear deletion queue?") },
            text = {
                val count = if (isFiles) pendingFileItems.size else pendingItems.size
                Text("All ${FormatUtils.formatCount(count, "item")} will be kept without deleting anything.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUndoAllConfirm = false
                        if (isFiles) {
                            selectedFileKeys = emptySet()
                            onUndoAllFiles()
                        } else {
                            selectedMediaIds = emptySet()
                            onUndoAll()
                        }
                    }
                ) {
                    Text("Keep All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUndoAllConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteFilesConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteFilesConfirm = false },
            title = { Text("Delete ${FormatUtils.formatCount(selectedFileItems.size, "file")} permanently?") },
            text = {
                Text(
                    "This removes ${FormatUtils.formatBytes(selectedFileBytes)} from your device. This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteFilesConfirm = false
                        onConfirmDeleteFiles(selectedFileItems)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.deleteColor,
                        contentColor = colors.deleteOnFill
                    )
                ) {
                    Text("Delete permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFilesConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PendingFileDeleteRow(
    item: PendingFileDeleteItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onKeep: () -> Unit
) {
    val colors = LocalSiftColors.current
    val context = LocalContext.current
    val isVisual = item.mimeType.startsWith("image/") || item.mimeType.startsWith("video/")
    val iconRes = when {
        item.extension == "pdf" || item.mimeType == "application/pdf" -> R.drawable.ic_file_pdf
        item.mimeType.startsWith("audio/") -> R.drawable.ic_file_audio
        item.extension in setOf("zip", "rar", "7z", "tar", "gz") -> R.drawable.ic_file_archive
        item.extension in setOf("doc", "docx", "txt", "md", "rtf", "odt") -> R.drawable.ic_file_doc
        else -> R.drawable.ic_file_generic
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggleSelect),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) colors.surfaceSoft else colors.heroCardBackground,
        border = BorderStroke(1.dp, if (isSelected) colors.deleteColor else colors.subtleDivider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceSoft)
                    .clickable(onClick = onPreview),
                contentAlignment = Alignment.Center
            ) {
                if (isVisual) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(item.uri)
                            .size(Size(160, 160))
                            .crossfade(true)
                            .build(),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.heroCardContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        item.extension.uppercase().takeIf { it.isNotBlank() } ?: "FILE",
                        FormatUtils.formatFileSizeDisplay(item.sizeBytes),
                        item.folderName.takeIf { it.isNotBlank() }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.heroCardMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onKeep) {
                Text("Keep", color = colors.keepColor)
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.deleteColor else colors.heroCardBackground)
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) colors.deleteColor else colors.heroCardMuted,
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
    }
}

@Composable
private fun PendingDeleteTile(
    item: PendingDeleteItem,
    isSelected: Boolean,
    context: android.content.Context,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onRestore: () -> Unit
) {
    val colors = LocalSiftColors.current
    val request = remember(item.contentUri, item.isVideo) {
        ImageRequest.Builder(context)
            .data(item.contentUri)
            .size(300)
            .apply { if (item.isVideo) videoFrameMillis(500L) }
            .crossfade(100)
            .build()
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    color = if (isSelected) colors.deleteColor else colors.subtleDivider,
                    shape = RoundedCornerShape(14.dp)
                )
                .background(colors.surfaceSoft)
                .clickable(role = Role.Button, onClick = onPreview)
        ) {
            AsyncImage(
                model = request,
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.deleteColor else Color.Black.copy(alpha = 0.56f))
                    .clickable(role = Role.Checkbox, onClick = onToggleSelect)
                    .semantics {
                        contentDescription = if (isSelected) "Deselect ${item.displayName}" else "Select ${item.displayName}"
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = colors.deleteOnFill,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(role = Role.Button, onClick = onRestore)
                    .semantics { contentDescription = "Keep ${item.displayName}" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_restore),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            if (item.isVideo && item.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = FormatUtils.formatDuration(item.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
        Text(
            text = item.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = FormatUtils.formatBytes(item.sizeBytes),
            style = MaterialTheme.typography.labelSmall,
            color = colors.heroCardMuted,
            maxLines = 1
        )
    }
}

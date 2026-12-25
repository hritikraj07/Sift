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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import coil3.video.videoFrameMillis
import com.sift.gallery.R
import com.sift.gallery.domain.model.PendingDeleteItem
import com.sift.gallery.ui.components.EmptyStateCard
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils

@Composable
fun ReviewDeletionsScreen(
    pendingItems: List<PendingDeleteItem>,
    supportsTrash: Boolean,
    statusMessage: String?,
    onBack: () -> Unit,
    onPreviewItem: (PendingDeleteItem) -> Unit,
    onRestoreItem: (Long) -> Unit,
    onUndoAll: () -> Unit,
    onConfirmRemoval: (List<PendingDeleteItem>, Boolean) -> Unit,
    onDismissStatus: () -> Unit
) {
    val colors = LocalSiftColors.current
    val context = LocalContext.current

    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var preferTrash by rememberSaveable { mutableStateOf(supportsTrash) }
    var showUndoAllConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(pendingItems) {
        val validIds = pendingItems.mapTo(HashSet()) { it.mediaId }
        val kept = selectedIds.intersect(validIds)
        selectedIds = if (kept.isEmpty() && pendingItems.isNotEmpty() && selectedIds.isEmpty()) {
            validIds
        } else {
            kept.ifEmpty { validIds }
        }
    }

    val selectedItems = remember(pendingItems, selectedIds) {
        pendingItems.filter { it.mediaId in selectedIds }
    }
    val selectedBytes = remember(selectedItems) { selectedItems.sumOf { it.sizeBytes } }
    val allSelected = pendingItems.isNotEmpty() && selectedIds.size == pendingItems.size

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
                    text = "Review Deletions",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (pendingItems.isEmpty()) {
                        "Queue is empty"
                    } else {
                        "${FormatUtils.formatCount(pendingItems.size, "item")} queued (${FormatUtils.formatBytes(pendingItems.sumOf { it.sizeBytes })})"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.heroCardMuted
                )
            }
            if (pendingItems.isNotEmpty()) {
                TextButton(onClick = { showUndoAllConfirm = true }) {
                    Text(
                        text = "Undo All",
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

        if (pendingItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    title = "Nothing queued for deletion",
                    message = "Swipe left while sorting photos or videos. Items wait here until you confirm with Android.",
                    iconRes = R.drawable.ic_trash,
                    actionLabel = "Go Back",
                    onAction = onBack
                )
            }
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${selectedItems.size} selected (${FormatUtils.formatBytes(selectedBytes)})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = if (allSelected) "Deselect All" else "Select All",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) {
                        selectedIds = if (allSelected) {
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
                val isSelected = item.mediaId in selectedIds
                PendingDeleteTile(
                    item = item,
                    isSelected = isSelected,
                    context = context,
                    onToggleSelect = {
                        selectedIds = if (isSelected) {
                            selectedIds - item.mediaId
                        } else {
                            selectedIds + item.mediaId
                        }
                    },
                    onPreview = { onPreviewItem(item) },
                    onRestore = {
                        selectedIds = selectedIds - item.mediaId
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
                    onClick = { onConfirmRemoval(selectedItems, preferTrash && supportsTrash) },
                    enabled = selectedItems.isNotEmpty(),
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
                            "Move ${FormatUtils.formatCount(selectedItems.size, "Item")} to Trash"
                        } else {
                            "Delete ${FormatUtils.formatCount(selectedItems.size, "Item")} Permanently"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }
        }
    }

    if (showUndoAllConfirm) {
        AlertDialog(
            onDismissRequest = { showUndoAllConfirm = false },
            title = { Text("Clear deletion queue?") },
            text = {
                Text("All ${FormatUtils.formatCount(pendingItems.size, "item")} will be restored without deleting anything.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUndoAllConfirm = false
                        selectedIds = emptySet()
                        onUndoAll()
                    }
                ) {
                    Text("Restore All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUndoAllConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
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

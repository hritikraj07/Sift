package com.sift.gallery.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sift.gallery.R
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.FileSource
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.PermissionAccessState
import com.sift.gallery.domain.model.SortDecision
import com.sift.gallery.domain.model.SwipeItem
import com.sift.gallery.domain.model.SwipeItemKind
import com.sift.gallery.domain.model.UndoDuration
import com.sift.gallery.domain.model.UserPreferences
import com.sift.gallery.ui.components.EmptyStateCard
import com.sift.gallery.ui.components.LoadingStateView
import com.sift.gallery.ui.components.PermissionRequestCard
import com.sift.gallery.ui.components.SwipeCardController
import com.sift.gallery.ui.components.SwipeTriggerDirection
import com.sift.gallery.ui.components.SwipeableMediaDeck
import com.sift.gallery.ui.theme.LocalReduceMotion
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.ui.theme.SiftInk
import com.sift.gallery.utils.FormatUtils
import com.sift.gallery.utils.MediaFeedback
import com.sift.gallery.viewmodel.SortUiState
import kotlinx.coroutines.delay

@Composable
fun SortScreen(
    uiState: SortUiState,
    permissionState: PermissionAccessState,
    preferences: UserPreferences,
    pendingDeleteCount: Int,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSaveVideoPosition: (String, Long) -> Unit,
    onDecision: (SortDecision) -> Unit,
    onConfirmFileDelete: (SwipeItem) -> Unit,
    onCancelFileDelete: () -> Unit,
    onUndo: () -> Unit,
    onUndoEntranceConsumed: (Long) -> Unit = {},
    onDismissUndoBanner: () -> Unit,
    onDismissStatus: () -> Unit,
    onRestartScope: () -> Unit,
    onOpenPhotoPreview: (MediaItem) -> Unit,
    onOpenDetails: (MediaItem) -> Unit,
    onOpenFileExternal: (DeviceFileItem) -> Unit,
    onOpenReviewDeletions: () -> Unit
) {
    val colors = LocalSiftColors.current
    val reduceMotion = LocalReduceMotion.current
    val view = LocalView.current
    val controller = remember { SwipeCardController() }
    val isFileMode = uiState.scope.isFileScope
    val hasAccess = isFileMode ||
        permissionState == PermissionAccessState.FULL ||
        permissionState == PermissionAccessState.PARTIAL

    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progress,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 240),
        label = "sortProgress"
    )

    val banner = uiState.lastUndoBanner
    LaunchedEffect(banner?.token, preferences.undoDuration) {
        if (banner != null && preferences.undoDuration != UndoDuration.MANUAL) {
            delay(preferences.undoDuration.timeoutMs)
            onDismissUndoBanner()
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            delay(3200L)
            onDismissStatus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = CircleShape,
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Back",
                        tint = colors.heroCardContent
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiState.scope.label,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hasAccess && !uiState.isLoading) {
                    Text(
                        text = if (uiState.queue.isEmpty()) {
                            "0 items"
                        } else {
                            "${FormatUtils.formatCount(uiState.remainingCount, "item")} left"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.heroCardMuted
                    )
                }
            }
            if (!isFileMode && pendingDeleteCount > 0) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = onOpenReviewDeletions),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.deleteColor
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_trash),
                            contentDescription = null,
                            tint = colors.deleteOnFill,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$pendingDeleteCount",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.deleteOnFill
                        )
                    }
                }
            }
        }

        if (hasAccess && uiState.queue.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.subtleDivider)
                ) {
                    if (animatedProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                Text(
                    text = "${uiState.currentIndex.coerceAtMost(uiState.queue.size)} / ${uiState.queue.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.heroCardMuted
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        when {
            !hasAccess -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PermissionRequestCard(
                        accessState = permissionState,
                        onRequestPermission = onRequestPermission,
                        onOpenSettings = onOpenAppSettings
                    )
                }
            }
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingStateView("Loading ${uiState.scope.label.lowercase()}...")
                }
            }
            uiState.queue.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        title = "Nothing to sort here",
                        message = if (isFileMode) {
                            "No accessible files found in ${uiState.scope.label}. Connect a folder in Files to browse more."
                        } else {
                            "No photos or videos match ${uiState.scope.label} with your current filter settings."
                        },
                        actionLabel = "Back",
                        onAction = onBack
                    )
                }
            }
            uiState.isDeckComplete -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = colors.heroCardBackground,
                        border = BorderStroke(1.dp, colors.subtleDivider)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = colors.keepColor,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "All caught up",
                                style = MaterialTheme.typography.displaySmall,
                                color = colors.heroCardContent
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Reviewed ${FormatUtils.formatCount(uiState.sessionReviewedCount, "item")} in ${uiState.scope.label}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.heroCardMuted
                            )
                            if (uiState.sessionKeptCount > 0 || uiState.sessionDeletedCount > 0) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SummaryPill(
                                        label = "Kept",
                                        value = "${uiState.sessionKeptCount}",
                                        modifier = Modifier.weight(1f)
                                    )
                                    SummaryPill(
                                        label = if (isFileMode) "Deleted" else "Marked delete",
                                        value = "${uiState.sessionDeletedCount}",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(22.dp))
                            if (!isFileMode && pendingDeleteCount > 0) {
                                Button(
                                    onClick = onOpenReviewDeletions,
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
                                        text = "Review ${FormatUtils.formatCount(pendingDeleteCount, "Deletion")}",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            OutlinedButton(
                                onClick = onRestartScope,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    text = "Sort Again",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.heroCardContent
                                )
                            }
                            if (uiState.canUndo) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = onUndo,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(
                                        text = "Undo Last Swipe",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.heroCardContent
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val current = uiState.currentItem
                if (current != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        SwipeableMediaDeck(
                            currentItem = current,
                            nextItem = uiState.nextItem,
                            initialVideoPositionMs = uiState.videoPositionMsById[current.id] ?: 0L,
                            snapBackNonce = uiState.snapBackNonce,
                            controller = controller,
                            reduceAnimations = reduceMotion,
                            onSaveVideoPosition = onSaveVideoPosition,
                            onDecision = { decision ->
                                if (decision == SortDecision.DELETE) {
                                    MediaFeedback.performSwipeDelete(
                                        view,
                                        preferences.hapticsEnabled,
                                        preferences.soundEnabled
                                    )
                                } else {
                                    MediaFeedback.performSwipeKeep(
                                        view,
                                        preferences.hapticsEnabled,
                                        preferences.soundEnabled
                                    )
                                }
                                onDecision(decision)
                            },
                            onOpenPhotoPreview = onOpenPhotoPreview,
                            onOpenDetails = onOpenDetails,
                            onOpenFileExternal = onOpenFileExternal,
                            undoEntrance = uiState.undoEntrance,
                            onUndoEntranceConsumed = onUndoEntranceConsumed
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val status = uiState.statusMessage
                        if (status != null || banner != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.navBarBackground,
                                border = BorderStroke(1.dp, colors.navBarBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val pillLabel = when {
                                        status != null -> status
                                        banner?.decision == SortDecision.DELETE -> "Queued for deletion"
                                        isFileMode -> null
                                        else -> "Undo available"
                                    }
                                    if (pillLabel != null) {
                                        Text(
                                            text = pillLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.navBarContent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (status == null) {
                                        Text(
                                            text = "Undo",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Black
                                            ),
                                            color = colors.navBarActiveChip,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable(role = Role.Button, onClick = onUndo)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = when (current.kind) {
                                    SwipeItemKind.VIDEO -> "Tap play to watch here · Swipe left/right"
                                    SwipeItemKind.AUDIO -> "Tap play to listen · Swipe left/right"
                                    SwipeItemKind.PDF -> "Scroll PDF pages · Swipe left/right"
                                    SwipeItemKind.TEXT -> "Scroll to read · Swipe left/right"
                                    SwipeItemKind.ARCHIVE -> "Scroll entries · Swipe left/right"
                                    SwipeItemKind.OTHER -> "Swipe left to delete · right to keep"
                                    SwipeItemKind.IMAGE -> "Pinch to zoom · Tap full · Swipe up details"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.heroCardMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp)
                            .padding(bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) {
                                    controller.swipe(SwipeTriggerDirection.LEFT)
                                }
                                .semantics {
                                    contentDescription = if (isFileMode) "Delete file" else "Mark for deletion"
                                },
                            shape = CircleShape,
                            color = colors.deleteColor,
                            shadowElevation = 3.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_trash),
                                    contentDescription = null,
                                    tint = colors.deleteOnFill,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .clickable(enabled = uiState.canUndo, role = Role.Button) {
                                    MediaFeedback.performLightTap(view, preferences.hapticsEnabled)
                                    onUndo()
                                }
                                .semantics { contentDescription = "Undo previous decision" },
                            shape = CircleShape,
                            color = if (uiState.canUndo) colors.heroCardBackground else colors.surfaceSoft,
                            border = BorderStroke(1.dp, colors.subtleDivider)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_undo),
                                    contentDescription = null,
                                    tint = if (uiState.canUndo) {
                                        colors.heroCardContent
                                    } else {
                                        colors.heroCardMuted.copy(alpha = 0.55f)
                                    },
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) {
                                    controller.swipe(SwipeTriggerDirection.RIGHT)
                                }
                                .semantics { contentDescription = "Keep item" },
                            shape = CircleShape,
                            color = colors.keepColor,
                            shadowElevation = 3.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = if (colors.isDark) SiftInk else Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Explicit confirmation dialog before deleting a file via swipe-left or Delete button.
    uiState.pendingFileDelete?.let { target ->
        val isSaf = target.fileItem?.source == FileSource.SAF
        AlertDialog(
            onDismissRequest = onCancelFileDelete,
            title = {
                Text(
                    text = "Delete ${target.displayName}?",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Text(
                    text = if (isSaf) {
                        "${FormatUtils.formatFileSizeDisplay(target.sizeBytes)} inside your connected folder will be permanently deleted."
                    } else {
                        "${FormatUtils.formatFileSizeDisplay(target.sizeBytes)}. Android will ask to confirm before removing this file."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmFileDelete(target) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.deleteColor,
                        contentColor = colors.deleteOnFill
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelFileDelete) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SummaryPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceSoft,
        border = BorderStroke(1.dp, colors.subtleDivider)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                color = colors.heroCardContent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.heroCardMuted
            )
        }
    }
}

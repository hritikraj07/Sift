package com.sift.gallery.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sift.gallery.R
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.PermissionAccessState
import com.sift.gallery.domain.model.SessionSummary
import com.sift.gallery.domain.model.SortScope
import com.sift.gallery.domain.model.ThemeMode
import com.sift.gallery.domain.model.UserPreferences
import com.sift.gallery.ui.components.CategoryBanner
import com.sift.gallery.ui.components.EmptyStateCard
import com.sift.gallery.ui.components.ErrorStateCard
import com.sift.gallery.ui.components.LightDarkThemeToggle
import com.sift.gallery.ui.components.LoadingStateView
import com.sift.gallery.ui.components.PartialAccessBanner
import com.sift.gallery.ui.components.PermissionRequestCard
import com.sift.gallery.ui.components.SiftLogo
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils

@Composable
fun HomeScreen(
    permissionState: PermissionAccessState,
    preferences: UserPreferences,
    mediaItems: List<MediaItem>,
    albumCount: Int,
    filesCount: Int,
    pendingDeleteCount: Int,
    pendingDeleteBytes: Long,
    activeSession: SessionSummary?,
    isLoading: Boolean,
    errorMessage: String?,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRetryLoad: () -> Unit,
    onStartSorting: (SortScope) -> Unit,
    onOpenAlbums: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenReviewDeletions: () -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val colors = LocalSiftColors.current
    val hasAccess = permissionState == PermissionAccessState.FULL ||
        permissionState == PermissionAccessState.PARTIAL
    val photoCount = mediaItems.count { !it.isVideo }
    val videoCount = mediaItems.count { it.isVideo }

    val systemDark = isSystemInDarkTheme()
    val isDarkActive = when (preferences.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 124.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SiftLogo()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LightDarkThemeToggle(
                        isDarkActive = isDarkActive,
                        onSelectDark = onToggleDarkTheme
                    )
                    Surface(
                        modifier = Modifier.size(42.dp),
                        shape = CircleShape,
                        color = colors.heroCardBackground,
                        border = BorderStroke(1.dp, colors.subtleDivider)
                    ) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                painter = painterResource(R.drawable.ic_nav_settings),
                                contentDescription = "Open settings",
                                tint = colors.heroCardContent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        if (!hasAccess) {
            item(key = "permission_gate", contentType = "permission") {
                PermissionRequestCard(
                    accessState = permissionState,
                    onRequestPermission = onRequestPermission,
                    onOpenSettings = onOpenAppSettings
                )
            }
        } else {
            if (permissionState == PermissionAccessState.PARTIAL) {
                item(key = "partial_banner", contentType = "banner") {
                    PartialAccessBanner(onManageAccess = onOpenAppSettings)
                }
            }

            if (isLoading && mediaItems.isEmpty()) {
                item(key = "loading", contentType = "state") {
                    LoadingStateView("Reading your gallery from MediaStore...")
                }
            } else if (errorMessage != null && mediaItems.isEmpty()) {
                item(key = "error", contentType = "state") {
                    ErrorStateCard(
                        title = "Could not load gallery",
                        message = errorMessage,
                        onRetry = onRetryLoad
                    )
                }
            } else if (mediaItems.isEmpty()) {
                item(key = "empty", contentType = "state") {
                    EmptyStateCard(
                        title = "No photos or videos found",
                        message = "Your accessible gallery is empty right now. Add media or refresh after granting access.",
                        actionLabel = "Refresh Gallery",
                        onAction = onRetryLoad
                    )
                }
            } else {
                item(key = "hero_card", contentType = "hero") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = colors.heroCardBackground,
                        border = BorderStroke(1.dp, colors.subtleDivider)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp)
                        ) {
                            Text(
                                text = "Your gallery needs a little sorting.",
                                style = MaterialTheme.typography.displaySmall,
                                color = colors.heroCardContent
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "One swipe at a time. Keep what matters.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.heroCardMuted
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "${FormatUtils.formatCount(photoCount, "photo")}  ${FormatUtils.formatCount(videoCount, "video")}",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.heroCardContent
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Button(
                                onClick = { onStartSorting(SortScope.Recents) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = "Start Swiping",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                            }
                        }
                    }
                }

                item(key = "cat_continue", contentType = "category") {
                    val hasResume = activeSession != null && !activeSession.isCompleted &&
                        activeSession.totalCount > activeSession.currentIndex
                    val remaining = if (hasResume) {
                        (activeSession.totalCount - activeSession.currentIndex).coerceAtLeast(0)
                    } else {
                        0
                    }
                    CategoryBanner(
                        title = "Continue Sorting",
                        subtitle = if (hasResume) {
                            "${activeSession.scopeLabel}: ${FormatUtils.formatCount(remaining, "item")} left"
                        } else {
                            "Resume from your newest media"
                        },
                        iconRes = R.drawable.ic_cat_continue,
                        badgeText = if (hasResume) "$remaining" else null,
                        onClick = {
                            val scope = if (hasResume) {
                                SortScope.fromKey(activeSession.scopeKey, activeSession.scopeLabel)
                            } else {
                                SortScope.Recents
                            }
                            onStartSorting(scope)
                        }
                    )
                }

                item(key = "cat_review", contentType = "category") {
                    CategoryBanner(
                        title = "Review Deletions",
                        subtitle = if (pendingDeleteCount > 0) {
                            "${FormatUtils.formatCount(pendingDeleteCount, "item")} queued (${FormatUtils.formatBytes(pendingDeleteBytes)})"
                        } else {
                            "Review items marked for deletion"
                        },
                        iconRes = R.drawable.ic_cat_review,
                        badgeText = if (pendingDeleteCount > 0) "$pendingDeleteCount" else null,
                        isAccentHighlight = pendingDeleteCount > 0,
                        onClick = onOpenReviewDeletions
                    )
                }

                item(key = "cat_duplicates", contentType = "category") {
                    CategoryBanner(
                        title = "Duplicate Photos",
                        subtitle = "Find identical and similar photos",
                        iconRes = R.drawable.ic_cat_duplicates,
                        onClick = onOpenDuplicates
                    )
                }

                item(key = "cat_recents", contentType = "category") {
                    CategoryBanner(
                        title = "Recents",
                        subtitle = "Sort newest photos and videos first",
                        iconRes = R.drawable.ic_cat_recents,
                        onClick = { onStartSorting(SortScope.Recents) }
                    )
                }

                item(key = "cat_albums", contentType = "category") {
                    CategoryBanner(
                        title = "Albums",
                        subtitle = "${FormatUtils.formatCount(albumCount, "album")} found on your device",
                        iconRes = R.drawable.ic_cat_albums,
                        onClick = onOpenAlbums
                    )
                }

                item(key = "cat_videos", contentType = "category") {
                    CategoryBanner(
                        title = "Videos",
                        subtitle = if (videoCount > 0) {
                            "${FormatUtils.formatCount(videoCount, "video")} to review"
                        } else {
                            "No videos found in accessible storage"
                        },
                        iconRes = R.drawable.ic_cat_videos,
                        badgeText = if (videoCount > 0) "$videoCount" else null,
                        onClick = { onStartSorting(SortScope.Videos) }
                    )
                }

                item(key = "cat_files", contentType = "category") {
                    CategoryBanner(
                        title = "Browse Files",
                        subtitle = if (filesCount > 0) {
                            "${FormatUtils.formatCount(filesCount, "accessible file")} indexed"
                        } else {
                            "Documents, PDFs, downloads, and folders"
                        },
                        iconRes = R.drawable.ic_nav_files,
                        badgeText = if (filesCount > 0) "$filesCount" else null,
                        onClick = onOpenFiles
                    )
                }
            }
        }
    }
}

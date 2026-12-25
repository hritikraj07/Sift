package com.sift.gallery.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.videoFrameMillis
import com.sift.gallery.R
import com.sift.gallery.domain.model.MediaAlbum
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.PendingDeleteItem
import com.sift.gallery.domain.model.PermissionAccessState
import com.sift.gallery.domain.model.SortScope
import com.sift.gallery.ui.components.EmptyStateCard
import com.sift.gallery.ui.components.ErrorStateCard
import com.sift.gallery.ui.components.LoadingStateView
import com.sift.gallery.ui.components.PartialAccessBanner
import com.sift.gallery.ui.components.PermissionRequestCard
import com.sift.gallery.ui.theme.LocalReduceMotion
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils

private enum class GalleryBrowseFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos")
}

@Composable
fun GalleryScreen(
    permissionState: PermissionAccessState,
    albums: List<MediaAlbum>,
    mediaItems: List<MediaItem>,
    pendingDeletions: List<PendingDeleteItem>,
    isLoading: Boolean,
    errorMessage: String?,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefresh: () -> Unit,
    onSortAlbum: (SortScope) -> Unit,
    onPreviewMedia: (MediaItem) -> Unit
) {
    val colors = LocalSiftColors.current
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val hasAccess = permissionState == PermissionAccessState.FULL ||
        permissionState == PermissionAccessState.PARTIAL

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var mediaFilter by rememberSaveable { mutableStateOf(GalleryBrowseFilter.ALL) }
    val pendingIds = remember(pendingDeletions) { pendingDeletions.mapTo(HashSet()) { it.mediaId } }

    val filteredMedia = remember(mediaItems, mediaFilter) {
        when (mediaFilter) {
            GalleryBrowseFilter.ALL -> mediaItems
            GalleryBrowseFilter.PHOTOS -> mediaItems.filter { !it.isVideo }
            GalleryBrowseFilter.VIDEOS -> mediaItems.filter { it.isVideo }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Gallery",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (hasAccess) {
                    Text(
                        text = if (selectedTab == 0) {
                            FormatUtils.formatCount(albums.size, "album")
                        } else {
                            FormatUtils.formatCount(filteredMedia.size, "item")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.heroCardMuted
                    )
                }
            }
            if (hasAccess) {
                IconButton(onClick = onRefresh) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = "Refresh gallery",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        if (!hasAccess) {
            PermissionRequestCard(
                accessState = permissionState,
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenAppSettings,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            return@Column
        }

        if (permissionState == PermissionAccessState.PARTIAL) {
            PartialAccessBanner(
                onManageAccess = onOpenAppSettings,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(14.dp),
            color = colors.heroCardBackground,
            border = BorderStroke(1.dp, colors.subtleDivider)
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Albums", "All Media").forEachIndexed { index, label ->
                    val active = selectedTab == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                            .clickable(role = Role.Tab) { selectedTab = index }
                            .padding(vertical = 10.dp),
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

        if (selectedTab == 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GalleryBrowseFilter.entries.forEach { option ->
                    FilterChip(
                        selected = mediaFilter == option,
                        onClick = { mediaFilter = option },
                        label = { Text(option.label, style = MaterialTheme.typography.labelLarge) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.heroCardBackground,
                            labelColor = colors.heroCardContent,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        border = BorderStroke(1.dp, colors.subtleDivider)
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(12.dp))
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(tween(if (reduceMotion) 0 else 180)) togetherWith
                    fadeOut(tween(if (reduceMotion) 0 else 120))
            },
            label = "galleryTabSwitch"
        ) { tabIdx ->
            when {
                isLoading && mediaItems.isEmpty() -> {
                    LoadingStateView("Loading albums and thumbnails...")
                }
                errorMessage != null && mediaItems.isEmpty() -> {
                    ErrorStateCard(
                        title = "Could not load media",
                        message = errorMessage,
                        onRetry = onRefresh,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                tabIdx == 0 && albums.isEmpty() -> {
                    EmptyStateCard(
                        title = "No albums found",
                        message = "Add photos or videos to your device and refresh to browse albums here.",
                        actionLabel = "Refresh",
                        onAction = onRefresh,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                tabIdx == 0 -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 124.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = albums,
                            key = { it.bucketId },
                            contentType = { "album" }
                        ) { album ->
                            AlbumCard(
                                album = album,
                                context = context,
                                onClick = { onSortAlbum(SortScope.Album(album.bucketId, album.name)) }
                            )
                        }
                    }
                }
                filteredMedia.isEmpty() -> {
                    EmptyStateCard(
                        title = "No matching items",
                        message = "No ${mediaFilter.label.lowercase()} were found in your accessible gallery.",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 2.dp,
                            bottom = 124.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = filteredMedia,
                            key = { it.id },
                            contentType = { if (it.isVideo) "video_thumb" else "photo_thumb" }
                        ) { item ->
                            MediaGridTile(
                                item = item,
                                isQueuedForDelete = item.id in pendingIds,
                                context = context,
                                onClick = { onPreviewMedia(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumCard(
    album: MediaAlbum,
    context: android.content.Context,
    onClick: () -> Unit
) {
    val colors = LocalSiftColors.current
    val request = remember(album.coverUri, album.coverIsVideo) {
        ImageRequest.Builder(context)
            .data(album.coverUri)
            .size(360)
            .apply { if (album.coverIsVideo) videoFrameMillis(500L) }
            .crossfade(120)
            .build()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.heroCardBackground,
        border = BorderStroke(1.dp, colors.subtleDivider)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.1f)
                    .background(colors.surfaceSoft)
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = album.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (album.coverIsVideo) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_video),
                            contentDescription = "Video album",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.heroCardContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val summary = buildString {
                    append(FormatUtils.formatCount(album.totalCount, "item"))
                    if (album.photoCount > 0 && album.videoCount > 0) {
                        append(" (${album.photoCount}P, ${album.videoCount}V)")
                    }
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.heroCardMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MediaGridTile(
    item: MediaItem,
    isQueuedForDelete: Boolean,
    context: android.content.Context,
    onClick: () -> Unit
) {
    val colors = LocalSiftColors.current
    val request = remember(item.contentUri, item.isVideo) {
        ImageRequest.Builder(context)
            .data(item.contentUri)
            .size(280)
            .apply { if (item.isVideo) videoFrameMillis(500L) }
            .crossfade(100)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceSoft)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        AsyncImage(
            model = request,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (item.isVideo && item.durationMs > 0L) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(10.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = FormatUtils.formatDuration(item.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
        if (isQueuedForDelete) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.deleteColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_trash),
                    contentDescription = "Marked for deletion",
                    tint = colors.deleteOnFill,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

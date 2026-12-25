package com.sift.gallery.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sift.gallery.R
import com.sift.gallery.domain.model.ActivityStats
import com.sift.gallery.domain.model.SessionSummary
import com.sift.gallery.domain.model.SortScope
import com.sift.gallery.ui.components.EmptyStateCard
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils

@Composable
fun ActivityScreen(
    stats: ActivityStats,
    pendingDeleteCount: Int,
    onStartSorting: (SortScope) -> Unit,
    onOpenReviewDeletions: () -> Unit
) {
    val colors = LocalSiftColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 124.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header", contentType = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Activity",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Recorded locally on this device",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.heroCardMuted
                )
            }
        }

        if (stats.totalReviewed == 0 && stats.sessions.isEmpty() && pendingDeleteCount == 0) {
            item(key = "empty", contentType = "state") {
                EmptyStateCard(
                    title = "No sorting activity yet",
                    message = "Start swiping through photos or videos to track real review progress and confirmed removals here.",
                    iconRes = R.drawable.ic_nav_activity,
                    actionLabel = "Start Swiping",
                    onAction = { onStartSorting(SortScope.Recents) }
                )
            }
            return@LazyColumn
        }

        item(key = "progress_card", contentType = "hero") {
            val pct = if (stats.totalGalleryCount > 0) {
                ((stats.totalReviewed.toFloat() / stats.totalGalleryCount.toFloat()) * 100f)
                    .coerceIn(0f, 100f)
            } else {
                0f
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "${stats.totalReviewed}",
                        style = MaterialTheme.typography.displayLarge,
                        color = colors.heroCardContent
                    )
                    Text(
                        text = if (stats.totalGalleryCount > 0) {
                            "decisions logged (${FormatUtils.formatCount(stats.totalGalleryCount, "item")} in gallery)"
                        } else {
                            "decisions logged"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.heroCardMuted
                    )
                    if (stats.totalGalleryCount > 0) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceSoft)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((pct / 100f).coerceIn(0f, 1f))
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }
        }

        item(key = "counts_grid", contentType = "stats") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile("Photos reviewed", "${stats.photosReviewed}", Modifier.weight(1f))
                    StatTile("Videos reviewed", "${stats.videosReviewed}", Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile("Kept", "${stats.itemsKept}", Modifier.weight(1f))
                    StatTile("Sessions completed", "${stats.sessionsCompleted}", Modifier.weight(1f))
                }
            }
        }

        item(key = "storage_card", contentType = "storage") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = pendingDeleteCount > 0, role = Role.Button) {
                        onOpenReviewDeletions()
                    },
                shape = RoundedCornerShape(18.dp),
                color = colors.heroCardBackground,
                border = BorderStroke(1.dp, colors.subtleDivider)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Storage Breakdown",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.heroCardContent
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    StorageRow(
                        label = "Pending deletion queue",
                        detail = FormatUtils.formatCount(pendingDeleteCount, "item"),
                        bytes = FormatUtils.formatBytes(stats.pendingDeleteBytes)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = colors.subtleDivider)
                    Spacer(modifier = Modifier.height(10.dp))
                    StorageRow(
                        label = "Confirmed removed via Android",
                        detail = FormatUtils.formatCount(stats.itemsConfirmedDeleted, "item"),
                        bytes = FormatUtils.formatBytes(stats.confirmedDeletedBytes)
                    )
                }
            }
        }

        if (stats.totalReviewed >= 10 && stats.monthlyRecap.isNotEmpty()) {
            item(key = "recap", contentType = "recap") {
                val latestMonth = stats.monthlyRecap.first()
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = colors.heroCardBackground,
                    border = BorderStroke(1.dp, colors.subtleDivider)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "${FormatUtils.formatYearMonth(latestMonth.yearMonth)} Summary",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.heroCardContent
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "You made ${latestMonth.reviewedCount} decisions: kept ${latestMonth.keptCount}, marked ${latestMonth.markedDeleteCount} (${FormatUtils.formatBytes(latestMonth.bytesMarkedDelete)}).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.heroCardMuted
                        )
                    }
                }
            }
        }

        if (stats.sessions.isNotEmpty()) {
            item(key = "sessions_title", contentType = "subheader") {
                Text(
                    text = "Recent Sessions",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }
            items(
                items = stats.sessions,
                key = { it.scopeKey },
                contentType = { "session" }
            ) { session ->
                SessionRow(
                    session = session,
                    onClick = {
                        onStartSorting(SortScope.fromKey(session.scopeKey, session.scopeLabel))
                    }
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = colors.heroCardBackground,
        border = BorderStroke(1.dp, colors.subtleDivider)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.heroCardContent
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.heroCardMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StorageRow(
    label: String,
    detail: String,
    bytes: String
) {
    val colors = LocalSiftColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.heroCardContent
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelMedium,
                color = colors.heroCardMuted
            )
        }
        Text(
            text = bytes,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.heroCardContent
        )
    }
}

@Composable
private fun SessionRow(
    session: SessionSummary,
    onClick: () -> Unit
) {
    val colors = LocalSiftColors.current
    val remaining = (session.totalCount - session.currentIndex).coerceAtLeast(0)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.heroCardBackground,
        border = BorderStroke(1.dp, colors.subtleDivider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.scopeLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.heroCardContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (session.isCompleted) {
                        "Completed (${FormatUtils.formatCount(session.totalCount, "item")})"
                    } else {
                        "${session.currentIndex} of ${session.totalCount} reviewed ($remaining left)"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.heroCardMuted
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = "Open session",
                tint = colors.heroCardMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

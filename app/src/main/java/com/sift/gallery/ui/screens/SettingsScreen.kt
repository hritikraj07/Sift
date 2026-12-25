package com.sift.gallery.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sift.gallery.R
import com.sift.gallery.domain.model.DuplicateSensitivity
import com.sift.gallery.domain.model.MediaFilterMode
import com.sift.gallery.domain.model.PermissionAccessState
import com.sift.gallery.domain.model.SafFolder
import com.sift.gallery.domain.model.SortOrder
import com.sift.gallery.domain.model.StorageOverview
import com.sift.gallery.domain.model.ThemeMode
import com.sift.gallery.domain.model.UndoDuration
import com.sift.gallery.domain.model.UserPreferences
import com.sift.gallery.ui.components.LightDarkThemeToggle
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    permissionState: PermissionAccessState,
    audioPermissionState: PermissionAccessState,
    safFolders: List<SafFolder>,
    storageOverview: StorageOverview,
    cachedHashCount: Int,
    onSetThemeMode: (ThemeMode) -> Unit,
    onToggleExplicitDark: (Boolean) -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onSetMediaFilterMode: (MediaFilterMode) -> Unit,
    onSetRememberLastPosition: (Boolean) -> Unit,
    onSetIncludeScreenshots: (Boolean) -> Unit,
    onSetIncludeDownloads: (Boolean) -> Unit,
    onSetIncludeVideos: (Boolean) -> Unit,
    onSetScanSimilarDuplicates: (Boolean) -> Unit,
    onSetDuplicateSensitivity: (DuplicateSensitivity) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetReduceAnimations: (Boolean) -> Unit,
    onSetUndoDuration: (UndoDuration) -> Unit,
    onRequestGalleryPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onAddSafFolder: () -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onOpenAppSettings: () -> Unit,
    onClearHashCache: () -> Unit,
    onClearHistory: () -> Unit
) {
    val colors = LocalSiftColors.current
    val context = LocalContext.current
    val versionName = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (preferences.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "settings_title") {
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Appearance, storage permissions, and cleanup rules.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.heroCardMuted
                )
            }
        }

        // 1. Appearance
        item(key = "section_appearance") {
            SettingsSectionCard(title = "Appearance") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quick theme switch",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.heroCardContent
                        )
                        Text(
                            text = if (preferences.themeMode == ThemeMode.SYSTEM) {
                                "Currently following device theme"
                            } else {
                                "${preferences.themeMode.label} active"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.heroCardMuted
                        )
                    }
                    LightDarkThemeToggle(
                        isDarkActive = effectiveDark,
                        onSelectDark = onToggleExplicitDark
                    )
                }

                HorizontalDivider(color = colors.subtleDivider)

                Text(
                    text = "Theme mode",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.heroCardContent
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM).forEach { mode ->
                        SettingsChoiceChip(
                            label = mode.label,
                            selected = preferences.themeMode == mode,
                            onClick = { onSetThemeMode(mode) }
                        )
                    }
                }
            }
        }

        // 2. Storage and permissions
        item(key = "section_storage") {
            SettingsSectionCard(title = "Storage and permissions") {
                // Real StatFs readout
                if (storageOverview.totalBytes > 0L) {
                    val fraction = (storageOverview.usedBytes.toFloat() / storageOverview.totalBytes.toFloat())
                        .coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Device storage",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.heroCardContent
                            )
                            Text(
                                text = "${FormatUtils.formatBytes(storageOverview.availableBytes)} free",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.heroCardMuted
                            )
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
                        Text(
                            text = "${FormatUtils.formatBytes(storageOverview.usedBytes)} used of ${FormatUtils.formatBytes(storageOverview.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.heroCardMuted
                        )
                    }
                    HorizontalDivider(color = colors.subtleDivider)
                }

                PermissionStatusRow(
                    title = "Photos and videos",
                    subtitle = when (permissionState) {
                        PermissionAccessState.FULL -> "Full MediaStore access granted"
                        PermissionAccessState.PARTIAL -> "Partial access: only selected photos are visible"
                        PermissionAccessState.DENIED -> "Permission denied in Android settings"
                        PermissionAccessState.NOT_REQUESTED -> "Not requested yet"
                    },
                    actionLabel = when (permissionState) {
                        PermissionAccessState.FULL -> "App Settings"
                        PermissionAccessState.PARTIAL -> "Allow All"
                        PermissionAccessState.DENIED -> "Open Settings"
                        PermissionAccessState.NOT_REQUESTED -> "Grant"
                    },
                    onAction = {
                        when (permissionState) {
                            PermissionAccessState.FULL, PermissionAccessState.DENIED -> onOpenAppSettings()
                            PermissionAccessState.PARTIAL, PermissionAccessState.NOT_REQUESTED -> onRequestGalleryPermission()
                        }
                    }
                )

                HorizontalDivider(color = colors.subtleDivider)

                PermissionStatusRow(
                    title = "Audio files",
                    subtitle = when (audioPermissionState) {
                        PermissionAccessState.FULL -> "Audio MediaStore access granted"
                        PermissionAccessState.DENIED -> "Permission denied in Android settings"
                        else -> "Needed to list device music and audio recordings"
                    },
                    actionLabel = when (audioPermissionState) {
                        PermissionAccessState.FULL -> "App Settings"
                        PermissionAccessState.DENIED -> "Open Settings"
                        else -> "Grant"
                    },
                    onAction = {
                        when (audioPermissionState) {
                            PermissionAccessState.FULL, PermissionAccessState.DENIED -> onOpenAppSettings()
                            else -> onRequestAudioPermission()
                        }
                    }
                )

                HorizontalDivider(color = colors.subtleDivider)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Accessible SAF folders",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.heroCardContent
                            )
                            Text(
                                text = if (safFolders.isEmpty()) {
                                    "Add Downloads or Documents folders for full file cleanup"
                                } else {
                                    "${safFolders.size} folder(s) connected"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.heroCardMuted
                            )
                        }
                        OutlinedButton(
                            onClick = onAddSafFolder,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Add Folder", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    safFolders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceSoft)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_folder),
                                contentDescription = null,
                                tint = colors.accentText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.heroCardContent,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onRemoveSafFolder(folder.treeUri) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Remove", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // 3. Cleanup
        item(key = "section_cleanup") {
            SettingsSectionCard(title = "Cleanup") {
                Text(
                    text = "Sorting order",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.heroCardContent
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SortOrder.entries.forEach { order ->
                        SettingsChoiceChip(
                            label = order.label,
                            selected = preferences.sortOrder == order,
                            onClick = { onSetSortOrder(order) }
                        )
                    }
                }

                HorizontalDivider(color = colors.subtleDivider)

                Text(
                    text = "Media filter",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.heroCardContent
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MediaFilterMode.entries.forEach { filter ->
                        SettingsChoiceChip(
                            label = filter.label,
                            selected = preferences.mediaFilterMode == filter,
                            onClick = { onSetMediaFilterMode(filter) }
                        )
                    }
                }

                HorizontalDivider(color = colors.subtleDivider)

                SettingsToggleRow(
                    title = "Remember sorting position",
                    subtitle = "Resume where you stopped inside an album",
                    checked = preferences.rememberLastPosition,
                    onCheckedChange = onSetRememberLastPosition
                )
                SettingsToggleRow(
                    title = "Include screenshots",
                    subtitle = "Show device Screenshots album in general feeds",
                    checked = preferences.includeScreenshots,
                    onCheckedChange = onSetIncludeScreenshots
                )
                SettingsToggleRow(
                    title = "Include downloaded media",
                    subtitle = "Include images saved into Downloads",
                    checked = preferences.includeDownloads,
                    onCheckedChange = onSetIncludeDownloads
                )
                SettingsToggleRow(
                    title = "Include videos in swipe decks",
                    subtitle = "Disable to sort photos only",
                    checked = preferences.includeVideos,
                    onCheckedChange = onSetIncludeVideos
                )

                HorizontalDivider(color = colors.subtleDivider)

                SettingsToggleRow(
                    title = "Detect visually similar photos",
                    subtitle = "Match resized, compressed, or edited copies alongside exact hashes",
                    checked = preferences.scanSimilarDuplicates,
                    onCheckedChange = onSetScanSimilarDuplicates
                )

                if (preferences.scanSimilarDuplicates) {
                    Text(
                        text = "Similarity sensitivity",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.heroCardContent
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DuplicateSensitivity.entries.forEach { level ->
                            SettingsChoiceChip(
                                label = level.label,
                                selected = preferences.duplicateSensitivity == level,
                                onClick = { onSetDuplicateSensitivity(level) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.subtleDivider)

                SettingsToggleRow(
                    title = "Haptic feedback",
                    subtitle = "Subtle vibration when crossing the swipe threshold",
                    checked = preferences.hapticsEnabled,
                    onCheckedChange = onSetHapticsEnabled
                )
                SettingsToggleRow(
                    title = "Reduce motion",
                    subtitle = "Minimize card and navigation transitions",
                    checked = preferences.reduceAnimations,
                    onCheckedChange = onSetReduceAnimations
                )

                HorizontalDivider(color = colors.subtleDivider)

                Text(
                    text = "Undo banner timing",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.heroCardContent
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UndoDuration.entries.forEach { duration ->
                        SettingsChoiceChip(
                            label = duration.label,
                            selected = preferences.undoDuration == duration,
                            onClick = { onSetUndoDuration(duration) }
                        )
                    }
                }

                HorizontalDivider(color = colors.subtleDivider)

                SettingsActionRow(
                    title = "Clear duplicate hash cache",
                    subtitle = "$cachedHashCount cached image fingerprints stored locally",
                    onClick = onClearHashCache
                )
                SettingsActionRow(
                    title = "Clear sorting history",
                    subtitle = "Reset saved sessions and keep/delete records without touching files",
                    destructive = true,
                    onClick = { showClearHistoryDialog = true }
                )
            }
        }

        // 4. About
        item(key = "section_about") {
            SettingsSectionCard(title = "About") {
                SettingsActionRow(
                    title = "SIFT Gallery & File Cleaner",
                    subtitle = "Version $versionName",
                    onClick = {}
                )
                HorizontalDivider(color = colors.subtleDivider)
                SettingsActionRow(
                    title = "Privacy policy",
                    subtitle = "100% offline processing on your device",
                    onClick = { showPrivacyDialog = true }
                )
                HorizontalDivider(color = colors.subtleDivider)
                SettingsActionRow(
                    title = "Open-source licenses",
                    subtitle = "AndroidX, Compose, Room, Coil, Media3 ExoPlayer",
                    onClick = { showLicensesDialog = true }
                )
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text("Clear sorting history?") },
            text = {
                Text("This clears recorded sorting sessions, activity totals, and your pending deletion queue. No photos or files on your device are deleted.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        onClearHistory()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.deleteColor,
                        contentColor = colors.deleteOnFill
                    )
                ) {
                    Text("Clear History")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Local Privacy") },
            text = {
                Text(
                    "SIFT requests zero network permissions. Photos, videos, hashes, and document lists are processed locally on your device. Keeping an item leaves the file untouched; deletion always uses Android confirmation flows."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-Source Libraries") },
            text = {
                Text(
                    "Built with Kotlin, Jetpack Compose, AndroidX Navigation, Room, DataStore, DocumentFile, Media3 ExoPlayer, and Coil (Apache License 2.0)."
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalSiftColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.heroCardMuted
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.heroCardBackground,
            border = BorderStroke(1.dp, colors.subtleDivider)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSiftColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        shape = RoundedCornerShape(10.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = colors.surfaceSoft,
            labelColor = colors.heroCardContent
        )
    )
}

@Composable
private fun PermissionStatusRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val colors = LocalSiftColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.heroCardContent
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.heroCardMuted
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        OutlinedButton(
            onClick = onAction,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalSiftColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.heroCardContent
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.heroCardMuted
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalSiftColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (destructive) colors.deleteColor else colors.heroCardContent
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.heroCardMuted
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.heroCardMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

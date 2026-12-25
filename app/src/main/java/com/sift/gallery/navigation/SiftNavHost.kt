package com.sift.gallery.navigation

import android.content.IntentSender
import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sift.gallery.SiftApplication
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.FileCategory
import com.sift.gallery.domain.model.FileSource
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.PendingDeleteItem
import com.sift.gallery.domain.model.SortScope
import com.sift.gallery.media.DeleteRequestPlan
import com.sift.gallery.ui.components.FloatingBottomNav
import com.sift.gallery.ui.components.MediaInfoSheet
import com.sift.gallery.ui.components.SiftTab
import com.sift.gallery.ui.screens.ActivityScreen
import com.sift.gallery.ui.screens.DuplicatesScreen
import com.sift.gallery.ui.screens.FilesScreen
import com.sift.gallery.ui.screens.GalleryScreen
import com.sift.gallery.ui.screens.HomeScreen
import com.sift.gallery.ui.screens.MediaPreviewScreen
import com.sift.gallery.ui.screens.ReviewDeletionsScreen
import com.sift.gallery.ui.screens.SettingsScreen
import com.sift.gallery.ui.screens.SortScreen
import com.sift.gallery.ui.theme.LocalReduceMotion
import com.sift.gallery.viewmodel.DuplicatesViewModel
import com.sift.gallery.viewmodel.FilesViewModel
import com.sift.gallery.viewmodel.MainViewModel
import com.sift.gallery.viewmodel.SortViewModel
import kotlinx.coroutines.launch

object SiftRoutes {
    const val HOME = "home"
    const val GALLERY = "gallery"
    const val FILES = "files"
    const val SORT = "sort/{scopeKey}?label={scopeLabel}"
    const val REVIEW = "review"
    const val DUPLICATES = "duplicates"
    const val ACTIVITY = "activity"
    const val SETTINGS = "settings"
    const val PREVIEW = "preview/{mediaId}"

    fun sortRoute(scope: SortScope): String =
        "sort/${Uri.encode(scope.key)}?label=${Uri.encode(scope.label)}"

    fun previewRoute(mediaId: Long): String = "preview/$mediaId"
}

private val TabRoutes = setOf(
    SiftRoutes.HOME,
    SiftRoutes.GALLERY,
    SiftRoutes.FILES,
    SiftRoutes.ACTIVITY,
    SiftRoutes.SETTINGS
)

private fun tabOrderIndex(route: String?): Int? = when (route) {
    SiftRoutes.HOME -> 0
    SiftRoutes.GALLERY -> 1
    SiftRoutes.FILES -> 2
    SiftRoutes.ACTIVITY -> 3
    SiftRoutes.SETTINGS -> 4
    else -> null
}

@Composable
fun SiftNavHost(
    mainViewModel: MainViewModel,
    filesViewModel: FilesViewModel,
    onRequestPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onAddSafFolder: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onLaunchIntentSender: (IntentSender) -> Unit,
    onOpenDeviceFile: (DeviceFileItem) -> Unit,
    onShareDeviceFiles: (List<DeviceFileItem>) -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as SiftApplication }
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route

    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val mediaItems by mainViewModel.mediaItems.collectAsStateWithLifecycle()
    val albums by mainViewModel.albums.collectAsStateWithLifecycle()
    val isLoadingMedia by mainViewModel.isLoadingMedia.collectAsStateWithLifecycle()
    val mediaError by mainViewModel.mediaError.collectAsStateWithLifecycle()
    val pendingDeletions by mainViewModel.pendingDeletions.collectAsStateWithLifecycle()
    val pendingFileDeletions by mainViewModel.pendingFileDeletions.collectAsStateWithLifecycle()
    val allFilesAccessGranted by mainViewModel.allFilesAccessGranted.collectAsStateWithLifecycle()
    val sessions by mainViewModel.sessions.collectAsStateWithLifecycle()
    val activityStats by mainViewModel.activityStats.collectAsStateWithLifecycle()
    val safFolders by mainViewModel.safFolders.collectAsStateWithLifecycle()
    val cachedHashCount by mainViewModel.cachedHashCount.collectAsStateWithLifecycle()
    val permissionState by mainViewModel.permissionState.collectAsStateWithLifecycle()
    val audioPermissionState by mainViewModel.audioPermissionState.collectAsStateWithLifecycle()
    val storageOverview by mainViewModel.storageOverview.collectAsStateWithLifecycle()
    val deleteMessage by mainViewModel.deleteMessage.collectAsStateWithLifecycle()
    val metadataDetail by mainViewModel.metadataDetail.collectAsStateWithLifecycle()

    val filesState by filesViewModel.uiState.collectAsStateWithLifecycle()
    val duplicatesViewModel: DuplicatesViewModel = viewModel(
        factory = DuplicatesViewModel.Factory(app.repository)
    )
    val dupState by duplicatesViewModel.uiState.collectAsStateWithLifecycle()

    val homeListState = rememberLazyListState()
    val duplicatesListState = rememberLazyListState()

    val activeSession = remember(sessions, preferences.lastActiveScopeKey) {
        sessions.firstOrNull { it.scopeKey == preferences.lastActiveScopeKey && !it.isCompleted }
            ?: sessions.firstOrNull { !it.isCompleted }
    }

    val navigateToScope: (SortScope) -> Unit = { targetScope ->
        navController.navigate(SiftRoutes.sortRoute(targetScope)) {
            launchSingleTop = true
        }
    }

    val selectBottomTab: (SiftTab) -> Unit = { tab ->
        if (tab == SiftTab.HOME && currentRoute == SiftRoutes.HOME) {
            scope.launch {
                if (reduceMotion) {
                    homeListState.scrollToItem(0)
                } else {
                    homeListState.animateScrollToItem(0)
                }
            }
        } else if (currentRoute != tab.route) {
            navController.navigate(tab.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val launchPendingPlan: (List<PendingDeleteItem>, Boolean) -> Unit = { items, preferTrash ->
        scope.launch {
            val plan = mainViewModel.requestDeletePlan(items, preferTrash)
            if (plan is DeleteRequestPlan.SystemAuthorization) {
                onLaunchIntentSender(plan.intentSender)
            }
        }
    }

    val launchMediaItemsDelete: (List<MediaItem>, Boolean, (Set<Long>) -> Unit) -> Unit =
        { items, preferTrash, onDone ->
            scope.launch {
                val plan = mainViewModel.requestMediaItemsDeletePlan(items, preferTrash, onDone)
                if (plan is DeleteRequestPlan.SystemAuthorization) {
                    onLaunchIntentSender(plan.intentSender)
                }
            }
        }

    val launchFileMediaStoreDelete: (List<DeviceFileItem>, Boolean, (Set<Long>) -> Unit) -> Unit =
        { items, preferTrash, onDone ->
            scope.launch {
                val plan = mainViewModel.requestFileMediaStoreDeletePlan(items, preferTrash, onDone)
                if (plan is DeleteRequestPlan.SystemAuthorization) {
                    onLaunchIntentSender(plan.intentSender)
                }
            }
        }

    val themeBg = MaterialTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(themeBg)
    ) {
        NavHost(
            navController = navController,
            startDestination = SiftRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .background(themeBg),
            enterTransition = {
                if (reduceMotion) {
                    EnterTransition.None
                } else {
                    val fromIdx = tabOrderIndex(initialState.destination.route)
                    val toIdx = tabOrderIndex(targetState.destination.route)
                    val forward = if (fromIdx != null && toIdx != null) toIdx >= fromIdx else true
                    slideInHorizontally(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                    ) { w -> if (forward) w / 16 else -w / 16 } +
                        fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))
                }
            },
            exitTransition = {
                if (reduceMotion) {
                    ExitTransition.None
                } else {
                    val fromIdx = tabOrderIndex(initialState.destination.route)
                    val toIdx = tabOrderIndex(targetState.destination.route)
                    val forward = if (fromIdx != null && toIdx != null) toIdx >= fromIdx else true
                    slideOutHorizontally(
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    ) { w -> if (forward) -w / 18 else w / 18 } +
                        fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing))
                }
            },
            popEnterTransition = {
                if (reduceMotion) {
                    EnterTransition.None
                } else {
                    slideInHorizontally(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                    ) { w -> -w / 16 } +
                        fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))
                }
            },
            popExitTransition = {
                if (reduceMotion) {
                    ExitTransition.None
                } else {
                    slideOutHorizontally(
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    ) { w -> w / 16 } +
                        fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing))
                }
            }
        ) {
            composable(SiftRoutes.HOME) {
                HomeScreen(
                    permissionState = permissionState,
                    preferences = preferences,
                    mediaItems = mediaItems,
                    albumCount = albums.size,
                    filesCount = filesState.categoryCounts[FileCategory.ALL] ?: 0,
                    pendingDeleteCount = pendingDeletions.size + pendingFileDeletions.size,
                    pendingDeleteBytes = pendingDeletions.sumOf { it.sizeBytes } + pendingFileDeletions.sumOf { it.sizeBytes },
                    activeSession = activeSession,
                    isLoading = isLoadingMedia,
                    errorMessage = mediaError,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    onRetryLoad = mainViewModel::refreshGallery,
                    onStartSorting = navigateToScope,
                    onOpenAlbums = { selectBottomTab(SiftTab.GALLERY) },
                    onOpenFiles = { selectBottomTab(SiftTab.FILES) },
                    onOpenReviewDeletions = {
                        navController.navigate(SiftRoutes.REVIEW) { launchSingleTop = true }
                    },
                    onOpenDuplicates = {
                        navController.navigate(SiftRoutes.DUPLICATES) { launchSingleTop = true }
                    },
                    onOpenSettings = { selectBottomTab(SiftTab.SETTINGS) },
                    onToggleDarkTheme = mainViewModel::setExplicitDarkTheme,
                    listState = homeListState
                )
            }

            composable(SiftRoutes.GALLERY) {
                GalleryScreen(
                    permissionState = permissionState,
                    albums = albums,
                    mediaItems = mediaItems,
                    pendingDeletions = pendingDeletions,
                    isLoading = isLoadingMedia,
                    errorMessage = mediaError,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    onRefresh = mainViewModel::refreshGallery,
                    onSortAlbum = navigateToScope,
                    onPreviewMedia = { item ->
                        navController.navigate(SiftRoutes.previewRoute(item.id)) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(SiftRoutes.FILES) {
                val safMessage by mainViewModel.safMessage.collectAsStateWithLifecycle()
                androidx.compose.runtime.LaunchedEffect(safMessage) {
                    val msg = safMessage ?: return@LaunchedEffect
                    filesViewModel.postStatus(msg)
                    mainViewModel.consumeSafMessage()
                }
                FilesScreen(
                    uiState = filesState,
                    audioPermissionState = audioPermissionState,
                    allFilesAccessGranted = allFilesAccessGranted,
                    pendingFileDeleteCount = pendingFileDeletions.size,
                    storageOverview = storageOverview,
                    onRequestAudioPermission = onRequestAudioPermission,
                    onRequestAllFilesAccess = onRequestAllFilesAccess,
                    onOpenReviewDeletions = {
                        navController.navigate(SiftRoutes.REVIEW) { launchSingleTop = true }
                    },
                    onOpenAppSettings = onOpenAppSettings,
                    onAddSafFolder = onAddSafFolder,
                    onRemoveSafFolder = { treeUri ->
                        filesViewModel.onFolderRemoved(treeUri)
                        mainViewModel.removeSafFolder(treeUri)
                    },
                    onRefresh = {
                        mainViewModel.refreshGallery()
                        filesViewModel.refresh()
                    },
                    onSetSearchActive = filesViewModel::setSearchActive,
                    onSearchQueryChange = filesViewModel::setSearchQuery,
                    onSelectCategory = filesViewModel::selectCategory,
                    onSetSortBy = filesViewModel::setSortBy,
                    onToggleViewMode = filesViewModel::toggleViewMode,
                    onToggleSelectionMode = filesViewModel::toggleSelectionMode,
                    onStartSelectionWith = filesViewModel::startSelectionWith,
                    onToggleFileSelected = filesViewModel::toggleFileSelected,
                    onToggleSelectAllVisible = filesViewModel::toggleSelectAllVisible,
                    onClearSelection = filesViewModel::clearSelection,
                    onOpenSafFolderRoot = filesViewModel::openSafFolderRoot,
                    onOpenSubfolder = filesViewModel::openSubfolder,
                    onNavigateBreadcrumb = filesViewModel::navigateBreadcrumb,
                    onExitFolderBrowser = filesViewModel::exitFolderBrowser,
                    onShowFileDetails = filesViewModel::showFileDetails,
                    onDismissFileDetails = filesViewModel::dismissFileDetails,
                    onOpenFile = onOpenDeviceFile,
                    onShareFiles = onShareDeviceFiles,
                    onKeepFiles = filesViewModel::keepFiles,
                    onDeleteFiles = { targets ->
                        mainViewModel.queueFilesForDeletion(targets)
                        filesViewModel.clearSelection()
                        val noun = if (targets.size == 1) "file" else "files"
                        filesViewModel.postStatus("Added ${targets.size} $noun to deletion queue.")
                    },
                    onSwipeFiles = navigateToScope,
                    onDismissAccessSetup = filesViewModel::dismissAccessSetup,
                    onDismissBanner = filesViewModel::consumeStatus
                )
            }

            composable(
                route = SiftRoutes.SORT,
                arguments = listOf(
                    navArgument("scopeKey") { type = NavType.StringType },
                    navArgument("scopeLabel") { type = NavType.StringType; defaultValue = "All Media" }
                )
            ) { entry ->
                val rawKey = Uri.decode(entry.arguments?.getString("scopeKey") ?: "recents")
                val rawLabel = Uri.decode(entry.arguments?.getString("scopeLabel") ?: "Recents")
                val targetScope = remember(rawKey, rawLabel) {
                    SortScope.fromKey(rawKey, rawLabel)
                }
                val sortViewModel: SortViewModel = viewModel(
                    viewModelStoreOwner = entry,
                    factory = SortViewModel.Factory(app.repository, targetScope)
                )
                val sortState by sortViewModel.uiState.collectAsStateWithLifecycle()

                SortScreen(
                    uiState = sortState,
                    permissionState = permissionState,
                    preferences = preferences,
                    pendingDeleteCount = if (targetScope.isFileScope) pendingFileDeletions.size else pendingDeletions.size,
                    onBack = { navController.popBackStack() },
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    onSaveVideoPosition = sortViewModel::saveVideoPosition,
                    onDecision = sortViewModel::decide,
                    onConfirmFileDelete = { swipeItem ->
                        val file = swipeItem.fileItem
                        if (file == null) {
                            sortViewModel.dismissPendingFileDelete()
                        } else if (sortViewModel.isSafFile(swipeItem)) {
                            scope.launch {
                                sortViewModel.confirmSafFileDelete(file, swipeItem)
                            }
                        } else {
                            launchFileMediaStoreDelete(listOf(file), false) { removedIds ->
                                if (removedIds.isNotEmpty()) {
                                    sortViewModel.onMediaStoreFileDeleteConfirmed(swipeItem)
                                } else {
                                    sortViewModel.onMediaStoreFileDeleteCancelled()
                                }
                            }
                        }
                    },
                    onCancelFileDelete = { sortViewModel.dismissPendingFileDelete() },
                    onUndo = sortViewModel::undo,
                    onUndoEntranceConsumed = sortViewModel::consumeUndoEntrance,
                    onDismissUndoBanner = sortViewModel::dismissUndoBanner,
                    onDismissStatus = sortViewModel::consumeStatusMessage,
                    onRestartScope = sortViewModel::restartScope,
                    onOpenPhotoPreview = { item ->
                        navController.navigate(SiftRoutes.previewRoute(item.id)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenDetails = mainViewModel::loadMetadata,
                    onOpenFileExternal = onOpenDeviceFile,
                    onOpenReviewDeletions = {
                        navController.navigate(SiftRoutes.REVIEW) { launchSingleTop = true }
                    }
                )
            }

            composable(SiftRoutes.REVIEW) {
                ReviewDeletionsScreen(
                    pendingItems = pendingDeletions,
                    pendingFileItems = pendingFileDeletions,
                    supportsTrash = mainViewModel.supportsTrash,
                    statusMessage = deleteMessage,
                    onBack = { navController.popBackStack() },
                    onPreviewItem = { item ->
                        navController.navigate(SiftRoutes.previewRoute(item.mediaId)) {
                            launchSingleTop = true
                        }
                    },
                    onRestoreItem = mainViewModel::removeFromPendingDeletion,
                    onUndoAll = mainViewModel::undoAllPendingDeletions,
                    onConfirmRemoval = launchPendingPlan,
                    onPreviewFile = { file -> onOpenDeviceFile(file.toDeviceFileItem()) },
                    onRestoreFile = mainViewModel::removePendingFileDeletion,
                    onUndoAllFiles = mainViewModel::clearPendingFileDeletions,
                    onConfirmDeleteFiles = { targets ->
                        scope.launch {
                            val directTargets = targets.filter { it.source != FileSource.MEDIASTORE }
                            val mediaTargets = targets.filter { it.source == FileSource.MEDIASTORE }
                            if (directTargets.isNotEmpty()) {
                                mainViewModel.confirmDeleteDirectFiles(directTargets)
                            }
                            if (mediaTargets.isNotEmpty()) {
                                launchFileMediaStoreDelete(
                                    mediaTargets.map { it.toDeviceFileItem() },
                                    false
                                ) { removedIds ->
                                    mainViewModel.markMediaStoreFilesRemoved(removedIds, mediaTargets)
                                }
                            }
                        }
                    },
                    onDismissStatus = mainViewModel::consumeDeleteMessage
                )
            }

            composable(SiftRoutes.DUPLICATES) {
                DuplicatesScreen(
                    uiState = dupState,
                    permissionState = permissionState,
                    supportsTrash = mainViewModel.supportsTrash,
                    onBack = { navController.popBackStack() },
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    onStartScan = duplicatesViewModel::startScan,
                    onCancelScan = duplicatesViewModel::cancelScan,
                    onToggleItemSelection = duplicatesViewModel::toggleItemSelection,
                    onSelectAllInGroup = duplicatesViewModel::selectAllInGroup,
                    onClearGroupSelection = duplicatesViewModel::clearGroupSelection,
                    onKeepPreferredAndDismiss = duplicatesViewModel::keepPreferredAndDismissGroup,
                    onDeleteSelectedItems = { targets ->
                        launchMediaItemsDelete(targets, mainViewModel.supportsTrash) { removedIds ->
                            duplicatesViewModel.onDirectDeleteCompleted(removedIds)
                        }
                    },
                    onPreviewMedia = { item ->
                        navController.navigate(SiftRoutes.previewRoute(item.id)) {
                            launchSingleTop = true
                        }
                    },
                    onDismissBanner = duplicatesViewModel::consumeBanner,
                    listState = duplicatesListState
                )
            }

            composable(SiftRoutes.ACTIVITY) {
                ActivityScreen(
                    stats = activityStats,
                    pendingDeleteCount = pendingDeletions.size,
                    onStartSorting = navigateToScope,
                    onOpenReviewDeletions = {
                        navController.navigate(SiftRoutes.REVIEW) { launchSingleTop = true }
                    }
                )
            }

            composable(SiftRoutes.SETTINGS) {
                SettingsScreen(
                    preferences = preferences,
                    permissionState = permissionState,
                    audioPermissionState = audioPermissionState,
                    safFolders = safFolders,
                    storageOverview = storageOverview,
                    cachedHashCount = cachedHashCount,
                    onSetThemeMode = mainViewModel::setThemeMode,
                    onToggleExplicitDark = mainViewModel::setExplicitDarkTheme,
                    onSetSortOrder = mainViewModel::setSortOrder,
                    onSetMediaFilterMode = mainViewModel::setMediaFilterMode,
                    onSetRememberLastPosition = mainViewModel::setRememberLastPosition,
                    onSetIncludeScreenshots = mainViewModel::setIncludeScreenshots,
                    onSetIncludeDownloads = mainViewModel::setIncludeDownloads,
                    onSetIncludeVideos = mainViewModel::setIncludeVideos,
                    onSetScanSimilarDuplicates = mainViewModel::setScanSimilarDuplicates,
                    onSetDuplicateSensitivity = mainViewModel::setDuplicateSensitivity,
                    onSetHapticsEnabled = mainViewModel::setHapticsEnabled,
                    onSetReduceAnimations = mainViewModel::setReduceAnimations,
                    onSetUndoDuration = mainViewModel::setUndoDuration,
                    onRequestGalleryPermission = onRequestPermission,
                    onRequestAudioPermission = onRequestAudioPermission,
                    onAddSafFolder = onAddSafFolder,
                    onRemoveSafFolder = mainViewModel::removeSafFolder,
                    onOpenAppSettings = onOpenAppSettings,
                    onClearHashCache = mainViewModel::clearHashCache,
                    onClearHistory = mainViewModel::clearHistory
                )
            }

            composable(
                route = SiftRoutes.PREVIEW,
                arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
            ) { entry ->
                val mediaId = entry.arguments?.getLong("mediaId") ?: -1L
                val mediaItem = remember(mediaId, mediaItems) {
                    mainViewModel.findMediaById(mediaId)
                }
                MediaPreviewScreen(
                    item = mediaItem,
                    onBack = { navController.popBackStack() },
                    onShowInfo = mainViewModel::loadMetadata,
                    onDecision = mainViewModel::markSingleDecision
                )
            }
        }

        if (currentRoute in TabRoutes) {
            FloatingBottomNav(
                currentRoute = currentRoute,
                onSelectTab = selectBottomTab,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    metadataDetail?.let { detail ->
        MediaInfoSheet(
            detail = detail,
            onDismiss = mainViewModel::clearMetadata
        )
    }
}

package com.sift.gallery.ui.components

import android.content.Context
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.videoFrameMillis
import com.sift.gallery.R
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.SortDecision
import com.sift.gallery.domain.model.SwipeItem
import com.sift.gallery.domain.model.SwipeItemKind
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.ui.theme.SiftCoral
import com.sift.gallery.ui.theme.SiftInk
import com.sift.gallery.ui.theme.SiftKeepGreen
import com.sift.gallery.utils.FormatUtils
import com.sift.gallery.viewmodel.UndoEntranceState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class SwipeTriggerDirection {
    LEFT, RIGHT
}

class SwipeCardController {
    internal var triggerSwipe: ((SwipeTriggerDirection) -> Unit)? = null

    fun swipe(direction: SwipeTriggerDirection) {
        triggerSwipe?.invoke(direction)
    }
}

@Composable
fun SwipeableMediaDeck(
    currentItem: SwipeItem,
    nextItem: SwipeItem?,
    initialVideoPositionMs: Long,
    snapBackNonce: Int,
    controller: SwipeCardController,
    reduceAnimations: Boolean,
    onSaveVideoPosition: (String, Long) -> Unit,
    onDecision: (SortDecision) -> Unit,
    onOpenPhotoPreview: (MediaItem) -> Unit,
    onOpenDetails: (MediaItem) -> Unit,
    onOpenFileExternal: (DeviceFileItem) -> Unit,
    undoEntrance: UndoEntranceState? = null,
    onUndoEntranceConsumed: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = LocalSiftColors.current
    val scope = rememberCoroutineScope()

    val offsetX = remember(currentItem.id) { Animatable(0f) }
    val offsetY = remember(currentItem.id) { Animatable(0f) }
    val cardAlpha = remember(currentItem.id) { Animatable(1f) }
    val isCommitting = remember(currentItem.id) { booleanArrayOf(false) }

    // Video playback stays strictly in-place inside the active card.
    var isVideoActive by remember(currentItem.id) { mutableStateOf(false) }
    var isInteractingWithControls by remember(currentItem.id) { mutableStateOf(false) }
    var isImageZoomed by remember(currentItem.id) { mutableStateOf(false) }

    // Always resolve actual stored file size per item without showing stale previous sizes.
    var resolvedSizeBytes by remember(currentItem.id) { mutableLongStateOf(currentItem.sizeBytes) }
    LaunchedEffect(currentItem.id, currentItem.contentUri) {
        val fresh = resolveActualFileSizeBytes(context, currentItem.contentUri, currentItem.sizeBytes)
        resolvedSizeBytes = fresh
    }

    // Snap card smoothly back to center if a file deletion is cancelled, denied, or awaits confirmation.
    LaunchedEffect(snapBackNonce) {
        if (snapBackNonce > 0) {
            isCommitting[0] = false
            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
            offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
        }
    }

    val latestDecision = rememberUpdatedState(onDecision)
    val latestPhotoPreview = rememberUpdatedState(onOpenPhotoPreview)
    val latestDetails = rememberUpdatedState(onOpenDetails)
    val latestFileOpen = rememberUpdatedState(onOpenFileExternal)
    val latestItem = rememberUpdatedState(currentItem)
    val latestUndoConsumed = rememberUpdatedState(onUndoEntranceConsumed)

    val swipeThresholdPx = with(density) { 118.dp.toPx() }
    val upThresholdPx = with(density) { 96.dp.toPx() }
    val exitDistancePx = with(density) { 520.dp.toPx() }

    // Directional undo return animation: slide back from the exact side the item exited.
    LaunchedEffect(undoEntrance?.token, currentItem.id) {
        val entrance = undoEntrance ?: return@LaunchedEffect
        if (entrance.itemId != currentItem.id) return@LaunchedEffect
        isCommitting[0] = false
        val startX = if (entrance.fromDecision == SortDecision.KEEP) exitDistancePx else -exitDistancePx
        if (reduceAnimations) {
            offsetX.snapTo(0f)
            offsetY.snapTo(0f)
            cardAlpha.snapTo(1f)
        } else {
            offsetX.snapTo(startX)
            offsetY.snapTo(0f)
            cardAlpha.snapTo(0.25f)
            launch {
                cardAlpha.animateTo(1f, tween(durationMillis = 220))
            }
            offsetX.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        latestUndoConsumed.value(entrance.token)
    }

    fun animateAndCommit(decision: SortDecision) {
        if (isCommitting[0]) return
        isCommitting[0] = true
        val item = latestItem.value

        // For file deletions, never fly away and pretend the file is gone before Android confirms.
        if (decision == SortDecision.DELETE && item.isFileMode) {
            isVideoActive = false
            isCommitting[0] = false
            latestDecision.value(decision)
            scope.launch {
                offsetX.animateTo(0f, tween(durationMillis = 160))
                offsetY.animateTo(0f, tween(durationMillis = 160))
            }
            return
        }

        isVideoActive = false
        scope.launch {
            val targetX = if (decision == SortDecision.KEEP) exitDistancePx else -exitDistancePx
            if (reduceAnimations) {
                offsetX.snapTo(targetX)
            } else {
                offsetX.animateTo(
                    targetValue = targetX,
                    animationSpec = tween(durationMillis = 190)
                )
            }
            latestDecision.value(decision)
        }
    }

    LaunchedEffect(controller, currentItem.id) {
        controller.triggerSwipe = { dir ->
            animateAndCommit(
                if (dir == SwipeTriggerDirection.RIGHT) SortDecision.KEEP else SortDecision.DELETE
            )
        }
    }

    val itemDescription = remember(currentItem.id, resolvedSizeBytes) {
        "${currentItem.displayName}, ${FormatUtils.formatFileSizeDisplay(resolvedSizeBytes)}"
    }

    val isMediaCard = currentItem.kind == SwipeItemKind.IMAGE || currentItem.kind == SwipeItemKind.VIDEO
    val usesVerticalScroll = currentItem.kind == SwipeItemKind.PDF ||
        currentItem.kind == SwipeItemKind.TEXT ||
        currentItem.kind == SwipeItemKind.ARCHIVE

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (nextItem != null) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val dragProgress = (abs(offsetX.value) / (swipeThresholdPx * 1.6f)).coerceIn(0f, 1f)
                        val scale = 0.94f + (0.06f * dragProgress)
                        scaleX = scale
                        scaleY = scale
                        alpha = 0.72f + (0.28f * dragProgress)
                    },
                shape = RoundedCornerShape(22.dp),
                color = if (nextItem.kind == SwipeItemKind.IMAGE || nextItem.kind == SwipeItemKind.VIDEO) {
                    SiftInk
                } else {
                    colors.heroCardBackground
                },
                border = if (nextItem.kind == SwipeItemKind.IMAGE || nextItem.kind == SwipeItemKind.VIDEO) {
                    null
                } else {
                    BorderStroke(1.dp, colors.subtleDivider)
                }
            ) {
                SwipePreviewBackCard(item = nextItem, context = context)
            }
        }

        val dragModifier = if (usesVerticalScroll) {
            // Horizontal-only drag lets PDF pages, text documents, and archive lists scroll vertically without conflict.
            Modifier.pointerInput(currentItem.id) {
                val velocityTracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { velocityTracker.resetTracking() },
                    onHorizontalDrag = { change, dragAmount ->
                        if (isCommitting[0] || isInteractingWithControls) return@detectHorizontalDragGestures
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch { offsetX.snapTo(offsetX.value + dragAmount) }
                    },
                    onDragCancel = {
                        if (isCommitting[0]) return@detectHorizontalDragGestures
                        scope.launch { offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                    },
                    onDragEnd = {
                        if (isCommitting[0] || isInteractingWithControls) return@detectHorizontalDragGestures
                        val vx = velocityTracker.calculateVelocity().x
                        val x = offsetX.value
                        when {
                            x > swipeThresholdPx || (vx > 750f && x > swipeThresholdPx * 0.3f) ->
                                animateAndCommit(SortDecision.KEEP)
                            x < -swipeThresholdPx || (vx < -750f && x < -swipeThresholdPx * 0.3f) ->
                                animateAndCommit(SortDecision.DELETE)
                            else -> scope.launch {
                                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    }
                )
            }
        } else {
            Modifier.pointerInput(currentItem.id) {
                val velocityTracker = VelocityTracker()
                detectDragGestures(
                    onDragStart = { velocityTracker.resetTracking() },
                    onDrag = { change, dragAmount ->
                        if (isCommitting[0] || isInteractingWithControls || isImageZoomed) return@detectDragGestures
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch {
                            offsetX.snapTo(offsetX.value + dragAmount.x)
                            offsetY.snapTo((offsetY.value + dragAmount.y).coerceAtMost(90f))
                        }
                    },
                    onDragCancel = {
                        if (isCommitting[0]) return@detectDragGestures
                        scope.launch {
                            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                    },
                    onDragEnd = {
                        if (isCommitting[0] || isInteractingWithControls || isImageZoomed) return@detectDragGestures
                        val velocity = velocityTracker.calculateVelocity()
                        val x = offsetX.value
                        val y = offsetY.value
                        val flingRight = velocity.x > 750f && x > swipeThresholdPx * 0.3f
                        val flingLeft = velocity.x < -750f && x < -swipeThresholdPx * 0.3f
                        when {
                            x > swipeThresholdPx || flingRight -> animateAndCommit(SortDecision.KEEP)
                            x < -swipeThresholdPx || flingLeft -> animateAndCommit(SortDecision.DELETE)
                            y < -upThresholdPx && abs(x) < swipeThresholdPx * 0.7f -> {
                                scope.launch {
                                    offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                    offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                }
                                latestItem.value.mediaItem?.let { latestDetails.value(it) }
                                    ?: latestItem.value.fileItem?.let { latestFileOpen.value(it) }
                            }
                            else -> {
                                scope.launch {
                                    offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                    offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                            }
                        }
                    }
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val x = offsetX.value
                    val y = offsetY.value
                    translationX = x
                    translationY = y * 0.45f
                    rotationZ = if (reduceAnimations) 0f else (x / exitDistancePx) * 14f
                    alpha = cardAlpha.value
                }
                .semantics {
                    contentDescription = itemDescription
                    customActions = listOf(
                        CustomAccessibilityAction("Keep") {
                            animateAndCommit(SortDecision.KEEP)
                            true
                        },
                        CustomAccessibilityAction("Delete") {
                            animateAndCommit(SortDecision.DELETE)
                            true
                        }
                    )
                }
                .pointerInput(currentItem.id, currentItem.kind) {
                    if (currentItem.kind == SwipeItemKind.IMAGE) {
                        detectTapGestures(
                            onTap = {
                                if (isCommitting[0]) return@detectTapGestures
                                val cur = latestItem.value
                                cur.mediaItem?.let { latestPhotoPreview.value(it) }
                                    ?: cur.fileItem?.let { latestFileOpen.value(it) }
                            }
                        )
                    }
                }
                .then(dragModifier),
            shape = RoundedCornerShape(22.dp),
            color = if (isMediaCard) SiftInk else colors.heroCardBackground,
            border = if (isMediaCard) null else BorderStroke(1.dp, colors.subtleDivider),
            shadowElevation = 6.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (currentItem.kind) {
                    SwipeItemKind.VIDEO -> {
                        if (isVideoActive) {
                            InPlaceVideoCardPlayer(
                                item = currentItem,
                                resolvedSizeBytes = resolvedSizeBytes,
                                initialPositionMs = initialVideoPositionMs,
                                onSavePosition = onSaveVideoPosition,
                                onScrubbingChanged = { scrubbing -> isInteractingWithControls = scrubbing }
                            )
                        } else {
                            MediaThumbnailVisual(
                                item = currentItem,
                                context = context,
                                resolvedSizeBytes = resolvedSizeBytes,
                                showMetadataOverlay = true,
                                showVideoPlayHint = true,
                                onPlayVideo = {
                                    if (!isCommitting[0]) isVideoActive = true
                                }
                            )
                        }
                    }
                    SwipeItemKind.IMAGE -> {
                        MediaThumbnailVisual(
                            item = currentItem,
                            context = context,
                            resolvedSizeBytes = resolvedSizeBytes,
                            showMetadataOverlay = true,
                            showVideoPlayHint = false,
                            allowPinchZoom = true,
                            onZoomedChanged = { zoomed -> isImageZoomed = zoomed },
                            onPlayVideo = {}
                        )
                    }
                    SwipeItemKind.PDF -> {
                        InlinePdfPreview(
                            item = currentItem,
                            onInteractingChanged = { busy -> isInteractingWithControls = busy },
                            onOpenExternal = { currentItem.fileItem?.let(latestFileOpen.value) }
                        )
                        SwipeCardInfoBar(
                            item = currentItem,
                            resolvedSizeBytes = resolvedSizeBytes,
                            onDarkScrim = false,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                    SwipeItemKind.TEXT -> {
                        InlineTextPreview(
                            item = currentItem,
                            onOpenExternal = { currentItem.fileItem?.let(latestFileOpen.value) }
                        )
                        SwipeCardInfoBar(
                            item = currentItem,
                            resolvedSizeBytes = resolvedSizeBytes,
                            onDarkScrim = false,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                    SwipeItemKind.AUDIO -> {
                        InlineAudioPreview(
                            item = currentItem,
                            onScrubbingChanged = { scrubbing -> isInteractingWithControls = scrubbing }
                        )
                        SwipeCardInfoBar(
                            item = currentItem,
                            resolvedSizeBytes = resolvedSizeBytes,
                            onDarkScrim = false,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                    SwipeItemKind.ARCHIVE -> {
                        InlineArchivePreview(
                            item = currentItem,
                            resolvedSizeBytes = resolvedSizeBytes,
                            onOpenExternal = { currentItem.fileItem?.let(latestFileOpen.value) }
                        )
                        SwipeCardInfoBar(
                            item = currentItem,
                            resolvedSizeBytes = resolvedSizeBytes,
                            onDarkScrim = false,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                    SwipeItemKind.OTHER -> {
                        InlineGenericFilePreview(
                            item = currentItem,
                            resolvedSizeBytes = resolvedSizeBytes,
                            onOpenExternal = { currentItem.fileItem?.let(latestFileOpen.value) }
                        )
                        SwipeCardInfoBar(
                            item = currentItem,
                            resolvedSizeBytes = resolvedSizeBytes,
                            onDarkScrim = false,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }

                SwipeStamp(
                    label = "KEEP",
                    iconRes = R.drawable.ic_check,
                    accentColor = SiftKeepGreen,
                    alignment = Alignment.TopStart,
                    rotationDeg = -12f,
                    alphaProvider = { (offsetX.value / swipeThresholdPx).coerceIn(0f, 1f) }
                )

                SwipeStamp(
                    label = "DELETE",
                    iconRes = R.drawable.ic_trash,
                    accentColor = SiftCoral,
                    alignment = Alignment.TopEnd,
                    rotationDeg = 12f,
                    alphaProvider = { (-offsetX.value / swipeThresholdPx).coerceIn(0f, 1f) }
                )

                if (!usesVerticalScroll && currentItem.mediaItem != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 18.dp)
                            .graphicsLayer {
                                alpha = ((-offsetY.value - 35f) / upThresholdPx).coerceIn(0f, 1f)
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_up),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "DETAILS",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipePreviewBackCard(item: SwipeItem, context: Context) {
    val colors = LocalSiftColors.current
    if (item.kind == SwipeItemKind.IMAGE || item.kind == SwipeItemKind.VIDEO) {
        MediaThumbnailVisual(
            item = item,
            context = context,
            resolvedSizeBytes = item.sizeBytes,
            showMetadataOverlay = false,
            showVideoPlayHint = item.isVideo,
            onPlayVideo = {}
        )
    } else {
        val iconRes = when (item.kind) {
            SwipeItemKind.PDF -> R.drawable.ic_file_pdf
            SwipeItemKind.TEXT -> R.drawable.ic_file_doc
            SwipeItemKind.AUDIO -> R.drawable.ic_file_audio
            SwipeItemKind.ARCHIVE -> R.drawable.ic_file_archive
            else -> R.drawable.ic_file_generic
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.accentText,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = colors.heroCardContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SwipeStamp(
    label: String,
    iconRes: Int,
    accentColor: Color,
    alignment: Alignment,
    rotationDeg: Float,
    alphaProvider: () -> Float
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Row(
            modifier = Modifier
                .align(alignment)
                .graphicsLayer {
                    val a = alphaProvider()
                    alpha = a
                    rotationZ = rotationDeg
                    val s = 0.88f + (0.12f * a)
                    scaleX = s
                    scaleY = s
                }
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .border(2.5.dp, accentColor, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                ),
                color = accentColor
            )
        }
    }
}

@Composable
private fun MediaThumbnailVisual(
    item: SwipeItem,
    context: Context,
    resolvedSizeBytes: Long,
    showMetadataOverlay: Boolean,
    showVideoPlayHint: Boolean,
    allowPinchZoom: Boolean = false,
    onZoomedChanged: (Boolean) -> Unit = {},
    onPlayVideo: () -> Unit
) {
    val request = remember(item.contentUri, item.isVideo) {
        ImageRequest.Builder(context)
            .data(item.contentUri)
            .apply {
                if (item.isVideo) videoFrameMillis(600L)
            }
            .crossfade(140)
            .build()
    }

    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(item.id) { mutableStateOf(Offset.Zero) }
    var containerSize by remember(item.id) { mutableStateOf(IntSize.Zero) }
    val latestZoomChanged = rememberUpdatedState(onZoomedChanged)

    LaunchedEffect(scale) {
        latestZoomChanged.value(scale > 1.02f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SiftInk)
            .onSizeChanged { containerSize = it }
            .then(
                if (allowPinchZoom) {
                    Modifier
                        .pointerInput(item.id) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2 || scale > 1.02f) {
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        if (nextScale <= 1.01f) {
                                            scale = 1f
                                            panOffset = Offset.Zero
                                        } else {
                                            scale = nextScale
                                            val maxX = ((containerSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                            val maxY = ((containerSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                            panOffset = Offset(
                                                x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                                y = (panOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                            )
                                        }
                                        if (pressedCount >= 2 || scale > 1.02f) {
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .pointerInput(item.id) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.02f) {
                                        scale = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        scale = 2.2f
                                    }
                                }
                            )
                        }
                } else {
                    Modifier
                }
            )
    ) {
        AsyncImage(
            model = request,
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        )

        if (showVideoPlayHint) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable(role = Role.Button, onClick = onPlayVideo),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play),
                    contentDescription = "Play video in preview",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        if (showMetadataOverlay) {
            SwipeCardInfoBar(
                item = item,
                resolvedSizeBytes = resolvedSizeBytes,
                onDarkScrim = true,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@OptIn(UnstableApi::class)
internal fun buildSiftExoPlayer(
    context: Context,
    preferSoftwareDecoder: Boolean
): ExoPlayer {
    val selector = if (preferSoftwareDecoder) {
        MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
            MediaCodecUtil.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
                .sortedBy { info ->
                    val isGoldfish = info.name.contains("goldfish", ignoreCase = true)
                    when {
                        info.softwareOnly && !isGoldfish -> 0
                        !isGoldfish -> 1
                        else -> 2
                    }
                }
        }
    } else {
        MediaCodecSelector.DEFAULT
    }
    val renderersFactory = DefaultRenderersFactory(context)
        .setEnableDecoderFallback(true)
        .setMediaCodecSelector(selector)
    return ExoPlayer.Builder(context, renderersFactory).build()
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SiftVideoSeekBar(
    value: Float,
    maxValue: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fraction = if (maxValue > 0f) (value / maxValue).coerceIn(0f, 1f) else 0f
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = 0f..maxValue,
        modifier = modifier,
        thumb = {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        },
        track = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.30f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White)
                )
            }
        }
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun InPlaceVideoCardPlayer(
    item: SwipeItem,
    resolvedSizeBytes: Long,
    initialPositionMs: Long,
    onSavePosition: (String, Long) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestSave = rememberUpdatedState(onSavePosition)
    val latestScrubCallback = rememberUpdatedState(onScrubbingChanged)

    var useSoftwareFallback by remember(item.id) { mutableStateOf(false) }
    var playerError by remember(item.id) { mutableStateOf<String?>(null) }
    var isPlaying by remember(item.id) { mutableStateOf(true) }
    var playbackState by remember(item.id) { mutableIntStateOf(Player.STATE_BUFFERING) }
    var isMuted by remember(item.id) { mutableStateOf(false) }
    var showControls by remember(item.id) { mutableStateOf(true) }
    var durationMs by remember(item.id) { mutableLongStateOf(item.durationMs.coerceAtLeast(0L)) }
    var positionMs by remember(item.id) { mutableLongStateOf(initialPositionMs.coerceAtLeast(0L)) }
    var isScrubbing by remember(item.id) { mutableStateOf(false) }
    var scrubTargetMs by remember(item.id) { mutableFloatStateOf(initialPositionMs.toFloat()) }

    val initialAspect = remember(item.id) {
        if (item.width > 0 && item.height > 0) {
            (item.width.toFloat() / item.height.toFloat()).coerceIn(0.35f, 2.8f)
        } else {
            16f / 9f
        }
    }
    var videoAspect by remember(item.id) { mutableFloatStateOf(initialAspect) }

    val exoPlayer = remember(item.id, useSoftwareFallback) {
        buildSiftExoPlayer(context, useSoftwareFallback).apply {
            setMediaItem(ExoMediaItem.fromUri(item.contentUri.toUri()))
            val resumeMs = if (useSoftwareFallback) positionMs else initialPositionMs
            if (resumeMs > 0L) seekTo(resumeMs)
            volume = if (isMuted) 0f else 1f
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer, lifecycleOwner, item.id) {
        val playerListener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_READY) playerError = null
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
                if (state == Player.STATE_ENDED) {
                    isPlaying = false
                    showControls = true
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!useSoftwareFallback) {
                    positionMs = exoPlayer.currentPosition.coerceAtLeast(positionMs)
                    useSoftwareFallback = true
                } else {
                    isPlaying = false
                    playbackState = Player.STATE_IDLE
                    playerError = error.localizedMessage ?: "Video playback failed."
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                    if (ratio in 0.25f..4f) videoAspect = ratio
                }
            }
        }
        exoPlayer.addListener(playerListener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
                latestSave.value(item.id, exoPlayer.currentPosition.coerceAtLeast(0L))
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            latestScrubCallback.value(false)
            latestSave.value(item.id, exoPlayer.currentPosition.coerceAtLeast(0L))
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(playerListener)
            exoPlayer.stop()
            exoPlayer.clearVideoSurface()
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, playbackState) {
        while (isActive) {
            if (!isScrubbing) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            }
            delay(200L)
        }
    }

    fun togglePlayOrReplay() {
        when {
            playbackState == Player.STATE_ENDED -> {
                exoPlayer.seekTo(0L)
                positionMs = 0L
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            }
            exoPlayer.isPlaying -> exoPlayer.pause()
            else -> exoPlayer.play()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SiftInk),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    exoPlayer.setVideoTextureView(tv)
                    tv.tag = exoPlayer
                }
            },
            update = { tv ->
                if (tv.tag !== exoPlayer) {
                    exoPlayer.setVideoTextureView(tv)
                    tv.tag = exoPlayer
                }
            },
            modifier = Modifier.aspectRatio(videoAspect)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.id) {
                    detectTapGestures(onTap = { showControls = !showControls })
                }
        )

        if (playerError != null) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Unable to play video",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
                TextButton(
                    onClick = {
                        playerError = null
                        playbackState = Player.STATE_BUFFERING
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    }
                ) {
                    Text("Retry", color = Color.White)
                }
            }
        } else if (playbackState == Player.STATE_BUFFERING) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 3.dp,
                modifier = Modifier.size(40.dp)
            )
        } else if (playbackState == Player.STATE_ENDED || !isPlaying) {
            Box(
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable(role = Role.Button) { togglePlayOrReplay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        if (playbackState == Player.STATE_ENDED) R.drawable.ic_restore else R.drawable.ic_play
                    ),
                    contentDescription = if (playbackState == Player.STATE_ENDED) "Replay video" else "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = showControls || playbackState == Player.STATE_ENDED || !isPlaying,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                        )
                    )
                    .pointerInput(item.id) {
                        detectDragGestures(
                            onDragStart = { latestScrubCallback.value(true) },
                            onDragEnd = { latestScrubCallback.value(false) },
                            onDragCancel = { latestScrubCallback.value(false) },
                            onDrag = { change, _ -> change.consume() }
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "${item.displayName} · ${FormatUtils.formatFileSizeDisplay(resolvedSizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
                val sliderVal = if (isScrubbing) scrubTargetMs else positionMs.toFloat().coerceIn(0f, safeDuration)

                SiftVideoSeekBar(
                    value = sliderVal,
                    maxValue = safeDuration,
                    onValueChange = { next ->
                        if (!isScrubbing) {
                            isScrubbing = true
                            latestScrubCallback.value(true)
                        }
                        scrubTargetMs = next
                    },
                    onValueChangeFinished = {
                        val seekPos = scrubTargetMs.toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
                        exoPlayer.seekTo(seekPos)
                        positionMs = seekPos
                        isScrubbing = false
                        latestScrubCallback.value(false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { togglePlayOrReplay() },
                            modifier = Modifier.size(40.dp)
                        ) {
                            val icon = when {
                                playbackState == Player.STATE_ENDED -> R.drawable.ic_restore
                                isPlaying -> R.drawable.ic_pause
                                else -> R.drawable.ic_play
                            }
                            val desc = when {
                                playbackState == Player.STATE_ENDED -> "Replay"
                                isPlaying -> "Pause"
                                else -> "Play"
                            }
                            Icon(
                                painter = painterResource(icon),
                                contentDescription = desc,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        val displayPos = if (isScrubbing) scrubTargetMs.toLong() else positionMs
                        Text(
                            text = "${FormatUtils.formatDuration(displayPos)} / ${FormatUtils.formatDuration(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.folderName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted) 0f else 1f
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
                                ),
                                contentDescription = if (isMuted) "Unmute video" else "Mute video",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

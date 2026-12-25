package com.sift.gallery.ui.screens

import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.sift.gallery.R
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.SortDecision
import com.sift.gallery.ui.components.SiftVideoSeekBar
import com.sift.gallery.ui.components.buildSiftExoPlayer
import com.sift.gallery.ui.theme.SiftCoralDeep
import com.sift.gallery.ui.theme.SiftKeepGreen
import com.sift.gallery.utils.FormatUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun MediaPreviewScreen(
    item: MediaItem?,
    onBack: () -> Unit,
    onShowInfo: (MediaItem) -> Unit,
    onDecision: (MediaItem, SortDecision) -> Unit
) {
    val background = Color(0xFF0B0A0A)
    var showChrome by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
    ) {
        if (item == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Media unavailable",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Spacer(modifier = Modifier.size(12.dp))
                Button(onClick = onBack) {
                    Text("Go Back")
                }
            }
            return@Box
        }

        if (item.isVideo) {
            FullVideoPlayerContent(
                item = item,
                showChrome = showChrome,
                onToggleChrome = { showChrome = !showChrome },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            ZoomablePhotoContent(
                item = item,
                onTap = { showChrome = !showChrome },
                modifier = Modifier.fillMaxSize()
            )
        }

        AnimatedVisibility(
            visible = showChrome || item.isVideo,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Close preview",
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatShortDate(item.effectiveDateMs)}  ${FormatUtils.formatBytes(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
                IconButton(
                    onClick = { onShowInfo(item) },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_info),
                        contentDescription = "Media info",
                        tint = Color.White
                    )
                }
            }
        }

        if (showChrome && !item.isVideo) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        onDecision(item, SortDecision.DELETE)
                        onBack()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SiftCoralDeep,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trash),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = {
                        onDecision(item, SortDecision.KEEP)
                        onBack()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SiftKeepGreen,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Keep", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhotoContent(
    item: MediaItem,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    val request = remember(item.contentUri) {
        ImageRequest.Builder(context)
            .data(item.contentUri)
            .size(Size.ORIGINAL)
            .build()
    }

    Box(
        modifier = modifier
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.6f
                        }
                    }
                )
            }
            .pointerInput(item.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    if (newScale > 1f) {
                        val maxX = (size.width * (newScale - 1f)) / 2f
                        val maxY = (size.height * (newScale - 1f)) / 2f
                        offset = Offset(
                            x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                            y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                        )
                    } else {
                        offset = Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center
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
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FullVideoPlayerContent(
    item: MediaItem,
    showChrome: Boolean,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var useSoftwareFallback by remember(item.id) { mutableStateOf(false) }
    var playerError by remember(item.id) { mutableStateOf<String?>(null) }
    var isPlaying by remember(item.id) { mutableStateOf(true) }
    var playbackState by remember(item.id) { mutableIntStateOf(Player.STATE_BUFFERING) }
    var isMuted by remember(item.id) { mutableStateOf(false) }
    var durationMs by remember(item.id) { mutableLongStateOf(item.durationMs.coerceAtLeast(0L)) }
    var positionMs by remember(item.id) { mutableLongStateOf(0L) }
    var isScrubbing by remember(item.id) { mutableStateOf(false) }
    var scrubTargetMs by remember(item.id) { mutableFloatStateOf(0f) }

    val initialAspect = remember(item.id) {
        if (item.width > 0 && item.height > 0) {
            (item.width.toFloat() / item.height.toFloat()).coerceIn(0.35f, 2.8f)
        } else {
            16f / 9f
        }
    }
    var videoAspect by remember(item.id) { mutableFloatStateOf(initialAspect) }

    val exoPlayer = remember(item.contentUri, useSoftwareFallback) {
        buildSiftExoPlayer(context, useSoftwareFallback).apply {
            setMediaItem(ExoMediaItem.fromUri(item.contentUri.toUri()))
            if (useSoftwareFallback && positionMs > 0L) {
                seekTo(positionMs)
            }
            volume = if (isMuted) 0f else 1f
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_READY) playerError = null
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
                if (state == Player.STATE_ENDED) isPlaying = false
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
        exoPlayer.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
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
        modifier = modifier.pointerInput(item.id) {
            detectTapGestures(onTap = { onToggleChrome() })
        },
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
                Text("Unable to play video", style = MaterialTheme.typography.titleSmall, color = Color.White)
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
            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
        } else if (playbackState == Player.STATE_ENDED || !isPlaying) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(role = Role.Button) { togglePlayOrReplay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        if (playbackState == Player.STATE_ENDED) R.drawable.ic_restore else R.drawable.ic_play
                    ),
                    contentDescription = if (playbackState == Player.STATE_ENDED) "Replay" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = showChrome || playbackState == Player.STATE_ENDED || !isPlaying,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                val safeDur = durationMs.coerceAtLeast(1L).toFloat()
                SiftVideoSeekBar(
                    value = if (isScrubbing) scrubTargetMs else positionMs.toFloat().coerceIn(0f, safeDur),
                    maxValue = safeDur,
                    onValueChange = {
                        isScrubbing = true
                        scrubTargetMs = it
                    },
                    onValueChangeFinished = {
                        val pos = scrubTargetMs.toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
                        exoPlayer.seekTo(pos)
                        positionMs = pos
                        isScrubbing = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { togglePlayOrReplay() }) {
                            Icon(
                                painter = painterResource(
                                    when {
                                        playbackState == Player.STATE_ENDED -> R.drawable.ic_restore
                                        isPlaying -> R.drawable.ic_pause
                                        else -> R.drawable.ic_play
                                    }
                                ),
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White
                            )
                        }
                        val shownPos = if (isScrubbing) scrubTargetMs.toLong() else positionMs
                        Text(
                            text = "${FormatUtils.formatDuration(shownPos)} / ${FormatUtils.formatDuration(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            exoPlayer.volume = if (isMuted) 0f else 1f
                        }
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
                            ),
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

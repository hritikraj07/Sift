package com.sift.gallery.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.sift.gallery.R
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.FileCategory
import com.sift.gallery.domain.model.SwipeItem
import com.sift.gallery.domain.model.SwipeItemKind
import com.sift.gallery.media.ArchivePreviewData
import com.sift.gallery.media.DocumentBlock
import com.sift.gallery.media.DocumentPreviewData
import com.sift.gallery.media.DocumentPreviewParser
import com.sift.gallery.ui.theme.LocalSiftColors
import com.sift.gallery.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * Resolves the real stored file size from ContentResolver / file descriptor
 * without blocking preview rendering. Returns `-1L` if unavailable.
 */
suspend fun resolveActualFileSizeBytes(
    context: Context,
    uriString: String,
    fallbackBytes: Long
): Long = withContext(Dispatchers.IO) {
    val uri = runCatching { uriString.toUri() }.getOrNull() ?: return@withContext fallbackBytes
    val queriedSize = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else -1L
            } else -1L
        } ?: -1L
    }.getOrDefault(-1L)
    if (queriedSize > 0L) return@withContext queriedSize

    val statSize = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    }.getOrDefault(-1L)
    if (statSize > 0L) return@withContext statSize

    if (fallbackBytes > 0L) fallbackBytes else -1L
}

/**
 * Unobtrusive filename + actual file size bar rendered inside every swipe card.
 * Example: `IMG_20261225.jpg · 3.42 MB` or `Document.pdf · 845 KB`.
 */
@Composable
fun SwipeCardInfoBar(
    item: SwipeItem,
    resolvedSizeBytes: Long,
    onDarkScrim: Boolean,
    modifier: Modifier = Modifier,
    extraMeta: String? = null
) {
    val colors = LocalSiftColors.current
    val primaryTextColor = if (onDarkScrim) Color.White else colors.heroCardContent
    val secondaryTextColor = if (onDarkScrim) Color.White.copy(alpha = 0.80f) else colors.heroCardMuted
    val sizeText = FormatUtils.formatFileSizeDisplay(resolvedSizeBytes)

    val containerModifier = if (onDarkScrim) {
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                )
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    } else {
        modifier
            .fillMaxWidth()
            .background(colors.heroCardBackground.copy(alpha = 0.96f))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    }

    Column(
        modifier = containerModifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (item.isVideo && item.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (onDarkScrim) Color.White.copy(alpha = 0.22f) else colors.surfaceSoft
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = FormatUtils.formatDuration(item.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryTextColor
                    )
                }
            }
            Text(
                text = "${item.displayName} · $sizeText",
                style = MaterialTheme.typography.labelLarge,
                color = primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        val subtitle = buildList {
            if (!extraMeta.isNullOrBlank()) add(extraMeta)
            if (item.folderName.isNotBlank()) add(item.folderName)
            if (item.dateMs > 0L) add(FormatUtils.formatShortDate(item.dateMs))
        }.joinToString(" · ")
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun InlinePdfPreview(
    item: SwipeItem,
    onInteractingChanged: (Boolean) -> Unit,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalSiftColors.current
    val scope = rememberCoroutineScope()
    val latestInteracting = rememberUpdatedState(onInteractingChanged)
    val listState = rememberLazyListState()

    var pageRatios by remember(item.contentUri) { mutableStateOf<List<Float>>(emptyList()) }
    var isOpening by remember(item.contentUri) { mutableStateOf(true) }
    var errorMessage by remember(item.contentUri) { mutableStateOf<String?>(null) }

    val sessionHolder = remember(item.contentUri) { mutableStateOf<PdfSession?>(null) }
    val pageCache = remember(item.contentUri) {
        object : LruCache<Int, Bitmap>(6) {}
    }

    val currentPageIndex by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }

    DisposableEffect(item.contentUri) {
        onDispose {
            latestInteracting.value(false)
            pageCache.evictAll()
            sessionHolder.value?.close()
            sessionHolder.value = null
        }
    }

    LaunchedEffect(item.contentUri) {
        isOpening = true
        errorMessage = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = context.contentResolver.openFileDescriptor(item.contentUri.toUri(), "r")
                    ?: error("Could not open PDF file.")
                val renderer = PdfRenderer(pfd)
                val session = PdfSession(pfd, renderer)
                val total = renderer.pageCount
                if (total <= 0) {
                    session.close()
                    error("PDF has no pages.")
                }
                val ratios = MutableList(total) { 0.72f }
                val inspectCount = total.coerceAtMost(40)
                for (i in 0 until inspectCount) {
                    renderer.openPage(i).use { p ->
                        if (p.height > 0 && p.width > 0) {
                            ratios[i] = (p.width.toFloat() / p.height.toFloat()).coerceIn(0.4f, 2.2f)
                        }
                    }
                }
                val fallbackRatio = ratios.firstOrNull() ?: 0.72f
                for (i in inspectCount until total) {
                    ratios[i] = fallbackRatio
                }
                session to ratios
            }
        }
        opened.onSuccess { (session, ratios) ->
            sessionHolder.value = session
            pageRatios = ratios
            isOpening = false
        }.onFailure { err ->
            errorMessage = err.localizedMessage ?: "PDF preview unavailable."
            isOpening = false
        }
    }

    val pageCount = pageRatios.size

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.heroCardBackground)
            .padding(bottom = 58.dp)
    ) {
        if (pageCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceSoft)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Page ${(currentPageIndex + 1).coerceIn(1, pageCount)} of $pageCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.heroCardContent,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = currentPageIndex > 0,
                        onClick = {
                            scope.launch {
                                listState.animateScrollToItem((currentPageIndex - 1).coerceAtLeast(0))
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text("Prev")
                    }
                    TextButton(
                        enabled = currentPageIndex < pageCount - 1,
                        onClick = {
                            scope.launch {
                                listState.animateScrollToItem((currentPageIndex + 1).coerceAtMost(pageCount - 1))
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text("Next")
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.surfaceSoft),
            contentAlignment = Alignment.Center
        ) {
            when {
                isOpening -> {
                    CircularProgressIndicator(
                        color = colors.accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                }
                errorMessage != null -> {
                    UnsupportedPreviewBody(
                        iconRes = R.drawable.ic_file_pdf,
                        title = "PDF preview unavailable",
                        message = errorMessage.orEmpty(),
                        onOpenExternal = onOpenExternal
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            count = pageCount,
                            key = { idx -> "${item.contentUri}_p_$idx" }
                        ) { idx ->
                            val ratio = pageRatios[idx]
                            val session = sessionHolder.value
                            val pageBitmap by produceState<Bitmap?>(
                                initialValue = pageCache.get(idx),
                                key1 = session,
                                key2 = idx
                            ) {
                                if (session == null || value != null) return@produceState
                                val bmp = session.renderPage(idx)
                                if (bmp != null) {
                                    pageCache.put(idx, bmp)
                                    value = bmp
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White)
                                    .border(1.dp, colors.subtleDivider, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (pageBitmap != null) {
                                    Image(
                                        bitmap = pageBitmap!!.asImageBitmap(),
                                        contentDescription = "${item.displayName}, page ${idx + 1}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        color = colors.accent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private class PdfSession(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    private val mutex = Mutex()

    @Volatile
    private var closed = false

    suspend fun renderPage(index: Int): Bitmap? = mutex.withLock {
        if (closed) return@withLock null
        withContext(Dispatchers.IO) {
            runCatching {
                val total = renderer.pageCount
                if (index !in 0 until total) return@runCatching null
                renderer.openPage(index).use { page ->
                    val targetWidth = 1080
                    val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1).toFloat()
                    val targetHeight = (page.height * scale).toInt().coerceIn(200, 2200)
                    createBitmap(targetWidth, targetHeight).also { bmp ->
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }.getOrNull()
        }
    }

    fun close() {
        closed = true
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

@Composable
fun InlineTextPreview(
    item: SwipeItem,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalSiftColors.current

    val loadState by produceState<DocumentPreviewData?>(
        initialValue = null,
        key1 = item.contentUri,
        key2 = item.extension
    ) {
        value = DocumentPreviewParser.loadDocument(context, item.contentUri.toUri(), item.extension)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.heroCardBackground)
            .padding(bottom = 58.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceSoft)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_file_doc),
                    contentDescription = null,
                    tint = colors.accentText,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.extension.uppercase().ifBlank { "DOC" },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.heroCardContent
                )
            }
            TextButton(
                onClick = onOpenExternal,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text("Open")
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val data = loadState
            when {
                data == null -> {
                    CircularProgressIndicator(
                        color = colors.accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(32.dp)
                    )
                }
                data.error != null -> {
                    UnsupportedPreviewBody(
                        iconRes = R.drawable.ic_file_doc,
                        title = "Document preview unavailable",
                        message = data.error,
                        onOpenExternal = onOpenExternal
                    )
                }
                data.blocks.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(data.blocks) { block ->
                            when (block) {
                                is DocumentBlock.Heading -> {
                                    Text(
                                        text = block.text,
                                        style = when (block.level) {
                                            1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                            2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                            else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        },
                                        color = colors.heroCardContent
                                    )
                                }
                                is DocumentBlock.Paragraph -> {
                                    val annotated = remember(block.runs) {
                                        buildAnnotatedString {
                                            block.runs.forEach { run ->
                                                withStyle(
                                                    SpanStyle(
                                                        fontWeight = if (run.bold) FontWeight.Bold else FontWeight.Normal,
                                                        fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal
                                                    )
                                                ) {
                                                    append(run.text)
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = annotated,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.heroCardContent
                                    )
                                }
                                is DocumentBlock.Table -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, colors.subtleDivider, RoundedCornerShape(8.dp))
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        block.rows.forEachIndexed { rowIdx, cells ->
                                            Row(
                                                modifier = Modifier
                                                    .background(
                                                        if (rowIdx == 0) colors.surfaceSoft else Color.Transparent
                                                    )
                                            ) {
                                                cells.forEach { cell ->
                                                    Text(
                                                        text = cell,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontWeight = if (rowIdx == 0) FontWeight.SemiBold else FontWeight.Normal
                                                        ),
                                                        color = colors.heroCardContent,
                                                        modifier = Modifier
                                                            .width(120.dp)
                                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                                    )
                                                }
                                            }
                                            if (rowIdx < block.rows.lastIndex) {
                                                HorizontalDivider(color = colors.subtleDivider)
                                            }
                                        }
                                    }
                                }
                                is DocumentBlock.EmbeddedImage -> {
                                    Image(
                                        bitmap = block.bitmap.asImageBitmap(),
                                        contentDescription = block.name,
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, colors.subtleDivider, RoundedCornerShape(8.dp))
                                    )
                                }
                            }
                        }
                        if (data.truncated) {
                            item {
                                Text(
                                    text = "Preview truncated to keep scrolling smooth. Tap Open to view full document.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.heroCardMuted
                                )
                            }
                        }
                    }
                }
                else -> {
                    val vScroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(vScroll)
                            .then(
                                if (data.isCode) Modifier.horizontalScroll(rememberScrollState())
                                else Modifier
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        data.note?.let { note ->
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.heroCardMuted
                            )
                        }
                        Text(
                            text = data.plainText.orEmpty().ifBlank { "(Empty document)" },
                            style = if (data.isCode) {
                                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            color = colors.heroCardContent
                        )
                        if (data.truncated) {
                            Text(
                                text = "Preview truncated at 128 KB. Tap Open to view full file.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.heroCardMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun InlineAudioPreview(
    item: SwipeItem,
    onScrubbingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalSiftColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestScrubCallback = rememberUpdatedState(onScrubbingChanged)

    data class AudioMeta(
        val artwork: Bitmap? = null,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val durationMs: Long = 0L
    )

    val audioMeta by produceState(initialValue = AudioMeta(), key1 = item.contentUri) {
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, item.contentUri.toUri())
                val artBytes = retriever.embeddedPicture
                val bmp = artBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                AudioMeta(
                    artwork = bmp,
                    title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                    artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                    album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                    durationMs = dur
                )
            } catch (_: Throwable) {
                AudioMeta()
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    var isPlaying by remember(item.id) { mutableStateOf(false) }
    var playbackState by remember(item.id) { mutableIntStateOf(Player.STATE_IDLE) }
    var isMuted by remember(item.id) { mutableStateOf(false) }
    var durationMs by remember(item.id) { mutableLongStateOf(item.durationMs.coerceAtLeast(0L)) }
    var positionMs by remember(item.id) { mutableLongStateOf(0L) }
    var isScrubbing by remember(item.id) { mutableStateOf(false) }
    var scrubTargetMs by remember(item.id) { mutableFloatStateOf(0f) }
    var playerError by remember(item.id) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(item.id) {
        buildSiftExoPlayer(context, preferSoftwareDecoder = false).apply {
            setMediaItem(ExoMediaItem.fromUri(item.contentUri.toUri()))
            prepare()
            playWhenReady = false
        }
    }

    LaunchedEffect(audioMeta.durationMs) {
        if (durationMs <= 0L && audioMeta.durationMs > 0L) {
            durationMs = audioMeta.durationMs
        }
    }

    DisposableEffect(exoPlayer, lifecycleOwner, item.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
                if (state == Player.STATE_ENDED) isPlaying = false
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                playerError = "Audio playback failed."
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
            latestScrubCallback.value(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, playbackState) {
        while (isActive && isPlaying) {
            if (!isScrubbing) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            }
            delay(200.milliseconds)
        }
    }

    fun togglePlay() {
        when {
            playbackState == Player.STATE_ENDED -> {
                exoPlayer.seekTo(0L)
                positionMs = 0L
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            }
            exoPlayer.isPlaying -> exoPlayer.pause()
            else -> {
                playerError = null
                if (playbackState == Player.STATE_IDLE) exoPlayer.prepare()
                exoPlayer.play()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.heroCardBackground)
            .padding(horizontal = 24.dp)
            .padding(top = 28.dp, bottom = 74.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(180.dp),
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceSoft,
            border = BorderStroke(1.dp, colors.subtleDivider)
        ) {
            if (audioMeta.artwork != null) {
                Image(
                    bitmap = audioMeta.artwork!!.asImageBitmap(),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_file_audio),
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(64.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = audioMeta.title?.takeIf { it.isNotBlank() } ?: item.displayName,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.heroCardContent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        val artistLine = listOfNotNull(
            audioMeta.artist?.takeIf { it.isNotBlank() },
            audioMeta.album?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        if (artistLine.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = artistLine,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.heroCardMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (playerError != null) {
            Text(
                text = playerError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.deleteColor
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Consume drag gestures so seeking never triggers Keep/Delete swipe.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.navBarBackground)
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
            val safeDur = durationMs.coerceAtLeast(1L).toFloat()
            val curVal = if (isScrubbing) scrubTargetMs else positionMs.toFloat().coerceIn(0f, safeDur)
            SiftVideoSeekBar(
                value = curVal,
                maxValue = safeDur,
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
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(role = Role.Button) { togglePlay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(
                                when {
                                    playbackState == Player.STATE_ENDED -> R.drawable.ic_restore
                                    isPlaying -> R.drawable.ic_pause
                                    else -> R.drawable.ic_play
                                }
                            ),
                            contentDescription = if (isPlaying) "Pause audio" else "Play audio",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    val displayPos = if (isScrubbing) scrubTargetMs.toLong() else positionMs
                    Text(
                        text = "${FormatUtils.formatDuration(displayPos)} / ${FormatUtils.formatDuration(durationMs)}",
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
                        contentDescription = if (isMuted) "Unmute audio" else "Mute audio",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun InlineArchivePreview(
    item: SwipeItem,
    resolvedSizeBytes: Long,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalSiftColors.current

    val summary by produceState(
        initialValue = ArchivePreviewData(),
        key1 = item.contentUri,
        key2 = item.extension
    ) {
        value = DocumentPreviewParser.inspectZipArchive(context, item.contentUri.toUri(), item.extension)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.heroCardBackground)
            .padding(bottom = 58.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceSoft)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_file_archive),
                    contentDescription = null,
                    tint = colors.accentText,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (summary.totalCount > 0) {
                        "${item.extension.uppercase().ifBlank { "ARCHIVE" }} · ${FormatUtils.formatCount(summary.totalCount, "entry", "entries")}"
                    } else {
                        "${item.extension.uppercase().ifBlank { "ARCHIVE" }} · ${FormatUtils.formatFileSizeDisplay(resolvedSizeBytes)}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.heroCardContent
                )
            }
            TextButton(
                onClick = onOpenExternal,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text("Open")
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when {
                !summary.inspected -> {
                    CircularProgressIndicator(
                        color = colors.accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(32.dp)
                    )
                }
                summary.error != null -> {
                    UnsupportedPreviewBody(
                        iconRes = R.drawable.ic_file_archive,
                        title = item.displayName,
                        message = summary.error.orEmpty(),
                        onOpenExternal = onOpenExternal
                    )
                }
                summary.entries.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(summary.entries) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceSoft)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (entry.isDirectory) R.drawable.ic_folder else R.drawable.ic_file_generic
                                    ),
                                    contentDescription = null,
                                    tint = colors.accentText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.heroCardContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!entry.isDirectory && entry.sizeBytes >= 0L) {
                                    Text(
                                        text = FormatUtils.formatFileSizeDisplay(entry.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.heroCardMuted
                                    )
                                }
                            }
                        }
                        if (summary.truncated) {
                            item {
                                Text(
                                    text = "Showing first ${summary.entries.size} of ${summary.totalCount}+ entries. Archives are never extracted automatically.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.heroCardMuted,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
                else -> {
                    UnsupportedPreviewBody(
                        iconRes = R.drawable.ic_file_archive,
                        title = item.displayName,
                        message = "${item.extension.uppercase().ifBlank { "ARCHIVE" }} · ${FormatUtils.formatFileSizeDisplay(resolvedSizeBytes)}\nArchive contents are not extracted automatically.",
                        onOpenExternal = onOpenExternal
                    )
                }
            }
        }
    }
}

@Composable
fun InlineGenericFilePreview(
    item: SwipeItem,
    resolvedSizeBytes: Long,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalSiftColors.current

    val sniffedText by produceState<String?>(initialValue = null, key1 = item.contentUri) {
        value = DocumentPreviewParser.sniffSmallText(context, item.contentUri.toUri())
    }

    if (sniffedText != null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.heroCardBackground)
                .padding(bottom = 58.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceSoft)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.extension.uppercase().ifBlank { "PREVIEW" },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.heroCardContent
                )
                TextButton(
                    onClick = onOpenExternal,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Text("Open")
                }
            }
            Text(
                text = sniffedText.orEmpty(),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.heroCardContent,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            )
        }
        return
    }

    val iconRes = when (item.kind) {
        SwipeItemKind.PDF -> R.drawable.ic_file_pdf
        SwipeItemKind.TEXT -> R.drawable.ic_file_doc
        SwipeItemKind.AUDIO -> R.drawable.ic_file_audio
        SwipeItemKind.ARCHIVE -> R.drawable.ic_file_archive
        else -> when (item.fileItem?.category) {
            FileCategory.DOCUMENTS -> R.drawable.ic_file_doc
            FileCategory.PDFS -> R.drawable.ic_file_pdf
            FileCategory.DOWNLOADS -> R.drawable.ic_file_download
            FileCategory.AUDIO -> R.drawable.ic_file_audio
            FileCategory.ARCHIVES -> R.drawable.ic_file_archive
            else -> R.drawable.ic_file_generic
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.heroCardBackground)
            .padding(24.dp)
            .padding(bottom = 58.dp),
        contentAlignment = Alignment.Center
    ) {
        UnsupportedPreviewBody(
            iconRes = iconRes,
            title = item.displayName,
            message = listOfNotNull(
                item.mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                    ?: item.extension.uppercase().ifBlank { "File" },
                FormatUtils.formatFileSizeDisplay(resolvedSizeBytes),
                item.folderName.takeIf { it.isNotBlank() }
            ).joinToString(" · "),
            onOpenExternal = onOpenExternal
        )
    }
}

@Composable
private fun UnsupportedPreviewBody(
    iconRes: Int,
    title: String,
    message: String,
    onOpenExternal: () -> Unit
) {
    val colors = LocalSiftColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surfaceSoft)
                .border(1.dp, colors.subtleDivider, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.accentText,
                modifier = Modifier.size(38.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.heroCardContent,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.heroCardMuted,
            textAlign = TextAlign.Center
        )
        OutlinedButton(
            onClick = onOpenExternal,
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_open_in_new),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open externally")
        }
    }
}

fun SwipeItem.toDeviceFileFallback(): DeviceFileItem? = fileItem

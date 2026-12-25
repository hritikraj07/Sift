package com.sift.gallery.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.core.graphics.get
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.sift.gallery.database.MediaHashCacheEntity
import com.sift.gallery.domain.model.DuplicateGroup
import com.sift.gallery.domain.model.DuplicateKind
import com.sift.gallery.domain.model.DuplicateScanProgress
import com.sift.gallery.domain.model.DuplicateSensitivity
import com.sift.gallery.domain.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

class DuplicateDetector(private val context: Context) {

    data class DetectionOutput(
        val groups: List<DuplicateGroup>,
        val updatedCacheEntries: List<MediaHashCacheEntity>
    )

    private data class VisualSignature(
        val item: MediaItem,
        val pHash: Long,
        val dHash: Long,
        val meanColorRgb: Int,
        val aspect: Float,
        val pPopCount: Int
    )

    suspend fun findDuplicates(
        items: List<MediaItem>,
        cachedHashes: Map<Long, MediaHashCacheEntity>,
        scanSimilar: Boolean,
        sensitivity: DuplicateSensitivity,
        onProgress: (DuplicateScanProgress) -> Unit
    ): DetectionOutput = withContext(Dispatchers.IO) {
        val photos = items.filter { !it.isVideo }
        if (photos.size < 2) {
            onProgress(
                DuplicateScanProgress(
                    fraction = 1f,
                    scannedCount = photos.size,
                    totalCount = photos.size,
                    groupsFound = 0,
                    statusText = "Scan complete"
                )
            )
            return@withContext DetectionOutput(emptyList(), emptyList())
        }

        val updatedCache = HashMap<Long, MediaHashCacheEntity>(photos.size)
        val resultGroups = mutableListOf<DuplicateGroup>()

        // Stage 1: Exact content duplicates across ALL accessible folders using full SHA-256.
        // Grouping by identical non-zero byte size narrows candidates without losing any exact duplicate.
        val sizeBuckets = photos
            .filter { it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size > 1 }

        val shaCandidatesCount = sizeBuckets.sumOf { it.size }
        val totalStageUnits = (shaCandidatesCount + if (scanSimilar) photos.size else 0).coerceAtLeast(1)
        var unitsDone = 0

        val exactItemIds = HashSet<Long>()
        val exactGroupByItemId = HashMap<Long, List<MediaItem>>()

        onProgress(
            DuplicateScanProgress(
                fraction = 0.02f,
                scannedCount = 0,
                totalCount = photos.size,
                groupsFound = 0,
                statusText = "Checking exact file hashes across ${photos.size} photos..."
            )
        )

        for (bucket in sizeBuckets) {
            coroutineContext.ensureActive()
            val bySha = HashMap<String, MutableList<MediaItem>>()
            for (photo in bucket) {
                coroutineContext.ensureActive()
                val cached = cachedHashes[photo.id]?.takeIf {
                    it.sizeBytes == photo.sizeBytes && it.dateModifiedSec == photo.dateModifiedSec
                }
                val sha = cached?.sha256 ?: computeFullSha256(photo.contentUri.toUri())
                if (sha != null) {
                    bySha.getOrPut(sha) { mutableListOf() }.add(photo)
                    val baseEntry = updatedCache[photo.id] ?: cached ?: MediaHashCacheEntity(
                        mediaId = photo.id,
                        sizeBytes = photo.sizeBytes,
                        dateModifiedSec = photo.dateModifiedSec,
                        sha256 = sha,
                        pHash = null,
                        dHash = null,
                        meanColorRgb = null,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    updatedCache[photo.id] = baseEntry.copy(
                        sha256 = sha,
                        updatedAtMs = System.currentTimeMillis()
                    )
                }
                unitsDone++
                if (unitsDone % 12 == 0 || unitsDone == shaCandidatesCount) {
                    onProgress(
                        DuplicateScanProgress(
                            fraction = (unitsDone.toFloat() / totalStageUnits).coerceIn(0.02f, 0.95f),
                            scannedCount = unitsDone.coerceAtMost(photos.size),
                            totalCount = photos.size,
                            groupsFound = resultGroups.size,
                            statusText = "Checking exact file matches..."
                        )
                    )
                }
            }

            for ((sha, matches) in bySha) {
                if (matches.size > 1) {
                    val ordered = orderByKeepRecommendation(matches)
                    exactItemIds.addAll(ordered.map { it.id })
                    ordered.forEach { exactGroupByItemId[it.id] = ordered }
                    val recommended = ordered.first()
                    val totalBytes = ordered.sumOf { it.sizeBytes }
                    val reclaimable = (totalBytes - recommended.sizeBytes).coerceAtLeast(0L)
                    resultGroups.add(
                        DuplicateGroup(
                            key = "exact:$sha",
                            kind = DuplicateKind.EXACT,
                            items = ordered,
                            recommendedKeepId = recommended.id,
                            recommendationReason = recommendationReason(recommended, ordered),
                            totalSizeBytes = totalBytes,
                            reclaimableBytes = reclaimable,
                            matchReason = "Exact identical file (${ordered.size} copies)"
                        )
                    )
                }
            }
        }

        if (!scanSimilar) {
            onProgress(
                DuplicateScanProgress(
                    fraction = 1f,
                    scannedCount = photos.size,
                    totalCount = photos.size,
                    groupsFound = resultGroups.size,
                    statusText = "Scan complete"
                )
            )
            return@withContext DetectionOutput(
                groups = resultGroups.sortedByDescending { it.reclaimableBytes },
                updatedCacheEntries = updatedCache.values.toList()
            )
        }

        // Stage 2: Full-gallery perceptual hashing (2D-DCT pHash + dHash + color mean).
        // Deduplicate exact matches during hashing by hashing one representative per exact class,
        // then expanding any visual cluster back to include every matching exact copy!
        val exactRepresentatives = HashMap<Long, List<MediaItem>>()
        val itemsToHash = ArrayList<MediaItem>(photos.size)
        val seenExactGroupKeys = HashSet<String>()
        for (photo in photos) {
            val group = exactGroupByItemId[photo.id]
            if (group == null) {
                itemsToHash.add(photo)
            } else {
                val rep = group.first()
                if (seenExactGroupKeys.add("rep:${rep.id}")) {
                    exactRepresentatives[rep.id] = group
                    itemsToHash.add(rep)
                }
            }
        }

        val signatures = ArrayList<VisualSignature>(itemsToHash.size)
        itemsToHash.forEachIndexed { idx, photo ->
            coroutineContext.ensureActive()
            val cached = (updatedCache[photo.id] ?: cachedHashes[photo.id])?.takeIf {
                it.sizeBytes == photo.sizeBytes && it.dateModifiedSec == photo.dateModifiedSec
            }

            val pHash: Long?
            val dHash: Long?
            val meanRgb: Int?
            if (cached?.pHash != null && cached.dHash != null && cached.meanColorRgb != null) {
                pHash = cached.pHash
                dHash = cached.dHash
                meanRgb = cached.meanColorRgb
            } else {
                val computed = computePerceptualHashes(photo.contentUri.toUri(), photo.orientation)
                pHash = computed?.first
                dHash = computed?.second
                meanRgb = computed?.third
                if (pHash != null && dHash != null && meanRgb != null) {
                    val base = updatedCache[photo.id] ?: cached ?: MediaHashCacheEntity(
                        mediaId = photo.id,
                        sizeBytes = photo.sizeBytes,
                        dateModifiedSec = photo.dateModifiedSec,
                        sha256 = cached?.sha256,
                        pHash = pHash,
                        dHash = dHash,
                        meanColorRgb = meanRgb,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    updatedCache[photo.id] = base.copy(
                        pHash = pHash,
                        dHash = dHash,
                        meanColorRgb = meanRgb,
                        updatedAtMs = System.currentTimeMillis()
                    )
                }
            }

            if (pHash != null && dHash != null && meanRgb != null) {
                val (effW, effH) = effectiveDimensions(photo)
                val aspect = if (effW > 0 && effH > 0) effW.toFloat() / effH.toFloat() else 1f
                signatures.add(
                    VisualSignature(
                        item = photo,
                        pHash = pHash,
                        dHash = dHash,
                        meanColorRgb = meanRgb,
                        aspect = aspect,
                        pPopCount = pHash.countOneBits()
                    )
                )
            }

            if (idx % 20 == 0 || idx == itemsToHash.lastIndex) {
                val scanned = ((idx + 1).toFloat() / itemsToHash.size.coerceAtLeast(1) * photos.size).toInt()
                val frac = ((shaCandidatesCount + scanned).toFloat() / totalStageUnits).coerceIn(0.05f, 0.96f)
                onProgress(
                    DuplicateScanProgress(
                        fraction = frac,
                        scannedCount = scanned,
                        totalCount = photos.size,
                        groupsFound = resultGroups.size,
                        statusText = "Analyzing visual similarity ($scanned / ${photos.size})..."
                    )
                )
            }
        }

        // Stage 3: Group ALL visually matching copies using aspect-ratio sliding window + medoid coherence.
        val sortedSigs = signatures.sortedBy { it.aspect }
        val adj = HashMap<Int, MutableList<Int>>()
        val maxP = sensitivity.pHashMaxDistance
        val maxD = sensitivity.dHashMaxDistance
        val maxColor = sensitivity.colorMaxDistance

        for (i in sortedSigs.indices) {
            coroutineContext.ensureActive()
            val a = sortedSigs[i]
            var j = i + 1
            while (j < sortedSigs.size) {
                val b = sortedSigs[j]
                if (b.aspect - a.aspect > 0.16f) break
                if (abs(a.pPopCount - b.pPopCount) <= maxP) {
                    val pDist = (a.pHash xor b.pHash).countOneBits()
                    if (pDist <= maxP) {
                        val dDist = (a.dHash xor b.dHash).countOneBits()
                        val colorDist = rgbColorDistance(a.meanColorRgb, b.meanColorRgb)
                        val isMatch = (dDist <= maxD && colorDist <= maxColor) ||
                            (pDist <= 4 && dDist <= maxD && colorDist <= maxColor + 18)
                        if (isMatch) {
                            adj.getOrPut(i) { mutableListOf() }.add(j)
                            adj.getOrPut(j) { mutableListOf() }.add(i)
                        }
                    }
                }
                j++
            }
        }

        val visited = BooleanArray(sortedSigs.size)
        val mergedExactRepIds = HashSet<Long>()
        val similarGroups = mutableListOf<DuplicateGroup>()

        for (start in sortedSigs.indices) {
            if (visited[start] || adj[start].isNullOrEmpty()) continue
            val component = mutableListOf<Int>()
            val queue = ArrayDeque<Int>()
            visited[start] = true
            queue.addLast(start)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                component.add(cur)
                for (nb in adj[cur].orEmpty()) {
                    if (!visited[nb]) {
                        visited[nb] = true
                        queue.addLast(nb)
                    }
                }
            }
            if (component.size < 2) continue

            // Medoid coherence guard prevents weak transitive chains from merging unrelated shots.
            val medoidIdx = if (component.size <= 2) {
                component.first()
            } else {
                component.minBy { candidate ->
                    val sigA = sortedSigs[candidate]
                    component.sumOf { other -> (sigA.pHash xor sortedSigs[other].pHash).countOneBits() }
                }
            }
            val medoid = sortedSigs[medoidIdx]
            val coherentMembers = component.filter { idx ->
                val sig = sortedSigs[idx]
                (sig.pHash xor medoid.pHash).countOneBits() <= maxP + 2 &&
                    (sig.dHash xor medoid.dHash).countOneBits() <= maxD + 3 &&
                    rgbColorDistance(sig.meanColorRgb, medoid.meanColorRgb) <= maxColor + 12
            }
            if (coherentMembers.size < 2) continue

            // Expand representatives back to every exact copy so all copies appear in one unified group.
            val expandedItems = mutableListOf<MediaItem>()
            for (idx in coherentMembers) {
                val repItem = sortedSigs[idx].item
                val exactCopies = exactRepresentatives[repItem.id]
                if (exactCopies != null) {
                    mergedExactRepIds.add(repItem.id)
                    expandedItems.addAll(exactCopies)
                } else {
                    expandedItems.add(repItem)
                }
            }

            val distinctItems = orderByKeepRecommendation(expandedItems.distinctBy { it.id })
            if (distinctItems.size > 1) {
                val recommended = distinctItems.first()
                val totalBytes = distinctItems.sumOf { it.sizeBytes }
                val reclaimable = (totalBytes - recommended.sizeBytes).coerceAtLeast(0L)
                similarGroups.add(
                    DuplicateGroup(
                        key = "similar:${distinctItems.minOf { it.id }}",
                        kind = DuplicateKind.SIMILAR,
                        items = distinctItems,
                        recommendedKeepId = recommended.id,
                        recommendationReason = recommendationReason(recommended, distinctItems),
                        totalSizeBytes = totalBytes,
                        reclaimableBytes = reclaimable,
                        matchReason = "Visually similar photos (${distinctItems.size} copies)"
                    )
                )
            }
        }

        // Keep exact groups that did not get absorbed into a larger combined visual group.
        val unmergedExactGroups = resultGroups.filter { grp ->
            grp.items.firstOrNull()?.id !in mergedExactRepIds
        }
        val combined = (unmergedExactGroups + similarGroups)
            .sortedByDescending { it.reclaimableBytes }

        onProgress(
            DuplicateScanProgress(
                fraction = 1f,
                scannedCount = photos.size,
                totalCount = photos.size,
                groupsFound = combined.size,
                statusText = if (combined.isEmpty()) "No duplicate photos found" else "Scan complete"
            )
        )
        DetectionOutput(groups = combined, updatedCacheEntries = updatedCache.values.toList())
    }

    private fun orderByKeepRecommendation(items: List<MediaItem>): List<MediaItem> {
        return items.sortedWith(
            compareByDescending<MediaItem> { keepQualityScore(it) }
                .thenByDescending { it.sizeBytes }
                .thenBy { it.effectiveDateMs }
        )
    }

    private fun keepQualityScore(item: MediaItem): Long {
        val pixels = item.width.toLong().coerceAtLeast(1L) * item.height.toLong().coerceAtLeast(1L)
        var bonus = 0L
        val path = "${item.bucketName}/${item.relativePath}".lowercase()
        if (path.contains("camera") || path.contains("dcim")) bonus += 2_000_000L
        if (!path.contains("whatsapp") && !path.contains("telegram") && !path.contains("screenshot")) {
            bonus += 500_000L
        }
        if (item.dateTakenMs > 0L) bonus += 250_000L
        if (item.mimeType.equals("image/png", ignoreCase = true) ||
            item.mimeType.equals("image/heic", ignoreCase = true) ||
            item.mimeType.equals("image/heif", ignoreCase = true)
        ) {
            bonus += 150_000L
        }
        return pixels + bonus
    }

    private fun recommendationReason(best: MediaItem, group: List<MediaItem>): String {
        val maxPixels = group.maxOfOrNull { it.width.toLong() * it.height.toLong() } ?: 0L
        val bestPixels = best.width.toLong() * best.height.toLong()
        val hasLowerRes = group.any { (it.width.toLong() * it.height.toLong()) < bestPixels }
        if (hasLowerRes && bestPixels == maxPixels && best.width > 0) {
            return "Highest resolution (${best.width}x${best.height})"
        }
        val maxBytes = group.maxOfOrNull { it.sizeBytes } ?: 0L
        if (group.any { it.sizeBytes < best.sizeBytes } && best.sizeBytes == maxBytes) {
            return "Original file quality (${best.bucketName})"
        }
        return "Earliest original in ${best.bucketName}"
    }

    private fun effectiveDimensions(item: MediaItem): Pair<Int, Int> {
        return if (item.orientation == 90 || item.orientation == 270) {
            item.height to item.width
        } else {
            item.width to item.height
        }
    }

    private fun computeFullSha256(uri: Uri): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        context.contentResolver.openInputStream(uri)?.use { stream ->
            var read = stream.read(buffer)
            while (read > 0) {
                digest.update(buffer, 0, read)
                read = stream.read(buffer)
            }
        } ?: return@runCatching null
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /**
     * Computes 64-bit 2D-DCT pHash, 64-bit 9x8 dHash, and mean RGB on a single downsampled decode.
     */
    private fun computePerceptualHashes(uri: Uri, orientation: Int): Triple<Long, Long, Int>? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxDim <= 0) return@runCatching null
        var sample = 1
        while (maxDim / (sample * 2) >= 64) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return@runCatching null

        val upright = if (orientation != 0) {
            val matrix = Matrix().apply { postRotate(orientation.toFloat()) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        // 32x32 for DCT pHash + color mean
        val scaled32 = upright.scale(DCT_SIZE, DCT_SIZE)
        val gray = DoubleArray(DCT_SIZE * DCT_SIZE)
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        for (y in 0 until DCT_SIZE) {
            for (x in 0 until DCT_SIZE) {
                val px = scaled32[x, y]
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                sumR += r
                sumG += g
                sumB += b
                gray[y * DCT_SIZE + x] = 0.299 * r + 0.587 * g + 0.114 * b
            }
        }
        scaled32.recycle()

        // 9x8 for dHash
        val scaledD = upright.scale(9, 8)
        if (upright !== scaledD) upright.recycle()
        var dHash = 0L
        var dBit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = luminance(scaledD[x, y])
                val right = luminance(scaledD[x + 1, y])
                if (left > right) dHash = dHash or (1L shl dBit)
                dBit++
            }
        }
        scaledD.recycle()

        val pHash = computeDctPHash(gray)
        val pxCount = DCT_SIZE * DCT_SIZE
        val meanRgb = Color.rgb(
            (sumR / pxCount).toInt(),
            (sumG / pxCount).toInt(),
            (sumB / pxCount).toInt()
        )
        Triple(pHash, dHash, meanRgb)
    }.getOrNull()

    private fun computeDctPHash(gray: DoubleArray): Long {
        // Separable 2D DCT keeping only top-left 8x8 low frequencies.
        val rowDct = DoubleArray(DCT_SIZE * LOW_FREQ)
        for (y in 0 until DCT_SIZE) {
            val rowOffset = y * DCT_SIZE
            for (u in 0 until LOW_FREQ) {
                var sum = 0.0
                val cosRow = COS_TABLE[u]
                for (x in 0 until DCT_SIZE) {
                    sum += gray[rowOffset + x] * cosRow[x]
                }
                rowDct[y * LOW_FREQ + u] = sum
            }
        }

        val lowCoeffs = DoubleArray(LOW_FREQ * LOW_FREQ)
        for (v in 0 until LOW_FREQ) {
            val cosCol = COS_TABLE[v]
            for (u in 0 until LOW_FREQ) {
                var sum = 0.0
                for (y in 0 until DCT_SIZE) {
                    sum += rowDct[y * LOW_FREQ + u] * cosCol[y]
                }
                lowCoeffs[v * LOW_FREQ + u] = sum * ALPHA[u] * ALPHA[v]
            }
        }

        // Exclude DC component (0,0) when computing median threshold.
        val acValues = DoubleArray(63)
        var idx = 0
        for (i in 1 until 64) {
            acValues[idx++] = lowCoeffs[i]
        }
        acValues.sort()
        val median = acValues[31]

        var hash = 0L
        for (i in 1 until 64) {
            if (lowCoeffs[i] > median) {
                hash = hash or (1L shl (i - 1))
            }
        }
        return hash
    }

    private fun luminance(color: Int): Int {
        return (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
    }

    private fun rgbColorDistance(c1: Int, c2: Int): Int {
        val dr = Color.red(c1) - Color.red(c2)
        val dg = Color.green(c1) - Color.green(c2)
        val db = Color.blue(c1) - Color.blue(c2)
        return sqrt((dr * dr + dg * dg + db * db).toDouble()).toInt()
    }

    companion object {
        private const val DCT_SIZE = 32
        private const val LOW_FREQ = 8

        private val ALPHA = DoubleArray(LOW_FREQ) { k ->
            if (k == 0) sqrt(1.0 / DCT_SIZE) else sqrt(2.0 / DCT_SIZE)
        }

        private val COS_TABLE: Array<DoubleArray> = Array(LOW_FREQ) { u ->
            DoubleArray(DCT_SIZE) { x ->
                cos(((2.0 * x + 1.0) * u * PI) / (2.0 * DCT_SIZE))
            }
        }
    }
}

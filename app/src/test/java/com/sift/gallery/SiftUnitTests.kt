package com.sift.gallery

import com.sift.gallery.domain.model.ActivityStats
import com.sift.gallery.domain.model.DeviceFileItem
import com.sift.gallery.domain.model.DuplicateSensitivity
import com.sift.gallery.domain.model.FileCategory
import com.sift.gallery.domain.model.FileSource
import com.sift.gallery.domain.model.MediaItem
import com.sift.gallery.domain.model.PendingFileDeleteItem
import com.sift.gallery.domain.model.SortScope
import com.sift.gallery.domain.model.StorageOverview
import com.sift.gallery.domain.model.SwipeItemKind
import com.sift.gallery.domain.model.toSwipeItem
import com.sift.gallery.media.FilesDataSource
import com.sift.gallery.utils.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiftUnitTests {

    @Test
    fun formatBytes_scalesAcrossUnits() {
        assertEquals("0 B", FormatUtils.formatBytes(0L))
        assertEquals("512 B", FormatUtils.formatBytes(512L))
        assertEquals("1 KB", FormatUtils.formatBytes(1024L))
        assertEquals("2.5 MB", FormatUtils.formatBytes((2.5 * 1024 * 1024).toLong()))
        assertEquals("1.5 GB", FormatUtils.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatFileSizeDisplay_formatsWithAppropriatePrecision() {
        assertEquals("Size unavailable", FormatUtils.formatFileSizeDisplay(-1L))
        assertEquals("0 B", FormatUtils.formatFileSizeDisplay(0L))
        assertEquals("48 B", FormatUtils.formatFileSizeDisplay(48L))
        assertEquals("16.7 KB", FormatUtils.formatFileSizeDisplay((16.7 * 1024).toLong()))
        assertEquals("845 KB", FormatUtils.formatFileSizeDisplay(845L * 1024L))
        assertEquals("3.42 MB", FormatUtils.formatFileSizeDisplay((3.42 * 1024 * 1024).toLong()))
        assertEquals("128.6 MB", FormatUtils.formatFileSizeDisplay((128.6 * 1024 * 1024).toLong()))
        assertEquals("1.24 GB", FormatUtils.formatFileSizeDisplay((1.24 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("0:05", FormatUtils.formatDuration(5_000L))
        assertEquals("2:09", FormatUtils.formatDuration(129_000L))
        assertEquals("1:01:05", FormatUtils.formatDuration(3_665_000L))
        assertEquals("0:00", FormatUtils.formatDuration(-500L))
    }

    @Test
    fun formatMegapixels_handlesValidAndInvalidSizes() {
        assertNull(FormatUtils.formatMegapixels(0, 1080))
        assertEquals("12.2 MP", FormatUtils.formatMegapixels(4032, 3024))
    }

    @Test
    fun formatCount_handlesSingularAndPlural() {
        assertEquals("1 photo", FormatUtils.formatCount(1, "photo"))
        assertEquals("0 photos", FormatUtils.formatCount(0, "photo"))
        assertEquals("14 items", FormatUtils.formatCount(14, "item"))
    }

    @Test
    fun sortScope_roundTripsKeysAndLabels() {
        assertEquals(SortScope.Recents, SortScope.fromKey("recents"))
        assertEquals(SortScope.Videos, SortScope.fromKey("videos"))
        assertEquals(SortScope.All, SortScope.fromKey("all"))
        val album = SortScope.fromKey("album:42", "Camera")
        assertEquals(SortScope.Album(42L, "Camera"), album)
        assertEquals(42L, album.bucketId)

        assertEquals(SortScope.FilesAll, SortScope.fromKey("files:all"))
        assertTrue(SortScope.FilesAll.isFileScope)
        assertFalse(SortScope.Recents.isFileScope)
        val cat = SortScope.fromKey("files:cat:PDFS")
        assertEquals(SortScope.FilesCategory(FileCategory.PDFS), cat)
        assertTrue(cat.isFileScope)
        val originalFolder = SortScope.FilesFolder("content://tree/docs", "Documents")
        val folder = SortScope.fromKey(originalFolder.key, originalFolder.label)
        assertEquals(originalFolder, folder)
        assertTrue(folder.isFileScope)
    }

    @Test
    fun toSwipeItem_classifiesMediaAndFilesAccurately() {
        val photo = MediaItem(
            id = 1L,
            contentUri = "content://media/1",
            displayName = "sunset.jpg",
            mimeType = "image/jpeg",
            isVideo = false,
            dateTakenMs = 10_000L,
            dateAddedSec = 10L,
            dateModifiedSec = 10L,
            sizeBytes = 2048L,
            width = 100,
            height = 100,
            durationMs = 0L,
            bucketId = 1L,
            bucketName = "Camera",
            relativePath = "DCIM/",
            orientation = 0
        )
        val video = photo.copy(id = 2L, displayName = "clip.mp4", mimeType = "video/mp4", isVideo = true)
        assertEquals(SwipeItemKind.IMAGE, photo.toSwipeItem().kind)
        assertEquals(SwipeItemKind.VIDEO, video.toSwipeItem().kind)

        fun file(name: String, mime: String, cat: FileCategory) = DeviceFileItem(
            id = "saf:$name",
            mediaStoreId = null,
            uri = "content://tree/$name",
            treeUri = "content://tree",
            name = name,
            mimeType = mime,
            extension = name.substringAfterLast('.', ""),
            sizeBytes = 1024L,
            lastModifiedMs = 1L,
            folderName = "Docs",
            relativePath = "Docs/",
            category = cat,
            source = FileSource.SAF
        )

        assertEquals(SwipeItemKind.PDF, file("guide.pdf", "application/pdf", FileCategory.PDFS).toSwipeItem().kind)
        assertEquals(SwipeItemKind.TEXT, file("notes.txt", "text/plain", FileCategory.DOCUMENTS).toSwipeItem().kind)
        assertEquals(
            SwipeItemKind.TEXT,
            file("report.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", FileCategory.DOCUMENTS).toSwipeItem().kind
        )
        assertEquals(SwipeItemKind.TEXT, file("legacy.doc", "application/msword", FileCategory.DOCUMENTS).toSwipeItem().kind)
        assertEquals(SwipeItemKind.TEXT, file("Main.kt", "application/octet-stream", FileCategory.OTHER).toSwipeItem().kind)
        assertEquals(SwipeItemKind.AUDIO, file("tone.mp3", "audio/mpeg", FileCategory.AUDIO).toSwipeItem().kind)
        assertEquals(SwipeItemKind.ARCHIVE, file("backup.zip", "application/zip", FileCategory.ARCHIVES).toSwipeItem().kind)
        assertEquals(SwipeItemKind.IMAGE, file("pic.png", "image/png", FileCategory.DOWNLOADS).toSwipeItem().kind)
        assertEquals(SwipeItemKind.VIDEO, file("mov.mp4", "video/mp4", FileCategory.DOWNLOADS).toSwipeItem().kind)
        assertEquals(SwipeItemKind.OTHER, file("raw.bin", "application/octet-stream", FileCategory.OTHER).toSwipeItem().kind)
    }

    @Test
    fun classifyCategory_mapsDocumentsPdfsAudioArchivesDownloadsAndOther() {
        assertEquals(
            FileCategory.PDFS,
            FilesDataSource.classifyCategory("invoice.pdf", "application/pdf", "Download/", "Download")
        )
        assertEquals(
            FileCategory.DOCUMENTS,
            FilesDataSource.classifyCategory("notes.txt", "text/plain", "Documents/", "Documents")
        )
        assertEquals(
            FileCategory.AUDIO,
            FilesDataSource.classifyCategory("voice.m4a", "audio/mp4", "Music/", "Music")
        )
        assertEquals(
            FileCategory.ARCHIVES,
            FilesDataSource.classifyCategory("backup.zip", "application/zip", "Download/", "Download")
        )
        assertEquals(
            FileCategory.DOWNLOADS,
            FilesDataSource.classifyCategory("installer.apk", "application/vnd.android.package-archive", "Download/", "Download")
        )
        assertEquals(
            FileCategory.OTHER,
            FilesDataSource.classifyCategory("data.bin", "application/octet-stream", "Misc/", "Misc")
        )
    }

    @Test
    fun matchesCategory_showsPdfInBothPdfsAndDownloadsWhenInDownloadsFolder() {
        val pdfInDownloads = DeviceFileItem(
            id = "ms:1",
            mediaStoreId = 1L,
            uri = "content://media/external/file/1",
            treeUri = null,
            name = "statement.pdf",
            mimeType = "application/pdf",
            extension = "pdf",
            sizeBytes = 4096L,
            lastModifiedMs = 1_700_000_000_000L,
            folderName = "Download",
            relativePath = "Download/",
            category = FileCategory.PDFS,
            source = FileSource.MEDIASTORE
        )
        assertTrue(FilesDataSource.matchesCategory(pdfInDownloads, FileCategory.ALL))
        assertTrue(FilesDataSource.matchesCategory(pdfInDownloads, FileCategory.PDFS))
        assertTrue(FilesDataSource.matchesCategory(pdfInDownloads, FileCategory.DOWNLOADS))
        assertFalse(FilesDataSource.matchesCategory(pdfInDownloads, FileCategory.AUDIO))
    }

    @Test
    fun duplicateSensitivity_thresholdsScaleMonotonically() {
        assertTrue(DuplicateSensitivity.STRICT.pHashMaxDistance < DuplicateSensitivity.BALANCED.pHashMaxDistance)
        assertTrue(DuplicateSensitivity.BALANCED.pHashMaxDistance < DuplicateSensitivity.BROAD.pHashMaxDistance)
        assertTrue(DuplicateSensitivity.STRICT.colorMaxDistance < DuplicateSensitivity.BROAD.colorMaxDistance)
    }

    @Test
    fun storageOverview_andActivityStats_computeTotalsWithoutNegativeValues() {
        val overview = StorageOverview(totalBytes = 10_000L, availableBytes = 12_000L)
        assertEquals(0L, overview.usedBytes)
        val normalOverview = StorageOverview(totalBytes = 10_000L, availableBytes = 3_500L)
        assertEquals(6_500L, normalOverview.usedBytes)

        val stats = ActivityStats(photosReviewed = 14, videosReviewed = 3)
        assertEquals(17, stats.totalReviewed)
    }

    @Test
    fun pendingFileDeleteItem_roundTripsToDeviceFileItem() {
        val pending = PendingFileDeleteItem(
            fileKey = "path:/storage/emulated/0/Documents/report.pdf",
            uri = "file:///storage/emulated/0/Documents/report.pdf",
            displayName = "report.pdf",
            mimeType = "application/pdf",
            extension = "pdf",
            sizeBytes = 204_800L,
            folderName = "Documents",
            source = FileSource.FILESYSTEM,
            mediaStoreId = null,
            treeUri = null,
            decidedAtMs = 1_700_000_500_000L
        )
        val item = pending.toDeviceFileItem()
        assertEquals(pending.fileKey, item.id)
        assertEquals(FileSource.FILESYSTEM, item.source)
        assertEquals("report.pdf", item.name)
        assertEquals(204_800L, item.sizeBytes)
        assertEquals("Documents", item.folderName)
        assertTrue(item.canDelete)
        assertEquals(SwipeItemKind.PDF, item.toSwipeItem().kind)
    }
}

package com.sift.gallery.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

sealed class DocumentBlock {
    data class Heading(val text: String, val level: Int = 1) : DocumentBlock()
    data class Paragraph(val runs: List<StyledRun>) : DocumentBlock()
    data class Table(val rows: List<List<String>>) : DocumentBlock()
    data class EmbeddedImage(val name: String, val bitmap: Bitmap) : DocumentBlock()
}

data class StyledRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false
)

data class DocumentPreviewData(
    val blocks: List<DocumentBlock> = emptyList(),
    val plainText: String? = null,
    val truncated: Boolean = false,
    val isCode: Boolean = false,
    val note: String? = null,
    val error: String? = null
)

data class ArchiveEntryInfo(
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

data class ArchivePreviewData(
    val totalCount: Int = 0,
    val entries: List<ArchiveEntryInfo> = emptyList(),
    val truncated: Boolean = false,
    val inspected: Boolean = false,
    val error: String? = null
)

object DocumentPreviewParser {

    private const val MAX_TEXT_BYTES = 131_072 // 128 KB cap to stay lightweight
    private const val MAX_XML_BYTES = 2 * 1024 * 1024 // 2 MB cap for document XML
    private const val MAX_DOC_IMAGES = 6
    private const val MAX_DOC_IMAGE_WIDTH = 1080
    private const val MAX_DOC_BLOCKS = 300
    private const val MAX_ARCHIVE_SCAN = 2_000
    private const val MAX_ARCHIVE_DISPLAY = 200

    val CODE_EXTENSIONS = setOf(
        "kt", "kts", "java", "py", "js", "ts", "json", "xml", "yaml", "yml",
        "sql", "sh", "html", "htm", "css", "csv", "tsv", "gradle", "toml",
        "ini", "cfg", "conf", "properties", "cpp", "c", "h", "cs", "go",
        "rs", "rb", "php", "swift", "dart", "log"
    )

    suspend fun loadDocument(
        context: Context,
        uri: Uri,
        extension: String
    ): DocumentPreviewData = withContext(Dispatchers.IO) {
        val ext = extension.lowercase()
        when (ext) {
            "docx" -> parseDocx(context, uri)
            "odt" -> parseOdt(context, uri)
            "doc" -> parseLegacyDoc()
            "rtf" -> parseRtf(context, uri)
            else -> parsePlainText(context, uri, isCode = ext in CODE_EXTENSIONS)
        }
    }

    suspend fun inspectZipArchive(
        context: Context,
        uri: Uri,
        extension: String
    ): ArchivePreviewData = withContext(Dispatchers.IO) {
        if (extension.lowercase() != "zip") {
            return@withContext ArchivePreviewData(inspected = true)
        }
        runCatching {
            var count = 0
            val list = mutableListOf<ArchiveEntryInfo>()
            var hitScanCap = false
            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        count++
                        if (list.size < MAX_ARCHIVE_DISPLAY) {
                            list.add(
                                ArchiveEntryInfo(
                                    name = entry.name,
                                    isDirectory = entry.isDirectory,
                                    sizeBytes = entry.size
                                )
                            )
                        }
                        zis.closeEntry()
                        if (count >= MAX_ARCHIVE_SCAN) {
                            hitScanCap = true
                            break
                        }
                        entry = zis.nextEntry
                    }
                }
            } ?: return@withContext ArchivePreviewData(
                inspected = true,
                error = "Could not open archive stream."
            )
            ArchivePreviewData(
                totalCount = count,
                entries = list,
                truncated = hitScanCap || count > list.size,
                inspected = true
            )
        }.getOrElse { err ->
            ArchivePreviewData(
                inspected = true,
                error = err.localizedMessage ?: "Could not inspect archive contents."
            )
        }
    }

    suspend fun sniffSmallText(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val sampleBytes = ByteArray(8192)
            val count = context.contentResolver.openInputStream(uri)?.use { input ->
                input.read(sampleBytes)
            } ?: return@withContext null
            if (count <= 0) return@withContext null
            val slice = sampleBytes.copyOf(count)
            val nonPrintable = slice.count { b ->
                val v = b.toInt() and 0xFF
                v == 0 || (v < 0x09) || (v in 0x0E..0x1F)
            }
            if (nonPrintable.toFloat() / slice.size.toFloat() > 0.05f) return@withContext null
            String(slice, Charset.forName("UTF-8")).take(4000).trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun parsePlainText(
        context: Context,
        uri: Uri,
        isCode: Boolean
    ): DocumentPreviewData = runCatching {
        val buffer = ByteArrayOutputStream()
        var truncated = false
        context.contentResolver.openInputStream(uri)?.use { input ->
            val chunk = ByteArray(4096)
            while (buffer.size() < MAX_TEXT_BYTES) {
                val read = input.read(chunk, 0, minOf(chunk.size, MAX_TEXT_BYTES - buffer.size()))
                if (read <= 0) break
                buffer.write(chunk, 0, read)
            }
            if (input.read() != -1) truncated = true
        } ?: return DocumentPreviewData(error = "Could not read document stream.")

        val bytes = buffer.toByteArray()
        val looksBinary = bytes.take(1024).any { it.toInt() == 0 }
        if (looksBinary) {
            return DocumentPreviewData(
                error = "This file contains binary data and cannot be shown as plain text."
            )
        }
        val text = String(bytes, Charset.forName("UTF-8"))
        DocumentPreviewData(
            plainText = text,
            truncated = truncated,
            isCode = isCode
        )
    }.getOrElse { err ->
        DocumentPreviewData(error = err.localizedMessage ?: "Could not preview document.")
    }

    private fun parseDocx(context: Context, uri: Uri): DocumentPreviewData = runCatching {
        var documentXml: ByteArray? = null
        val imageBytesList = mutableListOf<Pair<String, ByteArray>>()

        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(raw).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    when {
                        name == "word/document.xml" -> {
                            documentXml = readEntryBounded(zis, MAX_XML_BYTES)
                        }
                        name.startsWith("word/media/") &&
                            !entry.isDirectory &&
                            imageBytesList.size < MAX_DOC_IMAGES &&
                            isRasterImage(name) -> {
                            val bytes = readEntryBounded(zis, 3 * 1024 * 1024)
                            if (bytes.isNotEmpty()) {
                                imageBytesList.add(name.substringAfterLast('/') to bytes)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: return DocumentPreviewData(error = "Could not open DOCX document.")

        val xmlBytes = documentXml
            ?: return DocumentPreviewData(error = "DOCX content stream (word/document.xml) was not found.")

        val blocks = parseDocxXml(xmlBytes).toMutableList()
        for ((imgName, bytes) in imageBytesList) {
            val bmp = decodeSampledBitmap(bytes, MAX_DOC_IMAGE_WIDTH)
            if (bmp != null && blocks.size < MAX_DOC_BLOCKS) {
                blocks.add(DocumentBlock.EmbeddedImage(imgName, bmp))
            }
        }

        if (blocks.isEmpty()) {
            return DocumentPreviewData(
                plainText = "(Empty document)",
                note = "No readable paragraphs, tables, or images were found in this DOCX file."
            )
        }
        DocumentPreviewData(
            blocks = blocks,
            truncated = blocks.size >= MAX_DOC_BLOCKS
        )
    }.getOrElse { err ->
        DocumentPreviewData(error = err.localizedMessage ?: "Could not render DOCX content.")
    }

    private fun parseDocxXml(xmlBytes: ByteArray): List<DocumentBlock> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val blocks = mutableListOf<DocumentBlock>()
        var inParagraph = false
        var inTable = false
        var inTableRow = false
        var inTableCell = false
        var inRunProps = false
        var inText = false
        var runBold = false
        var runItalic = false
        var headingLevel = 0
        val currentRuns = mutableListOf<StyledRun>()
        val currentTableRows = mutableListOf<List<String>>()
        val currentRowCells = mutableListOf<String>()
        val currentCellText = StringBuilder()

        fun localName(raw: String?): String = raw?.substringAfter(':') ?: ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && blocks.size < MAX_DOC_BLOCKS) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localName(parser.name)) {
                        "tbl" -> {
                            inTable = true
                            currentTableRows.clear()
                        }
                        "tr" -> if (inTable) {
                            inTableRow = true
                            currentRowCells.clear()
                        }
                        "tc" -> if (inTableRow) {
                            inTableCell = true
                            currentCellText.setLength(0)
                        }
                        "p" -> {
                            inParagraph = true
                            headingLevel = 0
                            currentRuns.clear()
                        }
                        "pStyle" -> if (inParagraph) {
                            val styleVal = parser.getAttributeValue(null, "w:val")
                                ?: parser.getAttributeValue(null, "val")
                                ?: ""
                            if (styleVal.startsWith("Heading", ignoreCase = true) ||
                                styleVal.equals("Title", ignoreCase = true)
                            ) {
                                headingLevel = styleVal.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 3) ?: 1
                            }
                        }
                        "r" -> {
                            runBold = false
                            runItalic = false
                        }
                        "rPr" -> inRunProps = true
                        "b" -> if (inRunProps) {
                            val v = parser.getAttributeValue(null, "w:val")
                                ?: parser.getAttributeValue(null, "val")
                            runBold = v != "0" && v != "false"
                        }
                        "i" -> if (inRunProps) {
                            val v = parser.getAttributeValue(null, "w:val")
                                ?: parser.getAttributeValue(null, "val")
                            runItalic = v != "0" && v != "false"
                        }
                        "t" -> inText = true
                        "tab" -> {
                            if (inTableCell) currentCellText.append('\t')
                            else if (inParagraph) currentRuns.add(StyledRun("    ", runBold, runItalic))
                        }
                        "br" -> {
                            if (inTableCell) currentCellText.append('\n')
                            else if (inParagraph) currentRuns.add(StyledRun("\n", runBold, runItalic))
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText) {
                        val txt = parser.text.orEmpty()
                        if (inTableCell) {
                            currentCellText.append(txt)
                        } else if (inParagraph && txt.isNotEmpty()) {
                            currentRuns.add(StyledRun(txt, runBold, runItalic))
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localName(parser.name)) {
                        "t" -> inText = false
                        "rPr" -> inRunProps = false
                        "p" -> {
                            if (inTableCell) {
                                if (currentCellText.isNotEmpty() && !currentCellText.endsWith("\n")) {
                                    currentCellText.append(' ')
                                }
                            } else if (inParagraph) {
                                val combined = currentRuns.joinToString("") { it.text }.trim()
                                if (combined.isNotEmpty()) {
                                    if (headingLevel > 0) {
                                        blocks.add(DocumentBlock.Heading(combined, headingLevel))
                                    } else {
                                        blocks.add(DocumentBlock.Paragraph(currentRuns.toList()))
                                    }
                                }
                            }
                            inParagraph = false
                        }
                        "tc" -> {
                            if (inTableCell) {
                                currentRowCells.add(currentCellText.toString().trim())
                                inTableCell = false
                            }
                        }
                        "tr" -> {
                            if (inTableRow) {
                                if (currentRowCells.any { it.isNotEmpty() }) {
                                    currentTableRows.add(currentRowCells.toList())
                                }
                                inTableRow = false
                            }
                        }
                        "tbl" -> {
                            if (inTable && currentTableRows.isNotEmpty()) {
                                blocks.add(DocumentBlock.Table(currentTableRows.toList()))
                            }
                            inTable = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return blocks
    }

    private fun parseOdt(context: Context, uri: Uri): DocumentPreviewData = runCatching {
        var contentXml: ByteArray? = null
        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(raw).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "content.xml") {
                        contentXml = readEntryBounded(zis, MAX_XML_BYTES)
                        break
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: return DocumentPreviewData(error = "Could not open ODT document.")

        val xmlBytes = contentXml ?: return DocumentPreviewData(error = "ODT content.xml was not found.")
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val blocks = mutableListOf<DocumentBlock>()
        var inParagraph = false
        var isHeading = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && blocks.size < MAX_DOC_BLOCKS) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val local = parser.name?.substringAfter(':') ?: ""
                    if (local == "p" || local == "h") {
                        inParagraph = true
                        isHeading = local == "h"
                        sb.setLength(0)
                    } else if (local == "s" && inParagraph) {
                        sb.append(' ')
                    } else if (local == "line-break" && inParagraph) {
                        sb.append('\n')
                    }
                }
                XmlPullParser.TEXT -> if (inParagraph) sb.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> {
                    val local = parser.name?.substringAfter(':') ?: ""
                    if (local == "p" || local == "h") {
                        val text = sb.toString().trim()
                        if (text.isNotEmpty()) {
                            blocks.add(
                                if (isHeading) DocumentBlock.Heading(text, 1)
                                else DocumentBlock.Paragraph(listOf(StyledRun(text)))
                            )
                        }
                        inParagraph = false
                    }
                }
            }
            event = parser.next()
        }
        DocumentPreviewData(blocks = blocks)
    }.getOrElse { err ->
        DocumentPreviewData(error = err.localizedMessage ?: "Could not render ODT document.")
    }

    private fun parseRtf(context: Context, uri: Uri): DocumentPreviewData = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            readEntryBounded(input, MAX_TEXT_BYTES)
        } ?: return DocumentPreviewData(error = "Could not read RTF document.")
        val str = String(raw, Charset.forName("UTF-8"))
        val stripped = str
            .replace(Regex("\\\\par\\b"), "\n")
            .replace(Regex("\\\\line\\b"), "\n")
            .replace(Regex("\\\\tab\\b"), "\t")
            .replace(Regex("\\{\\\\[^}]*\\}"), "")
            .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
            .replace("{", "")
            .replace("}", "")
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .trim()
        DocumentPreviewData(
            plainText = stripped.ifBlank { "(Empty RTF document)" },
            note = "Simplified RTF text preview."
        )
    }.getOrElse { err ->
        DocumentPreviewData(error = err.localizedMessage ?: "Could not preview RTF document.")
    }

    private fun parseLegacyDoc(): DocumentPreviewData {
        return DocumentPreviewData(
            error = "Legacy binary .doc format cannot be rendered natively on Android. Tap Open to inspect it in a compatible document viewer."
        )
    }

    private fun readEntryBounded(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < maxBytes) {
            val read = input.read(buf, 0, minOf(buf.size, maxBytes - out.size()))
            if (read <= 0) break
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun isRasterImage(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxWidth: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxWidth) sample *= 2
        BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }.getOrNull()
}

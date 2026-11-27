package com.eink.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

data class ExtractedBookInfo(
    val title: String = "",
    val author: String = "",
    val coverPath: String = ""
)

/**
 * Extracts book metadata (title, author) and cover images directly from EPUB, PDF, and CBZ files
 * without depending on KOReader's optional CoverBrowser cache.
 */
object BookCoverExtractor {

    private const val TARGET_MAX_W = 420
    private const val TARGET_MAX_H = 620
    private const val MAX_ENTRY_BYTES = 20 * 1024 * 1024

    fun cacheDir(context: Context): File {
        return File(context.filesDir, "book_covers").apply { if (!exists()) mkdirs() }
    }

    fun cacheKey(file: File): String {
        val raw = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
        return Integer.toHexString(raw.hashCode())
    }

    fun extract(context: Context, bookFile: File): ExtractedBookInfo {
        return extractToDir(bookFile, cacheDir(context))
    }

    internal fun extractToDir(bookFile: File, outDir: File): ExtractedBookInfo {
        if (!bookFile.exists() || !bookFile.isFile || !bookFile.canRead()) {
            return ExtractedBookInfo()
        }
        outDir.mkdirs()
        val key = cacheKey(bookFile)
        val coverPng = File(outDir, "$key.png")
        val noneMarker = File(outDir, "$key.none")
        val metaFile = File(outDir, "$key.meta")

        var cachedTitle = ""
        var cachedAuthor = ""
        if (metaFile.exists()) {
            val lines = runCatching { metaFile.readLines() }.getOrDefault(emptyList())
            cachedTitle = lines.getOrNull(0).orEmpty()
            cachedAuthor = lines.getOrNull(1).orEmpty()
        }

        if (coverPng.exists() && coverPng.length() > 0L) {
            return ExtractedBookInfo(
                title = cachedTitle,
                author = cachedAuthor,
                coverPath = coverPng.absolutePath
            )
        }
        if (noneMarker.exists() && metaFile.exists()) {
            return ExtractedBookInfo(title = cachedTitle, author = cachedAuthor, coverPath = "")
        }

        val ext = bookFile.extension.lowercase(Locale.ROOT)
        var title = cachedTitle
        var author = cachedAuthor
        var rawBitmap: Bitmap? = null

        runCatching {
            when (ext) {
                "epub" -> {
                    val epub = extractEpub(bookFile)
                    if (epub.title.isNotBlank()) title = epub.title
                    if (epub.author.isNotBlank()) author = epub.author
                    rawBitmap = epub.bitmap
                }
                "cbz" -> rawBitmap = extractFirstZipImage(bookFile)
                "pdf" -> rawBitmap = extractPdfFirstPage(bookFile)
            }
        }

        runCatching {
            metaFile.writeText("$title\n$author")
        }

        val bmp = rawBitmap
        if (bmp == null) {
            runCatching { noneMarker.createNewFile() }
            return ExtractedBookInfo(title = title, author = author, coverPath = "")
        }

        return try {
            val scaled = scaleCover(bmp)
            if (scaled !== bmp) bmp.recycle()
            FileOutputStream(coverPng).use { fos ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            scaled.recycle()
            pruneCoverCache(outDir)
            ExtractedBookInfo(title = title, author = author, coverPath = coverPng.absolutePath)
        } catch (_: Throwable) {
            runCatching { bmp.recycle() }
            runCatching { coverPng.delete() }
            ExtractedBookInfo(title = title, author = author, coverPath = "")
        }
    }

    private fun pruneCoverCache(outDir: File, maxKeep: Int = 60) {
        runCatching {
            val coverFiles = outDir.listFiles { f -> f.isFile && f.extension == "png" } ?: return
            if (coverFiles.size <= maxKeep) return
            coverFiles.sortByDescending { it.lastModified() }
            for (oldPng in coverFiles.drop(maxKeep)) {
                val base = oldPng.nameWithoutExtension
                oldPng.delete()
                File(outDir, "$base.meta").delete()
                File(outDir, "$base.none").delete()
            }
        }
    }

    private data class EpubExtractionResult(
        val title: String = "",
        val author: String = "",
        val bitmap: Bitmap? = null
    )

    private fun extractEpub(file: File): EpubExtractionResult {
        ZipFile(file).use { zip ->
            val containerEntry = zip.getEntry("META-INF/container.xml") ?: return EpubExtractionResult()
            var opfPath: String? = null
            zip.getInputStream(containerEntry).use { input ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(input, null)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT && opfPath == null) {
                    if (event == XmlPullParser.START_TAG &&
                        parser.name.lowercase(Locale.ROOT).endsWith("rootfile")
                    ) {
                        opfPath = parser.getAttributeValue(null, "full-path")
                    }
                    event = parser.next()
                }
            }
            if (opfPath.isNullOrBlank()) return EpubExtractionResult()
            val normalizedOpf = normalizeZipPath(runCatching { Uri.decode(opfPath) }.getOrDefault(opfPath))
            val opfEntry = zip.getEntry(opfPath)
                ?: zip.getEntry(normalizedOpf)
                ?: return EpubExtractionResult()
            val actualOpfName = opfEntry.name
            val baseDir = actualOpfName.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }

            val imageHrefById = mutableMapOf<String, String>()
            var coverId: String? = null
            var coverHref: String? = null
            var firstImageHref: String? = null
            var title = ""
            var author = ""
            var textTarget: String? = null
            val textBuf = StringBuilder()

            zip.getInputStream(opfEntry).use { input ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(input, null)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            val tag = parser.name.lowercase(Locale.ROOT)
                            when {
                                (tag == "title" || tag.endsWith(":title")) && title.isEmpty() -> {
                                    textTarget = "title"
                                    textBuf.setLength(0)
                                }
                                (tag == "creator" || tag.endsWith(":creator")) && author.isEmpty() -> {
                                    textTarget = "author"
                                    textBuf.setLength(0)
                                }
                                tag == "meta" || tag.endsWith(":meta") -> {
                                    if ("cover".equals(parser.getAttributeValue(null, "name"), ignoreCase = true)) {
                                        coverId = parser.getAttributeValue(null, "content")
                                    }
                                }
                                tag == "item" || tag.endsWith(":item") -> {
                                    val id = parser.getAttributeValue(null, "id")
                                    val href = parser.getAttributeValue(null, "href")
                                    val mediaType = parser.getAttributeValue(null, "media-type")
                                    val props = parser.getAttributeValue(null, "properties")
                                    val isImage = mediaType?.startsWith("image/", ignoreCase = true) == true
                                    if (isImage && !href.isNullOrBlank()) {
                                        if (!id.isNullOrBlank()) {
                                            imageHrefById[id] = href
                                        }
                                        if (props?.contains("cover-image", ignoreCase = true) == true) {
                                            coverHref = href
                                        }
                                        if (firstImageHref == null) {
                                            firstImageHref = href
                                        }
                                        if (coverHref == null && (href.contains("cover", ignoreCase = true) ||
                                                id?.contains("cover", ignoreCase = true) == true)
                                        ) {
                                            coverHref = href
                                        }
                                    }
                                }
                            }
                        }
                        XmlPullParser.TEXT -> {
                            if (textTarget != null) {
                                parser.text?.let { textBuf.append(it) }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (textTarget != null) {
                                val collected = textBuf.toString().trim()
                                if (collected.isNotEmpty()) {
                                    if (textTarget == "title" && title.isEmpty()) title = collected
                                    else if (textTarget == "author" && author.isEmpty()) author = collected
                                }
                                textBuf.setLength(0)
                                textTarget = null
                            }
                        }
                    }
                    event = parser.next()
                }
            }

            val candidateHrefs = listOfNotNull(
                coverId?.let { imageHrefById[it] },
                coverHref,
                coverId?.takeIf { it.contains('.') },
                firstImageHref
            ).distinct()
            var bitmap: Bitmap? = null
            for (rawHref in candidateHrefs) {
                val decodedHref = runCatching { Uri.decode(rawHref) }.getOrDefault(rawHref)
                val normalized = normalizeZipPath(baseDir + decodedHref)
                val imgEntry = zip.getEntry(normalized) ?: zip.getEntry(baseDir + rawHref)
                if (imgEntry != null) {
                    bitmap = decodeSampledBytes(readBounded(zip.getInputStream(imgEntry)))
                    if (bitmap != null) break
                }
            }
            return EpubExtractionResult(title = title, author = author, bitmap = bitmap)
        }
    }

    private fun extractFirstZipImage(file: File): Bitmap? {
        ZipFile(file).use { zip ->
            val images = mutableListOf<ZipEntry>()
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val lower = entry.name.lowercase(Locale.ROOT)
                if (!entry.isDirectory &&
                    !lower.contains("__macosx") &&
                    (lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                        lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif"))
                ) {
                    images += entry
                }
            }
            if (images.isEmpty()) return null
            images.sortBy { it.name.lowercase(Locale.ROOT) }
            return decodeSampledBytes(readBounded(zip.getInputStream(images.first())))
        }
    }

    private fun extractPdfFirstPage(file: File): Bitmap? {
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount <= 0) return null
                renderer.openPage(0).use { page ->
                    val scale = minOf(
                        TARGET_MAX_W.toFloat() / page.width.coerceAtLeast(1),
                        TARGET_MAX_H.toFloat() / page.height.coerceAtLeast(1)
                    ).coerceAtMost(2f)
                    val w = (page.width * scale).toInt().coerceAtLeast(1)
                    val h = (page.height * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }

    private fun readBounded(input: InputStream): ByteArray? {
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16384)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_ENTRY_BYTES) return null
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    private fun decodeSampledBytes(data: ByteArray?): Bitmap? {
        if (data == null || data.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while ((bounds.outWidth / (sample * 2)) >= TARGET_MAX_W &&
            (bounds.outHeight / (sample * 2)) >= TARGET_MAX_H
        ) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(data, 0, data.size, opts)
    }

    private fun scaleCover(src: Bitmap): Bitmap {
        val ratio = minOf(
            TARGET_MAX_W.toFloat() / src.width.coerceAtLeast(1),
            TARGET_MAX_H.toFloat() / src.height.coerceAtLeast(1),
            1f
        )
        val targetW = (src.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (src.height * ratio).toInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(
            src,
            Rect(0, 0, src.width, src.height),
            Rect(0, 0, targetW, targetH),
            null
        )
        return out
    }

    internal fun normalizeZipPath(path: String): String {
        val parts = mutableListOf<String>()
        for (seg in path.split('/')) {
            when (seg) {
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                ".", "" -> Unit
                else -> parts += seg
            }
        }
        return parts.joinToString("/")
    }
}

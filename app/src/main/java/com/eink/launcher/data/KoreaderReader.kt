package com.eink.launcher.data

import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

data class KoreaderSettings(
    val lastFile: String = "",
    val metadataFolderMode: String = "doc"
)

data class KoreaderHistoryEntry(
    val filePath: String,
    val lastReadMs: Long
)

data class KoreaderBookMetadata(
    val percentFinished: Float? = null,
    val status: String = "",
    val title: String = "",
    val authors: String = "",
    val pages: Int = 0,
    val highlights: Int = 0,
    val notes: Int = 0,
    val lastModifiedMs: Long = 0L
)

data class KoreaderBookStat(
    val id: Long,
    val title: String,
    val authors: String,
    val pages: Int,
    val lastOpenSec: Long,
    val md5: String,
    val totalReadTimeSec: Long,
    val totalReadPages: Int,
    val highlights: Int,
    val notes: Int
) {
    val avgSecondsPerPage: Double
        get() = if (totalReadPages > 0 && totalReadTimeSec > 0) {
            totalReadTimeSec.toDouble() / totalReadPages.toDouble()
        } else {
            0.0
        }
}

data class KoreaderStatisticsData(
    val books: List<KoreaderBookStat> = emptyList(),
    val dailyMinutes: Map<String, Int> = emptyMap(),
    val dailyPages: Map<String, Int> = emptyMap()
)

/**
 * Universal reader for KOReader's on-device files on Android (/sdcard/koreader/):
 * - settings.reader.lua (lastfile + document_metadata_folder)
 * - history.lua (recent books list)
 * - 3-way .sdr/metadata.<ext>.lua lookup (doc, dir/docsettings, hash/hashdocsettings)
 * - settings/statistics.sqlite3 (read-only copy for daily minutes, pages, streaks & reading speed)
 */
object KoreaderReader {

    private val DEFAULT_DIRS = listOf(
        File("/storage/emulated/0/koreader"),
        File("/sdcard/koreader")
    )

    fun resolveKoreaderDir(customDir: File? = null): File? {
        if (customDir != null && customDir.isDirectory) return customDir
        return DEFAULT_DIRS.firstOrNull { it.isDirectory && it.canRead() }
    }

    fun readSettings(koreaderDir: File): KoreaderSettings {
        val candidates = listOf(
            File(koreaderDir, "settings.reader.lua"),
            File(koreaderDir, "settings/settings.reader.lua")
        )
        val file = candidates.firstOrNull { it.isFile && it.canRead() } ?: return KoreaderSettings()
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return KoreaderSettings()
        val lastFile = extractLuaStringKey(text, "lastfile").orEmpty()
        val mode = extractLuaStringKey(text, "document_metadata_folder")
            ?.takeIf { it in setOf("doc", "dir", "hash") }
            ?: "doc"
        return KoreaderSettings(lastFile = lastFile, metadataFolderMode = mode)
    }

    fun readHistory(koreaderDir: File): List<KoreaderHistoryEntry> {
        val candidates = listOf(
            File(koreaderDir, "history.lua"),
            File(koreaderDir, "settings/history.lua")
        ).filter { it.isFile && it.canRead() }
            .sortedByDescending { it.lastModified() }
        val file = candidates.firstOrNull() ?: return emptyList()
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()

        val entries = mutableListOf<KoreaderHistoryEntry>()
        val blocks = extractHistoryEntryBlocks(text)
        for (block in blocks) {
            val path = extractLuaStringKey(block, "file") ?: continue
            val timeSec = extractLuaLongKey(block, "time") ?: 0L
            val timeMs = if (timeSec > 0L) timeSec * 1000L else file.lastModified()
            entries += KoreaderHistoryEntry(filePath = path, lastReadMs = timeMs)
        }
        return entries.sortedByDescending { it.lastReadMs }
    }

    private fun extractHistoryEntryBlocks(lua: String): List<String> {
        val blocks = mutableListOf<String>()
        var depth = 0
        var blockStart = -1
        var stringQuote: Char? = null
        var escaped = false
        var i = 0
        while (i < lua.length) {
            val ch = lua[i]
            if (stringQuote != null) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == stringQuote) {
                    stringQuote = null
                }
            } else {
                when (ch) {
                    '"', '\'' -> stringQuote = ch
                    '{' -> {
                        depth++
                        if (depth == 2) {
                            blockStart = i + 1
                        }
                    }
                    '}' -> {
                        if (depth == 2 && blockStart >= 0) {
                            blocks += lua.substring(blockStart, i)
                            blockStart = -1
                        }
                        if (depth > 0) depth--
                    }
                }
            }
            i++
        }
        return blocks
    }

    /**
     * Exact port of KOReader's util.partialMD5(filepath):
     * reads 1 KiB samples at offsets 0 and 1024 * 4^i for i = 0..10.
     */
    fun partialMd5(file: File): String? {
        if (!file.isFile || !file.canRead()) return null
        return runCatching {
            val step = 1024L
            val size = 1024
            val md5 = MessageDigest.getInstance("MD5")
            val buf = ByteArray(size)
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                for (i in -1..10) {
                    val offset = if (i == -1) 0L else (step shl (2 * i))
                    if (offset >= len) break
                    raf.seek(offset)
                    val read = raf.read(buf, 0, size)
                    if (read > 0) {
                        md5.update(buf, 0, read)
                    } else {
                        break
                    }
                }
            }
            md5.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    fun findMetadataLua(
        bookFile: File,
        koreaderDir: File?,
        preferredMode: String = "doc"
    ): File? {
        val ext = bookFile.extension.lowercase()
        val baseName = if (ext.isNotEmpty()) bookFile.nameWithoutExtension else bookFile.name
        val normalizedAbs = bookFile.absolutePath.replace('\\', '/')
        val pathNoExt = normalizedAbs.let { p ->
            val dot = p.lastIndexOf('.')
            val slash = p.lastIndexOf('/')
            if (dot > slash) p.substring(0, dot) else p
        }
        val relNoExt = pathNoExt.replace(Regex("^[A-Za-z]:/"), "").trimStart('/')

        val orderedModes = listOf(preferredMode, "doc", "dir", "hash").distinct()
        for (mode in orderedModes) {
            val candidateDirs = when (mode) {
                "doc" -> listOfNotNull(
                    bookFile.parentFile?.let { File(it, "$baseName.sdr") }
                )
                "dir" -> {
                    if (koreaderDir == null) emptyList()
                    else {
                        val docSettingsRoot = File(koreaderDir, "docsettings")
                        buildList {
                            add(File(docSettingsRoot, "$relNoExt.sdr"))
                            val swapped = swapStoragePrefix(pathNoExt)
                            if (swapped != null) {
                                add(File(docSettingsRoot, "${swapped.trimStart('/')}.sdr"))
                            }
                        }
                    }
                }
                "hash" -> {
                    if (koreaderDir == null) emptyList()
                    else {
                        val md5 = partialMd5(bookFile)
                        if (md5 == null) emptyList()
                        else {
                            val hashRoot = File(koreaderDir, "hashdocsettings")
                            listOf(
                                File(hashRoot, "${md5.take(2)}/$md5.sdr"),
                                File(hashRoot, "$md5.sdr")
                            )
                        }
                    }
                }
                else -> emptyList()
            }
            for (sdrDir in candidateDirs) {
                if (!sdrDir.isDirectory || !sdrDir.canRead()) continue
                if (ext.isNotEmpty()) {
                    val exact = File(sdrDir, "metadata.$ext.lua")
                    if (exact.isFile && exact.canRead()) return exact
                }
                val anyMeta = sdrDir.listFiles { _, name ->
                    name.startsWith("metadata.") && name.endsWith(".lua")
                }?.firstOrNull()
                if (anyMeta != null && anyMeta.canRead()) return anyMeta
            }
        }
        return null
    }

    fun readBookMetadata(
        bookFile: File,
        koreaderDir: File?,
        preferredMode: String = "doc"
    ): KoreaderBookMetadata? {
        val metaFile = findMetadataLua(bookFile, koreaderDir, preferredMode) ?: return null
        val lua = runCatching { metaFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        return parseMetadataLua(lua, metaFile.lastModified())
    }

    fun parseMetadataLua(lua: String, lastModifiedMs: Long = 0L): KoreaderBookMetadata {
        val pct = extractLuaDoubleKey(lua, "percent_finished")
            ?.toFloat()
            ?.coerceIn(0f, 1f)
        val status = extractLuaNonBlankStringKey(lua, "status").orEmpty()
        val title = extractLuaNonBlankStringKey(lua, "title").orEmpty()
        val authors = extractLuaNonBlankStringKey(lua, "authors").orEmpty()
        val pages = (extractLuaLongKey(lua, "pages")?.takeIf { it > 0L }
            ?: extractLuaLongKey(lua, "doc_pages")?.takeIf { it > 0L }
            ?: 0L)
            .toInt()
            .coerceAtLeast(0)
        val highlights = (extractLuaLongKey(lua, "highlights") ?: 0L).toInt().coerceAtLeast(0)
        val notes = (extractLuaLongKey(lua, "notes") ?: 0L).toInt().coerceAtLeast(0)
        return KoreaderBookMetadata(
            percentFinished = pct,
            status = status,
            title = title,
            authors = authors,
            pages = pages,
            highlights = highlights,
            notes = notes,
            lastModifiedMs = lastModifiedMs
        )
    }

    @Synchronized
    fun readStatisticsDb(
        koreaderDir: File,
        cacheDir: File,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): KoreaderStatisticsData {
        val srcDb = listOf(
            File(koreaderDir, "settings/statistics.sqlite3"),
            File(koreaderDir, "statistics.sqlite3")
        ).firstOrNull { it.isFile && it.canRead() } ?: return KoreaderStatisticsData()

        val tempDir = File(cacheDir, "koreader_stats_copy_${System.nanoTime()}").apply { mkdirs() }
        val tempDb = File(tempDir, "statistics.sqlite3")
        val tempWal = File(tempDir, "statistics.sqlite3-wal")
        val tempShm = File(tempDir, "statistics.sqlite3-shm")
        var db: SQLiteDatabase? = null
        return try {
            runCatching {
                srcDb.copyTo(tempDb, overwrite = true)
                val srcWal = File(srcDb.parentFile, "${srcDb.name}-wal")
                val srcShm = File(srcDb.parentFile, "${srcDb.name}-shm")
                if (srcWal.isFile && srcWal.canRead()) srcWal.copyTo(tempWal, overwrite = true)
                if (srcShm.isFile && srcShm.canRead()) srcShm.copyTo(tempShm, overwrite = true)
            }.onFailure {
                return KoreaderStatisticsData()
            }

            db = runCatching {
                SQLiteDatabase.openDatabase(
                    tempDb.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
            }.getOrNull() ?: runCatching {
                SQLiteDatabase.openDatabase(
                    tempDb.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
            }.getOrNull() ?: return KoreaderStatisticsData()

            val books = mutableListOf<KoreaderBookStat>()
            runCatching {
                db.rawQuery(
                    """
                    SELECT id, title, authors, pages, last_open, md5, total_read_time, total_read_pages, highlights, notes
                    FROM book
                    ORDER BY last_open DESC
                    """.trimIndent(),
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        books += KoreaderBookStat(
                            id = c.getLong(0),
                            title = c.getString(1).orEmpty(),
                            authors = c.getString(2).orEmpty(),
                            pages = c.getInt(3).coerceAtLeast(0),
                            lastOpenSec = c.getLong(4).coerceAtLeast(0L),
                            md5 = c.getString(5).orEmpty(),
                            totalReadTimeSec = c.getLong(6).coerceAtLeast(0L),
                            totalReadPages = c.getInt(7).coerceAtLeast(0),
                            highlights = c.getInt(8).coerceAtLeast(0),
                            notes = c.getInt(9).coerceAtLeast(0)
                        )
                    }
                }
            }

            val secPerDay = mutableMapOf<String, Long>()
            val pagesPerDay = mutableMapOf<String, MutableSet<String>>()
            val statQuery = queryAvailableStatSource(db)
            if (statQuery != null) {
                runCatching {
                    db.rawQuery(
                        "SELECT id_book, page, start_time, duration FROM $statQuery WHERE start_time > 0",
                        null
                    ).use { c ->
                        while (c.moveToNext()) {
                            val idBook = c.getLong(0)
                            val page = c.getInt(1)
                            val startSec = c.getLong(2)
                            val durSec = c.getLong(3).coerceIn(0L, 4 * 3600L)
                            val dayIso = Instant.ofEpochSecond(startSec).atZone(zoneId).toLocalDate().toString()
                            secPerDay[dayIso] = (secPerDay[dayIso] ?: 0L) + durSec
                            if (durSec >= 3L && page > 0) {
                                pagesPerDay.getOrPut(dayIso) { mutableSetOf() }.add("$idBook:$page")
                            }
                        }
                    }
                }
            }

            val minutesMap = secPerDay.mapValues { (_, sec) ->
                when {
                    sec >= 30L -> (sec.toDouble() / 60.0).roundToInt().coerceAtLeast(1)
                    else -> 0
                }
            }.filterValues { it > 0 }

            val pagesMap = pagesPerDay.mapValues { (_, set) -> set.size }.filterValues { it > 0 }

            KoreaderStatisticsData(
                books = books,
                dailyMinutes = minutesMap,
                dailyPages = pagesMap
            )
        } finally {
            runCatching { db?.close() }
            runCatching { tempDir.deleteRecursively() }
        }
    }

    private fun queryAvailableStatSource(db: SQLiteDatabase): String? {
        val candidates = listOf("page_stat", "page_stat_data")
        for (name in candidates) {
            val exists = runCatching {
                db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE name = ? AND type IN ('table', 'view')",
                    arrayOf(name)
                ).use { c -> c.moveToFirst() }
            }.getOrDefault(false)
            if (exists) return name
        }
        return null
    }

    private fun swapStoragePrefix(path: String): String? {
        return when {
            path.startsWith("/storage/emulated/0") -> "/sdcard" + path.removePrefix("/storage/emulated/0")
            path.startsWith("/sdcard") -> "/storage/emulated/0" + path.removePrefix("/sdcard")
            else -> null
        }
    }

    internal fun canonicalStoragePath(path: String): String {
        val normalized = path.replace('\\', '/')
        return if (normalized.startsWith("/sdcard/")) {
            "/storage/emulated/0/" + normalized.removePrefix("/sdcard/")
        } else {
            normalized
        }
    }

    internal fun extractLuaStringKey(lua: String, key: String): String? {
        return luaStringMatches(lua, key).firstOrNull()
    }

    internal fun extractLuaNonBlankStringKey(lua: String, key: String): String? {
        return luaStringMatches(lua, key).firstOrNull { it.isNotBlank() }
    }

    private fun luaStringMatches(lua: String, key: String): Sequence<String> {
        val escaped = Regex.escape(key)
        val pattern = Regex(
            """(?:\["$escaped"\]|\['$escaped'\]|\b$escaped)\s*=\s*(?:"((?:[^"\\]|\\[\s\S])*)"|'((?:[^'\\]|\\[\s\S])*)')"""
        )
        return pattern.findAll(lua).map { match ->
            val raw = match.groupValues[1].ifEmpty { match.groupValues[2] }
            unescapeLuaString(raw)
        }
    }

    internal fun extractLuaDoubleKey(lua: String, key: String): Double? {
        val escaped = Regex.escape(key)
        val pattern = Regex("""(?:\["$escaped"\]|\['$escaped'\]|\b$escaped)\s*=\s*([+-]?[0-9]+(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?)""")
        return pattern.find(lua)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    internal fun extractLuaLongKey(lua: String, key: String): Long? {
        val escaped = Regex.escape(key)
        val pattern = Regex("""(?:\["$escaped"\]|\['$escaped'\]|\b$escaped)\s*=\s*(-?\d+)""")
        return pattern.find(lua)?.groupValues?.get(1)?.toLongOrNull()
    }

    private fun unescapeLuaString(raw: String): String {
        if ('\\' !in raw) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    '\\' -> { sb.append('\\'); i += 2 }
                    '"' -> { sb.append('"'); i += 2 }
                    '\'' -> { sb.append('\''); i += 2 }
                    '/' -> { sb.append('/'); i += 2 }
                    'n', '\n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }
}

package com.eink.launcher.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import kotlin.math.roundToInt

data class SyncedBookInfo(
    val title: String,
    val author: String,
    val progressPercent: Int,
    val timeLeftLabel: String,
    val coverImagePath: String,
    val bookFilePath: String,
    val readerPackage: String,
    val sourceLabel: String,
    val lastReadMs: Long
)

data class ReaderSyncSnapshot(
    val currentBook: SyncedBookInfo? = null,
    val dailyMinutes: Map<String, Int> = emptyMap(),
    val dailyPages: Map<String, Int> = emptyMap(),
    val defaultReaderPackage: String = "",
    val defaultReaderLabel: String = "",
    val hasAllFilesAccess: Boolean = false,
    val hasUsageAccess: Boolean = false
)

/**
 * Combines universal data sources for e-ink reading widgets:
 * 1. KOReader local files (settings.reader.lua, history.lua, 3-way .sdr metadata, statistics.sqlite3)
 * 2. Direct EPUB/PDF/CBZ cover & title extraction (BookCoverExtractor)
 * 3. Onyx NeoReader ContentProvider on Boox devices
 * 4. Android UsageStatsManager foreground reading session tracking across any reading app
 */
class ReaderSyncRepository(
    private val context: Context,
    private val appRepo: AppRepository
) {

    suspend fun sync(extraReadingPackages: Set<String> = emptySet()): ReaderSyncSnapshot =
        withContext(Dispatchers.IO) {
            val hasFiles = appRepo.hasAllFilesAccess()
            val hasUsage = appRepo.hasUsageStatsAccess()
            val installedKoPkg = appRepo.findInstalledKoreaderPackage()
            val defaultReaderPkg = appRepo.findInstalledDefaultReaderPackage().orEmpty()
            val defaultReaderLabel = if (defaultReaderPkg.isNotBlank()) {
                appRepo.getAppLabel(defaultReaderPkg)
            } else {
                ""
            }

            val koDir = if (hasFiles) KoreaderReader.resolveKoreaderDir() else null
            val koSettings = koDir?.let { KoreaderReader.readSettings(it) } ?: KoreaderSettings()
            val koStats = if (koDir != null) {
                KoreaderReader.readStatisticsDb(koDir, context.cacheDir)
            } else {
                KoreaderStatisticsData()
            }

            val koBook = if (koDir != null) {
                loadLatestKoreaderBook(koDir, koSettings, koStats, installedKoPkg ?: defaultReaderPkg)
            } else {
                null
            }
            val neoBook = loadLatestNeoReaderBook()

            val currentBook = listOfNotNull(koBook, neoBook)
                .maxByOrNull { it.lastReadMs }

            val trackedPackages = buildSet {
                addAll(KOREADER_PACKAGES)
                add(NEOREADER_PACKAGE)
                if (defaultReaderPkg.isNotBlank()) add(defaultReaderPkg)
                extraReadingPackages.filter { it.isNotBlank() }.forEach { add(it) }
            }

            val usagePerAppDay = if (hasUsage) {
                readUsageMinutesByPackageAndDay(trackedPackages, days = 8)
            } else {
                emptyMap()
            }

            val mergedMinutes = mergeDailyMinutes(
                koreaderStatsMinutes = koStats.dailyMinutes,
                usageByPackageAndDay = usagePerAppDay
            )

            ReaderSyncSnapshot(
                currentBook = currentBook,
                dailyMinutes = mergedMinutes,
                dailyPages = koStats.dailyPages,
                defaultReaderPackage = defaultReaderPkg,
                defaultReaderLabel = defaultReaderLabel,
                hasAllFilesAccess = hasFiles,
                hasUsageAccess = hasUsage
            )
        }

    private fun loadLatestKoreaderBook(
        koDir: File,
        koSettings: KoreaderSettings,
        koStats: KoreaderStatisticsData,
        koPackage: String
    ): SyncedBookInfo? {
        val history = KoreaderReader.readHistory(koDir)
        val candidateEntries = buildList {
            addAll(history.take(5))
            if (koSettings.lastFile.isNotBlank()) {
                val canonicalLast = KoreaderReader.canonicalStoragePath(koSettings.lastFile)
                if (none { KoreaderReader.canonicalStoragePath(it.filePath) == canonicalLast }) {
                    add(KoreaderHistoryEntry(filePath = koSettings.lastFile, lastReadMs = 0L))
                }
            }
        }

        data class Candidate(
            val bookFile: File?,
            val meta: KoreaderBookMetadata?,
            val matchingStat: KoreaderBookStat?,
            val lastReadMs: Long
        )

        val candidates = candidateEntries.mapNotNull { entry ->
            val bookFile = File(entry.filePath)
            val exists = bookFile.isFile
            val meta = if (exists) {
                KoreaderReader.readBookMetadata(bookFile, koDir, koSettings.metadataFolderMode)
            } else {
                null
            }
            val partialHash = if (exists) KoreaderReader.partialMd5(bookFile) else null
            val matchingStat = findMatchingStat(
                koStats = koStats,
                partialHash = partialHash,
                extractedTitle = "",
                metaTitle = meta?.title
            )
            val timestamp = maxOf(
                entry.lastReadMs,
                meta?.lastModifiedMs ?: 0L,
                (matchingStat?.lastOpenSec ?: 0L) * 1000L
            )
            if (!exists && matchingStat == null) return@mapNotNull null
            Candidate(
                bookFile = if (exists) bookFile else null,
                meta = meta,
                matchingStat = matchingStat,
                lastReadMs = timestamp
            )
        }

        val winner = candidates.maxWithOrNull(
            compareBy<Candidate> { it.bookFile != null }.thenBy { it.lastReadMs }
        )
        if (winner != null) {
            val extracted = winner.bookFile?.let { BookCoverExtractor.extract(context, it) }
                ?: ExtractedBookInfo()
            val resolvedStat = winner.matchingStat ?: findMatchingStat(
                koStats = koStats,
                partialHash = null,
                extractedTitle = extracted.title,
                metaTitle = winner.meta?.title
            )
            return buildKoreaderSyncedBook(
                bookFile = winner.bookFile,
                meta = winner.meta,
                extracted = extracted,
                matchingStat = resolvedStat,
                koPackage = koPackage,
                lastReadMs = winner.lastReadMs
            )
        }

        val statOnly = koStats.books.firstOrNull() ?: return null
        return buildKoreaderSyncedBook(
            bookFile = null,
            meta = null,
            extracted = ExtractedBookInfo(),
            matchingStat = statOnly,
            koPackage = koPackage,
            lastReadMs = statOnly.lastOpenSec * 1000L
        )
    }

    private fun findMatchingStat(
        koStats: KoreaderStatisticsData,
        partialHash: String?,
        extractedTitle: String,
        metaTitle: String?
    ): KoreaderBookStat? {
        return when {
            partialHash != null -> koStats.books.firstOrNull {
                it.md5.equals(partialHash, ignoreCase = true)
            }
            !metaTitle.isNullOrBlank() -> koStats.books.firstOrNull {
                it.title.equals(metaTitle, ignoreCase = true)
            }
            extractedTitle.isNotBlank() -> koStats.books.firstOrNull {
                it.title.equals(extractedTitle, ignoreCase = true)
            }
            else -> null
        }
    }

    private fun buildKoreaderSyncedBook(
        bookFile: File?,
        meta: KoreaderBookMetadata?,
        extracted: ExtractedBookInfo,
        matchingStat: KoreaderBookStat?,
        koPackage: String,
        lastReadMs: Long
    ): SyncedBookInfo {
        val title = sequenceOf(
            meta?.title,
            extracted.title,
            matchingStat?.title,
            bookFile?.let { titleFromFilename(it.name) }
        ).firstOrNull { !it.isNullOrBlank() } ?: "Untitled Book"

        val author = sequenceOf(
            meta?.authors,
            extracted.author,
            matchingStat?.authors
        ).firstOrNull { !it.isNullOrBlank() }.orEmpty()

        val finished = meta?.status.equals("complete", ignoreCase = true) ||
            meta?.status.equals("finished", ignoreCase = true)

        val percent = when {
            finished -> 100
            meta?.percentFinished != null -> (meta.percentFinished * 100f).roundToInt().coerceIn(0, 100)
            else -> 0
        }

        val totalPages = (meta?.pages ?: 0).takeIf { it > 0 } ?: (matchingStat?.pages ?: 0)
        val timeLeftLabel = formatTimeLeftLabel(
            finished = finished,
            percent = percent,
            totalPages = totalPages,
            avgSecPerPage = matchingStat?.avgSecondsPerPage ?: 0.0,
            sourceName = "KOReader"
        )

        return SyncedBookInfo(
            title = title.trim(),
            author = author.trim(),
            progressPercent = percent,
            timeLeftLabel = timeLeftLabel,
            coverImagePath = extracted.coverPath,
            bookFilePath = bookFile?.takeIf { it.isFile }?.absolutePath.orEmpty(),
            readerPackage = koPackage,
            sourceLabel = "KOReader",
            lastReadMs = lastReadMs
        )
    }

    private fun loadLatestNeoReaderBook(): SyncedBookInfo? {
        data class NeoRow(
            val path: String,
            val rawTitle: String,
            val rawAuthors: String,
            val progressStr: String,
            val lastAccess: Long,
            val readingStatus: Int
        )

        var bestRow: NeoRow? = null
        runCatching {
            val cols = arrayOf("nativeAbsolutePath", "title", "authors", "progress", "lastAccess", "readingStatus")
            val cursor = runCatching {
                context.contentResolver.query(NEO_METADATA_URI, cols, null, null, null)
            }.getOrNull() ?: context.contentResolver.query(NEO_METADATA_URI, null, null, null, null)

            cursor?.use { cur ->
                val pathIdx = cur.getColumnIndex("nativeAbsolutePath")
                val titleIdx = cur.getColumnIndex("title")
                val authorsIdx = cur.getColumnIndex("authors")
                val progressIdx = cur.getColumnIndex("progress")
                val lastAccessIdx = cur.getColumnIndex("lastAccess")
                val statusIdx = cur.getColumnIndex("readingStatus")
                if (lastAccessIdx < 0) return@use

                while (cur.moveToNext()) {
                    val lastAccess = cur.getLong(lastAccessIdx)
                    if (lastAccess <= 0L) continue
                    if (bestRow != null && lastAccess <= bestRow!!.lastAccess) continue
                    bestRow = NeoRow(
                        path = if (pathIdx >= 0) cur.getString(pathIdx).orEmpty() else "",
                        rawTitle = if (titleIdx >= 0) cur.getString(titleIdx).orEmpty().trim() else "",
                        rawAuthors = if (authorsIdx >= 0) {
                            cur.getString(authorsIdx).orEmpty()
                                .replace("[", "")
                                .replace("]", "")
                                .replace("\"", "")
                                .trim()
                        } else "",
                        progressStr = if (progressIdx >= 0) cur.getString(progressIdx).orEmpty() else "",
                        lastAccess = lastAccess,
                        readingStatus = if (statusIdx >= 0) cur.getInt(statusIdx) else 0
                    )
                }
            }
        }

        val row = bestRow ?: return null
        val finished = row.readingStatus == 2
        var pct = if (finished) 100 else 0
        var pageSummary = ""
        if (row.progressStr.contains("/")) {
            val parts = row.progressStr.split("/")
            val curPage = parts.getOrNull(0)?.trim()?.toFloatOrNull()
            val totalPages = parts.getOrNull(1)?.trim()?.toFloatOrNull()
            if (curPage != null && totalPages != null && totalPages > 0f) {
                pct = ((curPage / totalPages) * 100f).roundToInt().coerceIn(0, 100)
                if (totalPages > 1f) {
                    pageSummary = "p. ${curPage.roundToInt()} of ${totalPages.roundToInt()}"
                }
            }
        }

        val file = row.path.takeIf { it.isNotBlank() }?.let { File(it) }
        val extracted = if (file != null && file.isFile) {
            BookCoverExtractor.extract(context, file)
        } else {
            ExtractedBookInfo()
        }
        val title = row.rawTitle.ifBlank {
            extracted.title.ifBlank { file?.let { titleFromFilename(it.name) } ?: "Untitled Book" }
        }
        val author = row.rawAuthors.ifBlank { extracted.author }
        val statusLabel = when {
            finished -> "Finished"
            pageSummary.isNotBlank() -> "$pageSummary · NeoReader"
            else -> "NeoReader"
        }

        return SyncedBookInfo(
            title = title,
            author = author,
            progressPercent = if (finished) 100 else pct,
            timeLeftLabel = statusLabel,
            coverImagePath = extracted.coverPath,
            bookFilePath = file?.takeIf { it.isFile }?.absolutePath.orEmpty(),
            readerPackage = NEOREADER_PACKAGE,
            sourceLabel = "NeoReader",
            lastReadMs = row.lastAccess
        )
    }

    private fun readUsageMinutesByPackageAndDay(
        trackedPackages: Set<String>,
        days: Int
    ): Map<String, Map<String, Int>> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyMap()
        val startCal = startOfDay(System.currentTimeMillis()).apply {
            add(Calendar.DAY_OF_YEAR, -(days - 1))
        }
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(startCal.timeInMillis, now) }.getOrNull() ?: return emptyMap()
        val event = UsageEvents.Event()

        var openPkg: String? = null
        var openClass: String? = null
        var openAt = 0L
        val msByPkgDay = mutableMapOf<String, MutableMap<String, Long>>()

        fun recordSession(pkg: String, from: Long, to: Long) {
            if (to <= from) return
            val clampedEnd = minOf(to, from + SESSION_MAX_MS)
            var cursor = from
            val zone = ZoneId.systemDefault()
            while (cursor < clampedEnd) {
                val nextMidnight = startOfDay(cursor).apply { add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
                val end = minOf(clampedEnd, nextMidnight)
                val dayIso = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate().toString()
                val dayMap = msByPkgDay.getOrPut(pkg) { mutableMapOf() }
                dayMap[dayIso] = (dayMap[dayIso] ?: 0L) + (end - cursor)
                cursor = end
            }
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    openPkg?.let { recordSession(it, openAt, event.timeStamp) }
                    if (event.packageName in trackedPackages) {
                        openPkg = event.packageName
                        openClass = event.className
                    } else {
                        openPkg = null
                        openClass = null
                    }
                    openAt = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val matchesActivity = openClass.isNullOrEmpty() ||
                        event.className.isNullOrEmpty() ||
                        openClass == event.className
                    if (openPkg != null && openPkg == event.packageName && matchesActivity) {
                        recordSession(openPkg!!, openAt, event.timeStamp)
                        openPkg = null
                        openClass = null
                    }
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                UsageEvents.Event.DEVICE_SHUTDOWN,
                UsageEvents.Event.DEVICE_STARTUP -> {
                    openPkg?.let { recordSession(it, openAt, event.timeStamp) }
                    openPkg = null
                    openClass = null
                }
            }
        }
        openPkg?.let { recordSession(it, openAt, now) }

        return msByPkgDay.mapValues { (_, dayMap) ->
            dayMap.mapValues { (_, ms) ->
                if (ms >= 30_000L) (ms.toDouble() / 60_000.0).roundToInt().coerceAtLeast(1) else 0
            }.filterValues { it > 0 }
        }
    }

    private fun startOfDay(timeMs: Long): Calendar {
        return Calendar.getInstance().apply {
            timeInMillis = timeMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    companion object {
        const val NEOREADER_PACKAGE = "com.onyx.kreader"
        val KOREADER_PACKAGES = setOf("org.koreader.launcher", "org.koreader.launcher.fdroid")
        private val NEO_METADATA_URI = Uri.parse("content://com.onyx.content.database.ContentProvider/Metadata")
        private const val SESSION_MAX_MS = 4 * 3_600_000L

        internal fun mergeDailyMinutes(
            koreaderStatsMinutes: Map<String, Int>,
            usageByPackageAndDay: Map<String, Map<String, Int>>
        ): Map<String, Int> {
            val allDays = mutableSetOf<String>()
            allDays.addAll(koreaderStatsMinutes.keys)
            usageByPackageAndDay.values.forEach { allDays.addAll(it.keys) }

            val out = mutableMapOf<String, Int>()
            for (day in allDays) {
                val koDbMin = koreaderStatsMinutes[day] ?: 0
                val koUsageMin = KOREADER_PACKAGES.sumOf { pkg -> usageByPackageAndDay[pkg]?.get(day) ?: 0 }
                val otherUsageMin = usageByPackageAndDay
                    .filterKeys { it !in KOREADER_PACKAGES }
                    .values
                    .sumOf { it[day] ?: 0 }
                val total = maxOf(koDbMin, koUsageMin) + otherUsageMin
                if (total > 0) out[day] = total
            }
            return out
        }

        internal fun formatTimeLeftLabel(
            finished: Boolean,
            percent: Int,
            totalPages: Int,
            avgSecPerPage: Double,
            sourceName: String
        ): String {
            if (finished) return "Finished"
            if (totalPages > 0 && percent in 0..99) {
                val remainingPages = (((100 - percent) / 100.0) * totalPages).roundToInt().coerceAtLeast(1)
                if (avgSecPerPage > 0.0) {
                    val minsLeft = ((remainingPages * avgSecPerPage) / 60.0).roundToInt().coerceAtLeast(1)
                    val timePart = if (minsLeft >= 60) {
                        val h = minsLeft / 60
                        val m = minsLeft % 60
                        if (m == 0) "${h}h left" else "${h}h ${m}m left"
                    } else {
                        "$minsLeft min left"
                    }
                    val currentPage = ((percent / 100.0) * totalPages).roundToInt().coerceIn(0, totalPages)
                    return "$timePart · p. $currentPage/$totalPages"
                }
                val currentPage = ((percent / 100.0) * totalPages).roundToInt().coerceIn(0, totalPages)
                return "p. $currentPage/$totalPages · $sourceName"
            }
            return sourceName
        }

        private fun titleFromFilename(name: String): String {
            val dot = name.lastIndexOf('.')
            val base = if (dot > 0) name.substring(0, dot) else name
            return base.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
        }
    }
}

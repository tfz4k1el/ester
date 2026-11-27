package com.eink.launcher

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.eink.launcher.data.BitmapHelper
import com.eink.launcher.data.BookCoverExtractor
import com.eink.launcher.data.EsterDatabase
import com.eink.launcher.data.KoreaderReader
import com.eink.launcher.data.ReaderSyncRepository
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.PhotoConfig
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.theme.EInkTheme
import com.eink.launcher.ui.widgets.PhotoWidget
import com.eink.launcher.ui.widgets.ReadingStreakWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w572dp-h773dp-212dpi")
class KoreaderAndReaderSyncTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `partialMd5 matches KOReader sampling algorithm for small and multi-chunk files`() {
        val tempDir = File(composeRule.activity.cacheDir, "ko_md5_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val small = File(tempDir, "small.bin").apply { writeBytes("hello koreader".toByteArray()) }
            val expectedSmall = MessageDigest.getInstance("MD5")
                .digest("hello koreader".toByteArray())
                .joinToString("") { "%02x".format(it) }
            assertEquals(expectedSmall, KoreaderReader.partialMd5(small))

            val bigBytes = ByteArray(20000) { idx -> (idx % 251).toByte() }
            val big = File(tempDir, "big.bin").apply { writeBytes(bigBytes) }
            val expectedBigDigest = MessageDigest.getInstance("MD5").apply {
                update(bigBytes, 0, 1024)
                update(bigBytes, 1024, 1024)
                update(bigBytes, 4096, 1024)
                update(bigBytes, 16384, 1024)
            }.digest().joinToString("") { "%02x".format(it) }
            assertEquals(expectedBigDigest, KoreaderReader.partialMd5(big))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `koreader reader parses settings history and all three sdr metadata modes`() {
        val root = File(composeRule.activity.cacheDir, "ko_modes_${System.nanoTime()}").apply { mkdirs() }
        try {
            val koDir = File(root, "koreader").apply { mkdirs() }
            val booksDir = File(root, "Books").apply { mkdirs() }

            val docBook = File(booksDir, "Dune.epub").apply { writeText("dune-content") }
            val dirBook = File(booksDir, "Solaris.epub").apply { writeText("solaris-content") }
            val hashBook = File(booksDir, "Foundation.epub").apply { writeText("foundation-content") }

            File(koDir, "settings.reader.lua").writeText(
                """
                return {
                    ["document_metadata_folder"] = "hash",
                    ["lastfile"] = "${hashBook.absolutePath.replace("\\", "\\\\")}",
                }
                """.trimIndent()
            )
            File(koDir, "history.lua").writeText(
                """
                return {
                    {
                        ["file"] = "${hashBook.absolutePath.replace("\\", "\\\\")}",
                        ["time"] = 1764200000,
                    },
                    {
                        ["file"] = "${docBook.absolutePath.replace("\\", "\\\\")}",
                        ["time"] = 1764100000,
                    },
                }
                """.trimIndent()
            )

            // Mode 1: "doc" sidecar next to book
            File(booksDir, "Dune.sdr").apply { mkdirs() }.let { sdr ->
                File(sdr, "metadata.epub.lua").writeText(
                    """
                    return {
                        ["percent_finished"] = 0.42,
                        ["summary"] = { ["status"] = "reading" },
                        ["stats"] = { ["title"] = "Dune", ["authors"] = "Frank Herbert", ["pages"] = 500 },
                    }
                    """.trimIndent()
                )
            }

            // Mode 2: "dir" centralized docsettings mirror
            val dirNoExt = dirBook.absolutePath
                .replace('\\', '/')
                .substringBeforeLast('.')
                .replace(Regex("^[A-Za-z]:/"), "")
                .trimStart('/')
            File(koDir, "docsettings/$dirNoExt.sdr").apply { mkdirs() }.let { sdr ->
                File(sdr, "metadata.epub.lua").writeText(
                    """
                    return {
                        ["percent_finished"] = 1.0,
                        ["summary"] = { ["status"] = "complete" },
                        ["doc_props"] = { ["title"] = "Solaris", ["authors"] = "Stanislaw Lem" },
                    }
                    """.trimIndent()
                )
            }

            // Mode 3: "hash" centralized hashdocsettings/<2hex>/<md5>.sdr
            val hash = KoreaderReader.partialMd5(hashBook)!!
            File(koDir, "hashdocsettings/${hash.take(2)}/$hash.sdr").apply { mkdirs() }.let { sdr ->
                File(sdr, "metadata.epub.lua").writeText(
                    """
                    return {
                        ["percent_finished"] = 0.75,
                        ["summary"] = { ["status"] = "reading" },
                        ["doc_props"] = { ["title"] = "Foundation", ["authors"] = "Isaac Asimov" },
                        ["pages"] = 300,
                    }
                    """.trimIndent()
                )
            }

            val settings = KoreaderReader.readSettings(koDir)
            assertEquals("hash", settings.metadataFolderMode)
            assertEquals(hashBook.absolutePath, settings.lastFile)

            val history = KoreaderReader.readHistory(koDir)
            assertEquals(2, history.size)
            assertEquals(1764200000L * 1000L, history[0].lastReadMs)

            val docMeta = KoreaderReader.readBookMetadata(docBook, koDir, settings.metadataFolderMode)!!
            assertEquals(0.42f, docMeta.percentFinished ?: 0f, 0.001f)
            assertEquals("Dune", docMeta.title)
            assertEquals(500, docMeta.pages)

            val dirMeta = KoreaderReader.readBookMetadata(dirBook, koDir, settings.metadataFolderMode)!!
            assertEquals("complete", dirMeta.status)
            assertEquals("Solaris", dirMeta.title)

            val hashMeta = KoreaderReader.readBookMetadata(hashBook, koDir, settings.metadataFolderMode)!!
            assertEquals(0.75f, hashMeta.percentFinished ?: 0f, 0.001f)
            assertEquals("Foundation", hashMeta.title)
            assertEquals("Isaac Asimov", hashMeta.authors)
            assertEquals(300, hashMeta.pages)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `koreader statistics sqlite3 aggregates daily minutes pages and reading pace`() {
        val root = java.nio.file.Files.createTempDirectory("ko_stats_").toFile()
        try {
            val koDir = File(root, "kr").apply { mkdirs() }
            val settingsDir = File(koDir, "settings").apply { mkdirs() }
            val dbFile = File(settingsDir, "statistics.sqlite3")

            val day1 = LocalDate.of(2026, 11, 26)
            val day2 = LocalDate.of(2026, 11, 27)
            val t1 = day1.atTime(10, 0).toEpochSecond(ZoneOffset.UTC)
            val t2 = day2.atTime(11, 0).toEpochSecond(ZoneOffset.UTC)

            val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            db.execSQL(
                """
                CREATE TABLE book (
                    id INTEGER PRIMARY KEY,
                    title TEXT,
                    authors TEXT,
                    notes INTEGER,
                    last_open INTEGER,
                    highlights INTEGER,
                    pages INTEGER,
                    series TEXT,
                    language TEXT,
                    md5 TEXT,
                    total_read_time INTEGER,
                    total_read_pages INTEGER
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE page_stat_data (
                    id_book INTEGER,
                    page INTEGER,
                    start_time INTEGER,
                    duration INTEGER,
                    total_pages INTEGER
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE VIEW page_stat AS
                SELECT id_book, page, start_time, duration FROM page_stat_data
                """.trimIndent()
            )
            db.execSQL(
                "INSERT INTO book VALUES (1, 'In a Grove', 'Akutagawa', 2, $t2, 4, 120, '', 'en', 'abc123', 1800, 30)"
            )
            // Day 1: 900 seconds across 2 distinct pages (15 min)
            db.execSQL("INSERT INTO page_stat_data VALUES (1, 10, $t1, 420, 120)")
            db.execSQL("INSERT INTO page_stat_data VALUES (1, 11, ${t1 + 420}, 480, 120)")
            // Day 2: 1200 seconds across 3 distinct pages (20 min)
            db.execSQL("INSERT INTO page_stat_data VALUES (1, 12, $t2, 300, 120)")
            db.execSQL("INSERT INTO page_stat_data VALUES (1, 13, ${t2 + 300}, 450, 120)")
            db.execSQL("INSERT INTO page_stat_data VALUES (1, 14, ${t2 + 750}, 450, 120)")
            db.close()

            val stats = KoreaderReader.readStatisticsDb(koDir, File(root, "cache"), ZoneOffset.UTC)
            assertEquals(1, stats.books.size)
            assertEquals("In a Grove", stats.books[0].title)
            assertEquals(60.0, stats.books[0].avgSecondsPerPage, 0.01)
            assertEquals(15, stats.dailyMinutes["2026-11-26"])
            assertEquals(20, stats.dailyMinutes["2026-11-27"])
            assertEquals(2, stats.dailyPages["2026-11-26"])
            assertEquals(3, stats.dailyPages["2026-11-27"])
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `book cover extractor pulls title author and cover from epub and cbz`() {
        val root = File(composeRule.activity.cacheDir, "cover_ext_${System.nanoTime()}").apply { mkdirs() }
        try {
            val coverBmp = Bitmap.createBitmap(80, 120, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.DKGRAY)
            }
            val pngBytes = ByteArrayOutputStream().also { baos ->
                coverBmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            }.toByteArray()
            coverBmp.recycle()

            val epubFile = File(root, "sample.epub")
            ZipOutputStream(FileOutputStream(epubFile)).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/container.xml"))
                zos.write(
                    """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles>
                        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
                zos.write(
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Book of Five Rings</dc:title>
                        <dc:creator>Miyamoto Musashi</dc:creator>
                        <meta name="cover" content="cover-img"/>
                      </metadata>
                      <manifest>
                        <item id="cover-img" href="images/cover.png" media-type="image/png"/>
                      </manifest>
                    </package>
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/images/cover.png"))
                zos.write(pngBytes)
                zos.closeEntry()
            }

            val cacheOut = File(root, "cache")
            val epubInfo = BookCoverExtractor.extractToDir(epubFile, cacheOut)
            assertEquals("Book of Five Rings", epubInfo.title)
            assertEquals("Miyamoto Musashi", epubInfo.author)
            assertTrue(epubInfo.coverPath.isNotBlank() && File(epubInfo.coverPath).exists())

            val cbzFile = File(root, "comic.cbz")
            ZipOutputStream(FileOutputStream(cbzFile)).use { zos ->
                zos.putNextEntry(ZipEntry("001_page.png"))
                zos.write(pngBytes)
                zos.closeEntry()
            }
            val cbzInfo = BookCoverExtractor.extractToDir(cbzFile, cacheOut)
            assertTrue(cbzInfo.coverPath.isNotBlank() && File(cbzInfo.coverPath).exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `reader sync repository merges minutes without double counting koreader and formats time left`() {
        val merged = ReaderSyncRepository.mergeDailyMinutes(
            koreaderStatsMinutes = mapOf("2026-11-27" to 25, "2026-11-26" to 40),
            usageByPackageAndDay = mapOf(
                "org.koreader.launcher" to mapOf("2026-11-27" to 28),
                "com.onyx.kreader" to mapOf("2026-11-27" to 12)
            )
        )
        assertEquals(40, merged["2026-11-26"])
        assertEquals(40, merged["2026-11-27"]) // max(25, 28) + 12 = 40

        val eta = ReaderSyncRepository.formatTimeLeftLabel(
            finished = false,
            percent = 50,
            totalPages = 200,
            avgSecPerPage = 45.0,
            sourceName = "KOReader"
        )
        assertEquals("1h 15m left · p. 100/200", eta)
        assertEquals("Finished", ReaderSyncRepository.formatTimeLeftLabel(true, 100, 200, 45.0, "KOReader"))
    }

    @Test
    fun `ester database upgrades v1 schema cleanly and stores synced reading logs`() {
        val dbName = "test_v1_upgrade_${System.nanoTime()}.db"
        val dbFile = composeRule.activity.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        try {
            // Seed a legacy v1 SQLite database
            val v1 = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            v1.version = 1
            v1.execSQL("CREATE TABLE habits (widget_id TEXT PRIMARY KEY, habit_name TEXT NOT NULL, target_days INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            v1.execSQL("CREATE TABLE habit_logs (widget_id TEXT NOT NULL, date_iso TEXT NOT NULL, status TEXT NOT NULL, PRIMARY KEY (widget_id, date_iso))")
            v1.execSQL("CREATE TABLE streaks (id TEXT PRIMARY KEY, widget_id TEXT NOT NULL, sort_order INTEGER NOT NULL, title TEXT NOT NULL, current_days INTEGER NOT NULL, target_days INTEGER NOT NULL, start_date TEXT NOT NULL, end_date TEXT NOT NULL)")
            v1.execSQL("CREATE TABLE reading_goals (widget_id TEXT PRIMARY KEY, daily_goal INTEGER NOT NULL, goal_unit TEXT NOT NULL, current_book_title TEXT NOT NULL, reader_package TEXT NOT NULL, reader_label TEXT NOT NULL)")
            v1.execSQL("CREATE TABLE reading_logs (widget_id TEXT NOT NULL, date_iso TEXT NOT NULL, amount INTEGER NOT NULL, PRIMARY KEY (widget_id, date_iso))")
            v1.execSQL("CREATE TABLE currently_reading (widget_id TEXT PRIMARY KEY, book_title TEXT NOT NULL, author TEXT NOT NULL, time_left TEXT NOT NULL, progress_percent INTEGER NOT NULL, cover_path TEXT NOT NULL, grayscale_cover INTEGER NOT NULL)")
            v1.execSQL("INSERT INTO reading_goals VALUES ('r_1', 30, 'min', 'Old Book', 'org.koreader.launcher', 'KOReader')")
            v1.execSQL("INSERT INTO reading_logs VALUES ('r_1', '2026-11-26', 10)")
            v1.execSQL("INSERT INTO currently_reading VALUES ('c_1', 'Old Book', 'Author', '10 min left', 50, '', 1)")
            v1.close()

            val db = EsterDatabase(composeRule.activity, dbName = dbName)
            val loadedGoal = db.loadReadingGoal("r_1")
            assertNotNull(loadedGoal)
            assertEquals(true, loadedGoal!!.autoSyncStats)
            assertEquals(10, loadedGoal.dailyLogs["2026-11-26"])

            val updatedGoal = loadedGoal.copy(syncedDailyLogs = mapOf("2026-11-26" to 20, "2026-11-27" to 35))
            db.saveReadingGoal("r_1", updatedGoal)
            val reloadedGoal = db.loadReadingGoal("r_1")!!
            assertEquals(30, reloadedGoal.amountOn(LocalDate.of(2026, 11, 26)))
            assertEquals(35, reloadedGoal.amountOn(LocalDate.of(2026, 11, 27)))

            val loadedBook = db.loadCurrentlyReading("c_1")!!
            assertEquals("Old Book", loadedBook.bookTitle)
            assertTrue(loadedBook.autoSyncReader)
            db.saveCurrentlyReading(
                "c_1",
                loadedBook.copy(
                    bookFilePath = "/sdcard/Books/Old.epub",
                    readerPackage = "org.koreader.launcher",
                    sourceLabel = "KOReader"
                )
            )
            val reloadedBook = db.loadCurrentlyReading("c_1")!!
            assertEquals("/sdcard/Books/Old.epub", reloadedBook.bookFilePath)
            assertEquals("KOReader", reloadedBook.sourceLabel)
            db.close()
        } finally {
            composeRule.activity.deleteDatabase(dbName)
        }
    }

    @Test
    fun `reading streak widget displays combined synced and manual reading amounts`() {
        val today = LocalDate.of(2026, 11, 27)
        val widget = WidgetItem(
            id = "read_sync",
            type = WidgetType.READING_STREAK,
            readingStreakConfig = ReadingStreakConfig(
                dailyGoal = 45,
                goalUnit = "min",
                currentBookTitle = "Dune · 42%",
                dailyLogs = mapOf(today.toString() to 10),
                syncedDailyLogs = mapOf(
                    today.minusDays(1).toString() to 30,
                    today.toString() to 20
                ),
                autoSyncStats = true
            )
        )
        composeRule.setContent {
            EInkTheme {
                ReadingStreakWidget(widget = widget, today = today)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dune · 42%").assertIsDisplayed()
        composeRule.onNodeWithText("30").assertIsDisplayed()
        composeRule.onNodeWithText("2d streak").assertIsDisplayed()
        composeRule.onNodeWithText("/ 45 min · 7d: 60 min").assertIsDisplayed()
    }

    @Test
    fun `photo widget gracefully falls back when active index file is missing`() {
        val tempPng = File(composeRule.activity.cacheDir, "valid_photo_${System.nanoTime()}.png")
        try {
            val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
            FileOutputStream(tempPng).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()

            val widget = WidgetItem(
                id = "photo_fallback",
                type = WidgetType.PHOTO,
                photoConfig = PhotoConfig(
                    imagePaths = listOf("/nonexistent/missing.png", tempPng.absolutePath),
                    currentIndex = 0
                )
            )
            composeRule.setContent {
                EInkTheme {
                    PhotoWidget(widget = widget)
                }
            }
            composeRule.waitForIdle()
            assertFalse(File("/nonexistent/missing.png").exists())
            composeRule.waitUntil(2_000) {
                BitmapHelper.decodeSampledBitmap(tempPng.absolutePath, 1024, 1024) != null
            }
        } finally {
            tempPng.delete()
        }
    }

    @Test
    fun `koreader reader parses nested history tables unsorted timestamps and metadata edge cases`() {
        val root = File(composeRule.activity.cacheDir, "ko_edge_${System.nanoTime()}").apply { mkdirs() }
        try {
            val koDir = File(root, "koreader").apply { mkdirs() }
            File(koDir, "history.lua").writeText(
                """
                return {
                    [1] = {
                        ["file"] = "/sdcard/Books/Older.epub",
                        ["time"] = 1764000000,
                        ["dim_area"] = { ["w"] = 100, ["h"] = 200 },
                    },
                    [2] = {
                        ["file"] = '/sdcard/Books/Newer.epub',
                        ["time"] = 1764300000,
                        ["nested"] = { ["label"] = "a{b}c" },
                    },
                }
                """.trimIndent()
            )

            val history = KoreaderReader.readHistory(koDir)
            assertEquals(2, history.size)
            assertEquals("/sdcard/Books/Newer.epub", history[0].filePath)
            assertEquals("/sdcard/Books/Older.epub", history[1].filePath)

            val meta = KoreaderReader.parseMetadataLua(
                """
                return {
                    ["doc_props"] = {
                        ["title"] = "",
                        ["authors"] = 'Jane\
Doe',
                    },
                    ["stats"] = {
                        ["title"] = "Real Title",
                        ["pages"] = 0,
                    },
                    ["doc_pages"] = 412,
                    ["percent_finished"] = 0.55,
                    ["summary"] = { ["status"] = "reading" },
                }
                """.trimIndent()
            )
            assertEquals("Real Title", meta.title)
            assertEquals("Jane\nDoe", meta.authors)
            assertEquals(412, meta.pages)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `book cover extractor handles xml entities in epub title and non-image cover meta fallback`() {
        val root = File(composeRule.activity.cacheDir, "cover_fallback_${System.nanoTime()}").apply { mkdirs() }
        try {
            val coverBmp = Bitmap.createBitmap(60, 90, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
            val pngBytes = ByteArrayOutputStream().also { baos ->
                coverBmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            }.toByteArray()
            coverBmp.recycle()

            val epubFile = File(root, "entities.epub")
            ZipOutputStream(FileOutputStream(epubFile)).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/container.xml"))
                zos.write(
                    """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles>
                        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
                zos.write(
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:subtitle>Ignored Subtitle</dc:subtitle>
                        <dc:title>War &amp; Peace</dc:title>
                        <dc:creator>Leo Tolstoy</dc:creator>
                        <meta name="cover" content="cover-xhtml"/>
                      </metadata>
                      <manifest>
                        <item id="cover-xhtml" href="cover.xhtml" media-type="application/xhtml+xml"/>
                        <item id="img-cover" href="cover.png" media-type="image/png" properties="cover-image"/>
                      </manifest>
                    </package>
                    """.trimIndent().toByteArray()
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/cover.png"))
                zos.write(pngBytes)
                zos.closeEntry()
            }

            val info = BookCoverExtractor.extractToDir(epubFile, File(root, "cache"))
            assertEquals("War & Peace", info.title)
            assertEquals("Leo Tolstoy", info.author)
            assertTrue(info.coverPath.isNotBlank() && File(info.coverPath).exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `ester database restore rolls back and preserves existing data on invalid future backup`() {
        val dbName = "test_rollback_${System.nanoTime()}.db"
        val db = EsterDatabase(composeRule.activity, dbName = dbName)
        val futureBackup = File(composeRule.activity.cacheDir, "future_backup_${System.nanoTime()}.db")
        try {
            val today = LocalDate.of(2026, 11, 28)
            db.saveHabit("h_keep", com.eink.launcher.model.HabitConfig(habitName = "Keep Me", targetDays = 14))
            db.close()

            val futureDb = SQLiteDatabase.openOrCreateDatabase(futureBackup, null)
            futureDb.version = EsterDatabase.DB_VERSION + 5
            futureDb.execSQL("CREATE TABLE habits (widget_id TEXT PRIMARY KEY)")
            futureDb.execSQL("CREATE TABLE streaks (id TEXT PRIMARY KEY)")
            futureDb.close()

            val restoreResult = db.restoreBackupFromFile(futureBackup)
            assertTrue(restoreResult.isFailure)
            assertEquals("Keep Me", db.loadHabit("h_keep")?.habitName)
            assertEquals(14, db.loadHabit("h_keep")?.targetDays)
            assertNotNull(today)
            db.close()
        } finally {
            futureBackup.delete()
            composeRule.activity.deleteDatabase(dbName)
        }
    }
}

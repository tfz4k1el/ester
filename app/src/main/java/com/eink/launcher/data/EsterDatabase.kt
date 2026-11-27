package com.eink.launcher.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.StreakEntry
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Local single-file SQLite database storing standalone widget progress and records:
 * habits, habit daily check-ins, streak rings, reading analytics logs, and currently reading state.
 * Write-ahead logging is disabled so the entire database lives cleanly inside one .db file
 * for straightforward export/backup and device-to-device restore.
 */
class EsterDatabase(
    private val context: Context,
    private val dbName: String = DB_NAME
) : SQLiteOpenHelper(context, dbName, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.disableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS habits (
                widget_id TEXT PRIMARY KEY,
                habit_name TEXT NOT NULL,
                target_days INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS habit_logs (
                widget_id TEXT NOT NULL,
                date_iso TEXT NOT NULL,
                status TEXT NOT NULL,
                PRIMARY KEY (widget_id, date_iso)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS streaks (
                id TEXT PRIMARY KEY,
                widget_id TEXT NOT NULL,
                sort_order INTEGER NOT NULL,
                title TEXT NOT NULL,
                current_days INTEGER NOT NULL,
                target_days INTEGER NOT NULL,
                start_date TEXT NOT NULL,
                end_date TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reading_goals (
                widget_id TEXT PRIMARY KEY,
                daily_goal INTEGER NOT NULL,
                goal_unit TEXT NOT NULL,
                current_book_title TEXT NOT NULL,
                reader_package TEXT NOT NULL,
                reader_label TEXT NOT NULL,
                auto_sync INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reading_logs (
                widget_id TEXT NOT NULL,
                date_iso TEXT NOT NULL,
                amount INTEGER NOT NULL,
                PRIMARY KEY (widget_id, date_iso)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reading_synced_logs (
                widget_id TEXT NOT NULL,
                date_iso TEXT NOT NULL,
                amount INTEGER NOT NULL,
                PRIMARY KEY (widget_id, date_iso)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS currently_reading (
                widget_id TEXT PRIMARY KEY,
                book_title TEXT NOT NULL,
                author TEXT NOT NULL,
                time_left TEXT NOT NULL,
                progress_percent INTEGER NOT NULL,
                cover_path TEXT NOT NULL,
                grayscale_cover INTEGER NOT NULL,
                auto_sync INTEGER NOT NULL DEFAULT 1,
                book_path TEXT NOT NULL DEFAULT '',
                reader_package TEXT NOT NULL DEFAULT '',
                source_label TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        ensureColumn(db, "reading_goals", "auto_sync", "INTEGER NOT NULL DEFAULT 1")
        ensureColumn(db, "currently_reading", "auto_sync", "INTEGER NOT NULL DEFAULT 1")
        ensureColumn(db, "currently_reading", "book_path", "TEXT NOT NULL DEFAULT ''")
        ensureColumn(db, "currently_reading", "reader_package", "TEXT NOT NULL DEFAULT ''")
        ensureColumn(db, "currently_reading", "source_label", "TEXT NOT NULL DEFAULT ''")
    }

    private fun ensureColumn(db: SQLiteDatabase, table: String, column: String, definition: String) {
        val exists = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            var found = false
            while (c.moveToNext()) {
                if (c.getString(1).equals(column, ignoreCase = true)) {
                    found = true
                    break
                }
            }
            found
        }
        if (!exists) {
            db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
        }
    }

    fun databaseFile(): File = context.getDatabasePath(dbName)

    @Synchronized
    fun saveHabit(widgetId: String, cfg: HabitConfig) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("widget_id", widgetId)
                put("habit_name", cfg.habitName)
                put("target_days", cfg.targetDays)
                put("updated_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("habits", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("habit_logs", "widget_id = ?", arrayOf(widgetId))
            for ((dateIso, status) in cfg.logs) {
                if (status != HabitStatus.NONE) {
                    val logCv = ContentValues().apply {
                        put("widget_id", widgetId)
                        put("date_iso", dateIso)
                        put("status", status.name)
                    }
                    db.insertWithOnConflict("habit_logs", null, logCv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun loadHabit(widgetId: String): HabitConfig? {
        val db = readableDatabase
        var name: String? = null
        var targetDays = 28
        db.rawQuery(
            "SELECT habit_name, target_days FROM habits WHERE widget_id = ?",
            arrayOf(widgetId)
        ).use { c ->
            if (c.moveToFirst()) {
                name = c.getString(0)
                targetDays = c.getInt(1)
            }
        }
        val habitName = name ?: return null
        val logs = mutableMapOf<String, HabitStatus>()
        db.rawQuery(
            "SELECT date_iso, status FROM habit_logs WHERE widget_id = ?",
            arrayOf(widgetId)
        ).use { c ->
            while (c.moveToNext()) {
                val dateIso = c.getString(0)
                val status = runCatching { HabitStatus.valueOf(c.getString(1)) }.getOrNull() ?: continue
                logs[dateIso] = status
            }
        }
        return HabitConfig(habitName = habitName, targetDays = targetDays, logs = logs)
    }

    @Synchronized
    fun saveStreaks(widgetId: String, cfg: StreakConfig) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("streaks", "widget_id = ?", arrayOf(widgetId))
            cfg.items.forEachIndexed { idx, entry ->
                val cv = ContentValues().apply {
                    put("id", "${widgetId}::${entry.id}")
                    put("widget_id", widgetId)
                    put("sort_order", idx)
                    put("title", entry.title)
                    put("current_days", entry.currentDays)
                    put("target_days", entry.targetDays)
                    put("start_date", entry.startDate)
                    put("end_date", entry.endDate)
                }
                db.insertWithOnConflict("streaks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun loadStreaks(widgetId: String): StreakConfig? {
        val db = readableDatabase
        val entries = mutableListOf<StreakEntry>()
        db.rawQuery(
            "SELECT id, title, current_days, target_days, start_date, end_date FROM streaks WHERE widget_id = ? ORDER BY sort_order ASC",
            arrayOf(widgetId)
        ).use { c ->
            while (c.moveToNext()) {
                val rawId = c.getString(0)
                val shortId = rawId.substringAfter("::", rawId)
                entries += StreakEntry(
                    id = shortId,
                    title = c.getString(1),
                    currentDays = c.getInt(2),
                    targetDays = c.getInt(3),
                    startDate = c.getString(4),
                    endDate = c.getString(5)
                )
            }
        }
        return if (entries.isEmpty()) null else StreakConfig(items = entries)
    }

    @Synchronized
    fun saveReadingGoal(widgetId: String, cfg: ReadingStreakConfig) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("widget_id", widgetId)
                put("daily_goal", cfg.dailyGoal)
                put("goal_unit", cfg.goalUnit)
                put("current_book_title", cfg.currentBookTitle)
                put("reader_package", cfg.readerPackage)
                put("reader_label", cfg.readerLabel)
                put("auto_sync", if (cfg.autoSyncStats) 1 else 0)
            }
            db.insertWithOnConflict("reading_goals", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("reading_logs", "widget_id = ?", arrayOf(widgetId))
            for ((dateIso, amt) in cfg.dailyLogs) {
                if (amt > 0) {
                    val logCv = ContentValues().apply {
                        put("widget_id", widgetId)
                        put("date_iso", dateIso)
                        put("amount", amt)
                    }
                    db.insertWithOnConflict("reading_logs", null, logCv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            db.delete("reading_synced_logs", "widget_id = ?", arrayOf(widgetId))
            for ((dateIso, amt) in cfg.syncedDailyLogs) {
                if (amt > 0) {
                    val logCv = ContentValues().apply {
                        put("widget_id", widgetId)
                        put("date_iso", dateIso)
                        put("amount", amt)
                    }
                    db.insertWithOnConflict("reading_synced_logs", null, logCv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun loadReadingGoal(widgetId: String): ReadingStreakConfig? {
        val db = readableDatabase
        var loaded: ReadingStreakConfig? = null
        db.rawQuery(
            "SELECT daily_goal, goal_unit, current_book_title, reader_package, reader_label, auto_sync FROM reading_goals WHERE widget_id = ?",
            arrayOf(widgetId)
        ).use { c ->
            if (c.moveToFirst()) {
                loaded = ReadingStreakConfig(
                    dailyGoal = c.getInt(0),
                    goalUnit = c.getString(1),
                    currentBookTitle = c.getString(2),
                    readerPackage = c.getString(3),
                    readerLabel = c.getString(4),
                    autoSyncStats = c.getInt(5) != 0
                )
            }
        }
        val base = loaded ?: return null
        val logs = mutableMapOf<String, Int>()
        db.rawQuery(
            "SELECT date_iso, amount FROM reading_logs WHERE widget_id = ?",
            arrayOf(widgetId)
        ).use { c ->
            while (c.moveToNext()) {
                logs[c.getString(0)] = c.getInt(1)
            }
        }
        val syncedLogs = mutableMapOf<String, Int>()
        db.rawQuery(
            "SELECT date_iso, amount FROM reading_synced_logs WHERE widget_id = ?",
            arrayOf(widgetId)
        ).use { c ->
            while (c.moveToNext()) {
                syncedLogs[c.getString(0)] = c.getInt(1)
            }
        }
        return base.copy(dailyLogs = logs, syncedDailyLogs = syncedLogs)
    }

    @Synchronized
    fun saveCurrentlyReading(widgetId: String, cfg: CurrentlyReadingConfig) {
        val cv = ContentValues().apply {
            put("widget_id", widgetId)
            put("book_title", cfg.bookTitle)
            put("author", cfg.author)
            put("time_left", cfg.timeLeftLabel)
            put("progress_percent", cfg.progressPercent)
            put("cover_path", cfg.coverImagePath)
            put("grayscale_cover", if (cfg.grayscaleCover) 1 else 0)
            put("auto_sync", if (cfg.autoSyncReader) 1 else 0)
            put("book_path", cfg.bookFilePath)
            put("reader_package", cfg.readerPackage)
            put("source_label", cfg.sourceLabel)
        }
        writableDatabase.insertWithOnConflict("currently_reading", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun loadCurrentlyReading(widgetId: String): CurrentlyReadingConfig? {
        readableDatabase.rawQuery(
            "SELECT book_title, author, time_left, progress_percent, cover_path, grayscale_cover, auto_sync, book_path, reader_package, source_label FROM currently_reading WHERE widget_id = ?",
            arrayOf(widgetId)
        ).use { c ->
            if (c.moveToFirst()) {
                return CurrentlyReadingConfig(
                    bookTitle = c.getString(0),
                    author = c.getString(1),
                    timeLeftLabel = c.getString(2),
                    progressPercent = c.getInt(3),
                    coverImagePath = c.getString(4),
                    grayscaleCover = c.getInt(5) != 0,
                    autoSyncReader = c.getInt(6) != 0,
                    bookFilePath = c.getString(7).orEmpty(),
                    readerPackage = c.getString(8).orEmpty(),
                    sourceLabel = c.getString(9).orEmpty()
                )
            }
        }
        return null
    }

    @Synchronized
    fun persistWidget(widget: WidgetItem) {
        when (widget.type) {
            WidgetType.HABIT_TRACKER -> widget.habitConfig?.let { saveHabit(widget.id, it) }
            WidgetType.STREAK -> widget.streakConfig?.let { saveStreaks(widget.id, it) }
            WidgetType.READING_STREAK -> widget.readingStreakConfig?.let { saveReadingGoal(widget.id, it) }
            WidgetType.CURRENTLY_READING -> widget.currentlyReadingConfig?.let { saveCurrentlyReading(widget.id, it) }
            else -> Unit
        }
    }

    @Synchronized
    fun deleteWidgetData(widgetId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("habits", "widget_id = ?", arrayOf(widgetId))
            db.delete("habit_logs", "widget_id = ?", arrayOf(widgetId))
            db.delete("streaks", "widget_id = ?", arrayOf(widgetId))
            db.delete("reading_goals", "widget_id = ?", arrayOf(widgetId))
            db.delete("reading_logs", "widget_id = ?", arrayOf(widgetId))
            db.delete("reading_synced_logs", "widget_id = ?", arrayOf(widgetId))
            db.delete("currently_reading", "widget_id = ?", arrayOf(widgetId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Reads stored widget data from SQLite, seeding SQLite if a widget already has embedded
     * config and no SQLite rows yet (one-time migration from earlier versions).
     */
    @Synchronized
    fun hydrateWidgets(widgets: List<WidgetItem>, preferDatabaseValues: Boolean = true): List<WidgetItem> {
        return widgets.map { w ->
            when (w.type) {
                WidgetType.HABIT_TRACKER -> {
                    val dbHabit = loadHabit(w.id)
                    if (preferDatabaseValues && dbHabit != null) {
                        w.copy(title = dbHabit.habitName, habitConfig = dbHabit)
                    } else {
                        val cfg = w.habitConfig ?: HabitConfig()
                        saveHabit(w.id, cfg)
                        w.copy(habitConfig = cfg)
                    }
                }
                WidgetType.STREAK -> {
                    val dbStreak = loadStreaks(w.id)
                    if (preferDatabaseValues && dbStreak != null) {
                        w.copy(streakConfig = dbStreak)
                    } else {
                        val cfg = w.streakConfig ?: StreakConfig()
                        saveStreaks(w.id, cfg)
                        w.copy(streakConfig = cfg)
                    }
                }
                WidgetType.READING_STREAK -> {
                    val dbReading = loadReadingGoal(w.id)
                    if (preferDatabaseValues && dbReading != null) {
                        w.copy(readingStreakConfig = dbReading)
                    } else {
                        val cfg = w.readingStreakConfig ?: ReadingStreakConfig()
                        saveReadingGoal(w.id, cfg)
                        w.copy(readingStreakConfig = cfg)
                    }
                }
                WidgetType.CURRENTLY_READING -> {
                    val dbBook = loadCurrentlyReading(w.id)
                    if (preferDatabaseValues && dbBook != null) {
                        w.copy(title = dbBook.bookTitle, currentlyReadingConfig = dbBook)
                    } else {
                        val cfg = w.currentlyReadingConfig ?: CurrentlyReadingConfig()
                        saveCurrentlyReading(w.id, cfg)
                        w.copy(currentlyReadingConfig = cfg)
                    }
                }
                else -> w
            }
        }
    }

    @Synchronized
    fun statsSummary(): String {
        val db = readableDatabase
        fun count(table: String): Int {
            db.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                return if (c.moveToFirst()) c.getInt(0) else 0
            }
        }
        val habits = count("habits")
        val streaks = count("streaks")
        val logs = count("habit_logs") + count("reading_logs") + count("reading_synced_logs")
        return "$habits habits · $streaks streaks · $logs daily logs"
    }

    @Synchronized
    fun exportBackup(destUri: Uri): Result<Unit> = runCatching {
        // Ensure database exists cleanly and close active handle so file bytes are consistent.
        writableDatabase
        close()
        val srcFile = databaseFile()
        require(srcFile.exists() && srcFile.length() > 0L) { "Database is empty" }
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            FileInputStream(srcFile).use { input -> input.copyTo(out) }
        } ?: error("Cannot open destination file")
    }

    @Synchronized
    fun exportBackupToFile(destFile: File): Result<Unit> = runCatching {
        writableDatabase
        close()
        val srcFile = databaseFile()
        require(srcFile.exists() && srcFile.length() > 0L) { "Database is empty" }
        destFile.parentFile?.mkdirs()
        FileInputStream(srcFile).use { input ->
            FileOutputStream(destFile).use { out -> input.copyTo(out) }
        }
    }

    @Synchronized
    fun restoreBackup(srcUri: Uri): Result<Unit> = runCatching {
        val tempFile = File(context.cacheDir, "ester_restore_validate.db")
        try {
            context.contentResolver.openInputStream(srcUri)?.use { input ->
                FileOutputStream(tempFile).use { out -> input.copyTo(out) }
            } ?: error("Cannot read backup file")
            restoreValidatedTempFile(tempFile).getOrThrow()
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    @Synchronized
    fun restoreBackupFromFile(srcFile: File): Result<Unit> = runCatching {
        require(srcFile.exists() && srcFile.isFile) { "Backup file missing" }
        val tempFile = File(context.cacheDir, "ester_restore_validate.db")
        try {
            FileInputStream(srcFile).use { input ->
                FileOutputStream(tempFile).use { out -> input.copyTo(out) }
            }
            restoreValidatedTempFile(tempFile).getOrThrow()
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun restoreValidatedTempFile(tempFile: File): Result<Unit> = runCatching {
        require(tempFile.length() >= 100L) { "File is not a valid SQLite backup" }
        val header = ByteArray(16)
        FileInputStream(tempFile).use { it.read(header) }
        val headerStr = String(header, Charsets.US_ASCII)
        require(headerStr == SQLITE_MAGIC) { "Invalid SQLite file header" }

        val checkDb = SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            require(checkDb.version <= DB_VERSION) {
                "Backup was created by a newer version of ester"
            }
            checkDb.rawQuery("PRAGMA quick_check", null).use { c ->
                require(c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true)) {
                    "Backup database failed integrity check"
                }
            }
            val tableNames = mutableSetOf<String>()
            checkDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                while (c.moveToNext()) tableNames += c.getString(0)
            }
            require("habits" in tableNames && "streaks" in tableNames) {
                "Backup is missing ester tables"
            }
        } finally {
            checkDb.close()
        }

        close()
        val destFile = databaseFile()
        destFile.parentFile?.mkdirs()
        val rollbackFile = File(context.cacheDir, "ester_restore_rollback_${System.nanoTime()}.db")
        val hadExisting = destFile.exists() && destFile.length() > 0L
        if (hadExisting) {
            FileInputStream(destFile).use { input ->
                FileOutputStream(rollbackFile).use { out -> input.copyTo(out) }
            }
        }
        try {
            File(destFile.absolutePath + "-wal").delete()
            File(destFile.absolutePath + "-shm").delete()
            File(destFile.absolutePath + "-journal").delete()
            FileInputStream(tempFile).use { input ->
                FileOutputStream(destFile).use { out -> input.copyTo(out) }
            }
            // Re-open and run onCreate/onUpgrade for any missing secondary tables/columns cleanly.
            writableDatabase
        } catch (t: Throwable) {
            close()
            if (hadExisting && rollbackFile.exists()) {
                runCatching {
                    File(destFile.absolutePath + "-wal").delete()
                    File(destFile.absolutePath + "-shm").delete()
                    File(destFile.absolutePath + "-journal").delete()
                    FileInputStream(rollbackFile).use { input ->
                        FileOutputStream(destFile).use { out -> input.copyTo(out) }
                    }
                }
            }
            throw t
        } finally {
            runCatching { rollbackFile.delete() }
        }
    }

    companion object {
        const val DB_NAME = "ester_data.db"
        const val DB_VERSION = 2
        private const val SQLITE_MAGIC = "SQLite format 3\u0000"
    }
}

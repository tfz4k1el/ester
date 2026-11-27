package com.eink.launcher.data

import android.content.Context
import com.eink.launcher.domain.GridSolver
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.PersistedLauncherData
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class LayoutRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val layoutFile: File
        get() = File(context.filesDir, "launcher_layout.json")

    fun load(): PersistedLauncherData {
        if (!layoutFile.exists()) {
            val defaults = defaultData()
            save(defaults)
            return defaults
        }
        return runCatching {
            val decoded = json.decodeFromString<PersistedLauncherData>(layoutFile.readText())
            sanitizeAndMigrate(decoded)
        }.getOrElse {
            defaultData()
        }
    }

    fun save(data: PersistedLauncherData) {
        runCatching {
            val encoded = json.encodeToString(data)
            val tmpFile = File(layoutFile.parentFile, "${layoutFile.name}.tmp")
            tmpFile.writeText(encoded)
            if (!tmpFile.renameTo(layoutFile)) {
                layoutFile.writeText(encoded)
                tmpFile.delete()
            }
        }
    }

    fun exportJson(data: PersistedLauncherData): String = json.encodeToString(data)

    fun importJson(raw: String): Result<PersistedLauncherData> = runCatching {
        sanitizeAndMigrate(json.decodeFromString<PersistedLauncherData>(raw))
    }

    private fun sanitizeAndMigrate(data: PersistedLauncherData): PersistedLauncherData {
        val safeGrid = data.grid.copy(
            columns = data.grid.columns.coerceIn(2, 8),
            rows = data.grid.rows.coerceIn(2, 10),
            pageCount = data.grid.pageCount.coerceIn(1, 6),
            pageHeaderTitle = data.grid.pageHeaderTitle.ifBlank { "Desktop" }
        )
        val migratedWidgets = data.widgets.map { w ->
            if (w.type == WidgetType.READING_STREAK &&
                w.dataSourceType == DataSourceType.INLINE_JSON &&
                w.inlineJson.trim() == WidgetJsonTemplates.READING_ANALYTICS_SAMPLE.trim()
            ) {
                w.copy(dataSourceType = DataSourceType.NONE, inlineJson = "")
            } else {
                w
            }
        }
        val normalizedWidgets = GridSolver.normalizeAllWidgets(
            widgets = migratedWidgets,
            gridCols = safeGrid.columns,
            gridRows = safeGrid.rows,
            pageCount = safeGrid.pageCount
        )
        return data.copy(grid = safeGrid, widgets = normalizedWidgets)
    }

    fun resetToDefault(): PersistedLauncherData {
        val defaults = defaultData()
        save(defaults)
        return defaults
    }

    companion object {
        fun defaultData(): PersistedLauncherData {
            return PersistedLauncherData(
                schemaVersion = 3,
                grid = GridConfig(
                    columns = 4,
                    rows = 5,
                    pageCount = 2,
                    showCustomStatusBar = true,
                    fullRefreshFlash = true,
                    pageHeaderTitle = "Desktop"
                ),
                widgets = listOf(
                    WidgetItem(
                        id = "default_calendar",
                        page = 0,
                        col = 0,
                        row = 0,
                        colSpan = 2,
                        rowSpan = 2,
                        type = WidgetType.CALENDAR,
                        title = "Calendar"
                    ),
                    WidgetItem(
                        id = "default_clock",
                        page = 0,
                        col = 2,
                        row = 0,
                        colSpan = 2,
                        rowSpan = 2,
                        type = WidgetType.CLOCK,
                        title = "Clock"
                    ),
                    WidgetItem(
                        id = "default_reading_analytics",
                        page = 0,
                        col = 0,
                        row = 2,
                        colSpan = 4,
                        rowSpan = 1,
                        type = WidgetType.READING_STREAK,
                        title = "Reading Analytics",
                        readingStreakConfig = ReadingStreakConfig(
                            dailyGoal = 45,
                            goalUnit = "min"
                        ),
                        dataSourceType = DataSourceType.NONE,
                        inlineJson = ""
                    ),
                    WidgetItem(
                        id = "default_habit_tracker",
                        page = 0,
                        col = 0,
                        row = 3,
                        colSpan = 2,
                        rowSpan = 2,
                        type = WidgetType.HABIT_TRACKER,
                        title = "Habit Tracker",
                        habitConfig = HabitConfig(habitName = "Daily Reading", targetDays = 28)
                    ),
                    WidgetItem(
                        id = "default_moon",
                        page = 0,
                        col = 2,
                        row = 3,
                        colSpan = 2,
                        rowSpan = 2,
                        type = WidgetType.MOON_PHASE,
                        title = "Moon Phase"
                    ),
                    WidgetItem(
                        id = "default_json_demo",
                        page = 1,
                        col = 0,
                        row = 0,
                        colSpan = 4,
                        rowSpan = 2,
                        type = WidgetType.JSON_CARD,
                        title = "Custom JSON Card",
                        dataSourceType = DataSourceType.INLINE_JSON,
                        inlineJson = WidgetJsonTemplates.SYSTEM_JSON_SAMPLE
                    )
                )
            )
        }
    }
}

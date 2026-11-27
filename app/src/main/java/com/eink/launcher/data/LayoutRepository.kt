package com.eink.launcher.data

import android.content.Context
import com.eink.launcher.domain.GridSolver
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.PersistedLauncherData
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class LayoutRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val layoutFile: File
        get() = File(context.filesDir, "launcher_layout.json")

    @Synchronized
    fun load(): PersistedLauncherData {
        if (!layoutFile.exists()) {
            val defaults = defaultData()
            save(defaults)
            return defaults
        }
        return runCatching {
            val normalizedRaw = stripRemovedWidgetTypes(layoutFile.readText())
            val decoded = json.decodeFromString<PersistedLauncherData>(normalizedRaw)
            sanitizeAndMigrate(decoded)
        }.getOrElse {
            defaultData()
        }
    }

    @Synchronized
    fun save(data: PersistedLauncherData) {
        runCatching {
            val parent = layoutFile.parentFile?.apply { if (!exists()) mkdirs() }
            val encoded = json.encodeToString(data)
            val tmpFile = if (parent != null) {
                File.createTempFile("launcher_layout_", ".tmp", parent)
            } else {
                File("${layoutFile.path}.tmp")
            }
            tmpFile.writeText(encoded)
            if (!tmpFile.renameTo(layoutFile)) {
                layoutFile.writeText(encoded)
                tmpFile.delete()
            }
        }
    }

    fun exportJson(data: PersistedLauncherData): String = json.encodeToString(data)

    fun importJson(raw: String): Result<PersistedLauncherData> = runCatching {
        val normalizedRaw = stripRemovedWidgetTypes(raw)
        sanitizeAndMigrate(json.decodeFromString<PersistedLauncherData>(normalizedRaw))
    }

    private fun stripRemovedWidgetTypes(raw: String): String {
        val root = json.parseToJsonElement(raw).jsonObject
        val widgetsEl = root["widgets"] as? JsonArray ?: return raw
        val supported = WidgetType.entries.map { it.name }.toSet()
        val migratedWidgets = JsonArray(
            widgetsEl.mapNotNull { el ->
                val obj = (el as? JsonObject) ?: return@mapNotNull null
                val rawType = obj["type"]?.jsonPrimitive?.content.orEmpty()
                val mappedType = when (rawType) {
                    "MONTH_PROGRESS" -> WidgetType.HABIT_TRACKER.name
                    "JSON_CARD" -> return@mapNotNull null
                    else -> if (rawType in supported) rawType else return@mapNotNull null
                }
                JsonObject(obj + ("type" to JsonPrimitive(mappedType)))
            }
        )
        return JsonObject(root + ("widgets" to migratedWidgets)).toString()
    }

    private fun sanitizeAndMigrate(data: PersistedLauncherData): PersistedLauncherData {
        val safeGrid = data.grid.copy(
            columns = data.grid.columns.coerceIn(2, 8),
            rows = data.grid.rows.coerceIn(2, 10),
            pageCount = data.grid.pageCount.coerceIn(1, 6),
            pageHeaderTitle = data.grid.pageHeaderTitle.ifBlank { "Desktop" }
        )
        val seenIds = mutableSetOf<String>()
        val dedupedWidgets = data.widgets.mapIndexed { idx, w ->
            val safeId = if (w.id.isNotBlank() && seenIds.add(w.id)) w.id else "w_${idx}_${System.nanoTime()}"
            if (safeId == w.id) w else w.copy(id = safeId)
        }
        val normalizedWidgets = GridSolver.normalizeAllWidgets(
            widgets = dedupedWidgets,
            gridCols = safeGrid.columns,
            gridRows = safeGrid.rows,
            pageCount = safeGrid.pageCount
        )
        return data.copy(
            schemaVersion = maxOf(data.schemaVersion, 3),
            grid = safeGrid,
            widgets = normalizedWidgets
        )
    }

    @Synchronized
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
                        )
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
                    )
                )
            )
        }
    }
}

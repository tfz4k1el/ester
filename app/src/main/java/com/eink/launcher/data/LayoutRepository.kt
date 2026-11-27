package com.eink.launcher.data

import android.content.Context
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.PersistedLauncherData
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
            json.decodeFromString<PersistedLauncherData>(layoutFile.readText())
        }.getOrElse {
            defaultData()
        }
    }

    fun save(data: PersistedLauncherData) {
        runCatching {
            layoutFile.writeText(json.encodeToString(data))
        }
    }

    fun exportJson(data: PersistedLauncherData): String = json.encodeToString(data)

    fun importJson(raw: String): Result<PersistedLauncherData> = runCatching {
        json.decodeFromString<PersistedLauncherData>(raw)
    }

    fun resetToDefault(): PersistedLauncherData {
        val defaults = defaultData()
        save(defaults)
        return defaults
    }

    companion object {
        fun defaultData(): PersistedLauncherData {
            return PersistedLauncherData(
                schemaVersion = 1,
                grid = GridConfig(
                    columns = 4,
                    rows = 5,
                    pageCount = 2,
                    showCustomStatusBar = true,
                    fullRefreshFlash = false,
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
                        id = "default_reading",
                        page = 0,
                        col = 0,
                        row = 2,
                        colSpan = 4,
                        rowSpan = 1,
                        type = WidgetType.PROGRESS_CARD,
                        title = "Reading Progress",
                        dataSourceType = DataSourceType.INLINE_JSON,
                        inlineJson = WidgetJsonTemplates.BOOK_PROGRESS_SAMPLE
                    ),
                    WidgetItem(
                        id = "default_month_progress",
                        page = 0,
                        col = 0,
                        row = 3,
                        colSpan = 2,
                        rowSpan = 2,
                        type = WidgetType.MONTH_PROGRESS,
                        title = "Month Progress"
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

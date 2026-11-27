package com.eink.launcher.model

import kotlinx.serialization.Serializable

@Serializable
enum class WidgetType(val displayName: String, val defaultColSpan: Int, val defaultRowSpan: Int) {
    CALENDAR("Calendar", 2, 2),
    CLOCK("Digital Clock", 2, 2),
    PROGRESS_CARD("Progress / Book Card", 4, 1),
    MONTH_PROGRESS("Month / Matrix Progress", 2, 2),
    MOON_PHASE("Moon Phase", 2, 2),
    JSON_CARD("Custom JSON Widget", 2, 2),
    APP_SHORTCUT("App Shortcut", 1, 1),
    ANDROID_WIDGET("Android App Widget", 2, 2)
}

@Serializable
enum class DataSourceType(val label: String) {
    NONE("Built-in (No External Data)"),
    INLINE_JSON("Inline JSON"),
    LOCAL_FILE("Local JSON File"),
    HTTP_URL("HTTP JSON URL"),
    BROADCAST_PUSH("External Broadcast Push")
}

@Serializable
data class GridConfig(
    val columns: Int = 4,
    val rows: Int = 5,
    val pageCount: Int = 2,
    val showCustomStatusBar: Boolean = true,
    val fullRefreshFlash: Boolean = false,
    val pageHeaderTitle: String = "Desktop"
)

@Serializable
data class WidgetItem(
    val id: String,
    val page: Int = 0,
    val col: Int = 0,
    val row: Int = 0,
    val colSpan: Int = 2,
    val rowSpan: Int = 2,
    val type: WidgetType,
    val title: String = "",
    val appWidgetId: Int = -1,
    val androidProviderComponent: String = "",
    val shortcutPackage: String = "",
    val dataSourceType: DataSourceType = DataSourceType.NONE,
    val dataSourceLocation: String = "",
    val inlineJson: String = "",
    val refreshMinutes: Int = 30
)

@Serializable
data class PersistedLauncherData(
    val schemaVersion: Int = 1,
    val grid: GridConfig = GridConfig(),
    val widgets: List<WidgetItem> = emptyList(),
    val hiddenPackages: Set<String> = emptySet()
)

@Serializable
data class JsonWidgetPayload(
    val version: Int = 1,
    val title: String? = null,
    val subtitle: String? = null,
    val author: String? = null,
    val status: String? = null,
    val progress: Float? = null,
    val coverText: String? = null,
    val coverBase64: String? = null,
    val total: Int? = null,
    val completed: Int? = null,
    val label: String? = null,
    val phaseName: String? = null,
    val phaseFraction: Float? = null,
    val moonrise: String? = null,
    val moonset: String? = null,
    val dateLabel: String? = null,
    val blocks: List<JsonBlock> = emptyList(),
    val tapAction: JsonTapAction? = null
)

@Serializable
data class JsonBlock(
    val type: String = "text",
    val text: String? = null,
    val left: String? = null,
    val right: String? = null,
    val label: String? = null,
    val value: String? = null,
    val detail: String? = null,
    val caption: String? = null,
    val progress: Float? = null,
    val total: Int? = null,
    val filled: Int? = null,
    val cols: Int? = null,
    val size: String? = null,
    val bold: Boolean = false,
    val items: List<String> = emptyList(),
    val rowItems: List<JsonKeyValue> = emptyList()
)

@Serializable
data class JsonKeyValue(
    val label: String = "",
    val value: String = ""
)

@Serializable
data class JsonTapAction(
    val type: String = "none",
    val packageName: String? = null,
    val url: String? = null,
    val action: String? = null
)

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String
)

data class DeviceStatus(
    val timeText: String = "12:00 PM",
    val clock24Text: String = "12:00",
    val dateShortText: String = "01-01 Mon",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val wifiConnected: Boolean = false,
    val wifiName: String = ""
)

data class WidgetDataState(
    val payload: JsonWidgetPayload? = null,
    val rawJson: String = "",
    val error: String? = null,
    val lastUpdatedEpochMs: Long = 0L
)

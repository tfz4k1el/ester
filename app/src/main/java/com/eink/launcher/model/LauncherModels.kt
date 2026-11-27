package com.eink.launcher.model

import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
enum class WidgetType(val displayName: String, val defaultColSpan: Int, val defaultRowSpan: Int) {
    CALENDAR("Calendar", 2, 2),
    CLOCK("Digital Clock", 2, 2),
    WEATHER("Weather", 2, 2),
    PHOTO("Photo", 2, 2),
    HABIT_TRACKER("Habit Tracker", 2, 2),
    QUICK_TILE("Quick Tile", 1, 1),
    READING_STREAK("Reading Analytics", 4, 1),
    STREAK("Streaks", 4, 3),
    CURRENTLY_READING("Currently Reading", 4, 1),
    MONTH_PROGRESS("Month / Matrix Progress", 2, 2),
    MOON_PHASE("Moon Phase", 2, 2),
    JSON_CARD("Custom JSON Widget", 2, 2),
    APP_SHORTCUT("App Shortcut", 1, 1),
    ANDROID_WIDGET("Android App Widget", 2, 2)
}

@Serializable
enum class AppDrawerViewMode {
    LIST,
    GRID
}

@Serializable
enum class PageIndicatorStyle {
    NUMBERS,
    DOTS
}

@Serializable
enum class QuickTileType(val defaultLabel: String) {
    WIFI("Wi-Fi"),
    BLUETOOTH("Bluetooth"),
    BRIGHTNESS("Brightness"),
    AIRPLANE_MODE("Airplane"),
    DO_NOT_DISTURB("DND"),
    VOLUME("Volume"),
    AUTO_ROTATE("Rotate"),
    BATTERY_SAVER("Battery"),
    SETTINGS("Settings")
}

@Serializable
data class QuickTileConfig(
    val tileType: QuickTileType = QuickTileType.WIFI
)

data class QuickTileStatus(
    val active: Boolean = false,
    val stateText: String = ""
)

@Serializable
enum class WeatherCondition {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    RAIN,
    SNOW,
    STORM
}

@Serializable
enum class WeatherUnit(val symbol: String) {
    CELSIUS("°C"),
    FAHRENHEIT("°F")
}

@Serializable
data class WeatherConfig(
    val locationName: String = "London",
    val latitude: Double = 51.5072,
    val longitude: Double = -0.1276,
    val unit: WeatherUnit = WeatherUnit.CELSIUS
)

@Serializable
data class WeatherData(
    val locationName: String = "London",
    val tempC: Double = 19.0,
    val highC: Double = 22.0,
    val lowC: Double = 13.0,
    val humidityPercent: Int = 55,
    val windKmh: Double = 10.0,
    val condition: WeatherCondition = WeatherCondition.PARTLY_CLOUDY,
    val conditionLabel: String = "Partly Cloudy",
    val updatedAtLabel: String = "",
    val error: String? = null
)

@Serializable
data class PhotoConfig(
    val imagePaths: List<String> = emptyList(),
    val currentIndex: Int = 0,
    val fillCrop: Boolean = true,
    val grayscale: Boolean = true
)

@Serializable
enum class HabitStatus {
    NONE,
    DONE,
    SKIPPED,
    MISSED
}

@Serializable
data class HabitConfig(
    val habitName: String = "Daily Habit",
    val targetDays: Int = 28,
    val logs: Map<String, HabitStatus> = emptyMap()
) {
    fun statusFor(date: LocalDate): HabitStatus = logs[date.toString()] ?: HabitStatus.NONE

    fun withStatus(date: LocalDate, status: HabitStatus): HabitConfig {
        val next = logs.toMutableMap()
        if (status == HabitStatus.NONE) next.remove(date.toString()) else next[date.toString()] = status
        return copy(logs = next)
    }

    fun calculateStreak(today: LocalDate): Int {
        var streak = 0
        var cursor = today
        for (i in 0 until 365) {
            val st = statusFor(cursor)
            if (st == HabitStatus.DONE) {
                streak++
            } else if (st == HabitStatus.SKIPPED) {
                // skipped days preserve streak
            } else if (i == 0 && st == HabitStatus.NONE) {
                // today not logged yet doesn't break yesterday's streak
            } else {
                break
            }
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun doneCountInWindow(today: LocalDate): Int {
        val total = targetDays.coerceIn(7, 35)
        return (0 until total).count { i ->
            statusFor(today.minusDays(i.toLong())) == HabitStatus.DONE
        }
    }
}

@Serializable
data class StreakEntry(
    val id: String = "s_1",
    val title: String = "Workout",
    val currentDays: Int = 0,
    val targetDays: Int = 30,
    val startDate: String = LocalDate.now().toString(),
    val endDate: String = LocalDate.now().plusDays(30).toString()
)

@Serializable
data class StreakConfig(
    val items: List<StreakEntry> = listOf(
        StreakEntry(
            id = "s_1",
            title = "Workout",
            currentDays = 12,
            targetDays = 30,
            startDate = LocalDate.now().minusDays(12).toString(),
            endDate = LocalDate.now().plusDays(18).toString()
        )
    )
) {
    fun withAdjustedDays(entryId: String, delta: Int): StreakConfig {
        return copy(
            items = items.map { entry ->
                if (entry.id == entryId) {
                    val safeTarget = entry.targetDays.coerceAtLeast(1)
                    entry.copy(currentDays = (entry.currentDays + delta).coerceIn(0, safeTarget))
                } else {
                    entry
                }
            }
        )
    }
}

@Serializable
data class CurrentlyReadingConfig(
    val bookTitle: String = "In a Grove",
    val author: String = "Ryunosuke Akutagawa",
    val timeLeftLabel: String = "15 min. to read",
    val progressPercent: Int = 20,
    val coverImagePath: String = "",
    val grayscaleCover: Boolean = true
)

@Serializable
data class ReadingStreakConfig(
    val dailyGoal: Int = 30,
    val goalUnit: String = "min",
    val currentBookTitle: String = "",
    val readerPackage: String = "",
    val readerLabel: String = "",
    val dailyLogs: Map<String, Int> = emptyMap()
) {
    fun todayAmount(today: LocalDate): Int = dailyLogs[today.toString()] ?: 0

    fun withAddedReading(delta: Int, today: LocalDate = LocalDate.now()): ReadingStreakConfig {
        val key = today.toString()
        val nextVal = ((dailyLogs[key] ?: 0) + delta).coerceAtLeast(0)
        val next = dailyLogs.toMutableMap()
        next[key] = nextVal
        return copy(dailyLogs = next)
    }

    fun calculateStreak(today: LocalDate): Int {
        var streak = 0
        var cursor = today
        for (i in 0 until 365) {
            val amt = dailyLogs[cursor.toString()] ?: 0
            if (amt > 0) {
                streak++
            } else if (i == 0) {
                // today hasn't started yet
            } else {
                break
            }
            cursor = cursor.minusDays(1)
        }
        return streak
    }
}

@Serializable
enum class WallpaperScaleMode {
    CROP,
    FIT
}

@Serializable
data class WallpaperConfig(
    val imagePath: String = "",
    val scaleMode: WallpaperScaleMode = WallpaperScaleMode.CROP,
    val grayscale: Boolean = true,
    val dimAlpha: Float = 0.25f
)

@Serializable
data class CustomFontEntry(
    val name: String,
    val path: String
)

@Serializable
data class LauncherThemeSettings(
    val textScale: Float = 1.0f,
    val iconSizeDp: Int = 44,
    val iconPackPackage: String = "",
    val monochromeBlackIcons: Boolean = true,
    val showAppLabels: Boolean = true,
    val customFontPath: String = "",
    val customFontName: String = "System Default",
    val customFonts: List<CustomFontEntry> = emptyList(),
    val cornerRadiusDp: Int = 3,
    val animationsEnabled: Boolean = false,
    val transparentWidgetBackground: Boolean = false
)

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
    val fullRefreshFlash: Boolean = true,
    val pageHeaderTitle: String = "Desktop",
    val pageIndicatorStyle: PageIndicatorStyle = PageIndicatorStyle.NUMBERS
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
    val refreshMinutes: Int = 30,
    val weatherConfig: WeatherConfig? = null,
    val photoConfig: PhotoConfig? = null,
    val habitConfig: HabitConfig? = null,
    val quickTileConfig: QuickTileConfig? = null,
    val readingStreakConfig: ReadingStreakConfig? = null,
    val streakConfig: StreakConfig? = null,
    val currentlyReadingConfig: CurrentlyReadingConfig? = null,
    val transparentBackground: Boolean? = null
)

@Serializable
data class PersistedLauncherData(
    val schemaVersion: Int = 3,
    val grid: GridConfig = GridConfig(),
    val themeSettings: LauncherThemeSettings = LauncherThemeSettings(),
    val wallpaper: WallpaperConfig = WallpaperConfig(),
    val drawerViewMode: AppDrawerViewMode = AppDrawerViewMode.LIST,
    val widgets: List<WidgetItem> = emptyList(),
    val hiddenPackages: Set<String> = emptySet()
)

@Serializable
data class JsonStreakItem(
    val title: String = "",
    val currentDays: Int = 0,
    val targetDays: Int = 30,
    val startDate: String = "",
    val endDate: String = ""
)

@Serializable
data class JsonWidgetPayload(
    val version: Int = 1,
    val title: String? = null,
    val subtitle: String? = null,
    val author: String? = null,
    val timeLeft: String? = null,
    val coverPath: String? = null,
    val status: String? = null,
    val progress: Float? = null,
    val total: Int? = null,
    val completed: Int? = null,
    val label: String? = null,
    val streak: Int? = null,
    val todayAmount: Int? = null,
    val dailyGoal: Int? = null,
    val goalUnit: String? = null,
    val weeklyMinutes: List<Int> = emptyList(),
    val streakItems: List<JsonStreakItem> = emptyList(),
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

data class IconPackInfo(
    val id: String,
    val label: String
)

data class DeviceStatus(
    val timeText: String = "12:00 PM",
    val clock24Text: String = "12:00",
    val dateShortText: String = "01-01 Mon",
    val todayIso: String = LocalDate.now().toString(),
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

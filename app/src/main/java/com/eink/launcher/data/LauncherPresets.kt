package com.eink.launcher.data

import com.eink.launcher.model.AppDrawerViewMode
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.LauncherThemeSettings
import com.eink.launcher.model.PageIndicatorStyle
import com.eink.launcher.model.PersistedLauncherData
import com.eink.launcher.model.PhotoConfig
import com.eink.launcher.model.QuickTileConfig
import com.eink.launcher.model.QuickTileType
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.StreakEntry
import com.eink.launcher.model.WallpaperConfig
import com.eink.launcher.model.WallpaperScaleMode
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import java.time.LocalDate

data class LauncherPreset(
    val id: String,
    val name: String,
    val description: String,
    val buildLayout: (today: LocalDate) -> PersistedLauncherData
)

object LauncherPresets {
    val all: List<LauncherPreset> = listOf(
        LauncherPreset(
            id = "hafiz_reader",
            name = "Hafiz Reader",
            description = "4x5 2-page bento grid with Reading Analytics, Currently Reading, Habit, Streak, Quick Tile, Shortcut, and Photo frames (fresh defaults, no media or book data).",
            buildLayout = { today -> buildHafizReaderLayout(today) }
        ),
        LauncherPreset(
            id = "classic_default",
            name = "Classic Default",
            description = "4x5 starter layout with Calendar, Clock, Reading Analytics, Habit Tracker, and Moon Phase widgets.",
            buildLayout = { LayoutRepository.defaultData() }
        )
    )

    private fun buildHafizReaderLayout(today: LocalDate): PersistedLauncherData {
        return PersistedLauncherData(
            grid = GridConfig(
                columns = 4,
                rows = 5,
                pageCount = 2,
                showCustomStatusBar = true,
                fullRefreshFlash = true,
                pageHeaderTitle = "ハフィズのリーダー",
                pageIndicatorStyle = PageIndicatorStyle.DOTS
            ),
            themeSettings = LauncherThemeSettings(
                textScale = 1.0f,
                iconSizeDp = 44,
                globalGrayscale = true,
                showAppLabels = false,
                customFontPath = "",
                customFontName = "System Default",
                customFonts = emptyList(),
                cornerRadiusDp = 3,
                animationsEnabled = false,
                transparentWidgetBackground = false
            ),
            wallpaper = WallpaperConfig(
                imagePath = "",
                scaleMode = WallpaperScaleMode.CROP,
                grayscale = true,
                dimAlpha = 0.2f
            ),
            drawerViewMode = AppDrawerViewMode.GRID,
            widgets = listOf(
                WidgetItem(
                    id = "w_e113c386",
                    page = 0,
                    col = 0,
                    row = 0,
                    colSpan = 2,
                    rowSpan = 2,
                    type = WidgetType.PHOTO,
                    title = WidgetType.PHOTO.displayName,
                    photoConfig = PhotoConfig(
                        imagePaths = emptyList(),
                        currentIndex = 0,
                        fillCrop = true,
                        grayscale = true
                    )
                ),
                WidgetItem(
                    id = "w_3196e538",
                    page = 0,
                    col = 2,
                    row = 0,
                    colSpan = 2,
                    rowSpan = 1,
                    type = WidgetType.STREAK,
                    title = "Clen Diet",
                    streakConfig = StreakConfig(
                        items = listOf(
                            StreakEntry(
                                id = "s_bd19f2",
                                title = "Clen Diet",
                                currentDays = 0,
                                targetDays = 30,
                                startDate = today.toString(),
                                endDate = today.plusDays(30).toString()
                            )
                        )
                    )
                ),
                WidgetItem(
                    id = "app_7307a935",
                    page = 0,
                    col = 2,
                    row = 1,
                    colSpan = 1,
                    rowSpan = 1,
                    type = WidgetType.APP_SHORTCUT,
                    title = "LocalSend",
                    shortcutPackage = "org.localsend.localsend_app"
                ),
                WidgetItem(
                    id = "w_e8095552",
                    page = 0,
                    col = 3,
                    row = 1,
                    colSpan = 1,
                    rowSpan = 1,
                    type = WidgetType.QUICK_TILE,
                    title = "wifi",
                    quickTileConfig = QuickTileConfig(tileType = QuickTileType.WIFI)
                ),
                WidgetItem(
                    id = "default_reading_analytics",
                    page = 0,
                    col = 0,
                    row = 2,
                    colSpan = 4,
                    rowSpan = 1,
                    type = WidgetType.READING_STREAK,
                    title = WidgetType.READING_STREAK.displayName,
                    readingStreakConfig = ReadingStreakConfig(
                        dailyGoal = 45,
                        goalUnit = "min"
                    )
                ),
                WidgetItem(
                    id = "w_52d74803",
                    page = 0,
                    col = 0,
                    row = 3,
                    colSpan = 2,
                    rowSpan = 1,
                    type = WidgetType.CURRENTLY_READING,
                    title = WidgetType.CURRENTLY_READING.displayName,
                    currentlyReadingConfig = CurrentlyReadingConfig()
                ),
                WidgetItem(
                    id = "w_96b5c695",
                    page = 0,
                    col = 0,
                    row = 4,
                    colSpan = 2,
                    rowSpan = 1,
                    type = WidgetType.PHOTO,
                    title = WidgetType.PHOTO.displayName,
                    photoConfig = PhotoConfig(
                        imagePaths = emptyList(),
                        currentIndex = 0,
                        fillCrop = true,
                        grayscale = false
                    )
                ),
                WidgetItem(
                    id = "w_21187740",
                    page = 0,
                    col = 2,
                    row = 3,
                    colSpan = 2,
                    rowSpan = 2,
                    type = WidgetType.HABIT_TRACKER,
                    title = "Study",
                    habitConfig = HabitConfig(
                        habitName = "Study",
                        targetDays = 35
                    )
                ),
                WidgetItem(
                    id = "w_a0127628",
                    page = 1,
                    col = 0,
                    row = 0,
                    colSpan = 4,
                    rowSpan = 5,
                    type = WidgetType.PHOTO,
                    title = WidgetType.PHOTO.displayName,
                    photoConfig = PhotoConfig(
                        imagePaths = emptyList(),
                        currentIndex = 0,
                        fillCrop = true,
                        grayscale = true
                    )
                )
            ),
            hiddenPackages = emptySet()
        )
    }
}

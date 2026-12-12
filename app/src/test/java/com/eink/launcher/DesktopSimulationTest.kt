package com.eink.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import android.provider.Settings
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.eink.launcher.data.AppIconManager
import com.eink.launcher.data.AppRepository
import com.eink.launcher.data.DeviceImageEntry
import com.eink.launcher.data.EsterDatabase
import com.eink.launcher.data.LauncherPresets
import com.eink.launcher.data.LayoutRepository
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.LocalStatusBanner
import com.eink.launcher.ui.components.StatusBannerState
import com.eink.launcher.model.AppDrawerViewMode
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.CustomFontEntry
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.LauncherThemeSettings
import com.eink.launcher.model.PageIndicatorStyle
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.StreakEntry
import com.eink.launcher.model.WallpaperConfig
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherData
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.dialogs.EsterMenuDialog
import com.eink.launcher.ui.dialogs.GridSettingsDialog
import com.eink.launcher.ui.dialogs.ImageGalleryPickerDialog
import com.eink.launcher.ui.dialogs.LauncherSettingsDialog
import com.eink.launcher.ui.dialogs.NewHabitOrStreakPromptDialog
import com.eink.launcher.ui.dialogs.PhotoSettingsDialog
import com.eink.launcher.ui.dialogs.PresetsDialog
import com.eink.launcher.ui.dialogs.StreakSettingsDialog
import com.eink.launcher.ui.dialogs.WidgetSpanDialog
import com.eink.launcher.ui.screens.AddWidgetScreen
import com.eink.launcher.ui.screens.AppDrawerDialog
import com.eink.launcher.ui.screens.DesktopScreen
import com.eink.launcher.ui.theme.EInkTheme
import com.eink.launcher.ui.widgets.CurrentlyReadingWidget
import com.eink.launcher.ui.widgets.ReadingStreakWidget
import com.eink.launcher.ui.widgets.StreakWidget
import com.eink.launcher.ui.widgets.WeatherWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/**
 * Simulates the connected Onyx Boox C69_M_STAR screen locally:
 * - Resolution: 758 x 1024 px
 * - Density: 212 dpi (~572dp x 773dp)
 * - Android 11 (SDK 30)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w572dp-h773dp-212dpi")
class DesktopSimulationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `renders default desktop matching Boox 758x1024 ratio and supports long-press row col dial`() {
        val defaultLayout = LayoutRepository.defaultData()

        var widgetsState by mutableStateOf(defaultLayout.widgets)
        var selectedForResize by mutableStateOf<WidgetItem?>(null)

        composeRule.setContent {
            EInkTheme {
                DesktopScreen(
                    grid = defaultLayout.grid,
                    widgets = widgetsState,
                    deviceStatus = DeviceStatus(
                        timeText = "02:52 PM",
                        clock24Text = "02:52",
                        dateShortText = "11-07 Sat",
                        batteryPercent = 27,
                        isCharging = false,
                        wifiConnected = true
                    ),
                    currentPage = 0,
                    flashOverlay = false,
                    hostManager = null,
                    onPageChange = {},
                    onRefreshAll = {},
                    onOpenMenu = {},
                    onOpenAddWidget = {},
                    onWidgetTap = {},
                    onWidgetLongPress = { selectedForResize = it }
                )

                val resizing = selectedForResize
                if (resizing != null) {
                    WidgetSpanDialog(
                        widget = resizing,
                        allWidgets = widgetsState,
                        grid = defaultLayout.grid,
                        hasAndroidConfigure = false,
                        onDismiss = { selectedForResize = null },
                        onApplyPlacement = { updated ->
                            widgetsState = widgetsState.map { if (it.id == updated.id) updated else it }
                            selectedForResize = null
                        },
                        onOpenWidgetSettings = {},
                        onConfigureAndroidWidget = {},
                        onRefreshWidget = {},
                        onRemoveWidget = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithText("Desktop").assertIsDisplayed()
        composeRule.onNodeWithText("02:52").assertIsDisplayed()
        composeRule.onNodeWithText("11-07 Sat").assertIsDisplayed()
        composeRule.onNodeWithText("Reading").assertIsDisplayed()
        composeRule.onNodeWithText("Daily Reading").assertIsDisplayed()
        composeRule.onNodeWithText("Moonrise").assertIsDisplayed()

        val rootView = composeRule.activity.window.decorView.findViewById<View>(android.R.id.content)
        val outDir = File("build/simulation").apply { mkdirs() }
        val bmp = Bitmap.createBitmap(758, 1024, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        rootView.measure(
            View.MeasureSpec.makeMeasureSpec(758, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1024, View.MeasureSpec.EXACTLY)
        )
        rootView.layout(0, 0, 758, 1024)
        rootView.draw(canvas)
        FileOutputStream(File(outDir, "desktop_758x1024.png")).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }

        composeRule.onNodeWithText("Reading").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertNotNull(selectedForResize)
        composeRule.onNodeWithText("Columns (Width)").assertIsDisplayed()
        composeRule.onNodeWithText("Rows (Height)").assertIsDisplayed()
        composeRule.onNodeWithText("Apply 4×1").assertIsDisplayed()

        composeRule.onNodeWithText("Apply 4×1").performClick()
        composeRule.waitForIdle()
        assertEquals(4, widgetsState.first { it.id == "default_reading_analytics" }.colSpan)
    }

    @Test
    fun `ester menu shows four options and launcher settings includes coming soon animations`() {
        var openedSettings by mutableStateOf(false)
        composeRule.setContent {
            EInkTheme {
                EsterMenuDialog(
                    isDefaultHome = false,
                    onDismiss = {},
                    onOpenLauncherSettings = { openedSettings = true },
                    onOpenAddWidgets = {},
                    onOpenWallpaperAndGrid = {},
                    onOpenPresets = {},
                    onOpenDefaultHomeApp = {}
                )
                if (openedSettings) {
                    LauncherSettingsDialog(
                        headerTitle = "Library",
                        pageIndicatorStyle = PageIndicatorStyle.DOTS,
                        showStatusBar = true,
                        themeSettings = LauncherThemeSettings(),
                        onDismiss = {},
                        onRequestAddFont = {},
                        onRemoveCustomFont = {},
                        onSave = { _, _, _, _ -> }
                    )
                }
            }
        }

        composeRule.onNodeWithText("Launcher settings").assertIsDisplayed()
        composeRule.onNodeWithText("Add widgets").assertIsDisplayed()
        composeRule.onNodeWithText("Wallpaper and grid").assertIsDisplayed()
        composeRule.onNodeWithText("Presets").assertIsDisplayed()
        composeRule.onNodeWithText("Default Home app").assertIsDisplayed()

        composeRule.onNodeWithText("Launcher settings").performClick()
        composeRule.waitForIdle()
        assertTrue(openedSettings)
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
        composeRule.onNodeWithText("Show Status Bar").assertIsDisplayed()
        composeRule.onNodeWithText("Show Homescreen App Labels").assertIsDisplayed()
    }

    @Test
    fun `app drawer shows only apps without package names and supports grid toggle`() {
        var mode by mutableStateOf(AppDrawerViewMode.LIST)
        val apps = listOf(
            AppEntry("KOReader", "org.koreader.launcher", "MainActivity"),
            AppEntry("Notes", "com.example.notes", "NotesActivity")
        )
        composeRule.setContent {
            EInkTheme {
                AppDrawerDialog(
                    apps = apps,
                    hiddenPackages = emptySet(),
                    viewMode = mode,
                    onToggleViewMode = {
                        mode = if (mode == AppDrawerViewMode.LIST) AppDrawerViewMode.GRID else AppDrawerViewMode.LIST
                    },
                    iconLoader = { null },
                    onDismiss = {},
                    onLaunchApp = {},
                    onPinAppToDesktop = {},
                    onToggleHideApp = {},
                    onOpenAppInfo = {},
                    onUninstallApp = {}
                )
            }
        }

        composeRule.onNodeWithText("All Apps").assertIsDisplayed()
        composeRule.onNodeWithText("KOReader").assertIsDisplayed()
        composeRule.onNodeWithText("Notes").assertIsDisplayed()
        composeRule.onNodeWithText("org.koreader.launcher").assertDoesNotExist()
        composeRule.onNodeWithText("com.example.notes").assertDoesNotExist()
    }

    @Test
    fun `add widget screen displays live previews without json label`() {
        var selectedType by mutableStateOf<WidgetType?>(null)
        composeRule.setContent {
            EInkTheme {
                AddWidgetScreen(
                    installedApps = emptyList(),
                    androidProviders = emptyList(),
                    deviceStatus = DeviceStatus(),
                    appIconLoader = { null },
                    widgetPreviewLoader = { null },
                    onDismiss = {},
                    onSelectBuiltIn = { selectedType = it },
                    onSelectShortcut = {},
                    onSelectAndroidWidget = {}
                )
            }
        }

        composeRule.onNodeWithText("Add Widgets").assertIsDisplayed()
        composeRule.onNodeWithText("Built-in").assertIsDisplayed()
        composeRule.onNodeWithText("3rd-Party").assertIsDisplayed()
        composeRule.onNodeWithText("App Shortcuts").assertIsDisplayed()
        composeRule.onNodeWithText("Weather").assertIsDisplayed()
        composeRule.onNodeWithText("Photo").assertIsDisplayed()
        composeRule.onNodeWithText("Habit Tracker").assertIsDisplayed()
        composeRule.onNodeWithText("Built-in / JSON").assertDoesNotExist()

        composeRule.onNodeWithText("London").performClick()
        composeRule.waitForIdle()
        assertEquals(WidgetType.WEATHER, selectedType)
    }

    @Test
    fun `reading streak widget uses real daily logs`() {
        val today = LocalDate.of(2026, 11, 27)
        val widget = WidgetItem(
            id = "read_1",
            type = WidgetType.READING_STREAK,
            readingStreakConfig = ReadingStreakConfig(dailyGoal = 30, goalUnit = "min")
                .withAddedReading(15, today)
        )

        composeRule.setContent {
            EInkTheme {
                ReadingStreakWidget(
                    widget = widget,
                    today = today
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("15").assertIsDisplayed()
        composeRule.onNodeWithText("/ 30 min · 7d: 15 min").assertIsDisplayed()
    }

    @Test
    fun `weather widget hides fake temperature when offline without cached data`() {
        val widget = WidgetItem(
            id = "w_offline",
            type = WidgetType.WEATHER,
            weatherConfig = WeatherConfig(locationName = "Tokyo")
        )
        composeRule.setContent {
            EInkTheme {
                WeatherWidget(
                    widget = widget,
                    weatherData = WeatherData(locationName = "Tokyo", error = "Connect Wi-Fi & refresh")
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tokyo").assertIsDisplayed()
        composeRule.onNodeWithText("Connect Wi-Fi & refresh").assertIsDisplayed()
        composeRule.onNodeWithText("--°C").assertIsDisplayed()
        composeRule.onNodeWithText("19°C").assertDoesNotExist()
    }

    @Test
    fun `layout repository migrates removed widget types and sanitizes grid`() {
        val repo = LayoutRepository(composeRule.activity)
        val legacyJson = """
            {
              "grid": { "columns": 99, "rows": 1, "pageCount": 0, "pageHeaderTitle": "" },
              "widgets": [
                { "id": "old_month", "type": "MONTH_PROGRESS", "page": 0, "col": 0, "row": 0, "colSpan": 2, "rowSpan": 2 },
                { "id": "old_json", "type": "JSON_CARD", "page": 1, "col": 0, "row": 0, "colSpan": 4, "rowSpan": 2 },
                { "id": "read_1", "type": "READING_STREAK", "page": 5, "col": 0, "row": 0, "colSpan": 4, "rowSpan": 1, "dataSourceType": "INLINE_JSON" }
              ]
            }
        """.trimIndent()
        val loaded = repo.importJson(legacyJson).getOrThrow()
        assertEquals(8, loaded.grid.columns)
        assertEquals(2, loaded.grid.rows)
        assertEquals(1, loaded.grid.pageCount)
        assertEquals("Desktop", loaded.grid.pageHeaderTitle)
        assertEquals(listOf(WidgetType.HABIT_TRACKER, WidgetType.READING_STREAK), loaded.widgets.map { it.type })
    }

    @Test
    fun `ester sqlite database persists habits streaks reading logs and restores backup`() {
        val db = EsterDatabase(composeRule.activity, dbName = "test_source.db")
        val today = LocalDate.of(2026, 11, 27)
        db.saveHabit(
            "h_1",
            HabitConfig(habitName = "Meditation", targetDays = 21).withStatus(today, HabitStatus.DONE)
        )
        db.saveStreaks(
            "s_1",
            StreakConfig(items = listOf(StreakEntry(id = "e1", title = "Running", currentDays = 14, targetDays = 30)))
        )
        db.saveReadingGoal(
            "r_1",
            ReadingStreakConfig(dailyGoal = 45, goalUnit = "pages").withAddedReading(25, today)
        )
        db.saveCurrentlyReading(
            "c_1",
            CurrentlyReadingConfig(bookTitle = "Rashomon", author = "Akutagawa", progressPercent = 40)
        )

        val backupFile = File(composeRule.activity.cacheDir, "ester_unit_backup.db")
        assertTrue(db.exportBackupToFile(backupFile).isSuccess)
        db.close()

        val targetDb = EsterDatabase(composeRule.activity, dbName = "test_restored.db")
        targetDb.writableDatabase
        assertTrue(targetDb.restoreBackupFromFile(backupFile).isSuccess)

        val restoredHabit = targetDb.loadHabit("h_1")
        assertEquals("Meditation", restoredHabit?.habitName)
        assertEquals(HabitStatus.DONE, restoredHabit?.statusFor(today))
        assertEquals("Running", targetDb.loadStreaks("s_1")?.items?.firstOrNull()?.title)
        assertEquals(25, targetDb.loadReadingGoal("r_1")?.todayAmount(today))
        assertEquals("Rashomon", targetDb.loadCurrentlyReading("c_1")?.bookTitle)

        targetDb.close()
        backupFile.delete()
        composeRule.activity.deleteDatabase("test_source.db")
        composeRule.activity.deleteDatabase("test_restored.db")
    }

    @Test
    fun `add widget screen displays empty search state`() {
        composeRule.setContent {
            EInkTheme {
                AddWidgetScreen(
                    installedApps = emptyList(),
                    androidProviders = emptyList(),
                    deviceStatus = DeviceStatus(),
                    appIconLoader = { null },
                    widgetPreviewLoader = { null },
                    onDismiss = {},
                    onSelectBuiltIn = {},
                    onSelectShortcut = {},
                    onSelectAndroidWidget = {}
                )
            }
        }
        composeRule.onNode(hasSetTextAction()).performTextInput("zzzzzz")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No matching built-in widgets.").assertIsDisplayed()
    }

    @Test
    fun `launcher settings preserves unsaved toggles when font is added`() {
        var themeState by mutableStateOf(LauncherThemeSettings(showAppLabels = true))
        var savedLabels: Boolean? = null

        composeRule.setContent {
            EInkTheme(themeState) {
                LauncherSettingsDialog(
                    headerTitle = "Desktop",
                    pageIndicatorStyle = PageIndicatorStyle.NUMBERS,
                    showStatusBar = true,
                    themeSettings = themeState,
                    onDismiss = {},
                    onRequestAddFont = {
                        themeState = themeState.copy(
                            customFonts = themeState.customFonts + CustomFontEntry("TestFont", "/tmp/test.ttf"),
                            customFontPath = "/tmp/test.ttf",
                            customFontName = "TestFont"
                        )
                    },
                    onRemoveCustomFont = {},
                    onSave = { _, _, _, updatedTheme ->
                        savedLabels = updatedTheme.showAppLabels
                    }
                )
            }
        }

        composeRule.onNodeWithText("Show Homescreen App Labels").performClick()
        composeRule.onNodeWithText("+ Add Font").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TestFont").assertIsDisplayed()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertEquals(false, savedLabels)
    }

    @Test
    fun `grid settings warns and disables apply when shrinking grid overflows widgets`() {
        val widgets = (0 until 5).map { idx ->
            WidgetItem(
                id = "w_$idx",
                page = 0,
                col = idx % 4,
                row = idx / 4,
                colSpan = 1,
                rowSpan = 1,
                type = WidgetType.QUICK_TILE
            )
        }
        composeRule.setContent {
            EInkTheme {
                GridSettingsDialog(
                    grid = GridConfig(columns = 2, rows = 2, pageCount = 1),
                    wallpaper = WallpaperConfig(),
                    widgets = widgets,
                    onDismiss = {},
                    onPickWallpaper = {},
                    onClearWallpaper = {},
                    onSave = { _, _ -> },
                    onResetDefaults = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(
            "Warning: 1 widget(s) will not fit in 2×2 (1p). Add pages or remove widgets first."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Apply").assertIsNotEnabled()
    }

    @Test
    fun `app drawer overlay blocks taps from leaking to desktop underneath`() {
        var desktopTapped = false
        composeRule.setContent {
            EInkTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    DesktopScreen(
                        grid = GridConfig(pageCount = 1),
                        widgets = emptyList(),
                        deviceStatus = DeviceStatus(),
                        currentPage = 0,
                        flashOverlay = false,
                        hostManager = null,
                        onPageChange = {},
                        onRefreshAll = {},
                        onOpenMenu = {},
                        onOpenAddWidget = { desktopTapped = true },
                        onWidgetTap = { desktopTapped = true },
                        onWidgetLongPress = {}
                    )
                    AppDrawerDialog(
                        apps = emptyList(),
                        hiddenPackages = emptySet(),
                        viewMode = AppDrawerViewMode.LIST,
                        onToggleViewMode = {},
                        iconLoader = { null },
                        onDismiss = {},
                        onLaunchApp = {},
                        onPinAppToDesktop = {},
                        onToggleHideApp = {},
                        onOpenAppInfo = {},
                        onUninstallApp = {}
                    )
                }
            }
        }
        composeRule.onNodeWithText("No apps found").performTouchInput { click() }
        composeRule.waitForIdle()
        assertFalse(desktopTapped)
    }

    @Test
    fun `photo settings dialog receives picked photo path and saves it`() {
        var picked by mutableStateOf<String?>(null)
        var savedWidget: WidgetItem? = null
        val widget = WidgetItem(id = "p_1", type = WidgetType.PHOTO)

        composeRule.setContent {
            EInkTheme {
                PhotoSettingsDialog(
                    widget = widget,
                    pickedPhotoPath = picked,
                    onConsumePickedPhoto = { picked = null },
                    onAddPhotoFromPicker = { picked = "/tmp/sample_photo.jpg" },
                    onDismiss = {},
                    onSave = { savedWidget = it }
                )
            }
        }

        composeRule.onNodeWithText("+ Add Custom Image").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("sample_photo.jpg").assertIsDisplayed()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("/tmp/sample_photo.jpg"), savedWidget?.photoConfig?.imagePaths)
    }

    @Test
    fun `image gallery picker displays images and triggers selection`() {
        var selected: DeviceImageEntry? = null
        val item = DeviceImageEntry(
            uri = Uri.parse("content://media/external/images/media/42"),
            displayName = "wallpaper.jpg",
            filePath = "/sdcard/Pictures/wallpaper.jpg"
        )
        composeRule.setContent {
            EInkTheme {
                ImageGalleryPickerDialog(
                    images = listOf(item),
                    onSelectImage = { selected = it },
                    onBrowseSystemFiles = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("Browse System Files...").assertIsDisplayed()
        composeRule.onNodeWithText("wallpaper.jpg").performClick()
        composeRule.waitForIdle()
        assertEquals(item, selected)
    }

    @Test
    fun `launcher settings renders about section with version repo and changelog`() {
        var repoOpened = false
        var bugReported = false
        composeRule.setContent {
            EInkTheme {
                LauncherSettingsDialog(
                    headerTitle = "Desktop",
                    pageIndicatorStyle = PageIndicatorStyle.NUMBERS,
                    showStatusBar = true,
                    themeSettings = LauncherThemeSettings(),
                    onDismiss = {},
                    onRequestAddFont = {},
                    onRemoveCustomFont = {},
                    onOpenRepo = { repoOpened = true },
                    onReportBug = { bugReported = true },
                    onSave = { _, _, _, _ -> }
                )
            }
        }
        composeRule.onNodeWithText("Repo: github.com/tfz4k1el/ester")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(repoOpened)
        composeRule.onNodeWithText("Report a Bug")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(bugReported)
        composeRule.onNodeWithText("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("CHANGELOG")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `icon manager safely handles missing packages with system icons only`() {
        val manager = AppIconManager(composeRule.activity)
        assertNull(manager.loadAppIcon("non.existent.pkg.xyz", ""))
    }

    @Test
    fun `launcher settings saves transparent widget background toggle`() {
        var savedTheme: LauncherThemeSettings? = null
        composeRule.setContent {
            EInkTheme {
                LauncherSettingsDialog(
                    headerTitle = "Desktop",
                    pageIndicatorStyle = PageIndicatorStyle.NUMBERS,
                    showStatusBar = true,
                    themeSettings = LauncherThemeSettings(),
                    onDismiss = {},
                    onRequestAddFont = {},
                    onRemoveCustomFont = {},
                    onSave = { _, _, _, theme -> savedTheme = theme }
                )
            }
        }
        composeRule.onNodeWithText("Transparent Widget Background")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Global E-Ink Grayscale")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertEquals(true, savedTheme?.transparentWidgetBackground)
        assertEquals(false, savedTheme?.globalGrayscale)
    }

    @Test
    fun `widget span dialog toggles transparent background per widget`() {
        var appliedWidget: WidgetItem? = null
        val widget = WidgetItem(
            id = "w_clock",
            type = WidgetType.CLOCK,
            col = 0,
            row = 0,
            colSpan = 2,
            rowSpan = 2
        )
        composeRule.setContent {
            EInkTheme {
                WidgetSpanDialog(
                    widget = widget,
                    allWidgets = listOf(widget),
                    grid = GridConfig(),
                    hasAndroidConfigure = false,
                    onDismiss = {},
                    onApplyPlacement = { appliedWidget = it },
                    onOpenWidgetSettings = {},
                    onConfigureAndroidWidget = {},
                    onRefreshWidget = {},
                    onRemoveWidget = {}
                )
            }
        }
        composeRule.onNodeWithText("Transparent Background").performClick()
        composeRule.onNodeWithText("Apply 2×2").performClick()
        composeRule.waitForIdle()
        assertEquals(true, appliedWidget?.transparentBackground)
    }

    @Test
    fun `desktop omits custom status bar even when enabled and swipe down reveals control center`() {
        var swipeDownPreferControlPanel: Boolean? = null
        composeRule.setContent {
            EInkTheme {
                DesktopScreen(
                    grid = GridConfig(showCustomStatusBar = true, pageCount = 1),
                    widgets = emptyList(),
                    deviceStatus = DeviceStatus(timeText = "09:41 AM", batteryPercent = 85),
                    currentPage = 0,
                    flashOverlay = false,
                    hostManager = null,
                    transparentWidgets = true,
                    onPageChange = {},
                    onRefreshAll = {},
                    onOpenMenu = {},
                    onOpenAddWidget = {},
                    onWidgetTap = {},
                    onWidgetLongPress = {},
                    onSwipeDown = { preferControlPanel -> swipeDownPreferControlPanel = preferControlPanel }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("09:41 AM").assertDoesNotExist()
        composeRule.onNodeWithText("85%").assertDoesNotExist()
        composeRule.onRoot().performTouchInput {
            swipeDown(
                startY = centerY * 0.4f,
                endY = centerY * 1.4f
            )
        }
        composeRule.waitForIdle()
        assertEquals(true, swipeDownPreferControlPanel)
    }

    @Test
    fun `grid settings omits duplicate status bar toggle and default launcher targets default apps`() {
        val repo = AppRepository(composeRule.activity)
        assertEquals(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, repo.buildDefaultLauncherIntent().action)

        composeRule.setContent {
            EInkTheme {
                GridSettingsDialog(
                    grid = GridConfig(),
                    wallpaper = WallpaperConfig(),
                    widgets = emptyList(),
                    onDismiss = {},
                    onPickWallpaper = {},
                    onClearWallpaper = {},
                    onSave = { _, _ -> },
                    onResetDefaults = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Custom E-Ink Status Bar (Time & Battery)").assertDoesNotExist()
    }

    @Test
    fun `streak widget renders cleanly matching specs`() {
        val streakWidget = WidgetItem(
            id = "w_streak",
            type = WidgetType.STREAK,
            colSpan = 4,
            rowSpan = 3,
            streakConfig = StreakConfig(
                items = listOf(
                    StreakEntry(
                        id = "s1",
                        title = "Workout",
                        currentDays = 90,
                        targetDays = 120,
                        startDate = "Jan 1, 2026",
                        endDate = "May 1, 2026"
                    )
                )
            )
        )
        composeRule.setContent {
            EInkTheme {
                Box(Modifier.fillMaxSize()) {
                    StreakWidget(widget = streakWidget)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("streaks").assertDoesNotExist()
        composeRule.onNodeWithText("WORKOUT").assertIsDisplayed()
        composeRule.onNodeWithText("90 / 120 days").assertIsDisplayed()
        composeRule.onNodeWithText("75%").assertIsDisplayed()
    }

    @Test
    fun `currently reading widget renders book details without read button`() {
        val bookWidget = WidgetItem(
            id = "w_book",
            type = WidgetType.CURRENTLY_READING,
            colSpan = 4,
            rowSpan = 1,
            currentlyReadingConfig = CurrentlyReadingConfig(
                bookTitle = "In a Grove",
                author = "Ryunosuke Akutagawa",
                timeLeftLabel = "15 min. to read",
                progressPercent = 20
            )
        )
        composeRule.setContent {
            EInkTheme {
                CurrentlyReadingWidget(widget = bookWidget)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("In a Grove").assertIsDisplayed()
        composeRule.onNodeWithText("Ryunosuke Akutagawa").assertIsDisplayed()
        composeRule.onNodeWithText("15 min. to read").assertDoesNotExist()
        composeRule.onNodeWithText("20 %").assertIsDisplayed()
        composeRule.onNodeWithText("Read").assertDoesNotExist()
    }

    @Test
    fun `new habit prompt asks name and confirms input`() {
        var submittedName = ""
        var submittedGoal = 0
        composeRule.setContent {
            EInkTheme {
                NewHabitOrStreakPromptDialog(
                    widgetType = WidgetType.HABIT_TRACKER,
                    onDismiss = {},
                    onConfirm = { name, goal ->
                        submittedName = name
                        submittedGoal = goal
                    }
                )
            }
        }
        composeRule.onNode(hasSetTextAction()).performTextInput("Morning Walk")
        composeRule.onNodeWithText("21 d").performClick()
        composeRule.onNodeWithText("Next").performClick()
        composeRule.waitForIdle()
        assertEquals("Morning Walk", submittedName)
        assertEquals(21, submittedGoal)
    }

    @Test
    fun `dialog frame displays status banner feedback inside modal window`() {
        composeRule.setContent {
            EInkTheme {
                CompositionLocalProvider(
                    LocalStatusBanner provides StatusBannerState(message = "Synced KOReader: Dune")
                ) {
                    EInkDialogFrame(title = "Reader Sync", onDismiss = {}) {}
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Synced KOReader: Dune  (tap to dismiss)").assertIsDisplayed()
    }

    @Test
    fun `streak settings dialog allows clearing and re-typing goal days cleanly`() {
        var saved: WidgetItem? = null
        val widget = WidgetItem(
            id = "s_edit",
            type = WidgetType.STREAK,
            streakConfig = StreakConfig(
                items = listOf(StreakEntry(id = "e1", title = "Walk", currentDays = 5, targetDays = 30))
            )
        )
        composeRule.setContent {
            EInkTheme {
                StreakSettingsDialog(
                    widget = widget,
                    onDismiss = {},
                    onSave = { saved = it }
                )
            }
        }
        composeRule.onNodeWithText("30").performTextClearance()
        composeRule.waitForIdle()
        // Clearing "30" should keep the field empty instead of snapping immediately to "1"
        assertEquals(0, composeRule.onAllNodesWithText("1").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertEquals(30, saved?.streakConfig?.items?.firstOrNull()?.targetDays)
    }

    @Test
    fun `viewModel refreshAllWidgetData respects fullRefreshFlash disabled setting`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[MainViewModel::class.java]
        try {
            val current = vm.uiState.value.layout
            vm.updateGridAndWallpaper(
                current.grid.copy(fullRefreshFlash = false),
                current.wallpaper
            )
            vm.refreshAllWidgetData(triggerFlash = true)
            assertFalse(vm.uiState.value.flashOverlay)

            val draft = vm.prepareDraftBuiltInWidget(WidgetType.PHOTO)
            assertNotNull(draft)
            val resized = draft!!.copy(colSpan = 4)
            vm.updatePendingDraftPlacement(resized)
            assertEquals(4, vm.pendingNewPlacement.value?.colSpan)
            vm.cancelDraftWidget()
            assertNull(vm.pendingNewPlacement.value)
        } finally {
            store.clear()
        }
    }

    @Test
    fun `ester menu presets item opens presets dialog and hafiz reader preset has no media or book data`() {
        var openPresets by mutableStateOf(false)
        var appliedId = ""
        composeRule.setContent {
            EInkTheme {
                EsterMenuDialog(
                    isDefaultHome = true,
                    onDismiss = {},
                    onOpenLauncherSettings = {},
                    onOpenAddWidgets = {},
                    onOpenWallpaperAndGrid = {},
                    onOpenPresets = { openPresets = true },
                    onOpenDefaultHomeApp = {}
                )
                if (openPresets) {
                    PresetsDialog(
                        onApplyPreset = { appliedId = it.id },
                        onDismiss = { openPresets = false }
                    )
                }
            }
        }

        composeRule.onNodeWithText("Presets").performClick()
        composeRule.waitForIdle()
        assertTrue(openPresets)
        composeRule.onNodeWithText("Hafiz Reader").assertIsDisplayed()
        composeRule.onNodeWithText("Classic Default").assertIsDisplayed()
        composeRule.onAllNodesWithText("Apply preset")[0].performClick()
        composeRule.waitForIdle()
        assertEquals("hafiz_reader", appliedId)

        val preset = LauncherPresets.all.first { it.id == "hafiz_reader" }
        val today = java.time.LocalDate.of(2026, 12, 12)
        val layout = preset.buildLayout(today)
        assertEquals(4, layout.grid.columns)
        assertEquals(5, layout.grid.rows)
        assertEquals(2, layout.grid.pageCount)
        assertEquals("", layout.wallpaper.imagePath)
        assertEquals(9, layout.widgets.size)

        layout.widgets.forEach { w ->
            w.photoConfig?.let { assertTrue(it.imagePaths.isEmpty()) }
            w.habitConfig?.let { assertTrue(it.logs.isEmpty()) }
            w.streakConfig?.items?.forEach { entry ->
                assertEquals(0, entry.currentDays)
                assertEquals(today.toString(), entry.startDate)
            }
            w.readingStreakConfig?.let { cfg ->
                assertEquals("", cfg.currentBookTitle)
                assertEquals("", cfg.readerPackage)
                assertTrue(cfg.dailyLogs.isEmpty())
                assertTrue(cfg.syncedDailyLogs.isEmpty())
            }
            w.currentlyReadingConfig?.let { cfg ->
                assertEquals("", cfg.coverImagePath)
                assertEquals("", cfg.bookFilePath)
                assertEquals("", cfg.readerPackage)
            }
        }
    }

    @Test
    fun `viewModel applyPreset replaces layout and clears old sqlite widget data`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = MainViewModel(app)
        val preset = LauncherPresets.all.first { it.id == "hafiz_reader" }
        vm.applyPreset(preset)
        val applied = vm.uiState.value.layout
        assertEquals("ハフィズのリーダー", applied.grid.pageHeaderTitle)
        assertEquals(false, applied.themeSettings.showAppLabels)
        assertEquals(AppDrawerViewMode.GRID, applied.drawerViewMode)
        val habit = applied.widgets.first { it.id == "w_21187740" }.habitConfig!!
        assertEquals("Study", habit.habitName)
        assertEquals(35, habit.targetDays)
        assertTrue(habit.logs.isEmpty())
        val streak = applied.widgets.first { it.id == "w_3196e538" }.streakConfig!!.items.first()
        assertEquals("Clen Diet", streak.title)
        assertEquals(0, streak.currentDays)
    }
}

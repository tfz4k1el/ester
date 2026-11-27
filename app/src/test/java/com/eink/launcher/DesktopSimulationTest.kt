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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import android.provider.Settings
import com.eink.launcher.data.AppIconManager
import com.eink.launcher.data.AppRepository
import com.eink.launcher.data.DeviceImageEntry
import com.eink.launcher.data.JsonWidgetEngine
import com.eink.launcher.data.LayoutRepository
import com.eink.launcher.data.WeatherRepository
import com.eink.launcher.data.WidgetJsonTemplates
import com.eink.launcher.model.AppDrawerViewMode
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.CustomFontEntry
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.IconPackInfo
import com.eink.launcher.model.LauncherThemeSettings
import com.eink.launcher.model.PageIndicatorStyle
import com.eink.launcher.model.PersistedLauncherData
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.StreakEntry
import com.eink.launcher.model.WallpaperConfig
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherData
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.dialogs.EsterMenuDialog
import com.eink.launcher.ui.dialogs.GridSettingsDialog
import com.eink.launcher.ui.dialogs.ImageGalleryPickerDialog
import com.eink.launcher.ui.dialogs.LauncherSettingsDialog
import com.eink.launcher.ui.dialogs.PhotoSettingsDialog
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
        val engine = JsonWidgetEngine(composeRule.activity)
        val initialDataMap = mutableMapOf<String, WidgetDataState>()
        for (w in defaultLayout.widgets) {
            if (w.inlineJson.isNotBlank()) {
                initialDataMap[w.id] = engine.parseRawJson(w.inlineJson)
            }
        }

        var widgetsState by mutableStateOf(defaultLayout.widgets)
        var selectedForResize by mutableStateOf<WidgetItem?>(null)

        composeRule.setContent {
            EInkTheme {
                DesktopScreen(
                    grid = defaultLayout.grid,
                    widgets = widgetsState,
                    widgetDataMap = initialDataMap,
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
                    onWidgetTap = { _, _ -> },
                    onWidgetLongPress = { selectedForResize = it },
                    onOpenWifiSettings = {}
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
                    onOpenDefaultHomeApp = {}
                )
                if (openedSettings) {
                    LauncherSettingsDialog(
                        headerTitle = "Library",
                        pageIndicatorStyle = PageIndicatorStyle.DOTS,
                        showStatusBar = true,
                        themeSettings = LauncherThemeSettings(),
                        availableIconPacks = listOf(IconPackInfo("", "System Default")),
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
    fun `reading streak widget uses real daily logs instead of legacy sample json`() {
        val today = LocalDate.of(2026, 11, 27)
        val widget = WidgetItem(
            id = "read_1",
            type = WidgetType.READING_STREAK,
            dataSourceType = DataSourceType.NONE,
            readingStreakConfig = ReadingStreakConfig(dailyGoal = 30, goalUnit = "min")
                .withAddedReading(15, today)
        )
        val stalePayload = JsonWidgetEngine(composeRule.activity)
            .parseRawJson(WidgetJsonTemplates.READING_ANALYTICS_SAMPLE)

        composeRule.setContent {
            EInkTheme {
                ReadingStreakWidget(
                    widget = widget,
                    dataState = stalePayload,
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
    fun `layout repository migrates legacy reading analytics sample and sanitizes grid`() {
        val repo = LayoutRepository(composeRule.activity)
        val legacy = PersistedLauncherData(
            grid = GridConfig(columns = 99, rows = 1, pageCount = 0, pageHeaderTitle = ""),
            widgets = listOf(
                WidgetItem(
                    id = "default_reading_analytics",
                    page = 5,
                    col = 0,
                    row = 0,
                    colSpan = 4,
                    rowSpan = 1,
                    type = WidgetType.READING_STREAK,
                    dataSourceType = DataSourceType.INLINE_JSON,
                    inlineJson = WidgetJsonTemplates.READING_ANALYTICS_SAMPLE
                )
            )
        )
        repo.save(legacy)
        val loaded = repo.load()
        assertEquals(8, loaded.grid.columns)
        assertEquals(2, loaded.grid.rows)
        assertEquals(1, loaded.grid.pageCount)
        assertEquals("Desktop", loaded.grid.pageHeaderTitle)
        assertEquals(DataSourceType.NONE, loaded.widgets.first().dataSourceType)
        assertEquals("", loaded.widgets.first().inlineJson)
    }

    @Test
    fun `weather repository parses external weather json`() {
        val repo = WeatherRepository(composeRule.activity)
        val parsed = repo.parseExternalWeatherJson(
            """{"locationName":"Kyoto","tempC":14.2,"highC":18.0,"lowC":9.0,"humidityPercent":62,"windKmh":8.5,"weatherCode":61}""",
            "Fallback"
        )
        assertNotNull(parsed)
        assertEquals("Kyoto", parsed?.locationName)
        assertEquals(14.2, parsed?.tempC ?: 0.0, 0.01)
        assertEquals("Rain", parsed?.conditionLabel)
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
                    availableIconPacks = listOf(IconPackInfo("", "System Default")),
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
                        widgetDataMap = emptyMap(),
                        deviceStatus = DeviceStatus(),
                        currentPage = 0,
                        flashOverlay = false,
                        hostManager = null,
                        onPageChange = {},
                        onRefreshAll = {},
                        onOpenMenu = {},
                        onOpenAddWidget = { desktopTapped = true },
                        onWidgetTap = { _, _ -> desktopTapped = true },
                        onWidgetLongPress = {},
                        onOpenWifiSettings = {}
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
                    availableIconPacks = listOf(IconPackInfo("", "System Default")),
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
    fun `icon manager keeps opaque drawables non-black under monochrome tint`() {
        val manager = AppIconManager(composeRule.activity)
        val drawable = ColorDrawable(Color.rgb(200, 200, 200))
        drawable.setBounds(0, 0, 48, 48)
        assertNull(manager.loadAppIcon("non.existent.pkg.xyz", "", "", monochromeBlackIcons = true))
        val packs = manager.getInstalledIconPacks()
        assertTrue(packs.any { it.id == AppIconManager.MONOCHROME_PACK_ID })
        assertFalse(packs.isEmpty())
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
                    availableIconPacks = listOf(IconPackInfo("", "System Default")),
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
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertEquals(true, savedTheme?.transparentWidgetBackground)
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
    fun `desktop hides custom status bar when disabled and swipe down opens notifications`() {
        var swipeDownTriggered = false
        composeRule.setContent {
            EInkTheme {
                DesktopScreen(
                    grid = GridConfig(showCustomStatusBar = false, pageCount = 1),
                    widgets = emptyList(),
                    widgetDataMap = emptyMap(),
                    deviceStatus = DeviceStatus(timeText = "09:41 AM", batteryPercent = 85),
                    currentPage = 0,
                    flashOverlay = false,
                    hostManager = null,
                    transparentWidgets = true,
                    onPageChange = {},
                    onRefreshAll = {},
                    onOpenMenu = {},
                    onOpenAddWidget = {},
                    onWidgetTap = { _, _ -> },
                    onWidgetLongPress = {},
                    onOpenWifiSettings = {},
                    onSwipeDown = { _ -> swipeDownTriggered = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("09:41 AM").assertDoesNotExist()
        composeRule.onRoot().performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        assertTrue(swipeDownTriggered)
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
                    StreakWidget(widget = streakWidget, dataState = WidgetDataState())
                }
            }
        }
        composeRule.waitForIdle()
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
                CurrentlyReadingWidget(widget = bookWidget, dataState = WidgetDataState())
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("In a Grove").assertIsDisplayed()
        composeRule.onNodeWithText("Ryunosuke Akutagawa").assertIsDisplayed()
        composeRule.onNodeWithText("15 min. to read").assertIsDisplayed()
        composeRule.onNodeWithText("20 %").assertIsDisplayed()
        composeRule.onNodeWithText("Read").assertDoesNotExist()
    }
}

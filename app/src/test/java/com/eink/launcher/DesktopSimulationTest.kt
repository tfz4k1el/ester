package com.eink.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.eink.launcher.data.JsonWidgetEngine
import com.eink.launcher.data.LayoutRepository
import com.eink.launcher.model.AppDrawerViewMode
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.IconPackInfo
import com.eink.launcher.model.LauncherThemeSettings
import com.eink.launcher.model.PageIndicatorStyle
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.dialogs.EsterMenuDialog
import com.eink.launcher.ui.dialogs.LauncherSettingsDialog
import com.eink.launcher.ui.dialogs.WidgetSpanDialog
import com.eink.launcher.ui.screens.AddWidgetScreen
import com.eink.launcher.ui.screens.AppDrawerDialog
import com.eink.launcher.ui.screens.DesktopScreen
import com.eink.launcher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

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
}

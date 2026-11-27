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
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.ui.dialogs.WidgetSpanDialog
import com.eink.launcher.ui.screens.DesktopScreen
import com.eink.launcher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
                        onEditJson = {},
                        onConfigureAndroidWidget = {},
                        onRefreshWidget = {},
                        onRemoveWidget = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Verify key UI elements matching the target design at 572x773dp (758x1024px @ 212dpi)
        composeRule.onNodeWithText("Desktop").assertIsDisplayed()
        composeRule.onNodeWithText("02:52").assertIsDisplayed()
        composeRule.onNodeWithText("11-07 Sat").assertIsDisplayed()
        composeRule.onNodeWithText("The Psychology of Money").assertIsDisplayed()
        composeRule.onNodeWithText("Morgan Housel").assertIsDisplayed()
        composeRule.onNodeWithText("Moonrise").assertIsDisplayed()

        // Capture a simulated 758x1024 screenshot PNG for visual inspection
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

        // Long-press the Reading Progress card to open the Row/Col span dial popup
        composeRule.onNodeWithText("The Psychology of Money").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertNotNull(selectedForResize)
        composeRule.onNodeWithText("Columns (Width)").assertIsDisplayed()
        composeRule.onNodeWithText("Rows (Height)").assertIsDisplayed()
        composeRule.onNodeWithText("Apply 4×1").assertIsDisplayed()

        // Dial Columns down or verify Apply works
        composeRule.onNodeWithText("Apply 4×1").performClick()
        composeRule.waitForIdle()
        assertEquals(4, widgetsState.first { it.id == "default_reading" }.colSpan)
    }
}

package com.eink.launcher

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.dialogs.AddWidgetDialog
import com.eink.launcher.ui.dialogs.GridSettingsDialog
import com.eink.launcher.ui.dialogs.JsonEditorDialog
import com.eink.launcher.ui.dialogs.WidgetSpanDialog
import com.eink.launcher.ui.screens.AppDrawerDialog
import com.eink.launcher.ui.screens.DesktopScreen
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTheme
import com.eink.launcher.ui.theme.EInkTypography

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onAndroidBindResult(result.resultCode == Activity.RESULT_OK)
    }

    private val configureWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onAndroidConfigureFinished(result.resultCode == Activity.RESULT_OK)
    }

    private val systemStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            viewModel.refreshStatus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)

        // Pressing Back on a launcher returns to Page 1 / closes overlays instead of exiting Home
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (viewModel.uiState.value.currentPage != 0) {
                    viewModel.setPage(0)
                }
            }
        })

        setContent {
            EInkTheme {
                val state by viewModel.uiState.collectAsState()
                val pendingBind by viewModel.pendingBind.collectAsState()

                var showMenuDrawer by remember { mutableStateOf(false) }
                var showAddWidget by remember { mutableStateOf(false) }
                var showGridSettings by remember { mutableStateOf(false) }
                var widgetToResize by remember { mutableStateOf<WidgetItem?>(null) }
                var widgetToEditJson by remember { mutableStateOf<WidgetItem?>(null) }

                LaunchedEffect(state.layout.grid.showCustomStatusBar) {
                    applySystemBarVisibility(hideStatusBar = state.layout.grid.showCustomStatusBar)
                }

                LaunchedEffect(pendingBind) {
                    when (val pending = pendingBind) {
                        is PendingAndroidBind.BindNeeded -> {
                            val intent = viewModel.hostManager.createBindIntent(
                                pending.appWidgetId,
                                pending.provider.providerInfo.provider
                            )
                            runCatching { bindWidgetLauncher.launch(intent) }
                                .onFailure { viewModel.onAndroidBindResult(false) }
                        }
                        is PendingAndroidBind.ConfigureNeeded -> {
                            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                                component = pending.configureComponent
                                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending.widget.appWidgetId)
                            }
                            runCatching { configureWidgetLauncher.launch(intent) }
                                .onFailure { viewModel.clearPendingBind() }
                        }
                        null -> Unit
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    DesktopScreen(
                        grid = state.layout.grid,
                        widgets = state.layout.widgets,
                        widgetDataMap = state.widgetDataMap,
                        deviceStatus = state.deviceStatus,
                        currentPage = state.currentPage,
                        flashOverlay = state.flashOverlay,
                        hostManager = viewModel.hostManager,
                        onPageChange = { viewModel.setPage(it) },
                        onRefreshAll = { viewModel.refreshAllWidgetData(triggerFlash = true) },
                        onOpenMenu = {
                            viewModel.reloadAppsAndProviders()
                            showMenuDrawer = true
                        },
                        onOpenAddWidget = {
                            viewModel.reloadAppsAndProviders()
                            showAddWidget = true
                        },
                        onWidgetTap = { widget, dataState ->
                            viewModel.handleWidgetTap(widget, dataState)
                        },
                        onWidgetLongPress = { widget ->
                            widgetToResize = widget
                        },
                        onOpenWifiSettings = { viewModel.appRepo.openWifiSettings() }
                    )

                    val msg = state.statusMessage
                    if (msg != null) {
                        val dismissInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(16.dp)
                                .background(EInkColors.Black, EInkShapes.SmallBoxCorner)
                                .border(1.5.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                                .clickable(
                                    interactionSource = dismissInteraction,
                                    indication = null
                                ) { viewModel.clearStatusMessage() }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            EInkText(
                                text = "$msg  (tap to dismiss)",
                                style = EInkTypography.Body.copy(color = EInkColors.White)
                            )
                        }
                    }
                }

                if (showMenuDrawer) {
                    AppDrawerDialog(
                        apps = state.apps,
                        hiddenPackages = state.layout.hiddenPackages,
                        onDismiss = { showMenuDrawer = false },
                        onLaunchApp = { viewModel.appRepo.launchApp(it.packageName) },
                        onPinAppToDesktop = { viewModel.addAppShortcut(it) },
                        onToggleHideApp = { viewModel.toggleHideApp(it) },
                        onOpenAppInfo = { viewModel.appRepo.openAppInfo(it.packageName) },
                        onUninstallApp = { viewModel.appRepo.requestUninstall(it.packageName) },
                        onOpenAddWidget = { showAddWidget = true },
                        onOpenGridSettings = { showGridSettings = true },
                        onSetDefaultLauncher = {
                            viewModel.appRepo.buildDefaultLauncherIntent()?.let {
                                runCatching { startActivity(it) }
                            }
                        },
                        onOpenSystemSettings = { viewModel.appRepo.openSystemSettings() }
                    )
                }

                if (showAddWidget) {
                    AddWidgetDialog(
                        installedApps = state.apps,
                        androidProviders = state.androidProviders,
                        onDismiss = { showAddWidget = false },
                        onAddBuiltIn = { type ->
                            showAddWidget = false
                            viewModel.addBuiltInWidget(type)
                        },
                        onAddShortcut = { app ->
                            showAddWidget = false
                            viewModel.addAppShortcut(app)
                        },
                        onAddAndroidWidget = { provider ->
                            showAddWidget = false
                            viewModel.startAddAndroidWidget(provider)
                        }
                    )
                }

                if (showGridSettings) {
                    GridSettingsDialog(
                        grid = state.layout.grid,
                        exportedLayoutJson = viewModel.layoutRepo.exportJson(state.layout),
                        onDismiss = { showGridSettings = false },
                        onSaveGrid = { newGrid ->
                            viewModel.updateGridConfig(newGrid)
                            showGridSettings = false
                        },
                        onImportLayoutJson = { raw ->
                            val err = viewModel.importLayoutJson(raw)
                            if (err == null) showGridSettings = false
                            err
                        },
                        onResetDefaults = {
                            viewModel.resetToDefaultLayout()
                            showGridSettings = false
                        }
                    )
                }

                val activeResize = widgetToResize
                if (activeResize != null) {
                    val hasConfigure = activeResize.type == WidgetType.ANDROID_WIDGET &&
                        viewModel.hostManager.getProviderInfo(activeResize.appWidgetId)?.configure != null
                    WidgetSpanDialog(
                        widget = activeResize,
                        allWidgets = state.layout.widgets,
                        grid = state.layout.grid,
                        hasAndroidConfigure = hasConfigure,
                        onDismiss = { widgetToResize = null },
                        onApplyPlacement = { updated ->
                            viewModel.updateWidgetPlacement(updated)
                            widgetToResize = null
                        },
                        onEditJson = { target ->
                            widgetToResize = null
                            widgetToEditJson = target
                        },
                        onConfigureAndroidWidget = { target ->
                            widgetToResize = null
                            val cfg = viewModel.hostManager.getProviderInfo(target.appWidgetId)?.configure
                            if (cfg != null) {
                                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                                    component = cfg
                                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, target.appWidgetId)
                                }
                                runCatching { configureWidgetLauncher.launch(intent) }
                            }
                        },
                        onRefreshWidget = { target ->
                            viewModel.refreshSingleWidget(target)
                            widgetToResize = null
                        },
                        onRemoveWidget = { target ->
                            viewModel.removeWidget(target)
                            widgetToResize = null
                        }
                    )
                }

                val activeJsonEdit = widgetToEditJson
                if (activeJsonEdit != null) {
                    JsonEditorDialog(
                        widget = activeJsonEdit,
                        jsonEngine = viewModel.jsonEngine,
                        onDismiss = { widgetToEditJson = null },
                        onSave = { updated ->
                            viewModel.updateWidgetDataConfig(updated)
                            widgetToEditJson = null
                        }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.startWidgetHost()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            @Suppress("DEPRECATION")
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
        }
        registerReceiver(systemStatusReceiver, filter)
        viewModel.refreshStatus()
        viewModel.refreshAllWidgetData()
    }

    override fun onStop() {
        super.onStop()
        runCatching { unregisterReceiver(systemStatusReceiver) }
        viewModel.stopWidgetHost()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN -> {
                viewModel.flipPage(1)
                true
            }
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_VOLUME_UP -> {
                viewModel.flipPage(-1)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun applySystemBarVisibility(hideStatusBar: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (hideStatusBar) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }
}

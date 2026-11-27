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
import com.eink.launcher.ui.dialogs.DataFileLinkDialog
import com.eink.launcher.ui.dialogs.EsterMenuDialog
import com.eink.launcher.ui.dialogs.GridSettingsDialog
import com.eink.launcher.ui.dialogs.HabitCheckInDialog
import com.eink.launcher.ui.dialogs.HabitSettingsDialog
import com.eink.launcher.ui.dialogs.LauncherSettingsDialog
import com.eink.launcher.ui.dialogs.PhotoSettingsDialog
import com.eink.launcher.ui.dialogs.QuickTileSettingsDialog
import com.eink.launcher.ui.dialogs.ReadingStreakActionDialog
import com.eink.launcher.ui.dialogs.ReadingStreakSettingsDialog
import com.eink.launcher.ui.dialogs.WeatherSettingsDialog
import com.eink.launcher.ui.dialogs.WidgetSpanDialog
import com.eink.launcher.ui.screens.AddWidgetScreen
import com.eink.launcher.ui.screens.AppDrawerDialog
import com.eink.launcher.ui.screens.DesktopScreen
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTheme
import com.eink.launcher.ui.theme.EInkTypography
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var activePickerWidgetId: String? = null
    private var onWidgetPickedUpdated: ((WidgetItem) -> Unit)? = null

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onAndroidBindResult(result.resultCode == Activity.RESULT_OK)
    }

    private val configureWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onAndroidConfigureFinished()
    }

    private val fontPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.addCustomFontFromUri(uri)
        }
    }

    private val wallpaperPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.setWallpaperFromUri(uri)
        }
    }

    private val widgetPhotoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val id = activePickerWidgetId
        if (uri != null && id != null) {
            viewModel.addPhotoToWidget(id, uri)?.let { updated ->
                onWidgetPickedUpdated?.invoke(updated)
            }
        }
    }

    private val storageFilePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val id = activePickerWidgetId
        if (uri != null && id != null) {
            viewModel.linkStorageFileToWidget(id, uri)?.let { updated ->
                onWidgetPickedUpdated?.invoke(updated)
            }
        }
    }

    private val systemStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            viewModel.refreshStatus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (viewModel.uiState.value.currentPage != 0) {
                    viewModel.setPage(0)
                }
            }
        })

        setContent {
            val state by viewModel.uiState.collectAsState()
            val pendingBind by viewModel.pendingBind.collectAsState()
            val pendingNewPlacement by viewModel.pendingNewPlacement.collectAsState()

            EInkTheme(settings = state.layout.themeSettings) {
                var showAllApps by remember { mutableStateOf(false) }
                var showEsterMenu by remember { mutableStateOf(false) }
                var showLauncherSettings by remember { mutableStateOf(false) }
                var showAddWidgets by remember { mutableStateOf(false) }
                var showWallpaperAndGrid by remember { mutableStateOf(false) }

                var editingPlacementWidget by remember { mutableStateOf<WidgetItem?>(null) }
                var widgetToConfigure by remember { mutableStateOf<WidgetItem?>(null) }
                var widgetToLinkFile by remember { mutableStateOf<WidgetItem?>(null) }
                var habitCheckInWidgetId by remember { mutableStateOf<String?>(null) }
                var streakActionWidgetId by remember { mutableStateOf<String?>(null) }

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

                val iconPackId = state.layout.themeSettings.iconPackPackage
                val usePureBlackTint = state.layout.themeSettings.monochromeBlackIcons &&
                    iconPackId.isNotBlank() &&
                    iconPackId != com.eink.launcher.data.AppIconManager.MONOCHROME_PACK_ID
                val appsByPkg = remember(state.apps) { state.apps.associateBy { it.packageName } }

                Box(modifier = Modifier.fillMaxSize()) {
                    DesktopScreen(
                        grid = state.layout.grid,
                        widgets = state.layout.widgets,
                        widgetDataMap = state.widgetDataMap,
                        weatherDataMap = state.weatherDataMap,
                        quickTileStatusMap = state.quickTileStatusMap,
                        wallpaper = state.layout.wallpaper,
                        showAppLabels = state.layout.themeSettings.showAppLabels,
                        monochromeBlackIcons = usePureBlackTint,
                        deviceStatus = state.deviceStatus,
                        currentPage = state.currentPage,
                        flashOverlay = state.flashOverlay,
                        hostManager = viewModel.hostManager,
                        appIconLoader = { pkg ->
                            val entry = appsByPkg[pkg]
                            viewModel.iconManager.loadAppIcon(
                                packageName = pkg,
                                activityName = entry?.activityName.orEmpty(),
                                iconPackId = iconPackId
                            )
                        },
                        onPageChange = { viewModel.setPage(it) },
                        onRefreshAll = { viewModel.refreshAllWidgetData(triggerFlash = true) },
                        onOpenEsterMenu = {
                            viewModel.refreshStatus()
                            showEsterMenu = true
                        },
                        onOpenMenu = {
                            viewModel.reloadAppsAndProviders()
                            showAllApps = true
                        },
                        onOpenAddWidget = {
                            viewModel.reloadAppsAndProviders()
                            showAddWidgets = true
                        },
                        onWidgetTap = { widget, dataState ->
                            when (widget.type) {
                                WidgetType.PHOTO -> {
                                    if (!viewModel.cyclePhotoWidget(widget)) {
                                        widgetToConfigure = widget
                                    }
                                }
                                WidgetType.HABIT_TRACKER -> habitCheckInWidgetId = widget.id
                                WidgetType.READING_STREAK -> streakActionWidgetId = widget.id
                                else -> viewModel.handleStandardWidgetTap(widget, dataState)
                            }
                        },
                        onWidgetLongPress = { widget ->
                            editingPlacementWidget = widget
                        },
                        onHabitStatusChange = { widget, status ->
                            viewModel.setHabitStatus(widget, LocalDate.now(), status)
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

                if (showAllApps) {
                    AppDrawerDialog(
                        apps = state.apps,
                        hiddenPackages = state.layout.hiddenPackages,
                        viewMode = state.layout.drawerViewMode,
                        onToggleViewMode = { viewModel.toggleDrawerViewMode() },
                        iconLoader = { app ->
                            viewModel.iconManager.loadAppIcon(
                                packageName = app.packageName,
                                activityName = app.activityName,
                                iconPackId = iconPackId
                            )
                        },
                        onDismiss = { showAllApps = false },
                        onLaunchApp = { viewModel.appRepo.launchApp(it.packageName) },
                        onPinAppToDesktop = { app ->
                            showAllApps = false
                            viewModel.prepareDraftShortcut(app)
                        },
                        onToggleHideApp = { viewModel.toggleHideApp(it) },
                        onOpenAppInfo = { viewModel.appRepo.openAppInfo(it.packageName) },
                        onUninstallApp = { viewModel.appRepo.requestUninstall(it.packageName) }
                    )
                }

                if (showEsterMenu) {
                    EsterMenuDialog(
                        isDefaultHome = state.isDefaultHome,
                        onDismiss = { showEsterMenu = false },
                        onOpenLauncherSettings = {
                            viewModel.reloadAppsAndProviders()
                            showLauncherSettings = true
                        },
                        onOpenAddWidgets = {
                            viewModel.reloadAppsAndProviders()
                            showAddWidgets = true
                        },
                        onOpenWallpaperAndGrid = { showWallpaperAndGrid = true },
                        onOpenDefaultHomeApp = {
                            runCatching { startActivity(viewModel.appRepo.buildDefaultLauncherIntent()) }
                        }
                    )
                }

                if (showLauncherSettings) {
                    LauncherSettingsDialog(
                        headerTitle = state.layout.grid.pageHeaderTitle,
                        pageIndicatorStyle = state.layout.grid.pageIndicatorStyle,
                        showStatusBar = state.layout.grid.showCustomStatusBar,
                        themeSettings = state.layout.themeSettings,
                        availableIconPacks = state.iconPacks,
                        onDismiss = { showLauncherSettings = false },
                        onRequestAddFont = {
                            fontPickerLauncher.launch(arrayOf("*/*"))
                        },
                        onRemoveCustomFont = { viewModel.removeCustomFont(it) },
                        onSave = { newTitle, newIndicatorStyle, newShowStatusBar, newTheme ->
                            viewModel.updateLauncherSettings(newTitle, newIndicatorStyle, newShowStatusBar, newTheme)
                            showLauncherSettings = false
                        }
                    )
                }

                if (showAddWidgets) {
                    AddWidgetScreen(
                        installedApps = state.apps,
                        androidProviders = state.androidProviders,
                        deviceStatus = state.deviceStatus,
                        appIconLoader = { app ->
                            viewModel.iconManager.loadAppIcon(
                                packageName = app.packageName,
                                activityName = app.activityName,
                                iconPackId = iconPackId
                            )
                        },
                        widgetPreviewLoader = { provider ->
                            viewModel.iconManager.loadWidgetPreview(provider.providerInfo)
                        },
                        onDismiss = { showAddWidgets = false },
                        onSelectBuiltIn = { type ->
                            showAddWidgets = false
                            viewModel.prepareDraftBuiltInWidget(type)
                        },
                        onSelectShortcut = { app ->
                            showAddWidgets = false
                            viewModel.prepareDraftShortcut(app)
                        },
                        onSelectAndroidWidget = { provider ->
                            showAddWidgets = false
                            viewModel.startAddAndroidWidget(provider)
                        }
                    )
                }

                if (showWallpaperAndGrid) {
                    GridSettingsDialog(
                        grid = state.layout.grid,
                        wallpaper = state.layout.wallpaper,
                        onDismiss = { showWallpaperAndGrid = false },
                        onPickWallpaper = { wallpaperPickerLauncher.launch(arrayOf("image/*")) },
                        onClearWallpaper = { viewModel.clearWallpaper() },
                        onSave = { newGrid, newWallpaper ->
                            viewModel.updateGridAndWallpaper(newGrid, newWallpaper)
                            showWallpaperAndGrid = false
                        },
                        onResetDefaults = {
                            viewModel.resetToDefaultLayout()
                            showWallpaperAndGrid = false
                        }
                    )
                }

                // Placement dialog handles BOTH newly added drafts and long-pressed existing widgets
                val activePlacement = pendingNewPlacement ?: editingPlacementWidget
                val isAddingNew = pendingNewPlacement != null
                if (activePlacement != null) {
                    val hasConfigure = activePlacement.type == WidgetType.ANDROID_WIDGET &&
                        viewModel.hostManager.getProviderInfo(activePlacement.appWidgetId)?.configure != null
                    WidgetSpanDialog(
                        widget = activePlacement,
                        allWidgets = state.layout.widgets,
                        grid = state.layout.grid,
                        hasAndroidConfigure = hasConfigure,
                        isAddingNew = isAddingNew,
                        onDismiss = {
                            if (isAddingNew) viewModel.cancelDraftWidget()
                            else editingPlacementWidget = null
                        },
                        onApplyPlacement = { placed ->
                            if (isAddingNew) {
                                viewModel.commitDraftWidget(placed)
                            } else {
                                viewModel.updateWidgetPlacement(placed)
                                editingPlacementWidget = null
                            }
                        },
                        onOpenWidgetSettings = { target ->
                            editingPlacementWidget = null
                            if (target.type in setOf(
                                    WidgetType.JSON_CARD,
                                    WidgetType.MONTH_PROGRESS,
                                    WidgetType.MOON_PHASE
                                )
                            ) {
                                widgetToLinkFile = target
                            } else {
                                widgetToConfigure = target
                            }
                        },
                        onConfigureAndroidWidget = { target ->
                            if (isAddingNew) viewModel.commitDraftWidget(target)
                            else editingPlacementWidget = null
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
                            editingPlacementWidget = null
                        },
                        onRemoveWidget = { target ->
                            if (isAddingNew) {
                                viewModel.cancelDraftWidget()
                            } else {
                                viewModel.removeWidget(target)
                                editingPlacementWidget = null
                            }
                        }
                    )
                }

                // Dedicated non-dev Widget Settings dialogs
                val cfgTarget = widgetToConfigure
                if (cfgTarget != null) {
                    val saveConfig: (WidgetItem) -> Unit = { updated ->
                        viewModel.updateWidgetConfig(updated)
                        widgetToConfigure = null
                    }
                    when (cfgTarget.type) {
                        WidgetType.WEATHER -> WeatherSettingsDialog(
                            widget = cfgTarget,
                            onSearchCity = { q -> viewModel.searchWeatherCity(q) },
                            onLinkDataFile = {
                                widgetToConfigure = null
                                widgetToLinkFile = cfgTarget
                            },
                            onDismiss = { widgetToConfigure = null },
                            onSave = saveConfig
                        )
                        WidgetType.PHOTO -> PhotoSettingsDialog(
                            widget = cfgTarget,
                            onAddPhotoFromPicker = {
                                activePickerWidgetId = cfgTarget.id
                                onWidgetPickedUpdated = { updated -> widgetToConfigure = updated }
                                widgetPhotoPickerLauncher.launch(arrayOf("image/*"))
                            },
                            onDismiss = { widgetToConfigure = null },
                            onSave = saveConfig
                        )
                        WidgetType.HABIT_TRACKER -> HabitSettingsDialog(
                            widget = cfgTarget,
                            onDismiss = { widgetToConfigure = null },
                            onSave = saveConfig
                        )
                        WidgetType.QUICK_TILE -> QuickTileSettingsDialog(
                            widget = cfgTarget,
                            onDismiss = { widgetToConfigure = null },
                            onSave = saveConfig
                        )
                        WidgetType.READING_STREAK -> ReadingStreakSettingsDialog(
                            widget = cfgTarget,
                            installedApps = state.apps,
                            onLinkDataFile = {
                                widgetToConfigure = null
                                widgetToLinkFile = cfgTarget
                            },
                            onDismiss = { widgetToConfigure = null },
                            onSave = saveConfig
                        )
                        else -> DataFileLinkDialog(
                            widget = cfgTarget,
                            availableStorageFiles = viewModel.jsonEngine.listAvailableStorageFiles(),
                            onBrowseStorageFile = {
                                activePickerWidgetId = cfgTarget.id
                                onWidgetPickedUpdated = { updated -> widgetToConfigure = updated }
                                storageFilePickerLauncher.launch(arrayOf("*/*"))
                            },
                            onDismiss = { widgetToConfigure = null },
                            onSave = saveConfig
                        )
                    }
                }

                val linkTarget = widgetToLinkFile
                if (linkTarget != null) {
                    DataFileLinkDialog(
                        widget = linkTarget,
                        availableStorageFiles = viewModel.jsonEngine.listAvailableStorageFiles(),
                        onBrowseStorageFile = {
                            activePickerWidgetId = linkTarget.id
                            onWidgetPickedUpdated = { updated -> widgetToLinkFile = updated }
                            storageFilePickerLauncher.launch(arrayOf("*/*"))
                        },
                        onDismiss = { widgetToLinkFile = null },
                        onSave = { updated ->
                            viewModel.updateWidgetConfig(updated)
                            widgetToLinkFile = null
                        }
                    )
                }

                val habitWidget = habitCheckInWidgetId?.let { id ->
                    state.layout.widgets.find { it.id == id }
                }
                if (habitWidget != null) {
                    HabitCheckInDialog(
                        widget = habitWidget,
                        onDismiss = { habitCheckInWidgetId = null },
                        onOpenSettings = { widgetToConfigure = habitWidget },
                        onUpdateHabit = { updatedCfg ->
                            viewModel.updateWidgetConfig(habitWidget.copy(habitConfig = updatedCfg))
                        }
                    )
                }

                val streakWidget = streakActionWidgetId?.let { id ->
                    state.layout.widgets.find { it.id == id }
                }
                if (streakWidget != null) {
                    ReadingStreakActionDialog(
                        widget = streakWidget,
                        onDismiss = { streakActionWidgetId = null },
                        onAddProgress = { delta ->
                            viewModel.addReadingStreakProgress(streakWidget, delta)
                        },
                        onLaunchReader = { pkg ->
                            viewModel.appRepo.launchApp(pkg)
                        },
                        onOpenSettings = { widgetToConfigure = streakWidget }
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

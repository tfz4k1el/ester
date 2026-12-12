package com.eink.launcher

import android.app.Activity
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.PowerManager
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.components.EInkStatusBanner
import com.eink.launcher.ui.components.LocalStatusBanner
import com.eink.launcher.ui.components.StatusBannerState
import com.eink.launcher.ui.dialogs.CurrentlyReadingSettingsDialog
import com.eink.launcher.ui.dialogs.EsterMenuDialog
import com.eink.launcher.ui.dialogs.GridSettingsDialog
import com.eink.launcher.ui.dialogs.HabitCheckInDialog
import com.eink.launcher.ui.dialogs.HabitSettingsDialog
import com.eink.launcher.ui.dialogs.ImageGalleryPickerDialog
import com.eink.launcher.ui.dialogs.LauncherSettingsDialog
import com.eink.launcher.ui.dialogs.NewHabitOrStreakPromptDialog
import com.eink.launcher.ui.dialogs.PhotoSettingsDialog
import com.eink.launcher.ui.dialogs.PresetsDialog
import com.eink.launcher.ui.dialogs.QuickTileSettingsDialog
import com.eink.launcher.ui.dialogs.ReadingStreakActionDialog
import com.eink.launcher.ui.dialogs.ReadingStreakSettingsDialog
import com.eink.launcher.ui.dialogs.StreakActionDialog
import com.eink.launcher.ui.dialogs.StreakSettingsDialog
import com.eink.launcher.ui.dialogs.WeatherSettingsDialog
import com.eink.launcher.ui.dialogs.WidgetSpanDialog
import com.eink.launcher.ui.screens.AddWidgetScreen
import com.eink.launcher.ui.screens.AppDrawerDialog
import com.eink.launcher.ui.screens.DesktopScreen
import com.eink.launcher.ui.theme.EInkTheme
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var hasAnyOverlayOpen = false
    private var isFirstStart = true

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

    private val imageGetContentLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.handlePickedImageUri(uri)
        } else {
            viewModel.clearImagePickerTarget()
        }
    }

    private val imageOpenDocFallbackLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.handlePickedImageUri(uri)
        } else {
            viewModel.clearImagePickerTarget()
        }
    }

    private val imagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.openInAppGalleryPicker()
        } else {
            launchSystemImagePicker()
        }
    }

    private val backupExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.exportDatabaseBackup(uri)
        }
    }

    private val backupRestoreLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.restoreDatabaseBackup(uri)
        }
    }

    private fun beginImagePick(target: ImagePickerTarget) {
        viewModel.startImagePicker(target)
        if (viewModel.appRepo.hasImageReadPermission()) {
            viewModel.openInAppGalleryPicker()
        } else {
            runCatching { imagePermissionLauncher.launch(viewModel.appRepo.imageReadPermissionName()) }
                .onFailure { launchSystemImagePicker() }
        }
    }

    private fun launchSystemImagePicker() {
        viewModel.dismissInAppGalleryPicker(clearTarget = false)
        runCatching { imageGetContentLauncher.launch("image/*") }
            .onFailure {
                runCatching { imageOpenDocFallbackLauncher.launch(arrayOf("image/*")) }
            }
    }

    private val systemStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            viewModel.refreshStatus()
        }
    }

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            viewModel.refreshAfterPackageChange()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBarVisibility(hideStatusBar = !viewModel.uiState.value.layout.grid.showCustomStatusBar)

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
            val pickedPhotoEvent by viewModel.pickedPhotoEvent.collectAsState()
            val showWallpaperAndGrid by viewModel.showWallpaperAndGrid.collectAsState()
            val configuringWidgetId by viewModel.configuringWidgetId.collectAsState()
            val showGalleryPicker by viewModel.showGalleryPicker.collectAsState()
            val deviceImages by viewModel.deviceImages.collectAsState()

            val bannerState = state.statusMessage?.let { msg ->
                StatusBannerState(
                    message = msg,
                    isAccessibilityPrompt = state.statusActionAccessibility,
                    onTap = {
                        val openAcc = state.statusActionAccessibility
                        viewModel.clearStatusMessage()
                        if (openAcc) {
                            viewModel.appRepo.openAccessibilitySettings()
                        }
                    }
                )
            }

            EInkTheme(settings = state.layout.themeSettings) {
                CompositionLocalProvider(LocalStatusBanner provides bannerState) {
                var showAllApps by rememberSaveable { mutableStateOf(false) }
                var showEsterMenu by rememberSaveable { mutableStateOf(false) }
                var showLauncherSettings by rememberSaveable { mutableStateOf(false) }
                var showAddWidgets by rememberSaveable { mutableStateOf(false) }
                var showPresets by rememberSaveable { mutableStateOf(false) }

                var pendingNamePromptType by remember { mutableStateOf<WidgetType?>(null) }
                var editingPlacementWidget by remember { mutableStateOf<WidgetItem?>(null) }
                var habitCheckInWidgetId by remember { mutableStateOf<String?>(null) }
                var streakActionWidgetId by remember { mutableStateOf<String?>(null) }
                var customStreakActionWidgetId by remember { mutableStateOf<String?>(null) }

                val widgetToConfigure = configuringWidgetId?.let { viewModel.findWidgetOrDraftById(it) }

                hasAnyOverlayOpen = showAllApps ||
                    showEsterMenu ||
                    showLauncherSettings ||
                    showAddWidgets ||
                    showPresets ||
                    showWallpaperAndGrid ||
                    showGalleryPicker ||
                    pendingNamePromptType != null ||
                    pendingNewPlacement != null ||
                    editingPlacementWidget != null ||
                    widgetToConfigure != null ||
                    habitCheckInWidgetId != null ||
                    streakActionWidgetId != null ||
                    customStreakActionWidgetId != null

                LaunchedEffect(state.flashOverlay) {
                    window.decorView.postInvalidate()
                }

                val showStatusBar = state.layout.grid.showCustomStatusBar
                LaunchedEffect(showStatusBar) {
                    applySystemBarVisibility(hideStatusBar = !showStatusBar)
                }

                LaunchedEffect(pendingBind) {
                    when (val pending = pendingBind) {
                        is PendingAndroidBind.BindNeeded -> {
                            val intent = viewModel.hostManager.createBindIntent(
                                pending.appWidgetId,
                                pending.provider.providerInfo.provider,
                                pending.provider.providerInfo.profile
                            )
                            runCatching { bindWidgetLauncher.launch(intent) }
                                .onFailure { viewModel.onAndroidBindResult(false) }
                        }
                        is PendingAndroidBind.ConfigureNeeded -> {
                            launchAndroidWidgetConfigure(
                                pending.widget.appWidgetId,
                                pending.configureComponent
                            )
                        }
                        null -> Unit
                    }
                }

                val transparentWidgets = state.layout.themeSettings.transparentWidgetBackground
                val appsByPkg = remember(state.apps) { state.apps.associateBy { it.packageName } }
                val rootInsetsMod = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .let { if (showStatusBar) it.statusBarsPadding() else it }

                Box(modifier = rootInsetsMod) {
                    DesktopScreen(
                        grid = state.layout.grid,
                        widgets = state.layout.widgets,
                        weatherDataMap = state.weatherDataMap,
                        quickTileStatusMap = state.quickTileStatusMap,
                        wallpaper = state.layout.wallpaper,
                        showAppLabels = state.layout.themeSettings.showAppLabels,
                        transparentWidgets = transparentWidgets,
                        deviceStatus = state.deviceStatus,
                        currentPage = state.currentPage,
                        flashOverlay = state.flashOverlay,
                        hostManager = viewModel.hostManager,
                        appIconLoader = { pkg ->
                            val entry = appsByPkg[pkg]
                            viewModel.iconManager.loadAppIcon(
                                packageName = pkg,
                                activityName = entry?.activityName.orEmpty()
                            )
                        },
                        onPageChange = { viewModel.setPage(it) },
                        onRefreshAll = { viewModel.refreshAllWidgetData(triggerFlash = true) },
                        onOpenEsterMenu = {
                            viewModel.refreshStatus()
                            showEsterMenu = true
                        },
                        onSwipeDown = { preferControlPanel ->
                            val isStatusBarVisible = ViewCompat.getRootWindowInsets(window.decorView)
                                ?.isVisible(WindowInsetsCompat.Type.statusBars())
                                ?: showStatusBar
                            viewModel.handleDesktopSwipeDown(
                                preferControlPanel = preferControlPanel,
                                statusBarHidden = !isStatusBarVisible
                            )
                        },
                        onOpenMenu = {
                            viewModel.reloadAppsAndProviders()
                            showAllApps = true
                        },
                        onOpenAddWidget = {
                            viewModel.reloadAppsAndProviders()
                            showAddWidgets = true
                        },
                        onWidgetTap = { widget ->
                            when (widget.type) {
                                WidgetType.PHOTO -> {
                                    if (!viewModel.cyclePhotoWidget(widget)) {
                                        viewModel.setConfiguringWidgetId(widget.id)
                                    }
                                }
                                WidgetType.HABIT_TRACKER -> habitCheckInWidgetId = widget.id
                                WidgetType.READING_STREAK -> streakActionWidgetId = widget.id
                                WidgetType.STREAK -> customStreakActionWidgetId = widget.id
                                WidgetType.CURRENTLY_READING -> viewModel.handleCurrentlyReadingTap(widget)
                                else -> viewModel.handleStandardWidgetTap(widget)
                            }
                        },
                        onWidgetLongPress = { widget ->
                            editingPlacementWidget = widget
                        },
                        onHabitStatusChange = { widget, status ->
                            viewModel.setHabitStatus(widget, LocalDate.now(), status)
                        }
                    )

                if (showAllApps) {
                    BackHandler { showAllApps = false }
                    AppDrawerDialog(
                        apps = state.apps,
                        hiddenPackages = state.layout.hiddenPackages,
                        viewMode = state.layout.drawerViewMode,
                        onToggleViewMode = { viewModel.toggleDrawerViewMode() },
                        iconLoader = { app ->
                            viewModel.iconManager.loadAppIcon(
                                packageName = app.packageName,
                                activityName = app.activityName
                            )
                        },
                        onDismiss = { showAllApps = false },
                        onLaunchApp = { viewModel.launchAppWithFeedback(it.packageName, it.activityName) },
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
                        onOpenWallpaperAndGrid = { viewModel.setShowWallpaperAndGrid(true) },
                        onOpenPresets = { showPresets = true },
                        onOpenDefaultHomeApp = {
                            viewModel.appRepo.openDefaultAppsSettings()
                        }
                    )
                }

                if (showPresets) {
                    PresetsDialog(
                        onApplyPreset = { preset ->
                            viewModel.applyPreset(preset)
                        },
                        onDismiss = { showPresets = false }
                    )
                }

                if (showLauncherSettings) {
                    BackHandler { showLauncherSettings = false }
                    LauncherSettingsDialog(
                        headerTitle = state.layout.grid.pageHeaderTitle,
                        pageIndicatorStyle = state.layout.grid.pageIndicatorStyle,
                        showStatusBar = state.layout.grid.showCustomStatusBar,
                        themeSettings = state.layout.themeSettings,
                        onDismiss = { showLauncherSettings = false },
                        onRequestAddFont = {
                            fontPickerLauncher.launch(arrayOf("*/*"))
                        },
                        onRemoveCustomFont = { viewModel.removeCustomFont(it) },
                        onOpenRepo = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/tfz4k1el/ester"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                            runCatching { startActivity(intent) }
                                .onFailure { viewModel.showMessage("No browser app found (github.com/tfz4k1el/ester)") }
                        },
                        onReportBug = {
                            val subject = Uri.encode("ester v${BuildConfig.VERSION_NAME} Bug Report")
                            val intent = Intent(
                                Intent.ACTION_SENDTO,
                                Uri.parse("mailto:hafizyoosuf710@gmail.com?subject=$subject")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                            runCatching { startActivity(intent) }
                                .onFailure { viewModel.showMessage("No email app found — report issues at github.com/tfz4k1el/ester") }
                        },
                        dbSummary = state.dbSummary,
                        hasAllFilesAccess = state.hasAllFilesAccess,
                        hasUsageStatsAccess = state.hasUsageStatsAccess,
                        onGrantAllFilesAccess = { viewModel.appRepo.openAllFilesAccessSettings() },
                        onGrantUsageStatsAccess = { viewModel.appRepo.openUsageAccessSettings() },
                        onBackupDatabase = {
                            backupExportLauncher.launch("ester_backup_${LocalDate.now()}.db")
                        },
                        onRestoreDatabase = {
                            backupRestoreLauncher.launch(arrayOf("application/octet-stream", "application/x-sqlite3", "*/*"))
                        },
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
                                activityName = app.activityName
                            )
                        },
                        widgetPreviewLoader = { provider ->
                            viewModel.iconManager.loadWidgetPreview(provider.providerInfo)
                        },
                        onDismiss = { showAddWidgets = false },
                        onSelectBuiltIn = { type ->
                            showAddWidgets = false
                            if (type == WidgetType.HABIT_TRACKER || type == WidgetType.STREAK) {
                                pendingNamePromptType = type
                            } else {
                                viewModel.prepareDraftBuiltInWidget(type)
                            }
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
                        widgets = state.layout.widgets,
                        onDismiss = { viewModel.setShowWallpaperAndGrid(false) },
                        onPickWallpaper = { beginImagePick(ImagePickerTarget.Wallpaper) },
                        onClearWallpaper = { viewModel.clearWallpaper() },
                        onSave = { newGrid, newWallpaper ->
                            viewModel.updateGridAndWallpaper(newGrid, newWallpaper)
                            viewModel.setShowWallpaperAndGrid(false)
                        },
                        onResetDefaults = {
                            viewModel.resetToDefaultLayout()
                            viewModel.setShowWallpaperAndGrid(false)
                        }
                    )
                }

                val promptType = pendingNamePromptType
                if (promptType != null) {
                    NewHabitOrStreakPromptDialog(
                        widgetType = promptType,
                        onDismiss = { pendingNamePromptType = null },
                        onConfirm = { customName, customTarget ->
                            pendingNamePromptType = null
                            viewModel.prepareDraftBuiltInWidget(
                                type = promptType,
                                customName = customName,
                                customTargetDays = customTarget
                            )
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
                        defaultTransparent = transparentWidgets,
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
                            if (isAddingNew) {
                                viewModel.updatePendingDraftPlacement(target)
                            } else {
                                editingPlacementWidget = null
                            }
                            viewModel.setConfiguringWidgetId(target.id)
                        },
                        onConfigureAndroidWidget = { target ->
                            if (isAddingNew) {
                                viewModel.commitDraftWidget(target)
                            } else {
                                if (target != editingPlacementWidget) {
                                    viewModel.updateWidgetPlacement(target)
                                }
                                editingPlacementWidget = null
                                val cfg = viewModel.hostManager.getProviderInfo(target.appWidgetId)?.configure
                                if (cfg != null) {
                                    launchAndroidWidgetConfigure(target.appWidgetId, cfg)
                                }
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
                        viewModel.setConfiguringWidgetId(null)
                    }
                    when (cfgTarget.type) {
                        WidgetType.WEATHER -> WeatherSettingsDialog(
                            widget = cfgTarget,
                            onSearchCity = { q -> viewModel.searchWeatherCity(q) },
                            onDismiss = { viewModel.setConfiguringWidgetId(null) },
                            onSave = saveConfig
                        )
                        WidgetType.PHOTO -> PhotoSettingsDialog(
                            widget = cfgTarget,
                            pickedPhotoPath = pickedPhotoEvent?.takeIf { it.widgetId == cfgTarget.id }?.filePath,
                            onConsumePickedPhoto = { viewModel.consumePickedPhotoEvent() },
                            onAddPhotoFromPicker = {
                                beginImagePick(ImagePickerTarget.PhotoWidget(cfgTarget.id))
                            },
                            onCleanupRemovedPhotos = { removed -> viewModel.deleteTempFiles(removed) },
                            onDismiss = { viewModel.setConfiguringWidgetId(null) },
                            onSave = saveConfig
                        )
                        WidgetType.HABIT_TRACKER -> HabitSettingsDialog(
                            widget = cfgTarget,
                            onDismiss = { viewModel.setConfiguringWidgetId(null) },
                            onSave = saveConfig
                        )
                        WidgetType.QUICK_TILE -> QuickTileSettingsDialog(
                            widget = cfgTarget,
                            onDismiss = { viewModel.setConfiguringWidgetId(null) },
                            onSave = saveConfig
                        )
                        WidgetType.READING_STREAK -> ReadingStreakSettingsDialog(
                            widget = cfgTarget,
                            installedApps = state.apps,
                            hasAllFilesAccess = state.hasAllFilesAccess,
                            hasUsageStatsAccess = state.hasUsageStatsAccess,
                            onGrantAllFilesAccess = { viewModel.appRepo.openAllFilesAccessSettings() },
                            onGrantUsageStatsAccess = { viewModel.appRepo.openUsageAccessSettings() },
                            onSyncNow = { viewModel.syncReaderData(showFeedback = true) },
                            onDismiss = { viewModel.setConfiguringWidgetId(null) },
                            onSave = saveConfig
                        )
                        WidgetType.STREAK -> StreakSettingsDialog(
                            widget = cfgTarget,
                            onDismiss = { viewModel.setConfiguringWidgetId(null) },
                            onSave = saveConfig
                        )
                        WidgetType.CURRENTLY_READING -> CurrentlyReadingSettingsDialog(
                            widget = cfgTarget,
                            pickedCoverPath = pickedPhotoEvent?.takeIf { it.widgetId == cfgTarget.id }?.filePath,
                            hasAllFilesAccess = state.hasAllFilesAccess,
                            onGrantAllFilesAccess = { viewModel.appRepo.openAllFilesAccessSettings() },
                            onSyncNow = { viewModel.syncReaderData(showFeedback = true) },
                            onConsumePickedCover = { viewModel.consumePickedPhotoEvent() },
                            onPickCoverFromGallery = {
                                beginImagePick(ImagePickerTarget.BookCover(cfgTarget.id))
                            },
                            onCleanupRemovedCovers = { removed -> viewModel.deleteTempFiles(removed) },
                            onDismiss = { viewModel.setConfiguringWidgetId(null) },
                            onSave = saveConfig
                        )
                        else -> viewModel.setConfiguringWidgetId(null)
                    }
                }

                val habitWidget = habitCheckInWidgetId?.let { id ->
                    state.layout.widgets.find { it.id == id }
                }
                if (habitWidget != null) {
                    HabitCheckInDialog(
                        widget = habitWidget,
                        onDismiss = { habitCheckInWidgetId = null },
                        onOpenSettings = { viewModel.setConfiguringWidgetId(habitWidget.id) },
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
                        defaultReaderPackage = state.installedReaderPackage,
                        defaultReaderLabel = state.installedReaderLabel,
                        hasAllFilesAccess = state.hasAllFilesAccess,
                        hasUsageStatsAccess = state.hasUsageStatsAccess,
                        onGrantAllFilesAccess = { viewModel.appRepo.openAllFilesAccessSettings() },
                        onGrantUsageStatsAccess = { viewModel.appRepo.openUsageAccessSettings() },
                        onSyncNow = { viewModel.syncReaderData(showFeedback = true) },
                        onDismiss = { streakActionWidgetId = null },
                        onAddProgress = { delta ->
                            viewModel.addReadingStreakProgress(streakWidget, delta)
                        },
                        onLaunchReader = { pkg ->
                            viewModel.launchAppWithFeedback(pkg)
                        },
                        onOpenSettings = { viewModel.setConfiguringWidgetId(streakWidget.id) }
                    )
                }

                val customStreakWidget = customStreakActionWidgetId?.let { id ->
                    state.layout.widgets.find { it.id == id }
                }
                if (customStreakWidget != null) {
                    StreakActionDialog(
                        widget = customStreakWidget,
                        onDismiss = { customStreakActionWidgetId = null },
                        onAdjustDays = { entryId, delta ->
                            viewModel.adjustStreakDays(customStreakWidget, entryId, delta)
                        },
                        onOpenSettings = { viewModel.setConfiguringWidgetId(customStreakWidget.id) }
                    )
                }

                if (showGalleryPicker) {
                    ImageGalleryPickerDialog(
                        images = deviceImages,
                        onSelectImage = { entry ->
                            viewModel.handlePickedImageUri(entry.uri)
                        },
                        onBrowseSystemFiles = {
                            launchSystemImagePicker()
                        },
                        onDismiss = { viewModel.dismissInAppGalleryPicker() }
                    )
                }

                if (bannerState != null) {
                    EInkStatusBanner(
                        state = bannerState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp)
                    )
                }
                }
                }
            }
        }
    }

    private fun launchAndroidWidgetConfigure(appWidgetId: Int, configureComponent: ComponentName) {
        val launchedViaHost = runCatching {
            viewModel.hostManager.host.startAppWidgetConfigureActivityForResult(
                this,
                appWidgetId,
                0,
                REQUEST_CONFIGURE_WIDGET,
                null
            )
            true
        }.getOrDefault(false)
        if (!launchedViaHost) {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = configureComponent
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            runCatching { configureWidgetLauncher.launch(intent) }
                .onFailure { viewModel.clearPendingBind() }
        }
    }

    @Suppress("DEPRECATION")
    @Deprecated("Required for AppWidgetHost.startAppWidgetConfigureActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIGURE_WIDGET) {
            viewModel.onAndroidConfigureFinished()
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.startWidgetHost()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            @Suppress("DEPRECATION")
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
        }
        ContextCompat.registerReceiver(this, systemStatusReceiver, filter, ContextCompat.RECEIVER_EXPORTED)

        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, packageChangeReceiver, pkgFilter, ContextCompat.RECEIVER_EXPORTED)

        if (isFirstStart) {
            isFirstStart = false
            viewModel.refreshStatus()
            viewModel.refreshWeatherOnly()
        } else {
            viewModel.refreshStatus()
            viewModel.reloadAppsAndProviders()
            viewModel.refreshAllWidgetData()
        }
    }

    override fun onStop() {
        super.onStop()
        runCatching { unregisterReceiver(systemStatusReceiver) }
        runCatching { unregisterReceiver(packageChangeReceiver) }
        viewModel.stopWidgetHost()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (hasAnyOverlayOpen) return super.onKeyDown(keyCode, event)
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applySystemBarVisibility(hideStatusBar = !viewModel.uiState.value.layout.grid.showCustomStatusBar)
            viewModel.refreshStatus()
        }
    }

    private fun applySystemBarVisibility(hideStatusBar: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (hideStatusBar) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    companion object {
        private const val REQUEST_CONFIGURE_WIDGET = 4102
    }
}

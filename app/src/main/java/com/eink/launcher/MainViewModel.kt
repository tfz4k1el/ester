package com.eink.launcher

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eink.launcher.data.AppIconManager
import com.eink.launcher.data.AppRepository
import com.eink.launcher.data.DeviceImageEntry
import com.eink.launcher.data.GeoCityResult
import com.eink.launcher.data.InstalledWidgetProvider
import com.eink.launcher.data.JsonWidgetEngine
import com.eink.launcher.data.LayoutRepository
import com.eink.launcher.data.QuickTileHelper
import com.eink.launcher.data.WeatherRepository
import com.eink.launcher.data.WidgetHostManager
import com.eink.launcher.data.WidgetJsonTemplates
import com.eink.launcher.data.WidgetPushBus
import com.eink.launcher.domain.GridSolver
import com.eink.launcher.domain.PlacementResult
import com.eink.launcher.model.AppDrawerViewMode
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.CustomFontEntry
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.IconPackInfo
import com.eink.launcher.model.LauncherThemeSettings
import com.eink.launcher.model.PageIndicatorStyle
import com.eink.launcher.model.PersistedLauncherData
import com.eink.launcher.model.PhotoConfig
import com.eink.launcher.model.QuickTileConfig
import com.eink.launcher.model.QuickTileStatus
import com.eink.launcher.model.QuickTileType
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.WallpaperConfig
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherData
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

data class PickedPhotoResult(
    val widgetId: String,
    val filePath: String
)

data class PickedFileResult(
    val widgetId: String,
    val uriString: String
)

sealed class ImagePickerTarget {
    data object Wallpaper : ImagePickerTarget()
    data class PhotoWidget(val widgetId: String) : ImagePickerTarget()
    data class BookCover(val widgetId: String) : ImagePickerTarget()
}

sealed class PendingAndroidBind {
    data class BindNeeded(
        val appWidgetId: Int,
        val provider: InstalledWidgetProvider,
        val page: Int,
        val col: Int,
        val row: Int
    ) : PendingAndroidBind()

    data class ConfigureNeeded(
        val widget: WidgetItem,
        val configureComponent: ComponentName
    ) : PendingAndroidBind()
}

data class LauncherUiState(
    val layout: PersistedLauncherData = LayoutRepository.defaultData(),
    val currentPage: Int = 0,
    val deviceStatus: DeviceStatus = DeviceStatus(),
    val apps: List<AppEntry> = emptyList(),
    val androidProviders: List<InstalledWidgetProvider> = emptyList(),
    val iconPacks: List<IconPackInfo> = emptyList(),
    val isDefaultHome: Boolean = false,
    val widgetDataMap: Map<String, WidgetDataState> = emptyMap(),
    val weatherDataMap: Map<String, WeatherData> = emptyMap(),
    val quickTileStatusMap: Map<QuickTileType, QuickTileStatus> = emptyMap(),
    val flashOverlay: Boolean = false,
    val statusMessage: String? = null,
    val statusActionAccessibility: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val layoutRepo = LayoutRepository(application)
    val jsonEngine = JsonWidgetEngine(application)
    val appRepo = AppRepository(application)
    val hostManager = WidgetHostManager(application)
    val iconManager = AppIconManager(application)
    val weatherRepo = WeatherRepository(application)

    private val _uiState = MutableStateFlow(LauncherUiState(layout = layoutRepo.load()))
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private val _pendingBind = MutableStateFlow<PendingAndroidBind?>(null)
    val pendingBind: StateFlow<PendingAndroidBind?> = _pendingBind.asStateFlow()

    private val _pendingNewPlacement = MutableStateFlow<WidgetItem?>(null)
    val pendingNewPlacement: StateFlow<WidgetItem?> = _pendingNewPlacement.asStateFlow()

    private val _pickedPhotoEvent = MutableStateFlow<PickedPhotoResult?>(null)
    val pickedPhotoEvent: StateFlow<PickedPhotoResult?> = _pickedPhotoEvent.asStateFlow()

    private val _pickedFileEvent = MutableStateFlow<PickedFileResult?>(null)
    val pickedFileEvent: StateFlow<PickedFileResult?> = _pickedFileEvent.asStateFlow()

    private val _showWallpaperAndGrid = MutableStateFlow(false)
    val showWallpaperAndGrid: StateFlow<Boolean> = _showWallpaperAndGrid.asStateFlow()

    private val _configuringWidgetId = MutableStateFlow<String?>(null)
    val configuringWidgetId: StateFlow<String?> = _configuringWidgetId.asStateFlow()

    private val _activeImageTarget = MutableStateFlow<ImagePickerTarget?>(null)
    val activeImageTarget: StateFlow<ImagePickerTarget?> = _activeImageTarget.asStateFlow()

    private val _showGalleryPicker = MutableStateFlow(false)
    val showGalleryPicker: StateFlow<Boolean> = _showGalleryPicker.asStateFlow()

    private val _deviceImages = MutableStateFlow<List<DeviceImageEntry>>(emptyList())
    val deviceImages: StateFlow<List<DeviceImageEntry>> = _deviceImages.asStateFlow()

    var activePickerWidgetId: String? = null
    private var refreshAllJob: Job? = null
    private var reloadAppsJob: Job? = null

    init {
        val activeAndroidIds = _uiState.value.layout.widgets
            .filter { it.type == WidgetType.ANDROID_WIDGET && it.appWidgetId >= 0 }
            .map { it.appWidgetId }
            .toSet()
        hostManager.cleanupOrphanedIds(activeAndroidIds)
        refreshStatus()
        reloadAppsAndProviders()
        loadCachedWeather()
        viewModelScope.launch {
            WidgetPushBus.updates.collect { widgetId ->
                val widget = _uiState.value.layout.widgets.find { it.id == widgetId } ?: return@collect
                val updated = jsonEngine.loadWidgetData(widget)
                _uiState.update { state ->
                    state.copy(widgetDataMap = state.widgetDataMap + (widgetId to updated))
                }
                if (widget.type == WidgetType.WEATHER) {
                    val cfg = widget.weatherConfig ?: WeatherConfig()
                    val parsedWeather = parseExternalWeatherData(updated, cfg)
                    _uiState.update { state ->
                        state.copy(weatherDataMap = state.weatherDataMap + (widgetId to parsedWeather))
                    }
                }
            }
        }
    }

    fun startWidgetHost() = hostManager.startListening()
    fun stopWidgetHost() = hostManager.stopListening()

    fun refreshStatus() {
        val status = appRepo.readDeviceStatus()
        val tileStatuses = QuickTileHelper.readAllStatuses(getApplication())
        val isHome = appRepo.isDefaultLauncher()
        _uiState.update {
            it.copy(
                deviceStatus = status,
                quickTileStatusMap = tileStatuses,
                isDefaultHome = isHome
            )
        }
    }

    fun reloadAppsAndProviders() {
        reloadAppsJob?.cancel()
        reloadAppsJob = viewModelScope.launch(Dispatchers.IO) {
            val grid = _uiState.value.layout.grid
            val apps = appRepo.loadLaunchableApps()
            val providers = hostManager.getInstalledProviders(grid.columns, grid.rows)
            val packs = iconManager.getInstalledIconPacks()
            val isHome = appRepo.isDefaultLauncher()
            _uiState.update {
                it.copy(
                    apps = apps,
                    androidProviders = providers,
                    iconPacks = packs,
                    isDefaultHome = isHome
                )
            }
        }
    }

    private fun loadCachedWeather() {
        val weatherWidgets = _uiState.value.layout.widgets.filter { it.type == WidgetType.WEATHER }
        val cachedMap = mutableMapOf<String, WeatherData>()
        for (w in weatherWidgets) {
            val cfg = w.weatherConfig ?: WeatherConfig()
            weatherRepo.loadCached(w.id)
                ?.takeIf { it.locationName.equals(cfg.locationName, ignoreCase = true) }
                ?.let { cachedMap[w.id] = it }
        }
        if (cachedMap.isNotEmpty()) {
            _uiState.update { it.copy(weatherDataMap = it.weatherDataMap + cachedMap) }
        }
    }

    fun refreshAllWidgetData(triggerFlash: Boolean = false) {
        refreshAllJob?.cancel()
        refreshAllJob = viewModelScope.launch {
            if (triggerFlash) {
                _uiState.update { it.copy(flashOverlay = true) }
                delay(160L)
                _uiState.update { it.copy(flashOverlay = false) }
            }
            refreshStatus()
            val widgets = _uiState.value.layout.widgets
            val validIds = widgets.map { it.id }.toSet()

            val loadedDataPairs = coroutineScope {
                widgets.filter { it.dataSourceType != DataSourceType.NONE }
                    .map { w -> async(Dispatchers.IO) { w.id to jsonEngine.loadWidgetData(w) } }
                    .awaitAll()
            }
            val loadedDataMap = loadedDataPairs.toMap()

            _uiState.update { state ->
                val filteredExisting = state.widgetDataMap.filterKeys { it in validIds }
                state.copy(widgetDataMap = filteredExisting + loadedDataMap)
            }

            val weatherResults = coroutineScope {
                widgets.filter { it.type == WidgetType.WEATHER }
                    .map { w ->
                        async(Dispatchers.IO) {
                            val cfg = w.weatherConfig ?: WeatherConfig()
                            val weather = if (w.dataSourceType in EXTERNAL_DATA_SOURCES) {
                                val dataState = loadedDataMap[w.id] ?: jsonEngine.loadWidgetData(w)
                                parseExternalWeatherData(dataState, cfg)
                            } else {
                                weatherRepo.fetchWeather(w.id, cfg)
                            }
                            w.id to weather
                        }
                    }
                    .awaitAll()
            }.toMap()

            _uiState.update { state ->
                val filteredWeather = state.weatherDataMap.filterKeys { it in validIds }
                state.copy(weatherDataMap = filteredWeather + weatherResults)
            }
        }
    }

    fun refreshSingleWidget(widget: WidgetItem) {
        viewModelScope.launch {
            var dataState: WidgetDataState? = null
            if (widget.dataSourceType != DataSourceType.NONE) {
                val loaded = jsonEngine.loadWidgetData(widget)
                dataState = loaded
                _uiState.update { it.copy(widgetDataMap = it.widgetDataMap + (widget.id to loaded)) }
            }
            if (widget.type == WidgetType.WEATHER) {
                val cfg = widget.weatherConfig ?: WeatherConfig()
                val weather = if (widget.dataSourceType in EXTERNAL_DATA_SOURCES) {
                    val ds = dataState ?: jsonEngine.loadWidgetData(widget)
                    parseExternalWeatherData(ds, cfg)
                } else {
                    weatherRepo.fetchWeather(widget.id, cfg)
                }
                _uiState.update { it.copy(weatherDataMap = it.weatherDataMap + (widget.id to weather)) }
            }
            if (widget.type == WidgetType.QUICK_TILE) {
                refreshStatus()
            }
        }
    }

    private fun parseExternalWeatherData(dataState: WidgetDataState, cfg: WeatherConfig): WeatherData {
        if (dataState.error != null) {
            return WeatherData(locationName = cfg.locationName, error = dataState.error)
        }
        return weatherRepo.parseExternalWeatherJson(dataState.rawJson, cfg.locationName)
            ?: WeatherData(locationName = cfg.locationName, error = "Invalid weather JSON")
    }

    fun setPage(page: Int) {
        val maxPage = (_uiState.value.layout.grid.pageCount - 1).coerceAtLeast(0)
        _uiState.update { it.copy(currentPage = page.coerceIn(0, maxPage)) }
    }

    fun flipPage(delta: Int) {
        setPage(_uiState.value.currentPage + delta)
    }

    fun toggleDrawerViewMode() {
        val current = _uiState.value.layout
        val next = if (current.drawerViewMode == AppDrawerViewMode.LIST) {
            AppDrawerViewMode.GRID
        } else {
            AppDrawerViewMode.LIST
        }
        saveLayout(current.copy(drawerViewMode = next))
    }

    fun updateWidgetPlacement(updated: WidgetItem) {
        val currentLayout = _uiState.value.layout
        when (val res = GridSolver.validatePlacement(
            updated,
            currentLayout.widgets,
            currentLayout.grid.columns,
            currentLayout.grid.rows
        )) {
            is PlacementResult.Valid -> {
                val exists = currentLayout.widgets.any { it.id == res.item.id }
                val newWidgets = if (exists) {
                    currentLayout.widgets.map { if (it.id == res.item.id) res.item else it }
                } else {
                    currentLayout.widgets + res.item
                }
                saveLayout(currentLayout.copy(widgets = newWidgets))
                setPage(res.item.page)
                refreshSingleWidget(res.item)
            }
            is PlacementResult.Invalid -> showMessage(res.reason)
        }
    }

    fun updateWidgetConfig(updated: WidgetItem) {
        if (_pendingNewPlacement.value?.id == updated.id) {
            _pendingNewPlacement.value = updated
            return
        }
        val currentLayout = _uiState.value.layout
        if (currentLayout.widgets.none { it.id == updated.id }) return
        val newWidgets = currentLayout.widgets.map { if (it.id == updated.id) updated else it }
        saveLayout(currentLayout.copy(widgets = newWidgets))
        refreshSingleWidget(updated)
    }

    fun removeWidget(widget: WidgetItem) {
        if (widget.type == WidgetType.ANDROID_WIDGET && widget.appWidgetId >= 0) {
            hostManager.deleteId(widget.appWidgetId)
        }
        val currentLayout = _uiState.value.layout
        val newWidgets = currentLayout.widgets.filterNot { it.id == widget.id }
        saveLayout(currentLayout.copy(widgets = newWidgets))
        cleanupUnusedPhotoFiles(newWidgets)
    }

    fun prepareDraftBuiltInWidget(type: WidgetType): WidgetItem? {
        val layout = _uiState.value.layout
        val spanC = type.defaultColSpan.coerceAtMost(layout.grid.columns)
        val spanR = type.defaultRowSpan.coerceAtMost(layout.grid.rows)
        var effectiveSpanC = spanC
        var effectiveSpanR = spanR
        val slot = GridSolver.findFreeSlotAcrossPages(
            colSpan = spanC,
            rowSpan = spanR,
            preferredPage = _uiState.value.currentPage,
            pageCount = layout.grid.pageCount,
            allWidgets = layout.widgets,
            gridCols = layout.grid.columns,
            gridRows = layout.grid.rows
        ) ?: run {
            effectiveSpanC = 1
            effectiveSpanR = 1
            GridSolver.findFreeSlotAcrossPages(
                colSpan = 1,
                rowSpan = 1,
                preferredPage = _uiState.value.currentPage,
                pageCount = layout.grid.pageCount,
                allWidgets = layout.widgets,
                gridCols = layout.grid.columns,
                gridRows = layout.grid.rows
            )
        }
        if (slot == null) {
            showMessage("No free grid space. Add pages in Wallpaper & grid or remove a widget.")
            return null
        }

        val (dsType, sampleJson) = when (type) {
            WidgetType.JSON_CARD -> DataSourceType.INLINE_JSON to WidgetJsonTemplates.MINIMAL_CARD_SAMPLE
            else -> DataSourceType.NONE to ""
        }
        val draft = WidgetItem(
            id = "w_${UUID.randomUUID().toString().take(8)}",
            page = slot.first,
            col = slot.second,
            row = slot.third,
            colSpan = effectiveSpanC,
            rowSpan = effectiveSpanR,
            type = type,
            title = type.displayName,
            dataSourceType = dsType,
            inlineJson = sampleJson,
            weatherConfig = if (type == WidgetType.WEATHER) WeatherConfig() else null,
            photoConfig = if (type == WidgetType.PHOTO) PhotoConfig() else null,
            habitConfig = if (type == WidgetType.HABIT_TRACKER) HabitConfig() else null,
            quickTileConfig = if (type == WidgetType.QUICK_TILE) QuickTileConfig() else null,
            readingStreakConfig = if (type == WidgetType.READING_STREAK) ReadingStreakConfig() else null,
            streakConfig = if (type == WidgetType.STREAK) StreakConfig() else null,
            currentlyReadingConfig = if (type == WidgetType.CURRENTLY_READING) CurrentlyReadingConfig() else null
        )
        _pendingNewPlacement.value = draft
        return draft
    }

    fun prepareDraftShortcut(app: AppEntry): WidgetItem? {
        val layout = _uiState.value.layout
        val slot = GridSolver.findFreeSlotAcrossPages(
            colSpan = 1,
            rowSpan = 1,
            preferredPage = _uiState.value.currentPage,
            pageCount = layout.grid.pageCount,
            allWidgets = layout.widgets,
            gridCols = layout.grid.columns,
            gridRows = layout.grid.rows
        )
        if (slot == null) {
            showMessage("No free grid cell available.")
            return null
        }
        val draft = WidgetItem(
            id = "app_${UUID.randomUUID().toString().take(8)}",
            page = slot.first,
            col = slot.second,
            row = slot.third,
            colSpan = 1,
            rowSpan = 1,
            type = WidgetType.APP_SHORTCUT,
            title = app.label,
            shortcutPackage = app.packageName
        )
        _pendingNewPlacement.value = draft
        return draft
    }

    fun commitDraftWidget(placed: WidgetItem) {
        _pendingNewPlacement.value = null
        updateWidgetPlacement(placed)
        if (placed.type == WidgetType.ANDROID_WIDGET && placed.appWidgetId >= 0) {
            val configureCmp = hostManager.getProviderInfo(placed.appWidgetId)?.configure
            if (configureCmp != null) {
                _pendingBind.value = PendingAndroidBind.ConfigureNeeded(placed, configureCmp)
            }
        }
    }

    fun cancelDraftWidget() {
        val draft = _pendingNewPlacement.value
        _pendingNewPlacement.value = null
        if (draft != null && draft.type == WidgetType.ANDROID_WIDGET && draft.appWidgetId >= 0) {
            hostManager.deleteId(draft.appWidgetId)
        }
    }

    fun startAddAndroidWidget(provider: InstalledWidgetProvider) {
        val layout = _uiState.value.layout
        val spanC = provider.minColsEstimate.coerceIn(1, layout.grid.columns)
        val spanR = provider.minRowsEstimate.coerceIn(1, layout.grid.rows)
        val slot = GridSolver.findFreeSlotAcrossPages(
            colSpan = spanC,
            rowSpan = spanR,
            preferredPage = _uiState.value.currentPage,
            pageCount = layout.grid.pageCount,
            allWidgets = layout.widgets,
            gridCols = layout.grid.columns,
            gridRows = layout.grid.rows
        ) ?: GridSolver.findFreeSlotAcrossPages(
            colSpan = 1,
            rowSpan = 1,
            preferredPage = _uiState.value.currentPage,
            pageCount = layout.grid.pageCount,
            allWidgets = layout.widgets,
            gridCols = layout.grid.columns,
            gridRows = layout.grid.rows
        )
        if (slot == null) {
            showMessage("No free grid space for widget.")
            return
        }
        val appWidgetId = hostManager.allocateId()
        val bound = hostManager.tryBind(appWidgetId, provider.providerInfo.provider)
        if (bound) {
            prepareBoundAndroidDraft(appWidgetId, provider, slot.first, slot.second, slot.third)
        } else {
            _pendingBind.value = PendingAndroidBind.BindNeeded(
                appWidgetId = appWidgetId,
                provider = provider,
                page = slot.first,
                col = slot.second,
                row = slot.third
            )
        }
    }

    fun onAndroidBindResult(granted: Boolean) {
        val pending = _pendingBind.value as? PendingAndroidBind.BindNeeded ?: return
        _pendingBind.value = null
        if (!granted) {
            hostManager.deleteId(pending.appWidgetId)
            showMessage("Widget permission declined.")
            return
        }
        prepareBoundAndroidDraft(pending.appWidgetId, pending.provider, pending.page, pending.col, pending.row)
    }

    private fun prepareBoundAndroidDraft(
        appWidgetId: Int,
        provider: InstalledWidgetProvider,
        page: Int,
        col: Int,
        row: Int
    ) {
        val layout = _uiState.value.layout
        val spanC = provider.minColsEstimate.coerceIn(1, layout.grid.columns)
        val spanR = provider.minRowsEstimate.coerceIn(1, layout.grid.rows)
        val canFit = GridSolver.findFirstFreeSlot(spanC, spanR, page, layout.widgets, layout.grid.columns, layout.grid.rows) != null
        val draft = WidgetItem(
            id = "aw_${appWidgetId}_${UUID.randomUUID().toString().take(4)}",
            page = page,
            col = col,
            row = row,
            colSpan = if (canFit) spanC else 1,
            rowSpan = if (canFit) spanR else 1,
            type = WidgetType.ANDROID_WIDGET,
            title = provider.label,
            appWidgetId = appWidgetId,
            androidProviderComponent = provider.providerInfo.provider.flattenToString()
        )
        _pendingNewPlacement.value = draft
    }

    fun onAndroidConfigureFinished() {
        _pendingBind.value = null
    }

    fun clearPendingBind() {
        _pendingBind.value = null
    }

    fun updateGridAndWallpaper(newGrid: GridConfig, newWallpaper: WallpaperConfig) {
        val current = _uiState.value.layout
        val normalizedWidgets = GridSolver.normalizeAllWidgets(
            widgets = current.widgets,
            gridCols = newGrid.columns,
            gridRows = newGrid.rows,
            pageCount = newGrid.pageCount
        )
        if (normalizedWidgets.size < current.widgets.size) {
            val overflow = current.widgets.size - normalizedWidgets.size
            saveLayout(current.copy(wallpaper = newWallpaper))
            showMessage("Cannot shrink grid: $overflow widget(s) won't fit. Add pages or remove widgets first.")
            return
        }
        val updated = current.copy(grid = newGrid, wallpaper = newWallpaper, widgets = normalizedWidgets)
        saveLayout(updated)
        setPage(_uiState.value.currentPage.coerceIn(0, (newGrid.pageCount - 1).coerceAtLeast(0)))
    }

    fun updateLauncherSettings(
        headerTitle: String,
        indicatorStyle: PageIndicatorStyle,
        showStatusBar: Boolean,
        themeSettings: LauncherThemeSettings
    ) {
        val current = _uiState.value.layout
        val updatedGrid = current.grid.copy(
            pageHeaderTitle = headerTitle.ifBlank { "Desktop" },
            pageIndicatorStyle = indicatorStyle,
            showCustomStatusBar = showStatusBar
        )
        saveLayout(current.copy(grid = updatedGrid, themeSettings = themeSettings))
    }

    fun addCustomFontFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val displayName = appRepo.queryDisplayName(uri)
                val copied = appRepo.copyUriToInternalDir(uri, "custom_fonts", displayName)
                    ?: return@withContext Result.failure<CustomFontEntry>(IllegalStateException("Could not import font file."))
                if (!appRepo.isFontUriOrFile(uri, displayName, copied)) {
                    copied.delete()
                    return@withContext Result.failure(IllegalArgumentException("Please select a valid .ttf or .otf font file."))
                }
                val cleanLabel = displayName.substringBeforeLast('.').ifBlank { displayName }
                Result.success(CustomFontEntry(name = cleanLabel, path = copied.absolutePath))
            }
            result.onSuccess { entry ->
                val current = _uiState.value.layout
                val updatedTheme = current.themeSettings.copy(
                    customFonts = current.themeSettings.customFonts + entry,
                    customFontPath = entry.path,
                    customFontName = entry.name
                )
                saveLayout(current.copy(themeSettings = updatedTheme))
                showMessage("Font added: ${entry.name}")
            }.onFailure { err ->
                showMessage(err.message ?: "Could not import font file.")
            }
        }
    }

    fun removeCustomFont(entry: CustomFontEntry) {
        runCatching { File(entry.path).delete() }
        val current = _uiState.value.layout
        val t = current.themeSettings
        val remaining = t.customFonts.filterNot { it.path == entry.path }
        val resetSelection = t.customFontPath == entry.path
        val updatedTheme = t.copy(
            customFonts = remaining,
            customFontPath = if (resetSelection) "" else t.customFontPath,
            customFontName = if (resetSelection) "System Default" else t.customFontName
        )
        saveLayout(current.copy(themeSettings = updatedTheme))
    }

    fun setShowWallpaperAndGrid(show: Boolean) {
        _showWallpaperAndGrid.value = show
    }

    fun setConfiguringWidgetId(widgetId: String?) {
        _configuringWidgetId.value = widgetId
    }

    fun findWidgetOrDraftById(widgetId: String): WidgetItem? {
        val draft = _pendingNewPlacement.value
        if (draft != null && draft.id == widgetId) return draft
        return _uiState.value.layout.widgets.find { it.id == widgetId }
    }

    fun startImagePicker(target: ImagePickerTarget) {
        _activeImageTarget.value = target
    }

    fun openInAppGalleryPicker() {
        viewModelScope.launch {
            val imgs = withContext(Dispatchers.IO) { appRepo.loadDeviceImages() }
            _deviceImages.value = imgs
            _showGalleryPicker.value = true
        }
    }

    fun dismissInAppGalleryPicker(clearTarget: Boolean = true) {
        _showGalleryPicker.value = false
        if (clearTarget) {
            _activeImageTarget.value = null
        }
    }

    fun handlePickedImageUri(uri: Uri, targetOverride: ImagePickerTarget? = null) {
        val target = targetOverride ?: _activeImageTarget.value ?: return
        _activeImageTarget.value = null
        _showGalleryPicker.value = false
        when (target) {
            is ImagePickerTarget.Wallpaper -> setWallpaperFromUri(uri)
            is ImagePickerTarget.PhotoWidget -> importPhotoForPicker(target.widgetId, uri)
            is ImagePickerTarget.BookCover -> importCoverForBookWidget(target.widgetId, uri)
        }
    }

    fun setWallpaperFromUri(uri: Uri) {
        viewModelScope.launch {
            val copied = withContext(Dispatchers.IO) {
                appRepo.copyUriToInternalDir(uri, "wallpapers", appRepo.queryDisplayName(uri))
            }
            if (copied == null) {
                showMessage("Could not load wallpaper image.")
                return@launch
            }
            val current = _uiState.value.layout
            val oldPath = current.wallpaper.imagePath
            if (oldPath.isNotBlank() && oldPath != copied.absolutePath) {
                withContext(Dispatchers.IO) { runCatching { File(oldPath).delete() } }
            }
            saveLayout(current.copy(wallpaper = current.wallpaper.copy(imagePath = copied.absolutePath)))
            showMessage("Wallpaper updated")
        }
    }

    fun clearWallpaper() {
        val current = _uiState.value.layout
        if (current.wallpaper.imagePath.isNotBlank()) {
            runCatching { File(current.wallpaper.imagePath).delete() }
        }
        saveLayout(current.copy(wallpaper = current.wallpaper.copy(imagePath = "")))
    }

    fun importPhotoForPicker(widgetId: String, uri: Uri) {
        viewModelScope.launch {
            val copied = withContext(Dispatchers.IO) {
                appRepo.copyUriToInternalDir(uri, "widget_photos", appRepo.queryDisplayName(uri))
            }
            if (copied == null) {
                showMessage("Could not load selected image.")
                return@launch
            }
            if (_configuringWidgetId.value == widgetId) {
                _pickedPhotoEvent.value = PickedPhotoResult(widgetId, copied.absolutePath)
            } else {
                val target = findWidgetOrDraftById(widgetId)
                if (target != null) {
                    val cfg = target.photoConfig ?: PhotoConfig()
                    updateWidgetConfig(target.copy(photoConfig = cfg.copy(imagePaths = cfg.imagePaths + copied.absolutePath)))
                    showMessage("Photo added to widget")
                }
            }
        }
    }

    fun consumePickedPhotoEvent() {
        _pickedPhotoEvent.value = null
    }

    fun handlePickedStorageUri(widgetId: String, uri: Uri) {
        appRepo.persistReadPermission(uri)
        _pickedFileEvent.value = PickedFileResult(widgetId, uri.toString())
    }

    fun consumePickedFileEvent() {
        _pickedFileEvent.value = null
    }

    fun deleteTempFiles(paths: Collection<String>) {
        if (paths.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val widgets = _uiState.value.layout.widgets
            val referenced = (widgets.flatMap { it.photoConfig?.imagePaths.orEmpty() } +
                widgets.mapNotNull { it.currentlyReadingConfig?.coverImagePath?.takeIf { p -> p.isNotBlank() } })
                .toSet()
            for (path in paths) {
                if (path !in referenced) {
                    runCatching { File(path).delete() }
                }
            }
        }
    }

    private fun cleanupUnusedPhotoFiles(widgets: List<WidgetItem>) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(getApplication<Application>().filesDir, "widget_photos")
            if (!dir.exists() || !dir.isDirectory) return@launch
            val referenced = (widgets.flatMap { it.photoConfig?.imagePaths.orEmpty() } +
                widgets.mapNotNull { it.currentlyReadingConfig?.coverImagePath?.takeIf { p -> p.isNotBlank() } })
                .toSet()
            dir.listFiles()?.forEach { file ->
                if (file.absolutePath !in referenced) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    fun importCoverForBookWidget(widgetId: String, uri: Uri) {
        viewModelScope.launch {
            val copied = withContext(Dispatchers.IO) {
                appRepo.copyUriToInternalDir(uri, "widget_photos", appRepo.queryDisplayName(uri))
            }
            if (copied == null) {
                showMessage("Could not load cover image.")
                return@launch
            }
            if (_configuringWidgetId.value == widgetId) {
                _pickedPhotoEvent.value = PickedPhotoResult(widgetId, copied.absolutePath)
            } else {
                val target = findWidgetOrDraftById(widgetId)
                if (target != null) {
                    val cfg = target.currentlyReadingConfig ?: CurrentlyReadingConfig()
                    updateWidgetConfig(target.copy(currentlyReadingConfig = cfg.copy(coverImagePath = copied.absolutePath)))
                    showMessage("Book cover updated")
                }
            }
        }
    }

    fun adjustStreakDays(widget: WidgetItem, entryId: String, delta: Int) {
        val cfg = widget.streakConfig ?: StreakConfig()
        updateWidgetConfig(widget.copy(streakConfig = cfg.withAdjustedDays(entryId, delta)))
    }

    fun handleDesktopSwipeDown(preferControlPanel: Boolean) {
        if (!appRepo.expandNotificationsPanel(preferControlPanel)) {
            _uiState.update {
                it.copy(
                    statusMessage = "Enable 'ester' in Accessibility Settings for swipe-down",
                    statusActionAccessibility = true
                )
            }
        }
    }

    fun setHabitStatus(widget: WidgetItem, date: LocalDate, status: HabitStatus) {
        val cfg = widget.habitConfig ?: HabitConfig()
        updateWidgetConfig(widget.copy(habitConfig = cfg.withStatus(date, status)))
    }

    fun addReadingStreakProgress(widget: WidgetItem, delta: Int) {
        val cfg = widget.readingStreakConfig ?: ReadingStreakConfig()
        updateWidgetConfig(widget.copy(readingStreakConfig = cfg.withAddedReading(delta)))
    }

    fun cyclePhotoWidget(widget: WidgetItem): Boolean {
        val cfg = widget.photoConfig ?: PhotoConfig()
        val validCount = cfg.imagePaths.count { File(it).exists() }
        if (validCount == 0) return false
        if (cfg.imagePaths.size > 1 && validCount > 1) {
            var nextIdx = Math.floorMod(cfg.currentIndex + 1, cfg.imagePaths.size)
            for (step in cfg.imagePaths.indices) {
                val candidateIdx = Math.floorMod(cfg.currentIndex + 1 + step, cfg.imagePaths.size)
                if (File(cfg.imagePaths[candidateIdx]).exists()) {
                    nextIdx = candidateIdx
                    break
                }
            }
            updateWidgetConfig(widget.copy(photoConfig = cfg.copy(currentIndex = nextIdx)))
        }
        return true
    }

    suspend fun searchWeatherCity(query: String): List<GeoCityResult> {
        return weatherRepo.searchCity(query)
    }

    fun resetToDefaultLayout() {
        val current = _uiState.value.layout
        for (w in current.widgets) {
            if (w.type == WidgetType.ANDROID_WIDGET && w.appWidgetId >= 0) {
                hostManager.deleteId(w.appWidgetId)
            }
        }
        if (current.wallpaper.imagePath.isNotBlank()) {
            runCatching { File(current.wallpaper.imagePath).delete() }
        }
        val defaults = layoutRepo.resetToDefault()
        cleanupUnusedPhotoFiles(defaults.widgets)
        _uiState.update {
            it.copy(
                layout = defaults,
                currentPage = 0,
                widgetDataMap = emptyMap(),
                weatherDataMap = emptyMap()
            )
        }
        refreshAllWidgetData()
    }

    fun toggleHideApp(app: AppEntry) {
        val current = _uiState.value.layout
        val hidden = current.hiddenPackages.toMutableSet()
        if (app.packageName in hidden) hidden.remove(app.packageName) else hidden.add(app.packageName)
        saveLayout(current.copy(hiddenPackages = hidden))
    }

    fun launchAppWithFeedback(packageName: String, activityName: String = "") {
        if (!appRepo.launchApp(packageName, activityName)) {
            showMessage("Could not open app — it may be uninstalled or disabled.")
            reloadAppsAndProviders()
        }
    }

    fun handleStandardWidgetTap(widget: WidgetItem, dataState: WidgetDataState) {
        when (widget.type) {
            WidgetType.APP_SHORTCUT -> {
                if (widget.shortcutPackage.isNotBlank()) {
                    val entry = _uiState.value.apps.find { it.packageName == widget.shortcutPackage }
                    launchAppWithFeedback(widget.shortcutPackage, entry?.activityName.orEmpty())
                }
            }
            WidgetType.QUICK_TILE -> {
                val tileType = widget.quickTileConfig?.tileType ?: QuickTileType.WIFI
                QuickTileHelper.triggerTileAction(getApplication(), tileType)
                refreshStatus()
            }
            WidgetType.WEATHER -> refreshSingleWidget(widget)
            else -> handlePayloadTapAction(widget, dataState)
        }
    }

    private fun handlePayloadTapAction(widget: WidgetItem, dataState: WidgetDataState) {
        val tap = dataState.payload?.tapAction ?: return
        when (tap.type.lowercase()) {
            "launch_app" -> tap.packageName?.takeIf { it.isNotBlank() }?.let { launchAppWithFeedback(it) }
            "open_url" -> tap.url?.takeIf { it.isNotBlank() }?.let { url ->
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                }
                runCatching { getApplication<Application>().startActivity(intent) }
                    .onFailure { showMessage("Cannot open link: $url") }
            }
            "refresh" -> refreshSingleWidget(widget)
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, statusActionAccessibility = false) }
    }

    private fun showMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg, statusActionAccessibility = false) }
    }

    private fun saveLayout(data: PersistedLauncherData) {
        layoutRepo.save(data)
        _uiState.update { it.copy(layout = data) }
    }

    companion object {
        private val EXTERNAL_DATA_SOURCES = setOf(
            DataSourceType.LOCAL_FILE,
            DataSourceType.HTTP_URL,
            DataSourceType.BROADCAST_PUSH
        )
    }
}

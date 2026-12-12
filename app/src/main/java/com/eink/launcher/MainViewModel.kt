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
import com.eink.launcher.data.EsterDatabase
import com.eink.launcher.data.GeoCityResult
import com.eink.launcher.data.InstalledWidgetProvider
import com.eink.launcher.data.KoreaderReader
import com.eink.launcher.data.LauncherPreset
import com.eink.launcher.data.LayoutRepository
import com.eink.launcher.data.QuickTileHelper
import com.eink.launcher.data.ReaderSyncRepository
import com.eink.launcher.data.WeatherRepository
import com.eink.launcher.data.WidgetHostManager
import com.eink.launcher.domain.GridSolver
import com.eink.launcher.domain.PlacementResult
import com.eink.launcher.model.AppDrawerViewMode
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.CustomFontEntry
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.LauncherThemeSettings
import com.eink.launcher.model.PageIndicatorStyle
import com.eink.launcher.model.PersistedLauncherData
import com.eink.launcher.model.PhotoConfig
import com.eink.launcher.model.QuickTileConfig
import com.eink.launcher.model.QuickTileStatus
import com.eink.launcher.model.QuickTileType
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.StreakEntry
import com.eink.launcher.model.WallpaperConfig
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherData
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
    val isDefaultHome: Boolean = false,
    val weatherDataMap: Map<String, WeatherData> = emptyMap(),
    val quickTileStatusMap: Map<QuickTileType, QuickTileStatus> = emptyMap(),
    val flashOverlay: Boolean = false,
    val statusMessage: String? = null,
    val statusActionAccessibility: Boolean = false,
    val dbSummary: String = "",
    val hasAllFilesAccess: Boolean = false,
    val hasUsageStatsAccess: Boolean = false,
    val installedReaderPackage: String = "",
    val installedReaderLabel: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val layoutRepo = LayoutRepository(application)
    val db = EsterDatabase(application)
    val appRepo = AppRepository(application)
    val hostManager = WidgetHostManager(application)
    val iconManager = AppIconManager(application)
    val weatherRepo = WeatherRepository(application)
    val readerSyncRepo = ReaderSyncRepository(application, appRepo)

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private val _pendingBind = MutableStateFlow<PendingAndroidBind?>(null)
    val pendingBind: StateFlow<PendingAndroidBind?> = _pendingBind.asStateFlow()

    private val _pendingNewPlacement = MutableStateFlow<WidgetItem?>(null)
    val pendingNewPlacement: StateFlow<WidgetItem?> = _pendingNewPlacement.asStateFlow()

    private val _pickedPhotoEvent = MutableStateFlow<PickedPhotoResult?>(null)
    val pickedPhotoEvent: StateFlow<PickedPhotoResult?> = _pickedPhotoEvent.asStateFlow()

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

    private var refreshAllJob: Job? = null
    private var reloadAppsJob: Job? = null
    private var readerSyncJob: Job? = null
    private val persistenceDispatcher = Dispatchers.IO.limitedParallelism(1)

    init {
        val rawLayout = layoutRepo.load()
        val hydratedWidgets = db.hydrateWidgets(rawLayout.widgets, preferDatabaseValues = true)
        val initialLayout = rawLayout.copy(widgets = hydratedWidgets)
        if (initialLayout != rawLayout) {
            layoutRepo.save(initialLayout)
        }
        _uiState.update {
            it.copy(
                layout = initialLayout,
                dbSummary = db.statsSummary()
            )
        }

        val activeAndroidIds = initialLayout.widgets
            .filter { it.type == WidgetType.ANDROID_WIDGET && it.appWidgetId >= 0 }
            .map { it.appWidgetId }
            .toSet()
        hostManager.cleanupOrphanedIds(activeAndroidIds)
        refreshStatus()
        reloadAppsAndProviders()
        loadCachedWeather()
        syncReaderData(showFeedback = false)
    }

    fun startWidgetHost() = hostManager.startListening()
    fun stopWidgetHost() = hostManager.stopListening()

    fun refreshStatus() {
        val status = appRepo.readDeviceStatus()
        val tileStatuses = QuickTileHelper.readAllStatuses(getApplication())
        val isHome = appRepo.isDefaultLauncher()
        val hasFiles = appRepo.hasAllFilesAccess()
        val hasUsage = appRepo.hasUsageStatsAccess()
        val readerPkg = appRepo.findInstalledDefaultReaderPackage().orEmpty()
        val readerLbl = if (readerPkg.isNotBlank()) appRepo.getAppLabel(readerPkg) else ""
        _uiState.update {
            it.copy(
                deviceStatus = status,
                quickTileStatusMap = tileStatuses,
                isDefaultHome = isHome,
                hasAllFilesAccess = hasFiles,
                hasUsageStatsAccess = hasUsage,
                installedReaderPackage = readerPkg,
                installedReaderLabel = readerLbl
            )
        }
    }

    fun reloadAppsAndProviders() {
        reloadAppsJob?.cancel()
        reloadAppsJob = viewModelScope.launch(Dispatchers.IO) {
            val grid = _uiState.value.layout.grid
            val apps = appRepo.loadLaunchableApps()
            val providers = hostManager.getInstalledProviders(grid.columns, grid.rows)
            val isHome = appRepo.isDefaultLauncher()
            _uiState.update {
                it.copy(
                    apps = apps,
                    androidProviders = providers,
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

    fun refreshAfterPackageChange() {
        iconManager.clearCaches()
        refreshStatus()
        reloadAppsAndProviders()
    }

    fun refreshWeatherOnly() {
        viewModelScope.launch {
            val widgets = _uiState.value.layout.widgets
            val validIds = widgets.map { it.id }.toSet()
            val weatherResults = coroutineScope {
                widgets.filter { it.type == WidgetType.WEATHER }
                    .map { w ->
                        async(Dispatchers.IO) {
                            val cfg = w.weatherConfig ?: WeatherConfig()
                            w.id to weatherRepo.fetchWeather(w.id, cfg)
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

    fun refreshAllWidgetData(triggerFlash: Boolean = false) {
        refreshAllJob?.cancel()
        refreshAllJob = viewModelScope.launch {
            if (triggerFlash && _uiState.value.layout.grid.fullRefreshFlash) {
                try {
                    _uiState.update { it.copy(flashOverlay = true) }
                    delay(160L)
                } finally {
                    _uiState.update { it.copy(flashOverlay = false) }
                }
            }
            refreshStatus()
            val widgets = _uiState.value.layout.widgets
            val validIds = widgets.map { it.id }.toSet()

            val weatherResults = coroutineScope {
                widgets.filter { it.type == WidgetType.WEATHER }
                    .map { w ->
                        async(Dispatchers.IO) {
                            val cfg = w.weatherConfig ?: WeatherConfig()
                            w.id to weatherRepo.fetchWeather(w.id, cfg)
                        }
                    }
                    .awaitAll()
            }.toMap()

            _uiState.update { state ->
                val filteredWeather = state.weatherDataMap.filterKeys { it in validIds }
                state.copy(weatherDataMap = filteredWeather + weatherResults)
            }
            syncReaderData(showFeedback = false)
        }
    }

    fun refreshSingleWidget(widget: WidgetItem) {
        viewModelScope.launch {
            when (widget.type) {
                WidgetType.WEATHER -> {
                    val cfg = widget.weatherConfig ?: WeatherConfig()
                    val weather = weatherRepo.fetchWeather(widget.id, cfg)
                    _uiState.update { it.copy(weatherDataMap = it.weatherDataMap + (widget.id to weather)) }
                }
                WidgetType.QUICK_TILE,
                WidgetType.CALENDAR,
                WidgetType.CLOCK,
                WidgetType.MOON_PHASE -> refreshStatus()
                WidgetType.CURRENTLY_READING,
                WidgetType.READING_STREAK -> syncReaderData(showFeedback = false)
                WidgetType.ANDROID_WIDGET -> {
                    hostManager.startListening()
                    refreshStatus()
                }
                else -> Unit
            }
        }
    }

    fun syncReaderData(showFeedback: Boolean = false) {
        readerSyncJob?.cancel()
        readerSyncJob = viewModelScope.launch {
            val currentWidgets = _uiState.value.layout.widgets
            val extraPackages = buildSet {
                for (w in currentWidgets) {
                    w.readingStreakConfig?.readerPackage?.takeIf { it.isNotBlank() }?.let { add(it) }
                    w.currentlyReadingConfig?.readerPackage?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            val snapshot = readerSyncRepo.sync(extraPackages)
            val latestLayout = _uiState.value.layout
            val updatedWidgets = latestLayout.widgets.map { w ->
                when (w.type) {
                    WidgetType.CURRENTLY_READING -> applySyncedBook(w, snapshot)
                    WidgetType.READING_STREAK -> applySyncedStats(w, snapshot)
                    else -> w
                }
            }

            if (updatedWidgets != latestLayout.widgets) {
                val nextLayout = latestLayout.copy(widgets = updatedWidgets)
                _uiState.update { it.copy(layout = nextLayout) }
                val summary = withContext(persistenceDispatcher) {
                    layoutRepo.save(nextLayout)
                    updatedWidgets.forEachIndexed { idx, w ->
                        if (w != latestLayout.widgets.getOrNull(idx)) {
                            db.persistWidget(w)
                        }
                    }
                    db.statsSummary()
                }
                _uiState.update { it.copy(dbSummary = summary) }
            }

            _uiState.update {
                it.copy(
                    hasAllFilesAccess = snapshot.hasAllFilesAccess,
                    hasUsageStatsAccess = snapshot.hasUsageAccess,
                    installedReaderPackage = snapshot.defaultReaderPackage,
                    installedReaderLabel = snapshot.defaultReaderLabel
                )
            }

            if (showFeedback) {
                val msg = when {
                    !snapshot.hasAllFilesAccess && !snapshot.hasUsageAccess ->
                        "Grant All Files & Usage access to auto-sync KOReader"
                    snapshot.currentBook != null ->
                        "Synced ${snapshot.currentBook.sourceLabel}: ${snapshot.currentBook.title}"
                    snapshot.dailyMinutes.isNotEmpty() ->
                        "Synced reading stats (${snapshot.dailyMinutes.size} days)"
                    else ->
                        "No KOReader or NeoReader book data found yet"
                }
                showMessage(msg)
            }
        }
    }

    private fun applySyncedBook(widget: WidgetItem, snapshot: com.eink.launcher.data.ReaderSyncSnapshot): WidgetItem {
        val cfg = widget.currentlyReadingConfig ?: CurrentlyReadingConfig()
        if (!cfg.autoSyncReader) return widget
        val book = snapshot.currentBook ?: return widget
        val sameBook = cfg.bookFilePath.isNotBlank() &&
            KoreaderReader.canonicalStoragePath(cfg.bookFilePath) ==
            KoreaderReader.canonicalStoragePath(book.bookFilePath)
        val hasManualCover = sameBook &&
            cfg.coverImagePath.contains("/widget_photos/") &&
            File(cfg.coverImagePath).exists()
        val resolvedCover = when {
            hasManualCover -> cfg.coverImagePath
            book.coverImagePath.isNotBlank() -> book.coverImagePath
            sameBook -> cfg.coverImagePath
            else -> ""
        }
        val nextCfg = cfg.copy(
            bookTitle = book.title,
            author = book.author,
            timeLeftLabel = book.timeLeftLabel,
            progressPercent = book.progressPercent,
            coverImagePath = resolvedCover,
            bookFilePath = book.bookFilePath,
            readerPackage = book.readerPackage,
            sourceLabel = book.sourceLabel
        )
        return widget.copy(title = book.title, currentlyReadingConfig = nextCfg)
    }

    private fun applySyncedStats(widget: WidgetItem, snapshot: com.eink.launcher.data.ReaderSyncSnapshot): WidgetItem {
        val cfg = widget.readingStreakConfig ?: ReadingStreakConfig()
        if (!cfg.autoSyncStats) return widget

        val sourceLogs = if (cfg.goalUnit == "pages") snapshot.dailyPages else snapshot.dailyMinutes
        val mergedSynced = cfg.syncedDailyLogs.toMutableMap().apply {
            for ((day, amt) in sourceLogs) {
                if (amt > 0) this[day] = maxOf(this[day] ?: 0, amt)
            }
        }

        val nextReaderPkg = cfg.readerPackage.ifBlank { snapshot.defaultReaderPackage }
        val nextReaderLabel = if (cfg.readerPackage.isBlank()) snapshot.defaultReaderLabel else cfg.readerLabel
        val nextBookTitle = snapshot.currentBook?.let { b ->
            if (b.progressPercent > 0) "${b.title} · ${b.progressPercent}%" else b.title
        } ?: cfg.currentBookTitle

        val nextCfg = cfg.copy(
            readerPackage = nextReaderPkg,
            readerLabel = nextReaderLabel,
            currentBookTitle = nextBookTitle,
            syncedDailyLogs = mergedSynced
        )
        return widget.copy(readingStreakConfig = nextCfg)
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
                db.persistWidget(res.item)
                refreshDbSummary()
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
        val previous = currentLayout.widgets.find { it.id == updated.id } ?: return
        val newWidgets = currentLayout.widgets.map { if (it.id == updated.id) updated else it }
        saveLayout(currentLayout.copy(widgets = newWidgets))
        if (updated.type == WidgetType.WEATHER) {
            val prevCfg = previous.weatherConfig
            val nextCfg = updated.weatherConfig
            if (prevCfg?.locationName != nextCfg?.locationName ||
                prevCfg?.latitude != nextCfg?.latitude ||
                prevCfg?.longitude != nextCfg?.longitude
            ) {
                _uiState.update { it.copy(weatherDataMap = it.weatherDataMap - updated.id) }
            }
        }
        db.persistWidget(updated)
        refreshDbSummary()
        refreshSingleWidget(updated)
    }

    fun updatePendingDraftPlacement(updated: WidgetItem) {
        if (_pendingNewPlacement.value?.id == updated.id) {
            _pendingNewPlacement.value = updated
        }
    }

    fun removeWidget(widget: WidgetItem) {
        if (widget.type == WidgetType.ANDROID_WIDGET && widget.appWidgetId >= 0) {
            hostManager.deleteId(widget.appWidgetId)
        }
        val currentLayout = _uiState.value.layout
        val newWidgets = currentLayout.widgets.filterNot { it.id == widget.id }
        saveLayout(currentLayout.copy(widgets = newWidgets))
        db.deleteWidgetData(widget.id)
        refreshDbSummary()
        cleanupUnusedPhotoFiles(newWidgets)
    }

    fun prepareDraftBuiltInWidget(
        type: WidgetType,
        customName: String? = null,
        customTargetDays: Int? = null
    ): WidgetItem? {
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

        val today = LocalDate.now()
        val resolvedTitle = customName?.trim()?.takeIf { it.isNotBlank() } ?: type.displayName
        val resolvedHabitCfg = if (type == WidgetType.HABIT_TRACKER) {
            val habitName = customName?.trim()?.takeIf { it.isNotBlank() } ?: "Daily Habit"
            val days = (customTargetDays ?: 28).coerceIn(7, 35)
            HabitConfig(habitName = habitName, targetDays = days)
        } else null
        val resolvedStreakCfg = if (type == WidgetType.STREAK) {
            val streakTitle = customName?.trim()?.takeIf { it.isNotBlank() } ?: "Workout"
            val days = (customTargetDays ?: 30).coerceAtLeast(1)
            StreakConfig(
                items = listOf(
                    StreakEntry(
                        id = "s_${UUID.randomUUID().toString().take(6)}",
                        title = streakTitle,
                        currentDays = 0,
                        targetDays = days,
                        startDate = today.toString(),
                        endDate = today.plusDays(days.toLong()).toString()
                    )
                )
            )
        } else null

        val draft = WidgetItem(
            id = "w_${UUID.randomUUID().toString().take(8)}",
            page = slot.first,
            col = slot.second,
            row = slot.third,
            colSpan = effectiveSpanC,
            rowSpan = effectiveSpanR,
            type = type,
            title = resolvedTitle,
            weatherConfig = if (type == WidgetType.WEATHER) WeatherConfig() else null,
            photoConfig = if (type == WidgetType.PHOTO) PhotoConfig() else null,
            habitConfig = resolvedHabitCfg,
            quickTileConfig = if (type == WidgetType.QUICK_TILE) QuickTileConfig() else null,
            readingStreakConfig = if (type == WidgetType.READING_STREAK) ReadingStreakConfig() else null,
            streakConfig = resolvedStreakCfg,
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
        cleanupUnusedPhotoFiles(_uiState.value.layout.widgets)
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

    fun clearImagePickerTarget() {
        _activeImageTarget.value = null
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
                withContext(Dispatchers.IO) { runCatching { copied.delete() } }
            }
        }
    }

    fun consumePickedPhotoEvent() {
        _pickedPhotoEvent.value = null
    }

    fun exportDatabaseBackup(uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { db.exportBackup(uri) }
            res.onSuccess {
                showMessage("SQLite database backup saved")
            }.onFailure { err ->
                showMessage("Backup failed: ${err.message ?: "error"}")
            }
        }
    }

    fun restoreDatabaseBackup(uri: Uri) {
        viewModelScope.launch {
            val res = withContext(persistenceDispatcher) {
                db.restoreBackup(uri).map {
                    val current = _uiState.value.layout
                    val refreshed = db.hydrateWidgets(current.widgets, preferDatabaseValues = true)
                    val updatedLayout = current.copy(widgets = refreshed)
                    layoutRepo.save(updatedLayout)
                    updatedLayout to db.statsSummary()
                }
            }
            res.onSuccess { (updatedLayout, summary) ->
                _uiState.update { it.copy(layout = updatedLayout, dbSummary = summary) }
                showMessage("Database backup restored")
            }.onFailure { err ->
                showMessage("Restore failed: ${err.message ?: "invalid file"}")
            }
        }
    }

    private fun refreshDbSummary() {
        _uiState.update { it.copy(dbSummary = db.statsSummary()) }
    }

    private fun referencedPhotoPaths(widgets: List<WidgetItem>): Set<String> {
        val all = _pendingNewPlacement.value?.let { widgets + it } ?: widgets
        return (all.flatMap { it.photoConfig?.imagePaths.orEmpty() } +
            all.mapNotNull { it.currentlyReadingConfig?.coverImagePath?.takeIf { p -> p.isNotBlank() } })
            .toSet()
    }

    fun deleteTempFiles(paths: Collection<String>) {
        if (paths.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val referenced = referencedPhotoPaths(_uiState.value.layout.widgets)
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
            val referenced = referencedPhotoPaths(widgets)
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
                withContext(Dispatchers.IO) { runCatching { copied.delete() } }
            }
        }
    }

    fun adjustStreakDays(widget: WidgetItem, entryId: String, delta: Int) {
        val cfg = widget.streakConfig ?: StreakConfig()
        updateWidgetConfig(widget.copy(streakConfig = cfg.withAdjustedDays(entryId, delta)))
    }

    fun handleDesktopSwipeDown(
        preferControlPanel: Boolean = true,
        statusBarHidden: Boolean = !_uiState.value.layout.grid.showCustomStatusBar
    ) {
        if (!appRepo.expandNotificationsPanel(preferControlPanel, statusBarHidden)) {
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
        replaceLayoutWithCleanState(layoutRepo.resetToDefault())
    }

    fun applyPreset(preset: LauncherPreset) {
        replaceLayoutWithCleanState(preset.buildLayout(LocalDate.now()))
        showMessage("Applied preset: ${preset.name}")
    }

    private fun replaceLayoutWithCleanState(target: PersistedLauncherData) {
        val current = _uiState.value.layout
        for (w in current.widgets) {
            if (w.type == WidgetType.ANDROID_WIDGET && w.appWidgetId >= 0) {
                hostManager.deleteId(w.appWidgetId)
            }
        }
        if (current.wallpaper.imagePath.isNotBlank() &&
            current.wallpaper.imagePath != target.wallpaper.imagePath
        ) {
            runCatching { File(current.wallpaper.imagePath).delete() }
        }
        val idsToClear = (current.widgets.map { it.id } + target.widgets.map { it.id }).distinct()
        for (id in idsToClear) {
            db.deleteWidgetData(id)
        }
        val hydrated = target.copy(
            widgets = db.hydrateWidgets(target.widgets, preferDatabaseValues = false)
        )
        layoutRepo.save(hydrated)
        cleanupUnusedPhotoFiles(hydrated.widgets)
        _uiState.update {
            it.copy(
                layout = hydrated,
                currentPage = 0,
                weatherDataMap = emptyMap(),
                dbSummary = db.statsSummary()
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

    fun handleStandardWidgetTap(widget: WidgetItem) {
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
            WidgetType.CALENDAR -> {
                if (!appRepo.openCalendarApp()) {
                    showMessage("No Calendar app found")
                }
            }
            WidgetType.CLOCK -> {
                if (!appRepo.openClockApp()) {
                    showMessage("No Clock app found")
                }
            }
            else -> Unit
        }
    }

    fun handleCurrentlyReadingTap(widget: WidgetItem) {
        val cfg = widget.currentlyReadingConfig ?: CurrentlyReadingConfig()
        val hasTarget = cfg.bookFilePath.isNotBlank() || cfg.readerPackage.isNotBlank()
        if (hasTarget) {
            if (!appRepo.openBookFile(cfg.bookFilePath, cfg.readerPackage)) {
                showMessage("Could not open book — opening settings")
                setConfiguringWidgetId(widget.id)
            }
        } else {
            setConfiguringWidgetId(widget.id)
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, statusActionAccessibility = false) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg, statusActionAccessibility = false) }
    }

    private fun saveLayout(data: PersistedLauncherData) {
        layoutRepo.save(data)
        _uiState.update { it.copy(layout = data) }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { db.close() }
    }
}

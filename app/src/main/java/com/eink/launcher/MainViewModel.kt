package com.eink.launcher

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eink.launcher.data.AppRepository
import com.eink.launcher.data.InstalledWidgetProvider
import com.eink.launcher.data.JsonWidgetEngine
import com.eink.launcher.data.LayoutRepository
import com.eink.launcher.data.WidgetHostManager
import com.eink.launcher.data.WidgetJsonTemplates
import com.eink.launcher.data.WidgetPushBus
import com.eink.launcher.domain.GridSolver
import com.eink.launcher.domain.PlacementResult
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.PersistedLauncherData
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed class PendingAndroidBind {
    data class BindNeeded(val appWidgetId: Int, val provider: InstalledWidgetProvider, val page: Int, val col: Int, val row: Int) : PendingAndroidBind()
    data class ConfigureNeeded(val widget: WidgetItem, val configureComponent: ComponentName) : PendingAndroidBind()
}

data class LauncherUiState(
    val layout: PersistedLauncherData = LayoutRepository.defaultData(),
    val currentPage: Int = 0,
    val deviceStatus: DeviceStatus = DeviceStatus(),
    val apps: List<AppEntry> = emptyList(),
    val androidProviders: List<InstalledWidgetProvider> = emptyList(),
    val widgetDataMap: Map<String, WidgetDataState> = emptyMap(),
    val flashOverlay: Boolean = false,
    val statusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val layoutRepo = LayoutRepository(application)
    val jsonEngine = JsonWidgetEngine(application)
    val appRepo = AppRepository(application)
    val hostManager = WidgetHostManager(application)

    private val _uiState = MutableStateFlow(LauncherUiState(layout = layoutRepo.load()))
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private val _pendingBind = MutableStateFlow<PendingAndroidBind?>(null)
    val pendingBind: StateFlow<PendingAndroidBind?> = _pendingBind.asStateFlow()

    init {
        refreshStatus()
        reloadAppsAndProviders()
        refreshAllWidgetData()
        viewModelScope.launch {
            WidgetPushBus.updates.collect { widgetId ->
                val widget = _uiState.value.layout.widgets.find { it.id == widgetId } ?: return@collect
                val updated = jsonEngine.loadWidgetData(widget)
                _uiState.update { state ->
                    state.copy(widgetDataMap = state.widgetDataMap + (widgetId to updated))
                }
            }
        }
    }

    fun startWidgetHost() = hostManager.startListening()
    fun stopWidgetHost() = hostManager.stopListening()

    fun refreshStatus() {
        _uiState.update { it.copy(deviceStatus = appRepo.readDeviceStatus()) }
    }

    fun reloadAppsAndProviders() {
        val grid = _uiState.value.layout.grid
        val apps = appRepo.loadLaunchableApps()
        val providers = hostManager.getInstalledProviders(grid.columns, grid.rows)
        _uiState.update { it.copy(apps = apps, androidProviders = providers) }
    }

    fun refreshAllWidgetData(triggerFlash: Boolean = false) {
        viewModelScope.launch {
            if (triggerFlash && _uiState.value.layout.grid.fullRefreshFlash) {
                _uiState.update { it.copy(flashOverlay = true) }
                delay(75L)
                _uiState.update { it.copy(flashOverlay = false) }
            }
            refreshStatus()
            val widgets = _uiState.value.layout.widgets
            val newMap = mutableMapOf<String, WidgetDataState>()
            for (w in widgets) {
                if (w.dataSourceType != DataSourceType.NONE) {
                    newMap[w.id] = jsonEngine.loadWidgetData(w)
                }
            }
            _uiState.update { it.copy(widgetDataMap = newMap) }
        }
    }

    fun refreshSingleWidget(widget: WidgetItem) {
        viewModelScope.launch {
            if (widget.dataSourceType != DataSourceType.NONE) {
                val data = jsonEngine.loadWidgetData(widget)
                _uiState.update { it.copy(widgetDataMap = it.widgetDataMap + (widget.id to data)) }
            }
        }
    }

    fun setPage(page: Int) {
        val maxPage = (_uiState.value.layout.grid.pageCount - 1).coerceAtLeast(0)
        _uiState.update { it.copy(currentPage = page.coerceIn(0, maxPage)) }
    }

    fun flipPage(delta: Int) {
        val current = _uiState.value.currentPage
        setPage(current + delta)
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
                val newWidgets = currentLayout.widgets.map { if (it.id == updated.id) res.item else it }
                saveLayout(currentLayout.copy(widgets = newWidgets))
                setPage(res.item.page)
            }
            is PlacementResult.Invalid -> {
                showMessage(res.reason)
            }
        }
    }

    fun updateWidgetDataConfig(updated: WidgetItem) {
        val currentLayout = _uiState.value.layout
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
    }

    fun addBuiltInWidget(type: WidgetType) {
        val layout = _uiState.value.layout
        val spanC = type.defaultColSpan.coerceAtMost(layout.grid.columns)
        val spanR = type.defaultRowSpan.coerceAtMost(layout.grid.rows)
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
            showMessage("No free grid space. Increase pages or remove a widget.")
            return
        }
        val (dsType, sampleJson) = when (type) {
            WidgetType.JSON_CARD -> DataSourceType.INLINE_JSON to WidgetJsonTemplates.MINIMAL_CARD_SAMPLE
            WidgetType.PROGRESS_CARD -> DataSourceType.INLINE_JSON to WidgetJsonTemplates.BOOK_PROGRESS_SAMPLE
            else -> DataSourceType.NONE to ""
        }
        val item = WidgetItem(
            id = "w_${UUID.randomUUID().toString().take(8)}",
            page = slot.first,
            col = slot.second,
            row = slot.third,
            colSpan = if (GridSolver.findFirstFreeSlot(spanC, spanR, slot.first, layout.widgets, layout.grid.columns, layout.grid.rows) != null) spanC else 1,
            rowSpan = if (GridSolver.findFirstFreeSlot(spanC, spanR, slot.first, layout.widgets, layout.grid.columns, layout.grid.rows) != null) spanR else 1,
            type = type,
            title = type.displayName,
            dataSourceType = dsType,
            inlineJson = sampleJson
        )
        saveLayout(layout.copy(widgets = layout.widgets + item))
        setPage(item.page)
        refreshSingleWidget(item)
    }

    fun addAppShortcut(app: AppEntry) {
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
            return
        }
        val item = WidgetItem(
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
        saveLayout(layout.copy(widgets = layout.widgets + item))
        setPage(item.page)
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
            finalizeBoundAndroidWidget(appWidgetId, provider, slot.first, slot.second, slot.third)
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
            showMessage("Widget bind permission declined.")
            return
        }
        finalizeBoundAndroidWidget(pending.appWidgetId, pending.provider, pending.page, pending.col, pending.row)
    }

    private fun finalizeBoundAndroidWidget(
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
        val item = WidgetItem(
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
        saveLayout(layout.copy(widgets = layout.widgets + item))
        setPage(item.page)

        val configureCmp = provider.providerInfo.configure
        if (configureCmp != null) {
            _pendingBind.value = PendingAndroidBind.ConfigureNeeded(item, configureCmp)
        }
    }

    fun onAndroidConfigureFinished(ok: Boolean) {
        val pending = _pendingBind.value as? PendingAndroidBind.ConfigureNeeded ?: return
        _pendingBind.value = null
        if (!ok) {
            // Keep widget if user just backed out or delete? Keep it gently or user can remove via long press
        }
    }

    fun clearPendingBind() {
        _pendingBind.value = null
    }

    fun updateGridConfig(newGrid: GridConfig) {
        val current = _uiState.value.layout
        val normalizedWidgets = GridSolver.normalizeAllWidgets(
            widgets = current.widgets,
            gridCols = newGrid.columns,
            gridRows = newGrid.rows,
            pageCount = newGrid.pageCount
        )
        val updated = current.copy(grid = newGrid, widgets = normalizedWidgets)
        saveLayout(updated)
        setPage(_uiState.value.currentPage.coerceIn(0, (newGrid.pageCount - 1).coerceAtLeast(0)))
    }

    fun importLayoutJson(raw: String): String? {
        val parsed = layoutRepo.importJson(raw)
        return parsed.fold(
            onSuccess = { data ->
                val normalized = data.copy(
                    widgets = GridSolver.normalizeAllWidgets(
                        data.widgets,
                        data.grid.columns,
                        data.grid.rows,
                        data.grid.pageCount
                    )
                )
                saveLayout(normalized)
                refreshAllWidgetData()
                null
            },
            onFailure = { it.message ?: "Invalid layout JSON" }
        )
    }

    fun resetToDefaultLayout() {
        val defaults = layoutRepo.resetToDefault()
        _uiState.update { it.copy(layout = defaults, currentPage = 0) }
        refreshAllWidgetData()
    }

    fun toggleHideApp(app: AppEntry) {
        val current = _uiState.value.layout
        val hidden = current.hiddenPackages.toMutableSet()
        if (app.packageName in hidden) {
            hidden.remove(app.packageName)
        } else {
            hidden.add(app.packageName)
        }
        saveLayout(current.copy(hiddenPackages = hidden))
    }

    fun handleWidgetTap(widget: WidgetItem, dataState: WidgetDataState) {
        if (widget.type == WidgetType.APP_SHORTCUT && widget.shortcutPackage.isNotBlank()) {
            appRepo.launchApp(widget.shortcutPackage)
            return
        }
        val tap = dataState.payload?.tapAction ?: return
        when (tap.type.lowercase()) {
            "launch_app" -> {
                val pkg = tap.packageName
                if (!pkg.isNullOrBlank()) {
                    appRepo.launchApp(pkg)
                }
            }
            "open_url" -> {
                val url = tap.url
                if (!url.isNullOrBlank()) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { getApplication<Application>().startActivity(intent) }
                }
            }
            "refresh" -> refreshSingleWidget(widget)
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun showMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    private fun saveLayout(data: PersistedLauncherData) {
        layoutRepo.save(data)
        _uiState.update { it.copy(layout = data) }
    }
}

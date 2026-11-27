package com.eink.launcher.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eink.launcher.data.InstalledWidgetProvider
import com.eink.launcher.data.JsonWidgetEngine
import com.eink.launcher.data.WidgetJsonTemplates
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.QuickTileConfig
import com.eink.launcher.model.QuickTileStatus
import com.eink.launcher.model.QuickTileType
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.WeatherCondition
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherData
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkCard
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.dialogs.EInkTextInput
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import com.eink.launcher.ui.widgets.AppShortcutWidget
import com.eink.launcher.ui.widgets.CalendarWidget
import com.eink.launcher.ui.widgets.ClockWidget
import com.eink.launcher.ui.widgets.CurrentlyReadingWidget
import com.eink.launcher.ui.widgets.HabitTrackerWidget
import com.eink.launcher.ui.widgets.JsonSduiWidget
import com.eink.launcher.ui.widgets.MonthProgressWidget
import com.eink.launcher.ui.widgets.MoonPhaseWidget
import com.eink.launcher.ui.widgets.PhotoWidget
import com.eink.launcher.ui.widgets.QuickTileWidget
import com.eink.launcher.ui.widgets.ReadingStreakWidget
import com.eink.launcher.ui.widgets.StreakWidget
import com.eink.launcher.ui.widgets.WeatherWidget

private data class BuiltInPreviewSpec(
    val type: WidgetType,
    val subtitle: String,
    val fullWidth: Boolean = false,
    val previewHeight: Dp = 152.dp
)

@Composable
fun AddWidgetScreen(
    installedApps: List<AppEntry>,
    androidProviders: List<InstalledWidgetProvider>,
    deviceStatus: DeviceStatus,
    appIconLoader: (AppEntry) -> ImageBitmap?,
    widgetPreviewLoader: (InstalledWidgetProvider) -> ImageBitmap?,
    onDismiss: () -> Unit,
    onSelectBuiltIn: (WidgetType) -> Unit,
    onSelectShortcut: (AppEntry) -> Unit,
    onSelectAndroidWidget: (InstalledWidgetProvider) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val tabs = listOf("Built-in", "3rd-Party", "App Shortcuts")
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    val sampleEngine = remember { JsonWidgetEngine(null) }
    val sampleCardData = remember { sampleEngine.parseRawJson(WidgetJsonTemplates.MINIMAL_CARD_SAMPLE) }
    val sampleMonthData = remember { sampleEngine.parseRawJson(WidgetJsonTemplates.HABIT_MATRIX_SAMPLE) }
    val sampleWeatherData = remember {
        WeatherData(
            locationName = "London",
            tempC = 19.0,
            highC = 22.0,
            lowC = 13.0,
            humidityPercent = 58,
            windKmh = 12.0,
            condition = WeatherCondition.PARTLY_CLOUDY,
            conditionLabel = "Partly Cloudy"
        )
    }

    val builtInSpecs = remember {
        listOf(
            BuiltInPreviewSpec(WidgetType.CALENDAR, "Monthly calendar", fullWidth = false),
            BuiltInPreviewSpec(WidgetType.CLOCK, "Clock & date", fullWidth = false),
            BuiltInPreviewSpec(WidgetType.WEATHER, "Local weather", fullWidth = false),
            BuiltInPreviewSpec(WidgetType.PHOTO, "Full-bleed custom photo", fullWidth = false),
            BuiltInPreviewSpec(WidgetType.HABIT_TRACKER, "Minimal habit heatmap", fullWidth = false),
            BuiltInPreviewSpec(WidgetType.STREAK, "Progress rings & date streaks", fullWidth = true, previewHeight = 200.dp),
            BuiltInPreviewSpec(WidgetType.CURRENTLY_READING, "Book cover & reading progress", fullWidth = true, previewHeight = 128.dp),
            BuiltInPreviewSpec(WidgetType.READING_STREAK, "Daily goal, streak & 7d bars", fullWidth = true, previewHeight = 112.dp),
            BuiltInPreviewSpec(WidgetType.QUICK_TILE, "Wi-Fi, Bluetooth, Brightness...", fullWidth = false, previewHeight = 126.dp),
            BuiltInPreviewSpec(WidgetType.MONTH_PROGRESS, "Elapsed days matrix", fullWidth = false),
            BuiltInPreviewSpec(WidgetType.MOON_PHASE, "Lunar phase & times", fullWidth = false),
            BuiltInPreviewSpec(WidgetType.JSON_CARD, "Pull notes or stats from storage file", fullWidth = true, previewHeight = 148.dp)
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(EInkColors.White)
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                EInkText(
                    text = "Add Widgets",
                    style = EInkTypography.HeaderTitle.copy(fontSize = 20.sp)
                )
                EInkButton(label = "Close", onClick = onDismiss)
            }

            Spacer(Modifier.height(10.dp))

            EInkTextInput(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search widgets or apps...",
                singleLine = true
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = tab == idx
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(smallShape)
                            .background(if (selected) EInkColors.Black else EInkColors.White)
                            .border(1.dp, EInkColors.Black, smallShape)
                            .clickable(
                                interactionSource = interaction,
                                indication = null
                            ) { tab = idx }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EInkText(
                            text = label,
                            style = EInkTypography.Caption.copy(
                                color = if (selected) EInkColors.White else EInkColors.Black,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.sp
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            EInkDivider(modifier = Modifier.padding(vertical = 10.dp))

            when (tab) {
                0 -> {
                    val filteredSpecs = remember(builtInSpecs, query) {
                        if (query.isBlank()) builtInSpecs
                        else builtInSpecs.filter {
                            it.type.displayName.contains(query, ignoreCase = true) ||
                                it.subtitle.contains(query, ignoreCase = true)
                        }
                    }
                    // Group half-width items into pairs, keeping full-width items on their own row
                    val rows = remember(filteredSpecs) {
                        val out = mutableListOf<List<BuiltInPreviewSpec>>()
                        val pairBuffer = mutableListOf<BuiltInPreviewSpec>()
                        for (spec in filteredSpecs) {
                            if (spec.fullWidth) {
                                if (pairBuffer.isNotEmpty()) {
                                    out += pairBuffer.toList()
                                    pairBuffer.clear()
                                }
                                out += listOf(spec)
                            } else {
                                pairBuffer += spec
                                if (pairBuffer.size == 2) {
                                    out += pairBuffer.toList()
                                    pairBuffer.clear()
                                }
                            }
                        }
                        if (pairBuffer.isNotEmpty()) out += pairBuffer.toList()
                        out
                    }

                    if (rows.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            EInkText(
                                text = "No matching built-in widgets.",
                                style = EInkTypography.Body
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(rows) { rowSpecs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    for (spec in rowSpecs) {
                                        BuiltInPreviewTile(
                                            spec = spec,
                                            deviceStatus = deviceStatus,
                                            sampleCardData = sampleCardData,
                                            sampleMonthData = sampleMonthData,
                                            sampleWeatherData = sampleWeatherData,
                                            onClick = { onSelectBuiltIn(spec.type) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (!rowSpecs.first().fullWidth && rowSpecs.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val filteredProviders = remember(androidProviders, query) {
                        if (query.isBlank()) androidProviders
                        else androidProviders.filter { it.label.contains(query, ignoreCase = true) }
                    }
                    if (filteredProviders.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            EInkText(
                                text = "No third-party Android widgets found.",
                                style = EInkTypography.Body
                            )
                        }
                    } else {
                        val providerRows = remember(filteredProviders) { filteredProviders.chunked(2) }
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(providerRows) { rowProviders ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    for (provider in rowProviders) {
                                        val preview = remember(provider.providerInfo.provider) {
                                            widgetPreviewLoader(provider)
                                        }
                                        EInkCard(
                                            onClick = { onSelectAndroidWidget(provider) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(100.dp)
                                                        .border(1.dp, EInkColors.Black, smallShape)
                                                        .padding(6.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (preview != null) {
                                                        Image(
                                                            bitmap = preview,
                                                            contentDescription = provider.label,
                                                            modifier = Modifier.fillMaxSize(),
                                                            contentScale = ContentScale.Fit
                                                        )
                                                    } else {
                                                        EInkText(
                                                            text = provider.label.take(2).uppercase(),
                                                            style = EInkTypography.HeaderTitle
                                                        )
                                                    }
                                                }
                                                EInkText(
                                                    text = provider.label,
                                                    style = EInkTypography.Caption.copy(
                                                        color = EInkColors.Black,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    maxLines = 2
                                                )
                                                EInkText(
                                                    text = "${provider.minColsEstimate}×${provider.minRowsEstimate}",
                                                    style = EInkTypography.Caption
                                                )
                                            }
                                        }
                                    }
                                    if (rowProviders.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val filteredApps = remember(installedApps, query) {
                        if (query.isBlank()) installedApps
                        else installedApps.filter { it.label.contains(query, ignoreCase = true) }
                    }
                    if (filteredApps.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            EInkText(
                                text = "No matching apps found.",
                                style = EInkTypography.Body
                            )
                        }
                    } else {
                        val appRows = remember(filteredApps) { filteredApps.chunked(3) }
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(appRows) { rowApps ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (app in rowApps) {
                                        val icon = remember(app.packageName, app.activityName, appIconLoader) {
                                            appIconLoader(app)
                                        }
                                        EInkCard(
                                            onClick = { onSelectShortcut(app) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(104.dp)
                                        ) {
                                            AppShortcutWidget(
                                                title = app.label,
                                                packageName = app.packageName,
                                                appIcon = icon,
                                                monochromeTint = false
                                            )
                                        }
                                    }
                                    repeat(3 - rowApps.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuiltInPreviewTile(
    spec: BuiltInPreviewSpec,
    deviceStatus: DeviceStatus,
    sampleCardData: WidgetDataState,
    sampleMonthData: WidgetDataState,
    sampleWeatherData: WeatherData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        EInkCard(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(spec.previewHeight)
        ) {
            val previewWidget = remember(spec.type) {
                WidgetItem(
                    id = "preview_${spec.type.name}",
                    type = spec.type,
                    title = spec.type.displayName,
                    weatherConfig = WeatherConfig(),
                    habitConfig = HabitConfig(habitName = "Daily Reading", targetDays = 14),
                    quickTileConfig = QuickTileConfig(QuickTileType.WIFI),
                    readingStreakConfig = ReadingStreakConfig(),
                    streakConfig = StreakConfig(),
                    currentlyReadingConfig = CurrentlyReadingConfig()
                )
            }
            when (spec.type) {
                WidgetType.CALENDAR -> CalendarWidget()
                WidgetType.CLOCK -> ClockWidget(deviceStatus = deviceStatus)
                WidgetType.WEATHER -> WeatherWidget(widget = previewWidget, weatherData = sampleWeatherData)
                WidgetType.PHOTO -> PhotoWidget(widget = previewWidget, isPreview = true)
                WidgetType.HABIT_TRACKER -> HabitTrackerWidget(widget = previewWidget, isPreview = true)
                WidgetType.QUICK_TILE -> QuickTileWidget(
                    widget = previewWidget,
                    status = QuickTileStatus(active = true, stateText = "ON")
                )
                WidgetType.STREAK -> StreakWidget(
                    widget = previewWidget,
                    dataState = WidgetDataState(),
                    isPreview = true
                )
                WidgetType.CURRENTLY_READING -> CurrentlyReadingWidget(
                    widget = previewWidget,
                    dataState = WidgetDataState(),
                    isPreview = true
                )
                WidgetType.READING_STREAK -> ReadingStreakWidget(
                    widget = previewWidget,
                    dataState = WidgetDataState(),
                    isPreview = true
                )
                WidgetType.MONTH_PROGRESS -> MonthProgressWidget(dataState = sampleMonthData)
                WidgetType.MOON_PHASE -> MoonPhaseWidget(dataState = WidgetDataState())
                WidgetType.JSON_CARD -> JsonSduiWidget(widget = previewWidget, dataState = sampleCardData)
                else -> Unit
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EInkText(
                text = spec.type.displayName,
                style = EInkTypography.Body.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            EInkText(
                text = "${spec.type.defaultColSpan}×${spec.type.defaultRowSpan}",
                style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium)
            )
        }
        EInkText(
            text = spec.subtitle,
            style = EInkTypography.Caption.copy(fontSize = 11.sp),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

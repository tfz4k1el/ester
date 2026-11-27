package com.eink.launcher.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.data.BitmapHelper
import com.eink.launcher.data.WidgetHostManager
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.PageIndicatorStyle
import com.eink.launcher.model.QuickTileStatus
import com.eink.launcher.model.QuickTileType
import com.eink.launcher.model.WallpaperConfig
import com.eink.launcher.model.WallpaperScaleMode
import com.eink.launcher.model.WeatherData
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.components.BatteryIcon
import com.eink.launcher.ui.components.ChevronLeftIcon
import com.eink.launcher.ui.components.ChevronRightIcon
import com.eink.launcher.ui.components.EInkCard
import com.eink.launcher.ui.components.EInkIconButton
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.components.EsterLogoIcon
import com.eink.launcher.ui.components.MenuIcon
import com.eink.launcher.ui.components.RefreshIcon
import com.eink.launcher.ui.components.WifiIcon
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import com.eink.launcher.ui.widgets.AndroidWidgetContainer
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
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun DesktopScreen(
    grid: GridConfig,
    widgets: List<WidgetItem>,
    widgetDataMap: Map<String, WidgetDataState>,
    deviceStatus: DeviceStatus,
    currentPage: Int,
    flashOverlay: Boolean,
    hostManager: WidgetHostManager?,
    onPageChange: (Int) -> Unit,
    onRefreshAll: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAddWidget: () -> Unit,
    onWidgetTap: (WidgetItem, WidgetDataState) -> Unit,
    onWidgetLongPress: (WidgetItem) -> Unit,
    onOpenWifiSettings: () -> Unit,
    modifier: Modifier = Modifier,
    weatherDataMap: Map<String, WeatherData> = emptyMap(),
    quickTileStatusMap: Map<QuickTileType, QuickTileStatus> = emptyMap(),
    wallpaper: WallpaperConfig = WallpaperConfig(),
    showAppLabels: Boolean = true,
    monochromeBlackIcons: Boolean = true,
    transparentWidgets: Boolean = false,
    appIconLoader: ((String) -> ImageBitmap?)? = null,
    onOpenEsterMenu: () -> Unit = {},
    onSwipeDown: (Boolean) -> Unit = {},
    onHabitStatusChange: (WidgetItem, HabitStatus) -> Unit = { _, _ -> }
) {
    val safePage = currentPage.coerceIn(0, (grid.pageCount - 1).coerceAtLeast(0))
    val pageWidgets = remember(widgets, safePage) {
        widgets.filter { it.page == safePage }
    }
    val today = remember(deviceStatus.todayIso) {
        runCatching { LocalDate.parse(deviceStatus.todayIso) }.getOrElse { LocalDate.now() }
    }
    val wallpaperBitmap = remember(wallpaper.imagePath) {
        BitmapHelper.decodeSampledBitmap(wallpaper.imagePath, maxWidthPx = 1600, maxHeightPx = 1600)
    }
    val grayscaleFilter = remember(wallpaper.grayscale) {
        if (wallpaper.grayscale) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    val swipeThresholdPx = with(LocalDensity.current) { 32.dp.toPx() }
    val cardShape = LocalEInkShapes.current.cardCorner
    val currentPageState by rememberUpdatedState(safePage)
    val onPageChangeState by rememberUpdatedState(onPageChange)
    val onSwipeDownState by rememberUpdatedState(onSwipeDown)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EInkColors.White)
            .pointerInput(grid.pageCount, swipeThresholdPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var totalDx = 0f
                    var totalDy = 0f
                    var triggered = false
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (triggered) change.consume()
                            break
                        }
                        if (triggered) {
                            change.consume()
                            continue
                        }
                        val delta = change.position - change.previousPosition
                        totalDx += delta.x
                        totalDy += delta.y
                        if (grid.pageCount > 1 && abs(totalDx) > swipeThresholdPx && abs(totalDx) > abs(totalDy) * 1.25f) {
                            change.consume()
                            triggered = true
                            val pageNow = currentPageState
                            if (totalDx < 0 && pageNow < grid.pageCount - 1) {
                                onPageChangeState(pageNow + 1)
                            } else if (totalDx > 0 && pageNow > 0) {
                                onPageChangeState(pageNow - 1)
                            }
                        } else if (totalDy > swipeThresholdPx && totalDy > abs(totalDx) * 1.15f) {
                            change.consume()
                            triggered = true
                            val preferControlPanel = down.position.x >= this.size.width * 0.5f
                            onSwipeDownState(preferControlPanel)
                        }
                    }
                }
            }
    ) {
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (wallpaper.scaleMode == WallpaperScaleMode.CROP) {
                    ContentScale.Crop
                } else {
                    ContentScale.Fit
                },
                colorFilter = grayscaleFilter
            )
            if (wallpaper.dimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EInkColors.White.copy(alpha = wallpaper.dimAlpha.coerceIn(0f, 0.9f)))
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (grid.showCustomStatusBar) {
                EInkStatusBar(
                    status = deviceStatus,
                    onClickWifi = onOpenWifiSettings
                )
                Spacer(Modifier.height(6.dp))
            }

            // Header bar: Title + Page Indicator on left, Refresh + Ester Logo + Hamburger on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkText(
                        text = grid.pageHeaderTitle.ifBlank { "Desktop" },
                        style = EInkTypography.HeaderTitle.copy(fontSize = 23.sp),
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (grid.pageCount > 1) {
                        PageIndicatorControls(
                            currentPage = safePage,
                            pageCount = grid.pageCount,
                            style = grid.pageIndicatorStyle,
                            onPageChange = onPageChange
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    EInkIconButton(onClick = onRefreshAll) {
                        RefreshIcon(size = 20.dp)
                    }
                    EInkIconButton(onClick = onOpenEsterMenu) {
                        EsterLogoIcon(size = 22.dp)
                    }
                    EInkIconButton(onClick = onOpenMenu) {
                        MenuIcon(size = 20.dp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Responsive widget grid
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val gap = 10.dp
                val cols = grid.columns.coerceAtLeast(1)
                val rows = grid.rows.coerceAtLeast(1)
                val cellWidth = ((maxWidth - gap * (cols - 1)) / cols).coerceAtLeast(24.dp)
                val cellHeight = ((maxHeight - gap * (rows - 1)) / rows).coerceAtLeast(24.dp)

                if (pageWidgets.isEmpty()) {
                    val addInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (transparentWidgets) Color.Transparent else EInkColors.White.copy(alpha = 0.85f),
                                cardShape
                            )
                            .border(1.5.dp, EInkColors.Black, cardShape)
                            .clickable(
                                interactionSource = addInteraction,
                                indication = null,
                                onClick = onOpenAddWidget
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EInkText(
                                text = "Page ${safePage + 1} is empty",
                                style = EInkTypography.CardTitle
                            )
                            Spacer(Modifier.height(4.dp))
                            EInkText(
                                text = "Tap here or tap the Ester icon to add widgets",
                                style = EInkTypography.Caption
                            )
                        }
                    }
                } else {
                    for (widget in pageWidgets) {
                        androidx.compose.runtime.key(widget.id) {
                            val xOffset = (cellWidth + gap) * widget.col
                            val yOffset = (cellHeight + gap) * widget.row
                            val wWidth = cellWidth * widget.colSpan + gap * (widget.colSpan - 1)
                            val wHeight = cellHeight * widget.rowSpan + gap * (widget.rowSpan - 1)
                            val dataState = widgetDataMap[widget.id] ?: WidgetDataState()

                            EInkCard(
                                modifier = Modifier
                                    .offset(x = xOffset, y = yOffset)
                                    .size(width = wWidth, height = wHeight),
                                transparent = widget.transparentBackground ?: transparentWidgets,
                                onClick = { onWidgetTap(widget, dataState) },
                                onLongClick = { onWidgetLongPress(widget) }
                            ) {
                                when (widget.type) {
                                    WidgetType.CALENDAR -> CalendarWidget(today = today)
                                    WidgetType.CLOCK -> ClockWidget(deviceStatus = deviceStatus)
                                    WidgetType.WEATHER -> WeatherWidget(
                                        widget = widget,
                                        weatherData = weatherDataMap[widget.id]
                                    )
                                    WidgetType.PHOTO -> PhotoWidget(widget = widget)
                                    WidgetType.HABIT_TRACKER -> HabitTrackerWidget(
                                        widget = widget,
                                        today = today,
                                        onSetTodayStatus = { status -> onHabitStatusChange(widget, status) }
                                    )
                                    WidgetType.QUICK_TILE -> {
                                        val tileType = widget.quickTileConfig?.tileType ?: QuickTileType.WIFI
                                        val st = quickTileStatusMap[tileType] ?: QuickTileStatus()
                                        QuickTileWidget(
                                            widget = widget,
                                            status = st,
                                            showLabel = showAppLabels
                                        )
                                    }
                                    WidgetType.READING_STREAK -> ReadingStreakWidget(
                                        widget = widget,
                                        dataState = dataState,
                                        today = today
                                    )
                                    WidgetType.STREAK -> StreakWidget(
                                        widget = widget,
                                        dataState = dataState
                                    )
                                    WidgetType.CURRENTLY_READING -> CurrentlyReadingWidget(
                                        widget = widget,
                                        dataState = dataState
                                    )
                                    WidgetType.MONTH_PROGRESS -> MonthProgressWidget(dataState = dataState, today = today)
                                    WidgetType.MOON_PHASE -> MoonPhaseWidget(dataState = dataState, today = today)
                                    WidgetType.JSON_CARD -> JsonSduiWidget(
                                        widget = widget,
                                        dataState = dataState
                                    )
                                    WidgetType.APP_SHORTCUT -> AppShortcutWidget(
                                        title = widget.title,
                                        packageName = widget.shortcutPackage,
                                        appIcon = appIconLoader?.invoke(widget.shortcutPackage),
                                        showLabel = showAppLabels,
                                        monochromeTint = monochromeBlackIcons
                                    )
                                    WidgetType.ANDROID_WIDGET -> {
                                        if (hostManager != null) {
                                            AndroidWidgetContainer(
                                                widget = widget,
                                                hostManager = hostManager,
                                                onLongPress = { onWidgetLongPress(widget) }
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                EInkText(
                                                    text = widget.title.ifBlank { "Android Widget" },
                                                    style = EInkTypography.Caption
                                                )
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

        if (flashOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EInkColors.Black)
            )
        }
    }
}

@Composable
private fun EInkStatusBar(
    status: DeviceStatus,
    onClickWifi: () -> Unit
) {
    val wifiInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        EInkText(
            text = status.timeText,
            style = EInkTypography.Body.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal
            ),
            maxLines = 1
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.clickable(
                    interactionSource = wifiInteraction,
                    indication = null,
                    onClick = onClickWifi
                )
            ) {
                WifiIcon(connected = status.wifiConnected)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EInkText(
                    text = "${status.batteryPercent}%",
                    style = EInkTypography.Body.copy(fontSize = 13.sp),
                    maxLines = 1
                )
                BatteryIcon(
                    percent = status.batteryPercent,
                    isCharging = status.isCharging
                )
            }
        }
    }
}

@Composable
private fun PageIndicatorControls(
    currentPage: Int,
    pageCount: Int,
    style: PageIndicatorStyle,
    onPageChange: (Int) -> Unit
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    if (style == PageIndicatorStyle.DOTS) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (p in 0 until pageCount) {
                val active = p == currentPage
                val dotInteraction = remember(p) { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(if (active) 9.dp else 8.dp)
                        .clip(CircleShape)
                        .background(if (active) EInkColors.Black else EInkColors.White)
                        .border(1.2.dp, EInkColors.Black, CircleShape)
                        .clickable(
                            interactionSource = dotInteraction,
                            indication = null
                        ) { onPageChange(p) }
                )
            }
        }
    } else {
        val prevInteraction = remember { MutableInteractionSource() }
        val nextInteraction = remember { MutableInteractionSource() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .border(1.dp, EInkColors.Black, smallShape)
                    .clickable(
                        enabled = currentPage > 0,
                        interactionSource = prevInteraction,
                        indication = null
                    ) { onPageChange((currentPage - 1).coerceAtLeast(0)) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                ChevronLeftIcon(size = 11.dp, enabled = currentPage > 0)
            }
            EInkText(
                text = "${currentPage + 1}/$pageCount",
                style = EInkTypography.Caption.copy(fontSize = 12.sp, color = EInkColors.Black)
            )
            Box(
                modifier = Modifier
                    .border(1.dp, EInkColors.Black, smallShape)
                    .clickable(
                        enabled = currentPage < pageCount - 1,
                        interactionSource = nextInteraction,
                        indication = null
                    ) { onPageChange((currentPage + 1).coerceAtMost(pageCount - 1)) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                ChevronRightIcon(size = 11.dp, enabled = currentPage < pageCount - 1)
            }
        }
    }
}

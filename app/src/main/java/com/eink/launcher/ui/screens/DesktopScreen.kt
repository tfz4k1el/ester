package com.eink.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.data.WidgetHostManager
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.components.BatteryIcon
import com.eink.launcher.ui.components.EInkCard
import com.eink.launcher.ui.components.EInkIconButton
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.components.MenuIcon
import com.eink.launcher.ui.components.RefreshIcon
import com.eink.launcher.ui.components.WifiIcon
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.widgets.AndroidWidgetContainer
import com.eink.launcher.ui.widgets.AppShortcutWidget
import com.eink.launcher.ui.widgets.CalendarWidget
import com.eink.launcher.ui.widgets.ClockWidget
import com.eink.launcher.ui.widgets.JsonSduiWidget
import com.eink.launcher.ui.widgets.MonthProgressWidget
import com.eink.launcher.ui.widgets.MoonPhaseWidget
import com.eink.launcher.ui.widgets.ProgressBookWidget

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
    modifier: Modifier = Modifier
) {
    val pageWidgets = remember(widgets, currentPage) {
        widgets.filter { it.page == currentPage }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EInkColors.White)
    ) {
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

            // Header bar matching the reference image: "Desktop" on left, Refresh & Menu on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkText(
                        text = grid.pageHeaderTitle.ifBlank { "Desktop" },
                        style = EInkTypography.HeaderTitle.copy(fontSize = 23.sp)
                    )
                    if (grid.pageCount > 1) {
                        PageIndicatorControls(
                            currentPage = currentPage,
                            pageCount = grid.pageCount,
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
                    EInkIconButton(onClick = onOpenMenu) {
                        MenuIcon(size = 20.dp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Responsive widget grid measured to exact screen aspect ratio (e.g. 758x1024)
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
                            .border(1.5.dp, EInkColors.Black, EInkShapes.CardCorner)
                            .clickable(
                                interactionSource = addInteraction,
                                indication = null,
                                onClick = onOpenAddWidget
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EInkText(
                                text = "Page ${currentPage + 1} is empty",
                                style = EInkTypography.CardTitle
                            )
                            Spacer(Modifier.height(4.dp))
                            EInkText(
                                text = "Tap here or open ≡ to add widgets",
                                style = EInkTypography.Caption
                            )
                        }
                    }
                } else {
                    for (widget in pageWidgets) {
                        val xOffset = (cellWidth + gap) * widget.col
                        val yOffset = (cellHeight + gap) * widget.row
                        val wWidth = cellWidth * widget.colSpan + gap * (widget.colSpan - 1)
                        val wHeight = cellHeight * widget.rowSpan + gap * (widget.rowSpan - 1)
                        val dataState = widgetDataMap[widget.id] ?: WidgetDataState()

                        EInkCard(
                            modifier = Modifier
                                .offset(x = xOffset, y = yOffset)
                                .size(width = wWidth, height = wHeight),
                            onClick = { onWidgetTap(widget, dataState) },
                            onLongClick = { onWidgetLongPress(widget) }
                        ) {
                            when (widget.type) {
                                WidgetType.CALENDAR -> CalendarWidget()
                                WidgetType.CLOCK -> ClockWidget(deviceStatus = deviceStatus)
                                WidgetType.PROGRESS_CARD -> ProgressBookWidget(
                                    widget = widget,
                                    dataState = dataState
                                )
                                WidgetType.MONTH_PROGRESS -> MonthProgressWidget(dataState = dataState)
                                WidgetType.MOON_PHASE -> MoonPhaseWidget(dataState = dataState)
                                WidgetType.JSON_CARD -> JsonSduiWidget(
                                    widget = widget,
                                    dataState = dataState
                                )
                                WidgetType.APP_SHORTCUT -> AppShortcutWidget(
                                    title = widget.title,
                                    packageName = widget.shortcutPackage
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
    onPageChange: (Int) -> Unit
) {
    val prevInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                .clickable(
                    enabled = currentPage > 0,
                    interactionSource = prevInteraction,
                    indication = null
                ) { onPageChange((currentPage - 1).coerceAtLeast(0)) }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            EInkText(
                text = "◀",
                style = EInkTypography.Caption.copy(
                    color = if (currentPage > 0) EInkColors.Black else EInkColors.MidGray
                )
            )
        }
        EInkText(
            text = "${currentPage + 1}/$pageCount",
            style = EInkTypography.Caption.copy(fontSize = 12.sp, color = EInkColors.Black)
        )
        Box(
            modifier = Modifier
                .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                .clickable(
                    enabled = currentPage < pageCount - 1,
                    interactionSource = nextInteraction,
                    indication = null
                ) { onPageChange((currentPage + 1).coerceAtMost(pageCount - 1)) }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            EInkText(
                text = "▶",
                style = EInkTypography.Caption.copy(
                    color = if (currentPage < pageCount - 1) EInkColors.Black else EInkColors.MidGray
                )
            )
        }
    }
}

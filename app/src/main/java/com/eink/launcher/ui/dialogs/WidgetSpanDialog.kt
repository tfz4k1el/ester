package com.eink.launcher.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.domain.GridSolver
import com.eink.launcher.domain.PlacementResult
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkStepper
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes

@Composable
fun WidgetSpanDialog(
    widget: WidgetItem,
    allWidgets: List<WidgetItem>,
    grid: GridConfig,
    hasAndroidConfigure: Boolean,
    defaultTransparent: Boolean = false,
    isAddingNew: Boolean = false,
    onDismiss: () -> Unit,
    onApplyPlacement: (WidgetItem) -> Unit,
    onOpenWidgetSettings: (WidgetItem) -> Unit,
    onConfigureAndroidWidget: (WidgetItem) -> Unit,
    onRefreshWidget: (WidgetItem) -> Unit,
    onRemoveWidget: (WidgetItem) -> Unit
) {
    var colSpan by remember(widget.id) { mutableIntStateOf(widget.colSpan.coerceIn(1, grid.columns)) }
    var rowSpan by remember(widget.id) { mutableIntStateOf(widget.rowSpan.coerceIn(1, grid.rows)) }
    var col by remember(widget.id) { mutableIntStateOf(widget.col.coerceIn(0, (grid.columns - 1).coerceAtLeast(0))) }
    var row by remember(widget.id) { mutableIntStateOf(widget.row.coerceIn(0, (grid.rows - 1).coerceAtLeast(0))) }
    var page by remember(widget.id) { mutableIntStateOf(widget.page.coerceIn(0, (grid.pageCount - 1).coerceAtLeast(0))) }
    var transparentBg by remember(widget.id) { mutableStateOf(widget.transparentBackground ?: defaultTransparent) }

    val candidate = widget.copy(
        page = page,
        col = col,
        row = row,
        colSpan = colSpan,
        rowSpan = rowSpan,
        transparentBackground = transparentBg
    )
    val placementCheck = GridSolver.tryFitOrShift(candidate, allWidgets, grid.columns, grid.rows)
    val effectiveCandidate = (placementCheck as? PlacementResult.Valid)?.item ?: candidate

    val hasWidgetSettings = widget.type in setOf(
        WidgetType.WEATHER,
        WidgetType.PHOTO,
        WidgetType.HABIT_TRACKER,
        WidgetType.QUICK_TILE,
        WidgetType.READING_STREAK,
        WidgetType.STREAK,
        WidgetType.CURRENTLY_READING,
        WidgetType.JSON_CARD,
        WidgetType.MONTH_PROGRESS,
        WidgetType.MOON_PHASE
    )

    val settingsLabel = when (widget.type) {
        WidgetType.JSON_CARD, WidgetType.MONTH_PROGRESS, WidgetType.MOON_PHASE -> "Link Data File"
        else -> "Widget Settings"
    }

    val smallShape = LocalEInkShapes.current.smallBoxCorner

    EInkDialogFrame(
        title = if (isAddingNew) "Place ${widget.type.displayName}" else widget.title.ifBlank { widget.type.displayName },
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GridOccupancyPreview(
                grid = grid,
                page = page,
                candidate = effectiveCandidate,
                isValid = placementCheck is PlacementResult.Valid,
                otherWidgets = allWidgets.filter { it.id != widget.id && it.page == page }
            )

            EInkStepper(
                label = "Columns (Width)",
                value = colSpan,
                minValue = 1,
                maxValue = grid.columns,
                onValueChange = { newSpan ->
                    colSpan = newSpan
                    if (col + newSpan > grid.columns) {
                        col = (grid.columns - newSpan).coerceAtLeast(0)
                    }
                }
            )
            EInkStepper(
                label = "Rows (Height)",
                value = rowSpan,
                minValue = 1,
                maxValue = grid.rows,
                onValueChange = { newSpan ->
                    rowSpan = newSpan
                    if (row + newSpan > grid.rows) {
                        row = (grid.rows - newSpan).coerceAtLeast(0)
                    }
                }
            )

            EInkDivider()

            EInkStepper(
                label = "Start Column",
                value = col + 1,
                minValue = 1,
                maxValue = (grid.columns - colSpan + 1).coerceAtLeast(1),
                onValueChange = { col = it - 1 }
            )
            EInkStepper(
                label = "Start Row",
                value = row + 1,
                minValue = 1,
                maxValue = (grid.rows - rowSpan + 1).coerceAtLeast(1),
                onValueChange = { row = it - 1 }
            )
            if (grid.pageCount > 1) {
                EInkStepper(
                    label = "Desktop Page",
                    value = page + 1,
                    minValue = 1,
                    maxValue = grid.pageCount,
                    onValueChange = { page = it - 1 }
                )
            }

            SettingToggleRow(
                label = "Transparent Background",
                checked = transparentBg,
                onToggle = { transparentBg = !transparentBg }
            )

            if (placementCheck is PlacementResult.Invalid) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EInkColors.Black, smallShape)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    EInkText(
                        text = placementCheck.reason,
                        style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium, color = EInkColors.Black),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    EInkButton(
                        label = "Auto-Fit",
                        onClick = {
                            val slot = GridSolver.findFreeSlotAcrossPages(
                                colSpan = colSpan,
                                rowSpan = rowSpan,
                                preferredPage = page,
                                pageCount = grid.pageCount,
                                allWidgets = allWidgets.filter { it.id != widget.id },
                                gridCols = grid.columns,
                                gridRows = grid.rows
                            )
                            if (slot != null) {
                                page = slot.first
                                col = slot.second
                                row = slot.third
                            }
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(
                    label = if (isAddingNew) "Add ${colSpan}×${rowSpan}" else "Apply ${colSpan}×${rowSpan}",
                    filled = true,
                    enabled = placementCheck is PlacementResult.Valid,
                    onClick = {
                        if (placementCheck is PlacementResult.Valid) {
                            onApplyPlacement(placementCheck.item)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                if (!isAddingNew) {
                    EInkButton(
                        label = "Refresh",
                        onClick = { onRefreshWidget(widget) }
                    )
                }
            }

            EInkDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasWidgetSettings) {
                    val settingsTarget = if (placementCheck is PlacementResult.Valid) effectiveCandidate else widget
                    EInkButton(
                        label = settingsLabel,
                        onClick = { onOpenWidgetSettings(settingsTarget) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (hasAndroidConfigure) {
                    val configTarget = if (placementCheck is PlacementResult.Valid) effectiveCandidate else widget
                    EInkButton(
                        label = "Configure",
                        enabled = !isAddingNew || placementCheck is PlacementResult.Valid,
                        onClick = { onConfigureAndroidWidget(configTarget) },
                        modifier = Modifier.weight(1f)
                    )
                }
                EInkButton(
                    label = if (isAddingNew) "Cancel" else "Remove",
                    onClick = { onRemoveWidget(widget) }
                )
            }
        }
    }
}

@Composable
private fun GridOccupancyPreview(
    grid: GridConfig,
    page: Int,
    candidate: WidgetItem,
    isValid: Boolean,
    otherWidgets: List<WidgetItem>
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, EInkColors.Black, smallShape)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        EInkText(
            text = "Page ${page + 1} Grid (${grid.columns} cols × ${grid.rows} rows) — Selected: ${candidate.colSpan}×${candidate.rowSpan}",
            style = EInkTypography.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (r in 0 until grid.rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    for (c in 0 until grid.columns) {
                        val inCandidate = c in candidate.col until (candidate.col + candidate.colSpan) &&
                            r in candidate.row until (candidate.row + candidate.rowSpan)
                        val occupiedByOther = otherWidgets.any {
                            c in it.col until (it.col + it.colSpan) &&
                                r in it.row until (it.row + it.rowSpan)
                        }
                        val cellBg = when {
                            inCandidate && !occupiedByOther -> EInkColors.Black
                            inCandidate && occupiedByOther -> EInkColors.MidGray
                            else -> EInkColors.White
                        }
                        val label = when {
                            inCandidate && occupiedByOther -> "!"
                            inCandidate -> "■"
                            occupiedByOther -> "·"
                            else -> ""
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(16.dp)
                                .clip(smallShape)
                                .background(cellBg)
                                .border(
                                    width = if (occupiedByOther || inCandidate) 1.dp else 0.7.dp,
                                    color = if (occupiedByOther || inCandidate) EInkColors.Black else EInkColors.MidGray,
                                    shape = smallShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (label.isNotEmpty()) {
                                EInkText(
                                    text = label,
                                    style = EInkTypography.Caption.copy(
                                        fontSize = 10.sp,
                                        color = if (inCandidate) EInkColors.White else EInkColors.Black,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        if (!isValid) {
            EInkText(
                text = "! marks overlapping cells with existing widgets.",
                style = EInkTypography.Caption.copy(fontSize = 10.sp)
            )
        }
    }
}

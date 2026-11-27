package com.eink.launcher.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import com.eink.launcher.model.GridConfig
import com.eink.launcher.model.WallpaperConfig
import com.eink.launcher.model.WallpaperScaleMode
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkStepper
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import java.io.File
import kotlin.math.roundToInt

@Composable
fun GridSettingsDialog(
    grid: GridConfig,
    wallpaper: WallpaperConfig,
    widgets: List<WidgetItem> = emptyList(),
    onDismiss: () -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onSave: (GridConfig, WallpaperConfig) -> Unit,
    onResetDefaults: () -> Unit
) {
    var cols by remember { mutableIntStateOf(grid.columns) }
    var rows by remember { mutableIntStateOf(grid.rows) }
    var pages by remember { mutableIntStateOf(grid.pageCount) }
    var showStatusBar by remember { mutableStateOf(grid.showCustomStatusBar) }
    var refreshFlash by remember { mutableStateOf(grid.fullRefreshFlash) }

    var scaleMode by remember { mutableStateOf(wallpaper.scaleMode) }
    var grayscale by remember { mutableStateOf(wallpaper.grayscale) }
    var dimPercent by remember {
        mutableIntStateOf(((wallpaper.dimAlpha * 100f).roundToInt() / 20) * 20)
    }

    val hasWallpaper = wallpaper.imagePath.isNotBlank() && File(wallpaper.imagePath).exists()
    val overflowCount = remember(widgets, cols, rows, pages) {
        if (widgets.isEmpty()) 0
        else (widgets.size - GridSolver.normalizeAllWidgets(widgets, cols, rows, pages).size).coerceAtLeast(0)
    }

    EInkDialogFrame(
        title = "Wallpaper & Grid",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Wallpaper Section
            EInkText(
                text = "Wallpaper",
                style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(
                    label = if (hasWallpaper) "Change Image" else "Pick Image",
                    onClick = onPickWallpaper,
                    modifier = Modifier.weight(1f)
                )
                if (hasWallpaper) {
                    EInkButton(
                        label = "Clear",
                        onClick = onClearWallpaper
                    )
                }
            }
            if (hasWallpaper) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceChip(
                        label = "Fill Screen",
                        selected = scaleMode == WallpaperScaleMode.CROP,
                        onClick = { scaleMode = WallpaperScaleMode.CROP },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceChip(
                        label = "Fit Image",
                        selected = scaleMode == WallpaperScaleMode.FIT,
                        onClick = { scaleMode = WallpaperScaleMode.FIT },
                        modifier = Modifier.weight(1f)
                    )
                }
                ToggleRow(
                    label = "E-Ink Grayscale Wallpaper",
                    checked = grayscale,
                    onToggle = { grayscale = !grayscale }
                )
                EInkStepper(
                    label = "White Wash (Readability)",
                    value = dimPercent.coerceIn(0, 80),
                    minValue = 0,
                    maxValue = 80,
                    step = 20,
                    onValueChange = { dimPercent = it },
                    suffix = "%"
                )
            } else {
                EInkText(
                    text = "Current: Plain E-Ink White",
                    style = EInkTypography.Caption
                )
            }

            EInkDivider()

            // Grid Section
            EInkText(
                text = "Desktop Grid",
                style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold)
            )
            EInkStepper("Grid Columns", cols, 2, 8, { cols = it })
            EInkStepper("Grid Rows", rows, 2, 10, { rows = it })
            EInkStepper("Desktop Pages", pages, 1, 6, { pages = it })

            ToggleRow(
                label = "Custom E-Ink Status Bar (Time & Battery)",
                checked = showStatusBar,
                onToggle = { showStatusBar = !showStatusBar }
            )
            ToggleRow(
                label = "Full Black/White E-Ink Flash on Refresh (↻)",
                checked = refreshFlash,
                onToggle = { refreshFlash = !refreshFlash }
            )

            if (overflowCount > 0) {
                EInkText(
                    text = "Warning: $overflowCount widget(s) will not fit in ${cols}×${rows} (${pages}p). Add pages or remove widgets first.",
                    style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold, color = EInkColors.Black)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(
                    label = "Apply",
                    filled = true,
                    enabled = overflowCount == 0,
                    onClick = {
                        onSave(
                            grid.copy(
                                columns = cols,
                                rows = rows,
                                pageCount = pages,
                                showCustomStatusBar = showStatusBar,
                                fullRefreshFlash = refreshFlash
                            ),
                            wallpaper.copy(
                                scaleMode = scaleMode,
                                grayscale = grayscale,
                                dimAlpha = (dimPercent / 100f).coerceIn(0f, 0.8f)
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                EInkButton(
                    label = "Reset Layout",
                    onClick = onResetDefaults
                )
            }
        }
    }
}

@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, EInkColors.Black, smallShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        EInkText(text = label, style = EInkTypography.Body, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .clip(smallShape)
                .background(if (checked) EInkColors.Black else EInkColors.White)
                .border(1.dp, EInkColors.Black, smallShape)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            EInkText(
                text = if (checked) "ON" else "OFF",
                style = EInkTypography.Caption.copy(
                    color = if (checked) EInkColors.White else EInkColors.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            )
        }
    }
}

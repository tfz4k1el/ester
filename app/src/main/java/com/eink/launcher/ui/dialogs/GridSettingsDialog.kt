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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.model.GridConfig
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkStepper
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTypography

@Composable
fun GridSettingsDialog(
    grid: GridConfig,
    exportedLayoutJson: String,
    onDismiss: () -> Unit,
    onSaveGrid: (GridConfig) -> Unit,
    onImportLayoutJson: (String) -> String?,
    onResetDefaults: () -> Unit
) {
    var cols by remember(grid) { mutableIntStateOf(grid.columns) }
    var rows by remember(grid) { mutableIntStateOf(grid.rows) }
    var pages by remember(grid) { mutableIntStateOf(grid.pageCount) }
    var headerTitle by remember(grid) { mutableStateOf(grid.pageHeaderTitle) }
    var showStatusBar by remember(grid) { mutableStateOf(grid.showCustomStatusBar) }
    var refreshFlash by remember(grid) { mutableStateOf(grid.fullRefreshFlash) }
    var showLayoutJson by remember { mutableStateOf(false) }
    var layoutJsonText by remember(exportedLayoutJson) { mutableStateOf(exportedLayoutJson) }
    var importError by remember { mutableStateOf<String?>(null) }

    EInkDialogFrame(
        title = "Grid & Display Settings",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkStepper("Grid Columns", cols, 2, 8, { cols = it })
            EInkStepper("Grid Rows", rows, 2, 10, { rows = it })
            EInkStepper("Desktop Pages", pages, 1, 6, { pages = it })

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Header Title", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium))
                EInkTextInput(
                    value = headerTitle,
                    onValueChange = { headerTitle = it },
                    placeholder = "Desktop",
                    singleLine = true
                )
            }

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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(
                    label = "Apply Grid",
                    filled = true,
                    onClick = {
                        onSaveGrid(
                            grid.copy(
                                columns = cols,
                                rows = rows,
                                pageCount = pages,
                                pageHeaderTitle = headerTitle.ifBlank { "Desktop" },
                                showCustomStatusBar = showStatusBar,
                                fullRefreshFlash = refreshFlash
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                EInkButton(
                    label = if (showLayoutJson) "Hide JSON" else "Layout JSON",
                    onClick = { showLayoutJson = !showLayoutJson }
                )
            }

            if (showLayoutJson) {
                EInkDivider()
                EInkText(
                    text = "Full Layout JSON (Export / Edit / Import)",
                    style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold)
                )
                EInkTextInput(
                    value = layoutJsonText,
                    onValueChange = { layoutJsonText = it },
                    placeholder = "",
                    singleLine = false,
                    modifier = Modifier.heightIn(min = 120.dp, max = 200.dp)
                )
                if (importError != null) {
                    EInkText(text = importError!!, style = EInkTypography.Caption)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkButton(
                        label = "Import JSON",
                        onClick = {
                            importError = onImportLayoutJson(layoutJsonText)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    EInkButton(
                        label = "Reset Default",
                        onClick = onResetDefaults
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
            .clickable(interactionSource = interaction, indication = null, onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        EInkText(text = label, style = EInkTypography.Body, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .background(
                    if (checked) EInkColors.Black else EInkColors.White,
                    EInkShapes.SmallBoxCorner
                )
                .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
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

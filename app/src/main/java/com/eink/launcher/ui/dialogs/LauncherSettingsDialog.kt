package com.eink.launcher.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.BuildConfig
import com.eink.launcher.model.CustomFontEntry
import com.eink.launcher.model.IconPackInfo
import com.eink.launcher.model.LauncherThemeSettings
import com.eink.launcher.model.PageIndicatorStyle
import com.eink.launcher.ui.components.CloseIcon
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkIconButton
import com.eink.launcher.ui.components.EInkStepper
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.components.HorizontalScrollControls
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun LauncherSettingsDialog(
    headerTitle: String,
    pageIndicatorStyle: PageIndicatorStyle,
    showStatusBar: Boolean,
    themeSettings: LauncherThemeSettings,
    availableIconPacks: List<IconPackInfo>,
    onDismiss: () -> Unit,
    onRequestAddFont: () -> Unit,
    onRemoveCustomFont: (CustomFontEntry) -> Unit,
    onOpenRepo: () -> Unit = {},
    onReportBug: () -> Unit = {},
    dbSummary: String = "",
    hasAllFilesAccess: Boolean = false,
    hasUsageStatsAccess: Boolean = false,
    onGrantAllFilesAccess: () -> Unit = {},
    onGrantUsageStatsAccess: () -> Unit = {},
    onBackupDatabase: () -> Unit = {},
    onRestoreDatabase: () -> Unit = {},
    onSave: (
        newHeaderTitle: String,
        newIndicatorStyle: PageIndicatorStyle,
        newShowStatusBar: Boolean,
        newThemeSettings: LauncherThemeSettings
    ) -> Unit
) {
    var titleText by remember { mutableStateOf(headerTitle) }
    var indicatorStyle by remember { mutableStateOf(pageIndicatorStyle) }
    var statusBarVisible by remember { mutableStateOf(showStatusBar) }
    var showLabels by remember { mutableStateOf(themeSettings.showAppLabels) }
    var monoBlack by remember { mutableStateOf(themeSettings.monochromeBlackIcons) }
    var textScalePercent by remember {
        mutableIntStateOf(((themeSettings.textScale * 100f).roundToInt() / 10) * 10)
    }
    var iconSizeDp by remember { mutableIntStateOf(themeSettings.iconSizeDp) }
    var iconPackPkg by remember { mutableStateOf(themeSettings.iconPackPackage) }
    var selectedFontPath by remember { mutableStateOf(themeSettings.customFontPath) }
    var selectedFontName by remember { mutableStateOf(themeSettings.customFontName) }
    var cornerRadiusDp by remember { mutableIntStateOf(themeSettings.cornerRadiusDp) }
    var transparentWidgetBg by remember { mutableStateOf(themeSettings.transparentWidgetBackground) }

    var prevFontCount by remember { mutableIntStateOf(themeSettings.customFonts.size) }
    LaunchedEffect(themeSettings.customFonts) {
        if (themeSettings.customFonts.size > prevFontCount) {
            selectedFontPath = themeSettings.customFontPath
            selectedFontName = themeSettings.customFontName
        } else if (selectedFontPath.isNotBlank() &&
            themeSettings.customFonts.none { it.path == selectedFontPath }
        ) {
            selectedFontPath = ""
            selectedFontName = "System Default"
        }
        prevFontCount = themeSettings.customFonts.size
    }

    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val builtInFonts = listOf("System Default", "Serif", "Monospace")
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var viewportHeightPx by remember { mutableIntStateOf(600) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
        // Uncluttered top bar with Cancel / Save on top right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            EInkText(
                text = "ester Settings",
                style = EInkTypography.HeaderTitle.copy(fontSize = 21.sp),
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EInkButton(label = "Cancel", onClick = onDismiss)
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        onSave(
                            titleText.ifBlank { "Desktop" },
                            indicatorStyle,
                            statusBarVisible,
                            themeSettings.copy(
                                textScale = textScalePercent / 100f,
                                iconSizeDp = iconSizeDp,
                                iconPackPackage = iconPackPkg,
                                monochromeBlackIcons = monoBlack,
                                showAppLabels = showLabels,
                                customFontPath = selectedFontPath,
                                customFontName = selectedFontName,
                                cornerRadiusDp = cornerRadiusDp,
                                animationsEnabled = false,
                                transparentWidgetBackground = transparentWidgetBg
                            )
                        )
                    }
                )
            }
        }

        EInkDivider(modifier = Modifier.padding(vertical = 12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { size ->
                    if (size.height > 0) viewportHeightPx = size.height
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
            // Section 1: Header & Bar
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Homescreen")
                EInkTextInput(
                    value = titleText,
                    onValueChange = { titleText = it },
                    placeholder = "Desktop",
                    singleLine = true
                )
                SettingToggleRow(
                    label = "Show Status Bar",
                    checked = statusBarVisible,
                    onToggle = { statusBarVisible = !statusBarVisible }
                )
                SettingToggleRow(
                    label = "Show Homescreen App Labels",
                    checked = showLabels,
                    onToggle = { showLabels = !showLabels }
                )
                SettingToggleRow(
                    label = "Transparent Widget Background",
                    checked = transparentWidgetBg,
                    onToggle = { transparentWidgetBg = !transparentWidgetBg }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceChip(
                        label = "Page Numbers (1/2)",
                        selected = indicatorStyle == PageIndicatorStyle.NUMBERS,
                        onClick = { indicatorStyle = PageIndicatorStyle.NUMBERS },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceChip(
                        label = "Page Dots (● ○)",
                        selected = indicatorStyle == PageIndicatorStyle.DOTS,
                        onClick = { indicatorStyle = PageIndicatorStyle.DOTS },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Section 2: Sizing
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Sizing")
                EInkStepper(
                    label = "Text Size",
                    value = textScalePercent.coerceIn(80, 140),
                    minValue = 80,
                    maxValue = 140,
                    step = 10,
                    onValueChange = { textScalePercent = it },
                    suffix = "%"
                )
                EInkStepper(
                    label = "Icon Size",
                    value = iconSizeDp.coerceIn(32, 64),
                    minValue = 32,
                    maxValue = 64,
                    step = 4,
                    onValueChange = { iconSizeDp = it },
                    suffix = "dp"
                )
                EInkStepper(
                    label = "Corner Radius",
                    value = cornerRadiusDp.coerceIn(0, 16),
                    minValue = 0,
                    maxValue = 16,
                    step = 2,
                    onValueChange = { cornerRadiusDp = it },
                    suffix = "dp"
                )
            }

            // Section 3: Icons
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Icon Pack")
                SettingToggleRow(
                    label = "Monochrome Black Icon Tint",
                    checked = monoBlack,
                    onToggle = { monoBlack = !monoBlack }
                )
                availableIconPacks.forEach { pack ->
                    ChoiceChip(
                        label = pack.label,
                        selected = iconPackPkg == pack.id,
                        onClick = { iconPackPkg = pack.id },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Section 4: Fonts
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Font (.ttf / .otf)")
                    EInkButton(label = "+ Add Font", onClick = onRequestAddFont)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    builtInFonts.forEach { name ->
                        ChoiceChip(
                            label = if (name == "System Default") "Default" else name,
                            selected = selectedFontPath.isBlank() && selectedFontName == name,
                            onClick = {
                                selectedFontPath = ""
                                selectedFontName = name
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                themeSettings.customFonts.forEach { font ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChoiceChip(
                            label = font.name,
                            selected = selectedFontPath == font.path,
                            onClick = {
                                selectedFontPath = font.path
                                selectedFontName = font.name
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        EInkIconButton(
                            onClick = {
                                if (selectedFontPath == font.path) {
                                    selectedFontPath = ""
                                    selectedFontName = "System Default"
                                }
                                onRemoveCustomFont(font)
                            },
                            size = 34.dp,
                            bordered = true
                        ) {
                            CloseIcon(size = 13.dp)
                        }
                    }
                }
            }

            // Section 5: Data & Backup
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Data & Backup")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, EInkColors.Black, smallShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkText(
                        text = "Habits, streaks, and reading logs are stored locally in SQLite (ester_data.db).",
                        style = EInkTypography.Caption
                    )
                    if (dbSummary.isNotBlank()) {
                        EInkText(
                            text = dbSummary,
                            style = EInkTypography.Caption.copy(color = EInkColors.Black, fontWeight = FontWeight.Medium)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EInkButton(
                            label = "Backup DB",
                            onClick = onBackupDatabase,
                            modifier = Modifier.weight(1f)
                        )
                        EInkButton(
                            label = "Restore DB",
                            onClick = onRestoreDatabase,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    EInkDivider()
                    EInkText(
                        text = "Reader Sync Permissions (KOReader / NeoReader / Screen Time)",
                        style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold, color = EInkColors.Black)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EInkButton(
                            label = if (hasAllFilesAccess) "Files: Allowed" else "Allow Files",
                            filled = !hasAllFilesAccess,
                            onClick = onGrantAllFilesAccess,
                            modifier = Modifier.weight(1f)
                        )
                        EInkButton(
                            label = if (hasUsageStatsAccess) "Usage: Allowed" else "Allow Usage",
                            filled = !hasUsageStatsAccess,
                            onClick = onGrantUsageStatsAccess,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Section 6: About
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("About")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, EInkColors.Black, smallShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EInkText(
                            text = "ester",
                            style = EInkTypography.CardTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        )
                        EInkText(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = EInkTypography.Caption.copy(color = EInkColors.Black, fontWeight = FontWeight.Bold)
                        )
                    }
                    EInkText(
                        text = "Zero-animation widget home launcher built for e-ink tablets.",
                        style = EInkTypography.Caption
                    )
                    EInkButton(
                        label = "Repo: github.com/tfz4k1el/ester",
                        onClick = onOpenRepo,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EInkButton(
                        label = "Report a Bug",
                        onClick = onReportBug,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EInkDivider()
                    EInkText(
                        text = "CHANGELOG",
                        style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold, color = EInkColors.Black)
                    )
                    EInkText(
                        text = "v${BuildConfig.VERSION_NAME} — Stability & bug fixes: resilient KOReader Lua/SQLite/EPUB sync & UsageStats session tracking, atomic SQLite restore rollback, async image caching, dialog feedback banners, package change refresh, and full-refresh flash toggle fix.",
                        style = EInkTypography.Caption
                    )
                    EInkText(
                        text = "v1.2.0 — Universal KOReader, Boox NeoReader & UsageStats auto-sync for Currently Reading & Reading Analytics; direct EPUB/PDF/CBZ cover & metadata extraction; 3-way .sdr sidecar & statistics.sqlite3 support; tap-to-open books.",
                        style = EInkTypography.Caption
                    )
                    EInkText(
                        text = "v1.1.0 — Renamed to ester; full-screen App Drawer & Settings; external icon pack & monochrome tinting; Weather, Photo, Habit, Quick Tile, Streak & Reading widgets; SQLite backup/restore.",
                        style = EInkTypography.Caption
                    )
                    EInkText(
                        text = "v1.0.0 — Initial e-ink desktop grid, long-press placement dial, Calendar, Clock, Month Progress, Moon Phase, JSON SDUI cards, and Android widget hosting.",
                        style = EInkTypography.Caption
                    )
                }
            }

            Spacer(Modifier.height(64.dp))
            }

            HorizontalScrollControls(
                canScrollUp = scrollState.canScrollBackward,
                canScrollDown = scrollState.canScrollForward,
                onScrollUp = {
                    scope.launch {
                        scrollState.scroll {
                            scrollBy(-(viewportHeightPx * 0.8f).coerceAtLeast(240f))
                        }
                    }
                },
                onScrollDown = {
                    scope.launch {
                        scrollState.scroll {
                            scrollBy((viewportHeightPx * 0.8f).coerceAtLeast(240f))
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 4.dp)
            )
        }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    EInkText(
        text = text.uppercase(),
        style = EInkTypography.Caption.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = EInkColors.Black
        )
    )
}

@Composable
internal fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = interaction, indication = null, onClick = onToggle)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        EInkText(text = label, style = EInkTypography.Body, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .background(if (checked) EInkColors.Black else EInkColors.White, smallShape)
                .border(1.5.dp, EInkColors.Black, smallShape)
                .padding(horizontal = 10.dp, vertical = 4.dp)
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

@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = LocalEInkShapes.current.smallBoxCorner
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) EInkColors.Black else EInkColors.White)
            .border(1.dp, EInkColors.Black, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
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

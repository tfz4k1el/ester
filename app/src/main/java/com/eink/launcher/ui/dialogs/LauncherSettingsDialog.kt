package com.eink.launcher.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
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
    onSave: (
        newHeaderTitle: String,
        newIndicatorStyle: PageIndicatorStyle,
        newShowStatusBar: Boolean,
        newThemeSettings: LauncherThemeSettings
    ) -> Unit
) {
    var titleText by remember(headerTitle) { mutableStateOf(headerTitle) }
    var indicatorStyle by remember(pageIndicatorStyle) { mutableStateOf(pageIndicatorStyle) }
    var statusBarVisible by remember(showStatusBar) { mutableStateOf(showStatusBar) }
    var showLabels by remember(themeSettings) { mutableStateOf(themeSettings.showAppLabels) }
    var monoBlack by remember(themeSettings) { mutableStateOf(themeSettings.monochromeBlackIcons) }
    var textScalePercent by remember(themeSettings) {
        mutableIntStateOf(((themeSettings.textScale * 100f).roundToInt() / 10) * 10)
    }
    var iconSizeDp by remember(themeSettings) { mutableIntStateOf(themeSettings.iconSizeDp) }
    var iconPackPkg by remember(themeSettings) { mutableStateOf(themeSettings.iconPackPackage) }
    var selectedFontPath by remember(themeSettings) { mutableStateOf(themeSettings.customFontPath) }
    var selectedFontName by remember(themeSettings) { mutableStateOf(themeSettings.customFontName) }
    var cornerRadiusDp by remember(themeSettings) { mutableIntStateOf(themeSettings.cornerRadiusDp) }

    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val builtInFonts = listOf("System Default", "Serif", "Monospace")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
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
                style = EInkTypography.HeaderTitle.copy(fontSize = 21.sp)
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
                                animationsEnabled = false
                            )
                        )
                    }
                )
            }
        }

        EInkDivider(modifier = Modifier.padding(vertical = 12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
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

            Spacer(Modifier.height(12.dp))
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
private fun SettingToggleRow(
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

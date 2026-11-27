package com.eink.launcher.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eink.launcher.model.AppDrawerViewMode
import com.eink.launcher.model.AppEntry
import com.eink.launcher.ui.components.ArrowDownIcon
import com.eink.launcher.ui.components.ArrowUpIcon
import com.eink.launcher.ui.components.CloseIcon
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkIconButton
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.components.GridViewIcon
import com.eink.launcher.ui.components.ListViewIcon
import com.eink.launcher.ui.components.MoreDotsIcon
import com.eink.launcher.ui.dialogs.EInkTextInput
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import com.eink.launcher.ui.theme.LocalEInkThemeConfig
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppDrawerDialog(
    apps: List<AppEntry>,
    hiddenPackages: Set<String>,
    viewMode: AppDrawerViewMode,
    onToggleViewMode: () -> Unit,
    iconLoader: (AppEntry) -> ImageBitmap?,
    onDismiss: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onPinAppToDesktop: (AppEntry) -> Unit,
    onToggleHideApp: (AppEntry) -> Unit,
    onOpenAppInfo: (AppEntry) -> Unit,
    onUninstallApp: (AppEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    var selectedAppForOptions by remember { mutableStateOf<AppEntry?>(null) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var listViewportHeightPx by remember { mutableStateOf(600f) }

    val filtered = remember(apps, hiddenPackages, query, showHidden) {
        apps.filter { app ->
            val hiddenMatch = if (showHidden) true else app.packageName !in hiddenPackages
            val queryMatch = query.isBlank() || app.label.contains(query, ignoreCase = true)
            hiddenMatch && queryMatch
        }
    }

    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val iconSizeDp = LocalEInkThemeConfig.current.iconSizeDp.dp
    val gridCols = if (iconSizeDp >= 56.dp) 3 else 4
    val gridRows = remember(filtered, gridCols) { filtered.chunked(gridCols) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
            .padding(14.dp)
    ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar: Title + Grid/List toggle + Hidden toggle + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    EInkText(
                        text = "All Apps",
                        style = EInkTypography.HeaderTitle.copy(fontSize = 20.sp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hiddenPackages.isNotEmpty()) {
                            EInkButton(
                                label = if (showHidden) "All" else "Hidden (${hiddenPackages.size})",
                                onClick = { showHidden = !showHidden }
                            )
                        }
                        val toggleInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(smallShape)
                                .border(1.5.dp, EInkColors.Black, smallShape)
                                .clickable(
                                    interactionSource = toggleInteraction,
                                    indication = null,
                                    onClick = onToggleViewMode
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (viewMode == AppDrawerViewMode.LIST) {
                                GridViewIcon(size = 18.dp)
                            } else {
                                ListViewIcon(size = 18.dp)
                            }
                        }
                        EInkIconButton(onClick = onDismiss, size = 38.dp, bordered = true) {
                            CloseIcon(size = 15.dp)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Search bar at top
                EInkTextInput(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search apps...",
                    singleLine = true
                )

                EInkDivider(modifier = Modifier.padding(vertical = 10.dp))

                // App list or grid (zero overscroll animation via EInkTheme)
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        EInkText(
                            text = "No apps found",
                            style = EInkTypography.Body
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onSizeChanged { size ->
                                if (size.height > 0) {
                                    listViewportHeightPx = size.height.toFloat()
                                }
                            },
                        contentPadding = PaddingValues(bottom = 108.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (viewMode == AppDrawerViewMode.LIST) {
                            items(filtered, key = { "${it.packageName}/${it.activityName}" }) { app ->
                                val isHidden = app.packageName in hiddenPackages
                                val icon = remember(app, iconLoader) { iconLoader(app) }
                                val interaction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.2.dp, EInkColors.Black, smallShape)
                                        .combinedClickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = {
                                                onDismiss()
                                                onLaunchApp(app)
                                            },
                                            onLongClick = { selectedAppForOptions = app }
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AppIconView(
                                            label = app.label,
                                            icon = icon,
                                            sizeDp = iconSizeDp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        EInkText(
                                            text = if (isHidden) "${app.label} [Hidden]" else app.label,
                                            style = EInkTypography.Body.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    EInkIconButton(
                                        onClick = { selectedAppForOptions = app },
                                        size = 36.dp,
                                        bordered = true
                                    ) {
                                        MoreDotsIcon(size = 16.dp)
                                    }
                                }
                            }
                        } else {
                            items(
                                items = gridRows,
                                key = { row -> row.joinToString("|") { "${it.packageName}/${it.activityName}" } }
                            ) { rowApps ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    for (app in rowApps) {
                                        val isHidden = app.packageName in hiddenPackages
                                        val icon = remember(app, iconLoader) { iconLoader(app) }
                                        val interaction = remember { MutableInteractionSource() }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .border(1.2.dp, EInkColors.Black, smallShape)
                                                .combinedClickable(
                                                    interactionSource = interaction,
                                                    indication = null,
                                                    onClick = {
                                                        onDismiss()
                                                        onLaunchApp(app)
                                                    },
                                                    onLongClick = { selectedAppForOptions = app }
                                                )
                                                .padding(horizontal = 6.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            AppIconView(
                                                label = app.label,
                                                icon = icon,
                                                sizeDp = iconSizeDp
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            EInkText(
                                                text = if (isHidden) "${app.label} [H]" else app.label,
                                                style = EInkTypography.Caption.copy(
                                                    color = EInkColors.Black,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    textAlign = TextAlign.Center
                                                ),
                                                maxLines = 2
                                            )
                                        }
                                    }
                                    repeat(gridCols - rowApps.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Up & Down instant scroll navigation buttons
            if (filtered.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val canUp = listState.canScrollBackward
                    val canDown = listState.canScrollForward
                    val upInteraction = remember { MutableInteractionSource() }
                    val downInteraction = remember { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(smallShape)
                            .background(EInkColors.White)
                            .border(
                                1.5.dp,
                                if (canUp) EInkColors.Black else EInkColors.MidGray,
                                smallShape
                            )
                            .clickable(
                                enabled = canUp,
                                interactionSource = upInteraction,
                                indication = null
                            ) {
                                scope.launch {
                                    listState.scroll {
                                        scrollBy(-(listViewportHeightPx * 0.85f).coerceAtLeast(200f))
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ArrowUpIcon(
                            size = 20.dp,
                            color = if (canUp) EInkColors.Black else EInkColors.MidGray
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(smallShape)
                            .background(EInkColors.White)
                            .border(
                                1.5.dp,
                                if (canDown) EInkColors.Black else EInkColors.MidGray,
                                smallShape
                            )
                            .clickable(
                                enabled = canDown,
                                interactionSource = downInteraction,
                                indication = null
                            ) {
                                scope.launch {
                                    listState.scroll {
                                        scrollBy((listViewportHeightPx * 0.85f).coerceAtLeast(200f))
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ArrowDownIcon(
                            size = 20.dp,
                            color = if (canDown) EInkColors.Black else EInkColors.MidGray
                        )
                    }
                }
            }
        }

    val optionApp = selectedAppForOptions
    if (optionApp != null) {
        val isHidden = optionApp.packageName in hiddenPackages
        EInkDialogFrame(
            title = optionApp.label,
            onDismiss = { selectedAppForOptions = null }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EInkButton(
                    label = "Open App",
                    filled = true,
                    onClick = {
                        selectedAppForOptions = null
                        onDismiss()
                        onLaunchApp(optionApp)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                EInkButton(
                    label = "Pin Shortcut to Desktop",
                    onClick = {
                        selectedAppForOptions = null
                        onDismiss()
                        onPinAppToDesktop(optionApp)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                EInkButton(
                    label = if (isHidden) "Unhide from Apps" else "Hide from Apps",
                    onClick = {
                        onToggleHideApp(optionApp)
                        selectedAppForOptions = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                EInkButton(
                    label = "App Info",
                    onClick = {
                        selectedAppForOptions = null
                        onOpenAppInfo(optionApp)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                EInkButton(
                    label = "Uninstall",
                    onClick = {
                        selectedAppForOptions = null
                        onUninstallApp(optionApp)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun AppIconView(
    label: String,
    icon: ImageBitmap?,
    sizeDp: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = label,
            modifier = modifier
                .size(sizeDp)
                .clip(smallShape),
            contentScale = ContentScale.Fit
        )
    } else {
        Box(
            modifier = modifier
                .size(sizeDp)
                .border(1.4.dp, EInkColors.Black, smallShape),
            contentAlignment = Alignment.Center
        ) {
            EInkText(
                text = label.trim().take(2).uppercase(),
                style = EInkTypography.CardTitle.copy(fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
    }
}

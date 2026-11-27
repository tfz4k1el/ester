package com.eink.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eink.launcher.model.AppEntry
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.dialogs.EInkTextInput
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTypography

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppDrawerDialog(
    apps: List<AppEntry>,
    hiddenPackages: Set<String>,
    onDismiss: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onPinAppToDesktop: (AppEntry) -> Unit,
    onToggleHideApp: (AppEntry) -> Unit,
    onOpenAppInfo: (AppEntry) -> Unit,
    onUninstallApp: (AppEntry) -> Unit,
    onOpenAddWidget: () -> Unit,
    onOpenGridSettings: () -> Unit,
    onSetDefaultLauncher: () -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var selectedAppForOptions by remember { mutableStateOf<AppEntry?>(null) }

    val filtered = remember(apps, hiddenPackages, query, showHidden) {
        apps.filter { app ->
            val hiddenMatch = if (showHidden) true else app.packageName !in hiddenPackages
            val queryMatch = query.isBlank() ||
                app.label.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true)
            hiddenMatch && queryMatch
        }
    }

    val pageSize = 10
    val totalPages = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = pageIndex.coerceIn(0, totalPages - 1)
    val pageApps = filtered.drop(safePage * pageSize).take(pageSize)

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
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                EInkText(
                    text = "Apps & Launcher",
                    style = EInkTypography.HeaderTitle.copy(fontSize = 20.sp)
                )
                EInkButton(label = "Close", onClick = onDismiss)
            }

            Spacer(Modifier.height(10.dp))

            // Quick launcher tools row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EInkButton(
                    label = "+ Add Widget",
                    filled = true,
                    onClick = {
                        onDismiss()
                        onOpenAddWidget()
                    },
                    modifier = Modifier.weight(1f)
                )
                EInkButton(
                    label = "Grid & JSON",
                    onClick = {
                        onDismiss()
                        onOpenGridSettings()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EInkButton(
                    label = "Set Default Home",
                    onClick = onSetDefaultLauncher,
                    modifier = Modifier.weight(1f)
                )
                EInkButton(
                    label = "Android Settings",
                    onClick = onOpenSystemSettings,
                    modifier = Modifier.weight(1f)
                )
            }

            EInkDivider(modifier = Modifier.padding(vertical = 10.dp))

            // Search bar + Hidden toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    EInkTextInput(
                        value = query,
                        onValueChange = {
                            query = it
                            pageIndex = 0
                        },
                        placeholder = "Filter apps...",
                        singleLine = true
                    )
                }
                if (hiddenPackages.isNotEmpty()) {
                    EInkButton(
                        label = if (showHidden) "All" else "Hidden (${hiddenPackages.size})",
                        onClick = { showHidden = !showHidden }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Paginated crisp app list (no scroll inertia needed on e-ink)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(pageApps, key = { "${it.packageName}/${it.activityName}" }) { app ->
                    val isHidden = app.packageName in hiddenPackages
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.2.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                            .combinedClickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = {
                                    onDismiss()
                                    onLaunchApp(app)
                                },
                                onLongClick = { selectedAppForOptions = app }
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            EInkText(
                                text = if (isHidden) "${app.label} [Hidden]" else app.label,
                                style = EInkTypography.Body.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            EInkText(
                                text = app.packageName,
                                style = EInkTypography.Caption.copy(fontSize = 11.sp),
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        EInkButton(
                            label = "•••",
                            onClick = { selectedAppForOptions = app }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Page footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                EInkButton(
                    label = "◀ Prev",
                    enabled = safePage > 0,
                    onClick = { pageIndex = (safePage - 1).coerceAtLeast(0) }
                )
                EInkText(
                    text = "Page ${safePage + 1} / $totalPages (${filtered.size} apps)",
                    style = EInkTypography.Caption.copy(fontSize = 12.sp)
                )
                EInkButton(
                    label = "Next ▶",
                    enabled = safePage < totalPages - 1,
                    onClick = { pageIndex = (safePage + 1).coerceAtMost(totalPages - 1) }
                )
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
                EInkText(text = optionApp.packageName, style = EInkTypography.Mono)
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
                    label = if (isHidden) "Unhide from Drawer" else "Hide from Drawer",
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

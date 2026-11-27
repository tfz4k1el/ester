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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.data.InstalledWidgetProvider
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTypography

@Composable
fun AddWidgetDialog(
    installedApps: List<AppEntry>,
    androidProviders: List<InstalledWidgetProvider>,
    onDismiss: () -> Unit,
    onAddBuiltIn: (WidgetType) -> Unit,
    onAddShortcut: (AppEntry) -> Unit,
    onAddAndroidWidget: (InstalledWidgetProvider) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Built-in / JSON", "3rd-Party Widgets", "App Shortcuts")

    EInkDialogFrame(
        title = "Add to Desktop",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                            .background(
                                if (selected) EInkColors.Black else EInkColors.White,
                                EInkShapes.SmallBoxCorner
                            )
                            .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (tab) {
                    0 -> {
                        val types = listOf(
                            WidgetType.JSON_CARD to "Render custom metrics, lists, progress & matrices from JSON",
                            WidgetType.PROGRESS_CARD to "Book / reading / task card with thumbnail & progress bar (JSON)",
                            WidgetType.CALENDAR to "Monthly calendar grid with inverted today highlight",
                            WidgetType.CLOCK to "Large crisp digital clock & date",
                            WidgetType.MONTH_PROGRESS to "Elapsed day blocks or custom JSON habit matrix",
                            WidgetType.MOON_PHASE to "Lunar phase graphic & moonrise/moonset (offline or JSON)"
                        )
                        types.forEach { (type, desc) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    EInkText(
                                        text = "${type.displayName} (${type.defaultColSpan}×${type.defaultRowSpan})",
                                        style = EInkTypography.Body.copy(fontWeight = FontWeight.Bold)
                                    )
                                    EInkText(text = desc, style = EInkTypography.Caption)
                                }
                                EInkButton(label = "Add", onClick = { onAddBuiltIn(type) })
                            }
                        }
                    }
                    1 -> {
                        if (androidProviders.isEmpty()) {
                            EInkText(
                                text = "No third-party Android app widgets found on this device.",
                                style = EInkTypography.Body
                            )
                        } else {
                            androidProviders.forEach { provider ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        EInkText(
                                            text = provider.label,
                                            style = EInkTypography.Body.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                        EInkText(
                                            text = "${provider.packageName} · ${provider.minColsEstimate}×${provider.minRowsEstimate}",
                                            style = EInkTypography.Caption,
                                            maxLines = 1
                                        )
                                    }
                                    EInkButton(label = "Add", onClick = { onAddAndroidWidget(provider) })
                                }
                            }
                        }
                    }
                    2 -> {
                        installedApps.forEach { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    EInkText(
                                        text = app.label,
                                        style = EInkTypography.Body.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1
                                    )
                                    EInkText(
                                        text = app.packageName,
                                        style = EInkTypography.Caption,
                                        maxLines = 1
                                    )
                                }
                                EInkButton(label = "Add", onClick = { onAddShortcut(app) })
                            }
                        }
                    }
                }
            }
        }
    }
}

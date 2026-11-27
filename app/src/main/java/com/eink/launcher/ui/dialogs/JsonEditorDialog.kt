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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.data.JsonWidgetEngine
import com.eink.launcher.data.WidgetJsonTemplates
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTypography

@Composable
fun JsonEditorDialog(
    widget: WidgetItem,
    jsonEngine: JsonWidgetEngine,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    var title by remember(widget.id) { mutableStateOf(widget.title) }
    var sourceType by remember(widget.id) { mutableStateOf(widget.dataSourceType) }
    var sourceLocation by remember(widget.id) { mutableStateOf(widget.dataSourceLocation) }
    var inlineJson by remember(widget.id) { mutableStateOf(widget.inlineJson) }

    val validation = remember(inlineJson, sourceType) {
        if (sourceType == DataSourceType.INLINE_JSON || inlineJson.isNotBlank()) {
            jsonEngine.parseRawJson(inlineJson)
        } else {
            null
        }
    }

    EInkDialogFrame(
        title = "JSON & Data Source",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkText(
                text = "Widget ID: ${widget.id}",
                style = EInkTypography.Mono.copy(fontSize = 11.sp)
            )

            // Title input
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Widget Label", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium))
                EInkTextInput(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = "Widget Title",
                    singleLine = true
                )
            }

            // Source type selector
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Data Source", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DataSourceType.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pair.forEach { ds ->
                                val selected = sourceType == ds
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
                                        ) { sourceType = ds }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EInkText(
                                        text = ds.label,
                                        style = EInkTypography.Caption.copy(
                                            color = if (selected) EInkColors.White else EInkColors.Black,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Box(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (sourceType == DataSourceType.LOCAL_FILE || sourceType == DataSourceType.HTTP_URL) {
                val hint = if (sourceType == DataSourceType.LOCAL_FILE) {
                    "/sdcard/Documents/EInkLauncher/widget.json"
                } else {
                    "http://192.168.1.10:8080/widget.json"
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EInkText(
                        text = if (sourceType == DataSourceType.LOCAL_FILE) "File Path" else "JSON Endpoint URL",
                        style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium)
                    )
                    EInkTextInput(
                        value = sourceLocation,
                        onValueChange = { sourceLocation = it },
                        placeholder = hint,
                        singleLine = true
                    )
                }
            }

            if (sourceType == DataSourceType.BROADCAST_PUSH) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                        .padding(8.dp)
                ) {
                    EInkText(
                        text = "Push JSON via ADB / Termux:\nam broadcast -a com.eink.launcher.ACTION_UPDATE_WIDGET --es widget_id \"${widget.id}\" --es json '{\"title\":\"...\"}'",
                        style = EInkTypography.Mono.copy(fontSize = 10.sp)
                    )
                }
            }

            if (sourceType == DataSourceType.INLINE_JSON || sourceType == DataSourceType.BROADCAST_PUSH) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EInkText("JSON Payload", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            EInkButton(
                                label = "Book",
                                onClick = { inlineJson = WidgetJsonTemplates.BOOK_PROGRESS_SAMPLE }
                            )
                            EInkButton(
                                label = "Blocks",
                                onClick = { inlineJson = WidgetJsonTemplates.SYSTEM_JSON_SAMPLE }
                            )
                            EInkButton(
                                label = "Habit",
                                onClick = { inlineJson = WidgetJsonTemplates.HABIT_MATRIX_SAMPLE }
                            )
                        }
                    }
                    EInkTextInput(
                        value = inlineJson,
                        onValueChange = { inlineJson = it },
                        placeholder = "{ \"title\": \"My Widget\", \"blocks\": [] }",
                        singleLine = false,
                        modifier = Modifier.heightIn(min = 140.dp, max = 240.dp)
                    )
                    if (validation != null) {
                        EInkText(
                            text = validation.error ?: "JSON valid (${validation.payload?.blocks?.size ?: 0} blocks)",
                            style = EInkTypography.Caption.copy(
                                fontWeight = FontWeight.Medium,
                                color = EInkColors.Black
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(
                    label = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                EInkButton(
                    label = "Save & Refresh",
                    filled = true,
                    onClick = {
                        onSave(
                            widget.copy(
                                title = title.trim(),
                                dataSourceType = sourceType,
                                dataSourceLocation = sourceLocation.trim(),
                                inlineJson = inlineJson
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun EInkTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(EInkColors.White, EInkShapes.SmallBoxCorner)
            .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
            .padding(10.dp)
    ) {
        if (value.isEmpty()) {
            EInkText(
                text = placeholder,
                style = EInkTypography.Mono.copy(color = EInkColors.MidGray)
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = EInkTypography.Mono,
            cursorBrush = SolidColor(EInkColors.Black),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

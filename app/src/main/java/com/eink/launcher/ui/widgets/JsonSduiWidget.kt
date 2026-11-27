package com.eink.launcher.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.model.JsonBlock
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import kotlin.math.ceil

@Composable
fun JsonSduiWidget(
    widget: WidgetItem,
    dataState: WidgetDataState,
    modifier: Modifier = Modifier
) {
    val payload = dataState.payload

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dataState.error != null) {
            EInkText(
                text = widget.title.ifBlank { "Data Card" },
                style = EInkTypography.CardTitle,
                maxLines = 1
            )
            EInkDivider()
            EInkText(
                text = dataState.error,
                style = EInkTypography.Caption,
                maxLines = 3
            )
            EInkText(
                text = "Long-press to link a data file.",
                style = EInkTypography.Caption.copy(fontSize = 10.sp),
                maxLines = 2
            )
            return@Column
        }

        if (payload == null) {
            EInkText(
                text = widget.title.ifBlank { "Data Card" },
                style = EInkTypography.CardTitle,
                maxLines = 1
            )
            EInkText(
                text = "No data file linked. Long-press to link a file.",
                style = EInkTypography.Caption,
                maxLines = 2
            )
            return@Column
        }

        val headerTitle = payload.title ?: widget.title.takeIf { it.isNotBlank() }
        if (!headerTitle.isNullOrBlank()) {
            EInkText(
                text = headerTitle,
                style = EInkTypography.CardTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        if (!payload.subtitle.isNullOrBlank()) {
            EInkText(
                text = payload.subtitle,
                style = EInkTypography.Caption,
                maxLines = 1
            )
        }

        for (block in payload.blocks) {
            RenderJsonBlock(block)
        }
    }
}

@Composable
private fun RenderJsonBlock(block: JsonBlock) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    when (block.type.lowercase()) {
        "header" -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EInkText(
                    text = block.left.orEmpty(),
                    style = EInkTypography.Body.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!block.right.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .border(1.dp, EInkColors.Black, smallShape)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        EInkText(
                            text = block.right,
                            style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold, color = EInkColors.Black),
                            maxLines = 1
                        )
                    }
                }
            }
        }
        "metric" -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    if (!block.label.isNullOrBlank()) {
                        EInkText(text = block.label, style = EInkTypography.Caption, maxLines = 1)
                    }
                    EInkText(
                        text = block.value.orEmpty(),
                        style = EInkTypography.DisplayClock.copy(fontSize = 26.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1
                    )
                }
                if (!block.detail.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    EInkText(text = block.detail, style = EInkTypography.Caption, maxLines = 1)
                }
            }
        }
        "row" -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (item in block.rowItems) {
                    Column(modifier = Modifier.weight(1f)) {
                        EInkText(text = item.label, style = EInkTypography.Caption, maxLines = 1)
                        EInkText(
                            text = item.value,
                            style = EInkTypography.Body.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1
                        )
                    }
                }
            }
        }
        "progress" -> {
            val pct = (block.progress ?: 0f).coerceIn(0f, 1f)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    EInkText(text = block.label.orEmpty(), style = EInkTypography.Caption, maxLines = 1)
                    EInkText(text = block.caption.orEmpty(), style = EInkTypography.Caption, maxLines = 1)
                }
                Spacer(Modifier.height(4.dp))
                EInkProgressBar(progress = pct)
            }
        }
        "matrix" -> {
            val total = (block.total ?: 14).coerceIn(1, 50)
            val filled = (block.filled ?: 0).coerceIn(0, total)
            val cols = (block.cols ?: 7).coerceIn(1, 14)
            val rows = ceil(total.toDouble() / cols).toInt()
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val gap = 3.dp
                val cellSize = ((maxWidth - gap * (cols - 1)) / cols).coerceIn(6.dp, 11.dp)
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    for (r in 0 until rows) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (c in 0 until cols) {
                                val idx = r * cols + c
                                if (idx < total) {
                                    val isFilled = idx < filled
                                    Box(
                                        modifier = Modifier
                                            .size(cellSize)
                                            .clip(smallShape)
                                            .background(if (isFilled) EInkColors.Black else EInkColors.White)
                                            .border(1.dp, EInkColors.Black, smallShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        "list" -> {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (item in block.items) {
                    EInkText(
                        text = "• $item",
                        style = EInkTypography.Caption.copy(color = EInkColors.Black),
                        maxLines = 1
                    )
                }
            }
        }
        "divider" -> {
            EInkDivider()
        }
        else -> {
            val fontSize = when (block.size?.lowercase()) {
                "lg" -> 16.sp
                "sm" -> 11.sp
                else -> 13.sp
            }
            EInkText(
                text = block.text ?: block.value.orEmpty(),
                style = EInkTypography.Body.copy(
                    fontSize = fontSize,
                    fontWeight = if (block.bold) FontWeight.Bold else FontWeight.Normal
                ),
                maxLines = 3
            )
        }
    }
}

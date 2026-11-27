package com.eink.launcher.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import com.eink.launcher.ui.theme.LocalEInkThemeConfig

@Composable
fun EInkText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = EInkTypography.Body,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    val themeCfg = LocalEInkThemeConfig.current
    val scaledSize = if (style.fontSize != androidx.compose.ui.unit.TextUnit.Unspecified) {
        style.fontSize * themeCfg.textScale
    } else {
        style.fontSize
    }
    val scaledLineHeight = if (style.lineHeight != androidx.compose.ui.unit.TextUnit.Unspecified) {
        style.lineHeight * themeCfg.textScale
    } else {
        style.lineHeight
    }
    val effectiveStyle = style.copy(
        fontSize = scaledSize,
        lineHeight = scaledLineHeight,
        fontFamily = themeCfg.fontFamily ?: style.fontFamily
    )
    BasicText(
        text = text,
        modifier = modifier,
        style = effectiveStyle,
        maxLines = maxLines,
        overflow = overflow
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EInkCard(
    modifier: Modifier = Modifier,
    border: BorderStroke = EInkShapes.CardBorder,
    transparent: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val cardShape = LocalEInkShapes.current.cardCorner
    val interaction = remember { MutableInteractionSource() }
    val clickMod = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .clip(cardShape)
            .background(if (transparent) Color.Transparent else EInkColors.White)
            .border(border, cardShape)
            .then(clickMod),
        content = content
    )
}

@Composable
fun EInkButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val bg = when {
        !enabled -> EInkColors.White
        filled -> EInkColors.Black
        else -> EInkColors.White
    }
    val fg = when {
        !enabled -> EInkColors.MidGray
        filled -> EInkColors.White
        else -> EInkColors.Black
    }
    val borderColor = if (enabled) EInkColors.Black else EInkColors.MidGray
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clip(smallShape)
            .background(bg)
            .border(1.5.dp, borderColor, smallShape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        EInkText(
            text = label,
            style = EInkTypography.Body.copy(
                color = fg,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

@Composable
fun EInkIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    bordered: Boolean = false,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val interaction = remember { MutableInteractionSource() }
    val borderMod = if (bordered) {
        Modifier.border(1.5.dp, if (enabled) EInkColors.Black else EInkColors.MidGray, smallShape)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(size)
            .then(borderMod)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun EInkStepper(
    label: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    step: Int = 1,
    suffix: String = ""
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        EInkText(
            text = label,
            style = EInkTypography.Body.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EInkButton(
                label = "−",
                enabled = value > minValue,
                onClick = { if (value > minValue) onValueChange((value - step).coerceAtLeast(minValue)) },
                modifier = Modifier.size(40.dp),
                contentPadding = PaddingValues(0.dp)
            )
            Box(
                modifier = Modifier
                    .widthIn(min = 56.dp)
                    .height(40.dp)
                    .border(1.dp, EInkColors.Black, smallShape)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                EInkText(
                    text = "$value$suffix",
                    style = EInkTypography.Body.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                    maxLines = 1
                )
            }
            EInkButton(
                label = "+",
                enabled = value < maxValue,
                onClick = { if (value < maxValue) onValueChange((value + step).coerceAtMost(maxValue)) },
                modifier = Modifier.size(40.dp),
                contentPadding = PaddingValues(0.dp)
            )
        }
    }
}

@Composable
fun EInkDivider(modifier: Modifier = Modifier, thickness: Dp = 1.dp) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(EInkColors.Black)
    )
}

data class StatusBannerState(
    val message: String,
    val isAccessibilityPrompt: Boolean = false,
    val onTap: () -> Unit = {}
)

val LocalStatusBanner = staticCompositionLocalOf<StatusBannerState?> { null }

@Composable
fun EInkStatusBanner(
    state: StatusBannerState,
    modifier: Modifier = Modifier
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val dismissInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .background(EInkColors.Black, smallShape)
            .border(1.5.dp, EInkColors.Black, smallShape)
            .clickable(
                interactionSource = dismissInteraction,
                indication = null,
                onClick = state.onTap
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        EInkText(
            text = if (state.isAccessibilityPrompt) {
                "${state.message}  (tap to open)"
            } else {
                "${state.message}  (tap to dismiss)"
            },
            style = EInkTypography.Body.copy(color = EInkColors.White)
        )
    }
}

@Composable
fun EInkDialogFrame(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 480.dp,
    content: @Composable () -> Unit
) {
    val cardShape = LocalEInkShapes.current.cardCorner
    val statusBanner = LocalStatusBanner.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .background(EInkColors.White, cardShape)
                    .border(2.dp, EInkColors.Black, cardShape)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    EInkText(
                        text = title,
                        style = EInkTypography.HeaderTitle.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                    EInkIconButton(onClick = onDismiss, size = 34.dp, bordered = true) {
                        CloseIcon(size = 14.dp)
                    }
                }
                EInkDivider(modifier = Modifier.padding(vertical = 10.dp))
                content()
                if (statusBanner != null) {
                    Spacer(Modifier.height(10.dp))
                    EInkStatusBanner(
                        state = statusBanner,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun CloseIcon(modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = 2.dp.toPx()
        val pad = 2.dp.toPx()
        drawLine(EInkColors.Black, Offset(pad, pad), Offset(this.size.width - pad, this.size.height - pad), strokeWidth = stroke, cap = StrokeCap.Square)
        drawLine(EInkColors.Black, Offset(this.size.width - pad, pad), Offset(pad, this.size.height - pad), strokeWidth = stroke, cap = StrokeCap.Square)
    }
}

@Composable
fun MoreDotsIcon(modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Canvas(modifier = modifier.size(size)) {
        val r = 1.6.dp.toPx()
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val d = 5.dp.toPx()
        drawCircle(EInkColors.Black, radius = r, center = Offset(cx, cy - d))
        drawCircle(EInkColors.Black, radius = r, center = Offset(cx, cy))
        drawCircle(EInkColors.Black, radius = r, center = Offset(cx, cy + d))
    }
}

@Composable
fun ChevronLeftIcon(modifier: Modifier = Modifier, size: Dp = 12.dp, enabled: Boolean = true) {
    Canvas(modifier = modifier.size(size)) {
        val color = if (enabled) EInkColors.Black else EInkColors.MidGray
        val stroke = 1.8.dp.toPx()
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.68f, this@Canvas.size.height * 0.2f)
            lineTo(this@Canvas.size.width * 0.32f, this@Canvas.size.height * 0.5f)
            lineTo(this@Canvas.size.width * 0.68f, this@Canvas.size.height * 0.8f)
        }
        drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Square, join = StrokeJoin.Miter))
    }
}

@Composable
fun ChevronRightIcon(modifier: Modifier = Modifier, size: Dp = 12.dp, enabled: Boolean = true) {
    Canvas(modifier = modifier.size(size)) {
        val color = if (enabled) EInkColors.Black else EInkColors.MidGray
        val stroke = 1.8.dp.toPx()
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.32f, this@Canvas.size.height * 0.2f)
            lineTo(this@Canvas.size.width * 0.68f, this@Canvas.size.height * 0.5f)
            lineTo(this@Canvas.size.width * 0.32f, this@Canvas.size.height * 0.8f)
        }
        drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Square, join = StrokeJoin.Miter))
    }
}

@Composable
fun EsterLogoIcon(modifier: Modifier = Modifier, size: Dp = 20.dp) {
    // Skeletal chemical structure of an ester functional group: R - C(=O) - O - R'
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.6.dp.toPx()
        val doubleStroke = 1.4.dp.toPx()
        val oRadius = w * 0.105f

        val cX = w * 0.38f
        val cY = h * 0.58f
        val oTopCenter = Offset(cX, h * 0.17f)
        val oRightCenter = Offset(w * 0.67f, h * 0.76f)

        // Left R - C bond
        drawLine(
            color = EInkColors.Black,
            start = Offset(w * 0.08f, h * 0.76f),
            end = Offset(cX, cY),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )

        // C = O vertical double bond
        val dbDx = w * 0.068f
        val dbBottomY = cY - 0.5.dp.toPx()
        val dbTopY = oTopCenter.y + oRadius + 0.5.dp.toPx()
        drawLine(
            color = EInkColors.Black,
            start = Offset(cX - dbDx, dbBottomY),
            end = Offset(cX - dbDx, dbTopY),
            strokeWidth = doubleStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = EInkColors.Black,
            start = Offset(cX + dbDx, dbBottomY),
            end = Offset(cX + dbDx, dbTopY),
            strokeWidth = doubleStroke,
            cap = StrokeCap.Round
        )

        // Carbonyl oxygen (O)
        drawCircle(
            color = EInkColors.Black,
            radius = oRadius,
            center = oTopCenter,
            style = Stroke(width = doubleStroke)
        )

        // C - O bond (stopping cleanly at the ether O ring)
        val dx1 = oRightCenter.x - cX
        val dy1 = oRightCenter.y - cY
        val len1 = kotlin.math.hypot(dx1, dy1).coerceAtLeast(1f)
        val end1 = Offset(
            oRightCenter.x - (dx1 / len1) * (oRadius + 0.5.dp.toPx()),
            oRightCenter.y - (dy1 / len1) * (oRadius + 0.5.dp.toPx())
        )
        drawLine(
            color = EInkColors.Black,
            start = Offset(cX, cY),
            end = end1,
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )

        // Ether oxygen (O)
        drawCircle(
            color = EInkColors.Black,
            radius = oRadius,
            center = oRightCenter,
            style = Stroke(width = doubleStroke)
        )

        // O - R' bond
        val rPrime = Offset(w * 0.92f, h * 0.58f)
        val dx2 = rPrime.x - oRightCenter.x
        val dy2 = rPrime.y - oRightCenter.y
        val len2 = kotlin.math.hypot(dx2, dy2).coerceAtLeast(1f)
        val start2 = Offset(
            oRightCenter.x + (dx2 / len2) * (oRadius + 0.5.dp.toPx()),
            oRightCenter.y + (dy2 / len2) * (oRadius + 0.5.dp.toPx())
        )
        drawLine(
            color = EInkColors.Black,
            start = start2,
            end = rPrime,
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun GridViewIcon(modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Canvas(modifier = modifier.size(size)) {
        val gap = this.size.width * 0.14f
        val cell = (this.size.width - gap * 3) / 2f
        val stroke = 1.4.dp.toPx()
        for (r in 0..1) {
            for (c in 0..1) {
                drawRect(
                    color = EInkColors.Black,
                    topLeft = Offset(gap + c * (cell + gap), gap + r * (cell + gap)),
                    size = Size(cell, cell),
                    style = Stroke(width = stroke)
                )
            }
        }
    }
}

@Composable
fun ListViewIcon(modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = 1.6.dp.toPx()
        val l = 2.dp.toPx()
        val r = this.size.width - 2.dp.toPx()
        for (yFrac in listOf(0.26f, 0.50f, 0.74f)) {
            drawLine(EInkColors.Black, Offset(l, this.size.height * yFrac), Offset(r, this.size.height * yFrac), strokeWidth = stroke)
        }
    }
}

@Composable
fun ArrowUpIcon(modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = EInkColors.Black) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.25f, this@Canvas.size.height * 0.62f)
            lineTo(this@Canvas.size.width * 0.50f, this@Canvas.size.height * 0.34f)
            lineTo(this@Canvas.size.width * 0.75f, this@Canvas.size.height * 0.62f)
        }
        drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Square, join = StrokeJoin.Miter))
    }
}

@Composable
fun ArrowDownIcon(modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = EInkColors.Black) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.25f, this@Canvas.size.height * 0.38f)
            lineTo(this@Canvas.size.width * 0.50f, this@Canvas.size.height * 0.66f)
            lineTo(this@Canvas.size.width * 0.75f, this@Canvas.size.height * 0.38f)
        }
        drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Square, join = StrokeJoin.Miter))
    }
}

@Composable
fun RefreshIcon(modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = 1.8.dp.toPx()
        val inset = 2.8.dp.toPx()
        val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
        drawArc(
            color = EInkColors.Black,
            startAngle = 25f,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        // Filled arrowhead tangent to clockwise arc end (305 deg)
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val r = arcSize.width / 2f
        val endRad = Math.toRadians(305.0)
        val radX = kotlin.math.cos(endRad).toFloat()
        val radY = kotlin.math.sin(endRad).toFloat()
        val tanX = -radY
        val tanY = radX
        val baseX = cx + r * radX
        val baseY = cy + r * radY
        val tipLen = 3.8.dp.toPx()
        val halfWing = 3.2.dp.toPx()
        val arrow = Path().apply {
            moveTo(baseX + tanX * tipLen, baseY + tanY * tipLen)
            lineTo(
                baseX - tanX * 0.8.dp.toPx() + radX * halfWing,
                baseY - tanY * 0.8.dp.toPx() + radY * halfWing
            )
            lineTo(
                baseX - tanX * 0.8.dp.toPx() - radX * halfWing,
                baseY - tanY * 0.8.dp.toPx() - radY * halfWing
            )
            close()
        }
        drawPath(path = arrow, color = EInkColors.Black)
    }
}

@Composable
fun HorizontalScrollControls(
    canScrollUp: Boolean,
    canScrollDown: Boolean,
    onScrollUp: () -> Unit,
    onScrollDown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val upInteraction = remember { MutableInteractionSource() }
    val downInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(smallShape)
                .background(EInkColors.White)
                .border(
                    1.5.dp,
                    if (canScrollUp) EInkColors.Black else EInkColors.MidGray,
                    smallShape
                )
                .clickable(
                    enabled = canScrollUp,
                    interactionSource = upInteraction,
                    indication = null,
                    onClick = onScrollUp
                ),
            contentAlignment = Alignment.Center
        ) {
            ArrowUpIcon(
                size = 20.dp,
                color = if (canScrollUp) EInkColors.Black else EInkColors.MidGray
            )
        }

        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(smallShape)
                .background(EInkColors.White)
                .border(
                    1.5.dp,
                    if (canScrollDown) EInkColors.Black else EInkColors.MidGray,
                    smallShape
                )
                .clickable(
                    enabled = canScrollDown,
                    interactionSource = downInteraction,
                    indication = null,
                    onClick = onScrollDown
                ),
            contentAlignment = Alignment.Center
        ) {
            ArrowDownIcon(
                size = 20.dp,
                color = if (canScrollDown) EInkColors.Black else EInkColors.MidGray
            )
        }
    }
}

@Composable
fun MenuIcon(modifier: Modifier = Modifier, size: Dp = 20.dp) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = 2.dp.toPx()
        val left = 2.dp.toPx()
        val right = this.size.width - 2.dp.toPx()
        val y1 = this.size.height * 0.25f
        val y2 = this.size.height * 0.50f
        val y3 = this.size.height * 0.75f
        drawLine(EInkColors.Black, Offset(left, y1), Offset(right, y1), strokeWidth = stroke)
        drawLine(EInkColors.Black, Offset(left, y2), Offset(right, y2), strokeWidth = stroke)
        drawLine(EInkColors.Black, Offset(left, y3), Offset(right, y3), strokeWidth = stroke)
    }
}

@Composable
fun BatteryIcon(percent: Int, isCharging: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 24.dp, height = 13.dp)) {
        val stroke = 1.4.dp.toPx()
        val capW = 2.2.dp.toPx()
        val bodyW = size.width - capW - 1.dp.toPx()
        val bodyH = size.height
        drawRoundRect(
            color = EInkColors.Black,
            topLeft = Offset(0f, 0f),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawRect(
            color = EInkColors.Black,
            topLeft = Offset(bodyW + 1.dp.toPx(), bodyH * 0.28f),
            size = Size(capW, bodyH * 0.44f)
        )
        val innerPad = stroke * 1.4f
        val fillMaxW = (bodyW - innerPad * 2).coerceAtLeast(0f)
        val fillW = fillMaxW * (percent.coerceIn(0, 100) / 100f)
        if (fillW > 0f) {
            drawRect(
                color = EInkColors.Black,
                topLeft = Offset(innerPad, innerPad),
                size = Size(fillW, bodyH - innerPad * 2)
            )
        }
        if (isCharging) {
            val midX = bodyW * 0.5f
            drawLine(
                color = EInkColors.White,
                start = Offset(midX + 1.5f, innerPad),
                end = Offset(midX - 1.5f, bodyH - innerPad),
                strokeWidth = 1.4f
            )
        }
    }
}

@Composable
fun WifiIcon(connected: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(16.dp)) {
        val stroke = 1.5.dp.toPx()
        val cx = size.width / 2f
        val bottomY = size.height * 0.85f
        val radii = listOf(size.width * 0.45f, size.width * 0.28f)
        for (r in radii) {
            drawArc(
                color = EInkColors.Black,
                startAngle = 225f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(cx - r, bottomY - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        drawCircle(
            color = EInkColors.Black,
            radius = 1.5.dp.toPx(),
            center = Offset(cx, bottomY)
        )
        if (!connected) {
            drawLine(
                color = EInkColors.Black,
                start = Offset(2.dp.toPx(), size.height - 2.dp.toPx()),
                end = Offset(size.width - 2.dp.toPx(), 2.dp.toPx()),
                strokeWidth = stroke
            )
        }
    }
}

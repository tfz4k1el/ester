package com.eink.launcher.ui.widgets

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.eink.launcher.domain.MoonCalculator
import com.eink.launcher.model.DeviceStatus
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkShapes
import com.eink.launcher.ui.theme.EInkTypography
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt

@Composable
fun CalendarWidget(modifier: Modifier = Modifier) {
    val today = remember { LocalDate.now() }
    val ym = remember(today) { YearMonth.from(today) }
    val daysInMonth = ym.lengthOfMonth()
    // Sunday = 0 .. Saturday = 6
    val firstDayCol = ym.atDay(1).dayOfWeek.value % 7
    val totalCells = firstDayCol + daysInMonth
    val weekRows = ceil(totalCells / 7.0).toInt().coerceAtLeast(4)
    val weekdays = listOf("S", "M", "T", "W", "T", "F", "S")

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        val compact = maxWidth < 170.dp || maxHeight < 150.dp
        val headerFont = if (compact) 11.sp else 13.sp
        val dayFont = if (compact) 10.sp else 12.sp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (wd in weekdays) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        EInkText(
                            text = wd,
                            style = EInkTypography.Body.copy(
                                fontSize = headerFont,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
            for (r in 0 until weekRows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (c in 0 until 7) {
                        val idx = r * 7 + c
                        val dayNum = idx - firstDayCol + 1
                        val valid = dayNum in 1..daysInMonth
                        val isToday = valid && dayNum == today.dayOfMonth
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (valid) {
                                Box(
                                    modifier = Modifier
                                        .size(if (compact) 18.dp else 22.dp)
                                        .background(
                                            if (isToday) EInkColors.Black else Color.Transparent,
                                            EInkShapes.SmallBoxCorner
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EInkText(
                                        text = dayNum.toString(),
                                        style = EInkTypography.Caption.copy(
                                            fontSize = dayFont,
                                            color = if (isToday) EInkColors.White else EInkColors.Black,
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClockWidget(
    deviceStatus: DeviceStatus,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        val minDim = min(maxWidth, maxHeight)
        val clockSize = when {
            minDim < 120.dp -> 28.sp
            minDim < 180.dp -> 42.sp
            else -> 54.sp
        }
        val dateSize = if (minDim < 140.dp) 12.sp else 16.sp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            EInkText(
                text = deviceStatus.clock24Text,
                style = EInkTypography.DisplayClock.copy(
                    fontSize = clockSize,
                    letterSpacing = (-1).sp
                ),
                maxLines = 1
            )
            Spacer(Modifier.height(6.dp))
            EInkText(
                text = deviceStatus.dateShortText,
                style = EInkTypography.Body.copy(
                    fontSize = dateSize,
                    color = EInkColors.Black
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun ProgressBookWidget(
    widget: WidgetItem,
    dataState: WidgetDataState,
    modifier: Modifier = Modifier
) {
    val payload = dataState.payload
    val title = payload?.title ?: widget.title.ifBlank { "Reading Progress" }
    val author = payload?.author ?: payload?.subtitle ?: ""
    val progress = (payload?.progress ?: 0f).coerceIn(0f, 1f)
    val status = payload?.status ?: "${(progress * 100).roundToInt()}%"
    val coverText = payload?.coverText ?: title
    val bitmap = remember(payload?.coverBase64) {
        payload?.coverBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
            runCatching {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        val showCover = maxWidth >= 190.dp && maxHeight >= 52.dp
        val isVertical = maxWidth < 190.dp && maxHeight >= 140.dp

        if (isVertical) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                EInkText(
                    text = title,
                    style = EInkTypography.CardTitle.copy(fontSize = 15.sp),
                    maxLines = 2
                )
                if (author.isNotBlank()) {
                    EInkText(
                        text = author,
                        style = EInkTypography.Caption.copy(fontSize = 12.sp),
                        maxLines = 1
                    )
                }
                Column {
                    EInkText(
                        text = status,
                        style = EInkTypography.Caption.copy(fontSize = 11.sp),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(6.dp))
                    EInkProgressBar(progress = progress)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showCover) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(0.72f)
                            .border(1.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                            .padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            EInkText(
                                text = coverText,
                                style = EInkTypography.Caption.copy(
                                    fontSize = if (this@BoxWithConstraints.maxHeight < 85.dp) 8.sp else 10.sp,
                                    lineHeight = if (this@BoxWithConstraints.maxHeight < 85.dp) 10.sp else 13.sp,
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 4
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        EInkText(
                            text = title,
                            style = EInkTypography.CardTitle.copy(
                                fontSize = if (this@BoxWithConstraints.maxHeight < 110.dp) 15.sp else 17.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            maxLines = 2
                        )
                        if (author.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            EInkText(
                                text = author,
                                style = EInkTypography.Body.copy(
                                    fontSize = 13.sp,
                                    color = EInkColors.DarkGray
                                ),
                                maxLines = 1
                            )
                        }
                    }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        EInkText(
                            text = status,
                            style = EInkTypography.Body.copy(fontSize = 13.sp),
                            maxLines = 1
                        )
                        Spacer(Modifier.height(5.dp))
                        EInkProgressBar(progress = progress)
                    }
                }
            }
        }
    }
}

@Composable
fun EInkProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val clamped = progress.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
    ) {
        val midY = size.height / 2f
        drawLine(
            color = EInkColors.MidGray,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
        if (clamped > 0f) {
            drawLine(
                color = EInkColors.Black,
                start = Offset(0f, midY),
                end = Offset(size.width * clamped, midY),
                strokeWidth = 2.5.dp.toPx()
            )
        }
    }
}

@Composable
fun MonthProgressWidget(
    dataState: WidgetDataState,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val ym = remember(today) { YearMonth.from(today) }
    val payload = dataState.payload

    val total = (payload?.total ?: ym.lengthOfMonth()).coerceIn(1, 60)
    val completed = (payload?.completed ?: today.dayOfMonth).coerceIn(0, total)
    val label = payload?.label ?: "Month ${today.monthValue}"
    val pct = ((completed.toFloat() / total.toFloat()) * 100f).roundToInt()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        val cols = when {
            total <= 14 -> 7
            total <= 31 -> 7
            else -> 10
        }
        val rows = ceil(total.toDouble() / cols).toInt().coerceAtLeast(1)
        val cellGap = 5.dp
        val availW = (this@BoxWithConstraints.maxWidth - cellGap * (cols - 1)).coerceAtLeast(24.dp)
        val availH = (this@BoxWithConstraints.maxHeight - 38.dp - cellGap * (rows - 1)).coerceAtLeast(24.dp)
        val boxSize = min(availW / cols, availH / rows).coerceIn(8.dp, 24.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EInkText(
                    text = label,
                    style = EInkTypography.CardTitle.copy(
                        fontSize = if (this@BoxWithConstraints.maxWidth < 160.dp) 13.sp else 16.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1
                )
                EInkText(
                    text = "$pct%",
                    style = EInkTypography.CardTitle.copy(
                        fontSize = if (this@BoxWithConstraints.maxWidth < 160.dp) 13.sp else 16.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(cellGap)) {
                    for (r in 0 until rows) {
                        Row(horizontalArrangement = Arrangement.spacedBy(cellGap)) {
                            for (c in 0 until cols) {
                                val idx = r * cols + c
                                if (idx < total) {
                                    val filled = idx < completed
                                    Box(
                                        modifier = Modifier
                                            .size(boxSize)
                                            .clip(EInkShapes.SmallBoxCorner)
                                            .background(if (filled) EInkColors.Black else EInkColors.White)
                                            .border(1.2.dp, EInkColors.Black, EInkShapes.SmallBoxCorner)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.size(boxSize))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoonPhaseWidget(
    dataState: WidgetDataState,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val computed = remember(today) { MoonCalculator.calculate(today) }
    val payload = dataState.payload

    val dateLabel = payload?.dateLabel ?: today.format(DateTimeFormatter.ofPattern("MM-dd", Locale.US))
    val phaseName = payload?.phaseName ?: computed.phaseName
    val cycleFraction = payload?.phaseFraction ?: computed.cycleFraction
    val moonrise = payload?.moonrise ?: computed.moonrise
    val moonset = payload?.moonset ?: computed.moonset

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        val compact = maxWidth < 170.dp || maxHeight < 140.dp
        val moonSize = if (compact) 46.dp else 68.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    EInkText(
                        text = dateLabel,
                        style = EInkTypography.Body.copy(fontSize = if (compact) 12.sp else 14.sp),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    EInkText(
                        text = phaseName,
                        style = EInkTypography.Body.copy(
                            fontSize = if (compact) 13.sp else 15.sp,
                            lineHeight = if (compact) 16.sp else 19.sp
                        ),
                        maxLines = 2
                    )
                }
                Spacer(Modifier.width(6.dp))
                MoonDiscCanvas(
                    cycleFraction = cycleFraction,
                    modifier = Modifier.size(moonSize)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    EInkText(
                        text = "Moonrise",
                        style = EInkTypography.Caption.copy(fontSize = if (compact) 10.sp else 12.sp),
                        maxLines = 1
                    )
                    EInkText(
                        text = moonrise,
                        style = EInkTypography.Body.copy(fontSize = if (compact) 13.sp else 16.sp),
                        maxLines = 1
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    EInkText(
                        text = "Moonset",
                        style = EInkTypography.Caption.copy(fontSize = if (compact) 10.sp else 12.sp),
                        maxLines = 1
                    )
                    EInkText(
                        text = moonset,
                        style = EInkTypography.Body.copy(fontSize = if (compact) 13.sp else 16.sp),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun MoonDiscCanvas(cycleFraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f - 2.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val f = cycleFraction.coerceIn(0f, 1f)

        // Start with dark disc (new moon) and draw lit region in crisp white
        drawCircle(
            color = EInkColors.Black,
            radius = radius,
            center = Offset(cx, cy)
        )

        // Compute horizontal terminator scale (-1..1) from lunar phase
        val k = cos(2.0 * Math.PI * f).toFloat() // 1 at new, -1 at full
        val waxing = f <= 0.5f

        val litPath = Path()
        val steps = 40
        // Right limb if waxing, left limb if waning
        for (i in 0..steps) {
            val angle = -Math.PI / 2.0 + Math.PI * i / steps
            val sinA = kotlin.math.sin(angle).toFloat()
            val cosA = cos(angle).toFloat()
            val x = cx + (if (waxing) 1f else -1f) * radius * cosA
            val y = cy + radius * sinA
            if (i == 0) litPath.moveTo(x, y) else litPath.lineTo(x, y)
        }
        // Terminator ellipse back from bottom to top
        for (i in steps downTo 0) {
            val angle = -Math.PI / 2.0 + Math.PI * i / steps
            val sinA = kotlin.math.sin(angle).toFloat()
            val cosA = cos(angle).toFloat()
            val termX = (if (waxing) 1f else -1f) * k * radius * cosA
            val x = cx + termX
            val y = cy + radius * sinA
            litPath.lineTo(x, y)
        }
        litPath.close()

        drawPath(path = litPath, color = EInkColors.White)
        drawCircle(
            color = EInkColors.Black,
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx())
        )
    }
}

@Composable
fun AppShortcutWidget(
    title: String,
    packageName: String,
    modifier: Modifier = Modifier
) {
    val badge = remember(title, packageName) {
        title.ifBlank { packageName }.trim().take(2).uppercase()
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .border(1.5.dp, EInkColors.Black, EInkShapes.SmallBoxCorner),
            contentAlignment = Alignment.Center
        ) {
            EInkText(
                text = badge,
                style = EInkTypography.CardTitle.copy(fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        Spacer(Modifier.height(6.dp))
        EInkText(
            text = title.ifBlank { packageName },
            style = EInkTypography.Caption.copy(color = EInkColors.Black, textAlign = TextAlign.Center),
            maxLines = 2
        )
    }
}

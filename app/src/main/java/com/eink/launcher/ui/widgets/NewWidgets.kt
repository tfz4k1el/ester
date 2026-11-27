package com.eink.launcher.ui.widgets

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.eink.launcher.data.BitmapHelper
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.PhotoConfig
import com.eink.launcher.model.QuickTileStatus
import com.eink.launcher.model.QuickTileType
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.StreakEntry
import com.eink.launcher.model.WeatherCondition
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherData
import com.eink.launcher.model.WeatherUnit
import com.eink.launcher.model.WidgetDataState
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun WeatherWidget(
    widget: WidgetItem,
    weatherData: WeatherData?,
    modifier: Modifier = Modifier
) {
    val cfg = widget.weatherConfig ?: WeatherConfig()
    val data = weatherData ?: WeatherData(
        locationName = cfg.locationName,
        conditionLabel = "Tap to refresh",
        updatedAtLabel = "",
        error = null
    )
    val hasValidReading = data.updatedAtLabel.isNotBlank() || (weatherData != null && data.error == null)
    val isF = cfg.unit == WeatherUnit.FAHRENHEIT
    fun fmtTemp(c: Double): String {
        val v = if (isF) (c * 9.0 / 5.0 + 32.0) else c
        return "${v.roundToInt()}${cfg.unit.symbol}"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        val compact = maxWidth < 160.dp || maxHeight < 130.dp
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    EInkText(
                        text = data.locationName.ifBlank { cfg.locationName },
                        style = EInkTypography.CardTitle.copy(
                            fontSize = if (compact) 13.sp else 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    EInkText(
                        text = data.error ?: data.conditionLabel,
                        style = EInkTypography.Caption.copy(fontSize = if (compact) 10.sp else 12.sp),
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(4.dp))
                WeatherConditionIcon(
                    condition = data.condition,
                    size = if (compact) 28.dp else 38.dp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                EInkText(
                    text = if (hasValidReading) fmtTemp(data.tempC) else "--${cfg.unit.symbol}",
                    style = EInkTypography.DisplayClock.copy(
                        fontSize = if (compact) 24.sp else 34.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                Column(horizontalAlignment = Alignment.End) {
                    EInkText(
                        text = if (hasValidReading) "H:${fmtTemp(data.highC)} L:${fmtTemp(data.lowC)}" else "H:-- L:--",
                        style = EInkTypography.Caption.copy(
                            color = EInkColors.Black,
                            fontSize = if (compact) 10.sp else 11.sp
                        ),
                        maxLines = 1
                    )
                    if (!compact) {
                        EInkText(
                            text = if (hasValidReading) "${data.humidityPercent}% · ${data.windKmh.roundToInt()} km/h" else "--% · -- km/h",
                            style = EInkTypography.Caption.copy(fontSize = 10.sp),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WeatherConditionIcon(
    condition: WeatherCondition,
    size: Dp = 34.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.6.dp.toPx()

        fun drawSun(cx: Float, cy: Float, r: Float) {
            drawCircle(
                color = EInkColors.Black,
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = stroke)
            )
            for (i in 0 until 8) {
                val angle = (Math.PI / 4.0) * i
                val r1 = r + 2.5.dp.toPx()
                val r2 = r + 5.dp.toPx()
                drawLine(
                    color = EInkColors.Black,
                    start = Offset(cx + (r1 * cos(angle)).toFloat(), cy + (r1 * sin(angle)).toFloat()),
                    end = Offset(cx + (r2 * cos(angle)).toFloat(), cy + (r2 * sin(angle)).toFloat()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        fun drawCloud(topY: Float, bottomY: Float, leftX: Float, rightX: Float) {
            val cloudPath = Path().apply {
                moveTo(leftX + (rightX - leftX) * 0.2f, bottomY)
                lineTo(rightX - (rightX - leftX) * 0.15f, bottomY)
                cubicTo(
                    rightX + 2.dp.toPx(), bottomY,
                    rightX + 2.dp.toPx(), topY + (bottomY - topY) * 0.35f,
                    rightX - (rightX - leftX) * 0.28f, topY + (bottomY - topY) * 0.35f
                )
                cubicTo(
                    rightX - (rightX - leftX) * 0.3f, topY,
                    leftX + (rightX - leftX) * 0.25f, topY,
                    leftX + (rightX - leftX) * 0.22f, topY + (bottomY - topY) * 0.4f
                )
                cubicTo(
                    leftX - 2.dp.toPx(), topY + (bottomY - topY) * 0.4f,
                    leftX - 2.dp.toPx(), bottomY,
                    leftX + (rightX - leftX) * 0.2f, bottomY
                )
                close()
            }
            drawPath(path = cloudPath, color = EInkColors.White)
            drawPath(path = cloudPath, color = EInkColors.Black, style = Stroke(width = stroke, join = StrokeJoin.Round))
        }

        when (condition) {
            WeatherCondition.CLEAR -> drawSun(w * 0.5f, h * 0.5f, w * 0.22f)
            WeatherCondition.PARTLY_CLOUDY -> {
                drawSun(w * 0.36f, h * 0.36f, w * 0.16f)
                drawCloud(h * 0.36f, h * 0.80f, w * 0.22f, w * 0.90f)
            }
            WeatherCondition.CLOUDY -> drawCloud(h * 0.26f, h * 0.76f, w * 0.14f, w * 0.86f)
            WeatherCondition.FOG -> {
                drawCloud(h * 0.18f, h * 0.56f, w * 0.16f, w * 0.84f)
                drawLine(EInkColors.Black, Offset(w * 0.18f, h * 0.72f), Offset(w * 0.82f, h * 0.72f), stroke, StrokeCap.Round)
                drawLine(EInkColors.Black, Offset(w * 0.26f, h * 0.86f), Offset(w * 0.74f, h * 0.86f), stroke, StrokeCap.Round)
            }
            WeatherCondition.RAIN -> {
                drawCloud(h * 0.15f, h * 0.58f, w * 0.14f, w * 0.86f)
                for (xFrac in listOf(0.32f, 0.52f, 0.72f)) {
                    drawLine(
                        EInkColors.Black,
                        Offset(w * xFrac, h * 0.68f),
                        Offset(w * (xFrac - 0.08f), h * 0.88f),
                        stroke,
                        StrokeCap.Round
                    )
                }
            }
            WeatherCondition.STORM -> {
                drawCloud(h * 0.14f, h * 0.55f, w * 0.14f, w * 0.86f)
                val bolt = Path().apply {
                    moveTo(w * 0.54f, h * 0.58f)
                    lineTo(w * 0.42f, h * 0.74f)
                    lineTo(w * 0.54f, h * 0.74f)
                    lineTo(w * 0.45f, h * 0.92f)
                }
                drawPath(bolt, EInkColors.Black, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            WeatherCondition.SNOW -> {
                drawCloud(h * 0.15f, h * 0.58f, w * 0.14f, w * 0.86f)
                for (xFrac in listOf(0.32f, 0.52f, 0.72f)) {
                    drawCircle(EInkColors.Black, radius = 1.6.dp.toPx(), center = Offset(w * xFrac, h * 0.76f))
                }
            }
        }
    }
}

@Composable
fun PhotoWidget(
    widget: WidgetItem,
    isPreview: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cfg = widget.photoConfig ?: PhotoConfig()
    val cardShape = LocalEInkShapes.current.cardCorner
    val path = cfg.imagePaths.getOrNull(
        if (cfg.imagePaths.isEmpty()) 0 else Math.floorMod(cfg.currentIndex, cfg.imagePaths.size)
    ).orEmpty()

    val bitmap = remember(path) {
        BitmapHelper.decodeSampledBitmap(path, maxWidthPx = 1024, maxHeightPx = 1024)
    }
    val grayscaleFilter = remember(cfg.grayscale) {
        if (cfg.grayscale) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = widget.title.ifBlank { "Photo" },
            modifier = modifier
                .fillMaxSize()
                .clip(cardShape),
            contentScale = if (cfg.fillCrop) ContentScale.Crop else ContentScale.Fit,
            colorFilter = grayscaleFilter
        )
    } else {
        // Crisp minimalist landscape photo frame (used as preview & empty state)
        Box(
            modifier = modifier
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(10.dp)
            ) {
                Canvas(modifier = Modifier.size(44.dp)) {
                    val stroke = 1.5.dp.toPx()
                    drawRect(
                        color = EInkColors.Black,
                        topLeft = Offset(2.dp.toPx(), 4.dp.toPx()),
                        size = Size(size.width - 4.dp.toPx(), size.height - 8.dp.toPx()),
                        style = Stroke(width = stroke)
                    )
                    drawCircle(
                        color = EInkColors.Black,
                        radius = 3.5.dp.toPx(),
                        center = Offset(size.width * 0.30f, size.height * 0.35f),
                        style = Stroke(width = stroke)
                    )
                    val mountain = Path().apply {
                        moveTo(4.dp.toPx(), size.height - 6.dp.toPx())
                        lineTo(size.width * 0.42f, size.height * 0.48f)
                        lineTo(size.width * 0.62f, size.height * 0.66f)
                        lineTo(size.width * 0.78f, size.height * 0.44f)
                        lineTo(size.width - 4.dp.toPx(), size.height - 6.dp.toPx())
                    }
                    drawPath(mountain, EInkColors.Black, style = Stroke(width = stroke, join = StrokeJoin.Round))
                }
                if (!isPreview) {
                    Spacer(Modifier.height(6.dp))
                    EInkText(
                        text = "Tap to pick photo",
                        style = EInkTypography.Caption.copy(color = EInkColors.Black),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun HabitTrackerWidget(
    widget: WidgetItem,
    today: LocalDate = LocalDate.now(),
    onSetTodayStatus: ((HabitStatus) -> Unit)? = null,
    isPreview: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cfg = widget.habitConfig ?: HabitConfig()
    val totalDays = cfg.targetDays.coerceIn(7, 35)
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    val previewStatuses = remember {
        listOf(
            HabitStatus.DONE, HabitStatus.DONE, HabitStatus.SKIPPED, HabitStatus.DONE,
            HabitStatus.DONE, HabitStatus.MISSED, HabitStatus.DONE, HabitStatus.DONE,
            HabitStatus.DONE, HabitStatus.DONE, HabitStatus.DONE, HabitStatus.SKIPPED,
            HabitStatus.DONE, HabitStatus.NONE
        )
    }

    val streak = if (isPreview) 5 else cfg.calculateStreak(today)
    val todayStatus = if (isPreview) HabitStatus.NONE else cfg.statusFor(today)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        val cols = 7
        val rows = ceil(totalDays.toDouble() / cols).toInt().coerceAtLeast(1)
        val cellGap = 3.dp
        val reservedH = 32.dp
        val availW = (maxWidth - cellGap * (cols - 1)).coerceAtLeast(24.dp)
        val availH = (maxHeight - reservedH - cellGap * (rows - 1)).coerceAtLeast(24.dp)
        val boxSize = min(availW / cols, availH / rows).coerceIn(8.dp, 22.dp)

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
                    text = cfg.habitName.ifBlank { "Habit" },
                    style = EInkTypography.CardTitle.copy(
                        fontSize = if (this@BoxWithConstraints.maxWidth < 160.dp) 13.sp else 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(4.dp))
                EInkText(
                    text = "${streak}d",
                    style = EInkTypography.Caption.copy(
                        color = EInkColors.Black,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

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
                                if (idx < totalDays) {
                                    val daysAgo = (totalDays - 1 - idx).toLong()
                                    val date = today.minusDays(daysAgo)
                                    val st = if (isPreview) {
                                        previewStatuses[idx % previewStatuses.size]
                                    } else {
                                        cfg.statusFor(date)
                                    }
                                    val isToday = idx == totalDays - 1
                                    HabitHeatmapCell(
                                        status = st,
                                        isToday = isToday,
                                        size = boxSize,
                                        shape = smallShape
                                    )
                                } else {
                                    Spacer(Modifier.size(boxSize))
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
fun HabitHeatmapCell(
    status: HabitStatus,
    isToday: Boolean,
    size: Dp,
    shape: androidx.compose.foundation.shape.RoundedCornerShape
) {
    val borderWidth = if (isToday) 1.8.dp else 1.dp
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(if (status == HabitStatus.DONE) EInkColors.Black else Color.Transparent)
            .border(borderWidth, EInkColors.Black, shape)
    )
}

@Composable
fun QuickTileWidget(
    widget: WidgetItem,
    status: QuickTileStatus,
    showLabel: Boolean = true,
    modifier: Modifier = Modifier
) {
    val tileType = widget.quickTileConfig?.tileType ?: QuickTileType.WIFI
    val label = widget.title.ifBlank { tileType.defaultLabel }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        val labelSpace = if (showLabel) 20.dp else 0.dp
        val iconSize = min(maxWidth - 10.dp, maxHeight - labelSpace - 6.dp).coerceIn(22.dp, 54.dp)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            QuickTileIcon(
                type = tileType,
                color = EInkColors.Black,
                size = iconSize
            )
            if (showLabel) {
                Spacer(Modifier.height(3.dp))
                EInkText(
                    text = if (status.stateText.isNotBlank() && this@BoxWithConstraints.maxHeight >= 86.dp) "$label · ${status.stateText}" else label,
                    style = EInkTypography.Caption.copy(
                        color = EInkColors.Black,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun QuickTileIcon(type: QuickTileType, color: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.6.dp.toPx()
        when (type) {
            QuickTileType.WIFI -> {
                val cx = w / 2f
                val by = h * 0.82f
                for (r in listOf(w * 0.44f, w * 0.27f)) {
                    drawArc(
                        color = color,
                        startAngle = 225f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(cx - r, by - r),
                        size = Size(r * 2, r * 2),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                drawCircle(color, radius = 1.5.dp.toPx(), center = Offset(cx, by))
            }
            QuickTileType.BLUETOOTH -> {
                val path = Path().apply {
                    moveTo(w * 0.34f, h * 0.32f)
                    lineTo(w * 0.68f, h * 0.68f)
                    lineTo(w * 0.5f, h * 0.86f)
                    lineTo(w * 0.5f, h * 0.14f)
                    lineTo(w * 0.68f, h * 0.32f)
                    lineTo(w * 0.34f, h * 0.68f)
                }
                drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            QuickTileType.BRIGHTNESS -> {
                val cx = w / 2f
                val cy = h / 2f
                val r = w * 0.2f
                drawCircle(color, radius = r, center = Offset(cx, cy), style = Stroke(width = stroke))
                for (i in 0 until 8) {
                    val a = (Math.PI / 4.0) * i
                    drawLine(
                        color,
                        Offset(cx + (w * 0.30f * cos(a)).toFloat(), cy + (h * 0.30f * sin(a)).toFloat()),
                        Offset(cx + (w * 0.44f * cos(a)).toFloat(), cy + (h * 0.44f * sin(a)).toFloat()),
                        stroke,
                        StrokeCap.Round
                    )
                }
            }
            QuickTileType.AIRPLANE_MODE -> {
                drawLine(color, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.86f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.16f, h * 0.48f), Offset(w * 0.84f, h * 0.48f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.34f, h * 0.82f), Offset(w * 0.66f, h * 0.82f), stroke, StrokeCap.Round)
            }
            QuickTileType.DO_NOT_DISTURB -> {
                drawCircle(color, radius = w * 0.36f, center = Offset(w / 2f, h / 2f), style = Stroke(width = stroke))
                drawLine(color, Offset(w * 0.32f, h / 2f), Offset(w * 0.68f, h / 2f), stroke, StrokeCap.Round)
            }
            QuickTileType.VOLUME -> {
                val speaker = Path().apply {
                    moveTo(w * 0.18f, h * 0.38f)
                    lineTo(w * 0.36f, h * 0.38f)
                    lineTo(w * 0.56f, h * 0.20f)
                    lineTo(w * 0.56f, h * 0.80f)
                    lineTo(w * 0.36f, h * 0.62f)
                    lineTo(w * 0.18f, h * 0.62f)
                    close()
                }
                drawPath(speaker, color, style = Stroke(width = stroke, join = StrokeJoin.Round))
                drawArc(
                    color, startAngle = -45f, sweepAngle = 90f, useCenter = false,
                    topLeft = Offset(w * 0.52f, h * 0.28f), size = Size(w * 0.3f, h * 0.44f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            QuickTileType.AUTO_ROTATE -> {
                drawArc(
                    color, startAngle = 30f, sweepAngle = 270f, useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.18f), size = Size(w * 0.64f, h * 0.64f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawRect(color, topLeft = Offset(w * 0.38f, h * 0.34f), size = Size(w * 0.24f, h * 0.32f), style = Stroke(width = stroke * 0.85f))
            }
            QuickTileType.BATTERY_SAVER -> {
                drawRoundRect(
                    color,
                    topLeft = Offset(w * 0.16f, h * 0.28f),
                    size = Size(w * 0.60f, h * 0.44f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = Stroke(width = stroke)
                )
                drawRect(color, topLeft = Offset(w * 0.78f, h * 0.40f), size = Size(w * 0.08f, h * 0.20f))
                drawLine(color, Offset(w * 0.46f, h * 0.38f), Offset(w * 0.46f, h * 0.62f), stroke)
                drawLine(color, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.58f, h * 0.50f), stroke)
            }
            QuickTileType.SETTINGS -> {
                drawCircle(color, radius = w * 0.20f, center = Offset(w / 2f, h / 2f), style = Stroke(width = stroke))
                drawCircle(color, radius = w * 0.36f, center = Offset(w / 2f, h / 2f), style = Stroke(width = stroke * 0.9f))
            }
        }
    }
}

@Composable
fun ReadingStreakWidget(
    widget: WidgetItem,
    dataState: WidgetDataState,
    today: LocalDate = LocalDate.now(),
    isPreview: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cfg = widget.readingStreakConfig ?: ReadingStreakConfig()
    val payload = dataState.payload
    val hasExternalSource = widget.dataSourceType in setOf(
        DataSourceType.LOCAL_FILE,
        DataSourceType.HTTP_URL,
        DataSourceType.BROADCAST_PUSH
    )
    val useLinked = hasExternalSource && payload != null
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    val streak: Int
    val todayAmt: Int
    val dailyGoal: Int
    val unit: String
    val bookLabel: String

    if (isPreview) {
        streak = 7
        todayAmt = 20
        dailyGoal = 30
        unit = "min"
        bookLabel = "Dune · 64%"
    } else if (useLinked) {
        streak = (payload?.streak ?: 0).coerceAtLeast(0)
        todayAmt = (payload?.todayAmount ?: payload?.completed ?: 0).coerceAtLeast(0)
        dailyGoal = (payload?.dailyGoal ?: payload?.total ?: cfg.dailyGoal).coerceAtLeast(1)
        unit = payload?.goalUnit ?: cfg.goalUnit
        bookLabel = payload?.title.orEmpty()
    } else {
        streak = cfg.calculateStreak(today)
        todayAmt = cfg.todayAmount(today)
        dailyGoal = cfg.dailyGoal.coerceAtLeast(1)
        unit = cfg.goalUnit
        bookLabel = cfg.currentBookTitle
    }

    val progress = (todayAmt.toFloat() / dailyGoal.toFloat()).coerceIn(0f, 1f)
    val weeklyValues = remember(cfg.dailyLogs, useLinked, payload?.weeklyMinutes, isPreview, today) {
        when {
            isPreview -> listOf(20, 45, 30, 50, 40, 25, 35)
            useLinked && !payload?.weeklyMinutes.isNullOrEmpty() ->
                payload!!.weeklyMinutes.takeLast(7).map { it.coerceAtLeast(0) }
            else -> (6 downTo 0).map { i -> cfg.dailyLogs[today.minusDays(i.toLong()).toString()] ?: 0 }
        }
    }
    val weeklyTotal = weeklyValues.sum()
    val maxBar = (weeklyValues.maxOrNull() ?: dailyGoal).coerceAtLeast(dailyGoal).toFloat()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        val compact = maxWidth < 180.dp || maxHeight < 100.dp
        val wideChart = maxWidth >= 240.dp
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EInkText(
                        text = if (hasExternalSource && dataState.error != null) {
                            "Data error: ${dataState.error}"
                        } else if (bookLabel.isNotBlank()) {
                            bookLabel
                        } else {
                            "Reading"
                        },
                        style = EInkTypography.CardTitle.copy(
                            fontSize = if (compact) 13.sp else 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    EInkText(
                        text = "${streak}d streak",
                        style = EInkTypography.Caption.copy(color = EInkColors.Black, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EInkText(
                        text = "$todayAmt",
                        style = EInkTypography.DisplayClock.copy(
                            fontSize = if (compact) 22.sp else 26.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    EInkText(
                        text = "/ $dailyGoal $unit · 7d: $weeklyTotal $unit",
                        style = EInkTypography.Caption.copy(fontSize = 11.sp),
                        modifier = Modifier.padding(bottom = 3.dp),
                        maxLines = 1
                    )
                }

                EInkProgressBar(progress = progress)
            }

            if (wideChart) {
                Row(
                    modifier = Modifier
                        .width(126.dp)
                        .fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    weeklyValues.forEachIndexed { idx, amt ->
                        val ratio = (amt / maxBar).coerceIn(0.08f, 1f)
                        val dayChar = today.minusDays((weeklyValues.size - 1 - idx).toLong()).dayOfWeek.name.take(1)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxSize(fraction = 1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .fillMaxHeight(ratio)
                                            .background(
                                                if (amt > 0) EInkColors.Black else EInkColors.White,
                                                smallShape
                                            )
                                            .border(1.dp, EInkColors.Black, smallShape)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            EInkText(
                                text = dayChar,
                                style = EInkTypography.Caption.copy(fontSize = 9.sp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StreakWidget(
    widget: WidgetItem,
    dataState: WidgetDataState,
    isPreview: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cfg = widget.streakConfig ?: StreakConfig()
    val payload = dataState.payload
    val hasExternalSource = widget.dataSourceType in setOf(
        DataSourceType.LOCAL_FILE,
        DataSourceType.HTTP_URL,
        DataSourceType.BROADCAST_PUSH
    )
    val items = remember(cfg.items, hasExternalSource, payload?.streakItems, isPreview) {
        when {
            isPreview -> listOf(
                StreakEntry(
                    id = "p1",
                    title = "WORKOUT",
                    currentDays = 90,
                    targetDays = 120,
                    startDate = "Jan 1, 2026",
                    endDate = "May 1, 2026"
                ),
                StreakEntry(
                    id = "p2",
                    title = "SLEEP EARLY",
                    currentDays = 30,
                    targetDays = 60,
                    startDate = "Jan 1, 2026",
                    endDate = "Feb 1, 2026"
                )
            )
            hasExternalSource && !payload?.streakItems.isNullOrEmpty() -> {
                payload!!.streakItems.mapIndexed { idx, s ->
                    StreakEntry(
                        id = "ext_$idx",
                        title = s.title,
                        currentDays = s.currentDays,
                        targetDays = s.targetDays,
                        startDate = s.startDate,
                        endDate = s.endDate
                    )
                }
            }
            else -> cfg.items
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        val compact = maxHeight < 150.dp
        val maxItemsToShow = when {
            maxHeight < 130.dp -> 1
            maxHeight < 250.dp -> 2
            else -> 3
        }
        val ringSize = when {
            maxHeight < 130.dp -> 50.dp
            maxItemsToShow >= 2 && maxHeight < 220.dp -> 52.dp
            else -> 64.dp
        }
        val visibleItems = items.take(maxItemsToShow)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
        ) {
            if (!compact || visibleItems.size <= 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Canvas(modifier = Modifier.size(12.dp)) {
                        val w = size.width
                        val h = size.height
                        val flame = Path().apply {
                            moveTo(w * 0.52f, h * 0.08f)
                            lineTo(w * 0.84f, h * 0.54f)
                            lineTo(w * 0.50f, h * 0.92f)
                            lineTo(w * 0.16f, h * 0.54f)
                            close()
                        }
                        drawPath(flame, color = EInkColors.Black, style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round))
                    }
                    EInkText(
                        text = if (hasExternalSource && dataState.error != null) {
                            "Data error: ${dataState.error}"
                        } else {
                            "streaks"
                        },
                        style = EInkTypography.CardTitle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
            }

            if (visibleItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    EInkText("Tap to add streak", style = EInkTypography.Caption)
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    visibleItems.forEach { entry ->
                        val target = entry.targetDays.coerceAtLeast(1)
                        val progress = (entry.currentDays.toFloat() / target.toFloat()).coerceIn(0f, 1f)
                        val pct = (progress * 100f).roundToInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(ringSize),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val strokeW = 5.dp.toPx()
                                    val inset = strokeW / 2f
                                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                                    drawArc(
                                        color = EInkColors.LightGray,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = strokeW)
                                    )
                                    if (progress > 0f) {
                                        drawArc(
                                            color = EInkColors.Black,
                                            startAngle = -90f,
                                            sweepAngle = 360f * progress,
                                            useCenter = false,
                                            topLeft = Offset(inset, inset),
                                            size = arcSize,
                                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                        )
                                    }
                                }
                                EInkText(
                                    text = "$pct%",
                                    style = EInkTypography.Body.copy(
                                        fontSize = if (ringSize < 56.dp) 12.sp else 14.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                EInkText(
                                    text = entry.title.ifBlank { "STREAK" }.uppercase(),
                                    style = EInkTypography.Body.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    maxLines = 1
                                )
                                EInkText(
                                    text = "${entry.currentDays} / $target days",
                                    style = EInkTypography.Caption.copy(
                                        fontSize = 11.sp,
                                        color = EInkColors.Black
                                    ),
                                    maxLines = 1
                                )
                                if (entry.startDate.isNotBlank() || entry.endDate.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .background(EInkColors.Black, CircleShape)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(1.2.dp)
                                                    .height(10.dp)
                                                    .background(EInkColors.Black)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .background(EInkColors.Black, CircleShape)
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            EInkText(
                                                text = entry.startDate,
                                                style = EInkTypography.Caption.copy(fontSize = 9.sp, color = EInkColors.MidGray),
                                                maxLines = 1
                                            )
                                            EInkText(
                                                text = entry.endDate,
                                                style = EInkTypography.Caption.copy(fontSize = 9.sp, color = EInkColors.MidGray),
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
    }
}

@Composable
fun CurrentlyReadingWidget(
    widget: WidgetItem,
    dataState: WidgetDataState,
    isPreview: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cfg = widget.currentlyReadingConfig ?: CurrentlyReadingConfig()
    val payload = dataState.payload
    val hasExternalSource = widget.dataSourceType in setOf(
        DataSourceType.LOCAL_FILE,
        DataSourceType.HTTP_URL,
        DataSourceType.BROADCAST_PUSH
    )
    val useLinked = hasExternalSource && payload != null

    val title: String
    val author: String
    val timeLeft: String
    val progress: Float
    val coverPath: String

    if (isPreview) {
        title = "In a Grove"
        author = "Ryunosuke Akutagawa"
        timeLeft = "15 min. to read"
        progress = 0.20f
        coverPath = ""
    } else if (useLinked) {
        title = payload?.title?.takeIf { it.isNotBlank() } ?: cfg.bookTitle
        author = payload?.author?.takeIf { it.isNotBlank() } ?: cfg.author
        timeLeft = payload?.timeLeft?.takeIf { it.isNotBlank() } ?: cfg.timeLeftLabel
        val rawProg = payload?.progress ?: (cfg.progressPercent / 100f)
        progress = if (rawProg > 1f) (rawProg / 100f).coerceIn(0f, 1f) else rawProg.coerceIn(0f, 1f)
        coverPath = payload?.coverPath?.takeIf { it.isNotBlank() } ?: cfg.coverImagePath
    } else {
        title = cfg.bookTitle.ifBlank { "Untitled Book" }
        author = cfg.author
        timeLeft = cfg.timeLeftLabel
        progress = (cfg.progressPercent / 100f).coerceIn(0f, 1f)
        coverPath = cfg.coverImagePath
    }

    val pct = (progress * 100f).roundToInt().coerceIn(0, 100)
    val coverBitmap = remember(coverPath) {
        BitmapHelper.decodeSampledBitmap(coverPath, maxWidthPx = 420, maxHeightPx = 620)
    }
    val grayscaleFilter = remember(cfg.grayscaleCover) {
        if (cfg.grayscaleCover) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        val compact = maxHeight < 105.dp
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(0.68f)
                    .clip(smallShape)
                    .background(EInkColors.LightGray)
                    .border(1.dp, EInkColors.Black, smallShape),
                contentAlignment = Alignment.Center
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        colorFilter = grayscaleFilter
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                        val w = size.width
                        val h = size.height
                        drawLine(
                            color = EInkColors.Black,
                            start = Offset(w * 0.16f, h * 0.10f),
                            end = Offset(w * 0.16f, h * 0.90f),
                            strokeWidth = 1.4.dp.toPx()
                        )
                        drawLine(
                            color = EInkColors.Black,
                            start = Offset(w * 0.28f, h * 0.34f),
                            end = Offset(w * 0.84f, h * 0.34f),
                            strokeWidth = 1.6.dp.toPx()
                        )
                        drawLine(
                            color = EInkColors.Black,
                            start = Offset(w * 0.28f, h * 0.46f),
                            end = Offset(w * 0.72f, h * 0.46f),
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Bottom
            ) {
                EInkText(
                    text = if (hasExternalSource && dataState.error != null) "Data error: ${dataState.error}" else title,
                    style = EInkTypography.CardTitle.copy(
                        fontSize = if (compact) 14.sp else 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 2
                )
                if (author.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    EInkText(
                        text = author,
                        style = EInkTypography.Caption.copy(
                            fontSize = if (compact) 11.sp else 12.sp,
                            color = EInkColors.MidGray
                        ),
                        maxLines = 1
                    )
                }
                if (timeLeft.isNotBlank()) {
                    Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
                    EInkText(
                        text = timeLeft,
                        style = EInkTypography.Caption.copy(
                            fontSize = 11.sp,
                            color = EInkColors.MidGray
                        ),
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(if (compact) 4.dp else 6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkProgressBar(
                        progress = progress,
                        modifier = Modifier.weight(1f)
                    )
                    EInkText(
                        text = "$pct %",
                        style = EInkTypography.Caption.copy(
                            fontSize = 12.sp,
                            color = EInkColors.MidGray,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

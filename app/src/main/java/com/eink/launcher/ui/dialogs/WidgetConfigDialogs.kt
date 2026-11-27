package com.eink.launcher.ui.dialogs

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.data.BitmapHelper
import com.eink.launcher.data.DeviceImageEntry
import com.eink.launcher.data.GeoCityResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.CurrentlyReadingConfig
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.PhotoConfig
import com.eink.launcher.model.QuickTileConfig
import com.eink.launcher.model.QuickTileType
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.StreakConfig
import com.eink.launcher.model.StreakEntry
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherUnit
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkStepper
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import com.eink.launcher.ui.theme.LocalEInkThemeConfig
import com.eink.launcher.ui.widgets.HabitHeatmapCell
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.util.UUID

@Composable
fun EInkTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    modifier: Modifier = Modifier
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val themeCfg = LocalEInkThemeConfig.current
    val inputFontSize = if (EInkTypography.Body.fontSize != TextUnit.Unspecified) {
        EInkTypography.Body.fontSize * themeCfg.textScale
    } else {
        EInkTypography.Body.fontSize
    }
    val inputStyle = EInkTypography.Body.copy(
        fontSize = inputFontSize,
        fontFamily = themeCfg.fontFamily ?: EInkTypography.Body.fontFamily
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(EInkColors.White, smallShape)
            .border(1.dp, EInkColors.Black, smallShape)
            .padding(10.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = inputStyle,
            cursorBrush = SolidColor(EInkColors.Black),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) {
                        EInkText(
                            text = placeholder,
                            style = EInkTypography.Body.copy(color = EInkColors.MidGray)
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

@Composable
fun DataFileLinkDialog(
    widget: WidgetItem,
    availableStorageFiles: List<File>,
    pickedFileUri: String? = null,
    onConsumePickedFile: () -> Unit = {},
    onBrowseStorageFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    var title by remember(widget.id) { mutableStateOf(widget.title) }
    var sourceType by remember(widget.id) { mutableStateOf(widget.dataSourceType) }
    var location by remember(widget.id) { mutableStateOf(widget.dataSourceLocation) }
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    LaunchedEffect(pickedFileUri) {
        if (!pickedFileUri.isNullOrBlank()) {
            sourceType = DataSourceType.LOCAL_FILE
            location = pickedFileUri
            onConsumePickedFile()
        }
    }

    EInkDialogFrame(
        title = "Link Data File",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Widget Name", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                EInkTextInput(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = "Widget Title",
                    singleLine = true
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EInkText("Data Source", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChoiceChip(
                        label = "File",
                        selected = sourceType == DataSourceType.LOCAL_FILE,
                        onClick = { sourceType = DataSourceType.LOCAL_FILE },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceChip(
                        label = "Built-in",
                        selected = sourceType == DataSourceType.NONE || sourceType == DataSourceType.INLINE_JSON,
                        onClick = {
                            sourceType = if (widget.type == WidgetType.JSON_CARD && widget.inlineJson.isNotBlank()) {
                                DataSourceType.INLINE_JSON
                            } else {
                                DataSourceType.NONE
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceChip(
                        label = "Web",
                        selected = sourceType == DataSourceType.HTTP_URL,
                        onClick = { sourceType = DataSourceType.HTTP_URL },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceChip(
                        label = "Push",
                        selected = sourceType == DataSourceType.BROADCAST_PUSH,
                        onClick = { sourceType = DataSourceType.BROADCAST_PUSH },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (sourceType == DataSourceType.LOCAL_FILE) {
                EInkText(
                    text = "Use Browse Storage to pick a JSON file (recommended on Android 11+), or select from Documents/ester/.",
                    style = EInkTypography.Caption
                )
                EInkButton(
                    label = "Browse Storage...",
                    onClick = onBrowseStorageFile,
                    modifier = Modifier.fillMaxWidth()
                )
                if (availableStorageFiles.isNotEmpty()) {
                    EInkText(
                        text = "Files in Documents/ester/",
                        style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold)
                    )
                    availableStorageFiles.forEach { file ->
                        ChoiceChip(
                            label = file.name,
                            selected = location == file.absolutePath || location == file.name,
                            onClick = { location = file.absolutePath },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EInkText("Linked File Path", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium))
                    EInkTextInput(
                        value = location,
                        onValueChange = { location = it },
                        placeholder = "Pick a file from storage",
                        singleLine = true
                    )
                }
            } else if (sourceType == DataSourceType.HTTP_URL) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EInkText("Web Address", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Medium))
                    EInkTextInput(
                        value = location,
                        onValueChange = { location = it },
                        placeholder = "https://example.com/widget-data.json",
                        singleLine = true
                    )
                }
            } else if (sourceType == DataSourceType.BROADCAST_PUSH) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EInkColors.Black, smallShape)
                        .padding(10.dp)
                ) {
                    EInkText(
                        text = "Send broadcast com.eink.launcher.ACTION_UPDATE_WIDGET with widget_id=\"${widget.id}\" and json=\"{...}\".",
                        style = EInkTypography.Caption
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EInkColors.Black, smallShape)
                        .padding(10.dp)
                ) {
                    EInkText(
                        text = "Using built-in data.",
                        style = EInkTypography.Caption
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(label = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        onSave(
                            widget.copy(
                                title = title.trim(),
                                dataSourceType = sourceType,
                                dataSourceLocation = location.trim()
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
fun WeatherSettingsDialog(
    widget: WidgetItem,
    onSearchCity: suspend (String) -> List<GeoCityResult>,
    onLinkDataFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    val initial = widget.weatherConfig ?: WeatherConfig()
    var query by remember(widget.id) { mutableStateOf(initial.locationName) }
    var selectedCity by remember(widget.id) { mutableStateOf(initial) }
    var unit by remember(widget.id) { mutableStateOf(initial.unit) }
    var results by remember { mutableStateOf<List<GeoCityResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    EInkDialogFrame(
        title = "Weather Settings",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkText("City / Location", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    EInkTextInput(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "Enter city name...",
                        singleLine = true
                    )
                }
                EInkButton(
                    label = if (searching) "..." else "Find",
                    onClick = {
                        if (!searching && query.isNotBlank()) {
                            searching = true
                            scope.launch {
                                try {
                                    results = onSearchCity(query)
                                    hasSearched = true
                                } finally {
                                    searching = false
                                }
                            }
                        }
                    }
                )
            }

            if (results.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    results.forEach { city ->
                        val label = if (city.country.isNotBlank()) "${city.name}, ${city.country}" else city.name
                        ChoiceChip(
                            label = label,
                            selected = selectedCity.locationName == city.name &&
                                selectedCity.latitude == city.latitude,
                            onClick = {
                                selectedCity = selectedCity.copy(
                                    locationName = city.name,
                                    latitude = city.latitude,
                                    longitude = city.longitude
                                )
                                query = city.name
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else if (hasSearched && !searching) {
                EInkText(
                    text = "No cities found. Check Wi-Fi connection or spelling.",
                    style = EInkTypography.Caption
                )
            }

            EInkText(
                text = "Selected: ${selectedCity.locationName}",
                style = EInkTypography.Caption
            )

            EInkText("Temperature Unit", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChoiceChip(
                    label = "Celsius (°C)",
                    selected = unit == WeatherUnit.CELSIUS,
                    onClick = { unit = WeatherUnit.CELSIUS },
                    modifier = Modifier.weight(1f)
                )
                ChoiceChip(
                    label = "Fahrenheit (°F)",
                    selected = unit == WeatherUnit.FAHRENHEIT,
                    onClick = { unit = WeatherUnit.FAHRENHEIT },
                    modifier = Modifier.weight(1f)
                )
            }

            EInkButton(
                label = "Link External File (Optional)",
                onClick = onLinkDataFile,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(label = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        onSave(
                            widget.copy(
                                title = selectedCity.locationName,
                                weatherConfig = selectedCity.copy(unit = unit)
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
fun PhotoSettingsDialog(
    widget: WidgetItem,
    pickedPhotoPath: String? = null,
    onConsumePickedPhoto: () -> Unit = {},
    onAddPhotoFromPicker: () -> Unit,
    onCleanupRemovedPhotos: (Collection<String>) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    val initial = widget.photoConfig ?: PhotoConfig()
    val initialPaths = remember(widget.id) { initial.imagePaths }
    var paths by remember(widget.id) { mutableStateOf(initial.imagePaths) }
    var addedTempPaths by remember(widget.id) { mutableStateOf<List<String>>(emptyList()) }
    var fillCrop by remember(widget.id) { mutableStateOf(initial.fillCrop) }
    var grayscale by remember(widget.id) { mutableStateOf(initial.grayscale) }
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    LaunchedEffect(pickedPhotoPath) {
        if (!pickedPhotoPath.isNullOrBlank()) {
            paths = paths + pickedPhotoPath
            addedTempPaths = addedTempPaths + pickedPhotoPath
            onConsumePickedPhoto()
        }
    }

    val cancelAndCleanup = {
        onCleanupRemovedPhotos(addedTempPaths)
        onDismiss()
    }

    EInkDialogFrame(
        title = "Photo Widget",
        onDismiss = cancelAndCleanup
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkButton(
                label = "+ Add Custom Image",
                filled = true,
                onClick = onAddPhotoFromPicker,
                modifier = Modifier.fillMaxWidth()
            )

            if (paths.isEmpty()) {
                EInkText(
                    text = "No images added yet. Tap above to pick an image.",
                    style = EInkTypography.Caption
                )
            } else {
                EInkText(
                    text = "Photos (${paths.size}) — tap widget on desktop to cycle",
                    style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold)
                )
                paths.forEachIndexed { idx, p ->
                    val thumb = remember(p) {
                        BitmapHelper.decodeSampledBitmap(p, maxWidthPx = 120, maxHeightPx = 120)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EInkColors.Black, smallShape)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(smallShape)
                                    .border(1.dp, EInkColors.Black, smallShape),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        EInkText(
                            text = File(p).name,
                            style = EInkTypography.Caption,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        EInkButton(
                            label = "Remove",
                            onClick = { paths = paths.filterIndexed { i, _ -> i != idx } }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChoiceChip(
                    label = "Fill Size (Crop)",
                    selected = fillCrop,
                    onClick = { fillCrop = true },
                    modifier = Modifier.weight(1f)
                )
                ChoiceChip(
                    label = "Fit Inside",
                    selected = !fillCrop,
                    onClick = { fillCrop = false },
                    modifier = Modifier.weight(1f)
                )
            }

            ToggleRow(
                label = "E-Ink Grayscale",
                checked = grayscale,
                onToggle = { grayscale = !grayscale }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(label = "Cancel", onClick = cancelAndCleanup, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        val removed = (initialPaths + addedTempPaths).filter { it !in paths }
                        onCleanupRemovedPhotos(removed)
                        onSave(
                            widget.copy(
                                photoConfig = initial.copy(
                                    imagePaths = paths,
                                    currentIndex = 0,
                                    fillCrop = fillCrop,
                                    grayscale = grayscale
                                )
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
fun HabitSettingsDialog(
    widget: WidgetItem,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    val initial = widget.habitConfig ?: HabitConfig()
    var name by remember(widget.id) { mutableStateOf(initial.habitName) }
    var targetDays by remember(widget.id) { mutableIntStateOf(initial.targetDays) }

    EInkDialogFrame(
        title = "Habit Tracker Settings",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Habit Name", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                EInkTextInput(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "e.g. Daily Reading",
                    singleLine = true
                )
            }

            EInkText("Heatmap Days", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(14, 21, 28, 35).forEach { days ->
                    ChoiceChip(
                        label = "$days d",
                        selected = targetDays == days,
                        onClick = { targetDays = days },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(label = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        val cleanName = name.trim().ifBlank { "Daily Habit" }
                        onSave(
                            widget.copy(
                                title = cleanName,
                                habitConfig = initial.copy(
                                    habitName = cleanName,
                                    targetDays = targetDays
                                )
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
fun HabitCheckInDialog(
    widget: WidgetItem,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpdateHabit: (HabitConfig) -> Unit
) {
    val cfg = widget.habitConfig ?: HabitConfig()
    val today = remember { LocalDate.now() }
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val todayStatus = cfg.statusFor(today)
    val streak = cfg.calculateStreak(today)

    EInkDialogFrame(
        title = cfg.habitName.ifBlank { "Habit" },
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkText(
                text = "Current Streak: $streak ${if (streak == 1) "day" else "days"} · Today: ${todayStatus.name.lowercase().replaceFirstChar { it.uppercase() }}",
                style = EInkTypography.Body
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EInkButton(
                    label = "Done",
                    filled = todayStatus == HabitStatus.DONE,
                    onClick = { onUpdateHabit(cfg.withStatus(today, HabitStatus.DONE)) },
                    modifier = Modifier.weight(1f)
                )
                EInkButton(
                    label = "Skip",
                    filled = todayStatus == HabitStatus.SKIPPED,
                    onClick = { onUpdateHabit(cfg.withStatus(today, HabitStatus.SKIPPED)) },
                    modifier = Modifier.weight(1f)
                )
                EInkButton(
                    label = "Missed",
                    filled = todayStatus == HabitStatus.MISSED,
                    onClick = { onUpdateHabit(cfg.withStatus(today, HabitStatus.MISSED)) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (todayStatus != HabitStatus.NONE) {
                EInkButton(
                    label = "Clear Today",
                    onClick = { onUpdateHabit(cfg.withStatus(today, HabitStatus.NONE)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            EInkDivider()
            EInkText(
                text = "Tap any day in heatmap to cycle (Done / Skip / Missed / Clear):",
                style = EInkTypography.Caption
            )

            val days = cfg.targetDays.coerceIn(7, 35)
            val cols = 7
            val rows = (days + cols - 1) / cols
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (r in 0 until rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in 0 until cols) {
                            val idx = r * cols + c
                            if (idx < days) {
                                val date = today.minusDays((days - 1 - idx).toLong())
                                val st = cfg.statusFor(date)
                                val interaction = remember(date) { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier.clickable(
                                        interactionSource = interaction,
                                        indication = null
                                    ) {
                                        val next = when (st) {
                                            HabitStatus.NONE -> HabitStatus.DONE
                                            HabitStatus.DONE -> HabitStatus.SKIPPED
                                            HabitStatus.SKIPPED -> HabitStatus.MISSED
                                            HabitStatus.MISSED -> HabitStatus.NONE
                                        }
                                        onUpdateHabit(cfg.withStatus(date, next))
                                    }
                                ) {
                                    HabitHeatmapCell(
                                        status = st,
                                        isToday = idx == days - 1,
                                        size = 24.dp,
                                        shape = smallShape
                                    )
                                }
                            } else {
                                Spacer(Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }

            EInkButton(
                label = "Edit Habit Name & Days",
                onClick = {
                    onDismiss()
                    onOpenSettings()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun QuickTileSettingsDialog(
    widget: WidgetItem,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    val initial = widget.quickTileConfig ?: QuickTileConfig()
    var selectedType by remember(widget.id) { mutableStateOf(initial.tileType) }
    var customLabel by remember(widget.id) { mutableStateOf(widget.title.ifBlank { initial.tileType.defaultLabel }) }

    EInkDialogFrame(
        title = "Quick Tile Settings",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkText("Map Quick Setting Tile", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
            QuickTileType.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pair.forEach { t ->
                        ChoiceChip(
                            label = t.defaultLabel,
                            selected = selectedType == t,
                            onClick = {
                                selectedType = t
                                if (customLabel.isBlank() || QuickTileType.entries.any { it.defaultLabel == customLabel }) {
                                    customLabel = t.defaultLabel
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Tile Label", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                EInkTextInput(
                    value = customLabel,
                    onValueChange = { customLabel = it },
                    placeholder = selectedType.defaultLabel,
                    singleLine = true
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(label = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        onSave(
                            widget.copy(
                                title = customLabel.trim().ifBlank { selectedType.defaultLabel },
                                quickTileConfig = QuickTileConfig(tileType = selectedType)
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
fun ReadingStreakSettingsDialog(
    widget: WidgetItem,
    installedApps: List<AppEntry>,
    onLinkDataFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    val initial = widget.readingStreakConfig ?: ReadingStreakConfig()
    var readerPkg by remember(widget.id, initial.readerPackage) { mutableStateOf(initial.readerPackage) }
    var readerLabel by remember(widget.id, initial.readerLabel) { mutableStateOf(initial.readerLabel) }
    var goalStr by remember(widget.id, initial.dailyGoal) { mutableStateOf(initial.dailyGoal.toString()) }
    var unit by remember(widget.id, initial.goalUnit) { mutableStateOf(initial.goalUnit) }
    var bookTitle by remember(widget.id, initial.currentBookTitle) { mutableStateOf(initial.currentBookTitle) }
    var showReaderPicker by remember { mutableStateOf(false) }

    EInkDialogFrame(
        title = "Reading Streaks Settings",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Default Reader App", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                EInkButton(
                    label = if (readerLabel.isNotBlank()) "Reader: $readerLabel" else "Select Default Reader App",
                    onClick = { showReaderPicker = !showReaderPicker },
                    modifier = Modifier.fillMaxWidth()
                )
                if (showReaderPicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        installedApps.forEach { app ->
                            ChoiceChip(
                                label = app.label,
                                selected = readerPkg == app.packageName,
                                onClick = {
                                    readerPkg = app.packageName
                                    readerLabel = app.label
                                    showReaderPicker = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Current Book (Optional)", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                EInkTextInput(
                    value = bookTitle,
                    onValueChange = { bookTitle = it },
                    placeholder = "Current reading book...",
                    singleLine = true
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EInkText("Daily Goal", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                    EInkTextInput(
                        value = goalStr,
                        onValueChange = { goalStr = it.filter { ch -> ch.isDigit() }.take(5) },
                        placeholder = "30",
                        singleLine = true
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChoiceChip(
                        label = "min",
                        selected = unit == "min",
                        onClick = { unit = "min" },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceChip(
                        label = "pages",
                        selected = unit == "pages",
                        onClick = { unit = "pages" },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            EInkButton(
                label = "Pull Progress from Storage File",
                onClick = onLinkDataFile,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(label = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        val goal = (goalStr.toIntOrNull() ?: 30).coerceAtLeast(1)
                        onSave(
                            widget.copy(
                                readingStreakConfig = initial.copy(
                                    readerPackage = readerPkg,
                                    readerLabel = readerLabel,
                                    dailyGoal = goal,
                                    goalUnit = unit,
                                    currentBookTitle = bookTitle.trim()
                                )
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
fun ReadingStreakActionDialog(
    widget: WidgetItem,
    onDismiss: () -> Unit,
    onAddProgress: (Int) -> Unit,
    onLaunchReader: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val cfg = widget.readingStreakConfig ?: ReadingStreakConfig()
    val today = remember { LocalDate.now() }
    val todayAmt = cfg.todayAmount(today)
    val streak = cfg.calculateStreak(today)

    EInkDialogFrame(
        title = "Reading Streaks",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkText(
                text = "Streak: $streak ${if (streak == 1) "day" else "days"} · Today: $todayAmt / ${cfg.dailyGoal} ${cfg.goalUnit}",
                style = EInkTypography.Body
            )

            EInkText("Log Today's Reading", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EInkButton(label = "+10 ${cfg.goalUnit}", onClick = { onAddProgress(10) }, modifier = Modifier.weight(1f))
                EInkButton(label = "+15 ${cfg.goalUnit}", onClick = { onAddProgress(15) }, modifier = Modifier.weight(1f))
                EInkButton(label = "+30 ${cfg.goalUnit}", filled = true, onClick = { onAddProgress(30) }, modifier = Modifier.weight(1f))
            }

            if (todayAmt > 0) {
                EInkButton(
                    label = "Undo (-10 ${cfg.goalUnit})",
                    onClick = { onAddProgress(-10) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (cfg.readerPackage.isNotBlank()) {
                EInkButton(
                    label = "Open ${cfg.readerLabel.ifBlank { "Reader" }}",
                    filled = true,
                    onClick = {
                        onDismiss()
                        onLaunchReader(cfg.readerPackage)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            EInkButton(
                label = "Goal, Book & Reader Settings",
                onClick = {
                    onDismiss()
                    onOpenSettings()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun ImageGalleryPickerDialog(
    images: List<DeviceImageEntry>,
    onSelectImage: (DeviceImageEntry) -> Unit,
    onBrowseSystemFiles: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    val rows = remember(images) { images.chunked(3) }

    EInkDialogFrame(
        title = "Pick Image",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EInkButton(
                label = "Browse System Files...",
                onClick = onBrowseSystemFiles,
                modifier = Modifier.fillMaxWidth()
            )

            if (images.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .border(1.dp, EInkColors.Black, smallShape),
                    contentAlignment = Alignment.Center
                ) {
                    EInkText(
                        text = "No gallery images found. Tap Browse System Files above.",
                        style = EInkTypography.Caption,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(rows, key = { row -> row.joinToString("|") { it.uri.toString() } }) { rowImages ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (img in rowImages) {
                                val thumbState = remember(img.uri) { mutableStateOf<ImageBitmap?>(null) }
                                LaunchedEffect(img.uri) {
                                    thumbState.value = withContext(Dispatchers.IO) {
                                        BitmapHelper.decodeUriThumbnail(context, img.uri, 240)
                                            ?: BitmapHelper.decodeSampledBitmap(img.filePath, 240, 240)
                                    }
                                }
                                val interaction = remember(img.uri) { MutableInteractionSource() }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(smallShape)
                                        .border(1.2.dp, EInkColors.Black, smallShape)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null
                                        ) { onSelectImage(img) }
                                        .padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .background(EInkColors.LightGray),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val bmp = thumbState.value
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = img.displayName,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            EInkText("...", style = EInkTypography.Caption)
                                        }
                                    }
                                    EInkText(
                                        text = img.displayName,
                                        style = EInkTypography.Caption.copy(fontSize = 10.sp),
                                        maxLines = 1
                                    )
                                }
                            }
                            repeat(3 - rowImages.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            EInkButton(
                label = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun StreakActionDialog(
    widget: WidgetItem,
    onDismiss: () -> Unit,
    onAdjustDays: (entryId: String, delta: Int) -> Unit,
    onOpenSettings: () -> Unit
) {
    val cfg = widget.streakConfig ?: StreakConfig()
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    EInkDialogFrame(
        title = "Streaks",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (cfg.items.isEmpty()) {
                EInkText("No streaks configured yet.", style = EInkTypography.Caption)
            } else {
                cfg.items.forEach { entry ->
                    val target = entry.targetDays.coerceAtLeast(1)
                    val pct = ((entry.currentDays.toFloat() / target) * 100f).toInt().coerceIn(0, 100)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EInkColors.Black, smallShape)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EInkText(
                                text = entry.title.uppercase(),
                                style = EInkTypography.Body.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(1f)
                            )
                            EInkText(
                                text = "${entry.currentDays} / $target d ($pct%)",
                                style = EInkTypography.Caption.copy(color = EInkColors.Black)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EInkButton(
                                label = "-1 day",
                                enabled = entry.currentDays > 0,
                                onClick = { onAdjustDays(entry.id, -1) },
                                modifier = Modifier.weight(1f)
                            )
                            EInkButton(
                                label = "+1 day",
                                filled = true,
                                enabled = entry.currentDays < target,
                                onClick = { onAdjustDays(entry.id, 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            EInkButton(
                label = "Edit Streaks & Dates",
                onClick = {
                    onDismiss()
                    onOpenSettings()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun StreakSettingsDialog(
    widget: WidgetItem,
    onLinkDataFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    val initial = widget.streakConfig ?: StreakConfig()
    var items by remember(widget.id) { mutableStateOf(initial.items) }
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    EInkDialogFrame(
        title = "Streaks Settings",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items.forEachIndexed { index, entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, EInkColors.Black, smallShape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EInkText(
                            text = "Streak #${index + 1}",
                            style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold)
                        )
                        EInkButton(
                            label = "Remove",
                            onClick = {
                                items = items.filterIndexed { i, _ -> i != index }
                            }
                        )
                    }
                    EInkTextInput(
                        value = entry.title,
                        onValueChange = { txt ->
                            items = items.mapIndexed { i, cur -> if (i == index) cur.copy(title = txt) else cur }
                        },
                        placeholder = "Streak title (e.g. Workout)",
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            EInkText("Current Days", style = EInkTypography.Caption)
                            EInkTextInput(
                                value = entry.currentDays.toString(),
                                onValueChange = { txt ->
                                    val digits = txt.filter { it.isDigit() }
                                    val n = digits.toIntOrNull() ?: 0
                                    items = items.mapIndexed { i, cur ->
                                        if (i == index) cur.copy(currentDays = n.coerceAtLeast(0)) else cur
                                    }
                                },
                                placeholder = "0",
                                singleLine = true
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            EInkText("Goal Days", style = EInkTypography.Caption)
                            EInkTextInput(
                                value = entry.targetDays.toString(),
                                onValueChange = { txt ->
                                    val digits = txt.filter { it.isDigit() }
                                    val n = digits.toIntOrNull() ?: 1
                                    items = items.mapIndexed { i, cur ->
                                        if (i == index) cur.copy(targetDays = n.coerceAtLeast(1)) else cur
                                    }
                                },
                                placeholder = "30",
                                singleLine = true
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            EInkText("Start Date", style = EInkTypography.Caption)
                            EInkTextInput(
                                value = entry.startDate,
                                onValueChange = { txt ->
                                    items = items.mapIndexed { i, cur -> if (i == index) cur.copy(startDate = txt) else cur }
                                },
                                placeholder = "Jan 1, 2026",
                                singleLine = true
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            EInkText("End Date", style = EInkTypography.Caption)
                            EInkTextInput(
                                value = entry.endDate,
                                onValueChange = { txt ->
                                    items = items.mapIndexed { i, cur -> if (i == index) cur.copy(endDate = txt) else cur }
                                },
                                placeholder = "May 1, 2026",
                                singleLine = true
                            )
                        }
                    }
                }
            }

            if (items.size < 4) {
                EInkButton(
                    label = "+ Add Streak",
                    onClick = {
                        val today = LocalDate.now()
                        items = items + StreakEntry(
                            id = "s_${UUID.randomUUID().toString().take(6)}",
                            title = "New Habit",
                            currentDays = 0,
                            targetDays = 30,
                            startDate = today.toString(),
                            endDate = today.plusDays(30).toString()
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            EInkButton(
                label = "Link External JSON (Syncthing / HTTP / Push)",
                onClick = onLinkDataFile,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(label = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        val cleaned = items.map {
                            val target = it.targetDays.coerceAtLeast(1)
                            it.copy(
                                title = it.title.trim().ifBlank { "Streak" },
                                targetDays = target,
                                currentDays = it.currentDays.coerceIn(0, target)
                            )
                        }
                        onSave(widget.copy(streakConfig = StreakConfig(items = cleaned)))
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun CurrentlyReadingSettingsDialog(
    widget: WidgetItem,
    pickedCoverPath: String?,
    onConsumePickedCover: () -> Unit,
    onPickCoverFromGallery: () -> Unit,
    onCleanupRemovedCovers: (Collection<String>) -> Unit,
    onLinkDataFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    val initial = widget.currentlyReadingConfig ?: CurrentlyReadingConfig()
    var bookTitle by remember(widget.id) { mutableStateOf(initial.bookTitle) }
    var author by remember(widget.id) { mutableStateOf(initial.author) }
    var timeLeftLabel by remember(widget.id) { mutableStateOf(initial.timeLeftLabel) }
    var progressPercent by remember(widget.id) { mutableIntStateOf(initial.progressPercent.coerceIn(0, 100)) }
    var coverPath by remember(widget.id) { mutableStateOf(initial.coverImagePath) }
    var addedTempCovers by remember(widget.id) { mutableStateOf<List<String>>(emptyList()) }
    var grayscaleCover by remember(widget.id) { mutableStateOf(initial.grayscaleCover) }

    LaunchedEffect(pickedCoverPath) {
        if (!pickedCoverPath.isNullOrBlank()) {
            coverPath = pickedCoverPath
            addedTempCovers = addedTempCovers + pickedCoverPath
            onConsumePickedCover()
        }
    }

    val cancelAndCleanup = {
        onCleanupRemovedCovers(addedTempCovers)
        onDismiss()
    }

    EInkDialogFrame(
        title = "Currently Reading",
        onDismiss = cancelAndCleanup
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Book Title", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                EInkTextInput(
                    value = bookTitle,
                    onValueChange = { bookTitle = it },
                    placeholder = "In a Grove",
                    singleLine = true
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Author", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                EInkTextInput(
                    value = author,
                    onValueChange = { author = it },
                    placeholder = "Ryunosuke Akutagawa",
                    singleLine = true
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EInkText("Time Left / Status Line", style = EInkTypography.Caption.copy(fontWeight = FontWeight.Bold))
                EInkTextInput(
                    value = timeLeftLabel,
                    onValueChange = { timeLeftLabel = it },
                    placeholder = "15 min. to read",
                    singleLine = true
                )
            }

            EInkStepper(
                label = "Progress",
                value = progressPercent,
                minValue = 0,
                maxValue = 100,
                step = 5,
                onValueChange = { progressPercent = it },
                suffix = "%"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(
                    label = if (coverPath.isNotBlank()) "Change Cover" else "Pick Book Cover",
                    filled = true,
                    onClick = onPickCoverFromGallery,
                    modifier = Modifier.weight(1f)
                )
                if (coverPath.isNotBlank()) {
                    EInkButton(
                        label = "Clear",
                        onClick = { coverPath = "" }
                    )
                }
            }

            if (coverPath.isNotBlank()) {
                ChoiceChip(
                    label = if (grayscaleCover) "E-Ink Grayscale Cover: ON" else "E-Ink Grayscale Cover: OFF",
                    selected = grayscaleCover,
                    onClick = { grayscaleCover = !grayscaleCover },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            EInkButton(
                label = "Link External JSON (Syncthing / HTTP / Push)",
                onClick = onLinkDataFile,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EInkButton(label = "Cancel", onClick = cancelAndCleanup, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
                        val unusedTemp = addedTempCovers.filter { it != coverPath }
                        val oldToDelete = if (initial.coverImagePath.isNotBlank() && initial.coverImagePath != coverPath) {
                            listOf(initial.coverImagePath) + unusedTemp
                        } else {
                            unusedTemp
                        }
                        if (oldToDelete.isNotEmpty()) {
                            onCleanupRemovedCovers(oldToDelete)
                        }
                        val cleanTitle = bookTitle.trim().ifBlank { "Untitled Book" }
                        onSave(
                            widget.copy(
                                title = cleanTitle,
                                currentlyReadingConfig = CurrentlyReadingConfig(
                                    bookTitle = cleanTitle,
                                    author = author.trim(),
                                    timeLeftLabel = timeLeftLabel.trim(),
                                    progressPercent = progressPercent.coerceIn(0, 100),
                                    coverImagePath = coverPath,
                                    grayscaleCover = grayscaleCover
                                )
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eink.launcher.data.GeoCityResult
import com.eink.launcher.model.AppEntry
import com.eink.launcher.model.DataSourceType
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.PhotoConfig
import com.eink.launcher.model.QuickTileConfig
import com.eink.launcher.model.QuickTileType
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.WeatherConfig
import com.eink.launcher.model.WeatherUnit
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.ui.components.EInkButton
import com.eink.launcher.ui.components.EInkDialogFrame
import com.eink.launcher.ui.components.EInkDivider
import com.eink.launcher.ui.components.EInkText
import com.eink.launcher.ui.theme.EInkColors
import com.eink.launcher.ui.theme.EInkTypography
import com.eink.launcher.ui.theme.LocalEInkShapes
import com.eink.launcher.ui.widgets.HabitHeatmapCell
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

@Composable
fun EInkTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    modifier: Modifier = Modifier
) {
    val smallShape = LocalEInkShapes.current.smallBoxCorner
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(EInkColors.White, smallShape)
            .border(1.dp, EInkColors.Black, smallShape)
            .padding(10.dp)
    ) {
        if (value.isEmpty()) {
            EInkText(
                text = placeholder,
                style = EInkTypography.Body.copy(color = EInkColors.MidGray)
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = EInkTypography.Body,
            cursorBrush = SolidColor(EInkColors.Black),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun DataFileLinkDialog(
    widget: WidgetItem,
    availableStorageFiles: List<File>,
    onBrowseStorageFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    var title by remember(widget.id, widget.title) { mutableStateOf(widget.title) }
    var sourceType by remember(widget.id, widget.dataSourceType) { mutableStateOf(widget.dataSourceType) }
    var location by remember(widget.id, widget.dataSourceLocation) { mutableStateOf(widget.dataSourceLocation) }
    val smallShape = LocalEInkShapes.current.smallBoxCorner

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
                        label = "Storage File",
                        selected = sourceType == DataSourceType.LOCAL_FILE,
                        onClick = { sourceType = DataSourceType.LOCAL_FILE },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceChip(
                        label = "Built-in",
                        selected = sourceType == DataSourceType.NONE || sourceType == DataSourceType.INLINE_JSON,
                        onClick = {
                            sourceType = if (widget.inlineJson.isNotBlank()) DataSourceType.INLINE_JSON else DataSourceType.NONE
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceChip(
                        label = "Web Link",
                        selected = sourceType == DataSourceType.HTTP_URL,
                        onClick = { sourceType = DataSourceType.HTTP_URL },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (sourceType == DataSourceType.LOCAL_FILE) {
                EInkText(
                    text = "Pick a data file from device storage or place files in Documents/ester/.",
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
                        placeholder = "https://example.com/widget-data",
                        singleLine = true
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
                        if (!searching) {
                            searching = true
                            scope.launch {
                                results = onSearchCity(query)
                                searching = false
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
    onAddPhotoFromPicker: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (WidgetItem) -> Unit
) {
    val initial = widget.photoConfig ?: PhotoConfig()
    var paths by remember(widget.id, initial.imagePaths) { mutableStateOf(initial.imagePaths) }
    var fillCrop by remember(widget.id, initial.fillCrop) { mutableStateOf(initial.fillCrop) }
    var grayscale by remember(widget.id, initial.grayscale) { mutableStateOf(initial.grayscale) }
    val smallShape = LocalEInkShapes.current.smallBoxCorner

    EInkDialogFrame(
        title = "Photo Widget",
        onDismiss = onDismiss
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, EInkColors.Black, smallShape)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                EInkButton(label = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                EInkButton(
                    label = "Save",
                    filled = true,
                    onClick = {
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
                        onValueChange = { goalStr = it.filter { ch -> ch.isDigit() } },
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

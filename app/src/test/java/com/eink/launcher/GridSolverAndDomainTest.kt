package com.eink.launcher

import com.eink.launcher.data.JsonWidgetEngine
import com.eink.launcher.data.WeatherRepository
import com.eink.launcher.data.WidgetJsonTemplates
import com.eink.launcher.domain.GridSolver
import com.eink.launcher.domain.MoonCalculator
import com.eink.launcher.domain.PlacementResult
import com.eink.launcher.model.HabitConfig
import com.eink.launcher.model.HabitStatus
import com.eink.launcher.model.PersistedLauncherData
import com.eink.launcher.model.ReadingStreakConfig
import com.eink.launcher.model.WeatherCondition
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GridSolverAndDomainTest {

    private fun widget(
        id: String,
        col: Int,
        row: Int,
        colSpan: Int,
        rowSpan: Int,
        page: Int = 0
    ) = WidgetItem(
        id = id,
        page = page,
        col = col,
        row = row,
        colSpan = colSpan,
        rowSpan = rowSpan,
        type = WidgetType.JSON_CARD,
        title = id
    )

    @Test
    fun `validatePlacement rejects overlapping widgets and accepts free slots`() {
        val existing = listOf(
            widget("a", col = 0, row = 0, colSpan = 2, rowSpan = 2),
            widget("b", col = 2, row = 0, colSpan = 2, rowSpan = 2)
        )
        val invalid = widget("c", col = 1, row = 1, colSpan = 2, rowSpan = 1)
        val resBad = GridSolver.validatePlacement(invalid, existing, gridCols = 4, gridRows = 5)
        assertTrue(resBad is PlacementResult.Invalid)

        val valid = widget("c", col = 0, row = 2, colSpan = 4, rowSpan = 1)
        val resGood = GridSolver.validatePlacement(valid, existing, gridCols = 4, gridRows = 5)
        assertTrue(resGood is PlacementResult.Valid)
    }

    @Test
    fun `tryFitOrShift shifts inward when increasing span near edge`() {
        val existing = listOf(widget("target", col = 3, row = 0, colSpan = 1, rowSpan = 1))
        val expanded = widget("target", col = 3, row = 0, colSpan = 2, rowSpan = 2)
        val res = GridSolver.tryFitOrShift(expanded, existing, gridCols = 4, gridRows = 5)
        assertTrue(res is PlacementResult.Valid)
        val valid = (res as PlacementResult.Valid).item
        assertEquals(2, valid.col)
        assertEquals(0, valid.row)
        assertEquals(2, valid.colSpan)
        assertEquals(2, valid.rowSpan)
    }

    @Test
    fun `findFreeSlotAcrossPages spills to second page when first is full`() {
        val page0Full = listOf(widget("full", col = 0, row = 0, colSpan = 4, rowSpan = 5, page = 0))
        val slot = GridSolver.findFreeSlotAcrossPages(
            colSpan = 2,
            rowSpan = 2,
            preferredPage = 0,
            pageCount = 2,
            allWidgets = page0Full,
            gridCols = 4,
            gridRows = 5
        )
        assertEquals(Triple(1, 0, 0), slot)
    }

    @Test
    fun `normalizeAllWidgets clamps oversized widgets when grid shrinks`() {
        val widgets = listOf(
            widget("wide", col = 0, row = 0, colSpan = 4, rowSpan = 2, page = 0),
            widget("other", col = 0, row = 2, colSpan = 4, rowSpan = 3, page = 0)
        )
        val normalized = GridSolver.normalizeAllWidgets(widgets, gridCols = 2, gridRows = 3, pageCount = 2)
        assertEquals(2, normalized.size)
        assertTrue(normalized.all { it.colSpan <= 2 && it.rowSpan <= 3 })
    }

    @Test
    fun `moon calculator returns valid phase and times`() {
        val info = MoonCalculator.calculate(LocalDate.of(2026, 11, 27))
        assertTrue(info.phaseName.isNotBlank())
        assertTrue(info.cycleFraction in 0f..1f)
        assertTrue(info.illumination in 0f..1f)
        assertTrue(info.moonrise.matches(Regex("\\d{2}:\\d{2}")))
        assertTrue(info.moonset.matches(Regex("\\d{2}:\\d{2}")))
    }

    @Test
    fun `json engine parses structured templates and flat fallback objects`() {
        val engine = JsonWidgetEngine(null)
        val reading = engine.parseRawJson(WidgetJsonTemplates.READING_ANALYTICS_SAMPLE)
        assertNull(reading.error)
        assertEquals("Reading", reading.payload?.title)
        assertEquals(35, reading.payload?.todayAmount)

        val sys = engine.parseRawJson(WidgetJsonTemplates.SYSTEM_JSON_SAMPLE)
        assertNull(sys.error)
        assertEquals(5, sys.payload?.blocks?.size)

        val flat = engine.parseRawJson("""{"cpu":"18%","mem":"1.2 GB","status":"ok"}""")
        assertNull(flat.error)
        assertNotNull(flat.payload)
        assertTrue(flat.payload!!.blocks.isNotEmpty())

        val bad = engine.parseRawJson("{not valid json")
        assertNotNull(bad.error)
    }

    @Test
    fun `habit tracker done skip missed logic computes streak accurately`() {
        val today = LocalDate.of(2026, 11, 27)
        val habit = HabitConfig(habitName = "Read")
            .withStatus(today, HabitStatus.DONE)
            .withStatus(today.minusDays(1), HabitStatus.SKIPPED)
            .withStatus(today.minusDays(2), HabitStatus.DONE)
            .withStatus(today.minusDays(3), HabitStatus.DONE)
            .withStatus(today.minusDays(4), HabitStatus.MISSED)

        assertEquals(3, habit.calculateStreak(today))
        assertEquals(3, habit.doneCountInWindow(today))

        val broken = habit.withStatus(today, HabitStatus.MISSED)
        assertEquals(0, broken.calculateStreak(today))
    }

    @Test
    fun `reading streak config logs progress and calculates streak`() {
        val today = LocalDate.of(2026, 11, 27)
        val streakCfg = ReadingStreakConfig(dailyGoal = 30)
            .withAddedReading(15, today.minusDays(2))
            .withAddedReading(30, today.minusDays(1))
            .withAddedReading(20, today)

        assertEquals(20, streakCfg.todayAmount(today))
        assertEquals(3, streakCfg.calculateStreak(today))
    }

    @Test
    fun `weather repository maps WMO weather codes`() {
        assertEquals(WeatherCondition.CLEAR, WeatherRepository.mapWmoCode(0).first)
        assertEquals(WeatherCondition.RAIN, WeatherRepository.mapWmoCode(61).first)
        assertEquals(WeatherCondition.STORM, WeatherRepository.mapWmoCode(95).first)
    }

    @Test
    fun `legacy schemaVersion 1 layout deserializes cleanly with new defaults`() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "grid": { "columns": 4, "rows": 5, "pageCount": 2 },
              "widgets": [
                { "id": "w1", "type": "CALENDAR", "col": 0, "row": 0, "colSpan": 2, "rowSpan": 2 }
              ]
            }
        """.trimIndent()
        val parser = Json { ignoreUnknownKeys = true }
        val loaded = parser.decodeFromString<PersistedLauncherData>(legacyJson)
        assertEquals(1, loaded.widgets.size)
        assertEquals(1.0f, loaded.themeSettings.textScale)
        assertEquals(3, loaded.themeSettings.cornerRadiusDp)
    }

    @Test
    fun `json engine parses numeric block values leniently`() {
        val engine = JsonWidgetEngine(null)
        val res = engine.parseRawJson(
            """
            {
              "title": "Metrics",
              "blocks": [
                { "type": "metric", "label": "Count", "value": 42, "detail": "ok" },
                { "type": "progress", "label": "Goal", "progress": 0.5, "caption": "50%" }
              ]
            }
            """.trimIndent()
        )
        assertNull(res.error)
        assertEquals("42", res.payload?.blocks?.firstOrNull()?.value)
    }
}

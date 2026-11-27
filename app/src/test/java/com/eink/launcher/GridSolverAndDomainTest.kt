package com.eink.launcher

import com.eink.launcher.data.JsonWidgetEngine
import com.eink.launcher.data.WidgetJsonTemplates
import com.eink.launcher.domain.GridSolver
import com.eink.launcher.domain.MoonCalculator
import com.eink.launcher.domain.PlacementResult
import com.eink.launcher.model.WidgetItem
import com.eink.launcher.model.WidgetType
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
        // Book template
        val book = engine.parseRawJson(WidgetJsonTemplates.BOOK_PROGRESS_SAMPLE)
        assertNull(book.error)
        assertEquals("The Psychology of Money", book.payload?.title)
        assertEquals(0.05f, book.payload?.progress)

        // System blocks template
        val sys = engine.parseRawJson(WidgetJsonTemplates.SYSTEM_JSON_SAMPLE)
        assertNull(sys.error)
        assertEquals(5, sys.payload?.blocks?.size)

        // Arbitrary flat JSON fallback
        val flat = engine.parseRawJson("""{"cpu":"18%","mem":"1.2 GB","status":"ok"}""")
        assertNull(flat.error)
        assertNotNull(flat.payload)
        assertTrue(flat.payload!!.blocks.isNotEmpty())

        // Invalid JSON
        val bad = engine.parseRawJson("{not valid json")
        assertNotNull(bad.error)
    }
}

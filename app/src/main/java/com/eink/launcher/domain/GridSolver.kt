package com.eink.launcher.domain

import com.eink.launcher.model.WidgetItem

sealed class PlacementResult {
    data class Valid(val item: WidgetItem) : PlacementResult()
    data class Invalid(val reason: String, val collidingIds: List<String> = emptyList()) : PlacementResult()
}

object GridSolver {

    fun fitsWithinGrid(
        col: Int,
        row: Int,
        colSpan: Int,
        rowSpan: Int,
        gridCols: Int,
        gridRows: Int
    ): Boolean {
        if (col < 0 || row < 0 || colSpan < 1 || rowSpan < 1) return false
        return col + colSpan <= gridCols && row + rowSpan <= gridRows
    }

    fun overlaps(a: WidgetItem, b: WidgetItem): Boolean {
        if (a.id == b.id || a.page != b.page) return false
        val horizontalOverlap = a.col < b.col + b.colSpan && a.col + a.colSpan > b.col
        val verticalOverlap = a.row < b.row + b.rowSpan && a.row + a.rowSpan > b.row
        return horizontalOverlap && verticalOverlap
    }

    fun validatePlacement(
        candidate: WidgetItem,
        allWidgets: List<WidgetItem>,
        gridCols: Int,
        gridRows: Int
    ): PlacementResult {
        if (candidate.colSpan < 1 || candidate.rowSpan < 1) {
            return PlacementResult.Invalid("Span must be at least 1x1")
        }
        if (candidate.colSpan > gridCols || candidate.rowSpan > gridRows) {
            return PlacementResult.Invalid("Exceeds grid size (${gridCols}x${gridRows})")
        }
        if (!fitsWithinGrid(candidate.col, candidate.row, candidate.colSpan, candidate.rowSpan, gridCols, gridRows)) {
            return PlacementResult.Invalid("Out of bounds for (${candidate.col},${candidate.row}) + ${candidate.colSpan}x${candidate.rowSpan}")
        }
        val collisions = allWidgets.filter { overlaps(candidate, it) }
        if (collisions.isNotEmpty()) {
            val names = collisions.joinToString(", ") { it.title.ifBlank { it.type.displayName } }
            return PlacementResult.Invalid("Overlaps: $names", collisions.map { it.id })
        }
        return PlacementResult.Valid(candidate)
    }

    /**
     * Validates placing [candidate] at its exact position, or if it only overflows the right/bottom
     * edge after a span increase, shifts col/row inward if that shifted slot is collision-free.
     */
    fun tryFitOrShift(
        candidate: WidgetItem,
        allWidgets: List<WidgetItem>,
        gridCols: Int,
        gridRows: Int
    ): PlacementResult {
        if (candidate.colSpan > gridCols || candidate.rowSpan > gridRows) {
            return PlacementResult.Invalid("Max grid size is ${gridCols} cols × ${gridRows} rows")
        }
        val clampedCol = candidate.col.coerceIn(0, (gridCols - candidate.colSpan).coerceAtLeast(0))
        val clampedRow = candidate.row.coerceIn(0, (gridRows - candidate.rowSpan).coerceAtLeast(0))
        val adjusted = candidate.copy(col = clampedCol, row = clampedRow)
        return validatePlacement(adjusted, allWidgets, gridCols, gridRows)
    }

    fun findFirstFreeSlot(
        colSpan: Int,
        rowSpan: Int,
        page: Int,
        allWidgets: List<WidgetItem>,
        gridCols: Int,
        gridRows: Int,
        ignoreWidgetId: String = ""
    ): Pair<Int, Int>? {
        if (colSpan > gridCols || rowSpan > gridRows || colSpan < 1 || rowSpan < 1) return null
        val pageWidgets = allWidgets.filter { it.page == page && it.id != ignoreWidgetId }
        for (r in 0..(gridRows - rowSpan)) {
            for (c in 0..(gridCols - colSpan)) {
                val probe = WidgetItem(
                    id = "__probe__",
                    page = page,
                    col = c,
                    row = r,
                    colSpan = colSpan,
                    rowSpan = rowSpan,
                    type = com.eink.launcher.model.WidgetType.JSON_CARD
                )
                if (pageWidgets.none { overlaps(probe, it) }) {
                    return c to r
                }
            }
        }
        return null
    }

    fun findFreeSlotAcrossPages(
        colSpan: Int,
        rowSpan: Int,
        preferredPage: Int,
        pageCount: Int,
        allWidgets: List<WidgetItem>,
        gridCols: Int,
        gridRows: Int
    ): Triple<Int, Int, Int>? {
        val pages = (listOf(preferredPage) + (0 until pageCount).filter { it != preferredPage }).distinct()
        for (p in pages) {
            val slot = findFirstFreeSlot(colSpan, rowSpan, p, allWidgets, gridCols, gridRows)
            if (slot != null) {
                return Triple(p, slot.first, slot.second)
            }
        }
        return null
    }

    /**
     * Clamps widgets if grid dimensions shrink so everything stays valid or moves to the next free slot.
     */
    fun normalizeAllWidgets(
        widgets: List<WidgetItem>,
        gridCols: Int,
        gridRows: Int,
        pageCount: Int
    ): List<WidgetItem> {
        val placed = mutableListOf<WidgetItem>()
        for (w in widgets) {
            val safePage = w.page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            val safeColSpan = w.colSpan.coerceIn(1, gridCols)
            val safeRowSpan = w.rowSpan.coerceIn(1, gridRows)
            val candidate = w.copy(
                page = safePage,
                colSpan = safeColSpan,
                rowSpan = safeRowSpan
            )
            when (val res = tryFitOrShift(candidate, placed, gridCols, gridRows)) {
                is PlacementResult.Valid -> placed += res.item
                is PlacementResult.Invalid -> {
                    val slot = findFreeSlotAcrossPages(
                        colSpan = safeColSpan,
                        rowSpan = safeRowSpan,
                        preferredPage = safePage,
                        pageCount = pageCount,
                        allWidgets = placed,
                        gridCols = gridCols,
                        gridRows = gridRows
                    )
                    if (slot != null) {
                        placed += candidate.copy(page = slot.first, col = slot.second, row = slot.third)
                    } else {
                        val singleSlot = findFreeSlotAcrossPages(1, 1, safePage, pageCount, placed, gridCols, gridRows)
                        if (singleSlot != null) {
                            placed += candidate.copy(
                                page = singleSlot.first,
                                col = singleSlot.second,
                                row = singleSlot.third,
                                colSpan = 1,
                                rowSpan = 1
                            )
                        }
                    }
                }
            }
        }
        return placed
    }
}

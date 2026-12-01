package dev.shulhi.rex

import kotlin.math.abs

internal data class CursorTapPlan(
    val sequence: String,
    val inInputBox: Boolean,
)

/**
 * Computes synthetic arrow-key sequences to move the terminal cursor to a tapped cell
 * when mouse tracking is inactive (normal shells and multi-line TUI prompt boxes).
 */
internal object TerminalCursorTap {
    private const val SEMANTIC_INPUT_ATTR = 1 shl 30
    private const val INVERSE_ATTR = 8
    private const val MAX_BOX_SPAN = 28
    private const val MAX_STEPS = 240

    fun plan(
        screen: TerminalScreen,
        tapCol: Int,
        tapRow: Int,
        allowHiddenCursorInput: Boolean,
    ): CursorTapPlan? {
        if (screen.scroll.below > 0L || screen.mouseTracking || screen.alternateScreen) return null
        if (tapRow !in 0 until screen.rows || tapCol !in 0 until screen.columns) return null

        val hwX = screen.cursorX
        val hwY = screen.cursorY
        val anchorX = screen.cursorAnchorX.takeIf { allowHiddenCursorInput }
        val anchorY = screen.cursorAnchorY.takeIf { allowHiddenCursorInput }

        // Case 1: Semantic shell prompt (OSC 133) — walk horizontally across wrapped input rows
        // using Left/Right so Up/Down never triggers shell history.
        val semX = hwX ?: anchorX
        val semY = hwY ?: anchorY
        if (semX != null && semY != null &&
            semY in 0 until screen.rows && semX in 0 until screen.columns &&
            screen.hasSemanticPrompt && screen.isSemanticInputRow(semY)
        ) {
            if (!isContiguousSemanticInput(screen, semY, tapRow)) return null
            val sequence = buildSemanticSequence(screen, semX, semY, tapCol, tapRow)
            return CursorTapPlan(sequence = sequence, inInputBox = true)
        }

        // Case 2: Divider-bounded multi-line TUI text box (e.g. Claude Code, Codex, agy, Pi).
        // Some Ink-based CLIs (like Claude Code) hide the hardware cursor and leave cursorAnchor
        // on the status bar below the box while drawing a single inverse-video cell as the cursor.
        val tapBox = findDividerBoxBounds(screen, tapRow)
        if (tapBox != null) {
            val (topRow, bottomRow) = tapBox
            val boxCursor = when {
                hwX != null && hwY != null && hwY in topRow..bottomRow -> hwX to hwY
                anchorX != null && anchorY != null && anchorY in topRow..bottomRow -> anchorX to anchorY
                else -> findInverseCursorInBox(screen, topRow, bottomRow)
            }
            if (boxCursor != null) {
                val (curX, curY) = boxCursor
                if (curX in 0 until screen.columns) {
                    val sequence = buildBoxSequence(screen, curX, curY, tapCol, tapRow, topRow, bottomRow)
                    return CursorTapPlan(sequence = sequence, inInputBox = true)
                }
            }
        }

        val curX = hwX ?: anchorX ?: return null
        val curY = hwY ?: anchorY ?: return null
        if (curY !in 0 until screen.rows || curX !in 0 until screen.columns) return null

        // Case 3: Plain single-line prompt fallback (no OSC 133, no box dividers).
        // Restrict strictly to the cursor's own row so tapping scrollback never sends Up/Down.
        if (tapRow != curY) return null
        val lineEnd = lineEndColumn(screen, curY, curX)
        val targetCol = tapCol.coerceIn(0, lineEnd)
        val steps = horizontalSteps(screen, curY, curX, targetCol)
        return CursorTapPlan(sequence = repeatArrow(steps, left = targetCol < curX), inInputBox = false)
    }

    /**
     * Finds a single-cell inverse-video cursor drawn by Ink/TUI editors (such as Claude Code)
     * inside a divider-bounded prompt box. Returns null if zero or multiple non-adjacent inverse
     * runs exist (e.g. highlighted selection/badge) to avoid misidentifying UI chrome as a cursor.
     */
    private fun findInverseCursorInBox(screen: TerminalScreen, topRow: Int, bottomRow: Int): Pair<Int, Int>? {
        var found: Pair<Int, Int>? = null
        for (row in topRow..bottomRow) {
            val cells = screen.lines.getOrNull(row) ?: continue
            var i = 0
            while (i < cells.size) {
                val cell = cells[i]
                if (cell.width > 0 && (cell.attributes and INVERSE_ATTR) != 0) {
                    // Check if this inverse run is a single character (width 1 or 2), not a multi-char badge/highlight.
                    val startX = cell.x
                    var runChars = 0
                    var j = i
                    while (j < cells.size && (cells[j].attributes and INVERSE_ATTR) != 0) {
                        if (cells[j].width > 0) runChars++
                        j++
                    }
                    if (runChars == 1) {
                        if (found != null) return null
                        found = startX to row
                    }
                    i = j
                } else {
                    i++
                }
            }
        }
        return found
    }

    private fun isContiguousSemanticInput(screen: TerminalScreen, curY: Int, tapRow: Int): Boolean {
        val lo = minOf(curY, tapRow)
        val hi = maxOf(curY, tapRow)
        for (r in lo..hi) {
            if (!screen.isSemanticInputRow(r)) return false
        }
        return true
    }

    private fun buildSemanticSequence(
        screen: TerminalScreen,
        curX: Int,
        curY: Int,
        tapCol: Int,
        tapRow: Int,
    ): String {
        val targetStart = semanticInputStart(screen, tapRow)
        val targetEnd = lineEndColumn(screen, tapRow, if (tapRow == curY) curX else targetStart)
        val clampedTap = tapCol.coerceIn(targetStart, targetEnd)
        if (tapRow == curY) {
            val steps = horizontalSteps(screen, curY, curX, clampedTap)
            return repeatArrow(steps, left = clampedTap < curX)
        }
        val movingLeft = tapRow < curY
        var total = 0
        if (movingLeft) {
            // Walk from curX back to start of curY, through intermediate rows, then from end of tapRow to clampedTap.
            total += horizontalSteps(screen, curY, curX, semanticInputStart(screen, curY))
            for (r in curY - 1 downTo tapRow + 1) {
                total += horizontalSteps(screen, r, semanticInputStart(screen, r), screen.columns)
            }
            total += horizontalSteps(screen, tapRow, screen.columns, clampedTap)
        } else {
            total += horizontalSteps(screen, curY, curX, screen.columns)
            for (r in curY + 1 until tapRow) {
                total += horizontalSteps(screen, r, semanticInputStart(screen, r), screen.columns)
            }
            total += horizontalSteps(screen, tapRow, semanticInputStart(screen, tapRow), clampedTap)
        }
        return repeatArrow(total, left = movingLeft)
    }

    private fun buildBoxSequence(
        screen: TerminalScreen,
        curX: Int,
        curY: Int,
        tapCol: Int,
        tapRow: Int,
        topRow: Int,
        bottomRow: Int,
    ): String {
        val leftMargin = detectBoxLeftMargin(screen, topRow, bottomRow)
        val targetEnd = lineEndColumn(screen, tapRow, if (tapRow == curY) curX else leftMargin)
        val clampedTap = tapCol.coerceIn(leftMargin, maxOf(leftMargin, targetEnd))

        if (tapRow == curY) {
            val steps = horizontalSteps(screen, curY, curX, clampedTap)
            return repeatArrow(steps, left = clampedTap < curX)
        }

        val sb = StringBuilder()
        val verticalDelta = tapRow - curY
        val verticalSteps = abs(verticalDelta).coerceAtMost(MAX_BOX_SPAN)
        val vKey = if (verticalDelta < 0) TerminalInput.key("up") else TerminalInput.key("down")
        repeat(verticalSteps) { sb.append(vKey) }

        // Most TUI editors preserve the column across non-blank lines (clamped to line end),
        // or snap to leftMargin if crossing a blank paragraph line.
        val crossedBlank = hasBlankRowBetween(screen, curY, tapRow, leftMargin)
        val estimatedCol = if (crossedBlank) {
            leftMargin
        } else {
            curX.coerceIn(leftMargin, maxOf(leftMargin, targetEnd))
        }
        val hSteps = horizontalSteps(screen, tapRow, estimatedCol, clampedTap)
        val remainingBudget = (MAX_STEPS - verticalSteps).coerceAtLeast(0)
        val cappedH = hSteps.coerceAtMost(remainingBudget)
        val hKey = if (clampedTap < estimatedCol) TerminalInput.key("left") else TerminalInput.key("right")
        repeat(cappedH) { sb.append(hKey) }
        return sb.toString()
    }

    /**
     * Detects a horizontal-rule bounded input box around [curY] (e.g. `────` above and below).
     * Returns `(firstContentRow, lastContentRow)` inclusive, or null if not inside a divider box.
     */
    internal fun findDividerBoxBounds(screen: TerminalScreen, curY: Int): Pair<Int, Int>? {
        if (isHorizontalRuleRow(screen, curY)) return null
        val minSearch = (curY - MAX_BOX_SPAN).coerceAtLeast(0)
        val maxSearch = (curY + MAX_BOX_SPAN).coerceAtMost(screen.rows - 1)

        var topRule = -1
        for (r in curY - 1 downTo minSearch) {
            if (isHorizontalRuleRow(screen, r)) {
                topRule = r
                break
            }
        }
        if (topRule < 0) return null

        var bottomRule = -1
        for (r in curY + 1..maxSearch) {
            if (isHorizontalRuleRow(screen, r)) {
                bottomRule = r
                break
            }
        }
        if (bottomRule < 0) return null
        if (bottomRule - topRule - 1 > MAX_BOX_SPAN) return null
        return (topRule + 1) to (bottomRule - 1)
    }

    internal fun isHorizontalRuleRow(screen: TerminalScreen, row: Int): Boolean {
        val cells = screen.lines.getOrNull(row) ?: return false
        var ruleCount = 0
        var otherCount = 0
        for (cell in cells) {
            if (cell.width <= 0) continue
            val t = cell.text
            if (t.isEmpty() || t.all { it == '\u0000' || it.isWhitespace() }) continue
            if (t.length == 1 && isRuleChar(t[0])) ruleCount++ else otherCount++
        }
        return ruleCount >= 10 && ruleCount >= otherCount * 4
    }

    private fun isRuleChar(c: Char): Boolean = c in "─━═╌╍┈┉╭╮╰╯┌┐└┘├┤┬┴┼-_"

    private fun detectBoxLeftMargin(screen: TerminalScreen, topRow: Int, bottomRow: Int): Int {
        // Check if rows start with a prompt prefix like "> " or "❯ " and indent continuations by 2.
        val firstCells = screen.lines.getOrNull(topRow).orEmpty()
        val firstNonBlank = firstCells.firstOrNull { it.width > 0 && it.text.isNotBlank() }
        if (firstNonBlank != null && firstNonBlank.x <= 2 && firstNonBlank.text in setOf(">", "❯", "›", "$", "%")) {
            val nextCol = firstNonBlank.x + firstNonBlank.width
            val afterPrompt = firstCells.firstOrNull { it.x == nextCol }
            return if (afterPrompt == null || afterPrompt.text.isBlank()) nextCol + 1 else nextCol
        }
        return 0
    }

    private fun hasBlankRowBetween(screen: TerminalScreen, fromRow: Int, toRow: Int, leftMargin: Int): Boolean {
        val step = if (toRow > fromRow) 1 else -1
        var r = fromRow + step
        while (r != toRow) {
            if (lineEndColumn(screen, r, leftMargin) <= leftMargin) return true
            r += step
        }
        return false
    }

    private fun semanticInputStart(screen: TerminalScreen, row: Int): Int {
        val cells = screen.lines.getOrNull(row) ?: return 0
        return cells.firstOrNull { it.width > 0 && (it.attributes and SEMANTIC_INPUT_ATTR) != 0 }?.x ?: 0
    }

    /** Column immediately after the last non-whitespace character on [row], at least [floorCol]. */
    internal fun lineEndColumn(screen: TerminalScreen, row: Int, floorCol: Int): Int {
        val cells = screen.lines.getOrNull(row) ?: return floorCol.coerceIn(0, screen.columns - 1)
        var lastEnd = 0
        for (cell in cells) {
            if (cell.width <= 0) continue
            if (cell.text.any { it != '\u0000' && !it.isWhitespace() }) {
                lastEnd = maxOf(lastEnd, cell.x + cell.width)
            }
        }
        return maxOf(lastEnd, floorCol).coerceIn(0, screen.columns - 1)
    }

    /** Counts cursor character steps between [fromCol] and [toCol] on [row], skipping wide-char continuation cells. */
    internal fun horizontalSteps(screen: TerminalScreen, row: Int, fromCol: Int, toCol: Int): Int {
        val lo = minOf(fromCol, toCol).coerceAtLeast(0)
        val hi = maxOf(fromCol, toCol).coerceAtMost(screen.columns)
        if (lo >= hi) return 0
        val cells = screen.lines.getOrNull(row).orEmpty()
        var wideContinuations = 0
        for (cell in cells) {
            if (cell.width == 0 && cell.x in lo until hi) {
                wideContinuations++
            }
        }
        return (hi - lo - wideContinuations).coerceAtLeast(0)
    }

    private fun repeatArrow(steps: Int, left: Boolean): String {
        val count = steps.coerceIn(0, MAX_STEPS)
        if (count == 0) return ""
        val key = if (left) TerminalInput.key("left") else TerminalInput.key("right")
        return key.repeat(count)
    }
}

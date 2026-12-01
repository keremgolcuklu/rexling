package dev.shulhi.rex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalCursorTapTest {
    private val left = TerminalInput.key("left")
    private val right = TerminalInput.key("right")
    private val up = TerminalInput.key("up")
    private val down = TerminalInput.key("down")

    private fun rowCells(row: Int, text: String, attr: Int = 0): List<TerminalCell> =
        text.mapIndexed { x, ch ->
            TerminalCell(x = x, y = row, text = ch.toString(), foreground = 0, background = 0, attributes = attr, width = 1)
        }

    private fun screen(
        rows: List<String>,
        cursorX: Int?,
        cursorY: Int?,
        columns: Int = 40,
        inputFlags: Int = 0,
        scrollBelow: Long = 0L,
        cursorAnchorX: Int? = null,
        cursorAnchorY: Int? = null,
        rowAttrs: Map<Int, Int> = emptyMap(),
    ): TerminalScreen {
        val cells = rows.flatMapIndexed { y, text -> rowCells(y, text, rowAttrs[y] ?: 0) }
        val scroll = TerminalScroll(total = rows.size.toLong() + scrollBelow, offset = 0L, visible = rows.size.toLong())
        return TerminalScreen(
            columns = columns,
            rows = rows.size,
            cursorX = cursorX,
            cursorY = cursorY,
            foreground = 0,
            background = 0,
            cells = cells,
            scroll = scroll,
            inputFlags = inputFlags,
            cursorAnchorX = cursorAnchorX,
            cursorAnchorY = cursorAnchorY,
        )
    }

    @Test
    fun plainSingleLineMovesHorizontallyAndClampsToLineEnd() {
        val s = screen(
            rows = listOf("old output", "% echo hello"),
            cursorX = 12,
            cursorY = 1,
        )
        // Tap 'h' at col 7 -> 5 left steps
        val moveLeft = TerminalCursorTap.plan(s, tapCol = 7, tapRow = 1, allowHiddenCursorInput = false)
        assertEquals(left.repeat(5), moveLeft?.sequence)

        // Tap past end of line (col 30) while cursor is at col 7 -> clamps to col 12 (5 right steps)
        val sMid = s.copy(cursorX = 7)
        val moveEnd = TerminalCursorTap.plan(sMid, tapCol = 30, tapRow = 1, allowHiddenCursorInput = false)
        assertEquals(right.repeat(5), moveEnd?.sequence)

        // Tapping previous row must NOT trigger shell history
        assertNull(TerminalCursorTap.plan(s, tapCol = 3, tapRow = 0, allowHiddenCursorInput = false))
    }

    @Test
    fun semanticMultilineInputWalksWithLeftRightOnly() {
        val semAttr = 1 shl 30
        val semFlags = 32 or 16 // hasSemanticPrompt + semantic input active
        val s = screen(
            rows = listOf("history", "abcdef", "ghij"),
            cursorX = 4,
            cursorY = 2,
            columns = 6,
            inputFlags = semFlags,
            rowAttrs = mapOf(1 to semAttr, 2 to semAttr),
        )
        // Tap 'c' (col 2) on row 1 from (4, 2): 4 left to start of row 2 + (6 - 2) = 4 more = 8 left
        val plan = TerminalCursorTap.plan(s, tapCol = 2, tapRow = 1, allowHiddenCursorInput = false)
        assertEquals(left.repeat(8), plan?.sequence)
        assertTrue(plan?.inInputBox == true)

        // Tapping non-semantic row 0 is ignored
        assertNull(TerminalCursorTap.plan(s, tapCol = 2, tapRow = 0, allowHiddenCursorInput = false))
    }

    @Test
    fun dividerBoundedPromptBoxMovesAcrossLinesAndRespectsBounds() {
        val rule = "─".repeat(30)
        val s = screen(
            rows = listOf(
                "previous agent output",
                rule,
                "> first line of prompt",
                "  second line here",
                "  end?",
                rule,
                "status bar",
            ),
            cursorX = null,
            cursorY = null,
            cursorAnchorX = 6,
            cursorAnchorY = 4,
        )
        // Tap 'f' (col 2) on row 2 from anchor (6, 4): 2 up -> estimated col 6 -> 4 left
        val plan = TerminalCursorTap.plan(s, tapCol = 2, tapRow = 2, allowHiddenCursorInput = true)
        assertEquals(up.repeat(2) + left.repeat(4), plan?.sequence)
        assertTrue(plan?.inInputBox == true)

        // Tap col 0 (on "> " margin) on row 4 clamps to left margin col 2 -> 4 left
        val marginPlan = TerminalCursorTap.plan(s, tapCol = 0, tapRow = 4, allowHiddenCursorInput = true)
        assertEquals(left.repeat(4), marginPlan?.sequence)

        // Tapping outside the box (row 0 or row 6) returns null
        assertNull(TerminalCursorTap.plan(s, tapCol = 4, tapRow = 0, allowHiddenCursorInput = true))
        assertNull(TerminalCursorTap.plan(s, tapCol = 4, tapRow = 6, allowHiddenCursorInput = true))
    }

    @Test
    fun claudeCodeInverseCursorDetectedWhenAnchorIsOnStatusBar() {
        val rule = "─".repeat(30)
        val rows = listOf(
            "previous output",
            rule,
            "❯ hello world ",
            rule,
            "status bar",
        )
        val cells = rows.flatMapIndexed { y, text ->
            text.mapIndexed { x, ch ->
                // Claude Code draws its cursor as a single inverse-video cell (attr = 8) at col 13 (' ')
                val attr = if (y == 2 && x == 13) 8 else 0
                TerminalCell(x = x, y = y, text = ch.toString(), foreground = 0, background = 0, attributes = attr, width = 1)
            }
        }
        val s = TerminalScreen(
            columns = 40,
            rows = rows.size,
            cursorX = null,
            cursorY = null,
            foreground = 0,
            background = 0,
            cells = cells,
            cursorAnchorX = 10,
            cursorAnchorY = 4, // anchor drifted onto status bar below the box
        )
        // Tap 'w' at col 8 on row 2 -> 5 left from inverse cursor at col 13
        val plan = TerminalCursorTap.plan(s, tapCol = 8, tapRow = 2, allowHiddenCursorInput = true)
        assertEquals(left.repeat(5), plan?.sequence)
        assertTrue(plan?.inInputBox == true)
    }

    @Test
    fun wideCharacterCountsAsSingleCursorStep() {
        val cells = listOf(
            TerminalCell(0, 0, "a", 0, 0, 0, width = 1),
            TerminalCell(1, 0, "漢", 0, 0, 0, width = 2),
            TerminalCell(2, 0, "", 0, 0, 0, width = 0),
            TerminalCell(3, 0, "b", 0, 0, 0, width = 1),
        )
        val s = TerminalScreen(
            columns = 10,
            rows = 1,
            cursorX = 4,
            cursorY = 0,
            foreground = 0,
            background = 0,
            cells = cells,
        )
        // From col 4 to col 1 crosses "b" (1) and "漢" (1) = 2 steps, not 3
        val plan = TerminalCursorTap.plan(s, tapCol = 1, tapRow = 0, allowHiddenCursorInput = false)
        assertEquals(left.repeat(2), plan?.sequence)
    }

    @Test
    fun guardsAgainstMouseTrackingAltScreenAndScrollback() {
        val base = screen(rows = listOf("% hello"), cursorX = 7, cursorY = 0)
        assertNull(TerminalCursorTap.plan(base.copy(inputFlags = 1), 3, 0, false)) // mouseTracking
        assertNull(TerminalCursorTap.plan(base.copy(inputFlags = 2), 3, 0, false)) // alternateScreen
        assertNull(TerminalCursorTap.plan(base.copy(scroll = TerminalScroll(total = 20, offset = 0, visible = 10)), 3, 0, false))
    }
}

package dev.shulhi.rex

import org.junit.Assert.*
import org.junit.Test

class ToolbarLayoutTest {
    @Test fun complementaryEnterIsOptInAndRequiresAKnownSupportedProgram() {
        for (name in listOf("claude", "codex", "opencode", "pi")) {
            val program = ProgramIdentity.resolve(listOf(name))
            assertEquals(ToolbarEnterAction.ENTER, ToolbarEnterAction.resolve(false, true, program))
            assertEquals(ToolbarEnterAction.NEWLINE, ToolbarEnterAction.resolve(true, true, program))
            assertEquals(ToolbarEnterAction.SEND, ToolbarEnterAction.resolve(true, false, program))
            assertEquals(ToolbarEnterAction.ENTER, ToolbarEnterAction.resolve(true, true, program.copy(pending = true)))
        }
        for (program in listOf(null, ProgramIdentity.resolve(listOf("fish")), ProgramIdentity.resolve(listOf("nvim")))) {
            assertEquals(ToolbarEnterAction.ENTER, ToolbarEnterAction.resolve(true, true, program))
            assertEquals(ToolbarEnterAction.ENTER, ToolbarEnterAction.resolve(true, false, program))
        }
    }

    @Test fun oldInstallKeepsItsToolbarAndEmptyIsExplicit() {
        assertEquals(7, ToolbarLayout.decode(null).size)
        assertEquals(ToolbarLayout.defaults, ToolbarLayout.decode(null))
        assertEquals(emptyList<ToolbarEntry>(), ToolbarLayout.decode(""))
        assertEquals(ToolbarLayout.defaults, ToolbarLayout.decode("unknown"))
    }

    @Test fun persistenceAllowsMoreThanSevenKeysAndPinnedShortcuts() {
        val many = ToolbarKey.entries.take(12).map { ToolbarEntry.Builtin(it) }
        assertEquals(many, ToolbarLayout.decode(ToolbarLayout.encode(many)))

        val pinnedShortcut = ToolbarEntry.PinnedShortcut("Detach", "b+d")
        val pinnedCommand = ToolbarEntry.PinnedCommand("id-1", "Git st", "git status", sendEnter = true)
        val cmdKey = ToolbarEntry.Builtin(ToolbarKey.CMD)
        val custom = listOf(cmdKey, pinnedShortcut, pinnedCommand, ToolbarEntry.Builtin(ToolbarKey.ENTER))
        assertEquals(custom, ToolbarLayout.decode(ToolbarLayout.encode(custom)))
        assertEquals(listOf(ToolbarEntry.Builtin(ToolbarKey.PASTE)), ToolbarLayout.decode("paste,unknown,paste"))
    }

    @Test fun cmdModifierEncodesKittySuperSequence() {
        assertEquals("\u001b[107;9u", TerminalInput.modified("k", control = false, alt = false, shift = false, cmd = true))
        assertEquals("\u001b[112;10u", TerminalInput.modified("P", control = false, alt = false, shift = false, cmd = true))
        assertEquals("\u001b[13;9u", TerminalInput.key("enter", cmd = true))
    }

    @Test fun pinnedComboSupportsAnyModifierAndKey() {
        val shiftEnter = ToolbarEntry.PinnedCombo("", "enter", shift = true)
        val cmdK = ToolbarEntry.PinnedCombo("⌘K", "k", cmd = true)
        assertEquals("⇧↵", shiftEnter.label)
        assertEquals(TerminalInput.SHIFT_ENTER, shiftEnter.encodeTerminalInput())
        assertEquals("\u001b[107;9u", cmdK.encodeTerminalInput())
        val roundTripped = ToolbarLayout.decode(ToolbarLayout.encode(listOf(shiftEnter, cmdK)))
        assertEquals(listOf(shiftEnter, cmdK), roundTripped)
    }

    @Test fun replacingWithAnExistingKeySwapsWithoutLosingAnotherKey() {
        val esc = ToolbarEntry.Builtin(ToolbarKey.ESCAPE)
        val tab = ToolbarEntry.Builtin(ToolbarKey.TAB)
        val enter = ToolbarEntry.Builtin(ToolbarKey.ENTER)
        val paste = ToolbarEntry.Builtin(ToolbarKey.PASTE)
        val before = listOf(esc, tab, enter)
        assertEquals(listOf(enter, tab, esc), ToolbarLayout.assign(before, 0, enter))
        assertEquals(listOf(esc, paste, enter), ToolbarLayout.assign(before, 1, paste))
        assertEquals(before, ToolbarLayout.assign(before, 3, esc))
    }

    @Test fun reorderKeepsEveryKeyAndCannotCrossEdges() {
        val esc = ToolbarEntry.Builtin(ToolbarKey.ESCAPE)
        val paste = ToolbarEntry.Builtin(ToolbarKey.PASTE)
        val enter = ToolbarEntry.Builtin(ToolbarKey.ENTER)
        val before = listOf(esc, paste, enter)
        assertEquals(listOf(paste, esc, enter), ToolbarLayout.move(before, 1, -1))
        assertEquals(before, ToolbarLayout.move(before, 0, -1))
        assertEquals(before, ToolbarLayout.move(before, 2, 1))
    }

    @Test fun draggingMovesAndInsertsBeyondSeven() {
        val paste = ToolbarEntry.Builtin(ToolbarKey.PASTE)
        val inserted = ToolbarLayout.drop(ToolbarLayout.defaults, paste, 4)
        assertEquals(8, inserted.size)
        assertEquals(paste, inserted[4])
    }
}

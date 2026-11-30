package dev.shulhi.rex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandPaletteTest {
    private val catalog = listOf(
        CommandPaletteItem("a:paste", "Paste from clipboard", "", CommandCategory.ACTIONS, ChromeIcon.PASTE, listOf("clipboard")),
        CommandPaletteItem("a:disabled", "Insert photo…", "", CommandCategory.ACTIONS, ChromeIcon.IMAGE, enabled = false),
        CommandPaletteItem("p:split-r", "Split right", "Open pane beside current", CommandCategory.PANES, ChromeIcon.SPLIT_RIGHT, listOf("horizontal")),
        CommandPaletteItem("p:split-b", "Split below", "Open pane under current", CommandCategory.PANES, ChromeIcon.SPLIT_BELOW, listOf("vertical")),
        CommandPaletteItem("s:forwards", "Port forwarding", "Manage TCP tunnels", CommandCategory.SETTINGS, ChromeIcon.SERVER, listOf("localhost")),
        CommandPaletteItem("t:dracula", "Dracula", "Dark theme", CommandCategory.THEMES, ChromeIcon.MOON, listOf("theme", "dark"), searchOnly = true),
    )

    @Test fun emptyQueryHidesDisabledAndSearchOnlyItems() {
        val results = CommandPaletteSearch.filter(catalog, "   ")
        assertEquals(listOf("a:paste", "p:split-r", "p:split-b", "s:forwards"), results.map { it.id })
    }

    @Test fun searchesSearchOnlyThemesWhenQueryIsNonEmpty() {
        val results = CommandPaletteSearch.filter(catalog, "drac")
        assertEquals(listOf("t:dracula"), results.map { it.id })
    }

    @Test fun matchesMultiWordAndKeywords() {
        assertEquals("p:split-r", CommandPaletteSearch.filter(catalog, "split r").first().id)
        assertEquals(listOf("p:split-r"), CommandPaletteSearch.filter(catalog, "split ri").map { it.id })
        assertEquals(listOf("s:forwards"), CommandPaletteSearch.filter(catalog, "localhost").map { it.id })
        assertEquals(listOf("p:split-b"), CommandPaletteSearch.filter(catalog, "vertical").map { it.id })
    }

    @Test fun ranksPrefixAboveSubstringAndFuzzy() {
        val items = listOf(
            CommandPaletteItem("fuzzy", "Quick Forward Tunnel", "", CommandCategory.ACTIONS, ChromeIcon.SERVER),
            CommandPaletteItem("sub", "Auto Port forwarding", "", CommandCategory.ACTIONS, ChromeIcon.SERVER),
            CommandPaletteItem("prefix", "Port forwarding", "", CommandCategory.ACTIONS, ChromeIcon.SERVER),
        )
        val results = CommandPaletteSearch.filter(items, "port")
        assertEquals(listOf("prefix", "sub"), results.map { it.id })
    }

    @Test fun supportsSubsequenceFuzzyMatching() {
        val results = CommandPaletteSearch.filter(catalog, "sr")
        assertTrue(results.any { it.id == "p:split-r" })
    }

    @Test fun highlightsMatchedCharacters() {
        assertEquals(setOf(0, 1, 2, 3), CommandPaletteSearch.matchIndices("Dracula", "drac"))
        assertEquals(setOf(0, 6), CommandPaletteSearch.matchIndices("Split right", "sr"))
        assertEquals(emptySet<Int>(), CommandPaletteSearch.matchIndices("Dracula", "xyz"))
    }

    @Test fun promotesRecentNonDestructiveCommandsOnEmptyQuery() {
        val recent = listOf("s:forwards", "p:split-r")
        val results = CommandPaletteSearch.filter(catalog, "", recent)
        assertEquals(listOf("s:forwards", "p:split-r", "a:paste", "p:split-b"), results.map { it.id })
        assertEquals(CommandCategory.RECENT, results[0].category)
        assertEquals(CommandCategory.RECENT, results[1].category)
        assertEquals(CommandCategory.ACTIONS, results[2].category)
    }

    @Test fun storesRecentAndCustomCommandsCleanly() {
        var recent = CommandPaletteStore.recordRecent(emptyList(), "a")
        recent = CommandPaletteStore.recordRecent(recent, "b")
        recent = CommandPaletteStore.recordRecent(recent, "a")
        assertEquals(listOf("a", "b"), CommandPaletteStore.decodeRecent(CommandPaletteStore.encodeRecent(recent)))

        val custom = listOf(
            CustomPaletteCommand("1", "Git status", "git status", sendEnter = true),
            CustomPaletteCommand("2", "Compact", "/compact", sendEnter = false),
        )
        assertEquals(custom, CommandPaletteStore.decodeCustom(CommandPaletteStore.encodeCustom(custom)))
    }
}

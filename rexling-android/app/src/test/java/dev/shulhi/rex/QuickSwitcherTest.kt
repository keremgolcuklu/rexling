package dev.shulhi.rex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickSwitcherTest {
    private val sampleItems = listOf(
        QuickSwitchItem(
            id = "p1",
            kind = QuickSwitchKind.PANE,
            title = "OpenCode",
            subtitle = "Tab 1 · ~/Desktop/rexling",
            keywords = listOf("opencode", "agent"),
            isWorking = true,
        ),
        QuickSwitchItem(
            id = "p2",
            kind = QuickSwitchKind.PANE,
            title = "agy",
            subtitle = "Tab 1 · ~/Desktop/rexling",
            keywords = listOf("agy", "terminal"),
            isCurrent = true,
        ),
        QuickSwitchItem(
            id = "t1",
            kind = QuickSwitchKind.TAB,
            title = "Workspace",
            subtitle = "2 panes · agy · OpenCode",
            isCurrent = true,
        ),
        QuickSwitchItem(
            id = "s1",
            kind = QuickSwitchKind.SESSION,
            title = "silent-strait",
            subtitle = "macbook-pro-rex · 1 tab · 2 panes",
            isCurrent = true,
        ),
        QuickSwitchItem(
            id = "c1",
            kind = QuickSwitchKind.COMMAND,
            title = "Split right",
            subtitle = "Open pane beside current",
            keywords = listOf("horizontal", "pane"),
        ),
        QuickSwitchItem(
            id = "st1",
            kind = QuickSwitchKind.SETTING,
            title = "Cursor Shader: Blaze",
            keywords = listOf("cursor", "shader", "blaze"),
            searchOnly = true,
        ),
        QuickSwitchItem(
            id = "st2",
            kind = QuickSwitchKind.SETTING,
            title = "Preferences",
            keywords = listOf("settings", "config"),
        ),
    )

    @Test
    fun parseQueryExtractsPrefixScopeInAllMode() {
        assertEquals(QuickSwitchScope.COMMANDS to "split", QuickSwitcherSearch.parseQuery("> split", QuickSwitchScope.ALL))
        assertEquals(QuickSwitchScope.SESSIONS to "silent", QuickSwitcherSearch.parseQuery("@silent", QuickSwitchScope.ALL))
        assertEquals(QuickSwitchScope.TABS to "work", QuickSwitcherSearch.parseQuery("#work", QuickSwitchScope.ALL))
        assertEquals(QuickSwitchScope.PANES to "agy", QuickSwitcherSearch.parseQuery(":agy", QuickSwitchScope.ALL))
        assertEquals(QuickSwitchScope.SETTINGS to "shader", QuickSwitcherSearch.parseQuery(",shader", QuickSwitchScope.ALL))
        // Explicit scope ignores leading prefix
        assertEquals(QuickSwitchScope.PANES to ">split", QuickSwitcherSearch.parseQuery(">split", QuickSwitchScope.PANES))
    }

    @Test
    fun emptyQueryHidesSearchOnlyInAllScopeAndPrioritizesWorkingPanes() {
        val result = QuickSwitcherSearch.filter(sampleItems, "", QuickSwitchScope.ALL)
        assertFalse(result.any { it.id == "st1" })
        assertEquals("p1", result.first().id) // working pane boosted first
        // Explicit Settings scope shows searchOnly settings too
        val settingsOnly = QuickSwitcherSearch.filter(sampleItems, "", QuickSwitchScope.SETTINGS)
        assertTrue(settingsOnly.any { it.id == "st1" })
    }

    @Test
    fun searchFindsLivePanesCommandsAndSearchOnlySettings() {
        val paneHit = QuickSwitcherSearch.filter(sampleItems, "opencode")
        assertEquals("p1", paneHit.first().id)

        val settingHit = QuickSwitcherSearch.filter(sampleItems, "blaze")
        assertEquals("st1", settingHit.first().id)

        val prefixedCommand = QuickSwitcherSearch.filter(sampleItems, "> split")
        assertEquals(listOf("c1"), prefixedCommand.map { it.id })
    }

    @Test
    fun buildQuickSwitchItemsDeduplicatesActiveSessionCatalogPanesAndMapsCategories() {
        val server = ServerProfile(id = "srv1", label = "macbook-pro-rex", endpoint = "https://mac.ts.net")
        val s1 = SessionItem(id = "sess1", label = "silent-strait")
        val s2 = SessionItem(id = "sess2", label = "backend")
        val block1 = BlockItem(id = "b1", label = "agy")
        val block2 = BlockItem(id = "b2", label = "opencode")
        val tab1 = WindowItem(id = "w1", label = "Main", blocks = listOf(block1, block2))

        val activeCatalogTarget = PaneCatalogTarget(
            server = server,
            session = s1,
            pane = PaneCatalogEntry("sess1", "b1", "agy", ProgramIdentity.Terminal, "", "/tmp"),
            activity = null,
        )
        val otherCatalogTarget = PaneCatalogTarget(
            server = server,
            session = s2,
            pane = PaneCatalogEntry("sess2", "b9", "django", ProgramIdentity.Terminal, "runserver", "/srv"),
            activity = ActivityState.WORKING,
        )
        val catalog = listOf(PaneCatalogSource(server, listOf(activeCatalogTarget, otherCatalogTarget), loading = false, incomplete = false))
        val palette = listOf(
            CommandPaletteItem("nav:go-anything", "Go to Anything…", "", CommandCategory.SESSIONS, ChromeIcon.SEARCH),
            CommandPaletteItem("tab:w1", "Switch to Main", "", CommandCategory.PANES, ChromeIcon.TAB),
            CommandPaletteItem("session:k2", "backend", "", CommandCategory.SESSIONS, ChromeIcon.SESSIONS),
            CommandPaletteItem("pane:split-right", "Split right", "", CommandCategory.PANES, ChromeIcon.SPLIT_RIGHT),
            CommandPaletteItem("setting:cursor-shader", "Cursor Shader: Blaze", "", CommandCategory.SETTINGS, ChromeIcon.POINTER, searchOnly = true),
            CommandPaletteItem("theme:tokyo", "Tokyo Night", "Dark theme", CommandCategory.THEMES, ChromeIcon.MOON, searchOnly = true),
        )

        val built = buildQuickSwitchItems(
            windows = listOf(tab1),
            activeWindowId = "w1",
            activeBlockId = "b1",
            programs = mapOf("b1" to ProgramIdentity.Terminal, "b2" to ProgramIdentity.Terminal),
            titles = emptyMap(),
            directories = mapOf("b1" to "~/Desktop/rexling"),
            workingBlocks = setOf("b2"),
            unreadPanes = emptySet(),
            unreadTabs = emptySet(),
            preferGeneratedTitles = false,
            sessionTargets = listOf(SessionTarget(server, s1), SessionTarget(server, s2)),
            currentSessionKey = sessionKey(server.id, s1.id),
            activeServerId = server.id,
            activeSessionId = s1.id,
            paneCatalogSources = catalog,
            paletteItems = palette,
            onSelectPaneInActiveSession = { _, _ -> },
            onSelectCatalogPane = {},
            onSelectTab = {},
            onSelectSession = {},
        )

        val panes = built.filter { it.kind == QuickSwitchKind.PANE }
        assertEquals(3, panes.size) // b1 + b2 from active session + b9 from sess2 (active catalog b1 deduplicated)
        assertTrue(panes.any { it.id == "qs:catalog:${otherCatalogTarget.key}" && it.isWorking })
        assertFalse(built.any { it.id == "qs:cmd:nav:go-anything" || it.id == "qs:cmd:tab:w1" || it.id == "qs:cmd:session:k2" })
        assertTrue(built.any { it.id == "qs:cmd:pane:split-right" && it.kind == QuickSwitchKind.COMMAND })
        assertTrue(built.any { it.id == "qs:cmd:setting:cursor-shader" && it.kind == QuickSwitchKind.SETTING && it.searchOnly })
        assertTrue(built.any { it.id == "qs:cmd:theme:tokyo" && it.kind == QuickSwitchKind.SETTING && it.searchOnly })
    }

    @Test
    fun formatIdleStatusFormatsWorkingAndRelativeIdleDurations() {
        val now = 1_000_000_000L
        assertEquals("Working", formatIdleStatus(working = true, lastActiveMs = now - 5_000L, nowMs = now))
        assertEquals("", formatIdleStatus(working = false, lastActiveMs = null, nowMs = now))
        assertEquals("Idle now", formatIdleStatus(working = false, lastActiveMs = now - 20_000L, nowMs = now))
        assertEquals("Idle 12m", formatIdleStatus(working = false, lastActiveMs = now - 12 * 60_000L, nowMs = now))
        assertEquals("Idle 3h", formatIdleStatus(working = false, lastActiveMs = now - 3 * 3_600_000L, nowMs = now))
        assertEquals("Idle 2d", formatIdleStatus(working = false, lastActiveMs = now - 2 * 86_400_000L, nowMs = now))
    }
}

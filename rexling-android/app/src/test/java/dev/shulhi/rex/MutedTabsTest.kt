package dev.shulhi.rex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MutedTabsTest {
    @Test
    fun toggleAndScopeMutedTabsByServerAndSession() {
        var keys = emptySet<String>()
        keys = MutedTabsStore.toggle(keys, "srv1", "sess1", "win1")
        assertTrue(MutedTabsStore.isMuted(keys, "srv1", "sess1", "win1"))
        assertFalse(MutedTabsStore.isMuted(keys, "srv1", "sess2", "win1"))
        assertFalse(MutedTabsStore.isMuted(keys, "srv2", "sess1", "win1"))
        assertEquals(setOf("win1"), MutedTabsStore.mutedWindowIds(keys, "srv1", "sess1"))
        assertEquals(emptySet<String>(), MutedTabsStore.mutedWindowIds(keys, "srv1", "sess2"))

        keys = MutedTabsStore.toggle(keys, "srv1", "sess1", "win1")
        assertFalse(MutedTabsStore.isMuted(keys, "srv1", "sess1", "win1"))
    }

    @Test
    fun activityBadgePolicySuppressesMutedWindowCounts() {
        val server = ServerProfile(id = "srv1", label = "Mac", endpoint = "ssh://mac")
        val windows = listOf(
            WindowItem("w1", "Quiet", listOf(BlockItem("b1", "claude"))),
            WindowItem("w2", "Loud", listOf(BlockItem("b2", "codex"))),
        )
        val sources = listOf(
            ActivitySource(
                server = server,
                connected = true,
                loading = false,
                error = "",
                partial = false,
                items = listOf(
                    ActivityRecord(
                        session = "s1",
                        sessionLabel = "Main",
                        window = "w1",
                        windowLabel = "Quiet",
                        block = "b1",
                        blockLabel = "claude",
                        id = "r1",
                        title = "",
                        message = "Approve?",
                        state = ActivityState.BLOCKED,
                        kind = "permission",
                        progress = null,
                        updated = "2026-12-07T12:00:00Z",
                        program = ProgramIdentity.Terminal,
                    ),
                    ActivityRecord(
                        session = "s1",
                        sessionLabel = "Main",
                        window = "w2",
                        windowLabel = "Loud",
                        block = "b2",
                        blockLabel = "codex",
                        id = "r2",
                        title = "",
                        message = "Finished",
                        state = ActivityState.DONE,
                        kind = "",
                        progress = null,
                        updated = "2026-12-07T12:01:00Z",
                        program = ProgramIdentity.Terminal,
                    ),
                ),
                seen = emptySet(),
            ),
        )
        val badges = ActivityBadgePolicy.route(
            sources = sources,
            server = server,
            session = "s1",
            windows = windows,
            visibleBlocks = emptySet(),
            mutedWindows = setOf("w1"),
        )
        assertEquals(mapOf("w2" to 1), badges.tabs)
        assertEquals(mapOf("b2" to 1), badges.panes)
        assertEquals(0, badges.elsewhere)
    }
}

package dev.shulhi.rex

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalSearchTest {
    @Test fun parsesSearchMetadataAndMatches() {
        val state = AppState.parse("""{
            "phase": "connected",
            "selectedBlock": "block:1",
            "search": {
                "block": "block:1",
                "query": "error",
                "caseSensitive": true,
                "total": 2,
                "current": 1,
                "matches": [[12, 4, 9], [45, 0, 5]]
            }
        }""")
        val search = requireNotNull(state.search)
        assertEquals("block:1", search.block)
        assertEquals("error", search.query)
        assertTrue(search.caseSensitive)
        assertEquals(2, search.total)
        assertEquals(1, search.current)
        assertEquals(listOf(TerminalSearchMatch(12, 4, 9), TerminalSearchMatch(45, 0, 5)), search.matches)
    }

    @Test fun ignoresEmptyOrMissingSearchMetadata() {
        assertNull(TerminalSearchState.parse(null))
        assertNull(TerminalSearchState.parse(JSONObject("""{"query":""}""")))
        assertNull(AppState.parse("""{"phase":"connected"}""").search)
    }
}

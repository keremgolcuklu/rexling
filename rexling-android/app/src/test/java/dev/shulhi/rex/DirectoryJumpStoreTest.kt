package dev.shulhi.rex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectoryJumpStoreTest {
    @Test
    fun shellEscapeDirectoryHandlesHomeSpacesAndSingleQuotes() {
        assertEquals("~", DirectoryJumpStore.shellEscapeDirectory("~"))
        assertEquals("~/", DirectoryJumpStore.shellEscapeDirectory("~/"))
        assertEquals("~/'Desktop/my project'", DirectoryJumpStore.shellEscapeDirectory("~/Desktop/my project"))
        assertEquals("~/'it'\\''s here'", DirectoryJumpStore.shellEscapeDirectory("~/it's here"))
        assertEquals("'/var/log/app dir'", DirectoryJumpStore.shellEscapeDirectory("/var/log/app dir"))
        assertEquals("''", DirectoryJumpStore.shellEscapeDirectory("   "))
    }

    @Test
    fun buildCdCommandStripsControlCharacters() {
        assertEquals("cd ~/'Desktop/rexling'", DirectoryJumpStore.buildCdCommand("~/Desktop/rexling\u0007\n"))
        assertEquals("", DirectoryJumpStore.buildCdCommand("\n\t  "))
    }

    @Test
    fun recentDirectoriesRoundTripAndDeduplicate() {
        var recent = emptyList<String>()
        recent = DirectoryJumpStore.recordRecent(recent, "~/a")
        recent = DirectoryJumpStore.recordRecent(recent, "~/b")
        recent = DirectoryJumpStore.recordRecent(recent, "~/a")
        assertEquals(listOf("~/a", "~/b"), recent)

        val decoded = DirectoryJumpStore.decodeRecent(DirectoryJumpStore.encodeRecent(recent))
        assertEquals(listOf("~/a", "~/b"), decoded)

        val removed = DirectoryJumpStore.removeRecent(decoded, "~/a")
        assertEquals(listOf("~/b"), removed)
    }

    @Test
    fun collectCandidatesPrioritizesRecentThenActiveThenCatalog() {
        val windows = listOf(
            WindowItem("w1", "Backend", listOf(BlockItem("b1", "shell"))),
            WindowItem("w2", "Frontend", listOf(BlockItem("b2", "vite"))),
        )
        val candidates = DirectoryJumpStore.collectCandidates(
            currentDirectory = "~/repo/backend",
            recentDirectories = listOf("~/repo/recent", "~/repo/frontend"),
            windows = windows,
            directories = mapOf("b1" to "~/repo/backend", "b2" to "~/repo/frontend"),
            catalogDirectories = listOf("~/repo/other" to "Other Session", "~/repo/backend" to "Dup Session"),
        )
        assertEquals(
            listOf("~/repo/recent", "~/repo/frontend", "~/repo/backend", "~/repo/other"),
            candidates.map { it.path },
        )
        assertTrue(candidates.first { it.path == "~/repo/backend" }.isCurrent)
        assertTrue(candidates.first { it.path == "~/repo/recent" }.isRecent)
        assertFalse(candidates.first { it.path == "~/repo/other" }.isRecent)

        val filtered = DirectoryJumpStore.filterCandidates(candidates, "other session")
        assertEquals(listOf("~/repo/other"), filtered.map { it.path })
    }

    @Test
    fun splitQueryForListDirAndFormatDisplayPath() {
        assertEquals("" to "", DirectoryJumpStore.splitQueryForListDir(""))
        assertEquals("~" to "", DirectoryJumpStore.splitQueryForListDir("~"))
        assertEquals("~" to "", DirectoryJumpStore.splitQueryForListDir("~/"))
        assertEquals("~" to "Des", DirectoryJumpStore.splitQueryForListDir("~/Des"))
        assertEquals("~/Desktop" to "", DirectoryJumpStore.splitQueryForListDir("~/Desktop/"))
        assertEquals("~/Desktop" to "rex", DirectoryJumpStore.splitQueryForListDir("~/Desktop/rex"))
        assertEquals("/" to "", DirectoryJumpStore.splitQueryForListDir("/"))
        assertEquals("/var" to "lo", DirectoryJumpStore.splitQueryForListDir("/var/lo"))
        assertEquals("" to "src", DirectoryJumpStore.splitQueryForListDir("src"))

        assertEquals("~/Desktop/rexling", DirectoryJumpStore.formatDisplayPath("/Users/kerem/Desktop", "rexling", "/Users/kerem"))
        assertEquals("/tmp/test", DirectoryJumpStore.formatDisplayPath("/tmp", "test", "/Users/kerem"))
        assertEquals("/var", DirectoryJumpStore.formatDisplayPath("/", "var", "/Users/kerem"))
    }
}

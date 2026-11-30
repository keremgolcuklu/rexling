package dev.shulhi.rex

import androidx.compose.ui.input.key.Key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RexActionsTest {
    @Test
    fun parsesKeymapActionsBindingsAndPromptsFromAppState() {
        val state = AppState.parse(
            """
            {
              "revision": 12,
              "phase": "connected",
              "rexActions": [
                {
                  "name": "dev_layout",
                  "kind": "lua",
                  "title": "Dev Layout",
                  "description": "Open editor and server panes",
                  "category": "Layouts",
                  "keywords": "workspace split",
                  "source": "init.lua:14"
                },
                {
                  "name": "com.superlogical.terminal.reset",
                  "kind": "block",
                  "title": "Reset Terminal"
                },
                {
                  "name": "com.superlogical.fs.download_begin",
                  "kind": "block",
                  "description": "Internal RPC method without title"
                }
              ],
              "rexBindings": [
                {
                  "keys": ["cmd+shift+d"],
                  "action": "dev_layout",
                  "source": "init.lua:20"
                },
                {
                  "keys": ["ctrl+a", "c"],
                  "action": "tab.new",
                  "args": {"label": "work"},
                  "source": "init.lua:21"
                }
              ],
              "activePrompt": {
                "call_id": "call-42",
                "action": "dev_layout",
                "timeout_ms": 60000,
                "prompt": {
                  "kind": "pick",
                  "title": "Choose Project",
                  "placeholder": "Search repos",
                  "multiple": true,
                  "allow_other": false,
                  "confirm": "Open",
                  "items": [
                    {"id": "rexling", "title": "Rexling", "subtitle": "~/Desktop/rexling", "icon": "terminal", "detail": "git", "selected": true},
                    {"id": "backend", "title": "Backend", "subtitle": "~/code/be", "icon": "server", "detail": "", "selected": false}
                  ]
                }
              },
              "clientActions": [
                {"serial": 3, "action": "pane.split_right"}
              ],
              "actionNotice": {
                "serial": 1,
                "action": "dev_layout",
                "ok": false,
                "message": "Lua error on line 5"
              }
            }
            """.trimIndent(),
        )

        assertEquals(3, state.rexActions.size)
        assertEquals("Dev Layout", state.rexActions[0].displayTitle)
        assertEquals("lua", state.rexActions[0].kind)
        assertEquals("init.lua:14", state.rexActions[0].source)
        assertTrue(state.rexActions[0].isPaletteVisible)
        assertTrue(state.rexActions[1].isPaletteVisible)
        assertFalse(state.rexActions[2].isPaletteVisible)

        assertEquals(2, state.rexBindings.size)
        assertEquals(listOf("ctrl+a", "c"), state.rexBindings[1].keys)
        assertNotNull(state.rexBindings[1].argsJson)

        val prompt = state.activePrompt
        assertNotNull(prompt)
        assertEquals("call-42", prompt!!.callId)
        assertEquals("pick", prompt.kind)
        assertEquals("Choose Project", prompt.title)
        assertTrue(prompt.multiple)
        assertFalse(prompt.allowOther)
        assertEquals("Open", prompt.confirm)
        assertEquals(2, prompt.items.size)
        assertTrue(prompt.items[0].selected)
        assertEquals("git", prompt.items[0].detail)

        assertEquals(1, state.clientActions.size)
        assertEquals("pane.split_right", state.clientActions[0].action)

        assertEquals("Lua error on line 5", state.actionNotice?.message)
        assertEquals(false, state.actionNotice?.ok)
    }

    @Test
    fun ignoresUnsupportedPromptKinds() {
        val state = AppState.parse(
            """
            {
              "revision": 1,
              "phase": "connected",
              "activePrompt": {
                "call_id": "call-99",
                "prompt": {"kind": "unknown_future_kind", "title": "Huh"}
              }
            }
            """.trimIndent(),
        )
        assertNull(state.activePrompt)
    }

    @Test
    fun normalizesAndFormatsRexKeySpecs() {
        assertEquals("cmd+k", RexKeyBindings.normalizeKeySpec("Cmd+[KeyK]"))
        assertEquals("cmd+ctrl+alt+shift+enter", RexKeyBindings.normalizeKeySpec("shift+opt+control+super+return"))
        assertEquals("⇧⌘P", RexKeyBindings.formatShortcut(listOf("cmd+shift+p")))
        assertEquals("⌃A C", RexKeyBindings.formatShortcut(listOf("ctrl+a", "c")))
        assertEquals("⌥↵", RexKeyBindings.formatShortcut(listOf("alt+enter")))
    }

    @Test
    fun matchesSingleKeyAndMultiKeySequencesWithTimeout() {
        val bindings = listOf(
            RexKeyBinding(listOf("cmd+shift+d"), "dev_layout", null, "", "init.lua:1"),
            RexKeyBinding(listOf("ctrl+a", "ctrl+c"), "tab.new", null, "", "init.lua:2"),
            RexKeyBinding(listOf("cmd+r"), "resize_action", null, "resize", "init.lua:3"),
        )
        val matcher = RexKeySequenceMatcher(timeoutMs = 1500L)

        // Single key match
        val singleKey = RexKeyBindings.canonicalKey(Key.D, ctrl = false, alt = false, shift = true, meta = true)!!
        val hit1 = matcher.feed(singleKey, bindings, 1000L)
        assertTrue(hit1 is KeyMatchResult.Matched && hit1.binding.action == "dev_layout")

        // Mode-scoped binding is ignored outside that mode
        val modeKey = RexKeyBindings.canonicalKey(Key.R, ctrl = false, alt = false, shift = false, meta = true)!!
        assertEquals(KeyMatchResult.None, matcher.feed(modeKey, bindings, 1100L))

        // Multi-key sequence: prefix then completion
        val prefix = RexKeyBindings.canonicalKey(Key.A, ctrl = true, alt = false, shift = false, meta = false)!!
        val suffix = RexKeyBindings.canonicalKey(Key.C, ctrl = true, alt = false, shift = false, meta = false)!!
        assertEquals(KeyMatchResult.PendingPrefix, matcher.feed(prefix, bindings, 2000L))
        val hit2 = matcher.feed(suffix, bindings, 2500L)
        assertTrue(hit2 is KeyMatchResult.Matched && hit2.binding.action == "tab.new")

        // Sequence expires after timeout
        assertEquals(KeyMatchResult.PendingPrefix, matcher.feed(prefix, bindings, 5000L))
        assertEquals(KeyMatchResult.None, matcher.feed(suffix, bindings, 7000L))

        // Unmodified letter is never intercepted
        assertNull(RexKeyBindings.canonicalKey(Key.A, ctrl = false, alt = false, shift = false, meta = false))
    }
}

package dev.shulhi.rex

import androidx.compose.ui.input.key.Key

/**
 * Pure, unit-testable key normalization, shortcut formatting, and sequence matching
 * for Rex `init.lua` keybindings (`client.keymap`).
 */
internal object RexKeyBindings {
    private val modifierOrder = listOf("cmd", "ctrl", "alt", "shift")

    fun normalizeKeySpec(raw: String): String {
        val parts = raw.trim().lowercase().split('+').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return ""
        val mods = linkedSetOf<String>()
        var key = ""
        for (part in parts) {
            when (part) {
                "cmd", "command", "meta", "super" -> mods += "cmd"
                "ctrl", "control" -> mods += "ctrl"
                "alt", "opt", "option" -> mods += "alt"
                "shift" -> mods += "shift"
                else -> key = normalizeKeyName(part)
            }
        }
        if (key.isEmpty()) return ""
        val ordered = modifierOrder.filter { it in mods }
        return (ordered + key).joinToString("+")
    }

    private fun normalizeKeyName(raw: String): String {
        val unwrapped = if (raw.startsWith("[") && raw.endsWith("]") && raw.length > 2) {
            raw.substring(1, raw.length - 1)
        } else raw
        return when (unwrapped) {
            "return", "enter" -> "enter"
            "escape", "esc" -> "esc"
            "space", "spacebar" -> "space"
            "backspace", "delete" -> unwrapped
            "arrowup", "up" -> "up"
            "arrowdown", "down" -> "down"
            "arrowleft", "left" -> "left"
            "arrowright", "right" -> "right"
            else -> when {
                unwrapped.startsWith("key") && unwrapped.length == 4 -> unwrapped.substring(3)
                unwrapped.startsWith("digit") && unwrapped.length == 6 -> unwrapped.substring(5)
                else -> unwrapped
            }
        }
    }

    fun formatShortcut(keys: List<String>): String = keys.mapNotNull { spec ->
        val norm = normalizeKeySpec(spec)
        if (norm.isEmpty()) return@mapNotNull null
        val parts = norm.split('+')
        val key = parts.last()
        val mods = parts.dropLast(1)
        val prefix = buildString {
            if ("ctrl" in mods) append("⌃")
            if ("alt" in mods) append("⌥")
            if ("shift" in mods) append("⇧")
            if ("cmd" in mods) append("⌘")
        }
        val keyLabel = when (key) {
            "enter" -> "↵"
            "tab" -> "⇥"
            "esc" -> "Esc"
            "space" -> "Space"
            "backspace" -> "⌫"
            "delete" -> "⌦"
            "up" -> "↑"
            "down" -> "↓"
            "left" -> "←"
            "right" -> "→"
            else -> key.uppercase()
        }
        "$prefix$keyLabel"
    }.joinToString(" ")

    fun shortcutForAction(bindings: List<RexKeyBinding>, action: String): String {
        val match = bindings.firstOrNull { it.mode.isEmpty() && it.action == action && it.keys.isNotEmpty() }
            ?: bindings.firstOrNull { it.action == action && it.keys.isNotEmpty() }
            ?: return ""
        return formatShortcut(match.keys)
    }

    fun canonicalKey(key: Key, ctrl: Boolean, alt: Boolean, shift: Boolean, meta: Boolean): String? {
        val name = keyName(key) ?: return null
        // Never intercept unmodified typing keys.
        if (!ctrl && !alt && !meta) return null
        val mods = buildList {
            if (meta) add("cmd")
            if (ctrl) add("ctrl")
            if (alt) add("alt")
            if (shift) add("shift")
        }
        return (mods + name).joinToString("+")
    }

    private fun keyName(key: Key): String? = when (key) {
        Key.A -> "a"; Key.B -> "b"; Key.C -> "c"; Key.D -> "d"; Key.E -> "e"
        Key.F -> "f"; Key.G -> "g"; Key.H -> "h"; Key.I -> "i"; Key.J -> "j"
        Key.K -> "k"; Key.L -> "l"; Key.M -> "m"; Key.N -> "n"; Key.O -> "o"
        Key.P -> "p"; Key.Q -> "q"; Key.R -> "r"; Key.S -> "s"; Key.T -> "t"
        Key.U -> "u"; Key.V -> "v"; Key.W -> "w"; Key.X -> "x"; Key.Y -> "y"; Key.Z -> "z"
        Key.Zero -> "0"; Key.One -> "1"; Key.Two -> "2"; Key.Three -> "3"; Key.Four -> "4"
        Key.Five -> "5"; Key.Six -> "6"; Key.Seven -> "7"; Key.Eight -> "8"; Key.Nine -> "9"
        Key.Enter, Key.NumPadEnter -> "enter"
        Key.Tab -> "tab"
        Key.Escape -> "esc"
        Key.Spacebar -> "space"
        Key.Backspace -> "backspace"
        Key.Delete -> "delete"
        Key.DirectionUp -> "up"
        Key.DirectionDown -> "down"
        Key.DirectionLeft -> "left"
        Key.DirectionRight -> "right"
        Key.Minus -> "-"; Key.Equals -> "="
        Key.LeftBracket -> "["; Key.RightBracket -> "]"
        Key.Backslash -> "\\"; Key.Semicolon -> ";"
        Key.Apostrophe -> "'"; Key.Comma -> ","; Key.Period -> "."; Key.Slash -> "/"; Key.Grave -> "`"
        Key.F1 -> "f1"; Key.F2 -> "f2"; Key.F3 -> "f3"; Key.F4 -> "f4"
        Key.F5 -> "f5"; Key.F6 -> "f6"; Key.F7 -> "f7"; Key.F8 -> "f8"
        Key.F9 -> "f9"; Key.F10 -> "f10"; Key.F11 -> "f11"; Key.F12 -> "f12"
        else -> null
    }
}

internal sealed interface KeyMatchResult {
    data object None : KeyMatchResult
    data object PendingPrefix : KeyMatchResult
    data class Matched(val binding: RexKeyBinding) : KeyMatchResult
}

internal class RexKeySequenceMatcher(private val timeoutMs: Long = 1500L) {
    private val buffer = mutableListOf<String>()
    private var lastEventMs = 0L

    fun reset() {
        buffer.clear()
        lastEventMs = 0L
    }

    fun feed(canonicalKey: String, bindings: List<RexKeyBinding>, nowMs: Long): KeyMatchResult {
        if (canonicalKey.isEmpty() || bindings.isEmpty()) return KeyMatchResult.None
        if (buffer.isNotEmpty() && nowMs - lastEventMs > timeoutMs) {
            buffer.clear()
        }
        val activeBindings = bindings.filter { it.mode.isEmpty() }
        if (activeBindings.isEmpty()) return KeyMatchResult.None

        val attempt = buffer + canonicalKey
        val exact = activeBindings.firstOrNull { b ->
            b.keys.size == attempt.size &&
                b.keys.indices.all { i -> RexKeyBindings.normalizeKeySpec(b.keys[i]) == attempt[i] }
        }
        if (exact != null) {
            reset()
            return KeyMatchResult.Matched(exact)
        }
        val hasPrefix = activeBindings.any { b ->
            b.keys.size > attempt.size &&
                attempt.indices.all { i -> RexKeyBindings.normalizeKeySpec(b.keys[i]) == attempt[i] }
        }
        if (hasPrefix) {
            buffer.add(canonicalKey)
            lastEventMs = nowMs
            return KeyMatchResult.PendingPrefix
        }
        // If sequence failed, retry single key as fresh start
        if (buffer.isNotEmpty()) {
            reset()
            return feed(canonicalKey, bindings, nowMs)
        }
        return KeyMatchResult.None
    }
}

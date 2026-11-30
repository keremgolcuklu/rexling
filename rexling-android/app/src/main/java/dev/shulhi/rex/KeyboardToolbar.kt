package dev.shulhi.rex

import java.net.URLDecoder
import java.net.URLEncoder

internal enum class ToolbarEnterAction(val label: String, val icon: ChromeIcon) {
    ENTER("Enter", ChromeIcon.ENTER),
    NEWLINE("Insert newline", ChromeIcon.ENTER),
    SEND("Send prompt", ChromeIcon.SEND);

    companion object {
        fun resolve(enabled: Boolean, imeEnterSubmits: Boolean, program: ProgramIdentity?): ToolbarEnterAction {
            if (!enabled || program == null || program.pending) return ENTER
            val supported = when (program.kind) {
                ProgramKind.CLAUDE, ProgramKind.CODEX -> true
                ProgramKind.TERMINAL -> program.executable == "pi" || program.executable == "opencode"
                else -> false
            }
            if (!supported) return ENTER
            return if (imeEnterSubmits) NEWLINE else SEND
        }
    }
}

/** Stable preference IDs; terminal input behavior remains owned by KeyboardBar. */
internal enum class ToolbarKey(val id: String,val label: String,val icon: ChromeIcon?=null,val terminal: String="",val controlLetter: String="") {
    ESCAPE("escape","Escape",ChromeIcon.ESCAPE,"esc"),
    CONTROL("control","Ctrl",ChromeIcon.CONTROL),ALT("alt","Alt",ChromeIcon.ALT),CMD("cmd","Cmd",ChromeIcon.CMD),SHIFT("shift","Shift",ChromeIcon.SHIFT),
    TAB("tab","Tab",ChromeIcon.TAB,"tab"),ARROWS("arrows","Arrows / joystick",ChromeIcon.ARROWS),ENTER("enter","Enter",ChromeIcon.ENTER,"enter"),
    SHIFT_ENTER("shift-enter","Shift+Enter",null,"shift-enter"),SHIFT_TAB("shift-tab","Shift+Tab",null,"shift-tab"),
    PASTE("paste","Paste",ChromeIcon.PASTE),BACKSPACE("backspace","Backspace",ChromeIcon.BACKSPACE,"backspace"),
    DELETE("delete","Delete",null,"delete"),HOME("home","Home",null,"home"),END("end","End",null,"end"),
    PAGE_UP("pageup","Page Up",null,"pageup"),PAGE_DOWN("pagedown","Page Down",null,"pagedown"),INSERT("insert","Insert",null,"insert"),
    UP("up","Up",ChromeIcon.UP,"up"),DOWN("down","Down",ChromeIcon.DOWN,"down"),LEFT("left","Left",ChromeIcon.LEFT,"left"),RIGHT("right","Right",ChromeIcon.RIGHT,"right"),
    CTRL_C("ctrl-c","Ctrl+C",controlLetter="c"),CTRL_D("ctrl-d","Ctrl+D",controlLetter="d"),CTRL_Z("ctrl-z","Ctrl+Z",controlLetter="z"),
    CTRL_L("ctrl-l","Ctrl+L",controlLetter="l"),CTRL_R("ctrl-r","Ctrl+R",controlLetter="r"),
    F1("f1","F1",terminal="f1"),F2("f2","F2",terminal="f2"),F3("f3","F3",terminal="f3"),F4("f4","F4",terminal="f4"),
    F5("f5","F5",terminal="f5"),F6("f6","F6",terminal="f6"),F7("f7","F7",terminal="f7"),F8("f8","F8",terminal="f8"),
    F9("f9","F9",terminal="f9"),F10("f10","F10",terminal="f10"),F11("f11","F11",terminal="f11"),F12("f12","F12",terminal="f12")
}

private fun encodePart(value: String): String = URLEncoder.encode(value, "UTF-8")
private fun decodePart(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

internal sealed class ToolbarEntry {
    abstract val id: String
    abstract val label: String
    abstract val icon: ChromeIcon?

    data class Builtin(val key: ToolbarKey) : ToolbarEntry() {
        override val id: String get() = key.id
        override val label: String get() = key.label
        override val icon: ChromeIcon? get() = key.icon
    }

    data class PinnedShortcut(val name: String, val keys: String) : ToolbarEntry() {
        override val id: String get() = "shortcut:${encodePart(name)}:${encodePart(keys)}"
        override val label: String get() = name.ifBlank { "^$keys" }
        override val icon: ChromeIcon? get() = null
    }

    data class PinnedCommand(
        val commandId: String,
        val name: String,
        val command: String,
        val sendEnter: Boolean = true,
    ) : ToolbarEntry() {
        override val id: String get() = "cmd:${encodePart(commandId)}:${encodePart(name)}:${encodePart(command)}:${if (sendEnter) 1 else 0}"
        override val label: String get() = name
        override val icon: ChromeIcon? get() = null
    }

    data class PinnedCombo(
        val name: String,
        val key: String,
        val ctrl: Boolean = false,
        val alt: Boolean = false,
        val shift: Boolean = false,
        val cmd: Boolean = false,
    ) : ToolbarEntry() {
        val modBits: Int get() = (if (shift) 1 else 0) or (if (alt) 2 else 0) or (if (ctrl) 4 else 0) or (if (cmd) 8 else 0)
        override val id: String get() = "combo:${encodePart(name)}:${encodePart(key)}:$modBits"
        override val label: String get() = name.ifBlank { formatComboLabel(key, ctrl, alt, shift, cmd) }
        override val icon: ChromeIcon? get() = null

        fun encodeTerminalInput(): String {
            if (key == "enter" && shift && !ctrl && !alt && !cmd) return TerminalInput.SHIFT_ENTER
            val named = TerminalInput.key(key, control = ctrl, alt = alt, shift = shift, cmd = cmd)
            if (named.isNotEmpty()) return named
            return TerminalInput.modified(key, control = ctrl, alt = alt, shift = shift, cmd = cmd)
        }
    }

    companion object {
        fun formatComboLabel(key: String, ctrl: Boolean, alt: Boolean, shift: Boolean, cmd: Boolean): String =
            buildString {
                if (ctrl) append("^")
                if (alt) append("⌥")
                if (shift) append("⇧")
                if (cmd) append("⌘")
                append(when (key) {
                    "enter" -> "↵"
                    "tab" -> "⇥"
                    "esc" -> "Esc"
                    "backspace" -> "⌫"
                    "delete" -> "Del"
                    " " -> "Space"
                    "up" -> "↑"
                    "down" -> "↓"
                    "left" -> "←"
                    "right" -> "→"
                    else -> key.uppercase()
                })
            }

        fun fromShortcut(shortcut: ControlShortcut): PinnedShortcut =
            PinnedShortcut(shortcut.label, shortcut.keys)

        fun fromCommand(command: CustomPaletteCommand): PinnedCommand =
            PinnedCommand(command.id, command.name, command.command, command.sendEnter)

        fun parse(token: String): ToolbarEntry? {
            if (token.startsWith("combo:")) {
                val parts = token.removePrefix("combo:").split(':')
                if (parts.size != 3) return null
                val name = decodePart(parts[0])
                val key = decodePart(parts[1])
                val bits = parts[2].toIntOrNull() ?: return null
                if (key.isBlank()) return null
                return PinnedCombo(
                    name = name,
                    key = key,
                    shift = (bits and 1) != 0,
                    alt = (bits and 2) != 0,
                    ctrl = (bits and 4) != 0,
                    cmd = (bits and 8) != 0,
                )
            }
            if (token.startsWith("shortcut:")) {
                val parts = token.removePrefix("shortcut:").split(':')
                if (parts.size != 2) return null
                val name = decodePart(parts[0])
                val keys = decodePart(parts[1])
                if (keys.isBlank()) return null
                return PinnedShortcut(name, keys)
            }
            if (token.startsWith("cmd:")) {
                val parts = token.removePrefix("cmd:").split(':')
                if (parts.size != 4) return null
                val id = decodePart(parts[0])
                val name = decodePart(parts[1])
                val cmd = decodePart(parts[2])
                val enter = parts[3] != "0"
                if (name.isBlank() || cmd.isBlank()) return null
                return PinnedCommand(id, name, cmd, enter)
            }
            return ToolbarKey.entries.firstOrNull { it.id == token }?.let { Builtin(it) }
        }
    }
}

internal object ToolbarLayout {
    const val MAX_KEYS = 24
    val defaultKeys = listOf(
        ToolbarKey.ESCAPE, ToolbarKey.CONTROL, ToolbarKey.ALT, ToolbarKey.SHIFT,
        ToolbarKey.TAB, ToolbarKey.ARROWS, ToolbarKey.ENTER,
    )
    val defaults: List<ToolbarEntry> = defaultKeys.map { ToolbarEntry.Builtin(it) }

    fun normalize(entries: List<ToolbarEntry>): List<ToolbarEntry> =
        entries.distinctBy { it.id }.take(MAX_KEYS)

    fun encode(entries: List<ToolbarEntry>): String =
        normalize(entries).joinToString(",") { it.id }

    fun decode(raw: String?): List<ToolbarEntry> {
        if (raw == null) return defaults
        if (raw.isEmpty()) return emptyList()
        val entries = raw.split(',').mapNotNull { ToolbarEntry.parse(it) }
        return normalize(entries).ifEmpty { defaults }
    }

    fun assign(entries: List<ToolbarEntry>, index: Int, entry: ToolbarEntry): List<ToolbarEntry> {
        if (index !in entries.indices) {
            return if (entries.size < MAX_KEYS && entries.none { it.id == entry.id }) entries + entry else entries
        }
        val result = entries.toMutableList()
        val previous = result.indexOfFirst { it.id == entry.id }
        if (previous >= 0) result[previous] = result[index]
        result[index] = entry
        return result
    }

    fun drop(entries: List<ToolbarEntry>, entry: ToolbarEntry, index: Int): List<ToolbarEntry> {
        val existing = entries.indexOfFirst { it.id == entry.id }
        val target = index.coerceIn(0, entries.lastIndex.coerceAtLeast(0))
        if (existing >= 0) {
            return entries.toMutableList().apply {
                removeAt(existing)
                add(target.coerceAtMost(size), entry)
            }
        }
        if (entries.size >= MAX_KEYS) return assign(entries, target, entry)
        return entries.toMutableList().apply { add(index.coerceIn(0, size), entry) }
    }

    fun move(entries: List<ToolbarEntry>, index: Int, step: Int): List<ToolbarEntry> {
        val to = index + step
        if (index !in entries.indices || to !in entries.indices) return entries
        return entries.toMutableList().apply { add(to, removeAt(index)) }
    }
}

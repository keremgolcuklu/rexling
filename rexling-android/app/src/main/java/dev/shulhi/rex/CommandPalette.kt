package dev.shulhi.rex

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class CommandCategory(val label: String) {
    RECENT("Recent"),
    REX("Rex Actions"),
    CUSTOM("Custom"),
    ACTIONS("Actions"),
    PANES("Tabs & Panes"),
    SESSIONS("Sessions"),
    SETTINGS("Settings"),
    THEMES("Themes"),
}

internal data class CommandPaletteItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val category: CommandCategory,
    val icon: ChromeIcon,
    val keywords: List<String> = emptyList(),
    val shortcut: String = "",
    val enabled: Boolean = true,
    val searchOnly: Boolean = false,
    val destructive: Boolean = false,
    val checked: Boolean? = null,
    val run: () -> Unit = {},
)

internal data class CustomPaletteCommand(
    val id: String,
    val name: String,
    val command: String,
    val sendEnter: Boolean = true,
)

internal object CommandPaletteStore {
    private const val PREFS = "rex"
    private const val KEY_RECENT = "command_palette_recent"
    private const val KEY_CUSTOM = "command_palette_custom"
    private const val MAX_RECENT = 4

    internal fun encodeRecent(ids: List<String>): String = JSONArray(ids.take(MAX_RECENT)).toString()

    internal fun decodeRecent(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }.distinct().take(MAX_RECENT)
        }.getOrDefault(emptyList())
    }

    internal fun recordRecent(existing: List<String>, id: String): List<String> {
        if (id.isBlank()) return existing
        return (listOf(id) + existing.filterNot { it == id }).take(MAX_RECENT)
    }

    internal fun encodeCustom(commands: List<CustomPaletteCommand>): String =
        JSONArray().apply {
            for (c in commands) {
                put(JSONObject().put("id", c.id).put("name", c.name).put("command", c.command).put("enter", c.sendEnter))
            }
        }.toString()

    internal fun decodeCustom(raw: String?): List<CustomPaletteCommand> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.optJSONObject(i) ?: return@List null
                val name = o.optString("name").trim()
                val cmd = o.optString("command")
                if (name.isBlank() || cmd.isBlank()) null
                else CustomPaletteCommand(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    name = name,
                    command = cmd,
                    sendEnter = o.optBoolean("enter", true),
                )
            }.filterNotNull()
        }.getOrDefault(emptyList())
    }

    fun loadRecent(context: Context): List<String> =
        decodeRecent(context.getSharedPreferences(PREFS, 0).getString(KEY_RECENT, null))

    fun saveRecent(context: Context, ids: List<String>) {
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY_RECENT, encodeRecent(ids)).apply()
    }

    fun loadCustom(context: Context): List<CustomPaletteCommand> =
        decodeCustom(context.getSharedPreferences(PREFS, 0).getString(KEY_CUSTOM, null))

    fun saveCustom(context: Context, commands: List<CustomPaletteCommand>) {
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY_CUSTOM, encodeCustom(commands)).apply()
    }
}

internal object CommandPaletteSearch {
    internal fun filter(
        items: List<CommandPaletteItem>,
        rawQuery: String,
        recentIds: List<String> = emptyList(),
    ): List<CommandPaletteItem> {
        val query = rawQuery.trim()
        val enabled = items.filter { it.enabled }
        if (query.isEmpty()) {
            val base = enabled.filterNot { it.searchOnly }
            if (recentIds.isEmpty()) return base
            val byId = enabled.associateBy { it.id }
            val recent = recentIds.mapNotNull { id ->
                byId[id]?.takeUnless { it.destructive }?.copy(category = CommandCategory.RECENT)
            }
            if (recent.isEmpty()) return base
            val used = recent.mapTo(hashSetOf()) { it.id }
            return recent + base.filterNot { it.id in used }
        }
        val terms = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return enabled.filterNot { it.searchOnly }
        return enabled.mapIndexedNotNull { index, item ->
            val score = score(item, terms) ?: return@mapIndexedNotNull null
            Triple(score, index, item)
        }.sortedWith(compareByDescending<Triple<Int, Int, CommandPaletteItem>> { it.first }
            .thenBy { it.second })
            .map { it.third }
    }

    /** Returns character indices in [text] that match [rawQuery] for visual highlighting. */
    internal fun matchIndices(text: String, rawQuery: String): Set<Int> {
        val terms = rawQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptySet()
        val lower = text.lowercase()
        val hits = mutableSetOf<Int>()
        for (term in terms) {
            val idx = lower.indexOf(term)
            if (idx >= 0) {
                for (i in idx until idx + term.length) hits.add(i)
            } else if (term.length >= 2) {
                val seq = mutableListOf<Int>()
                var pos = 0
                for (i in lower.indices) {
                    if (lower[i] == term[pos]) {
                        seq.add(i)
                        pos++
                        if (pos == term.length) break
                    }
                }
                if (pos == term.length) hits.addAll(seq)
            }
        }
        return hits
    }

    private fun score(item: CommandPaletteItem, terms: List<String>): Int? {
        val title = item.title.lowercase()
        val subtitle = item.subtitle.lowercase()
        val category = item.category.label.lowercase()
        val keywords = item.keywords.map { it.lowercase() }
        var total = 0
        for (term in terms) {
            val termScore = scoreTerm(term, title, subtitle, category, keywords) ?: return null
            total += termScore
        }
        if (item.searchOnly) total -= 5
        return total
    }

    private fun scoreTerm(
        term: String,
        title: String,
        subtitle: String,
        category: String,
        keywords: List<String>,
    ): Int? {
        if (title == term) return 120
        if (title.startsWith(term)) return 100
        if (wordStartsWith(title, term)) return 85
        if (title.contains(term)) return 70
        if (keywords.any { it == term }) return 65
        if (keywords.any { it.startsWith(term) }) return 55
        if (keywords.any { it.contains(term) }) return 45
        if (subtitle.startsWith(term) || wordStartsWith(subtitle, term)) return 40
        if (subtitle.contains(term)) return 32
        if (category.startsWith(term)) return 25
        if (category.contains(term)) return 20
        if (isSubsequence(term, title)) return 15
        return null
    }

    private fun wordStartsWith(text: String, term: String): Boolean {
        var boundary = true
        for (i in text.indices) {
            val ch = text[i]
            if (boundary && text.startsWith(term, startIndex = i)) return true
            boundary = !ch.isLetterOrDigit()
        }
        return false
    }

    private fun isSubsequence(needle: String, haystack: String): Boolean {
        if (needle.length < 2) return false
        var pos = 0
        for (ch in haystack) {
            if (ch == needle[pos]) {
                pos++
                if (pos == needle.length) return true
            }
        }
        return false
    }
}

private fun highlightedText(text: String, query: String, accent: Color): AnnotatedString {
    val indices = CommandPaletteSearch.matchIndices(text, query)
    if (indices.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        val style = SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)
        for (i in indices) addStyle(style, i, i + 1)
    }
}

@Composable internal fun CommandPaletteSearchField(
    query: String,
    onQuery: (String) -> Unit,
    onSubmit: () -> Unit,
    onEscape: () -> Unit,
    onMoveSelection: (Int) -> Unit = {},
    placeholder: String = "Search commands, sessions…",
    trailing: @Composable RowScope.() -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val pillBg = if (dark) colors.surfaceContainerHighest else colors.surfaceContainerHigh
    val searchStyle = SettingsType.row.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(pillBg)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> { onEscape(); true }
                        Key.DirectionDown -> { onMoveSelection(1); true }
                        Key.DirectionUp -> { onMoveSelection(-1); true }
                        Key.Enter, Key.NumPadEnter -> { onSubmit(); true }
                        else -> false
                    }
                }
                .padding(horizontal = 14.dp),
            textStyle = searchStyle.copy(color = colors.onSurface),
            singleLine = true,
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onSubmit() }, onDone = { onSubmit() }),
            decorationBox = { field ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ChromeSymbol(ChromeIcon.SEARCH, Modifier.size(16.dp), colors.onSurfaceVariant)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                placeholder,
                                style = searchStyle,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        field()
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { onQuery("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(12.dp), colors.onSurfaceVariant)
                        }
                    }
                }
            },
        )
        trailing()
    }
}

@Composable internal fun CommandPaletteRow(
    item: CommandPaletteItem,
    query: String = "",
    selected: Boolean = false,
    showCategory: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val shape = RoundedCornerShape(14.dp)
    val bg = if (selected) colors.primary.copy(alpha = if (dark) .26f else .14f) else Color.Transparent
    val titleColor = if (item.destructive) colors.error else colors.onSurface
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                highlightedText(item.title, query, colors.primary),
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (query.isNotBlank() && item.subtitle.isNotBlank()) {
                Text(
                    highlightedText(item.subtitle, query, colors.primary),
                    style = SettingsType.detail,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.shortcut.isNotBlank()) {
            Text(
                item.shortcut,
                fontSize = 12.sp,
                fontFamily = MonoUi,
                color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
            )
        }
        if (showCategory) {
            Text(
                item.category.label,
                Modifier.clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceVariant.copy(alpha = .45f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                style = SettingsType.detail,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (item.checked != null) {
            if (item.checked) {
                ChromeSymbol(ChromeIcon.CHECK, Modifier.size(16.dp), colors.primary)
            }
        } else {
            ChromeSymbol(
                ChromeIcon.CHEVRON,
                Modifier.size(12.dp).rotate(-90f),
                colors.onSurfaceVariant.copy(alpha = 0.55f),
            )
        }
    }
}

@Composable internal fun CustomCommandsSheet(
    commands: List<CustomPaletteCommand>,
    onSave: (List<CustomPaletteCommand>) -> Unit,
    hazeState: HazeState? = null,
    onClose: () -> Unit,
) {
    var editing by remember { mutableStateOf<CustomPaletteCommand?>(null) }
    var adding by remember { mutableStateOf(false) }
    SettingsDrawer(
        title = "Custom commands",
        closeDescription = "Close custom commands",
        onClose = onClose,
        hazeState = hazeState,
        subtitle = "Run saved shell or agent commands from the Command Palette",
        headerActions = {
            ChromeButton(ChromeIcon.ADD, "Add custom command") { editing = null; adding = true }
        },
    ) {
        val colors = MaterialTheme.colorScheme
        if (commands.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("No custom commands yet.", style = SettingsType.row)
                Text(
                    "Add frequently used commands like /compact, git status, or terminal-browser shortcuts.",
                    style = SettingsType.detail,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 460.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(commands, key = { it.id }) { item ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceVariant.copy(alpha = .4f))
                            .clickable(role = Role.Button) { editing = item; adding = true }
                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.name, style = SettingsType.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                item.command + if (item.sendEnter) " ↵" else "",
                                style = SettingsType.detail,
                                fontFamily = MonoUi,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ChromeButton(ChromeIcon.DELETE, "Delete ${item.name}") {
                            onSave(commands.filterNot { it.id == item.id })
                        }
                    }
                }
            }
        }
    }
    if (adding) {
        val initial = editing
        var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
        var command by remember(initial) { mutableStateOf(initial?.command.orEmpty()) }
        var sendEnter by remember(initial) { mutableStateOf(initial?.sendEnter ?: true) }
        val valid = name.trim().isNotEmpty() && command.isNotEmpty()
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(if (initial == null) "New custom command" else "Edit custom command") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        placeholder = { Text("Git status") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = command,
                        onValueChange = { command = it },
                        label = { Text("Command text") },
                        placeholder = { Text("git status") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Press Enter after sending", style = SettingsType.row)
                        Switch(checked = sendEnter, onCheckedChange = { sendEnter = it })
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    val entry = CustomPaletteCommand(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        name = name.trim(),
                        command = command,
                        sendEnter = sendEnter,
                    )
                    val updated = if (initial == null) commands + entry
                    else commands.map { if (it.id == initial.id) entry else it }
                    onSave(updated)
                    adding = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { adding = false }) { Text("Cancel") }
            },
        )
    }
}

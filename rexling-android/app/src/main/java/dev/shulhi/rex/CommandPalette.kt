package dev.shulhi.rex

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState

internal enum class CommandCategory(val label: String) {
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
    val enabled: Boolean = true,
    val searchOnly: Boolean = false,
    val run: () -> Unit = {},
)

internal object CommandPaletteSearch {
    internal fun filter(items: List<CommandPaletteItem>, rawQuery: String): List<CommandPaletteItem> {
        val query = rawQuery.trim()
        val enabled = items.filter { it.enabled }
        if (query.isEmpty()) return enabled.filterNot { it.searchOnly }
        val terms = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return enabled.filterNot { it.searchOnly }
        return enabled.mapIndexedNotNull { index, item ->
            val score = score(item, terms) ?: return@mapIndexedNotNull null
            Triple(score, index, item)
        }.sortedWith(compareByDescending<Triple<Int, Int, CommandPaletteItem>> { it.first }
            .thenBy { it.second })
            .map { it.third }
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

@Composable internal fun CommandPaletteSheet(
    items: List<CommandPaletteItem>,
    hazeState: HazeState? = null,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val results = remember(items, query) { CommandPaletteSearch.filter(items, query) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    fun execute(item: CommandPaletteItem) {
        onDismiss()
        item.run()
    }
    SettingsDrawer(
        title = "Command palette",
        closeDescription = "Close command palette",
        onClose = onDismiss,
        hazeState = hazeState,
    ) {
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier.fillMaxWidth().heightIn(max = 560.dp)
                .padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CommandPaletteSearchField(
                query = query,
                onQuery = { query = it },
                onSubmit = { results.firstOrNull()?.let(::execute) },
                onEscape = onDismiss,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
            if (results.isEmpty()) {
                Text(
                    "No matching commands.",
                    Modifier.padding(vertical = 16.dp, horizontal = 4.dp),
                    style = SettingsType.paneDetail,
                    color = colors.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(results, key = { it.id }) { item ->
                        CommandPaletteRow(item) { execute(item) }
                    }
                }
            }
        }
    }
}

@Composable private fun CommandPaletteSearchField(
    query: String,
    onQuery: (String) -> Unit,
    onSubmit: () -> Unit,
    onEscape: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val searchStyle = SettingsType.paneTitle.copy(fontWeight = FontWeight.Normal)
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant.copy(alpha = .45f))
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onEscape()
                    true
                } else false
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        textStyle = searchStyle.copy(color = colors.onSurface),
        singleLine = true,
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onSubmit() }, onDone = { onSubmit() }),
        decorationBox = { field ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChromeSymbol(ChromeIcon.SEARCH, Modifier.size(17.dp), colors.onSurfaceVariant)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            "Type a command, session, or theme…",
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
                        Modifier.size(24.dp).clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button) { onQuery("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(14.dp), colors.onSurfaceVariant)
                    }
                }
            }
        },
    )
}

@Composable private fun CommandPaletteRow(item: CommandPaletteItem, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant.copy(alpha = .32f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChromeSymbol(item.icon, Modifier.size(18.dp), colors.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = SettingsType.row,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    item.subtitle,
                    style = SettingsType.detail,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            item.category.label,
            style = SettingsType.detail,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

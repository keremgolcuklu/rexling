package dev.shulhi.rex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
    val destructive: Boolean = false,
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
    trailing: @Composable RowScope.() -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val searchStyle = SettingsType.row.copy(fontWeight = FontWeight.Normal)
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier
            .heightIn(min = 48.dp)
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
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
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
                ChromeSymbol(ChromeIcon.SEARCH, Modifier.size(18.dp), colors.onSurfaceVariant)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            "Search commands, sessions, themes…",
                            style = searchStyle,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
                if (query.isNotEmpty()) {
                    ChromeButton(ChromeIcon.CLOSE, "Clear search") { onQuery("") }
                }
                trailing()
            }
        },
    )
}

@Composable internal fun CommandPaletteRow(
    item: CommandPaletteItem,
    query: String = "",
    selected: Boolean = false,
    showCategory: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val bg = if (selected) colors.primary.copy(alpha = .14f) else Color.Transparent
    val iconTint = when {
        item.destructive -> colors.error
        selected -> colors.primary
        else -> colors.onSurfaceVariant
    }
    val titleColor = if (item.destructive) colors.error else colors.onSurface
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(bg)
            .then(if (selected) Modifier.border(1.dp, colors.primary.copy(alpha = .28f), shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChromeSymbol(item.icon, Modifier.size(18.dp), iconTint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                highlightedText(item.title, query, colors.primary),
                style = SettingsType.row,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    highlightedText(item.subtitle, query, colors.primary),
                    style = SettingsType.detail,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
    }
}

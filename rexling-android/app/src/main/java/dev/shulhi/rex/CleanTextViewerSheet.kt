package dev.shulhi.rex

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState

internal data class TextViewerContent(
    val title: String,
    val subtitle: String = "",
    val text: String = "",
    val truncated: Boolean = false,
    val loading: Boolean = false,
    val error: String = "",
    val showLineNumbersByDefault: Boolean = false,
    val startAtBottom: Boolean = false,
)

internal object TextViewerUtils {
    internal const val MAX_INLINE_TEXT_BYTES = 512 * 1024

    fun isLikelyTextBytes(bytes: ByteArray, length: Int = bytes.size): Boolean {
        val sampleLen = length.coerceIn(0, minOf(bytes.size, 4096))
        if (sampleLen == 0) return true
        var suspicious = 0
        for (i in 0 until sampleLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x09 || (b in 0x0E..0x1F) || b == 0x7F) suspicious++
        }
        return suspicious * 100 / sampleLen < 15
    }

    fun expandHomePath(displayPath: String, home: String): String {
        val clean = DirectoryJumpStore.sanitizePath(displayPath)
        val cleanHome = DirectoryJumpStore.sanitizePath(home).trimEnd('/')
        if (cleanHome.isEmpty()) return clean
        return when {
            clean == "~" -> cleanHome
            clean.startsWith("~/") -> "$cleanHome/${clean.removePrefix("~/")}"
            else -> clean
        }
    }

    fun splitLines(text: String): List<Pair<Int, String>> {
        if (text.isEmpty()) return emptyList()
        return text.split('\n').mapIndexed { idx, line -> (idx + 1) to line.trimEnd('\r') }
    }

    fun filterMatchingLines(lines: List<Pair<Int, String>>, rawQuery: String): List<Pair<Int, String>> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return lines
        return lines.filter { (_, line) -> line.contains(query, ignoreCase = true) }
    }
}

@Composable
internal fun CleanTextViewerSheet(
    content: TextViewerContent,
    hazeState: HazeState? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var query by remember(content.title, content.subtitle) { mutableStateOf("") }
    var matchesOnly by remember(content.title, content.subtitle) { mutableStateOf(false) }
    var showLineNumbers by remember(content.title, content.subtitle) { mutableStateOf(content.showLineNumbersByDefault) }
    var wrapLines by remember(content.title, content.subtitle) { mutableStateOf(true) }

    val allLines = remember(content.text) { TextViewerUtils.splitLines(content.text) }
    val matchedLines = remember(allLines, query) { TextViewerUtils.filterMatchingLines(allLines, query) }
    val visibleLines = if (matchesOnly && query.isNotBlank()) matchedLines else allLines
    val lineNumWidth = remember(allLines.size) { allLines.size.toString().length.coerceAtLeast(2) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val horizontalScroll = rememberScrollState()

    LaunchedEffect(content.text, content.startAtBottom) {
        if (content.startAtBottom && allLines.isNotEmpty() && query.isBlank()) {
            listState.scrollToItem(allLines.lastIndex)
        }
    }

    SettingsDrawer(
        title = content.title,
        closeDescription = "Close viewer",
        onClose = onClose,
        hazeState = hazeState,
        subtitle = content.subtitle.ifBlank { null },
        headerActions = {
            if (!content.loading && content.text.isNotEmpty()) {
                ChromeButton(ChromeIcon.COPY, "Copy all text") {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText(content.title, content.text))
                    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                }
                ChromeButton(ChromeIcon.SEND, "Share text") {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, content.title)
                        putExtra(Intent.EXTRA_TEXT, content.text)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(share, content.title))
                    }
                }
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (content.loading) {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                }
            } else if (content.error.isNotBlank()) {
                Text(
                    content.error,
                    style = SettingsType.body,
                    color = colors.error,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search in text…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = showLineNumbers,
                        onClick = { showLineNumbers = !showLineNumbers },
                        label = { Text("Lines", style = SettingsType.detail) },
                    )
                    FilterChip(
                        selected = wrapLines,
                        onClick = { wrapLines = !wrapLines },
                        label = { Text("Wrap", style = SettingsType.detail) },
                    )
                    if (visibleLines.size > 20) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                scope.launch {
                                    val target = if (listState.firstVisibleItemIndex > visibleLines.size / 2) 0 else visibleLines.lastIndex
                                    listState.animateScrollToItem(target)
                                }
                            },
                            label = {
                                Text(
                                    if (listState.firstVisibleItemIndex > visibleLines.size / 2) "↑ Top" else "↓ Latest",
                                    style = SettingsType.detail,
                                )
                            },
                        )
                    }
                    if (query.isNotBlank()) {
                        FilterChip(
                            selected = matchesOnly,
                            onClick = { matchesOnly = !matchesOnly },
                            label = { Text("${matchedLines.size} matches", style = SettingsType.detail) },
                        )
                    }
                }
                if (content.truncated) {
                    Text(
                        "Output truncated to fit in-app viewer.",
                        style = SettingsType.detail,
                        color = colors.onSurfaceVariant,
                    )
                }
                val highlightBg = colors.primaryContainer
                val highlightFg = colors.onPrimaryContainer
                val trimmedQuery = query.trim()
                val textModifier = if (wrapLines) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth().horizontalScroll(horizontalScroll)
                }
                Box(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 160.dp, max = 520.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceVariant.copy(alpha = .35f)),
                ) {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            modifier = textModifier,
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (visibleLines.isEmpty()) {
                                item(key = "empty") {
                                    Text(
                                        if (query.isNotBlank()) "No matching lines." else "Empty.",
                                        style = SettingsType.detail,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            } else {
                                items(visibleLines, key = { it.first }) { (lineNo, line) ->
                                    val prefix = if (showLineNumbers) "${lineNo.toString().padStart(lineNumWidth, ' ')}  " else ""
                                    val annotated = remember(prefix, line, trimmedQuery, highlightBg, highlightFg) {
                                        buildAnnotatedString {
                                            if (prefix.isNotEmpty()) {
                                                pushStyle(SpanStyle(color = colors.onSurfaceVariant.copy(alpha = .65f)))
                                                append(prefix)
                                                pop()
                                            }
                                            if (trimmedQuery.isEmpty()) {
                                                append(line)
                                            } else {
                                                val lower = line.lowercase()
                                                val needle = trimmedQuery.lowercase()
                                                var cursor = 0
                                                while (cursor < line.length) {
                                                    val hit = lower.indexOf(needle, cursor)
                                                    if (hit < 0) {
                                                        append(line.substring(cursor))
                                                        break
                                                    }
                                                    if (hit > cursor) append(line.substring(cursor, hit))
                                                    pushStyle(SpanStyle(background = highlightBg, color = highlightFg, fontWeight = FontWeight.SemiBold))
                                                    append(line.substring(hit, hit + needle.length))
                                                    pop()
                                                    cursor = hit + needle.length
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = annotated,
                                        fontFamily = MonoUi,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        softWrap = wrapLines,
                                        color = colors.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

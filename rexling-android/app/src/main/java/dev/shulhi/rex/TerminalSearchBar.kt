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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState

@Composable internal fun TerminalSearchBar(
    search: TerminalSearchState?,
    onSearch: (query: String, caseSensitive: Boolean, step: Int) -> Unit,
    onClose: () -> Unit,
    alternateScreen: Boolean = false,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf(search?.query.orEmpty()) }
    var caseSensitive by remember { mutableStateOf(search?.caseSensitive == true) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val shape = RoundedCornerShape(16.dp)
    val borderColor = colors.onSurface.copy(alpha = if (dark) .16f else .12f)
    val frost = Modifier.drawerFrost(hazeState, shape)
    val matchLabel = when {
        query.isEmpty() -> ""
        search == null || search.query != query || search.caseSensitive != caseSensitive -> "…"
        search.total == 0 -> "0/0"
        else -> "${search.current + 1}/${search.total}"
    }
    val hasMatches = search != null && search.query == query && search.caseSensitive == caseSensitive && search.total > 0

    Row(
        modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .shadow(12.dp, shape, clip = false)
            .clip(shape)
            .then(frost)
            .border(1.dp, borderColor, shape)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ChromeSymbol(ChromeIcon.SEARCH, Modifier.size(16.dp), colors.onSurfaceVariant)
        BasicTextField(
            value = query,
            onValueChange = { next ->
                query = next
                onSearch(next, caseSensitive, 0)
            },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp, vertical = 8.dp)
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> { onClose(); true }
                        Key.Enter, Key.NumPadEnter -> {
                            if (query.isNotEmpty()) onSearch(query, caseSensitive, if (event.isShiftPressed) -1 else 1)
                            true
                        }
                        else -> false
                    }
                },
            textStyle = SettingsType.row.copy(color = colors.onSurface),
            singleLine = true,
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (query.isNotEmpty()) onSearch(query, caseSensitive, 1)
            }),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            if (alternateScreen) "Find (visible screen only)…" else "Find in terminal…",
                            style = SettingsType.row,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
            },
        )
        if (matchLabel.isNotEmpty()) {
            Text(
                matchLabel,
                Modifier.padding(horizontal = 4.dp),
                style = SettingsType.detail,
                fontFamily = MonoUi,
                color = if (matchLabel == "0/0") colors.error else colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (caseSensitive) colors.primary.copy(alpha = .18f) else colors.surfaceVariant.copy(alpha = .35f))
                .clickable(role = Role.Switch) {
                    caseSensitive = !caseSensitive
                    if (query.isNotEmpty()) onSearch(query, caseSensitive, 0)
                }
                .padding(horizontal = 7.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Aa",
                style = SettingsType.detail,
                fontWeight = FontWeight.SemiBold,
                color = if (caseSensitive) colors.primary else colors.onSurfaceVariant,
            )
        }
        ChromeButton(ChromeIcon.UP, "Previous match", enabled = hasMatches) {
            onSearch(query, caseSensitive, -1)
        }
        ChromeButton(ChromeIcon.DOWN, "Next match", enabled = hasMatches) {
            onSearch(query, caseSensitive, 1)
        }
        ChromeButton(ChromeIcon.CLOSE, "Close find", onClick = onClose)
    }
}

package dev.shulhi.rex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay

/**
 * Floating frosted-glass prompt dialog for Rex `rex.ui.input` and `rex.ui.pick`
 * (`client_prompt_requested` -> `client.reply`).
 */
@Composable
internal fun RexPromptDialog(
    prompt: RexPromptRequest,
    actionTitle: String,
    hazeState: HazeState? = null,
    onSubmitText: (String) -> Unit,
    onSubmitIds: (List<String>) -> Unit,
    onCancel: () -> Unit,
) {
    LaunchedEffect(prompt.callId) {
        delay(prompt.timeoutMs)
        onCancel()
    }
    FloatingGlassPanel(hazeState, onClose = onCancel) { dismiss ->
        val colors = MaterialTheme.colorScheme
        // Header
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val badge = actionTitle.ifBlank { prompt.action }
                if (badge.isNotBlank() && !badge.equals(prompt.title, ignoreCase = true)) {
                    Text(
                        badge.uppercase(),
                        style = SettingsType.detail.copy(letterSpacing = .6.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    prompt.title,
                    style = SettingsType.row,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ChromeButton(ChromeIcon.CLOSE, "Cancel prompt", onClick = dismiss)
        }
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = .4f))

        if (prompt.kind == "input") {
            RexInputPromptBody(
                prompt = prompt,
                onSubmit = onSubmitText,
                onCancel = dismiss,
            )
        } else {
            RexPickPromptBody(
                prompt = prompt,
                onSubmitText = onSubmitText,
                onSubmitIds = onSubmitIds,
                onCancel = dismiss,
            )
        }
    }
}

@Composable
private fun RexInputPromptBody(
    prompt: RexPromptRequest,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var text by remember(prompt.callId) { mutableStateOf(prompt.value) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(prompt.callId) {
        runCatching { focusRequester.requestFocus() }
    }
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        onCancel(); true
                    } else false
                },
            singleLine = true,
            placeholder = if (prompt.placeholder.isNotBlank()) ({ Text(prompt.placeholder) }) else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit(text) }),
            shape = RoundedCornerShape(12.dp),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onSubmit(text) }) {
                Text(prompt.confirm.ifBlank { "Submit" })
            }
        }
    }
}

@Composable
private fun RexPickPromptBody(
    prompt: RexPromptRequest,
    onSubmitText: (String) -> Unit,
    onSubmitIds: (List<String>) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var query by remember(prompt.callId) { mutableStateOf("") }
    val selectedIds = remember(prompt.callId) {
        mutableStateListOf<String>().apply {
            addAll(prompt.items.filter { it.selected }.map { it.id })
        }
    }
    val filtered = remember(prompt.items, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) prompt.items
        else prompt.items.filter { item ->
            item.title.lowercase().contains(q) ||
                item.subtitle.lowercase().contains(q) ||
                item.detail.lowercase().contains(q)
        }
    }
    var highlighted by remember(query, filtered.size) { mutableIntStateOf(if (filtered.isNotEmpty()) 0 else -1) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(prompt.callId) {
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(highlighted) {
        if (highlighted in filtered.indices) {
            listState.animateScrollToItem(highlighted)
        }
    }

    CommandPaletteSearchField(
        query = query,
        onQuery = { query = it },
        placeholder = prompt.placeholder.ifBlank { "Filter options…" },
        onSubmit = {
            val target = filtered.getOrNull(highlighted)
            when {
                prompt.multiple -> onSubmitIds(selectedIds.toList())
                target != null -> onSubmitIds(listOf(target.id))
                prompt.allowOther && query.isNotBlank() -> onSubmitText(query)
            }
        },
        onEscape = { if (query.isNotEmpty()) query = "" else onCancel() },
        onMoveSelection = { delta ->
            if (filtered.isNotEmpty()) {
                val base = if (highlighted < 0) 0 else highlighted
                highlighted = (base + delta).coerceIn(0, filtered.lastIndex)
            }
        },
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
    )
    HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = .35f))

    if (filtered.isEmpty() && !(prompt.allowOther && !prompt.multiple && query.isNotBlank())) {
        Text(
            "No matching choices",
            Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
            style = SettingsType.paneDetail,
            color = colors.onSurfaceVariant,
        )
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                val isSelected = item.id in selectedIds
                val isHighlighted = index == highlighted
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            when {
                                isHighlighted -> colors.primary.copy(alpha = .16f)
                                isSelected -> colors.primary.copy(alpha = .09f)
                                else -> Color.Transparent
                            },
                        )
                        .clickable(role = Role.Button) {
                            if (prompt.multiple) {
                                if (isSelected) selectedIds.remove(item.id) else selectedIds.add(item.id)
                            } else {
                                onSubmitIds(listOf(item.id))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (prompt.multiple) {
                        Box(
                            Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (isSelected) colors.primary else Color.Transparent)
                                .border(1.5.dp, if (isSelected) colors.primary else colors.outline, RoundedCornerShape(5.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                ChromeSymbol(ChromeIcon.CHECK, Modifier.size(13.dp), colors.onPrimary)
                            }
                        }
                    } else if (item.icon.isNotBlank()) {
                        ChromeSymbol(promptChromeIcon(item.icon), Modifier.size(17.dp), colors.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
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
                    if (item.detail.isNotBlank()) {
                        Text(
                            item.detail,
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (prompt.allowOther && !prompt.multiple && query.isNotBlank()) {
                item(key = "rex:pick:other") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { onSubmitText(query) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ChromeSymbol(ChromeIcon.ADD, Modifier.size(17.dp), colors.primary)
                        Text(
                            "Use \"$query\"",
                            style = SettingsType.row,
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (prompt.multiple) {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = .35f))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "${selectedIds.size} selected",
                style = SettingsType.detail,
                color = colors.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text("Cancel") }
                Spacer(Modifier.width(6.dp))
                Button(onClick = { onSubmitIds(selectedIds.toList()) }) {
                    Text(prompt.confirm.ifBlank { "Done" })
                }
            }
        }
    }
}

private fun promptChromeIcon(name: String): ChromeIcon = when (name.lowercase()) {
    "terminal", "code" -> ChromeIcon.KEYBOARD
    "server", "database", "globe" -> ChromeIcon.SERVER
    "folder", "document", "package" -> ChromeIcon.FILE
    "gear" -> ChromeIcon.SETTINGS
    "plus" -> ChromeIcon.ADD
    "link" -> ChromeIcon.POINTER
    "branch" -> ChromeIcon.SPLIT
    else -> ChromeIcon.MORE
}

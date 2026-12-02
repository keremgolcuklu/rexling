package dev.shulhi.rex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.chrisbanes.haze.HazeState

private enum class ToolbarPaletteTab(val label: String) {
    KEYS("Keys"),
    SHORTCUTS("Ctrl shortcuts"),
    COMMANDS("Custom"),
}

@Composable internal fun KeyboardToolbarSheet(
    keys: List<ToolbarEntry>,
    onSave: (List<ToolbarEntry>) -> Unit,
    onClose: () -> Unit,
    controlItems: List<ControlShortcut> = ControlShortcutConfig.defaults,
    customCommands: List<CustomPaletteCommand> = emptyList(),
    hazeState: HazeState? = null,
    onBack: (() -> Unit)? = null,
) {
    var encoded by rememberSaveable { mutableStateOf(ToolbarLayout.encode(keys)) }
    val draft = ToolbarLayout.decode(encoded)
    val latestDraft by rememberUpdatedState(draft)
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var paletteTab by rememberSaveable { mutableStateOf(ToolbarPaletteTab.KEYS) }
    var addingCombo by remember { mutableStateOf(false) }
    var dragged by remember { mutableStateOf<ToolbarEntry?>(null) }
    var fromToolbar by remember { mutableStateOf(false) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var toolbarBounds by remember { mutableStateOf(Rect.Zero) }
    var paletteBounds by remember { mutableStateOf(Rect.Zero) }
    val slotBounds = remember { mutableMapOf<String, Rect>() }
    val availableBounds = remember { mutableMapOf<String, Rect>() }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val toolbarScroll = rememberScrollState()

    val availableEntries = remember(paletteTab, controlItems, customCommands) {
        when (paletteTab) {
            ToolbarPaletteTab.KEYS -> ToolbarKey.entries.map { ToolbarEntry.Builtin(it) }
            ToolbarPaletteTab.SHORTCUTS -> controlItems.map { ToolbarEntry.fromShortcut(it) }
            ToolbarPaletteTab.COMMANDS -> customCommands.map { ToolbarEntry.fromCommand(it) }
        }
    }
    val latestAvailable by rememberUpdatedState(availableEntries)

    fun update(value: List<ToolbarEntry>) {
        encoded = ToolbarLayout.encode(value)
        selected = selected.coerceIn(0, (value.size - 1).coerceAtLeast(0))
    }

    fun targetIndex(): Int {
        val slots = latestDraft.mapIndexedNotNull { index, entry -> slotBounds[entry.id]?.let { index to it } }
        val last = slots.lastOrNull()
        val draggedId = dragged?.id
        if (draggedId != null && latestDraft.none { it.id == draggedId } && latestDraft.size < ToolbarLayout.MAX_KEYS && last != null &&
            (if (rtl) pointer.x < last.second.center.x else pointer.x > last.second.center.x)
        ) return latestDraft.size
        return slots.minByOrNull { (_, bounds) -> kotlin.math.abs(pointer.x - bounds.center.x) }?.first ?: 0
    }

    val overToolbar = dragged != null && toolbarBounds.contains(pointer)
    val overPalette = dragged != null && paletteBounds.contains(pointer)

    SettingsDrawer("Keyboard toolbar", "Close keyboard toolbar", onClose, hazeState, onBack = onBack, fixed = true, backDescription = "Back to settings") {
        Box(
            Modifier.fillMaxWidth().onGloballyPositioned { origin = it.boundsInRoot().topLeft }
                .pointerInput(Unit) {
                    detectTabDrag(
                        start = { position ->
                            val root = position + origin
                            val current = latestDraft
                            val used = current.firstOrNull { slotBounds[it.id]?.contains(root) == true }
                            val currentIds = current.mapTo(hashSetOf()) { it.id }
                            val available = if (paletteBounds.contains(root)) {
                                latestAvailable.firstOrNull { it.id !in currentIds && availableBounds[it.id]?.contains(root) == true }
                            } else null
                            val item = used ?: available
                            if (item == null) false else { dragged = item; fromToolbar = used != null; pointer = root; true }
                        },
                        move = { delta -> pointer += delta },
                        end = {
                            val item = dragged
                            if (item != null) {
                                val current = latestDraft
                                if (toolbarBounds.contains(pointer)) {
                                    val target = targetIndex()
                                    val result = ToolbarLayout.drop(current, item, target)
                                    update(result)
                                    selected = result.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                } else if (fromToolbar && paletteBounds.contains(pointer)) {
                                    update(current.filterNot { it.id == item.id })
                                }
                            }
                            dragged = null
                        },
                        cancel = { dragged = null },
                    )
                },
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 660.dp)
                    .padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Add buttons, Cmd key, or pinned shortcuts (up to ${ToolbarLayout.MAX_KEYS}). Toolbars with more than 7 buttons scroll horizontally.",
                    style = SettingsType.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Your toolbar · ${draft.size}",
                        Modifier.weight(1f),
                        style = SettingsType.section,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (dragged == null && draft.isNotEmpty()) {
                        if (selected > 0) {
                            TextButton(
                                onClick = { update(ToolbarLayout.move(draft, selected, -1)); selected-- },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp),
                            ) { Text("←", style = SettingsType.detail) }
                        }
                        if (selected < draft.lastIndex) {
                            TextButton(
                                onClick = { update(ToolbarLayout.move(draft, selected, 1)); selected++ },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp),
                            ) { Text("→", style = SettingsType.detail) }
                        }
                        TextButton(
                            onClick = { update(draft.filterIndexed { index, _ -> index != selected }) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp),
                        ) { Text("Remove", style = SettingsType.detail) }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(48.dp).onGloballyPositioned { toolbarBounds = it.boundsInRoot() }
                        .semantics { contentDescription = "Your toolbar drop area" },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (draft.isEmpty()) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Tap or drag buttons below to add", style = SettingsType.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val scrollable = draft.size > 7
                        Row(
                            Modifier.weight(1f).fillMaxHeight()
                                .then(if (scrollable) Modifier.horizontalScroll(toolbarScroll) else Modifier),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            draft.forEachIndexed { index, item ->
                                key(item.id) {
                                    DisposableEffect(item.id) { onDispose { slotBounds.remove(item.id) } }
                                    val highlighted = if (dragged != null) overToolbar && targetIndex() == index else index == selected
                                    val slotMod = if (scrollable) Modifier.widthIn(min = 48.dp) else Modifier.weight(1f)
                                    Box(
                                        slotMod.height(40.dp).onGloballyPositioned { slotBounds[item.id] = it.boundsInRoot() }
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                            .border(
                                                if (highlighted) 1.dp else 0.dp,
                                                if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = .5f) else androidx.compose.ui.graphics.Color.Transparent,
                                                RoundedCornerShape(11.dp),
                                            )
                                            .graphicsLayer { alpha = if (dragged?.id == item.id) .3f else 1f }
                                            .clickable(role = Role.Tab) { selected = index }
                                            .padding(horizontal = if (item.icon == null) 6.dp else 0.dp)
                                            .semantics {
                                                contentDescription = "Toolbar slot ${index + 1}: ${item.label}"
                                                this.selected = index == selected
                                                customActions = buildList {
                                                    if (index > 0) add(CustomAccessibilityAction("Move left") { update(ToolbarLayout.move(draft, index, -1)); selected = index - 1; true })
                                                    if (index < draft.lastIndex) add(CustomAccessibilityAction("Move right") { update(ToolbarLayout.move(draft, index, 1)); selected = index + 1; true })
                                                    add(CustomAccessibilityAction("Remove from toolbar") { update(draft.filterNot { it.id == item.id }); true })
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) { ToolbarButtonFace(item) }
                                }
                            }
                        }
                    }
                    ChromeSymbol(ChromeIcon.KEYBOARD, Modifier.padding(horizontal = 6.dp).size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PreferenceSegments(
                    ToolbarPaletteTab.entries,
                    paletteTab,
                    { it.label },
                    showCheck = false,
                    onSelect = { paletteTab = it },
                )
                val usedIds = remember(draft) { draft.mapTo(hashSetOf()) { it.id } }
                val remaining = remember(availableEntries, usedIds) { availableEntries.filter { it.id !in usedIds } }
                if (remaining.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 96.dp)
                            .onGloballyPositioned { paletteBounds = it.boundsInRoot() }
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (overPalette && fromToolbar) MaterialTheme.colorScheme.errorContainer.copy(alpha = .4f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (paletteTab == ToolbarPaletteTab.COMMANDS && customCommands.isEmpty())
                                "Add custom commands from Command Palette → Manage custom commands…"
                            else "All items in this section are on your toolbar.",
                            Modifier.padding(16.dp),
                            style = SettingsType.detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 96.dp, max = 240.dp)
                            .onGloballyPositioned { paletteBounds = it.boundsInRoot() }
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (overPalette && fromToolbar) MaterialTheme.colorScheme.errorContainer.copy(alpha = .4f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f))
                            .semantics { contentDescription = "Available toolbar buttons" },
                        contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(remaining, key = { it.id }) { item ->
                            DisposableEffect(item.id) { onDispose { availableBounds.remove(item.id) } }
                            Column(
                                Modifier.height(56.dp).onGloballyPositioned { availableBounds[item.id] = it.boundsInRoot() }
                                    .clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = .6f))
                                    .graphicsLayer { alpha = if (dragged?.id == item.id) .3f else 1f }
                                    .clickable(role = Role.Button) {
                                        val result = if (draft.size < ToolbarLayout.MAX_KEYS) draft + item
                                        else ToolbarLayout.assign(draft, selected, item)
                                        update(result)
                                        selected = result.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                    }
                                    .padding(horizontal = 4.dp)
                                    .semantics { contentDescription = "Available button: ${item.label}" },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                val icon = item.icon
                                if (icon != null) ChromeSymbol(icon, Modifier.size(19.dp), MaterialTheme.colorScheme.primary)
                                Text(item.label, style = SettingsType.detail, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { addingCombo = true }, enabled = draft.size < ToolbarLayout.MAX_KEYS) {
                            Text("+ New shortcut", style = SettingsType.detail)
                        }
                        TextButton(onClick = { update(ToolbarLayout.defaults) }) { Text("Reset", style = SettingsType.detail) }
                    }
                    Button(onClick = { onSave(draft); onClose() }) { Text("Save", style = SettingsType.row) }
                }
            }
            dragged?.let { item ->
                Box(
                    Modifier.size(44.dp).graphicsLayer {
                        translationX = pointer.x - origin.x - with(density) { 22.dp.toPx() }
                        translationY = pointer.y - origin.y - with(density) { 22.dp.toPx() }
                        shadowElevation = with(density) { 6.dp.toPx() }
                        shape = RoundedCornerShape(11.dp)
                        clip = true
                    }.zIndex(10f).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { ToolbarButtonFace(item) }
            }
        }
    }
    if (addingCombo) {
        ToolbarShortcutBuilderDialog(
            onAdd = { combo ->
                val result = if (draft.size < ToolbarLayout.MAX_KEYS) draft + combo else ToolbarLayout.assign(draft, selected, combo)
                update(result)
                selected = result.indexOfFirst { it.id == combo.id }.coerceAtLeast(0)
                addingCombo = false
            },
            onDismiss = { addingCombo = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ToolbarShortcutBuilderDialog(
    onAdd: (ToolbarEntry.PinnedCombo) -> Unit,
    onDismiss: () -> Unit,
) {
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var shift by remember { mutableStateOf(true) }
    var cmd by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("enter") }
    var customName by remember { mutableStateOf("") }
    val namedKeys = listOf(
        "enter" to "Enter", "tab" to "Tab", "esc" to "Esc", " " to "Space",
        "backspace" to "Bksp", "delete" to "Del", "up" to "↑", "down" to "↓", "left" to "←", "right" to "→",
    )
    val preview = customName.trim().ifBlank { ToolbarEntry.formatComboLabel(key, ctrl, alt, shift, cmd) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New toolbar shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Modifiers", style = SettingsType.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = ctrl, onClick = { ctrl = !ctrl }, label = { Text("Ctrl") })
                    FilterChip(selected = alt, onClick = { alt = !alt }, label = { Text("Alt") })
                    FilterChip(selected = shift, onClick = { shift = !shift }, label = { Text("Shift") })
                    FilterChip(selected = cmd, onClick = { cmd = !cmd }, label = { Text("Cmd") })
                }
                Text("Key (pick one or type a letter/symbol)", style = SettingsType.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((id, label) in namedKeys) {
                        FilterChip(selected = key == id, onClick = { key = id }, label = { Text(label) })
                    }
                }
                OutlinedTextField(
                    value = if (namedKeys.any { it.first == key }) "" else key,
                    onValueChange = { text ->
                        val trimmed = text.takeLast(1)
                        if (trimmed.isNotEmpty()) key = trimmed
                    },
                    label = { Text("Or custom key (e.g. k, p, /)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Button label (optional)") },
                    placeholder = { Text(preview) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = key.isNotEmpty(), onClick = {
                onAdd(ToolbarEntry.PinnedCombo(customName.trim(), key, ctrl = ctrl, alt = alt, shift = shift, cmd = cmd))
            }) { Text("Add $preview") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable private fun ToolbarButtonFace(item: ToolbarEntry) {
    val icon = item.icon
    if (icon != null) ChromeSymbol(icon, Modifier.size(20.dp))
    else Text(item.label, style = SettingsType.detail, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

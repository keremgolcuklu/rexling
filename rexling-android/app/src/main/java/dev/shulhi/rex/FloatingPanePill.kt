package dev.shulhi.rex

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Rex iOS-style centered floating glass pane switcher for the active tab.
 * When the active tab has 1 pane, renders only the centered (+) split button;
 * when it has 2+ panes, renders the compact icon pill alongside (+).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FloatingPanePill(
    panes: List<BlockItem>,
    selectedId: String,
    enabled: Boolean,
    programs: Map<String, ProgramIdentity>,
    titles: Map<String, String>,
    workingBlocks: Set<String>,
    progress: Map<String, TerminalProgress>,
    unreadPanes: Map<String, Int>,
    animateWorking: Boolean,
    onSelect: (String) -> Unit,
    onSplit: (PaneSplit, String) -> Unit,
    onClose: (BlockItem) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val pillBg = colors.surfaceContainerHigh.copy(alpha = if (dark) 0.84f else 0.92f)
    val pillBorder = colors.onSurface.copy(alpha = if (dark) 0.14f else 0.10f)
    val list = rememberLazyListState()
    val index = panes.indexOfFirst { it.id == selectedId }
    var menuId by remember { mutableStateOf<String?>(null) }
    val markerHeight = 2.dp
    val markerBottom = 2.dp

    val latestSelect by rememberUpdatedState(onSelect)
    val latestPanes by rememberUpdatedState(panes)
    val latestSelectedId by rememberUpdatedState(selectedId)

    LaunchedEffect(selectedId, index) {
        if (index >= 0 && panes.size > 1) list.animateScrollToItem(index)
    }

    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .height(38.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val threshold = 28.dp.toPx()
                var total = 0f
                var switched = false
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f; switched = false },
                    onHorizontalDrag = { change, dragAmount ->
                        val current = latestPanes
                        if (current.size > 1 && !list.canScrollForward && !list.canScrollBackward) {
                            change.consume()
                            total += dragAmount
                            if (!switched && abs(total) >= threshold) {
                                val curIdx = current.indexOfFirst { it.id == latestSelectedId }.coerceAtLeast(0)
                                val step = if (total < 0f) 1 else -1
                                val next = current[Math.floorMod(curIdx + step, current.size)]
                                switched = true
                                latestSelect(next.id)
                            }
                        }
                    },
                    onDragEnd = { total = 0f; switched = false },
                    onDragCancel = { total = 0f; switched = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (panes.size > 1) {
                Box(
                    Modifier
                        .widthIn(max = 280.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                        .border(0.75.dp, pillBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                ) {
                    LazyRow(
                        Modifier.wrapContentWidth().fillMaxHeight().clipToBounds().semantics { contentDescription = "Panes" },
                        state = list,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(panes, key = { _, p -> p.id }) { i, pane ->
                            val active = pane.id == selectedId
                            val program = programs[pane.id] ?: ProgramIdentity.Loading
                            val title = program.paneTitle(pane.label, titles[pane.id].orEmpty()).ifBlank { "Pane ${i + 1}" }
                            val paneProgress = progress[pane.id]
                            val indicatorColor = terminalProgressColor(paneProgress)
                            val busy = pane.id in workingBlocks || paneProgress?.busy == true
                            val breathe = active && animateWorking && if (paneProgress != null) paneProgress.busy && paneProgress.percent == null else busy
                            val workPhase = rememberWorkingPhase(breathe)
                            val unread = unreadPanes[pane.id] ?: 0
                            val iconInset = (36.dp - programStackPaintedWidth(1)) / 2
                            val slotBg = if (active) colors.onSurface.copy(alpha = if (dark) 0.16f else 0.10f) else Color.Transparent

                            Box {
                                Box(
                                    Modifier
                                        .height(32.dp)
                                        .width(42.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(slotBg)
                                        .drawWithContent {
                                            drawContent()
                                            if (active && (paneProgress != null || breathe)) {
                                                val pad = 10.dp.toPx()
                                                val bar = Size((size.width - pad * 2).coerceAtLeast(0f), markerHeight.toPx())
                                                val origin = Offset(pad, size.height - bar.height - markerBottom.toPx())
                                                val brightness = if (breathe) workingBarBrightness(workPhase.value) else 1f
                                                drawTabMarker(indicatorColor, origin, bar, paneProgress?.percent, brightness)
                                            }
                                        }
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Pane $title, ${program.label}"
                                            selected = active
                                            if (unread > 0) stateDescription = "$unread new activity items"
                                        }
                                        .combinedClickable(
                                            enabled = enabled,
                                            role = Role.Tab,
                                            onLongClickLabel = "Pane options",
                                            onLongClick = { menuId = pane.id },
                                            onClick = { onSelect(pane.id) },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box {
                                        ProgramStack(listOf(program), 0, fixedSlot = true)
                                        if (unread > 0) {
                                            Box(
                                                Modifier
                                                    .offset(x = 32.dp - iconInset, y = (-.5).dp)
                                                    .size(8.dp)
                                                    .border(1.5.dp, colors.background, CircleShape)
                                                    .background(colors.primary, CircleShape),
                                            )
                                        }
                                    }
                                }
                                DropdownMenu(
                                    expanded = menuId == pane.id,
                                    onDismissRequest = { menuId = null },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = colors.surface,
                                    tonalElevation = 0.dp,
                                ) {
                                    TerminalMenuItem("Split right", ChromeIcon.SPLIT_RIGHT, enabled = enabled) {
                                        menuId = null; onSplit(PaneSplit.RIGHT, pane.id)
                                    }
                                    TerminalMenuItem("Split below", ChromeIcon.SPLIT_BELOW, enabled = enabled) {
                                        menuId = null; onSplit(PaneSplit.BELOW, pane.id)
                                    }
                                    TerminalMenuItem("Close pane", ChromeIcon.CLOSE, enabled = enabled) {
                                        menuId = null; onClose(pane)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val splitTarget = selectedId.ifBlank { panes.firstOrNull()?.id.orEmpty() }
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(0.75.dp, pillBorder, CircleShape)
                    .clickable(enabled = enabled && splitTarget.isNotBlank(), role = Role.Button) {
                        onSplit(PaneSplit.RIGHT, splitTarget)
                    }
                    .semantics { contentDescription = "Split pane" },
                contentAlignment = Alignment.Center,
            ) {
                ChromeSymbol(ChromeIcon.ADD, Modifier.size(18.dp), colors.onSurface.copy(alpha = if (enabled && splitTarget.isNotBlank()) .85f else .3f))
            }
        }
    }
}

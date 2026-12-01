package dev.shulhi.rex

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

internal object TabOverviewLayout {
    internal fun columnsForWidth(widthDp: Dp): Int = when {
        widthDp >= 860.dp -> 4
        widthDp >= 520.dp -> 3
        else -> 2
    }
}

/**
 * Full-screen Rex iOS-style Tab Overview:
 * - Top bar: (X) close, active tab icon + title/session, (+) new tab / (...) menu
 * - Body: HorizontalPager swiping across the current host's sessions (2-col grid or large single card,
 *   with icon + title cleanly below each preview card)
 * - Footer: centered [Host] selector pill, current session name, and session page dots.
 */
@Composable internal fun TabOverviewSheet(
    activeServer: ServerProfile,
    servers: List<ServerProfile>,
    sessionTargets: List<SessionTarget>,
    currentSessionKey: String,
    sessionLabel: String,
    activeTitle: String,
    activePrograms: List<ProgramIdentity>,
    activePaneIndex: Int,
    windows: List<WindowItem>,
    selectedWindow: String,
    programs: Map<String, ProgramIdentity>,
    titles: Map<String, String>,
    directories: Map<String, String>,
    workingBlocks: Set<String>,
    tabAttention: Map<String, Int>,
    tabPrograms: (WindowItem) -> List<ProgramIdentity>,
    selectedPane: (WindowItem) -> Int,
    frameForBlock: (String) -> TerminalScreen?,
    enabled: Boolean,
    canCreateTab: Boolean,
    onSelectTab: (String) -> Unit,
    onSelectSession: (String) -> Unit,
    onSelectServer: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewSession: () -> Unit,
    onCloseTab: (WindowItem) -> Unit,
    onOpenList: () -> Unit,
    onOpenServers: () -> Unit,
    onDismiss: () -> Unit,
) {
    val close by rememberUpdatedState(onDismiss)
    var closing by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(closing) {
        progress.animateTo(if (closing) 0f else 1f, tween(if (closing) 130 else 180))
        if (closing) close()
    }
    val dismiss: () -> Unit = { closing = true }
    fun dispatch(action: () -> Unit) {
        dismiss()
        action()
    }
    val immersive = LocalImmersiveStatusBar.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val palette = LocalTerminalPalette.current
    val glassBg = colors.onSurface.copy(alpha = if (dark) 0.11f else 0.06f)
    val glassBorder = colors.onSurface.copy(alpha = if (dark) 0.16f else 0.10f)

    val hostSessions = remember(sessionTargets, activeServer.id) {
        sessionTargets.filter { it.server.id == activeServer.id }
    }
    val activeSessionIdx = remember(hostSessions, currentSessionKey) {
        hostSessions.indexOfFirst { it.key == currentSessionKey }.coerceAtLeast(0)
    }
    val pageCount = hostSessions.size.coerceAtLeast(1)
    val pagerState = key(activeServer.id, hostSessions.map { it.key }) {
        rememberPagerState(initialPage = activeSessionIdx.coerceIn(0, pageCount - 1), pageCount = { pageCount })
    }
    val latestSelectSession by rememberUpdatedState(onSelectSession)
    val latestCurrentKey by rememberUpdatedState(currentSessionKey)

    LaunchedEffect(activeSessionIdx, pageCount) {
        if (!pagerState.isScrollInProgress && pagerState.currentPage != activeSessionIdx && activeSessionIdx in 0 until pageCount) {
            pagerState.animateScrollToPage(activeSessionIdx)
        }
    }
    LaunchedEffect(pagerState, hostSessions) {
        snapshotFlow { pagerState.settledPage }.distinctUntilChanged().drop(1).collect { page ->
            val target = hostSessions.getOrNull(page)
            if (target != null && target.key != latestCurrentKey) {
                latestSelectSession(target.key)
            }
        }
    }

    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler(onBack = dismiss)
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let {
                it.setDimAmount(0f)
                WindowCompat.getInsetsController(it, it.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
        LaunchedEffect(dialogWindow, immersive) { dialogWindow?.applyImmersiveStatusBar(immersive) }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value },
            color = colors.background,
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    // Top bar matched pixel-for-pixel to SessionHeader so ( < ) cross-fades cleanly into ( X )
                    val currentPageSession = hostSessions.getOrNull(pagerState.currentPage)?.session?.label
                        ?: sessionLabel.ifBlank { activeServer.label }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .padding(start = 10.dp, end = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(glassBg)
                                .border(0.5.dp, glassBorder, CircleShape)
                                .clickable(role = Role.Button, onClick = dismiss)
                                .semantics { contentDescription = "Close tab overview" },
                            contentAlignment = Alignment.Center,
                        ) {
                            ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(16.dp), colors.onSurface)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.width(42.dp).height(36.dp), contentAlignment = Alignment.Center) {
                            ProgramStack(activePrograms, activePaneIndex, framed = true, fixedSlot = true)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(
                            Modifier.weight(1f).padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                activeTitle.ifBlank { "Tab overview" },
                                style = SettingsType.paneTitle.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp,
                                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                                ),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ServerGlyph(activeServer.icon, Modifier.size(12.dp), colors.primary)
                                Text(
                                    "${activeServer.label} · $currentPageSession",
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    letterSpacing = 0.sp,
                                    style = androidx.compose.ui.text.TextStyle(
                                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                ChromeSymbol(ChromeIcon.CHEVRON, Modifier.size(10.dp), colors.onSurfaceVariant.copy(alpha = 0.7f))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        var moreMenu by remember { mutableStateOf(false) }
                        Box {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(glassBg)
                                    .border(0.5.dp, glassBorder, CircleShape)
                                    .clickable(role = Role.Button) { moreMenu = true }
                                    .semantics { contentDescription = "Overview options" },
                                contentAlignment = Alignment.Center,
                            ) {
                                ChromeSymbol(ChromeIcon.MORE, Modifier.size(18.dp), colors.onSurface)
                            }
                            DropdownMenu(
                                expanded = moreMenu,
                                onDismissRequest = { moreMenu = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = colors.surface,
                                tonalElevation = 0.dp,
                            ) {
                                if (canCreateTab) {
                                    TerminalMenuItem("New tab", ChromeIcon.ADD, enabled = true) {
                                        moreMenu = false; dispatch(onNewTab)
                                    }
                                }
                                TerminalMenuItem("New session", ChromeIcon.SESSIONS, enabled = enabled) {
                                    moreMenu = false; dispatch(onNewSession)
                                }
                                TerminalMenuItem("Manage tabs", ChromeIcon.SPLIT, enabled = true) {
                                    moreMenu = false; dispatch(onOpenList)
                                }
                            }
                        }
                    }

                    // Horizontal session pager
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val s = .96f + .04f * progress.value
                                scaleX = s
                                scaleY = s
                            },
                        beyondViewportPageCount = 1,
                    ) { page ->
                        val pageTarget = hostSessions.getOrNull(page)
                        val isLoadedSession = pageTarget == null || pageTarget.key == currentSessionKey
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val columns = TabOverviewLayout.columnsForWidth(maxWidth)
                            if (!isLoadedSession) {
                                // Adjacent session card while swiping / switching
                                val detail = pageTarget?.detail
                                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                    Column(
                                        Modifier
                                            .widthIn(max = 300.dp)
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button) {
                                                pageTarget?.let { latestSelectSession(it.key) }
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(0.84f)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(Color(palette.background))
                                                .border(1.dp, glassBorder, RoundedCornerShape(20.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                ProgramIcon(ProgramIdentity.Terminal, Modifier.size(34.dp))
                                                Text(
                                                    pageTarget?.session?.label.orEmpty(),
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color(palette.foreground),
                                                )
                                                if (detail != null) {
                                                    Text(
                                                        "${detail.tabs} tab${if (detail.tabs == 1) "" else "s"} · ${detail.panes} pane${if (detail.panes == 1) "" else "s"}",
                                                        fontSize = 12.sp,
                                                        color = Color(palette.foreground).copy(alpha = 0.6f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (windows.isEmpty()) {
                                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                                    Text("No open tabs.", style = SettingsType.paneDetail, color = colors.onSurfaceVariant)
                                }
                            } else if (windows.size == 1) {
                                // Rex iOS single-tab hero card
                                val tab = windows.first()
                                val activeBlock = tab.blocks.getOrNull(selectedPane(tab)) ?: tab.blocks.firstOrNull()
                                val program = programs[activeBlock?.id] ?: ProgramIdentity.Loading
                                val tabTitle = program.tabTitle(
                                    tab.label,
                                    activeBlock?.label.orEmpty(),
                                    1,
                                    titles[activeBlock?.id].orEmpty(),
                                )
                                Box(
                                    Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(Modifier.widthIn(max = 310.dp).fillMaxWidth()) {
                                        TabOverviewCard(
                                            title = tabTitle,
                                            directory = directories[activeBlock?.id].orEmpty(),
                                            program = program,
                                            tabPrograms = tabPrograms(tab),
                                            paneIndex = selectedPane(tab),
                                            paneCount = tab.blocks.size,
                                            selected = tab.id == selectedWindow,
                                            working = tab.blocks.any { it.id in workingBlocks },
                                            unread = (tabAttention[tab.id] ?: 0) > 0,
                                            screen = activeBlock?.id?.let(frameForBlock),
                                            palette = palette,
                                            aspectRatio = 0.68f,
                                            enabled = enabled,
                                            onSelect = { dispatch { onSelectTab(tab.id) } },
                                            onClose = { dispatch { onCloseTab(tab) } },
                                        )
                                    }
                                }
                            } else {
                                // Rex iOS 2-column (or 3/4 on wide screens) card grid
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(columns),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(18.dp),
                                ) {
                                    itemsIndexed(windows, key = { _, tab -> tab.id }) { index, tab ->
                                        val activeBlock = tab.blocks.getOrNull(selectedPane(tab)) ?: tab.blocks.firstOrNull()
                                        val program = programs[activeBlock?.id] ?: ProgramIdentity.Loading
                                        val tabTitle = program.tabTitle(
                                            tab.label,
                                            activeBlock?.label.orEmpty(),
                                            index + 1,
                                            titles[activeBlock?.id].orEmpty(),
                                        )
                                        TabOverviewCard(
                                            title = tabTitle,
                                            directory = directories[activeBlock?.id].orEmpty(),
                                            program = program,
                                            tabPrograms = tabPrograms(tab),
                                            paneIndex = selectedPane(tab),
                                            paneCount = tab.blocks.size,
                                            selected = tab.id == selectedWindow,
                                            working = tab.blocks.any { it.id in workingBlocks },
                                            unread = (tabAttention[tab.id] ?: 0) > 0,
                                            screen = activeBlock?.id?.let(frameForBlock),
                                            palette = palette,
                                            aspectRatio = 0.72f,
                                            enabled = enabled,
                                            onSelect = { dispatch { onSelectTab(tab.id) } },
                                            onClose = { dispatch { onCloseTab(tab) } },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Rex iOS footer: [Host selector pill] + session name + session page dots
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        var hostPicker by remember { mutableStateOf(false) }
                        Box {
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(glassBg)
                                    .border(0.75.dp, glassBorder, RoundedCornerShape(999.dp))
                                    .clickable(role = Role.Button) { hostPicker = true }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ServerGlyph(activeServer.icon, Modifier.size(16.dp), colors.onSurface)
                                Text(
                                    activeServer.label.ifBlank { "Host" },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                ChromeSymbol(ChromeIcon.CHEVRON, Modifier.size(12.dp), colors.onSurfaceVariant)
                            }
                            DropdownMenu(
                                expanded = hostPicker,
                                onDismissRequest = { hostPicker = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = colors.surface,
                                tonalElevation = 0.dp,
                            ) {
                                for (srv in servers) {
                                    TerminalMenuItem(
                                        srv.label,
                                        if (srv.id == activeServer.id) ChromeIcon.CHECK else ChromeIcon.SERVER,
                                        enabled = true,
                                    ) {
                                        hostPicker = false
                                        if (srv.id != activeServer.id) onSelectServer(srv.id)
                                    }
                                }
                                TerminalMenuItem("Manage servers…", ChromeIcon.SETTINGS, enabled = true) {
                                    hostPicker = false
                                    dispatch(onOpenServers)
                                }
                            }
                        }
                        Text(
                            hostSessions.getOrNull(pagerState.currentPage)?.session?.label
                                ?: sessionLabel.ifBlank { "Session" },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (hostSessions.size > 1) {
                            PositionDots(pagerState.currentPage, hostSessions.size, Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun TabOverviewCard(
    title: String,
    directory: String,
    program: ProgramIdentity,
    tabPrograms: List<ProgramIdentity>,
    paneIndex: Int,
    paneCount: Int,
    selected: Boolean,
    working: Boolean,
    unread: Boolean,
    screen: TerminalScreen?,
    palette: TerminalPalette,
    aspectRatio: Float,
    enabled: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val cardShape = RoundedCornerShape(18.dp)
    val borderColor = if (selected) {
        if (dark) Color.White.copy(alpha = 0.85f) else colors.primary
    } else {
        colors.outlineVariant.copy(alpha = if (dark) .35f else .6f)
    }
    val borderWidth = if (selected) 2.dp else 0.75.dp
    var cardMenu by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onLongClickLabel = "Tab options",
                    onLongClick = { cardMenu = true },
                    onClick = onSelect,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
                    .clip(cardShape)
                    .background(Color(palette.background))
                    .border(borderWidth, borderColor, cardShape),
            ) {
                Box(Modifier.fillMaxSize().padding(8.dp)) {
                    if (screen != null && screen.lines.isNotEmpty()) {
                        TerminalThumbnailCanvas(screen, palette, Modifier.fillMaxSize())
                    } else {
                        Column(
                            Modifier.fillMaxSize().padding(8.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ProgramIcon(program, Modifier.size(30.dp))
                            if (directory.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    directory,
                                    style = SettingsType.detail.copy(fontSize = 11.sp),
                                    color = Color(palette.foreground).copy(alpha = .55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (working) {
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.5.dp).background(colors.primary))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProgramStack(tabPrograms, paneIndex, framed = false, fixedSlot = false)
                Text(
                    title,
                    modifier = Modifier.weight(1f),
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (unread) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(colors.primary))
                }
            }
        }
        DropdownMenu(
            expanded = cardMenu,
            onDismissRequest = { cardMenu = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = colors.surface,
            tonalElevation = 0.dp,
        ) {
            TerminalMenuItem("Close tab", ChromeIcon.CLOSE, enabled = enabled) {
                cardMenu = false
                onClose()
            }
        }
    }
}

@Composable private fun TerminalThumbnailCanvas(
    screen: TerminalScreen,
    palette: TerminalPalette,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
        }
    }
    val bgPaint = remember { Paint() }
    Canvas(modifier) {
        val visibleRows = screen.rows.coerceIn(1, 32)
        val visibleCols = screen.columns.coerceIn(1, 140)
        val cellH = (size.height / visibleRows).coerceAtLeast(3f * density)
        val cellW = (size.width / visibleCols).coerceAtLeast(1.8f * density)
        val rowsToDraw = (size.height / cellH).toInt().coerceAtMost(screen.lines.size)
        textPaint.textSize = (cellH * 0.82f).coerceIn(5f, 22f)
        val baselineOffset = -textPaint.fontMetrics.ascent
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            for (y in 0 until rowsToDraw) {
                val cells = screen.lines[y]
                val rowTop = y * cellH
                for (cell in cells) {
                    if (cell.width == 0 || cell.x >= visibleCols) continue
                    val left = cell.x * cellW
                    val right = ((cell.x + cell.width) * cellW).coerceAtMost(size.width)
                    if (left >= size.width) break
                    val bg = resolveCellBg(cell, palette)
                    if (bg != palette.background) {
                        bgPaint.color = bg
                        native.drawRect(left, rowTop, right, rowTop + cellH, bgPaint)
                    }
                    if (cell.text.isNotEmpty() && cell.text != " ") {
                        textPaint.color = resolveCellFg(cell, palette)
                        native.drawText(cell.text, left, rowTop + baselineOffset, textPaint)
                    }
                }
            }
            val cx = screen.cursorX
            val cy = screen.cursorY
            if (cx != null && cy != null && cy in 0 until rowsToDraw && cx in 0 until visibleCols) {
                bgPaint.color = (palette.accent and 0xffffff) or (0xaa shl 24)
                native.drawRect(cx * cellW, cy * cellH, (cx + 1) * cellW, (cy + 1) * cellH, bgPaint)
            }
        }
    }
}

private fun resolveCellFg(cell: TerminalCell, palette: TerminalPalette): Int {
    val attrs = cell.attributes
    val inverse = (attrs and 8) != 0
    return if (inverse) rawCellBg(cell, palette, attrs) else rawCellFg(cell, palette, attrs)
}

private fun resolveCellBg(cell: TerminalCell, palette: TerminalPalette): Int {
    val attrs = cell.attributes
    val inverse = (attrs and 8) != 0
    return if (inverse) rawCellFg(cell, palette, attrs) else rawCellBg(cell, palette, attrs)
}

private fun rawCellFg(cell: TerminalCell, palette: TerminalPalette, attrs: Int): Int = when {
    (attrs and (1 shl 7)) != 0 -> palette.foreground
    (attrs and (1 shl 9)) != 0 -> palette.ansi.getOrElse((attrs ushr 11) and 0xff) { cell.foreground }
    else -> cell.foreground
}

private fun rawCellBg(cell: TerminalCell, palette: TerminalPalette, attrs: Int): Int = when {
    (attrs and (1 shl 8)) != 0 -> palette.background
    (attrs and (1 shl 10)) != 0 -> palette.ansi.getOrElse((attrs ushr 19) and 0xff) { cell.background }
    else -> cell.background
}

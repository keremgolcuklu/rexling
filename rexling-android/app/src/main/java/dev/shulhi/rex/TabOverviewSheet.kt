package dev.shulhi.rex

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.chrisbanes.haze.HazeState

internal object TabOverviewLayout {
    internal fun columnsForWidth(widthDp: Dp): Int = when {
        widthDp >= 860.dp -> 4
        widthDp >= 520.dp -> 3
        else -> 2
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun TabOverviewSheet(
    sessionLabel: String,
    windows: List<WindowItem>,
    selectedWindow: String,
    programs: Map<String, ProgramIdentity>,
    titles: Map<String, String>,
    directories: Map<String, String>,
    workingBlocks: Set<String>,
    tabAttention: Map<String, Int>,
    selectedPane: (WindowItem) -> Int,
    frameForBlock: (String) -> TerminalScreen?,
    enabled: Boolean,
    canCreateTab: Boolean,
    onSelectTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onCloseTab: (WindowItem) -> Unit,
    onOpenList: () -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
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
    val scrim = BottomSheetDefaults.ScrimColor
    val immersive = LocalImmersiveStatusBar.current
    val shape = RoundedCornerShape(22.dp)
    val dark = MaterialTheme.colorScheme.surface.luminance() <= .5f
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) .14f else .10f)
    val frost = Modifier.drawerFrost(hazeState, shape)
    val palette = LocalTerminalPalette.current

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
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let {
                it.setDimAmount(0f)
                WindowCompat.getInsetsController(it, it.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
        LaunchedEffect(window, immersive) { window?.applyImmersiveStatusBar(immersive) }
        Box(
            Modifier.fillMaxSize()
                .drawBehind { drawRect(scrim.copy(alpha = scrim.alpha * .8f * progress.value)) }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismiss,
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                BoxWithConstraints(
                    Modifier
                        .widthIn(max = 980.dp)
                        .fillMaxWidth()
                        .heightIn(max = 720.dp)
                        .graphicsLayer {
                            val p = progress.value
                            alpha = p
                            val s = .95f + .05f * p
                            scaleX = s
                            scaleY = s
                        }
                        .shadow(20.dp, shape, clip = false)
                        .clip(shape)
                        .then(frost)
                        .border(1.dp, borderColor, shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    val colors = MaterialTheme.colorScheme
                    val columns = TabOverviewLayout.columnsForWidth(maxWidth)
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    "Tab overview",
                                    style = SettingsType.row,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    listOfNotNull(
                                        sessionLabel.takeIf { it.isNotBlank() },
                                        "${windows.size} tab${if (windows.size == 1) "" else "s"}",
                                    ).joinToString(" · "),
                                    style = SettingsType.detail,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { dispatch(onOpenList) }) {
                                Text("Manage", style = SettingsType.detail, fontWeight = FontWeight.SemiBold)
                            }
                            if (canCreateTab) {
                                ChromeButton(ChromeIcon.ADD, "New tab") { dispatch(onNewTab) }
                            }
                            ChromeButton(ChromeIcon.CLOSE, "Close tab overview", onClick = dismiss)
                        }
                        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = .4f))
                        if (windows.isEmpty()) {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("No open tabs.", style = SettingsType.paneDetail, color = colors.onSurfaceVariant)
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                    val directory = directories[activeBlock?.id].orEmpty()
                                    val isWorking = tab.blocks.any { it.id in workingBlocks }
                                    val unreadCount = tabAttention[tab.id] ?: 0
                                    val screen = activeBlock?.id?.let(frameForBlock)
                                    TabOverviewCard(
                                        title = tabTitle,
                                        directory = directory,
                                        program = program,
                                        paneCount = tab.blocks.size,
                                        selected = tab.id == selectedWindow,
                                        working = isWorking,
                                        unread = unreadCount > 0,
                                        screen = screen,
                                        palette = palette,
                                        enabled = enabled,
                                        onSelect = { dispatch { onSelectTab(tab.id) } },
                                        onClose = { dispatch { onCloseTab(tab) } },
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

@Composable private fun TabOverviewCard(
    title: String,
    directory: String,
    program: ProgramIdentity,
    paneCount: Int,
    selected: Boolean,
    working: Boolean,
    unread: Boolean,
    screen: TerminalScreen?,
    palette: TerminalPalette,
    enabled: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(14.dp)
    val borderColor = if (selected) colors.primary else colors.outlineVariant.copy(alpha = .55f)
    val borderWidth = if (selected) 2.dp else 1.dp
    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Color(palette.background))
            .border(borderWidth, borderColor, cardShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onSelect),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.surfaceVariant.copy(alpha = if (selected) .78f else .52f))
                .padding(start = 8.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box {
                ProgramIcon(program, Modifier.size(18.dp))
                if (unread) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 2.dp, y = (-2).dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = SettingsType.detail,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (paneCount > 1) {
                Text(
                    paneCount.toString(),
                    Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.surface.copy(alpha = .65f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    style = SettingsType.detail.copy(fontSize = 10.sp),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(enabled = enabled, role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(13.dp), colors.onSurfaceVariant)
            }
        }
        if (working) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(colors.primary))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.22f)
                .background(Color(palette.background))
                .padding(6.dp),
        ) {
            if (screen != null && screen.lines.isNotEmpty()) {
                TerminalThumbnailCanvas(screen, palette, Modifier.fillMaxSize())
            } else {
                Column(
                    Modifier.fillMaxSize().padding(6.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ProgramIcon(program, Modifier.size(26.dp))
                    if (directory.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            directory,
                            style = SettingsType.detail.copy(fontSize = 10.sp),
                            color = Color(palette.foreground).copy(alpha = .55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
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
                    val (fg, bg) = resolveCellColors(cell, palette)
                    if (bg != palette.background) {
                        bgPaint.color = bg
                        native.drawRect(left, rowTop, right, rowTop + cellH, bgPaint)
                    }
                    if (cell.text.isNotEmpty() && cell.text != " ") {
                        textPaint.color = fg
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

private fun resolveCellColors(cell: TerminalCell, palette: TerminalPalette): Pair<Int, Int> {
    val defaultFg = (cell.attributes and (1 shl 7)) != 0
    val defaultBg = (cell.attributes and (1 shl 8)) != 0
    val fgPalette = (cell.attributes and (1 shl 9)) != 0
    val bgPalette = (cell.attributes and (1 shl 10)) != 0
    val inverse = (cell.attributes and 8) != 0
    val fg = when {
        defaultFg -> palette.foreground
        fgPalette -> palette.ansi.getOrElse((cell.attributes ushr 11) and 0xff) { cell.foreground }
        else -> cell.foreground
    }
    val bg = when {
        defaultBg -> palette.background
        bgPalette -> palette.ansi.getOrElse((cell.attributes ushr 19) and 0xff) { cell.background }
        else -> cell.background
    }
    return if (inverse) bg to fg else fg to bg
}

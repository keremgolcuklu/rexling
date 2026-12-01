package dev.shulhi.rex

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.chrisbanes.haze.HazeState

internal data class TerminalDrawerAction(
    val label: String,
    val icon: ChromeIcon,
    val enabled: Boolean = true,
    val opensDrawer: Boolean = false,
    val run: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun FloatingGlassPanel(
    hazeState: HazeState?,
    onClose: () -> Unit,
    content: @Composable ColumnScope.(() -> Unit) -> Unit,
) {
    val close by rememberUpdatedState(onClose)
    var closing by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(closing) {
        progress.animateTo(if (closing) 0f else 1f, tween(if (closing) 120 else 170))
        if (closing) close()
    }
    val dismiss: () -> Unit = { closing = true }
    val scrim = BottomSheetDefaults.ScrimColor
    val immersive = LocalImmersiveStatusBar.current
    val shape = RoundedCornerShape(20.dp)
    val dark = MaterialTheme.colorScheme.surface.luminance() <= .5f
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) .14f else .10f)
    val slidePx = with(LocalDensity.current) { 8.dp.toPx() }
    val frost = Modifier.drawerFrost(hazeState, shape)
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
                .drawBehind { drawRect(scrim.copy(alpha = scrim.alpha * .75f * progress.value)) }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismiss,
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Column(
                    Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .graphicsLayer {
                            val p = progress.value
                            alpha = p
                            val s = .96f + .04f * p
                            scaleX = s
                            scaleY = s
                            translationY = -slidePx * (1f - p)
                        }
                        .shadow(18.dp, shape, clip = false)
                        .clip(shape)
                        .then(frost)
                        .border(1.dp, borderColor, shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    content(dismiss)
                }
            }
        }
    }
}

@Composable internal fun TerminalActionsDrawer(
    title: String,
    subtitle: String,
    status: String,
    dimensions: Pair<Int, Int>?,
    controlled: Boolean,
    ownership: (() -> Unit)?,
    @Suppress("UNUSED_PARAMETER") quickActions: List<TerminalDrawerAction>,
    @Suppress("UNUSED_PARAMETER") actions: List<TerminalDrawerAction>,
    onPreferences: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onClosePane: (() -> Unit)?,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
    showProgramResume: Boolean = false,
    programResume: ProgramResumeStatus? = null,
    transportLabel: String = "",
    rttMs: Int? = null,
    reconnectCount: Int = 0,
    onDiagnostics: (() -> Unit)? = null,
    paletteItems: List<CommandPaletteItem> = emptyList(),
    recentIds: List<String> = emptyList(),
    onExecuted: (String) -> Unit = {},
    autoFocusSearch: Boolean = false,
) {
    var query by remember { mutableStateOf("") }
    val searching = query.isNotBlank()
    val visibleItems = remember(paletteItems, query, recentIds) {
        CommandPaletteSearch.filter(paletteItems, query, recentIds)
    }
    var selectedIndex by remember(query, visibleItems.size) { mutableIntStateOf(if (searching) 0 else -1) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex in visibleItems.indices) {
            listState.animateScrollToItem(selectedIndex)
        }
    }
    FloatingGlassPanel(hazeState, onDismiss) { dismiss ->
        fun dispatch(action: () -> Unit) {
            dismiss()
            action()
        }
        val colors = MaterialTheme.colorScheme
        CommandPaletteSearchField(
            query = query,
            onQuery = { query = it },
            onSubmit = {
                val target = visibleItems.getOrNull(if (selectedIndex in visibleItems.indices) selectedIndex else 0)
                if (target != null) {
                    onExecuted(target.id)
                    dispatch(target.run)
                }
            },
            onEscape = { if (query.isNotEmpty()) query = "" else dismiss() },
            onMoveSelection = { delta ->
                if (visibleItems.isNotEmpty()) {
                    val base = if (selectedIndex < 0) (if (delta > 0) -1 else visibleItems.size) else selectedIndex
                    selectedIndex = (base + delta).coerceIn(0, visibleItems.lastIndex)
                }
            },
            trailing = {
                ChromeButton(ChromeIcon.SETTINGS, "Preferences") { dispatch(onPreferences) }
                if (query.isEmpty()) {
                    ChromeButton(ChromeIcon.CLOSE, "Close terminal menu", onClick = dismiss)
                }
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        )
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = .4f))
        if (!searching) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        listOfNotNull(title.takeIf { it.isNotBlank() }, subtitle.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = SettingsType.detail,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            status,
                            Modifier.alignByBaseline(),
                            style = SettingsType.detail,
                            color = if (controlled) colors.primary else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        dimensions?.let { (columns, rows) ->
                            Text(
                                "$columns × $rows",
                                Modifier.alignByBaseline(),
                                style = SettingsType.detail,
                                fontFamily = MonoUi,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (transportLabel.isNotBlank() || rttMs != null) {
                            val qualityColor = when {
                                rttMs == null -> colors.onSurfaceVariant
                                rttMs < 80 -> Color(0xFF4CAF50)
                                rttMs <= 250 -> Color(0xFFFFC107)
                                else -> colors.error
                            }
                            val qualityText = buildString {
                                if (transportLabel.isNotBlank()) append(transportLabel)
                                if (rttMs != null) {
                                    if (isNotEmpty()) append(" · ")
                                    append("${rttMs}ms")
                                }
                                if (reconnectCount > 0) {
                                    append(" · ↻$reconnectCount")
                                }
                            }
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .then(if (onDiagnostics != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) { onDiagnostics() } else Modifier)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .background(qualityColor, androidx.compose.foundation.shape.CircleShape),
                                )
                                Text(
                                    qualityText,
                                    style = SettingsType.detail,
                                    fontFamily = MonoUi,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (ownership != null) {
                    TextButton(onClick = { dispatch(ownership) }) {
                        Text(
                            if (controlled) "Release" else "Take control",
                            style = SettingsType.detail,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = .28f))
        }
        if (visibleItems.isEmpty()) {
            Text(
                "No matching commands.",
                Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                style = SettingsType.paneDetail,
                color = colors.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                itemsIndexed(visibleItems, key = { _, item -> item.id }) { index, item ->
                    val showHeader = !searching && (index == 0 || visibleItems[index - 1].category != item.category)
                    if (showHeader) {
                        Text(
                            item.category.label.uppercase(),
                            Modifier.padding(
                                start = 12.dp,
                                end = 12.dp,
                                top = if (index == 0) 2.dp else 10.dp,
                                bottom = 4.dp,
                            ),
                            style = SettingsType.detail.copy(letterSpacing = .6.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    CommandPaletteRow(
                        item = item,
                        query = query,
                        selected = index == selectedIndex,
                        showCategory = searching,
                    ) {
                        onExecuted(item.id)
                        dispatch(item.run)
                    }
                }
                if (!searching && showProgramResume) {
                    item(key = "info:program-resume") {
                        HorizontalDivider(
                            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            color = colors.onSurface.copy(alpha = .08f),
                        )
                        ProgramResumeRow(programResume)
                    }
                }
            }
        }
    }
}

@Composable private fun ProgramResumeRow(status: ProgramResumeStatus?) {
    val colors = MaterialTheme.colorScheme
    val text = when (status?.state) {
        "ready" -> "Ready to resume"
        "blocked" -> "Can’t resume"
        "none" -> "No resume record"
        "notSelected" -> "No program selected to resume"
        "unavailable" -> "Status unavailable"
        else -> "Checking…"
    }
    val reason = if (status?.state == "blocked") when (status.reason) {
        "no_rule" -> "No matching resume rule"
        "dir_not_allowed" -> "Working directory is outside the rule"
        "flag_not_listed" -> "A launch flag is outside the rule"
        "flag_value", "flags_differ" -> "Launch flags don’t match the rule"
        "program_differs" -> "The resume command names a different program"
        "wrapped" -> "The program runs inside a wrapper"
        "launch_unreadable" -> "Rex couldn’t read the launch arguments"
        "config_incomplete" -> "Rex couldn’t load its configuration"
        else -> "Rex didn’t trust the resume command"
    } else null
    val detail = listOfNotNull(status?.program?.takeIf { it.isNotBlank() }, text, reason).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val ready = status?.state == "ready"
        ChromeSymbol(if (ready) ChromeIcon.CHECK else ChromeIcon.REFRESH, Modifier.size(18.dp),
            if (ready) colors.primary else colors.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("Program resume", style = SettingsType.row, color = colors.onSurface)
            Text(detail, style = SettingsType.detail, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

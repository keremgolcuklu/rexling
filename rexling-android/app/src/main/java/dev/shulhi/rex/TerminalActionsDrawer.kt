package dev.shulhi.rex

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
@Composable private fun FloatingGlassPanel(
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
    val slidePx = with(LocalDensity.current) { 10.dp.toPx() }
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
            contentAlignment = Alignment.TopCenter,
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Column(
                    Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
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
    quickActions: List<TerminalDrawerAction>,
    actions: List<TerminalDrawerAction>,
    onPreferences: () -> Unit,
    onClosePane: (() -> Unit)?,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
    showProgramResume: Boolean = false,
    programResume: ProgramResumeStatus? = null,
    paletteItems: List<CommandPaletteItem> = emptyList(),
    autoFocusSearch: Boolean = false,
) {
    var query by remember { mutableStateOf("") }
    val searchResults = remember(paletteItems, query) {
        if (query.isBlank()) emptyList() else CommandPaletteSearch.filter(paletteItems, query)
    }
    var selectedIndex by remember(query, searchResults.size) { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(selectedIndex) {
        if (searchResults.isNotEmpty() && selectedIndex in searchResults.indices) {
            listState.animateScrollToItem(selectedIndex)
        }
    }
    FloatingGlassPanel(hazeState, onDismiss) { dismiss ->
        fun dispatch(action: () -> Unit) {
            dismiss()
            action()
        }
        val colors = MaterialTheme.colorScheme
        if (paletteItems.isNotEmpty()) {
            CommandPaletteSearchField(
                query = query,
                onQuery = { query = it },
                onSubmit = { searchResults.getOrNull(selectedIndex)?.let { dispatch(it.run) } },
                onEscape = { if (query.isNotEmpty()) query = "" else dismiss() },
                onMoveSelection = { delta ->
                    if (searchResults.isNotEmpty()) {
                        selectedIndex = (selectedIndex + delta).coerceIn(0, searchResults.lastIndex)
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
        }
        if (query.isNotBlank()) {
            if (searchResults.isEmpty()) {
                Text(
                    "No matching commands.",
                    Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                    style = SettingsType.paneDetail,
                    color = colors.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 420.dp)
                        .padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    itemsIndexed(searchResults, key = { _, item -> item.id }) { index, item ->
                        CommandPaletteRow(
                            item = item,
                            query = query,
                            selected = index == selectedIndex,
                        ) { dispatch(item.run) }
                    }
                }
            }
        } else {
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        }
                    }
                    if (ownership != null) {
                        TextButton(onClick = { dispatch(ownership) }) {
                            Text(if (controlled) "Release" else "Take control", style = SettingsType.detail, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (action in quickActions) {
                        SettingsCard(Modifier.weight(1f).fillMaxHeight()) {
                            val tint = if (action.enabled) colors.onSurface else colors.onSurface.copy(alpha = .38f)
                            Column(
                                Modifier.fillMaxSize().clickable(enabled = action.enabled, role = Role.Button) { dispatch(action.run) }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            ) {
                                ChromeSymbol(action.icon, Modifier.size(19.dp), tint)
                                Text(action.label, style = SettingsType.detail, color = tint, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                SettingsCard {
                    Column(Modifier.fillMaxWidth()) {
                        if (showProgramResume) {
                            ProgramResumeRow(programResume)
                            if (actions.isNotEmpty()) SettingsDivider()
                        }
                        actions.forEachIndexed { index, action ->
                            if (index > 0) SettingsDivider()
                            TerminalDrawerRow(action) { dispatch(action.run) }
                        }
                    }
                }
                if (onClosePane != null) {
                    SettingsCard {
                        TerminalDrawerRow(TerminalDrawerAction("Close pane", ChromeIcon.CLOSE, run = onClosePane), destructive = true) {
                            dispatch(onClosePane)
                        }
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
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val ready = status?.state == "ready"
        ChromeSymbol(if (ready) ChromeIcon.CHECK else ChromeIcon.REFRESH, Modifier.size(19.dp),
            if (ready) colors.primary else colors.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text("Program resume", style = SettingsType.row)
            Text(detail, style = SettingsType.detail, color = colors.onSurfaceVariant)
        }
    }
}

@Composable private fun TerminalDrawerRow(action: TerminalDrawerAction, destructive: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = when {
        !action.enabled -> colors.onSurface.copy(alpha = .38f)
        destructive -> colors.error
        else -> colors.onSurface
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(enabled = action.enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChromeSymbol(action.icon, Modifier.size(19.dp), if (destructive || !action.enabled) tint else colors.onSurfaceVariant)
        Text(action.label, Modifier.weight(1f), style = SettingsType.row, color = tint)
        if (action.opensDrawer) ChromeSymbol(ChromeIcon.CHEVRON, Modifier.size(16.dp).rotate(-90f), colors.onSurfaceVariant)
    }
}

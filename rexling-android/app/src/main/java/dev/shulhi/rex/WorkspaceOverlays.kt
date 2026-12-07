package dev.shulhi.rex

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState

@Composable
internal fun WorkspaceQuickMenuButton(
    ready: Boolean,
    displayedSession: String,
    chosen: String,
    currentBlock: BlockItem?,
    window: WindowItem?,
    windowsNotEmpty: Boolean,
    hasScreen: Boolean,
    connectedCount: Int,
    floatingTabBar: Boolean,
    sideTabs: Boolean,
    elsewhereAttention: Int,
    manualUnreadWindows: Set<String>,
    onToggleManualUnread: (String) -> Unit,
    onSplit: (PaneSplit) -> Unit,
    onClosePane: (BlockItem) -> Unit,
    onNewTab: () -> Unit,
    onRenameTab: (WindowItem) -> Unit,
    onCloseTab: (WindowItem) -> Unit,
    onOpenQuickSwitcher: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTabOverview: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    var quickMenu by remember { mutableStateOf(false) }
    val canMutate = ready && displayedSession.isNotBlank()
    Box {
        Box(
            Modifier
                .padding(end = 6.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.onSurface.copy(alpha = if (dark) 0.10f else 0.06f))
                .border(0.5.dp, colors.onSurface.copy(alpha = if (dark) 0.14f else 0.10f), CircleShape)
                .clickable(role = Role.Button) { quickMenu = true }
                .semantics { contentDescription = "Terminal menu" },
            contentAlignment = Alignment.Center,
        ) {
            ChromeSymbol(ChromeIcon.MORE, Modifier.size(18.dp), colors.onSurface)
            if (floatingTabBar && !sideTabs && elsewhereAttention > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-5).dp, y = 5.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                )
            }
        }
        DropdownMenu(
            expanded = quickMenu,
            onDismissRequest = { quickMenu = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = colors.surface,
            tonalElevation = 0.dp,
        ) {
            TerminalMenuItem("Go to Anything…", ChromeIcon.SEARCH, enabled = true) {
                quickMenu = false; onOpenQuickSwitcher()
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant.copy(alpha = 0.35f))
            TerminalMenuItem("Split right", ChromeIcon.SPLIT_RIGHT, enabled = canMutate && chosen.isNotBlank()) {
                quickMenu = false; onSplit(PaneSplit.RIGHT)
            }
            TerminalMenuItem("Split below", ChromeIcon.SPLIT_BELOW, enabled = canMutate && chosen.isNotBlank()) {
                quickMenu = false; onSplit(PaneSplit.BELOW)
            }
            if (currentBlock != null) {
                TerminalMenuItem("Close pane", ChromeIcon.CLOSE, enabled = canMutate) {
                    quickMenu = false; onClosePane(currentBlock)
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant.copy(alpha = 0.35f))
            TerminalMenuItem("New tab", ChromeIcon.ADD, enabled = canMutate) {
                quickMenu = false; onNewTab()
            }
            if (window != null) {
                TerminalMenuItem("Rename tab", ChromeIcon.EDIT, enabled = canMutate) {
                    quickMenu = false; onRenameTab(window)
                }
                val marked = window.id in manualUnreadWindows
                TerminalMenuItem(if (marked) "Mark as read" else "Mark as unread", ChromeIcon.EYE, enabled = canMutate) {
                    quickMenu = false; onToggleManualUnread(window.id)
                }
                TerminalMenuItem("Close tab", ChromeIcon.DELETE, enabled = canMutate) {
                    quickMenu = false; onCloseTab(window)
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant.copy(alpha = 0.35f))
            TerminalMenuItem("Find in terminal", ChromeIcon.SEARCH, enabled = hasScreen) {
                quickMenu = false; onOpenSearch()
            }
            TerminalMenuItem("Tab overview", ChromeIcon.SPLIT, enabled = windowsNotEmpty) {
                quickMenu = false; onOpenTabOverview()
            }
            TerminalMenuItem(
                if (elsewhereAttention > 0) "Activity ($elsewhereAttention)" else "Activity",
                ChromeIcon.EYE,
                enabled = connectedCount > 0,
            ) {
                quickMenu = false; onOpenActivity()
            }
            TerminalMenuItem("Command palette", ChromeIcon.CMD, enabled = true) {
                quickMenu = false; onOpenCommandPalette()
            }
            TerminalMenuItem("Settings", ChromeIcon.SETTINGS, enabled = true) {
                quickMenu = false; onOpenSettings()
            }
        }
    }
}

@Composable
internal fun BoxScope.WorkspaceOverlays(
    model: RexModel,
    client: RexConnection,
    state: AppState,
    navigationPending: Boolean,
    displayedSession: String,
    chosen: String,
    paneTitle: String,
    carouselBlocks: List<BlockItem>,
    floatingNotEmpty: Boolean,
    tabLayout: TabBarLayout,
    ready: Boolean,
    controlled: Boolean,
    changingSession: Boolean,
    keyboardVisible: Boolean,
    workspaceBackdrop: Boolean,
    paneObscured: Boolean,
    paneAttention: Map<String, Int>,
    dismissedUndo: Long,
    onDismissUndo: (Long) -> Unit,
    activeTerminalNotification: TerminalDesktopNotification?,
    onDismissNotification: () -> Unit,
    composerOpen: Boolean,
    composerDraft: String,
    onComposerDraftChange: (String) -> Unit,
    onCloseComposer: () -> Unit,
    terminalSearchOpen: Boolean,
    onCloseSearch: () -> Unit,
    currentHeaderOverlap: () -> Int,
    terminalHaze: HazeState,
    onSelectPane: (String) -> Unit,
    onClosePane: (BlockItem) -> Unit,
    onAttachImage: () -> Unit,
    onAttachFile: () -> Unit,
    onPaste: () -> Unit,
    onToggleKeyboard: () -> Unit,
) {
    // Keep FloatingPanePill and PromptComposer floating as overlays outside WorkspaceBottomBar
    // so toggling them never resizes the terminal PTY (prevents SIGWINCH white flashes).
    AnimatedVisibility(
        visible = (state.connected || state.phase == "preview" || client.hasScreen) &&
            !tabLayout.side && model.floatingTabBar && !composerOpen && carouselBlocks.isNotEmpty(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .then(if (keyboardVisible) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)))
            .padding(bottom = if (model.toolbarWithKeyboardOnly && !keyboardVisible) 6.dp else 50.dp),
    ) {
        FloatingPanePill(
            panes = carouselBlocks,
            selectedId = chosen,
            enabled = state.connected && !state.creating && !changingSession,
            programs = state.programs,
            titles = state.titles,
            workingBlocks = state.workingBlocks,
            progress = state.terminalProgress,
            unreadPanes = paneAttention,
            animateWorking = !workspaceBackdrop,
            onSelect = onSelectPane,
            onSplit = { split, id -> client.createPane(split, id) },
            onClose = onClosePane,
        )
    }
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(
                bottom = when {
                    !state.connected -> 16.dp
                    tabLayout.side -> 58.dp
                    model.floatingTabBar && composerOpen -> 58.dp
                    floatingNotEmpty && !composerOpen -> 148.dp
                    else -> 104.dp
                },
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        model.images.state?.let { status ->
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.CenterEnd) {
                ImageUploadOverlay(status, model.images::retry, model.images::cancel, retryable = model.images.retryable, hazeState = terminalHaze)
            }
        }
        PromptComposer(
            visible = composerOpen && state.connected,
            paneTitle = paneTitle,
            text = composerDraft,
            onTextChange = onComposerDraftChange,
            canAttach = controlled && model.images.state == null,
            enabled = ready,
            onAttachImage = onAttachImage,
            onAttachFile = onAttachFile,
            onPaste = onPaste,
            onSend = { text ->
                if (!controlled) client.takeControl(showKeyboard = false)
                client.paste(text)
                client.type("\r")
                onComposerDraftChange("")
                onCloseComposer()
                if (model.hideKeyboardAfterSending && keyboardVisible) onToggleKeyboard()
            },
            onClose = onCloseComposer,
        )
    }
    UndoCloseBanner(
        close = state.undoClose?.takeIf { ready && !paneObscured && it.serial != dismissedUndo },
        onUndo = { client.undoClose(it) },
        onDismiss = onDismissUndo,
        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp)
            .padding(bottom = if (tabLayout.side || (model.floatingTabBar && composerOpen)) 66.dp else 108.dp),
    )
    val visibleNotification = activeTerminalNotification?.takeIf { !paneObscured }
    val canOpenNotification = visibleNotification != null && visibleNotification.session.isNotBlank() &&
        (visibleNotification.session != displayedSession || (visibleNotification.block.isNotBlank() && visibleNotification.block != chosen))
    TerminalNotificationBanner(
        notification = visibleNotification,
        serverLabel = model.activeServer.label,
        canOpen = canOpenNotification,
        onOpen = {
            visibleNotification?.let { client.openPane(it.session, it.block) }
            onDismissNotification()
        },
        onDismiss = onDismissNotification,
        modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, currentHeaderOverlap()) }.padding(horizontal = 12.dp, vertical = 10.dp),
    )
    if (terminalSearchOpen && client.hasScreen) {
        val searchScreen by client.terminal.collectAsState()
        TerminalSearchBar(
            search = state.search?.takeIf { it.block == chosen },
            onSearch = { q, cs, step -> client.search(q, cs, step) },
            onClose = onCloseSearch,
            alternateScreen = searchScreen?.alternateScreen == true,
            hazeState = terminalHaze,
            modifier = Modifier.align(Alignment.TopEnd).padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
    // Loading feedback must not resize the terminal grid during navigation.
    if (state.creating || navigationPending) {
        LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.dp))
    }
}

package dev.shulhi.rex

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.chrisbanes.haze.HazeState

@Composable
internal fun WorkspaceSheetsHost(
    model: RexModel,
    client: RexConnection,
    state: AppState,
    sheets: WorkspaceSheetState,
    context: Context,
    palette: TerminalPalette,
    windows: List<WindowItem>,
    window: WindowItem?,
    blocks: List<BlockItem>,
    activeWindowId: String,
    displayedSession: String,
    currentSessionKey: String,
    sessionLabel: String?,
    chosen: String,
    liveBlock: String,
    paneTitle: String,
    ready: Boolean,
    controlled: Boolean,
    allowFloatingOverlay: Boolean,
    tiles: List<PanePlacement>?,
    floating: List<BlockItem>,
    tabWidth: Pair<TabWidthClass, Int>,
    fontSize: Float,
    paneOrientation: PaneOrientation,
    activityBadges: ActivityBadges,
    paneLastActiveMs: () -> Map<String, Long>,
    customCommands: List<CustomPaletteCommand>,
    onCustomCommandsChange: (List<CustomPaletteCommand>) -> Unit,
    recentDirectories: List<String>,
    onRecentDirectoriesChange: (List<String>) -> Unit,
    workspaceHaze: HazeState,
    onOpenPane: (String) -> Unit,
    onClosePaneTarget: (BlockItem) -> TerminalCloseTarget,
    onCloseTabTarget: (WindowItem) -> TerminalCloseTarget,
    withUploadNetwork: (() -> Unit, () -> Unit) -> Unit,
    requestLocalNetwork: LocalNetworkRequest,
) {
    AnimatedVisibility(
        visible = sheets.homeOpen,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        DisposableEffect(model) {
            model.showPaneCatalog(true)
            model.refreshSessionDetails()
            onDispose { model.showPaneCatalog(false) }
        }
        WorkspaceHomeScreen(
            servers = model.servers,
            sessionTargets = model.sessionTargets,
            paneCatalogSources = model.paneCatalogSources,
            activeServerId = model.activeServerId,
            activeSessionKey = currentSessionKey,
            activeWindowId = activeWindowId,
            activeWindows = windows,
            activePanePrograms = client::tabPrograms,
            activeSelectedPane = client::tabPaneIndex,
            activeTitles = state.titles,
            activeDirectories = state.directories,
            activeWorkingBlocks = state.workingBlocks,
            tabAttention = activityBadges.tabs,
            sessionTabCache = model.sessionTabCache,
            activitySources = model.activitySources,
            activityUnreadCount = activityBadges.elsewhere,
            onSelectActiveWindow = { windowId ->
                client.selectWindow(windowId)
                sheets.homeOpen = false
            },
            onSelectSession = { sessionKey ->
                model.selectSessionTarget(sessionKey)
                sheets.homeOpen = false
            },
            onSelectCatalogPane = { target ->
                if (model.openCatalogPane(target)) sheets.homeOpen = false
            },
            onOpenActivityTarget = { target ->
                sheets.homeOpen = false
                model.openActivity(target)
            },
            onRefreshActivity = model::refreshActivity,
            onNewTabInSession = { target ->
                if (target.key == currentSessionKey) {
                    client.createTab()
                } else {
                    model.selectSessionTarget(target.key)
                }
                sheets.homeOpen = false
            },
            onNewSession = { sheets.newSession = true },
            onRenameSession = model::renameSession,
            onCloseSession = model::closeSession,
            onCloseActiveTab = { sheets.closeTarget = onCloseTabTarget(it) },
            onCloseSessionTab = { srv, sessionId, win -> model.closeSessionTab(srv.id, sessionId, win) },
            onCloseSessionPane = { srv, sessionId, blockId -> model.closeSessionPane(srv.id, sessionId, blockId) },
            onOpenServers = { sheets.servers = true },
            onOpenSettings = { sheets.preferencesOpen = true },
            onOpenCommandPalette = { sheets.openCommandPalette(focusSearch = true) },
            onRefresh = {
                model.refreshPaneCatalog()
                model.refreshSessionDetails()
            },
        )
    }

    state.activePrompt?.let { prompt ->
        val actionTitle = state.rexActions.firstOrNull { it.name == prompt.action }?.displayTitle.orEmpty()
        RexPromptDialog(
            prompt = prompt,
            actionTitle = actionTitle,
            hazeState = workspaceHaze,
            onSubmitText = { text -> client.replyPromptText(prompt.callId, text) },
            onSubmitIds = { ids -> client.replyPromptIds(prompt.callId, ids) },
            onCancel = { client.replyPromptCancelled(prompt.callId) },
        )
    }

    if (model.activityVisible) {
        ActivitySheet(
            model.activitySources,
            model::refreshActivity,
            { item -> sheets.homeOpen = false; model.openActivity(item) },
            onClose = { model.showActivity(false) },
            onSeen = model::markActivitySeen,
            onMarkAll = model::markAllActivitySeen,
            hazeState = workspaceHaze,
        )
    }

    NetworkPrompts()

    if (sheets.sshKeysSettings) {
        SshKeysSheet(
            onClose = { sheets.closeSubSheet { sheets.sshKeysSettings = false } },
            hazeState = workspaceHaze,
            onBack = sheets.backToPreferences { sheets.sshKeysSettings = false },
        )
    }
    if (sheets.networkSettings) {
        NetworkSheet(
            model.activeServer,
            state.connected,
            hazeState = workspaceHaze,
            backgroundConnectionMinutes = model.backgroundConnectionMinutes,
            onBackgroundConnectionMinutes = model::changeBackgroundConnectionMinutes,
            onBack = sheets.backToPreferences { sheets.networkSettings = false },
        ) { sheets.closeSubSheet { sheets.networkSettings = false } }
    }
    if (sheets.diagnosticsOpen) {
        val rows = model.hostDiagnostics()
        NetworkDiagnosticsDialog(
            activeHost = rows.firstOrNull { it.active },
            hosts = rows,
            networkAvailable = model.networkAvailable,
            onSelectHost = { model.connectServer(it) },
            onDismiss = { sheets.diagnosticsOpen = false },
            hazeState = workspaceHaze,
        )
    }
    if (sheets.preferencesOpen) {
        PreferencesSheet(
            { sheets.openSubSheetFromPreferences { sheets.appearance = true } },
            { sheets.openSubSheetFromPreferences { sheets.fontPicker = true } },
            { sheets.openSubSheetFromPreferences { sheets.alerts = true } },
            { sheets.openSubSheetFromPreferences { sheets.about = true } },
            onNetwork = { sheets.openSubSheetFromPreferences { sheets.networkSettings = true } },
            onSshKeys = { sheets.openSubSheetFromPreferences { sheets.sshKeysSettings = true } },
            onClose = { sheets.closeSubSheet { sheets.preferencesOpen = false } },
            shortcutGesture = model.shortcutGesture, onShortcutGesture = model::changeShortcutGesture,
            onNeovim = { sheets.openSubSheetFromPreferences { sheets.neovimSettings = true } },
            arrowJoystickEnabled = model.arrowJoystickEnabled, onArrowJoystick = model::changeArrowJoystick,
            enterSubmits = model.enterSubmits, onEnterSubmits = model::changeEnterSubmits,
            hideKeyboardAfterSending = model.hideKeyboardAfterSending, onHideKeyboardAfterSending = model::changeHideKeyboardAfterSending,
            separateSendAndNewline = model.separateSendAndNewline, onSeparateSendAndNewline = model::changeSeparateSendAndNewline,
            toolbarWithKeyboardOnly = model.toolbarWithKeyboardOnly, onToolbarWithKeyboardOnly = model::changeToolbarWithKeyboardOnly,
            toolbarSystemColors = model.toolbarSystemColors, onToolbarSystemColors = model::changeToolbarSystemColors,
            compactHeaderMode = model.compactHeaderMode, onCompactHeaderMode = model::changeCompactHeaderMode,
            immersiveStatusBar = model.immersiveStatusBar, onImmersiveStatusBar = model::changeImmersiveStatusBar,
            appZoomLevels = model.appZoomLevels, onAppZoom = model::changeAppZoom,
            terminalBellMode = model.terminalBellMode, onTerminalBellMode = model::changeTerminalBellMode,
            terminalBellSound = model.terminalBellSound, onTerminalBellSound = model::changeTerminalBellSound,
            floatingTabBar = model.floatingTabBar, onFloatingTabBar = model::changeFloatingTabBar,
            copyOnSelection = model.copyOnSelection, onCopyOnSelection = model::changeCopyOnSelection,
            playAnimationOnCopy = model.playAnimationOnCopy, onPlayAnimationOnCopy = model::changePlayAnimationOnCopy,
            roundedSelectionCorners = model.roundedSelectionCorners, onRoundedSelectionCorners = model::changeRoundedSelectionCorners,
            tintWithTheme = model.tintWithTheme, onTintWithTheme = model::changeTintWithTheme,
            fadeUnfocusedPanes = model.fadeUnfocusedPanes, onFadeUnfocusedPanes = model::changeFadeUnfocusedPanes,
            terminalPadding = model.terminalPadding, onTerminalPadding = model::changeTerminalPadding,
            terminalCursorStyle = model.terminalCursorStyle, onTerminalCursorStyle = model::changeTerminalCursorStyle,
            terminalCursorForceStyle = model.terminalCursorForceStyle, onTerminalCursorForceStyle = model::changeTerminalCursorForceStyle,
            terminalCursorBlinkSpeed = model.terminalCursorBlinkSpeed, onTerminalCursorBlinkSpeed = model::changeTerminalCursorBlinkSpeed,
            terminalCursorShader = model.terminalCursorShader, onTerminalCursorShader = model::changeTerminalCursorShader,
            terminalLineHeight = model.terminalLineHeight, onTerminalLineHeight = model::changeTerminalLineHeight,
            terminalFontFamily = model.terminalFontFamily, onTerminalFontFamily = model::changeTerminalFontFamily,
            terminalLigatures = model.terminalLigatures, onTerminalLigatures = model::changeTerminalLigatures,
            terminalSmoothScrolling = model.terminalSmoothScrolling, onTerminalSmoothScrolling = model::changeTerminalSmoothScrolling,
            matchProgramBackgrounds = model.matchProgramBackgrounds, onMatchProgramBackgrounds = model::changeMatchProgramBackgrounds,
            floatingNetworkDiagnostics = model.floatingNetworkDiagnostics, onFloatingNetworkDiagnostics = model::changeFloatingNetworkDiagnostics,
            appIcon = model.appIcon, onAppIcon = { model.changeAppIcon(context, it) },
            fontSize = fontSize, onFontSizeChange = { model.changeFontSize(tabWidth.first, it) },
            preferGeneratedTitles = model.preferGeneratedTitles, onPreferGeneratedTitles = model::changePreferGeneratedTitles,
            keyboardSuggestions = model.keyboardSuggestions, onKeyboardSuggestions = model::changeKeyboardSuggestions,
            keepKeyboardOpen = model.keepKeyboardOpen, onKeepKeyboardOpen = model::changeKeepKeyboardOpen,
            openKeyboardManually = model.openKeyboardManually, onOpenKeyboardManually = model::changeOpenKeyboardManually,
            keyboardToolbarUseSymbols = model.keyboardToolbarUseSymbols, onKeyboardToolbarUseSymbols = model::changeKeyboardToolbarUseSymbols,
            keyboardToolbarHaptics = model.keyboardToolbarHaptics, onKeyboardToolbarHaptics = model::changeKeyboardToolbarHaptics,
            appearance = model.appearance, onAppearanceChange = model::changeAppearance,
            themes = model.themes, lightTheme = model.theme(false), darkTheme = model.theme(true), onThemeSelect = model::chooseTheme,
            initialPage = sheets.preferencesPage, onPageChange = { sheets.preferencesPage = it },
            appearanceLabel = when (model.appearance) {
                Appearance.SYSTEM -> "Auto"
                Appearance.LIGHT -> "Light"
                Appearance.DARK -> "Dark"
            },
            themeName = model.theme(palette.dark).name,
            serverCount = model.servers.size,
            versionLabel = BuildConfig.VERSION_NAME,
            tabLayouts = model.tabLayouts, tabWidth = tabWidth, onTabLayout = model::changeTabLayout,
            paneLayouts = model.paneLayouts, paneOrientation = paneOrientation, onPaneLayout = model::changePaneLayout,
            codexTitleAttention = model.experimentalCodexAttention, onCodexTitleAttention = model::changeCodexAttention,
            minimizeFloatingPanes = model.minimizeFloatingPanes, onMinimizeFloatingPanes = model::changeMinimizeFloatingPanes,
            keepScreenAwake = model.keepScreenAwake, onKeepScreenAwake = model::changeKeepScreenAwake,
            onToolbar = { sheets.openSubSheetFromPreferences { sheets.toolbarSettings = true } },
            onControlItems = { sheets.openSubSheetFromPreferences { sheets.controlSettings = true } },
            hazeState = workspaceHaze,
        )
    }
    if (sheets.controlSettings) {
        ControlShortcutsSheet(
            model.controlItems, model::saveControlShortcuts,
            onClose = { sheets.closeSubSheet { sheets.controlSettings = false } },
            hazeState = workspaceHaze,
            onBack = sheets.backToPreferences { sheets.controlSettings = false },
        )
    }
    if (sheets.toolbarSettings) {
        KeyboardToolbarSheet(
            model.toolbarKeys, model::changeToolbar,
            onClose = { sheets.closeSubSheet { sheets.toolbarSettings = false } },
            controlItems = model.controlItems, customCommands = customCommands, hazeState = workspaceHaze,
            onBack = sheets.backToPreferences { sheets.toolbarSettings = false },
        )
    }
    if (sheets.neovimSettings) {
        NeovimShortcutsSheet(
            model.neovimShortcuts, model::saveNeovimShortcuts,
            onClose = { sheets.closeSubSheet { sheets.neovimSettings = false } },
            enabled = model.neovimShortcutsEnabled, onEnabled = model::enableNeovimShortcuts,
            layout = model.neovimShortcutLayout, onLayout = model::changeNeovimShortcutLayout,
            effect = model.neovimShortcutEffect, onEffect = model::changeNeovimShortcutEffect,
            hapticsEnabled = model.neovimShortcutHaptics, onHaptics = model::changeNeovimShortcutHaptics,
            hazeState = workspaceHaze,
            onBack = sheets.backToPreferences { sheets.neovimSettings = false },
        )
    }
    if (model.images.notice.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { model.images.notice = "" },
            title = { Text("File upload") },
            text = { Text(model.images.notice) },
            confirmButton = { TextButton(onClick = { model.images.notice = "" }) { Text("OK") } },
        )
    }
    FileDownloadDialogs(model.downloads) { action ->
        withUploadNetwork(action) { model.downloads.notice = "Allow local network access to download from this server." }
    }
    if (sheets.about) {
        AboutSheet(
            hazeState = workspaceHaze,
            hosts = model.hostDiagnostics(),
            debugSummary = buildString {
                appendLine("Active session: ${sessionLabel.orEmpty().ifBlank { "none" }}")
                client.screenDimensions?.let { (c, r) -> appendLine("Terminal grid: ${c}x${r}") }
                append("Font: ${model.terminalFontFamily.label}, Shader: ${model.terminalCursorShader.label}")
            },
            onBack = sheets.backToPreferences { sheets.about = false },
        ) { sheets.closeSubSheet { sheets.about = false } }
    }
    if (sheets.alerts) {
        BackgroundAlertsDialog(
            model,
            hazeState = workspaceHaze,
            onBack = sheets.backToPreferences { sheets.alerts = false },
        ) { sheets.closeSubSheet { sheets.alerts = false } }
    }
    if (sheets.forwards) {
        PortForwardSheet(
            model.forwardServers(),
            model.activeServerId,
            workspaceHaze,
            onClose = { sheets.forwards = false },
            onStart = { id ->
                val saved = PortForwards.items.firstOrNull { it.id == id }
                val target = model.forwardServers().firstOrNull { it.profile.id == saved?.serverId && it.profile.endpoint == saved.endpoint }
                if (saved != null && target != null && target.session.isNotBlank()) {
                    PortForwards.update(saved.copy(session = target.session, server = target.profile.label))
                }
                withUploadNetwork({ PortForwards.requestStart(context, id) }, {})
            },
            listeningPorts = state.listeningPorts,
            onRefreshListeningPorts = client::refreshListeningPorts,
        ) { target, host, port, local ->
            withUploadNetwork({ PortForwards.start(context, target.profile, target.session, host, port, local) }, {})
        }
    }
    if (sheets.servers) ServersSheet(model, hazeState = workspaceHaze, requestLocalNetwork = requestLocalNetwork) { sheets.servers = false }
    if (sheets.addServer) ServerEditor(
        null,
        onClose = { sheets.addServer = false },
        requestLocalNetwork = requestLocalNetwork,
        onSave = { label, url, icon -> model.saveServer(null, label, url, icon, onPermissionRequired = { requestLocalNetwork({}, {}) }) },
    )
    if (sheets.tabOverview) {
        TabOverviewSheet(
            activeServer = model.activeServer,
            servers = model.servers,
            sessionTargets = model.sessionTargets,
            currentSessionKey = currentSessionKey,
            sessionLabel = sessionLabel.orEmpty(),
            activeTitle = paneTitle,
            activeWorking = chosen in state.workingBlocks,
            activePrograms = blocks.map { state.programs[it.id] ?: ProgramIdentity.Loading },
            activePaneIndex = blocks.indexOfFirst { it.id == chosen }.coerceAtLeast(0),
            windows = windows,
            selectedWindow = window?.id.orEmpty(),
            programs = state.programs,
            titles = state.titles,
            directories = state.directories,
            workingBlocks = state.workingBlocks,
            tabAttention = activityBadges.tabs,
            tabPrograms = client::tabPrograms,
            selectedPane = client::tabPaneIndex,
            frameForBlock = { blockId -> if (blockId == liveBlock) client.terminal.value else client.paneFrames[blockId] },
            enabled = ready,
            canCreateTab = ready && state.selectedSession.isNotBlank(),
            onSelectTab = { client.selectWindow(it) },
            onSelectSession = { model.selectSessionTarget(it) },
            onSelectServer = { model.connectServer(it) },
            onNewTab = { client.createTab() },
            onNewSession = { sheets.newSession = true },
            onCloseTab = { sheets.closeTarget = onCloseTabTarget(it) },
            onOpenList = { sheets.picker = "tabs" },
            onOpenServers = { sheets.servers = true },
            onDismiss = { sheets.tabOverview = false },
        )
    }
    // One drawer for sessions, tabs and panes; each entry point opens it on its own page.
    if (sheets.picker == "sessions" || sheets.picker == "tabs" || sheets.picker == "panes") {
        TabPaneSwitcher(
            windows, window?.id.orEmpty(), chosen,
            state.programs, state.titles, state.directories, client::tabPaneIndex, ready,
            canCreateTab = ready && state.selectedSession.isNotBlank(),
            canCreatePane = ready && state.selectedSession.isNotBlank(),
            onTab = { sheets.picker = ""; client.selectWindow(it) },
            onPane = { sheets.picker = ""; onOpenPane(it) },
            onNewTab = { sheets.picker = ""; client.createTab() },
            onNewPane = { anchor, split ->
                sheets.picker = ""
                client.createPane(split, anchor, keepTiled = allowFloatingOverlay && tiles != null && floating.any { it.id == anchor })
            },
            onCloseTab = { sheets.picker = ""; sheets.closeTarget = onCloseTabTarget(it) },
            onClosePane = { sheets.picker = ""; sheets.closeTarget = onClosePaneTarget(it) },
            onClose = { sheets.picker = "" },
            initialPage = if (sheets.picker == "panes") 1 else 0,
            onMoveTab = client::moveTab,
            onMovePane = client::movePane,
            reorderKey = currentSessionKey,
            onRenameTab = { tab, label -> client.editTerminal(displayedSession, tab, tab, "rename_tab", label = label) },
            onRenamePane = { tab, id, label -> client.editTerminal(displayedSession, tab, id, "rename_pane", label = label) },
            onFloatPane = { tab, id -> client.editTerminal(displayedSession, tab, id, "float_pane") },
            onDockPane = { tab, id, anchor, split -> client.editTerminal(displayedSession, tab, id, "dock_pane", anchor = anchor, split = split) },
            error = state.error,
            hazeState = workspaceHaze,
            sessions = SwitcherSessions(
                model.sessionTargets.size,
                model.sessionTargets.firstOrNull { it.key == currentSessionKey }?.let { "${it.session.label} · ${it.server.label}" }.orEmpty(),
                onShown = model::refreshSessionDetails,
            ) {
                SessionsPage(
                    model.sessionTargets, currentSessionKey, model.lastSessionKey, ready,
                    model.closingSessionKey.ifBlank { model.renamingSessionKey }, model.sessionActionError,
                    model::closeSession, model::renameSession,
                    onSelect = { sheets.picker = ""; model.selectSessionTarget(it) },
                    onNew = { sheets.picker = ""; sheets.newSession = true },
                    allPanes = { back ->
                        DisposableEffect(model) {
                            model.showPaneCatalog(true)
                            onDispose { model.showPaneCatalog(false) }
                        }
                        AllPanesPage(model.paneCatalogSources, model.activeServerId, displayedSession, chosen, back, model::refreshPaneCatalog) { target ->
                            model.openCatalogPane(target).also { opened -> if (opened) sheets.picker = "" }
                        }
                    },
                )
            },
            openSessions = sheets.picker == "sessions",
            workingBlocks = state.workingBlocks,
            paneLastActiveMs = paneLastActiveMs(),
        )
    }
    sheets.dockFloatingPane?.let { id ->
        if (window != null && window.layout.any { it.id == id && it.floating && !it.minimized }) {
            DockPaneSheet(
                window, state.programs, state.titles, ready, workspaceHaze,
                onDock = { anchor, split -> client.editTerminal(displayedSession, window.id, id, "dock_pane", anchor = anchor, split = split) },
                onClose = { sheets.dockFloatingPane = null },
            )
        }
    }
    LaunchedEffect(window?.layout, sheets.dockFloatingPane) {
        if (window?.layout?.any { it.id == sheets.dockFloatingPane && it.floating && !it.minimized } != true) {
            sheets.dockFloatingPane = null
        }
    }
    sheets.closeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { sheets.closeTarget = null },
            title = { Text(if (target.tab) "Close tab?" else "Close pane?") },
            text = {
                Text(
                    if (state.supportsUndoClose) "Close “${target.label}”? Rex can keep the running programs available briefly for Undo."
                    else if (target.tab) "Close “${target.label}”? This ends every program in its ${target.blocks.size} pane${if (target.blocks.size == 1) "" else "s"}."
                    else "Close “${target.label}”? This ends the program running in this pane.",
                )
            },
            confirmButton = {
                TextButton(enabled = ready, onClick = {
                    sheets.closeTarget = null
                    sheets.menu = false
                    if (target.tab) client.closeTab(target.session, target.id, target.blocks) else client.closePane(target.session, target.id)
                }) { Text("Close", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { sheets.closeTarget = null }) { Text("Cancel") } },
        )
    }
    if (sheets.appearance) {
        AppearanceSheet(model.appearance, model.themes, model.theme(false), model.theme(true), model::changeAppearance, model::chooseTheme, hazeState = workspaceHaze) {
            sheets.appearance = false
        }
    }
    if (sheets.fontPicker) {
        FontSizeDialog(
            model.fontSizes, tabWidth.first, model::changeFontSize, hazeState = workspaceHaze,
            onBack = sheets.backToPreferences { sheets.fontPicker = false },
        ) { sheets.closeSubSheet { sheets.fontPicker = false } }
    }
    if (sheets.newSession) {
        NewSessionDialog(model.activeServer.label, ready, { name -> client.createSession(name).also { if (it) sheets.homeOpen = false } }) {
            sheets.newSession = false
        }
    }
    if (sheets.customCommandsOpen) {
        CustomCommandsSheet(customCommands, { updated ->
            onCustomCommandsChange(updated)
            CommandPaletteStore.saveCustom(context, updated)
        }, hazeState = workspaceHaze) { sheets.customCommandsOpen = false }
    }
    if (sheets.goToDirectoryOpen || sheets.insertPathOpen || sheets.viewFileOpen) {
        val pickerMode = when {
            sheets.viewFileOpen -> PathPickerMode.VIEW_FILE
            sheets.insertPathOpen -> PathPickerMode.INSERT_PATH
            else -> PathPickerMode.DIRECTORY
        }
        DisposableEffect(model) {
            model.showPaneCatalog(true)
            onDispose { model.showPaneCatalog(false) }
        }
        val candidates = remember(state.directories, chosen, recentDirectories, windows, model.paneCatalogSources, model.sessionTabCache, model.activeServerId) {
            val catalogDirs = buildList {
                model.paneCatalogSources
                    .filter { it.server.id == model.activeServerId }
                    .forEach { source ->
                        source.panes.forEach { target ->
                            if (target.pane.directory.isNotBlank()) {
                                add(target.pane.directory to target.session.label)
                            }
                        }
                    }
                val serverPrefix = "${model.activeServerId.length}:${model.activeServerId}"
                model.sessionTabCache.forEach { (key, tabs) ->
                    if (key.startsWith(serverPrefix)) {
                        tabs.forEach { tab ->
                            if (tab.directory.isNotBlank()) {
                                add(tab.directory to tab.title)
                            }
                        }
                    }
                }
                add("~" to "Home")
            }
            DirectoryJumpStore.collectCandidates(
                currentDirectory = state.directories[chosen].orEmpty(),
                recentDirectories = recentDirectories,
                windows = windows,
                directories = state.directories,
                catalogDirectories = catalogDirs,
            )
        }
        GoToDirectorySheet(
            candidates = candidates,
            dirListing = state.dirListing,
            mode = pickerMode,
            enabled = if (pickerMode == PathPickerMode.VIEW_FILE) state.connected else controlled,
            hazeState = workspaceHaze,
            onRequestDirListing = { requestId, path, prefix, files ->
                client.listDirectory(
                    requestId = requestId,
                    path = path,
                    prefix = prefix,
                    files = files,
                    session = displayedSession,
                    block = chosen,
                )
            },
            onJump = { path ->
                when (pickerMode) {
                    PathPickerMode.VIEW_FILE -> {
                        val resolved = TextViewerUtils.expandHomePath(path, state.dirListing?.home.orEmpty())
                        val target = FileDownloadTarget(model.activeServer, displayedSession, chosen, resolved)
                        withUploadNetwork(
                            {
                                model.downloads.startInAppView(target, context) { loaded ->
                                    sheets.textViewerContent = loaded
                                }
                            },
                            { model.downloads.notice = "Allow local network access to view files from this server." },
                        )
                    }
                    PathPickerMode.INSERT_PATH -> {
                        val escaped = DirectoryJumpStore.shellEscapeDirectory(path)
                        if (escaped.isNotEmpty() && escaped != "''") {
                            client.paste("$escaped ")
                        }
                    }
                    PathPickerMode.DIRECTORY -> {
                        val command = DirectoryJumpStore.buildCdCommand(path)
                        if (command.isNotEmpty()) {
                            client.paste(command)
                            client.type("\r")
                            val updated = DirectoryJumpStore.recordRecent(recentDirectories, path)
                            onRecentDirectoriesChange(updated)
                            DirectoryJumpStore.saveRecent(context, updated)
                        }
                    }
                }
            },
            onCopyPath = { path ->
                val escaped = DirectoryJumpStore.shellEscapeDirectory(path)
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("Rex directory path", escaped))
                Toast.makeText(context, "Copied path", Toast.LENGTH_SHORT).show()
            },
            onRemoveRecent = { path ->
                val updated = DirectoryJumpStore.removeRecent(recentDirectories, path)
                onRecentDirectoriesChange(updated)
                DirectoryJumpStore.saveRecent(context, updated)
            },
            onClose = {
                sheets.goToDirectoryOpen = false
                sheets.insertPathOpen = false
                sheets.viewFileOpen = false
            },
        )
    }
    if (sheets.readOutputOpen) {
        var captureRequestId by remember { mutableLongStateOf(0L) }
        LaunchedEffect(displayedSession, chosen, state.connected) {
            if (state.connected && displayedSession.isNotBlank() && chosen.isNotBlank()) {
                val nextId = System.nanoTime()
                captureRequestId = nextId
                client.captureOutput(nextId, session = displayedSession, block = chosen)
            }
        }
        val captured = state.capturedOutput?.takeIf { it.requestId == captureRequestId && captureRequestId != 0L }
        val viewerContent = when {
            !state.connected -> TextViewerContent(
                title = paneTitle.ifBlank { "Terminal output" },
                subtitle = "Visible viewport",
                text = client.terminal.value?.plainText().orEmpty(),
                startAtBottom = true,
            )
            captured == null -> TextViewerContent(
                title = paneTitle.ifBlank { "Terminal output" },
                subtitle = state.directories[chosen].orEmpty(),
                loading = true,
                startAtBottom = true,
            )
            captured.status != "ok" -> TextViewerContent(
                title = paneTitle.ifBlank { "Terminal output" },
                subtitle = state.directories[chosen].orEmpty(),
                text = client.terminal.value?.plainText().orEmpty(),
                error = if (client.terminal.value == null) "Could not capture terminal output." else "",
                startAtBottom = true,
            )
            else -> TextViewerContent(
                title = paneTitle.ifBlank { "Terminal output" },
                subtitle = state.directories[chosen].orEmpty(),
                text = captured.content,
                truncated = captured.truncated,
                startAtBottom = true,
            )
        }
        CleanTextViewerSheet(
            content = viewerContent,
            hazeState = workspaceHaze,
            onClose = { sheets.readOutputOpen = false },
        )
    }
    sheets.textViewerContent?.let { viewerContent ->
        CleanTextViewerSheet(
            content = viewerContent,
            hazeState = workspaceHaze,
            onClose = { sheets.textViewerContent = null },
        )
    }
    sheets.paletteRename?.let { target ->
        TerminalRenameDialog(
            target,
            ready,
            onSave = { label ->
                if (target.tab) client.editTerminal(displayedSession, target.window, target.window, "rename_tab", label = label)
                else client.editTerminal(displayedSession, target.window, target.id, "rename_pane", label = label)
            },
            onClose = { sheets.paletteRename = null },
        )
    }
}

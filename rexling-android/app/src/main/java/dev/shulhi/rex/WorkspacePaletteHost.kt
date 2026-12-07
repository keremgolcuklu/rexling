package dev.shulhi.rex

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import dev.chrisbanes.haze.HazeState

@Composable
internal fun WorkspacePaletteHost(
    model: RexModel,
    client: RexConnection,
    state: AppState,
    sheets: WorkspaceSheetState,
    context: Context,
    palette: TerminalPalette,
    windows: List<WindowItem>,
    window: WindowItem?,
    activeWindowId: String,
    displayedSession: String,
    currentSessionKey: String,
    sessionLabel: String?,
    chosen: String,
    liveBlock: String,
    chosenBlock: BlockItem?,
    paneTitle: String,
    ready: Boolean,
    controlled: Boolean,
    unfoldedFullScreen: Boolean,
    multiplePanes: Boolean,
    paneOrientation: PaneOrientation,
    allowFloatingOverlay: Boolean,
    tiles: List<PanePlacement>?,
    floating: List<BlockItem>,
    activityBadges: ActivityBadges,
    paneLastActiveMs: () -> Map<String, Long>,
    recentCommands: List<String>,
    onRecentCommandsChange: (List<String>) -> Unit,
    customCommands: List<CustomPaletteCommand>,
    workspaceHaze: HazeState,
    onOpenPane: (String) -> Unit,
    onClosePaneTarget: (BlockItem) -> TerminalCloseTarget,
    onChooseImage: () -> Unit,
    onChooseFile: () -> Unit,
    onPasteClipboard: () -> Boolean,
) {
    if (!sheets.menu && !sheets.quickSwitcherOpen) return

    val showProgramResume = sheets.menu && ready && chosenBlock != null && chosen == liveBlock && state.supportsProgramResume
    if (showProgramResume) {
        DisposableEffect(client, state.selectedSession, liveBlock, state.connectionEpoch, state.navigationId) {
            client.watchProgramResume(state, true)
            onDispose { client.watchProgramResume(state, false) }
        }
    }
    val canTakeControl = ready && client.hasScreen
    val canAttach = controlled && model.images.state == null
    val canMutateSession = ready && displayedSession.isNotBlank()
    val isZoomed = window?.zoomed?.isNotBlank() == true
    val chosenPlacement = window?.layout?.firstOrNull { it.id == chosen }
    val chosenFloating = chosenPlacement?.floating == true
    val tiledCount = window?.tiledPanes().orEmpty().size

    val paletteItems = remember(
        controlled, canAttach, canMutateSession, canTakeControl, client.hasScreen, state.connected,
        state.rexActions, state.rexBindings,
        palette.dark, model.appearance, model.improveTextContrast, model.forceThemePalette, model.activePaneHighlight,
        model.copyOnSelection, model.playAnimationOnCopy, model.roundedSelectionCorners,
        model.tintWithTheme, model.fadeUnfocusedPanes, model.terminalPadding, model.terminalCursorStyle,
        model.terminalCursorForceStyle, model.terminalCursorBlinkSpeed, model.terminalCursorShader,
        model.terminalLineHeight, model.terminalFontFamily, model.terminalLigatures, model.terminalSmoothScrolling,
        model.matchProgramBackgrounds, model.floatingNetworkDiagnostics, model.preferGeneratedTitles,
        model.keyboardSuggestions, model.keepKeyboardOpen, model.openKeyboardManually,
        model.keyboardToolbarUseSymbols, model.keyboardToolbarHaptics,
        model.floatingTabBar, model.keepScreenAwake, model.enterSubmits, model.hideKeyboardAfterSending,
        model.terminalBellSound, unfoldedFullScreen, multiplePanes, chosenBlock, chosenFloating, tiledCount,
        window, windows, model.sessionTargets, currentSessionKey, model.lastSessionKey, model.connectedCount,
        model.themes, customCommands,
    ) {
        buildWorkspacePaletteItems(
            model = model,
            client = client,
            state = state,
            sheets = sheets,
            context = context,
            windows = windows,
            window = window,
            displayedSession = displayedSession,
            currentSessionKey = currentSessionKey,
            chosen = chosen,
            chosenBlock = chosenBlock,
            paneTitle = paneTitle,
            ready = ready,
            controlled = controlled,
            canTakeControl = canTakeControl,
            canAttach = canAttach,
            canMutateSession = canMutateSession,
            isZoomed = isZoomed,
            chosenFloating = chosenFloating,
            tiledCount = tiledCount,
            unfoldedFullScreen = unfoldedFullScreen,
            multiplePanes = multiplePanes,
            paneOrientation = paneOrientation,
            allowFloatingOverlay = allowFloatingOverlay,
            tiles = tiles,
            floating = floating,
            customCommands = customCommands,
            onClosePaneTarget = onClosePaneTarget,
            onChooseImage = onChooseImage,
            onChooseFile = onChooseFile,
            onPasteClipboard = onPasteClipboard,
        )
    }

    if (sheets.menu) {
        TerminalActionsDrawer(
            title = if (chosenBlock == null) "Terminal actions" else paneTitle,
            subtitle = listOfNotNull(sessionLabel, model.activeServer.label.takeIf { model.servers.isNotEmpty() }).joinToString(" · "),
            status = if (state.connected) if (controlled) "In control" else "Viewing terminal" else state.phase,
            dimensions = client.screenDimensions,
            controlled = controlled,
            ownership = if (canTakeControl) ({
                if (controlled) client.releaseControl() else client.takeControl()
            }) else null,
            quickActions = listOfNotNull(
                TerminalDrawerAction("Paste", ChromeIcon.PASTE, enabled = controlled) { onPasteClipboard() },
                TerminalDrawerAction("Image", ChromeIcon.IMAGE, enabled = canAttach, run = onChooseImage),
                TerminalDrawerAction("Attach file", ChromeIcon.FILE, enabled = canAttach, run = onChooseFile),
                TerminalDrawerAction("Copy viewport", ChromeIcon.COPY, enabled = client.hasScreen) {
                    client.terminal.value?.let { screen ->
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("Rex terminal", screen.plainText()))
                    }
                },
                if (unfoldedFullScreen) {
                    TerminalDrawerAction(
                        if (multiplePanes) "Single pane" else "Multiple panes",
                        if (multiplePanes) ChromeIcon.ZOOM else ChromeIcon.SPLIT,
                    ) {
                        model.changePaneLayout(paneOrientation, !multiplePanes)
                    }
                } else null,
                TerminalDrawerAction(
                    if (palette.dark) "Light theme" else "Dark theme",
                    if (palette.dark) ChromeIcon.SUN else ChromeIcon.MOON,
                ) {
                    model.changeAppearance(if (palette.dark) Appearance.LIGHT else Appearance.DARK)
                },
            ),
            actions = listOf(
                TerminalDrawerAction("Find in terminal", ChromeIcon.SEARCH, enabled = client.hasScreen) { sheets.terminalSearchOpen = true },
                TerminalDrawerAction("New session", ChromeIcon.ADD, enabled = ready, opensDrawer = true) { sheets.newSession = true },
                TerminalDrawerAction("Port forwarding", ChromeIcon.SERVER, opensDrawer = true) { sheets.forwards = true },
                TerminalDrawerAction("Servers · ${model.connectedCount} connected", ChromeIcon.SERVER, opensDrawer = true) { sheets.servers = true },
                TerminalDrawerAction("Refresh sessions", ChromeIcon.REFRESH, enabled = state.connected) { client.refresh() },
            ),
            showProgramResume = showProgramResume,
            programResume = state.programResume,
            transportLabel = when {
                !state.connected -> ""
                NetworkSettings.route(model.activeServer.endpoint) == ServerNetworkRoute.BUILTIN -> "Tailscale"
                model.activeServer.endpoint.startsWith("ssh://", ignoreCase = true) -> "SSH"
                else -> "HTTPS"
            },
            rttMs = if (state.connected) state.rttMs else null,
            reconnectCount = if (state.connected) state.reconnectCount else 0,
            onDiagnostics = { sheets.closeCommandPalette(); sheets.diagnosticsOpen = true },
            onPreferences = { sheets.preferencesOpen = true },
            onClosePane = chosenBlock?.takeIf { ready }?.let { block -> { sheets.closeTarget = onClosePaneTarget(block) } },
            onDismiss = { sheets.closeCommandPalette() },
            hazeState = workspaceHaze,
            paletteItems = paletteItems,
            recentIds = recentCommands,
            onExecuted = { id ->
                val updated = CommandPaletteStore.recordRecent(recentCommands, id)
                onRecentCommandsChange(updated)
                CommandPaletteStore.saveRecent(context, updated)
            },
            autoFocusSearch = sheets.menuFocusSearch,
        )
    }

    if (sheets.quickSwitcherOpen) {
        val quickSwitchItems = remember(
            windows, activeWindowId, chosen, state.programs, state.titles, state.directories,
            state.workingBlocks, activityBadges.panes, activityBadges.tabs, model.preferGeneratedTitles,
            model.sessionTargets, currentSessionKey, model.activeServerId, displayedSession,
            model.paneCatalogSources, paletteItems,
        ) {
            buildQuickSwitchItems(
                windows = windows,
                activeWindowId = activeWindowId,
                activeBlockId = chosen,
                programs = state.programs,
                titles = state.titles,
                directories = state.directories,
                workingBlocks = state.workingBlocks,
                unreadPanes = activityBadges.panes.keys,
                unreadTabs = activityBadges.tabs.keys,
                paneLastActiveMs = paneLastActiveMs(),
                preferGeneratedTitles = model.preferGeneratedTitles,
                sessionTargets = model.sessionTargets,
                currentSessionKey = currentSessionKey,
                activeServerId = model.activeServerId,
                activeSessionId = displayedSession,
                paneCatalogSources = model.paneCatalogSources,
                paletteItems = paletteItems,
                onSelectPaneInActiveSession = { winId, blockId ->
                    if (winId != activeWindowId) client.selectWindow(winId)
                    onOpenPane(blockId)
                },
                onSelectCatalogPane = { target -> model.openCatalogPane(target) },
                onSelectTab = { winId -> client.selectWindow(winId) },
                onSelectSession = { key -> model.selectSessionTarget(key) },
            )
        }
        QuickSwitcherSheet(
            items = quickSwitchItems,
            onRefreshCatalog = model::refreshPaneCatalog,
            onClose = { sheets.quickSwitcherOpen = false },
            hazeState = workspaceHaze,
        )
    }
}

private fun buildWorkspacePaletteItems(
    model: RexModel,
    client: RexConnection,
    state: AppState,
    sheets: WorkspaceSheetState,
    context: Context,
    windows: List<WindowItem>,
    window: WindowItem?,
    displayedSession: String,
    currentSessionKey: String,
    chosen: String,
    chosenBlock: BlockItem?,
    paneTitle: String,
    ready: Boolean,
    controlled: Boolean,
    canTakeControl: Boolean,
    canAttach: Boolean,
    canMutateSession: Boolean,
    isZoomed: Boolean,
    chosenFloating: Boolean,
    tiledCount: Int,
    unfoldedFullScreen: Boolean,
    multiplePanes: Boolean,
    paneOrientation: PaneOrientation,
    allowFloatingOverlay: Boolean,
    tiles: List<PanePlacement>?,
    floating: List<BlockItem>,
    customCommands: List<CustomPaletteCommand>,
    onClosePaneTarget: (BlockItem) -> TerminalCloseTarget,
    onChooseImage: () -> Unit,
    onChooseFile: () -> Unit,
    onPasteClipboard: () -> Boolean,
): List<CommandPaletteItem> = buildList {
    add(CommandPaletteItem("nav:go-session", "Go to Session…", "", CommandCategory.SESSIONS, ChromeIcon.SESSIONS, listOf("session", "switch", "project"), shortcut = "⌘K", enabled = model.sessionTargets.isNotEmpty()) { sheets.picker = "sessions" })
    add(CommandPaletteItem("nav:go-anything", "Go to Anything…", "Jump to any pane, tab, session, command, or setting", CommandCategory.SESSIONS, ChromeIcon.SEARCH, listOf("home", "all", "panes", "tabs", "search", "project", "quick", "switcher"), shortcut = "⌘P", enabled = true) { sheets.quickSwitcherOpen = true })
    add(CommandPaletteItem("nav:activity", "View Activity…", "", CommandCategory.ACTIONS, ChromeIcon.EYE, listOf("unread", "working", "done", "tasks"), enabled = model.connectedCount > 0) { model.showActivity(true) })
    if (window != null && canMutateSession) {
        add(CommandPaletteItem("nav:rename-tab", "Rename Tab", window.label, CommandCategory.PANES, ChromeIcon.EDIT, listOf("title", "window")) {
            sheets.paletteRename = TerminalRenameTarget(window.id, window.id, tab = true, label = window.label)
        })
    }
    add(CommandPaletteItem("nav:switch-host", "Switch Host", "", CommandCategory.SESSIONS, ChromeIcon.SERVER, listOf("server", "remote", "mac", "host"), enabled = model.servers.isNotEmpty()) { sheets.servers = true })
    add(CommandPaletteItem("nav:add-host", "Add Remote Host…", "", CommandCategory.SESSIONS, ChromeIcon.ADD, listOf("server", "connect", "new host")) { sheets.addServer = true })
    add(CommandPaletteItem("nav:forward-port", "Forward Port…", "", CommandCategory.ACTIONS, ChromeIcon.SERVER, listOf("localhost", "tunnel", "port", "preview"), enabled = state.connected) { sheets.forwards = true })

    val rexItems = state.rexActions.filter { it.isPaletteVisible }
        .sortedBy { if (it.kind == "lua") 0 else 1 }
    for (action in rexItems) {
        val shortcut = RexKeyBindings.shortcutForAction(state.rexBindings, action.name)
        val subtitle = action.description.ifBlank { action.category.ifBlank { action.source } }
        val keywords = (action.keywords.split(' ') + listOf(action.name, action.category, action.kind)).filter { it.isNotBlank() }
        add(CommandPaletteItem(
            id = "rex:${action.name}",
            title = action.displayTitle,
            subtitle = subtitle,
            category = CommandCategory.REX,
            icon = if (action.kind == "lua") ChromeIcon.CONTROL else ChromeIcon.KEYBOARD,
            keywords = keywords,
            shortcut = shortcut,
            enabled = state.connected,
        ) {
            client.runRexAction(action.name, origin = "palette")
        })
    }
    for (custom in customCommands) {
        add(CommandPaletteItem("custom:${custom.id}", custom.name, custom.command, CommandCategory.CUSTOM, ChromeIcon.ENTER, listOf("custom", "snippet", custom.command), enabled = controlled) {
            client.paste(custom.command)
            if (custom.sendEnter) client.type("\r")
        })
    }
    add(CommandPaletteItem("action:composer", "Prompt composer", "Compose multi-line message with dictation", CommandCategory.ACTIONS, ChromeIcon.EDIT, listOf("message", "compose", "dictate", "prompt"), enabled = state.connected) { sheets.composerOpen = true })
    add(CommandPaletteItem("action:diagnostics", "Network diagnostics", "Inspect host latency, transport, and reconnects", CommandCategory.ACTIONS, ChromeIcon.SERVER, listOf("latency", "rtt", "ping", "tailscale", "network"), enabled = model.servers.isNotEmpty()) { sheets.diagnosticsOpen = true })
    add(CommandPaletteItem("action:find", "Find in terminal", "Search scrollback output", CommandCategory.ACTIONS, ChromeIcon.SEARCH, listOf("search", "grep", "scrollback", "text"), shortcut = "Ctrl+Shift+F", enabled = client.hasScreen) { sheets.terminalSearchOpen = true })
    add(CommandPaletteItem("action:image", "Insert photo…", "Upload image from gallery", CommandCategory.ACTIONS, ChromeIcon.IMAGE, listOf("upload", "picture", "screenshot"), enabled = canAttach, run = onChooseImage))
    add(CommandPaletteItem("action:file", "Insert file…", "Upload any file to active pane", CommandCategory.ACTIONS, ChromeIcon.FILE, listOf("upload", "attach"), enabled = canAttach, run = onChooseFile))
    add(CommandPaletteItem("action:paste", "Paste from clipboard", "", CommandCategory.ACTIONS, ChromeIcon.PASTE, listOf("clipboard"), enabled = controlled) { onPasteClipboard() })
    add(CommandPaletteItem("action:copy-viewport", "Copy viewport", "Copy visible terminal text", CommandCategory.ACTIONS, ChromeIcon.COPY, listOf("clipboard", "text"), enabled = client.hasScreen) {
        client.terminal.value?.let { screen ->
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("Rex terminal", screen.plainText()))
        }
    })
    if (canTakeControl) {
        add(CommandPaletteItem("action:ownership", if (controlled) "Release control" else "Take control", "", CommandCategory.ACTIONS, ChromeIcon.POINTER, listOf("focus", "resize", "owner")) {
            if (controlled) client.releaseControl() else client.takeControl()
        })
    }
    add(CommandPaletteItem("action:change-theme", "Change Theme", "", CommandCategory.ACTIONS, ChromeIcon.SUN, listOf("appearance", "color", "palette", "theme")) { sheets.appearance = true })
    add(CommandPaletteItem("action:light-scheme", "Light Color Scheme", "", CommandCategory.ACTIONS, ChromeIcon.SUN, listOf("theme", "appearance", "light", "mode"), checked = model.appearance == Appearance.LIGHT) { model.changeAppearance(Appearance.LIGHT) })
    add(CommandPaletteItem("action:dark-scheme", "Dark Color Scheme", "", CommandCategory.ACTIONS, ChromeIcon.MOON, listOf("theme", "appearance", "dark", "mode"), checked = model.appearance == Appearance.DARK) { model.changeAppearance(Appearance.DARK) })
    add(CommandPaletteItem("action:system-scheme", "System Color Scheme", "", CommandCategory.ACTIONS, ChromeIcon.SETTINGS, listOf("theme", "appearance", "auto", "system"), checked = model.appearance == Appearance.SYSTEM) { model.changeAppearance(Appearance.SYSTEM) })
    add(CommandPaletteItem("action:refresh", "Refresh sessions", "", CommandCategory.ACTIONS, ChromeIcon.REFRESH, listOf("reload", "sync"), enabled = state.connected) { client.refresh() })
    add(CommandPaletteItem("action:custom-manage", "Manage custom commands…", "Add or edit saved quick commands", CommandCategory.ACTIONS, ChromeIcon.EDIT, listOf("custom", "snippets", "macros")) { sheets.customCommandsOpen = true })

    // Searchable live Settings toggles (Rex iOS style with ✓)
    add(CommandPaletteItem("setting:improve-contrast", "Improve Text Contrast", "", CommandCategory.SETTINGS, ChromeIcon.EYE, listOf("theme", "color", "readability", "contrast", "terminal"), searchOnly = true, checked = model.improveTextContrast) { model.changeImproveTextContrast(!model.improveTextContrast) })
    add(CommandPaletteItem("setting:force-palette", "Force Theme Palette for Text", "", CommandCategory.SETTINGS, ChromeIcon.SUN, listOf("theme", "color", "ansi", "palette", "terminal"), searchOnly = true, checked = model.forceThemePalette) { model.changeForceThemePalette(!model.forceThemePalette) })
    add(CommandPaletteItem("setting:pane-highlight", "Active Pane Highlight Color: ${model.activePaneHighlight.label}", "", CommandCategory.SETTINGS, ChromeIcon.SPLIT, listOf("theme", "pane", "border", "accent", "highlight", "color"), searchOnly = true) { model.changeActivePaneHighlight(model.activePaneHighlight.next()) })
    add(CommandPaletteItem("setting:floating-bar", "Floating Pane Bar", "", CommandCategory.SETTINGS, ChromeIcon.SPLIT, listOf("tab", "pill", "bar", "layout", "ios"), searchOnly = true, checked = model.floatingTabBar) { model.changeFloatingTabBar(!model.floatingTabBar) })
    add(CommandPaletteItem("setting:enter-submits", "Enter Submits", "", CommandCategory.SETTINGS, ChromeIcon.ENTER, listOf("keyboard", "send", "return"), searchOnly = true, checked = model.enterSubmits) { model.changeEnterSubmits(!model.enterSubmits) })
    add(CommandPaletteItem("setting:hide-kb-send", "Hide Keyboard After Sending", "", CommandCategory.SETTINGS, ChromeIcon.KEYBOARD, listOf("keyboard", "composer", "ime"), searchOnly = true, checked = model.hideKeyboardAfterSending) { model.changeHideKeyboardAfterSending(!model.hideKeyboardAfterSending) })
    add(CommandPaletteItem("setting:bell-sound", "Terminal Bell Sound", "", CommandCategory.SETTINGS, ChromeIcon.BELL, listOf("bell", "audio", "sound", "alert"), searchOnly = true, checked = model.terminalBellSound) { model.changeTerminalBellSound(!model.terminalBellSound) })
    add(CommandPaletteItem("setting:copy-on-select", "Copy on Selection", "", CommandCategory.SETTINGS, ChromeIcon.COPY, listOf("selection", "clipboard", "copy", "auto", "haptic"), searchOnly = true, checked = model.copyOnSelection) { model.changeCopyOnSelection(!model.copyOnSelection) })
    add(CommandPaletteItem("setting:copy-animation", "Play Animation on Copy", "", CommandCategory.SETTINGS, ChromeIcon.COPY, listOf("selection", "clipboard", "copy", "shine", "pulse", "animation"), searchOnly = true, checked = model.playAnimationOnCopy) { model.changePlayAnimationOnCopy(!model.playAnimationOnCopy) })
    add(CommandPaletteItem("setting:rounded-selection", "Rounded Selection Corners", "", CommandCategory.SETTINGS, ChromeIcon.COPY, listOf("selection", "corners", "rounded", "highlight"), searchOnly = true, checked = model.roundedSelectionCorners) { model.changeRoundedSelectionCorners(!model.roundedSelectionCorners) })
    add(CommandPaletteItem("setting:tint-with-theme", "Tint with Theme", "", CommandCategory.SETTINGS, ChromeIcon.SUN, listOf("theme", "tint", "surface", "appearance", "color"), searchOnly = true, checked = model.tintWithTheme) { model.changeTintWithTheme(!model.tintWithTheme) })
    add(CommandPaletteItem("setting:fade-unfocused", "Fade Unfocused Panes", "", CommandCategory.SETTINGS, ChromeIcon.SPLIT, listOf("pane", "dim", "fade", "unfocused", "inactive"), searchOnly = true, checked = model.fadeUnfocusedPanes) { model.changeFadeUnfocusedPanes(!model.fadeUnfocusedPanes) })
    add(CommandPaletteItem("setting:terminal-padding", "Terminal Padding: ${model.terminalPadding.label}", "", CommandCategory.SETTINGS, ChromeIcon.SPLIT, listOf("padding", "margin", "inset", "spacing", "layout"), searchOnly = true) { model.changeTerminalPadding(model.terminalPadding.next()) })
    add(CommandPaletteItem("setting:cursor-style", "Cursor Style: ${model.terminalCursorStyle.label}", "", CommandCategory.SETTINGS, ChromeIcon.POINTER, listOf("cursor", "block", "bar", "underline", "caret"), searchOnly = true) { model.changeTerminalCursorStyle(model.terminalCursorStyle.next()) })
    add(CommandPaletteItem("setting:cursor-force", "Force Cursor Style", "", CommandCategory.SETTINGS, ChromeIcon.POINTER, listOf("cursor", "force", "override", "shape"), searchOnly = true, checked = model.terminalCursorForceStyle) { model.changeTerminalCursorForceStyle(!model.terminalCursorForceStyle) })
    add(CommandPaletteItem("setting:cursor-blink", "Cursor Blink Speed: ${model.terminalCursorBlinkSpeed.label}", "", CommandCategory.SETTINGS, ChromeIcon.POINTER, listOf("cursor", "blink", "speed", "steady", "caret"), searchOnly = true) { model.changeTerminalCursorBlinkSpeed(model.terminalCursorBlinkSpeed.next()) })
    add(CommandPaletteItem("setting:cursor-shader", "Cursor Shader: ${model.terminalCursorShader.label}", "", CommandCategory.SETTINGS, ChromeIcon.POINTER, listOf("cursor", "shader", "trail", "comet", "warp", "sweep", "blaze", "tapered", "rainbow", "experimental"), searchOnly = true) { model.changeTerminalCursorShader(model.terminalCursorShader.next()) })
    add(CommandPaletteItem("setting:terminal-font", "Terminal Font: ${model.terminalFontFamily.label}", "", CommandCategory.SETTINGS, ChromeIcon.SETTINGS, listOf("font", "typeface", "jetbrains", "mono", "typography"), searchOnly = true) { model.changeTerminalFontFamily(model.terminalFontFamily.next()) })
    add(CommandPaletteItem("setting:font-ligatures", "Font Ligatures", "", CommandCategory.SETTINGS, ChromeIcon.SETTINGS, listOf("font", "ligatures", "arrows", "code", "typography"), searchOnly = true, checked = model.terminalLigatures) { model.changeTerminalLigatures(!model.terminalLigatures) })
    add(CommandPaletteItem("setting:smooth-scrolling", "Smooth Scrolling", "", CommandCategory.SETTINGS, ChromeIcon.SPLIT, listOf("scroll", "smooth", "history", "terminal"), searchOnly = true, checked = model.terminalSmoothScrolling) { model.changeTerminalSmoothScrolling(!model.terminalSmoothScrolling) })
    add(CommandPaletteItem("setting:match-program-bg", "Match Program Backgrounds", "", CommandCategory.SETTINGS, ChromeIcon.SUN, listOf("background", "padding", "program", "neovim", "theme"), searchOnly = true, checked = model.matchProgramBackgrounds) { model.changeMatchProgramBackgrounds(!model.matchProgramBackgrounds) })
    add(CommandPaletteItem("setting:network-overlay", "Network Diagnostics Overlay", "", CommandCategory.SETTINGS, ChromeIcon.SERVER, listOf("network", "diagnostics", "latency", "rtt", "hud", "overlay", "developer"), searchOnly = true, checked = model.floatingNetworkDiagnostics) { model.changeFloatingNetworkDiagnostics(!model.floatingNetworkDiagnostics) })
    add(CommandPaletteItem("setting:line-height", "Line Height: ${model.terminalLineHeight.label}", "", CommandCategory.SETTINGS, ChromeIcon.SETTINGS, listOf("typography", "line", "height", "spacing", "font"), searchOnly = true) { model.changeTerminalLineHeight(model.terminalLineHeight.next()) })
    add(CommandPaletteItem("setting:prefer-generated-titles", "Prefer Generated Titles", "", CommandCategory.SETTINGS, ChromeIcon.EDIT, listOf("title", "header", "program", "shell", "name"), searchOnly = true, checked = model.preferGeneratedTitles) { model.changePreferGeneratedTitles(!model.preferGeneratedTitles) })
    add(CommandPaletteItem("setting:keyboard-suggestions", "Keyboard Suggestions & Autocorrect", "", CommandCategory.SETTINGS, ChromeIcon.KEYBOARD, listOf("keyboard", "autocorrect", "suggestions", "composing", "ime", "gboard"), searchOnly = true, checked = model.keyboardSuggestions) { model.changeKeyboardSuggestions(!model.keyboardSuggestions) })
    add(CommandPaletteItem("setting:keep-keyboard-open", "Keep Keyboard Open", "", CommandCategory.SETTINGS, ChromeIcon.KEYBOARD, listOf("keyboard", "reopen", "persist", "pane"), searchOnly = true, checked = model.keepKeyboardOpen) { model.changeKeepKeyboardOpen(!model.keepKeyboardOpen) })
    add(CommandPaletteItem("setting:open-keyboard-manually", "Open Keyboard Manually", "", CommandCategory.SETTINGS, ChromeIcon.KEYBOARD, listOf("keyboard", "manual", "tap", "scroll"), searchOnly = true, checked = model.openKeyboardManually) { model.changeOpenKeyboardManually(!model.openKeyboardManually) })
    add(CommandPaletteItem("setting:toolbar-symbols", "Key Bar: Use Symbols", "", CommandCategory.SETTINGS, ChromeIcon.KEYBOARD, listOf("keyboard", "toolbar", "symbols", "icons", "labels"), searchOnly = true, checked = model.keyboardToolbarUseSymbols) { model.changeKeyboardToolbarUseSymbols(!model.keyboardToolbarUseSymbols) })
    add(CommandPaletteItem("setting:toolbar-haptics", "Key Bar: Haptic Feedback", "", CommandCategory.SETTINGS, ChromeIcon.KEYBOARD, listOf("keyboard", "toolbar", "haptic", "vibration"), searchOnly = true, checked = model.keyboardToolbarHaptics) { model.changeKeyboardToolbarHaptics(!model.keyboardToolbarHaptics) })

    add(CommandPaletteItem("pane:overview", "Tab overview", "Visual preview grid of open tabs", CommandCategory.PANES, ChromeIcon.SPLIT, listOf("grid", "preview", "tabs", "windows"), shortcut = "Ctrl+Shift+O", enabled = windows.isNotEmpty()) { sheets.tabOverview = true })
    add(CommandPaletteItem("pane:new-tab", "New tab", "", CommandCategory.PANES, ChromeIcon.ADD, listOf("window", "terminal"), enabled = canMutateSession) { client.createTab() })
    if (chosen.isNotBlank()) {
        add(CommandPaletteItem("pane:split-right", "Split right", "Open pane beside current", CommandCategory.PANES, ChromeIcon.SPLIT_RIGHT, listOf("horizontal", "new pane"), enabled = canMutateSession) {
            client.createPane(PaneSplit.RIGHT, chosen, keepTiled = allowFloatingOverlay && tiles != null && floating.any { it.id == chosen })
        })
        add(CommandPaletteItem("pane:split-below", "Split below", "Open pane under current", CommandCategory.PANES, ChromeIcon.SPLIT_BELOW, listOf("vertical", "new pane"), enabled = canMutateSession) {
            client.createPane(PaneSplit.BELOW, chosen, keepTiled = allowFloatingOverlay && tiles != null && floating.any { it.id == chosen })
        })
    }
    if (window != null && canMutateSession) {
        add(CommandPaletteItem("pane:rename-tab", "Rename tab", window.label, CommandCategory.PANES, ChromeIcon.EDIT, listOf("title", "window")) {
            sheets.paletteRename = TerminalRenameTarget(window.id, window.id, tab = true, label = window.label)
        })
    }
    if (window != null && chosenBlock != null && canMutateSession) {
        add(CommandPaletteItem("pane:rename-pane", "Rename pane", paneTitle, CommandCategory.PANES, ChromeIcon.EDIT, listOf("title", "block")) {
            sheets.paletteRename = TerminalRenameTarget(window.id, chosenBlock.id, tab = false, label = chosenBlock.label)
        })
    }
    if (window != null && chosen.isNotBlank() && !chosenFloating && tiledCount > 1 && canMutateSession) {
        add(CommandPaletteItem("pane:float", "Float pane", "Detach into a floating overlay", CommandCategory.PANES, ChromeIcon.FLOAT, listOf("overlay", "window")) {
            client.editTerminal(displayedSession, window.id, chosen, "float_pane", focus = true)
        })
    }
    if (window != null && chosen.isNotBlank() && chosenFloating && canMutateSession) {
        add(CommandPaletteItem("pane:dock", "Dock pane", "Attach floating pane into layout", CommandCategory.PANES, ChromeIcon.SPLIT, listOf("tile", "attach")) {
            sheets.dockFloatingPane = chosen
        })
    }
    if (unfoldedFullScreen) {
        add(CommandPaletteItem("pane:layout-mode", if (multiplePanes) "Switch to Single pane" else "Switch to Multiple panes", "", CommandCategory.PANES, if (multiplePanes) ChromeIcon.ZOOM else ChromeIcon.SPLIT, listOf("grid", "tiled")) {
            model.changePaneLayout(paneOrientation, !multiplePanes)
        })
    }
    if (chosen.isNotBlank() && (isZoomed || (tiles != null && tiles.size > 1))) {
        add(CommandPaletteItem("pane:zoom", if (isZoomed) "Unzoom pane" else "Zoom pane", "", CommandCategory.PANES, if (isZoomed) ChromeIcon.UNZOOM else ChromeIcon.ZOOM, listOf("fullscreen", "maximize"), enabled = canMutateSession) {
            client.zoom(chosen, !isZoomed)
        })
    }
    if (chosenBlock != null && ready) {
        add(CommandPaletteItem("pane:close", "Close pane", paneTitle, CommandCategory.PANES, ChromeIcon.CLOSE, listOf("kill", "remove"), destructive = true) {
            sheets.closeTarget = onClosePaneTarget(chosenBlock)
        })
    }
    add(CommandPaletteItem("pane:activity", "Open Activity", "Agent tasks and alerts", CommandCategory.PANES, ChromeIcon.EYE, listOf("agents", "status", "notifications")) { model.showActivity(true) })
    add(CommandPaletteItem("pane:switcher", "Manage tabs & panes", "Reorder, rename, split, and dock", CommandCategory.PANES, ChromeIcon.SPLIT, listOf("windows", "layout", "list")) { sheets.picker = "tabs" })

    windows.forEachIndexed { index, tab ->
        if (tab.id != window?.id) {
            val title = tab.label.ifBlank { "Tab ${index + 1}" }
            add(CommandPaletteItem("tab:${tab.id}", "Switch to $title", "${tab.blocks.size} pane${if (tab.blocks.size == 1) "" else "s"}", CommandCategory.PANES, ChromeIcon.TAB, listOf("window", title)) {
                client.selectWindow(tab.id)
            })
        }
    }

    add(CommandPaletteItem("session:new", "New session", model.activeServer.label, CommandCategory.SESSIONS, ChromeIcon.ADD, listOf("create"), enabled = ready) { sheets.newSession = true })
    if (model.lastSessionKey.isNotBlank() && model.lastSessionKey != currentSessionKey) {
        add(CommandPaletteItem("session:last", "Jump to previous session", "", CommandCategory.SESSIONS, ChromeIcon.SESSIONS, listOf("back", "recent")) { model.jumpLastSession() })
    }
    for (target in model.sessionTargets) {
        if (target.key != currentSessionKey) {
            add(CommandPaletteItem("session:${target.key}", target.session.label, target.server.label, CommandCategory.SESSIONS, ChromeIcon.SESSIONS, listOf("switch", target.server.label)) {
                model.selectSessionTarget(target.key)
            })
        }
    }

    add(CommandPaletteItem("settings:forwards", "Port forwarding", "Open and manage TCP tunnels", CommandCategory.SETTINGS, ChromeIcon.SERVER, listOf("tunnel", "localhost", "ports")) { sheets.forwards = true })
    add(CommandPaletteItem("settings:servers", "Servers", "${model.connectedCount} connected", CommandCategory.SETTINGS, ChromeIcon.SERVER, listOf("hosts", "connect", "add")) { sheets.servers = true })
    add(CommandPaletteItem("settings:preferences", "Preferences", "", CommandCategory.SETTINGS, ChromeIcon.SETTINGS, listOf("config", "options")) { sheets.preferencesOpen = true })
    add(CommandPaletteItem("settings:appearance", "Appearance & themes", "", CommandCategory.SETTINGS, ChromeIcon.SUN, listOf("color", "dark", "light")) { sheets.appearance = true })
    add(CommandPaletteItem("settings:font", "Font size", "", CommandCategory.SETTINGS, ChromeIcon.EDIT, listOf("text", "size", "zoom")) { sheets.fontPicker = true })
    add(CommandPaletteItem("settings:network", "Network & Tailscale", "", CommandCategory.SETTINGS, ChromeIcon.SERVER, listOf("headscale", "vpn")) { sheets.networkSettings = true })
    add(CommandPaletteItem("settings:ssh-keys", "SSH keys", "", CommandCategory.SETTINGS, ChromeIcon.FILE, listOf("private key", "auth")) { sheets.sshKeysSettings = true })
    add(CommandPaletteItem("settings:toolbar", "Keyboard toolbar", "", CommandCategory.SETTINGS, ChromeIcon.KEYBOARD, listOf("keys", "buttons")) { sheets.toolbarSettings = true })
    add(CommandPaletteItem("settings:ctrl-shortcuts", "Ctrl shortcut buttons", "", CommandCategory.SETTINGS, ChromeIcon.CONTROL, listOf("keys", "macros")) { sheets.controlSettings = true })
    add(CommandPaletteItem("settings:neovim", "Neovim shortcuts", "", CommandCategory.SETTINGS, ChromeIcon.KEYBOARD, listOf("vim", "wheel", "radial")) { sheets.neovimSettings = true })
    add(CommandPaletteItem("settings:alerts", "Background alerts", "", CommandCategory.SETTINGS, ChromeIcon.EYE, listOf("notifications")) { sheets.alerts = true })
    add(CommandPaletteItem("settings:about", "About Rexling", "", CommandCategory.SETTINGS, ChromeIcon.MORE, listOf("version", "build")) { sheets.about = true })

    for (theme in model.themes) {
        val mode = if (theme.terminal.dark) "Dark theme" else "Light theme"
        add(CommandPaletteItem("theme:${theme.id}", theme.name, mode, CommandCategory.THEMES, if (theme.terminal.dark) ChromeIcon.MOON else ChromeIcon.SUN, listOf("theme", "color", if (theme.terminal.dark) "dark" else "light"), searchOnly = true) {
            model.chooseTheme(theme.id)
            model.changeAppearance(if (theme.terminal.dark) Appearance.DARK else Appearance.LIGHT)
        })
    }
}

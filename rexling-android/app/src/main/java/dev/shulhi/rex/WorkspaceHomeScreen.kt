package dev.shulhi.rex

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Rex iOS-style root workspace home screen:
 * Hosts -> collapsible Sessions (with + new tab) -> grouped rounded Tab/Pane cards,
 * with floating glass Settings (left) and Search / Command Palette / Activity (right) controls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WorkspaceHomeScreen(
    servers: List<ServerProfile>,
    sessionTargets: List<SessionTarget>,
    paneCatalogSources: List<PaneCatalogSource>,
    activeServerId: String,
    activeSessionKey: String,
    activeWindowId: String,
    activeWindows: List<WindowItem>,
    activePanePrograms: (WindowItem) -> List<ProgramIdentity>,
    activeSelectedPane: (WindowItem) -> Int,
    activeTitles: Map<String, String>,
    activeDirectories: Map<String, String>,
    activeWorkingBlocks: Set<String>,
    tabAttention: Map<String, Int>,
    sessionTabCache: Map<String, List<CachedSessionTab>>,
    activitySources: List<ActivitySource>,
    activityUnreadCount: Int,
    onSelectActiveWindow: (String) -> Unit,
    onSelectSession: (String) -> Unit,
    onSelectCatalogPane: (PaneCatalogTarget) -> Unit,
    onOpenActivityTarget: (ActivityTarget) -> Unit,
    onRefreshActivity: () -> Unit,
    onNewTabInSession: (SessionTarget) -> Unit,
    onNewSession: () -> Unit,
    onRenameSession: (SessionTarget, String) -> Boolean,
    onCloseSession: (SessionTarget) -> Unit,
    onCloseActiveTab: (WindowItem) -> Unit,
    onCloseSessionTab: (ServerProfile, String, WindowItem) -> Unit,
    onCloseSessionPane: (ServerProfile, String, String) -> Unit,
    onOpenServers: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= 0.5f
    var activityMode by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var collapsedSessions by remember { mutableStateOf(setOf<String>()) }
    var collapsedActivity by remember { mutableStateOf(setOf<String>()) }
    var closeSessionTarget by remember { mutableStateOf<SessionTarget?>(null) }
    var renameSessionTarget by remember { mutableStateOf<SessionTarget?>(null) }
    val searchFocus = remember { FocusRequester() }

    BackHandler(enabled = searchOpen || activityMode) {
        if (searchOpen) {
            query = ""
            searchOpen = false
        } else {
            activityMode = false
        }
    }

    LaunchedEffect(activityMode) {
        if (activityMode) onRefreshActivity()
    }

    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            runCatching { searchFocus.requestFocus() }
        }
    }

    val groups = remember(sessionTargets, activeSessionKey, query) {
        SessionCatalog.groups(sessionTargets, activeSessionKey, "")
    }
    val connectedIds = remember(groups) { groups.map { it.server.id }.toSet() }
    val disconnectedServers = remember(servers, connectedIds) {
        servers.filterNot { it.id in connectedIds }
    }
    val catalogBySession = remember(paneCatalogSources) {
        paneCatalogSources.associate { source ->
            source.server.id to source.panes.groupBy { it.session.id }
        }
    }
    val activitySections = remember(activityMode, activitySources, query) {
        if (!activityMode) emptyList()
        else {
            val allTargets = activitySources.flatMap { source ->
                ActivityCatalog.records(source, ActivityFilter.ALL).map { ActivityTarget(source.server, it) }
            }.filter { target ->
                if (query.isBlank()) true
                else target.record.label.contains(query, ignoreCase = true) ||
                    target.record.sessionLabel.contains(query, ignoreCase = true) ||
                    target.server.label.contains(query, ignoreCase = true)
            }
            val needsYou = mutableListOf<ActivityTarget>()
            val workingList = mutableListOf<ActivityTarget>()
            val doneList = mutableListOf<ActivityTarget>()
            for (target in allTargets) {
                when (target.record.state) {
                    ActivityState.BLOCKED, ActivityState.ERROR -> needsYou.add(target)
                    ActivityState.WORKING -> workingList.add(target)
                    ActivityState.DONE, ActivityState.IDLE -> doneList.add(target)
                }
            }
            buildList {
                if (needsYou.isNotEmpty()) add(Triple("needs-you", "Needs you", needsYou))
                if (workingList.isNotEmpty()) add(Triple("working", "Working", workingList))
                if (doneList.isNotEmpty()) add(Triple("done", "Done", doneList))
            }
        }
    }

    val cardBg = if (dark) colors.surfaceContainerHigh else colors.surfaceContainerLow
    val cardBorder = colors.onSurface.copy(alpha = if (dark) 0.08f else 0.07f)
    val glassBg = colors.surfaceContainerHigh.copy(alpha = if (dark) 0.88f else 0.94f)
    val glassBorder = colors.onSurface.copy(alpha = if (dark) 0.14f else 0.10f)
    val dividerColor = colors.outlineVariant.copy(alpha = if (dark) 0.35f else 0.45f)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "search-bar") {
                    HomeSearchBar(
                        visible = searchOpen,
                        query = query,
                        onQueryChange = { query = it },
                        onClose = { searchOpen = false },
                        focusRequester = searchFocus,
                        cardBg = cardBg,
                        glassBorder = glassBorder,
                    )
                }

                if (activityMode) {
                    val sections = activitySections

                    if (sections.isEmpty()) {
                        item(key = "activity-empty") {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    if (query.isBlank()) "No recent activity" else "No matching activity",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                )
                                Text(
                                    "Working, waiting, and finished tasks across your hosts appear here.",
                                    fontSize = 13.sp,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        sections.forEach { (sectionKey, sectionTitle, targets) ->
                            val collapsed = sectionKey in collapsedActivity && query.isBlank()
                            item(key = "act:$sectionKey") {
                                HomeActivitySectionCard(
                                    title = sectionTitle,
                                    targets = targets,
                                    collapsed = collapsed,
                                    cardBg = cardBg,
                                    cardBorder = cardBorder,
                                    dividerColor = dividerColor,
                                    onToggleCollapse = {
                                        collapsedActivity = if (collapsed) collapsedActivity - sectionKey else collapsedActivity + sectionKey
                                    },
                                    onOpenTarget = onOpenActivityTarget,
                                )
                            }
                        }
                    }
                } else {
                if (groups.isEmpty() && disconnectedServers.isEmpty()) {
                    item(key = "empty-hosts") {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "No hosts configured",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                            )
                            Text(
                                "Add a Rex server to browse your sessions and tabs.",
                                fontSize = 13.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                groups.forEach { group ->
                    val server = group.server
                    val filteredSessions = group.sessions.filter { target ->
                        if (query.isBlank()) true
                        else {
                            val isActive = target.key == activeSessionKey
                            val sessionMatch = target.session.label.contains(query, ignoreCase = true) ||
                                server.label.contains(query, ignoreCase = true)
                            val activeWindowMatch = isActive && activeWindows.any { w ->
                                val pane = activeSelectedPane(w)
                                val programs = activePanePrograms(w)
                                val prog = programs.getOrNull(pane) ?: ProgramIdentity.Terminal
                                val blockId = w.blocks.getOrNull(pane)?.id.orEmpty()
                                val title = prog.tabTitle(w.label, w.blocks.getOrNull(pane)?.label.orEmpty(), 1, activeTitles[blockId].orEmpty())
                                val dir = activeDirectories[blockId].orEmpty()
                                title.contains(query, ignoreCase = true) || dir.contains(query, ignoreCase = true)
                            }
                            val catalogMatch = catalogBySession[server.id]?.get(target.session.id).orEmpty()
                                .any { PaneCatalog.matches(it, query) }
                            sessionMatch || activeWindowMatch || catalogMatch
                        }
                    }

                    if (filteredSessions.isNotEmpty() || query.isBlank()) {
                        item(key = "host:${server.id}") {
                            var hostMenu by remember { mutableStateOf(false) }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ServerGlyph(server.icon, Modifier.size(20.dp), colors.onSurfaceVariant)
                                Text(
                                    server.label,
                                    modifier = Modifier.weight(1f),
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box {
                                    Box(
                                        Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { hostMenu = true }
                                            .semantics { contentDescription = "${server.label} options" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        ChromeSymbol(ChromeIcon.MORE, Modifier.size(18.dp).rotate(90f), colors.onSurfaceVariant)
                                    }
                                    DropdownMenu(
                                        expanded = hostMenu,
                                        onDismissRequest = { hostMenu = false },
                                        shape = RoundedCornerShape(18.dp),
                                        containerColor = colors.surface,
                                        tonalElevation = 0.dp,
                                    ) {
                                        TerminalMenuItem("New session", ChromeIcon.ADD, enabled = true) {
                                            hostMenu = false
                                            onNewSession()
                                        }
                                        TerminalMenuItem("Refresh", ChromeIcon.REFRESH, enabled = true) {
                                            hostMenu = false
                                            onRefresh()
                                        }
                                        TerminalMenuItem("Servers", ChromeIcon.SERVER, enabled = true) {
                                            hostMenu = false
                                            onOpenServers()
                                        }
                                    }
                                }
                            }
                        }

                        filteredSessions.forEach { target ->
                            val sessionKey = target.key
                            val isCollapsed = sessionKey in collapsedSessions && query.isBlank()
                            val isActiveSession = sessionKey == activeSessionKey

                            item(key = "session:$sessionKey") {
                                var sessionMenu by remember { mutableStateOf(false) }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(Modifier.weight(1f)) {
                                            Text(
                                                target.session.label,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .combinedClickable(
                                                        role = Role.Button,
                                                        onLongClickLabel = "Session options",
                                                        onLongClick = { sessionMenu = true },
                                                        onClick = {
                                                            collapsedSessions = if (isCollapsed) {
                                                                collapsedSessions - sessionKey
                                                            } else {
                                                                collapsedSessions + sessionKey
                                                            }
                                                        },
                                                    ),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            DropdownMenu(
                                                expanded = sessionMenu,
                                                onDismissRequest = { sessionMenu = false },
                                                shape = RoundedCornerShape(18.dp),
                                                containerColor = colors.surface,
                                                tonalElevation = 0.dp,
                                            ) {
                                                TerminalMenuItem("New tab", ChromeIcon.ADD, enabled = true) {
                                                    sessionMenu = false
                                                    onNewTabInSession(target)
                                                }
                                                TerminalMenuItem("Rename session", ChromeIcon.EDIT, enabled = true) {
                                                    sessionMenu = false
                                                    renameSessionTarget = target
                                                }
                                                TerminalMenuItem("Close session", ChromeIcon.DELETE, enabled = true) {
                                                    sessionMenu = false
                                                    closeSessionTarget = target
                                                }
                                            }
                                        }
                                        Box(
                                            Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .border(1.dp, colors.onSurfaceVariant.copy(alpha = 0.35f), CircleShape)
                                                .clickable(role = Role.Button) { onNewTabInSession(target) }
                                                .semantics { contentDescription = "New tab in ${target.session.label}" },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            ChromeSymbol(ChromeIcon.ADD, Modifier.size(13.dp), colors.onSurfaceVariant)
                                        }
                                        Box(
                                            Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .clickable(role = Role.Button) {
                                                    collapsedSessions = if (isCollapsed) {
                                                        collapsedSessions - sessionKey
                                                    } else {
                                                        collapsedSessions + sessionKey
                                                    }
                                                }
                                                .semantics { contentDescription = if (isCollapsed) "Expand ${target.session.label}" else "Collapse ${target.session.label}" },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            ChromeSymbol(
                                                ChromeIcon.CHEVRON,
                                                Modifier.size(14.dp).rotate(if (isCollapsed) -90f else 0f),
                                                colors.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = !isCollapsed,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut(),
                                    ) {
                                        Column(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(cardBg)
                                                .border(0.75.dp, cardBorder, RoundedCornerShape(22.dp)),
                                        ) {
                                            if (isActiveSession && activeWindows.isNotEmpty()) {
                                                val visibleWindows = activeWindows.filterIndexed { idx, w ->
                                                    if (query.isBlank() || target.session.label.contains(query, ignoreCase = true) || server.label.contains(query, ignoreCase = true)) {
                                                        true
                                                    } else {
                                                        val pane = activeSelectedPane(w)
                                                        val prog = activePanePrograms(w).getOrNull(pane) ?: ProgramIdentity.Terminal
                                                        val blockId = w.blocks.getOrNull(pane)?.id.orEmpty()
                                                        val title = prog.tabTitle(w.label, w.blocks.getOrNull(pane)?.label.orEmpty(), idx + 1, activeTitles[blockId].orEmpty())
                                                        val dir = activeDirectories[blockId].orEmpty()
                                                        title.contains(query, ignoreCase = true) || dir.contains(query, ignoreCase = true)
                                                    }
                                                }
                                                visibleWindows.forEachIndexed { i, w ->
                                                    val pane = activeSelectedPane(w)
                                                    val programs = activePanePrograms(w)
                                                    val program = programs.getOrNull(pane) ?: ProgramIdentity.Terminal
                                                    val blockId = w.blocks.getOrNull(pane)?.id.orEmpty()
                                                    val title = program.tabTitle(w.label, w.blocks.getOrNull(pane)?.label.orEmpty(), i + 1, activeTitles[blockId].orEmpty())
                                                    val dir = activeDirectories[blockId].orEmpty()
                                                    val working = w.blocks.any { it.id in activeWorkingBlocks }
                                                    val unread = (tabAttention[w.id] ?: 0) > 0
                                                    HomeTabRow(
                                                        programs = programs,
                                                        paneIndex = pane,
                                                        title = title,
                                                        directory = dir,
                                                        selected = w.id == activeWindowId,
                                                        working = working,
                                                        unread = unread,
                                                        onClick = { onSelectActiveWindow(w.id) },
                                                        onClose = { onCloseActiveTab(w) },
                                                    )
                                                    if (i < visibleWindows.lastIndex) {
                                                        HorizontalDivider(
                                                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                                                            thickness = 0.5.dp,
                                                            color = dividerColor,
                                                        )
                                                    }
                                                }
                                            } else {
                                                val allSessionPanes = catalogBySession[server.id]?.get(target.session.id).orEmpty()
                                                val panesByBlock = allSessionPanes.associateBy { it.pane.block }
                                                val cachedTabs = sessionTabCache[sessionKey]
                                                    .orEmpty()
                                                    .takeIf { tabs ->
                                                        tabs.isNotEmpty() &&
                                                            (target.detail == null || target.detail.tabs > 0) &&
                                                            (allSessionPanes.isEmpty() || tabs.any { t -> t.window.blocks.any { it.id in panesByBlock } })
                                                    }
                                                    ?.filter { tab ->
                                                        if (query.isBlank() || target.session.label.contains(query, ignoreCase = true) || server.label.contains(query, ignoreCase = true)) {
                                                            true
                                                        } else {
                                                            tab.title.contains(query, ignoreCase = true) || tab.directory.contains(query, ignoreCase = true)
                                                        }
                                                    }
                                                if (!cachedTabs.isNullOrEmpty()) {
                                                    cachedTabs.forEachIndexed { i, tab ->
                                                        val blockPanes = tab.window.blocks.mapNotNull { panesByBlock[it.id] }
                                                        val tabWorking = blockPanes.any { it.activity == ActivityState.WORKING }
                                                        val tabUnread = blockPanes.any { it.activity != null && it.activity != ActivityState.WORKING && it.activity != ActivityState.IDLE }
                                                        val targetPane = tab.window.blocks.getOrNull(tab.paneIndex)?.let { panesByBlock[it.id] } ?: blockPanes.firstOrNull()
                                                        HomeTabRow(
                                                            programs = tab.programs,
                                                            paneIndex = tab.paneIndex,
                                                            title = tab.title,
                                                            directory = tab.directory,
                                                            selected = false,
                                                            working = tabWorking,
                                                            unread = tabUnread,
                                                            onClick = {
                                                                if (targetPane != null) onSelectCatalogPane(targetPane)
                                                                else onSelectSession(target.key)
                                                            },
                                                            onClose = { onCloseSessionTab(server, target.session.id, tab.window) },
                                                        )
                                                        if (i < cachedTabs.lastIndex) {
                                                            HorizontalDivider(
                                                                modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                                                                thickness = 0.5.dp,
                                                                color = dividerColor,
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    val sessionPanes = allSessionPanes.let { list ->
                                                        if (query.isBlank() || target.session.label.contains(query, ignoreCase = true) || server.label.contains(query, ignoreCase = true)) {
                                                            list
                                                        } else {
                                                            list.filter { PaneCatalog.matches(it, query) }
                                                        }
                                                    }
                                                    if (sessionPanes.isNotEmpty()) {
                                                        sessionPanes.forEachIndexed { i, paneTarget ->
                                                            HomeTabRow(
                                                                programs = listOf(paneTarget.pane.program),
                                                                paneIndex = 0,
                                                                title = paneTarget.title.ifBlank { paneTarget.pane.program.title },
                                                                directory = paneTarget.pane.directory,
                                                                selected = false,
                                                                working = paneTarget.activity == ActivityState.WORKING,
                                                                unread = paneTarget.activity != null && paneTarget.activity != ActivityState.WORKING && paneTarget.activity != ActivityState.IDLE,
                                                                onClick = { onSelectCatalogPane(paneTarget) },
                                                                onClose = { onCloseSessionPane(server, target.session.id, paneTarget.pane.block) },
                                                                closeLabel = "Close tab",
                                                            )
                                                            if (i < sessionPanes.lastIndex) {
                                                                HorizontalDivider(
                                                                    modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                                                                    thickness = 0.5.dp,
                                                                    color = dividerColor,
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        val subtitle = target.detail?.let { d ->
                                                            "${d.tabs} tab${if (d.tabs == 1) "" else "s"} · ${d.panes} pane${if (d.panes == 1) "" else "s"}"
                                                        }.orEmpty()
                                                        HomeTabRow(
                                                            programs = listOf(ProgramIdentity.Terminal),
                                                            paneIndex = 0,
                                                            title = target.session.label,
                                                            directory = subtitle,
                                                            selected = isActiveSession,
                                                            working = false,
                                                            unread = false,
                                                            onClick = { onSelectSession(target.key) },
                                                            onLongPress = { sessionMenu = true },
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
                }

                if (disconnectedServers.isNotEmpty() && query.isBlank()) {
                    item(key = "disconnected-hosts") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button, onClick = onOpenServers)
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ChromeSymbol(ChromeIcon.CHEVRON, Modifier.size(13.dp).rotate(-90f), colors.onSurfaceVariant)
                            Text(
                                "${disconnectedServers.size} Disconnected Host${if (disconnectedServers.size == 1) "" else "s"}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                }
            }

            // Rex iOS-style floating bottom bar: (Settings) on left, (Search | Palette) + (Activity) on right
            HomeBottomBar(
                modifier = Modifier.align(Alignment.BottomCenter),
                glassBg = glassBg,
                glassBorder = glassBorder,
                searchOpen = searchOpen,
                activityMode = activityMode,
                activityUnreadCount = activityUnreadCount,
                onOpenSettings = onOpenSettings,
                onToggleSearch = {
                    searchOpen = !searchOpen
                    if (!searchOpen) query = ""
                },
                onOpenCommandPalette = onOpenCommandPalette,
                onToggleActivity = { activityMode = !activityMode },
            )
        }
    }

    HomeSessionDialogs(
        closeSessionTarget = closeSessionTarget,
        onDismissClose = { closeSessionTarget = null },
        onConfirmClose = { target ->
            closeSessionTarget = null
            onCloseSession(target)
        },
        renameSessionTarget = renameSessionTarget,
        onDismissRename = { renameSessionTarget = null },
        onConfirmRename = { target, name ->
            if (onRenameSession(target, name)) renameSessionTarget = null
        },
    )
}

@Composable
private fun HomeSearchBar(
    visible: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    focusRequester: FocusRequester,
    cardBg: Color,
    glassBorder: Color,
) {
    val colors = MaterialTheme.colorScheme
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(cardBg)
                .border(0.75.dp, glassBorder, RoundedCornerShape(999.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ChromeSymbol(ChromeIcon.SEARCH, Modifier.size(16.dp), colors.onSurfaceVariant)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        "Search sessions & tabs…",
                        fontSize = 14.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = colors.onSurface, fontSize = 14.sp),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        if (query.isNotEmpty()) onQueryChange("") else onClose()
                    }
                    .semantics { contentDescription = "Close search" },
                contentAlignment = Alignment.Center,
            ) {
                ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(14.dp), colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HomeActivitySectionCard(
    title: String,
    targets: List<ActivityTarget>,
    collapsed: Boolean,
    cardBg: Color,
    cardBorder: Color,
    dividerColor: Color,
    onToggleCollapse: () -> Unit,
    onOpenTarget: (ActivityTarget) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggleCollapse)
                .padding(horizontal = 2.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant,
            )
            ChromeSymbol(
                ChromeIcon.CHEVRON,
                Modifier.size(14.dp).rotate(if (collapsed) -90f else 0f),
                colors.onSurfaceVariant,
            )
        }
        AnimatedVisibility(
            visible = !collapsed,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(cardBg)
                    .border(0.75.dp, cardBorder, RoundedCornerShape(22.dp)),
            ) {
                targets.forEachIndexed { idx, target ->
                    HomeActivityRow(
                        target = target,
                        onClick = { onOpenTarget(target) },
                    )
                    if (idx < targets.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                            thickness = 0.5.dp,
                            color = dividerColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeBottomBar(
    modifier: Modifier,
    glassBg: Color,
    glassBorder: Color,
    searchOpen: Boolean,
    activityMode: Boolean,
    activityUnreadCount: Int,
    onOpenSettings: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onToggleActivity: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(glassBg)
                .border(0.75.dp, glassBorder, CircleShape)
                .clickable(role = Role.Button, onClick = onOpenSettings)
                .semantics { contentDescription = "Settings" },
            contentAlignment = Alignment.Center,
        ) {
            ChromeSymbol(ChromeIcon.SETTINGS, Modifier.size(21.dp), colors.onSurface)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(glassBg)
                    .border(0.75.dp, glassBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onToggleSearch)
                        .semantics { contentDescription = "Search sessions and tabs" },
                    contentAlignment = Alignment.Center,
                ) {
                    ChromeSymbol(
                        ChromeIcon.SEARCH,
                        Modifier.size(19.dp),
                        if (searchOpen) colors.primary else colors.onSurface,
                    )
                }
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onOpenCommandPalette)
                        .semantics { contentDescription = "Command palette" },
                    contentAlignment = Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.CMD, Modifier.size(18.dp), colors.onSurface)
                }
            }

            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (activityMode) colors.primary else glassBg)
                    .border(0.75.dp, if (activityMode) colors.primary else glassBorder, CircleShape)
                    .clickable(role = Role.Button, onClick = onToggleActivity)
                    .semantics { contentDescription = if (activityMode) "Show sessions" else "Show activity" },
                contentAlignment = Alignment.Center,
            ) {
                ChromeSymbol(
                    ChromeIcon.EYE,
                    Modifier.size(21.dp),
                    if (activityMode) colors.onPrimary else colors.onSurface,
                )
                if (!activityMode && activityUnreadCount > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-10).dp, y = 10.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSessionDialogs(
    closeSessionTarget: SessionTarget?,
    onDismissClose: () -> Unit,
    onConfirmClose: (SessionTarget) -> Unit,
    renameSessionTarget: SessionTarget?,
    onDismissRename: () -> Unit,
    onConfirmRename: (SessionTarget, String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    closeSessionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = onDismissClose,
            title = { Text("Close session?") },
            text = { Text("Close “${target.session.label}” on ${target.server.label}? This ends all running tabs and panes in this session.") },
            confirmButton = {
                TextButton(onClick = { onConfirmClose(target) }) {
                    Text("Close", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissClose) {
                    Text("Cancel")
                }
            },
        )
    }

    renameSessionTarget?.let { target ->
        var draft by remember(target.key) { mutableStateOf(target.session.label) }
        AlertDialog(
            onDismissRequest = onDismissRename,
            title = { Text("Rename session") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    placeholder = { Text("Session name") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = draft.trim().isNotEmpty(),
                    onClick = { onConfirmRename(target, draft.trim()) },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRename) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeTabRow(
    programs: List<ProgramIdentity>,
    paneIndex: Int,
    title: String,
    directory: String,
    selected: Boolean,
    working: Boolean,
    unread: Boolean,
    onClick: () -> Unit,
    onClose: (() -> Unit)? = null,
    closeLabel: String = "Close tab",
    onLongPress: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val showDir = directory.isNotBlank() && !title.contains(directory, ignoreCase = true)
    val labelText = if (showDir) {
        buildAnnotatedString {
            append(title)
            append("  ")
            pushStyle(SpanStyle(color = colors.onSurfaceVariant.copy(alpha = 0.78f), fontWeight = FontWeight.Normal))
            append(directory)
            pop()
        }
    } else {
        buildAnnotatedString { append(title) }
    }
    var rowMenu by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = when {
                        onLongPress != null -> "Session options"
                        onClose != null -> "Tab options"
                        else -> null
                    },
                    onLongClick = when {
                        onLongPress != null -> onLongPress
                        onClose != null -> ({ rowMenu = true })
                        else -> null
                    },
                    onClick = onClick,
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.width(40.dp).height(32.dp), contentAlignment = Alignment.Center) {
                ProgramStack(programs, paneIndex, framed = true, fixedSlot = false)
            }
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (working && !title.startsWithBrailleSpinner()) {
                    BrailleWorkingSpinner(colors.onSurfaceVariant, fontSize = 14.sp)
                }
                Text(
                    labelText,
                    modifier = Modifier.weight(1f, fill = false),
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (unread) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                )
            }
            ChromeSymbol(
                ChromeIcon.CHEVRON,
                Modifier.size(13.dp).rotate(-90f),
                colors.onSurfaceVariant.copy(alpha = 0.55f),
            )
        }
        if (onClose != null) {
            DropdownMenu(
                expanded = rowMenu,
                onDismissRequest = { rowMenu = false },
                shape = RoundedCornerShape(18.dp),
                containerColor = colors.surface,
                tonalElevation = 0.dp,
            ) {
                TerminalMenuItem(closeLabel, ChromeIcon.DELETE, enabled = true) {
                    rowMenu = false
                    onClose()
                }
            }
        }
    }
}

@Composable
private fun HomeActivityRow(
    target: ActivityTarget,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val record = target.record
    val program = remember(record.program, record.title, record.blockLabel) {
        ProgramIdentity.enrichFromTitle(record.program, record.title, record.blockLabel)
    }
    val working = record.state == ActivityState.WORKING
    val age = remember(record.timestamp, working) { formatRelativeAge(record.timestamp, working) }

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(40.dp).height(32.dp), contentAlignment = Alignment.Center) {
            ProgramStack(listOf(program), 0, framed = true, fixedSlot = false)
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (working && !record.label.startsWithBrailleSpinner()) {
                    BrailleWorkingSpinner(colors.onSurfaceVariant, fontSize = 13.sp)
                }
                Text(
                    record.label,
                    modifier = Modifier.weight(1f, fill = false),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    record.sessionLabel.ifBlank { target.server.label },
                    modifier = Modifier.weight(1f),
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (age.isNotEmpty()) {
                    Text(
                        age,
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                    )
                }
            }
        }
        ChromeSymbol(
            ChromeIcon.CHEVRON,
            Modifier.size(13.dp).rotate(-90f),
            colors.onSurfaceVariant.copy(alpha = 0.55f),
        )
    }
}

private fun formatRelativeAge(timestampMs: Long, working: Boolean): String {
    if (working) return "now"
    if (timestampMs <= 0L) return ""
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "now"
        diffSec < 3600L -> "${diffSec / 60L}m"
        diffSec < 86400L -> "${diffSec / 3600L}h"
        else -> "${diffSec / 86400L}d"
    }
}

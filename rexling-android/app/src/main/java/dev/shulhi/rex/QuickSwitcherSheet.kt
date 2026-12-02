package dev.shulhi.rex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState

internal enum class QuickSwitchKind(val label: String, val singular: String, val navBonus: Int) {
    PANE("Panes", "Pane", 10),
    TAB("Tabs", "Tab", 7),
    SESSION("Sessions", "Session", 5),
    COMMAND("Commands", "Command", 0),
    SETTING("Settings", "Setting", -2),
}

internal enum class QuickSwitchScope(val label: String, val kind: QuickSwitchKind?, val prefix: Char?) {
    ALL("All", null, null),
    PANES("Panes", QuickSwitchKind.PANE, ':'),
    TABS("Tabs", QuickSwitchKind.TAB, '#'),
    SESSIONS("Sessions", QuickSwitchKind.SESSION, '@'),
    COMMANDS("Commands", QuickSwitchKind.COMMAND, '>'),
    SETTINGS("Settings", QuickSwitchKind.SETTING, ','),
}

internal fun formatIdleStatus(working: Boolean, lastActiveMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
    if (working) return "Working"
    val last = lastActiveMs ?: return ""
    val elapsedSec = ((nowMs - last) / 1000L).coerceAtLeast(0L)
    return when {
        elapsedSec < 60L -> "Idle now"
        elapsedSec < 3600L -> "Idle ${elapsedSec / 60L}m"
        elapsedSec < 86400L -> "Idle ${elapsedSec / 3600L}h"
        else -> "Idle ${elapsedSec / 86400L}d"
    }
}

internal data class QuickSwitchItem(
    val id: String,
    val kind: QuickSwitchKind,
    val title: String,
    val subtitle: String = "",
    val keywords: List<String> = emptyList(),
    val shortcut: String = "",
    val statusText: String = "",
    val program: ProgramIdentity? = null,
    val serverIcon: ServerIcon? = null,
    val chromeIcon: ChromeIcon = ChromeIcon.SEARCH,
    val isCurrent: Boolean = false,
    val isWorking: Boolean = false,
    val isUnread: Boolean = false,
    val checked: Boolean? = null,
    val destructive: Boolean = false,
    val searchOnly: Boolean = false,
    val run: () -> Unit = {},
)

internal object QuickSwitcherSearch {
    internal fun parseQuery(rawQuery: String, selectedScope: QuickSwitchScope): Pair<QuickSwitchScope, String> {
        val trimmed = rawQuery.trimStart()
        if (selectedScope == QuickSwitchScope.ALL && trimmed.isNotEmpty()) {
            val prefixScope = QuickSwitchScope.entries.firstOrNull { it.prefix == trimmed[0] }
            if (prefixScope != null) {
                return prefixScope to trimmed.drop(1).trim()
            }
        }
        return selectedScope to trimmed.trim()
    }

    internal fun filter(
        items: List<QuickSwitchItem>,
        rawQuery: String,
        selectedScope: QuickSwitchScope = QuickSwitchScope.ALL,
    ): List<QuickSwitchItem> {
        val (scope, query) = parseQuery(rawQuery, selectedScope)
        val scoped = if (scope.kind == null) items else items.filter { it.kind == scope.kind }
        if (query.isEmpty()) {
            val visible = if (scope == QuickSwitchScope.ALL) scoped.filterNot { it.searchOnly } else scoped
            return visible.sortedWith(
                compareBy<QuickSwitchItem> { it.kind.ordinal }
                    .thenByDescending { if (it.isUnread) 2 else if (it.isWorking) 1 else 0 }
                    .thenByDescending { if (it.isCurrent) 1 else 0 }
            )
        }
        val terms = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return scoped.filterNot { it.searchOnly }
        return scoped.mapIndexedNotNull { index, item ->
            val score = score(item, terms) ?: return@mapIndexedNotNull null
            Triple(score, index, item)
        }.sortedWith(
            compareByDescending<Triple<Int, Int, QuickSwitchItem>> { it.first }
                .thenBy { it.second }
        ).map { it.third }
    }

    private fun score(item: QuickSwitchItem, terms: List<String>): Int? {
        val title = item.title.lowercase()
        val subtitle = item.subtitle.lowercase()
        val kind = item.kind.label.lowercase()
        val keywords = item.keywords.map { it.lowercase() }
        var total = item.kind.navBonus
        for (term in terms) {
            val termScore = scoreTerm(term, title, subtitle, kind, keywords) ?: return null
            total += termScore
        }
        if (item.searchOnly) total -= 4
        if (item.isWorking || item.isUnread) total += 3
        return total
    }

    private fun scoreTerm(
        term: String,
        title: String,
        subtitle: String,
        kind: String,
        keywords: List<String>,
    ): Int? {
        if (title == term) return 120
        if (title.startsWith(term)) return 100
        if (wordStartsWith(title, term)) return 85
        if (title.contains(term)) return 70
        if (keywords.any { it == term }) return 65
        if (keywords.any { it.startsWith(term) }) return 55
        if (keywords.any { it.contains(term) }) return 45
        if (subtitle.startsWith(term) || wordStartsWith(subtitle, term)) return 40
        if (subtitle.contains(term)) return 32
        if (kind.startsWith(term)) return 25
        if (kind.contains(term)) return 20
        if (isSubsequence(term, title)) return 15
        return null
    }

    private fun wordStartsWith(text: String, term: String): Boolean {
        var boundary = true
        for (i in text.indices) {
            val ch = text[i]
            if (boundary && text.startsWith(term, startIndex = i)) return true
            boundary = !ch.isLetterOrDigit()
        }
        return false
    }

    private fun isSubsequence(needle: String, haystack: String): Boolean {
        if (needle.length < 2) return false
        var pos = 0
        for (ch in haystack) {
            if (ch == needle[pos]) {
                pos++
                if (pos == needle.length) return true
            }
        }
        return false
    }
}

private fun quickHighlight(text: String, query: String, accent: Color): AnnotatedString {
    val indices = CommandPaletteSearch.matchIndices(text, query)
    if (indices.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        for (i in indices) {
            if (i in text.indices) {
                addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold), i, i + 1)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun QuickSwitcherSheet(
    items: List<QuickSwitchItem>,
    onRefreshCatalog: () -> Unit,
    onClose: () -> Unit,
    hazeState: HazeState? = null,
) {
    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(QuickSwitchScope.ALL) }
    var selectedIndex by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        onRefreshCatalog()
        runCatching { focusRequester.requestFocus() }
    }

    val (effectiveScope, effectiveQuery) = remember(query, scope) {
        QuickSwitcherSearch.parseQuery(query, scope)
    }
    val filtered = remember(items, query, scope) {
        QuickSwitcherSearch.filter(items, query, scope)
    }
    val counts = remember(items) {
        val byKind = items.groupingBy { it.kind }.eachCount()
        mapOf(
            QuickSwitchScope.ALL to items.count { !it.searchOnly },
            QuickSwitchScope.PANES to (byKind[QuickSwitchKind.PANE] ?: 0),
            QuickSwitchScope.TABS to (byKind[QuickSwitchKind.TAB] ?: 0),
            QuickSwitchScope.SESSIONS to (byKind[QuickSwitchKind.SESSION] ?: 0),
            QuickSwitchScope.COMMANDS to (byKind[QuickSwitchKind.COMMAND] ?: 0),
            QuickSwitchScope.SETTINGS to (byKind[QuickSwitchKind.SETTING] ?: 0),
        )
    }

    LaunchedEffect(filtered.size, query, scope) {
        selectedIndex = 0
        if (filtered.isNotEmpty()) listState.scrollToItem(0)
    }

    fun executeItem(item: QuickSwitchItem, dismiss: () -> Unit) {
        dismiss()
        item.run()
    }

    val drawerSurface = Modifier.drawerFrost(hazeState, BottomSheetDefaults.ExpandedShape)
    DrawerSheet(onClose) { dismiss ->
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val colors = MaterialTheme.colorScheme
            val dark = colors.surface.luminance() <= .5f
            Column(
                drawerSurface
                    .fillMaxWidth()
                    .heightIn(min = 320.dp, max = maxHeight * 0.84f)
                    .imePadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
            ) {
                DrawerHandle(dismiss)
                // Search header with unified glass close button
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CommandPaletteSearchField(
                        query = query,
                        onQuery = { query = it },
                        onSubmit = {
                            val hit = filtered.getOrNull(selectedIndex) ?: filtered.firstOrNull()
                            if (hit != null) executeItem(hit, dismiss)
                        },
                        onEscape = dismiss,
                        onMoveSelection = { delta ->
                            if (filtered.isNotEmpty()) {
                                selectedIndex = (selectedIndex + delta).coerceIn(0, filtered.lastIndex)
                            }
                        },
                        placeholder = "Go to pane, tab, session, command…",
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester),
                    )
                    SheetGlassButton(
                        icon = ChromeIcon.CLOSE,
                        contentDescription = "Close",
                        onClick = dismiss,
                    )
                }

                // Scope filter pills
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(QuickSwitchScope.entries) { entry ->
                        val active = effectiveScope == entry
                        val count = counts[entry] ?: 0
                        val pillShape = RoundedCornerShape(999.dp)
                        Row(
                            Modifier
                                .clip(pillShape)
                                .background(
                                    if (active) colors.primary.copy(alpha = if (dark) 0.24f else 0.14f)
                                    else colors.onSurface.copy(alpha = if (dark) 0.08f else 0.05f),
                                )
                                .border(
                                    0.5.dp,
                                    if (active) colors.primary.copy(alpha = 0.5f)
                                    else colors.outlineVariant.copy(alpha = if (dark) 0.22f else 0.28f),
                                    pillShape,
                                )
                                .clickable(role = Role.Tab) {
                                    // If user had typed a prefix shortcut, strip it when tapping a pill
                                    if (scope == QuickSwitchScope.ALL && effectiveScope != QuickSwitchScope.ALL) {
                                        query = effectiveQuery
                                    }
                                    scope = entry
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                entry.label,
                                style = SettingsType.row.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (active) colors.primary else colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                            if (count > 0) {
                                Text(
                                    count.toString(),
                                    fontFamily = MonoUi,
                                    fontSize = 10.sp,
                                    color = if (active) colors.primary.copy(alpha = 0.85f) else colors.onSurfaceVariant.copy(alpha = 0.65f),
                                )
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "No matches for \"$effectiveQuery\"",
                            style = SettingsType.row.copy(fontWeight = FontWeight.Medium),
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            "Tip: prefix with : panes, # tabs, @ sessions, > commands, , settings",
                            style = SettingsType.detail.copy(fontSize = 11.sp),
                            color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                } else {
                    val grouped = effectiveQuery.isEmpty() && effectiveScope == QuickSwitchScope.ALL
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                            val showHeader = grouped && (index == 0 || filtered[index - 1].kind != item.kind)
                            if (showHeader) {
                                Text(
                                    item.kind.label.uppercase(),
                                    style = SettingsType.section.copy(fontSize = 11.sp, letterSpacing = 0.8.sp),
                                    color = colors.onSurfaceVariant.copy(alpha = 0.75f),
                                    modifier = Modifier.padding(
                                        start = 10.dp,
                                        end = 10.dp,
                                        top = if (index == 0) 2.dp else 10.dp,
                                        bottom = 4.dp,
                                    ),
                                )
                            }
                            QuickSwitchRow(
                                item = item,
                                query = effectiveQuery,
                                highlighted = index == selectedIndex,
                                showKindTag = !grouped && effectiveScope == QuickSwitchScope.ALL,
                                onClick = { executeItem(item, dismiss) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun QuickSwitchRow(
    item: QuickSwitchItem,
    query: String,
    highlighted: Boolean,
    showKindTag: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val rowBg = if (highlighted) {
        colors.primary.copy(alpha = if (dark) 0.16f else 0.10f)
    } else Color.Transparent
    val accent = if (item.destructive) colors.error else colors.primary
    val iconTint = when {
        item.destructive -> colors.error
        item.isCurrent -> colors.primary
        highlighted -> colors.primary
        else -> colors.onSurfaceVariant
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(
                    if (item.isCurrent) colors.primary.copy(alpha = if (dark) 0.20f else 0.12f)
                    else colors.onSurface.copy(alpha = if (dark) 0.08f else 0.05f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                item.program != null -> ProgramIcon(item.program, Modifier.size(18.dp))
                item.serverIcon != null -> ServerGlyph(item.serverIcon, Modifier.size(16.dp), iconTint)
                else -> ChromeSymbol(item.chromeIcon, Modifier.size(16.dp), iconTint)
            }
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    quickHighlight(item.title, query, accent),
                    style = SettingsType.row.copy(
                        fontSize = 14.sp,
                        fontWeight = if (item.isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (item.destructive) colors.error else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.isWorking) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B)),
                    )
                } else if (item.isUnread) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                    )
                }
            }
            if (item.subtitle.isNotBlank()) {
                Text(
                    quickHighlight(item.subtitle, query, accent),
                    style = SettingsType.detail.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (item.statusText.isNotBlank()) {
            Text(
                item.statusText,
                fontFamily = MonoUi,
                fontSize = 10.sp,
                color = if (item.isWorking) Color(0xFFF59E0B) else colors.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
            )
        }

        if (item.isCurrent) {
            Text(
                "Active",
                fontFamily = MonoUi,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = colors.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.primary.copy(alpha = if (dark) 0.20f else 0.12f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        } else if (item.checked == true) {
            Text(
                "✓",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
            )
        } else if (showKindTag) {
            Text(
                item.kind.singular,
                fontFamily = MonoUi,
                fontSize = 10.sp,
                color = colors.onSurfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        if (item.shortcut.isNotBlank()) {
            Text(
                item.shortcut,
                fontFamily = MonoUi,
                fontSize = 10.sp,
                color = colors.onSurfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

internal fun buildQuickSwitchItems(
    windows: List<WindowItem>,
    activeWindowId: String,
    activeBlockId: String,
    programs: Map<String, ProgramIdentity>,
    titles: Map<String, String>,
    directories: Map<String, String>,
    workingBlocks: Set<String>,
    unreadPanes: Set<String>,
    unreadTabs: Set<String>,
    paneLastActiveMs: Map<String, Long> = emptyMap(),
    nowMs: Long = System.currentTimeMillis(),
    preferGeneratedTitles: Boolean,
    sessionTargets: List<SessionTarget>,
    currentSessionKey: String,
    activeServerId: String,
    activeSessionId: String,
    paneCatalogSources: List<PaneCatalogSource>,
    paletteItems: List<CommandPaletteItem>,
    onSelectPaneInActiveSession: (windowId: String, blockId: String) -> Unit,
    onSelectCatalogPane: (PaneCatalogTarget) -> Unit,
    onSelectTab: (windowId: String) -> Unit,
    onSelectSession: (sessionKey: String) -> Unit,
): List<QuickSwitchItem> = buildList {
    // 1. Live panes in the active session (across all tabs)
    windows.forEachIndexed { tabIndex, tab ->
        val tabName = tab.label.ifBlank { "Tab ${tabIndex + 1}" }
        for (block in tab.blocks) {
            val program = programs[block.id] ?: ProgramIdentity.Terminal
            val rawTitle = titles[block.id].orEmpty()
            val title = if (preferGeneratedTitles) {
                program.paneTitle(block.label, "")
            } else {
                program.paneTitle(block.label, rawTitle)
            }
            val dir = directories[block.id].orEmpty()
            val subtitle = listOf(tabName, dir).filter { it.isNotBlank() }.joinToString(" · ")
            add(
                QuickSwitchItem(
                    id = "qs:pane:${tab.id}:${block.id}",
                    kind = QuickSwitchKind.PANE,
                    title = title,
                    subtitle = subtitle,
                    keywords = listOfNotNull(
                        program.label,
                        program.executable,
                        program.kind.name,
                        tabName,
                        block.label,
                        rawTitle,
                        dir,
                        "pane",
                        "terminal",
                    ).filter { it.isNotBlank() },
                    program = program,
                    statusText = formatIdleStatus(block.id in workingBlocks, paneLastActiveMs[block.id], nowMs),
                    isCurrent = tab.id == activeWindowId && block.id == activeBlockId,
                    isWorking = block.id in workingBlocks,
                    isUnread = block.id in unreadPanes,
                    run = { onSelectPaneInActiveSession(tab.id, block.id) },
                ),
            )
        }
    }

    // 2. Panes from other sessions / servers via paneCatalogSources
    for (source in paneCatalogSources) {
        for (target in source.panes) {
            if (target.server.id == activeServerId && target.session.id == activeSessionId) continue
            val subtitle = listOf(
                target.session.label,
                target.server.label.takeIf { paneCatalogSources.size > 1 },
                target.pane.directory,
            ).filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
            add(
                QuickSwitchItem(
                    id = "qs:catalog:${target.key}",
                    kind = QuickSwitchKind.PANE,
                    title = target.title,
                    subtitle = subtitle,
                    keywords = listOf(
                        target.pane.program.label,
                        target.pane.program.executable,
                        target.pane.program.kind.name,
                        target.session.label,
                        target.server.label,
                        target.pane.label,
                        target.pane.title,
                        target.pane.directory,
                        "pane",
                    ).filter { it.isNotBlank() },
                    program = target.pane.program,
                    isWorking = target.activity == ActivityState.WORKING,
                    isUnread = target.activity == ActivityState.BLOCKED || target.activity == ActivityState.ERROR || target.activity == ActivityState.DONE,
                    run = { onSelectCatalogPane(target) },
                ),
            )
        }
    }

    // 3. Tabs in the active session
    windows.forEachIndexed { index, tab ->
        val firstBlock = tab.blocks.firstOrNull()
        val firstProgram = programs[firstBlock?.id] ?: ProgramIdentity.Terminal
        val title = tab.label.ifBlank {
            firstProgram.tabTitle(tab.label, firstBlock?.label.orEmpty(), index + 1, titles[firstBlock?.id].orEmpty())
        }
        val programNames = tab.blocks.mapNotNull { b ->
            programs[b.id]?.takeUnless { it.pending }?.label?.takeIf { it.isNotBlank() }
        }.distinct()
        val paneCount = "${tab.blocks.size} pane${if (tab.blocks.size == 1) "" else "s"}"
        val subtitle = (listOf(paneCount) + programNames.take(3)).joinToString(" · ")
        add(
            QuickSwitchItem(
                id = "qs:tab:${tab.id}",
                kind = QuickSwitchKind.TAB,
                title = title,
                subtitle = subtitle,
                keywords = listOf("tab", "window", title) + programNames,
                chromeIcon = ChromeIcon.TAB,
                isCurrent = tab.id == activeWindowId,
                isWorking = tab.blocks.any { it.id in workingBlocks },
                isUnread = tab.id in unreadTabs,
                run = { onSelectTab(tab.id) },
            ),
        )
    }

    // 4. Sessions across all connected servers
    for (target in sessionTargets) {
        val counts = target.detail?.let { d ->
            buildList {
                if (d.tabs > 0) add("${d.tabs} tab${if (d.tabs == 1) "" else "s"}")
                if (d.panes > 0) add("${d.panes} pane${if (d.panes == 1) "" else "s"}")
            }.joinToString(" · ")
        }.orEmpty()
        val subtitle = listOf(target.server.label, counts).filter { it.isNotBlank() }.joinToString(" · ")
        add(
            QuickSwitchItem(
                id = "qs:session:${target.key}",
                kind = QuickSwitchKind.SESSION,
                title = target.session.label,
                subtitle = subtitle,
                keywords = listOf("session", "project", target.session.label, target.server.label),
                serverIcon = target.server.icon,
                isCurrent = target.key == currentSessionKey,
                run = { onSelectSession(target.key) },
            ),
        )
    }

    // 5. Commands, Rex actions, Custom snippets, Settings, and Themes
    for (item in paletteItems) {
        if (!item.enabled) continue
        if (item.id == "nav:go-anything" || item.id.startsWith("tab:") || item.id.startsWith("session:")) continue
        val kind = when (item.category) {
            CommandCategory.SETTINGS, CommandCategory.THEMES -> QuickSwitchKind.SETTING
            else -> QuickSwitchKind.COMMAND
        }
        add(
            QuickSwitchItem(
                id = "qs:cmd:${item.id}",
                kind = kind,
                title = item.title,
                subtitle = item.subtitle,
                keywords = item.keywords + item.category.label,
                shortcut = item.shortcut,
                chromeIcon = item.icon,
                checked = item.checked,
                destructive = item.destructive,
                searchOnly = item.searchOnly,
                run = item.run,
            ),
        )
    }
}


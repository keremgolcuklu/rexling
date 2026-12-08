package dev.shulhi.rex

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import org.json.JSONArray

internal enum class PathPickerMode { DIRECTORY, INSERT_PATH, VIEW_FILE }

internal data class DirectoryCandidate(
    val path: String,
    val label: String,
    val isCurrent: Boolean = false,
    val isRecent: Boolean = false,
    val isFile: Boolean = false,
)

internal object DirectoryJumpStore {
    private const val PREFS = "rex"
    private const val KEY_RECENT = "recent_directories"
    private const val MAX_RECENT = 25

    fun sanitizePath(raw: String): String =
        raw.filterNot { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }
            .trim()
            .take(1024)

    fun shellEscapeDirectory(rawPath: String): String {
        val clean = sanitizePath(rawPath)
        if (clean.isEmpty()) return "''"
        if (clean == "~") return "~"
        if (clean.startsWith("~/")) {
            val rest = clean.substring(2)
            if (rest.isEmpty()) return "~/"
            return "~/'${rest.replace("'", "'\\''")}'"
        }
        return "'${clean.replace("'", "'\\''")}'"
    }

    fun buildCdCommand(rawPath: String): String {
        val clean = sanitizePath(rawPath)
        if (clean.isEmpty()) return ""
        return "cd ${shellEscapeDirectory(clean)}"
    }

    fun encodeRecent(paths: List<String>): String =
        JSONArray().apply {
            paths.map(::sanitizePath).filter { it.isNotEmpty() }.distinct().take(MAX_RECENT).forEach(::put)
        }.toString()

    fun decodeRecent(raw: String?): List<String> = runCatching {
        val arr = JSONArray(raw ?: return emptyList())
        buildList {
            for (i in 0 until arr.length()) {
                val value = sanitizePath(arr.optString(i))
                if (value.isNotEmpty() && value !in this) add(value)
                if (size >= MAX_RECENT) break
            }
        }
    }.getOrDefault(emptyList())

    fun recordRecent(existing: List<String>, rawPath: String): List<String> {
        val clean = sanitizePath(rawPath)
        if (clean.isEmpty()) return existing
        return (listOf(clean) + existing.filterNot { it == clean }).take(MAX_RECENT)
    }

    fun removeRecent(existing: List<String>, rawPath: String): List<String> =
        existing.filterNot { it == rawPath }

    fun loadRecent(context: Context): List<String> =
        decodeRecent(context.getSharedPreferences(PREFS, 0).getString(KEY_RECENT, null))

    fun saveRecent(context: Context, paths: List<String>) {
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY_RECENT, encodeRecent(paths)).apply()
    }

    fun collectCandidates(
        currentDirectory: String,
        recentDirectories: List<String>,
        windows: List<WindowItem>,
        directories: Map<String, String>,
        catalogDirectories: List<Pair<String, String>>,
    ): List<DirectoryCandidate> {
        val currentClean = sanitizePath(currentDirectory)
        val seen = linkedMapOf<String, DirectoryCandidate>()

        fun offer(rawPath: String, label: String, isRecent: Boolean = false) {
            val clean = sanitizePath(rawPath)
            if (clean.isEmpty()) return
            val existing = seen[clean]
            if (existing == null) {
                seen[clean] = DirectoryCandidate(
                    path = clean,
                    label = label,
                    isCurrent = clean == currentClean,
                    isRecent = isRecent,
                )
            } else if (isRecent && !existing.isRecent) {
                seen[clean] = existing.copy(isRecent = true)
            }
        }

        // 1. Recent user jumps first
        for (path in recentDirectories) {
            offer(path, label = "Recent", isRecent = true)
        }
        // 2. Active session open tabs/panes
        windows.forEachIndexed { index, window ->
            val tabName = window.label.ifBlank { "Tab ${index + 1}" }
            for (block in window.blocks) {
                val dir = directories[block.id].orEmpty()
                if (dir.isNotBlank()) {
                    val label = if (block.label.isNotBlank() && block.label != tabName) "$tabName · ${block.label}" else tabName
                    offer(dir, label = label)
                }
            }
        }
        // 3. Other sessions on the same server
        for ((dir, sessionLabel) in catalogDirectories) {
            offer(dir, label = sessionLabel.ifBlank { "Session" })
        }
        // Ensure current directory is always present if non-empty
        if (currentClean.isNotEmpty() && currentClean !in seen) {
            seen[currentClean] = DirectoryCandidate(path = currentClean, label = "Current", isCurrent = true)
        }
        return seen.values.toList()
    }

    fun splitQueryForListDir(rawQuery: String): Pair<String, String> {
        val clean = sanitizePath(rawQuery)
        if (clean.isEmpty()) return "" to ""
        if (clean == "~" || clean == "~/") return "~" to ""
        if (clean == "/") return "/" to ""
        if (clean.endsWith("/")) {
            val dir = clean.trimEnd('/').ifEmpty { "/" }
            return dir to ""
        }
        val slash = clean.lastIndexOf('/')
        if (slash < 0) return "" to clean
        val dir = clean.substring(0, slash).ifEmpty { "/" }
        val prefix = clean.substring(slash + 1)
        return dir to prefix
    }

    fun formatDisplayPath(basePath: String, entryName: String, home: String): String {
        val cleanBase = sanitizePath(basePath)
        val cleanEntry = sanitizePath(entryName)
        if (cleanEntry.isEmpty()) return shortenHome(cleanBase, home)
        val joined = when {
            cleanBase.isEmpty() -> cleanEntry
            cleanBase == "/" -> "/$cleanEntry"
            else -> "${cleanBase.trimEnd('/')}/$cleanEntry"
        }
        return shortenHome(joined, home)
    }

    fun shortenHome(rawPath: String, home: String): String {
        val clean = sanitizePath(rawPath)
        val cleanHome = sanitizePath(home).trimEnd('/')
        if (cleanHome.isEmpty()) return clean
        return when {
            clean == cleanHome -> "~"
            clean.startsWith("$cleanHome/") -> "~/" + clean.removePrefix("$cleanHome/")
            else -> clean
        }
    }

    fun filterCandidates(candidates: List<DirectoryCandidate>, rawQuery: String): List<DirectoryCandidate> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return candidates
        val terms = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return candidates
        return candidates.filter { item ->
            val pathLower = item.path.lowercase()
            val labelLower = item.label.lowercase()
            terms.all { term -> pathLower.contains(term) || labelLower.contains(term) }
        }
    }
}

@Composable
internal fun GoToDirectorySheet(
    candidates: List<DirectoryCandidate>,
    dirListing: DirListing? = null,
    mode: PathPickerMode = PathPickerMode.DIRECTORY,
    enabled: Boolean,
    hazeState: HazeState? = null,
    onRequestDirListing: (requestId: Long, path: String, prefix: String, files: Boolean) -> Unit = { _, _, _, _ -> },
    onJump: (String) -> Unit,
    onCopyPath: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClose: () -> Unit,
) {
    val insertMode = mode == PathPickerMode.INSERT_PATH
    val viewFileMode = mode == PathPickerMode.VIEW_FILE
    val includeFiles = insertMode || viewFileMode
    var query by remember { mutableStateOf("") }
    var nextRequestId by remember { mutableStateOf(1L) }
    var activeRequestId by remember { mutableStateOf(0L) }
    val focusRequester = remember { FocusRequester() }
    val filtered = remember(candidates, query) { DirectoryJumpStore.filterCandidates(candidates, query) }
    val trimmedQuery = remember(query) { DirectoryJumpStore.sanitizePath(query) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(query, includeFiles) {
        val (dirPath, prefix) = DirectoryJumpStore.splitQueryForListDir(query)
        if (query.isNotEmpty() && !query.endsWith("/")) {
            kotlinx.coroutines.delay(120)
        }
        val reqId = nextRequestId
        nextRequestId += 1
        activeRequestId = reqId
        onRequestDirListing(reqId, dirPath, prefix, includeFiles)
    }

    val remoteCandidates = remember(dirListing, activeRequestId, filtered, query) {
        val listing = dirListing ?: return@remember emptyList()
        if (listing.status != "ok" || listing.requestId < activeRequestId) return@remember emptyList()
        val (_, prefix) = DirectoryJumpStore.splitQueryForListDir(query)
        val showHidden = prefix.startsWith(".")
        val existing = filtered.mapTo(hashSetOf()) { it.path }
        listing.entries
            .asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .sortedWith(compareBy<DirListingEntry> { it.isFile }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            .mapNotNull { entry ->
                val path = DirectoryJumpStore.formatDisplayPath(listing.path, entry.name, listing.home)
                if (path.isEmpty() || path in existing) null
                else DirectoryCandidate(
                    path = path,
                    label = when {
                        entry.isFile && entry.symlink -> "File · Symlink"
                        entry.isFile -> "File"
                        entry.symlink -> "Symlink"
                        else -> "Folder"
                    },
                    isFile = entry.isFile,
                )
            }
            .toList()
    }
    val showDirectJump = trimmedQuery.isNotEmpty() &&
        filtered.none { it.path == trimmedQuery } &&
        remoteCandidates.none { it.path == trimmedQuery }

    SettingsDrawer(
        title = when (mode) {
            PathPickerMode.DIRECTORY -> "Go to Directory"
            PathPickerMode.INSERT_PATH -> "Insert Path"
            PathPickerMode.VIEW_FILE -> "Browse & View File"
        },
        closeDescription = when (mode) {
            PathPickerMode.DIRECTORY -> "Close Go to Directory"
            PathPickerMode.INSERT_PATH -> "Close Insert Path"
            PathPickerMode.VIEW_FILE -> "Close Browse & View File"
        },
        onClose = onClose,
        hazeState = hazeState,
        subtitle = when (mode) {
            PathPickerMode.DIRECTORY -> "Tap to cd, chevron to browse subfolders, or copy path"
            PathPickerMode.INSERT_PATH -> "Tap to insert escaped path, chevron to browse folders"
            PathPickerMode.VIEW_FILE -> "Tap a folder to browse, tap a file to view on this device"
        },
    ) {
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (includeFiles) "Browse files or folders (e.g. ~/Desktop/)" else "Filter or browse path (e.g. ~/Desktop)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    val target = when {
                        remoteCandidates.isNotEmpty() && trimmedQuery.isNotEmpty() -> remoteCandidates.first().path
                        showDirectJump -> trimmedQuery
                        filtered.isNotEmpty() -> filtered.first().path
                        else -> trimmedQuery
                    }
                    if (enabled && target.isNotEmpty()) {
                        onJump(target)
                        onClose()
                    }
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 420.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showDirectJump) {
                item(key = "direct:$trimmedQuery") {
                    DirectoryJumpRow(
                        path = trimmedQuery,
                        subtitle = when (mode) {
                            PathPickerMode.DIRECTORY -> "Run ${DirectoryJumpStore.buildCdCommand(trimmedQuery)}"
                            PathPickerMode.INSERT_PATH -> "Insert ${DirectoryJumpStore.shellEscapeDirectory(trimmedQuery)}"
                            PathPickerMode.VIEW_FILE -> "Open file $trimmedQuery"
                        },
                        isFile = viewFileMode,
                        enabled = enabled,
                        removable = false,
                        onJump = {
                            onJump(trimmedQuery)
                            onClose()
                        },
                        onBrowse = {
                            query = if (trimmedQuery.endsWith("/")) trimmedQuery else "$trimmedQuery/"
                        },
                        onCopy = { onCopyPath(trimmedQuery) },
                        onRemove = null,
                    )
                }
            }
            if (remoteCandidates.isNotEmpty()) {
                items(remoteCandidates, key = { "remote:${it.path}" }) { item ->
                    DirectoryJumpRow(
                        path = item.path,
                        subtitle = item.label,
                        isFile = item.isFile,
                        enabled = enabled || (viewFileMode && !item.isFile),
                        removable = false,
                        onJump = {
                            if (viewFileMode && !item.isFile) {
                                query = if (item.path.endsWith("/")) item.path else "${item.path}/"
                            } else {
                                onJump(item.path)
                                onClose()
                            }
                        },
                        onBrowse = if (item.isFile) null else ({
                            query = if (item.path.endsWith("/")) item.path else "${item.path}/"
                        }),
                        onCopy = { onCopyPath(item.path) },
                        onRemove = null,
                    )
                }
            }
            if (filtered.isEmpty() && remoteCandidates.isEmpty() && !showDirectJump) {
                item(key = "empty") {
                    Text(
                        if (includeFiles) "No matching files or folders. Type a path above." else "No known directories yet. Type a path above to jump.",
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp),
                        style = SettingsType.detail,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else {
                items(filtered, key = { it.path }) { item ->
                    val subtitle = buildList {
                        if (item.isCurrent) add("Current")
                        if (item.label.isNotBlank() && (!item.isCurrent || item.label != "Current")) add(item.label)
                    }.joinToString(" · ")
                    DirectoryJumpRow(
                        path = item.path,
                        subtitle = subtitle,
                        isFile = item.isFile,
                        enabled = enabled || viewFileMode,
                        removable = item.isRecent,
                        onJump = {
                            if (viewFileMode) {
                                query = if (item.path.endsWith("/")) item.path else "${item.path}/"
                            } else {
                                onJump(item.path)
                                onClose()
                            }
                        },
                        onBrowse = {
                            query = if (item.path.endsWith("/")) item.path else "${item.path}/"
                        },
                        onCopy = { onCopyPath(item.path) },
                        onRemove = if (item.isRecent) ({ onRemoveRecent(item.path) }) else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryJumpRow(
    path: String,
    subtitle: String,
    isFile: Boolean,
    enabled: Boolean,
    removable: Boolean,
    onJump: () -> Unit,
    onBrowse: (() -> Unit)?,
    onCopy: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant.copy(alpha = .4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onJump)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChromeSymbol(if (isFile) ChromeIcon.FILE else ChromeIcon.FOLDER, color = colors.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                path,
                style = SettingsType.row,
                fontFamily = MonoUi,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = SettingsType.detail,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onBrowse != null) {
            ChromeButton(ChromeIcon.RIGHT, "Browse inside $path", onClick = onBrowse)
        }
        ChromeButton(ChromeIcon.COPY, "Copy path $path", onClick = onCopy)
        if (removable && onRemove != null) {
            ChromeButton(ChromeIcon.CLOSE, "Forget recent directory $path", onClick = onRemove)
        }
    }
}

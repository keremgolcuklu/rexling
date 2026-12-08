package dev.shulhi.rex

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

internal data class TerminalCloseTarget(
    val session: String,
    val id: String,
    val label: String,
    val tab: Boolean,
    val blocks: List<String>,
)

@Stable
internal class WorkspaceSheetState(
    homeOpenState: MutableState<Boolean>,
    preferencesPageState: MutableState<SettingsPage?>,
) {
    var homeOpen by homeOpenState
    var preferencesPage by preferencesPageState

    var servers by mutableStateOf(false)
    var addServer by mutableStateOf(false)
    var forwards by mutableStateOf(false)
    var picker by mutableStateOf("")
    var newSession by mutableStateOf(false)
    var menu by mutableStateOf(false)
    var menuFocusSearch by mutableStateOf(false)
    var quickSwitcherOpen by mutableStateOf(false)
    var appearance by mutableStateOf(false)
    var about by mutableStateOf(false)
    var networkSettings by mutableStateOf(false)
    var sshKeysSettings by mutableStateOf(false)
    var preferencesOpen by mutableStateOf(false)
    var returnToPreferences by mutableStateOf(false)
    var neovimSettings by mutableStateOf(false)
    var toolbarSettings by mutableStateOf(false)
    var controlSettings by mutableStateOf(false)
    var alerts by mutableStateOf(false)
    var closeTarget by mutableStateOf<TerminalCloseTarget?>(null)
    var fontPicker by mutableStateOf(false)
    var terminalSearchOpen by mutableStateOf(false)
    var tabOverview by mutableStateOf(false)
    var customCommandsOpen by mutableStateOf(false)
    var paletteRename by mutableStateOf<TerminalRenameTarget?>(null)
    var diagnosticsOpen by mutableStateOf(false)
    var composerOpen by mutableStateOf(false)
    var goToDirectoryOpen by mutableStateOf(false)
    var insertPathOpen by mutableStateOf(false)
    var viewFileOpen by mutableStateOf(false)
    var readOutputOpen by mutableStateOf(false)
    var textViewerContent by mutableStateOf<TextViewerContent?>(null)
    var dockFloatingPane by mutableStateOf<String?>(null)

    fun isPaneObscured(activityVisible: Boolean): Boolean =
        homeOpen || menu || quickSwitcherOpen || goToDirectoryOpen || insertPathOpen || viewFileOpen ||
            readOutputOpen || textViewerContent != null || activityVisible || picker.isNotEmpty() ||
            preferencesOpen || networkSettings || sshKeysSettings || servers || addServer ||
            forwards || newSession || appearance || about || neovimSettings || toolbarSettings ||
            controlSettings || alerts || fontPicker || closeTarget != null || dockFloatingPane != null

    fun needsWorkspaceBackdrop(hasActivePrompt: Boolean, activityVisible: Boolean): Boolean =
        hasActivePrompt || quickSwitcherOpen || goToDirectoryOpen || insertPathOpen || viewFileOpen ||
            readOutputOpen || textViewerContent != null || customCommandsOpen || forwards || preferencesOpen ||
            servers || networkSettings || sshKeysSettings || appearance || about || neovimSettings ||
            toolbarSettings || controlSettings || fontPicker || alerts ||
            picker == "tabs" || picker == "panes" || picker == "sessions" ||
            activityVisible || dockFloatingPane != null

    fun canHandleHomeBack(activityVisible: Boolean, hasActivePrompt: Boolean): Boolean =
        !homeOpen && !composerOpen && !terminalSearchOpen && !tabOverview && !menu &&
            !quickSwitcherOpen && !goToDirectoryOpen && !insertPathOpen && !viewFileOpen &&
            !readOutputOpen && textViewerContent == null && picker.isEmpty() && !preferencesOpen && !servers &&
            !activityVisible && !diagnosticsOpen && !customCommandsOpen && !forwards &&
            !appearance && !about && !neovimSettings && !toolbarSettings && !controlSettings &&
            !fontPicker && !alerts && !newSession && !addServer && closeTarget == null &&
            paletteRename == null && dockFloatingPane == null && !hasActivePrompt

    fun canMinimizeFloatingBack(activityVisible: Boolean): Boolean =
        !newSession && !appearance && !about && !neovimSettings && !alerts && !fontPicker &&
            closeTarget == null && picker.isEmpty() && !preferencesOpen && !quickSwitcherOpen &&
            !activityVisible

    fun openCommandPalette(focusSearch: Boolean = true) {
        quickSwitcherOpen = false
        menuFocusSearch = focusSearch
        menu = true
    }

    fun closeCommandPalette() {
        menu = false
        menuFocusSearch = false
    }

    fun openQuickSwitcher() {
        menu = false
        menuFocusSearch = false
        quickSwitcherOpen = true
    }

    fun openSubSheetFromPreferences(open: () -> Unit) {
        preferencesOpen = false
        returnToPreferences = true
        open()
    }

    fun closeSubSheet(clear: () -> Unit) {
        clear()
        returnToPreferences = false
        preferencesPage = null
    }

    fun backToPreferences(clear: () -> Unit): (() -> Unit)? =
        if (returnToPreferences) {
            {
                clear()
                returnToPreferences = false
                preferencesOpen = true
            }
        } else null
}

@Composable
internal fun rememberWorkspaceSheetState(): WorkspaceSheetState {
    val homeOpenState = rememberSaveable { mutableStateOf(false) }
    val preferencesPageState = rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    return remember(homeOpenState, preferencesPageState) {
        WorkspaceSheetState(homeOpenState, preferencesPageState)
    }
}

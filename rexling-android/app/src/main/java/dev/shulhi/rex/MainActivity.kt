package dev.shulhi.rex

import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.ui.platform.LocalContext
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private val model: RexModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) installLaunchReveal()
        consumeAlert(intent)
        enableEdgeToEdge(statusBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),navigationBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            val dark=when(model.appearance) {Appearance.SYSTEM->isSystemInDarkTheme();Appearance.DARK->true;Appearance.LIGHT->false}
            val immersive=model.immersiveStatusBar
            LaunchedEffect(immersive) {window.applyImmersiveStatusBar(immersive)}
            SideEffect {WindowCompat.getInsetsController(window,window.decorView).isAppearanceLightStatusBars=!dark}
            CompositionLocalProvider(LocalImmersiveStatusBar provides immersive) {
                RexTheme(dark,model.theme(dark),model.tintWithTheme) {RexApp(model)}
            }
        }
    }
    private fun consumeAlert(intent: Intent?) {
        AlertDestinations(BackgroundAlerts.preferences(this)).consume(intent?.data)?.let(model::openAlert)
        intent?.data=null
    }
    override fun onNewIntent(intent: Intent) {super.onNewIntent(intent);consumeAlert(intent)}
    override fun onWindowFocusChanged(hasFocus: Boolean) {super.onWindowFocusChanged(hasFocus);model.windowFocusChanged(hasFocus)}
    override fun onStart(){super.onStart();BackgroundAlerts.foreground.value=true;model.resume()}
    override fun onStop(){if(!isChangingConfigurations) BackgroundAlerts.foreground.value=false;model.pause();super.onStop()}
}

@Composable internal fun RexTheme(dark: Boolean,theme: AppTheme,tintWithTheme: Boolean=false,content: @Composable ()->Unit) {
    CompositionLocalProvider(LocalTerminalPalette provides theme.terminal) {
        MaterialTheme(colorScheme=rexColorScheme(dark,theme.ui,theme.terminal,tintWithTheme),typography=RexTypography,content=content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RexApp(model: RexModel) {
    val client=model.activeClient
    val noticeHaze=remember {HazeState()}
    val captureNotice=rememberBackdropCapture(PortForwards.linkNotice!=null)
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalKeepScreenAwake provides model.keepScreenAwake,
            LocalTerminalColorOptions provides TerminalColorOptions(model.improveTextContrast,model.forceThemePalette),
            LocalTerminalSelectionOptions provides TerminalSelectionOptions(model.copyOnSelection,model.playAnimationOnCopy,model.roundedSelectionCorners),
            LocalTerminalCursorOptions provides TerminalCursorOptions(model.terminalCursorStyle,model.terminalCursorForceStyle,model.terminalCursorBlinkSpeed,model.terminalCursorShader),
            LocalTerminalLayoutOptions provides TerminalLayoutOptions(model.terminalPadding,model.terminalLineHeight,model.terminalFontFamily,model.terminalLigatures,model.terminalSmoothScrolling,model.matchProgramBackgrounds),
            LocalActivePaneHighlight provides model.activePaneHighlight,
            LocalFadeUnfocusedPanes provides model.fadeUnfocusedPanes,
            LocalKeyboardSuggestions provides model.keyboardSuggestions,
            LocalOpenKeyboardManually provides model.openKeyboardManually,
            LocalKeyboardToolbarStyle provides KeyboardToolbarStyleOptions(model.keyboardToolbarUseSymbols,model.keyboardToolbarHaptics),
        ) {
            Box(Modifier.fillMaxSize().then(if(captureNotice) Modifier.hazeSource(noticeHaze) else Modifier)) {
                key(model.activeServerId) {RexWorkspace(model,client)}
            }
        }
        ForwardLinkUi(Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(end=12.dp,bottom=116.dp),hazeState=noticeHaze)
    }
    if(model.notificationNotice.isNotBlank()) AlertDialog(onDismissRequest={model.notificationNotice=""},title={Text("Notification")},text={Text(model.notificationNotice)},confirmButton={TextButton(onClick={model.notificationNotice=""}) {Text("OK")}})
}

private data class TerminalCloseTarget(val session: String,val id: String,val label: String,val tab: Boolean,val blocks: List<String>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RexWorkspace(model: RexModel,client: RexConnection) {
    val state by client.chromeState.collectAsState()
    val connectionRequested=model.activeConnectionRequested
    val connectionPhase=if(connectionRequested && state.phase in listOf("disconnected","paused")) {
        if(client.hasScreen) "reconnecting" else "connecting"
    } else state.phase
    val navigation=client.navigationRequest
    val displayedSession=navigation.session ?: state.selectedSession
    val currentSessionKey=sessionKey(model.activeServerId,displayedSession)
    val sessionLabel=state.sessions.firstOrNull {it.id==displayedSession}?.label
    val sessionStrip=SessionCatalog.strip(model.sessionTargets,SessionTarget(model.activeServer,
        SessionItem(displayedSession,sessionLabel ?: if(state.connected) "No session" else state.phase)))
    val displayedBlock=navigation.block ?: state.selectedBlock
    val changingSession=navigation.session!=null && navigation.session!=state.selectedSession
    val windows=if(changingSession) emptyList() else client.orderedWindows(state)
    val window=windows.firstOrNull {w->w.blocks.any {it.id==displayedBlock}} ?: windows.firstOrNull {it.blocks.isNotEmpty()}
    val activeWindowId=window?.id.orEmpty()
    val ready=state.connected && !navigation.pending && !state.creating
    var dismissedUndo by remember(client) {mutableLongStateOf(0)}
    val keyTarget=client.keyTarget()
    val terminalHaze=remember {HazeState()}
    val workspaceHaze=remember {HazeState()}
    val headerHaze=remember {HazeState()}
    var readyBackdrop by remember {mutableStateOf(false)}
    var floatingBackdrop by remember {mutableStateOf(false)}
    var wheelBackdrop by remember {mutableStateOf(false)}
    var ownerBackdrop by remember {mutableStateOf(false)}
    val palette=LocalTerminalPalette.current
    var endpoint by rememberSaveable {mutableStateOf(client.savedEndpoint)}
    var servers by remember {mutableStateOf(false)}
    var addServer by remember {mutableStateOf(false)}
    var forwards by remember {mutableStateOf(false)}
    var connectionError by remember {mutableStateOf<String?>(null)}
    var picker by remember {mutableStateOf("")}
    var newSession by remember {mutableStateOf(false)}
    var menu by remember {mutableStateOf(false)}
    var quickSwitcherOpen by remember {mutableStateOf(false)}
    var appearance by remember {mutableStateOf(false)}
    var about by remember {mutableStateOf(false)}
    var networkSettings by remember {mutableStateOf(false)}
    var sshKeysSettings by remember {mutableStateOf(false)}
    var preferencesOpen by remember {mutableStateOf(false)}
    var preferencesPage by rememberSaveable {mutableStateOf<SettingsPage?>(null)}
    var returnToPreferences by remember {mutableStateOf(false)}
    var neovimSettings by remember {mutableStateOf(false)}
    var toolbarSettings by remember {mutableStateOf(false)}
    var controlSettings by remember {mutableStateOf(false)}
    var alerts by remember {mutableStateOf(false)}
    var closeTarget by remember {mutableStateOf<TerminalCloseTarget?>(null)}
    var fontPicker by remember {mutableStateOf(false)}
    var menuFocusSearch by remember {mutableStateOf(false)}
    var terminalSearchOpen by remember {mutableStateOf(false)}
    var tabOverview by remember {mutableStateOf(false)}
    var customCommandsOpen by remember {mutableStateOf(false)}
    var paletteRename by remember {mutableStateOf<TerminalRenameTarget?>(null)}
    var terminalView by remember {mutableStateOf<TerminalView?>(null)}
    val context=LocalContext.current
    var recentCommands by remember {mutableStateOf(CommandPaletteStore.loadRecent(context))}
    var customCommands by remember {mutableStateOf(CommandPaletteStore.loadCustom(context))}
    var networkAction by remember {mutableStateOf<(() ->Unit)?>(null)}
    var networkDenied by remember {mutableStateOf<(() ->Unit)?>(null)}
    val localNetwork=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {granted->
        val action=networkAction;val denied=networkDenied;networkAction=null;networkDenied=null
        if(granted) action?.invoke() else {denied?.invoke();model.images.notice="Allow local network access to connect to Rex."}
    }
    DisposableEffect(Unit) {onDispose {networkDenied?.invoke();networkAction=null;networkDenied=null}}
    fun withUploadNetwork(action: ()->Unit,onDenied: ()->Unit={}) {
        if(Build.VERSION.SDK_INT>=37 && context.checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")!=android.content.pm.PackageManager.PERMISSION_GRANTED) {
            if(networkAction!=null) {onDenied();return}
            networkAction=action;networkDenied=onDenied;localNetwork.launch("android.permission.ACCESS_LOCAL_NETWORK")
        } else action()
    }
    val imageCommit: (android.net.Uri,()->Unit)->Boolean={uri,release->
        val target=model.imageTarget()
        if(target==null) model.attachImage(uri,target,release)
        else {withUploadNetwork({model.attachImage(uri,target,release)},release);true}
    }
    fun pasteClipboard(): Boolean = runCatching {
        pasteTerminalClipboard(context,{uri->imageCommit(uri,{})},client::paste)
    }.getOrElse {model.images.notice="Could not read the clipboard file. Try Attach file instead.";false}
    val photoPicker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {uri->
        val target=model.pendingImageTarget;model.pendingImageTarget=null
        if(uri!=null) withUploadNetwork({model.attachImage(uri,target)})
    }
    fun chooseImage() {
        val target=model.imageTarget()
        if(target==null) {model.images.notice="Take control of a pane before attaching a file.";return}
        model.pendingImageTarget=target
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    // Rex accepts any file type, so the document picker allows everything.
    val filePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri->
        val target=model.pendingImageTarget;model.pendingImageTarget=null
        if(uri!=null) withUploadNetwork({model.attachImage(uri,target)})
    }
    fun chooseFile() {
        val target=model.imageTarget()
        if(target==null) {model.images.notice="Take control of a pane before attaching a file.";return}
        model.pendingImageTarget=target
        filePicker.launch(arrayOf("*/*"))
    }

    DisposableEffect(client) {onDispose {model.setVisibleActivityPanes(null)}}
    val keyboardDensity=LocalDensity.current
    val keyboardInsets=WindowInsets.ime
    val keyboardVisible by remember(keyboardInsets,keyboardDensity) {derivedStateOf {keyboardInsets.getBottom(keyboardDensity)>0}}
    // Follow where the keyboard is heading, not its animated inset: the inset stays above zero until
    // the hide animation ends, which left the toolbar showing after the keyboard was gone.
    @OptIn(ExperimentalLayoutApi::class) val keyboardShown=WindowInsets.isImeVisible
    val toolbarHidden=model.toolbarWithKeyboardOnly && !keyboardShown
    val tabWidth=currentTabWidth()
    val fontSize=model.fontSizes.getValue(tabWidth.first)
    // Whether the bottom panel shows (it then takes the bottom inset), and whether the terminal row
    // instead extends under the gesture handle: side tabs with the key toolbar hidden.
    val panelShown=state.connected || state.phase=="preview" || client.hasScreen
    if(!panelShown || model.toolbarWithKeyboardOnly) AppGestureBarContrast(!palette.dark)
    val unfoldedFullScreen=isUnfoldedFullScreen()
    val paneOrientation=currentPaneOrientation()
    val multiplePanes=model.paneLayouts[paneOrientation]==true
    val hasHinge=remember(context) {context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)}
    val allowFloatingOverlay=unfoldedFullScreen && hasHinge
    val tabLayout=model.tabLayout(tabWidth.first)
    // A foldable's cover screen can fall in the medium tab width class.
    val squarePaneCorners=tabLayout.side || tabWidth.first==TabWidthClass.NARROW || (hasHinge && !unfoldedFullScreen)
    // From the setting, not the keyboard, so the layout keeps one mode while the keyboard animates.
    val extendUnderNav=panelShown && tabLayout.side && model.toolbarWithKeyboardOnly
    // Keep text and controls clear of the navigation area when the workspace extends under it.
    val navigationClearance=with(keyboardDensity) {
        val inset=WindowInsets.navigationBars.getBottom(this).toDp()
        when {
            !extendUnderNav || inset==0.dp -> 0.dp
            inset<40.dp -> 14.dp
            else -> inset+3.dp
        }
    }
    // The auto-hidden toolbar's unclipped height (divider + key row until measured). Written during its
    // measurement and read by the terminal's, so it is a plain holder rather than snapshot state.
    val toolbarHeight=remember(keyboardDensity) {intArrayOf(with(keyboardDensity) {1.dp.roundToPx()+45.dp.roundToPx()})}
    val blocks=window?.blocks ?: if(state.phase=="preview") listOf(BlockItem("preview","Terminal")) else emptyList()
    val compactHeaderMode=model.compactHeaderMode
    val keyboardHeader=compactHeaderMode!=CompactHeaderMode.NEVER && blocks.isNotEmpty()
    val captureHeaderBackdrop=keyboardHeader && keyboardVisible
    // The header is measured before the weighted workspace in the same layout pass.
    val headerHeightSaved=remember {intArrayOf(0)}
    val headerOverlap=remember {intArrayOf(0)}
    val currentHeaderSavings: ()->Int={if(keyboardHeader) headerHeightSaved[0] else 0}
    val currentHeaderOverlap: ()->Int={if(keyboardHeader) headerOverlap[0] else 0}
    val requested=window?.layout?.firstOrNull {it.id==displayedBlock}
    val visibleBlocks=window?.visiblePanes() ?: blocks
    val chosen=displayedBlock.takeUnless {it.isBlank() || requested?.minimized==true}
        ?: visibleBlocks.firstOrNull {it.id==state.selectedBlock}?.id.orEmpty().ifBlank {visibleBlocks.firstOrNull()?.id.orEmpty()}
    val tiles=if(multiplePanes && unfoldedFullScreen) multiPaneTiles(window,chosen,allowFloatingOverlay) else null
    val alignHeaderToRail=tabLayout.position==TabBarPosition.LEFT && blocks.isNotEmpty()
    val headerIconSlot=if(alignHeaderToRail) tabRailWidth(TabRailStyle.ICONS) else HeaderIconSlotWidth
    val showAllFloating=model.minimizeFloatingPanes || (allowFloatingOverlay && tiles!=null)
    val floating=window?.floatingPanes(minimizedOnly=!showAllFloating).orEmpty()
    val carouselBlocks=window?.carouselPanes(model.minimizeFloatingPanes,chosen) ?: blocks
    val singlePane=if(window!=null && tiles==null && ready) carouselBlocks.firstOrNull {it.id==chosen} else null
    var showSinglePaneActions by remember(displayedSession,window?.id,singlePane?.id) {mutableStateOf(false)}
    LaunchedEffect(showSinglePaneActions) {
        if(showSinglePaneActions) {kotlinx.coroutines.delay(4000);showSinglePaneActions=false}
    }
    val activeFloating=window?.layout?.firstOrNull {it.id==chosen && it.floating && !it.minimized}
        ?.takeIf {pane->floating.any {it.id==pane.id}}
    val flushSinglePane=tabLayout.side && tiles==null
    val tiledNavigationClearance=if(tiles!=null) navigationClearance else 0.dp
    val singlePaneNavigationClearance=if(flushSinglePane) navigationClearance else 0.dp
    val bottomOverlayInset=if(keyboardShown) 0.dp else singlePaneNavigationClearance
    val floatingOverlay=if(allowFloatingOverlay && tiles!=null) window?.visibleFloatingPlacements().orEmpty()
        else emptyList()
    val floatingMotion=remember(client,displayedSession,window?.id) {FloatingPaneMotion()}
    LaunchedEffect(floatingMotion,floatingMotion.restoring) {
        val id=floatingMotion.restoring ?: return@LaunchedEffect
        kotlinx.coroutines.delay(3000)
        if(floatingMotion.restoring==id) floatingMotion.restoring=null
    }
    var dockFloatingPane by remember(displayedSession,window?.id) {mutableStateOf<String?>(null)}
    var seenTerminalNotificationSerial by remember(model.activeServerId,state.connectionEpoch) {
        mutableStateOf(state.terminalNotifications.maxOfOrNull {it.serial} ?: 0L)
    }
    var activeTerminalNotification by remember(model.activeServerId,state.connectionEpoch) {
        mutableStateOf<TerminalDesktopNotification?>(null)
    }
    LaunchedEffect(state.terminalNotifications,model.terminalNotifications) {
        val newest=state.terminalNotifications.filter {it.serial>seenTerminalNotificationSerial}.maxByOrNull {it.serial} ?: return@LaunchedEffect
        seenTerminalNotificationSerial=newest.serial
        if(model.terminalNotifications) activeTerminalNotification=newest
    }
    var seenBellSerial by remember(model.activeServerId,state.connectionEpoch) {
        mutableStateOf(state.terminalBell?.serial ?: 0L)
    }
    var paneBellSerials by remember(model.activeServerId,displayedSession) {
        mutableStateOf<Map<String,Long>>(emptyMap())
    }
    var bellWindows by remember(model.activeServerId,displayedSession) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var manualUnreadWindows by remember(model.activeServerId,displayedSession) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var composerOpen by remember(model.activeServerId,displayedSession) {mutableStateOf(false)}
    var composerDraft by remember(model.activeServerId,displayedSession,chosen) {mutableStateOf("")}
    var diagnosticsOpen by remember {mutableStateOf(false)}
    var homeOpen by rememberSaveable {mutableStateOf(false)}
    val bellHaptic=androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(window?.id) {
        val currentWin=window?.id
        if(currentWin!=null && currentWin in bellWindows) bellWindows=bellWindows-currentWin
        if(currentWin!=null && currentWin in manualUnreadWindows) manualUnreadWindows=manualUnreadWindows-currentWin
    }
    LaunchedEffect(state.terminalBell,model.terminalBellMode,model.terminalBellSound) {
        val bell=state.terminalBell ?: return@LaunchedEffect
        if(bell.serial<=seenBellSerial) return@LaunchedEffect
        seenBellSerial=bell.serial
        if(bell.session==displayedSession) {
            val visibleInCurrent=bell.block==chosen || tiles?.any {it.id==bell.block}==true || floatingOverlay.any {it.id==bell.block}
            if(visibleInCurrent && bell.block.isNotBlank()) {
                paneBellSerials=paneBellSerials+(bell.block to bell.serial)
            } else {
                val targetWin=windows.firstOrNull {w->w.blocks.any {it.id==bell.block}}?.id
                if(targetWin!=null && targetWin!=window?.id) bellWindows=bellWindows+targetWin
            }
            if(model.terminalBellMode.haptic) {
                bellHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            }
            if(model.terminalBellSound) playTerminalBellSound(context)
        }
    }
    LaunchedEffect(activeTerminalNotification?.serial) {
        val serial=activeTerminalNotification?.serial ?: return@LaunchedEffect
        kotlinx.coroutines.delay(6000)
        if(activeTerminalNotification?.serial==serial) activeTerminalNotification=null
    }
    val controlled=state.controlled && ready && client.hasScreen
    fun showKeyboard() {if(!controlled) client.takeControl() else terminalView?.keyboard()}
    fun toggleKeyboard() {if(controlled && keyboardVisible) terminalView?.hideKeyboard() else showKeyboard()}
    val keyboardAction: (@Composable ()->Unit)?=when {
        tabLayout.side -> ({
            TerminalKeyboardButton(controlled,ready,keyboardVisible,readable=state.connected,inputKey=keyTarget,
                onPaste={pasteClipboard()},onClick=::toggleKeyboard)
        })
        toolbarHidden -> ({
            ChromeButton(ChromeIcon.KEYBOARD,if(controlled) "Show keyboard" else "Take control and show keyboard",
                enabled=state.connected && state.selectedSession.isNotBlank(),onClick=::showKeyboard)
        })
        else -> null
    }
    val paneObscured=homeOpen || menu || quickSwitcherOpen || model.activityVisible || picker.isNotEmpty() || preferencesOpen || networkSettings || sshKeysSettings || servers || addServer || forwards || newSession || appearance || about || neovimSettings || toolbarSettings || controlSettings || alerts || fontPicker || closeTarget!=null || dockFloatingPane!=null
    val paneLastActiveMs=remember {mutableStateMapOf<String,Long>()}
    LaunchedEffect(chosen,state.workingBlocks,state.titles,windows) {
        val now=System.currentTimeMillis()
        if(chosen.isNotBlank()) paneLastActiveMs[chosen]=now
        state.workingBlocks.forEach {id->paneLastActiveMs[id]=now}
        windows.forEach {w->w.blocks.forEach {b->if(b.id !in paneLastActiveMs) paneLastActiveMs[b.id]=now}}
    }
    val panesWithKeyboard=remember {mutableStateMapOf<String,Boolean>()}
    val terminalVisibleNow=!paneObscured && !tabOverview && !composerOpen && !terminalSearchOpen
    var suppressImeRecordUntil by remember {mutableLongStateOf(0L)}
    var trackedPane by remember {mutableStateOf("")}
    var wasTerminalVisible by remember {mutableStateOf(false)}
    var imeResumeTick by remember {mutableIntStateOf(0)}
    val lifecycleOwner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer=androidx.lifecycle.LifecycleEventObserver {_,event->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME) imeResumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {lifecycleOwner.lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(keyboardVisible) {
        if(terminalVisibleNow && chosen.isNotBlank() && chosen==trackedPane && wasTerminalVisible &&
            android.os.SystemClock.uptimeMillis()>=suppressImeRecordUntil) {
            panesWithKeyboard[chosen]=keyboardVisible
        }
    }
    LaunchedEffect(chosen,terminalVisibleNow,imeResumeTick,model.keepKeyboardOpen,controlled) {
        val switched=chosen.isNotBlank() && chosen!=trackedPane
        val returned=terminalVisibleNow && !wasTerminalVisible
        val resumed=imeResumeTick>0 && terminalVisibleNow && chosen.isNotBlank()
        val shouldRestore=model.keepKeyboardOpen && terminalVisibleNow && (switched || returned || resumed) &&
            panesWithKeyboard[chosen]==true && !keyboardVisible
        trackedPane=chosen
        wasTerminalVisible=terminalVisibleNow
        if(shouldRestore) {
            suppressImeRecordUntil=android.os.SystemClock.uptimeMillis()+700L
            for(attempt in 0 until 5) {
                kotlinx.coroutines.delay(if(attempt==0) 120L else 80L)
                val view=terminalView
                if(view!=null && view.isAttachedToWindow) {
                    showKeyboard()
                    break
                }
            }
        }
    }
    val zoomed=window?.zoomed.orEmpty()
    val activityPaneIds=remember(chosen,tiles,floatingOverlay,zoomed) {activityPaneCandidates(chosen,tiles,floatingOverlay,zoomed)}
    val display=client.displayLayout.collectAsState()
    // Frame contents change far more often than which panes have something on screen.
    val visibleActivityBlocks by remember(client,display,activityPaneIds,ready,paneObscured,state.selectedBlock) {
        derivedStateOf<Set<String>>(structuralEqualityPolicy()) {
            if(!ready || paneObscured) emptySet() else activityPaneIds.filterTo(mutableSetOf()) {id->
                id==state.selectedBlock && display.value.hasScreen || id in client.paneFrames
            }
        }
    }
    val activityServer=model.activeServer
    val activityBadges=remember(model.activitySources,activityServer,displayedSession,windows,visibleActivityBlocks) {
        ActivityBadgePolicy.route(model.activitySources,activityServer,displayedSession,windows,visibleActivityBlocks)
    }
    SideEffect {
        model.setVisibleActivityPanes(visibleActivityBlocks.takeIf {it.isNotEmpty()}?.let {
            WatchedPanes(activityServer.id,activityServer.endpoint,displayedSession,state.selectedBlock,it)
        })
    }
    fun openPane(id: String) {
        client.selectBlock(id,null,keepTiled=tiles!=null,restoreMinimized=true)
    }
    fun restoreFloating(id: String) {
        if(window?.layout?.any {it.id==id && it.floating && (it.minimized || tiles==null)}==true) floatingMotion.restoring=id
        openPane(id)
    }
    fun minimizeFloating(id: String) {
        val tab=window ?: return
        val pane=tab.layout.firstOrNull {it.id==id && it.floating && !it.minimized} ?: return
        if(client.minimizeFloating(displayedSession,tab.id,pane)) floatingMotion.capture(id)
    }
    LaunchedEffect(model.minimizeFloatingPanes) {
        if(model.minimizeFloatingPanes && activeFloating!=null && tiles==null)
            client.floatingNavigation.returnPane(displayedSession,window)?.let(client::selectBlock)
    }
    SideEffect {window?.let {client.floatingNavigation.remember(displayedSession,it,chosen)}}
    BackHandler(enabled=ready && !newSession && !appearance && !about && !neovimSettings && !alerts && !fontPicker && closeTarget==null && activeFloating?.layerId?.isNotBlank()==true && picker.isEmpty() && !preferencesOpen && !quickSwitcherOpen && !model.activityVisible) {activeFloating?.let {minimizeFloating(it.id)}}
    val liveBlock=state.selectedBlock.ifBlank {if(state.phase=="preview") "preview" else ""}
    fun closePaneTarget(block: BlockItem)=TerminalCloseTarget(state.selectedSession,block.id,
        (state.programs[block.id] ?: ProgramIdentity.Loading).paneTitle(block.label,state.titles[block.id].orEmpty()),false,listOf(block.id))
    fun closeTabTarget(tab: WindowItem): TerminalCloseTarget {
        val pane=client.tabPaneIndex(tab);val block=tab.blocks.getOrNull(pane)
        val program=state.programs[block?.id] ?: ProgramIdentity.Loading
        return TerminalCloseTarget(state.selectedSession,tab.id,program.tabTitle(tab.label,block?.label.orEmpty(),1,state.titles[block?.id].orEmpty()),true,tab.blocks.map {it.id})
    }
    LaunchedEffect(state.selectedSession) {closeTarget=null}
    LaunchedEffect(displayedSession,chosen) {
        if(terminalSearchOpen) {terminalSearchOpen=false;client.clearSearch()}
    }
    LaunchedEffect(terminalView,state.search,chosen) {
        terminalView?.searchState=state.search?.takeIf {it.block==chosen}
    }
    BackHandler(terminalSearchOpen) {
        terminalSearchOpen=false
        client.clearSearch()
    }
    BackHandler(!homeOpen && !composerOpen && !terminalSearchOpen && !tabOverview && !menu && !quickSwitcherOpen && picker.isEmpty() && !preferencesOpen && !servers && !model.activityVisible && !diagnosticsOpen && !customCommandsOpen && !forwards && !appearance && !about && !neovimSettings && !toolbarSettings && !controlSettings && !fontPicker && !alerts && !newSession && !addServer && closeTarget==null && paletteRename==null && dockFloatingPane==null && state.activePrompt==null) {
        terminalView?.hideKeyboard()
        homeOpen=true
    }
    LaunchedEffect(palette) { model.updateTerminalTheme(palette) }
    LaunchedEffect(state.connected,state.selectedSession,state.selectedBlock,state.windows,navigation.pending) {
        client.openPreferredTerminal();client.rememberCurrentTerminal()
    }
    LaunchedEffect(state.connected,state.selectedSession,window?.id,state.selectedBlock,carouselBlocks,tiles!=null) {
        if(tiles!=null) return@LaunchedEffect
        val blocks=carouselBlocks
        val index=blocks.indexOfFirst {it.id==state.selectedBlock}
        if(index>=0 && blocks.size>1) client.prefetchPanes(listOf(blocks[Math.floorMod(index-1,blocks.size)].id,blocks[(index+1)%blocks.size].id).distinct())
    }
    LaunchedEffect(ready,chosen,client.hasScreen) {if(ready) client.claimActivePane()}
    LaunchedEffect(controlled,terminalView) {
        if(controlled) {
            terminalView?.requestFocus()
            client.applySize()
        }
    }
    // A modal drawer holds window focus until it closes. Keep the keyboard request until the terminal can receive it.
    val windowFocused=LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(controlled,client.keyboardRequest,terminalView,displayedBlock,menu,terminalSearchOpen,tabOverview,homeOpen,windowFocused) {
        val view=terminalView
        if(windowFocused && !homeOpen && !menu && !terminalSearchOpen && !tabOverview && controlled && view!=null && client.keyboardRequest.isNotEmpty() && client.keyboardRequest==displayedBlock) {
            view.keyboard()
            client.keyboardShown()
        }
    }
    LaunchedEffect(tabOverview,windows,state.connected,displayedSession) {
        if(!tabOverview || !state.connected) return@LaunchedEffect
        val targets=windows.mapNotNull {tab->tab.blocks.getOrNull(client.tabPaneIndex(tab))?.id ?: tab.blocks.firstOrNull()?.id}
            .filter {it.isNotBlank() && it!=liveBlock}
            .distinct()
        if(targets.isNotEmpty()) client.prefetchPanes(targets,overview=true)
    }
    val chosenBlock=blocks.firstOrNull {it.id==chosen}
    val paneTitle=if(model.servers.isEmpty()) stringResource(R.string.app_name) else
        (state.programs[chosen] ?: ProgramIdentity.Loading).paneTitle(chosenBlock?.label.orEmpty(),state.titles[chosen].orEmpty(),model.preferGeneratedTitles)
    val workspaceBackdrop=rememberBackdropCapture(state.activePrompt!=null || quickSwitcherOpen || customCommandsOpen || forwards || preferencesOpen || servers || networkSettings || sshKeysSettings || appearance || about || neovimSettings || toolbarSettings || controlSettings || fontPicker || alerts || picker in setOf("tabs","panes","sessions") || model.activityVisible || dockFloatingPane!=null)
    val keyMatcher=remember(model.activeServerId,state.connectionEpoch) {RexKeySequenceMatcher()}
    var seenClientActionSerial by remember(model.activeServerId,state.connectionEpoch) {
        mutableStateOf(state.clientActions.maxOfOrNull {it.serial} ?: 0L)
    }
    var seenActionNoticeSerial by remember(model.activeServerId,state.connectionEpoch) {
        mutableStateOf(state.actionNotice?.serial ?: 0L)
    }
    fun performLocalClientAction(action: String): Boolean = when(action) {
        "pane.split_right" -> {if(ready && chosen.isNotBlank()) client.createPane(PaneSplit.RIGHT,chosen); true}
        "pane.split_below" -> {if(ready && chosen.isNotBlank()) client.createPane(PaneSplit.BELOW,chosen); true}
        "pane.close" -> {if(ready && chosenBlock!=null) closeTarget=closePaneTarget(chosenBlock); true}
        "tab.new" -> {if(ready && displayedSession.isNotBlank()) client.createTab(); true}
        "tab.close" -> {if(ready && window!=null) closeTarget=closeTabTarget(window); true}
        "palette.open" -> {menuFocusSearch=true; menu=true; true}
        "search.open" -> {if(client.hasScreen) terminalSearchOpen=true; true}
        "tabs.overview" -> {if(windows.isNotEmpty()) tabOverview=true; true}
        else -> false
    }
    LaunchedEffect(state.clientActions) {
        val pending=state.clientActions.filter {it.serial>seenClientActionSerial}
        if(pending.isEmpty()) return@LaunchedEffect
        seenClientActionSerial=pending.maxOf {it.serial}
        pending.forEach {performLocalClientAction(it.action)}
    }
    LaunchedEffect(state.actionNotice) {
        val notice=state.actionNotice ?: return@LaunchedEffect
        if(notice.serial<=seenActionNoticeSerial) return@LaunchedEffect
        seenActionNoticeSerial=notice.serial
        if(!notice.ok) {
            activeTerminalNotification=TerminalDesktopNotification(
                serial=-notice.serial,
                session="",
                block="",
                title=notice.action.ifBlank {"Rex Action"},
                body=notice.message,
            )
        }
    }
    if(workspaceBackdrop && tiles!=null) DisposableEffect(client) {
        client.setMirrorObscured(true)
        onDispose {client.setMirrorObscured(false)}
    }
    val topCutout=if(model.immersiveStatusBar) workspaceTopCutout() else null
    val safety=WindowInsets.safeDrawing
    val immersiveTop=immersiveTopInsets()
    val workspaceInsets=if(model.immersiveStatusBar &&
        (topCutout!=null || WindowInsets.displayCutout.getTop(keyboardDensity)<=immersiveTop.getTop(keyboardDensity))) {
        safety.only(WindowInsetsSides.Horizontal).union(immersiveTop)
    } else safety.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal)
    Surface(Modifier.fillMaxSize().onPreviewKeyEvent {event->
        if(event.type==KeyEventType.KeyDown && event.key==Key.P && event.isShiftPressed && (event.isCtrlPressed || event.isMetaPressed)) {
            if(menu) {menu=false;menuFocusSearch=false} else {quickSwitcherOpen=false;menuFocusSearch=true;menu=true}
            true
        } else if(event.type==KeyEventType.KeyDown && (event.key==Key.P || event.key==Key.K) && !event.isShiftPressed && (event.isCtrlPressed || event.isMetaPressed)) {
            if(quickSwitcherOpen) quickSwitcherOpen=false else {menu=false;menuFocusSearch=false;quickSwitcherOpen=true}
            true
        } else if(event.type==KeyEventType.KeyDown && event.key==Key.F && ((event.isCtrlPressed && event.isShiftPressed) || event.isMetaPressed) && client.hasScreen) {
            if(terminalSearchOpen) {terminalSearchOpen=false;client.clearSearch()} else terminalSearchOpen=true
            true
        } else if(event.type==KeyEventType.KeyDown && event.key==Key.O && event.isShiftPressed && (event.isCtrlPressed || event.isMetaPressed) && windows.isNotEmpty()) {
            tabOverview=!tabOverview
            true
        } else if(event.type==KeyEventType.KeyDown && state.connected && state.activePrompt==null && !menu && !quickSwitcherOpen && !terminalSearchOpen && !tabOverview && state.rexBindings.isNotEmpty()) {
            val canonical=RexKeyBindings.canonicalKey(event.key,event.isCtrlPressed,event.isAltPressed,event.isShiftPressed,event.isMetaPressed)
            if(canonical==null) false else when(val hit=keyMatcher.feed(canonical,state.rexBindings,System.currentTimeMillis())) {
                KeyMatchResult.None -> false
                KeyMatchResult.PendingPrefix -> true
                is KeyMatchResult.Matched -> {
                    val act=hit.binding.action
                    if(!performLocalClientAction(act)) {
                        client.runRexAction(act,origin="key",argsJson=hit.binding.argsJson)
                    }
                    true
                }
            }
        } else false
    }.then(if(workspaceBackdrop) Modifier.hazeSource(workspaceHaze) else Modifier),color=MaterialTheme.colorScheme.background) {
        // The bottom navigation inset (the gesture handle) is left to the lowest element, so it can
        // extend its background to the screen edge. imePadding consumes the keyboard first, so
        // that element's navigation padding shrinks to nothing as the keyboard opens.
        Column(Modifier.fillMaxSize().windowInsetsPadding(workspaceInsets).imePadding()
            .then(if(panelShown) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)))) {
            SessionHeader(sessionStrip,currentSessionKey,state.connected,model.sessionTargets.isNotEmpty(),
                blocks.map {state.programs[it.id] ?: ProgramIdentity.Loading},blocks.indexOfFirst {it.id==chosen}.coerceAtLeast(0),{picker="sessions"},model::selectSessionTarget,model::jumpLastSession,
                onBack={terminalView?.hideKeyboard();homeOpen=true},
                onPanes={picker="panes"},
                onTabOverview={if(windows.isNotEmpty()) tabOverview=true else homeOpen=true},
                serverIcons=model.sessionTargets.associate {it.key to it.server.icon}+(currentSessionKey to model.activeServer.icon),
                working=chosen in state.workingBlocks,title=paneTitle,directory=state.directories[chosen].orEmpty(),collapseForIme=keyboardInsets.takeIf {keyboardHeader},
                alwaysCompact=compactHeaderMode==CompactHeaderMode.ALWAYS,
                onHeaderHeightSaved={headerHeightSaved[0]=it},headerHaze=headerHaze.takeIf {captureHeaderBackdrop},onHeaderOverlap={headerOverlap[0]=it},
                iconSlotWidth=headerIconSlot,topCutout=topCutout,modifier=Modifier.zIndex(1f),menu={
                    val colors=MaterialTheme.colorScheme
                    val dark=colors.surface.luminance()<=.5f
                    var quickMenu by remember {mutableStateOf(false)}
                    val canMutate=ready && displayedSession.isNotBlank()
                    val currentBlock=blocks.firstOrNull {it.id==chosen}
                    Box {
                        Box(
                            Modifier
                                .padding(end=6.dp)
                                .size(36.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(colors.onSurface.copy(alpha=if(dark) 0.10f else 0.06f))
                                .border(0.5.dp,colors.onSurface.copy(alpha=if(dark) 0.14f else 0.10f),androidx.compose.foundation.shape.CircleShape)
                                .clickable(role=androidx.compose.ui.semantics.Role.Button) {quickMenu=true}
                                .semantics {contentDescription="Terminal menu"},
                            contentAlignment=Alignment.Center,
                        ) {
                            ChromeSymbol(ChromeIcon.MORE,Modifier.size(18.dp),colors.onSurface)
                            if(model.floatingTabBar && !tabLayout.side && activityBadges.elsewhere>0) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x=(-5).dp,y=5.dp)
                                        .size(7.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(colors.primary),
                                )
                            }
                        }
                        DropdownMenu(
                            expanded=quickMenu,
                            onDismissRequest={quickMenu=false},
                            shape=RoundedCornerShape(18.dp),
                            containerColor=colors.surface,
                            tonalElevation=0.dp,
                        ) {
                            TerminalMenuItem("Go to Anything…",ChromeIcon.SEARCH,enabled=true) {
                                quickMenu=false;quickSwitcherOpen=true
                            }
                            HorizontalDivider(thickness=0.5.dp,color=colors.outlineVariant.copy(alpha=0.35f))
                            TerminalMenuItem("Split right",ChromeIcon.SPLIT_RIGHT,enabled=canMutate && chosen.isNotBlank()) {
                                quickMenu=false;client.createPane(PaneSplit.RIGHT,chosen)
                            }
                            TerminalMenuItem("Split below",ChromeIcon.SPLIT_BELOW,enabled=canMutate && chosen.isNotBlank()) {
                                quickMenu=false;client.createPane(PaneSplit.BELOW,chosen)
                            }
                            if(currentBlock!=null) {
                                TerminalMenuItem("Close pane",ChromeIcon.CLOSE,enabled=canMutate) {
                                    quickMenu=false;closeTarget=closePaneTarget(currentBlock)
                                }
                            }
                            HorizontalDivider(thickness=0.5.dp,color=colors.outlineVariant.copy(alpha=0.35f))
                            TerminalMenuItem("New tab",ChromeIcon.ADD,enabled=canMutate) {
                                quickMenu=false;client.createTab()
                            }
                            if(window!=null) {
                                TerminalMenuItem("Rename tab",ChromeIcon.EDIT,enabled=canMutate) {
                                    quickMenu=false;paletteRename=TerminalRenameTarget(window.id,window.id,tab=true,label=window.label)
                                }
                                val marked=window.id in manualUnreadWindows
                                TerminalMenuItem(if(marked) "Mark as read" else "Mark as unread",ChromeIcon.EYE,enabled=canMutate) {
                                    quickMenu=false
                                    manualUnreadWindows=if(marked) manualUnreadWindows-window.id else manualUnreadWindows+window.id
                                }
                                TerminalMenuItem("Close tab",ChromeIcon.DELETE,enabled=canMutate) {
                                    quickMenu=false;closeTarget=closeTabTarget(window)
                                }
                            }
                            HorizontalDivider(thickness=0.5.dp,color=colors.outlineVariant.copy(alpha=0.35f))
                            TerminalMenuItem("Find in terminal",ChromeIcon.SEARCH,enabled=client.hasScreen) {
                                quickMenu=false;terminalSearchOpen=true
                            }
                            TerminalMenuItem("Tab overview",ChromeIcon.SPLIT,enabled=windows.isNotEmpty()) {
                                quickMenu=false;tabOverview=true
                            }
                            TerminalMenuItem(
                                if(activityBadges.elsewhere>0) "Activity (${activityBadges.elsewhere})" else "Activity",
                                ChromeIcon.EYE,
                                enabled=model.connectedCount>0,
                            ) {
                                quickMenu=false;model.showActivity(true)
                            }
                            TerminalMenuItem("Command palette",ChromeIcon.CMD,enabled=true) {
                                quickMenu=false;menuFocusSearch=true;menu=true
                            }
                            TerminalMenuItem("Settings",ChromeIcon.SETTINGS,enabled=true) {
                                quickMenu=false;preferencesOpen=true
                            }
                        }
                    }
                })
            Box(Modifier.weight(1f).fillMaxWidth()
                .then(if(keyboardHeader) Modifier.underWorkspaceHeader(currentHeaderOverlap) else Modifier)
                .then(if(captureHeaderBackdrop) Modifier.hazeSource(headerHaze) else Modifier)) {
                Column(Modifier.fillMaxSize()) {
                    if(model.servers.isEmpty() || (!connectionRequested && state.phase=="disconnected" && !client.hasScreen)) {
                        Surface(Modifier.padding(12.dp),shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface) {
                            if(model.servers.isEmpty()) EmptyServerContent(onAdd={addServer=true}) else Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.app_name),fontWeight=FontWeight.Bold,fontSize=20.sp)
                                Text(stringResource(R.string.app_subtitle),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Connect over Tailscale",fontWeight=FontWeight.SemiBold)
                                OutlinedTextField(endpoint,{endpoint=it},Modifier.fillMaxWidth(),label={Text("Rex server URL")},singleLine=true,
                                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri),shape=RoundedCornerShape(12.dp))
                                connectionError?.let {Text(it,color=MaterialTheme.colorScheme.error,fontSize=11.sp)}
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Button(onClick={connectionError=model.connect(endpoint)},enabled=endpoint.isNotBlank()){Text("Connect")}
                                    TextButton(onClick={servers=true}) {Text("Servers")}
                                    TextButton(onClick={model.previewServer(model.activeServerId)}){Text("Try preview")}
                                }
                            }
                        }
                    }
                    if(blocks.isEmpty() && model.servers.isNotEmpty()) ConnectionNotice(connectionPhase,model.networkAvailable,client::retryNow)
                    if(blocks.isEmpty() && state.connected && !state.creating && state.sessions.isEmpty()) {
                        EmptySessionContent(model.activeServer.label,ready,{newSession=true},Modifier.weight(1f).fillMaxWidth())
                    }
                    if(state.error.isNotBlank() && state.phase !in listOf("connecting","reconnecting")) Text(state.error,Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(10.dp),
                        color=MaterialTheme.colorScheme.onErrorContainer,fontSize=11.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
                    val tabActions: @Composable (Boolean)->Unit={vertical->
                        TerminalActions(state.connected && state.selectedSession.isNotBlank(),model.connectedCount>0,
                            {model.showActivity(true)},{tabOverview=true},attentionCount=activityBadges.elsewhere,
                            vertical=vertical,keyboard=keyboardAction)
                    }
                    val railBackdrop=remember(tabLayout.position) {PaneSwipeBackdrop(tabLayout.position)}
                    val swipeBackdrop=railBackdrop.takeIf {tabLayout.side && tiles==null && carouselBlocks.size>1}
                    val tabRail: @Composable ()->Unit={
                        TerminalTabRail(windows,activeWindowId,state.connected&&!state.creating&&!changingSession,client::selectWindow,client::tabPrograms,client::tabPaneIndex,
                            tabLayout.position,tabLayout.style,paneTitle={w,pane->state.titles[w.blocks.getOrNull(pane)?.id].orEmpty()},paneWorking={w->w.blocks.any {it.id in state.workingBlocks}},
                            onClose={closeTarget=closeTabTarget(it)},onMove=client::moveTab,reorderKey=displayedSession,
                            paneProgress={w->state.terminalProgress[w.blocks.getOrNull(client.tabPaneIndex(w))?.id] ?: w.blocks.mapNotNull {state.terminalProgress[it.id]}.firstOrNull()},
                            tabAttention={w->activityBadges.tabs[w.id] ?: 0},animateWorking=!workspaceBackdrop,
                            onStyle={model.changeTabLayout(tabWidth.first,tabLayout.copy(style=it))},extendUnderNav=extendUnderNav,
                            onNewTab=client::createTab,windowWidthDp=tabWidth.second,
                            sessions=TabRailSessions(model.sessionTargets,currentSessionKey,model::selectSessionTarget),
                            headerOverlap=currentHeaderOverlap,swipeBackdrop=railBackdrop,hazeState=terminalHaze) {
                            tabActions(tabLayout.style==TabRailStyle.ICONS)
                        }
                    }
                    if(blocks.isNotEmpty()) Row(Modifier.weight(1f).fillMaxWidth()
                        .then(if(swipeBackdrop==null) Modifier else Modifier.clipToBounds())) {
                        if(tabLayout.position==TabBarPosition.LEFT) tabRail()
                        val paneCoordinates=remember {arrayOfNulls<LayoutCoordinates>(1)}
                        val viewLocation=remember {IntArray(2)}
                        val cornerSize=with(keyboardDensity) {44.dp.toPx()}
                        val rightCorner=LocalLayoutDirection.current==LayoutDirection.Ltr
                        Box(Modifier.weight(1f).fillMaxHeight()
                            .windowInsetsPadding(WindowInsets(bottom=tiledNavigationClearance))
                            .onPlaced {floatingMotion.workspaceOrigin=it.positionInWindow()}
                            .then(if(singlePane==null) Modifier else Modifier.onGloballyPositioned {paneCoordinates[0]=it}
                                .semantics {
                                    if(!showSinglePaneActions) customActions=listOf(CustomAccessibilityAction("Show pane actions") {
                                        showSinglePaneActions=true;true
                                    })
                                })) {
                        val onView: (TerminalView)->Unit={view->
                            terminalView=view
                            view.onPaneControlsTap=if(singlePane==null) null else tap@{x,y->
                                val coordinates=paneCoordinates[0]?.takeIf {it.isAttached} ?: return@tap false
                                view.getLocationInWindow(viewLocation)
                                val point=coordinates.windowToLocal(Offset(viewLocation[0]+x,viewLocation[1]+y))
                                val top=currentHeaderOverlap().toFloat()
                                val fromEnd=if(rightCorner) coordinates.size.width-point.x else point.x
                                val inCorner=fromEnd>=0 && fromEnd<cornerSize && point.y>=top && point.y<top+cornerSize
                                if(inCorner) showSinglePaneActions=true
                                inCorner
                            }
                            view.onOpenLink={url->
                                val remotePath=TerminalLinks.filePath(url)
                                val loopback=LoopbackLink.parse(url)
                                if(remotePath!=null) {
                                    if(ready && chosen==liveBlock && displayedSession.isNotBlank()) {
                                        model.downloads.offer(FileDownloadTarget(model.activeServer,displayedSession,chosen,remotePath))
                                    } else model.downloads.notice="Wait for this pane to connect before downloading its file."
                                }
                                else if(loopback==null) PortForwards.openBrowser(context,url)
                                else if(ready && chosen==liveBlock && displayedSession.isNotBlank()) {
                                    val sourceServer=model.activeServer;val sourceSession=displayedSession
                                    withUploadNetwork({if(model.servers.any {it.id==sourceServer.id && it.endpoint==sourceServer.endpoint}) PortForwards.openLink(context,sourceServer,sourceSession,loopback)})
                                }
                                else PortForwards.notice="Wait for this pane to connect before forwarding its link."
                            }
                        }
                        val captureTerminal=floatingBackdrop || wheelBackdrop || ownerBackdrop || readyBackdrop || terminalSearchOpen || model.images.state!=null
                        if(carouselBlocks.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                            Text("Floating panes minimized",style=SettingsType.detail,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else if(tiles!=null && window!=null) MultiPaneLayout(
                            client,displayedSession,window.id,tiles,chosen,liveBlock,controlled,state.programs,state.mirrorWaiting,
                            fontSize,onFocus={id,grid->client.selectBlock(id,grid,keepTiled=true)},
                            onView=onView,onImage=imageCommit,onPaste=::pasteClipboard,imeEnterSubmits=model.enterSubmits,
                            keyboardChrome={if(model.toolbarWithKeyboardOnly) toolbarHeight[0] else 0},
                            headerHeightSaved=currentHeaderSavings,headerOverlap=currentHeaderOverlap,
                            extendsUnderNavigation=extendUnderNav,hazeState=terminalHaze,captureBackdrop=captureTerminal,
                            bottomPaddingDp=if(floating.isNotEmpty()) 28 else 6,navigationClearance=tiledNavigationClearance,
                            splits=window.splits,zoomed=window.zoomed,paneActionsEnabled=ready,
                            floatingPanes=floatingOverlay,allowFloat=allowFloatingOverlay && tiles.size>1,
                            onMinimizeFloating=::minimizeFloating,onDockFloating={dockFloatingPane=it},
                            onClosePane={id->blocks.firstOrNull {it.id==id}?.let {closeTarget=closePaneTarget(it)}},
                            floatingMotion=floatingMotion,
                            bellSerials=paneBellSerials,
                            bellVisualEnabled=model.terminalBellMode.visual,
                        )
                        else {
                            LiveTerminal(client,carouselBlocks,chosen,liveBlock,state.programs,controlled,fontSize,
                                client::type,client::scroll,client::wheel,client::takeControl,client::scrollToBottom,client::resize,::openPane,{picker="panes"},onView,
                                Modifier.fillMaxSize(),floatingDock=floating.isNotEmpty(),paneLayout=window?.layout.orEmpty(),titles=state.titles,directories=state.directories,
                                hazeState=terminalHaze,captureBackdrop=captureTerminal,onImage=imageCommit,onPaste=::pasteClipboard,imeEnterSubmits=model.enterSubmits,
                                keyboardChrome={if(model.toolbarWithKeyboardOnly) toolbarHeight[0] else 0},
                                headerHeightSaved=currentHeaderSavings,headerOverlap=currentHeaderOverlap,
                                squareCorners=squarePaneCorners,extendsUnderNavigation=extendUnderNav,
                                navigationClearance=singlePaneNavigationClearance,bottomOverlayInset=bottomOverlayInset,floatingMotion=floatingMotion,swipeBackdrop=swipeBackdrop,
                                showPaneIndicator=!model.floatingTabBar || tabLayout.side)
                            TerminalBellOverlay(
                                bellSerial=paneBellSerials[chosen] ?: 0L,
                                enabled=model.terminalBellMode.visual,
                                cornerRadius=if(squarePaneCorners) 0.dp else 10.dp,
                            )
                        }
                        if(model.floatingNetworkDiagnostics && !terminalSearchOpen && activeTerminalNotification==null) {
                            val diagRows=model.hostDiagnostics()
                            FloatingNetworkDiagnosticsOverlay(
                                activeHost=diagRows.firstOrNull {it.active},
                                hosts=diagRows,
                                dimensions=client.screenDimensions,
                                onClick={diagnosticsOpen=true},
                                modifier=Modifier.align(Alignment.TopStart).offset {IntOffset(0,currentHeaderOverlap())}.padding(8.dp),
                            )
                        }
                        if(window!=null && singlePane!=null && !terminalSearchOpen && activeTerminalNotification==null) {
                            val cornerModifier=Modifier.align(Alignment.TopEnd).offset {IntOffset(0,currentHeaderOverlap())}.padding(6.dp)
                            if(showSinglePaneActions) {
                                val placement=window.layout.firstOrNull {it.id==singlePane.id}
                                val tiledCount=window.layout.count {!it.floating}
                                PaneCornerActions(
                                    cornerModifier,
                                    enabled=true,onSplit={showSinglePaneActions=false;client.createPane(it,singlePane.id)},
                                    onFloat=if(placement?.floating==false && tiledCount>1) ({
                                        showSinglePaneActions=false
                                        client.editTerminal(displayedSession,window.id,singlePane.id,"float_pane")
                                    }) else null,
                                    onDock=if(placement?.floating==true && tiledCount>0) ({showSinglePaneActions=false;dockFloatingPane=singlePane.id}) else null,
                                    onClose={showSinglePaneActions=false;closeTarget=closePaneTarget(singlePane)},
                                )
                            } else {
                                PaneCornerTrigger(cornerModifier) {showSinglePaneActions=true}
                            }
                        }
                        ConnectionNotice(connectionPhase,model.networkAvailable,client::retryNow,Modifier.align(Alignment.TopCenter).padding(8.dp))
                        val belowPaneControls=if(showSinglePaneActions) Modifier.offset {IntOffset(0,currentHeaderOverlap()+46.dp.roundToPx())} else Modifier
                        ReadyNotice(state.connectionEpoch,controlled,ready,Modifier.align(Alignment.TopCenter).then(belowPaneControls).padding(8.dp),
                            hazeState=terminalHaze,onVisibleChange={readyBackdrop=it})
                        OtherOwnerNotice(chosen,state.otherOwner && !controlled,ready,client.screenDimensions,{client.takeControl()},
                            Modifier.align(Alignment.TopEnd).then(belowPaneControls)
                                .padding(top=10.dp,end=if(singlePane!=null && !showSinglePaneActions) 54.dp else 10.dp),
                            hazeState=terminalHaze,onVisibleChange={ownerBackdrop=it})
                        if(model.neovimShortcutsEnabled && ready && chosen==liveBlock && chosen !in state.cachedPrograms && state.programs[chosen]?.kind==ProgramKind.NEOVIM && model.neovimShortcuts.isNotEmpty()) {
                            NeovimShortcutButton(model.neovimShortcuts,keyTarget,controlled,
                                onChoose={item,target->client.neovimShortcut(item,target)},onCustomize={neovimSettings=true},layout=model.neovimShortcutLayout,effect=model.neovimShortcutEffect,hapticsEnabled=model.neovimShortcutHaptics,hazeState=terminalHaze,onExpandedChange={wheelBackdrop=it},
                                modifier=Modifier.fillMaxSize(),position=model.neovimShortcutPosition,onPosition=model::moveNeovimShortcut,bottomInset=bottomOverlayInset+(if(floating.isNotEmpty() || carouselBlocks.size>1) 64.dp else 10.dp))
                        }
                        val minimizingId=floatingMotion.minimizing?.id
                        MinimizingFloatingPane(floatingMotion,window?.layout?.any {it.id==minimizingId && it.minimized}==true)
                        if(floating.isNotEmpty()) FloatingPaneDock(floating,activeFloating?.id,state.programs,state.titles,ready,
                            ::restoreFloating,{activeFloating?.let {minimizeFloating(it.id)}},Modifier.matchParentSize().padding(bottom=bottomOverlayInset),
                            directories=state.directories,hazeState=terminalHaze,onExpandedChange={floatingBackdrop=it},onDockBounds={floatingMotion.dockBounds=it},
                            position=model.floatingDockPosition,onMove=model::moveFloatingDock,unread=activityBadges.panes,topOcclusion=currentHeaderOverlap)
                        }
                        if(tabLayout.position==TabBarPosition.RIGHT) tabRail()
                    } else Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp),contentAlignment=Alignment.Center) {
                        if(state.connected || !connectionRequested) Text(if(state.connected) "Choose a session, or start a new one." else "Your terminals, anywhere.",
                            fontFamily=MonoUi,fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if(state.connected || state.phase=="preview" || client.hasScreen) {
                        WorkspaceBottomBar(model,client,state,windows,activeWindowId,displayedSession,
                            sideTabs=tabLayout.side,extendUnderNav=extendUnderNav,changingSession=changingSession,
                            animateWorking=!workspaceBackdrop,tabAttention=activityBadges.tabs,bellWindows=bellWindows,
                            manualUnreadWindows=manualUnreadWindows,onToggleUnread={w->
                                manualUnreadWindows=if(w.id in manualUnreadWindows) manualUnreadWindows-w.id else manualUnreadWindows+w.id
                            },
                            controlled=controlled,ready=ready,keyboardVisible=keyboardVisible,keyTarget=keyTarget,toolbarHeight=toolbarHeight,
                            composerOpen=composerOpen,
                            onToggleComposer={composerOpen=!composerOpen},
                            onCommandPalette={menuFocusSearch=true;menu=true},
                            onCloseTab={closeTarget=closeTabTarget(it)},onPaste=::pasteClipboard,onKeyboard=::toggleKeyboard,
                            actions={tabActions(false)})
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible=(state.connected || state.phase=="preview" || client.hasScreen) &&
                        !tabLayout.side && model.floatingTabBar && !composerOpen && carouselBlocks.isNotEmpty(),
                    enter=androidx.compose.animation.fadeIn(),
                    exit=androidx.compose.animation.fadeOut(),
                    modifier=Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .then(if(keyboardVisible) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)))
                        .padding(bottom=if(model.toolbarWithKeyboardOnly && !keyboardVisible) 6.dp else 50.dp),
                ) {
                    FloatingPanePill(
                        panes=carouselBlocks,
                        selectedId=chosen,
                        enabled=state.connected && !state.creating && !changingSession,
                        programs=state.programs,
                        titles=state.titles,
                        workingBlocks=state.workingBlocks,
                        progress=state.terminalProgress,
                        unreadPanes=activityBadges.panes,
                        animateWorking=!workspaceBackdrop,
                        onSelect=::openPane,
                        onSplit={split,id->client.createPane(split,id)},
                        onClose={closeTarget=closePaneTarget(it)},
                    )
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(
                            bottom=when {
                                !state.connected -> 16.dp
                                tabLayout.side -> 58.dp
                                model.floatingTabBar && composerOpen -> 58.dp
                                floating.isNotEmpty() && !composerOpen -> 148.dp
                                else -> 104.dp
                            },
                        ),
                    verticalArrangement=Arrangement.spacedBy(6.dp),
                ) {
                    model.images.state?.let {status->
                        Box(Modifier.fillMaxWidth().padding(horizontal=16.dp),contentAlignment=Alignment.CenterEnd) {
                            ImageUploadOverlay(status,model.images::retry,model.images::cancel,retryable=model.images.retryable,hazeState=terminalHaze)
                        }
                    }
                    PromptComposer(
                        visible=composerOpen && state.connected,
                        paneTitle=paneTitle,
                        text=composerDraft,
                        onTextChange={composerDraft=it},
                        canAttach=controlled && model.images.state==null,
                        enabled=ready,
                        onAttachImage=::chooseImage,
                        onAttachFile=::chooseFile,
                        onPaste={pasteClipboard()},
                        onSend={text->
                            if(!controlled) client.takeControl(showKeyboard=false)
                            client.paste(text)
                            client.type("\r")
                            composerDraft=""
                            composerOpen=false
                            if(model.hideKeyboardAfterSending && keyboardVisible) toggleKeyboard()
                        },
                        onClose={composerOpen=false},
                    )
                }
                UndoCloseBanner(
                    close=state.undoClose?.takeIf {ready && !paneObscured && it.serial!=dismissedUndo},
                    onUndo={client.undoClose(it)},
                    onDismiss={dismissedUndo=it},
                    modifier=Modifier.align(Alignment.BottomCenter).padding(horizontal=12.dp)
                        .padding(bottom=if(tabLayout.side || (model.floatingTabBar && composerOpen)) 66.dp else 108.dp),
                )
                val visibleNotification=activeTerminalNotification?.takeIf {!paneObscured}
                val canOpenNotification=visibleNotification!=null && visibleNotification.session.isNotBlank() &&
                    (visibleNotification.session!=displayedSession || (visibleNotification.block.isNotBlank() && visibleNotification.block!=chosen))
                TerminalNotificationBanner(
                    notification=visibleNotification,
                    serverLabel=model.activeServer.label,
                    canOpen=canOpenNotification,
                    onOpen={
                        visibleNotification?.let {client.openPane(it.session,it.block)}
                        activeTerminalNotification=null
                    },
                    onDismiss={activeTerminalNotification=null},
                    modifier=Modifier.align(Alignment.TopEnd).offset {IntOffset(0,currentHeaderOverlap())}.padding(horizontal=12.dp,vertical=10.dp),
                )
                if(terminalSearchOpen && client.hasScreen) {
                    val searchScreen by client.terminal.collectAsState()
                    TerminalSearchBar(
                        search=state.search?.takeIf {it.block==chosen},
                        onSearch={q,cs,step->client.search(q,cs,step)},
                        onClose={terminalSearchOpen=false;client.clearSearch()},
                        alternateScreen=searchScreen?.alternateScreen==true,
                        hazeState=terminalHaze,
                        modifier=Modifier.align(Alignment.TopEnd).padding(horizontal=12.dp,vertical=8.dp),
                    )
                }
                // Loading feedback must not resize the terminal grid during navigation.
                if(state.creating || navigation.pending)
                    LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(2.dp))

            }
        }
    }
    LaunchedEffect(currentSessionKey, windows, state.programs, state.titles, state.directories, changingSession, ready) {
        if (currentSessionKey.isNotBlank() && !changingSession && ready) {
            val cached = windows.mapIndexed { idx, w ->
                val pane = client.tabPaneIndex(w)
                val programs = client.tabPrograms(w)
                val prog = programs.getOrNull(pane) ?: ProgramIdentity.Terminal
                val blockId = w.blocks.getOrNull(pane)?.id.orEmpty()
                val title = prog.tabTitle(w.label, w.blocks.getOrNull(pane)?.label.orEmpty(), idx + 1, state.titles[blockId].orEmpty())
                val dir = state.directories[blockId].orEmpty()
                CachedSessionTab(w, programs, pane, title, dir)
            }
            model.recordSessionTabs(currentSessionKey, cached)
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible=homeOpen,
        enter=androidx.compose.animation.fadeIn(),
        exit=androidx.compose.animation.fadeOut(),
    ) {
        DisposableEffect(model) {
            model.showPaneCatalog(true)
            model.refreshSessionDetails()
            onDispose { model.showPaneCatalog(false) }
        }
        WorkspaceHomeScreen(
            servers=model.servers,
            sessionTargets=model.sessionTargets,
            paneCatalogSources=model.paneCatalogSources,
            activeServerId=model.activeServerId,
            activeSessionKey=currentSessionKey,
            activeWindowId=activeWindowId,
            activeWindows=windows,
            activePanePrograms=client::tabPrograms,
            activeSelectedPane=client::tabPaneIndex,
            activeTitles=state.titles,
            activeDirectories=state.directories,
            activeWorkingBlocks=state.workingBlocks,
            tabAttention=activityBadges.tabs,
            sessionTabCache=model.sessionTabCache,
            activitySources=model.activitySources,
            activityUnreadCount=activityBadges.elsewhere,
            onSelectActiveWindow={windowId->
                client.selectWindow(windowId)
                homeOpen=false
            },
            onSelectSession={sessionKey->
                model.selectSessionTarget(sessionKey)
                homeOpen=false
            },
            onSelectCatalogPane={target->
                if(model.openCatalogPane(target)) homeOpen=false
            },
            onOpenActivityTarget={target->
                homeOpen=false
                model.openActivity(target)
            },
            onRefreshActivity=model::refreshActivity,
            onNewTabInSession={target->
                if(target.key==currentSessionKey) {
                    client.createTab()
                } else {
                    model.selectSessionTarget(target.key)
                }
                homeOpen=false
            },
            onNewSession={newSession=true},
            onRenameSession=model::renameSession,
            onCloseSession=model::closeSession,
            onCloseActiveTab={closeTarget=closeTabTarget(it)},
            onCloseSessionTab={srv,sessionId,win->model.closeSessionTab(srv.id,sessionId,win)},
            onCloseSessionPane={srv,sessionId,blockId->model.closeSessionPane(srv.id,sessionId,blockId)},
            onOpenServers={servers=true},
            onOpenSettings={preferencesOpen=true},
            onOpenCommandPalette={menuFocusSearch=true;menu=true},
            onRefresh={
                model.refreshPaneCatalog()
                model.refreshSessionDetails()
            },
        )
    }
    state.activePrompt?.let {prompt->
        val actionTitle=state.rexActions.firstOrNull {it.name==prompt.action}?.displayTitle.orEmpty()
        RexPromptDialog(
            prompt=prompt,
            actionTitle=actionTitle,
            hazeState=workspaceHaze,
            onSubmitText={text->client.replyPromptText(prompt.callId,text)},
            onSubmitIds={ids->client.replyPromptIds(prompt.callId,ids)},
            onCancel={client.replyPromptCancelled(prompt.callId)},
        )
    }
    if(menu || quickSwitcherOpen) {
        val showProgramResume=menu && ready && chosenBlock!=null && chosen==liveBlock && state.supportsProgramResume
        if(showProgramResume) {
            DisposableEffect(client,state.selectedSession,liveBlock,state.connectionEpoch,state.navigationId) {
                client.watchProgramResume(state,true)
                onDispose {client.watchProgramResume(state,false)}
            }
        }
        val canTakeControl=ready && client.hasScreen
        val canAttach=controlled && model.images.state==null
        val canMutateSession=ready && displayedSession.isNotBlank()
        val isZoomed=window?.zoomed?.isNotBlank()==true
        val chosenPlacement=window?.layout?.firstOrNull {it.id==chosen}
        val chosenFloating=chosenPlacement?.floating==true
        val tiledCount=window?.tiledPanes().orEmpty().size
        val paletteItems=remember(
            controlled,canAttach,canMutateSession,canTakeControl,client.hasScreen,state.connected,
            state.rexActions,state.rexBindings,
            palette.dark,model.appearance,model.improveTextContrast,model.forceThemePalette,model.activePaneHighlight,
            model.copyOnSelection,model.playAnimationOnCopy,model.roundedSelectionCorners,
            model.tintWithTheme,model.fadeUnfocusedPanes,model.terminalPadding,model.terminalCursorStyle,model.terminalCursorForceStyle,model.terminalCursorBlinkSpeed,model.terminalCursorShader,model.terminalLineHeight,model.terminalFontFamily,model.terminalLigatures,model.terminalSmoothScrolling,model.matchProgramBackgrounds,model.floatingNetworkDiagnostics,model.preferGeneratedTitles,model.keyboardSuggestions,model.keepKeyboardOpen,model.openKeyboardManually,model.keyboardToolbarUseSymbols,model.keyboardToolbarHaptics,
            model.floatingTabBar,model.keepScreenAwake,model.enterSubmits,model.hideKeyboardAfterSending,model.terminalBellSound,
            unfoldedFullScreen,multiplePanes,chosenBlock,chosenFloating,tiledCount,window,windows,
            model.sessionTargets,currentSessionKey,model.lastSessionKey,model.connectedCount,model.themes,customCommands,
        ) {
            buildList {
                add(CommandPaletteItem("nav:go-session","Go to Session…","",CommandCategory.SESSIONS,ChromeIcon.SESSIONS,listOf("session","switch","project"),shortcut="⌘K",enabled=model.sessionTargets.isNotEmpty()) {picker="sessions"})
                add(CommandPaletteItem("nav:go-anything","Go to Anything…","Jump to any pane, tab, session, command, or setting",CommandCategory.SESSIONS,ChromeIcon.SEARCH,listOf("home","all","panes","tabs","search","project","quick","switcher"),shortcut="⌘P",enabled=true) {quickSwitcherOpen=true})
                add(CommandPaletteItem("nav:activity","View Activity…","",CommandCategory.ACTIONS,ChromeIcon.EYE,listOf("unread","working","done","tasks"),enabled=model.connectedCount>0) {model.showActivity(true)})
                if(window!=null && canMutateSession) {
                    add(CommandPaletteItem("nav:rename-tab","Rename Tab",window.label,CommandCategory.PANES,ChromeIcon.EDIT,listOf("title","window")) {
                        paletteRename=TerminalRenameTarget(window.id,window.id,tab=true,label=window.label)
                    })
                }
                add(CommandPaletteItem("nav:switch-host","Switch Host","",CommandCategory.SESSIONS,ChromeIcon.SERVER,listOf("server","remote","mac","host"),enabled=model.servers.isNotEmpty()) {servers=true})
                add(CommandPaletteItem("nav:add-host","Add Remote Host…","",CommandCategory.SESSIONS,ChromeIcon.ADD,listOf("server","connect","new host")) {addServer=true})
                add(CommandPaletteItem("nav:forward-port","Forward Port…","",CommandCategory.ACTIONS,ChromeIcon.SERVER,listOf("localhost","tunnel","port","preview"),enabled=state.connected) {forwards=true})

                val rexItems=state.rexActions.filter {it.isPaletteVisible}
                    .sortedBy {if(it.kind=="lua") 0 else 1}
                for(action in rexItems) {
                    val shortcut=RexKeyBindings.shortcutForAction(state.rexBindings,action.name)
                    val subtitle=action.description.ifBlank {action.category.ifBlank {action.source}}
                    val keywords=(action.keywords.split(' ')+listOf(action.name,action.category,action.kind)).filter {it.isNotBlank()}
                    add(CommandPaletteItem(
                        id="rex:${action.name}",
                        title=action.displayTitle,
                        subtitle=subtitle,
                        category=CommandCategory.REX,
                        icon=if(action.kind=="lua") ChromeIcon.CONTROL else ChromeIcon.KEYBOARD,
                        keywords=keywords,
                        shortcut=shortcut,
                        enabled=state.connected,
                    ) {
                        client.runRexAction(action.name,origin="palette")
                    })
                }
                for(custom in customCommands) {
                    add(CommandPaletteItem("custom:${custom.id}",custom.name,custom.command,CommandCategory.CUSTOM,ChromeIcon.ENTER,listOf("custom","snippet",custom.command),enabled=controlled) {
                        client.paste(custom.command)
                        if(custom.sendEnter) client.type("\r")
                    })
                }
                add(CommandPaletteItem("action:composer","Prompt composer","Compose multi-line message with dictation",CommandCategory.ACTIONS,ChromeIcon.EDIT,listOf("message","compose","dictate","prompt"),enabled=state.connected) {composerOpen=true})
                add(CommandPaletteItem("action:diagnostics","Network diagnostics","Inspect host latency, transport, and reconnects",CommandCategory.ACTIONS,ChromeIcon.SERVER,listOf("latency","rtt","ping","tailscale","network"),enabled=model.servers.isNotEmpty()) {diagnosticsOpen=true})
                add(CommandPaletteItem("action:find","Find in terminal","Search scrollback output",CommandCategory.ACTIONS,ChromeIcon.SEARCH,listOf("search","grep","scrollback","text"),shortcut="Ctrl+Shift+F",enabled=client.hasScreen) {terminalSearchOpen=true})
                add(CommandPaletteItem("action:image","Insert photo…","Upload image from gallery",CommandCategory.ACTIONS,ChromeIcon.IMAGE,listOf("upload","picture","screenshot"),enabled=canAttach,run=::chooseImage))
                add(CommandPaletteItem("action:file","Insert file…","Upload any file to active pane",CommandCategory.ACTIONS,ChromeIcon.FILE,listOf("upload","attach"),enabled=canAttach,run=::chooseFile))
                add(CommandPaletteItem("action:paste","Paste from clipboard","",CommandCategory.ACTIONS,ChromeIcon.PASTE,listOf("clipboard"),enabled=controlled) {pasteClipboard()})
                add(CommandPaletteItem("action:copy-viewport","Copy viewport","Copy visible terminal text",CommandCategory.ACTIONS,ChromeIcon.COPY,listOf("clipboard","text"),enabled=client.hasScreen) {
                    client.terminal.value?.let {screen->
                        (getClipboard(context) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Rex terminal",screen.plainText()))
                    }
                })
                if(canTakeControl) {
                    add(CommandPaletteItem("action:ownership",if(controlled) "Release control" else "Take control","",CommandCategory.ACTIONS,ChromeIcon.POINTER,listOf("focus","resize","owner")) {
                        if(controlled) client.releaseControl() else client.takeControl()
                    })
                }
                add(CommandPaletteItem("action:change-theme","Change Theme","",CommandCategory.ACTIONS,ChromeIcon.SUN,listOf("appearance","color","palette","theme")) {appearance=true})
                add(CommandPaletteItem("action:light-scheme","Light Color Scheme","",CommandCategory.ACTIONS,ChromeIcon.SUN,listOf("theme","appearance","light","mode"),checked=model.appearance==Appearance.LIGHT) {model.changeAppearance(Appearance.LIGHT)})
                add(CommandPaletteItem("action:dark-scheme","Dark Color Scheme","",CommandCategory.ACTIONS,ChromeIcon.MOON,listOf("theme","appearance","dark","mode"),checked=model.appearance==Appearance.DARK) {model.changeAppearance(Appearance.DARK)})
                add(CommandPaletteItem("action:system-scheme","System Color Scheme","",CommandCategory.ACTIONS,ChromeIcon.SETTINGS,listOf("theme","appearance","auto","system"),checked=model.appearance==Appearance.SYSTEM) {model.changeAppearance(Appearance.SYSTEM)})
                add(CommandPaletteItem("action:refresh","Refresh sessions","",CommandCategory.ACTIONS,ChromeIcon.REFRESH,listOf("reload","sync"),enabled=state.connected) {client.refresh()})
                add(CommandPaletteItem("action:custom-manage","Manage custom commands…","Add or edit saved quick commands",CommandCategory.ACTIONS,ChromeIcon.EDIT,listOf("custom","snippets","macros")) {customCommandsOpen=true})

                // Searchable live Settings toggles (Rex iOS style with ✓)
                add(CommandPaletteItem("setting:improve-contrast","Improve Text Contrast","",CommandCategory.SETTINGS,ChromeIcon.EYE,listOf("theme","color","readability","contrast","terminal"),searchOnly=true,checked=model.improveTextContrast) {
                    model.changeImproveTextContrast(!model.improveTextContrast)
                })
                add(CommandPaletteItem("setting:force-palette","Force Theme Palette for Text","",CommandCategory.SETTINGS,ChromeIcon.SUN,listOf("theme","color","ansi","palette","terminal"),searchOnly=true,checked=model.forceThemePalette) {
                    model.changeForceThemePalette(!model.forceThemePalette)
                })
                add(CommandPaletteItem("setting:pane-highlight","Active Pane Highlight Color: ${model.activePaneHighlight.label}","",CommandCategory.SETTINGS,ChromeIcon.SPLIT,listOf("theme","pane","border","accent","highlight","color"),searchOnly=true) {
                    model.changeActivePaneHighlight(model.activePaneHighlight.next())
                })
                add(CommandPaletteItem("setting:floating-bar","Floating Pane Bar","",CommandCategory.SETTINGS,ChromeIcon.SPLIT,listOf("tab","pill","bar","layout","ios"),searchOnly=true,checked=model.floatingTabBar) {
                    model.changeFloatingTabBar(!model.floatingTabBar)
                })
                add(CommandPaletteItem("setting:enter-submits","Enter Submits","",CommandCategory.SETTINGS,ChromeIcon.ENTER,listOf("keyboard","send","return"),searchOnly=true,checked=model.enterSubmits) {
                    model.changeEnterSubmits(!model.enterSubmits)
                })
                add(CommandPaletteItem("setting:hide-kb-send","Hide Keyboard After Sending","",CommandCategory.SETTINGS,ChromeIcon.KEYBOARD,listOf("keyboard","composer","ime"),searchOnly=true,checked=model.hideKeyboardAfterSending) {
                    model.changeHideKeyboardAfterSending(!model.hideKeyboardAfterSending)
                })
                add(CommandPaletteItem("setting:bell-sound","Terminal Bell Sound","",CommandCategory.SETTINGS,ChromeIcon.BELL,listOf("bell","audio","sound","alert"),searchOnly=true,checked=model.terminalBellSound) {
                    model.changeTerminalBellSound(!model.terminalBellSound)
                })
                add(CommandPaletteItem("setting:copy-on-select","Copy on Selection","",CommandCategory.SETTINGS,ChromeIcon.COPY,listOf("selection","clipboard","copy","auto","haptic"),searchOnly=true,checked=model.copyOnSelection) {
                    model.changeCopyOnSelection(!model.copyOnSelection)
                })
                add(CommandPaletteItem("setting:copy-animation","Play Animation on Copy","",CommandCategory.SETTINGS,ChromeIcon.COPY,listOf("selection","clipboard","copy","shine","pulse","animation"),searchOnly=true,checked=model.playAnimationOnCopy) {
                    model.changePlayAnimationOnCopy(!model.playAnimationOnCopy)
                })
                add(CommandPaletteItem("setting:rounded-selection","Rounded Selection Corners","",CommandCategory.SETTINGS,ChromeIcon.COPY,listOf("selection","corners","rounded","highlight"),searchOnly=true,checked=model.roundedSelectionCorners) {
                    model.changeRoundedSelectionCorners(!model.roundedSelectionCorners)
                })
                add(CommandPaletteItem("setting:tint-with-theme","Tint with Theme","",CommandCategory.SETTINGS,ChromeIcon.SUN,listOf("theme","tint","surface","appearance","color"),searchOnly=true,checked=model.tintWithTheme) {
                    model.changeTintWithTheme(!model.tintWithTheme)
                })
                add(CommandPaletteItem("setting:fade-unfocused","Fade Unfocused Panes","",CommandCategory.SETTINGS,ChromeIcon.SPLIT,listOf("pane","dim","fade","unfocused","inactive"),searchOnly=true,checked=model.fadeUnfocusedPanes) {
                    model.changeFadeUnfocusedPanes(!model.fadeUnfocusedPanes)
                })
                add(CommandPaletteItem("setting:terminal-padding","Terminal Padding: ${model.terminalPadding.label}","",CommandCategory.SETTINGS,ChromeIcon.SPLIT,listOf("padding","margin","inset","spacing","layout"),searchOnly=true) {
                    model.changeTerminalPadding(model.terminalPadding.next())
                })
                add(CommandPaletteItem("setting:cursor-style","Cursor Style: ${model.terminalCursorStyle.label}","",CommandCategory.SETTINGS,ChromeIcon.POINTER,listOf("cursor","block","bar","underline","caret"),searchOnly=true) {
                    model.changeTerminalCursorStyle(model.terminalCursorStyle.next())
                })
                add(CommandPaletteItem("setting:cursor-force","Force Cursor Style","",CommandCategory.SETTINGS,ChromeIcon.POINTER,listOf("cursor","force","override","shape"),searchOnly=true,checked=model.terminalCursorForceStyle) {
                    model.changeTerminalCursorForceStyle(!model.terminalCursorForceStyle)
                })
                add(CommandPaletteItem("setting:cursor-blink","Cursor Blink Speed: ${model.terminalCursorBlinkSpeed.label}","",CommandCategory.SETTINGS,ChromeIcon.POINTER,listOf("cursor","blink","speed","steady","caret"),searchOnly=true) {
                    model.changeTerminalCursorBlinkSpeed(model.terminalCursorBlinkSpeed.next())
                })
                add(CommandPaletteItem("setting:cursor-shader","Cursor Shader: ${model.terminalCursorShader.label}","",CommandCategory.SETTINGS,ChromeIcon.POINTER,listOf("cursor","shader","trail","comet","warp","sweep","blaze","tapered","rainbow","experimental"),searchOnly=true) {
                    model.changeTerminalCursorShader(model.terminalCursorShader.next())
                })
                add(CommandPaletteItem("setting:terminal-font","Terminal Font: ${model.terminalFontFamily.label}","",CommandCategory.SETTINGS,ChromeIcon.SETTINGS,listOf("font","typeface","jetbrains","mono","typography"),searchOnly=true) {
                    model.changeTerminalFontFamily(model.terminalFontFamily.next())
                })
                add(CommandPaletteItem("setting:font-ligatures","Font Ligatures","",CommandCategory.SETTINGS,ChromeIcon.SETTINGS,listOf("font","ligatures","arrows","code","typography"),searchOnly=true,checked=model.terminalLigatures) {
                    model.changeTerminalLigatures(!model.terminalLigatures)
                })
                add(CommandPaletteItem("setting:smooth-scrolling","Smooth Scrolling","",CommandCategory.SETTINGS,ChromeIcon.SPLIT,listOf("scroll","smooth","history","terminal"),searchOnly=true,checked=model.terminalSmoothScrolling) {
                    model.changeTerminalSmoothScrolling(!model.terminalSmoothScrolling)
                })
                add(CommandPaletteItem("setting:match-program-bg","Match Program Backgrounds","",CommandCategory.SETTINGS,ChromeIcon.SUN,listOf("background","padding","program","neovim","theme"),searchOnly=true,checked=model.matchProgramBackgrounds) {
                    model.changeMatchProgramBackgrounds(!model.matchProgramBackgrounds)
                })
                add(CommandPaletteItem("setting:network-overlay","Network Diagnostics Overlay","",CommandCategory.SETTINGS,ChromeIcon.SERVER,listOf("network","diagnostics","latency","rtt","hud","overlay","developer"),searchOnly=true,checked=model.floatingNetworkDiagnostics) {
                    model.changeFloatingNetworkDiagnostics(!model.floatingNetworkDiagnostics)
                })
                add(CommandPaletteItem("setting:line-height","Line Height: ${model.terminalLineHeight.label}","",CommandCategory.SETTINGS,ChromeIcon.SETTINGS,listOf("typography","line","height","spacing","font"),searchOnly=true) {
                    model.changeTerminalLineHeight(model.terminalLineHeight.next())
                })
                add(CommandPaletteItem("setting:prefer-generated-titles","Prefer Generated Titles","",CommandCategory.SETTINGS,ChromeIcon.EDIT,listOf("title","header","program","shell","name"),searchOnly=true,checked=model.preferGeneratedTitles) {
                    model.changePreferGeneratedTitles(!model.preferGeneratedTitles)
                })
                add(CommandPaletteItem("setting:keyboard-suggestions","Keyboard Suggestions & Autocorrect","",CommandCategory.SETTINGS,ChromeIcon.KEYBOARD,listOf("keyboard","autocorrect","suggestions","composing","ime","gboard"),searchOnly=true,checked=model.keyboardSuggestions) {
                    model.changeKeyboardSuggestions(!model.keyboardSuggestions)
                })
                add(CommandPaletteItem("setting:keep-keyboard-open","Keep Keyboard Open","",CommandCategory.SETTINGS,ChromeIcon.KEYBOARD,listOf("keyboard","reopen","persist","pane"),searchOnly=true,checked=model.keepKeyboardOpen) {
                    model.changeKeepKeyboardOpen(!model.keepKeyboardOpen)
                })
                add(CommandPaletteItem("setting:open-keyboard-manually","Open Keyboard Manually","",CommandCategory.SETTINGS,ChromeIcon.KEYBOARD,listOf("keyboard","manual","tap","scroll"),searchOnly=true,checked=model.openKeyboardManually) {
                    model.changeOpenKeyboardManually(!model.openKeyboardManually)
                })
                add(CommandPaletteItem("setting:toolbar-symbols","Key Bar: Use Symbols","",CommandCategory.SETTINGS,ChromeIcon.KEYBOARD,listOf("keyboard","toolbar","symbols","icons","labels"),searchOnly=true,checked=model.keyboardToolbarUseSymbols) {
                    model.changeKeyboardToolbarUseSymbols(!model.keyboardToolbarUseSymbols)
                })
                add(CommandPaletteItem("setting:toolbar-haptics","Key Bar: Haptic Feedback","",CommandCategory.SETTINGS,ChromeIcon.KEYBOARD,listOf("keyboard","toolbar","haptic","vibration"),searchOnly=true,checked=model.keyboardToolbarHaptics) {
                    model.changeKeyboardToolbarHaptics(!model.keyboardToolbarHaptics)
                })

                add(CommandPaletteItem("pane:overview","Tab overview","Visual preview grid of open tabs",CommandCategory.PANES,ChromeIcon.SPLIT,listOf("grid","preview","tabs","windows"),shortcut="Ctrl+Shift+O",enabled=windows.isNotEmpty()) {tabOverview=true})
                add(CommandPaletteItem("pane:new-tab","New tab","",CommandCategory.PANES,ChromeIcon.ADD,listOf("window","terminal"),enabled=canMutateSession) {client.createTab()})
                if(chosen.isNotBlank()) {
                    add(CommandPaletteItem("pane:split-right","Split right","Open pane beside current",CommandCategory.PANES,ChromeIcon.SPLIT_RIGHT,listOf("horizontal","new pane"),enabled=canMutateSession) {
                        client.createPane(PaneSplit.RIGHT,chosen,keepTiled=allowFloatingOverlay && tiles!=null && floating.any {it.id==chosen})
                    })
                    add(CommandPaletteItem("pane:split-below","Split below","Open pane under current",CommandCategory.PANES,ChromeIcon.SPLIT_BELOW,listOf("vertical","new pane"),enabled=canMutateSession) {
                        client.createPane(PaneSplit.BELOW,chosen,keepTiled=allowFloatingOverlay && tiles!=null && floating.any {it.id==chosen})
                    })
                }
                if(window!=null && canMutateSession) {
                    add(CommandPaletteItem("pane:rename-tab","Rename tab",window.label,CommandCategory.PANES,ChromeIcon.EDIT,listOf("title","window")) {
                        paletteRename=TerminalRenameTarget(window.id,window.id,tab=true,label=window.label)
                    })
                }
                if(window!=null && chosenBlock!=null && canMutateSession) {
                    add(CommandPaletteItem("pane:rename-pane","Rename pane",paneTitle,CommandCategory.PANES,ChromeIcon.EDIT,listOf("title","block")) {
                        paletteRename=TerminalRenameTarget(window.id,chosenBlock.id,tab=false,label=chosenBlock.label)
                    })
                }
                if(window!=null && chosen.isNotBlank() && !chosenFloating && tiledCount>1 && canMutateSession) {
                    add(CommandPaletteItem("pane:float","Float pane","Detach into a floating overlay",CommandCategory.PANES,ChromeIcon.FLOAT,listOf("overlay","window")) {
                        client.editTerminal(displayedSession,window.id,chosen,"float_pane",focus=true)
                    })
                }
                if(window!=null && chosen.isNotBlank() && chosenFloating && canMutateSession) {
                    add(CommandPaletteItem("pane:dock","Dock pane","Attach floating pane into layout",CommandCategory.PANES,ChromeIcon.SPLIT,listOf("tile","attach")) {
                        dockFloatingPane=chosen
                    })
                }
                if(unfoldedFullScreen) {
                    add(CommandPaletteItem("pane:layout-mode",if(multiplePanes) "Switch to Single pane" else "Switch to Multiple panes","",CommandCategory.PANES,if(multiplePanes) ChromeIcon.ZOOM else ChromeIcon.SPLIT,listOf("grid","tiled")) {
                        model.changePaneLayout(paneOrientation,!multiplePanes)
                    })
                }
                if(chosen.isNotBlank() && (isZoomed || (tiles!=null && tiles.size>1))) {
                    add(CommandPaletteItem("pane:zoom",if(isZoomed) "Unzoom pane" else "Zoom pane","",CommandCategory.PANES,if(isZoomed) ChromeIcon.UNZOOM else ChromeIcon.ZOOM,listOf("fullscreen","maximize"),enabled=canMutateSession) {
                        client.zoom(chosen,!isZoomed)
                    })
                }
                if(chosenBlock!=null && ready) {
                    add(CommandPaletteItem("pane:close","Close pane",paneTitle,CommandCategory.PANES,ChromeIcon.CLOSE,listOf("kill","remove"),destructive=true) {
                        closeTarget=closePaneTarget(chosenBlock)
                    })
                }
                add(CommandPaletteItem("pane:activity","Open Activity","Agent tasks and alerts",CommandCategory.PANES,ChromeIcon.EYE,listOf("agents","status","notifications")) {model.showActivity(true)})
                add(CommandPaletteItem("pane:switcher","Manage tabs & panes","Reorder, rename, split, and dock",CommandCategory.PANES,ChromeIcon.SPLIT,listOf("windows","layout","list")) {picker="tabs"})

                windows.forEachIndexed {index,tab->
                    if(tab.id!=window?.id) {
                        val title=tab.label.ifBlank {"Tab ${index+1}"}
                        add(CommandPaletteItem("tab:${tab.id}","Switch to $title","${tab.blocks.size} pane${if(tab.blocks.size==1) "" else "s"}",CommandCategory.PANES,ChromeIcon.TAB,listOf("window",title)) {
                            client.selectWindow(tab.id)
                        })
                    }
                }

                add(CommandPaletteItem("session:new","New session",model.activeServer.label,CommandCategory.SESSIONS,ChromeIcon.ADD,listOf("create"),enabled=ready) {newSession=true})
                if(model.lastSessionKey.isNotBlank() && model.lastSessionKey!=currentSessionKey) {
                    add(CommandPaletteItem("session:last","Jump to previous session","",CommandCategory.SESSIONS,ChromeIcon.SESSIONS,listOf("back","recent")) {model.jumpLastSession()})
                }
                for(target in model.sessionTargets) {
                    if(target.key!=currentSessionKey) {
                        add(CommandPaletteItem("session:${target.key}",target.session.label,target.server.label,CommandCategory.SESSIONS,ChromeIcon.SESSIONS,listOf("switch",target.server.label)) {
                            model.selectSessionTarget(target.key)
                        })
                    }
                }

                add(CommandPaletteItem("settings:forwards","Port forwarding","Open and manage TCP tunnels",CommandCategory.SETTINGS,ChromeIcon.SERVER,listOf("tunnel","localhost","ports")) {forwards=true})
                add(CommandPaletteItem("settings:servers","Servers","${model.connectedCount} connected",CommandCategory.SETTINGS,ChromeIcon.SERVER,listOf("hosts","connect","add")) {servers=true})
                add(CommandPaletteItem("settings:preferences","Preferences","",CommandCategory.SETTINGS,ChromeIcon.SETTINGS,listOf("config","options")) {preferencesOpen=true})
                add(CommandPaletteItem("settings:appearance","Appearance & themes","",CommandCategory.SETTINGS,ChromeIcon.SUN,listOf("color","dark","light")) {appearance=true})
                add(CommandPaletteItem("settings:font","Font size","",CommandCategory.SETTINGS,ChromeIcon.EDIT,listOf("text","size","zoom")) {fontPicker=true})
                add(CommandPaletteItem("settings:network","Network & Tailscale","",CommandCategory.SETTINGS,ChromeIcon.SERVER,listOf("headscale","vpn")) {networkSettings=true})
                add(CommandPaletteItem("settings:ssh-keys","SSH keys","",CommandCategory.SETTINGS,ChromeIcon.FILE,listOf("private key","auth")) {sshKeysSettings=true})
                add(CommandPaletteItem("settings:toolbar","Keyboard toolbar","",CommandCategory.SETTINGS,ChromeIcon.KEYBOARD,listOf("keys","buttons")) {toolbarSettings=true})
                add(CommandPaletteItem("settings:ctrl-shortcuts","Ctrl shortcut buttons","",CommandCategory.SETTINGS,ChromeIcon.CONTROL,listOf("keys","macros")) {controlSettings=true})
                add(CommandPaletteItem("settings:neovim","Neovim shortcuts","",CommandCategory.SETTINGS,ChromeIcon.KEYBOARD,listOf("vim","wheel","radial")) {neovimSettings=true})
                add(CommandPaletteItem("settings:alerts","Background alerts","",CommandCategory.SETTINGS,ChromeIcon.EYE,listOf("notifications")) {alerts=true})
                add(CommandPaletteItem("settings:about","About Rexling","",CommandCategory.SETTINGS,ChromeIcon.MORE,listOf("version","build")) {about=true})

                for(theme in model.themes) {
                    val mode=if(theme.terminal.dark) "Dark theme" else "Light theme"
                    add(CommandPaletteItem("theme:${theme.id}",theme.name,mode,CommandCategory.THEMES,if(theme.terminal.dark) ChromeIcon.MOON else ChromeIcon.SUN,listOf("theme","color",if(theme.terminal.dark) "dark" else "light"),searchOnly=true) {
                        model.chooseTheme(theme.id)
                        model.changeAppearance(if(theme.terminal.dark) Appearance.DARK else Appearance.LIGHT)
                    })
                }
            }
        }
        if(menu) TerminalActionsDrawer(
            title=if(chosenBlock==null) "Terminal actions" else paneTitle,
            subtitle=listOfNotNull(sessionLabel,model.activeServer.label.takeIf {model.servers.isNotEmpty()}).joinToString(" · "),
            status=if(state.connected) if(controlled) "In control" else "Viewing terminal" else state.phase,
            dimensions=client.screenDimensions,
            controlled=controlled,
            ownership=if(canTakeControl) ({
                if(controlled) client.releaseControl() else client.takeControl()
            }) else null,
            quickActions=listOfNotNull(
                TerminalDrawerAction("Paste",ChromeIcon.PASTE,enabled=controlled) {pasteClipboard()},
                TerminalDrawerAction("Image",ChromeIcon.IMAGE,enabled=canAttach,run=::chooseImage),
                TerminalDrawerAction("Attach file",ChromeIcon.FILE,enabled=canAttach,run=::chooseFile),
                TerminalDrawerAction("Copy viewport",ChromeIcon.COPY,enabled=client.hasScreen) {
                    client.terminal.value?.let {screen->
                        (getClipboard(context) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Rex terminal",screen.plainText()))
                    }
                },
                if(unfoldedFullScreen) {
                    TerminalDrawerAction(if(multiplePanes) "Single pane" else "Multiple panes",
                        if(multiplePanes) ChromeIcon.ZOOM else ChromeIcon.SPLIT) {
                        model.changePaneLayout(paneOrientation,!multiplePanes)
                    }
                } else null,
                TerminalDrawerAction(if(palette.dark) "Light theme" else "Dark theme",
                    if(palette.dark) ChromeIcon.SUN else ChromeIcon.MOON) {
                    model.changeAppearance(if(palette.dark) Appearance.LIGHT else Appearance.DARK)
                },
            ),
            actions=listOf(
                TerminalDrawerAction("Find in terminal",ChromeIcon.SEARCH,enabled=client.hasScreen) {terminalSearchOpen=true},
                TerminalDrawerAction("New session",ChromeIcon.ADD,enabled=ready,opensDrawer=true) {newSession=true},
                TerminalDrawerAction("Port forwarding",ChromeIcon.SERVER,opensDrawer=true) {forwards=true},
                TerminalDrawerAction("Servers · ${model.connectedCount} connected",ChromeIcon.SERVER,opensDrawer=true) {servers=true},
                TerminalDrawerAction("Refresh sessions",ChromeIcon.REFRESH,enabled=state.connected) {client.refresh()},
            ),
            showProgramResume=showProgramResume,
            programResume=state.programResume,
            transportLabel=when {
                !state.connected -> ""
                NetworkSettings.route(model.activeServer.endpoint)==ServerNetworkRoute.BUILTIN -> "Tailscale"
                model.activeServer.endpoint.startsWith("ssh://",ignoreCase=true) -> "SSH"
                else -> "HTTPS"
            },
            rttMs=if(state.connected) state.rttMs else null,
            reconnectCount=if(state.connected) state.reconnectCount else 0,
            onDiagnostics={menu=false;menuFocusSearch=false;diagnosticsOpen=true},
            onPreferences={preferencesOpen=true},
            onClosePane=chosenBlock?.takeIf {ready}?.let {block-> {closeTarget=closePaneTarget(block)} },
            onDismiss={menu=false;menuFocusSearch=false},
            hazeState=workspaceHaze,
            paletteItems=paletteItems,
            recentIds=recentCommands,
            onExecuted={id->
                recentCommands=CommandPaletteStore.recordRecent(recentCommands,id)
                CommandPaletteStore.saveRecent(context,recentCommands)
            },
            autoFocusSearch=menuFocusSearch,
        )
        if(quickSwitcherOpen) {
            val quickSwitchItems=remember(
                windows,activeWindowId,chosen,state.programs,state.titles,state.directories,
                state.workingBlocks,activityBadges.panes,activityBadges.tabs,model.preferGeneratedTitles,
                model.sessionTargets,currentSessionKey,model.activeServerId,displayedSession,
                model.paneCatalogSources,paletteItems,
            ) {
                buildQuickSwitchItems(
                    windows=windows,
                    activeWindowId=activeWindowId,
                    activeBlockId=chosen,
                    programs=state.programs,
                    titles=state.titles,
                    directories=state.directories,
                    workingBlocks=state.workingBlocks,
                    unreadPanes=activityBadges.panes.keys,
                    unreadTabs=activityBadges.tabs.keys,
                    paneLastActiveMs=paneLastActiveMs.toMap(),
                    preferGeneratedTitles=model.preferGeneratedTitles,
                    sessionTargets=model.sessionTargets,
                    currentSessionKey=currentSessionKey,
                    activeServerId=model.activeServerId,
                    activeSessionId=displayedSession,
                    paneCatalogSources=model.paneCatalogSources,
                    paletteItems=paletteItems,
                    onSelectPaneInActiveSession={winId,blockId->
                        if(winId!=activeWindowId) client.selectWindow(winId)
                        openPane(blockId)
                    },
                    onSelectCatalogPane={target->model.openCatalogPane(target)},
                    onSelectTab={winId->client.selectWindow(winId)},
                    onSelectSession={key->model.selectSessionTarget(key)},
                )
            }
            QuickSwitcherSheet(
                items=quickSwitchItems,
                onRefreshCatalog=model::refreshPaneCatalog,
                onClose={quickSwitcherOpen=false},
                hazeState=workspaceHaze,
            )
        }
    }
    if(model.activityVisible) ActivitySheet(model.activitySources,model::refreshActivity,{item->homeOpen=false;model.openActivity(item)},onClose={model.showActivity(false)},onSeen=model::markActivitySeen,onMarkAll=model::markAllActivitySeen,hazeState=workspaceHaze)
    NetworkPrompts()
    if(sshKeysSettings) SshKeysSheet(
        onClose={sshKeysSettings=false;returnToPreferences=false;preferencesPage=null},
        hazeState=workspaceHaze,
        onBack=if(returnToPreferences) ({sshKeysSettings=false;returnToPreferences=false;preferencesOpen=true}) else null,
    )
    if(networkSettings) NetworkSheet(
        model.activeServer,state.connected,hazeState=workspaceHaze,
        onBack=if(returnToPreferences) ({networkSettings=false;returnToPreferences=false;preferencesOpen=true}) else null,
    ) {networkSettings=false;returnToPreferences=false;preferencesPage=null}
    if(diagnosticsOpen) {
        val rows=model.hostDiagnostics()
        NetworkDiagnosticsDialog(
            activeHost=rows.firstOrNull {it.active},
            hosts=rows,
            networkAvailable=model.networkAvailable,
            onSelectHost={model.connectServer(it)},
            onDismiss={diagnosticsOpen=false},
            hazeState=workspaceHaze,
        )
    }
    if(preferencesOpen) PreferencesSheet(
        {preferencesOpen=false;returnToPreferences=true;appearance=true},
        {preferencesOpen=false;returnToPreferences=true;fontPicker=true},
        {preferencesOpen=false;returnToPreferences=true;alerts=true},
        {preferencesOpen=false;returnToPreferences=true;about=true},
        onNetwork={preferencesOpen=false;returnToPreferences=true;networkSettings=true},
        onSshKeys={preferencesOpen=false;returnToPreferences=true;sshKeysSettings=true},
        onClose={preferencesOpen=false;returnToPreferences=false;preferencesPage=null},
        shortcutGesture=model.shortcutGesture,onShortcutGesture=model::changeShortcutGesture,
        onNeovim={preferencesOpen=false;returnToPreferences=true;neovimSettings=true},
        arrowJoystickEnabled=model.arrowJoystickEnabled,onArrowJoystick=model::changeArrowJoystick,
        enterSubmits=model.enterSubmits,onEnterSubmits=model::changeEnterSubmits,
        hideKeyboardAfterSending=model.hideKeyboardAfterSending,onHideKeyboardAfterSending=model::changeHideKeyboardAfterSending,
        separateSendAndNewline=model.separateSendAndNewline,onSeparateSendAndNewline=model::changeSeparateSendAndNewline,
        toolbarWithKeyboardOnly=model.toolbarWithKeyboardOnly,onToolbarWithKeyboardOnly=model::changeToolbarWithKeyboardOnly,
        toolbarSystemColors=model.toolbarSystemColors,onToolbarSystemColors=model::changeToolbarSystemColors,
        compactHeaderMode=model.compactHeaderMode,onCompactHeaderMode=model::changeCompactHeaderMode,
        immersiveStatusBar=model.immersiveStatusBar,onImmersiveStatusBar=model::changeImmersiveStatusBar,
        terminalBellMode=model.terminalBellMode,onTerminalBellMode=model::changeTerminalBellMode,
        terminalBellSound=model.terminalBellSound,onTerminalBellSound=model::changeTerminalBellSound,
        floatingTabBar=model.floatingTabBar,onFloatingTabBar=model::changeFloatingTabBar,
        copyOnSelection=model.copyOnSelection,onCopyOnSelection=model::changeCopyOnSelection,
        playAnimationOnCopy=model.playAnimationOnCopy,onPlayAnimationOnCopy=model::changePlayAnimationOnCopy,
        roundedSelectionCorners=model.roundedSelectionCorners,onRoundedSelectionCorners=model::changeRoundedSelectionCorners,
        tintWithTheme=model.tintWithTheme,onTintWithTheme=model::changeTintWithTheme,
        fadeUnfocusedPanes=model.fadeUnfocusedPanes,onFadeUnfocusedPanes=model::changeFadeUnfocusedPanes,
        terminalPadding=model.terminalPadding,onTerminalPadding=model::changeTerminalPadding,
        terminalCursorStyle=model.terminalCursorStyle,onTerminalCursorStyle=model::changeTerminalCursorStyle,
        terminalCursorForceStyle=model.terminalCursorForceStyle,onTerminalCursorForceStyle=model::changeTerminalCursorForceStyle,
        terminalCursorBlinkSpeed=model.terminalCursorBlinkSpeed,onTerminalCursorBlinkSpeed=model::changeTerminalCursorBlinkSpeed,
        terminalCursorShader=model.terminalCursorShader,onTerminalCursorShader=model::changeTerminalCursorShader,
        terminalLineHeight=model.terminalLineHeight,onTerminalLineHeight=model::changeTerminalLineHeight,
        terminalFontFamily=model.terminalFontFamily,onTerminalFontFamily=model::changeTerminalFontFamily,
        terminalLigatures=model.terminalLigatures,onTerminalLigatures=model::changeTerminalLigatures,
        terminalSmoothScrolling=model.terminalSmoothScrolling,onTerminalSmoothScrolling=model::changeTerminalSmoothScrolling,
        matchProgramBackgrounds=model.matchProgramBackgrounds,onMatchProgramBackgrounds=model::changeMatchProgramBackgrounds,
        floatingNetworkDiagnostics=model.floatingNetworkDiagnostics,onFloatingNetworkDiagnostics=model::changeFloatingNetworkDiagnostics,
        appIcon=model.appIcon,onAppIcon={model.changeAppIcon(context,it)},
        fontSize=fontSize,onFontSizeChange={model.changeFontSize(tabWidth.first,it)},
        preferGeneratedTitles=model.preferGeneratedTitles,onPreferGeneratedTitles=model::changePreferGeneratedTitles,
        keyboardSuggestions=model.keyboardSuggestions,onKeyboardSuggestions=model::changeKeyboardSuggestions,
        keepKeyboardOpen=model.keepKeyboardOpen,onKeepKeyboardOpen=model::changeKeepKeyboardOpen,
        openKeyboardManually=model.openKeyboardManually,onOpenKeyboardManually=model::changeOpenKeyboardManually,
        keyboardToolbarUseSymbols=model.keyboardToolbarUseSymbols,onKeyboardToolbarUseSymbols=model::changeKeyboardToolbarUseSymbols,
        keyboardToolbarHaptics=model.keyboardToolbarHaptics,onKeyboardToolbarHaptics=model::changeKeyboardToolbarHaptics,
        appearance=model.appearance,onAppearanceChange=model::changeAppearance,
        themes=model.themes,lightTheme=model.theme(false),darkTheme=model.theme(true),onThemeSelect=model::chooseTheme,
        initialPage=preferencesPage,onPageChange={preferencesPage=it},
        appearanceLabel=when(model.appearance) {Appearance.SYSTEM->"Auto";Appearance.LIGHT->"Light";Appearance.DARK->"Dark"},
        themeName=model.theme(palette.dark).name,
        serverCount=model.servers.size,
        versionLabel=BuildConfig.VERSION_NAME,
        tabLayouts=model.tabLayouts,tabWidth=tabWidth,onTabLayout=model::changeTabLayout,
        paneLayouts=model.paneLayouts,paneOrientation=paneOrientation,onPaneLayout=model::changePaneLayout,
        codexTitleAttention=model.experimentalCodexAttention,onCodexTitleAttention=model::changeCodexAttention,
        minimizeFloatingPanes=model.minimizeFloatingPanes,onMinimizeFloatingPanes=model::changeMinimizeFloatingPanes,
        keepScreenAwake=model.keepScreenAwake,onKeepScreenAwake=model::changeKeepScreenAwake,
        onToolbar={preferencesOpen=false;returnToPreferences=true;toolbarSettings=true},
        onControlItems={preferencesOpen=false;returnToPreferences=true;controlSettings=true},
        hazeState=workspaceHaze)
    if(controlSettings) ControlShortcutsSheet(
        model.controlItems,model::saveControlShortcuts,
        onClose={controlSettings=false;returnToPreferences=false;preferencesPage=null},
        hazeState=workspaceHaze,
        onBack=if(returnToPreferences) ({controlSettings=false;returnToPreferences=false;preferencesOpen=true}) else null,
    )
    if(toolbarSettings) KeyboardToolbarSheet(
        model.toolbarKeys,model::changeToolbar,
        onClose={toolbarSettings=false;returnToPreferences=false;preferencesPage=null},
        controlItems=model.controlItems,customCommands=customCommands,hazeState=workspaceHaze,
        onBack=if(returnToPreferences) ({toolbarSettings=false;returnToPreferences=false;preferencesOpen=true}) else null,
    )
    if(neovimSettings) NeovimShortcutsSheet(
        model.neovimShortcuts,model::saveNeovimShortcuts,
        onClose={neovimSettings=false;returnToPreferences=false;preferencesPage=null},
        enabled=model.neovimShortcutsEnabled,onEnabled=model::enableNeovimShortcuts,
        layout=model.neovimShortcutLayout,onLayout=model::changeNeovimShortcutLayout,effect=model.neovimShortcutEffect,onEffect=model::changeNeovimShortcutEffect,
        hapticsEnabled=model.neovimShortcutHaptics,onHaptics=model::changeNeovimShortcutHaptics,hazeState=workspaceHaze,
        onBack=if(returnToPreferences) ({neovimSettings=false;returnToPreferences=false;preferencesOpen=true}) else null,
    )
    if(model.images.notice.isNotEmpty()) AlertDialog(onDismissRequest={model.images.notice=""},title={Text("File upload")},text={Text(model.images.notice)},confirmButton={TextButton(onClick={model.images.notice=""}) {Text("OK")}})
    FileDownloadDialogs(model.downloads) {action->
        withUploadNetwork(action) {model.downloads.notice="Allow local network access to download from this server."}
    }
    if(about) AboutSheet(
        hazeState=workspaceHaze,
        hosts=model.hostDiagnostics(),
        debugSummary=buildString {
            appendLine("Active session: ${sessionLabel.orEmpty().ifBlank {"none"}}")
            client.screenDimensions?.let {(c,r)->appendLine("Terminal grid: ${c}x${r}")}
            append("Font: ${model.terminalFontFamily.label}, Shader: ${model.terminalCursorShader.label}")
        },
        onBack=if(returnToPreferences) ({about=false;returnToPreferences=false;preferencesOpen=true}) else null,
    ) {about=false;returnToPreferences=false;preferencesPage=null}
    if(alerts) BackgroundAlertsDialog(
        model,hazeState=workspaceHaze,
        onBack=if(returnToPreferences) ({alerts=false;returnToPreferences=false;preferencesOpen=true}) else null,
    ) {alerts=false;returnToPreferences=false;preferencesPage=null}
    if(forwards) PortForwardSheet(model.forwardServers(),model.activeServerId,workspaceHaze,onClose={forwards=false},onStart={id->
        val saved=PortForwards.items.firstOrNull {it.id==id}
        val target=model.forwardServers().firstOrNull {it.profile.id==saved?.serverId && it.profile.endpoint==saved.endpoint}
        if(saved!=null && target!=null && target.session.isNotBlank()) PortForwards.update(saved.copy(session=target.session,server=target.profile.label))
        withUploadNetwork({PortForwards.requestStart(context,id)})
    }) {target,host,port,local->
        withUploadNetwork({PortForwards.start(context,target.profile,target.session,host,port,local)})
    }
    if(servers) ServersSheet(model,hazeState=workspaceHaze){servers=false}
    if(addServer) ServerEditor(null,onClose={addServer=false},onSave={label,url,icon->model.saveServer(null,label,url,icon)})
    if(tabOverview) TabOverviewSheet(
        activeServer=model.activeServer,
        servers=model.servers,
        sessionTargets=model.sessionTargets,
        currentSessionKey=currentSessionKey,
        sessionLabel=sessionLabel.orEmpty(),
        activeTitle=paneTitle,
        activeWorking=chosen in state.workingBlocks,
        activePrograms=blocks.map {state.programs[it.id] ?: ProgramIdentity.Loading},
        activePaneIndex=blocks.indexOfFirst {it.id==chosen}.coerceAtLeast(0),
        windows=windows,
        selectedWindow=window?.id.orEmpty(),
        programs=state.programs,
        titles=state.titles,
        directories=state.directories,
        workingBlocks=state.workingBlocks,
        tabAttention=activityBadges.tabs,
        tabPrograms=client::tabPrograms,
        selectedPane=client::tabPaneIndex,
        frameForBlock={blockId->if(blockId==liveBlock) client.terminal.value else client.paneFrames[blockId]},
        enabled=ready,
        canCreateTab=ready && state.selectedSession.isNotBlank(),
        onSelectTab={client.selectWindow(it)},
        onSelectSession={model.selectSessionTarget(it)},
        onSelectServer={model.connectServer(it)},
        onNewTab={client.createTab()},
        onNewSession={newSession=true},
        onCloseTab={closeTarget=closeTabTarget(it)},
        onOpenList={picker="tabs"},
        onOpenServers={servers=true},
        onDismiss={tabOverview=false},
    )
    // One drawer for sessions, tabs and panes; each entry point opens it on its own page.
    if(picker=="sessions" || picker=="tabs" || picker=="panes") TabPaneSwitcher(windows,window?.id.orEmpty(),chosen,
        state.programs,state.titles,state.directories,client::tabPaneIndex,ready,
        canCreateTab=ready && state.selectedSession.isNotBlank(),canCreatePane=ready && state.selectedSession.isNotBlank(),
        onTab={picker="";client.selectWindow(it)},onPane={picker="";openPane(it)},
        onNewTab={picker="";client.createTab()},onNewPane={anchor,split->
            picker="";client.createPane(split,anchor,keepTiled=allowFloatingOverlay && tiles!=null && floating.any {it.id==anchor})
        },
        onCloseTab={picker="";closeTarget=closeTabTarget(it)},onClosePane={picker="";closeTarget=closePaneTarget(it)},
        onClose={picker=""},initialPage=if(picker=="panes") 1 else 0,onMoveTab=client::moveTab,onMovePane=client::movePane,reorderKey=currentSessionKey,
        onRenameTab={tab,label->client.editTerminal(displayedSession,tab,tab,"rename_tab",label=label)},
        onRenamePane={tab,id,label->client.editTerminal(displayedSession,tab,id,"rename_pane",label=label)},
        onFloatPane={tab,id->client.editTerminal(displayedSession,tab,id,"float_pane")},
        onDockPane={tab,id,anchor,split->client.editTerminal(displayedSession,tab,id,"dock_pane",anchor=anchor,split=split)},error=state.error,hazeState=workspaceHaze,
        sessions=SwitcherSessions(model.sessionTargets.size,
            model.sessionTargets.firstOrNull {it.key==currentSessionKey}?.let {"${it.session.label} · ${it.server.label}"}.orEmpty(),
            onShown=model::refreshSessionDetails) {
            SessionsPage(model.sessionTargets,currentSessionKey,model.lastSessionKey,ready,model.closingSessionKey.ifBlank {model.renamingSessionKey},model.sessionActionError,model::closeSession,model::renameSession,
                onSelect={picker="";model.selectSessionTarget(it)},onNew={picker="";newSession=true},
                allPanes={back->
                    DisposableEffect(model) {
                        model.showPaneCatalog(true)
                        onDispose {model.showPaneCatalog(false)}
                    }
                    AllPanesPage(model.paneCatalogSources,model.activeServerId,displayedSession,chosen,back,model::refreshPaneCatalog) {target->
                        model.openCatalogPane(target).also {opened->if(opened) picker=""}
                    }
                })
        },openSessions=picker=="sessions",workingBlocks=state.workingBlocks,paneLastActiveMs=paneLastActiveMs.toMap())
    dockFloatingPane?.let {id->
        if(window!=null && window.layout.any {it.id==id && it.floating && !it.minimized}) {
            DockPaneSheet(window,state.programs,state.titles,ready,workspaceHaze,
                onDock={anchor,split->client.editTerminal(displayedSession,window.id,id,"dock_pane",anchor=anchor,split=split)},
                onClose={dockFloatingPane=null})
        }
    }
    LaunchedEffect(window?.layout,dockFloatingPane) {
        if(window?.layout?.any {it.id==dockFloatingPane && it.floating && !it.minimized}!=true) dockFloatingPane=null
    }
    closeTarget?.let {target->
        AlertDialog(onDismissRequest={closeTarget=null},title={Text(if(target.tab) "Close tab?" else "Close pane?")},
            text={Text(if(state.supportsUndoClose) "Close “${target.label}”? Rex can keep the running programs available briefly for Undo."
                else if(target.tab) "Close “${target.label}”? This ends every program in its ${target.blocks.size} pane${if(target.blocks.size==1) "" else "s"}."
                else "Close “${target.label}”? This ends the program running in this pane.")},
            confirmButton={TextButton(enabled=ready,onClick={closeTarget=null
                menu=false
                if(target.tab) client.closeTab(target.session,target.id,target.blocks) else client.closePane(target.session,target.id)
            }) {Text("Close",color=MaterialTheme.colorScheme.error)}},
            dismissButton={TextButton(onClick={closeTarget=null}) {Text("Cancel")}})
    }
    if(appearance) AppearanceSheet(model.appearance,model.themes,model.theme(false),model.theme(true),model::changeAppearance,model::chooseTheme,hazeState=workspaceHaze) {appearance=false}
    if(fontPicker) FontSizeDialog(
        model.fontSizes,tabWidth.first,model::changeFontSize,hazeState=workspaceHaze,
        onBack=if(returnToPreferences) ({fontPicker=false;returnToPreferences=false;preferencesOpen=true}) else null,
    ) {fontPicker=false;returnToPreferences=false;preferencesPage=null}
    if(newSession) NewSessionDialog(model.activeServer.label,ready,{name->client.createSession(name).also {if(it) homeOpen=false}}) {newSession=false}
    if(customCommandsOpen) CustomCommandsSheet(customCommands,{updated->
        customCommands=updated
        CommandPaletteStore.saveCustom(context,updated)
    },hazeState=workspaceHaze) {customCommandsOpen=false}
    paletteRename?.let {target->
        TerminalRenameDialog(target,ready,onSave={label->
            if(target.tab) client.editTerminal(displayedSession,target.window,target.window,"rename_tab",label=label)
            else client.editTerminal(displayedSession,target.window,target.id,"rename_pane",label=label)
        },onClose={paletteRename=null})
    }

}

@Composable private fun WorkspaceBottomBar(
    model: RexModel,client: RexConnection,state: AppState,windows: List<WindowItem>,activeWindowId: String,session: String,
    sideTabs: Boolean,extendUnderNav: Boolean,changingSession: Boolean,animateWorking: Boolean,tabAttention: Map<String,Int>,bellWindows: Set<String>,
    manualUnreadWindows: Set<String>,onToggleUnread: (WindowItem)->Unit,
    controlled: Boolean,ready: Boolean,keyboardVisible: Boolean,keyTarget: String,toolbarHeight: IntArray,
    composerOpen: Boolean,onToggleComposer: ()->Unit,onCommandPalette: ()->Unit,
    onCloseTab: (WindowItem)->Unit,onPaste: ()->Boolean,onKeyboard: ()->Unit,actions: @Composable ()->Unit,
) {
    val navigation=WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
    val toolbarCoversNavigation=!model.toolbarWithKeyboardOnly && !extendUnderNav
    val enterAction = ToolbarEnterAction.resolve(
        model.separateSendAndNewline && !client.controlModifier && !client.altModifier && !client.cmdModifier && !client.shiftModifier,
        model.enterSubmits,
        state.programs[state.selectedBlock].takeUnless { state.selectedBlock in state.cachedPrograms },
    )
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
        .then(if(extendUnderNav || toolbarCoversNavigation) Modifier else Modifier.windowInsetsPadding(navigation))) {
        if(!sideTabs && !model.floatingTabBar) {
            TerminalTabs(windows,activeWindowId,state.connected && !state.creating && !changingSession,client::selectWindow,
                panePrograms=client::tabPrograms,selectedPane=client::tabPaneIndex,
                paneTitle={window,pane->state.titles[window.blocks.getOrNull(pane)?.id].orEmpty()},
                paneWorking={window->window.blocks.any {it.id in state.workingBlocks}},
                onClose=onCloseTab,onMove=client::moveTab,reorderKey=session,animateWorking=animateWorking,
                tabAttention={window->tabAttention[window.id] ?: 0},bellWindows=bellWindows,
                manualUnreadWindows=manualUnreadWindows,onToggleUnread=onToggleUnread,
                paneProgress={window->
                    state.terminalProgress[window.blocks.getOrNull(client.tabPaneIndex(window))?.id]
                        ?: window.blocks.firstNotNullOfOrNull {state.terminalProgress[it.id]}
                },contentReady=client.hasScreen && !state.creating && !changingSession && windows.isNotEmpty() && windows.all {window->
                    val block=window.blocks.getOrNull(client.tabPaneIndex(window))
                    block!=null && state.programs[block.id]?.pending==false
                },onNewTab=client::createTab,actions=actions)
        }
        Box(Modifier.fillMaxWidth().then(if(model.toolbarWithKeyboardOnly)
            Modifier.keyboardRevealed(WindowInsets.ime,WindowInsets.navigationBars) {toolbarHeight[0]=it} else Modifier)) {
            KeyboardToolbarTheme(model.toolbarSystemColors,coverNavigation=toolbarCoversNavigation) {
                KeyboardBar(controlled,ready,client.controlModifier,client.altModifier,client.shiftModifier,keyboardVisible,
                    client::toggleControl,client::toggleAlt,client::toggleShift,client::pressShift,client::releaseShift,
                    {client.keyForTarget(it,keyTarget)},readable=state.connected,onControlShortcut={client.controlShortcut(it,keyTarget)},
                    inputKey=keyTarget,shortcutGesture=model.shortcutGesture,arrowJoystickEnabled=model.arrowJoystickEnabled,onPaste={onPaste()},
                    onPrompt=if(client.hasSemanticPrompts && !changingSession) client::scrollPrompt else null,
                    toolbarKeys=model.toolbarKeys,controlItems=model.controlItems,showTopDivider=sideTabs,
                    enterAction=enterAction,onEnter={client.toolbarEnter(it,keyTarget)},
                    cmd=client.cmdModifier,onCmd=client::toggleCmd,
                    onPinnedCommand={pinned->
                        client.paste(pinned.command)
                        if(pinned.sendEnter) client.type("\r")
                    },
                    onPinnedCombo={combo->
                        val encoded=combo.encodeTerminalInput()
                        if(encoded.isNotEmpty()) client.type(encoded)
                    },
                    onCommandPalette=onCommandPalette,
                    composerOpen=composerOpen,
                    onToggleComposer=onToggleComposer,
                    onKeyboard=onKeyboard.takeUnless {sideTabs})
            }
        }
    }
}

@Composable private fun AppGestureBarContrast(useDarkHandle: Boolean) {
    val window=LocalActivity.current?.window ?: return
    LaunchedEffect(window,useDarkHandle) {
        WindowCompat.getInsetsController(window,window.decorView).isAppearanceLightNavigationBars=useDarkHandle
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun KeyboardToolbarTheme(
    enabled: Boolean,
    coverNavigation: Boolean=false,
    ime: WindowInsets=WindowInsets.ime,
    source: WindowInsets=WindowInsets.imeAnimationSource,
    target: WindowInsets=WindowInsets.imeAnimationTarget,
    navigation: WindowInsets=WindowInsets.navigationBars,
    content: @Composable ()->Unit,
) {
    val navigationPadding=if(coverNavigation) Modifier.windowInsetsPadding(navigation.only(WindowInsetsSides.Bottom)) else Modifier
    val appDark=LocalTerminalPalette.current.dark
    if(!enabled || Build.VERSION.SDK_INT<Build.VERSION_CODES.S) {
        if(coverNavigation) AppGestureBarContrast(!appDark)
        Box(navigationPadding) {content()}
        return
    }
    val context=LocalContext.current
    val configuration=LocalConfiguration.current
    val dark=isSystemInDarkTheme()
    val systemColors=remember(context,configuration,dark) {
        if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    val appColors=MaterialTheme.colorScheme
    val density=LocalDensity.current
    // Keep the fade in step with the keyboard's movement.
    val blend by remember(ime,source,target,navigation,density) {
        derivedStateOf {
            val nav=navigation.getBottom(density)
            val current=(ime.getBottom(density)-nav).coerceAtLeast(0)
            val before=(source.getBottom(density)-nav).coerceAtLeast(0)
            val after=(target.getBottom(density)-nav).coerceAtLeast(0)
            when {
                current==0 -> 0f
                before>0 && after>0 -> 1f
                else -> (current.toFloat()/maxOf(1,before,after)).coerceAtMost(1f)
            }
        }
    }
    val toolbarColors=when(blend) {
        0f -> appColors
        1f -> systemColors
        else -> appColors.copy(
            surface=lerp(appColors.surface,systemColors.surface,blend),
            surfaceVariant=lerp(appColors.surfaceVariant,systemColors.surfaceVariant,blend),
            surfaceContainer=lerp(appColors.surfaceContainer,systemColors.surfaceContainer,blend),
            onSurface=lerp(appColors.onSurface,systemColors.onSurface,blend),
            onSurfaceVariant=lerp(appColors.onSurfaceVariant,systemColors.onSurfaceVariant,blend),
            primary=lerp(appColors.primary,systemColors.primary,blend),
            onPrimary=lerp(appColors.onPrimary,systemColors.onPrimary,blend),
            outline=lerp(appColors.outline,systemColors.outline,blend),
        )
    }
    val background=lerp(appColors.surface,systemColors.surfaceContainer,blend)
    if(coverNavigation) AppGestureBarContrast(if(blend==0f) !appDark else background.luminance()>.18f)
    MaterialTheme(colorScheme=toolbarColors,typography=RexTypography) {
        Box(Modifier.background(background).then(navigationPadding)) {content()}
    }
}

private fun getClipboard(context: Context)=context.getSystemService(Context.CLIPBOARD_SERVICE)

/** Sessions grouped by server, with search, New session, rename and close. A page of [TabPaneSwitcher]. */
@Composable internal fun SessionsPage(targets: List<SessionTarget>,current: String,last: String,canCreate: Boolean,closing: String,error: String,onCloseSession: (SessionTarget)->Unit,onRenameSession: (SessionTarget,String)->Boolean,onSelect: (String)->Unit,onNew: ()->Unit,
    allPanes: (@Composable (onBack: ()->Unit)->Unit)?=null) {
    var search by rememberSaveable {mutableStateOf("")}
    var showAllPanes by rememberSaveable {mutableStateOf(false)}
    if(showAllPanes && allPanes!=null) {
        BackHandler {showAllPanes=false}
        allPanes {showAllPanes=false}
        return
    }
    var closeTarget by remember {mutableStateOf<SessionTarget?>(null)}
    var renameTarget by remember {mutableStateOf<SessionTarget?>(null)}
    var revealedRow by remember(search) {mutableStateOf<String?>(null)}
    val groups=remember(targets,current,search) {SessionCatalog.groups(targets,current,search)}
    val scheme=MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp).padding(top=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            SwitcherSearchField(search,{search=it},"Find session…",Modifier.weight(1f))
            SwitcherAddButton("New session",canCreate,onNew)
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f),contentPadding=PaddingValues(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            if(groups.isEmpty()) item {Text(if(targets.isEmpty()) "No sessions yet" else "No matching sessions",Modifier.padding(vertical=16.dp),style=SettingsType.paneTitle,color=scheme.onSurfaceVariant)}
            groups.forEach {group->
                item(key="server:${group.server.id}") {
                    Row(Modifier.fillMaxWidth().padding(top=6.dp),verticalAlignment=Alignment.CenterVertically) {
                        ServerGlyph(group.server.icon,Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(group.server.label,Modifier.weight(1f),style=SettingsType.section,color=scheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(group.sessions.size.toString(),style=SettingsType.paneDetail,color=scheme.onSurfaceVariant)
                    }
                }
                items(group.sessions,key={it.key}) {target->
                    SessionRow(target,current==target.key,last==target.key,closing==target.key,
                        onSelect={onSelect(target.key)},onClose={closeTarget=target},onRename={renameTarget=target},
                        revealed=revealedRow==target.key,onReveal={open->
                            if(open) revealedRow=target.key else if(revealedRow==target.key) revealedRow=null
                        })
                }
            }
        }
        if(error.isNotBlank()) Text(error,Modifier.padding(horizontal=16.dp,vertical=4.dp),color=scheme.error,style=SettingsType.paneDetail)
    }
    renameTarget?.let {target->
        SessionRenameDialog(target,closing.isBlank(),onSave={label->if(onRenameSession(target,label)) renameTarget=null},onDismiss={renameTarget=null})
    }
    closeTarget?.let {target->
        AlertDialog(onDismissRequest={closeTarget=null},title={Text("Close session?")},
            text={Text("Close “${target.session.label}” on ${target.server.label}? All its tabs and panes will close, ending the programs running in them.")},
            confirmButton={TextButton(onClick={closeTarget=null;onCloseSession(target)},enabled=closing.isBlank()) {
                Text("Close session",color=MaterialTheme.colorScheme.error)
            }},dismissButton={TextButton(onClick={closeTarget=null}){Text("Cancel")}})
    }

}

@Composable private fun LiveTerminal(client: RexConnection,blocks: List<BlockItem>,chosen: String,liveBlock: String,
    programs: Map<String,ProgramIdentity>,controlled: Boolean,fontSize: Float,
    onInput: (String)->Unit,onScroll: (Int)->Unit,onWheel: (Int,Int,Int,Int,Int)->Unit,onActivate: (Boolean)->Unit,onBottom: ()->Unit,onDimensions: (Int,Int)->Unit,
    onSelect: (String)->Unit,onPanes: ()->Unit,onView: (TerminalView)->Unit,modifier: Modifier=Modifier,
    floatingDock: Boolean=false,paneLayout: List<PanePlacement> = emptyList(),titles: Map<String,String> = emptyMap(),directories: Map<String,String> = emptyMap(),hazeState: HazeState?=null,captureBackdrop: Boolean=false,onImage: (android.net.Uri,()->Unit)->Boolean={_,release->release();false},onPaste: ()->Boolean={false},imeEnterSubmits: Boolean=false,keyboardChrome: ()->Int={0},squareCorners: Boolean=false,extendsUnderNavigation: Boolean=false,
    navigationClearance: Dp=0.dp,bottomOverlayInset: Dp=0.dp,headerHeightSaved: ()->Int={0},headerOverlap: ()->Int={0},floatingMotion: FloatingPaneMotion?=null,swipeBackdrop: PaneSwipeBackdrop?=null,showPaneIndicator: Boolean=true) {
    val layout by client.displayLayout.collectAsState()
    val screen=client.screenForLayout(layout)
    TerminalCarousel(blocks,chosen,liveBlock,screen,{client.paneFrames[it]},programs,controlled,fontSize,
        onInput,onScroll,onWheel,onActivate,onBottom,onDimensions,onSelect,onPanes,onView,modifier,client::bindTerminalView,onMouseClick=client::click,mouseTarget=client::keyTarget,onImage=onImage,onPaste=onPaste,imageTarget=client::imageInputTarget,bottomControlsInset=if(floatingDock) 56.dp else 0.dp,paneLayout=paneLayout,titles=titles,directories=directories,hazeState=hazeState,captureBackdrop=captureBackdrop,imeEnterSubmits=imeEnterSubmits,keyboardChrome=keyboardChrome,squareCorners=squareCorners,extendsUnderNavigation=extendsUnderNavigation,
        navigationClearance=navigationClearance,bottomOverlayInset=bottomOverlayInset,headerHeightSaved=headerHeightSaved,headerOverlap=headerOverlap,floatingMotion=floatingMotion,swipeBackdrop=swipeBackdrop,showPaneIndicator=showPaneIndicator)
}

@Composable private fun BackgroundAlertsDialog(model: RexModel,hazeState: HazeState?=null,onBack: (()->Unit)?=null,onClose: ()->Unit) {
    val context=LocalContext.current
    var denied by remember {mutableStateOf(false)}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {granted->
        if(granted) {model.setBackgroundAlerts(true);denied=false} else denied=true
    }
    SettingsDrawer("Background alerts","Close background alerts",onClose,hazeState,onBack=onBack,backDescription="Back to settings") {
        Column(Modifier.fillMaxWidth().heightIn(max=600.dp).verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(top=8.dp,bottom=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("Get notified when a task finishes, needs input, approval, sign-in, or fails while Rexling is in the background or your phone is locked.",style=SettingsType.body)
            Text("A quiet monitoring notification stays visible. Stop it there, or turn this off. Closing Rexling stops monitoring.",style=SettingsType.body)
            Text("Your phone may delay alerts while sleeping.",style=SettingsType.detail,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("Notify about task updates",Modifier.weight(1f),style=SettingsType.row)
                Switch(checked=model.backgroundAlerts,onCheckedChange={enabled->
                    if(!enabled) model.setBackgroundAlerts(false)
                    else if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else if(BackgroundAlerts.allowed(context)) {model.setBackgroundAlerts(true);denied=false} else denied=true
                },enabled=model.servers.any {model.serverStatuses[it.id]?.maintained==true})
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end=12.dp)) {
                    Text("Terminal notifications (OSC 9 / 777)",style=SettingsType.row)
                    Text("Show alerts sent by terminal apps in-app and while background monitoring is on.",style=SettingsType.detail,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked=model.terminalNotifications,onCheckedChange=model::setTerminalNotifications)
            }
            if(model.servers.none {model.serverStatuses[it.id]?.maintained==true}) Text("Connect a server to enable alerts.",style=SettingsType.detail)
            if(denied || (model.backgroundAlerts && !BackgroundAlerts.allowed(context))) {
                Text("Allow notifications in Android settings to receive alerts.",style=SettingsType.detail)
                TextButton(onClick={context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))}) {Text("Notification settings")}
            }
        }
            TextButton(onClick=onClose,modifier=Modifier.align(Alignment.End)) {Text("Done")}
    }
}

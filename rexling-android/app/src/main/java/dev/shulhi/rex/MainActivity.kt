package dev.shulhi.rex

import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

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
import androidx.compose.ui.unit.Density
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
                WithAppZoom(model.appZoomLevels) {
                    RexTheme(dark,model.theme(dark),model.tintWithTheme) {RexApp(model)}
                }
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

internal const val DefaultAppZoom=100
internal const val AppZoomStep=5
internal val AppZoomRange=80..120
internal val LocalUnzoomedDensity=staticCompositionLocalOf<Density?> {null}

@Composable internal fun WithAppZoom(levels: Map<TabWidthClass,Int>,content: @Composable ()->Unit) {
    val percent=levels[currentTabWidth().first] ?: DefaultAppZoom
    val systemDensity=LocalDensity.current
    val zoomDensity=remember(systemDensity,percent) {
        if(percent==DefaultAppZoom) systemDensity
        else Density(systemDensity.density*(percent.toFloat()/DefaultAppZoom),systemDensity.fontScale)
    }
    // Native terminal text keeps its Android font metrics. Only the Compose UI uses this density.
    CompositionLocalProvider(LocalUnzoomedDensity provides systemDensity,LocalDensity provides zoomDensity,content=content)
}

@Composable internal fun RexTheme(dark: Boolean,theme: AppTheme,tintWithTheme: Boolean=false,content: @Composable ()->Unit) {
    CompositionLocalProvider(LocalTerminalPalette provides theme.terminal) {
        MaterialTheme(colorScheme=rexColorScheme(dark,theme.ui,theme.terminal,tintWithTheme),typography=RexTypography,content=content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RexApp(model: RexModel) {
    val client=model.activeClient
    val context=LocalContext.current
    var pendingPermission by remember {mutableStateOf<Pair<()->Unit,()->Unit>?>(null)}
    val localNetwork=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {granted->
        val pending=pendingPermission
        pendingPermission=null
        LocalNetworkPermission.refresh(context)
        if(granted) {
            model.localNetworkPermissionGranted()
            pending?.first?.invoke()
        } else pending?.second?.invoke()
    }
    DisposableEffect(Unit) {onDispose {pendingPermission?.second?.invoke();pendingPermission=null}}
    val requestLocalNetwork: LocalNetworkRequest = {onGranted,onDenied->
        if(LocalNetworkPermission.available(context)) {
            LocalNetworkPermission.refresh(context)
            model.localNetworkPermissionGranted()
            onGranted()
        }
        else if(pendingPermission!=null) onDenied()
        else {
            pendingPermission=onGranted to onDenied
            localNetwork.launch(LocalNetworkPermission.NAME)
        }
    }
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
                key(model.activeServerId) {RexWorkspace(model,client,requestLocalNetwork)}
            }
        }
        ForwardLinkUi(Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(end=12.dp,bottom=116.dp),hazeState=noticeHaze)
    }
    if(model.notificationNotice.isNotBlank()) AlertDialog(onDismissRequest={model.notificationNotice=""},title={Text("Notification")},text={Text(model.notificationNotice)},confirmButton={TextButton(onClick={model.notificationNotice=""}) {Text("OK")}})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RexWorkspace(model: RexModel,client: RexConnection,requestLocalNetwork: LocalNetworkRequest) {
    val state by client.chromeState.collectAsState()
    val connectionRequested=model.activeConnectionRequested
    val connectionPhase=when {
        connectionRequested && model.needsLocalNetwork(model.activeServerId) -> "local_network_permission"
        connectionRequested && state.phase in listOf("disconnected","paused") -> if(client.hasScreen) "reconnecting" else "connecting"
        else -> state.phase
    }
    fun retryActiveConnection() {
        if(connectionPhase=="local_network_permission") requestLocalNetwork({},{})
        else model.retryServer(model.activeServerId)
    }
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
    var connectionError by remember {mutableStateOf<String?>(null)}
    val sheets=rememberWorkspaceSheetState()
    var terminalView by remember {mutableStateOf<TerminalView?>(null)}
    val context=LocalContext.current
    var recentCommands by remember {mutableStateOf(CommandPaletteStore.loadRecent(context))}
    var customCommands by remember {mutableStateOf(CommandPaletteStore.loadCustom(context))}
    fun withUploadNetwork(action: ()->Unit,onDenied: ()->Unit={}) {
        if(!LocalNetworkPermission.available(context)) {
            requestLocalNetwork(action) {onDenied();model.images.notice="Allow local network access to connect to Rex."}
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
    val photoPicker=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH_PHOTOS)) {uris->
        val target=model.pendingImageTarget;model.pendingImageTarget=null
        if(uris.isNotEmpty()) withUploadNetwork({model.attachImages(uris,target)})
    }
    fun chooseImage() {
        val target=model.imageTarget()
        if(target==null) {model.images.notice="Take control of a pane before attaching a file.";return}
        model.pendingImageTarget=target
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    // Rex accepts any file type, so the document picker allows everything.
    val filePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {uris->
        val target=model.pendingImageTarget;model.pendingImageTarget=null
        if(uris.isNotEmpty()) withUploadNetwork({model.attachImages(uris,target)})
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
    LaunchedEffect(displayedSession,window?.id) {sheets.dockFloatingPane=null}
    var recentDirectories by remember {mutableStateOf(DirectoryJumpStore.loadRecent(context))}
    var mutedTabKeys by remember {mutableStateOf(MutedTabsStore.load(context))}
    val mutedWindows=remember(mutedTabKeys,model.activeServerId,displayedSession) {
        MutedTabsStore.mutedWindowIds(mutedTabKeys,model.activeServerId,displayedSession)
    }
    var seenTerminalNotificationSerial by remember(model.activeServerId,state.connectionEpoch) {
        mutableStateOf(state.terminalNotifications.maxOfOrNull {it.serial} ?: 0L)
    }
    var activeTerminalNotification by remember(model.activeServerId,state.connectionEpoch) {
        mutableStateOf<TerminalDesktopNotification?>(null)
    }
    LaunchedEffect(state.terminalNotifications,model.terminalNotifications,mutedWindows,windows,displayedSession) {
        val newest=state.terminalNotifications.filter {it.serial>seenTerminalNotificationSerial}.maxByOrNull {it.serial} ?: return@LaunchedEffect
        seenTerminalNotificationSerial=newest.serial
        val notifWindow=if(newest.session==displayedSession) windows.firstOrNull {w->w.blocks.any {it.id==newest.block}}?.id else null
        if(model.terminalNotifications && (notifWindow==null || notifWindow !in mutedWindows)) {
            activeTerminalNotification=newest
        }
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
    fun toggleMuteTab(tab: WindowItem) {
        val updated=MutedTabsStore.toggle(mutedTabKeys,model.activeServerId,displayedSession,tab.id)
        mutedTabKeys=updated
        MutedTabsStore.save(context,updated)
        if(MutedTabsStore.isMuted(updated,model.activeServerId,displayedSession,tab.id)) {
            bellWindows=bellWindows-tab.id
            manualUnreadWindows=manualUnreadWindows-tab.id
        }
    }
    LaunchedEffect(model.activeServerId,displayedSession) {sheets.composerOpen=false}
    var composerDraft by remember(model.activeServerId,displayedSession,chosen) {mutableStateOf("")}
    val bellHaptic=androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(window?.id) {
        val currentWin=window?.id
        if(currentWin!=null && currentWin in bellWindows) bellWindows=bellWindows-currentWin
        if(currentWin!=null && currentWin in manualUnreadWindows) manualUnreadWindows=manualUnreadWindows-currentWin
    }
    LaunchedEffect(state.terminalBell,model.terminalBellMode,model.terminalBellSound,mutedWindows) {
        val bell=state.terminalBell ?: return@LaunchedEffect
        if(bell.serial<=seenBellSerial) return@LaunchedEffect
        seenBellSerial=bell.serial
        if(bell.session==displayedSession) {
            val targetWin=windows.firstOrNull {w->w.blocks.any {it.id==bell.block}}?.id ?: window?.id
            if(targetWin!=null && targetWin in mutedWindows) return@LaunchedEffect
            val visibleInCurrent=bell.block==chosen || tiles?.any {it.id==bell.block}==true || floatingOverlay.any {it.id==bell.block}
            if(visibleInCurrent && bell.block.isNotBlank()) {
                paneBellSerials=paneBellSerials+(bell.block to bell.serial)
            } else {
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
    val linkServer=model.activeServer
    var routeChoice by remember(currentSessionKey,chosen,linkServer.endpoint) {mutableStateOf<ForwardLink?>(null)}
    val paneObscured=routeChoice!=null || sheets.isPaneObscured(model.activityVisible)
    val paneLastActiveMs=remember {mutableStateMapOf<String,Long>()}
    LaunchedEffect(chosen,state.workingBlocks,state.titles,windows) {
        val now=System.currentTimeMillis()
        if(chosen.isNotBlank()) paneLastActiveMs[chosen]=now
        state.workingBlocks.forEach {id->paneLastActiveMs[id]=now}
        windows.forEach {w->w.blocks.forEach {b->if(b.id !in paneLastActiveMs) paneLastActiveMs[b.id]=now}}
    }
    val panesWithKeyboard=remember {mutableStateMapOf<String,Boolean>()}
    val terminalVisibleNow=!paneObscured && !sheets.tabOverview && !sheets.composerOpen && !sheets.terminalSearchOpen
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
    val activityBadges=remember(model.activitySources,activityServer,displayedSession,windows,visibleActivityBlocks,mutedWindows) {
        ActivityBadgePolicy.route(model.activitySources,activityServer,displayedSession,windows,visibleActivityBlocks,mutedWindows)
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
    BackHandler(enabled=ready && activeFloating?.layerId?.isNotBlank()==true && sheets.canMinimizeFloatingBack(model.activityVisible)) {activeFloating?.let {minimizeFloating(it.id)}}
    val liveBlock=state.selectedBlock.ifBlank {if(state.phase=="preview") "preview" else ""}
    fun forwardLink(link: ForwardLink) {
        if(!ready || chosen!=liveBlock || displayedSession.isBlank()) {
            PortForwards.linkNotice=ForwardLinkNotice("offline","Port forwarding",
                error="Wait for this pane to connect before forwarding its link.")
            return
        }
        withUploadNetwork({
            if(model.servers.any {it.id==linkServer.id && it.endpoint==linkServer.endpoint})
                PortForwards.openLink(context,linkServer,displayedSession,link)
        })
    }
    fun openLinkRoute(link: ForwardLink,route: LinkRoute) {
        when(route) {
            LinkRoute.BROWSER->PortForwards.openBrowser(context,link.original)
            LinkRoute.FORWARD->forwardLink(link)
            LinkRoute.SERVER_LOCAL->forwardLink(link.serverLocal())
            LinkRoute.ASK->routeChoice=link
        }
    }
    routeChoice?.let {link->
        ForwardRouteDrawer(link,linkServer,remembered=PortForwards.rememberedRoute(linkServer,link)!=null,
            onDismiss={routeChoice=null},onRoute={route,remember->
                routeChoice=null
                PortForwards.rememberRoute(linkServer,link,route.takeIf {remember})
                openLinkRoute(link,route)
            })
    }
    fun closePaneTarget(block: BlockItem)=TerminalCloseTarget(state.selectedSession,block.id,
        (state.programs[block.id] ?: ProgramIdentity.Loading).paneTitle(block.label,state.titles[block.id].orEmpty()),false,listOf(block.id))
    fun closeTabTarget(tab: WindowItem): TerminalCloseTarget {
        val pane=client.tabPaneIndex(tab);val block=tab.blocks.getOrNull(pane)
        val program=state.programs[block?.id] ?: ProgramIdentity.Loading
        return TerminalCloseTarget(state.selectedSession,tab.id,program.tabTitle(tab.label,block?.label.orEmpty(),1,state.titles[block?.id].orEmpty()),true,tab.blocks.map {it.id})
    }
    LaunchedEffect(state.selectedSession) {sheets.closeTarget=null}
    LaunchedEffect(displayedSession,chosen) {
        if(sheets.terminalSearchOpen) {sheets.terminalSearchOpen=false;client.clearSearch()}
    }
    LaunchedEffect(terminalView,state.search,chosen) {
        terminalView?.searchState=state.search?.takeIf {it.block==chosen}
    }
    BackHandler(sheets.terminalSearchOpen) {
        sheets.terminalSearchOpen=false
        client.clearSearch()
    }
    BackHandler(sheets.canHandleHomeBack(model.activityVisible,state.activePrompt!=null)) {
        terminalView?.hideKeyboard()
        sheets.homeOpen=true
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
    LaunchedEffect(controlled,client.keyboardRequest,terminalView,displayedBlock,sheets.menu,sheets.terminalSearchOpen,sheets.tabOverview,sheets.homeOpen,windowFocused) {
        val view=terminalView
        if(windowFocused && !sheets.homeOpen && !sheets.menu && !sheets.terminalSearchOpen && !sheets.tabOverview && controlled && view!=null && client.keyboardRequest.isNotEmpty() && client.keyboardRequest==displayedBlock) {
            view.keyboard()
            client.keyboardShown()
        }
    }
    LaunchedEffect(sheets.tabOverview,windows,state.connected,displayedSession) {
        if(!sheets.tabOverview || !state.connected) return@LaunchedEffect
        val targets=windows.mapNotNull {tab->tab.blocks.getOrNull(client.tabPaneIndex(tab))?.id ?: tab.blocks.firstOrNull()?.id}
            .filter {it.isNotBlank() && it!=liveBlock}
            .distinct()
        if(targets.isNotEmpty()) client.prefetchPanes(targets,overview=true)
    }
    val chosenBlock=blocks.firstOrNull {it.id==chosen}
    val paneTitle=if(model.servers.isEmpty()) stringResource(R.string.app_name) else
        (state.programs[chosen] ?: ProgramIdentity.Loading).paneTitle(chosenBlock?.label.orEmpty(),state.titles[chosen].orEmpty(),model.preferGeneratedTitles)
    val workspaceBackdrop=rememberBackdropCapture(sheets.needsWorkspaceBackdrop(state.activePrompt!=null,model.activityVisible))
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
        "pane.close" -> {if(ready && chosenBlock!=null) sheets.closeTarget=closePaneTarget(chosenBlock); true}
        "tab.new" -> {if(ready && displayedSession.isNotBlank()) client.createTab(); true}
        "tab.close" -> {if(ready && window!=null) sheets.closeTarget=closeTabTarget(window); true}
        "palette.open" -> {sheets.openCommandPalette(focusSearch=true); true}
        "search.open" -> {if(client.hasScreen) sheets.terminalSearchOpen=true; true}
        "tabs.overview" -> {if(windows.isNotEmpty()) sheets.tabOverview=true; true}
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
            if(sheets.menu) sheets.closeCommandPalette() else sheets.openCommandPalette(focusSearch=true)
            true
        } else if(event.type==KeyEventType.KeyDown && (event.key==Key.P || event.key==Key.K) && !event.isShiftPressed && (event.isCtrlPressed || event.isMetaPressed)) {
            if(sheets.quickSwitcherOpen) sheets.quickSwitcherOpen=false else sheets.openQuickSwitcher()
            true
        } else if(event.type==KeyEventType.KeyDown && event.key==Key.F && ((event.isCtrlPressed && event.isShiftPressed) || event.isMetaPressed) && client.hasScreen) {
            if(sheets.terminalSearchOpen) {sheets.terminalSearchOpen=false;client.clearSearch()} else sheets.terminalSearchOpen=true
            true
        } else if(event.type==KeyEventType.KeyDown && event.key==Key.O && event.isShiftPressed && (event.isCtrlPressed || event.isMetaPressed) && windows.isNotEmpty()) {
            sheets.tabOverview=!sheets.tabOverview
            true
        } else if(event.type==KeyEventType.KeyDown && state.connected && state.activePrompt==null && !sheets.menu && !sheets.quickSwitcherOpen && !sheets.terminalSearchOpen && !sheets.tabOverview && state.rexBindings.isNotEmpty()) {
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
            val headerPrograms=remember(blocks,state.programs) {blocks.map {state.programs[it.id] ?: ProgramIdentity.Loading}}
            val headerServerIcons=remember(model.sessionTargets,currentSessionKey,model.activeServer.icon) {
                model.sessionTargets.associate {it.key to it.server.icon}+(currentSessionKey to model.activeServer.icon)
            }
            SessionHeader(sessionStrip,currentSessionKey,state.connected,model.sessionTargets.isNotEmpty(),
                headerPrograms,blocks.indexOfFirst {it.id==chosen}.coerceAtLeast(0),{sheets.picker="sessions"},model::selectSessionTarget,model::jumpLastSession,
                onBack={terminalView?.hideKeyboard();sheets.homeOpen=true},
                onPanes={sheets.picker="panes"},
                onTabOverview={if(windows.isNotEmpty()) sheets.tabOverview=true else sheets.homeOpen=true},
                serverIcons=headerServerIcons,
                working=chosen in state.workingBlocks,title=paneTitle,directory=state.directories[chosen].orEmpty(),collapseForIme=keyboardInsets.takeIf {keyboardHeader},
                alwaysCompact=compactHeaderMode==CompactHeaderMode.ALWAYS,
                onHeaderHeightSaved={headerHeightSaved[0]=it},headerHaze=headerHaze.takeIf {captureHeaderBackdrop},onHeaderOverlap={headerOverlap[0]=it},
                iconSlotWidth=headerIconSlot,topCutout=topCutout,modifier=Modifier.zIndex(1f),menu={
                    WorkspaceQuickMenuButton(
                        ready=ready,displayedSession=displayedSession,chosen=chosen,currentBlock=chosenBlock,
                        window=window,windowsNotEmpty=windows.isNotEmpty(),hasScreen=client.hasScreen,
                        connectedCount=model.connectedCount,floatingTabBar=model.floatingTabBar,sideTabs=tabLayout.side,
                        elsewhereAttention=activityBadges.elsewhere,manualUnreadWindows=manualUnreadWindows,
                        onToggleManualUnread={id->manualUnreadWindows=if(id in manualUnreadWindows) manualUnreadWindows-id else manualUnreadWindows+id},
                        onSplit={split->client.createPane(split,chosen)},
                        onClosePane={sheets.closeTarget=closePaneTarget(it)},
                        onNewTab={client.createTab()},
                        onRenameTab={w->sheets.paletteRename=TerminalRenameTarget(w.id,w.id,tab=true,label=w.label)},
                        onCloseTab={sheets.closeTarget=closeTabTarget(it)},
                        onOpenQuickSwitcher={sheets.quickSwitcherOpen=true},
                        onOpenSearch={sheets.terminalSearchOpen=true},
                        onOpenTabOverview={sheets.tabOverview=true},
                        onOpenActivity={model.showActivity(true)},
                        onOpenCommandPalette={sheets.openCommandPalette(focusSearch=true)},
                        onOpenSettings={sheets.preferencesOpen=true},
                    )
                })
            Box(Modifier.weight(1f).fillMaxWidth()
                .then(if(keyboardHeader) Modifier.underWorkspaceHeader(currentHeaderOverlap) else Modifier)
                .then(if(captureHeaderBackdrop) Modifier.hazeSource(headerHaze) else Modifier)) {
                Column(Modifier.fillMaxSize()) {
                    if(model.servers.isEmpty() || (!connectionRequested && state.phase=="disconnected" && !client.hasScreen)) {
                        Surface(Modifier.padding(12.dp),shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surface) {
                            if(model.servers.isEmpty()) EmptyServerContent(onAdd={sheets.addServer=true}) else Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.app_name),fontWeight=FontWeight.Bold,fontSize=20.sp)
                                Text(stringResource(R.string.app_subtitle),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Connect over Tailscale",fontWeight=FontWeight.SemiBold)
                                OutlinedTextField(endpoint,{endpoint=it},Modifier.fillMaxWidth(),label={Text("Rex server URL")},singleLine=true,
                                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri),shape=RoundedCornerShape(12.dp))
                                connectionError?.let {Text(it,color=MaterialTheme.colorScheme.error,fontSize=11.sp)}
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Button(onClick={connectionError=model.connect(endpoint,onPermissionRequired={requestLocalNetwork({},{})})},enabled=endpoint.isNotBlank()){Text("Connect")}
                                    TextButton(onClick={sheets.servers=true}) {Text("Servers")}
                                    TextButton(onClick={model.previewServer(model.activeServerId)}){Text("Try preview")}
                                }
                            }
                        }
                    }
                    if(blocks.isEmpty() && model.servers.isNotEmpty()) ConnectionNotice(connectionPhase,model.networkAvailable,::retryActiveConnection)
                    if(blocks.isEmpty() && state.connected && !state.creating && state.sessions.isEmpty()) {
                        EmptySessionContent(model.activeServer.label,ready,{sheets.newSession=true},Modifier.weight(1f).fillMaxWidth())
                    }
                    if(state.error.isNotBlank() && state.phase !in listOf("connecting","reconnecting")) Text(state.error,Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(10.dp),
                        color=MaterialTheme.colorScheme.onErrorContainer,fontSize=11.sp,maxLines=3,overflow=TextOverflow.Ellipsis)
                    val tabActions: @Composable (Boolean)->Unit={vertical->
                        TerminalActions(state.connected && state.selectedSession.isNotBlank(),model.connectedCount>0,
                            {model.showActivity(true)},{sheets.tabOverview=true},attentionCount=activityBadges.elsewhere,
                            vertical=vertical,keyboard=keyboardAction)
                    }
                    val railBackdrop=remember(tabLayout.position) {PaneSwipeBackdrop(tabLayout.position)}
                    val swipeBackdrop=railBackdrop.takeIf {tabLayout.side && tiles==null && carouselBlocks.size>1}
                    val tabRail: @Composable ()->Unit={
                        TerminalTabRail(windows,activeWindowId,state.connected&&!state.creating&&!changingSession,client::selectWindow,client::tabPrograms,client::tabPaneIndex,
                            tabLayout.position,tabLayout.style,paneTitle={w,pane->state.titles[w.blocks.getOrNull(pane)?.id].orEmpty()},paneWorking={w->w.blocks.any {it.id in state.workingBlocks}},
                            onClose={sheets.closeTarget=closeTabTarget(it)},onMove=client::moveTab,reorderKey=displayedSession,
                            paneProgress={w->state.terminalProgress[w.blocks.getOrNull(client.tabPaneIndex(w))?.id] ?: w.blocks.mapNotNull {state.terminalProgress[it.id]}.firstOrNull()},
                            tabAttention={w->activityBadges.tabs[w.id] ?: 0},animateWorking=!workspaceBackdrop,
                            mutedWindows=mutedWindows,onToggleMute=::toggleMuteTab,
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
                            view.onForwardLink={link->if(link.loopback) forwardLink(link) else routeChoice=link}
                            view.onOpenLink={url->
                                val remotePath=TerminalLinks.filePath(url)
                                val link=ForwardLink.parse(url)
                                if(remotePath!=null) {
                                    if(ready && chosen==liveBlock && displayedSession.isNotBlank()) {
                                        model.downloads.offer(FileDownloadTarget(model.activeServer,displayedSession,chosen,remotePath))
                                    } else model.downloads.notice="Wait for this pane to connect before downloading its file."
                                }
                                else if(link==null) PortForwards.openBrowser(context,url)
                                else openLinkRoute(link,PortForwards.rememberedRoute(linkServer,link)
                                    ?: PortForwards.tapRoute(linkServer.endpoint,link))
                            }
                        }
                        val captureTerminal=floatingBackdrop || wheelBackdrop || ownerBackdrop || readyBackdrop || sheets.terminalSearchOpen || model.images.state!=null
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
                            onMinimizeFloating=::minimizeFloating,onDockFloating={sheets.dockFloatingPane=it},
                            onClosePane={id->blocks.firstOrNull {it.id==id}?.let {sheets.closeTarget=closePaneTarget(it)}},
                            floatingMotion=floatingMotion,
                            bellSerials=paneBellSerials,
                            bellVisualEnabled=model.terminalBellMode.visual,
                        )
                        else {
                            LiveTerminal(client,carouselBlocks,chosen,liveBlock,state.programs,controlled,fontSize,
                                client::type,client::scroll,client::wheel,client::takeControl,client::scrollToBottom,client::resize,::openPane,{sheets.picker="panes"},onView,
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
                        if(model.floatingNetworkDiagnostics && !sheets.terminalSearchOpen && activeTerminalNotification==null) {
                            val diagRows=model.hostDiagnostics()
                            FloatingNetworkDiagnosticsOverlay(
                                activeHost=diagRows.firstOrNull {it.active},
                                hosts=diagRows,
                                dimensions=client.screenDimensions,
                                onClick={sheets.diagnosticsOpen=true},
                                modifier=Modifier.align(Alignment.TopStart).offset {IntOffset(0,currentHeaderOverlap())}.padding(8.dp),
                            )
                        }
                        if(window!=null && singlePane!=null && !sheets.terminalSearchOpen && activeTerminalNotification==null) {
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
                                    onDock=if(placement?.floating==true && tiledCount>0) ({showSinglePaneActions=false;sheets.dockFloatingPane=singlePane.id}) else null,
                                    onClose={showSinglePaneActions=false;sheets.closeTarget=closePaneTarget(singlePane)},
                                )
                            } else {
                                PaneCornerTrigger(cornerModifier) {showSinglePaneActions=true}
                            }
                        }
                        ConnectionNotice(connectionPhase,model.networkAvailable,::retryActiveConnection,Modifier.align(Alignment.TopCenter).padding(8.dp))
                        val belowPaneControls=if(showSinglePaneActions) Modifier.offset {IntOffset(0,currentHeaderOverlap()+46.dp.roundToPx())} else Modifier
                        ReadyNotice(state.connectionEpoch,controlled,ready,Modifier.align(Alignment.TopCenter).then(belowPaneControls).padding(8.dp),
                            hazeState=terminalHaze,onVisibleChange={readyBackdrop=it})
                        OtherOwnerNotice(chosen,state.otherOwner && !controlled,ready,client.screenDimensions,{client.takeControl()},
                            Modifier.align(Alignment.TopEnd).then(belowPaneControls)
                                .padding(top=10.dp,end=if(singlePane!=null && !showSinglePaneActions) 54.dp else 10.dp),
                            hazeState=terminalHaze,onVisibleChange={ownerBackdrop=it})
                        if(model.neovimShortcutsEnabled && ready && chosen==liveBlock && chosen !in state.cachedPrograms && state.programs[chosen]?.kind==ProgramKind.NEOVIM && model.neovimShortcuts.isNotEmpty()) {
                            NeovimShortcutButton(model.neovimShortcuts,keyTarget,controlled,
                                onChoose={item,target->client.neovimShortcut(item,target)},onCustomize={sheets.neovimSettings=true},layout=model.neovimShortcutLayout,effect=model.neovimShortcutEffect,hapticsEnabled=model.neovimShortcutHaptics,hazeState=terminalHaze,onExpandedChange={wheelBackdrop=it},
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
                            },mutedWindows=mutedWindows,onToggleMute=::toggleMuteTab,
                            controlled=controlled,ready=ready,keyboardVisible=keyboardVisible,keyTarget=keyTarget,toolbarHeight=toolbarHeight,
                            composerOpen=sheets.composerOpen,
                            onToggleComposer={sheets.composerOpen=!sheets.composerOpen},
                            onCommandPalette={sheets.openCommandPalette(focusSearch=true)},
                            onCloseTab={sheets.closeTarget=closeTabTarget(it)},onPaste=::pasteClipboard,onKeyboard=::toggleKeyboard,
                            actions={tabActions(false)})
                    }
                }
                WorkspaceOverlays(
                    model=model,client=client,state=state,navigationPending=navigation.pending,
                    displayedSession=displayedSession,chosen=chosen,paneTitle=paneTitle,
                    carouselBlocks=carouselBlocks,floatingNotEmpty=floating.isNotEmpty(),tabLayout=tabLayout,
                    ready=ready,controlled=controlled,changingSession=changingSession,
                    keyboardVisible=keyboardVisible,workspaceBackdrop=workspaceBackdrop,paneObscured=paneObscured,
                    paneAttention=activityBadges.panes,dismissedUndo=dismissedUndo,onDismissUndo={dismissedUndo=it},
                    activeTerminalNotification=activeTerminalNotification,onDismissNotification={activeTerminalNotification=null},
                    composerOpen=sheets.composerOpen,composerDraft=composerDraft,onComposerDraftChange={composerDraft=it},
                    onCloseComposer={sheets.composerOpen=false},terminalSearchOpen=sheets.terminalSearchOpen,
                    onCloseSearch={sheets.terminalSearchOpen=false;client.clearSearch()},
                    currentHeaderOverlap=currentHeaderOverlap,terminalHaze=terminalHaze,
                    onSelectPane=::openPane,onClosePane={sheets.closeTarget=closePaneTarget(it)},
                    onAttachImage=::chooseImage,onAttachFile=::chooseFile,onPaste={pasteClipboard()},
                    onToggleKeyboard=::toggleKeyboard,
                )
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
    WorkspacePaletteHost(
        model=model,client=client,state=state,sheets=sheets,context=context,palette=palette,
        windows=windows,window=window,activeWindowId=activeWindowId,displayedSession=displayedSession,
        currentSessionKey=currentSessionKey,chosen=chosen,liveBlock=liveBlock,
        chosenBlock=chosenBlock,paneTitle=paneTitle,ready=ready,controlled=controlled,
        unfoldedFullScreen=unfoldedFullScreen,multiplePanes=multiplePanes,paneOrientation=paneOrientation,
        allowFloatingOverlay=allowFloatingOverlay,tiles=tiles,floating=floating,
        activityBadges=activityBadges,mutedWindows=mutedWindows,onToggleMuteTab=::toggleMuteTab,
        paneLastActiveMs={paneLastActiveMs.toMap()},
        recentCommands=recentCommands,onRecentCommandsChange={recentCommands=it},
        customCommands=customCommands,workspaceHaze=workspaceHaze,
        onOpenPane=::openPane,onClosePaneTarget=::closePaneTarget,
        onChooseImage=::chooseImage,onChooseFile=::chooseFile,onPasteClipboard=::pasteClipboard,
    )
    WorkspaceSheetsHost(
        model=model,client=client,state=state,sheets=sheets,context=context,palette=palette,
        windows=windows,window=window,blocks=blocks,activeWindowId=activeWindowId,
        displayedSession=displayedSession,currentSessionKey=currentSessionKey,sessionLabel=sessionLabel,
        chosen=chosen,liveBlock=liveBlock,paneTitle=paneTitle,ready=ready,controlled=controlled,
        allowFloatingOverlay=allowFloatingOverlay,tiles=tiles,floating=floating,
        tabWidth=tabWidth,fontSize=fontSize,paneOrientation=paneOrientation,
        activityBadges=activityBadges,paneLastActiveMs={paneLastActiveMs.toMap()},
        customCommands=customCommands,onCustomCommandsChange={customCommands=it},
        recentDirectories=recentDirectories,onRecentDirectoriesChange={recentDirectories=it},
        workspaceHaze=workspaceHaze,onOpenPane=::openPane,
        onClosePaneTarget=::closePaneTarget,onCloseTabTarget=::closeTabTarget,
        withUploadNetwork=::withUploadNetwork,
        requestLocalNetwork=requestLocalNetwork,
    )

}

@Composable private fun WorkspaceBottomBar(
    model: RexModel,client: RexConnection,state: AppState,windows: List<WindowItem>,activeWindowId: String,session: String,
    sideTabs: Boolean,extendUnderNav: Boolean,changingSession: Boolean,animateWorking: Boolean,tabAttention: Map<String,Int>,bellWindows: Set<String>,
    manualUnreadWindows: Set<String>,onToggleUnread: (WindowItem)->Unit,mutedWindows: Set<String>,onToggleMute: (WindowItem)->Unit,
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
                mutedWindows=mutedWindows,onToggleMute=onToggleMute,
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

@Composable internal fun BackgroundAlertsDialog(model: RexModel,hazeState: HazeState?=null,onBack: (()->Unit)?=null,onClose: ()->Unit) {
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

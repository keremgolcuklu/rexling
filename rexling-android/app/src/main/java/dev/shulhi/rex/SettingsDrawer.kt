package dev.shulhi.rex

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.chrisbanes.haze.HazeState

private class DrawerPull(val start: ()->Unit,val move: (Float)->Unit,val finish: (Boolean,Float)->Unit)
private val LocalDrawerPull=staticCompositionLocalOf<DrawerPull?> {null}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun DrawerSheet(onClose: ()->Unit,animated: Boolean=true,dismissEnabled: Boolean=true,content: @Composable ColumnScope.(() -> Unit)->Unit) {
    val close by rememberUpdatedState(onClose)
    var closing by remember {mutableStateOf(false)}
    var entered by remember {mutableStateOf(!animated)}
    var returning by remember {mutableStateOf(false)}
    var dragOffset by remember {mutableFloatStateOf(0f)}
    var drawerHeight by remember {mutableIntStateOf(0)}
    val progress=remember {Animatable(if(animated) 0f else 1f)}
    LaunchedEffect(closing) {
        if(animated || closing) progress.animateTo(if(closing) 0f else 1f,tween(if(closing) 160 else 220))
        if(closing) close() else entered=true
    }
    LaunchedEffect(returning) {
        if(returning) {
            animate(dragOffset,0f,animationSpec=spring(dampingRatio=0.92f,stiffness=620f)) {value,_->
                if(returning) dragOffset=value
            }
            returning=false
        }
    }
    val dismiss: ()->Unit={if(dismissEnabled) {returning=false;closing=true}}
    val drawerDensity=LocalDensity.current
    val threshold=with(drawerDensity) {52.dp.toPx()}
    val flingVelocityThreshold=with(drawerDensity) {520.dp.toPx()}
    val pull=DrawerPull(
        start={returning=false},
        move={delta->if(dismissEnabled && entered && !closing) dragOffset=(dragOffset+delta).coerceIn(0f,drawerHeight.toFloat())},
        finish={released,velocityY->
            val fastFling=velocityY>=flingVelocityThreshold
            if(released && dragOffset>0f && (dragOffset>=minOf(threshold,drawerHeight*.28f) || fastFling)) dismiss()
            else if(!closing && dragOffset>0f) returning=true
        },
    )
    val latestPull by rememberUpdatedState(pull)
    val nestedScroll=remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset,source: NestedScrollSource): Offset {
                if(dragOffset>0f && available.y<0f) {
                    latestPull.move(available.y)
                    return Offset(0f,available.y)
                }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset,available: Offset,source: NestedScrollSource): Offset {
                if(source==NestedScrollSource.UserInput && available.y>0f) {
                    if(dragOffset==0f) latestPull.start()
                    latestPull.move(available.y)
                    return Offset(0f,available.y)
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if(dragOffset>0f) {
                    latestPull.finish(true,available.y)
                    return available
                }
                return Velocity.Zero
            }
            override suspend fun onPostFling(consumed: Velocity,available: Velocity): Velocity {
                if(dragOffset>0f) {
                    latestPull.finish(true,available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }
    val scrim=BottomSheetDefaults.ScrimColor
    val immersive=LocalImmersiveStatusBar.current
    // Compose recreates the dialog window when its density changes. Zoom only the contents.
    CompositionLocalProvider(LocalDensity provides (LocalUnzoomedDensity.current ?: drawerDensity)) {
        Dialog(onDismissRequest=onClose,properties=DialogProperties(
            dismissOnBackPress=false,dismissOnClickOutside=false,usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
            val window=(LocalView.current.parent as? DialogWindowProvider)?.window
            val light=MaterialTheme.colorScheme.surface.luminance()>.5f
            SideEffect {
                window?.let {
                    it.setDimAmount(0f)
                    WindowCompat.getInsetsController(it,it.decorView).apply {
                        isAppearanceLightStatusBars=light
                        isAppearanceLightNavigationBars=light
                    }
                }
            }
            LaunchedEffect(window,immersive) {window?.applyImmersiveStatusBar(immersive)}
            CompositionLocalProvider(LocalDensity provides drawerDensity) {
                Box(Modifier.fillMaxSize().drawBehind {
                    val shown=(1f-dragOffset/drawerHeight.coerceAtLeast(1)).coerceIn(0f,1f)
                    drawRect(scrim.copy(alpha=scrim.alpha*progress.value*shown))
                }
                    .clickable(
                        interactionSource=remember {androidx.compose.foundation.interaction.MutableInteractionSource()},
                        indication=null,
                        enabled=dismissEnabled && entered && !closing,
                        onClick=dismiss,
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).imePadding()) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface,LocalDrawerPull provides pull) {
                        Column(Modifier.align(Alignment.BottomCenter).widthIn(max=BottomSheetDefaults.SheetMaxWidth).fillMaxWidth()
                            .nestedScroll(nestedScroll)
                            .clickable(
                                interactionSource=remember {androidx.compose.foundation.interaction.MutableInteractionSource()},
                                indication=null,
                                onClick={},
                            )
                            .onSizeChanged {drawerHeight=it.height}
                            .graphicsLayer {translationY=size.height-progress.value*(size.height-dragOffset.coerceAtMost(size.height))}) {
                            content(dismiss)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun Modifier.drawerDragHandle(): Modifier {
    val pull by rememberUpdatedState(LocalDrawerPull.current)
    return pointerInput(Unit) {
        val tracker=VelocityTracker()
        detectVerticalDragGestures(
            onDragStart={
                tracker.resetTracking()
                pull?.start?.invoke()
            },
            onDragEnd={
                val velocityY=tracker.calculateVelocity().y
                pull?.finish?.invoke(true,velocityY)
            },
            onDragCancel={pull?.finish?.invoke(false,0f)},
            onVerticalDrag={change,amount->
                tracker.addPosition(change.uptimeMillis,change.position)
                change.consume()
                pull?.move?.invoke(amount)
            },
        )
    }
}

@Composable internal fun DrawerHandle(onDismiss: ()->Unit) {
    val dismissDrawer by rememberUpdatedState(onDismiss)
    Box(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .drawerDragHandle()
            .semantics {
                contentDescription="Drawer handle"
                dismiss {dismissDrawer();true}
            },
        contentAlignment=Alignment.Center,
    ) {
        Box(
            Modifier
                .width(36.dp)
                .height(4.dp)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha=0.18f),RoundedCornerShape(4.dp)),
        )
    }
}

internal fun groupedSheetCanvas(dark: Boolean): Color =
    if (dark) Color(0xFF12151C) else Color(0xFFF2F2F7)

internal fun groupedCardSurface(dark: Boolean): Color =
    if (dark) Color(0xFF1C2029) else Color.White

@Composable internal fun SheetGlassButton(
    icon: ChromeIcon,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    Box(
        modifier
            .size(36.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (dark) colors.onSurface.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.88f))
            .border(0.5.dp, if (dark) colors.onSurface.copy(alpha = 0.14f) else colors.outlineVariant.copy(alpha = 0.35f), androidx.compose.foundation.shape.CircleShape)
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        ChromeSymbol(icon, Modifier.size(16.dp), colors.onSurface.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

/** Shared drawer chrome; scrolling stays in the content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SettingsDrawer(title: String,closeDescription: String,onClose: ()->Unit,
    hazeState: HazeState?=null,onBack: (() -> Unit)?=null,fixed: Boolean=false,backDescription: String="Back to appearance",
    subtitle: String?=null,surfaceColor: Color=Color.Transparent,showClose: Boolean=true,dismissEnabled: Boolean=true,headerActions: @Composable RowScope.()->Unit={},content: @Composable ColumnScope.()->Unit) {
    val localHaze=remember {HazeState()}
    val shape=BottomSheetDefaults.ExpandedShape
    val dark=MaterialTheme.colorScheme.surface.luminance()<=.5f
    // Built outside the sheet on purpose: drawerFrost redraws when its host window draws, and inside the
    // sheet that host is the sheet's own window, which then redraws itself every frame while open.
    val frost=if(!fixed) Modifier.drawerFrost(hazeState,shape)
        else Modifier.paneFrost(hazeState ?: localHaze,shape,edge=false,opacity=.72f,blur=24.dp)
    val surface=if(surfaceColor==Color.Transparent) frost.background(groupedSheetCanvas(dark).copy(alpha=0.94f),shape)
        else Modifier.background(surfaceColor,shape).then(frost)
    DrawerSheet(onClose,animated=!fixed,dismissEnabled=dismissEnabled) {dismiss->
        androidx.activity.compose.BackHandler(enabled=onBack!=null && dismissEnabled) {onBack?.invoke()}
        Column(surface.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
            DrawerHandle(dismiss)
            Box(Modifier.fillMaxWidth().heightIn(min=54.dp).drawerDragHandle().padding(horizontal=18.dp,vertical=4.dp)) {
                onBack?.let {
                    SheetGlassButton(
                        ChromeIcon.LEFT,
                        backDescription,
                        Modifier.align(Alignment.CenterStart),
                        enabled=dismissEnabled,
                        onClick=it,
                    )
                }
                Column(
                    Modifier.align(Alignment.Center).padding(horizontal=48.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        title,
                        style=SettingsType.subpageTitle,
                        color=MaterialTheme.colorScheme.onSurface,
                        textAlign=TextAlign.Center,
                        maxLines=1,
                        overflow=TextOverflow.Ellipsis,
                    )
                    if(subtitle!=null) {
                        Text(
                            subtitle,
                            style=SettingsType.detail,
                            color=MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign=TextAlign.Center,
                            maxLines=1,
                            overflow=TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    Modifier.align(Alignment.CenterEnd),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(8.dp),
                ) {
                    headerActions()
                    if(showClose) SheetGlassButton(ChromeIcon.CLOSE,closeDescription,enabled=dismissEnabled,onClick=dismiss)
                }
            }
            content()
        }
    }
}

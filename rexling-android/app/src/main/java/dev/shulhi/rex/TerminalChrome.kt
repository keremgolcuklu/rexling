package dev.shulhi.rex

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal enum class ChromeIcon { SPLIT, SPLIT_RIGHT, SPLIT_BELOW, SEARCH, CHEVRON, CHEVRONS_DOWN, SESSIONS, COPY, MORE, ADD, KEYBOARD, HIDE_KEYBOARD, LEFT, RIGHT, UP, DOWN, TAB, CLOSE, ESCAPE, CONTROL, ALT, CMD, SHIFT, POINTER, EYE, BACKSPACE, ARROWS, ENTER, SEND, SETTINGS, PASTE, IMAGE, FILE, SERVER, REFRESH, SUN, MOON, EDIT, UNPLUG, DELETE, FLOAT, MINIMIZE, RESIZE, CHECK, PLAY, STOP, ZOOM, UNZOOM, MOVE, BELL }

@Composable internal fun ChromeSymbol(icon: ChromeIcon, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(modifier.size(19.dp)) {
        val u = size.minDimension / 24f
        val width = 1.65f * u
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(x1*u,y1*u), Offset(x2*u,y2*u), width, StrokeCap.Round)
        fun box(x: Float, y: Float, w: Float, h: Float, radius: Float = 2f) = drawRoundRect(color,
            Offset(x*u,y*u), Size(w*u,h*u), CornerRadius(radius*u), style = Stroke(width))
        fun arrow(dx: Float, dy: Float) {
            val x=12f; val y=12f
            line(x-dx*6,y-dy*6,x+dx*6,y+dy*6)
            line(x+dx*6,y+dy*6,x+dx*2-dy*4,y+dy*2+dx*4)
            line(x+dx*6,y+dy*6,x+dx*2+dy*4,y+dy*2-dx*4)
        }
        when(icon) {
            ChromeIcon.PLAY -> {drawPath(Path().apply {moveTo(8f*u,5f*u);lineTo(19f*u,12f*u);lineTo(8f*u,19f*u);close()},color,style=Stroke(width,join=StrokeJoin.Round))}
            ChromeIcon.STOP -> {box(6f,6f,12f,12f,1.5f)}
            ChromeIcon.FLOAT -> {box(3f,7f,14f,14f);box(10f,3f,11f,10f)}
            ChromeIcon.MINIMIZE -> line(5f,12f,19f,12f)
            ChromeIcon.RESIZE -> {line(6f,18f,18f,6f);line(12f,18f,18f,12f)}
            ChromeIcon.SPLIT -> { box(3f,4f,18f,16f);line(12f,4f,12f,20f) }
            ChromeIcon.SPLIT_RIGHT, ChromeIcon.SPLIT_BELOW -> {
                val right=icon==ChromeIcon.SPLIT_RIGHT
                val fillOrigin=if(right) Offset(12f*u,5f*u) else Offset(4f*u,12f*u)
                val fillSize=if(right) Size(8f*u,14f*u) else Size(16f*u,7f*u)
                drawRoundRect(color.copy(alpha=color.alpha*.23f),fillOrigin,fillSize,CornerRadius(u))
                box(3f,4f,18f,16f)
                if(right) line(12f,4f,12f,20f) else line(3f,12f,21f,12f)
            }
            ChromeIcon.SEARCH -> { drawCircle(color,6f*u,Offset(10f*u,10f*u),style=Stroke(width));line(15f,15f,21f,21f) }
            ChromeIcon.CHEVRON -> {line(7f,10f,12f,15f);line(12f,15f,17f,10f)}
            ChromeIcon.CHEVRONS_DOWN -> {
                line(7f,6f,12f,11f);line(12f,11f,17f,6f)
                line(7f,13f,12f,18f);line(12f,18f,17f,13f)
            }
            ChromeIcon.SESSIONS -> { box(4f,8f,13f,12f); line(8f,4f,20f,4f); line(20f,4f,20f,16f); line(7f,12f,11f,12f); line(7f,16f,13f,16f) }
            ChromeIcon.COPY -> { box(8f,8f,12f,12f); line(15f,4f,4f,4f); line(4f,4f,4f,15f) }
            ChromeIcon.PASTE -> {box(6f,5f,14f,16f);box(9f,3f,6f,4f,1f);line(10f,12f,16f,12f);line(10f,16f,15f,16f)}
            ChromeIcon.EDIT -> {
                val pencil=Path().apply {moveTo(4f*u,16f*u);lineTo(16f*u,4f*u);lineTo(20f*u,8f*u);lineTo(8f*u,20f*u);lineTo(4f*u,20f*u);close()}
                drawPath(pencil,color,style=Stroke(width));line(14f,6f,18f,10f)
            }
            ChromeIcon.UNPLUG -> {box(7f,7f,10f,7f);line(9f,3f,9f,7f);line(15f,3f,15f,7f);line(12f,14f,12f,20f);line(12f,20f,18f,20f);line(3f,3f,21f,21f)}
            ChromeIcon.DELETE -> {box(7f,8f,10f,13f,1f);line(5f,6f,19f,6f);box(9f,3f,6f,3f,1f);line(10f,11f,10f,17f);line(14f,11f,14f,17f)}
            ChromeIcon.MOVE -> {
                line(4f,12f,20f,12f);line(12f,4f,12f,20f)
                line(4f,12f,7f,9f);line(4f,12f,7f,15f)
                line(20f,12f,17f,9f);line(20f,12f,17f,15f)
                line(12f,4f,9f,7f);line(12f,4f,15f,7f)
                line(12f,20f,9f,17f);line(12f,20f,15f,17f)
            }
            // Arrows out to opposite corners, and back in toward the middle.
            ChromeIcon.ZOOM -> {line(13f,11f,20f,4f);line(15f,4f,20f,4f);line(20f,4f,20f,9f);line(11f,13f,4f,20f);line(4f,15f,4f,20f);line(4f,20f,9f,20f)}
            ChromeIcon.UNZOOM -> {line(20f,4f,13f,11f);line(13f,6f,13f,11f);line(13f,11f,18f,11f);line(4f,20f,11f,13f);line(6f,13f,11f,13f);line(11f,13f,11f,18f)}
            ChromeIcon.FILE -> {line(6f,3f,14f,3f);line(14f,3f,19f,8f);line(19f,8f,19f,21f);line(19f,21f,6f,21f);line(6f,21f,6f,3f);line(14f,3f,14f,8f);line(14f,8f,19f,8f)}
            ChromeIcon.IMAGE -> {box(3f,4f,18f,16f);drawCircle(color,1.4f*u,Offset(16f*u,8f*u));line(3f,17f,8f,12f);line(8f,12f,12f,16f);line(12f,16f,15f,13f);line(15f,13f,21f,18f)}
            ChromeIcon.SERVER -> {
                for(y in listOf(4f,14f)) {box(4f,y,16f,6f,1.5f);drawCircle(color,.8f*u,Offset(7f*u,(y+3f)*u));line(11f,y+3f,17f,y+3f)}
            }
            ChromeIcon.REFRESH -> {drawArc(color,50f,270f,false,Offset(4f*u,4f*u),Size(16f*u,16f*u),style=Stroke(width));line(18f,7f,13f,7f);line(18f,7f,18f,2f)}
            ChromeIcon.SETTINGS -> {
                val gear=Path().apply {
                    repeat(32) {i->
                        val angle=-PI/2+i*PI/16
                        val r=if(i%4==0 || i%4==3) 9.5f else 7.8f
                        val x=(12f+cos(angle).toFloat()*r)*u;val y=(12f+sin(angle).toFloat()*r)*u
                        if(i==0) moveTo(x,y) else lineTo(x,y)
                    };close()
                }
                drawPath(gear,color,style=Stroke(width));drawCircle(color,3f*u,Offset(12f*u,12f*u),style=Stroke(width))
            }
            ChromeIcon.SUN -> {
                drawCircle(color,4f*u,Offset(12f*u,12f*u),style=Stroke(width))
                repeat(8) {i->val angle=i*PI/4;val x=cos(angle).toFloat();val y=sin(angle).toFloat();line(12f+x*7.5f,12f+y*7.5f,12f+x*10f,12f+y*10f)}
            }
            ChromeIcon.MOON -> {
                val moon=Path().apply {
                    moveTo(20.5f*u,13.8f*u)
                    cubicTo(18.8f*u,20.8f*u,10.5f*u,23f*u,5.6f*u,17.9f*u)
                    cubicTo(.7f*u,12.8f*u,3.2f*u,4.6f*u,10.3f*u,3f*u)
                    cubicTo(7.1f*u,9.3f*u,13.7f*u,16.4f*u,20.5f*u,13.8f*u);close()
                }
                drawPath(moon,color,style=Stroke(width))
            }
            ChromeIcon.MORE -> { for(y in listOf(5f,12f,19f)) drawCircle(color,1.4f*u,Offset(12f*u,y*u)) }
            ChromeIcon.CHECK -> {line(5f,12f,10f,17f);line(10f,17f,20f,6f)}
            ChromeIcon.CLOSE -> {line(6f,6f,18f,18f);line(6f,18f,18f,6f)}
            ChromeIcon.BELL -> {
                drawPath(Path().apply {
                    moveTo(6f*u,16f*u); lineTo(7f*u,15f*u); lineTo(7f*u,10f*u)
                    lineTo(8.5f*u,6.5f*u); lineTo(12f*u,5f*u); lineTo(15.5f*u,6.5f*u)
                    lineTo(17f*u,10f*u); lineTo(17f*u,15f*u); lineTo(18f*u,16f*u); close()
                },color,style=Stroke(width,join=StrokeJoin.Round))
                line(10f,19f,14f,19f)
                line(12f,3f,12f,5f)
            }
            ChromeIcon.ADD -> { line(5f,12f,19f,12f); line(12f,5f,12f,19f) }
            ChromeIcon.LEFT -> arrow(-1f,0f)
            ChromeIcon.RIGHT -> arrow(1f,0f)
            ChromeIcon.UP -> arrow(0f,-1f)
            ChromeIcon.DOWN -> arrow(0f,1f)
            ChromeIcon.ARROWS -> {
                val center=Offset(12f*u,12f*u)
                drawCircle(color,10.5f*u,center,style=Stroke(width))
                drawCircle(color,4.25f*u,center)
                val directions=Path().apply {
                    moveTo(12f*u,3.2f*u);lineTo(10f*u,6.2f*u);lineTo(14f*u,6.2f*u);close()
                    moveTo(20.8f*u,12f*u);lineTo(17.8f*u,10f*u);lineTo(17.8f*u,14f*u);close()
                    moveTo(12f*u,20.8f*u);lineTo(10f*u,17.8f*u);lineTo(14f*u,17.8f*u);close()
                    moveTo(3.2f*u,12f*u);lineTo(6.2f*u,10f*u);lineTo(6.2f*u,14f*u);close()
                }
                drawPath(directions,color)
            }
            ChromeIcon.ENTER -> {line(20f,5f,20f,12f);line(20f,12f,4f,12f);line(4f,12f,9f,7f);line(4f,12f,9f,17f)}
            ChromeIcon.SEND -> {
                line(21f,3f,3f,10f);line(3f,10f,10f,14f);line(10f,14f,14f,21f)
                line(14f,21f,21f,3f);line(10f,14f,21f,3f)
            }
            ChromeIcon.ESCAPE -> {drawArc(color,-90f,270f,false,Offset(4f*u,4f*u),Size(16f*u,16f*u),style=Stroke(width));line(4f,4f,12f,12f);line(4f,4f,4f,9f);line(4f,4f,9f,4f)}
            ChromeIcon.EYE -> {
                val eye=Path().apply {
                    moveTo(2f*u,12f*u)
                    cubicTo(7f*u,4f*u,17f*u,4f*u,22f*u,12f*u)
                    cubicTo(17f*u,20f*u,7f*u,20f*u,2f*u,12f*u)
                    close()
                }
                drawPath(eye,color,style=Stroke(width))
                drawCircle(color,3f*u,Offset(12f*u,12f*u),style=Stroke(width))
            }
            ChromeIcon.BACKSPACE -> {line(9f,5f,21f,5f);line(21f,5f,21f,19f);line(21f,19f,9f,19f);line(9f,19f,2f,12f);line(2f,12f,9f,5f);line(12f,9f,17f,15f);line(17f,9f,12f,15f)}
            ChromeIcon.POINTER -> {line(5f,3f,5f,20f);line(5f,20f,10f,15f);line(10f,15f,14f,22f);line(14f,22f,17f,20f);line(17f,20f,13f,13f);line(13f,13f,20f,13f);line(20f,13f,5f,3f)}
            ChromeIcon.CONTROL -> {line(6f,15f,12f,9f);line(12f,9f,18f,15f)}
            ChromeIcon.ALT -> {line(3f,6f,8f,6f);line(8f,6f,15f,18f);line(15f,18f,21f,18f);line(14f,6f,21f,6f)}
            ChromeIcon.CMD -> {
                box(9f,9f,6f,6f,0f)
                box(4f,4f,5f,5f,2.5f); box(15f,4f,5f,5f,2.5f)
                box(4f,15f,5f,5f,2.5f); box(15f,15f,5f,5f,2.5f)
            }
            ChromeIcon.SHIFT -> {line(12f,3f,3f,12f);line(3f,12f,8f,12f);line(8f,12f,8f,21f);line(8f,21f,16f,21f);line(16f,21f,16f,12f);line(16f,12f,21f,12f);line(21f,12f,12f,3f)}
            ChromeIcon.TAB -> { line(4f,12f,17f,12f); line(12f,7f,17f,12f); line(12f,17f,17f,12f); line(20f,6f,20f,18f) }
            ChromeIcon.KEYBOARD, ChromeIcon.HIDE_KEYBOARD -> {
                box(2f,4f,20f,14f)
                for(x in listOf(6f,10f,14f,18f)) { line(x,8f,x+.2f,8f); line(x,11f,x+.2f,11f) }
                line(8f,14f,16f,14f)
                if(icon==ChromeIcon.HIDE_KEYBOARD) { line(9f,21f,12f,23f); line(12f,23f,15f,21f) }
            }
        }
    }
}

@Composable internal fun ScrollToLatestButton(hazeState: HazeState,modifier: Modifier=Modifier,onClick: ()->Unit) {
    val scheme=MaterialTheme.colorScheme
    Box(modifier.size(48.dp).clickable(role=Role.Button,onClick=onClick)
        .semantics {contentDescription="Scroll to latest"},contentAlignment=Alignment.Center) {
        TransferNoticeSurface(Modifier.size(36.dp).shadow(4.dp,CircleShape,clip=false)
            .background(scheme.surface,CircleShape).border(.5.dp,scheme.outlineVariant,CircleShape),
            hazeState,container=scheme.surface,title=null) {
            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                ChromeSymbol(ChromeIcon.CHEVRONS_DOWN,color=scheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun ChromeButton(icon: ChromeIcon, description: String, enabled: Boolean = true,
    modifier: Modifier = Modifier, readable: Boolean = enabled, onLongClick: (() -> Unit)?=null, onClick: () -> Unit) {
    Box(modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
        .combinedClickable(enabled=enabled,role=Role.Button,onLongClickLabel=if(onLongClick!=null) "Paste clipboard" else null,onLongClick=onLongClick,onClick=onClick)
        .semantics { contentDescription=description }, contentAlignment=Alignment.Center) {
        ChromeSymbol(icon, color=MaterialTheme.colorScheme.onSurface.copy(alpha=if(readable) .85f else .3f))
    }
}

internal val MonoUi = FontFamily(Font(R.font.jetbrains_mono_regular),Font(R.font.jetbrains_mono_bold,FontWeight.Bold))
internal val HeaderIconSlotWidth=59.dp

internal enum class CompactHeaderMode(val label: String) {
    NEVER("Never"), ALWAYS("Always"), WITH_KEYBOARD("With keyboard")
}

@Composable private fun SessionHeaderRow(modifier: Modifier,cutout: IntRect?,menu: @Composable ()->Unit,
    content: @Composable RowScope.()->Unit) {
    Layout(contents=listOf(
        {Row(Modifier.fillMaxWidth().clipToBounds(),verticalAlignment=Alignment.CenterVertically,content=content)},
        {Box(Modifier.padding(end=9.dp)) {menu()}}
    ),modifier=modifier.fillMaxWidth()) {children,constraints->
        val width=constraints.maxWidth
        val menuButton=children[1].single().measure(constraints.copy(minWidth=0,minHeight=0))
        val trailingMenuStart=width-menuButton.width
        var menuStart=trailingMenuStart
        var bodyStart=0
        var bodyEnd=trailingMenuStart
        var top=0
        if(cutout!=null) {
            val gap=4.dp.roundToPx()
            val start=(if(layoutDirection==LayoutDirection.Ltr) cutout.left else width-cutout.right)-gap
            val end=(if(layoutDirection==LayoutDirection.Ltr) cutout.right else width-cutout.left)+gap
            val before=start.coerceIn(0,width)
            val after=end.coerceIn(0,width)
            if(menuStart<after) menuStart=before-menuButton.width
            val leadingWidth=minOf(before,menuStart)
            val trailingWidth=menuStart-after
            if(maxOf(leadingWidth,trailingWidth)<96.dp.roundToPx()) {
                // A wide notch may leave neither side enough room for the heading and menu.
                menuStart=trailingMenuStart
                top=cutout.bottom
            } else if(leadingWidth>=trailingWidth) {
                bodyEnd=leadingWidth
            } else {
                bodyStart=after
                bodyEnd=menuStart
            }
        }
        val body=children[0].single().measure(constraints.copy(minWidth=bodyEnd-bodyStart,maxWidth=bodyEnd-bodyStart,minHeight=0))
        val barHeight=maxOf(body.height,menuButton.height)
        val height=maxOf(top+barHeight,cutout?.bottom ?: 0).coerceIn(constraints.minHeight,constraints.maxHeight)
        layout(width,height) {
            body.placeRelative(bodyStart,top+(height-top-body.height)/2)
            menuButton.placeRelative(menuStart,top+(height-top-menuButton.height)/2)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun SessionHeader(sessions: List<SessionItem>, selectedId: String,
    connected: Boolean, enabled: Boolean,
    programs: List<ProgramIdentity>, paneIndex: Int,
    onSessions: ()->Unit, onSelect: (String)->Unit, onLast: ()->Unit,
    onBack: (()->Unit)?=null, onPanes: (()->Unit)?=null, onTabOverview: (()->Unit)?=null,
    title: String="", working: Boolean=false, expanded: Boolean=false,
    serverIcons: Map<String,ServerIcon> = emptyMap(), collapseForIme: WindowInsets?=null, onHeaderHeightSaved: (Int)->Unit={},
    headerHaze: HazeState?=null,onHeaderOverlap: ((Int)->Unit)?=null,iconSlotWidth: androidx.compose.ui.unit.Dp=HeaderIconSlotWidth,
    topCutout: IntRect?=null,alwaysCompact: Boolean=false,directory: String="",
    modifier: Modifier=Modifier,menu: @Composable ()->Unit) {
    val program=programs.getOrNull(paneIndex) ?: ProgramIdentity.Terminal
    val paneTitle=title.ifBlank {program.title}
    val scheme=MaterialTheme.colorScheme
    val connectionStatus=if(connected) "Connected" else "Disconnected"
    val connectionTint=if(connected) scheme.primary else scheme.outline
    val titleHeight=with(LocalDensity.current) {SettingsType.paneTitle.lineHeight.toDp()}
    val sessionHeight=maxOf(17.dp,with(LocalDensity.current) {14.sp.toDp()})
    val lineStyle=androidx.compose.ui.text.TextStyle(
        platformStyle=androidx.compose.ui.text.PlatformTextStyle(includeFontPadding=false),
        lineHeightStyle=LineHeightStyle(LineHeightStyle.Alignment.Center,LineHeightStyle.Trim.None))
    val headingStyle=lineStyle.merge(SettingsType.paneTitle).copy(fontWeight=FontWeight.Bold,letterSpacing=0.sp)
    val contextStyle=lineStyle.copy(fontSize=11.sp,lineHeight=14.sp,letterSpacing=0.sp,color=scheme.onSurfaceVariant)
    val titleBaseline=rememberTextMeasurer().measure("Ag",
        style=androidx.compose.material3.LocalTextStyle.current.merge(headingStyle),
        maxLines=1).firstBaseline.roundToInt()
    val selectedIndex=sessions.indexOfFirst { it.id==selectedId }.coerceAtLeast(0)
    val looping=sessions.size>1
    val sessionIds=sessions.map {it.id}
    val pager=key(sessionIds) {rememberPagerState(initialPage=selectedIndex+if(looping) 1 else 0,
        pageCount={if(looping) sessions.size+2 else 1})}
    fun logicalPage(page: Int)=if(looping) Math.floorMod(page-1,sessions.size) else 0
    val latestSelected by rememberUpdatedState(selectedId)
    val latestSelect by rememberUpdatedState(onSelect)
    val iconSwipeDistance=with(LocalDensity.current) {18.dp.toPx()}
    val iconTravel=with(LocalDensity.current) {12.dp.toPx()}
    val iconScope=rememberCoroutineScope()
    val iconSettle=remember {Animatable(0f)}
    var iconDragging by remember {mutableStateOf(false)}
    var iconDragY by remember {mutableFloatStateOf(0f)}
    var iconAnimation by remember {mutableStateOf<Job?>(null)}
    fun settleIcon() {
        val start=iconDragY
        iconAnimation?.cancel()
        iconAnimation=iconScope.launch {
            iconSettle.snapTo(start);iconDragging=false
            iconSettle.animateTo(0f,spring(dampingRatio=.82f,stiffness=500f))
        }
    }
    LaunchedEffect(enabled) {if(!enabled) {iconAnimation?.cancel();iconDragging=false;iconDragY=0f;iconSettle.snapTo(0f)}}
    fun selectNeighbour(step: Int): Boolean {
        val current=sessions.indexOfFirst {it.id==latestSelected}
        if(!enabled || sessions.size<2 || current<0) return false
        latestSelect(sessions[Math.floorMod(current+step,sessions.size)].id)
        return true
    }
    LaunchedEffect(selectedId,sessionIds) {
        if(sessions.isNotEmpty() && !pager.isScrollInProgress) {
            val destination=selectedIndex+if(looping) 1 else 0
            if(looping && (pager.currentPage==0 || pager.currentPage==sessions.size+1)) pager.scrollToPage(destination)
            else if(logicalPage(pager.currentPage)!=selectedIndex) pager.animateScrollToPage(destination)
        }
    }
    LaunchedEffect(pager,sessions,enabled) {
        // Sentinel pages let either edge wrap naturally. Rebase invisibly after
        // settling; distinct logical indices prevent a duplicate navigation.
        snapshotFlow {pager.settledPage}.map {logicalPage(it)}.distinctUntilChanged().drop(1).collect {index->
            if(looping && (pager.settledPage==0 || pager.settledPage==sessions.size+1)) pager.scrollToPage(index+1)
            if(enabled && sessions.getOrNull(index)?.id!=latestSelected) sessions.getOrNull(index)?.let {latestSelect(it.id)}
        }
    }
    val full: @Composable ()->Unit={SessionHeaderRow(Modifier.heightIn(min=44.dp),topCutout,{if(!expanded) menu()}) {
        if(!expanded) {
            if(onBack!=null) {
                val dark=scheme.surface.luminance()<=.5f
                Box(
                    Modifier
                        .padding(start=10.dp)
                        .size(36.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(scheme.onSurface.copy(alpha=if(dark) 0.10f else 0.06f))
                        .border(0.5.dp,scheme.onSurface.copy(alpha=if(dark) 0.14f else 0.10f),androidx.compose.foundation.shape.CircleShape)
                        .clickable(role=Role.Button,onClick=onBack)
                        .semantics {contentDescription="Workspace home"},
                    contentAlignment=Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.CHEVRON,Modifier.size(16.dp).graphicsLayer {rotationZ=90f},scheme.onSurface)
                }
                Spacer(Modifier.width(8.dp))
            }
            val effectiveIconSlot=if(onBack!=null) 42.dp else iconSlotWidth
            Box(Modifier.width(effectiveIconSlot).height(36.dp).clipToBounds().semantics(mergeDescendants=true) {
                contentDescription="Session program icon";stateDescription=if(working) "Working" else "Idle"
                if(enabled && looping) customActions=listOf(CustomAccessibilityAction("Next session") {selectNeighbour(1)},CustomAccessibilityAction("Previous session") {selectNeighbour(-1)})
            }.combinedClickable(role=Role.Button,
                onClickLabel=if(onPanes!=null) "Open panes" else if(onTabOverview!=null) "Tab overview" else "Open session drawer",
                onLongClick=onLast,
                onClick={onPanes?.invoke() ?: onTabOverview?.invoke() ?: onSessions()},
            ).pointerInput(enabled,sessionIds,selectedId) {
                if(enabled && looping) {
                    var distance=Offset.Zero
                    detectDragGestures(onDragStart={distance=Offset.Zero;iconAnimation?.cancel();iconDragY=iconSettle.value;iconDragging=true},
                        onDragCancel={distance=Offset.Zero;settleIcon()},
                        onDrag={change,amount->change.consume();distance+=amount;iconDragY=distance.y.coerceIn(-iconTravel,iconTravel)},
                        onDragEnd={settleIcon();if(abs(distance.y)>=iconSwipeDistance && abs(distance.y)>abs(distance.x)*1.5f) selectNeighbour(if(distance.y<0) 1 else -1)})
                }
            },contentAlignment=Alignment.Center) {
                Box(Modifier.offset(x=if(onBack!=null) 0.dp else 2.dp).graphicsLayer {
                    val y=if(iconDragging) iconDragY else iconSettle.value
                    val progress=(abs(y)/iconTravel).coerceIn(0f,1f)
                    translationY=y;scaleX=1f-.06f*progress;scaleY=scaleX;alpha=1f-.25f*progress
                }) {ProgramStack(programs,paneIndex,framed=true,fixedSlot=true)}
            }
            Spacer(Modifier.width(if(onBack!=null) 8.dp else 9.dp))
        }
        val unifiedOverviewTap=!expanded && onBack!=null && onTabOverview!=null
        val splitHeaderTap=!expanded && onBack==null && onTabOverview!=null
        Column(Modifier.weight(1f).padding(top=4.dp,bottom=4.dp,start=if(expanded) 9.dp else 0.dp).then(
            when {
                expanded || splitHeaderTap -> Modifier
                unifiedOverviewTap -> Modifier.combinedClickable(role=Role.Button,onClickLabel="Tab overview",onLongClick=onLast,onClick={onTabOverview?.invoke()})
                else -> Modifier.combinedClickable(role=Role.Button,onClickLabel="Open session drawer",onLongClick=onLast,onClick=onSessions)
            },
        ),verticalArrangement=Arrangement.Center) {
            if(!expanded) {
                val showDir=directory.isNotBlank() && !paneTitle.contains(directory,ignoreCase=true)
                val headerText=if(showDir) androidx.compose.ui.text.buildAnnotatedString {
                    append(paneTitle)
                    append("  ")
                    pushStyle(androidx.compose.ui.text.SpanStyle(
                        color=scheme.onSurfaceVariant.copy(alpha=0.78f),
                        fontWeight=FontWeight.Normal,
                    ))
                    append(directory)
                    pop()
                } else androidx.compose.ui.text.AnnotatedString(paneTitle)
                Text(headerText,style=headingStyle,maxLines=1,
                    overflow=TextOverflow.Ellipsis,modifier=Modifier.fillMaxWidth().height(titleHeight)
                        .then(if(splitHeaderTap) Modifier.combinedClickable(role=Role.Button,onClickLabel="Tab overview",onLongClick=onLast,onClick={onTabOverview?.invoke()}) else Modifier)
                        .layout {measurable,constraints->
                        // Fallback/emoji metrics must not move the ordinary title text.
                        val text=measurable.measure(constraints.copy(minHeight=0,maxHeight=Constraints.Infinity))
                        layout(text.width,constraints.maxHeight,mapOf(FirstBaseline to titleBaseline)) {
                            text.placeRelative(0,titleBaseline-text[FirstBaseline])
                        }
                    })
            }
            BoxWithConstraints(Modifier.fillMaxWidth().height(if(expanded) 42.dp else sessionHeight)
                .then(if(splitHeaderTap) Modifier.combinedClickable(role=Role.Button,onClickLabel="Open session drawer",onLongClick=onLast,onClick=onSessions) else Modifier)) {
                val pageWidth=if(expanded) 160.dp else maxWidth.coerceAtLeast(40.dp)
                val pagePadding=if(expanded) ((maxWidth-pageWidth)/2).coerceAtLeast(0.dp) else 0.dp
                Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    HorizontalPager(pager,Modifier.fillMaxWidth().height(if(expanded) 32.dp else sessionHeight).semantics {contentDescription="Session strip"},userScrollEnabled=enabled && sessions.size>1,
                        pageSize=PageSize.Fixed(pageWidth),contentPadding=PaddingValues(horizontal=pagePadding),pageSpacing=6.dp,key={"$it:${sessions.getOrNull(logicalPage(it))?.id.orEmpty()}"}) { page ->
                        val item=sessions.getOrNull(logicalPage(page))
                        val active=item?.id==selectedId
                        Row(Modifier.requiredWidth(pageWidth).fillMaxHeight().clip(RoundedCornerShape(19.dp))
                            .border(1.dp,if(expanded && active) MaterialTheme.colorScheme.primary.copy(alpha=.5f) else Color.Transparent,RoundedCornerShape(19.dp))
                            .padding(horizontal=if(expanded) 9.dp else 0.dp).graphicsLayer { alpha=if(active || sessions.isEmpty()) 1f else .38f }
                            .then(if(expanded || (!active && item!=null)) Modifier.combinedClickable(
                                onClick={if(active || item==null) onSessions() else onSelect(item.id)},onLongClick=onLast) else Modifier)
                            .semantics { contentDescription=if(active || item==null) "Switch session" else "Session ${item.label}" },
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(if(expanded) 6.dp else 4.dp)) {
                            val serverIcon=serverIcons[item?.id] ?: ServerIcon.GLOBE
                            ServerGlyph(serverIcon,Modifier.size(if(expanded) 14.dp else 12.dp).semantics {
                                contentDescription=serverIcon.label
                                if(active || item==null) stateDescription=connectionStatus
                            },color=if(active || item==null) connectionTint else scheme.onSurfaceVariant)
                            val style=if(expanded) contextStyle.copy(fontSize=12.sp,lineHeight=16.sp,
                                fontWeight=FontWeight.Bold,color=scheme.onSurface) else contextStyle
                            HeaderContextLine(item?.label ?: if(connected) "Sessions" else "Connect",
                                directory=directory.takeIf {active && !expanded}.orEmpty(),style=style,modifier=Modifier.weight(1f,fill=false))
                            if((splitHeaderTap || unifiedOverviewTap) && (active || item==null)) {
                                ChromeSymbol(ChromeIcon.CHEVRON,Modifier.size(10.dp),scheme.onSurfaceVariant.copy(alpha=.7f))
                            }
                        }
                    }
                    if(expanded && sessions.size>1) PositionDots(logicalPage(pager.currentPage),sessions.size,Modifier.height(5.dp))
                }
            }
        }
    }}
    val compact: @Composable ()->Unit={
        val frost=headerHaze?.let {Modifier.paneFrost(it,RectangleShape,edge=false,opacity=.66f,blur=16.dp)} ?: Modifier
        SessionHeaderRow(frost.testTag("Compact session header"),topCutout,menu) {
            val session=sessions.getOrNull(selectedIndex)?.label.orEmpty()
            val serverIcon=serverIcons[selectedId] ?: ServerIcon.GLOBE
            Row(Modifier.weight(1f).heightIn(min=36.dp).padding(start=9.dp).combinedClickable(role=Role.Button,
                onClickLabel="Open session drawer",onLongClick=onLast,onClick=onSessions),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                ServerGlyph(serverIcon,Modifier.size(14.dp).semantics {
                    contentDescription=serverIcon.label
                    stateDescription=connectionStatus
                },color=connectionTint)
                HeaderContextLine(session,directory,contextStyle,Modifier.weight(1f),title=paneTitle,titleStyle=headingStyle)
            }
        }
    }
    val divider=scheme.outlineVariant.copy(alpha=.65f)
    Box(modifier.fillMaxWidth().drawWithContent {
        drawContent()
        val stroke=.5.dp.toPx()
        val y=size.height-stroke/2
        drawLine(divider,Offset(0f,y),Offset(size.width,y),strokeWidth=stroke)
    }) {
        when {
            expanded->full()
            collapseForIme!=null->KeyboardCollapsingHeader(collapseForIme,WindowInsets.navigationBars,onHeaderHeightSaved,
                onHeaderOverlap,if(alwaysCompact) null else full,compact)
            alwaysCompact->compact()
            else->full()
        }
    }
}

// Share one clock across tabs and Activity rows. Only active lifecycle collectors keep it running.
private val workingPhase by lazy {
    flow {
        val start=SystemClock.uptimeMillis()
        while(true) {
            emit(((SystemClock.uptimeMillis()-start)%1200L)/1200f)
            delay(50L)
        }
    }.stateIn(CoroutineScope(Dispatchers.Main.immediate),SharingStarted.WhileSubscribed(replayExpirationMillis=0L),0f)
}

/** Call only for visible busy programs. Read the phase during drawing. */
@Composable internal fun rememberWorkingPhase(working: Boolean): State<Float> {
    if(!working) return remember {mutableFloatStateOf(0f)}
    return workingPhase.collectAsStateWithLifecycle()
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable internal fun TerminalControlButton(controlled: Boolean,enabled: Boolean,onClick: ()->Unit) {
    val label=if(controlled) "Release terminal control" else "Take terminal control"
    androidx.compose.material3.TooltipBox(
        positionProvider=androidx.compose.material3.TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip={PlainTooltip {Text(if(controlled) "Release control" else "Take control")}},
        state=androidx.compose.material3.rememberTooltipState()) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp))
            .border(1.dp,MaterialTheme.colorScheme.primary.copy(alpha=if(enabled) .45f else .15f),RoundedCornerShape(16.dp))
            .background(if(controlled) MaterialTheme.colorScheme.primary else Color.Transparent)
            .semantics {contentDescription=label;selected=controlled}
            .clickable(enabled=enabled,role=Role.Button,onClick=onClick),contentAlignment=Alignment.Center) {
            ChromeSymbol(ChromeIcon.POINTER,Modifier.size(16.dp),
                (if(controlled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary).copy(alpha=if(enabled) 1f else .4f))
        }
    }
}

@Composable internal fun PositionDots(index: Int,count: Int,modifier: Modifier=Modifier) {
    val first=(index-3).coerceIn(0,(count-7).coerceAtLeast(0))
    Row(modifier,horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
        repeat(minOf(count,7)) { offset ->
            val active=first+offset==index
            Box(Modifier.size(if(active) 15.dp else 5.dp,5.dp).background(
                if(active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.35f),RoundedCornerShape(3.dp)))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun TerminalTabs(windows: List<WindowItem>,selectedId: String,enabled: Boolean,
    onSelect: (String)->Unit,panePrograms: (WindowItem)->List<ProgramIdentity>,selectedPane: (WindowItem)->Int,paneTitle: (WindowItem,Int)->String={_,_->""},paneWorking: (WindowItem)->Boolean={false},onClose: (WindowItem)->Unit={},onMove: (String,String?)->Boolean={_,_->false},reorderKey: String="",animateWorking: Boolean=true,contentReady: Boolean=true,paneProgress: (WindowItem)->TerminalProgress?={null},tabAttention: (WindowItem)->Int={0},bellWindows: Set<String> = emptySet(),manualUnreadWindows: Set<String> = emptySet(),onToggleUnread: ((WindowItem)->Unit)?=null,floatingPill: Boolean=false,onNewTab: (() -> Unit)?=null,actions: @Composable ()->Unit) {
    val newTab=if(floatingPill || currentTabWidth().first!=TabWidthClass.NARROW) onNewTab else null
    val colors=MaterialTheme.colorScheme
    val dark=colors.surface.luminance()<=.5f
    val markerHeight=if(floatingPill) 2.5.dp else 3.dp
    val markerBottom=if(floatingPill) 2.dp else 5.dp
    val markerSpace=if(floatingPill) 0.dp else markerHeight+markerBottom
    val pillBg=colors.surfaceContainerHigh.copy(alpha=if(dark) 0.82f else 0.92f)
    val pillBorder=colors.onSurface.copy(alpha=if(dark) 0.14f else 0.10f)
    val newTabButton: @Composable ()->Unit = {
        newTab?.let {onClick->
            if(floatingPill) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(pillBg)
                        .border(0.75.dp,pillBorder,androidx.compose.foundation.shape.CircleShape)
                        .clickable(enabled=enabled,role=Role.Button,onClick=onClick)
                        .semantics {contentDescription="New tab"},
                    contentAlignment=Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.ADD,Modifier.size(16.dp),if(enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha=0.4f))
                }
            } else {
                Box(Modifier.fillMaxHeight().padding(bottom=markerHeight),contentAlignment=Alignment.Center) {
                    ChromeButton(ChromeIcon.ADD,"New tab",enabled=enabled,onClick=onClick)
                }
            }
        }
    }
    val divider=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.65f)
    val strip=if(floatingPill) {
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal=10.dp,vertical=4.dp)
    } else {
        Modifier.fillMaxWidth().height(45.dp).drawWithContent {
            drawContent()
            val stroke=.5.dp.toPx()
            drawLine(divider,Offset(0f,stroke/2),Offset(size.width,stroke/2),strokeWidth=stroke)
        }.padding(start=11.dp,end=6.dp)
    }
    var revealed by remember(reorderKey) {mutableStateOf(false)}
    LaunchedEffect(reorderKey,contentReady) {if(contentReady) revealed=true}
    if(!contentReady && !revealed) {
        // Reserve the dock's normal bounds so first-load metadata cannot resize the terminal.
        Row(strip,verticalAlignment=Alignment.CenterVertically) {
            newTabButton()
            Spacer(Modifier.weight(1f).fillMaxHeight())
            actions()
        }
        return
    }
    val list=rememberLazyListState()
    val drag=remember(reorderKey) {TabDrag()}
    var menuId by remember(reorderKey) {mutableStateOf<String?>(null)}
    val ids=windows.map {it.id}
    val currentWindows by rememberUpdatedState(windows)
    val move by rememberUpdatedState(onMove)
    val haptic=LocalHapticFeedback.current
    val sign=if(LocalLayoutDirection.current==LayoutDirection.Rtl) -1f else 1f
    val edge=with(LocalDensity.current) {36.dp.toPx()}
    val speed=with(LocalDensity.current) {420.dp.toPx()}
    val index=windows.indexOfFirst {it.id==selectedId}
    val measurer=rememberTextMeasurer()
    val textDensity=LocalDensity.current
    val labels=windows.mapIndexed {i,w->
        val pane=selectedPane(w)
        val program=panePrograms(w).getOrNull(pane) ?: ProgramIdentity.Loading
        program.tabTitle(w.label,w.blocks.getOrNull(pane)?.label.orEmpty(),i+1,paneTitle(w,pane))
    }
    val contentWidths=remember(labels,index,measurer,textDensity) {
        val chrome=with(textDensity) {36.dp.roundToPx()+2*6.dp.roundToPx()+2.dp.roundToPx()}
        labels.mapIndexed {i,title->
            val style=androidx.compose.ui.text.TextStyle(fontSize=12.sp,lineHeight=18.sp,letterSpacing=0.sp,
                fontWeight=if(i==index) FontWeight.Bold else FontWeight.Normal,
                platformStyle=androidx.compose.ui.text.PlatformTextStyle(includeFontPadding=false))
            (chrome+measurer.measure(title,style,maxLines=1,softWrap=false).size.width)/textDensity.density
        }
    }
    // Remote changes cancel a local gesture; animated titles do not.
    LaunchedEffect(ids,enabled) {drag.cancel();menuId=null}
    LaunchedEffect(drag.id) {
        var previous=withFrameNanos {it}
        while(drag.id!=null) {
            val now=withFrameNanos {it}
            val dt=((now-previous)/1_000_000_000f).coerceAtMost(.05f);previous=now
            if(!drag.moved) continue
            val end=list.layoutInfo.viewportEndOffset.toFloat()
            val velocity=when {
                drag.pointer<edge -> -((edge-drag.pointer)/edge).coerceIn(0f,1f)
                drag.pointer>end-edge -> ((drag.pointer-end+edge)/edge).coerceIn(0f,1f)
                else -> 0f
            }
            if(velocity!=0f) {list.scrollBy(velocity*speed*dt);drag.cross(velocity,list)}
        }
    }
    if(floatingPill) {
        // Rex iOS style: true screen-centered compact floating glass capsule hugging its icon tabs,
        // shifting left only if many tabs would collide with the trailing action buttons.
        Layout(
            contents=listOf(
                {
                    Row(
                        verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(8.dp),
                    ) {
                        BoxWithConstraints(
                            Modifier
                                .weight(1f,fill=false)
                                .widthIn(max=280.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(pillBg)
                                .border(0.75.dp,pillBorder,RoundedCornerShape(999.dp))
                                .padding(horizontal=4.dp,vertical=3.dp),
                        ) {
                        LaunchedEffect(selectedId,reorderKey,index,maxWidth) {
                            if(index>=0 && drag.id==null) list.animateScrollToItem(index)
                        }
                        LazyRow(
                            Modifier.wrapContentWidth().fillMaxHeight().clipToBounds().semantics {contentDescription="Tabs"}
                                .pointerInput(enabled,reorderKey,ids,sign) {
                                    if(enabled) detectTabDrag(
                                        start={point->
                                            val x=if(sign>0) point.x else size.width-point.x
                                            val started=drag.start(currentWindows.map {it.id},list,x)
                                            if(started) {menuId=null;haptic.performHapticFeedback(HapticFeedbackType.LongPress)}
                                            started
                                        },
                                        move={amount->drag.move(amount.x*sign,viewConfiguration.touchSlop,list)},
                                        cancel={drag.cancel()},
                                        end={
                                            val id=drag.id
                                            if(id!=null) {
                                                if(drag.changed()) {val i=drag.order.indexOf(id);move(id,drag.order.getOrNull(i+1))}
                                                else if(!drag.moved) menuId=id
                                            }
                                            drag.cancel()
                                        },
                                    )
                                },
                            state=list,
                            verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(2.dp),
                        ) {
                            itemsIndexed(windows,key={_,w->w.id}) {i,w->
                                val windowIndex by rememberUpdatedState(i)
                                fun moveBy(delta: Int): Boolean {
                                    val target=windowIndex+delta
                                    if(target !in windows.indices) return false
                                    val reordered=ids.toMutableList().apply {removeAt(windowIndex);add(target,w.id)}
                                    return onMove(w.id,reordered.getOrNull(target+1))
                                }
                                val leftLabel=if(sign>0) "Move left" else "Move right"
                                val rightLabel=if(sign>0) "Move right" else "Move left"
                                val active=w.id==selectedId
                                val unread=tabAttention(w)
                                val progress=paneProgress(w)
                                val indicatorColor=terminalProgressColor(progress)
                                val busy=paneWorking(w) || progress?.busy==true
                                val breathe=active && animateWorking && if(progress!=null) progress.busy && progress.percent==null else busy
                                val workPhase=rememberWorkingPhase(breathe)
                                val programs=panePrograms(w)
                                val pane=selectedPane(w)
                                val program=programs.getOrNull(pane) ?: ProgramIdentity.Loading
                                val title=program.tabTitle(w.label,w.blocks.getOrNull(pane)?.label.orEmpty(),i+1,paneTitle(w,pane))
                                val iconInset=(36.dp-programStackPaintedWidth(programs.size))/2
                                val tabBg=when {
                                    drag.id==w.id && drag.moved -> MaterialTheme.colorScheme.surfaceVariant
                                    active -> colors.onSurface.copy(alpha=if(dark) 0.16f else 0.10f)
                                    else -> Color.Transparent
                                }
                                Box(Modifier.animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=if(drag.id==w.id) null else androidx.compose.animation.core.spring())
                                    .zIndex(if(drag.id==w.id) 1f else 0f)
                                    .graphicsLayer {translationX=drag.translation(w.id,list)*sign}) {
                                    Box(
                                        Modifier
                                            .height(34.dp)
                                            .width(42.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(tabBg)
                                            .drawWithContent {
                                                drawContent()
                                                if(active && (progress!=null || breathe)) {
                                                    val pad=10.dp.toPx()
                                                    val bar=Size((size.width-pad*2).coerceAtLeast(0f),markerHeight.toPx())
                                                    val origin=Offset(pad,size.height-bar.height-markerBottom.toPx())
                                                    val brightness=if(breathe) workingBarBrightness(workPhase.value) else 1f
                                                    drawTabMarker(indicatorColor,origin,bar,progress?.percent,brightness)
                                                }
                                            }
                                            .semantics(mergeDescendants=true) {contentDescription="Tab $title, ${program.label}"+(progress?.let {", ${it.description}"} ?: if(busy) ", working" else "")}
                                            .semantics {
                                                selected=active
                                                if(unread>0) stateDescription="$unread new activity items"
                                                if(enabled) {
                                                    onLongClick("Tab options") {menuId=w.id;true}
                                                    customActions=buildList {
                                                        if(windowIndex>0) add(CustomAccessibilityAction(leftLabel) {moveBy(-1)})
                                                        if(windowIndex<windows.lastIndex) add(CustomAccessibilityAction(rightLabel) {moveBy(1)})
                                                    }
                                                }
                                            }
                                            .clickable(enabled=enabled,role=Role.Tab,onClick={onSelect(w.id)}),
                                        contentAlignment=Alignment.Center,
                                    ) {
                                        Box(Modifier.semantics {testTag="Tab program icon ${w.id}"}) {
                                            ProgramStack(programs,pane,fixedSlot=true)
                                            if(unread>0 || w.id in manualUnreadWindows) {
                                                Box(Modifier.offset(x=32.dp-iconInset,y=(-.5).dp).size(8.dp)
                                                    .border(1.5.dp,MaterialTheme.colorScheme.background,androidx.compose.foundation.shape.CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary,androidx.compose.foundation.shape.CircleShape)
                                                    .semantics {testTag="Tab unread dot ${w.id}"})
                                            } else if(w.id in bellWindows) {
                                                Box(Modifier.offset(x=28.dp-iconInset,y=(-2).dp).size(13.dp)
                                                    .background(MaterialTheme.colorScheme.primaryContainer,androidx.compose.foundation.shape.CircleShape)
                                                    .border(1.dp,MaterialTheme.colorScheme.background,androidx.compose.foundation.shape.CircleShape),
                                                    contentAlignment=Alignment.Center) {
                                                    ChromeSymbol(ChromeIcon.BELL,Modifier.size(9.dp),MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                    androidx.compose.material3.DropdownMenu(menuId==w.id,{menuId=null},containerColor=MaterialTheme.colorScheme.surface,tonalElevation=0.dp) {
                                        TerminalMenuItem(leftLabel,ChromeIcon.LEFT,enabled=enabled && windowIndex>0,onClick={menuId=null;moveBy(-1)})
                                        TerminalMenuItem(rightLabel,ChromeIcon.RIGHT,enabled=enabled && windowIndex<windows.lastIndex,onClick={menuId=null;moveBy(1)})
                                        if(onToggleUnread!=null) {
                                            val marked=w.id in manualUnreadWindows
                                            TerminalMenuItem(if(marked) "Mark as read" else "Mark as unread",ChromeIcon.EYE,enabled=enabled,onClick={menuId=null;onToggleUnread(w)})
                                        }
                                        TerminalMenuItem("Close tab",ChromeIcon.CLOSE,enabled=enabled,onClick={menuId=null;onClose(w)})
                                    }
                                }
                            }
                        }
                    }
                    newTabButton()
                }
            },
            {
                Row(verticalAlignment=Alignment.CenterVertically) { actions() }
            },
        ),
        modifier=strip,
    ) { children, constraints ->
        val gap=8.dp.roundToPx()
        val trailing=children[1].single().measure(constraints.copy(minWidth=0,minHeight=0))
        val centerMaxWidth=(constraints.maxWidth-trailing.width-gap).coerceAtLeast(0)
        val center=children[0].single().measure(constraints.copy(minWidth=0,maxWidth=centerMaxWidth,minHeight=0))
        val width=constraints.maxWidth
        val height=maxOf(center.height,trailing.height).coerceIn(constraints.minHeight,constraints.maxHeight)
        val centerX=((width-center.width)/2).coerceAtMost(width-trailing.width-gap-center.width).coerceAtLeast(0)
        layout(width,height) {
            center.placeRelative(centerX,(height-center.height)/2)
            trailing.placeRelative(width-trailing.width,(height-trailing.height)/2)
        }
    }
    } else Row(strip,verticalAlignment=Alignment.CenterVertically) {
        newTabButton()
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val density=LocalDensity.current.density
            val widths=remember(maxWidth,contentWidths,index,density) {tabWidths(maxWidth.value,contentWidths,index,density)}
            LaunchedEffect(selectedId,reorderKey,index,widths,maxWidth) {
                if(index>=0 && drag.id==null) list.animateScrollToItem(index)
            }
            LazyRow(Modifier.fillMaxSize().clipToBounds().semantics {contentDescription="Tabs"}
                .pointerInput(enabled,reorderKey,ids,sign) {
                    if(enabled) detectTabDrag(
                        start={point->
                            val x=if(sign>0) point.x else size.width-point.x
                            val started=drag.start(currentWindows.map {it.id},list,x)
                            if(started) {menuId=null;haptic.performHapticFeedback(HapticFeedbackType.LongPress)}
                            started
                        },
                        move={amount->drag.move(amount.x*sign,viewConfiguration.touchSlop,list)},
                        cancel={drag.cancel()},
                        end={
                            val id=drag.id
                            if(id!=null) {
                                if(drag.changed()) {val i=drag.order.indexOf(id);move(id,drag.order.getOrNull(i+1))}
                                else if(!drag.moved) menuId=id
                            }
                            drag.cancel()
                        })
                },state=list,userScrollEnabled=drag.id==null,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(TAB_GAP_DP.dp)) {
                val displayed=if(drag.id==null) windows else drag.order.mapNotNull {id->windows.firstOrNull {it.id==id}}
                itemsIndexed(displayed,key={_,w->w.id}) {i,w ->
                    val windowIndex=windows.indexOfFirst {it.id==w.id}
                    fun moveBy(delta: Int): Boolean {
                        val target=windowIndex+delta
                        if(target !in windows.indices) return false
                        val reordered=ids.toMutableList().apply {removeAt(windowIndex);add(target,w.id)}
                        return onMove(w.id,reordered.getOrNull(target+1))
                    }
                    val leftLabel=if(sign>0) "Move left" else "Move right"
                    val rightLabel=if(sign>0) "Move right" else "Move left"
                    val active=w.id==selectedId
                    val allocation=widths[windowIndex]
                    val width=allocation.width.dp
                    val showTitle=allocation.showTitle
                    val unread=tabAttention(w)
                    val progress=paneProgress(w)
                    val indicatorColor=terminalProgressColor(progress)
                    val busy=paneWorking(w) || progress?.busy==true
                    val breathe=active && animateWorking && if(progress!=null) progress.busy && progress.percent==null else busy
                    val workPhase=rememberWorkingPhase(breathe)
                    val programs=panePrograms(w)
                    val pane=selectedPane(w)
                    val program=programs.getOrNull(pane) ?: ProgramIdentity.Loading
                    val title=program.tabTitle(w.label,w.blocks.getOrNull(pane)?.label.orEmpty(),i+1,paneTitle(w,pane))
                    val iconInset=(36.dp-programStackPaintedWidth(programs.size))/2
                    Box(Modifier.animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=if(drag.id==w.id) null else androidx.compose.animation.core.spring())
                        .zIndex(if(drag.id==w.id) 1f else 0f)
                        .graphicsLayer {translationX=drag.translation(w.id,list)*sign}) {
                    val tabHeight=if(floatingPill) 34.dp else 45.dp
                    val tabWidth=if(floatingPill && showTitle) width+14.dp else width
                    val tabBg=when {
                        drag.id==w.id && drag.moved -> MaterialTheme.colorScheme.surfaceVariant
                        floatingPill && active -> colors.onSurface.copy(alpha=if(dark) 0.16f else 0.10f)
                        else -> Color.Transparent
                    }
                    Column(Modifier.height(tabHeight).width(tabWidth)
                        .then(if(floatingPill) Modifier.clip(RoundedCornerShape(999.dp)) else Modifier.clipToBounds())
                        .drawWithContent {
                            drawContent()
                            if(active && (!floatingPill || progress!=null || breathe)) {
                                val end=if(floatingPill) 10.dp.toPx() else 5.dp.toPx()
                                // A label makes the slot's invisible leading padding asymmetric.
                                val start=end+if(showTitle && !floatingPill) iconInset.toPx() else 0f
                                val bar=Size((size.width-start-end).coerceAtLeast(0f),markerHeight.toPx())
                                val origin=Offset(if(layoutDirection==LayoutDirection.Ltr) start else end,
                                    size.height-bar.height-markerBottom.toPx())
                                val brightness=if(breathe) workingBarBrightness(workPhase.value) else 1f
                                drawTabMarker(indicatorColor,origin,bar,progress?.percent,brightness)
                            }
                        }
                        .background(tabBg)
                        .semantics(mergeDescendants=true) {contentDescription="Tab $title, ${program.label}"+(progress?.let {", ${it.description}"} ?: if(busy) ", working" else "")}
                        .semantics {
                            selected=active
                            if(unread>0) stateDescription="$unread new activity items"
                            if(enabled) {
                                onLongClick("Tab options") {menuId=w.id;true}
                                customActions=buildList {
                                    if(windowIndex>0) add(CustomAccessibilityAction(leftLabel) {moveBy(-1)})
                                    if(windowIndex<windows.lastIndex) add(CustomAccessibilityAction(rightLabel) {moveBy(1)})
                                }
                            }
                        }
                        .clickable(enabled=enabled,role=Role.Tab,onClick={onSelect(w.id)}),horizontalAlignment=Alignment.CenterHorizontally) {
                        Row(Modifier.weight(1f).fillMaxWidth().padding(
                            start=if(floatingPill) 8.dp else 6.dp,
                            end=if(floatingPill && showTitle) 14.dp else if(floatingPill) 8.dp else 6.dp,
                        ),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(if(floatingPill && showTitle) 4.dp else 2.dp,Alignment.CenterHorizontally)) {
                            Box(Modifier.semantics {testTag="Tab program icon ${w.id}"}) {
                                ProgramStack(programs,pane,fixedSlot=true)
                                if(unread>0 || w.id in manualUnreadWindows) {
                                    Box(Modifier.offset(x=32.dp-iconInset,y=(-.5).dp).size(8.dp)
                                        .border(1.5.dp,MaterialTheme.colorScheme.background,androidx.compose.foundation.shape.CircleShape)
                                        .background(MaterialTheme.colorScheme.primary,androidx.compose.foundation.shape.CircleShape)
                                        .semantics {testTag="Tab unread dot ${w.id}"})
                                } else if(w.id in bellWindows) {
                                    Box(Modifier.offset(x=28.dp-iconInset,y=(-2).dp).size(13.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer,androidx.compose.foundation.shape.CircleShape)
                                        .border(1.dp,MaterialTheme.colorScheme.background,androidx.compose.foundation.shape.CircleShape),
                                        contentAlignment=Alignment.Center) {
                                        ChromeSymbol(ChromeIcon.BELL,Modifier.size(9.dp),MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            if(showTitle) Text(title,Modifier.weight(1f,fill=false),fontSize=12.sp,lineHeight=18.sp,
                                style=androidx.compose.ui.text.TextStyle(platformStyle=androidx.compose.ui.text.PlatformTextStyle(includeFontPadding=false)),fontWeight=if(active) FontWeight.Bold else FontWeight.Normal,
                                color=if(active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines=1,overflow=TextOverflow.Ellipsis,letterSpacing=0.sp)
                        }
                        Spacer(Modifier.height(markerSpace))
                    }
                    androidx.compose.material3.DropdownMenu(menuId==w.id,{menuId=null},containerColor=MaterialTheme.colorScheme.surface,tonalElevation=0.dp) {
                        TerminalMenuItem(leftLabel,ChromeIcon.LEFT,enabled=enabled && windowIndex>0,onClick={menuId=null;moveBy(-1)})
                        TerminalMenuItem(rightLabel,ChromeIcon.RIGHT,enabled=enabled && windowIndex<windows.lastIndex,onClick={menuId=null;moveBy(1)})
                        if(onToggleUnread!=null) {
                            val marked=w.id in manualUnreadWindows
                            TerminalMenuItem(if(marked) "Mark as read" else "Mark as unread",ChromeIcon.EYE,enabled=enabled,onClick={menuId=null;onToggleUnread(w)})
                        }
                        TerminalMenuItem("Close tab",ChromeIcon.CLOSE,enabled=enabled,onClick={menuId=null;onClose(w)})
                    }
                    }
                }
            }
        }
        actions()
    }
}

/**
 * Rex iOS-style centered floating glass pane switcher for the active tab.
 * When the active tab has 1 pane, renders only the centered (+) split button;
 * when it has 2+ panes, renders the compact icon pill alongside (+).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun FloatingPanePill(
    panes: List<BlockItem>,
    selectedId: String,
    enabled: Boolean,
    programs: Map<String,ProgramIdentity>,
    titles: Map<String,String>,
    workingBlocks: Set<String>,
    progress: Map<String,TerminalProgress>,
    unreadPanes: Map<String,Int>,
    animateWorking: Boolean,
    onSelect: (String)->Unit,
    onSplit: (PaneSplit,String)->Unit,
    onClose: (BlockItem)->Unit,
) {
    val colors=MaterialTheme.colorScheme
    val dark=colors.surface.luminance()<=.5f
    val pillBg=colors.surfaceContainerHigh.copy(alpha=if(dark) 0.84f else 0.92f)
    val pillBorder=colors.onSurface.copy(alpha=if(dark) 0.14f else 0.10f)
    val list=rememberLazyListState()
    val index=panes.indexOfFirst {it.id==selectedId}
    var menuId by remember {mutableStateOf<String?>(null)}
    val markerHeight=2.dp
    val markerBottom=2.dp

    val latestSelect by rememberUpdatedState(onSelect)
    val latestPanes by rememberUpdatedState(panes)
    val latestSelectedId by rememberUpdatedState(selectedId)

    LaunchedEffect(selectedId,index) {
        if(index>=0 && panes.size>1) list.animateScrollToItem(index)
    }

    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal=12.dp,vertical=4.dp)
            .height(38.dp)
            .pointerInput(enabled) {
                if(!enabled) return@pointerInput
                val threshold=28.dp.toPx()
                var total=0f
                var switched=false
                detectHorizontalDragGestures(
                    onDragStart={total=0f;switched=false},
                    onHorizontalDrag={change,dragAmount->
                        val current=latestPanes
                        if(current.size>1 && !list.canScrollForward && !list.canScrollBackward) {
                            change.consume()
                            total+=dragAmount
                            if(!switched && abs(total)>=threshold) {
                                val curIdx=current.indexOfFirst {it.id==latestSelectedId}.coerceAtLeast(0)
                                val step=if(total<0f) 1 else -1
                                val next=current[Math.floorMod(curIdx+step,current.size)]
                                switched=true
                                latestSelect(next.id)
                            }
                        }
                    },
                    onDragEnd={total=0f;switched=false},
                    onDragCancel={total=0f;switched=false},
                )
            },
        contentAlignment=Alignment.Center,
    ) {
        Row(
            verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp),
        ) {
            if(panes.size>1) {
                Box(
                    Modifier
                        .widthIn(max=280.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                        .border(0.75.dp,pillBorder,RoundedCornerShape(999.dp))
                        .padding(horizontal=4.dp,vertical=3.dp),
                ) {
                    LazyRow(
                        Modifier.wrapContentWidth().fillMaxHeight().clipToBounds().semantics {contentDescription="Panes"},
                        state=list,
                        verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(panes,key={_,p->p.id}) {i,pane->
                            val active=pane.id==selectedId
                            val program=programs[pane.id] ?: ProgramIdentity.Loading
                            val title=program.paneTitle(pane.label,titles[pane.id].orEmpty()).ifBlank {"Pane ${i+1}"}
                            val paneProgress=progress[pane.id]
                            val indicatorColor=terminalProgressColor(paneProgress)
                            val busy=pane.id in workingBlocks || paneProgress?.busy==true
                            val breathe=active && animateWorking && if(paneProgress!=null) paneProgress.busy && paneProgress.percent==null else busy
                            val workPhase=rememberWorkingPhase(breathe)
                            val unread=unreadPanes[pane.id] ?: 0
                            val iconInset=(36.dp-programStackPaintedWidth(1))/2
                            val slotBg=if(active) colors.onSurface.copy(alpha=if(dark) 0.16f else 0.10f) else Color.Transparent

                            Box {
                                Box(
                                    Modifier
                                        .height(32.dp)
                                        .width(42.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(slotBg)
                                        .drawWithContent {
                                            drawContent()
                                            if(active && (paneProgress!=null || breathe)) {
                                                val pad=10.dp.toPx()
                                                val bar=Size((size.width-pad*2).coerceAtLeast(0f),markerHeight.toPx())
                                                val origin=Offset(pad,size.height-bar.height-markerBottom.toPx())
                                                val brightness=if(breathe) workingBarBrightness(workPhase.value) else 1f
                                                drawTabMarker(indicatorColor,origin,bar,paneProgress?.percent,brightness)
                                            }
                                        }
                                        .semantics(mergeDescendants=true) {
                                            contentDescription="Pane $title, ${program.label}"
                                            selected=active
                                            if(unread>0) stateDescription="$unread new activity items"
                                        }
                                        .combinedClickable(
                                            enabled=enabled,
                                            role=Role.Tab,
                                            onLongClickLabel="Pane options",
                                            onLongClick={menuId=pane.id},
                                            onClick={onSelect(pane.id)},
                                        ),
                                    contentAlignment=Alignment.Center,
                                ) {
                                    Box {
                                        ProgramStack(listOf(program),0,fixedSlot=true)
                                        if(unread>0) {
                                            Box(
                                                Modifier
                                                    .offset(x=32.dp-iconInset,y=(-.5).dp)
                                                    .size(8.dp)
                                                    .border(1.5.dp,colors.background,androidx.compose.foundation.shape.CircleShape)
                                                    .background(colors.primary,androidx.compose.foundation.shape.CircleShape),
                                            )
                                        }
                                    }
                                }
                                androidx.compose.material3.DropdownMenu(
                                    expanded=menuId==pane.id,
                                    onDismissRequest={menuId=null},
                                    shape=RoundedCornerShape(18.dp),
                                    containerColor=colors.surface,
                                    tonalElevation=0.dp,
                                ) {
                                    TerminalMenuItem("Split right",ChromeIcon.SPLIT_RIGHT,enabled=enabled) {
                                        menuId=null;onSplit(PaneSplit.RIGHT,pane.id)
                                    }
                                    TerminalMenuItem("Split below",ChromeIcon.SPLIT_BELOW,enabled=enabled) {
                                        menuId=null;onSplit(PaneSplit.BELOW,pane.id)
                                    }
                                    TerminalMenuItem("Close pane",ChromeIcon.CLOSE,enabled=enabled) {
                                        menuId=null;onClose(pane)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val splitTarget=selectedId.ifBlank {panes.firstOrNull()?.id.orEmpty()}
            Box(
                Modifier
                    .size(36.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(pillBg)
                    .border(0.75.dp,pillBorder,androidx.compose.foundation.shape.CircleShape)
                    .clickable(enabled=enabled && splitTarget.isNotBlank(),role=Role.Button) {
                        onSplit(PaneSplit.RIGHT,splitTarget)
                    }
                    .semantics {contentDescription="Split pane"},
                contentAlignment=Alignment.Center,
            ) {
                ChromeSymbol(ChromeIcon.ADD,Modifier.size(18.dp),colors.onSurface.copy(alpha=if(enabled && splitTarget.isNotBlank()) .85f else .3f))
            }
        }
    }
}

internal val activityButtonDiameter=41.dp

@Composable internal fun TerminalActions(enabled: Boolean,activityEnabled: Boolean,
    onActivity: ()->Unit,onSwitcher: ()->Unit,attentionCount: Int=0,vertical: Boolean=false,
    keyboard: (@Composable ()->Unit)?=null) {
    // The icon-only side rail stacks these actions.
    @Composable fun Group(content: @Composable ()->Unit)=
        if(vertical) Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {content()}
        else BoxWithConstraints {
            val buttonCount=if(keyboard==null) 1 else 2
            val spacing=if(constraints.hasBoundedWidth) with(LocalDensity.current) {
                val buttonWidth=36.dp.roundToPx()*buttonCount+activityButtonDiameter.roundToPx()
                ((constraints.maxWidth-buttonWidth)/buttonCount).coerceIn(0,4.dp.roundToPx()).toDp()
            } else 4.dp
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(spacing)) {content()}
        }
    Group {
        if(!vertical) keyboard?.invoke()
        ChromeButton(ChromeIcon.SPLIT,"Tabs and panes",enabled,readable=activityEnabled,onClick=onSwitcher)
        Box(Modifier.size(activityButtonDiameter).testTag("Activity button surface"),contentAlignment=Alignment.Center) {
            Box(Modifier.matchParentSize().clip(RoundedCornerShape(23.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled=activityEnabled,role=Role.Button,onClick=onActivity)
                .semantics {contentDescription="Activity";stateDescription=if(attentionCount>0) "$attentionCount new activity items" else "All activity seen"},contentAlignment=Alignment.Center) {
                ChromeSymbol(ChromeIcon.EYE,color=MaterialTheme.colorScheme.onSurface.copy(alpha=if(activityEnabled) .85f else .3f))
            }
            // Badge the eye glyph, rather than the corner of its larger touch target.
            if(attentionCount>0) Box(Modifier.align(Alignment.Center).offset(x=7.dp,y=(-4).dp).size(9.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(5.dp)).padding(1.dp)
                .background(MaterialTheme.colorScheme.primary,RoundedCornerShape(4.dp)).semantics {testTag="Activity unread dot"})
        }
        if(vertical) keyboard?.invoke()
    }
}

@Composable internal fun TerminalKeyboardButton(controlled: Boolean,enabled: Boolean,keyboardVisible: Boolean,
    readable: Boolean=enabled,inputKey: String="",onPaste: (()->Unit)?=null,onClick: ()->Unit) {
    key(inputKey) {
        ChromeButton(if(keyboardVisible) ChromeIcon.HIDE_KEYBOARD else ChromeIcon.KEYBOARD,
            when {
                !controlled -> "Take control and show keyboard"
                keyboardVisible -> "Hide keyboard"
                else -> "Show keyboard"
            },enabled,readable=readable,onLongClick=if(controlled && enabled) onPaste else null,onClick=onClick)
    }
}

@Composable internal fun KeyboardBar(controlled: Boolean,enabled: Boolean,control: Boolean,alt: Boolean,shift: Boolean,
    keyboardVisible: Boolean,onControl: ()->Unit,onAlt: ()->Unit,onShift: ()->Unit,onShiftPress: ()->Unit,onShiftRelease: (Boolean)->Unit,onKey: (String)->Unit,readable: Boolean=enabled,onControlShortcut: (String)->Unit={},inputKey: String="",shortcutGesture: ControlShortcutGesture=ControlShortcutGesture.HOLD,arrowJoystickEnabled: Boolean=true,onPaste: (() ->Unit)?=null,onPrompt: ((Int)->Unit)?=null,toolbarKeys: List<ToolbarEntry> = ToolbarLayout.defaults,controlItems: List<ControlShortcut> = ControlShortcutConfig.defaults,showTopDivider: Boolean=true,
    enterAction: ToolbarEnterAction=ToolbarEnterAction.ENTER,onEnter: (ToolbarEnterAction)->Unit={onKey("enter")},cmd: Boolean=false,onCmd: ()->Unit={},onPinnedCommand: (ToolbarEntry.PinnedCommand)->Unit={},onPinnedCombo: (ToolbarEntry.PinnedCombo)->Unit={},
    onCommandPalette: (() -> Unit)?=null,composerOpen: Boolean=false,onToggleComposer: (() -> Unit)?=null,
    onKeyboard: (() ->Unit)?) {
    val allToolbar=ToolbarLayout.normalize(toolbarKeys)
    val arrowInRightCapsule=onKeyboard!=null && allToolbar.any {it is ToolbarEntry.Builtin && it.key==ToolbarKey.ARROWS}
    val toolbar=if(arrowInRightCapsule) allToolbar.filterNot {it is ToolbarEntry.Builtin && it.key==ToolbarKey.ARROWS} else allToolbar
    var expanded by remember {mutableStateOf(false)}
    val colors=MaterialTheme.colorScheme
    val dark=colors.surface.luminance()<=.5f
    val capsuleBg=colors.surfaceContainerHigh.copy(alpha=if(dark) 0.84f else 0.92f)
    val capsuleBorder=colors.onSurface.copy(alpha=if(dark) 0.14f else 0.10f)
    val capsuleShape=RoundedCornerShape(999.dp)
    // The extra-key trigger lives just before Esc, outside the initial viewport.
    val scrollNeeded=toolbar.size>6
    val keyScroll=rememberScrollState(initial=if(scrollNeeded) 0 else Int.MAX_VALUE)
    LaunchedEffect(keyboardVisible) {if(!keyboardVisible) {expanded=false;if(!scrollNeeded) keyScroll.scrollTo(keyScroll.maxValue)}}
    LaunchedEffect(expanded,toolbar) {if(!expanded && !scrollNeeded) keyScroll.scrollTo(keyScroll.maxValue)}
    Column(Modifier.fillMaxWidth()) {
        if(showTopDivider) {
            Spacer(Modifier.fillMaxWidth().height(0.5.dp).background(colors.outline.copy(alpha=.2f)))
        }
        // Rex iOS 3-capsule Liquid Glass keyboard bar: [⌘ 📝]  [ Esc ^ ⌥ ⇧ ... ]  [ ⌨ ]
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal=8.dp,vertical=4.dp),
            horizontalArrangement=Arrangement.spacedBy(6.dp),
            verticalAlignment=Alignment.CenterVertically,
        ) {
            if(onCommandPalette!=null || onToggleComposer!=null) {
                Row(
                    Modifier
                        .fillMaxHeight()
                        .clip(capsuleShape)
                        .background(capsuleBg)
                        .border(0.75.dp,capsuleBorder,capsuleShape)
                        .padding(horizontal=4.dp,vertical=3.dp),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(2.dp),
                ) {
                    if(onCommandPalette!=null) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .clickable(role=Role.Button,onClick=onCommandPalette)
                                .semantics {contentDescription="Command palette"},
                            contentAlignment=Alignment.Center,
                        ) {
                            ChromeSymbol(ChromeIcon.CMD,Modifier.size(18.dp),colors.onSurface)
                        }
                    }
                    if(onToggleComposer!=null) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(if(composerOpen) colors.primary.copy(alpha=if(dark) 0.28f else 0.16f) else Color.Transparent)
                                .clickable(enabled=enabled,role=Role.Button,onClick=onToggleComposer)
                                .semantics {contentDescription=if(composerOpen) "Close prompt composer" else "Open prompt composer";selected=composerOpen},
                            contentAlignment=Alignment.Center,
                        ) {
                            ChromeSymbol(
                                ChromeIcon.EDIT,
                                Modifier.size(17.dp),
                                if(composerOpen) colors.primary else colors.onSurface.copy(alpha=if(readable) 1f else .38f),
                            )
                        }
                    }
                }
            }
            if(toolbar.isEmpty()) Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clip(capsuleShape).background(capsuleBg).border(0.75.dp,capsuleBorder,capsuleShape)
                    .padding(horizontal=6.dp),
                contentAlignment=Alignment.CenterStart,
            ) {
                ChromeButton(ChromeIcon.CHEVRON,if(expanded) "Hide extra keys" else "Show extra keys",enabled) {expanded=!expanded}
            } else BoxWithConstraints(
                Modifier.weight(1f).fillMaxHeight()
                    .clip(capsuleShape)
                    .background(capsuleBg)
                    .border(0.75.dp,capsuleBorder,capsuleShape)
                    .padding(horizontal=4.dp,vertical=3.dp),
            ) {
                val visibleWidth=maxWidth
                val baseSlotCount=toolbar.size.coerceIn(1,6)
                val keyWidth=((visibleWidth-3.dp*(baseSlotCount-1).coerceAtLeast(0))/baseSlotCount).coerceAtLeast(38.dp)
                Row(Modifier.fillMaxSize().systemGestureExclusion().horizontalScroll(keyScroll)
                    .semantics {contentDescription="Terminal keys"},horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.width(keyWidth).fillMaxHeight().clip(capsuleShape)
                        .background(if(expanded) colors.primary.copy(alpha=if(dark) 0.25f else 0.15f) else Color.Transparent)
                        .semantics {contentDescription=if(expanded) "Hide extra keys" else "Show extra keys";stateDescription=if(expanded) "Expanded" else "Collapsed"}
                        .clickable(enabled=enabled,role=Role.Button) {expanded=!expanded},contentAlignment=Alignment.Center) {
                        ChromeSymbol(ChromeIcon.CHEVRON,Modifier.size(15.dp).graphicsLayer {rotationZ=if(expanded) 180f else 0f},if(expanded) colors.primary else colors.onSurface)
                    }
                    // When <=6 keys fit, keep exact viewport width so pixel rounding never clips Esc.
                    // When >6 keys are pinned, allow smooth horizontal scrolling across all keys.
                    val groupModifier=if(scrollNeeded) Modifier.fillMaxHeight() else Modifier.width(visibleWidth).fillMaxHeight()
                    Row(groupModifier,horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically) {
                        toolbar.forEach {entry->key(entry.id) {
                            val itemMod=if(scrollNeeded) {
                                val minW=if(entry is ToolbarEntry.Builtin && entry.icon!=null) keyWidth else maxOf(keyWidth,48.dp)
                                Modifier.widthIn(min=minW)
                            } else Modifier.weight(1f)
                            when(entry) {
                                is ToolbarEntry.PinnedShortcut -> DockKey(entry.label,controlled,description=entry.label,modifier=itemMod,readable=readable) {
                                    onControlShortcut(entry.keys)
                                }
                                is ToolbarEntry.PinnedCommand -> DockKey(entry.label,controlled,description=entry.label,modifier=itemMod,readable=readable) {
                                    onPinnedCommand(entry)
                                }
                                is ToolbarEntry.PinnedCombo -> DockKey(entry.label,controlled,description=entry.label,modifier=itemMod,readable=readable) {
                                    onPinnedCombo(entry)
                                }
                                is ToolbarEntry.Builtin -> when(val item=entry.key) {
                                    ToolbarKey.CONTROL->ControlDockKey(controlled,control,readable,itemMod,onControl,onControlShortcut,shortcutGesture,controlItems,inputKey)
                                    ToolbarKey.ALT->DockKey("alt",controlled,alt,description="Alt",modifier=itemMod,icon=ChromeIcon.ALT,readable=readable,onClick=onAlt)
                                    ToolbarKey.CMD->DockKey("cmd",controlled,cmd,description="Cmd",modifier=itemMod,icon=ChromeIcon.CMD,readable=readable,onClick=onCmd)
                                    ToolbarKey.SHIFT->ShiftDockKey(controlled,shift,itemMod,onShift,onShiftPress,onShiftRelease,readable=readable)
                                    ToolbarKey.ARROWS->ArrowJoystickDockKey(controlled,itemMod,onKey,readable,inputKey,keyboardVisible,arrowJoystickEnabled,onPrompt)
                                    ToolbarKey.PASTE->DockKey("paste",controlled && onPaste!=null,description="Paste",modifier=itemMod,icon=ChromeIcon.PASTE,readable=readable) {onPaste?.invoke()}
                                    ToolbarKey.ENTER->DockKey(enterAction.label,controlled,modifier=itemMod,icon=enterAction.icon,readable=readable) {
                                        onEnter(enterAction)
                                    }
                                    ToolbarKey.SHIFT_ENTER->DockKey("⇧↵",controlled,description="Shift+Enter",modifier=itemMod,readable=readable) {
                                        onPinnedCombo(ToolbarEntry.PinnedCombo("⇧↵","enter",shift=true))
                                    }
                                    ToolbarKey.SHIFT_TAB->DockKey("⇧⇥",controlled,description="Shift+Tab",modifier=itemMod,readable=readable) {
                                        onPinnedCombo(ToolbarEntry.PinnedCombo("⇧⇥","tab",shift=true))
                                    }
                                    else->DockKey(item.label,controlled,description=if(item==ToolbarKey.TAB) "Tab key" else item.label,
                                        modifier=itemMod,icon=item.icon,readable=readable,
                                        repeat=item in listOf(ToolbarKey.BACKSPACE,ToolbarKey.DELETE,ToolbarKey.UP,ToolbarKey.DOWN,ToolbarKey.LEFT,ToolbarKey.RIGHT),inputKey=inputKey) {
                                        if(item.controlLetter.isNotBlank()) onControlShortcut(item.controlLetter) else onKey(item.terminal)
                                    }
                                }
                            }
                        }}
                    }
                }
            }
            if(onKeyboard!=null) {
                Row(
                    Modifier
                        .fillMaxHeight()
                        .clip(capsuleShape)
                        .background(capsuleBg)
                        .border(0.75.dp,capsuleBorder,capsuleShape)
                        .padding(horizontal=3.dp,vertical=3.dp),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(2.dp),
                ) {
                    if(arrowInRightCapsule) {
                        ArrowJoystickDockKey(
                            controlled,
                            Modifier.width(34.dp),
                            onKey,
                            readable,
                            inputKey,
                            keyboardVisible,
                            arrowJoystickEnabled,
                            onPrompt,
                        )
                    }
                    TerminalKeyboardButton(controlled,enabled,keyboardVisible,readable,inputKey,onPaste,onKeyboard)
                }
            }
        }
        if(expanded) {
            val extra=listOf((1..6).map {"F$it" to "f$it"},(7..12).map {"F$it" to "f$it"},
                listOf("Home" to "home","PgUp" to "pageup","PgDn" to "pagedown","End" to "end","Ins" to "insert","Del" to "delete","Backspace" to "backspace"))
            for(row in extra) Row(Modifier.fillMaxWidth().height(43.dp).padding(horizontal=8.dp).padding(bottom=6.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                for((label,key) in row) DockKey(label,controlled,description=if(key.startsWith("f")) "Function key $label" else label,modifier=Modifier.weight(1f),readable=readable,icon=if(key=="backspace") ChromeIcon.BACKSPACE else null,repeat=key in listOf("delete","backspace"),inputKey=inputKey) {onKey(key)}
            }
        }
    }
}

@Composable private fun DockKey(label: String,enabled: Boolean,active: Boolean=false,description: String=label,modifier: Modifier=Modifier.width(if(label=="ctrl") 47.dp else 40.dp),icon: ChromeIcon?=null,readable: Boolean=enabled,repeat: Boolean=false,inputKey: String="",onClick: ()->Unit) {
    Box(modifier.fillMaxHeight().clip(RoundedCornerShape(999.dp))
        .background(if(active) MaterialTheme.colorScheme.primary else Color.Transparent)
        .semantics(mergeDescendants=true) {contentDescription=description;selected=active}
        .then(if(repeat) Modifier.repeatKey(enabled,inputKey,onKey=onClick) else Modifier.clickable(enabled=enabled,role=Role.Button,onClick=onClick)),contentAlignment=Alignment.Center) {
        val color=(if(active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface).copy(alpha=if(readable) 1f else .38f)
        if(icon!=null) ChromeSymbol(icon,Modifier.size(19.dp),color)
        else Text(label,Modifier.padding(horizontal=5.dp),fontFamily=MonoUi,fontSize=11.sp,fontWeight=if(active) FontWeight.Bold else FontWeight.Normal,color=color,letterSpacing=0.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}


@Composable private fun ShiftDockKey(enabled: Boolean,active: Boolean,modifier: Modifier,
    onToggle: ()->Unit,onPress: ()->Unit,onRelease: (Boolean)->Unit,readable: Boolean=enabled) {
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    Box(modifier.fillMaxHeight().clip(RoundedCornerShape(999.dp))
        .background(if(active) MaterialTheme.colorScheme.primary else Color.Transparent)
        .semantics {
            contentDescription="Shift";selected=active;role=Role.Button
            stateDescription=if(active) "On" else "Off"
            if(enabled) onClick {onToggle();true} else disabled()
        }.pointerInput(enabled) {
            if(!enabled) return@pointerInput
            val slop=viewConfiguration.touchSlop
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false)
                if(down.isConsumed) return@awaitEachGesture
                press()
                var cancelled=true
                try {
                    while(true) {
                        val change=awaitPointerEvent().changes.firstOrNull {it.id==down.id} ?: break
                        if(change.isConsumed) break
                        if((change.position-down.position).getDistance()>slop) {
                            // Yield immediately to parent horizontalScroll so dragging across Shift scrolls smoothly.
                            cancelled=true
                            break
                        }
                        if(!change.pressed) {
                            change.consume()
                            cancelled=change.position.x !in 0f..size.width.toFloat() || change.position.y !in 0f..size.height.toFloat()
                            break
                        }
                    }
                } finally {release(cancelled)}
            }
        },contentAlignment=Alignment.Center) {
        ChromeSymbol(ChromeIcon.SHIFT,Modifier.size(20.dp),
            (if(active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface).copy(alpha=if(readable) 1f else .38f))
    }
}

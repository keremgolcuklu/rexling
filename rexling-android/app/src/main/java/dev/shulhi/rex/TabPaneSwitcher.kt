package dev.shulhi.rex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The Sessions page of the switcher: [current] names the session whose tabs and panes the other
 * pages show, and [content] is the page itself (see SessionsPage).
 */
internal class SwitcherSessions(val count: Int,val current: String,
    val onShown: ()->Unit={},val content: @Composable ()->Unit)

private enum class SwitcherPage(val label: String) { SESSIONS("Sessions"), TABS("Tabs"), PANES("Panes") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun TabPaneSwitcher(
    windows: List<WindowItem>,selectedWindow: String,selectedBlock: String,
    programs: Map<String,ProgramIdentity>,titles: Map<String,String>,directories: Map<String,String>,
    selectedPane: (WindowItem)->Int,enabled: Boolean,canCreateTab: Boolean,canCreatePane: Boolean,
    onTab: (String)->Unit,onPane: (String)->Unit,onNewTab: ()->Unit,onNewPane: (String,PaneSplit)->Unit,
    onCloseTab: (WindowItem)->Unit,onClosePane: (BlockItem)->Unit,onClose: ()->Unit,initialPage: Int=0,
    onMoveTab: (String,String?)->Boolean={_,_->false},onMovePane: (String,String,String?)->Boolean={_,_,_->false},reorderKey: String="",
    onRenameTab: (String,String)->Boolean={_,_->false},onRenamePane: (String,String,String)->Boolean={_,_,_->false},
    onFloatPane: (String,String)->Boolean={_,_->false},onDockPane: (String,String,String,PaneSplit)->Boolean={_,_,_,_->false},error: String="",hazeState: dev.chrisbanes.haze.HazeState?=null,
    sessions: SwitcherSessions?=null,openSessions: Boolean=false,
    workingBlocks: Set<String> = emptySet(),
    paneLastActiveMs: Map<String,Long> = emptyMap(),
) {
    var rename by remember(reorderKey) {mutableStateOf<TerminalRenameTarget?>(null)}
    var dock by remember(reorderKey) {mutableStateOf<Pair<String,String>?>(null)}
    var page by rememberSaveable(reorderKey) {mutableStateOf(when {
        sessions!=null && openSessions -> SwitcherPage.SESSIONS
        initialPage==1 -> SwitcherPage.PANES
        else -> SwitcherPage.TABS
    })}
    LaunchedEffect(page) {if(page==SwitcherPage.SESSIONS) sessions?.onShown?.invoke()}
    val pageState=rememberSaveableStateHolder()
    val current=windows.firstOrNull {it.id==selectedWindow}
    val panes=current?.blocks.orEmpty()
    val placements=current?.layout.orEmpty().associateBy {it.id}
    val tiledCount=current?.tiledPanes().orEmpty().size
    val tabs=page==SwitcherPage.TABS
    val hasLayout=panes.isNotEmpty() && panes.all {it.id in placements}
    var showLayout by rememberSaveable {mutableStateOf(false)}
    val rows=maxOf(windows.size,panes.size,(sessions?.count ?: 0)+1).coerceIn(3,7)
    val preferredHeight=(156.dp+60.dp*rows)*1.3f
    fun tabTitle(tab: WindowItem): String {
        val block=tab.blocks.getOrNull(selectedPane(tab))
        val program=programs[block?.id] ?: ProgramIdentity.Loading
        return program.tabTitle(tab.label,block?.label.orEmpty(),windows.indexOf(tab)+1,titles[block?.id].orEmpty())
    }
    val drawerSurface=Modifier.drawerFrost(hazeState,BottomSheetDefaults.ExpandedShape)
    if(dock==null) DrawerSheet(onClose) {dismiss->
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        Column(drawerSurface.fillMaxWidth().height(minOf(preferredHeight,maxHeight*.82f)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
        DrawerHandle(dismiss)
        Column(Modifier.fillMaxWidth().weight(1f).padding(bottom=4.dp)) {
            val scheme=MaterialTheme.colorScheme
            val darkUi=scheme.surface.luminance()<=.5f
            val trackShape=RoundedCornerShape(13.dp)
            val thumbShape=RoundedCornerShape(10.dp)
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(trackShape)
                        .background(scheme.onSurface.copy(alpha=if(darkUi) 0.10f else 0.06f))
                        .border(0.5.dp,scheme.outlineVariant.copy(alpha=if(darkUi) 0.22f else 0.28f),trackShape)
                        .padding(3.dp)
                        .selectableGroup(),
                    horizontalArrangement=Arrangement.spacedBy(3.dp),
                ) {
                    (listOfNotNull(sessions?.let {SwitcherPage.SESSIONS to it.count})+
                        listOf(SwitcherPage.TABS to windows.size,SwitcherPage.PANES to panes.size)).forEach {(section,count)->
                        val active=page==section
                        Row(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(
                                    if(active) Modifier
                                        .shadow(if(darkUi) 2.dp else 3.dp,thumbShape,clip=false)
                                        .clip(thumbShape)
                                        .background(if(darkUi) scheme.surfaceBright else scheme.surface)
                                        .border(0.5.dp,scheme.outlineVariant.copy(alpha=if(darkUi) 0.35f else 0.25f),thumbShape)
                                    else Modifier.clip(thumbShape),
                                )
                                .selectable(active,role=Role.Tab,onClick={page=section}),
                            horizontalArrangement=Arrangement.Center,
                            verticalAlignment=Alignment.CenterVertically,
                        ) {
                            Text(
                                section.label,
                                style=SettingsType.paneTitle,
                                color=if(active) scheme.onSurface else scheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                count.toString(),
                                style=SettingsType.paneDetail,
                                color=if(active) scheme.primary else scheme.onSurfaceVariant.copy(alpha=0.8f),
                            )
                        }
                    }
                }
                SheetGlassButton(ChromeIcon.CLOSE,"Close tab and pane switcher",onClick=dismiss)
            }
            if(error.isNotBlank()) Text(error,Modifier.padding(horizontal=16.dp,vertical=4.dp),style=SettingsType.paneDetail,color=MaterialTheme.colorScheme.error,maxLines=2,overflow=TextOverflow.Ellipsis)
            pageState.SaveableStateProvider(page.name) {
                if(page==SwitcherPage.SESSIONS && sessions!=null) {sessions.content();return@SaveableStateProvider}
                val ids=if(tabs) windows.map {it.id} else panes.map {it.id}
                val list=rememberLazyListState()
                val drag=remember(page,reorderKey,if(tabs) "" else selectedWindow) {TabDrag()}
                var query by rememberSaveable(page,reorderKey,if(tabs) "" else selectedWindow) {mutableStateOf("")}
                var newPaneMenu by remember(page,reorderKey,selectedWindow) {mutableStateOf(false)}
                val trimmedQuery=query.trim()
                val canReorder=enabled && trimmedQuery.isEmpty()
                val anchorBlock=selectedBlock.takeIf {id->panes.any {it.id==id}} ?: panes.firstOrNull()?.id.orEmpty()
                var revealedRow by remember(page,reorderKey,selectedWindow,trimmedQuery) {mutableStateOf<String?>(null)}
                val haptic=LocalHapticFeedback.current
                val edge=with(LocalDensity.current) {32.dp.toPx()}
                val speed=with(LocalDensity.current) {420.dp.toPx()}
                fun move(id: String,before: String?)=if(tabs) onMoveTab(id,before) else onMovePane(selectedWindow,id,before)
                fun reveal(id: String,open: Boolean) {
                    if(open) revealedRow=id else if(revealedRow==id) revealedRow=null
                }
                fun moveBy(id: String,delta: Int): Boolean {
                    val index=ids.indexOf(id);val to=index+delta
                    if(index<0 || to !in ids.indices) return false
                    val order=ids.toMutableList().apply {removeAt(index);add(to,id)}
                    return move(id,order.getOrNull(to+1))
                }
                fun rowModifier(id: String)=Modifier
                    .zIndex(if(drag.id==id) 1f else 0f).graphicsLayer {translationY=drag.translation(id,list)}
                fun rowActions(id: String): List<CustomAccessibilityAction> =
                        if(canReorder) buildList {
                            val index=ids.indexOf(id)
                            if(index>0) add(CustomAccessibilityAction("Move up") {moveBy(id,-1)})
                            if(index>=0 && index<ids.lastIndex) add(CustomAccessibilityAction("Move down") {moveBy(id,1)})
                        } else emptyList()
                LaunchedEffect(ids,canReorder) {drag.cancel()}
                LaunchedEffect(drag.id) {
                    var previous=withFrameNanos {it}
                    while(drag.id!=null) {
                        val now=withFrameNanos {it};val dt=((now-previous)/1_000_000_000f).coerceAtMost(.05f);previous=now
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
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal=16.dp).padding(top=8.dp),
                        horizontalArrangement=Arrangement.spacedBy(8.dp),
                        verticalAlignment=Alignment.CenterVertically,
                    ) {
                        SwitcherSearchField(
                            query=query,
                            onQuery={query=it},
                            placeholder=if(tabs) "Find tab…" else "Find pane…",
                            modifier=Modifier.weight(1f),
                        )
                        if(tabs) {
                            SwitcherAddButton("New tab",canCreateTab,onNewTab)
                        } else {
                            if(hasLayout) {
                                val mapShape=RoundedCornerShape(12.dp)
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(mapShape)
                                        .background(
                                            if(showLayout) scheme.primary.copy(alpha=if(darkUi) 0.24f else 0.14f)
                                            else scheme.onSurface.copy(alpha=if(darkUi) 0.10f else 0.06f),
                                        )
                                        .border(
                                            0.5.dp,
                                            if(showLayout) scheme.primary.copy(alpha=0.45f)
                                            else scheme.outlineVariant.copy(alpha=if(darkUi) 0.22f else 0.28f),
                                            mapShape,
                                        )
                                        .clickable(role=Role.Button,onClickLabel=if(showLayout) "Hide layout map" else "Show layout map") {
                                            showLayout=!showLayout
                                            if(showLayout) list.requestScrollToItem(0)
                                        },
                                    contentAlignment=Alignment.Center,
                                ) {
                                    ChromeSymbol(
                                        ChromeIcon.SPLIT,
                                        Modifier.size(17.dp),
                                        if(showLayout) scheme.primary else scheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Box {
                                SwitcherAddButton("New pane",canCreatePane && anchorBlock.isNotBlank()) {
                                    newPaneMenu=true
                                }
                                DropdownMenu(
                                    expanded=newPaneMenu,
                                    onDismissRequest={newPaneMenu=false},
                                    shape=RoundedCornerShape(16.dp),
                                    containerColor=scheme.surface,
                                    tonalElevation=0.dp,
                                ) {
                                    TerminalMenuItem(PaneSplit.RIGHT.label,ChromeIcon.SPLIT_RIGHT,enabled=canCreatePane && anchorBlock.isNotBlank()) {
                                        newPaneMenu=false
                                        onNewPane(anchorBlock,PaneSplit.RIGHT)
                                    }
                                    TerminalMenuItem(PaneSplit.BELOW.label,ChromeIcon.SPLIT_BELOW,enabled=canCreatePane && anchorBlock.isNotBlank()) {
                                        newPaneMenu=false
                                        onNewPane(anchorBlock,PaneSplit.BELOW)
                                    }
                                }
                            }
                        }
                    }
                    LazyColumn(Modifier.fillMaxWidth().weight(1f).selectableGroup().semantics {contentDescription=if(tabs) "Reorder tabs" else "Reorder panes"}
                        .pointerInput(canReorder,ids,reorderKey,selectedWindow,page) {
                            if(canReorder) detectTabDrag(
                                start={point->
                                    val started=drag.start(ids,list,point.y)
                                    if(started) {revealedRow=null;haptic.performHapticFeedback(HapticFeedbackType.LongPress)}
                                    started
                                },
                                move={amount->drag.move(amount.y,viewConfiguration.touchSlop,list)},
                                cancel={drag.cancel()},end={
                                    val id=drag.id
                                    if(id!=null && drag.changed()) move(id,drag.order.getOrNull(drag.order.indexOf(id)+1))
                                    drag.cancel()
                                })
                        },state=list,userScrollEnabled=drag.id==null,
                        contentPadding=PaddingValues(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        if(tabs) {
                            val ordered=if(drag.id==null) windows else drag.order.mapNotNull {id->windows.firstOrNull {it.id==id}}
                            val displayed=if(trimmedQuery.isEmpty()) ordered else ordered.filter {tab->
                                tabTitle(tab).contains(trimmedQuery,ignoreCase=true) ||
                                    tab.blocks.any {b->
                                        (programs[b.id]?.label.orEmpty().contains(trimmedQuery,ignoreCase=true)) ||
                                            titles[b.id].orEmpty().contains(trimmedQuery,ignoreCase=true) ||
                                            directories[b.id].orEmpty().contains(trimmedQuery,ignoreCase=true)
                                    }
                            }
                            if(displayed.isEmpty()) item {
                                SwitcherEmpty(
                                    if(windows.isEmpty()) "No tabs yet" else "No matching tabs",
                                    if(windows.isEmpty()) "Create a tab to start a terminal." else "Try a different search term.",
                                )
                            }
                            items(displayed,key={it.id}) {tab->
                                val focus=selectedPane(tab)
                                val block=tab.blocks.getOrNull(focus)
                                val icons=tab.blocks.map {programs[it.id] ?: ProgramIdentity.Loading}
                                val title=tabTitle(tab)
                                val count="${tab.blocks.size} pane${if(tab.blocks.size==1) "" else "s"}"
                                val directory=directories[block?.id].orEmpty()
                                val subtitle=listOfNotNull(count,directory.takeIf {it.isNotBlank()}).joinToString(" · ")
                                SwitcherItem(title,subtitle,icons,focus,tab.id==selectedWindow,
                                    "Tab $title",enabled,enabled && tab.blocks.isNotEmpty(),{onTab(tab.id)},
                                    Modifier.animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=if(drag.id==tab.id) null else androidx.compose.animation.core.spring()).then(rowModifier(tab.id)),
                                    rowActions(tab.id),revealedRow==tab.id,{reveal(tab.id,it)},listOf(
                                        SwitcherRowAction("Rename tab",ChromeIcon.EDIT) {rename=TerminalRenameTarget(tab.id,tab.id,true,tab.label)},
                                        SwitcherRowAction("Close tab",ChromeIcon.CLOSE,destructive=true) {onCloseTab(tab)},
                                    ))
                            }
                        } else {
                            if(panes.isNotEmpty() && hasLayout && showLayout && trimmedQuery.isEmpty()) item(key="layout") {
                                PaneLayoutMap(current!!,selectedBlock,programs,titles,enabled,onSelect=onPane)
                                Spacer(Modifier.height(4.dp))
                            }
                            val ordered=if(drag.id==null) panes else drag.order.mapNotNull {id->panes.firstOrNull {it.id==id}}
                            val displayed=if(trimmedQuery.isEmpty()) ordered else ordered.filter {block->
                                val program=programs[block.id] ?: ProgramIdentity.Loading
                                program.paneTitle(block.label,titles[block.id].orEmpty()).contains(trimmedQuery,ignoreCase=true) ||
                                    program.label.contains(trimmedQuery,ignoreCase=true) ||
                                    directories[block.id].orEmpty().contains(trimmedQuery,ignoreCase=true)
                            }
                            if(displayed.isEmpty()) item {
                                SwitcherEmpty(
                                    if(panes.isEmpty()) "No panes yet" else "No matching panes",
                                    if(panes.isEmpty()) "Choose a tab or create a new pane." else "Try a different search term.",
                                )
                            }
                            items(displayed,key={it.id}) {block->
                                val program=programs[block.id] ?: ProgramIdentity.Loading
                                val title=program.paneTitle(block.label,titles[block.id].orEmpty())
                                val placement=placements[block.id]
                                val idleStatus=formatIdleStatus(block.id in workingBlocks,paneLastActiveMs[block.id])
                                val subtitle=listOfNotNull(if(placement?.floating==true) "Floating" else null,idleStatus.takeIf {it.isNotBlank()},directories[block.id].orEmpty().ifBlank {program.label}).joinToString(" · ")
                                SwitcherItem(title,subtitle,listOf(program),0,block.id==selectedBlock,
                                    "Pane $title",enabled,enabled,{
                                        if(revealedRow==block.id) reveal(block.id,false) else onPane(block.id)
                                    },
                                    Modifier.animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=if(drag.id==block.id) null else androidx.compose.animation.core.spring()).then(rowModifier(block.id)),
                                    rowActions(block.id),revealedRow==block.id,{reveal(block.id,it)},buildList {
                                        add(SwitcherRowAction(PaneSplit.RIGHT.label,ChromeIcon.SPLIT_RIGHT,enabled=canCreatePane) {onNewPane(block.id,PaneSplit.RIGHT)})
                                        add(SwitcherRowAction(PaneSplit.BELOW.label,ChromeIcon.SPLIT_BELOW,enabled=canCreatePane) {onNewPane(block.id,PaneSplit.BELOW)})
                                        add(SwitcherRowAction("Rename pane",ChromeIcon.EDIT) {rename=TerminalRenameTarget(selectedWindow,block.id,false,block.label)})
                                        if(placement?.floating==true) {
                                            add(SwitcherRowAction("Dock pane",ChromeIcon.SPLIT,enabled=tiledCount>0) {dock=selectedWindow to block.id})
                                        } else if(placement!=null) {
                                            add(SwitcherRowAction("Float pane",ChromeIcon.FLOAT,enabled=tiledCount>1) {onFloatPane(selectedWindow,block.id)})
                                        }
                                        add(SwitcherRowAction("Close pane",ChromeIcon.CLOSE,destructive=true) {onClosePane(block)})
                                    },
                                    trailing={
                                        if(placement!=null) PanePositionMap(
                                            current?.layout.orEmpty(),block.id,
                                            Modifier.size(34.dp,22.dp).testTag("Pane position: ${block.id}"),
                                        )
                                    })
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
    rename?.let {target->
        val available=windows.firstOrNull {it.id==target.window}?.let {target.tab || it.blocks.any {b->b.id==target.id}}==true
        TerminalRenameDialog(target,enabled && available,onSave={label->
            if(target.tab) onRenameTab(target.id,label) else onRenamePane(target.window,target.id,label)
        },onClose={rename=null})
    }
    dock?.let {(window,id)->
        val tab=windows.firstOrNull {it.id==window}
        DockPaneSheet(tab,programs,titles,enabled && tab?.floatingPanes()?.any {it.id==id}==true,hazeState,
            onDock={anchor,split->onDockPane(window,id,anchor,split)},onClose={dock=null})
    }
}

@Composable private fun SwitcherEmpty(title: String,description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical=24.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(title,style=SettingsType.paneTitle)
        Text(description,style=SettingsType.paneDetail,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun SwitcherItem(title: String,subtitle: String,programs: List<ProgramIdentity>,focus: Int,active: Boolean,
    description: String,enabled: Boolean,canOpen: Boolean,onSelect: ()->Unit,modifier: Modifier,
    reorderActions: List<CustomAccessibilityAction>,revealed: Boolean,onReveal: (Boolean)->Unit,actions: List<SwitcherRowAction>,
    trailing: @Composable ()->Unit={}) {
    val scheme=MaterialTheme.colorScheme
    val dark=scheme.surface.luminance()<=.5f
    val rowShape=RoundedCornerShape(14.dp)
    SwitcherSwipeRow(revealed,onReveal,actions,enabled,modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min=58.dp)
            .clip(rowShape)
            .background(
                if(active) scheme.primary.copy(alpha=if(dark) 0.16f else 0.10f)
                else scheme.onSurface.copy(alpha=if(dark) 0.06f else 0.04f),
            )
            .border(
                0.5.dp,
                if(active) scheme.primary.copy(alpha=if(dark) 0.35f else 0.28f)
                else scheme.outlineVariant.copy(alpha=if(dark) 0.18f else 0.22f),
                rowShape,
            )
            .selectable(active,enabled=canOpen,role=Role.RadioButton,onClick=onSelect)
            .semantics {
                contentDescription=description
                stateDescription=if(active) "Selected" else ""
                customActions=if(enabled) reorderActions+actions.filter {it.enabled}.map {action->
                    CustomAccessibilityAction(action.label) {onReveal(false);action.run();true}
                } else emptyList()
            }.padding(start=10.dp,end=12.dp,top=8.dp,bottom=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Box(Modifier.width(34.dp),contentAlignment=Alignment.Center) {ProgramStack(programs,focus,fixedSlot=true)}
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style=SettingsType.paneTitle.copy(fontWeight=if(active) FontWeight.SemiBold else FontWeight.Medium),
                    color=if(active) scheme.primary else scheme.onSurface,
                    maxLines=1,overflow=TextOverflow.Ellipsis,
                )
                if(subtitle.isNotBlank()) {
                    Text(subtitle,style=SettingsType.paneDetail,color=scheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
            if(active) {
                Text(
                    "Active",
                    fontFamily=MonoUi,
                    fontSize=10.sp,
                    fontWeight=FontWeight.Medium,
                    color=scheme.primary,
                    modifier=Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(scheme.primary.copy(alpha=if(dark) 0.22f else 0.12f))
                        .padding(horizontal=7.dp,vertical=3.dp),
                )
            }
            trailing()
        }
    }
}

@Composable internal fun SwitcherAddButton(label: String,enabled: Boolean,onClick: ()->Unit) {
    val scheme=MaterialTheme.colorScheme
    val dark=scheme.surface.luminance()<=.5f
    val shape=RoundedCornerShape(12.dp)
    val contentColor=if(enabled) scheme.primary else scheme.onSurfaceVariant.copy(alpha=0.45f)
    Row(
        Modifier
            .height(40.dp)
            .clip(shape)
            .background(
                if(enabled) scheme.primary.copy(alpha=if(dark) 0.20f else 0.12f)
                else scheme.onSurface.copy(alpha=if(dark) 0.06f else 0.04f),
            )
            .border(
                0.5.dp,
                if(enabled) scheme.primary.copy(alpha=if(dark) 0.42f else 0.30f)
                else scheme.outlineVariant.copy(alpha=0.18f),
                shape,
            )
            .clickable(enabled=enabled,role=Role.Button,onClick=onClick)
            .padding(horizontal=12.dp),
        verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(5.dp),
    ) {
        ChromeSymbol(ChromeIcon.ADD,Modifier.size(15.dp),contentColor)
        Text(
            label,
            style=SettingsType.paneDetail.copy(fontWeight=FontWeight.SemiBold),
            color=contentColor,
            maxLines=1,
        )
    }
}


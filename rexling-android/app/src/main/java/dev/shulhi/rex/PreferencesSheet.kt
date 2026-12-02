package dev.shulhi.rex

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class SettingsPage(val title: String) {
    GENERAL("General"),
    CONNECTIONS("Connections & Bell"),
    LAYOUT("Tabs & Panes"),
    KEYBOARD("Keyboard"),
}

@Composable
private fun SettingsSquircleBadge(
    tint: Color,
    icon: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tint),
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

@Composable
private fun RexSettingsRow(
    title: String,
    badgeColor: Color,
    icon: @Composable () -> Unit,
    trailingText: String = "",
    badgeCount: Int? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSquircleBadge(badgeColor, icon)
        Text(
            title,
            Modifier.weight(1f),
            style = SettingsType.row,
            fontWeight = FontWeight.Normal,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (badgeCount != null && badgeCount > 0) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(colors.onSurface.copy(alpha = 0.09f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    badgeCount.toString(),
                    style = SettingsType.detail,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurfaceVariant,
                )
            }
        } else if (trailingText.isNotBlank()) {
            Text(
                trailingText,
                style = SettingsType.detail,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ChromeSymbol(ChromeIcon.RIGHT, Modifier.size(14.dp), colors.onSurfaceVariant.copy(alpha = 0.55f))
    }
}

@Composable
private fun RexSettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.surfaceContainerHigh.copy(alpha = if (dark) 0.72f else 0.92f),
        border = BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = if (dark) 0.25f else 0.35f)),
    ) {
        Column(content = content)
    }
}

@Composable
private fun RexSettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun PreferencesSheet(onAppearance: ()->Unit,onFont: ()->Unit,onAlerts: ()->Unit,onAbout: ()->Unit,onClose: ()->Unit,
    shortcutGesture: ControlShortcutGesture=ControlShortcutGesture.HOLD,onShortcutGesture: (ControlShortcutGesture)->Unit={},onNeovim: ()->Unit={},
    arrowJoystickEnabled: Boolean=true,onArrowJoystick: (Boolean)->Unit={},enterSubmits: Boolean=false,onEnterSubmits: (Boolean)->Unit={},toolbarWithKeyboardOnly: Boolean=false,onToolbarWithKeyboardOnly: (Boolean)->Unit={},tabLayouts: Map<TabWidthClass,TabBarLayout> = emptyMap(),tabWidth: Pair<TabWidthClass,Int> = TabWidthClass.NARROW to 0,onTabLayout: (TabWidthClass,TabBarLayout)->Unit={_,_->},codexTitleAttention: Boolean=false,onCodexTitleAttention: (Boolean)->Unit={},
    paneLayouts: Map<PaneOrientation,Boolean> = emptyMap(),paneOrientation: PaneOrientation=currentPaneOrientation(),
    onPaneLayout: (PaneOrientation,Boolean)->Unit={_,_->},
    minimizeFloatingPanes: Boolean=false,onMinimizeFloatingPanes: (Boolean)->Unit={},onNetwork: ()->Unit={},
    keepScreenAwake: KeepScreenAwake=KeepScreenAwake.SYSTEM,onKeepScreenAwake: (KeepScreenAwake)->Unit={},onToolbar: ()->Unit={},onControlItems: ()->Unit={},onSshKeys: ()->Unit={},hazeState: dev.chrisbanes.haze.HazeState?=null,
    compactHeaderMode: CompactHeaderMode=CompactHeaderMode.NEVER,onCompactHeaderMode: (CompactHeaderMode)->Unit={},
    immersiveStatusBar: Boolean=false,onImmersiveStatusBar: (Boolean)->Unit={},
    toolbarSystemColors: Boolean=false,onToolbarSystemColors: (Boolean)->Unit={},
    hideKeyboardAfterSending: Boolean=false,onHideKeyboardAfterSending: (Boolean)->Unit={},
    separateSendAndNewline: Boolean=false,onSeparateSendAndNewline: (Boolean)->Unit={},
    terminalBellMode: TerminalBellMode=TerminalBellMode.BOTH,onTerminalBellMode: (TerminalBellMode)->Unit={},
    terminalBellSound: Boolean=false,onTerminalBellSound: (Boolean)->Unit={},
    floatingTabBar: Boolean=true,onFloatingTabBar: (Boolean)->Unit={},
    copyOnSelection: Boolean=true,onCopyOnSelection: (Boolean)->Unit={},
    playAnimationOnCopy: Boolean=true,onPlayAnimationOnCopy: (Boolean)->Unit={},
    roundedSelectionCorners: Boolean=true,onRoundedSelectionCorners: (Boolean)->Unit={},
    tintWithTheme: Boolean=false,onTintWithTheme: (Boolean)->Unit={},
    fadeUnfocusedPanes: Boolean=true,onFadeUnfocusedPanes: (Boolean)->Unit={},
    terminalPadding: TerminalPaddingMode=TerminalPaddingMode.NORMAL,onTerminalPadding: (TerminalPaddingMode)->Unit={},
    terminalCursorStyle: TerminalCursorStyle=TerminalCursorStyle.AUTO,onTerminalCursorStyle: (TerminalCursorStyle)->Unit={},
    terminalCursorBlink: Boolean=true,onTerminalCursorBlink: (Boolean)->Unit={},
    terminalCursorShader: TerminalCursorShader=TerminalCursorShader.OFF,onTerminalCursorShader: (TerminalCursorShader)->Unit={},
    terminalLineHeight: TerminalLineHeight=TerminalLineHeight.TIGHT,onTerminalLineHeight: (TerminalLineHeight)->Unit={},
    preferGeneratedTitles: Boolean=false,onPreferGeneratedTitles: (Boolean)->Unit={},
    appearanceLabel: String="",themeName: String="",serverCount: Int=0,versionLabel: String="") {
    val frost=Modifier.drawerFrost(hazeState,BottomSheetDefaults.ExpandedShape)
    var page by rememberSaveable {mutableStateOf<SettingsPage?>(null)}
    var query by rememberSaveable {mutableStateOf("")}
    BackHandler(enabled=page!=null) {page=null}
    DrawerSheet(onClose) {dismiss->
        val colors=MaterialTheme.colorScheme
        val dark=colors.surface.luminance()<=.5f
        Column(frost.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
            DrawerHandle(dismiss)
            // Rex iOS style centered header with circular glass back & close buttons
            Box(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=16.dp,vertical=4.dp)) {
                if(page!=null) {
                    Row(
                        Modifier
                            .align(Alignment.CenterStart)
                            .clip(CircleShape)
                            .background(colors.onSurface.copy(alpha=if(dark) 0.10f else 0.06f))
                            .clickable(role=Role.Button) {page=null}
                            .padding(start=8.dp,end=12.dp,top=7.dp,bottom=7.dp),
                        verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(4.dp),
                    ) {
                        ChromeSymbol(ChromeIcon.LEFT,Modifier.size(14.dp),colors.onSurface)
                        Text("Settings",style=SettingsType.detail,fontWeight=FontWeight.Medium,color=colors.onSurface)
                    }
                }
                Text(
                    page?.title ?: "Settings",
                    Modifier.align(Alignment.Center),
                    style=SettingsType.row,
                    fontWeight=FontWeight.SemiBold,
                    color=colors.onSurface,
                )
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.onSurface.copy(alpha=if(dark) 0.10f else 0.06f))
                        .border(0.5.dp,colors.onSurface.copy(alpha=if(dark) 0.14f else 0.10f),CircleShape)
                        .clickable(role=Role.Button,onClick=dismiss),
                    contentAlignment=Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.CLOSE,Modifier.size(15.dp),colors.onSurface)
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max=560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal=16.dp)
                    .padding(top=10.dp,bottom=12.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp),
            ) {
                val trimmed=query.trim()
                if(page==null && trimmed.isNotBlank()) {
                    data class SearchEntry(val title: String,val subtitle: String,val keywords: String,val badge: Color,val onOpen: ()->Unit)
                    val entries=listOf(
                        SearchEntry("Appearance","Themes and light or dark mode","theme light dark color",Color(0xFF3B82F6),onAppearance),
                        SearchEntry("Font size","Terminal text size by window width","font text size",Color(0xFFF59E0B),onFont),
                        SearchEntry("Floating glass tab bar","iOS-style floating tab pill","tab bar pill floating glass",Color(0xFF14B8A6)) {page=SettingsPage.LAYOUT},
                        SearchEntry("Tabs & Panes","Tab bar position, split panes, floating dock","tab pane split float dock",Color(0xFF14B8A6)) {page=SettingsPage.LAYOUT},
                        SearchEntry("Terminal bell","Visual glow, haptic pulse, bell sound","bell visual haptic sound flash",Color(0xFF8B5CF6)) {page=SettingsPage.CONNECTIONS},
                        SearchEntry("Background alerts","Task completions and OSC 9/777 notifications","alert notification osc",Color(0xFF8B5CF6),onAlerts),
                        SearchEntry("Network","Built-in Tailscale and control server","tailscale network vpn headscale",Color(0xFF8B5CF6),onNetwork),
                        SearchEntry("SSH keys","Save and reuse private keys across servers","ssh key auth",Color(0xFF8B5CF6),onSshKeys),
                        SearchEntry("Keyboard toolbar","Customize buttons, Cmd key, pinned shortcuts","keyboard toolbar cmd shortcut",Color(0xFF64748B),onToolbar),
                        SearchEntry("Keyboard & Enter","Enter sends, adaptive Enter, arrow joystick","enter joystick shift keyboard",Color(0xFF64748B)) {page=SettingsPage.KEYBOARD},
                        SearchEntry("Ctrl shortcut buttons","Customize Ctrl keys and sequences","ctrl shortcut",Color(0xFF64748B),onControlItems),
                        SearchEntry("Neovim shortcuts","Customize floating radial key menu","neovim vim wheel",Color(0xFF64748B),onNeovim),
                        SearchEntry("Compact top bar & Immersive","Header density, status bar, keep screen awake","header compact immersive awake",Color(0xFF6B7280)) {page=SettingsPage.GENERAL},
                        SearchEntry("Port forwarding policy","Local port conflict behavior","port forward",Color(0xFF6B7280)) {page=SettingsPage.GENERAL},
                        SearchEntry("About Rexling","Version, build and project information","about version",Color(0xFFEC4899),onAbout),
                    )
                    val matches=entries.filter {
                        it.title.contains(trimmed,true) || it.subtitle.contains(trimmed,true) || it.keywords.contains(trimmed,true)
                    }
                    if(matches.isEmpty()) {
                        Text("No matching settings.",Modifier.padding(horizontal=8.dp,vertical=16.dp),style=SettingsType.detail,color=colors.onSurfaceVariant)
                    } else {
                        RexSettingsGroup {
                            matches.forEachIndexed {idx,entry->
                                if(idx>0) RexSettingsDivider()
                                RexSettingsRow(
                                    title=entry.title,
                                    badgeColor=entry.badge,
                                    icon={ChromeSymbol(ChromeIcon.SEARCH,Modifier.size(16.dp),Color.White)},
                                    trailingText="",
                                    onClick={query="";entry.onOpen()},
                                )
                            }
                        }
                    }
                } else when(page) {
                    null -> {
                        RexSettingsGroup {
                            RexSettingsRow(
                                title="General",
                                badgeColor=Color(0xFF6B7280),
                                icon={ChromeSymbol(ChromeIcon.SETTINGS,Modifier.size(16.dp),Color.White)},
                                onClick={page=SettingsPage.GENERAL},
                            )
                            RexSettingsDivider()
                            RexSettingsRow(
                                title="Connections & Bell",
                                badgeColor=Color(0xFF9333EA),
                                icon={ChromeSymbol(ChromeIcon.SERVER,Modifier.size(16.dp),Color.White)},
                                badgeCount=serverCount.takeIf {it>0},
                                onClick={page=SettingsPage.CONNECTIONS},
                            )
                        }
                        RexSettingsGroup {
                            RexSettingsRow(
                                title="Appearance",
                                badgeColor=Color(0xFF3B82F6),
                                icon={ChromeSymbol(if(dark) ChromeIcon.MOON else ChromeIcon.SUN,Modifier.size(16.dp),Color.White)},
                                trailingText=appearanceLabel,
                                onClick=onAppearance,
                            )
                            RexSettingsDivider()
                            RexSettingsRow(
                                title="Font & Text Size",
                                badgeColor=Color(0xFFF59E0B),
                                icon={Text("Aa",fontSize=12.sp,fontWeight=FontWeight.Bold,color=Color.White)},
                                trailingText=themeName,
                                onClick=onFont,
                            )
                            RexSettingsDivider()
                            RexSettingsRow(
                                title="Tabs & Panes",
                                badgeColor=Color(0xFF14B8A6),
                                icon={ChromeSymbol(ChromeIcon.SPLIT,Modifier.size(16.dp),Color.White)},
                                onClick={page=SettingsPage.LAYOUT},
                            )
                        }
                        RexSettingsGroup {
                            RexSettingsRow(
                                title="Keyboard",
                                badgeColor=Color(0xFF475569),
                                icon={ChromeSymbol(ChromeIcon.KEYBOARD,Modifier.size(16.dp),Color.White)},
                                onClick={page=SettingsPage.KEYBOARD},
                            )
                        }
                        RexSettingsGroup {
                            RexSettingsRow(
                                title="About Rexling",
                                badgeColor=Color(0xFFEC4899),
                                icon={Text("i",fontSize=14.sp,fontWeight=FontWeight.Bold,color=Color.White)},
                                trailingText=versionLabel,
                                onClick=onAbout,
                            )
                        }
                    }

                    SettingsPage.GENERAL -> {
                        SettingsSection("Display",compact=true) {
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text("Compact top bar",style=SettingsType.paneTitle)
                                PreferenceSegments(CompactHeaderMode.entries,compactHeaderMode,{it.label},showCheck=true,onSelect=onCompactHeaderMode)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(immersiveStatusBar,role=Role.Switch,onValueChange=onImmersiveStatusBar)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Immersive mode",style=SettingsType.row)
                                    Text("Hide the Android status bar. Swipe down from the top to show it briefly.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=immersiveStatusBar,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(tintWithTheme,role=Role.Switch,onValueChange=onTintWithTheme)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Tint with theme",style=SettingsType.row)
                                    Text("Subtly tint app surfaces and bars with the active terminal theme.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=tintWithTheme,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(fadeUnfocusedPanes,role=Role.Switch,onValueChange=onFadeUnfocusedPanes)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Fade unfocused panes",style=SettingsType.row)
                                    Text("Softly dim inactive panes when viewing multiple panes side by side.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=fadeUnfocusedPanes,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(preferGeneratedTitles,role=Role.Switch,onValueChange=onPreferGeneratedTitles)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Prefer generated titles",style=SettingsType.row)
                                    Text("Show the running program name instead of long shell or OSC window titles.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=preferGeneratedTitles,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp)) {
                                Text("Keep screen awake",style=SettingsType.row)
                                Text("Applies while Rexling is in the foreground.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                KeepScreenAwake.entries.forEach {mode->
                                    Row(Modifier.fillMaxWidth().selectable(mode==keepScreenAwake,role=Role.RadioButton,onClick={onKeepScreenAwake(mode)}).padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                                        RadioButton(selected=mode==keepScreenAwake,onClick=null)
                                        Column(Modifier.padding(start=8.dp)) {
                                            Text(mode.label,style=SettingsType.row)
                                            Text(mode.detail,style=SettingsType.detail,color=colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        SettingsSection("Terminal",compact=true) {
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text("Terminal padding",style=SettingsType.paneTitle)
                                PreferenceSegments(TerminalPaddingMode.entries,terminalPadding,{it.label},showCheck=true,onSelect=onTerminalPadding)
                            }
                            SettingsDivider()
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text("Line height",style=SettingsType.paneTitle)
                                PreferenceSegments(TerminalLineHeight.entries,terminalLineHeight,{it.label},showCheck=false,onSelect=onTerminalLineHeight)
                            }
                            SettingsDivider()
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text("Cursor style",style=SettingsType.paneTitle)
                                PreferenceSegments(TerminalCursorStyle.entries,terminalCursorStyle,{it.label},showCheck=false,onSelect=onTerminalCursorStyle)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(terminalCursorBlink,role=Role.Switch,onValueChange=onTerminalCursorBlink)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Blinking cursor",style=SettingsType.row)
                                    Text("Allow the terminal cursor to blink when requested by the program.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=terminalCursorBlink,onCheckedChange=null)
                            }
                        }
                        SettingsSection("Selection",compact=true) {
                            Row(Modifier.fillMaxWidth().toggleable(copyOnSelection,role=Role.Switch,onValueChange=onCopyOnSelection)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Copy on selection",style=SettingsType.row)
                                    Text("Automatically copy selected terminal text to the clipboard with haptic feedback.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=copyOnSelection,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(playAnimationOnCopy,role=Role.Switch,onValueChange=onPlayAnimationOnCopy)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Play animation on copy",style=SettingsType.row)
                                    Text("Subtle shimmer and micro-pulse across copied text.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=playAnimationOnCopy,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(roundedSelectionCorners,role=Role.Switch,onValueChange=onRoundedSelectionCorners)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Rounded selection corners",style=SettingsType.row)
                                    Text("Softly round the corners of terminal text highlights.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=roundedSelectionCorners,onCheckedChange=null)
                            }
                        }
                        SettingsSection("Port forwarding",compact=true) {
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp)) {
                                Text("When the phone port is in use",style=SettingsType.row)
                                Text("Prefer the remote port number. Only Rexling forwards can be replaced.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                PortConflictPolicy.entries.forEach {choice->
                                    Row(Modifier.fillMaxWidth().selectable(PortForwards.policy==choice,role=Role.RadioButton,onClick={PortForwards.changePolicy(choice)}).padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                        RadioButton(selected=PortForwards.policy==choice,onClick=null)
                                        Text(choice.label,Modifier.padding(start=8.dp),style=SettingsType.row)
                                    }
                                }
                            }
                        }
                        SettingsSection("Experimental",compact=true) {
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                                    Text("Cursor shaders",style=SettingsType.row)
                                    Text("Animated motion trail when the terminal cursor jumps or moves.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                val rows=listOf(
                                    listOf(TerminalCursorShader.OFF,TerminalCursorShader.COMET,TerminalCursorShader.WARP,TerminalCursorShader.SWEEP),
                                    listOf(TerminalCursorShader.BLAZE,TerminalCursorShader.TAPERED,TerminalCursorShader.RAINBOW),
                                )
                                rows.forEach {rowItems->
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                        rowItems.forEach {preset->
                                            val selected=preset==terminalCursorShader
                                            val pillShape=RoundedCornerShape(10.dp)
                                            Box(
                                                Modifier
                                                    .weight(1f)
                                                    .clip(pillShape)
                                                    .background(if(selected) colors.primaryContainer else colors.onSurface.copy(alpha=if(dark) 0.08f else 0.05f))
                                                    .border(
                                                        width=if(selected) 1.dp else 0.5.dp,
                                                        color=if(selected) colors.primary.copy(alpha=0.6f) else colors.outlineVariant.copy(alpha=0.35f),
                                                        shape=pillShape,
                                                    )
                                                    .selectable(selected=selected,role=Role.RadioButton,onClick={onTerminalCursorShader(preset)})
                                                    .padding(vertical=8.dp),
                                                contentAlignment=Alignment.Center,
                                            ) {
                                                Text(
                                                    preset.label,
                                                    style=SettingsType.detail,
                                                    fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color=if(selected) colors.onPrimaryContainer else colors.onSurface,
                                                    maxLines=1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(value=codexTitleAttention,role=Role.Switch,onValueChange=onCodexTitleAttention)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Codex title attention",style=SettingsType.row)
                                    Text("Use Codex’s explicit Action Required title when its status stays Working. Depends on Codex’s title format.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=codexTitleAttention,onCheckedChange=null)
                            }
                        }
                    }

                    SettingsPage.LAYOUT -> {
                        SettingsSection("Tab bar style",compact=true) {
                            Row(Modifier.fillMaxWidth().toggleable(floatingTabBar,role=Role.Switch,onValueChange=onFloatingTabBar)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Floating glass tab bar",style=SettingsType.row)
                                    Text("Use Rex iOS-style floating frosted-glass capsule for bottom tabs.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=floatingTabBar,onCheckedChange=null)
                            }
                        }
                        TabLayoutPreferences(tabLayouts,tabWidth,onTabLayout)
                        PaneLayoutPreferences(paneLayouts,paneOrientation,onPaneLayout,minimizeFloatingPanes,onMinimizeFloatingPanes)
                    }

                    SettingsPage.KEYBOARD -> {
                        SettingsSection("Keyboard",compact=true) {
                            SettingsRow("Keyboard toolbar","Customize buttons, Cmd key, and pinned shortcuts",SettingsGlyph.COMMAND,onToolbar)
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(toolbarWithKeyboardOnly,role=Role.Switch,onValueChange=onToolbarWithKeyboardOnly)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Show toolbar only with keyboard",style=SettingsType.row)
                                    Text("Hide the key row when the keyboard closes.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=toolbarWithKeyboardOnly,onCheckedChange=null)
                            }
                            if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S) {
                                SettingsDivider()
                                Row(Modifier.fillMaxWidth().toggleable(toolbarSystemColors,role=Role.Switch,onValueChange=onToolbarSystemColors)
                                    .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                        Text("Use system colors for toolbar",style=SettingsType.row)
                                        Text("Fade to Android’s light or dark palette when the keyboard opens.",
                                            style=SettingsType.detail,color=colors.onSurfaceVariant)
                                    }
                                    Switch(checked=toolbarSystemColors,onCheckedChange=null)
                                }
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(arrowJoystickEnabled,role=Role.Switch,onValueChange=onArrowJoystick)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Use joystick for arrows",style=SettingsType.row)
                                    Text(if(arrowJoystickEnabled) "Hold and slide; double-tap for arrow buttons" else "Tap for arrow buttons",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=arrowJoystickEnabled,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(enterSubmits,role=Role.Switch,onValueChange=onEnterSubmits)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Keyboard Enter sends",style=SettingsType.row)
                                    Text(if(enterSubmits) "Submits, like a hardware Enter. Hold toolbar Shift for a newline." else "A newline. Programs such as Claude Code insert a line instead of submitting.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=enterSubmits,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(separateSendAndNewline,role=Role.Switch,onValueChange=onSeparateSendAndNewline)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Adaptive toolbar Enter",style=SettingsType.row)
                                    Text("In Claude Code, Codex, OpenCode, and Pi, the toolbar offers the action your Android Enter key doesn’t.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=separateSendAndNewline,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(hideKeyboardAfterSending,role=Role.Switch,onValueChange=onHideKeyboardAfterSending)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Hide keyboard after sending",style=SettingsType.row)
                                    Text("After sending with the toolbar, or with Android Enter when Keyboard Enter sends is on.",
                                        style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=hideKeyboardAfterSending,onCheckedChange=null)
                            }
                            SettingsDivider()
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text("Ctrl shortcuts",style=SettingsType.paneTitle)
                                Text("Open the ^ shortcut list with",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                PreferenceSegments(ControlShortcutGesture.entries,shortcutGesture,
                                    {if(it==ControlShortcutGesture.HOLD) "Hold" else "Double tap"},showCheck=true,onSelect=onShortcutGesture)
                            }
                            SettingsDivider()
                            SettingsRow("Ctrl shortcut buttons","Customize keys and key sequences",SettingsGlyph.COMMAND,onControlItems)
                            SettingsDivider()
                            SettingsRow("Neovim shortcuts","Customize the floating key menu",SettingsGlyph.COMMAND,onNeovim)
                        }
                    }

                    SettingsPage.CONNECTIONS -> {
                        SettingsSection("Connections",compact=true) {
                            SettingsRow("Network","Built-in Tailscale and control server",SettingsGlyph.NETWORK,onNetwork)
                            SettingsDivider()
                            SettingsRow("SSH keys","Save and reuse private keys across servers",SettingsGlyph.KEY,onSshKeys)
                            SettingsDivider()
                            SettingsRow("Background alerts","Task completions and attention alerts",SettingsGlyph.ALERTS,onAlerts)
                        }
                        SettingsSection("Terminal bell",compact=true) {
                            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text("Bell behavior",style=SettingsType.row)
                                Text("Subtle pane edge glow and haptic pulse when a program rings BEL.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                PreferenceSegments(TerminalBellMode.entries,terminalBellMode,{it.label},showCheck=true,onSelect=onTerminalBellMode)
                            }
                            SettingsDivider()
                            Row(Modifier.fillMaxWidth().toggleable(terminalBellSound,role=Role.Switch,onValueChange=onTerminalBellSound)
                                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text("Play bell sound",style=SettingsType.row)
                                    Text("Play the system notification tone on terminal bell.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                                }
                                Switch(checked=terminalBellSound,onCheckedChange=null)
                            }
                        }
                    }
                }
            }

            // Rex iOS style bottom "Search Settings" capsule
            if(page==null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal=16.dp,vertical=8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.onSurface.copy(alpha=if(dark) 0.10f else 0.06f))
                        .border(0.5.dp,colors.onSurface.copy(alpha=if(dark) 0.14f else 0.10f),RoundedCornerShape(999.dp))
                        .padding(horizontal=14.dp,vertical=10.dp),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(8.dp),
                ) {
                    ChromeSymbol(ChromeIcon.SEARCH,Modifier.size(16.dp),colors.onSurfaceVariant)
                    Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart) {
                        if(query.isEmpty()) {
                            Text("Search Settings",style=SettingsType.row,color=colors.onSurfaceVariant)
                        }
                        BasicTextField(
                            value=query,
                            onValueChange={query=it},
                            singleLine=true,
                            textStyle=SettingsType.row.copy(color=colors.onSurface),
                            cursorBrush=SolidColor(colors.primary),
                            modifier=Modifier.fillMaxWidth(),
                        )
                    }
                    if(query.isNotEmpty()) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.onSurface.copy(alpha=0.14f))
                                .clickable(role=Role.Button) {query=""},
                            contentAlignment=Alignment.Center,
                        ) {
                            ChromeSymbol(ChromeIcon.CLOSE,Modifier.size(12.dp),colors.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun TabLayoutPreferences(layouts: Map<TabWidthClass,TabBarLayout>,window: Pair<TabWidthClass,Int>,
    onChange: (TabWidthClass,TabBarLayout)->Unit) {
    val (current,widthDp)=window
    var editing by rememberSaveable(current) {mutableStateOf<TabWidthClass?>(current)}
    PreferenceProfiles("Tabs by window width","Follows the width available to Rexling, including in split screen.",
        Modifier.testTag("Tab width profiles")) {
        TabWidthClass.entries.forEachIndexed {index,profile->
            if(index>0) ProfileDivider()
            TabLayoutProfile(profile,layouts[profile] ?: TabBarLayout(),profile==current,widthDp,profile==editing,
                onToggle={editing=if(editing==profile) null else profile},onChange={onChange(profile,it)})
        }
    }
}

@Composable private fun PaneLayoutPreferences(layouts: Map<PaneOrientation,Boolean>,current: PaneOrientation,
    onChange: (PaneOrientation,Boolean)->Unit,minimizeFloatingPanes: Boolean,onMinimizeFloatingPanes: (Boolean)->Unit) {
    var editing by rememberSaveable(current) {mutableStateOf<PaneOrientation?>(current)}
    PreferenceProfiles("Panes by orientation","Applies in full screen on an unfolded foldable or tablet.") {
        PaneOrientation.entries.forEachIndexed {index,orientation->
            if(index>0) ProfileDivider()
            val multiple=layouts[orientation]==true
            val expanded=orientation==editing
            PreferenceProfile(orientation.title,paneLayoutLabel(multiple),orientation==current,expanded,
                onToggle={editing=if(expanded) null else orientation},icon={PaneOrientationGlyph(orientation,expanded)}) {
                PreferenceSegments(listOf(false,true),multiple,::paneLayoutLabel,
                    showCheck=true,onSelect={onChange(orientation,it)})
            }
        }
        ProfileDivider()
        Row(Modifier.fillMaxWidth().toggleable(minimizeFloatingPanes,role=Role.Switch,onValueChange=onMinimizeFloatingPanes)
            .padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Text("Minimize floating panes",style=SettingsType.paneTitle)
                Text("Show floating panes in a corner dock. Swipe between tiled panes.",style=SettingsType.detail,
                    color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked=minimizeFloatingPanes,onCheckedChange=null)
        }
    }
}

private fun paneLayoutLabel(multiple: Boolean)=if(multiple) "Multiple panes" else "Single pane"

@Composable private fun PreferenceProfiles(title: String,description: String,modifier: Modifier=Modifier,content: @Composable ColumnScope.()->Unit) {
    val colors=MaterialTheme.colorScheme
    val border=colors.outlineVariant.copy(alpha=.65f)
    Surface(modifier.fillMaxWidth(),
        shape=RoundedCornerShape(16.dp),color=colors.surface,border=BorderStroke(.5.dp,border)) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Column(Modifier.padding(horizontal=4.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(title,style=SettingsType.paneTitle,color=colors.primary)
                Text(description,style=SettingsType.detail,color=colors.onSurfaceVariant)
            }
            Surface(shape=RoundedCornerShape(12.dp),color=colors.surfaceVariant.copy(alpha=.25f),border=BorderStroke(.5.dp,border)) {
                Column(Modifier.fillMaxWidth(),content=content)
            }
        }
    }
}

@Composable private fun ProfileDivider() {
    HorizontalDivider(thickness=.5.dp,color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.65f))
}

@Composable private fun TabLayoutProfile(profile: TabWidthClass,layout: TabBarLayout,current: Boolean,widthDp: Int,
    expanded: Boolean,onToggle: ()->Unit,onChange: (TabBarLayout)->Unit) {
    val description=when(profile) {
        TabWidthClass.NARROW->"Phones and small split-screen windows"
        TabWidthClass.MEDIUM->"Folded foldables and larger split-screen windows"
        TabWidthClass.WIDE->"Tablets and unfolded foldables"
    }
    val summary=if(layout.side) "${layout.position.label} tabs · ${layout.style.label.lowercase()}" else "Bottom tabs"
    PreferenceProfile(profile.title,summary,current,expanded,onToggle,description,icon={TabWidthGlyph(profile,expanded)}) {
        Text("Position",style=SettingsType.paneTitle)
        PreferenceSegments(TabBarPosition.entries,layout.position,{it.label}) {onChange(layout.copy(position=it))}
        if(layout.side) {
            Spacer(Modifier.height(2.dp))
            Text("Sidebar style",style=SettingsType.paneTitle)
            PreferenceSegments(TabRailStyle.entries,layout.style,{it.label}) {onChange(layout.copy(style=it))}
        }
        Text(if(current && widthDp>0) "${profile.range} · This window is $widthDp dp" else profile.range,
            style=SettingsType.paneDetail,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun PreferenceProfile(title: String,summary: String,current: Boolean,expanded: Boolean,
    onToggle: ()->Unit,description: String?=null,icon: @Composable ()->Unit,content: @Composable ColumnScope.()->Unit) {
    val colors=MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(if(expanded) colors.surface else Color.Transparent)) {
        Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onToggle)
            .semantics {stateDescription=if(expanded) "Expanded" else "Collapsed"}.padding(horizontal=12.dp,vertical=12.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            icon()
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(title,style=SettingsType.paneTitle)
                    if(current) Surface(shape=RoundedCornerShape(6.dp),color=colors.primaryContainer,contentColor=colors.onPrimaryContainer) {
                        Text("Now",Modifier.padding(horizontal=6.dp,vertical=1.dp),style=SettingsType.paneDetail)
                    }
                }
                description?.let {Text(it,style=SettingsType.detail,color=colors.onSurfaceVariant)}
                if(!expanded) Text(summary,style=SettingsType.paneDetail,color=colors.onSurfaceVariant)
            }
            ChromeSymbol(ChromeIcon.CHEVRON,Modifier.size(16.dp).rotate(if(expanded) 180f else 0f),colors.onSurfaceVariant)
        }
        if(expanded) Column(Modifier.fillMaxWidth().padding(start=62.dp,end=12.dp,bottom=12.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun <T> PreferenceSegments(options: List<T>,selected: T,label: (T)->String,showCheck: Boolean=false,onSelect: (T)->Unit) {
    val colors=MaterialTheme.colorScheme
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed {index,option->
            val active=option==selected
            SegmentedButton(selected=active,onClick={onSelect(option)},
                shape=SegmentedButtonDefaults.itemShape(index,options.size),icon={if(showCheck) SegmentedButtonDefaults.Icon(active)},
                colors=SegmentedButtonDefaults.colors(activeContainerColor=colors.primaryContainer,activeContentColor=colors.onPrimaryContainer)) {
                Text(label(option),style=SettingsType.paneDetail,fontWeight=if(active) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable private fun TabWidthGlyph(width: TabWidthClass,active: Boolean) {
    val colors=MaterialTheme.colorScheme
    val strokeColor=if(active) colors.primary else colors.onSurfaceVariant
    Canvas(Modifier.size(40.dp,32.dp)) {
        val deviceWidth=when(width) {
            TabWidthClass.NARROW->12.dp
            TabWidthClass.MEDIUM->20.dp
            TabWidthClass.WIDE->34.dp
        }.toPx()
        val height=26.dp.toPx()
        val corner=CornerRadius(3.5.dp.toPx())
        val stroke=1.5.dp.toPx()
        val origin=Offset((size.width-deviceWidth)/2,(size.height-height)/2)
        val device=Size(deviceWidth,height)
        if(active) drawRoundRect(colors.primaryContainer,origin,device,corner)
        drawRoundRect(strokeColor,origin,device,corner,style=Stroke(stroke))
        if(width!=TabWidthClass.NARROW) {
            val hinge=if(width==TabWidthClass.WIDE) center.x else origin.x+4.dp.toPx()
            val inset=if(width==TabWidthClass.WIDE) 0.dp else 3.dp
            drawLine(strokeColor,Offset(hinge,origin.y+inset.toPx()),Offset(hinge,origin.y+height-inset.toPx()),stroke)
        }
    }
}

@Composable private fun PaneOrientationGlyph(orientation: PaneOrientation,active: Boolean) {
    val colors=MaterialTheme.colorScheme
    Canvas(Modifier.size(40.dp,32.dp)) {
        val portrait=orientation==PaneOrientation.PORTRAIT
        val device=if(portrait) Size(18.dp.toPx(),28.dp.toPx()) else Size(28.dp.toPx(),18.dp.toPx())
        val origin=Offset((size.width-device.width)/2,(size.height-device.height)/2)
        val corner=CornerRadius(3.5.dp.toPx())
        if(active) drawRoundRect(colors.primaryContainer,origin,device,corner)
        drawRoundRect(if(active) colors.primary else colors.onSurfaceVariant,origin,device,corner,style=Stroke(1.5.dp.toPx()))
    }
}

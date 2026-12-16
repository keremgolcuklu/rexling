package dev.shulhi.rex

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class SettingsPage(val title: String) {
    APPEARANCE("Appearance"),
    TERMINAL("Terminal"),
    LAYOUT("Tabs & Panes"),
    KEYBOARD("Keyboard"),
    CONNECTIONS("Connections & Bell"),
    GENERAL("General"),
}

@Composable
private fun SettingsSquircleBadge(
    tint: Color,
    icon: @Composable () -> Unit,
) {
    val top = Color(
        red = (tint.red + (1f - tint.red) * 0.16f).coerceIn(0f, 1f),
        green = (tint.green + (1f - tint.green) * 0.16f).coerceIn(0f, 1f),
        blue = (tint.blue + (1f - tint.blue) * 0.16f).coerceIn(0f, 1f),
        alpha = tint.alpha,
    )
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.5.dp))
            .background(Brush.verticalGradient(listOf(top, tint))),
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
    subtitle: String = "",
    trailingText: String = "",
    badgeCount: Int? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isBlank()) 50.dp else 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (subtitle.isBlank()) 10.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsSquircleBadge(badgeColor, icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = SettingsType.row,
                color = colors.onSurface,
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
        if (badgeCount != null && badgeCount > 0) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(colors.primaryContainer)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    badgeCount.toString(),
                    style = SettingsType.detail,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onPrimaryContainer,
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
        ChromeSymbol(ChromeIcon.RIGHT, Modifier.size(14.dp), colors.onSurfaceVariant.copy(alpha = 0.5f))
    }
}

@Composable
private fun RexSettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = groupedCardSurface(dark),
        border = BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = if (dark) 0.24f else 0.22f)),
    ) {
        Column(content = content)
    }
}

@Composable
internal fun RexSettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            title.uppercase(),
            Modifier.padding(start = 14.dp),
            style = SettingsType.section,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RexSettingsGroup(content = content)
    }
}

@Composable
private fun RexSettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 58.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
    )
}

@Composable
internal fun RexSettingsInsetDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
    )
}

@Composable
private fun RexToggleRow(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = SettingsType.row, color = colors.onSurface)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = SettingsType.detail, color = colors.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> RexSegmentRow(
    title: String,
    subtitle: String = "",
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = SettingsType.row, color = colors.onSurface)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = SettingsType.detail, color = colors.onSurfaceVariant)
            }
        }
        PreferenceSegments(options, selected, label, onSelect = onSelect)
    }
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
    appZoomLevels: Map<TabWidthClass,Int> = emptyMap(),onAppZoom: (TabWidthClass,Int)->Unit={_,_->},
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
    terminalCursorForceStyle: Boolean=false,onTerminalCursorForceStyle: (Boolean)->Unit={},
    terminalCursorBlinkSpeed: TerminalCursorBlinkSpeed=TerminalCursorBlinkSpeed.NORMAL,onTerminalCursorBlinkSpeed: (TerminalCursorBlinkSpeed)->Unit={},
    terminalCursorShader: TerminalCursorShader=TerminalCursorShader.OFF,onTerminalCursorShader: (TerminalCursorShader)->Unit={},
    terminalLineHeight: TerminalLineHeight=TerminalLineHeight.TIGHT,onTerminalLineHeight: (TerminalLineHeight)->Unit={},
    terminalFontFamily: TerminalFontFamily=TerminalFontFamily.JETBRAINS_NERD,onTerminalFontFamily: (TerminalFontFamily)->Unit={},
    terminalLigatures: Boolean=false,onTerminalLigatures: (Boolean)->Unit={},
    terminalSmoothScrolling: Boolean=true,onTerminalSmoothScrolling: (Boolean)->Unit={},
    matchProgramBackgrounds: Boolean=false,onMatchProgramBackgrounds: (Boolean)->Unit={},
    floatingNetworkDiagnostics: Boolean=false,onFloatingNetworkDiagnostics: (Boolean)->Unit={},
    appIcon: AppIconOption=AppIconOption.DEFAULT,onAppIcon: (AppIconOption)->Unit={},
    fontSize: Float=12f,onFontSizeChange: (Float)->Unit={},
    preferGeneratedTitles: Boolean=false,onPreferGeneratedTitles: (Boolean)->Unit={},
    keyboardSuggestions: Boolean=false,onKeyboardSuggestions: (Boolean)->Unit={},
    keepKeyboardOpen: Boolean=false,onKeepKeyboardOpen: (Boolean)->Unit={},
    openKeyboardManually: Boolean=false,onOpenKeyboardManually: (Boolean)->Unit={},
    keyboardToolbarUseSymbols: Boolean=true,onKeyboardToolbarUseSymbols: (Boolean)->Unit={},
    keyboardToolbarHaptics: Boolean=true,onKeyboardToolbarHaptics: (Boolean)->Unit={},
    appearance: Appearance=Appearance.SYSTEM,onAppearanceChange: (Appearance)->Unit={},
    themes: List<AppTheme> = emptyList(),lightTheme: AppTheme?=null,darkTheme: AppTheme?=null,onThemeSelect: (String)->Unit={},
    initialPage: SettingsPage?=null,onPageChange: (SettingsPage?)->Unit={},
    appearanceLabel: String="",themeName: String="",serverCount: Int=0,versionLabel: String="") {
    val frost=Modifier.drawerFrost(hazeState,BottomSheetDefaults.ExpandedShape)
    var page by rememberSaveable(initialPage) {mutableStateOf(initialPage)}
    var themeEditingDark by rememberSaveable {mutableStateOf<Boolean?>(null)}
    var themeQuery by rememberSaveable {mutableStateOf("")}
    fun navigate(next: SettingsPage?) {page=next;themeEditingDark=null;themeQuery="";onPageChange(next)}
    var query by rememberSaveable {mutableStateOf("")}
    BackHandler(enabled=themeEditingDark!=null || page!=null) {
        if(themeEditingDark!=null) {themeEditingDark=null;themeQuery=""}
        else navigate(null)
    }
    DrawerSheet(onClose) {dismiss->
        val colors=MaterialTheme.colorScheme
        val dark=colors.surface.luminance()<=.5f
        val sheetShape=BottomSheetDefaults.ExpandedShape
        Column(
            frost
                .background(groupedSheetCanvas(dark).copy(alpha=0.94f),sheetShape)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
        ) {
            DrawerHandle(dismiss)
            // Unified centered header across root and subpages (draggable to dismiss)
            Box(Modifier.fillMaxWidth().heightIn(min=54.dp).drawerDragHandle().padding(horizontal=18.dp,vertical=4.dp)) {
                if(page==null) {
                    Text(
                        "Settings",
                        Modifier.align(Alignment.Center),
                        style=SettingsType.subpageTitle,
                        color=colors.onSurface,
                    )
                } else {
                    SheetGlassButton(
                        ChromeIcon.LEFT,
                        if(themeEditingDark!=null) "Back to appearance" else "Back to settings",
                        Modifier.align(Alignment.CenterStart),
                    ) {
                        if(themeEditingDark!=null) {themeEditingDark=null;themeQuery=""}
                        else navigate(null)
                    }
                    Text(
                        when(themeEditingDark) {
                            true -> "Dark theme"
                            false -> "Light theme"
                            null -> page?.title.orEmpty()
                        },
                        Modifier.align(Alignment.Center),
                        style=SettingsType.subpageTitle,
                        color=colors.onSurface,
                    )
                }
                SheetGlassButton(
                    ChromeIcon.CLOSE,
                    "Close settings",
                    Modifier.align(Alignment.CenterEnd),
                    onClick=dismiss,
                )
            }

            if(themeEditingDark!=null && lightTheme!=null && darkTheme!=null) {
                val editingDark=themeEditingDark==true
                val selected=if(editingDark) darkTheme else lightTheme
                ThemePickerGrid(
                    themes=themes,
                    darkMode=editingDark,
                    selectedId=selected.id,
                    query=themeQuery,
                    onQuery={themeQuery=it},
                    onSelect={id->onThemeSelect(id);themeEditingDark=null;themeQuery=""},
                )
            } else Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max=580.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal=16.dp)
                    .padding(top=10.dp,bottom=14.dp),
                verticalArrangement=Arrangement.spacedBy(18.dp),
            ) {
                val trimmed=query.trim()
                if(page==null && trimmed.isNotBlank()) {
                    SettingsSearchResults(
                        trimmed=trimmed,
                        onNavigate={navigate(it)},
                        onFont=onFont,onToolbar=onToolbar,onControlItems=onControlItems,onNeovim=onNeovim,
                        onNetwork=onNetwork,onSshKeys=onSshKeys,onAlerts=onAlerts,onAbout=onAbout,
                        onClearQuery={query=""},
                    )
                } else when(page) {
                    null -> SettingsRootPage(
                        dark=dark,appearanceLabel=appearanceLabel,serverCount=serverCount,versionLabel=versionLabel,
                        onNavigate={navigate(it)},onAbout=onAbout,
                    )
                    SettingsPage.APPEARANCE -> AppearanceSettingsPage(
                        dark=dark,appearance=appearance,appearanceLabel=appearanceLabel,themeName=themeName,
                        lightTheme=lightTheme,darkTheme=darkTheme,
                        onAppearance=onAppearance,onAppearanceChange=onAppearanceChange,
                        onEditTheme={isDark->themeEditingDark=isDark;themeQuery=""},
                        tintWithTheme=tintWithTheme,onTintWithTheme=onTintWithTheme,
                        compactHeaderMode=compactHeaderMode,onCompactHeaderMode=onCompactHeaderMode,
                        immersiveStatusBar=immersiveStatusBar,onImmersiveStatusBar=onImmersiveStatusBar,
                        appZoomLevels=appZoomLevels,currentTabWidth=tabWidth.first,onAppZoom=onAppZoom,
                        preferGeneratedTitles=preferGeneratedTitles,onPreferGeneratedTitles=onPreferGeneratedTitles,
                        matchProgramBackgrounds=matchProgramBackgrounds,onMatchProgramBackgrounds=onMatchProgramBackgrounds,
                    )
                    SettingsPage.TERMINAL -> TerminalSettingsPage(
                        dark=dark,
                        terminalFontFamily=terminalFontFamily,onTerminalFontFamily=onTerminalFontFamily,
                        terminalLigatures=terminalLigatures,onTerminalLigatures=onTerminalLigatures,
                        fontSize=fontSize,onFontSizeChange=onFontSizeChange,onFont=onFont,
                        terminalLineHeight=terminalLineHeight,onTerminalLineHeight=onTerminalLineHeight,
                        terminalPadding=terminalPadding,onTerminalPadding=onTerminalPadding,
                        terminalCursorStyle=terminalCursorStyle,onTerminalCursorStyle=onTerminalCursorStyle,
                        terminalCursorBlinkSpeed=terminalCursorBlinkSpeed,onTerminalCursorBlinkSpeed=onTerminalCursorBlinkSpeed,
                        terminalCursorForceStyle=terminalCursorForceStyle,onTerminalCursorForceStyle=onTerminalCursorForceStyle,
                        terminalCursorShader=terminalCursorShader,onTerminalCursorShader=onTerminalCursorShader,
                        terminalSmoothScrolling=terminalSmoothScrolling,onTerminalSmoothScrolling=onTerminalSmoothScrolling,
                        copyOnSelection=copyOnSelection,onCopyOnSelection=onCopyOnSelection,
                        playAnimationOnCopy=playAnimationOnCopy,onPlayAnimationOnCopy=onPlayAnimationOnCopy,
                        roundedSelectionCorners=roundedSelectionCorners,onRoundedSelectionCorners=onRoundedSelectionCorners,
                    )
                    SettingsPage.LAYOUT -> LayoutSettingsPage(
                        floatingTabBar=floatingTabBar,onFloatingTabBar=onFloatingTabBar,
                        fadeUnfocusedPanes=fadeUnfocusedPanes,onFadeUnfocusedPanes=onFadeUnfocusedPanes,
                        tabLayouts=tabLayouts,tabWidth=tabWidth,onTabLayout=onTabLayout,
                        paneLayouts=paneLayouts,paneOrientation=paneOrientation,onPaneLayout=onPaneLayout,
                        minimizeFloatingPanes=minimizeFloatingPanes,onMinimizeFloatingPanes=onMinimizeFloatingPanes,
                    )
                    SettingsPage.KEYBOARD -> KeyboardSettingsPage(
                        onToolbar=onToolbar,
                        keyboardToolbarUseSymbols=keyboardToolbarUseSymbols,onKeyboardToolbarUseSymbols=onKeyboardToolbarUseSymbols,
                        keyboardToolbarHaptics=keyboardToolbarHaptics,onKeyboardToolbarHaptics=onKeyboardToolbarHaptics,
                        toolbarWithKeyboardOnly=toolbarWithKeyboardOnly,onToolbarWithKeyboardOnly=onToolbarWithKeyboardOnly,
                        toolbarSystemColors=toolbarSystemColors,onToolbarSystemColors=onToolbarSystemColors,
                        keyboardSuggestions=keyboardSuggestions,onKeyboardSuggestions=onKeyboardSuggestions,
                        keepKeyboardOpen=keepKeyboardOpen,onKeepKeyboardOpen=onKeepKeyboardOpen,
                        openKeyboardManually=openKeyboardManually,onOpenKeyboardManually=onOpenKeyboardManually,
                        arrowJoystickEnabled=arrowJoystickEnabled,onArrowJoystick=onArrowJoystick,
                        enterSubmits=enterSubmits,onEnterSubmits=onEnterSubmits,
                        separateSendAndNewline=separateSendAndNewline,onSeparateSendAndNewline=onSeparateSendAndNewline,
                        hideKeyboardAfterSending=hideKeyboardAfterSending,onHideKeyboardAfterSending=onHideKeyboardAfterSending,
                        shortcutGesture=shortcutGesture,onShortcutGesture=onShortcutGesture,
                        onControlItems=onControlItems,onNeovim=onNeovim,
                    )
                    SettingsPage.CONNECTIONS -> ConnectionsSettingsPage(
                        onNetwork=onNetwork,onSshKeys=onSshKeys,onAlerts=onAlerts,
                        terminalBellMode=terminalBellMode,onTerminalBellMode=onTerminalBellMode,
                        terminalBellSound=terminalBellSound,onTerminalBellSound=onTerminalBellSound,
                    )
                    SettingsPage.GENERAL -> GeneralSettingsPage(
                        appIcon=appIcon,onAppIcon=onAppIcon,
                        keepScreenAwake=keepScreenAwake,onKeepScreenAwake=onKeepScreenAwake,
                        floatingNetworkDiagnostics=floatingNetworkDiagnostics,onFloatingNetworkDiagnostics=onFloatingNetworkDiagnostics,
                        codexTitleAttention=codexTitleAttention,onCodexTitleAttention=onCodexTitleAttention,
                    )
                }
            }

            // Rex iOS style bottom "Search Settings" capsule
            if(page==null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal=16.dp,vertical=10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(groupedCardSurface(dark))
                        .border(0.5.dp,colors.outlineVariant.copy(alpha=if(dark) 0.24f else 0.26f),RoundedCornerShape(999.dp))
                        .padding(horizontal=14.dp,vertical=11.dp),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(9.dp),
                ) {
                    ChromeSymbol(ChromeIcon.SEARCH,Modifier.size(16.dp),colors.onSurfaceVariant)
                    Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart) {
                        if(query.isEmpty()) {
                            Text("Search Settings",style=SettingsType.row,fontWeight=FontWeight.Normal,color=colors.onSurfaceVariant)
                        }
                        BasicTextField(
                            value=query,
                            onValueChange={query=it},
                            singleLine=true,
                            textStyle=SettingsType.row.copy(fontWeight=FontWeight.Normal,color=colors.onSurface),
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

@Composable private fun <T> RexPillGrid(
    rows: List<List<T>>,
    selected: T,
    dark: Boolean,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val colors=MaterialTheme.colorScheme
    val pillShape=RoundedCornerShape(11.dp)
    rows.forEach {rowItems->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            rowItems.forEach {option->
                val isSelected=option==selected
                Box(
                    Modifier
                        .weight(1f)
                        .clip(pillShape)
                        .background(if(isSelected) colors.primaryContainer else colors.onSurface.copy(alpha=if(dark) 0.08f else 0.05f))
                        .border(
                            width=if(isSelected) 1.dp else 0.5.dp,
                            color=if(isSelected) colors.primary.copy(alpha=0.55f) else colors.outlineVariant.copy(alpha=0.35f),
                            shape=pillShape,
                        )
                        .selectable(selected=isSelected,role=Role.RadioButton,onClick={onSelect(option)})
                        .padding(vertical=9.dp),
                    contentAlignment=Alignment.Center,
                ) {
                    Text(
                        label(option),
                        style=SettingsType.detail,
                        fontWeight=if(isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color=if(isSelected) colors.onPrimaryContainer else colors.onSurface,
                        maxLines=1,
                    )
                }
            }
        }
    }
}

private data class SettingsSearchEntry(
    val title: String,
    val subtitle: String,
    val keywords: String,
    val badge: Color,
    val onOpen: () -> Unit,
)

@Composable private fun SettingsSearchResults(
    trimmed: String,
    onNavigate: (SettingsPage) -> Unit,
    onFont: () -> Unit,
    onToolbar: () -> Unit,
    onControlItems: () -> Unit,
    onNeovim: () -> Unit,
    onNetwork: () -> Unit,
    onSshKeys: () -> Unit,
    onAlerts: () -> Unit,
    onAbout: () -> Unit,
    onClearQuery: () -> Unit,
) {
    val colors=MaterialTheme.colorScheme
    val entries=remember(onFont,onToolbar,onControlItems,onNeovim,onNetwork,onSshKeys,onAlerts,onAbout) {
        listOf(
            SettingsSearchEntry("Theme & Color Scheme","Themes, light or dark mode","theme light dark color scheme",Color(0xFF3B82F6)) {onNavigate(SettingsPage.APPEARANCE)},
            SettingsSearchEntry("Tint with theme","Tint app surfaces with active terminal theme","tint theme surface appearance",Color(0xFF3B82F6)) {onNavigate(SettingsPage.APPEARANCE)},
            SettingsSearchEntry("Compact top bar & Immersive","Header density, status bar, generated titles","header compact immersive title generated",Color(0xFF3B82F6)) {onNavigate(SettingsPage.APPEARANCE)},
            SettingsSearchEntry("App zoom","Scale interface size per window width","app zoom scale ui size density",Color(0xFF3B82F6)) {onNavigate(SettingsPage.APPEARANCE)},
            SettingsSearchEntry("Font & Text Size","Terminal text size by window width","font text size typography",Color(0xFFF59E0B),onFont),
            SettingsSearchEntry("Line height & Padding","Terminal line spacing and edge margins","line height padding margin spacing",Color(0xFFF59E0B)) {onNavigate(SettingsPage.TERMINAL)},
            SettingsSearchEntry("Cursor style & Shaders","Block, bar, underline, blink, comet/blaze trails","cursor style blink shader comet warp sweep blaze tapered rainbow",Color(0xFFF59E0B)) {onNavigate(SettingsPage.TERMINAL)},
            SettingsSearchEntry("Selection & Copy","Copy on selection, animation, rounded corners","selection copy clipboard haptic animation corners",Color(0xFFF59E0B)) {onNavigate(SettingsPage.TERMINAL)},
            SettingsSearchEntry("Floating glass tab bar","iOS-style floating tab pill","tab bar pill floating glass",Color(0xFF14B8A6)) {onNavigate(SettingsPage.LAYOUT)},
            SettingsSearchEntry("Fade unfocused panes","Dim inactive panes in multi-pane mode","fade unfocused dim inactive pane split",Color(0xFF14B8A6)) {onNavigate(SettingsPage.LAYOUT)},
            SettingsSearchEntry("Tabs & Panes","Tab bar position, split panes, floating dock","tab pane split float dock",Color(0xFF14B8A6)) {onNavigate(SettingsPage.LAYOUT)},
            SettingsSearchEntry("Keyboard toolbar","Customize buttons, Cmd key, pinned shortcuts","keyboard toolbar cmd shortcut",Color(0xFF475569),onToolbar),
            SettingsSearchEntry("Keyboard & Enter","Enter sends, adaptive Enter, arrow joystick","enter joystick shift keyboard",Color(0xFF475569)) {onNavigate(SettingsPage.KEYBOARD)},
            SettingsSearchEntry("Ctrl shortcut buttons","Customize Ctrl keys and sequences","ctrl shortcut",Color(0xFF475569),onControlItems),
            SettingsSearchEntry("Neovim shortcuts","Customize floating radial key menu","neovim vim wheel",Color(0xFF475569),onNeovim),
            SettingsSearchEntry("Network","Built-in Tailscale and control server","tailscale network vpn headscale",Color(0xFF8B5CF6),onNetwork),
            SettingsSearchEntry("SSH keys","Save and reuse private keys across servers","ssh key auth",Color(0xFF8B5CF6),onSshKeys),
            SettingsSearchEntry("Background alerts","Task completions and OSC 9/777 notifications","alert notification osc",Color(0xFF8B5CF6),onAlerts),
            SettingsSearchEntry("Terminal bell","Visual glow, haptic pulse, bell sound","bell visual haptic sound flash",Color(0xFF8B5CF6)) {onNavigate(SettingsPage.CONNECTIONS)},
            SettingsSearchEntry("Port forwarding policy","Local port conflict behavior","port forward tunnel localhost",Color(0xFF8B5CF6)) {onNavigate(SettingsPage.CONNECTIONS)},
            SettingsSearchEntry("Keep screen awake","Foreground screen sleep behavior","awake sleep screen power",Color(0xFF6B7280)) {onNavigate(SettingsPage.GENERAL)},
            SettingsSearchEntry("Codex title attention","Experimental Codex action-required detection","codex experimental attention",Color(0xFF6B7280)) {onNavigate(SettingsPage.GENERAL)},
            SettingsSearchEntry("About Rexling","Version, build and project information","about version",Color(0xFFEC4899),onAbout),
        )
    }
    val matches=remember(entries,trimmed) {
        entries.filter {
            it.title.contains(trimmed,true) || it.subtitle.contains(trimmed,true) || it.keywords.contains(trimmed,true)
        }
    }
    if(matches.isEmpty()) {
        Text("No matching settings.",Modifier.padding(horizontal=8.dp,vertical=18.dp),style=SettingsType.detail,color=colors.onSurfaceVariant)
    } else {
        RexSettingsGroup {
            matches.forEachIndexed {idx,entry->
                if(idx>0) RexSettingsDivider()
                RexSettingsRow(
                    title=entry.title,
                    subtitle=entry.subtitle,
                    badgeColor=entry.badge,
                    icon={ChromeSymbol(ChromeIcon.SEARCH,Modifier.size(16.dp),Color.White)},
                    onClick={onClearQuery();entry.onOpen()},
                )
            }
        }
    }
}

@Composable private fun SettingsRootPage(
    dark: Boolean,
    appearanceLabel: String,
    serverCount: Int,
    versionLabel: String,
    onNavigate: (SettingsPage) -> Unit,
    onAbout: () -> Unit,
) {
    RexSettingsGroup {
        RexSettingsRow(
            title="Appearance",
            badgeColor=Color(0xFF3B82F6),
            icon={ChromeSymbol(if(dark) ChromeIcon.MOON else ChromeIcon.SUN,Modifier.size(15.dp),Color.White)},
            trailingText=appearanceLabel,
            onClick={onNavigate(SettingsPage.APPEARANCE)},
        )
        RexSettingsDivider()
        RexSettingsRow(
            title="Terminal",
            badgeColor=Color(0xFFF59E0B),
            icon={Text("Aa",fontSize=12.sp,fontWeight=FontWeight.Bold,color=Color.White)},
            onClick={onNavigate(SettingsPage.TERMINAL)},
        )
        RexSettingsDivider()
        RexSettingsRow(
            title="Tabs & Panes",
            badgeColor=Color(0xFF14B8A6),
            icon={ChromeSymbol(ChromeIcon.SPLIT,Modifier.size(15.dp),Color.White)},
            onClick={onNavigate(SettingsPage.LAYOUT)},
        )
    }
    RexSettingsGroup {
        RexSettingsRow(
            title="Keyboard",
            badgeColor=Color(0xFF475569),
            icon={ChromeSymbol(ChromeIcon.KEYBOARD,Modifier.size(15.dp),Color.White)},
            onClick={onNavigate(SettingsPage.KEYBOARD)},
        )
        RexSettingsDivider()
        RexSettingsRow(
            title="Connections & Bell",
            badgeColor=Color(0xFF9333EA),
            icon={ChromeSymbol(ChromeIcon.SERVER,Modifier.size(15.dp),Color.White)},
            badgeCount=serverCount.takeIf {it>0},
            onClick={onNavigate(SettingsPage.CONNECTIONS)},
        )
    }
    RexSettingsGroup {
        RexSettingsRow(
            title="General",
            badgeColor=Color(0xFF6B7280),
            icon={ChromeSymbol(ChromeIcon.SETTINGS,Modifier.size(15.dp),Color.White)},
            onClick={onNavigate(SettingsPage.GENERAL)},
        )
        RexSettingsDivider()
        RexSettingsRow(
            title="About Rexling",
            badgeColor=Color(0xFFEC4899),
            icon={Text("i",fontSize=14.sp,fontWeight=FontWeight.Bold,color=Color.White)},
            trailingText=versionLabel,
            onClick=onAbout,
        )
    }
}

@Composable private fun AppearanceSettingsPage(
    dark: Boolean,
    appearance: Appearance,
    appearanceLabel: String,
    themeName: String,
    lightTheme: AppTheme?,
    darkTheme: AppTheme?,
    onAppearance: () -> Unit,
    onAppearanceChange: (Appearance) -> Unit,
    onEditTheme: (Boolean) -> Unit,
    tintWithTheme: Boolean,
    onTintWithTheme: (Boolean) -> Unit,
    compactHeaderMode: CompactHeaderMode,
    onCompactHeaderMode: (CompactHeaderMode) -> Unit,
    immersiveStatusBar: Boolean,
    onImmersiveStatusBar: (Boolean) -> Unit,
    appZoomLevels: Map<TabWidthClass,Int>,
    currentTabWidth: TabWidthClass,
    onAppZoom: (TabWidthClass,Int) -> Unit,
    preferGeneratedTitles: Boolean,
    onPreferGeneratedTitles: (Boolean) -> Unit,
    matchProgramBackgrounds: Boolean,
    onMatchProgramBackgrounds: (Boolean) -> Unit,
) {
    val colors=MaterialTheme.colorScheme
    RexSettingsSection("Theme & Color Scheme") {
        if(lightTheme!=null && darkTheme!=null) {
            Box(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=14.dp)) {
                AppearancePhonePicker(selected=appearance,onSelect=onAppearanceChange)
            }
            RexSettingsInsetDivider()
            listOf("Light theme" to lightTheme,"Dark theme" to darkTheme).forEachIndexed {idx,(label,preset)->
                if(idx>0) RexSettingsInsetDivider()
                Row(
                    Modifier.fillMaxWidth().clickable(role=Role.Button) {onEditTheme(preset.terminal.dark)}
                        .padding(horizontal=16.dp,vertical=12.dp),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(14.dp),
                ) {
                    ThemeSwatch(preset)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                        Text(label,style=SettingsType.row,color=colors.onSurface)
                        Text(preset.name,style=SettingsType.detail,color=colors.onSurfaceVariant)
                    }
                    ChromeSymbol(ChromeIcon.RIGHT,Modifier.size(14.dp),colors.onSurfaceVariant.copy(alpha=0.5f))
                }
            }
        } else {
            RexSettingsRow(
                title="Theme & Color Scheme",
                subtitle=listOf(appearanceLabel,themeName).filter {it.isNotBlank()}.joinToString(" · "),
                badgeColor=Color(0xFF3B82F6),
                icon={ChromeSymbol(if(dark) ChromeIcon.MOON else ChromeIcon.SUN,Modifier.size(17.dp),Color.White)},
                onClick=onAppearance,
            )
        }
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Tint with theme",
            subtitle="Subtly tint app surfaces and bars with the active terminal theme.",
            checked=tintWithTheme,
            onCheckedChange=onTintWithTheme,
        )
    }
    RexSettingsSection("Interface Scale") {
        var editingProfile by rememberSaveable(currentTabWidth) {mutableStateOf(currentTabWidth)}
        val percent=appZoomLevels[editingProfile] ?: DefaultAppZoom
        Column(
            Modifier.fillMaxWidth().testTag("App zoom").padding(horizontal=16.dp,vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text("App zoom",style=SettingsType.row,color=colors.onSurface)
                Text("Scale bars and sheets per window width. This window uses ${currentTabWidth.title}.",style=SettingsType.detail,color=colors.onSurfaceVariant)
            }
            PreferenceSegments(TabWidthClass.entries,editingProfile,{it.title}) {editingProfile=it}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("$percent%",fontFamily=MonoUi,fontSize=14.sp,fontWeight=FontWeight.Medium,color=colors.onSurface)
                val stepperShape=RoundedCornerShape(999.dp)
                Row(
                    Modifier
                        .height(34.dp)
                        .clip(stepperShape)
                        .background(colors.onSurface.copy(alpha=if(dark) 0.12f else 0.07f))
                        .border(0.5.dp,colors.outlineVariant.copy(alpha=0.3f),stepperShape),
                    verticalAlignment=Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(42.dp)
                            .clickable(enabled=percent>AppZoomRange.first,role=Role.Button,onClickLabel="Decrease app zoom") {
                                onAppZoom(editingProfile,percent-AppZoomStep)
                            }
                            .semantics {contentDescription="Decrease app zoom"},
                        contentAlignment=Alignment.Center,
                    ) {
                        Text("−",fontSize=18.sp,fontWeight=FontWeight.Medium,color=if(percent>AppZoomRange.first) colors.onSurface else colors.onSurfaceVariant.copy(alpha=0.4f))
                    }
                    Box(Modifier.width(0.5.dp).height(18.dp).background(colors.outlineVariant.copy(alpha=0.45f)))
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(42.dp)
                            .clickable(enabled=percent<AppZoomRange.last,role=Role.Button,onClickLabel="Increase app zoom") {
                                onAppZoom(editingProfile,percent+AppZoomStep)
                            }
                            .semantics {contentDescription="Increase app zoom"},
                        contentAlignment=Alignment.Center,
                    ) {
                        Text("+",fontSize=18.sp,fontWeight=FontWeight.Medium,color=if(percent<AppZoomRange.last) colors.onSurface else colors.onSurfaceVariant.copy(alpha=0.4f))
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick={onAppZoom(editingProfile,DefaultAppZoom)},enabled=percent!=DefaultAppZoom) {Text("Reset")}
            }
        }
    }
    RexSettingsSection("Chrome & Titles") {
        RexSegmentRow(
            title="Compact top bar",
            options=CompactHeaderMode.entries,
            selected=compactHeaderMode,
            label={it.label},
            onSelect=onCompactHeaderMode,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Immersive mode",
            subtitle="Hide the Android status bar. Swipe down from the top to show it briefly.",
            checked=immersiveStatusBar,
            onCheckedChange=onImmersiveStatusBar,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Prefer generated titles",
            subtitle="Show the running program name instead of long shell or OSC window titles.",
            checked=preferGeneratedTitles,
            onCheckedChange=onPreferGeneratedTitles,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Match program backgrounds",
            subtitle="Color the padding around a terminal with the background a full-screen program paints.",
            checked=matchProgramBackgrounds,
            onCheckedChange=onMatchProgramBackgrounds,
        )
    }
}

@Composable private fun TerminalSettingsPage(
    dark: Boolean,
    terminalFontFamily: TerminalFontFamily,
    onTerminalFontFamily: (TerminalFontFamily) -> Unit,
    terminalLigatures: Boolean,
    onTerminalLigatures: (Boolean) -> Unit,
    fontSize: Float,
    onFontSizeChange: (Float) -> Unit,
    onFont: () -> Unit,
    terminalLineHeight: TerminalLineHeight,
    onTerminalLineHeight: (TerminalLineHeight) -> Unit,
    terminalPadding: TerminalPaddingMode,
    onTerminalPadding: (TerminalPaddingMode) -> Unit,
    terminalCursorStyle: TerminalCursorStyle,
    onTerminalCursorStyle: (TerminalCursorStyle) -> Unit,
    terminalCursorBlinkSpeed: TerminalCursorBlinkSpeed,
    onTerminalCursorBlinkSpeed: (TerminalCursorBlinkSpeed) -> Unit,
    terminalCursorForceStyle: Boolean,
    onTerminalCursorForceStyle: (Boolean) -> Unit,
    terminalCursorShader: TerminalCursorShader,
    onTerminalCursorShader: (TerminalCursorShader) -> Unit,
    terminalSmoothScrolling: Boolean,
    onTerminalSmoothScrolling: (Boolean) -> Unit,
    copyOnSelection: Boolean,
    onCopyOnSelection: (Boolean) -> Unit,
    playAnimationOnCopy: Boolean,
    onPlayAnimationOnCopy: (Boolean) -> Unit,
    roundedSelectionCorners: Boolean,
    onRoundedSelectionCorners: (Boolean) -> Unit,
) {
    val colors=MaterialTheme.colorScheme
    RexSettingsSection("Typography & Layout") {
        Column(
            Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp),
        ) {
            Text("Terminal font",style=SettingsType.row,color=colors.onSurface)
            val fontRows=remember {
                listOf(
                    listOf(TerminalFontFamily.JETBRAINS_NERD,TerminalFontFamily.GEIST_MONO,TerminalFontFamily.FIRA_CODE),
                    listOf(TerminalFontFamily.ROBOTO_MONO,TerminalFontFamily.JETBRAINS_MONO,TerminalFontFamily.SYSTEM_MONO),
                )
            }
            RexPillGrid(fontRows,terminalFontFamily,dark,{it.shortLabel},onTerminalFontFamily)
        }
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Font ligatures",
            subtitle="Combine coding symbols like ->, !=, and => into ligatures.",
            checked=terminalLigatures,
            onCheckedChange=onTerminalLigatures,
        )
        RexSettingsInsetDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=11.dp),
            verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(role=Role.Button,onClick=onFont).padding(vertical=2.dp),
                verticalArrangement=Arrangement.spacedBy(1.dp),
            ) {
                Text("Font size",style=SettingsType.row,color=colors.onSurface)
                Text("Tap to configure per window width",style=SettingsType.detail,color=colors.onSurfaceVariant)
            }
            val sizeText=if(fontSize==fontSize.toInt().toFloat()) "${fontSize.toInt()} pt" else "$fontSize pt"
            Text(sizeText,fontFamily=MonoUi,fontSize=13.sp,color=colors.onSurfaceVariant)
            val stepperShape=RoundedCornerShape(999.dp)
            Row(
                Modifier
                    .height(34.dp)
                    .clip(stepperShape)
                    .background(colors.onSurface.copy(alpha=if(dark) 0.12f else 0.07f))
                    .border(0.5.dp,colors.outlineVariant.copy(alpha=0.3f),stepperShape),
                verticalAlignment=Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(42.dp)
                        .clickable(enabled=fontSize>TerminalFontSizes.start,role=Role.Button,onClickLabel="Decrease font size") {
                            onFontSizeChange((fontSize-TerminalFontSizeStep).coerceIn(TerminalFontSizes))
                        },
                    contentAlignment=Alignment.Center,
                ) {
                    Text("−",fontSize=18.sp,fontWeight=FontWeight.Medium,color=if(fontSize>TerminalFontSizes.start) colors.onSurface else colors.onSurfaceVariant.copy(alpha=0.4f))
                }
                Box(Modifier.width(0.5.dp).height(18.dp).background(colors.outlineVariant.copy(alpha=0.45f)))
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(42.dp)
                        .clickable(enabled=fontSize<TerminalFontSizes.endInclusive,role=Role.Button,onClickLabel="Increase font size") {
                            onFontSizeChange((fontSize+TerminalFontSizeStep).coerceIn(TerminalFontSizes))
                        },
                    contentAlignment=Alignment.Center,
                ) {
                    Text("+",fontSize=18.sp,fontWeight=FontWeight.Medium,color=if(fontSize<TerminalFontSizes.endInclusive) colors.onSurface else colors.onSurfaceVariant.copy(alpha=0.4f))
                }
            }
        }
        val previewPalette=LocalTerminalPalette.current
        val previewFont=remember(terminalFontFamily) {
            when(terminalFontFamily) {
                TerminalFontFamily.JETBRAINS_NERD -> FontFamily(Font(R.font.jetbrains_nerd_regular))
                TerminalFontFamily.GEIST_MONO -> FontFamily(Font(R.font.geist_mono_regular))
                TerminalFontFamily.FIRA_CODE -> FontFamily(Font(R.font.fira_code_regular))
                TerminalFontFamily.ROBOTO_MONO -> FontFamily(Font(R.font.roboto_mono_regular))
                TerminalFontFamily.JETBRAINS_MONO -> FontFamily(Font(R.font.jetbrains_mono_regular))
                TerminalFontFamily.SYSTEM_MONO -> FontFamily.Monospace
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal=16.dp,vertical=10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(previewPalette.background))
                .border(0.5.dp,colors.outlineVariant.copy(alpha=0.35f),RoundedCornerShape(12.dp))
                .padding(horizontal=12.dp,vertical=10.dp),
            verticalArrangement=Arrangement.spacedBy(2.dp),
        ) {
            val fg=Color(previewPalette.foreground)
            val green=Color(previewPalette.ansi.getOrElse(2) {previewPalette.accent})
            val cyan=Color(previewPalette.ansi.getOrElse(6) {previewPalette.accent})
            val yellow=Color(previewPalette.ansi.getOrElse(3) {previewPalette.accent})
            val purple=Color(previewPalette.ansi.getOrElse(5) {previewPalette.accent})
            val feature=if(terminalLigatures) "'liga' 1, 'calt' 1" else "'liga' 0, 'calt' 0"
            val previewSp=fontSize.coerceIn(9f,20f)
            val previewStyle=TextStyle(
                fontFamily=previewFont,
                fontSize=previewSp.sp,
                lineHeight=(previewSp*1.35f*terminalLineHeight.multiplier).sp,
                fontFeatureSettings=feature,
            )
            Text(
                buildAnnotatedString {
                    pushStyle(SpanStyle(color=green))
                    append("user@host")
                    pop()
                    pushStyle(SpanStyle(color=fg))
                    append(":~$ echo \"Hello, World!\"")
                    pop()
                },
                style=previewStyle,
                maxLines=1,
            )
            Text("Hello, World!",style=previewStyle.copy(color=fg),maxLines=1)
            Text(
                buildAnnotatedString {
                    pushStyle(SpanStyle(color=purple))
                    append("-> != => ")
                    pop()
                    pushStyle(SpanStyle(color=yellow,fontWeight=FontWeight.Bold))
                    append("**bold** ")
                    pop()
                    pushStyle(SpanStyle(color=cyan,fontStyle=FontStyle.Italic))
                    append("_italic_")
                    pop()
                },
                style=previewStyle,
                maxLines=1,
            )
        }
        RexSettingsInsetDivider()
        RexSegmentRow(
            title="Line height",
            options=TerminalLineHeight.entries,
            selected=terminalLineHeight,
            label={it.label},
            onSelect=onTerminalLineHeight,
        )
        RexSettingsInsetDivider()
        RexSegmentRow(
            title="Terminal padding",
            options=TerminalPaddingMode.entries,
            selected=terminalPadding,
            label={it.label},
            onSelect=onTerminalPadding,
        )
    }
    RexSettingsSection("Cursor") {
        RexSegmentRow(
            title="Cursor style",
            options=TerminalCursorStyle.entries,
            selected=terminalCursorStyle,
            label={it.label},
            onSelect=onTerminalCursorStyle,
        )
        RexSettingsInsetDivider()
        RexSegmentRow(
            title="Blink speed",
            options=TerminalCursorBlinkSpeed.entries,
            selected=terminalCursorBlinkSpeed,
            label={it.label},
            onSelect=onTerminalCursorBlinkSpeed,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Force cursor style",
            subtitle="Ignore application requests to change cursor shape.",
            checked=terminalCursorForceStyle,
            onCheckedChange=onTerminalCursorForceStyle,
        )
        RexSettingsInsetDivider()
        Column(
            Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Cursor shaders",style=SettingsType.row,color=colors.onSurface)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.primaryContainer)
                            .padding(horizontal=6.dp,vertical=2.dp),
                    ) {
                        Text("BETA",fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=0.5.sp,color=colors.onPrimaryContainer)
                    }
                }
                Text(
                    "Animated motion trail when the terminal cursor jumps or moves.",
                    style=SettingsType.detail,
                    color=colors.onSurfaceVariant,
                )
            }
            val shaderRows=remember {
                listOf(
                    listOf(TerminalCursorShader.OFF,TerminalCursorShader.COMET,TerminalCursorShader.WARP,TerminalCursorShader.SWEEP),
                    listOf(TerminalCursorShader.BLAZE,TerminalCursorShader.TAPERED,TerminalCursorShader.RAINBOW),
                )
            }
            RexPillGrid(shaderRows,terminalCursorShader,dark,{it.label},onTerminalCursorShader)
        }
    }
    RexSettingsSection("Scrolling") {
        RexToggleRow(
            title="Smooth scrolling",
            subtitle="Move through terminal history smoothly instead of a line at a time. Programs that handle scrolling themselves still move by whole lines.",
            checked=terminalSmoothScrolling,
            onCheckedChange=onTerminalSmoothScrolling,
        )
    }
    RexSettingsSection("Selection & Copy") {
        RexToggleRow(
            title="Copy on selection",
            subtitle="Automatically copy selected terminal text to the clipboard with haptic feedback.",
            checked=copyOnSelection,
            onCheckedChange=onCopyOnSelection,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Play animation on copy",
            subtitle="Subtle shimmer and micro-pulse across copied text.",
            checked=playAnimationOnCopy,
            onCheckedChange=onPlayAnimationOnCopy,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Rounded selection corners",
            subtitle="Softly round the corners of terminal text highlights.",
            checked=roundedSelectionCorners,
            onCheckedChange=onRoundedSelectionCorners,
        )
    }
}

@Composable private fun LayoutSettingsPage(
    floatingTabBar: Boolean,
    onFloatingTabBar: (Boolean) -> Unit,
    fadeUnfocusedPanes: Boolean,
    onFadeUnfocusedPanes: (Boolean) -> Unit,
    tabLayouts: Map<TabWidthClass, TabBarLayout>,
    tabWidth: Pair<TabWidthClass, Int>,
    onTabLayout: (TabWidthClass, TabBarLayout) -> Unit,
    paneLayouts: Map<PaneOrientation, Boolean>,
    paneOrientation: PaneOrientation,
    onPaneLayout: (PaneOrientation, Boolean) -> Unit,
    minimizeFloatingPanes: Boolean,
    onMinimizeFloatingPanes: (Boolean) -> Unit,
) {
    RexSettingsSection("Style") {
        RexToggleRow(
            title="Floating glass tab bar",
            subtitle="Use Rex iOS-style floating frosted-glass capsule for bottom tabs.",
            checked=floatingTabBar,
            onCheckedChange=onFloatingTabBar,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Fade unfocused panes",
            subtitle="Softly dim inactive panes when viewing multiple panes side by side.",
            checked=fadeUnfocusedPanes,
            onCheckedChange=onFadeUnfocusedPanes,
        )
    }
    TabLayoutPreferences(tabLayouts,tabWidth,onTabLayout)
    PaneLayoutPreferences(paneLayouts,paneOrientation,onPaneLayout,minimizeFloatingPanes,onMinimizeFloatingPanes)
}

@Composable private fun KeyboardSettingsPage(
    onToolbar: () -> Unit,
    keyboardToolbarUseSymbols: Boolean,
    onKeyboardToolbarUseSymbols: (Boolean) -> Unit,
    keyboardToolbarHaptics: Boolean,
    onKeyboardToolbarHaptics: (Boolean) -> Unit,
    toolbarWithKeyboardOnly: Boolean,
    onToolbarWithKeyboardOnly: (Boolean) -> Unit,
    toolbarSystemColors: Boolean,
    onToolbarSystemColors: (Boolean) -> Unit,
    keyboardSuggestions: Boolean,
    onKeyboardSuggestions: (Boolean) -> Unit,
    keepKeyboardOpen: Boolean,
    onKeepKeyboardOpen: (Boolean) -> Unit,
    openKeyboardManually: Boolean,
    onOpenKeyboardManually: (Boolean) -> Unit,
    arrowJoystickEnabled: Boolean,
    onArrowJoystick: (Boolean) -> Unit,
    enterSubmits: Boolean,
    onEnterSubmits: (Boolean) -> Unit,
    separateSendAndNewline: Boolean,
    onSeparateSendAndNewline: (Boolean) -> Unit,
    hideKeyboardAfterSending: Boolean,
    onHideKeyboardAfterSending: (Boolean) -> Unit,
    shortcutGesture: ControlShortcutGesture,
    onShortcutGesture: (ControlShortcutGesture) -> Unit,
    onControlItems: () -> Unit,
    onNeovim: () -> Unit,
) {
    RexSettingsSection("Toolbar") {
        SettingsRow("Keyboard toolbar","Customize buttons, Cmd key, and pinned shortcuts",SettingsGlyph.COMMAND,onToolbar)
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Use symbols",
            subtitle="Show ⌃ ⌥ ⇧ ⇥ ⎋ icons on the key bar instead of text labels.",
            checked=keyboardToolbarUseSymbols,
            onCheckedChange=onKeyboardToolbarUseSymbols,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Haptic feedback",
            subtitle="Vibrate softly when tapping keys on the toolbar.",
            checked=keyboardToolbarHaptics,
            onCheckedChange=onKeyboardToolbarHaptics,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Show toolbar only with keyboard",
            subtitle="Hide the key row when the keyboard closes.",
            checked=toolbarWithKeyboardOnly,
            onCheckedChange=onToolbarWithKeyboardOnly,
        )
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S) {
            RexSettingsInsetDivider()
            RexToggleRow(
                title="Use system colors for toolbar",
                subtitle="Fade to Android’s light or dark palette when the keyboard opens.",
                checked=toolbarSystemColors,
                onCheckedChange=onToolbarSystemColors,
            )
        }
    }
    RexSettingsSection("Input & Enter") {
        RexToggleRow(
            title="Keyboard suggestions & autocorrect",
            subtitle="When off, every character is sent to the terminal immediately without waiting for Space.",
            checked=keyboardSuggestions,
            onCheckedChange=onKeyboardSuggestions,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Keep keyboard open",
            subtitle="Reopens the keyboard when you return to a terminal that had it open.",
            checked=keepKeyboardOpen,
            onCheckedChange=onKeepKeyboardOpen,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Open keyboard manually",
            subtitle="Do not open the keyboard on tap; use the toolbar keyboard button instead.",
            checked=openKeyboardManually,
            onCheckedChange=onOpenKeyboardManually,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Use joystick for arrows",
            subtitle=if(arrowJoystickEnabled) "Hold and slide; double-tap for arrow buttons" else "Tap for arrow buttons",
            checked=arrowJoystickEnabled,
            onCheckedChange=onArrowJoystick,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Keyboard Enter sends",
            subtitle=if(enterSubmits) "Submits, like a hardware Enter. Hold toolbar Shift for a newline." else "A newline. Programs such as Claude Code insert a line instead of submitting.",
            checked=enterSubmits,
            onCheckedChange=onEnterSubmits,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Adaptive toolbar Enter",
            subtitle="In Claude Code, Codex, OpenCode, and Pi, the toolbar offers the action your Android Enter key doesn’t.",
            checked=separateSendAndNewline,
            onCheckedChange=onSeparateSendAndNewline,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Hide keyboard after sending",
            subtitle="After sending with the toolbar, or with Android Enter when Keyboard Enter sends is on.",
            checked=hideKeyboardAfterSending,
            onCheckedChange=onHideKeyboardAfterSending,
        )
    }
    RexSettingsSection("Shortcuts") {
        RexSegmentRow(
            title="Ctrl shortcuts",
            subtitle="Open the ^ shortcut list with",
            options=ControlShortcutGesture.entries,
            selected=shortcutGesture,
            label={if(it==ControlShortcutGesture.HOLD) "Hold" else "Double tap"},
            onSelect=onShortcutGesture,
        )
        RexSettingsInsetDivider()
        SettingsRow("Ctrl shortcut buttons","Customize keys and key sequences",SettingsGlyph.COMMAND,onControlItems)
        RexSettingsInsetDivider()
        SettingsRow("Neovim shortcuts","Customize the floating key menu",SettingsGlyph.COMMAND,onNeovim)
    }
}

@Composable private fun ConnectionsSettingsPage(
    onNetwork: () -> Unit,
    onSshKeys: () -> Unit,
    onAlerts: () -> Unit,
    terminalBellMode: TerminalBellMode,
    onTerminalBellMode: (TerminalBellMode) -> Unit,
    terminalBellSound: Boolean,
    onTerminalBellSound: (Boolean) -> Unit,
) {
    val colors=MaterialTheme.colorScheme
    RexSettingsSection("Connections") {
        SettingsRow("Network","Built-in Tailscale and control server",SettingsGlyph.NETWORK,onNetwork)
        RexSettingsInsetDivider()
        SettingsRow("SSH keys","Save and reuse private keys across servers",SettingsGlyph.KEY,onSshKeys)
        RexSettingsInsetDivider()
        SettingsRow("Background alerts","Task completions and attention alerts",SettingsGlyph.ALERTS,onAlerts)
    }
    RexSettingsSection("Terminal bell") {
        RexSegmentRow(
            title="Bell behavior",
            subtitle="Subtle pane edge glow and haptic pulse when a program rings BEL.",
            options=TerminalBellMode.entries,
            selected=terminalBellMode,
            label={it.label},
            onSelect=onTerminalBellMode,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Play bell sound",
            subtitle="Play the system notification tone on terminal bell.",
            checked=terminalBellSound,
            onCheckedChange=onTerminalBellSound,
        )
    }
    RexSettingsSection("Port forwarding") {
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text("When the phone port is in use",style=SettingsType.row,color=colors.onSurface)
            Text("Prefer the remote port number. Only Rexling forwards can be replaced.",style=SettingsType.detail,color=colors.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            PortConflictPolicy.entries.forEach {choice->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .selectable(PortForwards.policy==choice,role=Role.RadioButton,onClick={PortForwards.changePolicy(choice)})
                        .padding(vertical=6.dp,horizontal=4.dp),
                    verticalAlignment=Alignment.CenterVertically,
                ) {
                    RadioButton(selected=PortForwards.policy==choice,onClick=null)
                    Text(choice.label,Modifier.padding(start=10.dp),style=SettingsType.row,color=colors.onSurface)
                }
            }
        }
    }
}

@Composable private fun GeneralSettingsPage(
    appIcon: AppIconOption,
    onAppIcon: (AppIconOption) -> Unit,
    keepScreenAwake: KeepScreenAwake,
    onKeepScreenAwake: (KeepScreenAwake) -> Unit,
    floatingNetworkDiagnostics: Boolean,
    onFloatingNetworkDiagnostics: (Boolean) -> Unit,
    codexTitleAttention: Boolean,
    onCodexTitleAttention: (Boolean) -> Unit,
) {
    val colors=MaterialTheme.colorScheme
    AppIconSection(selected=appIcon,onSelect=onAppIcon)
    RexSettingsSection("Power") {
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text("Keep screen awake",style=SettingsType.row,color=colors.onSurface)
            Text("Applies while Rexling is in the foreground.",style=SettingsType.detail,color=colors.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            KeepScreenAwake.entries.forEach {mode->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .selectable(mode==keepScreenAwake,role=Role.RadioButton,onClick={onKeepScreenAwake(mode)})
                        .padding(vertical=6.dp,horizontal=4.dp),
                    verticalAlignment=Alignment.CenterVertically,
                ) {
                    RadioButton(selected=mode==keepScreenAwake,onClick=null)
                    Column(Modifier.padding(start=10.dp)) {
                        Text(mode.label,style=SettingsType.row,color=colors.onSurface)
                        Text(mode.detail,style=SettingsType.detail,color=colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
    RexSettingsSection("Developer & Experimental") {
        RexToggleRow(
            title="Network diagnostics overlay",
            subtitle="Float the active host, transport path, latency, and dimensions over the workspace.",
            checked=floatingNetworkDiagnostics,
            onCheckedChange=onFloatingNetworkDiagnostics,
        )
        RexSettingsInsetDivider()
        RexToggleRow(
            title="Codex title attention",
            subtitle="Use Codex’s explicit Action Required title when its status stays Working. Depends on Codex’s title format.",
            checked=codexTitleAttention,
            onCheckedChange=onCodexTitleAttention,
        )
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
            .padding(horizontal=14.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text("Minimize floating panes",style=SettingsType.row)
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
    val dark=colors.surface.luminance()<=.5f
    Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Column(Modifier.padding(horizontal=14.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(title.uppercase(),style=SettingsType.section,color=colors.onSurfaceVariant)
            Text(description,style=SettingsType.detail,color=colors.onSurfaceVariant)
        }
        Surface(
            modifier=Modifier.fillMaxWidth(),
            shape=RoundedCornerShape(18.dp),
            color=colors.surfaceContainerHigh.copy(alpha=if(dark) 0.78f else 0.96f),
            border=BorderStroke(0.5.dp,colors.outlineVariant.copy(alpha=if(dark) 0.28f else 0.38f)),
        ) {
            Column(Modifier.fillMaxWidth(),content=content)
        }
    }
}

@Composable private fun ProfileDivider() {
    HorizontalDivider(Modifier.padding(horizontal=16.dp),thickness=.5.dp,color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.30f))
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
        Text("Position",style=SettingsType.paneTitle,color=MaterialTheme.colorScheme.onSurfaceVariant)
        PreferenceSegments(TabBarPosition.entries,layout.position,{it.label}) {onChange(layout.copy(position=it))}
        if(layout.side) {
            Spacer(Modifier.height(4.dp))
            Text("Sidebar style",style=SettingsType.paneTitle,color=MaterialTheme.colorScheme.onSurfaceVariant)
            PreferenceSegments(TabRailStyle.entries,layout.style,{it.label}) {onChange(layout.copy(style=it))}
        }
        Text(if(current && widthDp>0) "${profile.range} · This window is $widthDp dp" else profile.range,
            style=SettingsType.paneDetail,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun PreferenceProfile(title: String,summary: String,current: Boolean,expanded: Boolean,
    onToggle: ()->Unit,description: String?=null,icon: @Composable ()->Unit,content: @Composable ColumnScope.()->Unit) {
    val colors=MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onToggle)
            .semantics {stateDescription=if(expanded) "Expanded" else "Collapsed"}.padding(horizontal=14.dp,vertical=13.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            icon()
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(title,style=SettingsType.row,color=colors.onSurface)
                    if(current) Surface(shape=RoundedCornerShape(6.dp),color=colors.primaryContainer,contentColor=colors.onPrimaryContainer) {
                        Text("Now",Modifier.padding(horizontal=6.dp,vertical=1.dp),style=SettingsType.paneDetail,fontWeight=FontWeight.SemiBold)
                    }
                }
                description?.let {Text(it,style=SettingsType.detail,color=colors.onSurfaceVariant)}
                if(!expanded) Text(summary,style=SettingsType.paneDetail,color=colors.onSurfaceVariant)
            }
            ChromeSymbol(ChromeIcon.CHEVRON,Modifier.size(16.dp).rotate(if(expanded) 180f else 0f),colors.onSurfaceVariant)
        }
        if(expanded) Column(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,bottom=14.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
    }
}

/** Sleek iOS/Rex-style pill segmented control with an elevated active thumb. */
@Composable internal fun <T> PreferenceSegments(options: List<T>,selected: T,label: (T)->String,showCheck: Boolean=false,onSelect: (T)->Unit) {
    val colors=MaterialTheme.colorScheme
    val dark=colors.surface.luminance()<=.5f
    val trackShape=RoundedCornerShape(12.dp)
    val thumbShape=RoundedCornerShape(9.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(colors.onSurface.copy(alpha=if(dark) 0.10f else 0.06f))
            .border(0.5.dp,colors.outlineVariant.copy(alpha=if(dark) 0.22f else 0.28f),trackShape)
            .padding(3.dp),
        horizontalArrangement=Arrangement.spacedBy(3.dp),
        verticalAlignment=Alignment.CenterVertically,
    ) {
        options.forEach {option->
            val active=option==selected
            Box(
                Modifier
                    .weight(1f)
                    .then(
                        if(active) Modifier
                            .shadow(if(dark) 2.dp else 3.dp,thumbShape,clip=false)
                            .clip(thumbShape)
                            .background(if(dark) colors.surfaceBright else colors.surface)
                            .border(0.5.dp,colors.outlineVariant.copy(alpha=if(dark) 0.35f else 0.25f),thumbShape)
                        else Modifier.clip(thumbShape),
                    )
                    .selectable(selected=active,role=Role.RadioButton,onClick={onSelect(option)})
                    .padding(horizontal=6.dp,vertical=8.dp),
                contentAlignment=Alignment.Center,
            ) {
                Text(
                    label(option),
                    style=SettingsType.detail,
                    fontWeight=if(active) FontWeight.SemiBold else FontWeight.Medium,
                    color=if(active) colors.onSurface else colors.onSurfaceVariant,
                    textAlign=TextAlign.Center,
                    maxLines=1,
                    overflow=TextOverflow.Ellipsis,
                )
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

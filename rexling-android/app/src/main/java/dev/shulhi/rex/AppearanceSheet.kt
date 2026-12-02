package dev.shulhi.rex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable internal fun QuickThemeMenuItem(dark: Boolean,onDark: (Boolean)->Unit) {
    TerminalMenuItem(if(dark) "Toggle Light theme" else "Toggle Dark theme",if(dark) ChromeIcon.SUN else ChromeIcon.MOON,onClick={onDark(!dark)})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun AppearanceSheet(appearance: Appearance,themes: List<AppTheme>,light: AppTheme,dark: AppTheme,
    onAppearance: (Appearance)->Unit,onTheme: (String)->Unit,hazeState: dev.chrisbanes.haze.HazeState?=null,onClose: ()->Unit) {
    var editing by remember {mutableStateOf<Boolean?>(null)}
    var query by rememberSaveable {mutableStateOf("")}
    BackHandler(editing!=null) {editing=null;query=""}
    SettingsDrawer(if(editing==null) "Appearance" else if(editing==true) "Dark theme" else "Light theme",
        "Close appearance",onClose,hazeState,onBack=if(editing!=null) ({editing=null;query=""}) else null) {
        val colors=MaterialTheme.colorScheme
        val isDarkUi=colors.surface.luminance()<=.5f
        Column(Modifier.fillMaxWidth().heightIn(max=600.dp).padding(bottom=12.dp)) {
            if(editing==null) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),
                    verticalArrangement=Arrangement.spacedBy(18.dp),
                ) {
                    SettingsSection("Color scheme") {
                        Box(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=12.dp)) {
                            AppearancePhonePicker(
                                selected=appearance,
                                onSelect=onAppearance,
                            )
                        }
                    }
                    SettingsSection("Themes") {
                        val entries=listOf("Light theme" to light,"Dark theme" to dark)
                        entries.forEachIndexed {idx,(label,preset)->
                            if(idx>0) SettingsDivider()
                            Row(
                                Modifier.fillMaxWidth().clickable(role=Role.Button) {editing=preset.terminal.dark;query=""}
                                    .padding(horizontal=16.dp,vertical=13.dp),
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
                    }
                }
            } else {
                val selected=if(editing==true) dark else light
                ThemePickerGrid(
                    themes=themes,
                    darkMode=editing==true,
                    selectedId=selected.id,
                    query=query,
                    onQuery={query=it},
                    onSelect={id->onTheme(id);editing=null;query=""},
                )
            }
        }
    }
}

@Composable internal fun ThemePickerGrid(
    themes: List<AppTheme>,
    darkMode: Boolean,
    selectedId: String,
    query: String,
    onQuery: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors=MaterialTheme.colorScheme
    val isDarkUi=colors.surface.luminance()<=.5f
    val trimmed=query.trim()
    val options=remember(themes,darkMode,trimmed) {
        themes.filter {it.terminal.dark==darkMode && (trimmed.isEmpty() || it.name.contains(trimmed,true))}
    }
    Column(Modifier.fillMaxWidth().heightIn(max=560.dp)) {
        LazyVerticalGrid(
            columns=GridCells.Fixed(2),
            modifier=Modifier.fillMaxWidth().weight(1f,fill=false),
            contentPadding=PaddingValues(horizontal=16.dp,vertical=8.dp),
            horizontalArrangement=Arrangement.spacedBy(10.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp),
        ) {
            items(options,key={it.id}) {theme->
                ThemeGridCard(theme,theme.id==selectedId) {onSelect(theme.id)}
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal=16.dp,vertical=8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.onSurface.copy(alpha=if(isDarkUi) 0.10f else 0.06f))
                .border(0.5.dp,colors.onSurface.copy(alpha=if(isDarkUi) 0.14f else 0.10f),RoundedCornerShape(999.dp))
                .padding(horizontal=14.dp,vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp),
        ) {
            ChromeSymbol(ChromeIcon.SEARCH,Modifier.size(15.dp),colors.onSurfaceVariant)
            Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart) {
                if(query.isEmpty()) Text("Search themes",style=SettingsType.detail,color=colors.onSurfaceVariant)
                BasicTextField(
                    value=query,
                    onValueChange=onQuery,
                    singleLine=true,
                    textStyle=SettingsType.detail.copy(color=colors.onSurface),
                    cursorBrush=SolidColor(colors.primary),
                    modifier=Modifier.fillMaxWidth(),
                )
            }
            if(query.isNotEmpty()) {
                Box(
                    Modifier.size(20.dp).clip(CircleShape).background(colors.onSurface.copy(alpha=0.14f))
                        .clickable(role=Role.Button) {onQuery("")},
                    contentAlignment=Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.CLOSE,Modifier.size(11.dp),colors.onSurface)
                }
            }
        }
    }
}

@Composable private fun ThemeGridCard(theme: AppTheme,active: Boolean,onClick: ()->Unit) {
    val palette=theme.terminal
    val colors=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(16.dp)
    val bg=Color(palette.background)
    val fg=Color(palette.foreground)
    val accent=Color(palette.accent)
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants=true) {contentDescription="Theme ${theme.name}";selected=active;role=Role.RadioButton}
            .clickable(onClick=onClick),
        horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(shape)
                .background(bg)
                .border(
                    width=if(active) 2.5.dp else 1.dp,
                    color=if(active) colors.primary else fg.copy(alpha=.16f),
                    shape=shape,
                )
                .padding(horizontal=12.dp,vertical=10.dp),
        ) {
            Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.SpaceBetween) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Aa",
                        fontFamily=MonoUi,
                        fontSize=22.sp,
                        fontWeight=FontWeight.Medium,
                        color=fg,
                    )
                    Row(
                        verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(accent.copy(alpha=if(palette.dark) 0.24f else 0.14f))
                                .padding(horizontal=7.dp,vertical=4.dp),
                            contentAlignment=Alignment.Center,
                        ) {
                            Text(
                                "~/",
                                fontFamily=MonoUi,
                                fontSize=13.sp,
                                fontWeight=FontWeight.SemiBold,
                                color=fg,
                            )
                        }
                        Box(
                            Modifier
                                .size(15.dp,26.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(accent),
                            contentAlignment=Alignment.BottomCenter,
                        ) {
                            Box(
                                Modifier
                                    .padding(bottom=3.dp)
                                    .size(7.dp,1.5.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(Color(palette.cursorText).copy(alpha=0.85f)),
                            )
                        }
                    }
                }
                // 8 overlapping circular ANSI palette dots (Rex iOS style)
                Box(Modifier.fillMaxWidth().height(18.dp),contentAlignment=Alignment.CenterStart) {
                    for(i in 0 until 8) {
                        val dotColor=Color(palette.ansi.getOrElse(i) {palette.foreground})
                        Box(
                            Modifier
                                .offset(x=(i*15).dp)
                                .size(17.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(1.25.dp,bg,CircleShape),
                        )
                    }
                }
            }
        }
        Text(
            theme.name,
            Modifier.padding(horizontal=4.dp),
            fontSize=12.sp,
            fontWeight=if(active) FontWeight.SemiBold else FontWeight.Normal,
            color=if(active) colors.primary else colors.onSurfaceVariant,
            maxLines=1,
            overflow=TextOverflow.Ellipsis,
        )
    }
}

@Composable internal fun ThemeSwatch(theme: AppTheme) {
    val palette=theme.terminal
    val bg=Color(palette.background)
    val fg=Color(palette.foreground)
    val accent=Color(palette.accent)
    val shape=RoundedCornerShape(11.dp)
    Column(
        Modifier
            .size(92.dp,56.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp,fg.copy(alpha=.16f),shape)
            .padding(horizontal=8.dp,vertical=6.dp),
        verticalArrangement=Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.SpaceBetween,
        ) {
            Text("Aa",fontFamily=MonoUi,fontSize=14.sp,fontWeight=FontWeight.Medium,color=fg,lineHeight=15.sp)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha=if(palette.dark) 0.24f else 0.14f))
                        .padding(horizontal=4.dp,vertical=1.dp),
                ) {
                    Text("~/",fontFamily=MonoUi,fontSize=9.sp,fontWeight=FontWeight.SemiBold,color=fg)
                }
                Box(Modifier.size(8.dp,15.dp).clip(RoundedCornerShape(3.dp)).background(accent))
            }
        }
        Box(Modifier.fillMaxWidth().height(11.dp),contentAlignment=Alignment.CenterStart) {
            for(i in 0 until 8) {
                val dotColor=Color(palette.ansi.getOrElse(i) {palette.foreground})
                Box(
                    Modifier
                        .offset(x=(i*9).dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(1.dp,bg,CircleShape),
                )
            }
        }
    }
}

/** Rex iOS-style 3-card visual phone mockup selector for Auto / Light / Dark appearance. */
@Composable internal fun AppearancePhonePicker(
    selected: Appearance,
    onSelect: (Appearance) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors=MaterialTheme.colorScheme
    val cards=listOf(
        Triple(Appearance.SYSTEM,"Auto",0),
        Triple(Appearance.LIGHT,"Light",1),
        Triple(Appearance.DARK,"Dark",2),
    )
    Row(modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        cards.forEach {(option,label,mode)->
            val active=option==selected
            val cardShape=RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .weight(1f)
                    .semantics(mergeDescendants=true) {contentDescription="Appearance $label";this.selected=active;role=Role.RadioButton}
                    .clickable {onSelect(option)},
                horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(cardShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFFCBB8A2),Color(0xFF9C856F),Color(0xFF7B6554)),
                            ),
                        )
                        .border(
                            width=if(active) 2.5.dp else 0.75.dp,
                            color=if(active) colors.primary else colors.outlineVariant.copy(alpha=0.4f),
                            shape=cardShape,
                        )
                        .padding(horizontal=14.dp,vertical=9.dp),
                    contentAlignment=Alignment.Center,
                ) {
                    val phoneShape=RoundedCornerShape(12.dp)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(phoneShape)
                            .border(2.dp,Color(0xFF1A1D24),phoneShape),
                    ) {
                        when(mode) {
                            1 -> Box(Modifier.fillMaxSize().background(Color(0xFFFAFAFC)))
                            2 -> Box(Modifier.fillMaxSize().background(Color(0xFF141820)))
                            else -> Canvas(Modifier.fillMaxSize()) {
                                drawRect(Color(0xFFFAFAFC))
                                val darkHalf=Path().apply {
                                    moveTo(size.width*0.62f,0f)
                                    lineTo(size.width,0f)
                                    lineTo(size.width,size.height)
                                    lineTo(size.width*0.36f,size.height)
                                    close()
                                }
                                drawPath(darkHalf,Color(0xFF141820))
                            }
                        }
                        // Dynamic island / top pill
                        Box(
                            Modifier
                                .align(Alignment.TopCenter)
                                .padding(top=5.dp)
                                .size(18.dp,4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFF111318)),
                        )
                        // Mini bottom capsule preview
                        Row(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom=6.dp,start=6.dp,end=6.dp)
                                .fillMaxWidth(),
                            horizontalArrangement=Arrangement.SpaceBetween,
                            verticalAlignment=Alignment.CenterVertically,
                        ) {
                            val chipColor=if(mode==2) Color.White.copy(alpha=0.14f) else Color.Black.copy(alpha=0.10f)
                            Box(Modifier.size(8.dp).clip(CircleShape).background(chipColor))
                            Box(Modifier.weight(1f).padding(horizontal=3.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(chipColor))
                            Box(Modifier.size(8.dp).clip(CircleShape).background(chipColor))
                        }
                    }
                }
                Text(
                    label,
                    fontSize=12.sp,
                    fontWeight=if(active) FontWeight.SemiBold else FontWeight.Normal,
                    color=if(active) colors.onSurface else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable internal fun FontSizeDialog(sizes: Map<TabWidthClass,Float>,current: TabWidthClass,
    onSize: (TabWidthClass,Float)->Unit,hazeState: dev.chrisbanes.haze.HazeState?=null,onBack: (()->Unit)?=null,onClose: ()->Unit) {
    var editing by rememberSaveable {mutableStateOf<TabWidthClass?>(null)}
    val profile=editing ?: current
    val size=sizes.getValue(profile)
    val sizeLabel=if(size==size.toInt().toFloat()) "${size.toInt()} sp" else "$size sp"
    val subtitle=if(profile==current) "This window uses ${current.title}" else "Editing ${profile.title} · this window uses ${current.title}"
    SettingsDrawer("Font size","Close font size",onClose,hazeState,onBack=onBack,backDescription="Back to settings",subtitle=subtitle) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(top=8.dp,bottom=12.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            PreferenceSegments(TabWidthClass.entries,profile,{it.title}) {editing=it}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                IconButton(onClick={onSize(profile,(size-TerminalFontSizeStep).coerceIn(TerminalFontSizes))},enabled=size>TerminalFontSizes.start,
                    modifier=Modifier.semantics {contentDescription="Decrease font size"}) {Text("−",fontSize=24.sp)}
                Text(sizeLabel,fontFamily=MonoUi,fontSize=16.sp,fontWeight=FontWeight.Medium)
                IconButton(onClick={onSize(profile,(size+TerminalFontSizeStep).coerceIn(TerminalFontSizes))},enabled=size<TerminalFontSizes.endInclusive,
                    modifier=Modifier.semantics {contentDescription="Increase font size"}) {Text("+",fontSize=24.sp)}
            }
            Slider(value=size,onValueChange={onSize(profile,((it/TerminalFontSizeStep).roundToInt()*TerminalFontSizeStep).coerceIn(TerminalFontSizes))},
                valueRange=TerminalFontSizes,steps=((TerminalFontSizes.endInclusive-TerminalFontSizes.start)/TerminalFontSizeStep).toInt()-1,
                modifier=Modifier.semantics {contentDescription="Font size"})
            val previewPalette=LocalTerminalPalette.current
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(previewPalette.background))
                    .border(0.5.dp,MaterialTheme.colorScheme.outlineVariant.copy(alpha=0.35f),RoundedCornerShape(12.dp))
                    .padding(horizontal=12.dp,vertical=10.dp),
            ) {
                Text("user@host:~$ echo \"Aa 0123\"",fontFamily=MonoUi,fontSize=size.sp,color=Color(previewPalette.foreground),maxLines=1)
            }
            TextButton(onClick=onClose,modifier=Modifier.align(Alignment.End)){Text("Done")}
        }
    }
}

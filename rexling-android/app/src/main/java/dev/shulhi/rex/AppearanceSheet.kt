package dev.shulhi.rex

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.graphics.Color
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
                            PreferenceSegments(
                                options=Appearance.entries,
                                selected=appearance,
                                label={when(it){Appearance.SYSTEM->"System";Appearance.DARK->"Dark";Appearance.LIGHT->"Light"}},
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
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants=true) {contentDescription="Theme ${theme.name}";selected=active;role=Role.RadioButton}
            .clickable(onClick=onClick),
        verticalArrangement=Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(shape)
                .background(Color(palette.background))
                .border(
                    width=if(active) 2.dp else 1.dp,
                    color=if(active) colors.primary else Color(palette.foreground).copy(alpha=.18f),
                    shape=shape,
                )
                .padding(11.dp),
        ) {
            Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.SpaceBetween) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Aa",
                        fontFamily=MonoUi,
                        fontSize=19.sp,
                        fontWeight=FontWeight.Bold,
                        color=Color(palette.foreground),
                    )
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(palette.ansi[4])))
                        Box(Modifier.fillMaxWidth(0.50f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(palette.foreground).copy(alpha=0.35f)))
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    for(i in listOf(1,2,3,4,5,6)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(palette.ansi[i])),
                        )
                    }
                }
            }
            if(active) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment=Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.CHECK,Modifier.size(12.dp),colors.onPrimary)
                }
            }
        }
        Text(
            theme.name,
            Modifier.padding(horizontal=4.dp),
            fontSize=12.sp,
            fontWeight=if(active) FontWeight.SemiBold else FontWeight.Normal,
            color=if(active) colors.primary else colors.onSurface,
            maxLines=1,
            overflow=TextOverflow.Ellipsis,
        )
    }
}

@Composable internal fun ThemeSwatch(theme: AppTheme) {
    val palette=theme.terminal
    Column(Modifier.size(64.dp,42.dp).clip(RoundedCornerShape(9.dp)).background(Color(palette.background))
        .border(1.dp,Color(palette.foreground).copy(alpha=.15f),RoundedCornerShape(9.dp)).padding(7.dp),verticalArrangement=Arrangement.SpaceBetween) {
        Text("❯ Aa",fontFamily=MonoUi,fontSize=11.sp,color=Color(palette.foreground),lineHeight=12.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(3.dp)) {for(i in listOf(1,2,3,4,5)) Box(Modifier.size(7.dp,3.dp).background(Color(palette.ansi[i]),RoundedCornerShape(1.dp)))}
    }
}

@Composable internal fun FontSizeDialog(sizes: Map<TabWidthClass,Float>,current: TabWidthClass,
    onSize: (TabWidthClass,Float)->Unit,hazeState: dev.chrisbanes.haze.HazeState?=null,onBack: (()->Unit)?=null,onClose: ()->Unit) {
    var editing by rememberSaveable {mutableStateOf<TabWidthClass?>(null)}
    val profile=editing ?: current
    val size=sizes.getValue(profile)
    val sizeLabel=if(size==size.toInt().toFloat()) "${size.toInt()} sp" else "$size sp"
    SettingsDrawer("Font size","Close font size",onClose,hazeState,onBack=onBack,backDescription="Back to settings",subtitle="This window uses ${current.title}") {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(top=8.dp,bottom=12.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            PreferenceSegments(TabWidthClass.entries,profile,{it.title}) {editing=it}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                IconButton(onClick={onSize(profile,size-TerminalFontSizeStep)},enabled=size>TerminalFontSizes.start,
                    modifier=Modifier.semantics {contentDescription="Decrease font size"}) {Text("−",fontSize=24.sp)}
                Text(sizeLabel,fontFamily=MonoUi,fontSize=16.sp)
                IconButton(onClick={onSize(profile,size+TerminalFontSizeStep)},enabled=size<TerminalFontSizes.endInclusive,
                    modifier=Modifier.semantics {contentDescription="Increase font size"}) {Text("+",fontSize=24.sp)}
            }
            Slider(value=size,onValueChange={onSize(profile,(it/TerminalFontSizeStep).roundToInt()*TerminalFontSizeStep)},
                valueRange=TerminalFontSizes,steps=((TerminalFontSizes.endInclusive-TerminalFontSizes.start)/TerminalFontSizeStep).toInt()-1,
                modifier=Modifier.semantics {contentDescription="Font size"})
            Text("Aa 0123 / ~",fontFamily=MonoUi,fontSize=size.sp)
            TextButton(onClick=onClose,modifier=Modifier.align(Alignment.End)){Text("Done")}
        }
    }
}

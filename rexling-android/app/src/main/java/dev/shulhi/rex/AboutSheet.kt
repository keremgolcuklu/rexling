package dev.shulhi.rex

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class AppBuildInfo(val version: String,val number: Int,val type: String,val revision: String,val modified: Boolean) {
    val commit: String get()=revision+if(modified) " (local changes)" else ""
    val device: String get()=listOf(Build.MANUFACTURER,Build.MODEL).filter {it.isNotBlank()}.joinToString(" ").ifBlank {"Android"}
    val system: String get()="Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    val description: String get()="Rexling $version (build $number, $type)\nCommit: $commit\nDevice: $device\nSystem: $system"
    companion object {
        val current get()=AppBuildInfo(BuildConfig.VERSION_NAME,BuildConfig.VERSION_CODE,BuildConfig.BUILD_TYPE,BuildConfig.GIT_REVISION,BuildConfig.LOCAL_CHANGES)
        const val repository="https://github.com/shulhi/rexling"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun AboutSheet(
    hazeState: dev.chrisbanes.haze.HazeState?=null,
    hosts: List<HostDiagnosticRow> = emptyList(),
    debugSummary: String = "",
    onBack: (()->Unit)?=null,
    onClose: ()->Unit,
) {
    val context=LocalContext.current
    val uri=LocalUriHandler.current
    SettingsDrawer("About","Close about",onClose,hazeState,onBack=onBack,backDescription="Back to settings") {
        AboutContent(
            info=AppBuildInfo.current,
            hosts=hosts,
            debugSummary=debugSummary,
            onClose=onClose,
            onCopy={label,text->
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label,text))
                Toast.makeText(context,"$label copied",Toast.LENGTH_SHORT).show()
            },
            onOpen={url->
                runCatching {uri.openUri(url)}.onFailure {Toast.makeText(context,"No browser available",Toast.LENGTH_SHORT).show()}
            },
            showHeader=false,
        )
    }
}

@Composable internal fun AboutContent(
    info: AppBuildInfo,
    hosts: List<HostDiagnosticRow> = emptyList(),
    debugSummary: String = "",
    onClose: ()->Unit,
    onCopy: (label: String, text: String)->Unit,
    onOpen: (String)->Unit,
    showHeader: Boolean=true,
) {
    val colors=MaterialTheme.colorScheme
    val dark=colors.surface.luminance()<=.5f
    val cardShape=RoundedCornerShape(18.dp)
    val cardBg=groupedCardSurface(dark)
    val cardBorder=colors.outlineVariant.copy(alpha=if(dark) 0.24f else 0.22f)
    Column(Modifier.fillMaxWidth().heightIn(max=640.dp).verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(top=8.dp,bottom=18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        if(showHeader) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("About",Modifier.weight(1f),style=SettingsType.row,fontWeight=FontWeight.Bold)
            ChromeButton(ChromeIcon.CLOSE,"Close about",onClick=onClose)
        }
        Column(
            Modifier.fillMaxWidth().padding(top=4.dp,bottom=2.dp),
            horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(6.dp),
        ) {
            Image(
                painterResource(R.drawable.rexlink_dinosaur),
                contentDescription=null,
                modifier=Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .border(0.5.dp,cardBorder,RoundedCornerShape(18.dp))
                    .padding(4.dp),
            )
            Text(stringResource(R.string.app_name),fontSize=22.sp,fontWeight=FontWeight.Bold,color=colors.onSurface)
            Text(stringResource(R.string.app_subtitle),fontSize=13.sp,color=colors.onSurfaceVariant,textAlign=TextAlign.Center)
        }
        Text("VERSION INFO",Modifier.padding(start=14.dp),style=SettingsType.section.copy(fontSize=11.sp,letterSpacing=0.8.sp),color=colors.onSurfaceVariant)
        Column(
            Modifier.fillMaxWidth().clip(cardShape).background(cardBg).border(0.5.dp,cardBorder,cardShape).padding(horizontal=16.dp,vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp),
        ) {
            BuildInfoRow("Version",info.version)
            BuildInfoRow("Build","${info.number} · ${info.type}")
            BuildInfoRow("Commit",info.commit)
            BuildInfoRow("Device",info.device)
            BuildInfoRow("System",info.system)
        }
        if(hosts.isNotEmpty()) {
            Text("HOSTS",Modifier.padding(start=14.dp),style=SettingsType.section.copy(fontSize=11.sp,letterSpacing=0.8.sp),color=colors.onSurfaceVariant)
            Column(
                Modifier.fillMaxWidth().clip(cardShape).background(cardBg).border(0.5.dp,cardBorder,cardShape).padding(horizontal=16.dp,vertical=12.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp),
            ) {
                hosts.forEach {host->
                    val connected=host.phase=="connected"
                    val dot=latencyDotColor(connected,host.rttMs,colors.onSurfaceVariant,colors.error)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                        Text(host.server.label,Modifier.weight(1f),fontSize=13.sp,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(host.transport)
                                if(connected && host.rttMs!=null) append(" · ${host.rttMs} ms")
                                else append(" · ${host.phase}")
                            },
                            fontFamily=MonoUi,
                            fontSize=11.sp,
                            color=colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(cardShape).background(cardBg).border(0.5.dp,cardBorder,cardShape),
        ) {
            Row(
                Modifier.fillMaxWidth().clickable(role=Role.Button) {onCopy("Version info",info.description)}.padding(horizontal=16.dp,vertical=13.dp),
                verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp),
            ) {
                ChromeSymbol(ChromeIcon.COPY,Modifier.size(16.dp),colors.primary)
                Text("Copy Version Info",style=SettingsType.row,color=colors.onSurface)
            }
            HorizontalDivider(Modifier.padding(start=44.dp),thickness=0.5.dp,color=cardBorder)
            Row(
                Modifier.fillMaxWidth().clickable(role=Role.Button) {
                    val full=buildString {
                        appendLine(info.description)
                        if(hosts.isNotEmpty()) {
                            appendLine("Hosts:")
                            hosts.forEach {h->
                                appendLine("  - ${h.server.label} (${h.transport}): ${h.phase}${h.rttMs?.let {" ${it}ms"} ?: ""}${if(h.reconnectCount>0) " reconnects=${h.reconnectCount}" else ""}")
                            }
                        }
                        if(debugSummary.isNotBlank()) appendLine(debugSummary)
                    }.trim()
                    onCopy("Debug info",full)
                }.padding(horizontal=16.dp,vertical=13.dp),
                verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp),
            ) {
                ChromeSymbol(ChromeIcon.FILE,Modifier.size(16.dp),colors.primary)
                Column {
                    Text("Copy Debug Info",style=SettingsType.row,color=colors.onSurface)
                    Text("Includes version, connected hosts, network path, and active pane info.",style=SettingsType.detail,color=colors.onSurfaceVariant)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(cardShape).background(cardBg).border(0.5.dp,cardBorder,cardShape),
        ) {
            AboutLinkRow("Source code on GitHub") {onOpen(AppBuildInfo.repository)}
            HorizontalDivider(Modifier.padding(horizontal=16.dp),thickness=0.5.dp,color=cardBorder)
            AboutLinkRow("Apache License 2.0") {onOpen("${AppBuildInfo.repository}/blob/main/LICENSE")}
            HorizontalDivider(Modifier.padding(horizontal=16.dp),thickness=0.5.dp,color=cardBorder)
            AboutLinkRow("Open-source notices") {onOpen("${AppBuildInfo.repository}/blob/main/THIRD_PARTY_NOTICES.md")}
        }
        Column(
            Modifier.fillMaxWidth().padding(top=2.dp),
            horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(2.dp),
        ) {
            Text("Built with Kotlin, Jetpack Compose, Rust and libghostty-vt.",fontSize=12.sp,color=colors.onSurfaceVariant,textAlign=TextAlign.Center)
            Text("Provided on a best-effort basis, without warranty.",fontSize=12.sp,color=colors.onSurfaceVariant,textAlign=TextAlign.Center)
        }
    }
}

@Composable private fun AboutLinkRow(label: String,onClick: ()->Unit) {
    val colors=MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onClick).padding(horizontal=16.dp,vertical=13.dp),
        verticalAlignment=Alignment.CenterVertically,
    ) {
        Text(label,Modifier.weight(1f),style=SettingsType.row,color=colors.onSurface)
        ChromeSymbol(ChromeIcon.RIGHT,Modifier.size(14.dp),colors.onSurfaceVariant.copy(alpha=0.5f))
    }
}

@Composable private fun BuildInfoRow(label: String,value: String) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.Top) {
        Text(label,Modifier.width(68.dp),fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value,fontSize=13.sp,fontWeight=FontWeight.Medium)
    }
}

package dev.shulhi.rex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun SessionRow(target: SessionTarget,active: Boolean,last: Boolean,closing: Boolean,
    onSelect: ()->Unit,onClose: ()->Unit,onRename: ()->Unit={},revealed: Boolean,onReveal: (Boolean)->Unit) {
    val scheme=MaterialTheme.colorScheme
    val dark=scheme.surface.luminance()<=.5f
    val rowShape=RoundedCornerShape(14.dp)
    val actions=listOf(SwitcherRowAction("Rename session",ChromeIcon.EDIT,run=onRename),
        SwitcherRowAction("Close session",ChromeIcon.CLOSE,destructive=true,run=onClose))
    SwitcherSwipeRow(revealed,onReveal,actions,enabled=!closing) {
        Row(Modifier.fillMaxWidth()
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
            .clickable(enabled=!closing,onClick=onSelect)
            .semantics {
                if(!closing) customActions=actions.map {action->CustomAccessibilityAction(action.label) {onReveal(false);action.run();true}}
            }
            .heightIn(min=58.dp).padding(horizontal=12.dp,vertical=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if(active) scheme.primary else scheme.onSurfaceVariant.copy(alpha=0.35f)))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(
                    target.session.label,
                    style=SettingsType.paneTitle.copy(fontWeight=if(active) FontWeight.SemiBold else FontWeight.Medium),
                    color=if(active) scheme.primary else scheme.onSurface,
                    maxLines=1,overflow=TextOverflow.Ellipsis,
                )
                Text((target.detail?.let {"${it.attachment} · ${it.tabs} tab${if(it.tabs==1) "" else "s"} · ${it.panes} pane${if(it.panes==1) "" else "s"}"} ?: "Details not loaded"),
                    style=SettingsType.paneDetail,color=scheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            when {
                closing -> CircularProgressIndicator(Modifier.size(15.dp),strokeWidth=1.5.dp)
                active -> Text(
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
                last -> Text(
                    "Recent",
                    fontFamily=MonoUi,
                    fontSize=10.sp,
                    color=scheme.onSurfaceVariant,
                    modifier=Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(scheme.onSurface.copy(alpha=if(dark) 0.08f else 0.05f))
                        .padding(horizontal=7.dp,vertical=3.dp),
                )
            }
        }
    }
}

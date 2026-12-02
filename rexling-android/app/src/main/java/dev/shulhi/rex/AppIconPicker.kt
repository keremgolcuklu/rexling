package dev.shulhi.rex

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class AppIconOption(
    val key: String,
    val label: String,
    val subtitle: String,
    val aliasClass: String,
) {
    DEFAULT("default", "Rexling", "Default", "dev.shulhi.rex.LauncherDefault"),
    REXIE("rexie", "Rexie", "Rex macOS icon", "dev.shulhi.rex.LauncherRexie"),
    MIDNIGHT("midnight", "Midnight", "Dark dino", "dev.shulhi.rex.LauncherMidnight"),
    SHELL("shell", "Shell", "Dark terminal", "dev.shulhi.rex.LauncherShell"),
    VIBE("vibe", "Vibe", "Gradient terminal", "dev.shulhi.rex.LauncherAurora");

    companion object {
        fun fromKey(raw: String?): AppIconOption =
            entries.firstOrNull { it.key == raw } ?: DEFAULT
    }
}

internal object AppIconManager {
    fun apply(context: Context, selected: AppIconOption) {
        val pm = context.packageManager
        val pkg = context.packageName
        // Enable the newly selected alias first so the launcher always sees at least one active icon.
        runCatching {
            pm.setComponentEnabledSetting(
                ComponentName(pkg, selected.aliasClass),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        for (option in AppIconOption.entries) {
            if (option == selected) continue
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, option.aliasClass),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}

@Composable
internal fun AppIconSection(
    selected: AppIconOption,
    onSelect: (AppIconOption) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    RexSettingsSection("App icon") {
        AppIconOption.entries.forEachIndexed { idx, option ->
            if (idx > 0) RexSettingsInsetDivider()
            val active = option == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.RadioButton) { onSelect(option) }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AppIconPreview(option)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        option.label,
                        style = SettingsType.row.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                        color = colors.onSurface,
                    )
                    Text(option.subtitle, style = SettingsType.detail, color = colors.onSurfaceVariant)
                }
                if (active) {
                    Text("✓", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                }
            }
        }
    }
}

@Composable
private fun AppIconPreview(option: AppIconOption) {
    val shape = RoundedCornerShape(11.dp)
    val border = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    when (option) {
        AppIconOption.DEFAULT -> Box(
            Modifier.size(42.dp).clip(shape).background(Color.White).border(0.5.dp, border, shape).padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.rexlink_dinosaur), contentDescription = null, modifier = Modifier.fillMaxSize())
        }
        AppIconOption.REXIE -> Box(
            Modifier.size(42.dp).clip(shape).border(0.5.dp, border, shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.rex_icon_rexie), contentDescription = null, modifier = Modifier.fillMaxSize())
        }
        AppIconOption.MIDNIGHT -> Box(
            Modifier.size(42.dp).clip(shape).background(
                Brush.linearGradient(listOf(Color(0xFF111528), Color(0xFF232B4D))),
            ).border(0.5.dp, border, shape).padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.rexlink_dinosaur), contentDescription = null, modifier = Modifier.fillMaxSize())
        }
        AppIconOption.SHELL -> Box(
            Modifier.size(42.dp).clip(shape).background(
                Brush.linearGradient(listOf(Color(0xFF0C0E14), Color(0xFF1D202C))),
            ).border(0.5.dp, border, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(">_", fontFamily = MonoUi, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF97316))
        }
        AppIconOption.VIBE -> Box(
            Modifier.size(42.dp).clip(shape).background(
                Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFFEC4899), Color(0xFFF59E0B))),
            ).border(0.5.dp, border, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(">_", fontFamily = MonoUi, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

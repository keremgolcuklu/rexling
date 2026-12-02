package dev.shulhi.rex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState

internal data class HostDiagnosticRow(
    val server: ServerProfile,
    val phase: String,
    val transport: String,
    val rttMs: Int?,
    val reconnectCount: Int,
    val active: Boolean,
)

internal fun latencyDotColor(connected: Boolean, rttMs: Int?, fallback: Color, error: Color): Color = when {
    !connected -> fallback.copy(alpha = 0.45f)
    rttMs == null -> Color(0xFF4CAF50)
    rttMs < 80 -> Color(0xFF4CAF50)
    rttMs <= 250 -> Color(0xFFFFC107)
    else -> error
}

/** Rex iOS-style frosted-glass Network Diagnostics & Host Latency card. */
@Composable
internal fun NetworkDiagnosticsDialog(
    activeHost: HostDiagnosticRow?,
    hosts: List<HostDiagnosticRow>,
    networkAvailable: Boolean?,
    onSelectHost: (String) -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    FloatingGlassPanel(
        onClose = onDismiss,
        hazeState = hazeState,
    ) { dismiss ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val connected = activeHost?.phase == "connected"
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(latencyDotColor(connected, activeHost?.rttMs, colors.onSurfaceVariant, colors.error)),
                )
                Text(
                    activeHost?.server?.label ?: "Network Diagnostics",
                    style = SettingsType.row,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                activeHost?.rttMs?.let { ms ->
                    Text(
                        "$ms ms",
                        style = SettingsType.row,
                        fontFamily = MonoUi,
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(colors.onSurface.copy(alpha = if (dark) 0.10f else 0.06f))
                        .clickable(role = Role.Button, onClick = dismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(14.dp), colors.onSurface)
                }
            }

            val summary = buildString {
                append(if (networkAvailable == false) "Offline" else "Network online")
                activeHost?.let { host ->
                    if (host.transport.isNotBlank()) append(" · ${host.transport}")
                    append(" · ${host.phase}")
                    if (host.reconnectCount > 0) append(" · ↻ ${host.reconnectCount} reconnects")
                }
            }
            Text(
                summary,
                style = SettingsType.detail,
                color = colors.onSurfaceVariant,
            )

            if (hosts.isNotEmpty()) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant.copy(alpha = 0.35f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    hosts.forEach { host ->
                        val connected = host.phase == "connected"
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (host.active) colors.onSurface.copy(alpha = if (dark) 0.10f else 0.06f)
                                    else Color.Transparent,
                                )
                                .clickable(role = Role.Button) {
                                    onSelectHost(host.server.id)
                                    dismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(latencyDotColor(connected, host.rttMs, colors.onSurfaceVariant, colors.error)),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    host.server.label,
                                    style = SettingsType.row,
                                    fontWeight = if (host.active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    buildString {
                                        append(host.transport)
                                        append(" · ")
                                        append(host.phase)
                                        if (host.reconnectCount > 0) append(" · ↻${host.reconnectCount}")
                                    },
                                    style = SettingsType.detail,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                when {
                                    connected && host.rttMs != null -> "${host.rttMs} ms"
                                    connected -> "connected"
                                    else -> host.phase
                                },
                                fontSize = 12.sp,
                                fontFamily = MonoUi,
                                fontWeight = FontWeight.Medium,
                                color = if (connected) colors.onSurface else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Compact floating HUD pill showing live host, transport path, RTT, and terminal dimensions. */
@Composable
internal fun FloatingNetworkDiagnosticsOverlay(
    activeHost: HostDiagnosticRow?,
    hosts: List<HostDiagnosticRow>,
    dimensions: Pair<Int, Int>?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val host = activeHost ?: hosts.firstOrNull() ?: return
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() <= .5f
    val connected = host.phase == "connected"
    val dot = latencyDotColor(connected, host.rttMs, colors.onSurfaceVariant, colors.error)
    val pillShape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(pillShape)
            .background(
                if (dark) colors.surfaceContainerHigh.copy(alpha = 0.88f)
                else colors.surface.copy(alpha = 0.90f),
            )
            .border(
                0.75.dp,
                colors.outlineVariant.copy(alpha = if (dark) 0.35f else 0.45f),
                pillShape,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Text(
            host.server.label,
            fontFamily = MonoUi,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            host.transport,
            fontFamily = MonoUi,
            fontSize = 10.sp,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            when {
                connected && host.rttMs != null -> "${host.rttMs}ms"
                connected -> "ok"
                else -> host.phase
            },
            fontFamily = MonoUi,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = dot,
            maxLines = 1,
        )
        if (host.reconnectCount > 0) {
            Text(
                "↻${host.reconnectCount}",
                fontFamily = MonoUi,
                fontSize = 10.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (dimensions != null && dimensions.first > 0 && dimensions.second > 0) {
            Text(
                "${dimensions.first}×${dimensions.second}",
                fontFamily = MonoUi,
                fontSize = 10.sp,
                color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
            )
        }
    }
}

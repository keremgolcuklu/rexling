package dev.shulhi.rex

import android.content.Context
import android.media.RingtoneManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class TerminalBellMode(val key: String, val label: String) {
    OFF("off", "Off"),
    VISUAL("visual", "Visual"),
    HAPTIC("haptic", "Haptic"),
    BOTH("both", "Both"),
    ;

    val visual: Boolean get() = this == VISUAL || this == BOTH
    val haptic: Boolean get() = this == HAPTIC || this == BOTH

    companion object {
        fun fromKey(key: String?): TerminalBellMode =
            entries.firstOrNull { it.key == key } ?: BOTH
    }
}

/**
 * macOS Rex / Ghostty style subtle visual bell: a theme-aware accent border glow
 * and faint surface pulse that fades smoothly over 280ms without blinding the screen.
 */
@Composable
internal fun TerminalBellOverlay(
    bellSerial: Long,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 0.dp,
) {
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(bellSerial, enabled) {
        if (!enabled || bellSerial <= 0L) return@LaunchedEffect
        pulse.snapTo(1f)
        pulse.animateTo(0f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
    }
    val alpha = pulse.value
    if (alpha <= 0.005f) return
    val accent = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxSize()) {
        val radiusPx = cornerRadius.toPx()
        val strokePx = 2.5.dp.toPx()
        val inset = strokePx / 2f
        val rectSize = Size(
            (size.width - strokePx).coerceAtLeast(0f),
            (size.height - strokePx).coerceAtLeast(0f),
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.08f * alpha),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.65f * alpha),
            topLeft = Offset(inset, inset),
            size = rectSize,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = strokePx),
        )
    }
}

internal fun playTerminalBellSound(context: Context) {
    runCatching {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
        RingtoneManager.getRingtone(context.applicationContext, uri)?.play()
    }
}

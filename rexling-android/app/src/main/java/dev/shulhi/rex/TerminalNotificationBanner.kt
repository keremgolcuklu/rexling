package dev.shulhi.rex

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState

/** macOS-style frosted-glass top-right notification banner for OSC 9 / 99 / 777 alerts. */
@Composable
internal fun TerminalNotificationBanner(
    notification: TerminalDesktopNotification?,
    serverLabel: String,
    canOpen: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = notification != null,
        modifier = modifier,
        enter = slideInVertically(initialOffsetY = { -it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it / 2 }) + fadeOut(),
    ) {
        val item = notification ?: return@AnimatedVisibility
        val colors = MaterialTheme.colorScheme
        val dark = colors.surface.luminance() <= .5f
        val shape = RoundedCornerShape(16.dp)
        val containerColor = if (dark) colors.surfaceContainerHigh else colors.surface
        val borderColor = colors.outlineVariant.copy(alpha = if (dark) .55f else .75f)
        val title = item.title.ifBlank { serverLabel.ifBlank { "Terminal" } }
        val body = item.body.ifBlank { item.title }
        val showBody = item.body.isNotBlank() && item.body != title

        Surface(
            modifier = Modifier
                .widthIn(min = 240.dp, max = 360.dp)
                .pointerInput(item.serial) {
                    var dx = 0f
                    var dy = 0f
                    detectDragGestures(
                        onDragStart = { dx = 0f; dy = 0f },
                        onDrag = { _, dragAmount ->
                            dx += dragAmount.x
                            dy += dragAmount.y
                            if (dy < -36f || dx > 64f) onDismiss()
                        },
                    )
                },
            shape = shape,
            color = containerColor,
            shadowElevation = if (dark) 6.dp else 3.dp,
            border = BorderStroke(0.75.dp, borderColor),
        ) {
            Row(
                Modifier
                    .then(if (canOpen) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
                    .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .padding(top = 5.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                )
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        title,
                        style = SettingsType.row,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showBody) {
                        Text(
                            body,
                            style = SettingsType.detail,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (canOpen) {
                    Box(
                        Modifier
                            .align(Alignment.CenterVertically)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primary.copy(alpha = if (dark) .22f else .14f))
                            .clickable(role = Role.Button, onClick = onOpen)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            "Open",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                        )
                    }
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { contentDescription = "Dismiss notification" },
                    contentAlignment = Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(15.dp), colors.onSurfaceVariant)
                }
            }
        }
    }
}

/** macOS/iOS-style floating frosted-glass pill for undoing a closed tab or pane. */
@Composable
internal fun UndoCloseBanner(
    close: UndoTerminalClose?,
    onUndo: (Long) -> Unit,
    onDismiss: (Long) -> Unit,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = close != null,
        modifier = modifier,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
    ) {
        val item = close ?: return@AnimatedVisibility
        val colors = MaterialTheme.colorScheme
        val dark = colors.surface.luminance() <= .5f
        val shape = RoundedCornerShape(999.dp)
        val containerColor = if (dark) colors.surfaceContainerHigh else colors.surface
        val borderColor = colors.outlineVariant.copy(alpha = if (dark) .55f else .75f)
        Surface(
            modifier = Modifier.widthIn(min = 190.dp, max = 340.dp),
            shape = shape,
            color = containerColor,
            shadowElevation = if (dark) 6.dp else 3.dp,
            border = BorderStroke(0.75.dp, borderColor),
        ) {
            Row(
                Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    if (item.tab) "Tab closed" else "Pane closed",
                    style = SettingsType.row,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.primary.copy(alpha = if (dark) .24f else .14f))
                        .clickable(role = Role.Button, onClick = { onUndo(item.serial) })
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                ) {
                    Text(
                        "Undo",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = { onDismiss(item.serial) })
                        .semantics { contentDescription = "Dismiss Undo" },
                    contentAlignment = Alignment.Center,
                ) {
                    ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(14.dp), colors.onSurfaceVariant)
                }
            }
        }
    }
}

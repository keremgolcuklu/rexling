package dev.shulhi.rex

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Rex iOS-style native multi-line message composer floating above the keyboard toolbar.
 * Gives full Android IME support (autocorrect, voice dictation, cursor editing, multi-line drafts)
 * and sends directly into the active terminal pane.
 */
@Composable
internal fun PromptComposer(
    visible: Boolean,
    paneTitle: String,
    text: String,
    onTextChange: (String) -> Unit,
    canAttach: Boolean,
    enabled: Boolean,
    onAttachImage: () -> Unit,
    onAttachFile: () -> Unit,
    onPaste: () -> Unit,
    onSend: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
    ) {
        val colors = MaterialTheme.colorScheme
        val dark = colors.surface.luminance() <= .5f
        val shape = RoundedCornerShape(20.dp)
        val surfaceBg = colors.surfaceContainerHigh.copy(alpha = if (dark) 0.94f else 0.97f)
        val borderColor = colors.onSurface.copy(alpha = if (dark) 0.16f else 0.12f)
        val focusRequester = remember { FocusRequester() }
        var attachMenu by remember { mutableStateOf(false) }

        LaunchedEffect(visible) {
            if (visible) runCatching { focusRequester.requestFocus() }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clip(shape)
                .background(surfaceBg)
                .border(0.75.dp, borderColor, shape)
                .padding(start = 14.dp, end = 10.dp, top = 11.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp, max = 140.dp),
            ) {
                if (text.isEmpty()) {
                    Text(
                        "Message · ${paneTitle.ifBlank { "Terminal" }}...",
                        style = SettingsType.row,
                        color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    textStyle = SettingsType.row.copy(
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.onSurface.copy(alpha = if (dark) 0.10f else 0.07f))
                                .clickable(role = Role.Button) { attachMenu = true }
                                .semantics { contentDescription = "Attach or paste" },
                            contentAlignment = Alignment.Center,
                        ) {
                            ChromeSymbol(ChromeIcon.ADD, Modifier.size(16.dp), colors.onSurface)
                        }
                        DropdownMenu(
                            expanded = attachMenu,
                            onDismissRequest = { attachMenu = false },
                            containerColor = colors.surface,
                            tonalElevation = 0.dp,
                        ) {
                            TerminalMenuItem("Insert photo…", ChromeIcon.IMAGE, enabled = canAttach) {
                                attachMenu = false
                                onAttachImage()
                            }
                            TerminalMenuItem("Insert file…", ChromeIcon.FILE, enabled = canAttach) {
                                attachMenu = false
                                onAttachFile()
                            }
                            TerminalMenuItem("Paste from clipboard", ChromeIcon.PASTE, enabled = enabled) {
                                attachMenu = false
                                onPaste()
                            }
                        }
                    }
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onClose)
                            .semantics { contentDescription = "Close composer" },
                        contentAlignment = Alignment.Center,
                    ) {
                        ChromeSymbol(ChromeIcon.CLOSE, Modifier.size(15.dp), colors.onSurfaceVariant)
                    }
                }
                val canSend = enabled && text.isNotBlank()
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend) colors.primary
                            else colors.onSurface.copy(alpha = if (dark) 0.10f else 0.08f),
                        )
                        .clickable(enabled = canSend, role = Role.Button) {
                            onSend(text)
                        }
                        .semantics { contentDescription = "Send message" },
                    contentAlignment = Alignment.Center,
                ) {
                    ChromeSymbol(
                        ChromeIcon.UP,
                        Modifier.size(16.dp),
                        if (canSend) colors.onPrimary else colors.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

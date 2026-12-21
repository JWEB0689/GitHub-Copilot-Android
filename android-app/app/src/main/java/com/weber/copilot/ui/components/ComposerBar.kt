package com.weber.copilot.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.weber.copilot.data.model.DEFAULT_SLASH_COMMANDS
import com.weber.copilot.data.model.SnippetAttachment
import com.weber.copilot.ui.theme.GhBlue
import com.weber.copilot.ui.theme.GhBorder
import com.weber.copilot.ui.theme.GhCanvas
import com.weber.copilot.ui.theme.GhRed
import com.weber.copilot.ui.theme.GhSurface
import com.weber.copilot.ui.theme.GhSurfaceElevated
import com.weber.copilot.ui.theme.GhTextMuted

@Composable
fun ComposerBar(
    prompt: String,
    attachments: List<SnippetAttachment>,
    isGenerating: Boolean,
    onPromptChange: (String) -> Unit,
    onSend: () -> Unit,
    onAbort: () -> Unit,
    onAttachClick: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val showSlashMenu = prompt.startsWith("/") && !prompt.contains("\n")

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = GhSurface,
        border = BorderStroke(1.dp, GhBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showSlashMenu) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DEFAULT_SLASH_COMMANDS
                        .filter { it.command.startsWith(prompt.trim(), ignoreCase = true) || prompt.trim() == "/" }
                        .forEach { cmd ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = GhSurfaceElevated,
                                border = BorderStroke(1.dp, GhBorder),
                                modifier = Modifier.clickable {
                                    if (cmd.command == "/clear") {
                                        onPromptChange("/clear")
                                        onSend()
                                    } else {
                                        onPromptChange(cmd.template)
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cmd.command,
                                        color = GhBlue,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        text = cmd.label,
                                        color = GhTextMuted,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                }
            }

            if (attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    attachments.forEach { att ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = GhCanvas,
                            border = BorderStroke(1.dp, GhBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = att.name,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                IconButton(
                                    onClick = { onRemoveAttachment(att.id) },
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove attachment",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onAttachClick) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = "Attach snippet",
                        tint = GhTextMuted
                    )
                }

                OutlinedTextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    placeholder = { Text("Ask Copilot or type / for commands") },
                    maxLines = 5,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GhBlue,
                        unfocusedBorderColor = GhBorder,
                        focusedContainerColor = GhCanvas,
                        unfocusedContainerColor = GhCanvas
                    )
                )

                if (isGenerating) {
                    FilledIconButton(
                        onClick = onAbort,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = GhRed)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop generating"
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = onSend,
                        enabled = prompt.isNotBlank(),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = GhBlue)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send prompt"
                        )
                    }
                }
            }
        }
    }
}

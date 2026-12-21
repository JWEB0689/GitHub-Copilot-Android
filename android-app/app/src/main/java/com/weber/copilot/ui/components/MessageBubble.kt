package com.weber.copilot.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.weber.copilot.data.model.ChatMessage
import com.weber.copilot.data.model.MessageRole
import com.weber.copilot.ui.theme.GhBlue
import com.weber.copilot.ui.theme.GhBorder
import com.weber.copilot.ui.theme.GhCanvas
import com.weber.copilot.ui.theme.GhPurple
import com.weber.copilot.ui.theme.GhSurface
import com.weber.copilot.ui.theme.GhSurfaceElevated
import com.weber.copilot.ui.theme.GhTextMuted
import com.weber.copilot.ui.theme.GhTextPrimary

private sealed class ContentSegment {
    data class Plain(val text: String) : ContentSegment()
    data class Code(val language: String, val code: String) : ContentSegment()
}

private fun parseSegments(raw: String): List<ContentSegment> {
    if (!raw.contains("```")) return listOf(ContentSegment.Plain(raw))
    val segments = mutableListOf<ContentSegment>()
    val regex = Regex("```(\\w*)\\n?([\\s\\S]*?)```")
    var lastIndex = 0
    for (match in regex.findAll(raw)) {
        if (match.range.first > lastIndex) {
            val before = raw.substring(lastIndex, match.range.first).trim()
            if (before.isNotEmpty()) segments.add(ContentSegment.Plain(before))
        }
        segments.add(
            ContentSegment.Code(
                language = match.groupValues[1].ifBlank { "code" },
                code = match.groupValues[2].trimEnd()
            )
        )
        lastIndex = match.range.last + 1
    }
    if (lastIndex < raw.length) {
        val after = raw.substring(lastIndex).trim()
        if (after.isNotEmpty()) segments.add(ContentSegment.Plain(after))
    }
    return segments
}

@Composable
fun MessageBubble(message: ChatMessage, modifier: Modifier = Modifier) {
    val isUser = message.role == MessageRole.USER
    val bgColor = if (isUser) GhSurfaceElevated else GhSurface
    val accent = if (isUser) GhBlue else GhPurple

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, GhBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isUser) Icons.Rounded.Person else Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isUser) "You" else "Copilot",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent
                )
            }

            if (message.attachments.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    message.attachments.forEach { att ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = GhCanvas,
                            border = BorderStroke(1.dp, GhBorder)
                        ) {
                            Text(
                                text = att.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = GhTextMuted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (message.toolCalls.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    message.toolCalls.forEach { tc ->
                        ToolCallCard(item = tc)
                    }
                }
            }

            if (message.content.isNotBlank()) {
                parseSegments(message.content).forEach { seg ->
                    when (seg) {
                        is ContentSegment.Plain -> Text(
                            text = seg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = GhTextPrimary,
                            lineHeight = 22.sp
                        )
                        is ContentSegment.Code -> CodeBlockCard(
                            language = seg.language,
                            code = seg.code
                        )
                    }
                }
            }

            if (message.isStreaming) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = GhPurple,
                    trackColor = GhCanvas
                )
            }
        }
    }
}

@Composable
private fun CodeBlockCard(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = GhCanvas,
        border = BorderStroke(1.dp, GhBorder)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GhSurfaceElevated)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = GhTextMuted
                )
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(code)) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy code",
                        tint = GhTextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = GhTextPrimary
                )
            }
        }
    }
}

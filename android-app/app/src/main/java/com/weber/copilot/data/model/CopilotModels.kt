package com.weber.copilot.data.model

import java.util.UUID

enum class MessageRole { USER, ASSISTANT, SYSTEM }

enum class ToolStatus { RUNNING, COMPLETED, FAILED }

data class ToolCallItem(
    val id: String,
    val name: String,
    val argumentsJson: String? = null,
    val status: ToolStatus = ToolStatus.RUNNING,
    val error: String? = null
)

data class SnippetAttachment(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val content: String
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val toolCalls: List<ToolCallItem> = emptyList(),
    val attachments: List<SnippetAttachment> = emptyList()
)

data class CopilotSessionItem(
    val id: String,
    val title: String,
    val model: String,
    val repoContext: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
)

data class ModelOption(
    val id: String,
    val name: String
)

data class BridgeHealth(
    val ok: Boolean,
    val authenticated: Boolean = false,
    val login: String? = null,
    val statusMessage: String? = null,
    val allowAllTools: Boolean = false,
    val defaultModel: String? = null,
    val error: String? = null
)

data class SlashCommand(
    val command: String,
    val label: String,
    val template: String
)

val DEFAULT_SLASH_COMMANDS = listOf(
    SlashCommand("/explain", "Explain code or concept", "Explain the following clearly and concisely:\n"),
    SlashCommand("/fix", "Find and fix bugs", "Identify the bug and provide a minimal fixed version:\n"),
    SlashCommand("/review", "Code review", "Review this code for bugs, security issues, and improvements:\n"),
    SlashCommand("/tests", "Generate unit tests", "Write focused unit tests for:\n"),
    SlashCommand("/plan", "Break down a task", "Create a concise step-by-step implementation plan for:\n"),
    SlashCommand("/clear", "Clear conversation", "")
)

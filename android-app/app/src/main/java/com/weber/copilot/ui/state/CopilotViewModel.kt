package com.weber.copilot.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.weber.copilot.data.local.SecurePreferences
import com.weber.copilot.data.model.BridgeHealth
import com.weber.copilot.data.model.ChatMessage
import com.weber.copilot.data.model.CopilotSessionItem
import com.weber.copilot.data.model.MessageRole
import com.weber.copilot.data.model.ModelOption
import com.weber.copilot.data.model.SnippetAttachment
import com.weber.copilot.data.model.ToolCallItem
import com.weber.copilot.data.model.ToolStatus
import com.weber.copilot.data.remote.CopilotBridgeClient
import com.weber.copilot.data.remote.StreamEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class CopilotUiState(
    val sessions: List<CopilotSessionItem> = emptyList(),
    val activeSessionId: String = "",
    val models: List<ModelOption> = listOf(
        ModelOption("gpt-4.1", "GPT-4.1"),
        ModelOption("gpt-5", "GPT-5"),
        ModelOption("claude-sonnet-4.5", "Claude Sonnet 4.5")
    ),
    val selectedModel: String = "gpt-4.1",
    val repoContext: String = "",
    val promptInput: String = "",
    val pendingAttachments: List<SnippetAttachment> = emptyList(),
    val isGenerating: Boolean = false,
    val bridgeUrl: String = SecurePreferences.DEFAULT_BRIDGE_URL,
    val apiKey: String = "",
    val health: BridgeHealth? = null,
    val statusBanner: String? = null
) {
    val activeSession: CopilotSessionItem?
        get() = sessions.find { it.id == activeSessionId }
}

class CopilotViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = SecurePreferences(application)
    private val client = CopilotBridgeClient()
    private var streamJob: Job? = null

    private val _uiState = MutableStateFlow(
        CopilotUiState(
            selectedModel = prefs.defaultModel,
            repoContext = prefs.repoContext,
            bridgeUrl = prefs.bridgeUrl,
            apiKey = prefs.apiKey
        )
    )
    val uiState: StateFlow<CopilotUiState> = _uiState.asStateFlow()

    init {
        createNewSession()
        refreshBridgeStatus()
    }

    fun createNewSession() {
        val newSession = CopilotSessionItem(
            id = UUID.randomUUID().toString(),
            title = "New conversation",
            model = _uiState.value.selectedModel,
            repoContext = _uiState.value.repoContext.takeIf { it.isNotBlank() }
        )
        _uiState.update { state ->
            state.copy(
                sessions = listOf(newSession) + state.sessions,
                activeSessionId = newSession.id,
                pendingAttachments = emptyList()
            )
        }
    }

    fun selectSession(sessionId: String) {
        _uiState.update { it.copy(activeSessionId = sessionId) }
    }

    fun deleteSession(sessionId: String) {
        val state = _uiState.value
        viewModelScope.launch {
            client.deleteSession(state.bridgeUrl, state.apiKey, sessionId)
        }
        val remaining = state.sessions.filterNot { it.id == sessionId }
        if (remaining.isEmpty()) {
            _uiState.update { it.copy(sessions = emptyList()) }
            createNewSession()
        } else {
            _uiState.update {
                it.copy(
                    sessions = remaining,
                    activeSessionId = if (it.activeSessionId == sessionId) remaining.first().id else it.activeSessionId
                )
            }
        }
    }

    fun updatePromptInput(value: String) {
        _uiState.update { it.copy(promptInput = value) }
    }

    fun selectModel(modelId: String) {
        prefs.defaultModel = modelId
        _uiState.update { it.copy(selectedModel = modelId) }
    }

    fun updateRepoContext(repo: String) {
        prefs.repoContext = repo
        _uiState.update { it.copy(repoContext = repo.trim()) }
    }

    fun addAttachment(name: String, content: String) {
        if (content.isBlank()) return
        val att = SnippetAttachment(name = name.ifBlank { "snippet.txt" }, content = content)
        _uiState.update { it.copy(pendingAttachments = it.pendingAttachments + att) }
    }

    fun removeAttachment(id: String) {
        _uiState.update { state ->
            state.copy(pendingAttachments = state.pendingAttachments.filterNot { it.id == id })
        }
    }

    fun saveSettings(bridgeUrl: String, apiKey: String) {
        prefs.bridgeUrl = bridgeUrl
        prefs.apiKey = apiKey
        _uiState.update {
            it.copy(
                bridgeUrl = prefs.bridgeUrl,
                apiKey = prefs.apiKey,
                statusBanner = "Settings saved securely"
            )
        }
        refreshBridgeStatus()
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun refreshBridgeStatus() {
        val state = _uiState.value
        viewModelScope.launch {
            val health = client.checkHealth(state.bridgeUrl, state.apiKey)
            _uiState.update { it.copy(health = health) }
            if (health.ok) {
                client.listModels(state.bridgeUrl, state.apiKey).onSuccess { models ->
                    if (models.isNotEmpty()) {
                        _uiState.update { s ->
                            s.copy(
                                models = models,
                                selectedModel = if (models.any { m -> m.id == s.selectedModel }) {
                                    s.selectedModel
                                } else {
                                    models.first().id
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    fun sendPrompt() {
        val state = _uiState.value
        val text = state.promptInput.trim()
        if (text.isEmpty() || state.isGenerating) return

        if (text == "/clear") {
            _uiState.update { it.copy(promptInput = "") }
            createNewSession()
            return
        }

        val sessionId = state.activeSessionId
        val attachments = state.pendingAttachments
        val userMessage = ChatMessage(
            role = MessageRole.USER,
            content = text,
            attachments = attachments
        )
        val assistantMessageId = UUID.randomUUID().toString()
        val assistantPlaceholder = ChatMessage(
            id = assistantMessageId,
            role = MessageRole.ASSISTANT,
            content = "",
            isStreaming = true
        )

        _uiState.update { s ->
            s.copy(
                promptInput = "",
                pendingAttachments = emptyList(),
                isGenerating = true,
                sessions = s.sessions.map { session ->
                    if (session.id != sessionId) session
                    else session.copy(
                        title = if (session.title == "New conversation") text.take(42) else session.title,
                        model = s.selectedModel,
                        repoContext = s.repoContext.takeIf { it.isNotBlank() },
                        updatedAt = System.currentTimeMillis(),
                        messages = session.messages + userMessage + assistantPlaceholder
                    )
                }
            )
        }

        streamJob = viewModelScope.launch {
            client.streamChat(
                baseUrl = state.bridgeUrl,
                apiKey = state.apiKey,
                sessionId = sessionId,
                prompt = text,
                model = state.selectedModel,
                repoContext = state.repoContext.takeIf { it.isNotBlank() },
                attachments = attachments,
                onEvent = { event -> handleStreamEvent(sessionId, assistantMessageId, event) }
            )
            // Ensure streaming flag clears if connection ended without explicit done event
            updateAssistantMessage(sessionId, assistantMessageId) { it.copy(isStreaming = false) }
            _uiState.update { it.copy(isGenerating = false) }
        }
    }

    fun abortGeneration() {
        val state = _uiState.value
        val sessionId = state.activeSessionId
        streamJob?.cancel()
        streamJob = null
        viewModelScope.launch {
            client.abortSession(state.bridgeUrl, state.apiKey, sessionId)
        }
        _uiState.update { s ->
            s.copy(
                isGenerating = false,
                sessions = s.sessions.map { session ->
                    if (session.id != sessionId) session
                    else session.copy(
                        messages = session.messages.map { msg ->
                            if (msg.isStreaming) {
                                msg.copy(
                                    isStreaming = false,
                                    content = if (msg.content.isBlank()) "_Generation stopped._" else msg.content
                                )
                            } else msg
                        }
                    )
                }
            )
        }
    }

    private fun handleStreamEvent(sessionId: String, messageId: String, event: StreamEvent) {
        when (event) {
            is StreamEvent.Start -> Unit
            is StreamEvent.Delta -> updateAssistantMessage(sessionId, messageId) {
                it.copy(content = it.content + event.text)
            }
            is StreamEvent.ToolStart -> updateAssistantMessage(sessionId, messageId) {
                val updated = it.toolCalls + ToolCallItem(
                    id = event.toolCallId,
                    name = event.toolName,
                    argumentsJson = event.argsJson,
                    status = ToolStatus.RUNNING
                )
                it.copy(toolCalls = updated)
            }
            is StreamEvent.ToolComplete -> updateAssistantMessage(sessionId, messageId) { msg ->
                val updated = msg.toolCalls.map { tc ->
                    if (tc.id == event.toolCallId) {
                        tc.copy(
                            status = if (event.success) ToolStatus.COMPLETED else ToolStatus.FAILED,
                            error = event.error
                        )
                    } else tc
                }
                msg.copy(toolCalls = updated)
            }
            is StreamEvent.TaskComplete -> Unit
            is StreamEvent.Error -> updateAssistantMessage(sessionId, messageId) {
                val suffix = if (it.content.isBlank()) "" else "\n\n"
                it.copy(
                    isStreaming = false,
                    content = "${it.content}${suffix}Error: ${event.message}"
                )
            }
            is StreamEvent.Done -> updateAssistantMessage(sessionId, messageId) {
                it.copy(isStreaming = false)
            }
        }
    }

    private fun updateAssistantMessage(
        sessionId: String,
        messageId: String,
        transform: (ChatMessage) -> ChatMessage
    ) {
        _uiState.update { state ->
            state.copy(
                sessions = state.sessions.map { session ->
                    if (session.id != sessionId) session
                    else session.copy(
                        messages = session.messages.map { msg ->
                            if (msg.id == messageId) transform(msg) else msg
                        }
                    )
                }
            )
        }
    }
}

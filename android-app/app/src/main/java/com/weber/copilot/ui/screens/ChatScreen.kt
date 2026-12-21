package com.weber.copilot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.weber.copilot.ui.components.AttachSnippetDialog
import com.weber.copilot.ui.components.ComposerBar
import com.weber.copilot.ui.components.MessageBubble
import com.weber.copilot.ui.components.ModelPickerDialog
import com.weber.copilot.ui.components.RepoContextDialog
import com.weber.copilot.ui.state.CopilotUiState
import com.weber.copilot.ui.theme.GhBorder
import com.weber.copilot.ui.theme.GhCanvas
import com.weber.copilot.ui.theme.GhGreen
import com.weber.copilot.ui.theme.GhRed
import com.weber.copilot.ui.theme.GhSurface
import com.weber.copilot.ui.theme.GhTextMuted
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: CopilotUiState,
    onPromptChange: (String) -> Unit,
    onSend: () -> Unit,
    onAbort: () -> Unit,
    onNewSession: () -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onUpdateRepo: (String) -> Unit,
    onAttachSnippet: (String, String) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showModelDialog by remember { mutableStateOf(false) }
    var showRepoDialog by remember { mutableStateOf(false) }
    var showAttachDialog by remember { mutableStateOf(false) }

    val messages = state.activeSession?.messages.orEmpty()

    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = GhSurface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sessions", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = {
                        onNewSession()
                        scope.launch { drawerState.close() }
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = "New session")
                    }
                }
                state.sessions.forEach { session ->
                    NavigationDrawerItem(
                        label = {
                            Text(
                                text = session.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        selected = session.id == state.activeSessionId,
                        onClick = {
                            onSelectSession(session.id)
                            scope.launch { drawerState.close() }
                        },
                        badge = {
                            IconButton(
                                onClick = { onDeleteSession(session.id) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete session",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = GhCanvas,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = GhSurface),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Rounded.Menu, contentDescription = "Open sessions")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = state.activeSession?.title ?: "Copilot",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val healthText = when {
                                state.health == null -> "Checking bridge..."
                                state.health.ok && state.health.authenticated -> "Bridge connected"
                                state.health.ok -> "Bridge up (auth required)"
                                else -> "Bridge offline"
                            }
                            val healthColor = when {
                                state.health?.ok == true && state.health.authenticated -> GhGreen
                                else -> GhRed
                            }
                            Text(
                                text = healthText,
                                style = MaterialTheme.typography.labelSmall,
                                color = healthColor
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onNewSession) {
                            Icon(Icons.Rounded.Add, contentDescription = "New session")
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                        }
                    }
                )
            },
            bottomBar = {
                ComposerBar(
                    prompt = state.promptInput,
                    attachments = state.pendingAttachments,
                    isGenerating = state.isGenerating,
                    onPromptChange = onPromptChange,
                    onSend = onSend,
                    onAbort = onAbort,
                    onAttachClick = { showAttachDialog = true },
                    onRemoveAttachment = onRemoveAttachment
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = { showModelDialog = true },
                        label = { Text(state.selectedModel, maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    AssistChip(
                        onClick = { showRepoDialog = true },
                        label = {
                            Text(
                                text = state.repoContext.ifBlank { "Set repo context" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }

                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = GhSurface,
                            border = BorderStroke(1.dp, GhBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "GitHub Copilot Agent",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Ask a question, attach a snippet, or type / for quick commands.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = GhTextMuted
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            MessageBubble(message = msg)
                        }
                    }
                }
            }
        }
    }

    if (showModelDialog) {
        ModelPickerDialog(
            models = state.models,
            selectedModel = state.selectedModel,
            onSelect = onSelectModel,
            onDismiss = { showModelDialog = false }
        )
    }
    if (showRepoDialog) {
        RepoContextDialog(
            currentRepo = state.repoContext,
            onSave = onUpdateRepo,
            onDismiss = { showRepoDialog = false }
        )
    }
    if (showAttachDialog) {
        AttachSnippetDialog(
            onAttach = onAttachSnippet,
            onDismiss = { showAttachDialog = false }
        )
    }
}

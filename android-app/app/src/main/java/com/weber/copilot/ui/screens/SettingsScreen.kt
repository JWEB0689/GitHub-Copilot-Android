package com.weber.copilot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.weber.copilot.ui.state.CopilotUiState
import com.weber.copilot.ui.theme.GhBorder
import com.weber.copilot.ui.theme.GhCanvas
import com.weber.copilot.ui.theme.GhGreen
import com.weber.copilot.ui.theme.GhRed
import com.weber.copilot.ui.theme.GhSurface
import com.weber.copilot.ui.theme.GhTextMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: CopilotUiState,
    onSave: (bridgeUrl: String, apiKey: String) -> Unit,
    onTestConnection: () -> Unit,
    onClearBanner: () -> Unit = {},
    onBack: () -> Unit
) {
    var bridgeUrl by remember(state.bridgeUrl) { mutableStateOf(state.bridgeUrl) }
    var apiKey by remember(state.apiKey) { mutableStateOf(state.apiKey) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearBanner()
        }
    }

    Scaffold(
        containerColor = GhCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = GhSurface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Bridge Settings") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = GhSurface,
                border = BorderStroke(1.dp, GhBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Runtime Requirement",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "The GitHub Copilot SDK (transitioning to Microsoft Copilot SDK) drives a native desktop/server runtime over JSON-RPC. Run the included Node.js bridge-server on your PC, Mac, or Linux host and connect here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GhTextMuted
                    )
                }
            }

            OutlinedTextField(
                value = bridgeUrl,
                onValueChange = { bridgeUrl = it },
                label = { Text("Bridge Endpoint URL") },
                supportingText = { Text("Emulator: http://10.0.2.2:8787  |  LAN: http://<PC_IP>:8787") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { bridgeUrl = "http://10.0.2.2:8787" },
                    label = { Text("Emulator") }
                )
                AssistChip(
                    onClick = { bridgeUrl = "http://127.0.0.1:8787" },
                    label = { Text("Localhost") }
                )
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("Bridge API Key (Encrypted)") },
                supportingText = { Text("Stored via EncryptedSharedPreferences + Android Keystore.") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { onSave(bridgeUrl, apiKey) }) {
                    Text("Save & Connect")
                }
                OutlinedButton(onClick = onTestConnection) {
                    Text("Check Health")
                }
            }

            state.health?.let { health ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GhSurface,
                    border = BorderStroke(1.dp, if (health.ok) GhGreen else GhRed)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (health.ok) "Connected to Copilot SDK Bridge" else "Connection Failed",
                            color = if (health.ok) GhGreen else GhRed,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (health.ok) {
                            val authLabel = when {
                                health.authenticated && !health.login.isNullOrBlank() -> "Authenticated as @${health.login}"
                                health.authenticated -> "Authenticated"
                                else -> "Not signed in — run `copilot login` on bridge host"
                            }
                            Text(
                                text = "GitHub Auth: $authLabel",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Auto-approve tools: ${if (health.allowAllTools) "Enabled" else "Restricted (read-only)"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else if (!health.error.isNullOrBlank()) {
                            Text(
                                text = health.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = GhTextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

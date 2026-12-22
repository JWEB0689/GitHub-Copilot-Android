package com.weber.copilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.weber.copilot.ui.screens.ChatScreen
import com.weber.copilot.ui.screens.SettingsScreen
import com.weber.copilot.ui.state.CopilotViewModel
import com.weber.copilot.ui.theme.GitHubCopilotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GitHubCopilotTheme {
                val navController = rememberNavController()
                val viewModel: CopilotViewModel = viewModel()
                val state by viewModel.uiState.collectAsState()

                NavHost(navController = navController, startDestination = "chat") {
                    composable("chat") {
                        ChatScreen(
                            state = state,
                            onPromptChange = viewModel::updatePromptInput,
                            onSend = viewModel::sendPrompt,
                            onAbort = viewModel::abortGeneration,
                            onNewSession = viewModel::createNewSession,
                            onSelectSession = viewModel::selectSession,
                            onDeleteSession = viewModel::deleteSession,
                            onSelectModel = viewModel::selectModel,
                            onUpdateRepo = viewModel::updateRepoContext,
                            onAttachSnippet = viewModel::addAttachment,
                            onRemoveAttachment = viewModel::removeAttachment,
                            onOpenSettings = { navController.navigate("settings") }
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            state = state,
                            onSave = { url, key -> viewModel.saveSettings(url, key) },
                            onTestConnection = viewModel::refreshBridgeStatus,
                            onClearBanner = viewModel::clearStatusBanner,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

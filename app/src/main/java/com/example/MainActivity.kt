package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.components.CyberGradientBackground
import com.example.ui.components.TextToSpeechHelper
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.AccessibilityGuideScreen
import com.example.ui.theme.DakshTheme
import com.example.ui.viewmodel.ChatViewModel
import kotlinx.coroutines.launch

enum class Screen {
    Chat, Settings, AccessibilityGuide
}

class MainActivity : ComponentActivity() {
    private lateinit var ttsHelper: TextToSpeechHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Initialize Speech synthesis helper
        ttsHelper = TextToSpeechHelper(this)

        setContent {
            val viewModel: ChatViewModel = viewModel()
            val isDarkMode by viewModel.darkModeEnabled.collectAsState()

            var showSplash by remember { mutableStateOf(true) }
            var currentScreen by remember { mutableStateOf(Screen.Chat) }

            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val scope = rememberCoroutineScope()

            DakshTheme(darkTheme = isDarkMode) {
                if (showSplash) {
                    SplashScreen(
                        onTimeout = { showSplash = false },
                        darkTheme = isDarkMode
                    )
                } else {
                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        drawerContent = {
                            ModalDrawerSheet(
                                modifier = Modifier.width(310.dp),
                                drawerContainerColor = MaterialTheme.colorScheme.background
                            ) {
                                HistoryScreen(
                                    viewModel = viewModel,
                                    onChatSelected = {
                                        scope.launch { drawerState.close() }
                                        currentScreen = Screen.Chat
                                    },
                                    onNavigateToSettings = {
                                        currentScreen = Screen.Settings
                                        scope.launch { drawerState.close() }
                                    },
                                    onNavigateToAccessibilityGuide = {
                                        currentScreen = Screen.AccessibilityGuide
                                        scope.launch { drawerState.close() }
                                    },
                                    darkTheme = isDarkMode
                                )
                            }
                        }
                    ) {
                        CyberGradientBackground(darkTheme = isDarkMode) {
                            Scaffold(
                                modifier = Modifier.fillMaxSize(),
                                containerColor = androidx.compose.ui.graphics.Color.Transparent
                            ) { innerPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    when (currentScreen) {
                                        Screen.Chat -> {
                                            ChatScreen(
                                                viewModel = viewModel,
                                                ttsHelper = ttsHelper,
                                                onToggleDrawer = {
                                                    scope.launch {
                                                        if (drawerState.isClosed) drawerState.open() else drawerState.close()
                                                    }
                                                },
                                                darkTheme = isDarkMode
                                            )
                                        }
                                        Screen.Settings -> {
                                            SettingsScreen(
                                                viewModel = viewModel,
                                                onNavigateBack = { currentScreen = Screen.Chat },
                                                darkTheme = isDarkMode
                                            )
                                        }
                                        Screen.AccessibilityGuide -> {
                                            AccessibilityGuideScreen(
                                                onBack = { currentScreen = Screen.Chat }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        // Safe shutdown of text-to-speech engine on activity exit
        ttsHelper.shutdown()
        super.onDestroy()
    }
}

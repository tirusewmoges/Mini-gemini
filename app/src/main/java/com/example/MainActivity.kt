package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.assist.AssistLaunchContracts
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.auth.configureAppCheck
import com.example.auth.signOut
import com.example.data.AppSettings
import com.example.data.AppSettingsRepository
import com.example.data.ChatRepository
import com.example.data.CloudFileRepository
import com.example.data.GeminiAiService
import com.example.data.ThemePreference
import com.example.ui.ChatScreen
import com.example.ui.ChatViewModel
import com.example.ui.SettingsScreen
import com.example.ui.theme.MiniGeminiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

data class PendingAssistLaunch(
    val nonce: Long = System.nanoTime(),
    val openConversationId: String? = null,
    val openCloudFiles: Boolean = false,
    val requestMicPermission: Boolean = false
)

class MainActivity : ComponentActivity() {
    private var pendingAssistLaunch by mutableStateOf<PendingAssistLaunch?>(null)

    private fun parseAssistLaunchIntent(intent: Intent?): PendingAssistLaunch? {
        intent ?: return null
        val convId = intent.getStringExtra(AssistLaunchContracts.EXTRA_OPEN_CONVERSATION_ID)
        val openCloud = intent.getBooleanExtra(AssistLaunchContracts.EXTRA_OPEN_CLOUD_FILES, false)
        val requestMic = intent.getBooleanExtra(AssistLaunchContracts.EXTRA_REQUEST_MIC_PERMISSION, false)
        if (convId.isNullOrBlank() && !openCloud && !requestMic) return null
        return PendingAssistLaunch(
            openConversationId = convId,
            openCloudFiles = openCloud,
            requestMicPermission = requestMic
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseAssistLaunchIntent(intent)?.let { pendingAssistLaunch = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        pendingAssistLaunch = parseAssistLaunchIntent(intent)

        // STEP 2: Enable edge-to-edge and render Auth-gated Compose navigation
        enableEdgeToEdge()
        setContent {
            val settingsRepo = remember { AppSettingsRepository(applicationContext) }
            val appSettings by settingsRepo.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            val useDarkTheme = when (appSettings.theme) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.DARK -> true
                ThemePreference.LIGHT -> false
            }

            LaunchedEffect(useDarkTheme) {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            MiniGeminiTheme(
                darkTheme = useDarkTheme,
                uiScale = appSettings.uiScale,
                accentStyle = appSettings.accentStyle
            ) {
                AppNavigation(
                    settingsRepository = settingsRepo,
                    pendingAssistLaunch = pendingAssistLaunch,
                    onConsumeAssistLaunch = { pendingAssistLaunch = null }
                )
            }
        }
    }
}

@Composable
fun AppNavigation(
    settingsRepository: AppSettingsRepository,
    pendingAssistLaunch: PendingAssistLaunch? = null,
    onConsumeAssistLaunch: () -> Unit = {},
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val viewModel: ChatViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        ChatViewModel(
                            appContext = app.applicationContext,
                            repository = ChatRepository(app.applicationContext),
                            cloudFileRepository = CloudFileRepository(app.applicationContext),
                            aiService = GeminiAiService(),
                            settingsRepository = settingsRepository,
                            currentUserId = user.uid
                        )
                    }
                }
            )

            var showSettings by rememberSaveable { mutableStateOf(false) }
            val settings by viewModel.settingsState.collectAsStateWithLifecycle()
            val composerState by viewModel.composerState.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val scope = rememberCoroutineScope()

            if (showSettings) {
                SettingsScreen(
                    settings = settings,
                    currentUser = user,
                    isSpeakingPreview = composerState.speakingMessageKey == "voice_preview",
                    onBack = { showSettings = false },
                    onSelectTheme = viewModel::setTheme,
                    onSelectUiScale = viewModel::setUiScale,
                    onSelectAccentStyle = viewModel::setAccentStyle,
                    onSelectDefaultMode = viewModel::setDefaultMode,
                    onSelectPersona = viewModel::setPersona,
                    onSelectCreativity = viewModel::setCreativity,
                    onSelectMemoryDepth = viewModel::setMemoryDepth,
                    onSelectImageStyle = viewModel::setImageStyle,
                    onSelectOutputLanguage = viewModel::setOutputLanguage,
                    onSelectAiVoice = viewModel::setAiVoice,
                    onPreviewAiVoice = viewModel::previewAiVoice,
                    onStopSpeaking = viewModel::stopSpeakingAi,
                    onSelectSpeechSpeed = viewModel::setSpeechSpeed,
                    onSelectResponseLength = viewModel::setResponseLength,
                    onSaveCustomInstructions = viewModel::setCustomInstructions,
                    onToggleShowMessageStats = viewModel::setShowMessageStats,
                    onToggleAutoFollowUps = viewModel::setAutoFollowUps,
                    onToggleAutoSpeakReplies = viewModel::setAutoSpeakReplies,
                    onToggleAssistScreenshot = viewModel::setAssistIncludeScreenshot,
                    onToggleAssistScreenText = viewModel::setAssistIncludeScreenText,
                    onToggleAssistAutoSpeak = viewModel::setAssistAutoSpeak,
                    onClearAllChats = {
                        viewModel.clearAllConversations()
                        showSettings = false
                    },
                    onSignOut = {
                        viewModel.stopSpeakingAi()
                        showSettings = false
                        signOut(credentialManager = CredentialManager.create(context), scope = scope)
                    }
                )
            } else {
                ChatScreen(
                    viewModel = viewModel,
                    currentUser = user,
                    pendingAssistLaunch = pendingAssistLaunch,
                    onConsumeAssistLaunch = onConsumeAssistLaunch,
                    onOpenSettings = { showSettings = true }
                )
            }
        }
    }
}

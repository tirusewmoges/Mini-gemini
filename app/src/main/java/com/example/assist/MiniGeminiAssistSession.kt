package com.example.assist

import android.Manifest
import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import com.example.MainActivity
import com.example.auth.AppCheckDiagnostics
import com.example.auth.configureAppCheck
import com.example.auth.refreshAndVerifyAppCheck
import com.example.data.AiMode
import com.example.data.AppSettings
import com.example.data.AppSettingsRepository
import com.example.data.ChatRepository
import com.example.data.CloudFileRepository
import com.example.data.GeminiAiService
import com.example.data.GeminiAudioPlayer
import com.example.data.InAppVoiceRecorder
import com.example.data.MediaStorageHelper
import com.example.data.OutputLanguage
import com.example.data.ThemePreference
import com.example.ui.theme.MiniGeminiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "MiniGeminiAssistSess"

data class AssistOverlayState(
    val screenContext: ExtractedScreenContext = ExtractedScreenContext(),
    val includeScreenshot: Boolean = true,
    val includeScreenText: Boolean = true,
    val autoSpeakAnswer: Boolean = false,
    val targetLanguage: OutputLanguage = OutputLanguage.AUTO,
    val userDisabledFlags: Int = 0,
    val isSignedIn: Boolean = false,
    val userDisplayName: String? = null,
    val promptDraft: String = "",
    val activeQuestion: String = "",
    val answerText: String = "",
    val modelUsed: String? = null,
    val isGenerating: Boolean = false,
    val errorMessage: String? = null,
    val statusNotice: String? = null,
    val isRecordingVoice: Boolean = false,
    val isTranscribingVoice: Boolean = false,
    val voiceSeconds: Int = 0,
    val voiceAmplitude: Float = 0.12f,
    val isSpeaking: Boolean = false,
    val isSynthesizingSpeech: Boolean = false,
    val isSavingCloud: Boolean = false,
    val isOpeningInApp: Boolean = false,
    val savedToHistory: Boolean = false,
    val isSavingHistory: Boolean = false,
    val showTextInspector: Boolean = false,
    val showScreenshotZoom: Boolean = false
)

private class AssistSessionTreeOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onStartResume() {
        if (lifecycleRegistry.currentState == Lifecycle.State.CREATED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    fun onPauseStop() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
    }

    fun onDestroy() {
        onPauseStop()
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
    }
}

class MiniGeminiAssistSession(context: Context) : VoiceInteractionSession(context) {

    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val treeOwner = AssistSessionTreeOwner()

    private val settingsRepository = AppSettingsRepository(context.applicationContext)
    private val aiService = GeminiAiService()
    private val chatRepository = ChatRepository(context.applicationContext)
    private val cloudFileRepository = CloudFileRepository(context.applicationContext)
    private val voiceRecorder = InAppVoiceRecorder()
    private val audioPlayer = GeminiAudioPlayer()

    private val settingsFlow: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = sessionScope,
            started = SharingStarted.Eagerly,
            initialValue = AppSettings()
        )

    private val _uiState = MutableStateFlow(AssistOverlayState())
    val uiState: StateFlow<AssistOverlayState> = _uiState.asStateFlow()

    private var activeQueryJob: Job? = null
    private var activeSaveJob: Job? = null
    private var activeSavedConversationId: String? = null
    private var voiceTimerJob: Job? = null
    private var speechJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        try {
            configureAppCheck(context.applicationContext, null)
        } catch (e: Exception) {
            Log.w(TAG, "App Check init warning in session", e)
        }
        try {
            // Request both screen hierarchy text and screenshot whenever user triggers Assist.
            setDisabledShowContext(0)
        } catch (_: Exception) {
        }
        treeOwner.onCreate()
    }

    override fun onCreateContentView(): View {
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(treeOwner)
            setViewTreeSavedStateRegistryOwner(treeOwner)
            setContent {
                val settings by settingsFlow.collectAsStateWithLifecycle()
                val overlayState by uiState.collectAsStateWithLifecycle()
                val useDarkTheme = when (settings.theme) {
                    ThemePreference.SYSTEM -> isSystemInDarkTheme()
                    ThemePreference.DARK -> true
                    ThemePreference.LIGHT -> false
                }

                MiniGeminiTheme(
                    darkTheme = useDarkTheme,
                    uiScale = settings.uiScale,
                    accentStyle = settings.accentStyle
                ) {
                    AssistOverlayUi(
                        state = overlayState,
                        onDismiss = { hide() },
                        onPromptChange = { draft ->
                            _uiState.update { it.copy(promptDraft = draft, statusNotice = null) }
                        },
                        onToggleScreenshot = {
                            _uiState.update { it.copy(includeScreenshot = !it.includeScreenshot) }
                        },
                        onToggleScreenText = {
                            _uiState.update { it.copy(includeScreenText = !it.includeScreenText) }
                        },
                        onToggleAutoSpeak = {
                            val next = !_uiState.value.autoSpeakAnswer
                            _uiState.update { it.copy(autoSpeakAnswer = next) }
                            sessionScope.launch { settingsRepository.setAssistAutoSpeak(next) }
                        },
                        onSelectLanguage = { lang ->
                            _uiState.update { it.copy(targetLanguage = lang) }
                        },
                        onToggleTextInspector = {
                            _uiState.update { it.copy(showTextInspector = !it.showTextInspector) }
                        },
                        onToggleScreenshotZoom = { zoom ->
                            _uiState.update { it.copy(showScreenshotZoom = zoom) }
                        },
                        onAskPrompt = { question ->
                            askAboutScreen(question)
                        },
                        onStopGenerating = {
                            activeQueryJob?.cancel()
                            _uiState.update { it.copy(isGenerating = false) }
                        },
                        onStartVoice = { startVoiceInOverlay() },
                        onCancelVoice = { cancelVoiceInOverlay() },
                        onTranscribeVoice = { stopAndTranscribeVoiceInOverlay() },
                        onSendVoice = { stopAndSendVoiceInOverlay() },
                        onSpeakAnswer = { toggleSpeakAnswer() },
                        onSaveScreenToCloud = { saveScreenSnapshotToCloud() },
                        onSaveAnswerNoteToCloud = { saveAnswerNoteToCloud() },
                        onContinueInApp = { continueConversationInMainApp() },
                        onOpenFullApp = { openMainApp(requestMic = false, openCloud = false) },
                        onOpenAssistSettings = { openSystemAssistSettings() },
                        onClearStatus = { _uiState.update { it.copy(statusNotice = null) } },
                        onDismissError = { _uiState.update { it.copy(errorMessage = null) } }
                    )
                }
            }
        }
        return composeView
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        outInsets.contentInsets.top = 0
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_FRAME
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        attachTreeOwnersToWindowDecor()
        treeOwner.onStartResume()

        val settings = settingsFlow.value
        val currentUser = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        val disabledContext = try {
            userDisabledShowContext
        } catch (_: Exception) {
            0
        }

        activeQueryJob?.cancel()
        activeSaveJob = null
        activeSavedConversationId = null
        stopAudioAndVoice()

        _uiState.value = AssistOverlayState(
            screenContext = ExtractedScreenContext(),
            includeScreenshot = settings.assistIncludeScreenshot,
            includeScreenText = settings.assistIncludeScreenText,
            autoSpeakAnswer = settings.assistAutoSpeak,
            targetLanguage = settings.outputLanguage,
            userDisabledFlags = disabledContext,
            isSignedIn = currentUser != null,
            userDisplayName = currentUser?.displayName ?: currentUser?.email
        )
    }

    override fun onHandleAssist(state: AssistState) {
        super.onHandleAssist(state)
        handleAssistInternal(
            data = state.assistData,
            structure = state.assistStructure,
            content = state.assistContent
        )
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onHandleAssist(
        data: Bundle?,
        structure: AssistStructure?,
        content: AssistContent?
    ) {
        super.onHandleAssist(data, structure, content)
        handleAssistInternal(data, structure, content)
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        super.onHandleScreenshot(screenshot)
        val scaled = AssistScreenExtractor.prepareScreenshot(screenshot)
        _uiState.update { current ->
            val existing = current.screenContext
            current.copy(
                screenContext = existing.copy(
                    screenshot = scaled,
                    screenshotReceived = true
                )
            )
        }
    }

    override fun onAssistStructureFailure(failure: Throwable?) {
        super.onAssistStructureFailure(failure)
        Log.w(TAG, "AssistStructure capture reported failure", failure)
        _uiState.update { current ->
            current.copy(
                screenContext = current.screenContext.copy(assistReceived = true)
            )
        }
    }

    override fun onBackPressed() {
        val current = _uiState.value
        when {
            current.showScreenshotZoom -> _uiState.update { it.copy(showScreenshotZoom = false) }
            current.showTextInspector -> _uiState.update { it.copy(showTextInspector = false) }
            else -> super.onBackPressed()
        }
    }

    override fun onHide() {
        activeQueryJob?.cancel()
        stopAudioAndVoice()
        treeOwner.onPauseStop()
        super.onHide()
    }

    override fun onDestroy() {
        activeQueryJob?.cancel()
        stopAudioAndVoice()
        audioPlayer.release()
        sessionScope.cancel()
        treeOwner.onDestroy()
        super.onDestroy()
    }

    private fun attachTreeOwnersToWindowDecor() {
        try {
            val w = window?.window ?: return
            @Suppress("DEPRECATION")
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            val decor = w.decorView
            decor.setViewTreeLifecycleOwner(treeOwner)
            decor.setViewTreeSavedStateRegistryOwner(treeOwner)
        } catch (e: Exception) {
            Log.w(TAG, "Could not attach tree owners to decorView", e)
        }
    }

    private fun handleAssistInternal(
        data: Bundle?,
        structure: AssistStructure?,
        content: AssistContent?
    ) {
        sessionScope.launch(Dispatchers.Default) {
            val existingScreenshot = _uiState.value.screenContext.screenshot
            val extracted = AssistScreenExtractor.extract(
                context = context,
                assistData = data,
                structure = structure,
                content = content,
                existingScreenshot = existingScreenshot
            )
            _uiState.update { current ->
                val latestShot = current.screenContext.screenshot ?: extracted.screenshot
                val hadShot = current.screenContext.screenshotReceived || extracted.screenshotReceived
                current.copy(
                    screenContext = extracted.copy(
                        screenshot = latestShot,
                        screenshotReceived = hadShot
                    )
                )
            }
        }
    }

    private fun askAboutScreen(
        rawQuestion: String,
        recordedAudio: ByteArray? = null
    ) {
        val state = _uiState.value
        val question = rawQuestion.trim()
        if (question.isBlank() && recordedAudio == null &&
            !state.screenContext.hasVisual && !state.screenContext.hasAnyText
        ) {
            _uiState.update {
                it.copy(errorMessage = "Type a question, use voice, or enable Screen Access in Assistant settings.")
            }
            return
        }

        val effectiveQuestion = question.ifBlank {
            if (recordedAudio != null) {
                "Listen to my voice request and answer using the visible screen."
            } else {
                "Summarize and explain what is currently on my screen."
            }
        }

        val settings = settingsFlow.value
        val activeShot = if (state.includeScreenshot) state.screenContext.screenshot else null
        val screenSummary = state.screenContext.buildPromptContextSummary(
            includeScreenText = state.includeScreenText
        )

        activeQueryJob?.cancel()
        stopSpeaking()

        activeQueryJob = sessionScope.launch {
            _uiState.update {
                it.copy(
                    promptDraft = "",
                    activeQuestion = effectiveQuestion,
                    answerText = "",
                    modelUsed = null,
                    isGenerating = true,
                    savedToHistory = false,
                    errorMessage = null,
                    statusNotice = null
                )
            }

            try {
                var finalAnswer = ""
                var usedModel: String? = null
                executeWithAppCheckRecovery {
                    finalAnswer = ""
                    usedModel = null
                    aiService.streamScreenAssist(
                        userPrompt = effectiveQuestion,
                        screenContextSummary = screenSummary,
                        screenshot = activeShot,
                        recordedVoiceAudio = recordedAudio,
                        persona = settings.persona,
                        creativity = settings.creativity,
                        responseLength = settings.responseLength,
                        outputLanguage = state.targetLanguage,
                        customInstructions = settings.customInstructions
                    ).collect { chunk ->
                        finalAnswer = chunk.accumulatedText
                        usedModel = chunk.modelUsed
                        _uiState.update {
                            it.copy(
                                answerText = chunk.accumulatedText,
                                modelUsed = chunk.modelUsed
                            )
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        answerText = finalAnswer,
                        modelUsed = usedModel
                    )
                }

                if (finalAnswer.isNotBlank()) {
                    val contextSnapshot = _uiState.value.screenContext
                    activeSaveJob = sessionScope.launch {
                        persistAssistTurn(
                            question = effectiveQuestion,
                            answer = finalAnswer,
                            modelUsed = usedModel,
                            screenshot = activeShot,
                            screenContext = contextSnapshot
                        )
                    }
                    if (_uiState.value.autoSpeakAnswer) {
                        speakText(finalAnswer)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = "Mini Gemini timed out while reading the screen. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Screen assist query failed", e)
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = GeminiAiService.formatFriendlyAiError(
                            e,
                            "Failed to analyze screen."
                        )
                    )
                }
            }
        }
    }

    private fun startVoiceInOverlay() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            openMainApp(requestMic = true, openCloud = false)
            return
        }

        stopSpeaking()
        val result = voiceRecorder.start(context.applicationContext)
        result.onSuccess {
            _uiState.update {
                it.copy(
                    isRecordingVoice = true,
                    isTranscribingVoice = false,
                    voiceSeconds = 0,
                    voiceAmplitude = 0.15f,
                    errorMessage = null
                )
            }
            voiceTimerJob?.cancel()
            voiceTimerJob = sessionScope.launch {
                val startMs = System.currentTimeMillis()
                while (isActive) {
                    delay(120L)
                    val sec = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
                    val amp = voiceRecorder.readNormalizedAmplitude()
                    _uiState.update {
                        it.copy(voiceSeconds = sec, voiceAmplitude = amp)
                    }
                }
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(errorMessage = err.localizedMessage ?: "Microphone unavailable in overlay.")
            }
        }
    }

    private fun cancelVoiceInOverlay() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        voiceRecorder.stopAndDiscard()
        _uiState.update {
            it.copy(
                isRecordingVoice = false,
                isTranscribingVoice = false,
                voiceSeconds = 0,
                voiceAmplitude = 0.12f
            )
        }
    }

    private fun stopAndTranscribeVoiceInOverlay() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        val audioBytes = voiceRecorder.stopAndReadBytes()
        _uiState.update {
            it.copy(isRecordingVoice = false, voiceSeconds = 0, voiceAmplitude = 0.12f)
        }
        if (audioBytes == null || audioBytes.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No voice audio captured. Hold or tap again.") }
            return
        }
        sessionScope.launch {
            _uiState.update { it.copy(isTranscribingVoice = true, errorMessage = null) }
            try {
                val text = executeWithAppCheckRecovery {
                    aiService.transcribeVoiceAudio(audioBytes)
                }
                _uiState.update { cur ->
                    val merged = if (cur.promptDraft.isBlank()) text else "${cur.promptDraft} $text"
                    cur.copy(isTranscribingVoice = false, promptDraft = merged)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isTranscribingVoice = false,
                        errorMessage = e.localizedMessage ?: "Voice transcription failed."
                    )
                }
            }
        }
    }

    private fun stopAndSendVoiceInOverlay() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        val audioBytes = voiceRecorder.stopAndReadBytes()
        _uiState.update {
            it.copy(isRecordingVoice = false, voiceSeconds = 0, voiceAmplitude = 0.12f)
        }
        if (audioBytes == null || audioBytes.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No voice audio captured. Try speaking again.") }
            return
        }
        askAboutScreen(
            rawQuestion = _uiState.value.promptDraft,
            recordedAudio = audioBytes
        )
    }

    private fun toggleSpeakAnswer() {
        if (_uiState.value.isSpeaking) {
            stopSpeaking()
        } else {
            val answer = _uiState.value.answerText
            if (answer.isNotBlank()) {
                speakText(answer)
            }
        }
    }

    private fun speakText(rawText: String) {
        val clean = aiService.prepareSpeakableText(rawText)
        if (clean.isEmpty()) return

        speechJob?.cancel()
        audioPlayer.stop()

        val settings = settingsFlow.value
        val voice = settings.aiVoice
        val speed = settings.speechSpeed
        val cacheKey = audioPlayer.cacheKey(clean, voice)

        speechJob = sessionScope.launch {
            _uiState.update { it.copy(isSpeaking = true, isSynthesizingSpeech = true) }
            try {
                executeWithAppCheckRecovery {
                    audioPlayer.playStreamedSpeech(
                        cacheKey = cacheKey,
                        speed = speed,
                        audioChunks = aiService.streamSpeechAudio(clean, voice),
                        onFirstAudioChunk = {
                            _uiState.update { it.copy(isSynthesizingSpeech = false) }
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Assist Studio AI speech error", e)
                _uiState.update {
                    it.copy(statusNotice = e.localizedMessage ?: "AI voice playback failed.")
                }
            } finally {
                _uiState.update { it.copy(isSpeaking = false, isSynthesizingSpeech = false) }
            }
        }
    }

    private fun stopSpeaking() {
        speechJob?.cancel()
        speechJob = null
        audioPlayer.stop()
        _uiState.update { it.copy(isSpeaking = false, isSynthesizingSpeech = false) }
    }

    private fun stopAudioAndVoice() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        voiceRecorder.stopAndDiscard()
        stopSpeaking()
    }

    private fun saveScreenSnapshotToCloud() {
        val uid = Firebase.auth.currentUser?.uid
        if (uid == null) {
            _uiState.update { it.copy(statusNotice = "Sign in with Google inside Mini Gemini to save to Cloud Files.") }
            return
        }
        val screen = _uiState.value.screenContext
        val shot = screen.screenshot
        val text = screen.joinedScreenText
        if (shot == null && text.isBlank()) {
            _uiState.update { it.copy(statusNotice = "No screen image or text captured yet.") }
            return
        }

        sessionScope.launch {
            _uiState.update { it.copy(isSavingCloud = true, statusNotice = null) }
            try {
                val appSlug = (screen.appLabel ?: "screen")
                    .replace(Regex("[^A-Za-z0-9_-]+"), "_")
                    .take(24)
                    .ifBlank { "screen" }
                val ts = System.currentTimeMillis()
                var savedCount = 0
                if (shot != null) {
                    val res = cloudFileRepository.uploadBitmap(uid, shot, "${appSlug}_$ts.jpg")
                    if (res.isSuccess) savedCount++
                }
                if (text.isNotBlank()) {
                    val header = buildString {
                        appendLine("# Screen Capture — ${screen.appLabel ?: screen.appPackage ?: "Device Screen"}")
                        screen.webUrl?.let { appendLine("URL: $it") }
                        appendLine()
                        append(text)
                    }
                    val res = cloudFileRepository.saveTextNote(uid, "${appSlug}_text_$ts.md", header)
                    if (res.isSuccess) savedCount++
                }
                _uiState.update {
                    it.copy(
                        isSavingCloud = false,
                        statusNotice = if (savedCount > 0) "Saved screen capture to My Cloud Files." else "Could not save to Cloud Files."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSavingCloud = false,
                        statusNotice = e.localizedMessage ?: "Cloud upload failed."
                    )
                }
            }
        }
    }

    private fun saveAnswerNoteToCloud() {
        val uid = Firebase.auth.currentUser?.uid
        if (uid == null) {
            _uiState.update { it.copy(statusNotice = "Sign in with Google inside Mini Gemini to save to Cloud Files.") }
            return
        }
        val state = _uiState.value
        if (state.answerText.isBlank()) return
        sessionScope.launch {
            _uiState.update { it.copy(isSavingCloud = true) }
            val content = buildString {
                appendLine("# Screen Assist Note")
                state.screenContext.appLabel?.let { appendLine("App: $it") }
                state.screenContext.webUrl?.let { appendLine("URL: $it") }
                appendLine()
                appendLine("**Question:** ${state.activeQuestion}")
                appendLine()
                append(state.answerText)
            }
            val res = cloudFileRepository.saveTextNote(
                userId = uid,
                title = "assist_note_${System.currentTimeMillis()}.md",
                text = content
            )
            _uiState.update {
                it.copy(
                    isSavingCloud = false,
                    statusNotice = if (res.isSuccess) "Reply saved to My Cloud Files." else "Could not save reply to Cloud."
                )
            }
        }
    }

    private suspend fun persistAssistTurn(
        question: String,
        answer: String,
        modelUsed: String?,
        screenshot: Bitmap?,
        screenContext: ExtractedScreenContext
    ): String? {
        val uid = try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        } ?: return null
        if (answer.isBlank()) return null

        _uiState.update { it.copy(isSavingHistory = true) }
        return try {
            val label = screenContext.appLabel?.takeIf { it.isNotBlank() } ?: "Screen"
            val existingConvId = activeSavedConversationId
            val convId = existingConvId ?: run {
                val questionSnippet = question.replace('\n', ' ').trim().take(36)
                val title = if (questionSnippet.isNotBlank()) {
                    "Assist ($label): $questionSnippet".take(80)
                } else {
                    "Assist: $label".take(80)
                }
                chatRepository.createConversation(uid, title, AiMode.CHAT).getOrNull()
            } ?: return null
            activeSavedConversationId = convId

            val userPayload = buildString {
                append("[Screen Assist • $label] ")
                append(question.ifBlank { "Analyze my screen" })
                val excerpt = screenContext.joinedScreenText.take(1200)
                if (excerpt.isNotBlank()) {
                    append("\n\nScreen excerpt:\n")
                    append(excerpt)
                }
            }
            val userMsgId = chatRepository.addMessage(
                userId = uid,
                conversationId = convId,
                role = "user",
                text = userPayload,
                hasImage = screenshot != null
            ).getOrNull()
            if (userMsgId != null && screenshot != null) {
                withContext(Dispatchers.IO) {
                    MediaStorageHelper.saveChatBitmapLocally(
                        context.applicationContext,
                        userMsgId,
                        screenshot
                    )
                }
            }
            chatRepository.addMessage(
                userId = uid,
                conversationId = convId,
                role = "model",
                text = answer,
                modelUsed = modelUsed
            )
            _uiState.update { it.copy(savedToHistory = true, isSavingHistory = false) }
            convId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to auto-save assist turn to chat history", e)
            _uiState.update { it.copy(isSavingHistory = false) }
            null
        }
    }

    private fun continueConversationInMainApp() {
        val state = _uiState.value
        val uid = try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        }
        if (uid == null || state.answerText.isBlank()) {
            openMainApp(requestMic = false, openCloud = false)
            return
        }
        sessionScope.launch {
            _uiState.update { it.copy(isOpeningInApp = true) }
            try {
                // Wait for any in-flight auto-save to finish so we reuse the same conversation ID.
                activeSaveJob?.join()
                val convId = activeSavedConversationId ?: persistAssistTurn(
                    question = state.activeQuestion,
                    answer = state.answerText,
                    modelUsed = state.modelUsed,
                    screenshot = if (state.includeScreenshot) state.screenContext.screenshot else null,
                    screenContext = state.screenContext
                )
                _uiState.update { it.copy(isOpeningInApp = false) }
                launchMainActivityIntent {
                    if (convId != null) {
                        putExtra(AssistLaunchContracts.EXTRA_OPEN_CONVERSATION_ID, convId)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isOpeningInApp = false) }
                openMainApp(requestMic = false, openCloud = false)
            }
        }
    }

    private fun openMainApp(requestMic: Boolean, openCloud: Boolean) {
        launchMainActivityIntent {
            if (requestMic) putExtra(AssistLaunchContracts.EXTRA_REQUEST_MIC_PERMISSION, true)
            if (openCloud) putExtra(AssistLaunchContracts.EXTRA_OPEN_CLOUD_FILES, true)
        }
    }

    private fun launchMainActivityIntent(extras: Intent.() -> Unit = {}) {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            extras()
        }
        try {
            startAssistantActivity(intent)
        } catch (_: Exception) {
            context.startActivity(intent)
        }
        hide()
    }

    private fun openSystemAssistSettings() {
        val intent = AssistRoleHelper.createAssistantSettingsIntent()
        try {
            startAssistantActivity(intent)
        } catch (_: Exception) {
            context.startActivity(intent)
        }
        hide()
    }

    private suspend fun <T> executeWithAppCheckRecovery(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            val isAppCheckError = msg.contains("app check", ignoreCase = true) ||
                msg.contains("appcheck", ignoreCase = true) ||
                msg.contains("throttl", ignoreCase = true)
            if (!isAppCheckError) throw e
            val verification = refreshAndVerifyAppCheck(context.applicationContext, forceRefresh = false)
            if (verification.isValid) {
                block()
            } else {
                throw IllegalStateException(
                    "App Check needs verification (${AppCheckDiagnostics.activeProvider}). Open Mini Gemini → Settings → App Check & Debug UUID.",
                    e
                )
            }
        }
    }
}

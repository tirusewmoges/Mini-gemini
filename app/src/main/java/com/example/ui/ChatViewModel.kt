package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.AppCheckDiagnostics
import com.example.auth.refreshAndVerifyAppCheck
import com.example.data.AccentStyle
import com.example.data.AiMode
import com.example.data.AiPersona
import com.example.data.AiVoice
import com.example.data.AppSettings
import com.example.data.AppSettingsRepository
import com.example.data.AttachedFileData
import com.example.data.AttachmentKind
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.CloudFile
import com.example.data.CloudFileRepository
import com.example.data.Conversation
import com.example.data.CreativityLevel
import com.example.data.GeminiAiService
import com.example.data.GeminiAudioPlayer
import com.example.data.ImageStyle
import com.example.data.InAppVoiceRecorder
import com.example.data.MediaStorageHelper
import com.example.data.MemoryDepth
import com.example.data.OutputLanguage
import com.example.data.ResponseLength
import com.example.data.SpeechSpeed
import com.example.data.ThemePreference
import com.example.data.UiScale
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ChatViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ChatComposerState(
    val selectedMode: AiMode = AiMode.CHAT,
    val attachedImage: Bitmap? = null,
    val attachedFile: AttachedFileData? = null,
    val isGenerating: Boolean = false,
    val isGeneratingImage: Boolean = false,
    val streamingText: String = "",
    val streamingModel: String? = null,
    val aiError: String? = null,
    val followUpSuggestions: List<String> = emptyList(),
    val searchQuery: String = "",
    val sessionImagesByMessageId: Map<String, Bitmap> = emptyMap(),
    val isRecordingVoice: Boolean = false,
    val isTranscribingVoice: Boolean = false,
    val isEnhancingPrompt: Boolean = false,
    val isUploadingCloudFile: Boolean = false,
    val speakingMessageKey: String? = null,
    val isSynthesizingSpeech: Boolean = false,
    val voiceSeconds: Int = 0,
    val voiceAmplitude: Float = 0.12f
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val appContext: Context,
    private val repository: ChatRepository,
    private val cloudFileRepository: CloudFileRepository,
    private val aiService: GeminiAiService,
    private val settingsRepository: AppSettingsRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _composerState = MutableStateFlow(ChatComposerState())
    val composerState: StateFlow<ChatComposerState> = _composerState.asStateFlow()

    private val _transcribedVoiceEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val transcribedVoiceEvents: SharedFlow<String> = _transcribedVoiceEvents.asSharedFlow()

    private val _enhancedPromptEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val enhancedPromptEvents: SharedFlow<String> = _enhancedPromptEvents.asSharedFlow()

    private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 3)
    val statusMessages: SharedFlow<String> = _statusMessages.asSharedFlow()

    val settingsState: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AppSettings()
        )

    private val voiceRecorder = InAppVoiceRecorder()
    private val audioPlayer = GeminiAudioPlayer()
    private var voiceTimerJob: Job? = null
    private var activeGenerationJob: Job? = null
    private var speechJob: Job? = null
    private var hasUserSelectedModeInSession = false

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load conversations."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val cloudFilesState: StateFlow<UiState<List<CloudFile>>> =
        cloudFileRepository.observeCloudFiles(currentUserId)
            .map<List<CloudFile>, UiState<List<CloudFile>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud files", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load cloud files."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId == null) {
                    flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
                } else {
                    repository.observeMessages(currentUserId, convId)
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { list ->
                            preloadCachedBitmaps(list)
                            UiState.Success(list)
                        }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            Log.w(TAG, "Error observing messages", rootError)
                            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Success(emptyList())
            )

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                if (!hasUserSelectedModeInSession && _activeConversationId.value == null) {
                    _composerState.update { it.copy(selectedMode = settings.defaultMode) }
                }
            }
        }
    }

    override fun onCleared() {
        voiceTimerJob?.cancel()
        voiceRecorder.stopAndDiscard()
        speechJob?.cancel()
        audioPlayer.release()
        super.onCleared()
    }

    private fun preloadCachedBitmaps(messages: List<ChatMessage>) {
        val currentMap = _composerState.value.sessionImagesByMessageId
        val missingIds = messages
            .filter { it.hasImage && it.id.isNotBlank() && it.id !in currentMap }
            .map { it.id }
        if (missingIds.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val loaded = buildMap {
                for (id in missingIds) {
                    MediaStorageHelper.loadChatBitmapLocally(appContext, id)?.let { put(id, it) }
                }
            }
            if (loaded.isNotEmpty()) {
                _composerState.update { state ->
                    state.copy(sessionImagesByMessageId = state.sessionImagesByMessageId + loaded)
                }
            }
        }
    }

    fun selectConversation(conversation: Conversation) {
        activeGenerationJob?.cancel()
        cancelVoiceRecording()
        stopSpeakingAi()
        _activeConversationId.value = conversation.id
        hasUserSelectedModeInSession = true
        _composerState.update {
            it.copy(
                selectedMode = AiMode.fromRaw(conversation.mode),
                isGenerating = false,
                isGeneratingImage = false,
                streamingText = "",
                streamingModel = null,
                aiError = null,
                followUpSuggestions = emptyList()
            )
        }
    }

    fun openConversationById(conversationId: String) {
        if (conversationId.isBlank()) return
        activeGenerationJob?.cancel()
        cancelVoiceRecording()
        stopSpeakingAi()
        _activeConversationId.value = conversationId
        hasUserSelectedModeInSession = true
        _composerState.update {
            it.copy(
                isGenerating = false,
                isGeneratingImage = false,
                streamingText = "",
                streamingModel = null,
                aiError = null,
                followUpSuggestions = emptyList()
            )
        }
    }

    fun startNewChat() {
        activeGenerationJob?.cancel()
        cancelVoiceRecording()
        stopSpeakingAi()
        _activeConversationId.value = null
        hasUserSelectedModeInSession = false
        _composerState.update {
            it.copy(
                selectedMode = settingsState.value.defaultMode,
                attachedImage = null,
                attachedFile = null,
                isGenerating = false,
                isGeneratingImage = false,
                streamingText = "",
                streamingModel = null,
                aiError = null,
                followUpSuggestions = emptyList()
            )
        }
    }

    fun setMode(mode: AiMode) {
        hasUserSelectedModeInSession = true
        _composerState.update { it.copy(selectedMode = mode) }
        val convId = _activeConversationId.value
        if (convId != null) {
            viewModelScope.launch {
                repository.updateConversationMeta(
                    userId = currentUserId,
                    conversationId = convId,
                    mode = mode
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _composerState.update { it.copy(searchQuery = query) }
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                MediaStorageHelper.decodeScaledBitmap(appContext, uri)
            }
            if (decoded != null) {
                _composerState.update { it.copy(attachedImage = decoded, aiError = null) }
            } else {
                _composerState.update { it.copy(aiError = "Could not load selected image.") }
            }
        }
    }

    fun attachFileFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                MediaStorageHelper.readAttachedFile(appContext, uri)
            }
            result.onSuccess { fileData ->
                if (fileData.kind == AttachmentKind.IMAGE && fileData.bitmap != null) {
                    _composerState.update {
                        it.copy(attachedImage = fileData.bitmap, attachedFile = null, aiError = null)
                    }
                } else {
                    _composerState.update { it.copy(attachedFile = fileData, aiError = null) }
                }
            }.onFailure { err ->
                _composerState.update {
                    it.copy(aiError = err.localizedMessage ?: "Could not load selected file.")
                }
            }
        }
    }

    fun uploadImageUriToCloud(uri: Uri) {
        viewModelScope.launch {
            _composerState.update { it.copy(isUploadingCloudFile = true) }
            try {
                val bmp = withContext(Dispatchers.IO) {
                    MediaStorageHelper.decodeScaledBitmap(appContext, uri)
                }
                if (bmp == null) {
                    _statusMessages.tryEmit("Could not decode image for cloud upload.")
                    return@launch
                }
                val result = cloudFileRepository.uploadBitmap(
                    userId = currentUserId,
                    bitmap = bmp,
                    fileName = "photo_${System.currentTimeMillis()}.jpg"
                )
                result.onSuccess {
                    _statusMessages.tryEmit("Photo uploaded to My Cloud Files.")
                }.onFailure { err ->
                    _statusMessages.tryEmit(err.localizedMessage ?: "Cloud photo upload failed.")
                }
            } finally {
                _composerState.update { it.copy(isUploadingCloudFile = false) }
            }
        }
    }

    fun uploadFileUriToCloud(uri: Uri) {
        viewModelScope.launch {
            _composerState.update { it.copy(isUploadingCloudFile = true) }
            try {
                val readResult = withContext(Dispatchers.IO) {
                    MediaStorageHelper.readAttachedFile(appContext, uri)
                }
                val attached = readResult.getOrElse { err ->
                    _statusMessages.tryEmit(err.localizedMessage ?: "Could not read selected file.")
                    return@launch
                }
                val uploadResult = cloudFileRepository.uploadAttachedFile(currentUserId, attached)
                uploadResult.onSuccess {
                    _statusMessages.tryEmit("Saved \"${attached.name}\" to My Cloud Files.")
                }.onFailure { err ->
                    _statusMessages.tryEmit(err.localizedMessage ?: "Cloud upload failed.")
                }
            } finally {
                _composerState.update { it.copy(isUploadingCloudFile = false) }
            }
        }
    }

    fun saveBitmapToCloud(bitmap: Bitmap, suggestedName: String) {
        viewModelScope.launch {
            _composerState.update { it.copy(isUploadingCloudFile = true) }
            try {
                val result = cloudFileRepository.uploadBitmap(currentUserId, bitmap, suggestedName)
                result.onSuccess {
                    _statusMessages.tryEmit("Picture synced to My Cloud Files.")
                }.onFailure { err ->
                    _statusMessages.tryEmit(err.localizedMessage ?: "Could not save picture to Cloud.")
                }
            } finally {
                _composerState.update { it.copy(isUploadingCloudFile = false) }
            }
        }
    }

    fun saveMessageNoteToCloud(title: String, text: String) {
        viewModelScope.launch {
            _composerState.update { it.copy(isUploadingCloudFile = true) }
            try {
                val safeTitle = title.trim().ifBlank { "gemini_reply_${System.currentTimeMillis()}.md" }
                val result = cloudFileRepository.saveTextNote(currentUserId, safeTitle, text)
                result.onSuccess {
                    _statusMessages.tryEmit("Saved note to My Cloud Files.")
                }.onFailure { err ->
                    _statusMessages.tryEmit(err.localizedMessage ?: "Could not save note to Cloud.")
                }
            } finally {
                _composerState.update { it.copy(isUploadingCloudFile = false) }
            }
        }
    }

    fun attachCloudFileToComposer(cloudFile: CloudFile, autoAnalyze: Boolean = false) {
        viewModelScope.launch {
            val attached = cloudFileRepository.toAttachedFileData(cloudFile)
            if (attached == null) {
                _statusMessages.tryEmit("Unable to load \"${cloudFile.name}\" from Cloud Files.")
                return@launch
            }
            if (attached.kind == AttachmentKind.IMAGE && attached.bitmap != null) {
                _composerState.update {
                    it.copy(attachedImage = attached.bitmap, attachedFile = null, aiError = null)
                }
            } else {
                _composerState.update {
                    it.copy(attachedFile = attached, aiError = null)
                }
            }
            if (autoAnalyze) {
                sendMessageInternal(
                    rawPrompt = "Analyze my cloud file \"${cloudFile.name}\" and highlight the key details.",
                    voiceAudio = null
                )
            } else {
                _statusMessages.tryEmit("Attached \"${cloudFile.name}\" from Cloud Files.")
            }
        }
    }

    fun togglePinCloudFile(cloudFile: CloudFile) {
        viewModelScope.launch {
            cloudFileRepository.updateCloudFile(
                userId = currentUserId,
                fileId = cloudFile.id,
                pinned = !cloudFile.pinned
            )
        }
    }

    fun renameCloudFile(fileId: String, newName: String) {
        viewModelScope.launch {
            cloudFileRepository.updateCloudFile(
                userId = currentUserId,
                fileId = fileId,
                name = newName
            )
        }
    }

    fun deleteCloudFile(fileId: String) {
        viewModelScope.launch {
            cloudFileRepository.deleteCloudFile(currentUserId, fileId)
        }
    }

    fun clearAttachedImage() {
        _composerState.update { it.copy(attachedImage = null) }
    }

    fun clearAttachedFile() {
        _composerState.update { it.copy(attachedFile = null) }
    }

    fun dismissAiError() {
        _composerState.update { it.copy(aiError = null) }
    }

    fun speakMessageWithAi(messageKey: String, rawText: String) {
        val currentKey = _composerState.value.speakingMessageKey
        if (currentKey == messageKey) {
            stopSpeakingAi()
            return
        }
        val cleanSpeakable = aiService.prepareSpeakableText(rawText)
        if (cleanSpeakable.isEmpty()) {
            _statusMessages.tryEmit("Nothing speakable in this message.")
            return
        }

        speechJob?.cancel()
        audioPlayer.stop()

        val settings = settingsState.value
        val voice = settings.aiVoice
        val speed = settings.speechSpeed
        val cacheKey = audioPlayer.cacheKey(cleanSpeakable, voice)

        speechJob = viewModelScope.launch {
            _composerState.update {
                it.copy(
                    speakingMessageKey = messageKey,
                    isSynthesizingSpeech = true
                )
            }
            try {
                executeWithAppCheckRecovery {
                    audioPlayer.playStreamedSpeech(
                        cacheKey = cacheKey,
                        speed = speed,
                        audioChunks = aiService.streamSpeechAudio(cleanSpeakable, voice),
                        onFirstAudioChunk = {
                            _composerState.update { state ->
                                if (state.speakingMessageKey == messageKey) {
                                    state.copy(isSynthesizingSpeech = false)
                                } else state
                            }
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Studio AI speech failed", e)
                _statusMessages.tryEmit(formatAiError(e, "AI voice playback failed."))
            } finally {
                _composerState.update { state ->
                    if (state.speakingMessageKey == messageKey) {
                        state.copy(speakingMessageKey = null, isSynthesizingSpeech = false)
                    } else state
                }
            }
        }
    }

    fun previewAiVoice(voice: AiVoice) {
        val sample = "Selam! I am Mini Gemini speaking with the ${voice.label} studio voice. " +
            "ሰላም! አማርኛ፣ Afaan Oromoo፣ ትግርኛ እና ሌሎች ቋንቋዎችን በተፈጥሮ ድምፅ መናገር እችላለሁ።"
        viewModelScope.launch {
            settingsRepository.setAiVoice(voice)
        }
        speakMessageWithAi("voice_preview", sample)
    }

    fun stopSpeakingAi() {
        speechJob?.cancel()
        speechJob = null
        audioPlayer.stop()
        _composerState.update {
            it.copy(speakingMessageKey = null, isSynthesizingSpeech = false)
        }
    }

    fun startVoiceRecording() {
        if (_composerState.value.isGenerating || _composerState.value.isRecordingVoice) return
        stopSpeakingAi()
        val result = voiceRecorder.start(appContext)
        result.onFailure { err ->
            _composerState.update {
                it.copy(aiError = err.localizedMessage ?: "Unable to start microphone.")
            }
            return
        }

        _composerState.update {
            it.copy(
                isRecordingVoice = true,
                voiceSeconds = 0,
                voiceAmplitude = 0.15f,
                aiError = null
            )
        }
        voiceTimerJob?.cancel()
        voiceTimerJob = viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                delay(150L)
                ticks++
                val amp = voiceRecorder.readNormalizedAmplitude()
                _composerState.update {
                    it.copy(
                        voiceAmplitude = amp,
                        voiceSeconds = (ticks * 150) / 1000
                    )
                }
            }
        }
    }

    fun cancelVoiceRecording() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        voiceRecorder.stopAndDiscard()
        _composerState.update {
            it.copy(
                isRecordingVoice = false,
                voiceSeconds = 0,
                voiceAmplitude = 0.12f
            )
        }
    }

    fun stopAndTranscribeVoice() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        val audioBytes = voiceRecorder.stopAndReadBytes()
        _composerState.update {
            it.copy(
                isRecordingVoice = false,
                voiceSeconds = 0,
                voiceAmplitude = 0.12f
            )
        }
        if (audioBytes == null || audioBytes.size < 512) {
            _composerState.update { it.copy(aiError = "Voice recording was too short.") }
            return
        }

        viewModelScope.launch {
            _composerState.update { it.copy(isTranscribingVoice = true, aiError = null) }
            try {
                val transcript = executeWithAppCheckRecovery {
                    aiService.transcribeVoiceAudio(audioBytes)
                }
                if (transcript.isNotBlank()) {
                    _transcribedVoiceEvents.tryEmit(transcript)
                } else {
                    _composerState.update { it.copy(aiError = "No speech detected in recording.") }
                }
            } catch (e: TimeoutCancellationException) {
                _composerState.update { it.copy(aiError = "Voice transcription timed out.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "In-app voice transcription failed", e)
                _composerState.update { it.copy(aiError = formatAiError(e, "Voice transcription failed.")) }
            } finally {
                _composerState.update { it.copy(isTranscribingVoice = false) }
            }
        }
    }

    fun stopAndSendVoiceMessage(existingDraft: String) {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        val audioBytes = voiceRecorder.stopAndReadBytes()
        _composerState.update {
            it.copy(
                isRecordingVoice = false,
                voiceSeconds = 0,
                voiceAmplitude = 0.12f
            )
        }
        if (audioBytes == null || audioBytes.size < 512) {
            _composerState.update { it.copy(aiError = "Voice recording was too short.") }
            return
        }
        val prompt = existingDraft.trim().ifEmpty {
            "Listen to my voice message and respond helpfully."
        }
        sendMessageInternal(rawPrompt = prompt, voiceAudio = audioBytes)
    }

    fun stopGenerating() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _composerState.update {
            it.copy(
                isGenerating = false,
                isGeneratingImage = false,
                streamingText = "",
                streamingModel = null
            )
        }
    }

    fun sendMessage(rawPrompt: String) {
        sendMessageInternal(rawPrompt = rawPrompt, voiceAudio = null)
    }

    fun enhanceDraftPrompt(rawDraft: String) {
        val draft = rawDraft.trim()
        if (draft.isEmpty() || _composerState.value.isEnhancingPrompt || _composerState.value.isGenerating) {
            return
        }
        val mode = _composerState.value.selectedMode
        viewModelScope.launch {
            _composerState.update { it.copy(isEnhancingPrompt = true, aiError = null) }
            try {
                val upgraded = executeWithAppCheckRecovery {
                    aiService.enhancePrompt(draft, mode)
                }
                if (upgraded.isNotBlank()) {
                    _enhancedPromptEvents.tryEmit(upgraded)
                }
            } catch (e: TimeoutCancellationException) {
                _composerState.update { it.copy(aiError = "Prompt enhancer timed out.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Prompt enhance failed", e)
                _composerState.update { it.copy(aiError = formatAiError(e, "Could not enhance prompt.")) }
            } finally {
                _composerState.update { it.copy(isEnhancingPrompt = false) }
            }
        }
    }

    fun transformReply(replyText: String, styleInstruction: String) {
        val clean = replyText.trim().take(4000)
        if (clean.isEmpty() || _composerState.value.isGenerating) return
        sendMessageInternal(
            rawPrompt = "$styleInstruction\n\nPrevious answer:\n$clean",
            voiceAudio = null
        )
    }

    private fun sendMessageInternal(rawPrompt: String, voiceAudio: ByteArray?) {
        val prompt = rawPrompt.trim()
        val state = _composerState.value
        if (prompt.isEmpty() && state.attachedImage == null && state.attachedFile == null && voiceAudio == null) {
            return
        }
        if (state.isGenerating) return

        val fileAttachment = state.attachedFile
        val imageToSend = state.attachedImage
        val effectivePrompt = prompt.ifEmpty {
            when {
                fileAttachment != null -> "Analyze the uploaded file \"${fileAttachment.name}\" and summarize its key points."
                imageToSend != null -> "Analyze this image and describe what you see."
                else -> "Respond to my voice message."
            }
        }

        val displayUserText = buildString {
            if (fileAttachment != null) {
                append("📎 ${fileAttachment.name} (${fileAttachment.readableSize})\n")
            }
            if (voiceAudio != null && prompt == "Listen to my voice message and respond helpfully.") {
                append("🎙 Voice message")
            } else {
                append(effectivePrompt)
            }
        }

        val mode = state.selectedMode
        val shouldGeneratePicture = aiService.shouldAutoRouteToImageGen(
            selectedMode = mode,
            prompt = effectivePrompt,
            hasAttachedFile = fileAttachment != null,
            hasVoiceAudio = voiceAudio != null
        )
        val settings = settingsState.value
        val existingMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _composerState.update {
                it.copy(
                    isGenerating = true,
                    isGeneratingImage = shouldGeneratePicture,
                    streamingText = "",
                    streamingModel = null,
                    aiError = null,
                    attachedImage = null,
                    attachedFile = null,
                    followUpSuggestions = emptyList()
                )
            }

            try {
                val isFirstTurn = _activeConversationId.value == null
                val convId = _activeConversationId.value ?: run {
                    val initialTitle = effectivePrompt.replace('\n', ' ').take(48).ifBlank { "New Chat" }
                    val created = repository.createConversation(
                        userId = currentUserId,
                        title = initialTitle,
                        mode = mode
                    )
                    created.getOrElse { err ->
                        _composerState.update {
                            it.copy(
                                isGenerating = false,
                                isGeneratingImage = false,
                                aiError = err.localizedMessage ?: "Failed to create conversation."
                            )
                        }
                        return@launch
                    }
                }
                _activeConversationId.value = convId

                val userMsgResult = repository.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = "user",
                    text = displayUserText,
                    hasImage = imageToSend != null
                )
                val userMsgId = userMsgResult.getOrNull()
                if (userMsgId != null && imageToSend != null) {
                    withContext(Dispatchers.IO) {
                        MediaStorageHelper.saveChatBitmapLocally(appContext, userMsgId, imageToSend)
                    }
                    _composerState.update { current ->
                        current.copy(
                            sessionImagesByMessageId = current.sessionImagesByMessageId + (userMsgId to imageToSend)
                        )
                    }
                }

                if (shouldGeneratePicture) {
                    val imageResult = executeWithAppCheckRecovery {
                        aiService.generateOrEditImage(
                            prompt = effectivePrompt,
                            inputBitmap = imageToSend,
                            imageStyle = settings.imageStyle
                        )
                    }

                    val modelMsgResult = repository.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        text = imageResult.caption,
                        modelUsed = imageResult.modelUsed,
                        hasImage = true
                    )
                    val modelMsgId = modelMsgResult.getOrNull()
                    if (modelMsgId != null) {
                        withContext(Dispatchers.IO) {
                            MediaStorageHelper.saveChatBitmapLocally(appContext, modelMsgId, imageResult.bitmap)
                        }
                        _composerState.update { current ->
                            current.copy(
                                sessionImagesByMessageId = current.sessionImagesByMessageId + (modelMsgId to imageResult.bitmap)
                            )
                        }
                    }

                    _composerState.update {
                        it.copy(
                            isGenerating = false,
                            isGeneratingImage = false,
                            streamingText = "",
                            streamingModel = null
                        )
                    }
                } else {
                    var finalReply = ""
                    var modelUsed: String? = null

                    executeWithAppCheckRecovery {
                        finalReply = ""
                        modelUsed = null
                        aiService.streamReply(
                            mode = mode,
                            history = existingMessages,
                            prompt = effectivePrompt,
                            attachedImage = imageToSend,
                            attachedFile = fileAttachment,
                            recordedVoiceAudio = voiceAudio,
                            persona = settings.persona,
                            creativity = settings.creativity,
                            memoryDepth = settings.memoryDepth,
                            responseLength = settings.responseLength,
                            outputLanguage = settings.outputLanguage,
                            customInstructions = settings.customInstructions
                        ).collect { chunk ->
                            finalReply = chunk.accumulatedText
                            modelUsed = chunk.modelUsed
                            _composerState.update {
                                it.copy(
                                    streamingText = chunk.accumulatedText,
                                    streamingModel = chunk.modelUsed
                                )
                            }
                        }
                    }

                    var savedModelMsgId: String? = null
                    if (finalReply.isNotBlank()) {
                        savedModelMsgId = repository.addMessage(
                            userId = currentUserId,
                            conversationId = convId,
                            role = "model",
                            text = finalReply,
                            modelUsed = modelUsed,
                            hasImage = false
                        ).getOrNull()
                    }

                    _composerState.update {
                        it.copy(
                            isGenerating = false,
                            isGeneratingImage = false,
                            streamingText = "",
                            streamingModel = null
                        )
                    }

                    if (finalReply.isNotBlank() && settings.autoSpeakReplies) {
                        speakMessageWithAi(savedModelMsgId ?: "auto_${finalReply.hashCode()}", finalReply)
                    }

                    if (settings.autoFollowUps) {
                        val suggestions = aiService.generateFollowUpsAndTitle(effectivePrompt, finalReply)
                        if (suggestions != null) {
                            _composerState.update {
                                it.copy(followUpSuggestions = suggestions.followUps)
                            }
                            if (isFirstTurn && suggestions.suggestedTitle.isNotBlank()) {
                                repository.updateConversationMeta(
                                    userId = currentUserId,
                                    conversationId = convId,
                                    title = suggestions.suggestedTitle
                                )
                            }
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini operation timed out", e)
                _composerState.update {
                    it.copy(
                        isGenerating = false,
                        isGeneratingImage = false,
                        streamingText = "",
                        streamingModel = null,
                        aiError = if (shouldGeneratePicture) {
                            "Picture generation timed out after 60 seconds. Please try again."
                        } else {
                            "Gemini timed out while responding. Please try again."
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini generation failed", e)
                val msg = formatAiError(e, "Failed to reach Gemini AI.")
                _composerState.update {
                    it.copy(
                        isGenerating = false,
                        isGeneratingImage = false,
                        streamingText = "",
                        streamingModel = null,
                        aiError = msg
                    )
                }
            }
        }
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
                msg.contains("too many", ignoreCase = true) ||
                msg.contains("throttl", ignoreCase = true)
            if (!isAppCheckError) {
                throw e
            }
            Log.w(TAG, "App Check error intercepted; checking provider token", e)
            val verification = refreshAndVerifyAppCheck(appContext, forceRefresh = false)
            if (verification.isValid) {
                Log.d(TAG, "App Check verified via ${verification.provider}; retrying AI call.")
                block()
            } else {
                throw IllegalStateException(
                    "App Check token needs Debug Key UUID registration (${AppCheckDiagnostics.activeProvider}). Tap 'Fix UUID' to copy & register your UUID once.",
                    e
                )
            }
        }
    }

    private fun formatAiError(e: Exception, fallback: String): String {
        val friendly = GeminiAiService.formatFriendlyAiError(e, fallback)
        return if ((friendly.contains("app check", ignoreCase = true) ||
                friendly.contains("appcheck", ignoreCase = true)) &&
            !friendly.contains(AppCheckDiagnostics.activeProvider, ignoreCase = true)
        ) {
            "$friendly (${AppCheckDiagnostics.activeProvider})"
        } else {
            friendly
        }
    }

    fun regenerateLastResponse() {
        val messages = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val lastUserMsg = messages.lastOrNull { it.role == "user" } ?: return
        val lastUserIndex = messages.indexOfLast { it.id == lastUserMsg.id }
        val priorHistory = if (lastUserIndex > 0) messages.subList(0, lastUserIndex) else emptyList()
        val convId = _activeConversationId.value ?: return
        val mode = _composerState.value.selectedMode
        val settings = settingsState.value
        val cachedImage = _composerState.value.sessionImagesByMessageId[lastUserMsg.id]

        if (_composerState.value.isGenerating) return

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _composerState.update {
                it.copy(
                    isGenerating = true,
                    isGeneratingImage = false,
                    streamingText = "",
                    streamingModel = null,
                    aiError = null,
                    followUpSuggestions = emptyList()
                )
            }
            try {
                var finalReply = ""
                var modelUsed: String? = null
                executeWithAppCheckRecovery {
                    finalReply = ""
                    modelUsed = null
                    aiService.streamReply(
                        mode = mode,
                        history = priorHistory,
                        prompt = lastUserMsg.text,
                        attachedImage = cachedImage,
                        persona = settings.persona,
                        creativity = settings.creativity,
                        memoryDepth = settings.memoryDepth,
                        responseLength = settings.responseLength,
                        outputLanguage = settings.outputLanguage,
                        customInstructions = settings.customInstructions
                    ).collect { chunk ->
                        finalReply = chunk.accumulatedText
                        modelUsed = chunk.modelUsed
                        _composerState.update {
                            it.copy(
                                streamingText = chunk.accumulatedText,
                                streamingModel = chunk.modelUsed
                            )
                        }
                    }
                }
                var savedId: String? = null
                if (finalReply.isNotBlank()) {
                    savedId = repository.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        text = finalReply,
                        modelUsed = modelUsed
                    ).getOrNull()
                }
                _composerState.update {
                    it.copy(isGenerating = false, streamingText = "", streamingModel = null)
                }
                if (finalReply.isNotBlank() && settings.autoSpeakReplies) {
                    speakMessageWithAi(savedId ?: "auto_${finalReply.hashCode()}", finalReply)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Regenerate timed out", e)
                _composerState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        streamingModel = null,
                        aiError = "Generation timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Regenerate failed", e)
                _composerState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        streamingModel = null,
                        aiError = formatAiError(e, "Failed to regenerate response.")
                    )
                }
            }
        }
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        viewModelScope.launch {
            repository.updateConversationMeta(
                userId = currentUserId,
                conversationId = conversationId,
                title = newTitle
            )
        }
    }

    fun togglePinConversation(conversation: Conversation) {
        viewModelScope.launch {
            repository.updateConversationMeta(
                userId = currentUserId,
                conversationId = conversation.id,
                pinned = !conversation.pinned
            )
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            val result = repository.deleteConversation(currentUserId, conversationId)
            if (result.isSuccess && _activeConversationId.value == conversationId) {
                startNewChat()
            }
        }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            val result = repository.clearAllConversations(currentUserId)
            if (result.isSuccess) {
                startNewChat()
            } else {
                _composerState.update {
                    it.copy(aiError = result.exceptionOrNull()?.localizedMessage ?: "Failed to clear history.")
                }
            }
        }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch { settingsRepository.setTheme(theme) }
    }

    fun setUiScale(scale: UiScale) {
        viewModelScope.launch { settingsRepository.setUiScale(scale) }
    }

    fun setAccentStyle(accent: AccentStyle) {
        viewModelScope.launch { settingsRepository.setAccentStyle(accent) }
    }

    fun setDefaultMode(mode: AiMode) {
        viewModelScope.launch { settingsRepository.setDefaultMode(mode) }
    }

    fun setPersona(persona: AiPersona) {
        viewModelScope.launch { settingsRepository.setPersona(persona) }
    }

    fun setCreativity(level: CreativityLevel) {
        viewModelScope.launch { settingsRepository.setCreativity(level) }
    }

    fun setMemoryDepth(depth: MemoryDepth) {
        viewModelScope.launch { settingsRepository.setMemoryDepth(depth) }
    }

    fun setImageStyle(style: ImageStyle) {
        viewModelScope.launch { settingsRepository.setImageStyle(style) }
    }

    fun setOutputLanguage(language: OutputLanguage) {
        viewModelScope.launch { settingsRepository.setOutputLanguage(language) }
    }

    fun setSpeechSpeed(speed: SpeechSpeed) {
        viewModelScope.launch { settingsRepository.setSpeechSpeed(speed) }
    }

    fun setAiVoice(voice: AiVoice) {
        viewModelScope.launch { settingsRepository.setAiVoice(voice) }
    }

    fun setShowMessageStats(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowMessageStats(enabled) }
    }

    fun setResponseLength(length: ResponseLength) {
        viewModelScope.launch { settingsRepository.setResponseLength(length) }
    }

    fun setCustomInstructions(instructions: String) {
        viewModelScope.launch { settingsRepository.setCustomInstructions(instructions) }
    }

    fun setAutoFollowUps(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoFollowUps(enabled) }
    }

    fun setAutoSpeakReplies(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSpeakReplies(enabled) }
    }

    fun setAssistIncludeScreenshot(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAssistIncludeScreenshot(enabled) }
    }

    fun setAssistIncludeScreenText(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAssistIncludeScreenText(enabled) }
    }

    fun setAssistAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAssistAutoSpeak(enabled) }
    }

    suspend fun resolveBitmapsForExport(messages: List<ChatMessage>): Map<String, Bitmap> {
        val inMemory = _composerState.value.sessionImagesByMessageId
        return withContext(Dispatchers.IO) {
            buildMap {
                for (msg in messages) {
                    if (msg.id.isBlank()) continue
                    val cached = inMemory[msg.id]
                    if (cached != null) {
                        put(msg.id, cached)
                    } else if (msg.hasImage) {
                        MediaStorageHelper.loadChatBitmapLocally(appContext, msg.id)?.let {
                            put(msg.id, it)
                        }
                    }
                }
            }
        }
    }

    fun buildConversationExportMarkdown(
        conversationTitle: String,
        messages: List<ChatMessage>
    ): String {
        val cleanTitle = conversationTitle.ifBlank { "Mini Gemini Conversation" }
        return buildString {
            appendLine("# $cleanTitle")
            appendLine()
            messages.forEach { msg ->
                val speaker = if (msg.role == "user") "You" else {
                    "Mini Gemini (${msg.modelUsed ?: "Gemini"})"
                }
                appendLine("### $speaker")
                appendLine(msg.text.trim())
                appendLine()
            }
        }.trim()
    }
}

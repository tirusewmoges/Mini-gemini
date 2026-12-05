package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiMode
import com.example.data.AppSettings
import com.example.data.AppSettingsRepository
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.Conversation
import com.example.data.GeminiAiService
import com.example.data.ResponseLength
import com.example.data.ThemePreference
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ChatViewModel"
private const val STOP_TIMEOUT_MS = 5_000L
private const val MAX_IMAGE_DIMENSION = 1024

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ChatComposerState(
    val selectedMode: AiMode = AiMode.CHAT,
    val attachedImage: Bitmap? = null,
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val streamingModel: String? = null,
    val aiError: String? = null,
    val followUpSuggestions: List<String> = emptyList(),
    val searchQuery: String = "",
    val sessionImagesByMessageId: Map<String, Bitmap> = emptyMap()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    private val aiService: GeminiAiService,
    private val settingsRepository: AppSettingsRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _composerState = MutableStateFlow(ChatComposerState())
    val composerState: StateFlow<ChatComposerState> = _composerState.asStateFlow()

    private val _autoSpeakEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val autoSpeakEvents: SharedFlow<String> = _autoSpeakEvents.asSharedFlow()

    val settingsState: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AppSettings()
        )

    private var activeGenerationJob: Job? = null
    private var hasUserSelectedModeInSession = false

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                if (!hasUserSelectedModeInSession && _activeConversationId.value == null) {
                    _composerState.update { it.copy(selectedMode = settings.defaultMode) }
                }
            }
        }
    }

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

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId == null) {
                    flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
                } else {
                    repository.observeMessages(currentUserId, convId)
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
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

    fun selectConversation(conversation: Conversation) {
        activeGenerationJob?.cancel()
        _activeConversationId.value = conversation.id
        hasUserSelectedModeInSession = true
        _composerState.update {
            it.copy(
                selectedMode = AiMode.fromRaw(conversation.mode),
                isGenerating = false,
                streamingText = "",
                streamingModel = null,
                aiError = null,
                followUpSuggestions = emptyList()
            )
        }
    }

    fun startNewChat() {
        activeGenerationJob?.cancel()
        _activeConversationId.value = null
        hasUserSelectedModeInSession = false
        _composerState.update {
            it.copy(
                selectedMode = settingsState.value.defaultMode,
                attachedImage = null,
                isGenerating = false,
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

    fun attachImageFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                decodeScaledBitmap(context, uri, MAX_IMAGE_DIMENSION)
            }
            if (decoded != null) {
                _composerState.update { it.copy(attachedImage = decoded, aiError = null) }
            } else {
                _composerState.update { it.copy(aiError = "Could not load selected image.") }
            }
        }
    }

    fun clearAttachedImage() {
        _composerState.update { it.copy(attachedImage = null) }
    }

    fun dismissAiError() {
        _composerState.update { it.copy(aiError = null) }
    }

    fun stopGenerating() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _composerState.update {
            it.copy(
                isGenerating = false,
                streamingText = "",
                streamingModel = null
            )
        }
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val state = _composerState.value
        if (prompt.isEmpty() && state.attachedImage == null) return
        if (state.isGenerating) return

        val effectivePrompt = prompt.ifEmpty { "Analyze this image and describe what you see." }
        val imageToSend = state.attachedImage
        val mode = state.selectedMode
        val settings = settingsState.value
        val existingMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _composerState.update {
                it.copy(
                    isGenerating = true,
                    streamingText = "",
                    streamingModel = null,
                    aiError = null,
                    attachedImage = null,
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
                    text = effectivePrompt,
                    hasImage = imageToSend != null
                )
                val userMsgId = userMsgResult.getOrNull()
                if (userMsgId != null && imageToSend != null) {
                    _composerState.update { current ->
                        current.copy(
                            sessionImagesByMessageId = current.sessionImagesByMessageId + (userMsgId to imageToSend)
                        )
                    }
                }

                var finalReply = ""
                var modelUsed: String? = null

                aiService.streamReply(
                    mode = mode,
                    history = existingMessages,
                    prompt = effectivePrompt,
                    attachedImage = imageToSend,
                    responseLength = settings.responseLength,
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

                if (finalReply.isNotBlank()) {
                    repository.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        text = finalReply,
                        modelUsed = modelUsed,
                        hasImage = false
                    )
                    if (settings.autoSpeakReplies) {
                        _autoSpeakEvents.tryEmit(finalReply)
                    }
                }

                _composerState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        streamingModel = null
                    )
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
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini streaming timed out", e)
                _composerState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        streamingModel = null,
                        aiError = "Gemini timed out while responding. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini generation failed", e)
                val baseMsg = e.localizedMessage ?: "Failed to reach Gemini AI."
                val msg = if (baseMsg.contains("app check", ignoreCase = true)) {
                    "$baseMsg (${com.example.auth.AppCheckDiagnostics.activeProvider})"
                } else {
                    baseMsg
                }
                _composerState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        streamingModel = null,
                        aiError = msg
                    )
                }
            }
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
                    streamingText = "",
                    streamingModel = null,
                    aiError = null,
                    followUpSuggestions = emptyList()
                )
            }
            try {
                var finalReply = ""
                var modelUsed: String? = null
                aiService.streamReply(
                    mode = mode,
                    history = priorHistory,
                    prompt = lastUserMsg.text,
                    attachedImage = cachedImage,
                    responseLength = settings.responseLength,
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
                if (finalReply.isNotBlank()) {
                    repository.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        text = finalReply,
                        modelUsed = modelUsed
                    )
                    if (settings.autoSpeakReplies) {
                        _autoSpeakEvents.tryEmit(finalReply)
                    }
                }
                _composerState.update {
                    it.copy(isGenerating = false, streamingText = "", streamingModel = null)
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
                        aiError = e.localizedMessage ?: "Failed to regenerate response."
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

    fun setDefaultMode(mode: AiMode) {
        viewModelScope.launch { settingsRepository.setDefaultMode(mode) }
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

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val origW = boundsOptions.outWidth
            val origH = boundsOptions.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            while (origW / sampleSize > maxDim * 2 || origH / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val scale = minOf(
                1f,
                maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            )
            if (scale < 1f) {
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode bitmap from URI", e)
            null
        }
    }
}

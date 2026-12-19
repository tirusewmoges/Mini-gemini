package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_GEN_MODEL = "gemini-nano-banana-2.1"
private const val IMAGE_GEN_FALLBACK_MODEL = "gemini-3.1-flash-lite-image"
private const val TTS_PRIMARY_MODEL = "gemini-3.8-flash-tts"
private const val TTS_SECONDARY_MODEL = "gemini-3.8-flash-lite-tts"
private const val TTS_TERTIARY_MODEL = "gemini-3.1-flash-tts-preview"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L
private const val TTS_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val EXPLICIT_IMAGE_GEN_REGEX = Regex(
    "^(?:please\\s+)?(?:generate|create|make|draw|paint|sketch|render|design)\\s+(?:me\\s+)?(?:a|an|the)?\\s*(?:picture|image|photo|illustration|drawing|artwork|portrait|wallpaper|poster|icon|logo)\\b",
    RegexOption.IGNORE_CASE
)

data class AiStreamChunk(
    val accumulatedText: String,
    val modelUsed: String
)

class GeminiAiService {

    companion object {
        private val RETRY_IN_REGEX = Regex(
            "retry in\\s+(?:([0-9]+)h)?(?:([0-9]+)m)?(?:([0-9]+)(?:\\.[0-9]+)?s)?",
            RegexOption.IGNORE_CASE
        )

        fun formatFriendlyAiError(throwable: Throwable?, fallback: String): String {
            val raw = throwable?.localizedMessage
                ?.takeIf { it.isNotBlank() }
                ?: throwable?.message?.takeIf { it.isNotBlank() }
                ?: fallback
            return formatFriendlyAiErrorMessage(raw, fallback)
        }

        fun formatFriendlyAiErrorMessage(raw: String, fallback: String): String {
            val cleanRaw = raw.trim()
            if (cleanRaw.isEmpty()) return fallback
            val lower = cleanRaw.lowercase()

            val isQuotaOrLimit = "quota" in lower ||
                "rate-limit" in lower ||
                "rate limit" in lower ||
                "resource_exhausted" in lower ||
                "resource exhausted" in lower ||
                "429" in lower

            val isLimitZero = "limit: 0" in lower || "limit:0" in lower
            val isImageModel = "nano-banana" in lower ||
                "flash-lite-image" in lower ||
                "pro-image" in lower ||
                "image generation" in lower

            if (isQuotaOrLimit) {
                val retryHint = formatRetryHint(cleanRaw)
                return when {
                    isLimitZero && isImageModel ->
                        "Image generation requires Firebase Blaze (pay-as-you-go) billing for this project — it isn't available on the Free Tier (limit: 0). Switch back to Chat mode to keep chatting for free."
                    isLimitZero ->
                        "This model's Free Tier quota is 0 for this Firebase project. Check your Firebase billing plan or switch back to Chat mode."
                    isImageModel ->
                        "Image generation quota reached. ${retryHint ?: "Try again later"} or switch back to Chat mode."
                    else ->
                        "Gemini quota reached. ${retryHint ?: "Please wait a moment and try again."}"
                }
            }

            if ("app check" in lower || "appcheck" in lower || "too many attempts" in lower) {
                return cleanRaw.lineSequence().firstOrNull()?.take(220) ?: fallback
            }

            val stripped = cleanRaw
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("\\*\\s*Quota exceeded[^\\n]*"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (stripped.isEmpty()) return fallback
            return if (stripped.length > 220) stripped.take(217).trimEnd() + "…" else stripped
        }

        private fun formatRetryHint(raw: String): String? {
            val match = RETRY_IN_REGEX.find(raw) ?: return null
            val hours = match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
            val mins = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
            val secs = match.groupValues.getOrNull(3)?.toIntOrNull() ?: 0
            return when {
                hours > 0 && mins > 0 -> "Try again in about ${hours}h ${mins}m"
                hours > 0 -> "Try again in about ${hours}h"
                mins > 0 -> "Try again in about ${mins}m"
                secs > 0 -> "Try again in about ${secs}s"
                else -> null
            }
        }
    }

    private fun systemInstructionFor(
        mode: AiMode,
        persona: AiPersona,
        responseLength: ResponseLength,
        outputLanguage: OutputLanguage,
        customInstructions: String
    ): Content {
        val base = when (mode) {
            AiMode.CHAT ->
                "You are Mini Gemini, a sharp, warm, highly capable multimodal AI assistant supporting picture creation (Nano Banana 2.1), cloud file & PDF analysis, voice understanding, and fluent East African & global languages (including Amharic አማርኛ, Afaan Oromoo, Tigrinya ትግርኛ, Kiswahili, Arabic, and English). Be accurate, clear, and practical."
            AiMode.REASON ->
                "You are Mini Gemini in Deep Think mode. Analyze problems rigorously step by step, verify edge cases, math, and logic before answering, and present clean, high-signal solutions."
            AiMode.FAST ->
                "You are Mini Gemini in Quick mode. Deliver crisp, direct, accurate answers with zero unnecessary filler."
            AiMode.CREATIVE ->
                "You are Mini Gemini in Creative mode. Bring fresh angles, vivid storytelling, structured brainstorming, and original ideas."
            AiMode.IMAGE ->
                "You are Mini Gemini in Imagine mode powered by Gemini Nano Banana 2.1 for picture generation and editing."
        }
        val combined = buildString {
            append(base)
            append(" ")
            append(persona.systemPrompt)
            append(" ")
            append(responseLength.instructionHint)
            append(" ")
            append(outputLanguage.instructionHint)
            if (customInstructions.isNotBlank()) {
                append("\n\nUser preferences & instructions: ")
                append(customInstructions.trim())
            }
        }
        return content { text(combined) }
    }

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        mode: AiMode,
        persona: AiPersona,
        creativity: CreativityLevel,
        responseLength: ResponseLength,
        outputLanguage: OutputLanguage,
        customInstructions: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = creativity.temperature
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstructionFor(
            mode,
            persona,
            responseLength,
            outputLanguage,
            customInstructions
        )
    )

    private val defaultChatPrimary by lazy {
        buildModel(
            PRIMARY_MODEL,
            ThinkingLevel.LOW,
            AiMode.CHAT,
            AiPersona.GENERAL,
            CreativityLevel.BALANCED,
            ResponseLength.BALANCED,
            OutputLanguage.AUTO,
            ""
        )
    }
    private val defaultChatFallback by lazy {
        buildModel(
            FALLBACK_MODEL,
            ThinkingLevel.MINIMAL,
            AiMode.CHAT,
            AiPersona.GENERAL,
            CreativityLevel.BALANCED,
            ResponseLength.BALANCED,
            OutputLanguage.AUTO,
            ""
        )
    }

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_GEN_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val imageGenFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_GEN_FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val suggestionsSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "suggestedTitle" to Schema.string(
                    description = "Concise 2 to 5 word title summarizing the conversation topic"
                ),
                "followUps" to Schema.array(
                    items = Schema.string(description = "Short actionable follow-up prompt under 48 characters"),
                    description = "Exactly 3 short follow-up prompts the user might ask next"
                )
            )
        )
    }

    private fun suggestionsConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = suggestionsSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val suggestionsPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = suggestionsConfig(ThinkingLevel.LOW)
        )
    }

    private val suggestionsFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = suggestionsConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun modelsFor(
        mode: AiMode,
        persona: AiPersona,
        creativity: CreativityLevel,
        responseLength: ResponseLength,
        outputLanguage: OutputLanguage,
        customInstructions: String
    ): Pair<GenerativeModel, GenerativeModel?> {
        if (mode == AiMode.CHAT &&
            persona == AiPersona.GENERAL &&
            creativity == CreativityLevel.BALANCED &&
            responseLength == ResponseLength.BALANCED &&
            outputLanguage == OutputLanguage.AUTO &&
            customInstructions.isBlank()
        ) {
            return defaultChatPrimary to defaultChatFallback
        }
        return when (mode) {
            AiMode.CHAT, AiMode.IMAGE ->
                buildModel(
                    PRIMARY_MODEL,
                    ThinkingLevel.LOW,
                    AiMode.CHAT,
                    persona,
                    creativity,
                    responseLength,
                    outputLanguage,
                    customInstructions
                ) to buildModel(
                    FALLBACK_MODEL,
                    ThinkingLevel.MINIMAL,
                    AiMode.CHAT,
                    persona,
                    creativity,
                    responseLength,
                    outputLanguage,
                    customInstructions
                )
            AiMode.REASON ->
                buildModel(
                    PRIMARY_MODEL,
                    ThinkingLevel.MEDIUM,
                    mode,
                    persona,
                    creativity,
                    responseLength,
                    outputLanguage,
                    customInstructions
                ) to buildModel(
                    FALLBACK_MODEL,
                    ThinkingLevel.LOW,
                    mode,
                    persona,
                    creativity,
                    responseLength,
                    outputLanguage,
                    customInstructions
                )
            AiMode.CREATIVE ->
                buildModel(
                    PRIMARY_MODEL,
                    ThinkingLevel.LOW,
                    mode,
                    persona,
                    creativity,
                    responseLength,
                    outputLanguage,
                    customInstructions
                ) to buildModel(
                    FALLBACK_MODEL,
                    ThinkingLevel.MINIMAL,
                    mode,
                    persona,
                    creativity,
                    responseLength,
                    outputLanguage,
                    customInstructions
                )
            AiMode.FAST ->
                buildModel(
                    FALLBACK_MODEL,
                    ThinkingLevel.MINIMAL,
                    mode,
                    persona,
                    creativity,
                    responseLength,
                    outputLanguage,
                    customInstructions
                ) to null
        }
    }

    fun shouldAutoRouteToImageGen(
        selectedMode: AiMode,
        prompt: String,
        hasAttachedFile: Boolean,
        hasVoiceAudio: Boolean
    ): Boolean {
        if (selectedMode == AiMode.IMAGE) return true
        if (hasAttachedFile || hasVoiceAudio) return false
        val trimmed = prompt.trim()
        if (trimmed.contains("why", ignoreCase = true) && trimmed.contains("?", ignoreCase = true)) {
            return false
        }
        return EXPLICIT_IMAGE_GEN_REGEX.containsMatchIn(trimmed)
    }

    suspend fun generateOrEditImage(
        prompt: String,
        inputBitmap: Bitmap?,
        imageStyle: ImageStyle = ImageStyle.AUTO
    ): GeneratedImageResult {
        val styledPrompt = if (imageStyle.promptSuffix.isNotBlank()) {
            "$prompt — style: ${imageStyle.promptSuffix}"
        } else {
            prompt
        }

        suspend fun runImageCall(model: GenerativeModel, modelName: String): GeneratedImageResult {
            val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                if (inputBitmap != null) {
                    model.generateContent(
                        content("user") {
                            image(inputBitmap)
                            text(styledPrompt)
                        }
                    )
                } else {
                    model.generateContent(styledPrompt)
                }
            }
            val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
            val imagePart = parts.filterIsInstance<ImagePart>().firstOrNull()
            val bitmap = imagePart?.image
                ?: throw IllegalStateException("No image was returned by $modelName.")
            val textNote = parts.filterIsInstance<TextPart>()
                .joinToString("\n") { it.text }
                .trim()
            val caption = textNote.ifBlank { "Generated picture for: \"${prompt.take(120)}\"" }
            return GeneratedImageResult(
                bitmap = bitmap,
                caption = caption,
                modelUsed = modelName
            )
        }

        return try {
            runImageCall(imageGenModel, IMAGE_GEN_MODEL)
        } catch (e: CancellationException) {
            throw e
        } catch (primaryErr: Exception) {
            val shouldTryFallback = primaryErr is QuotaExceededException ||
                isTransientAiFailure(primaryErr)
            if (!shouldTryFallback) {
                throw IllegalStateException(
                    formatFriendlyAiError(primaryErr, "Could not generate image."),
                    primaryErr
                )
            }
            Log.w(TAG, "Primary image model $IMAGE_GEN_MODEL hit quota/transient error; trying $IMAGE_GEN_FALLBACK_MODEL")
            try {
                runImageCall(imageGenFallbackModel, IMAGE_GEN_FALLBACK_MODEL)
            } catch (e: CancellationException) {
                throw e
            } catch (fallbackErr: Exception) {
                Log.w(TAG, "Fallback image model $IMAGE_GEN_FALLBACK_MODEL also failed: ${fallbackErr.message}")
                val raw = buildString {
                    append(primaryErr.localizedMessage ?: primaryErr.message.orEmpty())
                    append(' ')
                    append(fallbackErr.localizedMessage ?: fallbackErr.message.orEmpty())
                }
                throw IllegalStateException(
                    formatFriendlyAiErrorMessage(
                        raw,
                        "Image generation is unavailable right now. Switch back to Chat mode to continue."
                    ),
                    primaryErr
                )
            }
        }
    }

    suspend fun enhancePrompt(draft: String, mode: AiMode): String {
        val taskHint = if (mode == AiMode.IMAGE) {
            "Rewrite this short image prompt into a vivid, rich, concrete visual description (subject, lighting, style, composition) ready for an AI image generator. Return ONLY the enhanced prompt."
        } else {
            "Rewrite this short prompt so it is crystal clear, well-scoped, and gets the smartest answer from an AI assistant. Keep it concise and return ONLY the enhanced prompt."
        }
        return runWithFallback(
            defaultChatFallback,
            defaultChatPrimary,
            FALLBACK_MODEL
        ) { model, _ ->
            val response = model.generateContent("$taskHint\n\nOriginal prompt:\n${draft.trim()}")
            response.text.orEmpty().trim()
        }
    }

    suspend fun transcribeVoiceAudio(audioBytes: ByteArray): String {
        val prompt = content("user") {
            inlineData(audioBytes, "audio/mp4")
            text(
                "Transcribe the spoken audio accurately into plain text in the original spoken language " +
                    "(such as Amharic አማርኛ, Afaan Oromoo, Tigrinya ትግርኛ, Kiswahili, Arabic, or English). " +
                    "Return only the transcription words with normal punctuation and no extra commentary."
            )
        }
        return runWithFallback(
            defaultChatFallback,
            defaultChatPrimary,
            FALLBACK_MODEL
        ) { model, _ ->
            val response = model.generateContent(prompt)
            response.text.orEmpty().trim()
        }
    }

    @OptIn(PublicPreviewAPI::class)
    private fun buildTtsModel(modelName: String, voice: AiVoice): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(Voice(voice.voiceId))
            }
        )

    fun prepareSpeakableText(raw: String): String {
        val cleaned = raw
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
            .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("[*_~>]"), "")
            .replace(Regex("\\n{2,}"), ". ")
            .replace('\n', ' ')
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return cleaned.take(3_600)
    }

    @OptIn(PublicPreviewAPI::class)
    fun streamSpeechAudio(text: String, voice: AiVoice): Flow<ByteArray> = flow {
        val speakable = prepareSpeakableText(text)
        require(speakable.isNotEmpty()) { "Nothing speakable in this message." }

        val ttsContent = content("user") {
            text(
                speakable,
                SpeechMetadata(
                    "Mini Gemini",
                    "Warm, studio-quality natural AI assistant voice. Speak Amharic (Ge'ez script), Afaan Oromoo, Tigrinya, Swahili, Arabic, and English clearly with natural cadence."
                )
            )
        }

        val candidates = listOf(TTS_PRIMARY_MODEL, TTS_SECONDARY_MODEL, TTS_TERTIARY_MODEL)
        var lastError: Throwable? = null

        for (modelName in candidates) {
            var emittedAny = false
            try {
                val ttsModel = buildTtsModel(modelName, voice)
                withTimeout(TTS_TIMEOUT_MS) {
                    ttsModel.generateContentStream(ttsContent).collect { chunk ->
                        val parts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
                        for (part in parts) {
                            if (part is InlineDataPart && part.inlineData.isNotEmpty()) {
                                emittedAny = true
                                emit(part.inlineData)
                            }
                        }
                    }
                }
                if (emittedAny) return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (emittedAny) throw e
                lastError = e
                Log.w(TAG, "TTS model $modelName failed before emitting audio: ${e.message}")
            }
        }

        throw (lastError ?: IllegalStateException("AI speech synthesis returned no audio."))
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel?,
        primaryName: String,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryName) }
        } catch (e: TimeoutCancellationException) {
            if (fallback == null) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fallback == null || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    fun streamReply(
        mode: AiMode,
        history: List<ChatMessage>,
        prompt: String,
        attachedImage: Bitmap? = null,
        attachedFile: AttachedFileData? = null,
        recordedVoiceAudio: ByteArray? = null,
        persona: AiPersona = AiPersona.GENERAL,
        creativity: CreativityLevel = CreativityLevel.BALANCED,
        memoryDepth: MemoryDepth = MemoryDepth.STANDARD,
        responseLength: ResponseLength = ResponseLength.BALANCED,
        outputLanguage: OutputLanguage = OutputLanguage.AUTO,
        customInstructions: String = ""
    ): Flow<AiStreamChunk> = flow {
        val (primary, fallback) = modelsFor(
            mode = mode,
            persona = persona,
            creativity = creativity,
            responseLength = responseLength,
            outputLanguage = outputLanguage,
            customInstructions = customInstructions
        )
        val primaryName = if (mode == AiMode.FAST) FALLBACK_MODEL else PRIMARY_MODEL
        val sdkHistory = history
            .takeLast(memoryDepth.messageCount)
            .filter { it.text.isNotBlank() }
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role) { text(msg.text) }
            }

        val hasMultimodalPayload =
            attachedImage != null || attachedFile != null || recordedVoiceAudio != null

        runWithFallback(primary, fallback, primaryName) { model, modelName ->
            val buffer = StringBuilder()
            if (hasMultimodalPayload) {
                val promptContent = content("user") {
                    val contextPrefix = if (sdkHistory.isNotEmpty()) {
                        val recentSummary = sdkHistory.takeLast(6).joinToString("\n") { entry ->
                            val speaker = entry.role ?: "user"
                            val body = entry.parts.filterIsInstance<TextPart>()
                                .joinToString(" ") { it.text }
                            "$speaker: $body"
                        }
                        "Recent conversation context:\n$recentSummary\n\n"
                    } else {
                        ""
                    }

                    val fileTextBlock = if (attachedFile?.kind == AttachmentKind.TEXT_DOCUMENT &&
                        !attachedFile.extractedText.isNullOrBlank()
                    ) {
                        "Attached file (${attachedFile.name}, ${attachedFile.mimeType}):\n```\n${attachedFile.extractedText}\n```\n\n"
                    } else {
                        ""
                    }

                    text("${contextPrefix}${fileTextBlock}User request: $prompt")

                    if (attachedImage != null) {
                        image(attachedImage)
                    }
                    if (attachedFile != null) {
                        when (attachedFile.kind) {
                            AttachmentKind.IMAGE -> attachedFile.bitmap?.let { image(it) }
                            AttachmentKind.BINARY_INLINE -> {
                                val bytes = attachedFile.bytes
                                if (bytes != null) {
                                    inlineData(bytes, attachedFile.mimeType)
                                }
                            }
                            AttachmentKind.TEXT_DOCUMENT -> Unit
                        }
                    }
                    if (recordedVoiceAudio != null) {
                        inlineData(recordedVoiceAudio, "audio/mp4")
                    }
                }
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(AiStreamChunk(buffer.toString(), modelName))
                    }
                }
            } else {
                val chat = model.startChat(history = sdkHistory)
                chat.sendMessageStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(AiStreamChunk(buffer.toString(), modelName))
                    }
                }
            }

            if (buffer.isBlank()) {
                throw IllegalStateException("Gemini returned an empty response.")
            }
        }
    }

    fun streamScreenAssist(
        userPrompt: String,
        screenContextSummary: String,
        screenshot: Bitmap? = null,
        recordedVoiceAudio: ByteArray? = null,
        persona: AiPersona = AiPersona.GENERAL,
        creativity: CreativityLevel = CreativityLevel.BALANCED,
        responseLength: ResponseLength = ResponseLength.BALANCED,
        outputLanguage: OutputLanguage = OutputLanguage.AUTO,
        customInstructions: String = ""
    ): Flow<AiStreamChunk> = flow {
        val assistCustom = buildString {
            append(
                "You are operating as the user's Android system Screen Assistant (triggered from anywhere on their phone). " +
                    "Use the provided screenshot and/or extracted screen text hierarchy to give immediate, accurate, helpful answers directly about what is on their screen."
            )
            if (customInstructions.isNotBlank()) {
                append("\n\nUser preferences: ")
                append(customInstructions.trim())
            }
        }
        val (primary, fallback) = modelsFor(
            mode = AiMode.CHAT,
            persona = persona,
            creativity = creativity,
            responseLength = responseLength,
            outputLanguage = outputLanguage,
            customInstructions = assistCustom
        )

        runWithFallback(primary, fallback, PRIMARY_MODEL) { model, modelName ->
            val buffer = StringBuilder()
            val promptContent = content("user") {
                val combinedPrompt = buildString {
                    if (screenContextSummary.isNotBlank()) {
                        appendLine(screenContextSummary)
                        appendLine()
                    }
                    append("User request: ")
                    append(
                        userPrompt.ifBlank {
                            if (recordedVoiceAudio != null) {
                                "Listen to my voice request and answer using what is visible on my screen."
                            } else {
                                "Summarize what is on my screen and highlight helpful actions or key info."
                            }
                        }
                    )
                }
                text(combinedPrompt)
                if (screenshot != null) {
                    image(screenshot)
                }
                if (recordedVoiceAudio != null) {
                    inlineData(recordedVoiceAudio, "audio/mp4")
                }
            }

            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(AiStreamChunk(buffer.toString(), modelName))
                }
            }

            if (buffer.isBlank()) {
                throw IllegalStateException("Gemini returned an empty response.")
            }
        }
    }

    suspend fun generateFollowUpsAndTitle(
        userPrompt: String,
        modelReply: String
    ): SmartSuggestions? {
        return try {
            val analysisPrompt = """
                Based on this conversation turn, create a short 2-5 word conversation title and 3 concise, helpful follow-up prompts (each under 45 characters).
                User: ${userPrompt.take(400)}
                Assistant: ${modelReply.take(800)}
            """.trimIndent()

            val jsonString = runWithFallback(
                suggestionsPrimary,
                suggestionsFallback,
                PRIMARY_MODEL
            ) { model, _ ->
                val buffer = StringBuilder()
                model.generateContentStream(analysisPrompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) return null
            val json = JSONObject(jsonString)
            val title = json.optString("suggestedTitle", "").trim().take(80)
            val array = json.optJSONArray("followUps")
            val followUps = if (array != null) {
                (0 until array.length())
                    .mapNotNull { idx -> array.optString(idx)?.trim()?.takeIf { it.isNotEmpty() } }
                    .take(3)
            } else {
                emptyList()
            }
            SmartSuggestions(suggestedTitle = title, followUps = followUps)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Follow-up suggestion generation skipped: ${e.message}")
            null
        }
    }
}

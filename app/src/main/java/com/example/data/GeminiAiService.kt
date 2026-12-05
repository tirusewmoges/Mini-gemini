package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.ThinkingLevel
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
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

data class AiStreamChunk(
    val accumulatedText: String,
    val modelUsed: String
)

class GeminiAiService {

    private fun systemInstructionFor(
        mode: AiMode,
        responseLength: ResponseLength,
        customInstructions: String
    ): Content {
        val base = when (mode) {
            AiMode.CHAT ->
                "You are Mini Gemini, a sharp, helpful, and intelligent AI assistant. Use clear formatting, code blocks when helpful, and accurate answers."
            AiMode.REASON ->
                "You are Mini Gemini in Deep Think mode. Reason carefully step by step, verify logic and edge cases, and present structured, well-reasoned answers."
            AiMode.FAST ->
                "You are Mini Gemini in Quick mode. Deliver crisp, direct, high-signal answers with minimal filler."
            AiMode.CREATIVE ->
                "You are Mini Gemini in Creative mode. Bring fresh angles, vivid storytelling, structured brainstorming, and original ideas."
        }
        val combined = buildString {
            append(base)
            append(" ")
            append(responseLength.instructionHint)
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
        responseLength: ResponseLength,
        customInstructions: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstructionFor(mode, responseLength, customInstructions)
    )

    private val defaultChatPrimary by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, AiMode.CHAT, ResponseLength.BALANCED, "")
    }
    private val defaultChatFallback by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AiMode.CHAT, ResponseLength.BALANCED, "")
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
        responseLength: ResponseLength,
        customInstructions: String
    ): Pair<GenerativeModel, GenerativeModel?> {
        if (mode == AiMode.CHAT && responseLength == ResponseLength.BALANCED && customInstructions.isBlank()) {
            return defaultChatPrimary to defaultChatFallback
        }
        return when (mode) {
            AiMode.CHAT ->
                buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, mode, responseLength, customInstructions) to
                    buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, mode, responseLength, customInstructions)
            AiMode.REASON ->
                buildModel(PRIMARY_MODEL, ThinkingLevel.MEDIUM, mode, responseLength, customInstructions) to
                    buildModel(FALLBACK_MODEL, ThinkingLevel.LOW, mode, responseLength, customInstructions)
            AiMode.CREATIVE ->
                buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, mode, responseLength, customInstructions) to
                    buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, mode, responseLength, customInstructions)
            AiMode.FAST ->
                buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, mode, responseLength, customInstructions) to null
        }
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
        attachedImage: Bitmap?,
        responseLength: ResponseLength = ResponseLength.BALANCED,
        customInstructions: String = ""
    ): Flow<AiStreamChunk> = flow {
        val (primary, fallback) = modelsFor(mode, responseLength, customInstructions)
        val primaryName = if (mode == AiMode.FAST) FALLBACK_MODEL else PRIMARY_MODEL
        val sdkHistory = history
            .takeLast(16)
            .filter { it.text.isNotBlank() }
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role) { text(msg.text) }
            }

        runWithFallback(primary, fallback, primaryName) { model, modelName ->
            val buffer = StringBuilder()
            if (attachedImage != null) {
                val promptContent = content("user") {
                    if (sdkHistory.isNotEmpty()) {
                        val recentSummary = sdkHistory.takeLast(4).joinToString("\n") { entry ->
                            val speaker = entry.role ?: "user"
                            val body = entry.parts.filterIsInstance<TextPart>()
                                .joinToString(" ") { it.text }
                            "$speaker: $body"
                        }
                        text("Recent context:\n$recentSummary\n\nCurrent request: $prompt")
                    } else {
                        text(prompt)
                    }
                    image(attachedImage)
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

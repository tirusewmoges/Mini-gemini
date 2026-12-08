package com.example.data

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AiMode(
    val displayName: String,
    val shortLabel: String,
    val description: String,
    val badgeModelName: String
) {
    CHAT(
        displayName = "Balanced",
        shortLabel = "Balanced",
        description = "Smart everyday clarity & speed",
        badgeModelName = "Gemini 4 Hydrogen"
    ),
    REASON(
        displayName = "Deep Think",
        shortLabel = "Deep Think",
        description = "Multi-step reasoning, math & code",
        badgeModelName = "Gemini 4 Hydrogen • Think"
    ),
    FAST(
        displayName = "Quick",
        shortLabel = "Quick",
        description = "Instant lightweight answers",
        badgeModelName = "Gemini 3.5 Flash-Lite"
    ),
    CREATIVE(
        displayName = "Creative",
        shortLabel = "Creative",
        description = "Fresh ideas, writing & brainstorms",
        badgeModelName = "Gemini 4 Hydrogen • Creative"
    ),
    IMAGE(
        displayName = "Imagine",
        shortLabel = "Imagine",
        description = "Generate & remix pictures",
        badgeModelName = "Gemini Nano Banana 2.1"
    );

    companion object {
        fun fromRaw(raw: String?): AiMode {
            return entries.firstOrNull { it.name == raw } ?: CHAT
        }
    }
}

enum class AiPersona(
    val label: String,
    val shortDesc: String,
    val systemPrompt: String
) {
    GENERAL(
        label = "Smart AI",
        shortDesc = "Adaptive all-purpose assistant",
        systemPrompt = "Adapt smoothly to user intent with clear structure, high accuracy, and practical examples."
    ),
    ENGINEER(
        label = "Code Pro",
        shortDesc = "Clean architecture & debugging",
        systemPrompt = "Act as a principal software architect: write idiomatic, bug-free code, catch edge cases, and explain trade-offs clearly."
    ),
    TUTOR(
        label = "Tutor",
        shortDesc = "Intuitive teaching & quizzes",
        systemPrompt = "Teach from first principles using everyday analogies, clear step-by-step breakdowns, and helpful comprehension checks."
    ),
    ANALYST(
        label = "Analyst",
        shortDesc = "Structured pros/cons & synthesis",
        systemPrompt = "Synthesize information objectively with structured comparisons, risk/benefit tables, and clear actionable conclusions."
    ),
    EXEC_BRIEF(
        label = "Brief",
        shortDesc = "Crisp bullet points & takeaways",
        systemPrompt = "Lead with the direct answer first, followed by tight scannable bullet takeaways and next steps."
    );

    companion object {
        fun fromRaw(raw: String?): AiPersona = entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class CreativityLevel(
    val label: String,
    val temperature: Float
) {
    PRECISE("Precise", 0.25f),
    BALANCED("Balanced", 0.7f),
    IMAGINATIVE("Imaginative", 1.1f);

    companion object {
        fun fromRaw(raw: String?): CreativityLevel =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class MemoryDepth(
    val label: String,
    val messageCount: Int
) {
    SHORT("Short (6)", 6),
    STANDARD("Standard (16)", 16),
    DEEP("Deep (32)", 32);

    companion object {
        fun fromRaw(raw: String?): MemoryDepth =
            entries.firstOrNull { it.name == raw } ?: STANDARD
    }
}

enum class ImageStyle(
    val label: String,
    val promptSuffix: String
) {
    AUTO("Auto", ""),
    PHOTOREAL("Photo", "photorealistic studio lighting, crisp natural lens detail, high dynamic range"),
    DIGITAL_ART("Art", "vibrant modern digital concept art, atmospheric lighting, rich composition"),
    MINIMAL_LOGO("Logo", "clean minimalist geometric vector emblem, crisp edges, balanced negative space"),
    RENDER_3D("3D", "sleek isometric 3D render, soft global illumination, matte & glass materials");

    companion object {
        fun fromRaw(raw: String?): ImageStyle =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

enum class OutputLanguage(
    val label: String,
    val instructionHint: String
) {
    AUTO(
        label = "Match Prompt",
        instructionHint = "Respond in the exact same language the user writes or speaks in (including Amharic አማርኛ, Afaan Oromoo, Tigrinya ትግርኛ, Kiswahili, Arabic, English, etc.)."
    ),
    AMHARIC(
        label = "አማርኛ (Amharic)",
        instructionHint = "Respond in fluent, natural Amharic using Ge'ez script (አማርኛ), keeping code identifiers in English."
    ),
    OROMO(
        label = "Afaan Oromoo",
        instructionHint = "Respond in fluent, natural Afaan Oromoo using standard Qubee orthography."
    ),
    TIGRINYA(
        label = "ትግርኛ (Tigrinya)",
        instructionHint = "Respond in fluent, natural Tigrinya using Ge'ez script (ትግርኛ)."
    ),
    SWAHILI(
        label = "Kiswahili",
        instructionHint = "Respond in clear, natural Kiswahili."
    ),
    ENGLISH(
        label = "English",
        instructionHint = "Respond in clear, natural English."
    ),
    ARABIC(
        label = "العربية",
        instructionHint = "Respond in clear, natural Arabic."
    ),
    FRENCH(
        label = "Français",
        instructionHint = "Respond in clear, natural French."
    ),
    SPANISH(
        label = "Español",
        instructionHint = "Respond in clear, natural Spanish."
    ),
    GERMAN(
        label = "Deutsch",
        instructionHint = "Respond in clear, natural German."
    ),
    HINDI(
        label = "हिन्दी",
        instructionHint = "Respond in clear, natural Hindi."
    );

    companion object {
        fun fromRaw(raw: String?): OutputLanguage =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

enum class SpeechSpeed(
    val label: String,
    val rate: Float
) {
    SLOW("0.85x", 0.85f),
    NORMAL("1.0x", 1.0f),
    FAST("1.25x", 1.25f),
    RAPID("1.5x", 1.5f);

    companion object {
        fun fromRaw(raw: String?): SpeechSpeed =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

enum class AiVoice(
    val voiceId: String,
    val label: String,
    val toneDesc: String
) {
    SULAFAT("Sulafat", "Sulafat", "Warm & natural"),
    KORE("Kore", "Kore", "Crisp & clear"),
    AOEDE("Aoede", "Aoede", "Expressive & bright"),
    PUCK("Puck", "Puck", "Upbeat & friendly"),
    CHARON("Charon", "Charon", "Deep & calm"),
    FENRIR("Fenrir", "Fenrir", "Rich & bold"),
    ZEPHYR("Zephyr", "Zephyr", "Soft & airy"),
    ACHIRD("Achird", "Achird", "Gentle & steady");

    companion object {
        fun fromRaw(raw: String?): AiVoice =
            entries.firstOrNull { it.name == raw || it.voiceId == raw } ?: SULAFAT
    }
}

enum class AttachmentKind {
    IMAGE,
    TEXT_DOCUMENT,
    BINARY_INLINE
}

data class AttachedFileData(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val kind: AttachmentKind,
    val bitmap: Bitmap? = null,
    val bytes: ByteArray? = null,
    val extractedText: String? = null
) {
    val readableSize: String
        get() = formatReadableBytes(sizeBytes)
}

fun formatReadableBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

data class GeneratedImageResult(
    val bitmap: Bitmap,
    val caption: String,
    val modelUsed: String
)

enum class CloudFileKind {
    TEXT,
    IMAGE,
    DOCUMENT;

    companion object {
        fun fromRaw(raw: String?): CloudFileKind =
            entries.firstOrNull { it.name == raw } ?: DOCUMENT
    }
}

@Keep
@IgnoreExtraProperties
data class CloudFile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "Untitled file",
    val mimeType: String = "text/plain",
    val kind: String = CloudFileKind.TEXT.name,
    val sizeBytes: Long = 0L,
    val preview: String = "",
    val contentText: String? = null,
    val base64Data: String? = null,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val readableSize: String
        get() = formatReadableBytes(sizeBytes)

    @get:Exclude
    val fileKind: CloudFileKind
        get() = CloudFileKind.fromRaw(kind)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val mode: String = AiMode.CHAT.name,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val text: String = "",
    val modelUsed: String? = null,
    val hasImage: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class SmartSuggestions(
    val suggestedTitle: String,
    val followUps: List<String>
)

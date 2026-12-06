package com.example.data

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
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
        description = "Everyday clarity & speed",
        badgeModelName = "Gemini 4 Hydrogen"
    ),
    REASON(
        displayName = "Deep Think",
        shortLabel = "Deep Think",
        description = "Step-by-step analysis & code",
        badgeModelName = "Gemini 4 Hydrogen • Think"
    ),
    FAST(
        displayName = "Quick",
        shortLabel = "Quick",
        description = "Ultra-fast concise replies",
        badgeModelName = "Gemini 3.5 Flash-Lite"
    ),
    CREATIVE(
        displayName = "Creative",
        shortLabel = "Creative",
        description = "Brainstorming & writing",
        badgeModelName = "Gemini 4 Hydrogen • Creative"
    ),
    IMAGE(
        displayName = "Imagine",
        shortLabel = "Imagine",
        description = "Generate & edit pictures",
        badgeModelName = "Gemini Nano Banana 2.1"
    );

    companion object {
        fun fromRaw(raw: String?): AiMode {
            return entries.firstOrNull { it.name == raw } ?: CHAT
        }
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
        get() = when {
            sizeBytes < 1024L -> "$sizeBytes B"
            sizeBytes < 1024L * 1024L -> "${sizeBytes / 1024L} KB"
            else -> String.format(java.util.Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
        }
}

data class GeneratedImageResult(
    val bitmap: Bitmap,
    val caption: String,
    val modelUsed: String
)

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

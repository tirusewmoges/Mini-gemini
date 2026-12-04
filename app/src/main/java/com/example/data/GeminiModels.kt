package com.example.data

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
    );

    companion object {
        fun fromRaw(raw: String?): AiMode {
            return entries.firstOrNull { it.name == raw } ?: CHAT
        }
    }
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

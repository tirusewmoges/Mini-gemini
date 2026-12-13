package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mini_gemini_settings"
)

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light");

    companion object {
        fun fromRaw(raw: String?): ThemePreference =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class UiScale(
    val label: String,
    val textFactor: Float,
    val spacingFactor: Float
) {
    SMALL("Small", 0.85f, 0.78f),
    NORMAL("Normal", 1.0f, 1.0f),
    BIG("Big", 1.24f, 1.22f);

    companion object {
        fun fromRaw(raw: String?): UiScale =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

enum class AccentStyle(val label: String) {
    EMBER("Ember"),
    SOLAR("Solar"),
    AURORA("Aurora"),
    EMERALD("Emerald"),
    CRIMSON("Crimson");

    companion object {
        fun fromRaw(raw: String?): AccentStyle =
            entries.firstOrNull { it.name == raw } ?: EMBER
    }
}

enum class ResponseLength(val label: String, val instructionHint: String) {
    CONCISE("Concise", "Keep answers crisp, brief, and high-signal unless the user asks for depth."),
    BALANCED("Balanced", "Provide clear, well-structured answers with practical detail."),
    DETAILED("Detailed", "Provide thorough, comprehensive explanations with examples and edge cases.");

    companion object {
        fun fromRaw(raw: String?): ResponseLength =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

data class AppSettings(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val uiScale: UiScale = UiScale.NORMAL,
    val accentStyle: AccentStyle = AccentStyle.EMBER,
    val defaultMode: AiMode = AiMode.CHAT,
    val persona: AiPersona = AiPersona.GENERAL,
    val creativity: CreativityLevel = CreativityLevel.BALANCED,
    val memoryDepth: MemoryDepth = MemoryDepth.STANDARD,
    val imageStyle: ImageStyle = ImageStyle.AUTO,
    val outputLanguage: OutputLanguage = OutputLanguage.AUTO,
    val speechSpeed: SpeechSpeed = SpeechSpeed.NORMAL,
    val aiVoice: AiVoice = AiVoice.SULAFAT,
    val showMessageStats: Boolean = true,
    val responseLength: ResponseLength = ResponseLength.BALANCED,
    val customInstructions: String = "",
    val autoFollowUps: Boolean = true,
    val autoSpeakReplies: Boolean = false,
    val assistIncludeScreenshot: Boolean = true,
    val assistIncludeScreenText: Boolean = true,
    val assistAutoSpeak: Boolean = false
)

class AppSettingsRepository(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val UI_SCALE = stringPreferencesKey("ui_scale")
        val ACCENT_STYLE = stringPreferencesKey("accent_style")
        val DEFAULT_MODE = stringPreferencesKey("default_ai_mode")
        val PERSONA = stringPreferencesKey("ai_persona")
        val CREATIVITY = stringPreferencesKey("ai_creativity")
        val MEMORY_DEPTH = stringPreferencesKey("ai_memory_depth")
        val IMAGE_STYLE = stringPreferencesKey("ai_image_style")
        val OUTPUT_LANGUAGE = stringPreferencesKey("ai_output_language")
        val SPEECH_SPEED = stringPreferencesKey("speech_speed")
        val AI_VOICE = stringPreferencesKey("ai_voice")
        val SHOW_MESSAGE_STATS = booleanPreferencesKey("show_message_stats")
        val RESPONSE_LENGTH = stringPreferencesKey("response_length")
        val CUSTOM_INSTRUCTIONS = stringPreferencesKey("custom_instructions")
        val AUTO_FOLLOW_UPS = booleanPreferencesKey("auto_follow_ups")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val ASSIST_INCLUDE_SCREENSHOT = booleanPreferencesKey("assist_include_screenshot")
        val ASSIST_INCLUDE_SCREEN_TEXT = booleanPreferencesKey("assist_include_screen_text")
        val ASSIST_AUTO_SPEAK = booleanPreferencesKey("assist_auto_speak")
    }

    val settingsFlow: Flow<AppSettings> = appContext.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AppSettings(
                theme = ThemePreference.fromRaw(prefs[Keys.THEME]),
                uiScale = UiScale.fromRaw(prefs[Keys.UI_SCALE]),
                accentStyle = AccentStyle.fromRaw(prefs[Keys.ACCENT_STYLE]),
                defaultMode = AiMode.fromRaw(prefs[Keys.DEFAULT_MODE]),
                persona = AiPersona.fromRaw(prefs[Keys.PERSONA]),
                creativity = CreativityLevel.fromRaw(prefs[Keys.CREATIVITY]),
                memoryDepth = MemoryDepth.fromRaw(prefs[Keys.MEMORY_DEPTH]),
                imageStyle = ImageStyle.fromRaw(prefs[Keys.IMAGE_STYLE]),
                outputLanguage = OutputLanguage.fromRaw(prefs[Keys.OUTPUT_LANGUAGE]),
                speechSpeed = SpeechSpeed.fromRaw(prefs[Keys.SPEECH_SPEED]),
                aiVoice = AiVoice.fromRaw(prefs[Keys.AI_VOICE]),
                showMessageStats = prefs[Keys.SHOW_MESSAGE_STATS] ?: true,
                responseLength = ResponseLength.fromRaw(prefs[Keys.RESPONSE_LENGTH]),
                customInstructions = prefs[Keys.CUSTOM_INSTRUCTIONS].orEmpty(),
                autoFollowUps = prefs[Keys.AUTO_FOLLOW_UPS] ?: true,
                autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: false,
                assistIncludeScreenshot = prefs[Keys.ASSIST_INCLUDE_SCREENSHOT] ?: true,
                assistIncludeScreenText = prefs[Keys.ASSIST_INCLUDE_SCREEN_TEXT] ?: true,
                assistAutoSpeak = prefs[Keys.ASSIST_AUTO_SPEAK] ?: false
            )
        }

    suspend fun setTheme(theme: ThemePreference) {
        appContext.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setUiScale(scale: UiScale) {
        appContext.dataStore.edit { it[Keys.UI_SCALE] = scale.name }
    }

    suspend fun setAccentStyle(accent: AccentStyle) {
        appContext.dataStore.edit { it[Keys.ACCENT_STYLE] = accent.name }
    }

    suspend fun setDefaultMode(mode: AiMode) {
        appContext.dataStore.edit { it[Keys.DEFAULT_MODE] = mode.name }
    }

    suspend fun setPersona(persona: AiPersona) {
        appContext.dataStore.edit { it[Keys.PERSONA] = persona.name }
    }

    suspend fun setCreativity(level: CreativityLevel) {
        appContext.dataStore.edit { it[Keys.CREATIVITY] = level.name }
    }

    suspend fun setMemoryDepth(depth: MemoryDepth) {
        appContext.dataStore.edit { it[Keys.MEMORY_DEPTH] = depth.name }
    }

    suspend fun setImageStyle(style: ImageStyle) {
        appContext.dataStore.edit { it[Keys.IMAGE_STYLE] = style.name }
    }

    suspend fun setOutputLanguage(language: OutputLanguage) {
        appContext.dataStore.edit { it[Keys.OUTPUT_LANGUAGE] = language.name }
    }

    suspend fun setSpeechSpeed(speed: SpeechSpeed) {
        appContext.dataStore.edit { it[Keys.SPEECH_SPEED] = speed.name }
    }

    suspend fun setAiVoice(voice: AiVoice) {
        appContext.dataStore.edit { it[Keys.AI_VOICE] = voice.name }
    }

    suspend fun setShowMessageStats(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.SHOW_MESSAGE_STATS] = enabled }
    }

    suspend fun setResponseLength(length: ResponseLength) {
        appContext.dataStore.edit { it[Keys.RESPONSE_LENGTH] = length.name }
    }

    suspend fun setCustomInstructions(instructions: String) {
        appContext.dataStore.edit {
            it[Keys.CUSTOM_INSTRUCTIONS] = instructions.trim().take(500)
        }
    }

    suspend fun setAutoFollowUps(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.AUTO_FOLLOW_UPS] = enabled }
    }

    suspend fun setAutoSpeakReplies(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.AUTO_SPEAK_REPLIES] = enabled }
    }

    suspend fun setAssistIncludeScreenshot(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.ASSIST_INCLUDE_SCREENSHOT] = enabled }
    }

    suspend fun setAssistIncludeScreenText(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.ASSIST_INCLUDE_SCREEN_TEXT] = enabled }
    }

    suspend fun setAssistAutoSpeak(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.ASSIST_AUTO_SPEAK] = enabled }
    }
}

package com.example.assist

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Lightweight RecognitionService companion declared in voice_interaction_service.xml
 * so Android 7-16 recognizes Mini Gemini cleanly as a selectable Digital Assistant App.
 * Actual voice input inside Mini Gemini uses in-app microphone capture + Gemini multimodal audio.
 */
class MiniGeminiRecognitionService : RecognitionService() {

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        try {
            listener?.error(SpeechRecognizer.ERROR_CLIENT)
        } catch (_: Exception) {
        }
    }

    override fun onCancel(listener: Callback?) = Unit

    override fun onStopListening(listener: Callback?) {
        try {
            listener?.endOfSpeech()
        } catch (_: Exception) {
        }
    }
}

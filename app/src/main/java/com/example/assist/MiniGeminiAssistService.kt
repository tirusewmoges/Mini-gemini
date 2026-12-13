package com.example.assist

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.util.Log
import com.example.auth.configureAppCheck

private const val TAG = "MiniGeminiAssistSvc"

class MiniGeminiAssistService : VoiceInteractionService() {

    override fun onReady() {
        super.onReady()
        try {
            configureAppCheck(applicationContext, null)
        } catch (e: Exception) {
            Log.w(TAG, "Deferred App Check init warning in AssistService", e)
        }
        Log.d(TAG, "MiniGeminiAssistService ready for long-press Home / assist triggers.")
    }

    override fun onLaunchVoiceAssistFromKeyguard() {
        super.onLaunchVoiceAssistFromKeyguard()
        try {
            showSession(
                Bundle(),
                VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not open assist session from keyguard", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return super.onStartCommand(intent, flags, startId)
    }
}

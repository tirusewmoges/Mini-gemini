package com.example.assist

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

object AssistLaunchContracts {
    const val EXTRA_OPEN_CONVERSATION_ID = "extra_open_conversation_id"
    const val EXTRA_OPEN_CLOUD_FILES = "extra_open_cloud_files"
    const val EXTRA_REQUEST_MIC_PERMISSION = "extra_request_mic_permission"
}

data class AssistantRoleStatus(
    val isDefaultAssistant: Boolean,
    val canRequestRolePopup: Boolean,
    val activeComponentLabel: String?
)

object AssistRoleHelper {

    fun getStatus(context: Context): AssistantRoleStatus {
        val pkg = context.packageName
        var isHeld = false
        var canRequestRole = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null) {
                canRequestRole = roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)
                isHeld = roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }
        }

        val activeAssistant = readSecureSetting(context, "assistant")
        val activeVoiceService = readSecureSetting(context, "voice_interaction_service")

        val matchedPackage = listOfNotNull(activeAssistant, activeVoiceService).any { raw ->
            val component = ComponentName.unflattenFromString(raw)
            component?.packageName == pkg || raw.startsWith("$pkg/")
        }

        val activeLabel = activeAssistant ?: activeVoiceService

        return AssistantRoleStatus(
            isDefaultAssistant = isHeld || matchedPackage,
            canRequestRolePopup = canRequestRole,
            activeComponentLabel = activeLabel
        )
    }

    fun createRequestDefaultAssistantIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
            }
        }
        return createAssistantSettingsIntent()
    }

    fun createAssistantSettingsIntent(): Intent =
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    private fun readSecureSetting(context: Context, key: String): String? =
        try {
            Settings.Secure.getString(context.contentResolver, key)
        } catch (_: Exception) {
            null
        }
}

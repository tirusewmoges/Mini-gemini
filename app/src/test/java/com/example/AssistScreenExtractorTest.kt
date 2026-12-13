package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.assist.AssistLaunchContracts
import com.example.assist.AssistRoleHelper
import com.example.assist.AssistScreenExtractor
import com.example.assist.ExtractedScreenContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AssistScreenExtractorTest {

    @Test
    fun `prompt context summary includes app, url, and screen text when enabled`() {
        val ctx = ExtractedScreenContext(
            appPackage = "com.example.browser",
            appLabel = "Browser",
            activityName = "MainActivity",
            webUrl = "https://example.org/article",
            screenTexts = listOf("Headline", "Body paragraph"),
            joinedScreenText = "Headline\nBody paragraph",
            assistReceived = true
        )

        val full = ctx.buildPromptContextSummary(includeScreenText = true)
        assertTrue(full.contains("Active app: Browser (com.example.browser)"))
        assertTrue(full.contains("Current URL: https://example.org/article"))
        assertTrue(full.contains("Headline"))
        assertTrue(full.contains("Body paragraph"))

        val withoutText = ctx.buildPromptContextSummary(includeScreenText = false)
        assertTrue(withoutText.contains("Active app: Browser"))
        assertFalse(withoutText.contains("Body paragraph"))
    }

    @Test
    fun `prepareScreenshot scales oversized bitmaps proportionally`() {
        val large = Bitmap.createBitmap(2880, 1440, Bitmap.Config.ARGB_8888)
        val scaled = AssistScreenExtractor.prepareScreenshot(large)
        assertNotNull(scaled)
        assertEquals(1440, scaled!!.width)
        assertEquals(720, scaled.height)
    }

    @Test
    fun `assist settings intent targets voice input settings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val status = AssistRoleHelper.getStatus(context)
        assertFalse(status.isDefaultAssistant)
        val settingsIntent = AssistRoleHelper.createAssistantSettingsIntent()
        assertEquals(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS, settingsIntent.action)
        assertEquals("extra_open_conversation_id", AssistLaunchContracts.EXTRA_OPEN_CONVERSATION_ID)
    }
}

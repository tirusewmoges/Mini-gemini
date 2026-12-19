package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.assist.AssistOverlayState
import com.example.data.ChatPdfExporter
import com.example.data.GeminiAiService
import com.example.data.MediaStorageHelper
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
class ChatAndErrorEnhancementsTest {

    @Test
    fun `formatFriendlyAiErrorMessage condenses nano banana free tier limit zero dump`() {
        val raw = """
            You exceeded your current quota, please check your plan and billing details. For more information on this error, head to: https://aistudio.google.com/docs/rate-limits. To monitor your current usage, head to: https://ai.dev/rate-limit.
            * Quota exceeded for metric: generativelanguage.googleapis.com/generate_content_free_tier_input_token_count, limit: 0, model: gemini-nano-banana-2.1, description: Generate content input tokens per minute limit exceeded on Free Tier.
            * Quota exceeded for metric: generativelanguage.googleapis.com/generate_content_free_tier_requests, limit: 0, model: gemini-nano-banana-2.1, description: Generate content requests per day limit exceeded on Free Tier.
            Please retry in 22h45m50.697053209s.
        """.trimIndent()

        val formatted = GeminiAiService.formatFriendlyAiErrorMessage(raw, "Fallback")
        assertTrue(formatted.contains("Blaze", ignoreCase = true))
        assertTrue(formatted.contains("Chat mode", ignoreCase = true))
        assertFalse(formatted.contains("generativelanguage.googleapis.com"))
        assertFalse(formatted.contains("https://"))
        assertTrue(formatted.length < 220)
    }

    @Test
    fun `formatFriendlyAiErrorMessage includes retry duration for standard quota errors`() {
        val raw = "Quota exceeded for requests per minute. Please retry in 1h20m15.2s."
        val formatted = GeminiAiService.formatFriendlyAiErrorMessage(raw, "Fallback")
        assertTrue(formatted.contains("1h 20m"))
        assertTrue(formatted.contains("quota", ignoreCase = true))
    }

    @Test
    fun `createCameraCaptureUri returns fileprovider uri and creates backing file`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pair = MediaStorageHelper.createCameraCaptureUri(context)
        assertNotNull(pair)
        val (uri, file) = pair!!
        assertEquals("content", uri.scheme)
        assertTrue(uri.authority.orEmpty().endsWith(".fileprovider"))
        assertTrue(file.exists())
        file.delete()
    }

    @Test
    fun `assist overlay state exposes auto-save history tracking defaults`() {
        val state = AssistOverlayState()
        assertFalse(state.savedToHistory)
        assertFalse(state.isSavingHistory)
        val saved = state.copy(savedToHistory = true)
        assertTrue(saved.savedToHistory)
    }

    @Test
    fun `saveChatBitmapLocally and loadChatBitmapLocally roundtrip for assist and pdf export`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(200, 100, 50))
        }
        MediaStorageHelper.saveChatBitmapLocally(context, "assist_msg_test", original)
        val loaded = MediaStorageHelper.loadChatBitmapLocally(context, "assist_msg_test")
        assertNotNull(loaded)
        assertEquals(64, loaded!!.width)
        assertEquals(48, loaded.height)
    }

    @Test
    fun `normalizeMarkdownForPdf strips markdown markers and preserves Amharic`() {
        val raw = "# Title\n\nThis is **bold** with `code`, አማርኛ ሰላም, and [link](https://example.com)."
        val normalized = ChatPdfExporter.normalizeMarkdownForPdf(raw)
        assertTrue(normalized.contains("Title"))
        assertTrue(normalized.contains("bold"))
        assertTrue(normalized.contains("code"))
        assertTrue(normalized.contains("አማርኛ ሰላም"))
        assertTrue(normalized.contains("link (https://example.com)"))
        assertFalse(normalized.contains("**"))
        assertFalse(normalized.contains("`"))
    }
}

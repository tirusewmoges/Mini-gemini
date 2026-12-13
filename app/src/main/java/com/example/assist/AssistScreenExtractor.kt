package com.example.assist

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.text.InputType
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_EXTRACTED_BLOCKS = 180
private const val MAX_JOINED_TEXT_CHARS = 6_000
private const val MAX_SCREENSHOT_DIMENSION_PX = 1_440

data class ExtractedScreenContext(
    val appPackage: String? = null,
    val appLabel: String? = null,
    val activityName: String? = null,
    val webUrl: String? = null,
    val webDomain: String? = null,
    val structuredSummary: String? = null,
    val screenTexts: List<String> = emptyList(),
    val joinedScreenText: String = "",
    val screenshot: Bitmap? = null,
    val assistReceived: Boolean = false,
    val screenshotReceived: Boolean = false,
    val capturedAtMs: Long = System.currentTimeMillis()
) {
    val hasAnyText: Boolean get() = joinedScreenText.isNotBlank() || !webUrl.isNullOrBlank()
    val hasVisual: Boolean get() = screenshot != null

    fun buildPromptContextSummary(
        includeScreenText: Boolean = true
    ): String = buildString {
        if (!appLabel.isNullOrBlank()) {
            appendLine("Active app: $appLabel${appPackage?.let { " ($it)" }.orEmpty()}")
        } else if (!appPackage.isNullOrBlank()) {
            appendLine("Active package: $appPackage")
        }
        if (!activityName.isNullOrBlank()) {
            appendLine("Screen/Activity: $activityName")
        }
        if (!webUrl.isNullOrBlank()) {
            appendLine("Current URL: $webUrl")
        } else if (!webDomain.isNullOrBlank()) {
            appendLine("Web domain: $webDomain")
        }
        if (!structuredSummary.isNullOrBlank()) {
            appendLine("Structured metadata: ${structuredSummary.take(800)}")
        }
        if (includeScreenText && joinedScreenText.isNotBlank()) {
            appendLine()
            appendLine("Visible text captured from the user's screen:")
            appendLine("```")
            appendLine(joinedScreenText)
            appendLine("```")
        }
    }.trim()
}

object AssistScreenExtractor {

    fun extract(
        context: Context,
        assistData: Bundle?,
        structure: AssistStructure?,
        content: AssistContent?,
        existingScreenshot: Bitmap? = null
    ): ExtractedScreenContext {
        val seen = LinkedHashSet<String>()
        val orderedTexts = mutableListOf<String>()
        var detectedDomain: String? = null

        fun addSnippet(raw: CharSequence?) {
            if (orderedTexts.size >= MAX_EXTRACTED_BLOCKS) return
            val cleaned = raw?.toString()
                ?.replace(Regex("[\\r\\t]+"), " ")
                ?.replace(Regex(" {2,}"), " ")
                ?.trim()
                .orEmpty()
            if (cleaned.length < 2) return
            if (seen.add(cleaned)) {
                orderedTexts.add(cleaned)
            }
        }

        if (structure != null) {
            val windowCount = structure.windowNodeCount
            for (w in 0 until windowCount) {
                val windowNode = structure.getWindowNodeAt(w)
                val root = windowNode.rootViewNode ?: continue
                walkViewNode(
                    node = root,
                    onText = ::addSnippet,
                    onDomain = { domain ->
                        if (detectedDomain == null && !domain.isNullOrBlank()) {
                            detectedDomain = domain
                        }
                    }
                )
            }
        }

        // Also inspect AssistContent clipData / structuredData / webUri
        content?.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                val item = clip.getItemAt(i)
                addSnippet(item.text)
            }
        }

        val bundleText = assistData?.getCharSequence(Intent.EXTRA_TEXT)
        addSnippet(bundleText)

        val pkgName = structure?.activityComponent?.packageName
            ?: assistData?.getString(Intent.EXTRA_ASSIST_PACKAGE)
            ?: content?.intent?.`package`
            ?: content?.intent?.component?.packageName

        val activityShort = structure?.activityComponent?.shortClassName
            ?.substringAfterLast('.')

        val appLabel = pkgName?.let { resolveAppLabel(context, it) }

        val webUriStr = content?.webUri?.toString()?.takeIf { it.isNotBlank() }
        val structured = content?.structuredData?.takeIf { it.isNotBlank() }

        val joined = buildString {
            for (line in orderedTexts) {
                if (length + line.length + 1 > MAX_JOINED_TEXT_CHARS) break
                if (isNotEmpty()) append('\n')
                append(line)
            }
        }

        return ExtractedScreenContext(
            appPackage = pkgName,
            appLabel = appLabel,
            activityName = activityShort,
            webUrl = webUriStr,
            webDomain = detectedDomain,
            structuredSummary = structured,
            screenTexts = orderedTexts,
            joinedScreenText = joined,
            screenshot = existingScreenshot,
            assistReceived = true,
            screenshotReceived = existingScreenshot != null,
            capturedAtMs = System.currentTimeMillis()
        )
    }

    fun prepareScreenshot(bitmap: Bitmap?): Bitmap? {
        bitmap ?: return null
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= MAX_SCREENSHOT_DIMENSION_PX) {
            return bitmap
        }
        val scale = MAX_SCREENSHOT_DIMENSION_PX.toFloat() / maxSide.toFloat()
        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return try {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } catch (_: OutOfMemoryError) {
            bitmap
        }
    }

    private fun walkViewNode(
        node: AssistStructure.ViewNode,
        onText: (CharSequence?) -> Unit,
        onDomain: (String?) -> Unit
    ) {
        if (node.visibility != View.VISIBLE) return
        if (node.isAssistBlocked) return

        val isPasswordField = isPasswordInputType(node.inputType)
        if (!isPasswordField) {
            val domain = node.webDomain
            if (!domain.isNullOrBlank()) {
                onDomain(domain)
            }

            val text = node.text
            val hint = node.hint
            val desc = node.contentDescription

            if (!text.isNullOrBlank()) {
                onText(text)
            } else if (!desc.isNullOrBlank()) {
                onText(desc)
            } else if (!hint.isNullOrBlank()) {
                onText(hint)
            }
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            val child = node.getChildAt(i) ?: continue
            walkViewNode(child, onText, onDomain)
        }
    }

    private fun isPasswordInputType(inputType: Int): Boolean {
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (klass) {
            InputType.TYPE_CLASS_TEXT ->
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER ->
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    private fun resolveAppLabel(context: Context, packageName: String): String? {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            pm.getApplicationLabel(appInfo).toString().takeIf { it.isNotBlank() }
        } catch (_: NoSuchMethodError) {
            try {
                @Suppress("DEPRECATION")
                val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(appInfo).toString().takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}

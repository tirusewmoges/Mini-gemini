package com.example.assist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OutputLanguage
import com.example.ui.RichMessageText
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalUiScale

private data class AssistQuickAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val promptForLanguage: (OutputLanguage) -> String
)

private val QUICK_ASSIST_ACTIONS = listOf(
    AssistQuickAction(
        id = "summarize",
        label = "Summarize",
        icon = AppIcons.AutoAwesome,
        promptForLanguage = {
            "Summarize what is currently on my screen in crisp key takeaways and highlight the most important details."
        }
    ),
    AssistQuickAction(
        id = "translate",
        label = "Translate",
        icon = AppIcons.Translate,
        promptForLanguage = { lang ->
            val target = if (lang == OutputLanguage.AUTO) {
                "Amharic (አማርኛ) if the screen is in English, or clear English if the screen is in Amharic / Afaan Oromoo / Tigrinya / another language"
            } else {
                lang.label
            }
            "Translate all readable text visible on my screen accurately into $target. Keep the layout clear and natural."
        }
    ),
    AssistQuickAction(
        id = "explain",
        label = "Explain Screen",
        icon = AppIcons.Psychology,
        promptForLanguage = {
            "Explain clearly what is shown on this screen, what any unfamiliar terms or controls mean, and what I can do next."
        }
    ),
    AssistQuickAction(
        id = "extract",
        label = "Extract Info",
        icon = AppIcons.TextFields,
        promptForLanguage = {
            "Extract all key structured information from this screen (names, dates, phone numbers, prices, emails, links, codes, or action items)."
        }
    ),
    AssistQuickAction(
        id = "solve",
        label = "Solve / Debug",
        icon = AppIcons.Code,
        promptForLanguage = {
            "If there is a question, math problem, quiz, or code/app error on this screen, solve or debug it step-by-step with the exact answer."
        }
    ),
    AssistQuickAction(
        id = "reply",
        label = "Draft Reply",
        icon = AppIcons.EditNote,
        promptForLanguage = {
            "Look at the conversation, post, or email on my screen and draft 3 natural replies (short, polite, and detailed)."
        }
    )
)

@Composable
fun AssistOverlayUi(
    state: AssistOverlayState,
    onDismiss: () -> Unit,
    onPromptChange: (String) -> Unit,
    onToggleScreenshot: () -> Unit,
    onToggleScreenText: () -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onSelectLanguage: (OutputLanguage) -> Unit,
    onToggleTextInspector: () -> Unit,
    onToggleScreenshotZoom: (Boolean) -> Unit,
    onAskPrompt: (String) -> Unit,
    onStopGenerating: () -> Unit,
    onStartVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onTranscribeVoice: () -> Unit,
    onSendVoice: () -> Unit,
    onSpeakAnswer: () -> Unit,
    onSaveScreenToCloud: () -> Unit,
    onSaveAnswerNoteToCloud: () -> Unit,
    onContinueInApp: () -> Unit,
    onOpenFullApp: () -> Unit,
    onOpenAssistSettings: () -> Unit,
    onClearStatus: () -> Unit,
    onDismissError: () -> Unit
) {
    val uiScale = LocalUiScale.current
    val spacing = uiScale.spacingFactor
    val clipboard = LocalClipboardManager.current
    val screen = state.screenContext

    val quickLanguages = remember {
        listOf(
            OutputLanguage.AUTO,
            OutputLanguage.AMHARIC,
            OutputLanguage.OROMO,
            OutputLanguage.TIGRINYA,
            OutputLanguage.SWAHILI,
            OutputLanguage.ARABIC,
            OutputLanguage.ENGLISH
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.44f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .statusBarsPadding()
                .padding(top = 36.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 8.dp,
            shadowElevation = 18.dp,
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                    )
                )
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = (14f * spacing).dp, vertical = (12f * spacing).dp),
                verticalArrangement = Arrangement.spacedBy((10f * spacing).dp)
            ) {
                // Drag handle & Top header
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_mini_gemini_warm_logo_1796764900192),
                        contentDescription = "Mini Gemini Assist",
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mini Gemini Assist",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sourceLabel = buildString {
                            append(screen.appLabel ?: screen.appPackage ?: "Screen Ready")
                            if (!screen.webDomain.isNullOrBlank()) {
                                append(" • ")
                                append(screen.webDomain)
                            }
                        }
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onToggleAutoSpeak,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("assist_autospeak_toggle")
                    ) {
                        Icon(
                            imageVector = AppIcons.RecordVoiceOver,
                            contentDescription = "Toggle auto speak",
                            tint = if (state.autoSpeakAnswer) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    IconButton(
                        onClick = onOpenFullApp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("assist_open_app_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.OpenInNew,
                            contentDescription = "Open Mini Gemini app",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("assist_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close assistant",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Screen Vision + Extracted Text Status Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val shot = screen.screenshot
                            if (shot != null) {
                                Image(
                                    bitmap = shot.asImageBitmap(),
                                    contentDescription = "Captured screen preview",
                                    modifier = Modifier
                                        .size(width = 48.dp, height = 74.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onToggleScreenshotZoom(true) },
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ScreenAssist,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = when {
                                        screen.hasVisual && screen.hasAnyText ->
                                            "Screen Vision + ${screen.screenTexts.size} text blocks captured"
                                        screen.hasVisual ->
                                            "Screen image captured (tap thumbnail to zoom)"
                                        screen.hasAnyText ->
                                            "${screen.screenTexts.size} screen text blocks captured"
                                        screen.assistReceived ->
                                            "Screen protected or Screen Access turned off in Android settings"
                                        else ->
                                            "Reading active screen context…"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (!screen.webUrl.isNullOrBlank()) {
                                    Text(
                                        text = screen.webUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else if (screen.screenTexts.isNotEmpty()) {
                                    Text(
                                        text = screen.screenTexts.take(3).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = state.includeScreenshot && screen.hasVisual,
                                onClick = onToggleScreenshot,
                                enabled = screen.hasVisual,
                                label = { Text("Screen Image", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (state.includeScreenshot && screen.hasVisual) {
                                            Icons.Rounded.Check
                                        } else {
                                            AppIcons.Visibility
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                            FilterChip(
                                selected = state.includeScreenText && screen.hasAnyText,
                                onClick = onToggleScreenText,
                                enabled = screen.hasAnyText,
                                label = {
                                    Text(
                                        "Screen Text (${screen.screenTexts.size})",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = AppIcons.TextFields,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                            if (screen.screenTexts.isNotEmpty()) {
                                AssistChip(
                                    onClick = onToggleTextInspector,
                                    label = {
                                        Text(
                                            if (state.showTextInspector) "Hide Texts" else "Grab Texts",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = AppIcons.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                            if (screen.hasVisual || screen.hasAnyText) {
                                AssistChip(
                                    onClick = onSaveScreenToCloud,
                                    enabled = !state.isSavingCloud,
                                    label = {
                                        Text(
                                            if (state.isSavingCloud) "Saving…" else "Save Screen",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = AppIcons.CloudUpload,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                            if (!screen.hasVisual && !screen.hasAnyText && screen.assistReceived) {
                                AssistChip(
                                    onClick = onOpenAssistSettings,
                                    label = { Text("Enable Screen Access", style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = AppIcons.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Expandable Screen Text Grabber & Picker
                AnimatedVisibility(visible = state.showTextInspector && screen.screenTexts.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Tap any screen text to insert or copy",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(screen.joinedScreenText))
                                    }
                                ) {
                                    Text("Copy All")
                                }
                            }
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(screen.screenTexts.take(40)) { snippet ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                clipboard.setText(AnnotatedString(snippet))
                                                val nextDraft = if (state.promptDraft.isBlank()) {
                                                    "Explain or translate: \"$snippet\""
                                                } else {
                                                    "${state.promptDraft} $snippet"
                                                }
                                                onPromptChange(nextDraft)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = snippet,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = AppIcons.ContentCopy,
                                                contentDescription = "Copy text",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Target Language Bar (Match, Amharic, Oromoo, Tigrinya, Swahili, Arabic, English)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickLanguages.forEach { lang ->
                        FilterChip(
                            selected = state.targetLanguage == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = {
                                Text(
                                    text = lang.label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                // 1-Tap Smart Assist Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QUICK_ASSIST_ACTIONS.forEach { action ->
                        AssistChip(
                            onClick = {
                                onAskPrompt(action.promptForLanguage(state.targetLanguage))
                            },
                            enabled = !state.isGenerating,
                            modifier = Modifier.testTag("assist_action_${action.id}"),
                            leadingIcon = {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            label = {
                                Text(
                                    text = action.label,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }

                // Notice or Error Banner
                AnimatedVisibility(visible = state.statusNotice != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = state.statusNotice.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onClearStatus,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = state.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissError,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Live AI Answer Area
                AnimatedVisibility(visible = state.isGenerating || state.answerText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = state.modelUsed?.ifBlank { "Gemini 4 Hydrogen" } ?: "Reading screen…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                when {
                                    state.isGenerating -> CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp
                                    )
                                    state.isSavingHistory -> Text(
                                        text = "Saving to history…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    state.savedToHistory -> Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Saved to history",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                if (state.answerText.isBlank() && state.isGenerating) {
                                    Text(
                                        text = "Analyzing what is on your screen…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    RichMessageText(
                                        markdown = state.answerText,
                                        textColor = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            if (!state.isGenerating && state.answerText.isNotBlank()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AssistChip(
                                        onClick = onSpeakAnswer,
                                        leadingIcon = {
                                            if (state.isSynthesizingSpeech) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = if (state.isSpeaking) AppIcons.StopCircle else AppIcons.VolumeUp,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        },
                                        label = {
                                            Text(
                                                if (state.isSpeaking) "Stop" else "Speak AI",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    )
                                    AssistChip(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(state.answerText))
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = AppIcons.ContentCopy,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        label = { Text("Copy", style = MaterialTheme.typography.labelSmall) }
                                    )
                                    if (state.isSignedIn) {
                                        AssistChip(
                                            onClick = onSaveAnswerNoteToCloud,
                                            enabled = !state.isSavingCloud,
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = AppIcons.CloudUpload,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            },
                                            label = { Text("Save Note", style = MaterialTheme.typography.labelSmall) }
                                        )
                                        AssistChip(
                                            onClick = onContinueInApp,
                                            enabled = !state.isOpeningInApp,
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = AppIcons.OpenInNew,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    if (state.isOpeningInApp) "Opening…" else "Continue in App",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Voice Recording Bar OR Text Composer Bar
                if (state.isRecordingVoice || state.isTranscribingVoice) {
                    AssistVoiceRecorderBar(
                        isTranscribing = state.isTranscribingVoice,
                        seconds = state.voiceSeconds,
                        amplitude = state.voiceAmplitude,
                        onCancel = onCancelVoice,
                        onTranscribe = onTranscribeVoice,
                        onSend = onSendVoice
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextField(
                                value = state.promptDraft,
                                onValueChange = onPromptChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("assist_prompt_input"),
                                placeholder = {
                                    Text(
                                        text = "Ask Mini Gemini about this screen…",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                maxLines = 3,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    disabledContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                )
                            )

                            IconButton(
                                onClick = onStartVoice,
                                enabled = !state.isGenerating,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("assist_voice_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Mic,
                                    contentDescription = "Ask with voice",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (state.isGenerating) {
                                IconButton(
                                    onClick = onStopGenerating,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = AppIcons.StopCircle,
                                        contentDescription = "Stop generating",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            } else {
                                val canSend = state.promptDraft.isNotBlank() ||
                                    screen.hasVisual || screen.hasAnyText
                                IconButton(
                                    onClick = { onAskPrompt(state.promptDraft) },
                                    enabled = canSend,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("assist_send_button")
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (canSend) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                                contentDescription = "Ask Mini Gemini",
                                                tint = if (canSend) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!state.isSignedIn) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sign in inside Mini Gemini to save captures to Cloud & history.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenFullApp) {
                            Text("Sign In")
                        }
                    }
                }
            }
        }

        // Full-screen captured screenshot preview modal inside the overlay
        val zoomShot = screen.screenshot
        if (state.showScreenshotZoom && zoomShot != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .clickable { onToggleScreenshotZoom(false) }
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        bitmap = zoomShot.asImageBitmap(),
                        contentDescription = "Full captured screen preview",
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp)),
                        contentScale = ContentScale.Fit
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { onToggleScreenshotZoom(false) }) {
                            Text("Close Preview", color = Color.White)
                        }
                        Button(
                            onClick = {
                                onToggleScreenshotZoom(false)
                                onSaveScreenToCloud()
                            }
                        ) {
                            Text("Save to Cloud")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistVoiceRecorderBar(
    isTranscribing: Boolean,
    seconds: Int,
    amplitude: Float,
    onCancel: () -> Unit,
    onTranscribe: () -> Unit,
    onSend: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "assistVoicePulse")
    val anim by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isTranscribing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = "Transcribing voice…",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Icon(
                    imageVector = AppIcons.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = anim),
                    modifier = Modifier.size((18f + 6f * amplitude).dp)
                )
                val mins = seconds / 60
                val secs = seconds % 60
                Text(
                    text = String.format(java.util.Locale.US, "Listening %d:%02d", mins, secs),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onCancel) { Text("Cancel") }
                OutlinedButton(onClick = onTranscribe) { Text("Text") }
                Button(onClick = onSend) { Text("Ask") }
            }
        }
    }
}

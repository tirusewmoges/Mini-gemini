package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AiMode
import com.example.data.AttachedFileData
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalUiScale

@Composable
fun ChatComposerDock(
    promptDraft: String,
    composerState: ChatComposerState,
    onPromptChange: (String) -> Unit,
    onSelectMode: (AiMode) -> Unit,
    onOpenCloudFiles: () -> Unit,
    onOpenPromptToolkit: () -> Unit,
    onOpenAiOptions: () -> Unit,
    onEnhancePrompt: () -> Unit,
    onPickImage: () -> Unit,
    onCapturePhoto: () -> Unit,
    onPickFile: () -> Unit,
    onStartVoiceRecording: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onTranscribeVoiceRecording: () -> Unit,
    onSendVoiceRecording: () -> Unit,
    onClearImage: () -> Unit,
    onClearFile: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    val uiScale = LocalUiScale.current
    val spacingFactor = uiScale.spacingFactor
    val actionVisualSize = (38f * spacingFactor.coerceIn(0.88f, 1.2f)).dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 780.dp)
                .padding(
                    horizontal = (12f * spacingFactor).dp,
                    vertical = (8f * spacingFactor).dp
                ),
            verticalArrangement = Arrangement.spacedBy((6f * spacingFactor).dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiMode.entries.forEach { mode ->
                    val selected = mode == composerState.selectedMode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        label = {
                            Text(
                                text = mode.shortLabel,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = iconForMode(mode),
                                contentDescription = null,
                                modifier = Modifier.size((15f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                            )
                        }
                    )
                }

                AssistChip(
                    onClick = onOpenCloudFiles,
                    enabled = !composerState.isGenerating,
                    modifier = Modifier.testTag("cloud_files_chip"),
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size((15f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Cloud Files",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )

                AssistChip(
                    onClick = onOpenPromptToolkit,
                    enabled = !composerState.isGenerating,
                    modifier = Modifier.testTag("prompt_toolkit_chip"),
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.Widgets,
                            contentDescription = null,
                            modifier = Modifier.size((15f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Prompts",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )

                AssistChip(
                    onClick = onOpenAiOptions,
                    enabled = !composerState.isGenerating,
                    modifier = Modifier.testTag("ai_options_chip"),
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.Tune,
                            contentDescription = null,
                            modifier = Modifier.size((15f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Options",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )

                if (promptDraft.isNotBlank() && !composerState.isGenerating) {
                    AssistChip(
                        onClick = onEnhancePrompt,
                        enabled = !composerState.isEnhancingPrompt,
                        modifier = Modifier.testTag("enhance_prompt_chip"),
                        leadingIcon = {
                            if (composerState.isEnhancingPrompt) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = AppIcons.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size((15f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                                )
                            }
                        },
                        label = {
                            Text(
                                text = if (composerState.isEnhancingPrompt) "Enhancing…" else "Enhance",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }

                if (promptDraft.isNotBlank() &&
                    !composerState.isGenerating &&
                    composerState.selectedMode != AiMode.IMAGE
                ) {
                    val quickTransforms = listOf(
                        "Summarize" to "Summarize this clearly with key takeaways:\n\n",
                        "Explain Simply" to "Explain this in simple terms with an everyday analogy:\n\n",
                        "Fix & Improve" to "Review, improve, and fix any issues in this:\n\n"
                    )
                    quickTransforms.forEach { (label, prefix) ->
                        AssistChip(
                            onClick = {
                                if (!promptDraft.startsWith(prefix)) {
                                    onPromptChange("$prefix$promptDraft")
                                }
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = composerState.attachedImage != null || composerState.attachedFile != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    composerState.attachedImage?.let { bitmap ->
                        Box(modifier = Modifier.padding(top = 2.dp)) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Selected image preview",
                                modifier = Modifier
                                    .size((72f * spacingFactor.coerceIn(0.85f, 1.25f)).dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onClearImage),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                shape = CircleShape
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.remove_image),
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    composerState.attachedFile?.let { file ->
                        AttachedFileChip(
                            file = file,
                            onRemove = onClearFile
                        )
                    }
                }
            }

            if (composerState.isRecordingVoice) {
                InAppVoiceRecorderBar(
                    seconds = composerState.voiceSeconds,
                    amplitude = composerState.voiceAmplitude,
                    onCancel = onCancelVoiceRecording,
                    onTranscribe = onTranscribeVoiceRecording,
                    onSendVoice = onSendVoiceRecording
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        IconButton(
                            onClick = onPickImage,
                            enabled = !composerState.isGenerating && !composerState.isTranscribingVoice,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("attach_image_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.attach_image),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size((20f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                            )
                        }

                        IconButton(
                            onClick = onCapturePhoto,
                            enabled = !composerState.isGenerating && !composerState.isTranscribingVoice,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("capture_camera_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.PhotoCamera,
                                contentDescription = stringResource(R.string.capture_photo),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size((20f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                            )
                        }

                        IconButton(
                            onClick = onPickFile,
                            enabled = !composerState.isGenerating && !composerState.isTranscribingVoice,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("attach_file_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.AttachFile,
                                contentDescription = stringResource(R.string.attach_file),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size((20f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                            )
                        }

                        TextField(
                            value = promptDraft,
                            onValueChange = onPromptChange,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prompt_input"),
                            placeholder = {
                                Text(
                                    text = when {
                                        composerState.isTranscribingVoice -> "Transcribing voice with Gemini…"
                                        composerState.selectedMode == AiMode.IMAGE -> "Describe a picture to create or edit…"
                                        else -> stringResource(R.string.ask_gemini_hint)
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            enabled = !composerState.isTranscribingVoice,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyLarge,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            )
                        )

                        if (composerState.isTranscribingVoice) {
                            Box(
                                modifier = Modifier.size(44.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.2.dp
                                )
                            }
                        } else if (!composerState.isGenerating && promptDraft.isBlank()) {
                            IconButton(
                                onClick = onStartVoiceRecording,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("voice_input_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Mic,
                                    contentDescription = stringResource(R.string.voice_input),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        val canSend = promptDraft.isNotBlank() ||
                            composerState.attachedImage != null ||
                            composerState.attachedFile != null
                        if (composerState.isGenerating) {
                            IconButton(
                                onClick = onStop,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stop_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.size(actionVisualSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = AppIcons.Stop,
                                            contentDescription = "Stop generating",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size((20f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            IconButton(
                                onClick = onSend,
                                enabled = canSend && !composerState.isTranscribingVoice,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("send_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (canSend) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier.size(actionVisualSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = stringResource(R.string.send_prompt),
                                            tint = if (canSend) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            },
                                            modifier = Modifier.size((18f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachedFileChip(
    file: AttachedFileData,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AppIcons.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.widthIn(max = 180.dp)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${file.readableSize} • ${file.mimeType.substringAfterLast('/')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                    maxLines = 1
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.remove_file),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun InAppVoiceRecorderBar(
    seconds: Int,
    amplitude: Float,
    onCancel: () -> Unit,
    onTranscribe: () -> Unit,
    onSendVoice: () -> Unit
) {
    val mins = seconds / 60
    val secs = seconds % 60
    val timerText = String.format(java.util.Locale.US, "%02d:%02d", mins, secs)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("cancel_voice_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel voice recording",
                    tint = MaterialTheme.colorScheme.error
                )
            }

            Icon(
                imageVector = AppIcons.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )

            Text(
                text = timerText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val weights = listOf(0.45f, 0.75f, 1.0f, 0.8f, 0.6f, 0.9f, 0.5f)
                weights.forEach { w ->
                    val barHeight = (8f + 20f * (amplitude * w).coerceIn(0.08f, 1f)).dp
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(barHeight)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }

            OutlinedButton(
                onClick = onTranscribe,
                modifier = Modifier.testTag("transcribe_voice_button")
            ) {
                Icon(
                    imageVector = AppIcons.TextFields,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Text", style = MaterialTheme.typography.labelMedium)
            }

            IconButton(
                onClick = onSendVoice,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("send_voice_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send voice message",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

fun iconForMode(mode: AiMode): ImageVector = when (mode) {
    AiMode.CHAT -> AppIcons.AutoAwesome
    AiMode.REASON -> AppIcons.Psychology
    AiMode.FAST -> AppIcons.Bolt
    AiMode.CREATIVE -> AppIcons.Brush
    AiMode.IMAGE -> AppIcons.AutoFixHigh
}

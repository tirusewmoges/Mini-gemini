package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.assist.AssistRoleHelper
import com.example.data.AccentStyle
import com.example.data.AiPersona
import com.example.data.AiVoice
import com.example.data.AppSettings
import com.example.data.CreativityLevel
import com.example.data.ImageStyle
import com.example.data.MemoryDepth
import com.example.data.OutputLanguage
import com.example.data.ResponseLength
import com.example.data.SpeechSpeed
import com.example.data.ThemePreference
import com.example.data.UiScale
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalUiScale
import com.example.ui.theme.colorSchemeFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiOptionsSheet(
    settings: AppSettings,
    isSpeakingPreview: Boolean,
    onDismiss: () -> Unit,
    onSelectPersona: (AiPersona) -> Unit,
    onSelectCreativity: (CreativityLevel) -> Unit,
    onSelectResponseLength: (ResponseLength) -> Unit,
    onSelectMemoryDepth: (MemoryDepth) -> Unit,
    onSelectImageStyle: (ImageStyle) -> Unit,
    onSelectOutputLanguage: (OutputLanguage) -> Unit,
    onSelectAiVoice: (AiVoice) -> Unit,
    onPreviewAiVoice: (AiVoice) -> Unit,
    onStopSpeaking: () -> Unit,
    onSelectSpeechSpeed: (SpeechSpeed) -> Unit,
    onSelectUiScale: (UiScale) -> Unit,
    onSelectAccentStyle: (AccentStyle) -> Unit,
    onToggleShowMessageStats: (Boolean) -> Unit,
    onToggleAutoFollowUps: (Boolean) -> Unit,
    onToggleAutoSpeakReplies: (Boolean) -> Unit,
    onOpenAppCheckSetup: () -> Unit,
    onOpenAppUpdater: () -> Unit
) {
    val uiScale = LocalUiScale.current
    val spacing = uiScale.spacingFactor
    val context = LocalContext.current
    var assistStatus by remember { mutableStateOf(AssistRoleHelper.getStatus(context)) }
    val assistRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        assistStatus = AssistRoleHelper.getStatus(context)
    }
    val isDarkPreview = when (settings.theme) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = (16f * spacing).dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy((12f * spacing).dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI & Interface Options",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Fine-tune intelligence, studio AI voice, languages, and size.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Done")
                }
            }

            OptionSectionLabel("AI Persona")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiPersona.entries.forEach { persona ->
                    FilterChip(
                        selected = settings.persona == persona,
                        onClick = { onSelectPersona(persona) },
                        modifier = Modifier.testTag("option_persona_${persona.name.lowercase()}"),
                        label = { Text(persona.label) }
                    )
                }
            }
            Text(
                text = settings.persona.shortDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))

            OptionSectionLabel("Creativity & Temperature")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CreativityLevel.entries.forEach { level ->
                    FilterChip(
                        selected = settings.creativity == level,
                        onClick = { onSelectCreativity(level) },
                        label = { Text(level.label) }
                    )
                }
            }

            OptionSectionLabel("Response Length")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResponseLength.entries.forEach { length ->
                    FilterChip(
                        selected = settings.responseLength == length,
                        onClick = { onSelectResponseLength(length) },
                        label = { Text(length.label) }
                    )
                }
            }

            OptionSectionLabel("Conversation Memory")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MemoryDepth.entries.forEach { depth ->
                    FilterChip(
                        selected = settings.memoryDepth == depth,
                        onClick = { onSelectMemoryDepth(depth) },
                        label = { Text(depth.label) }
                    )
                }
            }

            OptionSectionLabel("Picture Generation Style")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImageStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.imageStyle == style,
                        onClick = { onSelectImageStyle(style) },
                        label = { Text(style.label) }
                    )
                }
            }

            OptionSectionLabel("Reply Language (incl. አማርኛ, Oromoo, ትግርኛ)")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutputLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.outputLanguage == lang,
                        onClick = { onSelectOutputLanguage(lang) },
                        label = { Text(lang.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OptionSectionLabel("Gemini Studio AI Voice")
                OutlinedButton(
                    onClick = {
                        if (isSpeakingPreview) onStopSpeaking() else onPreviewAiVoice(settings.aiVoice)
                    },
                    modifier = Modifier.testTag("options_preview_voice_button")
                ) {
                    Icon(
                        imageVector = if (isSpeakingPreview) AppIcons.StopCircle else AppIcons.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSpeakingPreview) "Stop" else "Test Voice")
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiVoice.entries.forEach { voice ->
                    FilterChip(
                        selected = settings.aiVoice == voice,
                        onClick = { onSelectAiVoice(voice) },
                        label = { Text("${voice.label} (${voice.toneDesc})") }
                    )
                }
            }

            OptionSectionLabel("Voice Read-Aloud Speed")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeechSpeed.entries.forEach { speed ->
                    FilterChip(
                        selected = settings.speechSpeed == speed,
                        onClick = { onSelectSpeechSpeed(speed) },
                        label = { Text(speed.label) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))

            OptionSectionLabel("Interface Size")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UiScale.entries.forEach { scale ->
                    FilterChip(
                        selected = settings.uiScale == scale,
                        onClick = { onSelectUiScale(scale) },
                        label = { Text(scale.label) }
                    )
                }
            }

            OptionSectionLabel("Accent Palette")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentStyle.entries.forEach { accent ->
                    val swatch = remember(isDarkPreview, accent) {
                        colorSchemeFor(isDarkPreview, accent)
                    }
                    FilterChip(
                        selected = settings.accentStyle == accent,
                        onClick = { onSelectAccentStyle(accent) },
                        label = { Text(accent.label) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(swatch.primary)
                            )
                        }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Smart follow-up prompts",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Suggest 3 next questions after each reply",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.autoFollowUps,
                    onCheckedChange = onToggleAutoFollowUps
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-speak AI replies",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Natural Gemini Studio AI voice (132 languages)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.autoSpeakReplies,
                    onCheckedChange = onToggleAutoSpeakReplies
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Thread word count header",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Show live message & word summary bar",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.showMessageStats,
                    onCheckedChange = onToggleShowMessageStats
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.ScreenAssist,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Long-Press Home Screen Assistant",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (assistStatus.isDefaultAssistant) {
                                    "Active — sees screen image & on-screen texts"
                                } else {
                                    "Set Mini Gemini as default assistant to inspect any screen"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                assistRoleLauncher.launch(
                                    AssistRoleHelper.createRequestDefaultAssistantIntent(context)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("options_set_assistant_button")
                        ) {
                            Text(if (assistStatus.isDefaultAssistant) "Default ✓" else "Set Default")
                        }
                        OutlinedButton(
                            onClick = {
                                try {
                                    context.startActivity(AssistRoleHelper.createAssistantSettingsIntent())
                                } catch (_: Exception) {
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Screen Access")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenAppUpdater()
                    },
                    modifier = Modifier.testTag("options_open_updater_button")
                ) {
                    Icon(
                        imageVector = AppIcons.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = " App Updates",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenAppCheckSetup()
                    },
                    modifier = Modifier.testTag("options_open_appcheck_button")
                ) {
                    Icon(
                        imageVector = AppIcons.VerifiedUser,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = " App Check UUID",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
    )
}

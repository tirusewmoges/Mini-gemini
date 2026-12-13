package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.assist.AssistRoleHelper
import com.example.data.AccentStyle
import com.example.data.AiMode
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
import com.google.firebase.auth.FirebaseUser

@Composable
fun SettingsScreen(
    settings: AppSettings,
    currentUser: FirebaseUser?,
    isSpeakingPreview: Boolean,
    onBack: () -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onSelectUiScale: (UiScale) -> Unit,
    onSelectAccentStyle: (AccentStyle) -> Unit,
    onSelectDefaultMode: (AiMode) -> Unit,
    onSelectPersona: (AiPersona) -> Unit,
    onSelectCreativity: (CreativityLevel) -> Unit,
    onSelectMemoryDepth: (MemoryDepth) -> Unit,
    onSelectImageStyle: (ImageStyle) -> Unit,
    onSelectOutputLanguage: (OutputLanguage) -> Unit,
    onSelectAiVoice: (AiVoice) -> Unit,
    onPreviewAiVoice: (AiVoice) -> Unit,
    onStopSpeaking: () -> Unit,
    onSelectSpeechSpeed: (SpeechSpeed) -> Unit,
    onSelectResponseLength: (ResponseLength) -> Unit,
    onSaveCustomInstructions: (String) -> Unit,
    onToggleShowMessageStats: (Boolean) -> Unit,
    onToggleAutoFollowUps: (Boolean) -> Unit,
    onToggleAutoSpeakReplies: (Boolean) -> Unit,
    onToggleAssistScreenshot: (Boolean) -> Unit,
    onToggleAssistScreenText: (Boolean) -> Unit,
    onToggleAssistAutoSpeak: (Boolean) -> Unit,
    onClearAllChats: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val uiScale = LocalUiScale.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var assistantStatus by remember { mutableStateOf(AssistRoleHelper.getStatus(context)) }
    val assistantRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        assistantStatus = AssistRoleHelper.getStatus(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                assistantStatus = AssistRoleHelper.getStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var instructionDraft by remember(settings.customInstructions) {
        mutableStateOf(settings.customInstructions)
    }
    var showClearAllDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.settings),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = (16f * uiScale.spacingFactor).dp,
                    vertical = (14f * uiScale.spacingFactor).dp
                )
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy((16f * uiScale.spacingFactor).dp)
        ) {
            SettingsSectionCard(
                icon = AppIcons.Palette,
                title = "Appearance & Interface Size"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.FormatSize,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Interface size (Small, Normal, Big)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UiScale.entries.forEach { option ->
                        FilterChip(
                            selected = settings.uiScale == option,
                            onClick = { onSelectUiScale(option) },
                            modifier = Modifier.testTag("settings_scale_${option.name.lowercase()}"),
                            label = { Text(option.label) },
                            leadingIcon = if (settings.uiScale == option) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null
                        )
                    }
                }

                // Live UI scale preview card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding((12f * uiScale.spacingFactor).dp),
                        verticalArrangement = Arrangement.spacedBy((6f * uiScale.spacingFactor).dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Preview (${settings.uiScale.label})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(
                                        horizontal = (12f * uiScale.spacingFactor).dp,
                                        vertical = (6f * uiScale.spacingFactor).dp
                                    )
                                )
                            }
                        }
                        Text(
                            text = "Chat text, icons, spacing, and cards resize immediately across Mini Gemini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Accent palette",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val isDarkPreview = when (settings.theme) {
                    ThemePreference.SYSTEM -> isSystemInDarkTheme()
                    ThemePreference.DARK -> true
                    ThemePreference.LIGHT -> false
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentStyle.entries.forEach { accent ->
                        val previewScheme = remember(isDarkPreview, accent) {
                            colorSchemeFor(isDarkPreview, accent)
                        }
                        FilterChip(
                            selected = settings.accentStyle == accent,
                            onClick = { onSelectAccentStyle(accent) },
                            modifier = Modifier.testTag("settings_accent_${accent.name.lowercase()}"),
                            label = { Text(accent.label) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(previewScheme.primary)
                                )
                            }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Color theme",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemePreference.entries.forEach { option ->
                        FilterChip(
                            selected = settings.theme == option,
                            onClick = { onSelectTheme(option) },
                            label = { Text(option.label) },
                            leadingIcon = if (settings.theme == option) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null
                        )
                    }
                }
            }

            SettingsSectionCard(
                icon = AppIcons.AutoAwesome,
                title = "Gemini Intelligence"
            ) {
                Text(
                    text = "Default mode for new chats",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.defaultMode == mode,
                            onClick = { onSelectDefaultMode(mode) },
                            label = { Text(mode.displayName) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "AI Persona",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
                            label = { Text(persona.label) }
                        )
                    }
                }
                Text(
                    text = settings.persona.shortDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Creativity & Temperature",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Conversation memory window",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Picture generation style",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Reply language",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Response depth",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Custom system instructions",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Guide how Mini Gemini thinks, formats, or responds across all chats.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val presets = listOf(
                        "Senior Engineer" to "Answer like a pragmatic senior software engineer with clean, production-ready code.",
                        "Study Tutor" to "Explain concepts step by step with intuition first, then check understanding with a quick question.",
                        "Bullet Brief" to "Always summarize key points in crisp bullet points with bold takeaways."
                    )
                    presets.forEach { (label, prompt) ->
                        AssistChip(
                            onClick = {
                                instructionDraft = prompt
                                onSaveCustomInstructions(prompt)
                            },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = instructionDraft,
                    onValueChange = { instructionDraft = it.take(500) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_instructions_input"),
                    placeholder = { Text("e.g., Always explain with real-world analogies…") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (instructionDraft.isNotBlank() || settings.customInstructions.isNotBlank()) {
                        TextButton(
                            onClick = {
                                instructionDraft = ""
                                onSaveCustomInstructions("")
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSaveCustomInstructions(instructionDraft) },
                        enabled = instructionDraft.trim() != settings.customInstructions,
                        modifier = Modifier.testTag("save_instructions_button")
                    ) {
                        Text(stringResource(R.string.save))
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                SettingsSwitchRow(
                    title = "Smart follow-up suggestions",
                    subtitle = "Generate 3 contextual next prompts after each reply",
                    checked = settings.autoFollowUps,
                    onCheckedChange = onToggleAutoFollowUps
                )

                SettingsSwitchRow(
                    title = "Thread stats & export bar",
                    subtitle = "Show live message & word summary at the top of chats",
                    checked = settings.showMessageStats,
                    onCheckedChange = onToggleShowMessageStats
                )
            }

            SettingsSectionCard(
                icon = AppIcons.RecordVoiceOver,
                title = "Gemini Studio Voice & Speech"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Natural AI Studio Voice",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Real neural AI speech across 132 languages incl. አማርኛ, Oromoo & ትግርኛ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (isSpeakingPreview) onStopSpeaking() else onPreviewAiVoice(settings.aiVoice)
                        },
                        modifier = Modifier.testTag("settings_preview_voice_button")
                    ) {
                        Icon(
                            imageVector = if (isSpeakingPreview) AppIcons.StopCircle else AppIcons.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSpeakingPreview) "Stop" else "Test")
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
                            modifier = Modifier.testTag("settings_voice_${voice.name.lowercase()}"),
                            label = { Text("${voice.label} • ${voice.toneDesc}") }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                Text(
                    text = "Voice read-aloud speed",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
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

                SettingsSwitchRow(
                    title = "Auto-speak Gemini replies",
                    subtitle = "Automatically read completed replies aloud using Gemini Studio AI Voice",
                    checked = settings.autoSpeakReplies,
                    onCheckedChange = onToggleAutoSpeakReplies
                )
            }

            SettingsSectionCard(
                icon = AppIcons.ScreenAssist,
                title = "System Assistant (Long-Press Home)"
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (assistantStatus.isDefaultAssistant) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (assistantStatus.isDefaultAssistant) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (assistantStatus.isDefaultAssistant) {
                                    Icons.Rounded.Check
                                } else {
                                    AppIcons.ScreenAssist
                                },
                                contentDescription = null,
                                tint = if (assistantStatus.isDefaultAssistant) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (assistantStatus.isDefaultAssistant) {
                                    "Mini Gemini is your Default Assistant"
                                } else {
                                    "Not set as Default Digital Assistant yet"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Long-press Home (or swipe from bottom corner) over any app so Mini Gemini sees your screen, grabs visible texts, summarizes, and translates live.",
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
                            assistantRoleLauncher.launch(
                                AssistRoleHelper.createRequestDefaultAssistantIntent(context)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_set_default_assistant_button")
                    ) {
                        Text(
                            if (assistantStatus.isDefaultAssistant) "Change Assistant" else "Set as Default"
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(AssistRoleHelper.createAssistantSettingsIntent())
                            } catch (_: Exception) {
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_screen_access_button")
                    ) {
                        Text("Screen Access")
                    }
                }

                Text(
                    text = "Tip: In Android Default Assistant settings, make sure \"Use text from screen\" and \"Use screenshot\" are turned on.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                SettingsSwitchRow(
                    title = "Capture screen image (Vision)",
                    subtitle = "Send live screen snapshot to Gemini when activated over another app",
                    checked = settings.assistIncludeScreenshot,
                    onCheckedChange = onToggleAssistScreenshot
                )

                SettingsSwitchRow(
                    title = "Read on-screen texts",
                    subtitle = "Extract visible texts, URLs & labels so you can copy, translate, or ask",
                    checked = settings.assistIncludeScreenText,
                    onCheckedChange = onToggleAssistScreenText
                )

                SettingsSwitchRow(
                    title = "Auto-speak overlay answers",
                    subtitle = "Read Screen Assistant replies aloud automatically using Studio AI Voice",
                    checked = settings.assistAutoSpeak,
                    onCheckedChange = onToggleAssistAutoSpeak
                )
            }

            SettingsSectionCard(
                icon = AppIcons.SystemUpdate,
                title = "In-App Updates"
            ) {
                AppUpdaterPanel()
            }

            SettingsSectionCard(
                icon = AppIcons.VerifiedUser,
                title = "Account & Diagnostics"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UserAvatarBadge(user = currentUser, size = 44)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Google User",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = currentUser?.email.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Models: gemini-4-hydrogen, gemini-3.5-flash-lite, gemini-nano-banana-2.1",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                AppCheckControlPanel()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showClearAllDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clear_all_chats_button"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            imageVector = AppIcons.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear history")
                    }

                    Button(
                        onClick = onSignOut,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_sign_out_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Icon(
                            imageVector = AppIcons.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        }
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text(stringResource(R.string.clear_all_chats_title)) },
            text = { Text(stringResource(R.string.clear_all_chats_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllChats()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearAllDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    val uiScale = LocalUiScale.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding((16f * uiScale.spacingFactor).dp),
            verticalArrangement = Arrangement.spacedBy((12f * uiScale.spacingFactor).dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

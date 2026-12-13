package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiMode
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalUiScale

enum class PromptCategory(val label: String) {
    ALL("All"),
    MULTILINGUAL("Multilingual"),
    DAILY("Daily Tools"),
    CODING("Coding"),
    WRITING("Writing"),
    STUDY("Study"),
    IMAGE("Imagine"),
    PRODUCTIVITY("Productivity")
}

data class PromptTemplateItem(
    val id: String,
    val category: PromptCategory,
    val title: String,
    val subtitle: String,
    val prompt: String,
    val recommendedMode: AiMode,
    val icon: ImageVector
)

private val PROMPT_TEMPLATES = listOf(
    PromptTemplateItem(
        id = "amharic_helper",
        category = PromptCategory.MULTILINGUAL,
        title = "አማርኛ ጽሑፍና እገዛ (Amharic)",
        subtitle = "Write, translate, or summarize clearly in fluent Amharic",
        prompt = "በግልጽ እና በተፈጥሮ አማርኛ (አማርኛ ፊደል) የዚህን ርዕስ ማብራሪያ ወይም ጽሑፍ አዘጋጅልኝ፡\n\n",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.Translate
    ),
    PromptTemplateItem(
        id = "oromo_helper",
        category = PromptCategory.MULTILINGUAL,
        title = "Afaan Oromoo Assistant",
        subtitle = "Explain, write, or translate cleanly in standard Afaan Oromoo",
        prompt = "Afaan Oromoo sirrii fi ifa ta'een waa'ee dhimma kanaa naaf ibsi yookaan barreessi:\n\n",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.Translate
    ),
    PromptTemplateItem(
        id = "tigrinya_helper",
        category = PromptCategory.MULTILINGUAL,
        title = "ትግርኛ (Tigrinya Guide)",
        subtitle = "Natural Tigrinya explanation, writing, and translation",
        prompt = "ብንጹርን ባህርያውን ትግርኛ ነዚ ዛዕባ ኣብርሃለይ ወይ ተርጉመለይ፡\n\n",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.Translate
    ),
    PromptTemplateItem(
        id = "code_review",
        category = PromptCategory.CODING,
        title = "Code review & bug hunt",
        subtitle = "Spot edge cases, race conditions, and readability fixes",
        prompt = "Review the following code for bugs, edge cases, performance issues, and cleaner structure:\n\n",
        recommendedMode = AiMode.REASON,
        icon = AppIcons.Code
    ),
    PromptTemplateItem(
        id = "kotlin_arch",
        category = PromptCategory.CODING,
        title = "Android Jetpack Compose UI",
        subtitle = "Generate clean Material 3 Compose components",
        prompt = "Build a clean, accessible Jetpack Compose Material 3 screen for: ",
        recommendedMode = AiMode.REASON,
        icon = AppIcons.Code
    ),
    PromptTemplateItem(
        id = "art_cinematic",
        category = PromptCategory.IMAGE,
        title = "Cinematic concept art",
        subtitle = "High-detail lighting, mood, and composition",
        prompt = "Generate a detailed cinematic illustration of warm golden lanterns glowing over Ethiopian highlands at sunset, ultra crisp digital art",
        recommendedMode = AiMode.IMAGE,
        icon = AppIcons.AutoFixHigh
    ),
    PromptTemplateItem(
        id = "art_logo",
        category = PromptCategory.IMAGE,
        title = "Minimalist emblem or icon",
        subtitle = "Crisp vector-style studio mark",
        prompt = "Create a minimalist modern geometric emblem logo on a warm dark terracotta background featuring: ",
        recommendedMode = AiMode.IMAGE,
        icon = AppIcons.Brush
    ),
    PromptTemplateItem(
        id = "study_feynman",
        category = PromptCategory.STUDY,
        title = "Learn with Feynman technique",
        subtitle = "Step-by-step intuition, analogy, and quick quiz",
        prompt = "Teach me this topic from first principles using a simple real-world analogy and finish with 3 quick check questions: ",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.School
    ),
    PromptTemplateItem(
        id = "study_quiz",
        category = PromptCategory.STUDY,
        title = "Interactive practice quiz",
        subtitle = "5 progressive questions with explanations",
        prompt = "Create a 5-question multiple choice quiz (with answers hidden at the bottom) about: ",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.Psychology
    ),
    PromptTemplateItem(
        id = "write_polish",
        category = PromptCategory.WRITING,
        title = "Polish & sharpen writing",
        subtitle = "Make emails or notes clear, concise, and natural",
        prompt = "Rewrite the following text so it sounds natural, clear, and confident without changing my core meaning:\n\n",
        recommendedMode = AiMode.CREATIVE,
        icon = AppIcons.Brush
    ),
    PromptTemplateItem(
        id = "write_translate",
        category = PromptCategory.WRITING,
        title = "Nuanced translation",
        subtitle = "Translate accurately with tone & idiom notes",
        prompt = "Translate the following naturally, and note any important idioms or tone nuances:\n\n",
        recommendedMode = AiMode.FAST,
        icon = AppIcons.Translate
    ),
    PromptTemplateItem(
        id = "prod_doc_summary",
        category = PromptCategory.PRODUCTIVITY,
        title = "Executive action summary",
        subtitle = "Extract decisions, risks, and next steps from files or notes",
        prompt = "Summarize the key facts, open questions, and concrete next action items from this:\n\n",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.Description
    ),
    PromptTemplateItem(
        id = "prod_pros_cons",
        category = PromptCategory.PRODUCTIVITY,
        title = "Decision matrix",
        subtitle = "Compare options with trade-offs and a clear recommendation",
        prompt = "Compare these options in a crisp pros/cons breakdown and give a clear recommendation based on risk and effort:\n\n",
        recommendedMode = AiMode.REASON,
        icon = AppIcons.Bolt
    ),
    PromptTemplateItem(
        id = "code_debug_stacktrace",
        category = PromptCategory.CODING,
        title = "Debug error & stacktrace",
        subtitle = "Pinpoint root cause and show the exact patched code",
        prompt = "Diagnose the root cause of this error/stacktrace and give me the exact fixed code:\n\n",
        recommendedMode = AiMode.REASON,
        icon = AppIcons.ErrorOutline
    ),
    PromptTemplateItem(
        id = "code_api_json",
        category = PromptCategory.CODING,
        title = "API & JSON schema design",
        subtitle = "Clean REST/GraphQL endpoints and typed data models",
        prompt = "Design a clean REST API schema with sample JSON payloads and Kotlin data classes for: ",
        recommendedMode = AiMode.REASON,
        icon = AppIcons.Code
    ),
    PromptTemplateItem(
        id = "write_email_draft",
        category = PromptCategory.WRITING,
        title = "Professional email draft",
        subtitle = "Clear subject line, warm opening, and crisp call to action",
        prompt = "Write a polite, clear, and persuasive email for the following situation:\n\n",
        recommendedMode = AiMode.CREATIVE,
        icon = AppIcons.EditNote
    ),
    PromptTemplateItem(
        id = "study_flashcards",
        category = PromptCategory.STUDY,
        title = "Memory flashcards",
        subtitle = "Front/back Q&A cards with quick memory hooks",
        prompt = "Create 8 concise front-and-back study flashcards with quick memory hooks about: ",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.School
    ),
    PromptTemplateItem(
        id = "creative_ideas",
        category = PromptCategory.PRODUCTIVITY,
        title = "Brainstorm 10 creative ideas",
        subtitle = "Distinct concepts ranked by impact and ease",
        prompt = "Brainstorm 10 original, practical ideas for this goal and rank your top 3:\n\n",
        recommendedMode = AiMode.CREATIVE,
        icon = AppIcons.AutoAwesome
    ),
    PromptTemplateItem(
        id = "image_3d_scene",
        category = PromptCategory.IMAGE,
        title = "Isometric 3D showcase",
        subtitle = "Floating miniature diorama with studio lighting",
        prompt = "Generate a crisp isometric 3D diorama render with soft studio lighting showcasing: ",
        recommendedMode = AiMode.IMAGE,
        icon = AppIcons.ImageSearch
    ),
    PromptTemplateItem(
        id = "daily_dual_amharic",
        category = PromptCategory.DAILY,
        title = "Amharic ↔ English Dual Mode",
        subtitle = "Side-by-side fluent Amharic (አማርኛ) & English version",
        prompt = "Provide BOTH a natural fluent Amharic (አማርኛ) version AND a clear English version for:\n\n",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.Translate
    ),
    PromptTemplateItem(
        id = "daily_reply_crafter",
        category = PromptCategory.DAILY,
        title = "Smart Chat / Email Reply",
        subtitle = "3 ready-to-send replies: short, warm, and professional",
        prompt = "Write 3 natural reply options (Short, Warm, Professional) to this message:\n\n",
        recommendedMode = AiMode.FAST,
        icon = AppIcons.ChatBubbleOutline
    ),
    PromptTemplateItem(
        id = "daily_receipt_math",
        category = PromptCategory.DAILY,
        title = "Receipt & Budget Breakdown",
        subtitle = "Extract totals, split bills, or categorize expenses cleanly",
        prompt = "Extract every item, calculate subtotals/splits clearly, and summarize the total expense for:\n\n",
        recommendedMode = AiMode.REASON,
        icon = AppIcons.Bolt
    ),
    PromptTemplateItem(
        id = "daily_braindump",
        category = PromptCategory.DAILY,
        title = "Voice Note Organizer",
        subtitle = "Turn messy thoughts into clean bullets and tasks",
        prompt = "Turn these messy notes into a clean summary, checklist of tasks, and key reminders:\n\n",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.EditNote
    ),
    PromptTemplateItem(
        id = "daily_schedule",
        category = PromptCategory.DAILY,
        title = "Focus Day Planner",
        subtitle = "Time-blocked schedule tailored to your energy and deadlines",
        prompt = "Build a realistic, focused day schedule with short breaks for these tasks and times:\n\n",
        recommendedMode = AiMode.CHAT,
        icon = AppIcons.AutoAwesome
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptToolkitSheet(
    onDismiss: () -> Unit,
    onSelectTemplate: (PromptTemplateItem) -> Unit
) {
    val uiScale = LocalUiScale.current
    var selectedCategory by remember { mutableStateOf(PromptCategory.ALL) }
    val filtered = remember(selectedCategory) {
        if (selectedCategory == PromptCategory.ALL) PROMPT_TEMPLATES
        else PROMPT_TEMPLATES.filter { it.category == selectedCategory }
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
                .padding(horizontal = (16f * uiScale.spacingFactor).dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy((12f * uiScale.spacingFactor).dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Prompt Toolkit",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap any template to fill the composer & pick the best mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PromptCategory.entries.forEach { category ->
                    FilterChip(
                        selected = category == selectedCategory,
                        onClick = { selectedCategory = category },
                        label = {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                verticalArrangement = Arrangement.spacedBy((8f * uiScale.spacingFactor).dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelectTemplate(item) }
                            .testTag("prompt_template_${item.id}"),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding((12f * uiScale.spacingFactor).dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((12f * uiScale.spacingFactor).dp)
                        ) {
                            Surface(
                                modifier = Modifier.size((36f * uiScale.spacingFactor.coerceIn(0.85f, 1.25f)).dp),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f, fill = false),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = item.recommendedMode.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

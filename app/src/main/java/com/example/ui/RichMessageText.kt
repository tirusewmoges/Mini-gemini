package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppIcons
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalUiScale

private val NUMBERED_LIST_REGEX = Regex("^(\\d+\\.)\\s+(.*)$")

private sealed interface MarkdownBlock {
    data class Prose(val text: String) : MarkdownBlock
    data class Code(val language: String, val code: String) : MarkdownBlock
}

@Composable
fun RichMessageText(
    markdown: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    onCopyCode: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val inlineCodeBg = MaterialTheme.colorScheme.surfaceVariant
    val accentColor = MaterialTheme.colorScheme.primary
    val uiScale = LocalUiScale.current
    val inlineCodeSize = (13.5f * uiScale.textFactor).sp

    SelectionContainer {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy((10f * uiScale.spacingFactor).dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Code -> {
                        CodeBlockCard(
                            language = block.language,
                            code = block.code,
                            onCopy = { onCopyCode(block.code) }
                        )
                    }

                    is MarkdownBlock.Prose -> {
                        val lines = block.text.lines()
                        Column(verticalArrangement = Arrangement.spacedBy((5f * uiScale.spacingFactor).dp)) {
                            lines.forEach { rawLine ->
                                val trimmed = rawLine.trimStart()
                                when {
                                    trimmed.startsWith("### ") -> {
                                        Text(
                                            text = parseInlineMarkdown(
                                                trimmed.removePrefix("### "),
                                                inlineCodeBg,
                                                accentColor,
                                                inlineCodeSize
                                            ),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = textColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    trimmed.startsWith("## ") -> {
                                        Text(
                                            text = parseInlineMarkdown(
                                                trimmed.removePrefix("## "),
                                                inlineCodeBg,
                                                accentColor,
                                                inlineCodeSize
                                            ),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = textColor
                                        )
                                    }

                                    trimmed.startsWith("# ") -> {
                                        Text(
                                            text = parseInlineMarkdown(
                                                trimmed.removePrefix("# "),
                                                inlineCodeBg,
                                                accentColor,
                                                inlineCodeSize
                                            ),
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = textColor
                                        )
                                    }

                                    trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy((8f * uiScale.spacingFactor).dp)
                                        ) {
                                            Text(
                                                text = "•",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = accentColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = parseInlineMarkdown(
                                                    trimmed.drop(2),
                                                    inlineCodeBg,
                                                    accentColor,
                                                    inlineCodeSize
                                                ),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = textColor,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }

                                    NUMBERED_LIST_REGEX.matches(trimmed) -> {
                                        val match = NUMBERED_LIST_REGEX.find(trimmed)
                                        val numberLabel = match?.groupValues?.getOrNull(1).orEmpty()
                                        val itemBody = match?.groupValues?.getOrNull(2).orEmpty()
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy((8f * uiScale.spacingFactor).dp)
                                        ) {
                                            Text(
                                                text = numberLabel,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = accentColor,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = parseInlineMarkdown(
                                                    itemBody,
                                                    inlineCodeBg,
                                                    accentColor,
                                                    inlineCodeSize
                                                ),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = textColor,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }

                                    trimmed.startsWith("> ") -> {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = inlineCodeBg.copy(alpha = 0.55f),
                                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = parseInlineMarkdown(
                                                    trimmed.removePrefix("> "),
                                                    inlineCodeBg,
                                                    accentColor,
                                                    inlineCodeSize
                                                ),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontStyle = FontStyle.Italic,
                                                color = textColor.copy(alpha = 0.92f),
                                                modifier = Modifier.padding(
                                                    horizontal = (12f * uiScale.spacingFactor).dp,
                                                    vertical = (8f * uiScale.spacingFactor).dp
                                                )
                                            )
                                        }
                                    }

                                    trimmed.isEmpty() -> {
                                        Spacer(modifier = Modifier.height((2f * uiScale.spacingFactor).dp))
                                    }

                                    else -> {
                                        Text(
                                            text = parseInlineMarkdown(
                                                rawLine,
                                                inlineCodeBg,
                                                accentColor,
                                                inlineCodeSize
                                            ),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = textColor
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
private fun CodeBlockCard(
    language: String,
    code: String,
    onCopy: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val uiScale = LocalUiScale.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        onCopy()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.ContentCopy,
                        contentDescription = "Copy code",
                        modifier = Modifier.size((16f * uiScale.spacingFactor.coerceAtLeast(0.9f)).dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = code,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = (13f * uiScale.textFactor).sp,
                lineHeight = (19f * uiScale.textFactor).sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(
                        start = (12f * uiScale.spacingFactor).dp,
                        end = (12f * uiScale.spacingFactor).dp,
                        bottom = (12f * uiScale.spacingFactor).dp
                    )
            )
        }
    }
}

private fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
    val result = mutableListOf<MarkdownBlock>()
    val lines = input.lines()
    val proseBuffer = StringBuilder()
    val codeBuffer = StringBuilder()
    var inCodeBlock = false
    var currentLang = ""

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCodeBlock) {
                if (proseBuffer.isNotEmpty()) {
                    result.add(MarkdownBlock.Prose(proseBuffer.toString().trimEnd()))
                    proseBuffer.clear()
                }
                inCodeBlock = true
                currentLang = trimmed.removePrefix("```").trim()
            } else {
                result.add(MarkdownBlock.Code(currentLang, codeBuffer.toString().trimEnd()))
                codeBuffer.clear()
                currentLang = ""
                inCodeBlock = false
            }
        } else if (inCodeBlock) {
            if (codeBuffer.isNotEmpty()) codeBuffer.append('\n')
            codeBuffer.append(line)
        } else {
            if (proseBuffer.isNotEmpty()) proseBuffer.append('\n')
            proseBuffer.append(line)
        }
    }

    if (inCodeBlock && codeBuffer.isNotEmpty()) {
        result.add(MarkdownBlock.Code(currentLang, codeBuffer.toString().trimEnd()))
    } else if (proseBuffer.isNotEmpty()) {
        result.add(MarkdownBlock.Prose(proseBuffer.toString().trimEnd()))
    }

    return result
}

private fun parseInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    accentColor: Color,
    inlineCodeSize: androidx.compose.ui.unit.TextUnit
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(text.substring(i + 2, end))
                    pop()
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }

            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = inlineCodeSize,
                            background = inlineCodeBg,
                            color = accentColor
                        )
                    )
                    append(" ${text.substring(i + 1, end)} ")
                    pop()
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            text[i] == '*' && !text.startsWith("**", i) -> {
                val end = text.indexOf('*', i + 1)
                if (end != -1 && end > i + 1) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            else -> {
                append(text[i])
                i++
            }
        }
    }
}

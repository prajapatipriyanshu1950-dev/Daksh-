package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = true
) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }

    SelectionContainer {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.CodeBlock -> {
                        CodeBlockCard(
                            language = block.language,
                            code = block.code,
                            darkTheme = darkTheme
                        )
                    }
                    is MarkdownBlock.ListBlock -> {
                        block.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "•",
                                    color = if (darkTheme) NeonCyan else NeonViolet,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = renderInlineMarkdown(item, darkTheme),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 22.sp
                                    )
                                )
                            }
                        }
                    }
                    is MarkdownBlock.HeadingBlock -> {
                        val fontSize = when (block.level) {
                            1 -> 24.sp
                            2 -> 20.sp
                            else -> 18.sp
                        }
                        Text(
                            text = renderInlineMarkdown(block.text, darkTheme),
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = if (darkTheme) NeonCyan else MaterialTheme.colorScheme.primary,
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold,
                                lineHeight = fontSize * 1.3
                            ),
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }
                    is MarkdownBlock.TextBlock -> {
                        Text(
                            text = renderInlineMarkdown(block.text, darkTheme),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 22.sp
                            )
                        )
                    }
                    is MarkdownBlock.QuoteBlock -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(IntrinsicSize.Min)
                                    .background(if (darkTheme) NeonViolet else NeonCyan)
                            )
                            Text(
                                text = renderInlineMarkdown(block.text, darkTheme),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                    fontStyle = FontStyle.Italic,
                                    lineHeight = 22.sp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CodeBlockCard(
    language: String,
    code: String,
    darkTheme: Boolean
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isCopied by remember { mutableStateOf(false) }

    val cardBg = if (darkTheme) Color(0xFF0E111C) else Color(0xFFF1F3F9)
    val headerBg = if (darkTheme) Color(0xFF161A2B) else Color(0xFFE2E7F3)
    val codeColor = if (darkTheme) Color(0xFF8BE9FD) else Color(0xFF1E2235)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(1.dp, if (darkTheme) Color(0xFF22283E) else Color(0xFFE2E6F0), RoundedCornerShape(12.dp))
    ) {
        // Code Block Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = language.ifBlank { "code" }.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (darkTheme) Color(0xFF8C95B3) else Color(0xFF5E6580),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            )

            IconButton(
                onClick = {
                    clipboardManager.setText(AnnotatedString(code))
                    isCopied = true
                    coroutineScope.launch {
                        delay(2000)
                        isCopied = false
                    }
                },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = if (isCopied) Icons.Default.Done else Icons.Default.ContentCopy,
                    contentDescription = "Copy code",
                    tint = if (isCopied) (if (darkTheme) NeonCyan else Color.Green) else (if (darkTheme) Color(0xFF8C95B3) else Color(0xFF5E6580)),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Code Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Text(
                text = code,
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = codeColor,
                    lineHeight = 18.sp
                )
            )
        }
    }
}

// Markdown AST Types
sealed class MarkdownBlock {
    data class TextBlock(val text: String) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class ListBlock(val items: List<String>) : MarkdownBlock()
    data class HeadingBlock(val level: Int, val text: String) : MarkdownBlock()
    data class QuoteBlock(val text: String) : MarkdownBlock()
}

// Parse text into logical markdown blocks
fun parseMarkdownBlocks(text: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val lines = text.lines()
    var inCodeBlock = false
    var codeLanguage = ""
    val codeContent = StringBuilder()
    val currentListItems = mutableListOf<String>()

    fun flushList() {
        if (currentListItems.isNotEmpty()) {
            blocks.add(MarkdownBlock.ListBlock(currentListItems.toList()))
            currentListItems.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]

        if (line.trim().startsWith("```")) {
            if (inCodeBlock) {
                // Ending a code block
                blocks.add(MarkdownBlock.CodeBlock(codeLanguage, codeContent.toString().trimEnd()))
                codeContent.setLength(0)
                codeLanguage = ""
                inCodeBlock = false
            } else {
                // Starting a code block
                flushList()
                inCodeBlock = true
                codeLanguage = line.trim().substring(3).trim()
            }
            i++
            continue
        }

        if (inCodeBlock) {
            codeContent.append(line).append("\n")
            i++
            continue
        }

        val trimmed = line.trim()
        if (trimmed.startsWith("* ") || trimmed.startsWith("- ") || trimmed.startsWith("• ")) {
            currentListItems.add(trimmed.substring(2))
            i++
            continue
        } else if (trimmed.matches(Regex("^\\d+\\.\\s.*"))) {
            // Numbered lists, render as bullet too for clean look
            val index = trimmed.indexOf(".")
            currentListItems.add(trimmed.substring(index + 1).trim())
            i++
            continue
        } else {
            flushList()
        }

        if (trimmed.startsWith("#")) {
            val level = trimmed.takeWhile { it == '#' }.length
            if (level in 1..6 && trimmed.length > level && trimmed[level] == ' ') {
                blocks.add(MarkdownBlock.HeadingBlock(level, trimmed.substring(level + 1).trim()))
                i++
                continue
            }
        }

        if (trimmed.startsWith(">")) {
            blocks.add(MarkdownBlock.QuoteBlock(trimmed.substring(1).trim()))
            i++
            continue
        }

        if (trimmed.isNotEmpty()) {
            blocks.add(MarkdownBlock.TextBlock(line))
        }

        i++
    }

    flushList()
    return blocks
}

// Render inline styles like bold (**), italic (*), and inline code (`)
fun renderInlineMarkdown(text: String, darkTheme: Boolean): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        val len = text.length

        val boldColor = if (darkTheme) NeonCyan else Color.Black
        val codeBg = if (darkTheme) Color(0xFF1B1E2E) else Color(0xFFE8EAF0)
        val codeColor = if (darkTheme) Color(0xFF8BE9FD) else Color(0xFFFF5555)

        while (cursor < len) {
            val nextBold = text.indexOf("**", cursor)
            val nextItalic = text.indexOf("*", cursor)
            val nextInlineCode = text.indexOf("`", cursor)

            // Find the earliest marker
            val minMarker = listOf(
                if (nextBold != -1) nextBold else Int.MAX_VALUE,
                if (nextItalic != -1) nextItalic else Int.MAX_VALUE,
                if (nextInlineCode != -1) nextInlineCode else Int.MAX_VALUE
            ).minOrNull() ?: Int.MAX_VALUE

            if (minMarker == Int.MAX_VALUE) {
                // No more markers
                append(text.substring(cursor))
                break
            }

            // Append plain text up to marker
            append(text.substring(cursor, minMarker))
            cursor = minMarker

            when {
                cursor == nextBold -> {
                    val endBold = text.indexOf("**", cursor + 2)
                    if (endBold != -1) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor)) {
                            append(text.substring(cursor + 2, endBold))
                        }
                        cursor = endBold + 2
                    } else {
                        append("**")
                        cursor += 2
                    }
                }
                cursor == nextItalic -> {
                    val endItalic = text.indexOf("*", cursor + 1)
                    if (endItalic != -1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(text.substring(cursor + 1, endItalic))
                        }
                        cursor = endItalic + 1
                    } else {
                        append("*")
                        cursor += 1
                    }
                }
                cursor == nextInlineCode -> {
                    val endInlineCode = text.indexOf("`", cursor + 1)
                    if (endInlineCode != -1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBg,
                                color = codeColor,
                                fontSize = 13.sp
                            )
                        ) {
                            append(text.substring(cursor + 1, endInlineCode))
                        }
                        cursor = endInlineCode + 1
                    } else {
                        append("`")
                        cursor += 1
                    }
                }
            }
        }
    }
}

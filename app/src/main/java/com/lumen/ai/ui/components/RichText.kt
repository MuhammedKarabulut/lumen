package com.lumen.ai.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.lumen.ai.ui.theme.TextPrimary

/**
 * Bağımlılık eklemeden hafif bir markdown yorumlayıcısı:
 * kalın, italik, satır içi kod, başlık, madde ve kod blokları.
 */
@Composable
fun AssistantText(text: String, modifier: Modifier = Modifier) {
    val annotated = remember(text) { renderMarkdown(text) }
    Text(
        text = annotated,
        modifier = modifier,
        color = TextPrimary,
        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp)
    )
}

private fun renderMarkdown(source: String): AnnotatedString = buildAnnotatedString {
    val lines = source.replace("\r\n", "\n").split("\n")
    var inCodeBlock = false

    lines.forEachIndexed { index, rawLine ->
        val line = rawLine.trimEnd()

        if (line.trimStart().startsWith("```")) {
            inCodeBlock = !inCodeBlock
            if (inCodeBlock && line.trim().length > 3) {
                // dil etiketi; görünür metne eklemiyoruz
            }
            if (index != lines.lastIndex) append("\n")
            return@forEachIndexed
        }

        if (inCodeBlock) {
            withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    background = Color(0xFF12151F),
                    color = Color(0xFFCFD6E8)
                )
            ) {
                append(line)
            }
            if (index != lines.lastIndex) append("\n")
            return@forEachIndexed
        }

        when {
            line.startsWith("### ") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp)) {
                    append(line.removePrefix("### "))
                }
            }
            line.startsWith("## ") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp)) {
                    append(line.removePrefix("## "))
                }
            }
            line.startsWith("# ") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 21.sp)) {
                    append(line.removePrefix("# "))
                }
            }
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                append("•  ")
                appendInline(line.drop(2))
            }
            else -> appendInline(line)
        }

        if (index != lines.lastIndex) append("\n")
    }
}

private fun AnnotatedString.Builder.appendInline(text: String) {
    var i = 0
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold, color = TextPrimary)
    val italic = SpanStyle(fontStyle = FontStyle.Italic)
    val code = SpanStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 14.sp,
        background = Color(0xFF141824),
        color = Color(0xFF9FE8D8)
    )

    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(bold) { append(text.substring(i + 2, end)) }
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(code) { append(text.substring(i + 1, end)) }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }
            text[i] == '*' && i + 1 < text.length && text[i + 1] != ' ' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(italic) { append(text.substring(i + 1, end)) }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }
            else -> {
                append(text[i]); i++
            }
        }
    }
}

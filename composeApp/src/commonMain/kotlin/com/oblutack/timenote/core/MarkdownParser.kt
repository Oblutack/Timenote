package com.oblutack.timenote.core

import com.oblutack.timenote.ui.theme.TnType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp

/** `_words_`, but not the underscores inside a word or an address (my_file_name). */
private val ITALIC = Regex("(?<![\\p{L}\\p{N}_])_(?=\\S)(.+?)(?<=\\S)_(?![\\p{L}\\p{N}_])")

/** [headingColor] is the colour of the headings (the main text colour of the theme); [accentColor] marks bold text, links and ticks. */
fun parseMarkdownToAnnotatedString(text: String, accentColor: Color, headingColor: Color): AnnotatedString {
    return buildAnnotatedString {
        append(text)

        // 1. HEADERS (# H1, ## H2, ### H3)
        Regex("(?m)^# (.*)$").findAll(text).forEach { match ->
            addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, color = headingColor), match.range.first, match.range.last + 1)
        }
        Regex("(?m)^## (.*)$").findAll(text).forEach { match ->
            addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = TnType.Subtitle, color = headingColor), match.range.first, match.range.last + 1)
        }
        Regex("(?m)^### (.*)$").findAll(text).forEach { match ->
            addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = TnType.BodyLarge, color = headingColor), match.range.first, match.range.last + 1)
        }

        // 2. BOLD & ITALIC & STRIKETHROUGH
        Regex("\\*\\*(.*?)\\*\\*").findAll(text).forEach { match ->
            addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor), match.range.first, match.range.last + 1)
        }
        ITALIC.findAll(text).forEach { match ->
            addStyle(SpanStyle(fontStyle = FontStyle.Italic), match.range.first, match.range.last + 1)
        }
        Regex("~~(.*?)~~").findAll(text).forEach { match ->
            addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), match.range.first, match.range.last + 1)
        }

        // 3. SMART MENTIONS @[Title](ID)
        Regex("@\\[(.*?)\\]\\((.*?)\\)").findAll(text).forEach { match ->
            val id = match.groupValues[2]
            addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), match.range.first, match.range.last + 1)
            addStringAnnotation("MENTION", id, match.range.first, match.range.last + 1)
        }

        // --- CLEANUP (Hide syntax symbols) ---
        ITALIC.findAll(text).forEach { match ->
            addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), match.range.first, match.range.first + 1)
            addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), match.range.last, match.range.last + 1)
        }
        Regex("(\\*\\*|(?m)^# |(?m)^## |(?m)^### |~~)").findAll(text).forEach { match ->
            addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), match.range.first, match.range.last + 1)
        }
        Regex("@\\[").findAll(text).forEach { match ->
            addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), match.range.first, match.range.last + 1)
        }
        Regex("\\]\\(.*?\\)").findAll(text).forEach { match ->
            addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), match.range.first, match.range.last + 1)
        }
    }
}
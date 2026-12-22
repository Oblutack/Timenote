package com.oblutack.timenote.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MarkdownParserTest {
    private val accent = Color(0xFF4FA8F9)

    @Test fun plainTextIsUnchanged() =
        assertEquals("hello world", parseMarkdownToAnnotatedString("hello world", accent, Color.White).text)

    @Test fun mentionIsAnnotatedWithTargetId() {
        val result = parseMarkdownToAnnotatedString("see @[Other note](abc123) now", accent, Color.White)
        val annotations = result.getStringAnnotations("MENTION", 0, result.length)
        assertEquals(1, annotations.size)
        assertEquals("abc123", annotations.first().item)
    }

    @Test fun boldGetsBoldWeightAndAccentColor() {
        val result = parseMarkdownToAnnotatedString("a **bold** b", accent, Color.White)
        assertTrue(result.spanStyles.any {
            it.item.fontWeight == FontWeight.Bold && it.item.color == accent
        })
    }

    @Test fun strikethroughSpanIsAdded() {
        val result = parseMarkdownToAnnotatedString("~~gone~~", accent, Color.White)
        assertTrue(result.spanStyles.any { it.item.textDecoration != null })
    }

    @Test fun underscoresInsideWordsAreNeitherItalicNorHidden() {
        val inWord = parseMarkdownToAnnotatedString("open my_file_name now", accent, Color.White)
        assertTrue(inWord.spanStyles.none { it.item.color == Color.Transparent || it.item.fontStyle != null })
        val italic = parseMarkdownToAnnotatedString("so _nice_ now", accent, Color.White)
        assertEquals(2, italic.spanStyles.count { it.item.color == Color.Transparent })
        assertTrue(italic.spanStyles.any { it.item.fontStyle != null })
    }
}

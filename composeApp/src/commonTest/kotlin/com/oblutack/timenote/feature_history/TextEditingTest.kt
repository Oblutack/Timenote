package com.oblutack.timenote.feature_history

import com.oblutack.timenote.feature_history.domain.EditHistory
import com.oblutack.timenote.feature_history.domain.MentionView
import com.oblutack.timenote.feature_history.domain.TextEdit
import com.oblutack.timenote.feature_history.domain.continueListOnEnter
import com.oblutack.timenote.feature_history.domain.isEnterTyped
import com.oblutack.timenote.feature_history.domain.removeDamagedMention
import com.oblutack.timenote.feature_history.domain.toggleLinePrefix
import com.oblutack.timenote.feature_history.domain.toggleWrap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextEditingTest {
    // Enter is typed after "<line>": the text already holds the newline and the cursor sits behind it
    private fun enter(line: String, tail: String = "") = continueListOnEnter("$line\n$tail", line.length + 1)

    @Test fun enterTypedIsRecognised() {
        assertTrue(isEnterTyped("ab", "a\nb", 2))
        assertFalse(isEnterTyped("ab", "axb", 2))
        assertFalse(isEnterTyped("ab", "a\n\nb", 3))
        assertFalse(isEnterTyped("a\nb", "ab", 1), "deleting a newline is not Enter")
    }

    @Test fun aChecklistContinuesUnchecked() {
        assertEquals(TextEdit("- [ ] a\n- [ ] ", 14), enter("- [ ] a"))
        assertEquals(TextEdit("- [x] done\n- [ ] ", 17), enter("- [x] done"))
    }

    @Test fun aBulletAndANumberContinue() {
        assertEquals(TextEdit("- a\n- ", 6), enter("- a"))
        assertEquals(TextEdit("* a\n* ", 6), enter("* a"))
        assertEquals(TextEdit("1. one\n2. ", 10), enter("1. one"))
        assertEquals(TextEdit("9. nine\n10. ", 12), enter("9. nine"))
        assertEquals(TextEdit("  - sub\n  - ", 12), enter("  - sub"), "indent is kept")
    }

    @Test fun enterInTheMiddleSplitsTheItem() {
        assertEquals(TextEdit("- [ ] ab\n- [ ] cd", 15), continueListOnEnter("- [ ] ab\ncd", 9))
    }

    @Test fun enterOnAnEmptyItemEndsTheList() {
        assertEquals(TextEdit("text\n", 5), continueListOnEnter("text\n- [ ] \n", 12))
        assertEquals(TextEdit("", 0), continueListOnEnter("- \n", 3))
        assertEquals(TextEdit("1. a\n", 5), continueListOnEnter("1. a\n2. \n", 9))
    }

    @Test fun enterOnPlainTextChangesNothing() {
        assertNull(enter("just text"))
        assertNull(continueListOnEnter("abc", 3), "no newline before the cursor")
        assertNull(enter("-no space"))
    }

    @Test fun boldWrapsTheSelectionAndUnwrapsIt() {
        val wrapped = toggleWrap(TextEdit("say hello now", 9, 4), "**")
        assertEquals("say **hello** now", wrapped.text)
        assertEquals("hello", wrapped.text.substring(wrapped.selStart, wrapped.selEnd))
        assertEquals(TextEdit("say hello now", 9, 4), toggleWrap(wrapped, "**"))
    }

    @Test fun boldPressedAgainStepsOutOfTheBoldWords() {
        assertEquals(TextEdit("a **fat** b", 9), toggleWrap(TextEdit("a **fat** b", 7), "**"))
        assertEquals(TextEdit("x\n_lean_", 8), toggleWrap(TextEdit("x\n_lean_", 7), "_"))
        // in front of bold words it still opens new ones
        assertEquals("a ******fat**", toggleWrap(TextEdit("a **fat**", 2), "**").text)
        assertEquals("abcd", toggleWrap(toggleWrap(TextEdit("abcd", 2), "**"), "**").text)
    }

    @Test fun boldWithNothingSelectedPutsTheCursorBetween() {
        val e = toggleWrap(TextEdit("abcd", 2), "**")
        assertEquals("ab****cd", e.text)
        assertEquals(4, e.cursor)
    }

    @Test fun linePrefixesToggleOnTheCurrentLine() {
        assertEquals(TextEdit("a\n- [ ] bc", 9), toggleLinePrefix(TextEdit("a\nbc", 3), "- [ ] "))
        assertEquals(TextEdit("a\nbc", 3), toggleLinePrefix(TextEdit("a\n- [ ] bc", 9), "- [ ] "))
        assertEquals(TextEdit("# title", 3), toggleLinePrefix(TextEdit("title", 1), "# "))
    }

    @Test fun typingIsGatheredIntoOneUndoStep() {
        var t = 0L
        val h = EditHistory({ t }, coalesceMillis = 1000)
        h.reset(TextEdit("", 0))
        listOf("h", "he", "hel", "hell", "hello").forEach { t += 100; h.changed(TextEdit(it, it.length)) }
        assertEquals(TextEdit("", 0), h.undo(), "the whole word goes in one step")
        assertFalse(h.canUndo)
        assertEquals(TextEdit("hello", 5), h.redo())
    }

    @Test fun aPauseOrABarActionStartsANewStep() {
        var t = 0L
        val h = EditHistory({ t }, coalesceMillis = 1000)
        h.reset(TextEdit("a", 1))
        t += 100; h.changed(TextEdit("ab", 2))
        t += 5000; h.changed(TextEdit("abc", 3))
        t += 100; h.changed(TextEdit("abc **", 6), separate = true)
        assertEquals(TextEdit("abc", 3), h.undo())
        assertEquals(TextEdit("ab", 2), h.undo())
        assertEquals(TextEdit("a", 1), h.undo())
        assertNull(h.undo())
    }

    @Test fun aNewChangeClearsRedoAndCursorMovesAreNotSteps() {
        var t = 0L
        val h = EditHistory({ t }, coalesceMillis = 10)
        h.reset(TextEdit("a", 1))
        t += 100; h.changed(TextEdit("ab", 2))
        h.undo()
        assertTrue(h.canRedo)
        t += 100; h.changed(TextEdit("ac", 2))
        assertFalse(h.canRedo)
        t += 100; h.changed(TextEdit("ac", 0))
        assertEquals(TextEdit("a", 1), h.undo(), "moving the cursor added no step")
    }

    @Test fun theUndoHistoryIsLimited() {
        var t = 0L
        val h = EditHistory({ t }, coalesceMillis = 0, limit = 3)
        h.reset(TextEdit("", 0))
        for (i in 1..10) { t += 10; h.changed(TextEdit("x".repeat(i), i)) }
        var steps = 0
        while (h.undo() != null) steps++
        assertEquals(3, steps)
    }

    @Test fun mentionsAreShownShort() {
        val v = MentionView("see @[Chapter 3](abc-1) now")
        assertEquals("see @Chapter 3 now", v.shown)
        assertEquals(1, v.spans.size)
    }

    @Test fun positionsMapBetweenStoredAndShown() {
        val text = "see @[Chapter 3](abc-1) now"
        val v = MentionView(text)
        assertEquals(4, v.toShown(4))
        assertEquals(v.shown.indexOf(" now"), v.toShown(text.indexOf(" now")))
        assertEquals(v.shown.length, v.toShown(text.length))
        assertEquals(text.length, v.toOriginal(v.shown.length))
        assertEquals(text.indexOf(" now"), v.toOriginal(v.shown.indexOf(" now")))
        assertEquals(text.indexOf(" now"), v.toOriginal(v.shown.indexOf("Chapter") + 3), "inside the chip goes to its end")
        assertEquals(v.shown.indexOf(" now"), v.toShown(text.indexOf("abc")), "inside the stored syntax goes to the chip end")
    }

    @Test fun textWithoutMentionsMapsToItself() {
        val v = MentionView("plain\ntext")
        assertEquals("plain\ntext", v.shown)
        assertEquals(7, v.toShown(7))
        assertEquals(7, v.toOriginal(7))
    }

    @Test fun backspaceOverAMentionRemovesTheWholeMention() {
        val before = "see @[Chapter 3](abc-1) now"
        val after = before.removeRange(before.indexOf(")"), before.indexOf(")") + 1)
        assertEquals(TextEdit("see  now", 4), removeDamagedMention(before, after, before.indexOf(")")))
    }

    @Test fun deletingNormalTextOrAddingLeavesMentionsAlone() {
        val before = "see @[Chapter 3](abc-1) now"
        assertNull(removeDamagedMention(before, before.removeRange(0, 1), 0))
        assertNull(removeDamagedMention(before, before + "!", before.length + 1))
        assertNull(removeDamagedMention(before, before.removeRange(before.length - 1, before.length), before.length - 1))
    }

    @Test fun aSelectionDeleteReachingIntoAMentionTakesTheWholeMention() {
        val before = "a @[X](id) b"
        val partial = before.removeRange(5, 9) // "X](i" is gone
        assertEquals(TextEdit("a  b", 2), removeDamagedMention(before, partial, 5))
    }

    @Test fun aTapOnALinePutsTheCursorAtItsEnd() {
        val t = "one\n\nthree"
        assertEquals(listOf(3, 4, 10, 10), (0..3).map { com.oblutack.timenote.feature_history.domain.endOfLine(t, it) })
        assertEquals(0, com.oblutack.timenote.feature_history.domain.endOfLine("", 0))
    }
}

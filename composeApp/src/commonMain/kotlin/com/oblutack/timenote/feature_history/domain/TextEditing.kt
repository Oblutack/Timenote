package com.oblutack.timenote.feature_history.domain

/** A text with the cursor (or the end of the selection) at [cursor]; [anchor] is where the selection starts (equal when none). */
data class TextEdit(val text: String, val cursor: Int, val anchor: Int = cursor) {
    val selStart: Int get() = minOf(cursor, anchor)
    val selEnd: Int get() = maxOf(cursor, anchor)
}

// ---------------------------------------------------------------------------------------------------------------------
// Lists: Enter continues the list, Enter on an empty item ends it
// ---------------------------------------------------------------------------------------------------------------------

private val CHECK_ITEM = Regex("""^(\s*)- \[[ xX]\] ?(.*)$""")
private val BULLET_ITEM = Regex("""^(\s*)([-*+]) (.*)$""")
private val NUMBER_ITEM = Regex("""^(\s*)(\d{1,6})\. (.*)$""")

/** True when [after] is [before] with exactly one newline typed at the cursor. */
fun isEnterTyped(before: String, after: String, cursorAfter: Int): Boolean =
    after.length == before.length + 1 && cursorAfter in 1..after.length && after[cursorAfter - 1] == '\n' &&
        after.removeRange(cursorAfter - 1, cursorAfter) == before

/**
 * The text after Enter was typed (the newline is already in [text], the cursor just after it). On a list item ("- [ ] x", "- x",
 * "1. x") the next line starts with the same kind of item; on an item with nothing in it the marker is removed instead and the
 * list ends. Null when the line before was not a list item: nothing to change.
 */
fun continueListOnEnter(text: String, cursor: Int): TextEdit? {
    if (cursor < 1 || cursor > text.length || text[cursor - 1] != '\n') return null
    val lineEnd = cursor - 1
    val lineStart = text.lastIndexOf('\n', lineEnd - 1).let { if (it < 0) 0 else it + 1 }
    val line = text.substring(lineStart, lineEnd)

    fun endList() = TextEdit(text.substring(0, lineStart) + text.substring(cursor), lineStart)
    fun next(prefix: String) = TextEdit(text.substring(0, cursor) + prefix + text.substring(cursor), cursor + prefix.length)

    CHECK_ITEM.matchEntire(line)?.let { m -> return if (m.groupValues[2].isBlank()) endList() else next("${m.groupValues[1]}- [ ] ") }
    BULLET_ITEM.matchEntire(line)?.let { m -> return if (m.groupValues[3].isBlank()) endList() else next("${m.groupValues[1]}${m.groupValues[2]} ") }
    NUMBER_ITEM.matchEntire(line)?.let { m ->
        return if (m.groupValues[3].isBlank()) endList() else next("${m.groupValues[1]}${(m.groupValues[2].toLongOrNull() ?: 0L) + 1}. ")
    }
    return null
}

// ---------------------------------------------------------------------------------------------------------------------
// The formatting bar
// ---------------------------------------------------------------------------------------------------------------------

/**
 * Bold or italic: wraps the selection in [marker]; with nothing selected the markers go in empty with the cursor between them.
 * A selection that is already wrapped is unwrapped. Pressed again at the end of the wrapped words, the cursor steps out of them.
 */
fun toggleWrap(e: TextEdit, marker: String): TextEdit {
    val s = e.selStart
    val t = e.selEnd
    val n = marker.length
    if (s >= n && t + n <= e.text.length && e.text.substring(s - n, s) == marker && e.text.substring(t, t + n) == marker) {
        return TextEdit(e.text.removeRange(t, t + n).removeRange(s - n, s), t - n, s - n)
    }
    if (s == t && e.text.startsWith(marker, s)) {
        val lineStart = if (s == 0) 0 else e.text.lastIndexOf('\n', s - 1) + 1
        val before = e.text.substring(lineStart, s).split(marker).size - 1
        if (before % 2 == 1) return TextEdit(e.text, s + n)
    }
    val inner = e.text.substring(s, t)
    val text = e.text.substring(0, s) + marker + inner + marker + e.text.substring(t)
    return if (inner.isEmpty()) TextEdit(text, s + n) else TextEdit(text, t + n, s + n)
}

/** Puts [prefix] ("- [ ] ", "- ", "# ") at the start of the line the cursor is on, or takes it off when it is already there. */
fun toggleLinePrefix(e: TextEdit, prefix: String): TextEdit {
    val lineStart = e.text.lastIndexOf('\n', e.selStart - 1).let { if (it < 0) 0 else it + 1 }
    return if (e.text.startsWith(prefix, lineStart)) {
        TextEdit(e.text.removeRange(lineStart, lineStart + prefix.length), (e.cursor - prefix.length).coerceAtLeast(lineStart))
    } else {
        TextEdit(e.text.substring(0, lineStart) + prefix + e.text.substring(lineStart), e.cursor + prefix.length)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Undo and redo
// ---------------------------------------------------------------------------------------------------------------------

/**
 * Undo history for the editor. Typing is gathered: a run of keystrokes less than [coalesceMillis] apart is one step, so Undo takes
 * back a few words, not a letter. A bar action (bold, list, ...) is always a step of its own.
 */
class EditHistory(private val now: () -> Long, private val coalesceMillis: Long = 1000L, private val limit: Int = 200) {
    private val undoStack = ArrayDeque<TextEdit>()
    private val redoStack = ArrayDeque<TextEdit>()
    private var current: TextEdit? = null
    private var lastChangeAt = 0L

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Starts the history from the text as it is when editing begins. */
    fun reset(start: TextEdit) { undoStack.clear(); redoStack.clear(); current = start; lastChangeAt = 0L }

    /** The editor now holds [value]. [separate] makes this change its own step. */
    fun changed(value: TextEdit, separate: Boolean = false) {
        val before = current
        if (before == null) { current = value; return }
        if (value.text == before.text) { current = value; return } // only the cursor moved
        val t = now()
        if (undoStack.isEmpty() || separate || t - lastChangeAt > coalesceMillis) {
            undoStack.addLast(before)
            while (undoStack.size > limit) undoStack.removeFirst()
        }
        redoStack.clear()
        lastChangeAt = if (separate) 0L else t
        current = value
    }

    fun undo(): TextEdit? {
        val back = undoStack.removeLastOrNull() ?: return null
        current?.let { redoStack.addLast(it) }
        current = back
        lastChangeAt = 0L
        return back
    }

    fun redo(): TextEdit? {
        val forward = redoStack.removeLastOrNull() ?: return null
        current?.let { undoStack.addLast(it) }
        current = forward
        lastChangeAt = 0L
        return forward
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Mentions shown as chips: @[Title](id) is shown as @Title
// ---------------------------------------------------------------------------------------------------------------------

private val MENTION = Regex("""@\[(.*?)]\((.*?)\)""")

/** One mention in the stored text and where its short form sits in the shown text. */
data class MentionSpan(val start: Int, val end: Int, val shownStart: Int, val shownEnd: Int)

/** The text as the editor shows it, with the mentions in short form, and how positions map between the two. */
class MentionView(val original: String) {
    val spans: List<MentionSpan>
    val shown: String

    init {
        val out = StringBuilder()
        val list = ArrayList<MentionSpan>()
        var last = 0
        for (m in MENTION.findAll(original)) {
            out.append(original, last, m.range.first)
            val shownStart = out.length
            out.append('@').append(m.groupValues[1])
            list.add(MentionSpan(m.range.first, m.range.last + 1, shownStart, out.length))
            last = m.range.last + 1
        }
        out.append(original, last, original.length)
        spans = list
        shown = out.toString()
    }

    /** A position in the stored text to the same place in the shown text; inside a mention it goes to the end of its short form. */
    fun toShown(offset: Int): Int {
        var delta = 0
        for (s in spans) {
            if (offset >= s.end) delta = s.shownEnd - s.end
            else if (offset > s.start) return s.shownEnd
            else break
        }
        return offset + delta
    }

    /** A position in the shown text back to the stored text; inside a short form it goes to the end of the stored mention. */
    fun toOriginal(offset: Int): Int {
        var delta = 0
        for (s in spans) {
            if (offset >= s.shownEnd) delta = s.end - s.shownEnd
            else if (offset > s.shownStart) return s.end
            else break
        }
        return offset + delta
    }
}

/**
 * Backspace or a selection delete that reaches into a mention takes the whole mention out, so it never turns into half a link.
 * Returns the repaired text and cursor, or null when no mention was damaged.
 */
fun removeDamagedMention(before: String, after: String, cursorAfter: Int): TextEdit? {
    if (after.length >= before.length) return null
    // the deleted run is what differs between the two texts
    var prefix = 0
    while (prefix < after.length && prefix < before.length && before[prefix] == after[prefix]) prefix++
    var suffix = 0
    while (suffix < after.length - prefix && suffix < before.length - prefix && before[before.length - 1 - suffix] == after[after.length - 1 - suffix]) suffix++
    val deletedStart = prefix
    val deletedEnd = before.length - suffix
    val hit = MENTION.findAll(before).firstOrNull { it.range.first < deletedEnd && it.range.last + 1 > deletedStart } ?: return null
    val start = minOf(hit.range.first, deletedStart)
    val end = maxOf(hit.range.last + 1, deletedEnd)
    return TextEdit(before.removeRange(start, end), start)
}

/** Where line number [line] (from 0) of [text] ends; the end of the text when there is no such line. */
fun endOfLine(text: String, line: Int): Int {
    var end = -1
    repeat(line + 1) {
        val next = text.indexOf('\n', end + 1)
        if (next < 0) return text.length
        end = next
    }
    return end
}

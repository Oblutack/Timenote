package com.oblutack.timenote.core

/** A shared note longer than this is cut, so a whole article pasted by mistake does not become one huge note. */
const val MAX_SHARED_NOTE_LENGTH = 2_000

private fun isSingleLink(text: String): Boolean =
    (text.startsWith("http://") || text.startsWith("https://")) && text.none { it.isWhitespace() }

/**
 * The note text for something another app shared: its text, and its subject when there is one. A page shared from a browser
 * comes as a title (subject) and a link (text): that becomes a pressable "[title](link)". Null when nothing readable was shared.
 */
fun sharedNoteText(subject: String?, text: String?): String? {
    val body = text?.trim().orEmpty()
    val title = subject?.trim().orEmpty()
    if (body.isEmpty()) return null
    val note = when {
        title.isEmpty() || title == body -> body
        isSingleLink(body) -> "[${title.replace("[", "(").replace("]", ")")}]($body)"
        body.contains(title) -> body
        else -> "$title\n$body"
    }
    return if (note.length <= MAX_SHARED_NOTE_LENGTH) note else note.take(MAX_SHARED_NOTE_LENGTH).trimEnd() + "…"
}

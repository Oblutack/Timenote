package com.oblutack.timenote.feature_timer.domain

import com.oblutack.timenote.feature_history.domain.DayPage

/**
 * A saved way to start a session ("Gym: legs"): the title, folder, tags and focus block it begins with, and a checklist that
 * becomes the first lines of the session's text. Kept on this device only (like goals).
 */
data class SessionTemplate(
    val id: String,
    val name: String,
    val title: String,
    val folderId: String?,
    val tagIds: List<String>,
    val focusMinutes: Int?,
    /** Checklist lines in Markdown ("- [ ] item"), one per line; empty for none. */
    val checklist: String,
    val createdAt: Long
)

const val MAX_TEMPLATES = 20
const val MAX_CHECKLIST_ITEMS = 30
private const val MAX_ITEM_LENGTH = 120

private val LIST_MARK = Regex("""^\s*(?:[-*+]\s+(?:\[[ xX]\]\s*)?)?""")

/** One item per line as typed ("warm up", "- [ ] squats") becomes Markdown task lines; blanks and extra length are dropped. */
fun checklistFromLines(text: String): String =
    text.lineSequence()
        .map { it.replace(LIST_MARK, "").trim().take(MAX_ITEM_LENGTH) }
        .filter { it.isNotEmpty() }
        .take(MAX_CHECKLIST_ITEMS)
        .joinToString("\n") { "- [ ] $it" }

/** The checklist as plain lines for editing: the inverse of [checklistFromLines]. */
fun checklistToLines(markdown: String): String =
    markdown.lineSequence().map { it.replace(LIST_MARK, "").trim() }.filter { it.isNotEmpty() }.joinToString("\n")

/** How many items a checklist has. */
fun checklistCount(markdown: String): Int = markdown.lineSequence().count { it.isNotBlank() }

/** The session planned on the Day page, as something to start from: its title and folder. Null when nothing is planned. */
fun plannedSession(page: DayPage): SessionTemplate? = page.planTitle?.let { title ->
    SessionTemplate(
        id = "next-up", name = title, title = title, folderId = page.planFolderId,
        tagIds = emptyList(), focusMinutes = null, checklist = "", createdAt = 0L
    )
}

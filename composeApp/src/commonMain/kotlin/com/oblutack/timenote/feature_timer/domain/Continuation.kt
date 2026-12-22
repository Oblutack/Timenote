package com.oblutack.timenote.feature_timer.domain

import com.oblutack.timenote.feature_history.domain.Timenote

/** A recent session offered as a "Continue" chip on the idle timer. */
data class ContinueChip(val id: String, val title: String)

private val UNFINISHED_ITEM = Regex("""^\s*[-*+]\s+\[ \]\s*\S.*$""")

/**
 * The unchecked checklist lines ("- [ ] item") of a session's description, one per line: what is still open, to start the
 * continuation with. Checked items and every other line are left behind. Empty when nothing is open.
 */
fun uncheckedItems(description: String): String =
    description.lineSequence().map { it.trimEnd() }.filter { UNFINISHED_ITEM.matches(it) }.joinToString("\n")

/** The title shown for a session that has none ("Untitled session" is what saving gives it). */
private const val UNTITLED = "Untitled session"

/**
 * The sessions worth offering to continue: the newest first, one per title (two sessions called the same are one piece of work),
 * without the ones in the trash or without a real title. [limit] chips at most.
 */
fun continueChips(sessions: List<Timenote>, limit: Int = 2): List<ContinueChip> =
    sessions
        .filter { !it.isDeleted && it.deletedAt == null && it.title.isNotBlank() && !it.title.equals(UNTITLED, ignoreCase = true) }
        .sortedByDescending { it.createdAt }
        .distinctBy { it.title.trim().lowercase() }
        .take(limit)
        .map { ContinueChip(it.id, it.title.trim()) }

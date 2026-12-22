package com.oblutack.timenote.feature_timer.domain

import com.oblutack.timenote.feature_history.domain.Timenote

/** A quick note taken while no session ran, waiting to be used. Kept on this device only. */
data class InboxItem(val id: String, val text: String, val createdAt: Long)

const val MAX_INBOX_ITEMS = 200
const val MAX_INBOX_TEXT = 2000

/** What goes into the Inbox: trimmed, cut to [MAX_INBOX_TEXT]; null when nothing is left. */
fun cleanInboxText(raw: String): String? = raw.trim().take(MAX_INBOX_TEXT).trim().takeIf { it.isNotEmpty() }

/** A saved session's text with an Inbox note added on a new line (as a plain line, not a checklist item). */
fun descriptionWithNote(description: String, note: String): String =
    if (description.isBlank()) note else description.trimEnd() + "\n\n" + note

/** The sessions an Inbox note can be added to: the newest first, without the ones in the trash, [limit] at most. */
fun attachTargets(sessions: List<Timenote>, limit: Int = 6): List<Timenote> =
    sessions.filter { !it.isDeleted && it.deletedAt == null }.sortedByDescending { it.createdAt }.take(limit)

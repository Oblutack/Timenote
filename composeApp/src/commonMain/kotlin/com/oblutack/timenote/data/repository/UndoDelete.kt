package com.oblutack.timenote.data.repository

/** A session that branched from a deleted one and stayed: which session and note it was connected to. */
data class CutBranch(val id: String, val parentId: String, val waypointId: String?)

/**
 * What the app offers to bring back after something was moved to the trash: a message, the sessions and the folder to restore,
 * and the branches that were disconnected and are to be connected again.
 */
data class UndoDelete(
    val message: String,
    val ids: List<String>,
    val folderId: String? = null,
    val branches: List<CutBranch> = emptyList()
)

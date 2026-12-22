package com.oblutack.timenote.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** The screens whose parts can be shown or hidden (Settings, Customize). */
enum class ShownGroup(val title: String) {
    Insights("Insights"),
    History("History"),
    Timer("Timer screen"),
    Details("Session details")
}

/**
 * One part of a screen the person can show or hide. [key] is what is stored, so it never changes once shipped; everything is
 * shown until it is hidden.
 */
enum class ShownItem(val key: String, val group: ShownGroup, val label: String, val hint: String? = null) {
    InsightsGoals("insights_goals", ShownGroup.Insights, "Goals", "Week tab"),
    InsightsTotals("insights_totals", ShownGroup.Insights, "Time worked", "The week's total and its day bars"),
    InsightsByFolder("insights_by_folder", ShownGroup.Insights, "By folder"),
    InsightsByTag("insights_by_tag", ShownGroup.Insights, "By tag"),
    InsightsHours("insights_hours", ShownGroup.Insights, "Best hours"),
    InsightsHighlights("insights_highlights", ShownGroup.Insights, "Highlights", "Longest session, streak and the like"),
    InsightsStarred("insights_starred", ShownGroup.Insights, "Key moments", "Starred waypoints; week and Trends tabs"),
    InsightsMarked("insights_marked", ShownGroup.Insights, "Ideas and blockers"),
    InsightsOnThisDay("insights_on_this_day", ShownGroup.Insights, "On this day", "Trends tab"),
    InsightsMilestones("insights_milestones", ShownGroup.Insights, "Milestones", "Trends tab"),
    InsightsEnergy("insights_energy", ShownGroup.Insights, "Energy", "Trends tab; only when you note your energy"),
    InsightsRatingTrends("insights_rating_trends", ShownGroup.Insights, "What goes with good sessions", "Trends tab"),

    HistoryStrip("history_strip", ShownGroup.History, "Last 14 days strip"),
    HistoryGoalMarks("history_goal_marks", ShownGroup.History, "Goal marks on the strip", "A dot on days that reached your daily goals"),
    HistoryDayTotals("history_day_totals", ShownGroup.History, "Day totals", "The time and colour bar in each day's header"),
    HistoryRowTime("history_row_time", ShownGroup.History, "Time of day on a row"),
    HistoryRowFolder("history_row_folder", ShownGroup.History, "Folder on a row"),
    HistoryRowNotes("history_row_notes", ShownGroup.History, "Number of notes on a row"),
    HistoryRowChecklist("history_row_checklist", ShownGroup.History, "Checklist progress on a row"),
    HistoryRowVoice("history_row_voice", ShownGroup.History, "Voice mark on a row"),
    HistoryRowBranches("history_row_branches", ShownGroup.History, "Branch info on a row"),
    HistoryCardPreview("history_card_preview", ShownGroup.History, "Description preview", "On the large cards"),
    HistoryCardTags("history_card_tags", ShownGroup.History, "Tags", "On the large cards"),

    TimerGoals("timer_goals", ShownGroup.Timer, "Goal progress", "Thin bars under the clock"),
    TimerQuickButtons("timer_quick_buttons", ShownGroup.Timer, "Note, Interrupted and Voice buttons"),
    TimerNoteBar("timer_note_bar", ShownGroup.Timer, "Quick note bar", "While a session runs"),
    TimerTimeline("timer_timeline", ShownGroup.Timer, "Timeline"),
    TimerTemplates("timer_templates", ShownGroup.Timer, "Templates", "Saved ways to start a session"),
    TimerNextUp("timer_next_up", ShownGroup.Timer, "Next up", "The first session you planned the evening before"),
    TimerInbox("timer_inbox", ShownGroup.Timer, "Inbox", "Quick notes taken while no session runs"),
    TimerContinueChips("timer_continue_chips", ShownGroup.Timer, "Continue buttons", "Recent sessions you can pick up again"),
    TimerFocusBlocks("timer_focus_blocks", ShownGroup.Timer, "Focus block lengths", "Shown under Start"),

    DetailStrip("detail_strip", ShownGroup.Details, "Session strip and work/pause split"),
    DetailFocusBreaks("detail_focus_breaks", ShownGroup.Details, "Focus and break times"),
    DetailReview("detail_review", ShownGroup.Details, "Intention, rating and reflection"),
    DetailMentions("detail_mentions", ShownGroup.Details, "Mentioned in");
}

/** What the person has hidden. */
data class HiddenItems(val hidden: Set<ShownItem> = emptySet()) {
    fun shows(item: ShownItem): Boolean = item !in hidden
}

/** The stored keys as items; a key this version does not know (from a newer one) is ignored. */
fun hiddenItemsFromKeys(keys: Collection<String>): Set<ShownItem> =
    ShownItem.entries.filter { it.key in keys }.toSet()

val LocalHiddenItems = staticCompositionLocalOf { HiddenItems() }

/** True unless the person hid [item] in Customize. */
@Composable
fun shown(item: ShownItem): Boolean = LocalHiddenItems.current.shows(item)

package com.oblutack.timenote.feature_timer

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.core.SessionHeader
import com.oblutack.timenote.feature_history.domain.sessionAsMarkdown
import com.oblutack.timenote.feature_history.domain.sessionAsText
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.NoteLabel
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import com.oblutack.timenote.feature_timer.presentation.noteLabelColor
import com.oblutack.timenote.testutil.testNote
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteLabelTest {
    private val header = SessionHeader("Wed 25 Nov", "6:40 – 7:28 PM")

    @Test fun theFourLabelsHaveTheirNamesAndDistinctColours() {
        assertEquals(listOf("Idea", "Blocker", "Done", "Question"), NoteLabel.entries.map { it.displayName })
        assertEquals(4, NoteLabel.entries.map { noteLabelColor(it) }.toSet().size)
    }

    @Test fun aLabelSurvivesTheStoredJson() {
        val event = TimelineEvent("e", "Note: x", "00:01:00", EventType.NOTE, label = NoteLabel.BLOCKER)
        val back = Json.decodeFromString<List<TimelineEvent>>(Json.encodeToString(listOf(event))).single()
        assertEquals(NoteLabel.BLOCKER, back.label)
    }

    @Test fun notesStoredBeforeLabelsExistedStillLoad() {
        val old = """[{"id":"e","title":"Note: x","timestamp":"00:01:00","type":"NOTE"}]"""
        assertNull(Json.decodeFromString<List<TimelineEvent>>(old).single().label)
    }

    @Test fun anUnlabelledNoteAddsNothingToTheStoredJson() {
        val event = TimelineEvent("e", "Note: x", "00:01:00", EventType.NOTE)
        assertTrue("label" !in Json.encodeToString(event), "files of unlabelled notes stay as they were")
    }

    @Test fun aLabelledNoteReadsWithItsLabelInAnExport() {
        val note = testNote("a", title = "T").copy(
            timelineEvents = listOf(
                TimelineEvent("e2", "Note: plain", "00:02:00", EventType.NOTE),
                TimelineEvent("e1", "Note: ship it", "00:01:00", EventType.NOTE, color = Color.Green, label = NoteLabel.DONE)
            )
        )
        val text = sessionAsText(note, null, header)
        assertTrue("00:01:00  [Done] ship it" in text, text)
        assertTrue("00:02:00  plain" in text, text)
        assertTrue("[Done] ship it" in sessionAsMarkdown(note, null, header))
        assertNotEquals(-1, text.indexOf("plain"))
    }
}

package com.oblutack.timenote.sync

import androidx.compose.ui.graphics.Color
import com.oblutack.timenote.data.database.FieldNames
import com.oblutack.timenote.data.database.FieldVersionEntity
import com.oblutack.timenote.data.database.FolderEntity
import com.oblutack.timenote.data.database.SyncKind
import com.oblutack.timenote.data.database.TagEntity
import com.oblutack.timenote.data.database.toDomain
import com.oblutack.timenote.data.database.toEntity
import com.oblutack.timenote.feature_history.domain.Timenote
import com.oblutack.timenote.feature_history.domain.TimenoteFolder
import com.oblutack.timenote.feature_timer.domain.EventType
import com.oblutack.timenote.feature_timer.domain.TimelineEvent
import com.oblutack.timenote.testutil.testNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncMapperTest {
    private val work = TimenoteFolder("1", "Work", null, 0, Color(0xFF4FA8F9))
    private val study = TimenoteFolder("2", "Study", "exams", 0, Color(0xFF4CAF50))
    private val lookup: (String) -> TimenoteFolder? = { id -> listOf(work, study).find { it.id == id } }

    private fun fullNote() = testNote("n1", createdAt = 1_790_000_000_000L).copy(
        title = "Deep work",
        description = "# Plan\n- [x] one",
        folderId = "f1",
        isPinned = true,
        voiceNotes = listOf("SessionMemo_1.m4a", "VoiceMemo_2.m4a"),
        activeSeconds = 90,
        pauseSeconds = 30,
        duration = "00:02:00",
        tags = listOf(study, work),
        parentTimenoteId = "parent",
        parentWaypointId = "wp",
        timelineEvents = listOf(
            TimelineEvent("e1", "Session Started", "00:00:00", EventType.START),
            TimelineEvent("e2", "Note: bug", "00:01:56", EventType.NOTE, color = Color(0xFF4FA8F9), audioPath = "VoiceMemo_2.m4a"),
            TimelineEvent("e3", "Session Ended", "00:02:00", EventType.END, isLastItem = true)
        )
    )

    private fun stamped(n: Timenote, updatedAt: Long = 1_790_000_500_000L) = n.toEntity(updatedAt)

    @Test fun durationTextParses() {
        assertEquals(116, parseDurationSeconds("00:01:56"))
        assertEquals(3_725, parseDurationSeconds("01:02:05"))
        assertEquals(116, parseDurationSeconds("01:56"))
        assertEquals(0, parseDurationSeconds("junk"))
        assertEquals(0, parseDurationSeconds(""))
    }

    @Test fun aNoteSurvivesExportAndImportExactly() {
        val original = stamped(fullNote())
        val sync = original.toSync(emptyList(), "dev")
        val (back, _) = sync.toEntity(lookup)
        assertEquals(original, back)
    }

    @Test fun theSyncFileHasPortableValues() {
        val sync = stamped(fullNote()).toSync(emptyList(), "dev")
        assertEquals("Deep work", sync.fields.title.value)
        assertEquals(setOf("1", "2"), sync.tags.keys)
        assertEquals(listOf("SessionMemo_1.m4a", "VoiceMemo_2.m4a"), sync.voiceNotes.keys.toList())
        val noteEvent = sync.session.events[1]
        assertEquals(116, noteEvent.offsetSeconds)
        assertEquals("#4FA8F9", noteEvent.color)
        assertEquals("VoiceMemo_2.m4a", noteEvent.audio)
        assertEquals("NOTE", noteEvent.type)
    }

    @Test fun legacyAbsoluteVoicePathsBecomeFileNamesInTheFile() {
        val legacy = fullNote().copy(
            voiceNotes = listOf("/data/user/0/old/files/voice_memos/SessionMemo_1.m4a"),
            timelineEvents = listOf(TimelineEvent("e", "n", "00:00:05", EventType.NOTE, audioPath = "C:\\x\\Memo.m4a"))
        )
        val sync = stamped(legacy).toSync(emptyList(), "dev")
        assertEquals(listOf("SessionMemo_1.m4a"), sync.voiceNotes.keys.toList())
        assertEquals("Memo.m4a", sync.session.events.single().audio)
    }

    @Test fun rowsWithoutFieldVersionsUseTheRowTimeAndTheExportingDevice() {
        val sync = stamped(fullNote(), updatedAt = 777).toSync(emptyList(), "dev")
        assertEquals(777, sync.fields.title.t)
        assertEquals("dev", sync.fields.title.d)
        assertEquals(777, sync.tags.getValue("1").t)
    }

    @Test fun recordedFieldVersionsAreCarriedIntoTheFile() {
        val versions = listOf(
            FieldVersionEntity(SyncKind.NOTE, "n1", FieldNames.TITLE, 5_000, "phone"),
            FieldVersionEntity(SyncKind.NOTE, "n1", FieldNames.tag("1"), 6_000, "tablet"),
            FieldVersionEntity(SyncKind.NOTE, "n1", FieldNames.tag("gone"), 7_000, "tablet", present = false),
            FieldVersionEntity(SyncKind.NOTE, "n1", FieldNames.voice("old.m4a"), 8_000, "phone", present = false)
        )
        val sync = stamped(fullNote()).toSync(versions, "dev")

        assertEquals(5_000L to "phone", sync.fields.title.t to sync.fields.title.d)
        assertEquals(6_000L to "tablet", sync.tags.getValue("1").t to sync.tags.getValue("1").d)
        assertEquals(false, sync.tags.getValue("gone").present, "removals travel as tombstones")
        assertEquals(false, sync.voiceNotes.getValue("old.m4a").present)
    }

    @Test fun importingRebuildsFieldVersionsSoLaterMergesStayCorrect() {
        val sync = stamped(fullNote()).toSync(
            listOf(FieldVersionEntity(SyncKind.NOTE, "n1", FieldNames.tag("gone"), 7_000, "tablet", present = false)), "dev"
        )
        val (entity, versions) = sync.toEntity(lookup)

        assertTrue(versions.any { it.field == FieldNames.TITLE && it.entityKind == SyncKind.NOTE })
        assertEquals(false, versions.single { it.field == FieldNames.tag("gone") }.present)
        assertTrue(entity.updatedAt >= versions.maxOf { it.updatedAt })
        assertTrue(entity.toDomain().tags.none { it.id == "gone" }, "a removed tag is not shown")
    }

    @Test fun aTrashedNoteStaysTrashed() {
        val trashed = fullNote().copy(isDeleted = true, deletedAt = 1_790_100_000_000L)
        val original = trashed.toEntity(1_790_100_000_000L)
        val (back, _) = original.toSync(emptyList(), "dev").toEntity(lookup)
        assertTrue(back.isDeleted)
        assertEquals(1_790_100_000_000L, back.deletedAt)
        assertEquals(original, back)
    }

    @Test fun anActiveNoteHasNoDeletedAtInTheFile() {
        assertNull(stamped(fullNote()).toSync(emptyList(), "dev").fields.deletedAt.value)
    }

    @Test fun aTagThatIsNotKnownYetIsKeptByIdInsteadOfDropped() {
        val sync = stamped(fullNote()).toSync(emptyList(), "dev")
        val (entity, _) = sync.toEntity { null }
        assertEquals(setOf("1", "2"), entity.toDomain().tags.map { it.id }.toSet())
    }

    @Test fun unknownEventTypesFromANewerAppBecomeNotes() {
        val sync = stamped(fullNote()).toSync(emptyList(), "dev")
        val odd = sync.copy(session = sync.session.copy(events = listOf(SyncEvent("x", "t", "TELEPORT", 1))))
        assertEquals(EventType.NOTE, odd.toEntity(lookup).first.toDomain().timelineEvents.single().type)
    }

    @Test fun aNoteLabelTravelsThroughTheSyncFile() {
        val note = fullNote()
        val labelled = note.copy(timelineEvents = note.timelineEvents.mapIndexed { i, e ->
            if (i == 0) e.copy(label = com.oblutack.timenote.feature_timer.domain.NoteLabel.IDEA) else e
        })
        val sync = stamped(labelled).toSync(emptyList(), "dev")
        assertEquals("IDEA", sync.session.events[0].label)
        assertNull(sync.session.events[1].label)
        val back = sync.toEntity(lookup).first.toDomain()
        assertEquals(com.oblutack.timenote.feature_timer.domain.NoteLabel.IDEA, back.timelineEvents[0].label)
        assertNull(back.timelineEvents[1].label)
    }

    @Test fun aLabelNameFromANewerAppIsDroppedNotFatal() {
        val sync = stamped(fullNote()).toSync(emptyList(), "dev")
        val odd = sync.copy(session = sync.session.copy(events = listOf(SyncEvent("x", "t", "NOTE", 1, label = "FUTURE_LABEL"))))
        assertNull(odd.toEntity(lookup).first.toDomain().timelineEvents.single().label)
    }

    @Test fun theSessionAContinuationContinuesTravelsThroughTheSyncFile() {
        val sync = stamped(fullNote().copy(continuesId = "earlier")).toSync(emptyList(), "dev")
        assertEquals("earlier", sync.fields.continuesId.value)
        assertEquals("earlier", sync.toEntity(lookup).first.toDomain().continuesId)
        assertNull(stamped(fullNote()).toSync(emptyList(), "dev").toEntity(lookup).first.toDomain().continuesId)
    }

    @Test fun aSyncFileWrittenBeforeContinuingExistedStillReads() {
        val sync = stamped(fullNote()).toSync(emptyList(), "dev")
        val text = com.oblutack.timenote.sync.SyncJson.encodeToString(sync.copy(fields = sync.fields.copy(continuesId = com.oblutack.timenote.sync.SyncField(null, 0L, ""))))
        assertTrue("continuesId" !in text, "an unset link adds nothing to the file")
        val back = com.oblutack.timenote.sync.SyncJson.decodeFromString<com.oblutack.timenote.sync.SyncNote>(text)
        assertNull(back.fields.continuesId.value)
    }

    @Test fun theReviewOfASessionTravelsThroughTheSyncFile() {
        val note = fullNote().copy(
            intention = "Finish ch 3", intentionOutcome = com.oblutack.timenote.feature_history.domain.IntentionOutcome.PARTLY,
            rating = 4, reflection = "Slow start"
        )
        val sync = stamped(note).toSync(emptyList(), "dev")
        assertEquals("Finish ch 3", sync.fields.intention.value)
        assertEquals("PARTLY", sync.fields.intentionOutcome.value)
        assertEquals(4, sync.fields.rating.value)
        val back = sync.toEntity(lookup).first.toDomain()
        assertEquals(note.intention, back.intention)
        assertEquals(note.intentionOutcome, back.intentionOutcome)
        assertEquals(4, back.rating)
        assertEquals("Slow start", back.reflection)
    }

    @Test fun theEnergyOfASessionTravelsThroughTheSyncFileAndIsAbsentWhenUnset() {
        val note = fullNote().copy(energy = 2)
        val sync = stamped(note).toSync(emptyList(), "dev")
        assertEquals(2, sync.fields.energy.value)
        assertEquals(2, sync.toEntity(lookup).first.toDomain().energy)
        val stampedUnset = stamped(fullNote()).toSync(emptyList(), "dev")
        val unset = stampedUnset.copy(fields = stampedUnset.fields.copy(energy = com.oblutack.timenote.sync.SyncField(null, 0L, "")))
        val text = com.oblutack.timenote.sync.SyncJson.encodeToString(unset)
        assertTrue("energy" !in text, "a file written before energy existed has no energy in it, and reads as unset")
        assertNull(com.oblutack.timenote.sync.SyncJson.decodeFromString<com.oblutack.timenote.sync.SyncNote>(text).fields.energy.value)
    }

    @Test fun aSyncFileWithoutAReviewIsUnchangedAndStillReads() {
        val sync = stamped(fullNote()).toSync(emptyList(), "dev")
        val unset = sync.fields.copy(
            intention = com.oblutack.timenote.sync.SyncField(null, 0L, ""), intentionOutcome = com.oblutack.timenote.sync.SyncField(null, 0L, ""),
            rating = com.oblutack.timenote.sync.SyncField(null, 0L, ""), reflection = com.oblutack.timenote.sync.SyncField(null, 0L, "")
        )
        val text = com.oblutack.timenote.sync.SyncJson.encodeToString(sync.copy(fields = unset))
        assertTrue("intention" !in text && "rating" !in text && "reflection" !in text, "unset review fields add nothing to the file")
        assertNull(com.oblutack.timenote.sync.SyncJson.decodeFromString<com.oblutack.timenote.sync.SyncNote>(text).fields.rating.value)
    }

    @Test fun foldersRoundTripIncludingTrashAndPin() {
        val folder = FolderEntity("f1", "Writing", "novel", Color(0xFF4CAF50).value.toLong(), 1_000, true, false, null, 5_000)
        val trashed = FolderEntity("f2", "Old", null, Color(0xFFFF9800).value.toLong(), 900, false, true, 8_000, 8_000)
        listOf(folder, trashed).forEach {
            assertEquals(it, it.toSync(emptyList(), "dev").toEntity().first)
        }
        assertEquals("#4CAF50", folder.toSync(emptyList(), "dev").fields.color.value)
    }

    @Test fun tagsRoundTripAndKeepTheirDeletion() {
        val tag = TagEntity("t1", "Focus", "deep", 3, Color(0xFF00E5FF).value.toLong(), 5_000, false, null)
        val gone = TagEntity("t2", "Old", null, 0, Color(0xFF4FA8F9).value.toLong(), 9_000, true, 9_000)
        assertEquals(tag.copy(sessionCount = 0), tag.toSync(emptyList(), "dev").toEntity().first.copy(updatedAt = 5_000))
        val (backGone, _) = gone.toSync(emptyList(), "dev").toEntity()
        assertTrue(backGone.isDeleted)
        assertEquals(9_000L, backGone.deletedAt)
    }

    @Test fun anInvalidColourFallsBackInsteadOfFailingTheImport() {
        val sync = FolderEntity("f", "n", null, Color(0xFF4CAF50).value.toLong(), 1, false, false, null, 1)
            .toSync(emptyList(), "d")
        val broken = sync.copy(fields = sync.fields.copy(color = SyncField("not-a-colour", 1, "d")))
        assertEquals(Color.Gray.value.toLong(), broken.toEntity().first.colorLong)
    }

    @Test fun aStarredWaypointTravelsThroughTheSyncFileAndAnUnstarIsATombstone() {
        val note = fullNote().let { n -> n.copy(timelineEvents = n.timelineEvents.map { if (it.id == "e2") it.copy(highlighted = true) else it }) }
        val versions = listOf(
            FieldVersionEntity(SyncKind.NOTE, "n1", FieldNames.highlight("e2"), 9_000, "phone", present = true),
            FieldVersionEntity(SyncKind.NOTE, "n1", FieldNames.highlight("e9"), 9_500, "tablet", present = false)
        )
        val sync = stamped(note).toSync(versions, "dev")
        assertEquals(true, sync.highlights.getValue("e2").present)
        assertEquals(9_000L, sync.highlights.getValue("e2").t)
        assertEquals(false, sync.highlights.getValue("e9").present)

        val (back, restored) = sync.toEntity(lookup)
        assertEquals(stamped(note), back, "the star comes back on the same waypoint")
        assertTrue(restored.any { it.field == FieldNames.highlight("e2") && it.present })
        assertTrue(restored.any { it.field == FieldNames.highlight("e9") && !it.present })
    }

    @Test fun aNoteWithoutStarsWritesNoHighlightsAtAll() {
        val text = SyncJson.encodeToString(SyncNote.serializer(), stamped(fullNote()).toSync(emptyList(), "dev"))
        assertFalse(text.contains("highlights"), "older files and older apps are unaffected")
    }

    @Test fun aProjectFolderKeepsItsBudgetDeadlineAndArchiveThroughSync() {
        val folder = FolderEntity("f1", "Thesis", null, Color(0xFF4CAF50).value.toLong(), 1_000, false, false, null, 5_000,
            budgetHours = 120, deadlineDay = 20_500, isArchived = true)
        val sync = folder.toSync(emptyList(), "dev")
        assertEquals(120, sync.fields.budgetHours.value)
        assertEquals(20_500, sync.fields.deadline.value)
        assertTrue(sync.fields.archived.value)
        val (back, versions) = sync.toEntity()
        assertEquals(folder, back)
        assertTrue(versions.any { it.field == FieldNames.BUDGET_HOURS } && versions.any { it.field == FieldNames.ARCHIVED })
    }

    @Test fun aFolderWithoutProjectSettingsLooksLikeBeforeInTheFile() {
        val plain = FolderEntity("f", "n", null, Color(0xFF4CAF50).value.toLong(), 1, false, false, null, 1).toSync(emptyList(), "d")
        val unsetAsOlderApps = plain.copy(fields = plain.fields.copy(
            budgetHours = SyncField(null, 0L, ""), deadline = SyncField(null, 0L, ""), archived = SyncField(false, 0L, "")
        ))
        val text = SyncJson.encodeToString(SyncFolder.serializer(), unsetAsOlderApps)
        assertFalse(text.contains("budgetHours") || text.contains("deadline") || text.contains("archived"), text)
        assertEquals(unsetAsOlderApps, SyncJson.decodeFromString(SyncFolder.serializer(), text), "and such a file reads back as unset")
    }
}

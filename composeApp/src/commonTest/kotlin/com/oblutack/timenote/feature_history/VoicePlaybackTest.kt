package com.oblutack.timenote.feature_history

import com.oblutack.timenote.core.DirectoryAudioFiles
import com.oblutack.timenote.data.repository.SessionRepository
import com.oblutack.timenote.feature_history.presentation.HistoryViewModel
import com.oblutack.timenote.feature_history.presentation.clipLabel
import com.oblutack.timenote.feature_timer.domain.PlaybackProgress
import com.oblutack.timenote.feature_timer.domain.formatClipTime
import com.oblutack.timenote.feature_timer.domain.formatPlaybackSpeed
import com.oblutack.timenote.feature_timer.domain.nextPlaybackSpeed
import com.oblutack.timenote.testutil.FakeAudioPlayer
import com.oblutack.timenote.testutil.FakeAudioRecorder
import com.oblutack.timenote.testutil.FakeDefaultTagsState
import com.oblutack.timenote.testutil.FakeDeviceId
import com.oblutack.timenote.testutil.FakeTimenoteDao
import com.oblutack.timenote.testutil.runAppTest
import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class PlaybackEnv(scope: TestScope) {
    val sessions = SessionRepository(FakeTimenoteDao(), scope.backgroundScope, FakeDefaultTagsState(), FakeDeviceId(), now = { 1_700_000_100_000L })
    val player = FakeAudioPlayer()
    val vm = HistoryViewModel(sessions, player, FakeAudioRecorder(), DirectoryAudioFiles("/fake") { true }, now = { 1_700_000_100_000L })
}

class VoicePlaybackHelpersTest {
    @Test fun clipTimesReadAsMinutesAndSeconds() {
        assertEquals("0:00", formatClipTime(0))
        assertEquals("0:07", formatClipTime(7_000))
        assertEquals("1:03", formatClipTime(63_000))
        assertEquals("12:00", formatClipTime(720_000))
        assertEquals("1:02:03", formatClipTime(3_723_000))
        assertEquals("0:00", formatClipTime(-5))
    }

    @Test fun clipTimeRoundsToTheNearestSecond() {
        assertEquals("0:01", formatClipTime(600))
        assertEquals("0:00", formatClipTime(400))
    }

    @Test fun speedCyclesOneOnePointFiveTwoAndBack() {
        assertEquals(1.5f, nextPlaybackSpeed(1f))
        assertEquals(2f, nextPlaybackSpeed(1.5f))
        assertEquals(1f, nextPlaybackSpeed(2f))
        assertEquals(1f, nextPlaybackSpeed(0.3f), "an unknown value restarts at 1x")
    }

    @Test fun speedLabelsUseTheTimesSign() {
        assertEquals("1×", formatPlaybackSpeed(1f))
        assertEquals("1.5×", formatPlaybackSpeed(1.5f))
        assertEquals("2×", formatPlaybackSpeed(2f))
    }

    @Test fun progressFractionIsClampedAndSafeWithoutALength() {
        assertEquals(0f, PlaybackProgress(500, 0).fraction)
        assertEquals(0.5f, PlaybackProgress(500, 1000).fraction)
        assertEquals(1f, PlaybackProgress(2000, 1000).fraction)
    }

    @Test fun theButtonShowsTheLengthOnlyWhenKnown() {
        assertEquals("Voice Note 1", clipLabel("Voice Note 1", null))
        assertEquals("Voice Note 1", clipLabel("Voice Note 1", 0))
        assertEquals("Voice Note 1 · 1:03", clipLabel("Voice Note 1", 63_000))
    }
}

class VoicePlaybackViewModelTest {
    @Test fun aLoadedClipStaysLoadedWhilePausedAndIsClearedWhenItFinishes() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.playAudio("a.m4a")
        assertEquals("a.m4a", env.vm.activeAudioPath.value)

        env.vm.playAudio("a.m4a") // pause
        assertNull(env.vm.playingAudioPath.value)
        assertEquals("a.m4a", env.vm.activeAudioPath.value, "the scrubber stays while paused")

        env.vm.playAudio("a.m4a") // resume
        env.player.finishPlayback()
        assertNull(env.vm.activeAudioPath.value)
        assertEquals(PlaybackProgress(), env.vm.playbackProgress.value)
    }

    @Test fun progressFollowsThePlayer() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.playAudio("a.m4a")
        env.player.position = 12_000
        env.player.duration = 60_000
        env.vm.refreshPlaybackProgress()
        assertEquals(PlaybackProgress(12_000, 60_000), env.vm.playbackProgress.value)
    }

    @Test fun progressIsIgnoredWhenNothingIsLoaded() = runAppTest {
        val env = PlaybackEnv(this)
        env.player.position = 5_000
        env.vm.refreshPlaybackProgress()
        assertEquals(PlaybackProgress(), env.vm.playbackProgress.value)
    }

    @Test fun seekingMovesToThatShareOfTheClip() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.playAudio("a.m4a")
        env.player.duration = 80_000
        env.vm.seekAudio(0.25f)
        assertEquals(20_000, env.player.position)
        assertEquals(20_000, env.vm.playbackProgress.value.positionMs)
        env.vm.seekAudio(7f)
        assertEquals(80_000, env.player.position, "beyond the end is the end")
    }

    @Test fun seekingWithNothingLoadedDoesNothing() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.seekAudio(0.5f)
        assertEquals(0, env.player.position)
    }

    @Test fun speedIsKeptAndAppliedToTheNextClipToo() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.playAudio("a.m4a")
        env.vm.cyclePlaybackSpeed()
        assertEquals(1.5f, env.vm.playbackSpeed.value)
        assertEquals(1.5f, env.player.currentSpeed)
        env.vm.cyclePlaybackSpeed()
        assertEquals(2f, env.player.currentSpeed)

        env.player.finishPlayback()
        env.vm.playAudio("b.m4a")
        assertEquals(2f, env.player.currentSpeed, "the next clip starts at the chosen speed")
    }

    @Test fun startingAnotherClipDropsThePausedOne() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.playAudio("a.m4a")
        env.vm.playAudio("a.m4a") // paused
        val stopsBefore = env.player.stops

        env.vm.playAudio("b.m4a")

        assertTrue(env.player.stops > stopsBefore, "the paused clip is released, not resumed")
        assertEquals("/fake/b.m4a", env.player.lastPlayed)
        assertEquals("b.m4a", env.vm.activeAudioPath.value)
    }

    @Test fun resumingTheSameClipDoesNotRestartIt() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.playAudio("a.m4a")
        env.vm.playAudio("a.m4a") // paused
        val stopsBefore = env.player.stops
        env.vm.playAudio("a.m4a") // resume
        assertEquals(stopsBefore, env.player.stops)
    }

    @Test fun stoppingClearsTheLoadedClip() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.playAudio("a.m4a")
        env.vm.stopAudio()
        assertNull(env.vm.activeAudioPath.value)
        assertNull(env.vm.playingAudioPath.value)
    }

    @Test fun deletingTheLoadedClipStopsIt() = runAppTest {
        val env = PlaybackEnv(this)
        env.vm.playAudio("a.m4a")
        env.vm.deleteVoiceNote("nothing", "a.m4a")
        assertNull(env.vm.activeAudioPath.value)
        assertTrue(!env.player.playing)
    }

    @Test fun clipLengthsAreReadOnlyForFilesOnThisDevice() = runAppTest {
        val env = PlaybackEnv(this)
        env.player.lengths["/fake/a.m4a"] = 63_000
        env.vm.loadClipLength("a.m4a")
        assertEquals(63_000, env.vm.clipLengths.value["a.m4a"])

        env.vm.loadClipLength("unknown.m4a")
        assertNull(env.vm.clipLengths.value["unknown.m4a"], "an unreadable clip shows no length")
    }
}

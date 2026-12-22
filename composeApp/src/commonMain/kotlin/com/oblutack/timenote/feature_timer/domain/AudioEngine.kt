package com.oblutack.timenote.feature_timer.domain

interface AudioRecorder {
    /** Returns false if recording could not start (for example the microphone permission was denied). */
    fun startRecording(fileName: String): Boolean
    fun stopRecording(): String? // Returns the file path where it was saved
}

interface AudioPlayer {
    fun play(filePath: String, onComplete: () -> Unit)
    fun pause()
    fun stop()
    fun isPlaying(): Boolean
    /** Where the current clip is, and how long it is (0 when nothing is loaded). */
    fun positionMillis(): Int
    fun durationMillis(): Int
    fun seekTo(millis: Int)
    /** Applies now when playing, and to every clip started afterwards. */
    fun setSpeed(speed: Float)
    /** The length of a clip without playing it, or null when it cannot be read. */
    fun lengthOf(filePath: String): Int?
}

/** Where a voice clip is while it is loaded (playing or paused). */
data class PlaybackProgress(val positionMs: Int = 0, val durationMs: Int = 0) {
    /** 0..1, for a scrubber. */
    val fraction: Float get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

val PLAYBACK_SPEEDS = listOf(1f, 1.5f, 2f)

/** 1× -> 1.5× -> 2× -> back to 1×. */
fun nextPlaybackSpeed(current: Float): Float {
    val i = PLAYBACK_SPEEDS.indexOfFirst { it == current }
    return PLAYBACK_SPEEDS[(i + 1) % PLAYBACK_SPEEDS.size]
}

fun formatPlaybackSpeed(speed: Float): String = if (speed % 1f == 0f) "${speed.toInt()}×" else "$speed×"

/** 0:07, 1:03, 12:00, 1:02:03 - a clip's length or position. */
fun formatClipTime(millis: Int): String {
    val total = (millis.coerceAtLeast(0) + 500) / 1000
    val h = total / 3600; val m = total % 3600 / 60; val s = total % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}" else "$m:${s.toString().padStart(2, '0')}"
}

package com.oblutack.timenote

import com.oblutack.timenote.core.logError
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import com.oblutack.timenote.feature_timer.domain.AudioPlayer

class AndroidAudioPlayer(private val context: Context) : AudioPlayer {

    private companion object { const val TAG = "AudioPlayer" }

    private var player: MediaPlayer? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var speed = 1f

    // 1. REQUEST FOCUS
    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) // other music gets quieter instead of stopping
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH) // Tells Android this is important talking
                        .build()
                )
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener { /* Handle focus changes if needed */ }
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
    }

    // 2. ABANDON FOCUS
    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }

    override fun play(filePath: String, onComplete: () -> Unit) {
        val existing = player
        if (existing != null) {
            try {
                if (!existing.isPlaying) {
                    requestAudioFocus() // Re-grab focus if resuming
                    player?.start()
                    applySpeed()
                    return
                }
            } catch (e: Exception) { }
        }

        safeRelease()

        try {
            requestAudioFocus() // Grab focus before playing!

            player = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                start()
                applySpeed()

                setOnCompletionListener {
                    safeRelease()
                    abandonAudioFocus() // Give Spotify back its music!
                    onComplete()
                }

                setOnErrorListener { _, _, _ ->
                    safeRelease()
                    abandonAudioFocus()
                    onComplete()
                    true
                }
            }
        } catch (e: Exception) {
            logError(TAG, "Could not play $filePath", e)
            safeRelease()
            abandonAudioFocus()
            onComplete()
        }
    }

    override fun pause() {
        try {
            if (player?.isPlaying == true) {
                player?.pause()
                abandonAudioFocus() // Let music play while we are paused
            }
        } catch (e: Exception) {
            logError(TAG, "Could not pause playback", e)
        }
    }

    override fun stop() {
        safeRelease()
        abandonAudioFocus()
    }

    private fun safeRelease() {
        try { player?.stop() } catch (e: Exception) { }
        try { player?.release() } catch (e: Exception) { }
        player = null
    }

    override fun isPlaying(): Boolean {
        return try { player?.isPlaying ?: false } catch (e: Exception) { false }
    }

    override fun positionMillis(): Int = try { player?.currentPosition ?: 0 } catch (e: Exception) { 0 }

    override fun durationMillis(): Int = try { player?.duration?.coerceAtLeast(0) ?: 0 } catch (e: Exception) { 0 }

    override fun seekTo(millis: Int) {
        try { player?.seekTo(millis) } catch (e: Exception) { logError(TAG, "Could not seek", e) }
    }

    override fun setSpeed(speed: Float) {
        this.speed = speed
        // a paused clip keeps its speed for later: setting playback params on a paused player can start it
        if (isPlaying()) applySpeed()
    }

    private fun applySpeed() {
        try { player?.playbackParams = PlaybackParams().setSpeed(speed) } catch (e: Exception) { logError(TAG, "Could not change speed", e) }
    }

    override fun lengthOf(filePath: String): Int? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull()
        } catch (e: Exception) {
            null
        } finally {
            try { retriever.release() } catch (e: Exception) { }
        }
    }
}
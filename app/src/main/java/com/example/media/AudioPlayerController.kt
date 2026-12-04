package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AudioPlaybackState(
    val activeFileId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class AudioPlayerController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlay(fileId: Long, uriString: String, fallbackDurationMs: Long = 0L) {
        val current = _state.value
        if (current.activeFileId == fileId && mediaPlayer != null) {
            val mp = mediaPlayer!!
            if (mp.isPlaying) {
                mp.pause()
                _state.value = current.copy(isPlaying = false)
            } else {
                mp.start()
                _state.value = current.copy(isPlaying = true)
                startProgressLoop()
            }
            return
        }

        stop()
        try {
            val uri = Uri.parse(uriString)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, uri)
                prepare()
                setOnCompletionListener {
                    _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                    runCatching { it.seekTo(0) }
                }
                start()
            }
            mediaPlayer = player
            val realDuration = player.duration.toLong().takeIf { it > 0 } ?: fallbackDurationMs
            _state.value = AudioPlaybackState(
                activeFileId = fileId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = realDuration
            )
            startProgressLoop()
        } catch (_: Exception) {
            stop()
        }
    }

    fun seekTo(fileId: Long, positionMs: Long) {
        if (_state.value.activeFileId != fileId) return
        val mp = mediaPlayer ?: return
        runCatching {
            mp.seekTo(positionMs.toInt())
            _state.value = _state.value.copy(positionMs = positionMs)
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
        _state.value = AudioPlaybackState()
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && runCatching { mp.isPlaying }.getOrDefault(false)) {
                    val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                    val dur = runCatching { mp.duration.toLong() }.getOrDefault(_state.value.durationMs)
                    _state.value = _state.value.copy(
                        positionMs = pos,
                        durationMs = dur.coerceAtLeast(1L),
                        isPlaying = true
                    )
                }
                delay(120L)
            }
        }
    }
}

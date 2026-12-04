package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import com.example.data.MediaFileEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

data class AudioPlaybackState(
    val activeFileId: Long? = null,
    val activeTrack: MediaFileEntity? = null,
    val currentIndex: Int = -1,
    val queueSize: Int = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatOne: Boolean = false,
    val volume: Float = 1.0f,
    val speed: Float = 1.0f
)

/**
 * Permanent background audio engine supporting queue navigation, shuffle, repeat-one,
 * mediaLoop wrapping, volume, playback speed, and millisecond-accurate seeking.
 */
class AudioPlayerController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var queue: List<MediaFileEntity> = emptyList()
    private var mediaLoopEnabled: Boolean = true

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun updateQueue(tracks: List<MediaFileEntity>) {
        queue = tracks
        val cur = _state.value
        val matchedIndex = tracks.indexOfFirst { it.id == cur.activeFileId }
        if (matchedIndex >= 0) {
            _state.value = cur.copy(
                activeTrack = tracks[matchedIndex],
                currentIndex = matchedIndex,
                queueSize = tracks.size
            )
        } else if (cur.activeFileId == null && tracks.isNotEmpty()) {
            // Pre-select first track metadata (paused) so the bottom bar shows a ready title
            _state.value = cur.copy(
                activeFileId = tracks.first().id,
                activeTrack = tracks.first(),
                currentIndex = 0,
                queueSize = tracks.size,
                durationMs = tracks.first().durationMs
            )
        } else {
            _state.value = cur.copy(queueSize = tracks.size)
        }
    }

    fun setMediaLoop(loop: Boolean) {
        mediaLoopEnabled = loop
    }

    fun applySettingsDefaults(speed: Float, shuffle: Boolean, repeatOne: Boolean, loop: Boolean) {
        mediaLoopEnabled = loop
        val cur = _state.value
        if (cur.speed != speed) {
            setSpeed(speed)
        }
        if (cur.activeFileId == null) {
            _state.value = _state.value.copy(shuffle = shuffle, repeatOne = repeatOne)
        }
    }

    fun playTrackAt(index: Int) {
        if (queue.isEmpty()) return
        val safeIdx = index.coerceIn(0, queue.lastIndex)
        val track = queue[safeIdx]
        startTrack(track, safeIdx)
    }

    fun playOrToggleTrack(track: MediaFileEntity) {
        val idx = queue.indexOfFirst { it.id == track.id }
        val cur = _state.value
        if (cur.activeFileId == track.id && mediaPlayer != null) {
            togglePlayPause()
        } else {
            startTrack(track, if (idx >= 0) idx else 0)
        }
    }

    /** Backwards-compatible toggle helper used by Parallel Swipe Deck cards. */
    fun togglePlay(fileId: Long, uriString: String, fallbackDurationMs: Long = 0L) {
        val existing = queue.firstOrNull { it.id == fileId }
        if (existing != null) {
            playOrToggleTrack(existing)
            return
        }
        val cur = _state.value
        if (cur.activeFileId == fileId && mediaPlayer != null) {
            togglePlayPause()
            return
        }
        val synthetic = MediaFileEntity(
            id = fileId,
            uriString = uriString,
            name = "Audio",
            mediaType = com.example.data.MediaType.AUDIO,
            mimeType = "audio/*",
            sizeBytes = 0L,
            durationMs = fallbackDurationMs,
            folderPath = ""
        )
        startTrack(synthetic, -1)
    }

    fun togglePlayPause() {
        val mp = mediaPlayer
        val cur = _state.value
        if (mp != null) {
            if (runCatching { mp.isPlaying }.getOrDefault(false)) {
                runCatching { mp.pause() }
                _state.value = cur.copy(isPlaying = false)
            } else {
                runCatching { mp.start() }
                _state.value = cur.copy(isPlaying = true)
                startProgressLoop()
            }
        } else if (queue.isNotEmpty()) {
            val targetIdx = cur.currentIndex.takeIf { it in queue.indices } ?: 0
            startTrack(queue[targetIdx], targetIdx)
        }
    }

    fun pauseIfPlaying() {
        val mp = mediaPlayer ?: return
        if (runCatching { mp.isPlaying }.getOrDefault(false)) {
            runCatching { mp.pause() }
            _state.value = _state.value.copy(isPlaying = false)
        }
    }

    fun next(loopOverride: Boolean? = null) {
        if (queue.isEmpty()) return
        val loop = loopOverride ?: mediaLoopEnabled
        val cur = _state.value
        val nextIdx = when {
            cur.shuffle && queue.size > 1 -> {
                var candidate = Random.nextInt(queue.size)
                if (candidate == cur.currentIndex) candidate = (candidate + 1) % queue.size
                candidate
            }
            cur.currentIndex + 1 < queue.size -> cur.currentIndex + 1
            loop -> 0
            else -> return
        }
        startTrack(queue[nextIdx], nextIdx)
    }

    fun previous(loopOverride: Boolean? = null) {
        if (queue.isEmpty()) return
        val cur = _state.value
        // Standard music player rule: >3s into track restarts current track
        if (cur.positionMs > 3_000L && mediaPlayer != null) {
            seekTo(0L)
            return
        }
        val loop = loopOverride ?: mediaLoopEnabled
        val prevIdx = when {
            cur.currentIndex > 0 -> cur.currentIndex - 1
            loop -> queue.lastIndex
            else -> 0
        }
        startTrack(queue[prevIdx], prevIdx)
    }

    fun toggleShuffle() {
        _state.value = _state.value.copy(shuffle = !_state.value.shuffle)
    }

    fun toggleRepeatOne() {
        _state.value = _state.value.copy(repeatOne = !_state.value.repeatOne)
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        runCatching { mediaPlayer?.setVolume(clamped, clamped) }
        _state.value = _state.value.copy(volume = clamped)
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            mediaPlayer?.let { mp ->
                runCatching {
                    val wasPlaying = mp.isPlaying
                    val params = mp.playbackParams ?: PlaybackParams()
                    params.speed = clamped
                    mp.playbackParams = params
                    if (!wasPlaying && mp.isPlaying) mp.pause()
                }
            }
        }
        _state.value = _state.value.copy(speed = clamped)
    }

    fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        runCatching {
            val target = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
            mp.seekTo(target.toInt())
            _state.value = _state.value.copy(positionMs = target)
        }
    }

    fun seekTo(fileId: Long, positionMs: Long) {
        if (_state.value.activeFileId != fileId) return
        seekTo(positionMs)
    }

    private fun startTrack(track: MediaFileEntity, index: Int) {
        releasePlayerOnly()
        val prevState = _state.value
        try {
            val uri = Uri.parse(track.uriString)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, uri)
                prepare()
                setVolume(prevState.volume, prevState.volume)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && prevState.speed != 1.0f) {
                    runCatching {
                        val params = PlaybackParams().setSpeed(prevState.speed)
                        playbackParams = params
                    }
                }
                setOnCompletionListener {
                    val latest = _state.value
                    if (latest.repeatOne) {
                        runCatching {
                            it.seekTo(0)
                            it.start()
                        }
                    } else if (queue.size > 1) {
                        next()
                    } else if (mediaLoopEnabled) {
                        runCatching {
                            it.seekTo(0)
                            it.start()
                        }
                    } else {
                        _state.value = latest.copy(isPlaying = false, positionMs = 0L)
                        runCatching { it.seekTo(0) }
                    }
                }
                start()
            }
            mediaPlayer = player
            val realDuration = player.duration.toLong().takeIf { it > 0 } ?: track.durationMs
            _state.value = prevState.copy(
                activeFileId = track.id,
                activeTrack = track,
                currentIndex = index,
                queueSize = queue.size,
                isPlaying = true,
                positionMs = 0L,
                durationMs = realDuration.coerceAtLeast(1L)
            )
            startProgressLoop()
        } catch (_: Exception) {
            _state.value = prevState.copy(
                activeFileId = track.id,
                activeTrack = track,
                currentIndex = index,
                isPlaying = false
            )
        }
    }

    private fun releasePlayerOnly() {
        progressJob?.cancel()
        progressJob = null
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }

    fun stop() {
        releasePlayerOnly()
        _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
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

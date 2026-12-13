package com.example.media

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VoiceMemoRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitude: Float = 0f,
    val outputFileName: String = ""
)

/**
 * Real Android MediaRecorder engine for instant AAC (.m4a) voice memos saved directly into
 * SwipeDeckWorkspace/Audio with live elapsed timer and normalized audio level metering.
 */
class VoiceMemoRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private var meterJob: Job? = null

    private val _state = MutableStateFlow(VoiceMemoRecordingState())
    val state: StateFlow<VoiceMemoRecordingState> = _state.asStateFlow()

    fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    fun startRecording(audioTargetDir: File, filePrefix: String = "Sprachmemo"): Result<File> {
        if (!hasMicrophonePermission()) {
            return Result.failure(SecurityException("Mikrofon-Berechtigung fehlt"))
        }
        stopInternal(deleteOutput = true)
        return runCatching {
            if (!audioTargetDir.exists()) audioTargetDir.mkdirs()
            val safePrefix = filePrefix.replace(Regex("[^a-zA-Z0-9_\\-äöüÄÖÜß]"), "_").trim('_').ifBlank { "Sprachmemo" }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val outFile = File(audioTargetDir, "${safePrefix}_$stamp.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(128_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            outputFile = outFile
            startTimeMs = System.currentTimeMillis()
            _state.value = VoiceMemoRecordingState(
                isRecording = true,
                elapsedMs = 0L,
                amplitude = 0.08f,
                outputFileName = outFile.name
            )
            meterJob?.cancel()
            meterJob = scope.launch {
                while (isActive) {
                    val activeRecorder = recorder ?: break
                    val rawAmp = runCatching { activeRecorder.maxAmplitude }.getOrDefault(0)
                    val norm = (rawAmp / 22_000f).coerceIn(0.05f, 1f)
                    val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
                    _state.value = _state.value.copy(elapsedMs = elapsed, amplitude = norm)
                    delay(90L)
                }
            }
            outFile
        }.onFailure {
            stopInternal(deleteOutput = true)
        }
    }

    fun stopAndSave(): File? {
        val file = outputFile
        val elapsed = System.currentTimeMillis() - startTimeMs
        stopInternal(deleteOutput = false)
        return if (file != null && file.exists() && file.length() > 0L && elapsed >= 250L) {
            file
        } else {
            runCatching { file?.delete() }
            null
        }
    }

    fun cancelRecording() {
        stopInternal(deleteOutput = true)
    }

    private fun stopInternal(deleteOutput: Boolean) {
        meterJob?.cancel()
        meterJob = null
        recorder?.let { mr ->
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        recorder = null
        if (deleteOutput) {
            runCatching { outputFile?.delete() }
        }
        outputFile = null
        _state.value = VoiceMemoRecordingState()
    }
}

/**
 * Helper for creating secure FileProvider URIs for instant system Camera photo & video captures.
 */
object QuickCameraCaptureHelper {

    fun createPhotoTarget(context: Context, imagesDir: File, filePrefix: String = "Foto"): Pair<File, Uri> {
        if (!imagesDir.exists()) imagesDir.mkdirs()
        val safePrefix = filePrefix.replace(Regex("[^a-zA-Z0-9_\\-äöüÄÖÜß]"), "_").trim('_').ifBlank { "Foto" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val file = File(imagesDir, "${safePrefix}_$stamp.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun createVideoTarget(context: Context, videosDir: File, filePrefix: String = "Video"): Pair<File, Uri> {
        if (!videosDir.exists()) videosDir.mkdirs()
        val safePrefix = filePrefix.replace(Regex("[^a-zA-Z0-9_\\-äöüÄÖÜß]"), "_").trim('_').ifBlank { "Video" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val file = File(videosDir, "${safePrefix}_$stamp.mp4")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }
}

/**
 * Notification helper for showing active SwipeDeck Audio playback controls on the lock screen
 * and notification shade when POST_NOTIFICATIONS is granted (or SDK < 33).
 */
object PlaybackNotificationHelper {
    const val CHANNEL_ID = "swipedeck_audio_playback"
    const val NOTIFICATION_ID = 4102
    const val ACTION_TOGGLE_PLAY = "com.example.action.AUDIO_TOGGLE_PLAY"
    const val ACTION_PREV = "com.example.action.AUDIO_PREV"
    const val ACTION_NEXT = "com.example.action.AUDIO_NEXT"
    const val ACTION_STOP = "com.example.action.AUDIO_STOP"

    @Volatile
    var onActionDispatched: ((String) -> Unit)? = null

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "SwipeDeck Audiowiedergabe",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Steuerung für laufende Musik und Sprachmemos auf dem Sperrbildschirm"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun updatePlaybackNotification(context: Context, state: AudioPlaybackState) {
        if (!canPostNotifications(context)) return
        val track = state.activeTrack
        if (track == null || (!state.isPlaying && state.positionMs == 0L)) {
            cancel(context)
            return
        }
        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun actionPendingIntent(action: String, reqCode: Int): PendingIntent {
            val i = Intent(context, PlaybackNotificationReceiver::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val cleanTitle = track.name.substringBeforeLast('.')
        val subtitle = if (state.isPlaying) "Wiedergabe läuft · SwipeDeck" else "Pausiert · SwipeDeck"
        val playPauseLabel = if (state.isPlaying) "Pause" else "Play"
        val playPauseIcon = if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(cleanTitle)
            .setContentText(subtitle)
            .setContentIntent(contentPi)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "Zurück", actionPendingIntent(ACTION_PREV, 101))
            .addAction(playPauseIcon, playPauseLabel, actionPendingIntent(ACTION_TOGGLE_PLAY, 102))
            .addAction(android.R.drawable.ic_media_next, "Weiter", actionPendingIntent(ACTION_NEXT, 103))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    fun cancel(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }
}

class PlaybackNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        PlaybackNotificationHelper.onActionDispatched?.invoke(action)
    }
}

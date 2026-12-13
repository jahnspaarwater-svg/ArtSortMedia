package com.example.media

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.service.quicksettings.TileService
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.PixelCopy
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

enum class ActiveCaptureMode(val label: String) {
    NONE(""),
    SCREEN_VIDEO("Bildschirm"),
    INTERNAL_AUDIO("Internes Audio")
}

data class MediaProjectionCaptureState(
    val mode: ActiveCaptureMode = ActiveCaptureMode.NONE,
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitude: Float = 0f,
    val outputFileName: String = ""
)

/**
 * Shared state holder & event bus for Screen Video Recording and Internal System Audio Recording.
 */
object MediaCaptureHub {
    private val _state = MutableStateFlow(MediaProjectionCaptureState())
    val state: StateFlow<MediaProjectionCaptureState> = _state.asStateFlow()

    @Volatile
    var onRecordingSaved: ((File, ActiveCaptureMode) -> Unit)? = null

    @Volatile
    var onRecordingError: ((String) -> Unit)? = null

    internal fun updateState(next: MediaProjectionCaptureState) {
        _state.value = next
    }

    fun startScreenRecording(
        context: Context,
        resultCode: Int,
        resultData: Intent,
        outputDir: File,
        withMicAudio: Boolean,
        highQuality: Boolean = true,
        filePrefix: String = "Bildschirm"
    ) {
        val intent = Intent(context, MediaCaptureForegroundService::class.java).apply {
            action = MediaCaptureForegroundService.ACTION_START_SCREEN
            putExtra(MediaCaptureForegroundService.EXTRA_RESULT_CODE, resultCode)
            putExtra(MediaCaptureForegroundService.EXTRA_RESULT_DATA, resultData)
            putExtra(MediaCaptureForegroundService.EXTRA_OUTPUT_DIR, outputDir.absolutePath)
            putExtra(MediaCaptureForegroundService.EXTRA_WITH_MIC, withMicAudio)
            putExtra(MediaCaptureForegroundService.EXTRA_HIGH_QUALITY, highQuality)
            putExtra(MediaCaptureForegroundService.EXTRA_FILE_PREFIX, filePrefix)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun startInternalAudioRecording(
        context: Context,
        resultCode: Int,
        resultData: Intent,
        outputDir: File,
        filePrefix: String = "Intern_Audio"
    ) {
        val intent = Intent(context, MediaCaptureForegroundService::class.java).apply {
            action = MediaCaptureForegroundService.ACTION_START_INTERNAL_AUDIO
            putExtra(MediaCaptureForegroundService.EXTRA_RESULT_CODE, resultCode)
            putExtra(MediaCaptureForegroundService.EXTRA_RESULT_DATA, resultData)
            putExtra(MediaCaptureForegroundService.EXTRA_OUTPUT_DIR, outputDir.absolutePath)
            putExtra(MediaCaptureForegroundService.EXTRA_FILE_PREFIX, filePrefix)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopActiveCapture(context: Context) {
        val intent = Intent(context, MediaCaptureForegroundService::class.java).apply {
            action = MediaCaptureForegroundService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
    }
}

/**
 * Play-Policy-compliant Foreground Service (mediaProjection + microphone) for:
 * 1. Real Screen Video Recording (.mp4 via MediaProjection + VirtualDisplay + MediaRecorder)
 * 2. Real Internal System Audio Recording (.wav via AudioPlaybackCaptureConfiguration, Android 10+)
 * Includes a persistent notification with a 1-tap "Stoppen" action so recording works cleanly across apps.
 */
class MediaCaptureForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var screenRecorder: MediaRecorder? = null
    private var internalAudioRecord: AudioRecord? = null
    private var internalAudioJob: Job? = null
    private var timerJob: Job? = null
    private var activeFile: File? = null
    private var activeMode: ActiveCaptureMode = ActiveCaptureMode.NONE
    private var startTimeMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SCREEN -> {
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                val outPath = intent.getStringExtra(EXTRA_OUTPUT_DIR).orEmpty()
                val withMic = intent.getBooleanExtra(EXTRA_WITH_MIC, false)
                val highQuality = intent.getBooleanExtra(EXTRA_HIGH_QUALITY, true)
                val prefix = intent.getStringExtra(EXTRA_FILE_PREFIX).orEmpty().ifBlank { "Bildschirm" }
                if (code == Activity.RESULT_OK && data != null && outPath.isNotBlank()) {
                    startForegroundForCapture(ActiveCaptureMode.SCREEN_VIDEO, withMic)
                    beginScreenVideo(code, data, File(outPath), withMic, highQuality, prefix)
                } else {
                    stopSelf()
                }
            }

            ACTION_START_INTERNAL_AUDIO -> {
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                val outPath = intent.getStringExtra(EXTRA_OUTPUT_DIR).orEmpty()
                val prefix = intent.getStringExtra(EXTRA_FILE_PREFIX).orEmpty().ifBlank { "Intern_Audio" }
                if (code == Activity.RESULT_OK && data != null && outPath.isNotBlank()) {
                    startForegroundForCapture(ActiveCaptureMode.INTERNAL_AUDIO, includeMicType = true)
                    beginInternalAudio(code, data, File(outPath), prefix)
                } else {
                    stopSelf()
                }
            }

            ACTION_STOP -> {
                stopAndFinalize(notifySaved = true)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundForCapture(mode: ActiveCaptureMode, includeMicType: Boolean) {
        ensureNotificationChannel()
        val notification = buildNotification(mode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (includeMicType &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            ) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @Suppress("DEPRECATION")
    private fun beginScreenVideo(
        resultCode: Int,
        data: Intent,
        outputDir: File,
        withMic: Boolean,
        highQuality: Boolean,
        filePrefix: String
    ) {
        stopAndFinalize(notifySaved = false)
        runCatching {
            outputDir.mkdirs()
            val safePrefix = filePrefix.replace(Regex("[^a-zA-Z0-9_\\-äöüÄÖÜß]"), "_").trim('_').ifBlank { "Bildschirm" }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val outFile = File(outputDir, "${safePrefix}_$stamp.mp4")

            val dm = resources.displayMetrics
            // Keep width/height even and capped cleanly at 1920p (HD) or 1280p (Kompakt)
            val maxDim = if (highQuality) 1920 else 1280
            val rawW = dm.widthPixels.coerceAtLeast(360)
            val rawH = dm.heightPixels.coerceAtLeast(640)
            val scale = if (maxOf(rawW, rawH) > maxDim) maxDim.toFloat() / maxOf(rawW, rawH).toFloat() else 1f
            val recW = ((rawW * scale).toInt() and 0xFFFE).coerceAtLeast(360)
            val recH = ((rawH * scale).toInt() and 0xFFFE).coerceAtLeast(360)
            val density = dm.densityDpi.coerceAtLeast(160)

            val canUseMic = withMic &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(resultCode, data)
                ?: error("Bildschirmfreigabe konnte nicht gestartet werden")

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()
            if (canUseMic) {
                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            mr.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (canUseMic) {
                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mr.setAudioEncodingBitRate(128_000)
                mr.setAudioSamplingRate(44_100)
            }
            mr.setVideoSize(recW, recH)
            mr.setVideoFrameRate(30)
            mr.setVideoEncodingBitRate(if (highQuality) 8_000_000 else 4_000_000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopAndFinalize(notifySaved = true)
                    stopSelf()
                }
            }, Handler(Looper.getMainLooper()))

            val vd = projection.createVirtualDisplay(
                "SwipeDeckScreenCapture",
                recW,
                recH,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mr.surface,
                null,
                null
            )

            mr.start()

            mediaProjection = projection
            virtualDisplay = vd
            screenRecorder = mr
            activeFile = outFile
            activeMode = ActiveCaptureMode.SCREEN_VIDEO
            startTimeMs = System.currentTimeMillis()

            MediaCaptureHub.updateState(
                MediaProjectionCaptureState(
                    mode = ActiveCaptureMode.SCREEN_VIDEO,
                    isRecording = true,
                    elapsedMs = 0L,
                    amplitude = 0.5f,
                    outputFileName = outFile.name
                )
            )
            requestQuickSettingsTileRefresh()
            startTimerLoop()
        }.onFailure { err ->
            MediaCaptureHub.onRecordingError?.invoke("Bildschirmaufnahme fehlgeschlagen: ${err.message}")
            stopAndFinalize(notifySaved = false)
            stopSelf()
        }
    }

    @SuppressLint("MissingPermission")
    private fun beginInternalAudio(resultCode: Int, data: Intent, outputDir: File, filePrefix: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            MediaCaptureHub.onRecordingError?.invoke("Internes Audio benötigt mindestens Android 10")
            stopSelf()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            MediaCaptureHub.onRecordingError?.invoke("Audio-Aufnahme-Berechtigung fehlt")
            stopSelf()
            return
        }

        stopAndFinalize(notifySaved = false)
        runCatching {
            outputDir.mkdirs()
            val safePrefix = filePrefix.replace(Regex("[^a-zA-Z0-9_\\-äöüÄÖÜß]"), "_").trim('_').ifBlank { "Intern_Audio" }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val outFile = File(outputDir, "${safePrefix}_$stamp.wav")

            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(resultCode, data)
                ?: error("Interne Audio-Freigabe konnte nicht gestartet werden")

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopAndFinalize(notifySaved = true)
                    stopSelf()
                }
            }, Handler(Looper.getMainLooper()))

            val sampleRate = 44_100
            val channelMask = AudioFormat.CHANNEL_IN_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding).coerceAtLeast(8192)

            val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val format = AudioFormat.Builder()
                .setEncoding(encoding)
                .setSampleRate(sampleRate)
                .setChannelMask(channelMask)
                .build()

            val audioRecord = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()

            audioRecord.startRecording()

            mediaProjection = projection
            internalAudioRecord = audioRecord
            activeFile = outFile
            activeMode = ActiveCaptureMode.INTERNAL_AUDIO
            startTimeMs = System.currentTimeMillis()

            MediaCaptureHub.updateState(
                MediaProjectionCaptureState(
                    mode = ActiveCaptureMode.INTERNAL_AUDIO,
                    isRecording = true,
                    elapsedMs = 0L,
                    amplitude = 0.08f,
                    outputFileName = outFile.name
                )
            )
            requestQuickSettingsTileRefresh()

            internalAudioJob = serviceScope.launch {
                val pcmBuffer = ShortArray(minBuf / 2)
                val byteBuf = ByteArray(pcmBuffer.size * 2)
                var totalPcmBytes = 0L

                FileOutputStream(outFile).use { fos ->
                    // Reserve 44-byte WAV header
                    fos.write(ByteArray(44))
                    while (isActive && audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        val readShorts = audioRecord.read(pcmBuffer, 0, pcmBuffer.size)
                        if (readShorts > 0) {
                            var sumSq = 0.0
                            for (i in 0 until readShorts) {
                                val s = pcmBuffer[i]
                                sumSq += (s.toDouble() * s.toDouble())
                                byteBuf[i * 2] = (s.toInt() and 0xFF).toByte()
                                byteBuf[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                            }
                            fos.write(byteBuf, 0, readShorts * 2)
                            totalPcmBytes += readShorts * 2L
                            val rms = sqrt(sumSq / readShorts.coerceAtLeast(1))
                            val norm = (rms / 14_000.0).toFloat().coerceIn(0.05f, 1f)
                            val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
                            MediaCaptureHub.updateState(
                                MediaProjectionCaptureState(
                                    mode = ActiveCaptureMode.INTERNAL_AUDIO,
                                    isRecording = true,
                                    elapsedMs = elapsed,
                                    amplitude = norm,
                                    outputFileName = outFile.name
                                )
                            )
                        }
                    }
                }
                writeWavHeader(outFile, totalPcmBytes, sampleRate, channels = 2, bitsPerSample = 16)
            }
        }.onFailure { err ->
            MediaCaptureHub.onRecordingError?.invoke("Internes Audio fehlgeschlagen: ${err.message}")
            stopAndFinalize(notifySaved = false)
            stopSelf()
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive) {
                val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
                val cur = MediaCaptureHub.state.value
                if (!cur.isRecording) break
                MediaCaptureHub.updateState(cur.copy(elapsedMs = elapsed))
                delay(250L)
            }
        }
    }

    private fun stopAndFinalize(notifySaved: Boolean) {
        val savedFile = activeFile
        val mode = activeMode
        activeFile = null
        activeMode = ActiveCaptureMode.NONE

        timerJob?.cancel()
        timerJob = null

        internalAudioRecord?.let { ar ->
            runCatching { ar.stop() }
            runCatching { ar.release() }
        }
        internalAudioRecord = null
        internalAudioJob?.cancel()
        internalAudioJob = null

        screenRecorder?.let { mr ->
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        screenRecorder = null

        virtualDisplay?.let { vd -> runCatching { vd.release() } }
        virtualDisplay = null

        mediaProjection?.let { mp -> runCatching { mp.stop() } }
        mediaProjection = null

        MediaCaptureHub.updateState(MediaProjectionCaptureState())
        requestQuickSettingsTileRefresh()

        if (notifySaved && savedFile != null && savedFile.exists() && savedFile.length() > 64L && mode != ActiveCaptureMode.NONE) {
            MediaCaptureHub.onRecordingSaved?.invoke(savedFile, mode)
        } else if (!notifySaved && savedFile != null) {
            runCatching { savedFile.delete() }
        }
    }

    private fun requestQuickSettingsTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, CaptureQuickSettingsTileService::class.java)
            )
        }
    }

    private fun writeWavHeader(
        file: File,
        totalAudioLen: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        runCatching {
            val totalDataLen = totalAudioLen + 36L
            val byteRate = (sampleRate * channels * bitsPerSample / 8).toLong()
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(totalDataLen.toInt())
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1) // PCM
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate.toInt())
                putShort((channels * bitsPerSample / 8).toShort())
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(totalAudioLen.toInt())
            }.array()
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                raf.write(header)
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "SwipeDeck Bildschirm- & Audio-Aufnahme",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Aktive Bildschirmaufnahme oder interne Audio-Aufnahme"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(mode: ActiveCaptureMode): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            210,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, MediaCaptureForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            211,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (mode == ActiveCaptureMode.SCREEN_VIDEO) {
            "Bildschirmaufnahme läuft"
        } else {
            "Internes Audio wird aufgenommen"
        }
        val bodyText = if (mode == ActiveCaptureMode.SCREEN_VIDEO) {
            "Aufnahme-Button unsichtbar · Hier tippen zum Stoppen & Speichern"
        } else {
            "Tippe auf Stoppen, um die Aufnahme zu speichern"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setContentIntent(contentPi)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stoppen & Speichern", stopPi)
            .build()
    }

    override fun onDestroy() {
        stopAndFinalize(notifySaved = false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "swipedeck_media_capture"
        const val NOTIFICATION_ID = 4199
        const val ACTION_START_SCREEN = "com.example.action.CAPTURE_START_SCREEN"
        const val ACTION_START_INTERNAL_AUDIO = "com.example.action.CAPTURE_START_INTERNAL_AUDIO"
        const val ACTION_STOP = "com.example.action.CAPTURE_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_OUTPUT_DIR = "extra_output_dir"
        const val EXTRA_WITH_MIC = "extra_with_mic"
        const val EXTRA_HIGH_QUALITY = "extra_high_quality"
        const val EXTRA_FILE_PREFIX = "extra_file_prefix"
    }
}

/**
 * Instant zero-permission in-app Screenshot capture using [PixelCopy] (API 26+) with Canvas fallback.
 */
object InstantScreenshotHelper {

    fun captureActivityScreenshot(
        activity: Activity,
        destDir: File,
        filePrefix: String = "Screenshot",
        onResult: (Result<File>) -> Unit
    ) {
        val window = activity.window
        val decor = window?.decorView
        if (window == null || decor == null || decor.width <= 0 || decor.height <= 0) {
            onResult(Result.failure(IllegalStateException("Bildschirm nicht bereit")))
            return
        }
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)

        fun saveBitmapAsync() {
            Thread {
                val res = runCatching {
                    destDir.mkdirs()
                    val safePrefix = filePrefix.replace(Regex("[^a-zA-Z0-9_\\-äöüÄÖÜß]"), "_").trim('_').ifBlank { "Screenshot" }
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                    val outFile = File(destDir, "${safePrefix}_$stamp.png")
                    FileOutputStream(outFile).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    outFile
                }
                bitmap.recycle()
                Handler(Looper.getMainLooper()).post { onResult(res) }
            }.start()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                PixelCopy.request(
                    window,
                    bitmap,
                    { copyResult ->
                        if (copyResult == PixelCopy.SUCCESS) {
                            saveBitmapAsync()
                        } else {
                            // Fallback to software view draw
                            decor.draw(Canvas(bitmap))
                            saveBitmapAsync()
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
            }.onFailure {
                decor.draw(Canvas(bitmap))
                saveBitmapAsync()
            }
        } else {
            decor.draw(Canvas(bitmap))
            saveBitmapAsync()
        }
    }
}

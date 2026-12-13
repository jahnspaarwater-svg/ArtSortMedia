package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.runtime.mutableStateListOf
import com.example.data.MediaFileEntity
import com.example.media.AudioEqPreset
import com.example.media.AudioSpatialToolboxEngine
import com.example.media.AudioToolboxTab
import com.example.media.RamTelemetryState
import com.example.ui.components.StudioAtmosphereBackdrop
import com.example.ui.components.StudioModuleTopBar
import com.example.ui.components.StudioSegmentedPillBar
import com.example.ui.components.StudioTabSpec
import com.example.ui.components.twoFingerContextMenu
import com.example.media.SpatialConfig
import com.example.media.ToneWaveform
import com.example.media.TunerPreset
import com.example.media.TunerReading
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun AudioToolboxScreen(
    audioTracks: List<MediaFileEntity>,
    ramTelemetry: RamTelemetryState,
    onExportSpatialWav: (String, Uri?, FloatArray?, SpatialConfig) -> Unit,
    onSendSpatialToVideoStudio: (String, Uri?, FloatArray?, SpatialConfig) -> Unit,
    onExportSpectrumMp4: (String, FloatArray?) -> Unit = { _, _ -> },
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(AudioToolboxTab.SPATIAL_3D_8D) }
    var pieMenuAnchor by remember { mutableStateOf<Offset?>(null) }

    // 3D / 8D Spatial Audio State
    var selectedTrack by remember { mutableStateOf<MediaFileEntity?>(null) }
    var customMicLabel by remember { mutableStateOf<String?>(null) }
    var decodedPcm by remember { mutableStateOf<FloatArray?>(null) }
    var detectedBpm by remember { mutableStateOf<Int?>(null) }
    var isDecoding by remember { mutableStateOf(false) }
    var micRecording8D by remember { mutableStateOf(false) }
    var micRecordSec by remember { mutableFloatStateOf(0f) }
    var spatialConfig by remember { mutableStateOf(SpatialConfig()) }
    var spatialPlaying by remember { mutableStateOf(false) }
    var liveOrbitAngleDeg by remember { mutableFloatStateOf(0f) }
    var spatialScopeSamples by remember { mutableStateOf<List<Float>>(List(44) { 0f }) }
    var spectrumBands by remember { mutableStateOf<List<Float>>(List(16) { 0f }) }

    // Metronome State
    var bpm by remember { mutableIntStateOf(120) }
    var beatsPerBar by remember { mutableIntStateOf(4) }
    var metronomeRunning by remember { mutableStateOf(false) }
    var currentBeat by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    // Tuner State
    var tunerRunning by remember { mutableStateOf(false) }
    var tunerReading by remember { mutableStateOf(TunerReading(0f, "—", 0, 0f, 0f)) }
    var tunerPreset by remember { mutableStateOf(TunerPreset.GUITAR_STD) }

    // 4-Track Pocket-Looper State
    val looperBuffers = remember { mutableStateListOf<FloatArray?>(null, null, null, null) }
    val looperVolumes = remember { mutableStateListOf(0.85f, 0.85f, 0.85f, 0.85f) }
    val looperMuted = remember { mutableStateListOf(false, false, false, false) }
    var looperRecordingSlot by remember { mutableStateOf<Int?>(null) }
    var looperRecSec by remember { mutableFloatStateOf(0f) }
    var looperPlaying by remember { mutableStateOf(false) }
    var pendingLooperRecordSlot by remember { mutableStateOf<Int?>(null) }

    // Tone Generator State (including Binaural Focus Beats & Pink/Brown Noise)
    var toneRunning by remember { mutableStateOf(false) }
    var toneWaveform by remember { mutableStateOf(ToneWaveform.SINE) }
    var toneFreqHz by remember { mutableFloatStateOf(440f) }
    var toneBinauralHz by remember { mutableFloatStateOf(0f) }
    var toneBalance by remember { mutableFloatStateOf(0f) }
    var toneVolume by remember { mutableFloatStateOf(0.45f) }
    var toneScopeSamples by remember { mutableStateOf<List<Float>>(List(44) { 0f }) }

    LaunchedEffect(activeTab) {
        if (activeTab != AudioToolboxTab.SPATIAL_3D_8D) {
            spatialPlaying = false
            micRecording8D = false
        }
        if (activeTab != AudioToolboxTab.LOOPER) {
            looperPlaying = false
            looperRecordingSlot = null
        }
        if (activeTab != AudioToolboxTab.METRONOME) metronomeRunning = false
        if (activeTab != AudioToolboxTab.TUNER) tunerRunning = false
        if (activeTab != AudioToolboxTab.TONE_GEN) toneRunning = false
    }

    DisposableEffect(Unit) {
        onDispose {
            spatialPlaying = false
            micRecording8D = false
            looperPlaying = false
            looperRecordingSlot = null
            metronomeRunning = false
            tunerRunning = false
            toneRunning = false
            decodedPcm = null
        }
    }

    // Real-Time 3D/8D AudioTrack Loop + Live Oscilloscope & 16-Band Spectrum Feed
    val latestSpatialConfig by rememberUpdatedState(spatialConfig)
    val latestDecodedPcm by rememberUpdatedState(decodedPcm)
    LaunchedEffect(spatialPlaying) {
        if (!spatialPlaying) {
            spatialScopeSamples = List(44) { 0f }
            spectrumBands = List(16) { 0f }
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val track = runCatching { AudioSpatialToolboxEngine.createStereoAudioTrack(2) }.getOrNull() ?: return@withContext
            val dsp = AudioSpatialToolboxEngine.SpatialDspState()
            val cursor = intArrayOf(0)
            val blockFrames = 1024
            val outBuf = ShortArray(blockFrames * 2)
            var frameTick = 0
            try {
                track.play()
                while (isActive) {
                    val az = dsp.processBlock(latestDecodedPcm, cursor, latestSpatialConfig, outBuf, blockFrames)
                    liveOrbitAngleDeg = az
                    if (frameTick % 2 == 0) {
                        spatialScopeSamples = AudioSpatialToolboxEngine.downsampleScope(outBuf, 44)
                        spectrumBands = AudioSpatialToolboxEngine.computeSpectrumBands(outBuf, 16)
                    }
                    frameTick++
                    track.write(outBuf, 0, outBuf.size)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    // Direct Mic-to-8D Quick Recorder (up to 10s mono PCM straight into 8D Orbit!)
    val mic8DPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            spatialPlaying = false
            micRecording8D = true
        }
    }
    LaunchedEffect(micRecording8D) {
        if (!micRecording8D) return@LaunchedEffect
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            micRecording8D = false
            return@LaunchedEffect
        }
        spatialPlaying = false
        micRecordSec = 0f
        val captured: FloatArray? = withContext(Dispatchers.IO) {
            val sampleRate = AudioSpatialToolboxEngine.SAMPLE_RATE
            val maxSamples = sampleRate * 10
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull() ?: return@withContext null
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return@withContext null
            }
            val accum = FloatArray(maxSamples)
            val chunk = ShortArray(2048)
            var total = 0
            try {
                recorder.startRecording()
                while (isActive && total < maxSamples) {
                    val read = recorder.read(chunk, 0, minOf(chunk.size, maxSamples - total))
                    if (read > 0) {
                        for (i in 0 until read) {
                            accum[total + i] = chunk[i] / 32768f
                        }
                        total += read
                        micRecordSec = total.toFloat() / sampleRate.toFloat()
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
            if (total >= sampleRate / 2) accum.copyOf(total) else null
        }
        micRecording8D = false
        if (captured != null) {
            val secs = captured.size.toFloat() / AudioSpatialToolboxEngine.SAMPLE_RATE.toFloat()
            selectedTrack = null
            decodedPcm = captured
            customMicLabel = String.format(Locale.GERMANY, "Mikrofon-Clip (%.1f s · 8D)", secs)
            detectedBpm = withContext(Dispatchers.Default) { AudioSpatialToolboxEngine.estimateBpm(captured) }
            spatialPlaying = true
        }
    }

    // 4-Track Pocket-Looper Recording Loop (up to 8s per track)
    val looperPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val slot = pendingLooperRecordSlot
        pendingLooperRecordSlot = null
        if (granted && slot != null) {
            looperPlaying = false
            looperRecordingSlot = slot
        }
    }
    LaunchedEffect(looperRecordingSlot) {
        val slot = looperRecordingSlot ?: return@LaunchedEffect
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            looperRecordingSlot = null
            return@LaunchedEffect
        }
        looperRecSec = 0f
        val recorded: FloatArray? = withContext(Dispatchers.IO) {
            val sr = AudioSpatialToolboxEngine.SAMPLE_RATE
            val maxSamples = sr * 8
            val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
            val rec = runCatching {
                AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
            }.getOrNull() ?: return@withContext null
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release(); return@withContext null
            }
            val accum = FloatArray(maxSamples)
            val chunk = ShortArray(2048)
            var total = 0
            try {
                rec.startRecording()
                while (isActive && total < maxSamples) {
                    val read = rec.read(chunk, 0, minOf(chunk.size, maxSamples - total))
                    if (read > 0) {
                        for (i in 0 until read) accum[total + i] = chunk[i] / 32768f
                        total += read
                        looperRecSec = total.toFloat() / sr.toFloat()
                    }
                }
            } finally {
                runCatching { rec.stop() }
                runCatching { rec.release() }
            }
            if (total >= sr / 3) accum.copyOf(total) else null
        }
        looperRecordingSlot = null
        if (recorded != null) {
            looperBuffers[slot] = recorded
            looperMuted[slot] = false
        }
    }

    // 4-Track Pocket-Looper Synchronized Playback Loop
    LaunchedEffect(looperPlaying) {
        if (!looperPlaying) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val track = runCatching { AudioSpatialToolboxEngine.createStereoAudioTrack(2) }.getOrNull() ?: return@withContext
            val blockFrames = 1024
            val outBuf = ShortArray(blockFrames * 2)
            var cursor = 0
            try {
                track.play()
                while (isActive) {
                    val activePairs = (0 until 4).mapNotNull { idx ->
                        val buf = looperBuffers[idx]
                        if (buf != null && buf.isNotEmpty() && !looperMuted[idx]) buf to looperVolumes[idx] else null
                    }
                    if (activePairs.isEmpty()) {
                        delay(60L)
                        continue
                    }
                    val masterLen = activePairs.maxOf { it.first.size }.coerceAtLeast(1024)
                    for (i in 0 until blockFrames) {
                        val pos = (cursor + i) % masterLen
                        var sum = 0f
                        for ((b, vol) in activePairs) {
                            sum += b[pos % b.size] * vol
                        }
                        val sample = (sum.coerceIn(-0.96f, 0.96f) * 32767f).toInt().toShort()
                        outBuf[i * 2] = sample
                        outBuf[i * 2 + 1] = sample
                    }
                    cursor = (cursor + blockFrames) % masterLen
                    track.write(outBuf, 0, outBuf.size)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    // Real-Time Metronome AudioTrack Loop
    val latestBpm by rememberUpdatedState(bpm)
    val latestBeats by rememberUpdatedState(beatsPerBar)
    LaunchedEffect(metronomeRunning) {
        if (!metronomeRunning) {
            currentBeat = 0
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val track = runCatching { AudioSpatialToolboxEngine.createStereoAudioTrack(2) }.getOrNull() ?: return@withContext
            val accentClick = AudioSpatialToolboxEngine.generateMetronomeClickPcm(true)
            val normalClick = AudioSpatialToolboxEngine.generateMetronomeClickPcm(false)
            var beat = 0
            try {
                track.play()
                while (isActive) {
                    val isAccent = (beat % latestBeats) == 0
                    currentBeat = (beat % latestBeats) + 1
                    val click = if (isAccent) accentClick else normalClick
                    track.write(click, 0, click.size)
                    beat++
                    val intervalMs = (60_000L / latestBpm.coerceIn(30, 240)) - 45L
                    delay(intervalMs.coerceAtLeast(80L))
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    // Real-Time Tone Generator + Binaural Beats AudioTrack Loop + Live Oscilloscope Feed
    val latestWave by rememberUpdatedState(toneWaveform)
    val latestFreq by rememberUpdatedState(toneFreqHz)
    val latestBinaural by rememberUpdatedState(toneBinauralHz)
    val latestBal by rememberUpdatedState(toneBalance)
    val latestVol by rememberUpdatedState(toneVolume)
    LaunchedEffect(toneRunning) {
        if (!toneRunning) {
            toneScopeSamples = List(44) { 0f }
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val track = runCatching { AudioSpatialToolboxEngine.createStereoAudioTrack(2) }.getOrNull() ?: return@withContext
            val phaseRef = doubleArrayOf(0.0, 0.0)
            val noiseState = FloatArray(8)
            val blockFrames = 1024
            val outBuf = ShortArray(blockFrames * 2)
            var tick = 0
            try {
                track.play()
                while (isActive) {
                    AudioSpatialToolboxEngine.fillToneGeneratorBlock(
                        waveform = latestWave,
                        frequencyHz = latestFreq,
                        balance = latestBal,
                        volume = latestVol,
                        phaseRef = phaseRef,
                        outStereo = outBuf,
                        frames = blockFrames,
                        binauralOffsetHz = latestBinaural,
                        noiseState = noiseState
                    )
                    if (tick % 2 == 0) {
                        toneScopeSamples = AudioSpatialToolboxEngine.downsampleScope(outBuf, 44)
                    }
                    tick++
                    track.write(outBuf, 0, outBuf.size)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    // Real-Time Microphone Chromatic Tuner Loop
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) tunerRunning = true
    }
    LaunchedEffect(tunerRunning) {
        if (!tunerRunning) return@LaunchedEffect
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            tunerRunning = false
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                AudioSpatialToolboxEngine.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    AudioSpatialToolboxEngine.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull() ?: return@withContext
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return@withContext
            }
            val buf = ShortArray(4096)
            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read >= 1024) {
                        val reading = AudioSpatialToolboxEngine.detectPitch(buf, read)
                        if (reading != null) tunerReading = reading
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .twoFingerContextMenu(enabled = pieMenuAnchor == null) { anchor ->
                pieMenuAnchor = anchor
            }
    ) {
        val pieViewportW = constraints.maxWidth.toFloat()
        val pieViewportH = constraints.maxHeight.toFloat()

    val audioAccent = Color(0xFF8B5CF6)
    val anyAudioActive = spatialPlaying || metronomeRunning || tunerRunning || looperPlaying || toneRunning || micRecording8D || looperRecordingSlot != null

    StudioAtmosphereBackdrop(accentColor = audioAccent) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color.Transparent,
        topBar = {
            StudioModuleTopBar(
                title = "Audio-Studio",
                subtitle = "3D/8D Raumklang, Looper, Metronom & Tuner",
                icon = Icons.Filled.SurroundSound,
                accentColor = audioAccent,
                onBack = onClose,
                backTestTag = "audio_toolbox_back_btn",
                trailingActions = {
                    if (anyAudioActive) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF3B0D18),
                            border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.72f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(Color(0xFFFB7185), CircleShape)
                                )
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFDA4AF)
                                )
                            }
                        }
                    }
                },
                bottomContent = {
                    val tabs = remember {
                        AudioToolboxTab.entries.map { tab ->
                            val icon = when (tab) {
                                AudioToolboxTab.SPATIAL_3D_8D -> Icons.Filled.SurroundSound
                                AudioToolboxTab.LOOPER -> Icons.Filled.Loop
                                AudioToolboxTab.METRONOME -> Icons.Filled.Timer
                                AudioToolboxTab.TUNER -> Icons.Filled.Mic
                                AudioToolboxTab.TONE_GEN -> Icons.Filled.GraphicEq
                            }
                            StudioTabSpec(
                                value = tab,
                                label = tab.label,
                                icon = icon,
                                testTag = "audio_tool_tab_${tab.name.lowercase()}"
                            )
                        }
                    }
                    StudioSegmentedPillBar(
                        tabs = tabs,
                        selected = activeTab,
                        accentColor = audioAccent,
                        onSelect = { activeTab = it }
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                AudioToolboxTab.SPATIAL_3D_8D -> {
                    Spatial3D8DPanel(
                        audioTracks = audioTracks,
                        selectedTrack = selectedTrack,
                        customMicLabel = customMicLabel,
                        detectedBpm = detectedBpm,
                        isDecoding = isDecoding,
                        isMicRecording = micRecording8D,
                        micRecordSec = micRecordSec,
                        config = spatialConfig,
                        isPlaying = spatialPlaying,
                        liveAngleDeg = if (spatialConfig.mode8D && spatialPlaying) liveOrbitAngleDeg else spatialConfig.azimuthDeg,
                        scopeSamples = spatialScopeSamples,
                        spectrumBands = spectrumBands,
                        onSelectTrack = { item ->
                            selectedTrack = item
                            customMicLabel = null
                            if (item == null) {
                                decodedPcm = null
                                detectedBpm = null
                            } else {
                                isDecoding = true
                                scope.launch(Dispatchers.IO) {
                                    val pcm = AudioSpatialToolboxEngine.decodeAudioUriToMonoPcm(context, Uri.parse(item.uriString))
                                    val estBpm = AudioSpatialToolboxEngine.estimateBpm(pcm)
                                    withContext(Dispatchers.Main) {
                                        decodedPcm = pcm
                                        detectedBpm = estBpm
                                        isDecoding = false
                                    }
                                }
                            }
                        },
                        onToggleMicRecord = {
                            if (micRecording8D) {
                                micRecording8D = false
                            } else {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    spatialPlaying = false
                                    micRecording8D = true
                                } else {
                                    mic8DPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onApplyDetectedBpmToMetronome = { est ->
                            bpm = est.coerceIn(30, 240)
                            activeTab = AudioToolboxTab.METRONOME
                        },
                        onUpdateConfig = { spatialConfig = it },
                        onTogglePlay = { spatialPlaying = !spatialPlaying },
                        onExportWav = {
                            val title = selectedTrack?.name?.substringBeforeLast('.')
                                ?: if (customMicLabel != null) "Mikrofon_8D" else "Spatial_Ambient"
                            val uri = selectedTrack?.uriString?.let { Uri.parse(it) }
                            onExportSpatialWav(title, uri, decodedPcm, spatialConfig)
                        },
                        onSendToVideoStudio = {
                            val title = selectedTrack?.name?.substringBeforeLast('.')
                                ?: if (customMicLabel != null) "Mikrofon_8D" else "Spatial_Ambient"
                            val uri = selectedTrack?.uriString?.let { Uri.parse(it) }
                            onSendSpatialToVideoStudio(title, uri, decodedPcm, spatialConfig)
                        },
                        onExportSpectrumMp4 = {
                            val title = selectedTrack?.name?.substringBeforeLast('.')
                                ?: if (customMicLabel != null) "Mikrofon_8D" else "Spatial_Ambient"
                            onExportSpectrumMp4(title, decodedPcm)
                        }
                    )
                }

                AudioToolboxTab.LOOPER -> {
                    PocketLooperPanel(
                        buffers = looperBuffers,
                        volumes = looperVolumes,
                        muted = looperMuted,
                        recordingSlot = looperRecordingSlot,
                        recSeconds = looperRecSec,
                        isPlaying = looperPlaying,
                        onToggleRecordSlot = { slot ->
                            if (looperRecordingSlot == slot) {
                                looperRecordingSlot = null
                            } else {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    looperPlaying = false
                                    looperRecordingSlot = slot
                                } else {
                                    pendingLooperRecordSlot = slot
                                    looperPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onToggleMute = { idx -> looperMuted[idx] = !looperMuted[idx] },
                        onVolumeChange = { idx, v -> looperVolumes[idx] = v },
                        onClearSlot = { idx -> looperBuffers[idx] = null },
                        onTogglePlay = { looperPlaying = !looperPlaying },
                        onSendMixTo8D = {
                            val pairs = (0 until 4).mapNotNull { idx ->
                                val b = looperBuffers[idx]
                                if (b != null && !looperMuted[idx]) b to looperVolumes[idx] else null
                            }
                            val mixed = AudioSpatialToolboxEngine.mixLooperTracks(pairs)
                            if (mixed != null) {
                                looperPlaying = false
                                selectedTrack = null
                                decodedPcm = mixed
                                customMicLabel = "4-Spur Looper Mix (${pairs.size} Spuren)"
                                detectedBpm = null
                                activeTab = AudioToolboxTab.SPATIAL_3D_8D
                                spatialPlaying = true
                            }
                        }
                    )
                }

                AudioToolboxTab.METRONOME -> {
                    MetronomePanel(
                        bpm = bpm,
                        beatsPerBar = beatsPerBar,
                        isRunning = metronomeRunning,
                        currentBeat = currentBeat,
                        onBpmChange = { bpm = it.coerceIn(30, 240) },
                        onBeatsChange = { beatsPerBar = it },
                        onTapTempo = {
                            val now = System.currentTimeMillis()
                            val diff = now - lastTapMs
                            lastTapMs = now
                            if (diff in 220L..2000L) {
                                bpm = (60_000L / diff).toInt().coerceIn(30, 240)
                            }
                        },
                        onToggleRun = { metronomeRunning = !metronomeRunning }
                    )
                }

                AudioToolboxTab.TUNER -> {
                    TunerPanel(
                        isRunning = tunerRunning,
                        reading = tunerReading,
                        selectedPreset = tunerPreset,
                        onSelectPreset = { tunerPreset = it },
                        onPlayReferenceTone = { freqHz ->
                            scope.launch(Dispatchers.IO) {
                                val track = runCatching { AudioSpatialToolboxEngine.createStereoAudioTrack(2) }.getOrNull() ?: return@launch
                                val pcm = AudioSpatialToolboxEngine.generateReferenceTonePcm(freqHz, 1.15f)
                                try {
                                    track.play()
                                    track.write(pcm, 0, pcm.size)
                                    delay(1150L)
                                } finally {
                                    runCatching { track.stop() }
                                    runCatching { track.release() }
                                }
                            }
                        },
                        onToggle = {
                            if (tunerRunning) {
                                tunerRunning = false
                            } else {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) tunerRunning = true
                                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    )
                }

                AudioToolboxTab.TONE_GEN -> {
                    ToneGeneratorPanel(
                        isRunning = toneRunning,
                        waveform = toneWaveform,
                        frequencyHz = toneFreqHz,
                        binauralHz = toneBinauralHz,
                        balance = toneBalance,
                        volume = toneVolume,
                        scopeSamples = toneScopeSamples,
                        onToggle = { toneRunning = !toneRunning },
                        onWaveformChange = { toneWaveform = it },
                        onFrequencyChange = { toneFreqHz = it.coerceIn(20f, 16000f) },
                        onBinauralChange = { toneBinauralHz = it.coerceIn(0f, 50f) },
                        onBalanceChange = { toneBalance = it.coerceIn(-1f, 1f) },
                        onVolumeChange = { toneVolume = it.coerceIn(0.05f, 1f) }
                    )
                }
            }
        }
    }
    }

        com.example.ui.components.RadialPieTriggerPill(
            label = "Pi-Menü",
            accent = Color(0xFFA78BFA),
            testTagName = "audio_toolbox_pie_btn",
            onClick = { pieMenuAnchor = Offset.Zero },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(14.dp)
        )

        pieMenuAnchor?.let { anchor ->
            val rings = remember(activeTab, spatialPlaying, spatialConfig.mode8D, spatialConfig.playbackSpeed) {
                listOf(
                    com.example.ui.components.RadialPieRing(
                        label = "Audio-Tools",
                        accentHex = 0xFFA78BFAL,
                        nodes = listOf(
                            com.example.ui.components.RadialPieNode("tab_8d", "3D / 8D", Icons.Filled.SurroundSound, 0xFF8B5CF6L, active = activeTab == AudioToolboxTab.SPATIAL_3D_8D),
                            com.example.ui.components.RadialPieNode("tab_looper", "Looper", Icons.Filled.Loop, 0xFF34D399L, active = activeTab == AudioToolboxTab.LOOPER),
                            com.example.ui.components.RadialPieNode("tab_metro", "Metronom", Icons.Filled.Timer, 0xFFF59E0BL, active = activeTab == AudioToolboxTab.METRONOME),
                            com.example.ui.components.RadialPieNode("tab_tuner", "Stimmen", Icons.Filled.Mic, 0xFF38BDF8L, active = activeTab == AudioToolboxTab.TUNER),
                            com.example.ui.components.RadialPieNode("tab_tone", "Generator", Icons.Filled.GraphicEq, 0xFFEC4899L, active = activeTab == AudioToolboxTab.TONE_GEN)
                        )
                    ),
                    com.example.ui.components.RadialPieRing(
                        label = "8D & Export",
                        accentHex = 0xFF38BDF8L,
                        nodes = listOf(
                            com.example.ui.components.RadialPieNode("play_8d", if (spatialPlaying) "Stop" else "Play", if (spatialPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow, 0xFF34D399L, active = spatialPlaying),
                            com.example.ui.components.RadialPieNode("toggle_8d", "8D Orbit", Icons.Filled.Headphones, 0xFFA78BFAL, active = spatialConfig.mode8D),
                            com.example.ui.components.RadialPieNode("slowed", "Slowed", Icons.Filled.VolumeUp, 0xFF38BDF8L, active = spatialConfig.playbackSpeed < 0.92f),
                            com.example.ui.components.RadialPieNode("nightcore", "Nightcore", Icons.Filled.GraphicEq, 0xFFEC4899L, active = spatialConfig.playbackSpeed > 1.12f),
                            com.example.ui.components.RadialPieNode("export_wav", "WAV Export", Icons.Filled.Save, 0xFFFBBF24L),
                            com.example.ui.components.RadialPieNode("to_studio", "→ Video", Icons.Filled.MovieCreation, 0xFF2DD4BFL)
                        )
                    )
                )
            }
            com.example.ui.components.UniversalRadialPieMenuOverlay(
                anchorPx = anchor,
                viewportWidthPx = pieViewportW,
                viewportHeightPx = pieViewportH,
                rings = rings,
                initialRingIndex = 0,
                titleHint = "2-Finger-Tipp • Audio-Toolbox Pi-Menü",
                onSelectNode = { id ->
                    when (id) {
                        "tab_8d" -> activeTab = AudioToolboxTab.SPATIAL_3D_8D
                        "tab_looper" -> activeTab = AudioToolboxTab.LOOPER
                        "tab_metro" -> activeTab = AudioToolboxTab.METRONOME
                        "tab_tuner" -> activeTab = AudioToolboxTab.TUNER
                        "tab_tone" -> activeTab = AudioToolboxTab.TONE_GEN
                        "play_8d" -> {
                            activeTab = AudioToolboxTab.SPATIAL_3D_8D
                            spatialPlaying = !spatialPlaying
                        }
                        "toggle_8d" -> {
                            activeTab = AudioToolboxTab.SPATIAL_3D_8D
                            spatialConfig = spatialConfig.copy(mode8D = !spatialConfig.mode8D)
                        }
                        "slowed" -> {
                            activeTab = AudioToolboxTab.SPATIAL_3D_8D
                            spatialConfig = spatialConfig.copy(playbackSpeed = 0.82f, reverbWet = 0.58f, bassWarmth = 0.45f)
                        }
                        "nightcore" -> {
                            activeTab = AudioToolboxTab.SPATIAL_3D_8D
                            spatialConfig = spatialConfig.copy(playbackSpeed = 1.24f, reverbWet = 0.22f)
                        }
                        "export_wav" -> {
                            val title = customMicLabel ?: selectedTrack?.name ?: "8D_Audio"
                            val uri = selectedTrack?.uriString?.let { Uri.parse(it) }
                            onExportSpatialWav(title, uri, decodedPcm, spatialConfig)
                        }
                        "to_studio" -> {
                            val title = customMicLabel ?: selectedTrack?.name ?: "8D_Audio"
                            val uri = selectedTrack?.uriString?.let { Uri.parse(it) }
                            onSendSpatialToVideoStudio(title, uri, decodedPcm, spatialConfig)
                        }
                    }
                },
                onDismiss = { pieMenuAnchor = null }
            )
        }
    }
}

@Composable
private fun LiveOscilloscopeStrip(
    samples: List<Float>,
    active: Boolean,
    accent: Color,
    label: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0A1020),
        border = BorderStroke(1.dp, accent.copy(alpha = if (active) 0.55f else 0.2f)),
        modifier = Modifier.fillMaxWidth().height(64.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val midY = size.height / 2f
                drawLine(Color(0xFF1E293B), Offset(0f, midY), Offset(size.width, midY), 1.2f)
                if (samples.isEmpty()) return@Canvas
                val step = size.width / samples.size.coerceAtLeast(1)
                samples.forEachIndexed { idx, v ->
                    val x = idx * step + step * 0.5f
                    val amp = (abs(v) * size.height * 0.46f).coerceAtLeast(if (active) 3f else 1.5f)
                    val barColor = if (active) accent else Color(0xFF334155)
                    drawLine(
                        color = barColor,
                        start = Offset(x, midY - amp),
                        end = Offset(x, midY + amp),
                        strokeWidth = (step * 0.56f).coerceIn(2f, 6f),
                        cap = StrokeCap.Round
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFamily,
                color = if (active) accent else Color(0xFF64748B),
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

@Composable
private fun LiveSpectrumAnalyzerStrip(
    bands: List<Float>,
    active: Boolean,
    detectedBpm: Int?,
    onTapBpm: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0A1020),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = if (active) 0.50f else 0.20f)),
        modifier = Modifier.fillMaxWidth().height(72.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (bands.isEmpty()) return@Canvas
                val gap = 4f
                val barW = ((size.width - gap * (bands.size - 1)) / bands.size).coerceAtLeast(4f)
                bands.forEachIndexed { idx, v ->
                    val x = idx * (barW + gap)
                    val h = (v.coerceIn(0f, 1f) * size.height * 0.88f).coerceAtLeast(if (active) 4f else 2f)
                    val ratio = idx.toFloat() / (bands.size - 1).coerceAtLeast(1)
                    val barCol = when {
                        !active -> Color(0xFF334155)
                        ratio < 0.35f -> Color(0xFF34D399)
                        ratio < 0.72f -> Color(0xFF38BDF8)
                        else -> Color(0xFFF472B6)
                    }
                    drawRect(
                        color = barCol,
                        topLeft = Offset(x, size.height - h),
                        size = androidx.compose.ui.geometry.Size(barW, h)
                    )
                }
            }
            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (detectedBpm != null) {
                    Surface(
                        onClick = { onTapBpm(detectedBpm) },
                        shape = RoundedCornerShape(7.dp),
                        color = Color(0xFF0F2940),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8))
                    ) {
                        Text(
                            text = "≈ $detectedBpm BPM →",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "16-BAND SPEKTRUM",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = if (active) Color(0xFF38BDF8) else Color(0xFF64748B)
                )
            }
        }
    }
}

@Composable
private fun Spatial3D8DPanel(
    audioTracks: List<MediaFileEntity>,
    selectedTrack: MediaFileEntity?,
    customMicLabel: String?,
    detectedBpm: Int?,
    isDecoding: Boolean,
    isMicRecording: Boolean,
    micRecordSec: Float,
    config: SpatialConfig,
    isPlaying: Boolean,
    liveAngleDeg: Float,
    scopeSamples: List<Float>,
    spectrumBands: List<Float>,
    onSelectTrack: (MediaFileEntity?) -> Unit,
    onToggleMicRecord: () -> Unit,
    onApplyDetectedBpmToMetronome: (Int) -> Unit,
    onUpdateConfig: (SpatialConfig) -> Unit,
    onTogglePlay: () -> Unit,
    onExportWav: () -> Unit,
    onSendToVideoStudio: () -> Unit,
    onExportSpectrumMp4: () -> Unit = {}
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = config.mode8D,
            onClick = { onUpdateConfig(config.copy(mode8D = true)) },
            label = { Text("8D Auto-Orbit (360°)") },
            leadingIcon = { Icon(Icons.Filled.Headphones, null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.weight(1f).testTag("spatial_mode_8d")
        )
        FilterChip(
            selected = !config.mode8D,
            onClick = { onUpdateConfig(config.copy(mode8D = false)) },
            label = { Text("3D Manuell") },
            leadingIcon = { Icon(Icons.Filled.SurroundSound, null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.weight(1f).testTag("spatial_mode_3d")
        )
    }

    // Interactive 360° Binaural Head-Orbit Radar Pad
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF0C1426),
        border = BorderStroke(1.dp, Color(0xFFA78BFA).copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().height(215.dp)
    ) {
        val latestCfg by rememberUpdatedState(config)
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = pos.x - cx
                            val dy = pos.y - cy
                            val maxR = minOf(cx, cy) * 0.82f
                            val distNorm = (hypot(dx, dy) / maxR).coerceIn(0.15f, 1f)
                            val azDeg = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
                            onUpdateConfig(
                                latestCfg.copy(
                                    mode8D = false,
                                    azimuthDeg = azDeg,
                                    distanceMeters = 0.35f + distNorm * 2.4f
                                )
                            )
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val pos = change.position
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = pos.x - cx
                            val dy = pos.y - cy
                            val maxR = minOf(cx, cy) * 0.82f
                            val distNorm = (hypot(dx, dy) / maxR).coerceIn(0.15f, 1f)
                            val azDeg = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
                            onUpdateConfig(
                                latestCfg.copy(
                                    mode8D = false,
                                    azimuthDeg = azDeg,
                                    distanceMeters = 0.35f + distNorm * 2.4f
                                )
                            )
                        }
                    }
                    .testTag("spatial_360_radar")
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = minOf(cx, cy) * 0.82f

                listOf(0.35f, 0.68f, 1f).forEach { frac ->
                    drawCircle(
                        color = Color(0xFF334155).copy(alpha = 0.55f),
                        radius = maxR * frac,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.4f)
                    )
                }
                drawLine(Color(0xFF1E293B), Offset(cx - maxR, cy), Offset(cx + maxR, cy), 1.2f)
                drawLine(Color(0xFF1E293B), Offset(cx, cy - maxR), Offset(cx, cy + maxR), 1.2f)

                drawCircle(Color(0xFF1E293B), 22f, Offset(cx, cy))
                drawCircle(Color(0xFF38BDF8), 22f, Offset(cx, cy), style = Stroke(width = 2.2f))
                drawCircle(Color(0xFF38BDF8), 5f, Offset(cx, cy - 23f))

                val distFrac = ((config.distanceMeters - 0.35f) / 2.4f).coerceIn(0.18f, 1f)
                val rad = liveAngleDeg * (PI / 180.0)
                val sx = cx + (sin(rad) * maxR * distFrac).toFloat()
                val sy = cy - (cos(rad) * maxR * distFrac).toFloat()

                drawLine(Color(0xFFA78BFA).copy(alpha = 0.5f), Offset(cx, cy), Offset(sx, sy), 2.5f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFA78BFA), Color(0xFF38BDF8).copy(alpha = 0.1f)),
                        center = Offset(sx, sy),
                        radius = 34f
                    ),
                    radius = 34f,
                    center = Offset(sx, sy)
                )
                drawCircle(Color.White, 9f, Offset(sx, sy))
            }

            Text(
                text = "KOPFHÖRER · ${liveAngleDeg.roundToInt()}° · ${String.format(Locale.GERMANY, "%.1f m", config.distanceMeters)}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFamily,
                color = Color(0xFFCBD5E1),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
            )
            Text("L", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
            Text("R", color = Color(0xFF34D399), fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
            Text("VORNE", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp))
        }
    }

    // Live Oscilloscope + 16-Band Frequency Spectrum Analyzer
    LiveOscilloscopeStrip(
        samples = scopeSamples,
        active = isPlaying,
        accent = Color(0xFFA78BFA),
        label = if (isPlaying) "LIVE OSZILLOSKOP" else "BEREIT"
    )
    LiveSpectrumAnalyzerStrip(
        bands = spectrumBands,
        active = isPlaying,
        detectedBpm = detectedBpm,
        onTapBpm = onApplyDetectedBpmToMetronome
    )

    // Play / Full-Song Streaming WAV Export / Send to Video-Studio
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onTogglePlay,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isPlaying) Color(0xFFEF4444) else Color(0xFF8B5CF6)
            ),
            modifier = Modifier.weight(1f).height(46.dp).testTag("spatial_play_btn")
        ) {
            Icon(if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow, null)
            Spacer(Modifier.width(5.dp))
            Text(
                text = if (isPlaying) "Stopp" else if (config.mode8D) "8D Start" else "3D Start",
                fontWeight = FontWeight.Bold
            )
        }
        OutlinedButton(
            onClick = onExportWav,
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier.height(46.dp).testTag("spatial_export_wav_btn")
        ) {
            Icon(Icons.Filled.Save, null, modifier = Modifier.size(17.dp), tint = Color(0xFF34D399))
            Spacer(Modifier.width(4.dp))
            Text(if (selectedTrack != null) "Voll-WAV" else "WAV", color = Color(0xFF34D399))
        }
        OutlinedButton(
            onClick = onSendToVideoStudio,
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier.height(46.dp).testTag("spatial_send_video_btn")
        ) {
            Icon(Icons.Filled.MovieCreation, null, modifier = Modifier.size(17.dp), tint = Color(0xFF38BDF8))
            Spacer(Modifier.width(4.dp))
            Text("Video", color = Color(0xFF38BDF8))
        }
    }

    OutlinedButton(
        onClick = onExportSpectrumMp4,
        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().height(42.dp).testTag("spatial_export_spectrum_mp4_btn")
    ) {
        Icon(Icons.Filled.GraphicEq, null, modifier = Modifier.size(17.dp), tint = Color(0xFFF59E0B))
        Spacer(Modifier.width(6.dp))
        Text("Animiertes Spektrum-Video (MP4) exportieren", color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold)
    }

    // Audio Source Picker + Direct Mic-to-8D Quick Recorder
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF111A2E),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        isMicRecording -> String.format(Locale.GERMANY, "Aufnahme läuft… %.1f / 10,0 s", micRecordSec)
                        isDecoding -> "Lade Live-Vorschau…"
                        customMicLabel != null -> "Quelle: $customMicLabel"
                        selectedTrack != null -> "Quelle: ${selectedTrack.name} · Voll-WAV"
                        else -> "Quelle: Demo Ambient-Pad"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isMicRecording) Color(0xFFF87171) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onToggleMicRecord,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isMicRecording) Color(0xFFEF4444) else Color(0xFF10B981)
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp).testTag("spatial_mic_to_8d_btn")
                ) {
                    Icon(if (isMicRecording) Icons.Filled.Stop else Icons.Filled.Mic, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isMicRecording) "Stopp" else "Mic → 8D", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedTrack == null && customMicLabel == null,
                    onClick = { onSelectTrack(null) },
                    label = { Text("Demo Ambient-Pad") }
                )
                audioTracks.take(20).forEach { track ->
                    FilterChip(
                        selected = selectedTrack?.uriString == track.uriString,
                        onClick = { onSelectTrack(track) },
                        label = { Text(track.name.take(22), maxLines = 1) }
                    )
                }
            }
        }
    }

    // Master Presets & 5-Band Parametric Biquad EQ (Live + WAV Export)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF111A2E),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Master-Presets & 5-Band Equalizer (Live + WAV-Export)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF38BDF8)
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AudioEqPreset.entries.forEach { preset ->
                    val isSelected = config.eqBandsDb == preset.bandsDb
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onUpdateConfig(
                                config.copy(
                                    eqBandsDb = preset.bandsDb,
                                    reverbWet = preset.reverbWet ?: config.reverbWet,
                                    bassWarmth = preset.bassWarmth ?: config.bassWarmth
                                )
                            )
                        },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("audio_preset_${preset.name.lowercase()}")
                    )
                }
            }
            val eqLabels = listOf("60 Hz", "250 Hz", "1 kHz", "4 kHz", "12 kHz")
            eqLabels.forEachIndexed { idx, bandLbl ->
                val curDb = config.eqBandsDb.getOrElse(idx) { 0f }
                AudioSliderRow(
                    label = "EQ $bandLbl",
                    valueText = String.format(Locale.GERMANY, "%+.1f dB", curDb),
                    value = curDb,
                    range = -10f..10f
                ) { nextDb ->
                    val updated = MutableList(5) { k -> config.eqBandsDb.getOrElse(k) { 0f } }
                    updated[idx] = (nextDb * 2f).roundToInt() / 2f
                    onUpdateConfig(config.copy(eqBandsDb = updated))
                }
            }
        }
    }

    // Spatial DSP Sliders
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF111A2E),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (config.mode8D) {
                AudioSliderRow(
                    label = "8D Rotations-Geschwindigkeit",
                    valueText = String.format(Locale.GERMANY, "%.2f U/s", config.orbitSpeedHz),
                    value = config.orbitSpeedHz,
                    range = 0.05f..0.60f
                ) { onUpdateConfig(config.copy(orbitSpeedHz = it)) }
            }
            AudioSliderRow(
                label = "Abstand zum Kopf",
                valueText = String.format(Locale.GERMANY, "%.1f m", config.distanceMeters),
                value = config.distanceMeters,
                range = 0.35f..2.80f
            ) { onUpdateConfig(config.copy(distanceMeters = it)) }

            AudioSliderRow(
                label = "Raumhall / 8D-Arena",
                valueText = "${(config.reverbWet * 100f).roundToInt()}%",
                value = config.reverbWet,
                range = 0f..0.80f
            ) { onUpdateConfig(config.copy(reverbWet = it)) }

            AudioSliderRow(
                label = "Bass-Wärme",
                valueText = "${(config.bassWarmth * 100f).roundToInt()}%",
                value = config.bassWarmth,
                range = 0f..0.80f
            ) { onUpdateConfig(config.copy(bassWarmth = it)) }

            Text(
                text = "Tempo & Pitch (Slowed+Reverb / Nightcore · Live + WAV)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF472B6),
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple("Normal", 1.0f, null),
                    Triple("Slowed + Reverb", 0.82f, 0.56f),
                    Triple("Nightcore", 1.24f, 0.22f),
                    Triple("Deep 0,72×", 0.72f, 0.45f)
                ).forEach { (lbl, spd, rev) ->
                    FilterChip(
                        selected = abs(config.playbackSpeed - spd) < 0.025f,
                        onClick = {
                            onUpdateConfig(
                                config.copy(
                                    playbackSpeed = spd,
                                    reverbWet = rev ?: config.reverbWet
                                )
                            )
                        },
                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("spatial_speed_${lbl.lowercase().replace(" ", "_")}")
                    )
                }
            }
            AudioSliderRow(
                label = "Geschwindigkeit & Tonhöhe",
                valueText = String.format(Locale.GERMANY, "%.2f×", config.playbackSpeed),
                value = config.playbackSpeed,
                range = 0.65f..1.45f
            ) { onUpdateConfig(config.copy(playbackSpeed = (it * 50f).roundToInt() / 50f)) }
        }
    }
}

@Composable
private fun PocketLooperPanel(
    buffers: List<FloatArray?>,
    volumes: List<Float>,
    muted: List<Boolean>,
    recordingSlot: Int?,
    recSeconds: Float,
    isPlaying: Boolean,
    onToggleRecordSlot: (Int) -> Unit,
    onToggleMute: (Int) -> Unit,
    onVolumeChange: (Int, Float) -> Unit,
    onClearSlot: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onSendMixTo8D: () -> Unit
) {
    val recordedCount = buffers.count { it != null }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF111A2E),
        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "4-Spur Pocket-Looper (Overdub)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "$recordedCount / 4 Spuren aufgenommen · bis 8 Sek. pro Spur",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }
                if (recordingSlot != null) {
                    Text(
                        text = String.format(Locale.GERMANY, "REC %.1f s", recSeconds),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF87171)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onTogglePlay,
                    enabled = recordedCount > 0 && recordingSlot == null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlaying) Color(0xFFEF4444) else Color(0xFF10B981)
                    ),
                    modifier = Modifier.weight(1f).height(44.dp).testTag("looper_play_btn")
                ) {
                    Icon(if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(5.dp))
                    Text(if (isPlaying) "Loop Stopp" else "Alle abspielen", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onSendMixTo8D,
                    enabled = recordedCount > 0 && recordingSlot == null,
                    modifier = Modifier.height(44.dp).testTag("looper_send_8d_btn")
                ) {
                    Icon(Icons.Filled.SurroundSound, null, tint = Color(0xFFA78BFA), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mix → 8D", color = Color(0xFFA78BFA), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }

            val trackColors = listOf(Color(0xFF38BDF8), Color(0xFF34D399), Color(0xFFFBBF24), Color(0xFFF472B6))
            for (idx in 0 until 4) {
                val buf = buffers[idx]
                val isRec = recordingSlot == idx
                val col = trackColors[idx]
                val durText = buf?.let {
                    String.format(Locale.GERMANY, "%.1f s", it.size.toFloat() / AudioSpatialToolboxEngine.SAMPLE_RATE.toFloat())
                } ?: "Leer"
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0A1222),
                    border = BorderStroke(1.dp, if (isRec) Color(0xFFEF4444) else col.copy(alpha = if (buf != null) 0.5f else 0.18f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Spur ${idx + 1} · $durText",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = col,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onToggleRecordSlot(idx) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRec) Color(0xFFEF4444) else Color(0xFF1E293B)
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp).testTag("looper_rec_$idx")
                            ) {
                                Icon(if (isRec) Icons.Filled.Stop else Icons.Filled.Mic, null, modifier = Modifier.size(14.dp), tint = if (isRec) Color.White else col)
                                Spacer(Modifier.width(4.dp))
                                Text(if (isRec) "Stopp" else "Aufn.", style = MaterialTheme.typography.labelSmall)
                            }
                            if (buf != null) {
                                IconButton(onClick = { onToggleMute(idx) }, modifier = Modifier.size(32.dp)) {
                                    Icon(
                                        if (muted[idx]) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                        contentDescription = "Stumm",
                                        tint = if (muted[idx]) Color(0xFFF87171) else Color(0xFF34D399),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { onClearSlot(idx) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Spur löschen", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        if (buf != null) {
                            Slider(
                                value = volumes[idx],
                                onValueChange = { onVolumeChange(idx, it) },
                                valueRange = 0.05f..1.0f,
                                modifier = Modifier.fillMaxWidth().height(26.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetronomePanel(
    bpm: Int,
    beatsPerBar: Int,
    isRunning: Boolean,
    currentBeat: Int,
    onBpmChange: (Int) -> Unit,
    onBeatsChange: (Int) -> Unit,
    onTapTempo: () -> Unit,
    onToggleRun: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF111A2E),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "$bpm BPM",
                fontSize = 44.sp,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF38BDF8)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (b in 1..beatsPerBar) {
                    val active = isRunning && currentBeat == b
                    val col = when {
                        active && b == 1 -> Color(0xFFFBBF24)
                        active -> Color(0xFF34D399)
                        else -> Color(0xFF1E293B)
                    }
                    Box(
                        modifier = Modifier
                            .size(if (b == 1) 24.dp else 18.dp)
                            .background(col, CircleShape)
                    )
                }
            }

            Slider(
                value = bpm.toFloat(),
                onValueChange = { onBpmChange(it.roundToInt()) },
                valueRange = 30f..240f,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2, 3, 4, 6).forEach { bar ->
                    FilterChip(
                        selected = beatsPerBar == bar,
                        onClick = { onBeatsChange(bar) },
                        label = { Text("$bar/4") }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onToggleRun,
                    colors = ButtonDefaults.buttonColors(containerColor = if (isRunning) Color(0xFFEF4444) else Color(0xFF38BDF8)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("metronome_play_btn")
                ) {
                    Icon(if (isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRunning) "Stopp" else "Start", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onTapTempo,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("metronome_tap_btn")
                ) {
                    Text("Tap-Tempo")
                }
            }
        }
    }
}

@Composable
private fun TunerPanel(
    isRunning: Boolean,
    reading: TunerReading,
    selectedPreset: TunerPreset,
    onSelectPreset: (TunerPreset) -> Unit,
    onPlayReferenceTone: (Float) -> Unit,
    onToggle: () -> Unit
) {
    val inTune = reading.frequencyHz > 0f && abs(reading.centsOffset) <= 6f
    val accent = when {
        reading.frequencyHz <= 0f -> Color(0xFF64748B)
        inTune -> Color(0xFF34D399)
        else -> Color(0xFFFBBF24)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF111A2E),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (reading.frequencyHz > 0f) "${reading.noteName}${reading.octave}" else "—",
                fontSize = 56.sp,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = if (reading.frequencyHz > 0f) {
                    String.format(Locale.GERMANY, "%.1f Hz · %+.0f Cent", reading.frequencyHz, reading.centsOffset)
                } else {
                    if (isRunning) "Spiele eine Saite oder singe einen Ton…" else "Tippe auf Start für Mikrofon-Stimmgerät"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = JetBrainsMonoFamily,
                color = Color(0xFFCBD5E1)
            )

            Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
                val midX = size.width / 2f
                val barY = size.height / 2f
                drawLine(Color(0xFF334155), Offset(24f, barY), Offset(size.width - 24f, barY), 6f)
                drawLine(Color(0xFF34D399), Offset(midX, 6f), Offset(midX, size.height - 6f), 4f)
                if (reading.frequencyHz > 0f) {
                    val norm = (reading.centsOffset / 50f).coerceIn(-1f, 1f)
                    val needleX = midX + norm * (midX - 28f)
                    drawCircle(accent, 11f, Offset(needleX, barY))
                }
            }

            // Instrument Tuning Presets + Clickable String Reference Tones!
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TunerPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Text(
                text = "Referenzton antippen (${selectedPreset.label} · A4 = 440 Hz):",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8)
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectedPreset.strings.forEach { (noteLbl, hz) ->
                    OutlinedButton(
                        onClick = { onPlayReferenceTone(hz) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp).testTag("tuner_ref_$noteLbl")
                    ) {
                        Text(
                            text = "$noteLbl (${hz.roundToInt()}Hz)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFF38BDF8)
                        )
                    }
                }
            }

            Button(
                onClick = onToggle,
                colors = ButtonDefaults.buttonColors(containerColor = if (isRunning) Color(0xFFEF4444) else Color(0xFF34D399)),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tuner_toggle_btn")
            ) {
                Icon(if (isRunning) Icons.Filled.Stop else Icons.Filled.Mic, null)
                Spacer(Modifier.width(6.dp))
                Text(if (isRunning) "Mikrofon stoppen" else "Stimmgerät starten", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ToneGeneratorPanel(
    isRunning: Boolean,
    waveform: ToneWaveform,
    frequencyHz: Float,
    binauralHz: Float,
    balance: Float,
    volume: Float,
    scopeSamples: List<Float>,
    onToggle: () -> Unit,
    onWaveformChange: (ToneWaveform) -> Unit,
    onFrequencyChange: (Float) -> Unit,
    onBinauralChange: (Float) -> Unit,
    onBalanceChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF111A2E),
        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = if (binauralHz > 0.1f) {
                    "L ${frequencyHz.roundToInt()} Hz / R ${(frequencyHz + binauralHz).roundToInt()} Hz (Δ ${String.format(Locale.GERMANY, "%.1f", binauralHz)} Hz)"
                } else {
                    "${frequencyHz.roundToInt()} Hz · ${waveform.label}"
                },
                fontSize = 22.sp,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFBBF24)
            )

            LiveOscilloscopeStrip(
                samples = scopeSamples,
                active = isRunning,
                accent = Color(0xFFFBBF24),
                label = if (isRunning) waveform.label.uppercase() else "OSZILLOSKOP"
            )

            // Waveform + Pink/Brown Noise Selector
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToneWaveform.entries.forEach { wf ->
                    FilterChip(
                        selected = waveform == wf,
                        onClick = { onWaveformChange(wf) },
                        label = { Text(wf.label) }
                    )
                }
            }

            // Binaural Focus Beats Presets
            Text(
                text = "Binaurale Fokus-Beats (Kopfhörer · Links/Rechts Differenz)",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8)
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0f to "Aus",
                    2.5f to "Delta 2,5 Hz Schlaf",
                    6.0f to "Theta 6 Hz Meditation",
                    10.0f to "Alpha 10 Hz Fokus",
                    40.0f to "Gamma 40 Hz Deep Work"
                ).forEach { (delta, label) ->
                    FilterChip(
                        selected = abs(binauralHz - delta) < 0.2f,
                        onClick = {
                            onBinauralChange(delta)
                            if (delta > 0f) {
                                onWaveformChange(ToneWaveform.SINE)
                                if (frequencyHz > 500f || frequencyHz < 120f) onFrequencyChange(200f)
                            }
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // Quick Frequency Presets
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    165f to "165 Hz Speaker-Clean",
                    200f to "200 Hz Binaural-Basis",
                    432f to "432 Hz",
                    440f to "440 Hz A4",
                    1000f to "1 kHz Test",
                    8000f to "8 kHz Hörtest"
                ).forEach { (hz, label) ->
                    OutlinedButton(
                        onClick = { onFrequencyChange(hz) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            AudioSliderRow(
                label = "Trägerfrequenz",
                valueText = "${frequencyHz.roundToInt()} Hz",
                value = frequencyHz,
                range = 20f..12000f,
                onChange = onFrequencyChange
            )
            AudioSliderRow(
                label = "Binaural-Differenz (R = L + Δ)",
                valueText = String.format(Locale.GERMANY, "+%.1f Hz", binauralHz),
                value = binauralHz,
                range = 0f..50f,
                onChange = onBinauralChange
            )
            AudioSliderRow(
                label = "Stereo-Balance (L / Mitte / R)",
                valueText = when {
                    balance < -0.15f -> "Links ${(abs(balance) * 100).roundToInt()}%"
                    balance > 0.15f -> "Rechts ${(balance * 100).roundToInt()}%"
                    else -> "Mitte"
                },
                value = balance,
                range = -1f..1f,
                onChange = onBalanceChange
            )
            AudioSliderRow(
                label = "Lautstärke",
                valueText = "${(volume * 100f).roundToInt()}%",
                value = volume,
                range = 0.05f..1f,
                onChange = onVolumeChange
            )

            Button(
                onClick = onToggle,
                colors = ButtonDefaults.buttonColors(containerColor = if (isRunning) Color(0xFFEF4444) else Color(0xFFF59E0B)),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tone_gen_toggle_btn")
            ) {
                Icon(if (isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(if (isRunning) "Ton stoppen" else "Ton abspielen", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
            Text(valueText, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(30.dp)
        )
    }
}

package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class AudioToolboxTab(val label: String) {
    SPATIAL_3D_8D("3D / 8D Audio"),
    LOOPER("4-Spur Looper"),
    METRONOME("Metronom"),
    TUNER("Stimmgerät"),
    TONE_GEN("Tongenerator")
}

enum class TunerPreset(val label: String, val strings: List<Pair<String, Float>>) {
    GUITAR_STD(
        "Gitarre Standard",
        listOf("E2" to 82.41f, "A2" to 110.00f, "D3" to 146.83f, "G3" to 196.00f, "H3" to 246.94f, "E4" to 329.63f)
    ),
    DROP_D(
        "Gitarre Drop-D",
        listOf("D2" to 73.42f, "A2" to 110.00f, "D3" to 146.83f, "G3" to 196.00f, "H3" to 246.94f, "E4" to 329.63f)
    ),
    UKULELE(
        "Ukulele G-C-E-A",
        listOf("G4" to 392.00f, "C4" to 261.63f, "E4" to 329.63f, "A4" to 440.00f)
    ),
    BASS_4(
        "Bass 4-Saiter",
        listOf("E1" to 41.20f, "A1" to 55.00f, "D2" to 73.42f, "G2" to 98.00f)
    )
}

enum class ToneWaveform(val label: String) {
    SINE("Sinus"),
    SQUARE("Rechteck"),
    TRIANGLE("Dreieck"),
    SAWTOOTH("Sägezahn"),
    WHITE_NOISE("Weißes Rauschen"),
    PINK_NOISE("Rosa Rauschen"),
    BROWN_NOISE("Braunes Rauschen")
}

data class TunerReading(
    val frequencyHz: Float,
    val noteName: String,
    val octave: Int,
    val centsOffset: Float,
    val signalLevel: Float
)

enum class AudioEqPreset(
    val label: String,
    val bandsDb: List<Float>,
    val reverbWet: Float? = null,
    val bassWarmth: Float? = null
) {
    NEUTRAL("Neutral", listOf(0f, 0f, 0f, 0f, 0f), 0.30f, 0.20f),
    CONCERT_HALL("Konzertsaal", listOf(3f, 1.5f, 0f, 2f, 3.5f), 0.58f, 0.32f),
    STUDIO_HEADPHONES("Kopfhörer-Studio", listOf(1.5f, -0.5f, 1f, 2.5f, 2f), 0.16f, 0.14f),
    NIGHT_BASS("Nacht-Bass", listOf(7f, 4f, -1f, 0.5f, -1.5f), 0.34f, 0.62f),
    LO_FI("Lo-Fi", listOf(2f, 3f, 1f, -4.5f, -7.5f), 0.46f, 0.42f)
}

data class SpatialConfig(
    val mode8D: Boolean = true,
    val azimuthDeg: Float = 0f,       // 0 = front, +90 = right, -90 = left, 180 = behind
    val distanceMeters: Float = 1.0f, // 0.35 .. 3.0 m
    val orbitSpeedHz: Float = 0.16f,  // 8D revolutions per second
    val reverbWet: Float = 0.34f,     // 0 .. 0.85
    val bassWarmth: Float = 0.25f,    // 0 .. 0.80
    val playbackSpeed: Float = 1.0f,  // 0.65 (Slowed) .. 1.45 (Nightcore)
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f) // 60Hz, 250Hz, 1kHz, 4kHz, 12kHz (-10..+10 dB)
)

/**
 * Zero-dependency Real-Time DSP Engine for:
 * - Binaural 3D & 8D Spatial Audio (Constant-Power Pan + ITD Delay + Head-Shadow Filter + Stereo Reverb)
 * - Real Audio File Decoding (MediaExtractor/MediaCodec -> mono/stereo PCM) + 8D/3D WAV Export
 * - Chromatic Instrument Pitch Detection (Autocorrelation)
 * - Metronome Click & Multi-Waveform Tone Generator
 */
object AudioSpatialToolboxEngine {

    const val SAMPLE_RATE = 44100
    private const val MAX_DECODED_SECONDS = 45
    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "H")

    fun spatialOutDir(workspaceRoot: File): File =
        File(workspaceRoot, "AudioSpatial").apply { if (!exists()) mkdirs() }

    fun createStereoAudioTrack(bufferMultiplier: Int = 2): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * bufferMultiplier)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    /**
     * Decodes a real audio URI (MP3/M4A/WAV/OGG/FLAC) into mono float samples normalized -1..1
     * at [SAMPLE_RATE], bounded to [MAX_DECODED_SECONDS] to keep RAM usage strictly lightweight.
     */
    fun decodeAudioUriToMonoPcm(context: Context, uri: Uri): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            var srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val maxSrcSamples = srcRate * MAX_DECODED_SECONDS
            val rawOut = ByteArrayOutputStream(min(maxSrcSamples * 2, 1024 * 1024))
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var decodedFrames = 0

            while (!outputDone && decodedFrames < maxSrcSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(8000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 8000)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            rawOut.write(chunk)
                            decodedFrames += (info.size / (2 * srcChannels))
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                }
            }

            val bytes = rawOut.toByteArray()
            if (bytes.size < 4) return null
            val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val totalShorts = shorts.remaining()
            val frames = totalShorts / srcChannels
            if (frames < 128) return null

            val monoSrc = FloatArray(frames)
            for (i in 0 until frames) {
                var sum = 0f
                for (ch in 0 until srcChannels) {
                    sum += shorts.get(i * srcChannels + ch) / 32768f
                }
                monoSrc[i] = sum / srcChannels
            }

            if (srcRate == SAMPLE_RATE) {
                monoSrc
            } else {
                // Linear resample to 44.1 kHz
                val ratio = srcRate.toDouble() / SAMPLE_RATE.toDouble()
                val outLen = (frames / ratio).toInt().coerceAtLeast(128)
                FloatArray(outLen) { i ->
                    val pos = i * ratio
                    val idx = pos.toInt().coerceIn(0, frames - 2)
                    val frac = (pos - idx).toFloat()
                    monoSrc[idx] * (1f - frac) + monoSrc[idx + 1] * frac
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Stateful real-time Binaural 3D/8D Spatializer:
     * Combines constant-power stereo panning, Interaural Time Difference (ITD delay line),
     * head-shadow low-pass filtering, bass warmth, and stereo feedback room reverb.
     */
    class SpatialDspState {
        private val itdDelayBuf = FloatArray(64)
        private var itdWriteIdx = 0

        private val revL = FloatArray(1687)
        private val revR = FloatArray(1951)
        private var revIdxL = 0
        private var revIdxR = 0

        private var lpL = 0f
        private var lpR = 0f
        private var bassState = 0f
        private var synthPhase = 0.0
        private var sampleCursor = 0.0
        private var orbitPhaseDeg = 0f

        // 5-Band Peaking Biquad Filter Bank (60Hz, 250Hz, 1kHz, 4kHz, 12kHz)
        private val eqFreqs = floatArrayOf(60f, 250f, 1000f, 4000f, 12000f)
        private val lastEqDb = FloatArray(5) { Float.NaN }
        private val b0 = FloatArray(5) { 1f }
        private val b1 = FloatArray(5)
        private val b2 = FloatArray(5)
        private val a1 = FloatArray(5)
        private val a2 = FloatArray(5)
        private val z1 = FloatArray(5)
        private val z2 = FloatArray(5)
        private var eqActive = false

        private fun updateEqCoefficients(bandsDb: List<Float>) {
            var changed = false
            var anyNonZero = false
            for (k in 0 until 5) {
                val db = bandsDb.getOrElse(k) { 0f }.coerceIn(-10f, 10f)
                if (abs(db) > 0.15f) anyNonZero = true
                if (lastEqDb[k] != db) {
                    lastEqDb[k] = db
                    changed = true
                }
            }
            eqActive = anyNonZero
            if (!changed) return
            val q = 1.15
            for (k in 0 until 5) {
                val db = lastEqDb[k].toDouble()
                if (abs(db) <= 0.15) {
                    b0[k] = 1f; b1[k] = 0f; b2[k] = 0f; a1[k] = 0f; a2[k] = 0f
                    continue
                }
                val aAmp = 10.0.pow(db / 40.0)
                val w0 = 2.0 * PI * eqFreqs[k] / SAMPLE_RATE.toDouble()
                val sinW = sin(w0)
                val cosW = cos(w0)
                val alpha = sinW / (2.0 * q)
                val rb0 = 1.0 + alpha * aAmp
                val rb1 = -2.0 * cosW
                val rb2 = 1.0 - alpha * aAmp
                val ra0 = 1.0 + alpha / aAmp
                val ra1 = -2.0 * cosW
                val ra2 = 1.0 - alpha / aAmp
                b0[k] = (rb0 / ra0).toFloat()
                b1[k] = (rb1 / ra0).toFloat()
                b2[k] = (rb2 / ra0).toFloat()
                a1[k] = (ra1 / ra0).toFloat()
                a2[k] = (ra2 / ra0).toFloat()
            }
        }

        fun reset() {
            itdDelayBuf.fill(0f)
            revL.fill(0f)
            revR.fill(0f)
            lpL = 0f
            lpR = 0f
            bassState = 0f
            sampleCursor = 0.0
            z1.fill(0f)
            z2.fill(0f)
        }

        fun currentAzimuthDeg(config: SpatialConfig): Float =
            if (config.mode8D) orbitPhaseDeg else config.azimuthDeg

        /**
         * Processes [frameCount] stereo samples into [outStereoPcm] (size = frameCount * 2).
         * If [sourceMono] is null, generates a lush harmonic ambient test soundscape.
         */
        fun processBlock(
            sourceMono: FloatArray?,
            sourceCursorRef: IntArray,
            config: SpatialConfig,
            outStereoPcm: ShortArray,
            frameCount: Int
        ): Float {
            updateEqCoefficients(config.eqBandsDb)
            val distGain = (1f / (0.65f + config.distanceMeters * 0.45f)).coerceIn(0.25f, 1.15f)
            val degPerSample = if (config.mode8D) (config.orbitSpeedHz * 360f / SAMPLE_RATE) else 0f
            val wet = config.reverbWet.coerceIn(0f, 0.85f)
            val bass = config.bassWarmth.coerceIn(0f, 0.85f)
            val speed = config.playbackSpeed.coerceIn(0.65f, 1.45f).toDouble()

            for (i in 0 until frameCount) {
                val dry = if (sourceMono != null && sourceMono.isNotEmpty()) {
                    val len = sourceMono.size
                    val pos = sampleCursor % len.toDouble()
                    val idx0 = pos.toInt().coerceIn(0, len - 1)
                    val idx1 = (idx0 + 1) % len
                    val frac = (pos - idx0).toFloat()
                    sampleCursor += speed
                    if (sampleCursor >= len.toDouble()) sampleCursor -= len.toDouble()
                    sourceCursorRef[0] = idx0
                    sourceMono[idx0] * (1f - frac) + sourceMono[idx1] * frac
                } else {
                    // Built-in rich harmonic synth chord (A2 + E3 + A3 + C#4 + shimmer) scaled by playbackSpeed
                    val t = synthPhase
                    synthPhase += speed / SAMPLE_RATE
                    val env = 0.72 + 0.28 * sin(2.0 * PI * 0.35 * t)
                    val s = (
                        sin(2.0 * PI * 110.0 * t) * 0.34 +
                        sin(2.0 * PI * 164.81 * t) * 0.24 +
                        sin(2.0 * PI * 220.0 * t) * 0.20 +
                        sin(2.0 * PI * 277.18 * t) * 0.14 +
                        sin(2.0 * PI * 329.63 * t) * 0.08
                    ) * env
                    s.toFloat()
                }

                // 5-Band Parametric Peaking EQ (Direct Form II Transposed)
                var eqOut = dry
                if (eqActive) {
                    for (k in 0 until 5) {
                        val y = b0[k] * eqOut + z1[k]
                        z1[k] = b1[k] * eqOut - a1[k] * y + z2[k]
                        z2[k] = b2[k] * eqOut - a2[k] * y
                        eqOut = y
                    }
                    eqOut = eqOut.coerceIn(-1.25f, 1.25f)
                }

                // Optional subtle bass warmth (one-pole low shelf boost)
                bassState += 0.025f * (eqOut - bassState)
                val shaped = (eqOut + bassState * bass * 0.65f).coerceIn(-1.2f, 1.2f)

                // Write into ITD ring buffer
                itdDelayBuf[itdWriteIdx] = shaped

                if (config.mode8D) {
                    orbitPhaseDeg = (orbitPhaseDeg + degPerSample) % 360f
                }
                val azDeg = if (config.mode8D) orbitPhaseDeg else config.azimuthDeg
                val azRad = azDeg * (PI / 180.0)
                val sinAz = sin(azRad).toFloat() // -1 = Left, +1 = Right
                val cosAz = cos(azRad).toFloat() // +1 = Front, -1 = Behind

                // Constant-power stereo pan + slight front/back cue
                val panNorm = ((sinAz + 1f) * 0.5f).coerceIn(0f, 1f)
                val gainL = cos(panNorm * PI * 0.5).toFloat()
                val gainR = sin(panNorm * PI * 0.5).toFloat()

                // Real Interaural Time Difference (up to 30 samples ≈ 0.68 ms)
                val delaySamples = (abs(sinAz) * 28f).roundToInt().coerceIn(0, 30)
                val delayedIdx = (itdWriteIdx - delaySamples + itdDelayBuf.size) % itdDelayBuf.size
                val delayedSample = itdDelayBuf[delayedIdx]

                val rawL = if (sinAz > 0f) delayedSample else shaped
                val rawR = if (sinAz < 0f) delayedSample else shaped

                // Head-shadow low-pass filter on far ear + behind-head darkening
                val behindFactor = if (cosAz < 0f) 0.55f + 0.45f * (1f + cosAz) else 1f
                val alphaL = (if (sinAz > 0f) (1f - sinAz * 0.55f) else 1f) * behindFactor
                val alphaR = (if (sinAz < 0f) (1f + sinAz * 0.55f) else 1f) * behindFactor
                lpL += alphaL.coerceIn(0.18f, 1f) * (rawL - lpL)
                lpR += alphaR.coerceIn(0.18f, 1f) * (rawR - lpR)

                val directL = lpL * gainL * distGain
                val directR = lpR * gainR * distGain

                // Cross-coupled stereo room reverb for realistic 8D hall space
                val fbL = revL[revIdxL]
                val fbR = revR[revIdxR]
                revL[revIdxL] = (directL * 0.55f + fbR * 0.48f).coerceIn(-1f, 1f)
                revR[revIdxR] = (directR * 0.55f + fbL * 0.48f).coerceIn(-1f, 1f)
                revIdxL = (revIdxL + 1) % revL.size
                revIdxR = (revIdxR + 1) % revR.size

                val outL = (directL * (1f - wet * 0.35f) + fbL * wet).coerceIn(-0.98f, 0.98f)
                val outR = (directR * (1f - wet * 0.35f) + fbR * wet).coerceIn(-0.98f, 0.98f)

                outStereoPcm[i * 2] = (outL * 32767f).toInt().toShort()
                outStereoPcm[i * 2 + 1] = (outR * 32767f).toInt().toShort()

                itdWriteIdx = (itdWriteIdx + 1) % itdDelayBuf.size
            }
            return currentAzimuthDeg(config)
        }
    }

    /**
     * Chunked Streaming Full-Song 8D/3D WAV Exporter (NO 45-second cap, minimal RAM!).
     * Decodes any MP3/M4A/WAV/OGG/FLAC track chunk-by-chunk through MediaExtractor/MediaCodec,
     * resamples each chunk to 44.1 kHz, runs it continuously through [SpatialDspState], streams PCM
     * directly to disk, and patches the 44-byte RIFF header at EOF via [RandomAccessFile].
     */
    fun exportFullAudioUriStreamingWav(
        context: Context,
        workspaceRoot: File,
        uri: Uri,
        baseName: String,
        config: SpatialConfig
    ): File? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val safeName = baseName.trim().replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]+"), "_").ifBlank { "Spatial" }
        val tag = if (config.mode8D) "8D_Voll" else "3D_Voll"
        val outFile = File(spatialOutDir(workspaceRoot), "${safeName}_${tag}.wav")
        var totalDataBytes = 0L

        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            var srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val dsp = SpatialDspState()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var pcmOut = ShortArray(4096)
            var byteOut = ByteArray(8192)

            FileOutputStream(outFile).use { fos ->
                fos.write(buildWavHeader(0, SAMPLE_RATE, channels = 2, bitsPerSample = 16))

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(8000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val read = extractor.readSampleData(inBuf, 0)
                                if (read < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 8000)
                    when {
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val chunk = ByteArray(info.size)
                                outBuf.get(chunk)

                                val shortBuf = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val frames = shortBuf.remaining() / srcChannels
                                if (frames > 0) {
                                    val mono = FloatArray(frames)
                                    for (i in 0 until frames) {
                                        var sum = 0f
                                        for (ch in 0 until srcChannels) {
                                            sum += shortBuf.get(i * srcChannels + ch) / 32768f
                                        }
                                        mono[i] = sum / srcChannels
                                    }
                                    val effRatio = (srcRate.toDouble() / SAMPLE_RATE.toDouble()) * config.playbackSpeed.coerceIn(0.65f, 1.45f).toDouble()
                                    val resampled = if (abs(effRatio - 1.0) < 0.002 || frames < 2) {
                                        mono
                                    } else {
                                        val outLen = (frames / effRatio).toInt().coerceAtLeast(1)
                                        FloatArray(outLen) { i ->
                                            val pos = i * effRatio
                                            val idx = pos.toInt().coerceIn(0, frames - 2)
                                            val frac = (pos - idx).toFloat()
                                            mono[idx] * (1f - frac) + mono[idx + 1] * frac
                                        }
                                    }
                                    val nFrames = resampled.size
                                    if (pcmOut.size < nFrames * 2) pcmOut = ShortArray(nFrames * 2)
                                    if (byteOut.size < nFrames * 4) byteOut = ByteArray(nFrames * 4)
                                    val cursor = intArrayOf(0)
                                    val unitSpeedConfig = config.copy(playbackSpeed = 1.0f)
                                    dsp.processBlock(resampled, cursor, unitSpeedConfig, pcmOut, nFrames)
                                    val bb = ByteBuffer.wrap(byteOut, 0, nFrames * 4).order(ByteOrder.LITTLE_ENDIAN)
                                    for (k in 0 until nFrames * 2) {
                                        bb.putShort(pcmOut[k])
                                    }
                                    fos.write(byteOut, 0, nFrames * 4)
                                    totalDataBytes += nFrames * 4L
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val newFmt = codec.outputFormat
                            if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            }
                        }
                    }
                }
            }

            if (totalDataBytes <= 0L) {
                outFile.delete()
                return null
            }

            // Patch the 44-byte RIFF header with final streamed size!
            val clampedBytes = totalDataBytes.coerceAtMost(Int.MAX_VALUE.toLong() - 44L).toInt()
            RandomAccessFile(outFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(buildWavHeader(clampedBytes, SAMPLE_RATE, channels = 2, bitsPerSample = 16))
            }
            outFile
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Downsamples an interleaved stereo PCM block into normalized [-1..1] bars for the live oscilloscope.
     */
    fun downsampleScope(stereoPcm: ShortArray, bars: Int = 44): List<Float> {
        if (stereoPcm.isEmpty() || bars <= 0) return emptyList()
        val frames = stereoPcm.size / 2
        if (frames <= 0) return List(bars) { 0f }
        val step = max(1, frames / bars)
        return List(bars) { idx ->
            val frameIdx = (idx * step).coerceAtMost(frames - 1)
            val l = stereoPcm[frameIdx * 2] / 32768f
            val r = stereoPcm[frameIdx * 2 + 1] / 32768f
            ((l + r) * 0.5f).coerceIn(-1f, 1f)
        }
    }

    /**
     * Real-time 16-band logarithmic Goertzel Spectrum Analyzer (60 Hz .. 10 kHz),
     * returning normalized magnitudes in [0..1].
     */
    fun computeSpectrumBands(stereoPcm: ShortArray, bands: Int = 16): List<Float> {
        val frames = min(stereoPcm.size / 2, 512)
        if (frames < 64 || bands <= 0) return List(bands.coerceAtLeast(1)) { 0f }
        val mono = FloatArray(frames) { idx ->
            val w = (0.5 - 0.5 * cos(2.0 * PI * idx / (frames - 1))).toFloat()
            ((stereoPcm[idx * 2] + stereoPcm[idx * 2 + 1]) / 65536f) * w
        }
        val minFreq = 60.0
        val maxFreq = 10000.0
        val logRatio = ln(maxFreq / minFreq)
        return List(bands) { b ->
            val freq = minFreq * kotlin.math.exp(logRatio * b / (bands - 1).coerceAtLeast(1))
            val k = (frames * freq / SAMPLE_RATE.toDouble())
            val omega = 2.0 * PI * k / frames.toDouble()
            val coeff = 2.0 * cos(omega)
            var q0 = 0.0
            var q1 = 0.0
            var q2 = 0.0
            for (i in 0 until frames) {
                q0 = coeff * q1 - q2 + mono[i]
                q2 = q1
                q1 = q0
            }
            val power = (q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(0.0)
            val mag = sqrt(power) / (frames * 0.16)
            (ln(1.0 + mag * 4.5) / ln(5.5)).toFloat().coerceIn(0f, 1f)
        }
    }

    /**
     * Lightweight Onset-Energy Autocorrelation BPM Estimator (65..185 BPM) for decoded tracks.
     */
    fun estimateBpm(monoPcm: FloatArray?): Int? {
        if (monoPcm == null || monoPcm.size < SAMPLE_RATE * 3) return null
        val maxSamples = min(monoPcm.size, SAMPLE_RATE * 20)
        val hop = 512
        val numFrames = maxSamples / hop
        if (numFrames < 64) return null

        val energies = FloatArray(numFrames) { f ->
            var sum = 0f
            val base = f * hop
            for (i in 0 until hop) {
                val s = monoPcm[base + i]
                sum += s * s
            }
            sqrt(sum / hop)
        }
        val onset = FloatArray(numFrames) { f ->
            if (f == 0) 0f else (energies[f] - energies[f - 1]).coerceAtLeast(0f)
        }
        val framesPerSec = SAMPLE_RATE.toDouble() / hop.toDouble()
        val minLag = (framesPerSec * 60.0 / 185.0).roundToInt().coerceAtLeast(6)
        val maxLag = (framesPerSec * 60.0 / 65.0).roundToInt().coerceAtMost(numFrames / 2)
        if (maxLag <= minLag) return null

        var bestLag = -1
        var bestScore = 0.0
        for (lag in minLag..maxLag) {
            var corr = 0.0
            val limit = numFrames - lag
            for (i in 0 until limit) {
                corr += onset[i] * onset[i + lag]
            }
            if (corr > bestScore) {
                bestScore = corr
                bestLag = lag
            }
        }
        if (bestLag <= 0 || bestScore < 0.0005) return null
        val bpm = (framesPerSec * 60.0 / bestLag.toDouble()).roundToInt()
        return bpm.coerceIn(65, 185)
    }

    /**
     * Renders either the decoded audio track or a 12-second spatial ambient demo
     * through [SpatialDspState] and writes a real stereo 16-bit PCM WAV file into SwipeDeck/AudioSpatial/.
     */
    fun exportSpatialWav(
        workspaceRoot: File,
        baseName: String,
        sourceMono: FloatArray?,
        config: SpatialConfig
    ): File {
        val speed = config.playbackSpeed.coerceIn(0.65f, 1.45f)
        val totalFrames = sourceMono?.size?.let { (it / speed).roundToInt().coerceAtLeast(SAMPLE_RATE * 2) } ?: (SAMPLE_RATE * 12)
        val safeName = baseName.trim().replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]+"), "_").ifBlank { "Spatial" }
        val tag = if (config.mode8D) "8D" else "3D"
        val outFile = File(spatialOutDir(workspaceRoot), "${safeName}_${tag}.wav")

        val dataBytes = totalFrames * 4
        val dsp = SpatialDspState()
        val cursor = intArrayOf(0)
        val blockFrames = 2048
        val pcmBlock = ShortArray(blockFrames * 2)
        val byteBlock = ByteArray(blockFrames * 4)

        FileOutputStream(outFile).use { fos ->
            fos.write(buildWavHeader(dataBytes, SAMPLE_RATE, channels = 2, bitsPerSample = 16))
            var remaining = totalFrames
            while (remaining > 0) {
                val n = min(blockFrames, remaining)
                dsp.processBlock(sourceMono, cursor, config, pcmBlock, n)
                val bb = ByteBuffer.wrap(byteBlock, 0, n * 4).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until n * 2) {
                    bb.putShort(pcmBlock[i])
                }
                fos.write(byteBlock, 0, n * 4)
                remaining -= n
            }
        }
        return outFile
    }

    private fun buildWavHeader(dataSize: Int, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val buf = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate)
        buf.putShort(blockAlign.toShort())
        buf.putShort(bitsPerSample.toShort())
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        return buf.array()
    }

    fun generateMetronomeClickPcm(accent: Boolean): ShortArray {
        val frames = (SAMPLE_RATE * 0.045f).toInt()
        val freq = if (accent) 1320.0 else 880.0
        val out = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val env = (1.0 - i.toDouble() / frames).pow(2.4)
            val s = (sin(2.0 * PI * freq * i / SAMPLE_RATE) * env * 0.85 * 32767.0).toInt().toShort()
            out[i * 2] = s
            out[i * 2 + 1] = s
        }
        return out
    }

    /**
     * Synthesizes a warm plucked harmonic reference string tone for the Instrument Tuner.
     */
    fun generateReferenceTonePcm(freqHz: Float, durationSec: Float = 1.2f): ShortArray {
        val frames = (SAMPLE_RATE * durationSec.coerceIn(0.3f, 2.5f)).toInt()
        val out = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val t = i.toDouble() / SAMPLE_RATE.toDouble()
            val attack = min(1.0, t / 0.012)
            val decay = kotlin.math.exp(-2.6 * t)
            val sig = (
                sin(2.0 * PI * freqHz * t) * 0.65 +
                sin(2.0 * PI * freqHz * 2.0 * t) * 0.24 * kotlin.math.exp(-1.5 * t) +
                sin(2.0 * PI * freqHz * 3.0 * t) * 0.11 * kotlin.math.exp(-3.0 * t)
            ) * attack * decay
            val sample = (sig * 0.82 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
            out[i * 2] = sample
            out[i * 2 + 1] = sample
        }
        return out
    }

    /**
     * Mixes 1..4 recorded looper mono buffers (with per-track volume) cleanly into a single
     * normalized master mono PCM loop.
     */
    fun mixLooperTracks(tracks: List<Pair<FloatArray, Float>>): FloatArray? {
        val active = tracks.filter { it.first.isNotEmpty() && it.second > 0.01f }
        if (active.isEmpty()) return null
        val masterLen = active.maxOf { it.first.size }.coerceAtLeast(1024)
        val mix = FloatArray(masterLen)
        var peak = 0.001f
        for (i in 0 until masterLen) {
            var sum = 0f
            for ((buf, vol) in active) {
                sum += buf[i % buf.size] * vol
            }
            mix[i] = sum
            val a = abs(sum)
            if (a > peak) peak = a
        }
        if (peak > 0.94f) {
            val gain = 0.94f / peak
            for (i in 0 until masterLen) mix[i] *= gain
        }
        return mix
    }

    fun detectPitch(samples: ShortArray, count: Int, sampleRate: Int = SAMPLE_RATE): TunerReading? {
        if (count < 1024) return null
        var sumSq = 0.0
        for (i in 0 until count) {
            val v = samples[i] / 32768.0
            sumSq += v * v
        }
        val rms = sqrt(sumSq / count).toFloat()
        if (rms < 0.012f) {
            return TunerReading(0f, "—", 0, 0f, rms)
        }

        val minLag = (sampleRate / 1100).coerceAtLeast(20)
        val maxLag = (sampleRate / 55).coerceAtMost(count / 2)
        var bestLag = -1
        var bestCorr = 0.0

        val window = min(count - maxLag, 1400)
        for (lag in minLag..maxLag) {
            var corr = 0.0
            var energy1 = 0.0
            var energy2 = 0.0
            var i = 0
            while (i < window) {
                val a = samples[i].toDouble()
                val b = samples[i + lag].toDouble()
                corr += a * b
                energy1 += a * a
                energy2 += b * b
                i += 2
            }
            val denom = sqrt(energy1 * energy2)
            val norm = if (denom > 1.0) corr / denom else 0.0
            if (norm > bestCorr) {
                bestCorr = norm
                bestLag = lag
            }
        }

        if (bestLag <= 0 || bestCorr < 0.58) {
            return TunerReading(0f, "—", 0, 0f, rms)
        }

        val freq = sampleRate.toFloat() / bestLag.toFloat()
        val midiFloat = 69.0 + 12.0 * (ln(freq / 440.0) / ln(2.0))
        val nearestMidi = midiFloat.roundToInt()
        val cents = ((midiFloat - nearestMidi) * 100.0).toFloat().coerceIn(-50f, 50f)
        val noteIdx = ((nearestMidi % 12) + 12) % 12
        val octave = (nearestMidi / 12) - 1
        return TunerReading(
            frequencyHz = freq,
            noteName = NOTE_NAMES[noteIdx],
            octave = octave,
            centsOffset = cents,
            signalLevel = rms.coerceIn(0f, 1f)
        )
    }

    /**
     * Generates one block of tone generator audio (Sine, Square, Triangle, Sawtooth, White/Pink/Brown Noise)
     * with optional Binaural Beat stereo offset (Left = freq, Right = freq + binauralOffsetHz).
     */
    fun fillToneGeneratorBlock(
        waveform: ToneWaveform,
        frequencyHz: Float,
        balance: Float,
        volume: Float,
        phaseRef: DoubleArray,
        outStereo: ShortArray,
        frames: Int,
        binauralOffsetHz: Float = 0f,
        noiseState: FloatArray = FloatArray(8)
    ) {
        val incL = frequencyHz.toDouble() / SAMPLE_RATE.toDouble()
        val incR = (frequencyHz + binauralOffsetHz.coerceAtLeast(0f)).toDouble() / SAMPLE_RATE.toDouble()
        val gainL = ((1f - max(0f, balance)) * volume).coerceIn(0f, 1f)
        val gainR = ((1f + min(0f, balance)) * volume).coerceIn(0f, 1f)
        var phaseL = phaseRef[0]
        var phaseR = if (phaseRef.size >= 2) phaseRef[1] else phaseRef[0]
        var seed = (System.nanoTime() and 0x7FFFFFFFL).toInt().coerceAtLeast(1)

        fun evalWave(ph: Double, white: Float): Float = when (waveform) {
            ToneWaveform.SINE -> sin(2.0 * PI * ph).toFloat()
            ToneWaveform.SQUARE -> if (ph < 0.5) 0.7f else -0.7f
            ToneWaveform.TRIANGLE -> (4.0 * abs(ph - 0.5) - 1.0).toFloat()
            ToneWaveform.SAWTOOTH -> (2.0 * ph - 1.0).toFloat() * 0.8f
            ToneWaveform.WHITE_NOISE -> white * 0.55f
            ToneWaveform.PINK_NOISE -> {
                // Paul Kellet's 7-pole pink noise filter (-3 dB/oct)
                noiseState[0] = 0.99886f * noiseState[0] + white * 0.0555179f
                noiseState[1] = 0.99332f * noiseState[1] + white * 0.0750759f
                noiseState[2] = 0.96900f * noiseState[2] + white * 0.1538520f
                noiseState[3] = 0.86650f * noiseState[3] + white * 0.3104856f
                noiseState[4] = 0.55000f * noiseState[4] + white * 0.5329522f
                noiseState[5] = -0.7616f * noiseState[5] - white * 0.0168980f
                val pink = noiseState[0] + noiseState[1] + noiseState[2] + noiseState[3] + noiseState[4] + noiseState[5] + noiseState[6] + white * 0.5362f
                noiseState[6] = white * 0.115926f
                (pink * 0.11f).coerceIn(-0.95f, 0.95f)
            }
            ToneWaveform.BROWN_NOISE -> {
                // Leaky brownian integrator (-6 dB/oct deep warm rumble)
                noiseState[7] = (noiseState[7] + white * 0.045f) * 0.992f
                (noiseState[7] * 1.85f).coerceIn(-0.95f, 0.95f)
            }
        }

        val isNoise = waveform == ToneWaveform.WHITE_NOISE ||
            waveform == ToneWaveform.PINK_NOISE ||
            waveform == ToneWaveform.BROWN_NOISE

        for (i in 0 until frames) {
            seed = seed * 1103515245 + 12345
            val white = ((seed shr 16) and 0x7FFF) / 16384f - 1f
            val sampleL = evalWave(phaseL, white)
            val sampleR = if (isNoise) sampleL else evalWave(phaseR, white)

            phaseL += incL
            if (phaseL >= 1.0) phaseL -= 1.0
            phaseR += incR
            if (phaseR >= 1.0) phaseR -= 1.0

            outStereo[i * 2] = (sampleL * gainL * 32767f).toInt().coerceIn(-32767, 32767).toShort()
            outStereo[i * 2 + 1] = (sampleR * gainR * 32767f).toInt().coerceIn(-32767, 32767).toShort()
        }
        phaseRef[0] = phaseL
        if (phaseRef.size >= 2) phaseRef[1] = phaseR
    }
}

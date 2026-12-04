package com.example.data

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates genuine playable 16-bit PCM WAV files locally and supports real
 * non-destructive PCM WAV trimming for the built-in Music Editor.
 */
object WavSynthGenerator {

    private const val SAMPLE_RATE = 22050

    fun writeAmbientChordWav(
        targetFile: File,
        frequencies: DoubleArray,
        durationSeconds: Double,
        pulseHz: Double = 2.0
    ): Long {
        if (targetFile.exists() && targetFile.length() > 44L) {
            return (durationSeconds * 1000).toLong()
        }
        val numSamples = (SAMPLE_RATE * durationSeconds).toInt()
        val pcmData = ByteArray(numSamples * 2)
        val buffer = ByteBuffer.wrap(pcmData).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val fadeIn = (t / 0.35).coerceIn(0.0, 1.0)
            val fadeOut = ((durationSeconds - t) / 0.5).coerceIn(0.0, 1.0)
            val lfo = 0.72 + 0.28 * sin(2.0 * PI * pulseHz * t)
            var sample = 0.0
            for (idx in frequencies.indices) {
                val freq = frequencies[idx]
                sample += sin(2.0 * PI * freq * t) * (1.0 / (idx * 0.25 + 1.0))
                sample += 0.18 * sin(2.0 * PI * freq * 2.0 * t)
            }
            val normalized = (sample / (frequencies.size * 1.15)) * fadeIn * fadeOut * lfo * 0.65
            val pcmVal = (normalized.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            buffer.putShort(pcmVal)
        }

        writeWavFile(targetFile, pcmData, SAMPLE_RATE, 1, 16)
        return (durationSeconds * 1000).toLong()
    }

    fun writeArpeggioWav(
        targetFile: File,
        notesHz: DoubleArray,
        noteDurationSec: Double,
        repeats: Int
    ): Long {
        val totalDuration = notesHz.size * noteDurationSec * repeats
        if (targetFile.exists() && targetFile.length() > 44L) {
            return (totalDuration * 1000).toLong()
        }
        val numSamples = (SAMPLE_RATE * totalDuration).toInt()
        val pcmData = ByteArray(numSamples * 2)
        val buffer = ByteBuffer.wrap(pcmData).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val stepIndex = ((t / noteDurationSec).toInt()) % notesHz.size
            val localT = t % noteDurationSec
            val freq = notesHz[stepIndex]
            val env = exp(-localT * 5.2) * (localT / 0.015).coerceIn(0.0, 1.0)
            val tailFade = ((totalDuration - t) / 0.3).coerceIn(0.0, 1.0)
            val wave = sin(2.0 * PI * freq * t) + 0.3 * sin(2.0 * PI * freq * 2.0 * t)
            val normalized = (wave / 1.4) * env * tailFade * 0.72
            val pcmVal = (normalized.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            buffer.putShort(pcmVal)
        }

        writeWavFile(targetFile, pcmData, SAMPLE_RATE, 1, 16)
        return (totalDuration * 1000).toLong()
    }

    /**
     * Slices a standard PCM WAV file cleanly between [startMs] and [endMs] into [dest],
     * with real 16-bit PCM DSP:
     * - Speed resampling ([speed] 0.5x..2.0x)
     * - Reverse playback ([reverse])
     * - 1-pole Bass Shelf EQ ([bassBoost] -1.0..+1.0)
     * - Auto-Normalize to -0.5 dB peak ([normalize])
     * - Smooth linear [fadeInMs] / [fadeOutMs] (0..3000ms) and [gain] (0.2..2.0)
     * Returns the resulting duration in milliseconds.
     */
    fun trimWavFile(
        src: File,
        dest: File,
        startMs: Long,
        endMs: Long,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L,
        gain: Float = 1.0f,
        normalize: Boolean = false,
        reverse: Boolean = false,
        speed: Float = 1.0f,
        bassBoost: Float = 0.0f
    ): Long {
        val bytes = src.readBytes()
        if (bytes.size <= 44 || String(bytes, 0, 4) != "RIFF") {
            src.copyTo(dest, overwrite = true)
            return (endMs - startMs).coerceAtLeast(500L)
        }
        val hdr = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
        val channels = hdr.getShort(22).toInt().coerceAtLeast(1)
        val sampleRate = hdr.getInt(24).coerceAtLeast(8000)
        val bitsPerSample = hdr.getShort(34).toInt().coerceAtLeast(8)
        val blockAlign = (channels * (bitsPerSample / 8)).coerceAtLeast(2)
        val byteRate = sampleRate * blockAlign

        val dataOffset = 44
        val dataLen = (bytes.size - dataOffset).coerceAtLeast(0)
        val startByte = ((startMs * byteRate) / 1000L).toInt().let { it - (it % blockAlign) }.coerceIn(0, dataLen)
        val endByte = ((endMs * byteRate) / 1000L).toInt().let { it - (it % blockAlign) }.coerceIn(startByte, dataLen)

        val rawSlice = if (endByte > startByte) {
            bytes.copyOfRange(dataOffset + startByte, dataOffset + endByte)
        } else {
            bytes.copyOfRange(dataOffset, bytes.size)
        }

        if (bitsPerSample != 16) {
            writeWavFile(dest, rawSlice, sampleRate, channels, bitsPerSample)
            return ((rawSlice.size.toLong() * 1000L) / byteRate.coerceAtLeast(1)).coerceAtLeast(250L)
        }

        val srcFrames = (rawSlice.size / blockAlign).coerceAtLeast(1)
        val srcBb = ByteBuffer.wrap(rawSlice).order(ByteOrder.LITTLE_ENDIAN)
        val srcFloats = FloatArray(srcFrames * channels)
        for (f in 0 until srcFrames) {
            for (ch in 0 until channels) {
                val idx = f * blockAlign + ch * 2
                srcFloats[f * channels + ch] = if (idx + 1 < rawSlice.size) {
                    srcBb.getShort(idx).toFloat() / Short.MAX_VALUE.toFloat()
                } else 0f
            }
        }

        // 1. Reverse frame order if requested
        if (reverse) {
            var left = 0
            var right = srcFrames - 1
            while (left < right) {
                for (ch in 0 until channels) {
                    val a = left * channels + ch
                    val b = right * channels + ch
                    val tmp = srcFloats[a]
                    srcFloats[a] = srcFloats[b]
                    srcFloats[b] = tmp
                }
                left++
                right--
            }
        }

        // 2. Resample for playback speed (0.5x .. 2.0x)
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        val outFrames: Int
        val procFloats: FloatArray
        if (kotlin.math.abs(safeSpeed - 1.0f) > 0.02f) {
            outFrames = (srcFrames / safeSpeed).toInt().coerceAtLeast(16)
            procFloats = FloatArray(outFrames * channels)
            for (f in 0 until outFrames) {
                val srcPos = f * safeSpeed
                val i0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
                val i1 = (i0 + 1).coerceIn(0, srcFrames - 1)
                val frac = srcPos - i0
                for (ch in 0 until channels) {
                    val v0 = srcFloats[i0 * channels + ch]
                    val v1 = srcFloats[i1 * channels + ch]
                    procFloats[f * channels + ch] = v0 + (v1 - v0) * frac
                }
            }
        } else {
            outFrames = srcFrames
            procFloats = srcFloats
        }

        // 3. Optional 1-pole Bass Shelf EQ (-1.0..+1.0)
        val safeBass = bassBoost.coerceIn(-1.0f, 1.0f)
        if (kotlin.math.abs(safeBass) > 0.04f) {
            val alpha = (2.0 * PI * 220.0 / (sampleRate.toDouble() + 2.0 * PI * 220.0)).toFloat()
            val lp = FloatArray(channels)
            val bassGain = safeBass * 0.85f
            for (f in 0 until outFrames) {
                for (ch in 0 until channels) {
                    val idx = f * channels + ch
                    val x = procFloats[idx]
                    lp[ch] = lp[ch] + alpha * (x - lp[ch])
                    procFloats[idx] = x + lp[ch] * bassGain
                }
            }
        }

        // 4. Auto-Normalize peak to 0.95f if requested
        var autoScale = 1.0f
        if (normalize) {
            var peak = 0.001f
            for (v in procFloats) {
                val av = kotlin.math.abs(v)
                if (av > peak) peak = av
            }
            autoScale = (0.95f / peak).coerceIn(0.2f, 4.0f)
        }

        // 5. Apply Gain + Smooth Fade-In + Fade-Out and encode back to 16-bit PCM
        val fadeInFrames = ((fadeInMs * sampleRate) / 1000L).toInt().coerceIn(0, outFrames / 2)
        val fadeOutFrames = ((fadeOutMs * sampleRate) / 1000L).toInt().coerceIn(0, outFrames / 2)
        val outBytes = ByteArray(outFrames * blockAlign)
        val outBb = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
        val baseGain = gain.coerceIn(0.1f, 2.0f) * autoScale

        for (frame in 0 until outFrames) {
            var env = baseGain
            if (fadeInFrames > 0 && frame < fadeInFrames) {
                env *= (frame.toFloat() / fadeInFrames.toFloat())
            }
            if (fadeOutFrames > 0 && frame >= outFrames - fadeOutFrames) {
                val rem = (outFrames - frame).coerceAtLeast(0)
                env *= (rem.toFloat() / fadeOutFrames.toFloat())
            }
            for (ch in 0 until channels) {
                val v = (procFloats[frame * channels + ch] * env).coerceIn(-1f, 1f)
                outBb.putShort((v * Short.MAX_VALUE).toInt().toShort())
            }
        }

        writeWavFile(dest, outBytes, sampleRate, channels, 16)
        return ((outFrames.toLong() * 1000L) / sampleRate.coerceAtLeast(1)).coerceAtLeast(250L)
    }

    /**
     * Extracts normalized [0.1..1.0] peak amplitudes across [barCount] buckets from a 16-bit PCM WAV file
     * for crisp real waveform rendering in the Precision Audio Editor.
     */
    fun extractWaveformAmplitudes(file: File, barCount: Int): List<Float> {
        if (barCount <= 0 || !file.exists() || file.length() <= 44L) return emptyList()
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size <= 44 || String(bytes, 0, 4) != "RIFF") return@runCatching emptyList()
            val sampleCount = (bytes.size - 44) / 2
            if (sampleCount <= 0) return@runCatching emptyList()
            val bb = ByteBuffer.wrap(bytes, 44, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            val step = (sampleCount / barCount).coerceAtLeast(1)
            val peaks = FloatArray(barCount)
            var maxPeak = 1f
            for (b in 0 until barCount) {
                val start = b * step
                val end = ((b + 1) * step).coerceAtMost(sampleCount)
                val stride = ((end - start) / 48).coerceAtLeast(1)
                var peak = 0
                var i = start
                while (i < end) {
                    val v = kotlin.math.abs(bb.getShort(i * 2).toInt())
                    if (v > peak) peak = v
                    i += stride
                }
                peaks[b] = peak.toFloat()
                if (peaks[b] > maxPeak) maxPeak = peaks[b]
            }
            peaks.map { (it / maxPeak).coerceIn(0.10f, 1.0f) }
        }.getOrDefault(emptyList())
    }

    data class WavMixSegment(
        val file: File,
        val timelineStartMs: Long,
        val sourceOffsetMs: Long,
        val durationMs: Long,
        val gain: Float,
        val fadeInMs: Long = 0L,
        val fadeOutMs: Long = 0L,
        val speed: Float = 1.0f
    )

    /**
     * Mixes multiple PCM WAV clips at their exact timeline positions, source offsets,
     * speed factors, smooth fades, and volume gains into a single playable 16-bit PCM WAV file (22050 Hz mono).
     */
    fun mixWavTracks(
        segments: List<WavMixSegment>,
        destFile: File
    ): Long {
        val totalEndMs = segments.maxOfOrNull { it.timelineStartMs + it.durationMs }?.coerceAtLeast(1000L) ?: 1000L
        val outSampleRate = SAMPLE_RATE
        val outSamples = ((totalEndMs * outSampleRate) / 1000L).toInt().coerceIn(outSampleRate / 2, outSampleRate * 300)
        val mixBuf = FloatArray(outSamples)

        for (seg in segments) {
            if (!seg.file.exists() || seg.file.length() <= 44L) continue
            val bytes = runCatching { seg.file.readBytes() }.getOrNull() ?: continue
            if (bytes.size <= 44 || String(bytes, 0, 4) != "RIFF") continue

            val hdr = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
            val channels = hdr.getShort(22).toInt().coerceAtLeast(1)
            val srcRate = hdr.getInt(24).coerceAtLeast(8000)
            val bits = hdr.getShort(34).toInt()
            if (bits != 16) continue

            val blockAlign = channels * 2
            val srcTotalFrames = (bytes.size - 44) / blockAlign
            if (srcTotalFrames <= 0) continue

            val srcBb = ByteBuffer.wrap(bytes, 44, srcTotalFrames * blockAlign).order(ByteOrder.LITTLE_ENDIAN)
            val destStartIdx = ((seg.timelineStartMs * outSampleRate) / 1000L).toInt().coerceAtLeast(0)
            val segOutSamples = ((seg.durationMs * outSampleRate) / 1000L).toInt().coerceAtLeast(0)
            val srcStartFrame = ((seg.sourceOffsetMs * srcRate) / 1000L).toInt().coerceIn(0, srcTotalFrames - 1)
            val rateRatio = (srcRate.toDouble() / outSampleRate.toDouble()) * seg.speed.coerceIn(0.5f, 2.0f)
            val gain = seg.gain.coerceIn(0f, 1.8f)
            val fadeInSamples = ((seg.fadeInMs * outSampleRate) / 1000L).toInt().coerceIn(0, segOutSamples / 2)
            val fadeOutSamples = ((seg.fadeOutMs * outSampleRate) / 1000L).toInt().coerceIn(0, segOutSamples / 2)

            for (i in 0 until segOutSamples) {
                val outIdx = destStartIdx + i
                if (outIdx >= outSamples) break
                val srcFrame = (srcStartFrame + (i * rateRatio).toInt())
                if (srcFrame !in 0 until srcTotalFrames) break
                var sampleSum = 0f
                for (ch in 0 until channels) {
                    sampleSum += srcBb.getShort(srcFrame * blockAlign + ch * 2).toFloat() / Short.MAX_VALUE.toFloat()
                }
                val mono = sampleSum / channels.toFloat()
                var env = gain
                if (fadeInSamples > 0 && i < fadeInSamples) {
                    env *= (i.toFloat() / fadeInSamples.toFloat())
                }
                if (fadeOutSamples > 0 && i >= segOutSamples - fadeOutSamples) {
                    env *= ((segOutSamples - i).coerceAtLeast(0).toFloat() / fadeOutSamples.toFloat())
                }
                mixBuf[outIdx] += mono * env
            }
        }

        // Normalize gently if peaks exceed 0.98f to avoid harsh digital clipping
        var peak = 0f
        for (v in mixBuf) {
            val av = kotlin.math.abs(v)
            if (av > peak) peak = av
        }
        val normScale = if (peak > 0.98f) 0.96f / peak else 1.0f

        val pcmData = ByteArray(outSamples * 2)
        val outBb = ByteBuffer.wrap(pcmData).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until outSamples) {
            val clamped = (mixBuf[i] * normScale).coerceIn(-1f, 1f)
            outBb.putShort((clamped * Short.MAX_VALUE).toInt().toShort())
        }

        writeWavFile(destFile, pcmData, outSampleRate, 1, 16)
        return (outSamples.toLong() * 1000L) / outSampleRate
    }

    private fun writeWavFile(
        file: File,
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        file.parentFile?.mkdirs()
        val dataSize = pcmData.size
        val blockAlign = channels * (bitsPerSample / 8)
        val byteRate = sampleRate * blockAlign
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(dataSize)
        }
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(pcmData)
        }
    }
}

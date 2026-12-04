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
     * optionally applying smooth linear [fadeInMs], [fadeOutMs], and [gain] (0.2..2.0).
     * Returns the trimmed duration in milliseconds.
     */
    fun trimWavFile(
        src: File,
        dest: File,
        startMs: Long,
        endMs: Long,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L,
        gain: Float = 1.0f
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

        val slice = if (endByte > startByte) {
            bytes.copyOfRange(dataOffset + startByte, dataOffset + endByte)
        } else {
            bytes.copyOfRange(dataOffset, bytes.size)
        }

        // Apply 16-bit PCM Gain + Fade-In + Fade-Out when requested
        if (bitsPerSample == 16 && (fadeInMs > 0L || fadeOutMs > 0L || kotlin.math.abs(gain - 1.0f) > 0.01f)) {
            val totalFrames = slice.size / blockAlign
            val fadeInFrames = ((fadeInMs * sampleRate) / 1000L).toInt().coerceIn(0, totalFrames / 2)
            val fadeOutFrames = ((fadeOutMs * sampleRate) / 1000L).toInt().coerceIn(0, totalFrames / 2)
            val bb = ByteBuffer.wrap(slice).order(ByteOrder.LITTLE_ENDIAN)
            for (frame in 0 until totalFrames) {
                var env = gain.coerceIn(0.1f, 2.0f)
                if (fadeInFrames > 0 && frame < fadeInFrames) {
                    env *= (frame.toFloat() / fadeInFrames.toFloat())
                }
                if (fadeOutFrames > 0 && frame >= totalFrames - fadeOutFrames) {
                    val rem = (totalFrames - frame).coerceAtLeast(0)
                    env *= (rem.toFloat() / fadeOutFrames.toFloat())
                }
                for (ch in 0 until channels) {
                    val byteIdx = frame * blockAlign + ch * 2
                    if (byteIdx + 1 < slice.size) {
                        val raw = bb.getShort(byteIdx).toInt()
                        val scaled = (raw * env).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        bb.putShort(byteIdx, scaled.toShort())
                    }
                }
            }
        }

        writeWavFile(dest, slice, sampleRate, channels, bitsPerSample)
        return ((slice.size.toLong() * 1000L) / byteRate.coerceAtLeast(1)).coerceAtLeast(250L)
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
        val gain: Float
    )

    /**
     * Mixes multiple PCM WAV clips at their exact timeline positions, source offsets,
     * and volume gains into a single playable 16-bit PCM WAV file (22050 Hz mono).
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
            val rateRatio = srcRate.toDouble() / outSampleRate.toDouble()
            val gain = seg.gain.coerceIn(0f, 1.8f)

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
                mixBuf[outIdx] += mono * gain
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

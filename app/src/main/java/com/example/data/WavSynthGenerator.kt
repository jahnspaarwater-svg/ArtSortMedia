package com.example.data

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates genuine playable 16-bit PCM WAV files locally so the user can test
 * real Audio playback, waveform animation, and scrubbing right out of the box.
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

        writeWavFile(targetFile, pcmData)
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

        writeWavFile(targetFile, pcmData)
        return (totalDuration * 1000).toLong()
    }

    private fun writeWavFile(file: File, pcmData: ByteArray) {
        file.parentFile?.mkdirs()
        val dataSize = pcmData.size
        val byteRate = SAMPLE_RATE * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(SAMPLE_RATE)
            putInt(byteRate)
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray())
            putInt(dataSize)
        }
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(pcmData)
        }
    }
}

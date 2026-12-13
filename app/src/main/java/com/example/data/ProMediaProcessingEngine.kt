package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import com.example.media.MediaTimelineDiskCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ═════════════════════════════════════════════════════════════════════════════
// 1. AUTO-SILENCE JUMP-CUT & BEAT / TRANSIENT SNAP ENGINE
// ═════════════════════════════════════════════════════════════════════════════

data class SilenceSpan(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class AudioBeatAnalysis(
    val peaks: FloatArray,
    val silenceSpans: List<SilenceSpan>,
    val beatTimestampsMs: List<Long>,
    val estimatedBpm: Int,
    val durationMs: Long
)

object AudioJumpCutAndBeatEngine {

    /**
     * Analyzes any audio/video clip using the disk-cached waveform envelope to find:
     * - Silent passages below [silenceThresholdDb] lasting at least [minSilenceMs]
     * - Musical beat/transient timestamps + estimated BPM for magnetic beat-snapping.
     */
    suspend fun analyzeMedia(
        context: Context,
        uriString: String,
        durationMs: Long,
        silenceThresholdDb: Float = -26f,
        minSilenceMs: Long = 350L
    ): AudioBeatAnalysis = withContext(Dispatchers.IO) {
        val safeDur = durationMs.coerceAtLeast(1_000L)
        val bucketCount = (safeDur / 120L).toInt().coerceIn(48, 220)
        val peaks = MediaTimelineDiskCache.getOrComputeWaveformPeaks(context, uriString, bucketCount)
        val msPerBucket = safeDur.toDouble() / peaks.size.coerceAtLeast(1)

        // 1. Silence Detection (linear amplitude threshold from dB)
        val ampThresh = 10.0.pow(silenceThresholdDb / 20.0).toFloat().coerceIn(0.02f, 0.45f)
        val silenceSpans = mutableListOf<SilenceSpan>()
        var runStart = -1
        for (i in peaks.indices) {
            val isSilent = peaks[i] <= ampThresh
            if (isSilent && runStart < 0) {
                runStart = i
            } else if (!isSilent && runStart >= 0) {
                val startMs = (runStart * msPerBucket).roundToLong()
                val endMs = (i * msPerBucket).roundToLong()
                if (endMs - startMs >= minSilenceMs) {
                    silenceSpans += SilenceSpan(startMs, endMs)
                }
                runStart = -1
            }
        }
        if (runStart >= 0) {
            val startMs = (runStart * msPerBucket).roundToLong()
            if (safeDur - startMs >= minSilenceMs) silenceSpans += SilenceSpan(startMs, safeDur)
        }

        // 2. Beat / Transient Onset Detection (positive energy flux peaks)
        val flux = FloatArray(peaks.size)
        for (i in 1 until peaks.size) {
            flux[i] = (peaks[i] - peaks[i - 1]).coerceAtLeast(0f)
        }
        val avgFlux = flux.average().toFloat().coerceAtLeast(0.01f)
        val onsetThresh = avgFlux * 1.65f
        val beats = mutableListOf<Long>()
        var lastBeatMs = -500L
        for (i in 1 until flux.lastIndex) {
            if (flux[i] > onsetThresh && flux[i] >= flux[i - 1] && flux[i] >= flux[i + 1]) {
                val tMs = (i * msPerBucket).roundToLong()
                if (tMs - lastBeatMs >= 260L) {
                    beats += tMs
                    lastBeatMs = tMs
                }
            }
        }
        // Estimate BPM from median inter-beat interval
        val bpm = if (beats.size >= 3) {
            val intervals = (1 until beats.size).map { beats[it] - beats[it - 1] }.filter { it in 280L..1400L }.sorted()
            if (intervals.isNotEmpty()) {
                val medMs = intervals[intervals.size / 2].toFloat()
                (60_000f / medMs).roundToInt().coerceIn(60, 190)
            } else 120
        } else 120

        AudioBeatAnalysis(
            peaks = peaks,
            silenceSpans = silenceSpans,
            beatTimestampsMs = beats,
            estimatedBpm = bpm,
            durationMs = safeDur
        )
    }

    /**
     * 1-Tap Auto-Silence Jump-Cut: removes silent spans inside [clipId] and closes the gaps seamlessly.
     */
    fun applyJumpCutToClip(
        project: StudioProject,
        clipId: String,
        silenceSpans: List<SilenceSpan>
    ): Pair<StudioProject, Int> {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project to 0
        if (silenceSpans.isEmpty()) return project to 0

        val keepSegments = mutableListOf<Pair<Long, Long>>()
        var cursor = 0L
        silenceSpans.sortedBy { it.startMs }.forEach { s ->
            val segStart = cursor.coerceIn(0L, clip.durationMs)
            val segEnd = s.startMs.coerceIn(segStart, clip.durationMs)
            if (segEnd - segStart >= 280L) {
                keepSegments += segStart to segEnd
            }
            cursor = max(cursor, s.endMs)
        }
        if (clip.durationMs - cursor >= 280L) {
            keepSegments += cursor to clip.durationMs
        }
        if (keepSegments.isEmpty()) return project to 0

        var timelineCursor = clip.startMs
        val replacement = keepSegments.mapIndexed { idx, (relStart, relEnd) ->
            val dur = (relEnd - relStart).coerceAtLeast(250L)
            val part = clip.copy(
                id = if (idx == 0) clip.id else "jc_${UUID.randomUUID().toString().take(8)}",
                name = if (keepSegments.size > 1) "${clip.name} #${idx + 1}" else clip.name,
                startMs = timelineCursor,
                durationMs = dur,
                sourceOffsetMs = clip.sourceOffsetMs + (relStart * clip.speed).roundToLong()
            )
            timelineCursor += dur
            part
        }

        val updatedClips = project.clips.flatMap { c ->
            if (c.id == clipId) replacement else listOf(c)
        }
        return project.copy(clips = updatedClips) to silenceSpans.size
    }

    fun snapToNearestBeat(rawMs: Long, beatsMs: List<Long>, toleranceMs: Long = 160L): Long {
        if (beatsMs.isEmpty()) return rawMs
        val nearest = beatsMs.minByOrNull { abs(it - rawMs) } ?: return rawMs
        return if (abs(nearest - rawMs) <= toleranceMs) nearest else rawMs
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 2. MULTITRACK KEYFRAME ANIMATION & SPEED RAMPS
// ═════════════════════════════════════════════════════════════════════════════

enum class SpeedRampPreset(val label: String, val desc: String) {
    CONSTANT("Konstant", "1.0× gleichmäßig"),
    SLOW_IN("Slow-In → Normal", "0.45× Start, beschleunigt auf 1.2×"),
    FAST_MID("Hero-Speed-Ramp", "0.5× → 2.0× Mitte → 0.5× Ende"),
    DRAMATIC_DROP("Dramatic SlowMo", "1.6× → plötzliche 0.35× Zeitlupe"),
    RAMP_UP("Beschleunigen", "0.6× → 2.2× Endspurt")
}

data class ClipKeyframe(
    val progressFrac: Float, // 0f..1f inside clip
    val scale: Float = 1.0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val opacity: Float = 1.0f,
    val volume: Float = 1.0f
)

data class EvaluatedClipTransform(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val opacity: Float,
    val volume: Float,
    val instantSpeed: Float
)

object ClipKeyframeEvaluator {

    private fun easeInOut(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return (0.5 - 0.5 * cos(c * Math.PI)).toFloat()
    }

    fun evaluateSpeed(preset: SpeedRampPreset, progress: Float, baseSpeed: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val factor = when (preset) {
            SpeedRampPreset.CONSTANT -> 1.0f
            SpeedRampPreset.SLOW_IN -> 0.45f + 0.75f * easeInOut(p)
            SpeedRampPreset.FAST_MID -> {
                val bell = kotlin.math.sin(p * Math.PI).toFloat()
                0.5f + 1.5f * bell * bell
            }
            SpeedRampPreset.DRAMATIC_DROP -> if (p < 0.45f) 1.55f else 0.38f
            SpeedRampPreset.RAMP_UP -> 0.6f + 1.6f * easeInOut(p)
        }
        return (baseSpeed * factor).coerceIn(0.25f, 3.0f)
    }

    fun evaluateClip(
        clip: StudioClip,
        keyframes: List<ClipKeyframe>,
        speedPreset: SpeedRampPreset,
        playheadMs: Long
    ): EvaluatedClipTransform {
        val progress = ((playheadMs - clip.startMs).toFloat() / clip.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        val speed = evaluateSpeed(speedPreset, progress, clip.speed)
        if (keyframes.isEmpty()) {
            return EvaluatedClipTransform(
                scale = clip.pipScale,
                offsetX = clip.pipOffsetX,
                offsetY = clip.pipOffsetY,
                opacity = clip.opacity,
                volume = clip.volume,
                instantSpeed = speed
            )
        }
        val sorted = keyframes.sortedBy { it.progressFrac }
        val prev = sorted.lastOrNull { it.progressFrac <= progress } ?: sorted.first()
        val next = sorted.firstOrNull { it.progressFrac >= progress } ?: sorted.last()
        val span = (next.progressFrac - prev.progressFrac).coerceAtLeast(0.0001f)
        val t = if (prev === next) 0f else easeInOut((progress - prev.progressFrac) / span)

        return EvaluatedClipTransform(
            scale = prev.scale + (next.scale - prev.scale) * t,
            offsetX = prev.offsetX + (next.offsetX - prev.offsetX) * t,
            offsetY = prev.offsetY + (next.offsetY - prev.offsetY) * t,
            opacity = (prev.opacity + (next.opacity - prev.opacity) * t).coerceIn(0f, 1f),
            volume = (prev.volume + (next.volume - prev.volume) * t).coerceIn(0f, 1.5f),
            instantSpeed = speed
        )
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 3. NON-DESTRUCTIVE IMAGE LUT / GRADING PRESETS & BATCH WATERMARK ENGINE
// ═════════════════════════════════════════════════════════════════════════════

enum class WatermarkPosition(val label: String) {
    BOTTOM_RIGHT("Unten rechts"),
    BOTTOM_LEFT("Unten links"),
    TOP_RIGHT("Oben rechts"),
    CENTER_DIAGONAL("Mitte diagonal")
}

data class ImageLookPreset(
    val id: String,
    val name: String,
    val filter: EditFilter = EditFilter.NONE,
    val brightness: Float = 1.0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val warmth: Float = 0.0f,
    val watermarkText: String = "",
    val watermarkAlpha: Float = 0.42f,
    val watermarkPosition: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT
)

object ImageLookPresetEngine {

    fun builtInPresets(): List<ImageLookPreset> = listOf(
        ImageLookPreset(
            id = "lut_cine",
            name = "Cinematisch",
            filter = EditFilter.COOL,
            brightness = 0.98f,
            contrast = 1.18f,
            saturation = 0.92f,
            warmth = 0.06f
        ),
        ImageLookPreset(
            id = "lut_warm_film",
            name = "Warm Film 35mm",
            filter = EditFilter.WARM,
            brightness = 1.03f,
            contrast = 1.08f,
            saturation = 1.12f,
            warmth = 0.14f
        ),
        ImageLookPreset(
            id = "lut_bw_pro",
            name = "Hochkontrast S/W",
            filter = EditFilter.NOIR,
            brightness = 1.0f,
            contrast = 1.24f,
            saturation = 0f,
            warmth = 0f
        ),
        ImageLookPreset(
            id = "lut_clarity",
            name = "Klarheit+ Produkt",
            filter = EditFilter.VIVID,
            brightness = 1.05f,
            contrast = 1.12f,
            saturation = 1.10f,
            warmth = 0.02f
        ),
        ImageLookPreset(
            id = "lut_watermark_only",
            name = "Nur Wasserzeichen",
            filter = EditFilter.NONE,
            watermarkText = "© SwipeDeck",
            watermarkAlpha = 0.45f
        )
    )

    fun encodePresets(presets: List<ImageLookPreset>): String {
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("filter", p.filter.name)
                    put("b", p.brightness.toDouble())
                    put("c", p.contrast.toDouble())
                    put("s", p.saturation.toDouble())
                    put("w", p.warmth.toDouble())
                    put("wm", p.watermarkText)
                    put("wma", p.watermarkAlpha.toDouble())
                    put("wmp", p.watermarkPosition.name)
                }
            )
        }
        return arr.toString()
    }

    fun decodePresets(json: String): List<ImageLookPreset> {
        if (json.isBlank()) return builtInPresets()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val filter = runCatching { EditFilter.valueOf(o.optString("filter")) }.getOrDefault(EditFilter.NONE)
                    val pos = runCatching { WatermarkPosition.valueOf(o.optString("wmp")) }.getOrDefault(WatermarkPosition.BOTTOM_RIGHT)
                    add(
                        ImageLookPreset(
                            id = o.optString("id", "lut_$i"),
                            name = o.optString("name", "Look"),
                            filter = filter,
                            brightness = o.optDouble("b", 1.0).toFloat(),
                            contrast = o.optDouble("c", 1.0).toFloat(),
                            saturation = o.optDouble("s", 1.0).toFloat(),
                            warmth = o.optDouble("w", 0.0).toFloat(),
                            watermarkText = o.optString("wm", ""),
                            watermarkAlpha = o.optDouble("wma", 0.42).toFloat(),
                            watermarkPosition = pos
                        )
                    )
                }
            }.ifEmpty { builtInPresets() }
        }.getOrElse { builtInPresets() }
    }

    /**
     * Applies color grading LUT matrix + optional text watermark non-destructively to an image file
     * and writes an optimized output copy into [destDir].
     */
    suspend fun applyLookToBatch(
        files: List<File>,
        preset: ImageLookPreset,
        destDir: File,
        quality: Int = 90,
        maxEdgePx: Int = 2048,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<File> = withContext(Dispatchers.IO) {
        if (!destDir.exists()) destDir.mkdirs()
        val outputs = mutableListOf<File>()
        val cmArray = ImageColorMath.buildColorMatrixArray(
            filter = preset.filter,
            brightness = preset.brightness,
            contrast = preset.contrast,
            saturation = preset.saturation,
            warmth = preset.warmth
        )

        files.forEachIndexed { idx, file ->
            onProgress(idx, files.size)
            val result = runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                val maxSide = max(opts.outWidth, opts.outHeight).coerceAtLeast(1)
                var sample = 1
                if (maxEdgePx > 0) {
                    while (maxSide / (sample * 2) >= maxEdgePx) sample *= 2
                }
                val src = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: return@runCatching null

                val outBmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(outBmp)
                val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix(cmArray))
                }
                canvas.drawBitmap(src, 0f, 0f, imgPaint)
                src.recycle()

                // Optional crisp watermark with shadow
                val wm = preset.watermarkText.trim()
                if (wm.isNotEmpty()) {
                    val alphaInt = (preset.watermarkAlpha.coerceIn(0.1f, 1f) * 255f).roundToInt()
                    val textSizePx = (min(outBmp.width, outBmp.height) * 0.042f).coerceIn(18f, 96f)
                    val margin = textSizePx * 0.9f
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(alphaInt, 255, 255, 255)
                        textSize = textSizePx
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        setShadowLayer(textSizePx * 0.18f, 2f, 2f, android.graphics.Color.argb((alphaInt * 0.8f).toInt(), 0, 0, 0))
                    }
                    val textW = paint.measureText(wm)
                    when (preset.watermarkPosition) {
                        WatermarkPosition.BOTTOM_RIGHT ->
                            canvas.drawText(wm, outBmp.width - textW - margin, outBmp.height - margin, paint)
                        WatermarkPosition.BOTTOM_LEFT ->
                            canvas.drawText(wm, margin, outBmp.height - margin, paint)
                        WatermarkPosition.TOP_RIGHT ->
                            canvas.drawText(wm, outBmp.width - textW - margin, margin + textSizePx, paint)
                        WatermarkPosition.CENTER_DIAGONAL -> {
                            canvas.save()
                            canvas.rotate(-26f, outBmp.width * 0.5f, outBmp.height * 0.5f)
                            canvas.drawText(wm, outBmp.width * 0.5f - textW * 0.5f, outBmp.height * 0.5f, paint)
                            canvas.restore()
                        }
                    }
                }

                val safeTag = preset.name.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifBlank { "Look" }
                val outFile = File(destDir, "${file.nameWithoutExtension}_${safeTag}.webp")
                val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                FileOutputStream(outFile).use { fos -> outBmp.compress(fmt, quality.coerceIn(60, 100), fos) }
                outBmp.recycle()
                outFile
            }.getOrNull()
            if (result != null) outputs += result
        }
        onProgress(files.size, files.size)
        outputs
    }
}

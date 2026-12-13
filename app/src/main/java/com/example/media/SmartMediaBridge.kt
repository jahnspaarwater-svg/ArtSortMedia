package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.core.content.FileProvider
import com.example.data.CadPoint3D
import com.example.data.CadShapeEngine
import com.example.data.Model3DMesh
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * ============================================================================
 * SMART MEDIA, COLOR & SHARE BRIDGE (Gemeinsamer Nenner für alle Studios)
 * ============================================================================
 * Centralizes:
 * - Shared H.264 MP4 Frame-Renderer (used for 3D CAD 360° Turntable MP4 & Audio Spectrum MP4)
 * - Shared PCM-16 WAV Writer
 * - Shared Native Android Share-Sheet with smart MIME auto-detection
 * - Shared Live Color Palette Bus (QR/Farb-Studio -> CAD, Infinity Canvas, Web-Canvas)
 */
object SmartMediaBridge {

    // -------------------------------------------------------------------------
    // SHARED LIVE COLOR PALETTE BUS (QR/Farb-Studio <-> CAD <-> Infinity Canvas)
    // -------------------------------------------------------------------------

    private val defaultPalette = listOf(
        0xFF2DD4BFL, // Teal
        0xFF38BDF8L, // Cyan
        0xFFC084FCL, // Violet
        0xFF34D399L, // Emerald
        0xFFFBBF24L, // Amber
        0xFFF472B6L, // Rose
        0xFFF97316L, // Orange
        0xFFEF4444L  // Red
    )

    private val _sharedPalette = MutableStateFlow(defaultPalette)
    val sharedPalette: StateFlow<List<Long>> = _sharedPalette.asStateFlow()

    fun publishPalette(colorsHex: List<Long>) {
        val clean = colorsHex.distinct().take(12)
        if (clean.isNotEmpty()) {
            _sharedPalette.value = clean
        }
    }

    fun pushColorToFront(colorHex: Long) {
        val updated = (listOf(colorHex) + _sharedPalette.value).distinct().take(12)
        _sharedPalette.value = updated
    }

    // -------------------------------------------------------------------------
    // SMART NATIVE ANDROID SHARE SHEET (FileProvider + Auto-MIME)
    // -------------------------------------------------------------------------

    fun guessMimeType(file: File): String {
        val lower = file.name.lowercase()
        return when {
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".gif") -> "image/gif"
            lower.endsWith(".svg") -> "image/svg+xml"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".zip") -> "application/zip"
            lower.endsWith(".html") || lower.endsWith(".htm") -> "text/html"
            lower.endsWith(".md") || lower.endsWith(".txt") -> "text/plain"
            lower.endsWith(".stl") -> "model/stl"
            lower.endsWith(".obj") -> "model/obj"
            lower.endsWith(".step") || lower.endsWith(".stp") -> "application/step"
            lower.endsWith(".json") -> "application/json"
            else -> "*/*"
        }
    }

    fun shareFile(context: Context, file: File, chooserTitle: String = "Teilen"): Boolean {
        if (!file.isFile) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = guessMimeType(file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "$chooserTitle · ${file.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    // -------------------------------------------------------------------------
    // SHARED PCM-16 WAV WRITER
    // -------------------------------------------------------------------------

    fun writePcm16Wav(
        outFile: File,
        samples: ShortArray,
        sampleRate: Int = 44100,
        channels: Int = 1
    ): File {
        outFile.parentFile?.mkdirs()
        val dataBytes = samples.size * 2
        val totalChunkSize = 36 + dataBytes
        val byteRate = sampleRate * channels * 2
        val blockAlign = channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalChunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(16) // bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }.array()

        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
            bos.write(header)
            val pcmBuf = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
            var idx = 0
            while (idx < samples.size) {
                pcmBuf.clear()
                while (idx < samples.size && pcmBuf.remaining() >= 2) {
                    pcmBuf.putShort(samples[idx++])
                }
                bos.write(pcmBuf.array(), 0, pcmBuf.position())
            }
            bos.flush()
        }
        return outFile
    }

    // -------------------------------------------------------------------------
    // SHARED H.264 MP4 CANVAS VIDEO RENDERER
    // -------------------------------------------------------------------------

    fun renderCanvasVideoMp4(
        outFile: File,
        width: Int = 544,
        height: Int = 544,
        fps: Int = 25,
        totalFrames: Int = 125,
        bitrate: Int = 2_400_000,
        drawFrame: (canvas: Canvas, frameIndex: Int, progress: Float) -> Unit
    ): File? {
        outFile.parentFile?.mkdirs()
        val frameDurationUs = 1_000_000L / fps.coerceAtLeast(10)
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufInfo = MediaCodec.BufferInfo()

            fun drain(endOfStream: Boolean) {
                if (endOfStream) encoder?.signalEndOfInputStream()
                val enc = encoder ?: return
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer?.addTrack(enc.outputFormat) ?: -1
                                if (trackIndex >= 0) {
                                    muxer?.start()
                                    muxerStarted = true
                                }
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = enc.getOutputBuffer(outIdx)
                            if (outBuf != null && bufInfo.size > 0 && muxerStarted &&
                                (bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                outBuf.position(bufInfo.offset)
                                outBuf.limit(bufInfo.offset + bufInfo.size)
                                muxer?.writeSampleData(trackIndex, outBuf, bufInfo)
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            for (f in 0 until totalFrames) {
                val canvas = inputSurface.lockCanvas(null)
                try {
                    val progress = f.toFloat() / (totalFrames - 1).coerceAtLeast(1).toFloat()
                    drawFrame(canvas, f, progress)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drain(false)
                // Keep pacing smooth
                if (f % 15 == 0) Thread.yield()
            }
            drain(true)
            inputSurface.release()
            return if (outFile.exists() && outFile.length() > 1024L) outFile else null
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            return null
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            val _unused = frameDurationUs
        }
    }

    /**
     * Renders a crisp 360° Turntable H.264 MP4 studio showcase video of any 3D Mesh (STL/OBJ/STEP/CAD).
     */
    fun export3DMeshTurntableMp4(mesh: Model3DMesh, outFile: File): File? {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
            color = Color.argb(65, 255, 255, 255)
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = Color.argb(110, 56, 189, 248)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            isFakeBoldText = true
        }
        val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(45, 212, 191)
            textSize = 18f
            isFakeBoldText = true
        }
        val path = Path()

        data class ProjTri(
            val x1: Float, val y1: Float,
            val x2: Float, val y2: Float,
            val x3: Float, val y3: Float,
            val depth: Float,
            val color: Int
        )

        val dimLine = "${mesh.formatTag} · ${CadShapeEngine.formatMm(mesh.widthMm)} × ${CadShapeEngine.formatMm(mesh.heightMm)} × ${CadShapeEngine.formatMm(mesh.depthMm)} mm"

        return renderCanvasVideoMp4(
            outFile = outFile,
            width = 544,
            height = 544,
            fps = 25,
            totalFrames = 100
        ) { canvas, _, progress ->
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            canvas.drawColor(Color.rgb(9, 14, 26))

            val cx = w * 0.5f
            val cy = h * 0.52f
            val scale = w * 0.35f
            val yaw = (progress * 360f) * (PI / 180.0)
            val pitch = (26f + sin(progress * 2.0 * PI) * 8.0) * (PI / 180.0)
            val cosY = cos(yaw).toFloat(); val sinY = sin(yaw).toFloat()
            val cosP = cos(pitch).toFloat(); val sinP = sin(pitch).toFloat()

            canvas.drawOval(cx - scale * 0.94f, cy + scale * 0.42f, cx + scale * 0.94f, cy + scale * 0.86f, ringPaint)

            fun rot(p: CadPoint3D): CadPoint3D {
                val rx = p.x * cosY - p.y * sinY
                val ry = p.x * sinY + p.y * cosY
                val rz = p.z
                val y2 = ry * cosP - rz * sinP
                val z2 = ry * sinP + rz * cosP
                return CadPoint3D(rx, y2, z2)
            }

            val projected = ArrayList<ProjTri>(mesh.triangles.size)
            mesh.triangles.forEach { t ->
                val a = rot(t.a); val b = rot(t.b); val c = rot(t.c)
                val ux = b.x - a.x; val uy = b.y - a.y; val uz = b.z - a.z
                val vx = c.x - a.x; val vy = c.y - a.y; val vz = c.z - a.z
                val nx = uy * vz - uz * vy
                val ny = uz * vx - ux * vz
                val nz = ux * vy - uy * vx
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                val dot = abs((nx * 0.35f + ny * -0.45f + nz * 0.82f) / len).coerceIn(0.24f, 1.0f)
                val shade = 0.34f + dot * 0.66f
                val r = (((t.colorArgb shr 16) and 0xFF) * shade).roundToInt().coerceIn(0, 255)
                val g = (((t.colorArgb shr 8) and 0xFF) * shade).roundToInt().coerceIn(0, 255)
                val bl = ((t.colorArgb and 0xFF) * shade).roundToInt().coerceIn(0, 255)
                fun proj(p: CadPoint3D): Pair<Float, Float> {
                    val persp = 4.4f / (4.4f - p.y * 0.42f).coerceAtLeast(1.2f)
                    return (cx + p.x * scale * persp) to (cy - p.z * scale * persp)
                }
                val (x1, y1) = proj(a); val (x2, y2) = proj(b); val (x3, y3) = proj(c)
                projected.add(ProjTri(x1, y1, x2, y2, x3, y3, (a.y + b.y + c.y) / 3f, Color.rgb(r, g, bl)))
            }
            projected.sortBy { it.depth }
            projected.forEach { tri ->
                path.reset()
                path.moveTo(tri.x1, tri.y1)
                path.lineTo(tri.x2, tri.y2)
                path.lineTo(tri.x3, tri.y3)
                path.close()
                fillPaint.color = tri.color
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
            }

            canvas.drawText(mesh.title.take(26), 24f, 44f, titlePaint)
            canvas.drawText(dimLine, 24f, h - 24f, dimPaint)
        }
    }

    /**
     * Renders an animated 3D/8D Audio Spectrum Visualizer H.264 MP4 video from PCM samples!
     */
    fun exportAudioSpectrumVideoMp4(
        title: String,
        pcmSamples: ShortArray,
        outFile: File
    ): File? {
        val barCount = 32
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(140, 139, 92, 246)
        }
        val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.rgb(45, 212, 191)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(167, 139, 250)
            textSize = 16f
            textAlign = Paint.Align.CENTER
        }
        val rect = RectF()
        val totalFrames = 120

        return renderCanvasVideoMp4(
            outFile = outFile,
            width = 544,
            height = 544,
            fps = 25,
            totalFrames = totalFrames
        ) { canvas, frameIdx, progress ->
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            canvas.drawColor(Color.rgb(8, 11, 22))

            val cx = w * 0.5f
            val cy = h * 0.44f
            val ringR = w * 0.24f
            canvas.drawCircle(cx, cy, ringR, ringPaint)

            // Orbiting 8D spatial emitter dot
            val angle = progress * 4.0 * PI
            val ox = cx + cos(angle).toFloat() * ringR
            val oy = cy + sin(angle).toFloat() * ringR
            canvas.drawCircle(ox, oy, 11f, orbitPaint)

            // Spectrum bars driven by real PCM amplitude windows (or smooth synthetic wave if empty)
            val marginX = 34f
            val barSpan = (w - marginX * 2f) / barCount
            val barW = barSpan * 0.68f
            val baseY = h * 0.84f
            val maxBarH = h * 0.24f

            val windowStart = if (pcmSamples.isNotEmpty()) {
                ((progress * (pcmSamples.size - 1024).coerceAtLeast(1)).toInt()).coerceIn(0, pcmSamples.lastIndex)
            } else 0

            for (b in 0 until barCount) {
                val energy = if (pcmSamples.size > 256) {
                    val step = (512 / barCount).coerceAtLeast(1)
                    var sum = 0f
                    for (k in 0 until step) {
                        val idx = (windowStart + b * step + k).coerceIn(0, pcmSamples.lastIndex)
                        sum += abs(pcmSamples[idx].toInt()) / 32768f
                    }
                    (sum / step * 2.2f).coerceIn(0.08f, 1.0f)
                } else {
                    (0.25f + 0.65f * abs(sin(frameIdx * 0.18 + b * 0.35)).toFloat()).coerceIn(0.1f, 1f)
                }
                val bh = energy * maxBarH
                val left = marginX + b * barSpan
                val hueRatio = b.toFloat() / barCount.toFloat()
                barPaint.color = Color.rgb(
                    (56 + hueRatio * 180).roundToInt().coerceIn(0, 255),
                    (212 - hueRatio * 100).roundToInt().coerceIn(0, 255),
                    (248 - hueRatio * 20).roundToInt().coerceIn(0, 255)
                )
                rect.set(left, baseY - bh, left + barW, baseY)
                canvas.drawRoundRect(rect, 5f, 5f, barPaint)
            }

            canvas.drawText(title.take(26), cx, 54f, titlePaint)
            canvas.drawText("3D / 8D SPATIAL SPEKTRUM", cx, h - 26f, subPaint)
        }
    }
}

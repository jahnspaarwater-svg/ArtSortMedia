package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class InfinitySymmetry(val label: String, val folds: Int) {
    OFF("Aus", 1),
    MIRROR_2("2×", 2),
    QUAD_4("4×", 4),
    MANDALA_8("8×", 8)
}

data class InfinityPoint(val x: Float, val y: Float)

data class InfinityStroke(
    val id: String = UUID.randomUUID().toString().take(8),
    val points: List<InfinityPoint>,
    val colorHex: Long,
    val widthUnits: Float = 16f,
    val alpha: Float = 1f,
    val glow: Boolean = false
)

/**
 * A Picture-in-Picture portal embedded inside a parent node's [-1000..+1000] space.
 * Zooming into this portal seamlessly rebases the camera into [childNodeId] (depth + 1),
 * allowing infinite nesting with zero IEEE-754 floating-point precision loss!
 */
data class InfinityPortal(
    val id: String = UUID.randomUUID().toString().take(8),
    val childNodeId: String,
    val label: String,
    val centerX: Float,
    val centerY: Float,
    val halfWidth: Float = 260f,
    val halfHeight: Float = 260f,
    val borderColorHex: Long = 0xFF38BDF8L
)

data class InfinityTextStamp(
    val id: String = UUID.randomUUID().toString().take(8),
    val text: String,
    val x: Float,
    val y: Float,
    val colorHex: Long,
    val fontSizeUnits: Float = 84f
)

data class InfinityCanvasNode(
    val id: String,
    val title: String,
    val backgroundColorHex: Long = 0xFF0A1020L,
    val imageUri: String? = null,
    val strokes: List<InfinityStroke> = emptyList(),
    val textStamps: List<InfinityTextStamp> = emptyList(),
    val portals: List<InfinityPortal> = emptyList()
)

data class InfinityCanvasProject(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "Unendlichkeit_01",
    val rootNodeId: String = "root",
    val nodes: Map<String, InfinityCanvasNode> = InfinityCanvasEngine.createStarterWorlds(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Hierarchical Multi-Scale Infinite Zoom Engine.
 * Supports unlimited picture-within-picture nesting, compact vector JSON persistence,
 * and crisp recursive PNG export at any zoom depth.
 */
object InfinityCanvasEngine {

    const val WORLD_HALF_EXTENT = 1000f

    fun infinityDir(workspaceRoot: File): File =
        File(workspaceRoot, "InfinityCanvas").apply { if (!exists()) mkdirs() }

    /**
     * Builds an inspiring 3-level nested starter scene (Kosmos -> Tal & Sonne -> Kristall-Kern)
     * so users immediately experience zooming into pictures inside pictures!
     */
    fun createStarterWorlds(): Map<String, InfinityCanvasNode> {
        val ringPts = (0..48).map { i ->
            val a = 2.0 * PI * i / 48.0
            InfinityPoint((cos(a) * 620.0).toFloat(), (sin(a) * 620.0).toFloat())
        }
        val starArc = (0..36).map { i ->
            val a = 2.0 * PI * i / 36.0
            val r = if (i % 2 == 0) 820.0 else 700.0
            InfinityPoint((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
        }
        val mountainPts = listOf(
            InfinityPoint(-900f, 520f),
            InfinityPoint(-480f, -120f),
            InfinityPoint(-120f, 260f),
            InfinityPoint(340f, -240f),
            InfinityPoint(900f, 520f)
        )
        val sunPts = (0..32).map { i ->
            val a = 2.0 * PI * i / 32.0
            InfinityPoint((cos(a) * 380.0).toFloat(), (sin(a) * 380.0).toFloat() - 260f)
        }
        val crystalPts = listOf(
            InfinityPoint(0f, -640f),
            InfinityPoint(440f, 0f),
            InfinityPoint(0f, 640f),
            InfinityPoint(-440f, 0f),
            InfinityPoint(0f, -640f)
        )

        val depth2 = InfinityCanvasNode(
            id = "world_2",
            title = "Ebene 3 · Kristall-Kern",
            backgroundColorHex = 0xFF140B29L,
            strokes = listOf(
                InfinityStroke(points = crystalPts, colorHex = 0xFFF472B6L, widthUnits = 26f)
            ),
            portals = emptyList()
        )
        val depth1 = InfinityCanvasNode(
            id = "world_1",
            title = "Ebene 2 · Sonnen-Gipfel",
            backgroundColorHex = 0xFF0D1D2CL,
            strokes = listOf(
                InfinityStroke(points = mountainPts, colorHex = 0xFF34D399L, widthUnits = 28f),
                InfinityStroke(points = sunPts, colorHex = 0xFFFBBF24L, widthUnits = 22f)
            ),
            portals = listOf(
                InfinityPortal(
                    childNodeId = depth2.id,
                    label = "Kristall-Kern",
                    centerX = 0f,
                    centerY = -260f,
                    halfWidth = 240f,
                    halfHeight = 240f,
                    borderColorHex = 0xFFF472B6L
                )
            )
        )
        val root = InfinityCanvasNode(
            id = "root",
            title = "Ebene 1 · Kosmos-Portal",
            backgroundColorHex = 0xFF070C18L,
            strokes = listOf(
                InfinityStroke(points = starArc, colorHex = 0xFF818CF8L, widthUnits = 16f, alpha = 0.65f),
                InfinityStroke(points = ringPts, colorHex = 0xFF38BDF8L, widthUnits = 24f)
            ),
            portals = listOf(
                InfinityPortal(
                    childNodeId = depth1.id,
                    label = "Sonnen-Gipfel",
                    centerX = 0f,
                    centerY = 0f,
                    halfWidth = 310f,
                    halfHeight = 310f,
                    borderColorHex = 0xFF34D399L
                )
            )
        )
        return mapOf(root.id to root, depth1.id to depth1, depth2.id to depth2)
    }

    fun createEmptyProject(name: String = "Unendlichkeit_Neu"): InfinityCanvasProject =
        InfinityCanvasProject(
            name = name,
            rootNodeId = "root",
            nodes = mapOf(
                "root" to InfinityCanvasNode(
                    id = "root",
                    title = "Ebene 1 · Startbild",
                    backgroundColorHex = 0xFF080D1AL
                )
            )
        )

    /**
     * Computes human-readable total magnification across the depth stack (e.g., "1x", "240x", "10^6x").
     */
    fun formatTotalMagnification(depth: Int, localScale: Float): String {
        val approxTotal = (4.0.pow(depth.toDouble()) * localScale.coerceAtLeast(0.1f))
        return when {
            approxTotal < 100.0 -> String.format("%.1fx", approxTotal)
            approxTotal < 1_000_000.0 -> String.format("%.0fx", approxTotal)
            else -> {
                val exp = kotlin.math.log10(approxTotal).toInt()
                "10^${exp}x"
            }
        }
    }

    /**
     * Expands a single stroke's points into mirrored or rotational Mandala copies around (0,0).
     */
    fun expandSymmetryPoints(
        points: List<InfinityPoint>,
        symmetry: InfinitySymmetry
    ): List<List<InfinityPoint>> {
        if (points.isEmpty() || symmetry == InfinitySymmetry.OFF) return listOf(points)
        return when (symmetry) {
            InfinitySymmetry.OFF -> listOf(points)
            InfinitySymmetry.MIRROR_2 -> listOf(
                points,
                points.map { InfinityPoint(-it.x, it.y) }
            )
            InfinitySymmetry.QUAD_4 -> listOf(
                points,
                points.map { InfinityPoint(-it.x, it.y) },
                points.map { InfinityPoint(it.x, -it.y) },
                points.map { InfinityPoint(-it.x, -it.y) }
            )
            InfinitySymmetry.MANDALA_8 -> {
                (0 until 8).map { k ->
                    val angle = k * (PI / 4.0)
                    val ca = cos(angle).toFloat()
                    val sa = sin(angle).toFloat()
                    points.map { pt ->
                        InfinityPoint(pt.x * ca - pt.y * sa, pt.x * sa + pt.y * ca)
                    }
                }
            }
        }
    }

    fun expandSymmetryStrokes(
        baseStroke: InfinityStroke,
        symmetry: InfinitySymmetry
    ): List<InfinityStroke> {
        val expanded = expandSymmetryPoints(baseStroke.points, symmetry)
        return expanded.mapIndexed { idx, pts ->
            if (idx == 0) baseStroke else baseStroke.copy(
                id = UUID.randomUUID().toString().take(8),
                points = pts
            )
        }
    }

    fun buildLinePoints(a: InfinityPoint, b: InfinityPoint): List<InfinityPoint> = listOf(a, b)

    fun buildRectPoints(a: InfinityPoint, b: InfinityPoint): List<InfinityPoint> = listOf(
        a,
        InfinityPoint(b.x, a.y),
        b,
        InfinityPoint(a.x, b.y),
        a
    )

    fun buildCirclePoints(center: InfinityPoint, edge: InfinityPoint, segments: Int = 40): List<InfinityPoint> {
        val dx = (edge.x - center.x).toDouble()
        val dy = (edge.y - center.y).toDouble()
        val r = kotlin.math.hypot(dx, dy).coerceAtLeast(6.0)
        return (0..segments).map { i ->
            val a = 2.0 * PI * i / segments
            InfinityPoint((center.x + cos(a) * r).toFloat(), (center.y + sin(a) * r).toFloat())
        }
    }

    /**
     * Renders a stroke-by-stroke painting Timelapse MP4 video of the active Infinity world!
     */
    fun exportTimelapseVideoMp4(
        workspaceRoot: File,
        project: InfinityCanvasProject,
        activeNodeId: String,
        context: Context? = null
    ): File? {
        val targetNode = project.nodes[activeNodeId] ?: return null
        val width = 544
        val height = 544
        val fps = 25
        val totalStrokes = targetNode.strokes.size.coerceAtLeast(1)
        val totalFrames = (totalStrokes * 5 + 35).coerceIn(60, 160)
        val frameDurationUs = 1_000_000L / fps

        val safe = slugify(project.name)
        val outFile = File(infinityDir(workspaceRoot), "${safe}_Zeitraffer_${System.currentTimeMillis() % 10000}.mp4")

        val loadedPhotos = mutableMapOf<String, Bitmap>()
        if (context != null) {
            project.nodes.values.mapNotNull { it.imageUri }.distinct().forEach { uriStr ->
                decodeDownscaledUri(context, uriStr, 512)?.let { loadedPhotos[uriStr] = it }
            }
        }

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null

        return try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            var encodedFrames = 0
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec.signalEndOfInputStream()
                var guard = 0
                while (guard++ < 400) {
                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIndex >= 0 -> {
                            val encodedData = codec.getOutputBuffer(outIndex)
                            if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                val writeInfo = MediaCodec.BufferInfo().apply {
                                    offset = bufferInfo.offset
                                    size = bufferInfo.size
                                    flags = bufferInfo.flags
                                    presentationTimeUs = encodedFrames * frameDurationUs
                                }
                                muxer.writeSampleData(trackIndex, encodedData, writeInfo)
                                encodedFrames++
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val drawFrames = (totalFrames - 25).coerceAtLeast(20)
            val rootRect = RectF(0f, 0f, width.toFloat(), height.toFloat())
            for (frame in 0 until totalFrames) {
                val progress = (frame.toFloat() / drawFrames.toFloat()).coerceIn(0f, 1f)
                val exactStrokePos = progress * targetNode.strokes.size
                val fullCount = exactStrokePos.toInt().coerceIn(0, targetNode.strokes.size)
                val partialFrac = exactStrokePos - fullCount

                val partialStrokes = buildList {
                    for (i in 0 until fullCount) add(targetNode.strokes[i])
                    if (fullCount < targetNode.strokes.size && partialFrac > 0.02f) {
                        val s = targetNode.strokes[fullCount]
                        val keepPts = (s.points.size * partialFrac).toInt().coerceIn(1, s.points.size)
                        add(s.copy(points = s.points.take(keepPts)))
                    }
                }
                val visibleTexts = if (progress >= 0.85f) targetNode.textStamps else emptyList()
                val frameNode = targetNode.copy(strokes = partialStrokes, textStamps = visibleTexts)
                val frameProject = project.copy(nodes = project.nodes + (activeNodeId to frameNode))

                val canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawColor(targetNode.backgroundColorHex.toInt())
                    renderNodeToAndroidCanvas(canvas, frameProject, activeNodeId, rootRect, loadedPhotos, remainingDepth = 3)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(endOfStream = false)
            }

            drainEncoder(endOfStream = true)
            if (muxerStarted) runCatching { muxer.stop() }
            if (outFile.exists() && outFile.length() > 1024L) outFile else null
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { inputSurface?.release() }
            runCatching { muxer?.release() }
            loadedPhotos.values.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /**
     * Renders a smooth 6-second 544x544 H.264 MP4 video of an infinite zoom journey through
     * nested portals using Android's MediaCodec Surface input + MediaMuxer!
     */
    fun exportAutoDiveVideoMp4(
        workspaceRoot: File,
        project: InfinityCanvasProject,
        context: Context? = null
    ): File? {
        val width = 544
        val height = 544
        val fps = 25
        val totalFrames = 150 // 6 seconds smooth dive in + pull out
        val frameDurationUs = 1_000_000L / fps

        val safe = slugify(project.name)
        val outFile = File(infinityDir(workspaceRoot), "${safe}_Reise_${System.currentTimeMillis() % 10000}.mp4")

        val loadedPhotos = mutableMapOf<String, Bitmap>()
        if (context != null) {
            project.nodes.values.mapNotNull { it.imageUri }.distinct().forEach { uriStr ->
                decodeDownscaledUri(context, uriStr, 512)?.let { loadedPhotos[uriStr] = it }
            }
        }

        // Build active zoom chain from root following primary portals
        val navChain = mutableListOf<Pair<String, InfinityPortal?>>()
        var curId = project.rootNodeId
        val visited = mutableSetOf<String>()
        while (visited.add(curId)) {
            val node = project.nodes[curId] ?: break
            val nextPortal = node.portals.firstOrNull { project.nodes.containsKey(it.childNodeId) }
            navChain.add(curId to nextPortal)
            if (nextPortal == null) break
            curId = nextPortal.childNodeId
        }

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null

        return try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            var encodedFrames = 0
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec.signalEndOfInputStream()
                var loopGuard = 0
                while (loopGuard++ < 400) {
                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIndex >= 0 -> {
                            val encodedData = codec.getOutputBuffer(outIndex)
                            if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                val writeInfo = MediaCodec.BufferInfo().apply {
                                    offset = bufferInfo.offset
                                    size = bufferInfo.size
                                    flags = bufferInfo.flags
                                    presentationTimeUs = encodedFrames * frameDurationUs
                                }
                                muxer.writeSampleData(trackIndex, encodedData, writeInfo)
                                encodedFrames++
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            // Camera simulation matching InfinityCanvasScreen's seamless portal rebase
            val stack = mutableListOf<Pair<String, InfinityPortal>>()
            var activeId = project.rootNodeId
            var camX = 0f
            var camY = 0f
            var camScale = 1.0f
            val halfFrames = totalFrames / 2

            for (frame in 0 until totalFrames) {
                val divingIn = frame < halfFrames
                val node = project.nodes[activeId]
                val targetPortal = node?.portals?.firstOrNull { project.nodes.containsKey(it.childNodeId) }

                if (divingIn) {
                    if (targetPortal != null) {
                        camX += (targetPortal.centerX - camX) * 0.16f
                        camY += (targetPortal.centerY - camY) * 0.16f
                        camScale *= 1.055f
                        if (camScale > 2.35f) {
                            val ratio = WORLD_HALF_EXTENT / targetPortal.halfWidth.coerceAtLeast(10f)
                            camX = (camX - targetPortal.centerX) * ratio
                            camY = (camY - targetPortal.centerY) * ratio
                            camScale = (camScale / ratio).coerceIn(0.45f, 3.0f)
                            stack.add(activeId to targetPortal)
                            activeId = targetPortal.childNodeId
                        }
                    } else {
                        // Gentle breathing zoom at deepest core
                        camScale *= 1.006f
                    }
                } else {
                    if (stack.isNotEmpty() || camScale > 1.02f) {
                        camScale = (camScale * 0.945f).coerceAtLeast(0.32f)
                        camX *= 0.90f
                        camY *= 0.90f
                        if (camScale < 0.38f && stack.isNotEmpty()) {
                            val (parentId, portal) = stack.removeAt(stack.lastIndex)
                            val ratio = portal.halfWidth / WORLD_HALF_EXTENT
                            camX = portal.centerX + camX * ratio
                            camY = portal.centerY + camY * ratio
                            camScale = (camScale / ratio).coerceIn(0.4f, 4.0f)
                            activeId = parentId
                        }
                    }
                }

                val canvas = inputSurface.lockCanvas(null)
                try {
                    val bgHex = project.nodes[activeId]?.backgroundColorHex ?: 0xFF070C18L
                    canvas.drawColor(bgHex.toInt())
                    val basePxPerUnit = minOf(width, height).toFloat() / (WORLD_HALF_EXTENT * 2f)
                    val effScale = basePxPerUnit * camScale
                    val left = width / 2f + (-WORLD_HALF_EXTENT - camX) * effScale
                    val top = height / 2f + (-WORLD_HALF_EXTENT - camY) * effScale
                    val span = WORLD_HALF_EXTENT * 2f * effScale
                    val rootRect = RectF(left, top, left + span, top + span)
                    renderNodeToAndroidCanvas(canvas, project, activeId, rootRect, loadedPhotos, remainingDepth = 4)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(endOfStream = false)
            }

            drainEncoder(endOfStream = true)
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            if (outFile.exists() && outFile.length() > 1024L) outFile else null
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { inputSurface?.release() }
            runCatching { muxer?.release() }
            loadedPhotos.values.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /**
     * Renders a crisp 1080×1080 PNG snapshot of the active node (including recursive inner pictures,
     * attached portal gallery photos, and Neon-Glow halos!) directly into SwipeDeck/InfinityCanvas/.
     */
    fun exportCurrentViewPng(
        workspaceRoot: File,
        project: InfinityCanvasProject,
        activeNodeId: String,
        depth: Int,
        context: Context? = null
    ): File {
        val sizePx = 1080
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val rootRect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val loadedPhotos = mutableMapOf<String, Bitmap>()
        if (context != null) {
            project.nodes.values.mapNotNull { it.imageUri }.distinct().forEach { uriStr ->
                decodeDownscaledUri(context, uriStr, 640)?.let { loadedPhotos[uriStr] = it }
            }
        }
        try {
            renderNodeToAndroidCanvas(canvas, project, activeNodeId, rootRect, loadedPhotos, remainingDepth = 4)
        } finally {
            loadedPhotos.values.forEach { if (!it.isRecycled) it.recycle() }
        }

        val safe = slugify(project.name)
        val out = File(infinityDir(workspaceRoot), "${safe}_Ebene${depth + 1}.png")
        FileOutputStream(out).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bmp.recycle()
        return out
    }

    private fun decodeDownscaledUri(context: Context, uriStr: String, maxDim: Int): Bitmap? = runCatching {
        val uri = Uri.parse(uriStr)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > maxDim * 2 || opts.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decOpts) }
    }.getOrNull()

    private fun renderNodeToAndroidCanvas(
        canvas: AndroidCanvas,
        project: InfinityCanvasProject,
        nodeId: String,
        bounds: RectF,
        photos: Map<String, Bitmap>,
        remainingDepth: Int
    ) {
        val node = project.nodes[nodeId] ?: return
        if (bounds.width() < 4f || bounds.height() < 4f) return

        canvas.save()
        canvas.clipRect(bounds)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = node.backgroundColorHex.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRect(bounds, bgPaint)

        node.imageUri?.let { photos[it] }?.let { photo ->
            if (!photo.isRecycled) {
                canvas.drawBitmap(photo, null, bounds, Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }

        val scaleX = bounds.width() / (WORLD_HALF_EXTENT * 2f)
        val scaleY = bounds.height() / (WORLD_HALF_EXTENT * 2f)
        val cx = bounds.centerX()
        val cy = bounds.centerY()

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        node.strokes.forEach { st ->
            if (st.points.isEmpty()) return@forEach
            val baseAlpha = (st.alpha.coerceIn(0.05f, 1f) * 255f).toInt()
            val baseWidth = (st.widthUnits * scaleX).coerceAtLeast(1.2f)
            if (st.points.size == 1) {
                val px = cx + st.points[0].x * scaleX
                val py = cy + st.points[0].y * scaleY
                strokePaint.color = st.colorHex.toInt()
                strokePaint.alpha = baseAlpha
                strokePaint.strokeWidth = baseWidth
                canvas.drawPoint(px, py, strokePaint)
            } else {
                val p = AndroidPath()
                st.points.forEachIndexed { idx, pt ->
                    val px = cx + pt.x * scaleX
                    val py = cy + pt.y * scaleY
                    if (idx == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                if (st.glow) {
                    strokePaint.color = st.colorHex.toInt()
                    strokePaint.alpha = (baseAlpha * 0.25f).toInt().coerceIn(18, 90)
                    strokePaint.strokeWidth = baseWidth * 2.8f
                    canvas.drawPath(p, strokePaint)

                    strokePaint.alpha = (baseAlpha * 0.58f).toInt().coerceIn(36, 165)
                    strokePaint.strokeWidth = baseWidth * 1.55f
                    canvas.drawPath(p, strokePaint)

                    strokePaint.color = android.graphics.Color.WHITE
                    strokePaint.alpha = (baseAlpha * 0.92f).toInt().coerceIn(60, 255)
                    strokePaint.strokeWidth = (baseWidth * 0.72f).coerceAtLeast(1.0f)
                    canvas.drawPath(p, strokePaint)
                } else {
                    strokePaint.color = st.colorHex.toInt()
                    strokePaint.alpha = baseAlpha
                    strokePaint.strokeWidth = baseWidth
                    canvas.drawPath(p, strokePaint)
                }
            }
        }

        if (node.textStamps.isNotEmpty()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            node.textStamps.forEach { ts ->
                textPaint.color = ts.colorHex.toInt()
                textPaint.textSize = (ts.fontSizeUnits * scaleX).coerceIn(6f, 180f)
                val px = cx + ts.x * scaleX
                val py = cy + ts.y * scaleY
                canvas.drawText(ts.text, px, py, textPaint)
            }
        }

        if (remainingDepth > 0) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }
            node.portals.forEach { portal ->
                val childRect = RectF(
                    cx + (portal.centerX - portal.halfWidth) * scaleX,
                    cy + (portal.centerY - portal.halfHeight) * scaleY,
                    cx + (portal.centerX + portal.halfWidth) * scaleX,
                    cy + (portal.centerY + portal.halfHeight) * scaleY
                )
                renderNodeToAndroidCanvas(canvas, project, portal.childNodeId, childRect, photos, remainingDepth - 1)
                borderPaint.color = portal.borderColorHex.toInt()
                borderPaint.strokeWidth = (3.5f * scaleX).coerceIn(1.5f, 6f)
                canvas.drawRect(childRect, borderPaint)
            }
        }

        canvas.restore()
    }

    // =========================================================================
    // COMPACT VECTOR JSON PERSISTENCE (SwipeDeck/InfinityCanvas/*.infcanvas.json)
    // =========================================================================

    fun saveProject(workspaceRoot: File, project: InfinityCanvasProject): File {
        val root = JSONObject().apply {
            put("id", project.id)
            put("name", project.name)
            put("rootNodeId", project.rootNodeId)
            put("updatedAt", System.currentTimeMillis())
            put("nodes", JSONArray().apply {
                project.nodes.values.forEach { node ->
                    put(JSONObject().apply {
                        put("id", node.id)
                        put("title", node.title)
                        put("bg", node.backgroundColorHex)
                        if (!node.imageUri.isNullOrBlank()) {
                            put("img", node.imageUri)
                        }
                        put("strokes", JSONArray().apply {
                            node.strokes.forEach { st ->
                                put(JSONObject().apply {
                                    put("id", st.id)
                                    put("c", st.colorHex)
                                    put("w", st.widthUnits.toDouble())
                                    put("a", st.alpha.toDouble())
                                    if (st.glow) put("g", true)
                                    put("pts", JSONArray().apply {
                                        st.points.forEach { pt ->
                                            put(pt.x.toDouble())
                                            put(pt.y.toDouble())
                                        }
                                    })
                                })
                            }
                        })
                        if (node.textStamps.isNotEmpty()) {
                            put("texts", JSONArray().apply {
                                node.textStamps.forEach { ts ->
                                    put(JSONObject().apply {
                                        put("id", ts.id)
                                        put("t", ts.text)
                                        put("x", ts.x.toDouble())
                                        put("y", ts.y.toDouble())
                                        put("c", ts.colorHex)
                                        put("s", ts.fontSizeUnits.toDouble())
                                    })
                                }
                            })
                        }
                        put("portals", JSONArray().apply {
                            node.portals.forEach { p ->
                                put(JSONObject().apply {
                                    put("id", p.id)
                                    put("child", p.childNodeId)
                                    put("label", p.label)
                                    put("cx", p.centerX.toDouble())
                                    put("cy", p.centerY.toDouble())
                                    put("hw", p.halfWidth.toDouble())
                                    put("hh", p.halfHeight.toDouble())
                                    put("bc", p.borderColorHex)
                                })
                            }
                        })
                    })
                }
            })
        }
        val out = File(infinityDir(workspaceRoot), "${slugify(project.name)}.infcanvas.json")
        out.writeText(root.toString(), Charsets.UTF_8)
        return out
    }

    fun loadAllProjects(workspaceRoot: File): List<InfinityCanvasProject> {
        return infinityDir(workspaceRoot).listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".infcanvas.json") }
            .sortedByDescending { it.lastModified() }
            .mapNotNull { loadProjectFile(it) }
    }

    private fun loadProjectFile(file: File): InfinityCanvasProject? = runCatching {
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
        val map = linkedMapOf<String, InfinityCanvasNode>()
        for (i in 0 until nodesArr.length()) {
            val no = nodesArr.optJSONObject(i) ?: continue
            val id = no.optString("id", "root")
            val strokesArr = no.optJSONArray("strokes") ?: JSONArray()
            val strokes = buildList {
                for (s in 0 until strokesArr.length()) {
                    val so = strokesArr.optJSONObject(s) ?: continue
                    val flat = so.optJSONArray("pts") ?: JSONArray()
                    val pts = buildList {
                        var k = 0
                        while (k + 1 < flat.length()) {
                            add(InfinityPoint(flat.optDouble(k).toFloat(), flat.optDouble(k + 1).toFloat()))
                            k += 2
                        }
                    }
                    if (pts.isNotEmpty()) {
                        add(
                            InfinityStroke(
                                id = so.optString("id", UUID.randomUUID().toString().take(8)),
                                points = pts,
                                colorHex = so.optLong("c", 0xFFFFFFFFL),
                                widthUnits = so.optDouble("w", 16.0).toFloat(),
                                alpha = so.optDouble("a", 1.0).toFloat(),
                                glow = so.optBoolean("g", false)
                            )
                        )
                    }
                }
            }
            val portalsArr = no.optJSONArray("portals") ?: JSONArray()
            val portals = buildList {
                for (p in 0 until portalsArr.length()) {
                    val po = portalsArr.optJSONObject(p) ?: continue
                    add(
                        InfinityPortal(
                            id = po.optString("id", UUID.randomUUID().toString().take(8)),
                            childNodeId = po.optString("child", ""),
                            label = po.optString("label", "Innenbild"),
                            centerX = po.optDouble("cx", 0.0).toFloat(),
                            centerY = po.optDouble("cy", 0.0).toFloat(),
                            halfWidth = po.optDouble("hw", 260.0).toFloat(),
                            halfHeight = po.optDouble("hh", 260.0).toFloat(),
                            borderColorHex = po.optLong("bc", 0xFF38BDF8L)
                        )
                    )
                }
            }
            val textsArr = no.optJSONArray("texts") ?: JSONArray()
            val textStamps = buildList {
                for (t in 0 until textsArr.length()) {
                    val to = textsArr.optJSONObject(t) ?: continue
                    val txt = to.optString("t", "")
                    if (txt.isNotBlank()) {
                        add(
                            InfinityTextStamp(
                                id = to.optString("id", UUID.randomUUID().toString().take(8)),
                                text = txt,
                                x = to.optDouble("x", 0.0).toFloat(),
                                y = to.optDouble("y", 0.0).toFloat(),
                                colorHex = to.optLong("c", 0xFFFFFFFFL),
                                fontSizeUnits = to.optDouble("s", 84.0).toFloat()
                            )
                        )
                    }
                }
            }
            val imgUri = no.optString("img", "").ifBlank { null }
            map[id] = InfinityCanvasNode(
                id = id,
                title = no.optString("title", "Ebene"),
                backgroundColorHex = no.optLong("bg", 0xFF0A1020L),
                imageUri = imgUri,
                strokes = strokes,
                textStamps = textStamps,
                portals = portals
            )
        }
        if (map.isEmpty()) return null
        InfinityCanvasProject(
            id = root.optString("id", UUID.randomUUID().toString().take(8)),
            name = root.optString("name", file.name.removeSuffix(".infcanvas.json")),
            rootNodeId = root.optString("rootNodeId", map.keys.first()),
            nodes = map,
            updatedAt = root.optLong("updatedAt", file.lastModified())
        )
    }.getOrNull()

    private fun slugify(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]+"), "_").trim('_').ifBlank { "Infinity" }
}

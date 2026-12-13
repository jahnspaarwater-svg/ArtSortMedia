package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.ImageBrushType
import com.example.data.ImageColorMath
import com.example.data.ImageDrawStroke
import com.example.data.ImageEditOptions
import com.example.data.NormalizedCropRect
import com.example.data.NormalizedPoint
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ImageEditorStageMode {
    CROP_ROTATE,
    PAINT,
    VIEW
}

private enum class CropDragHandle {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP,
    BOTTOM,
    LEFT,
    RIGHT,
    MOVE_INSIDE
}

/**
 * Decodes an image URI into an EXIF-oriented software [Bitmap].
 * If [maxEdgePx] > 0, downscales proportionally for fast interactive preview without OOM.
 */
fun decodeOrientedBitmap(
    context: Context,
    uriString: String,
    maxEdgePx: Int = 0
): Bitmap? {
    return runCatching {
        val uri = Uri.parse(uriString)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = if (uri.scheme == "file" && uri.path != null) {
                ImageDecoder.createSource(File(uri.path!!))
            } else {
                ImageDecoder.createSource(context.contentResolver, uri)
            }
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                if (maxEdgePx > 0) {
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > maxEdgePx && longest > 0) {
                        val scale = maxEdgePx.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }
        } else {
            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStreamForUri(context, uri)?.use { BitmapFactory.decodeStream(it, null, optsBounds) }
            val longest = max(optsBounds.outWidth, optsBounds.outHeight)
            var sample = 1
            if (maxEdgePx > 0 && longest > maxEdgePx) {
                while (longest / (sample * 2) >= maxEdgePx) sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = openStreamForUri(context, uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return null
            val exifRotation = readExifDegrees(context, uri)
            if (exifRotation != 0) {
                val m = Matrix().apply { postRotate(exifRotation.toFloat()) }
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                if (rotated !== raw) raw.recycle()
                rotated
            } else {
                raw
            }
        }
    }.getOrNull()
}

private fun openStreamForUri(context: Context, uri: Uri) =
    if (uri.scheme == "file" && uri.path != null) File(uri.path!!).inputStream()
    else context.contentResolver.openInputStream(uri)

private fun readExifDegrees(context: Context, uri: Uri): Int {
    return runCatching {
        val orientation = if (uri.scheme == "file" && uri.path != null) {
            ExifInterface(uri.path!!).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)
}

/**
 * Applies coarse 90-degree rotation and horizontal/vertical flips to a [Bitmap].
 */
fun applyCoarseTransformBitmap(
    source: Bitmap,
    rotationDeg: Float,
    flipH: Boolean,
    flipV: Boolean
): Bitmap {
    val normRot = ((rotationDeg % 360f) + 360f) % 360f
    if (normRot == 0f && !flipH && !flipV) return source
    val matrix = Matrix().apply {
        if (flipH || flipV) {
            postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        }
        if (normRot != 0f) {
            postRotate(normRot)
        }
    }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

/**
 * Shared Android [android.graphics.Canvas] stroke renderer used during high-res Bitmap export.
 * Uses an offscreen layer so [ImageBrushType.ERASER] erases ONLY painted strokes without erasing the photo!
 */
fun drawImageStrokesOnAndroidCanvas(
    canvas: android.graphics.Canvas,
    strokes: List<ImageDrawStroke>,
    canvasWidth: Float,
    canvasHeight: Float
) {
    if (strokes.isEmpty()) return
    val refSize = min(canvasWidth, canvasHeight).coerceAtLeast(1f)
    val layerId = canvas.saveLayer(0f, 0f, canvasWidth, canvasHeight, null)
    try {
        strokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            val baseWidth = (stroke.strokeWidthNorm * refSize).coerceAtLeast(2f)
            when (stroke.brushType) {
                ImageBrushType.PEN -> {
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorHex.toInt()
                        alpha = (stroke.alpha.coerceIn(0.05f, 1f) * 255f).roundToInt()
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeJoin = android.graphics.Paint.Join.ROUND
                    }
                    drawSmoothAndroidPath(canvas, stroke.points, canvasWidth, canvasHeight, p)
                }

                ImageBrushType.MARKER -> {
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorHex.toInt()
                        alpha = (stroke.alpha.coerceIn(0.1f, 1f) * 0.44f * 255f).roundToInt()
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth * 1.9f
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeJoin = android.graphics.Paint.Join.ROUND
                    }
                    drawSmoothAndroidPath(canvas, stroke.points, canvasWidth, canvasHeight, p)
                }

                ImageBrushType.NEON -> {
                    val outer = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorHex.toInt()
                        alpha = (stroke.alpha * 0.30f * 255f).roundToInt().coerceIn(20, 120)
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth * 2.7f
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeJoin = android.graphics.Paint.Join.ROUND
                    }
                    val mid = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorHex.toInt()
                        alpha = (stroke.alpha * 0.72f * 255f).roundToInt().coerceIn(60, 220)
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth * 1.55f
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeJoin = android.graphics.Paint.Join.ROUND
                    }
                    val core = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        alpha = (stroke.alpha * 245f).roundToInt().coerceIn(80, 255)
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth * 0.58f
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeJoin = android.graphics.Paint.Join.ROUND
                    }
                    drawSmoothAndroidPath(canvas, stroke.points, canvasWidth, canvasHeight, outer)
                    drawSmoothAndroidPath(canvas, stroke.points, canvasWidth, canvasHeight, mid)
                    drawSmoothAndroidPath(canvas, stroke.points, canvasWidth, canvasHeight, core)
                }

                ImageBrushType.ERASER -> {
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth * 2.1f
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeJoin = android.graphics.Paint.Join.ROUND
                    }
                    drawSmoothAndroidPath(canvas, stroke.points, canvasWidth, canvasHeight, p)
                }

                ImageBrushType.ARROW -> {
                    val a = stroke.points.first()
                    val b = stroke.points.last()
                    val x1 = a.x * canvasWidth
                    val y1 = a.y * canvasHeight
                    val x2 = b.x * canvasWidth
                    val y2 = b.y * canvasHeight
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorHex.toInt()
                        alpha = (stroke.alpha * 255f).roundToInt().coerceIn(25, 255)
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeJoin = android.graphics.Paint.Join.ROUND
                    }
                    canvas.drawLine(x1, y1, x2, y2, p)
                    val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                    val headLen = max(baseWidth * 3.8f, refSize * 0.035f)
                    val wingAngle = Math.toRadians(28.0)
                    val wx1 = x2 - (headLen * cos(angle - wingAngle)).toFloat()
                    val wy1 = y2 - (headLen * sin(angle - wingAngle)).toFloat()
                    val wx2 = x2 - (headLen * cos(angle + wingAngle)).toFloat()
                    val wy2 = y2 - (headLen * sin(angle + wingAngle)).toFloat()
                    canvas.drawLine(x2, y2, wx1, wy1, p)
                    canvas.drawLine(x2, y2, wx2, wy2, p)
                }

                ImageBrushType.RECT -> {
                    val a = stroke.points.first()
                    val b = stroke.points.last()
                    val left = min(a.x, b.x) * canvasWidth
                    val top = min(a.y, b.y) * canvasHeight
                    val right = max(a.x, b.x) * canvasWidth
                    val bottom = max(a.y, b.y) * canvasHeight
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorHex.toInt()
                        alpha = (stroke.alpha * 255f).roundToInt().coerceIn(25, 255)
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        strokeJoin = android.graphics.Paint.Join.ROUND
                    }
                    val corner = baseWidth * 1.4f
                    canvas.drawRoundRect(left, top, right, bottom, corner, corner, p)
                }

                ImageBrushType.CIRCLE -> {
                    val a = stroke.points.first()
                    val b = stroke.points.last()
                    val left = min(a.x, b.x) * canvasWidth
                    val top = min(a.y, b.y) * canvasHeight
                    val right = max(a.x, b.x) * canvasWidth
                    val bottom = max(a.y, b.y) * canvasHeight
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorHex.toInt()
                        alpha = (stroke.alpha * 255f).roundToInt().coerceIn(25, 255)
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = baseWidth
                    }
                    canvas.drawOval(left, top, right, bottom, p)
                }
            }
        }
    } finally {
        canvas.restoreToCount(layerId)
    }
}

private fun drawSmoothAndroidPath(
    canvas: android.graphics.Canvas,
    points: List<NormalizedPoint>,
    width: Float,
    height: Float,
    paint: android.graphics.Paint
) {
    if (points.size == 1) {
        val pt = points.first()
        val dotPaint = android.graphics.Paint(paint).apply { style = android.graphics.Paint.Style.FILL }
        canvas.drawCircle(pt.x * width, pt.y * height, paint.strokeWidth / 2f, dotPaint)
        return
    }
    val path = android.graphics.Path()
    val first = points.first()
    path.moveTo(first.x * width, first.y * height)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = ((prev.x + curr.x) / 2f) * width
        val midY = ((prev.y + curr.y) / 2f) * height
        path.quadTo(prev.x * width, prev.y * height, midX, midY)
    }
    val last = points.last()
    path.lineTo(last.x * width, last.y * height)
    canvas.drawPath(path, paint)
}

/**
 * Interactive WYSIWYG Image Editor Canvas supporting:
 * - Direct-manipulation Crop Handles (4 corners, 4 edges, interior pan) + Rule-of-Thirds grid + aspect lock
 * - 2-finger twist rotation + live auto-fit straightening preview
 * - Smooth freehand Painting (Pen, Marker, Neon, Arrow, Rect, Circle, real layer Eraser)
 * - Live ColorFilter, Radial Vignette, Caption Overlay, and Before/After Original comparison
 */
@Composable
fun InteractiveImageEditorStage(
    originalBitmap: Bitmap?,
    coarseBitmap: Bitmap?,
    opts: ImageEditOptions,
    liveColorFilter: ColorFilter?,
    stageMode: ImageEditorStageMode,
    compareOriginal: Boolean,
    activeBrush: ImageBrushType,
    brushColorHex: Long,
    brushSizeNorm: Float,
    brushAlpha: Float,
    onUpdateCropRectLive: (NormalizedCropRect) -> Unit,
    onCommitCropRect: (NormalizedCropRect) -> Unit,
    onUpdateFineRotationLive: (Float) -> Unit,
    onCommitFineRotation: (Float) -> Unit,
    onAddStroke: (ImageDrawStroke) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current

    val currentOpts by rememberUpdatedState(opts)
    val currentStageMode by rememberUpdatedState(stageMode)
    val currentCompare by rememberUpdatedState(compareOriginal)
    val currentBrush by rememberUpdatedState(activeBrush)
    val currentBrushColor by rememberUpdatedState(brushColorHex)
    val currentBrushSize by rememberUpdatedState(brushSizeNorm)
    val currentBrushAlpha by rememberUpdatedState(brushAlpha)
    val onCropLive by rememberUpdatedState(onUpdateCropRectLive)
    val onCropCommit by rememberUpdatedState(onCommitCropRect)
    val onFineRotLive by rememberUpdatedState(onUpdateFineRotationLive)
    val onFineRotCommit by rememberUpdatedState(onCommitFineRotation)
    val onStrokeCommit by rememberUpdatedState(onAddStroke)

    var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }
    var isTwisting by remember { mutableStateOf(false) }
    var liveStroke by remember { mutableStateOf<ImageDrawStroke?>(null) }
    var activeCursorPos by remember { mutableStateOf<Offset?>(null) }

    val displayBmp = if (compareOriginal) originalBitmap else coarseBitmap
    val imageBitmap = remember(displayBmp) { displayBmp?.asImageBitmap() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF05070B))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (imageBitmap == null || displayBmp == null) {
            Text(
                text = "Bild wird geladen…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Box
        }

        val bmpW = displayBmp.width.toFloat().coerceAtLeast(1f)
        val bmpH = displayBmp.height.toFloat().coerceAtLeast(1f)
        val bmpAspect = bmpW / bmpH

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bmpW, bmpH, stageMode, compareOriginal) {
                    if (currentCompare) return@pointerInput
                    val canvasW = size.width.toFloat().coerceAtLeast(1f)
                    val canvasH = size.height.toFloat().coerceAtLeast(1f)

                    if (currentStageMode == ImageEditorStageMode.CROP_ROTATE) {
                        val marginPx = 24.dp.toPx()
                        val imgRect = fitRectInBounds(canvasW, canvasH, bmpAspect, marginPx)
                        val handleHitPx = 38.dp.toPx()

                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val startCrop = currentOpts.cropRect
                            val startFineRot = currentOpts.fineRotation
                            val cropPx = normalizedToPixelRect(startCrop, imgRect)
                            val handle = hitTestCropHandle(firstDown.position, cropPx, handleHitPx)

                            var workingCrop = startCrop
                            var workingFineRot = startFineRot
                            var cropChanged = false
                            var rotChanged = false
                            var usedMultiTouch = false

                            if (handle != CropDragHandle.NONE) {
                                activeHandle = handle
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    // Two-finger twist rotation directly on canvas!
                                    val rotDelta = event.calculateRotation()
                                    if (abs(rotDelta) > 0.05f) {
                                        usedMultiTouch = true
                                        activeHandle = CropDragHandle.NONE
                                        isTwisting = true
                                        workingFineRot = (workingFineRot + rotDelta).coerceIn(-45f, 45f)
                                        if (abs(workingFineRot) < 0.7f) workingFineRot = 0f
                                        rotChanged = true
                                        onFineRotLive(workingFineRot)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                } else if (!usedMultiTouch && handle != CropDragHandle.NONE) {
                                    val change = pressed.first()
                                    val delta = change.position - change.previousPosition
                                    if (delta != Offset.Zero) {
                                        val dxNorm = delta.x / imgRect.width.coerceAtLeast(1f)
                                        val dyNorm = delta.y / imgRect.height.coerceAtLeast(1f)
                                        workingCrop = updateCropRectByHandle(
                                            current = workingCrop,
                                            handle = handle,
                                            dxNorm = dxNorm,
                                            dyNorm = dyNorm,
                                            imageAspect = bmpAspect,
                                            lockedAspect = currentOpts.cropAspect.ratio
                                        )
                                        cropChanged = true
                                        onCropLive(workingCrop)
                                        change.consume()
                                    }
                                }
                            }

                            activeHandle = CropDragHandle.NONE
                            isTwisting = false
                            if (cropChanged && workingCrop != startCrop) {
                                onCropCommit(workingCrop)
                            }
                            if (rotChanged && abs(workingFineRot - startFineRot) > 0.05f) {
                                onFineRotCommit(workingFineRot)
                            }
                        }
                    } else if (currentStageMode == ImageEditorStageMode.PAINT) {
                        val marginPx = 10.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val crop = currentOpts.cropRect
                            val croppedAspect = (bmpW * crop.width) / (bmpH * crop.height).coerceAtLeast(1f)
                            val viewRect = fitRectInBounds(canvasW, canvasH, croppedAspect, marginPx)
                            if (!viewRect.contains(down.position)) return@awaitEachGesture

                            fun toFullImageNorm(pos: Offset): NormalizedPoint {
                                val u = ((pos.x - viewRect.left) / viewRect.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                val v = ((pos.y - viewRect.top) / viewRect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                return NormalizedPoint(
                                    x = (crop.left + u * crop.width).coerceIn(0f, 1f),
                                    y = (crop.top + v * crop.height).coerceIn(0f, 1f)
                                )
                            }

                            val startPt = toFullImageNorm(down.position)
                            val brush = currentBrush
                            val isShape = brush == ImageBrushType.ARROW ||
                                brush == ImageBrushType.RECT ||
                                brush == ImageBrushType.CIRCLE
                            val collected = mutableListOf(startPt)
                            if (isShape) collected.add(startPt)

                            var working = ImageDrawStroke(
                                points = collected.toList(),
                                colorHex = currentBrushColor,
                                strokeWidthNorm = currentBrushSize,
                                brushType = brush,
                                alpha = currentBrushAlpha
                            )
                            liveStroke = working
                            activeCursorPos = down.position

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.pressed } ?: break
                                val pos = change.position
                                activeCursorPos = pos
                                val normPt = toFullImageNorm(pos)
                                if (isShape) {
                                    collected[1] = normPt
                                    working = working.copy(points = collected.toList())
                                    liveStroke = working
                                } else {
                                    val prev = collected.last()
                                    val dist = hypot(normPt.x - prev.x, normPt.y - prev.y)
                                    if (dist >= 0.0025f) {
                                        collected.add(normPt)
                                        working = working.copy(points = collected.toList())
                                        liveStroke = working
                                    }
                                }
                                change.consume()
                            }

                            liveStroke = null
                            activeCursorPos = null
                            onStrokeCommit(working)
                        }
                    }
                }
                .testTag("image_editor_interactive_canvas")
        ) {
            val canvasW = size.width
            val canvasH = size.height

            if (compareOriginal) {
                val origRect = fitRectInBounds(canvasW, canvasH, bmpAspect, 10.dp.toPx())
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(origRect.left.roundToInt(), origRect.top.roundToInt()),
                    dstSize = IntSize(origRect.width.roundToInt().coerceAtLeast(1), origRect.height.roundToInt().coerceAtLeast(1))
                )
                return@Canvas
            }

            val autoFitScale = ImageColorMath.computeAutoFitScale(bmpW, bmpH, opts.fineRotation)

            if (stageMode == ImageEditorStageMode.CROP_ROTATE) {
                val marginPx = 24.dp.toPx()
                val imgRect = fitRectInBounds(canvasW, canvasH, bmpAspect, marginPx)
                val cropPx = normalizedToPixelRect(opts.cropRect, imgRect)

                // 1. Transformed Image (fine rotation + auto-fit) clipped to full image bounds
                clipRect(imgRect.left, imgRect.top, imgRect.right, imgRect.bottom) {
                    withTransform({
                        rotate(degrees = opts.fineRotation, pivot = imgRect.center)
                        scale(scaleX = autoFitScale, scaleY = autoFitScale, pivot = imgRect.center)
                    }) {
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(imgRect.left.roundToInt(), imgRect.top.roundToInt()),
                            dstSize = IntSize(imgRect.width.roundToInt().coerceAtLeast(1), imgRect.height.roundToInt().coerceAtLeast(1)),
                            colorFilter = liveColorFilter
                        )
                    }
                    // 2. Existing paint strokes mapped cleanly to imgRect
                    if (opts.strokes.isNotEmpty()) {
                        drawImageStrokesCompose(
                            strokes = opts.strokes,
                            targetRect = imgRect
                        )
                    }
                }

                // 3. Dimmed Scrim outside crop frame
                val scrimColor = Color.Black.copy(alpha = 0.64f)
                drawRect(scrimColor, topLeft = Offset(imgRect.left, imgRect.top), size = Size(imgRect.width, (cropPx.top - imgRect.top).coerceAtLeast(0f)))
                drawRect(scrimColor, topLeft = Offset(imgRect.left, cropPx.bottom), size = Size(imgRect.width, (imgRect.bottom - cropPx.bottom).coerceAtLeast(0f)))
                drawRect(scrimColor, topLeft = Offset(imgRect.left, cropPx.top), size = Size((cropPx.left - imgRect.left).coerceAtLeast(0f), cropPx.height))
                drawRect(scrimColor, topLeft = Offset(cropPx.right, cropPx.top), size = Size((imgRect.right - cropPx.right).coerceAtLeast(0f), cropPx.height))

                // 4. Rule-of-Thirds Grid & Straighten Alignment Grid
                val activelyAdjusting = activeHandle != CropDragHandle.NONE || isTwisting
                val gridAlpha = if (activelyAdjusting) 0.58f else 0.24f
                val gridColor = Color.White.copy(alpha = gridAlpha)
                val gridStroke = 1.dp.toPx()
                for (i in 1..2) {
                    val gx = cropPx.left + cropPx.width * (i / 3f)
                    val gy = cropPx.top + cropPx.height * (i / 3f)
                    drawLine(gridColor, Offset(gx, cropPx.top), Offset(gx, cropPx.bottom), strokeWidth = gridStroke)
                    drawLine(gridColor, Offset(cropPx.left, gy), Offset(cropPx.right, gy), strokeWidth = gridStroke)
                }
                if (isTwisting || abs(opts.fineRotation) > 0.05f) {
                    val midY = cropPx.center.y
                    val midX = cropPx.center.x
                    drawLine(accent.copy(alpha = 0.45f), Offset(cropPx.left, midY), Offset(cropPx.right, midY), strokeWidth = 1.dp.toPx())
                    drawLine(accent.copy(alpha = 0.45f), Offset(midX, cropPx.top), Offset(midX, cropPx.bottom), strokeWidth = 1.dp.toPx())
                }

                // 5. Crisp Crop Frame Border
                drawRect(
                    color = Color.White.copy(alpha = 0.92f),
                    topLeft = cropPx.topLeft,
                    size = cropPx.size,
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // 6. Bold L-shaped Corner Brackets + Mid-Edge Bars
                val bracketLen = min(22.dp.toPx(), min(cropPx.width, cropPx.height) * 0.34f)
                val edgeBarLen = min(26.dp.toPx(), min(cropPx.width, cropPx.height) * 0.30f)
                val bracketW = 3.8.dp.toPx()
                val shadowW = 6.dp.toPx()

                fun drawCorner(corner: Offset, dirX: Float, dirY: Float, isSelected: Boolean) {
                    val col = if (isSelected) accent else Color.White
                    val p1 = Offset(corner.x + dirX * bracketLen, corner.y)
                    val p2 = Offset(corner.x, corner.y + dirY * bracketLen)
                    drawLine(Color.Black.copy(alpha = 0.55f), corner, p1, strokeWidth = shadowW, cap = StrokeCap.Round)
                    drawLine(Color.Black.copy(alpha = 0.55f), corner, p2, strokeWidth = shadowW, cap = StrokeCap.Round)
                    drawLine(col, corner, p1, strokeWidth = bracketW, cap = StrokeCap.Round)
                    drawLine(col, corner, p2, strokeWidth = bracketW, cap = StrokeCap.Round)
                }

                drawCorner(cropPx.topLeft, 1f, 1f, activeHandle == CropDragHandle.TOP_LEFT)
                drawCorner(cropPx.topRight, -1f, 1f, activeHandle == CropDragHandle.TOP_RIGHT)
                drawCorner(cropPx.bottomLeft, 1f, -1f, activeHandle == CropDragHandle.BOTTOM_LEFT)
                drawCorner(cropPx.bottomRight, -1f, -1f, activeHandle == CropDragHandle.BOTTOM_RIGHT)

                fun drawEdgeBar(a: Offset, b: Offset, isSelected: Boolean) {
                    val col = if (isSelected) accent else Color.White.copy(alpha = 0.92f)
                    drawLine(Color.Black.copy(alpha = 0.5f), a, b, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(col, a, b, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }

                drawEdgeBar(
                    Offset(cropPx.center.x - edgeBarLen / 2f, cropPx.top),
                    Offset(cropPx.center.x + edgeBarLen / 2f, cropPx.top),
                    activeHandle == CropDragHandle.TOP
                )
                drawEdgeBar(
                    Offset(cropPx.center.x - edgeBarLen / 2f, cropPx.bottom),
                    Offset(cropPx.center.x + edgeBarLen / 2f, cropPx.bottom),
                    activeHandle == CropDragHandle.BOTTOM
                )
                drawEdgeBar(
                    Offset(cropPx.left, cropPx.center.y - edgeBarLen / 2f),
                    Offset(cropPx.left, cropPx.center.y + edgeBarLen / 2f),
                    activeHandle == CropDragHandle.LEFT
                )
                drawEdgeBar(
                    Offset(cropPx.right, cropPx.center.y - edgeBarLen / 2f),
                    Offset(cropPx.right, cropPx.center.y + edgeBarLen / 2f),
                    activeHandle == CropDragHandle.RIGHT
                )
            } else {
                // PAINT or VIEW mode: maximize the cropped frame cleanly!
                val marginPx = 10.dp.toPx()
                val crop = opts.cropRect
                val croppedAspect = (bmpW * crop.width) / (bmpH * crop.height).coerceAtLeast(1f)
                val viewRect = fitRectInBounds(canvasW, canvasH, croppedAspect, marginPx)

                // Map full image rect such that its cropRect coincides exactly with viewRect
                val fullW = viewRect.width / crop.width.coerceAtLeast(0.05f)
                val fullH = viewRect.height / crop.height.coerceAtLeast(0.05f)
                val fullLeft = viewRect.left - crop.left * fullW
                val fullTop = viewRect.top - crop.top * fullH
                val fullImageRect = Rect(fullLeft, fullTop, fullLeft + fullW, fullTop + fullH)

                clipRect(viewRect.left, viewRect.top, viewRect.right, viewRect.bottom) {
                    withTransform({
                        rotate(degrees = opts.fineRotation, pivot = fullImageRect.center)
                        scale(scaleX = autoFitScale, scaleY = autoFitScale, pivot = fullImageRect.center)
                    }) {
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(fullImageRect.left.roundToInt(), fullImageRect.top.roundToInt()),
                            dstSize = IntSize(fullImageRect.width.roundToInt().coerceAtLeast(1), fullImageRect.height.roundToInt().coerceAtLeast(1)),
                            colorFilter = liveColorFilter
                        )
                    }

                    // Render all committed strokes + live stroke in exact fullImageRect coordinates
                    val allStrokes = if (liveStroke != null) opts.strokes + liveStroke!! else opts.strokes
                    if (allStrokes.isNotEmpty()) {
                        drawImageStrokesCompose(
                            strokes = allStrokes,
                            targetRect = fullImageRect
                        )
                    }

                    // Radial Vignette applied to the cropped output frame
                    if (opts.vignette > 0.02f) {
                        val radius = (max(viewRect.width, viewRect.height) * 0.72f).coerceAtLeast(1f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color.Black.copy(alpha = (opts.vignette * 0.85f).coerceIn(0f, 0.85f))
                                ),
                                center = viewRect.center,
                                radius = radius
                            ),
                            topLeft = viewRect.topLeft,
                            size = viewRect.size
                        )
                    }
                }

                // Subtle frame outline
                drawRect(
                    color = if (stageMode == ImageEditorStageMode.PAINT) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                    topLeft = viewRect.topLeft,
                    size = viewRect.size,
                    style = Stroke(width = 1.2.dp.toPx())
                )

                // Live brush cursor ring while painting
                val cursor = activeCursorPos
                if (stageMode == ImageEditorStageMode.PAINT && cursor != null) {
                    val refDim = min(fullImageRect.width, fullImageRect.height).coerceAtLeast(1f)
                    val mult = when (activeBrush) {
                        ImageBrushType.ERASER -> 2.1f
                        ImageBrushType.MARKER -> 1.9f
                        else -> 1f
                    }
                    val radiusPx = ((brushSizeNorm * refDim * mult) / 2f).coerceIn(6f, 90f)
                    drawCircle(
                        color = if (activeBrush == ImageBrushType.ERASER) Color.White else Color(brushColorHex),
                        radius = radiusPx,
                        center = cursor,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Live Watermark / Caption Text Preview (shown in View / Paint when not comparing original)
        if (!compareOriginal && stageMode != ImageEditorStageMode.CROP_ROTATE && opts.overlayText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = opts.overlayText,
                    color = Color(opts.overlayTextColorHex),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Live Crop Pixel Dimensions Pill while dragging crop handles
        if (!compareOriginal && stageMode == ImageEditorStageMode.CROP_ROTATE &&
            (activeHandle != CropDragHandle.NONE || !opts.cropRect.isFull)
        ) {
            val cropPxW = (bmpW * opts.cropRect.width).roundToInt().coerceAtLeast(1)
            val cropPxH = (bmpH * opts.cropRect.height).roundToInt().coerceAtLeast(1)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.74f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = "$cropPxW × $cropPxH px",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Compose [DrawScope] renderer matching [drawImageStrokesOnAndroidCanvas] with real layer clearing for Eraser.
 */
private fun DrawScope.drawImageStrokesCompose(
    strokes: List<ImageDrawStroke>,
    targetRect: Rect
) {
    val w = targetRect.width.coerceAtLeast(1f)
    val h = targetRect.height.coerceAtLeast(1f)
    val refSize = min(w, h)
    val layerPaint = Paint()
    drawContext.canvas.saveLayer(targetRect, layerPaint)
    try {
        strokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            val baseW = (stroke.strokeWidthNorm * refSize).coerceAtLeast(2f)
            val strokeColor = Color(stroke.colorHex)

            when (stroke.brushType) {
                ImageBrushType.PEN -> {
                    drawSmoothComposePath(
                        points = stroke.points,
                        rect = targetRect,
                        color = strokeColor.copy(alpha = stroke.alpha.coerceIn(0.05f, 1f)),
                        strokeWidth = baseW
                    )
                }

                ImageBrushType.MARKER -> {
                    drawSmoothComposePath(
                        points = stroke.points,
                        rect = targetRect,
                        color = strokeColor.copy(alpha = (stroke.alpha * 0.44f).coerceIn(0.08f, 0.7f)),
                        strokeWidth = baseW * 1.9f
                    )
                }

                ImageBrushType.NEON -> {
                    drawSmoothComposePath(
                        points = stroke.points,
                        rect = targetRect,
                        color = strokeColor.copy(alpha = (stroke.alpha * 0.30f).coerceIn(0.08f, 0.45f)),
                        strokeWidth = baseW * 2.7f
                    )
                    drawSmoothComposePath(
                        points = stroke.points,
                        rect = targetRect,
                        color = strokeColor.copy(alpha = (stroke.alpha * 0.72f).coerceIn(0.25f, 0.85f)),
                        strokeWidth = baseW * 1.55f
                    )
                    drawSmoothComposePath(
                        points = stroke.points,
                        rect = targetRect,
                        color = Color.White.copy(alpha = stroke.alpha.coerceIn(0.4f, 0.96f)),
                        strokeWidth = baseW * 0.58f
                    )
                }

                ImageBrushType.ERASER -> {
                    drawSmoothComposePath(
                        points = stroke.points,
                        rect = targetRect,
                        color = Color.Transparent,
                        strokeWidth = baseW * 2.1f,
                        blendMode = BlendMode.Clear
                    )
                }

                ImageBrushType.ARROW -> {
                    val a = stroke.points.first()
                    val b = stroke.points.last()
                    val p1 = Offset(targetRect.left + a.x * w, targetRect.top + a.y * h)
                    val p2 = Offset(targetRect.left + b.x * w, targetRect.top + b.y * h)
                    val col = strokeColor.copy(alpha = stroke.alpha.coerceIn(0.1f, 1f))
                    drawLine(col, p1, p2, strokeWidth = baseW, cap = StrokeCap.Round)
                    val angle = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
                    val headLen = max(baseW * 3.8f, refSize * 0.035f)
                    val wing = 28.0 * PI / 180.0
                    val w1 = Offset(p2.x - (headLen * cos(angle - wing)).toFloat(), p2.y - (headLen * sin(angle - wing)).toFloat())
                    val w2 = Offset(p2.x - (headLen * cos(angle + wing)).toFloat(), p2.y - (headLen * sin(angle + wing)).toFloat())
                    drawLine(col, p2, w1, strokeWidth = baseW, cap = StrokeCap.Round)
                    drawLine(col, p2, w2, strokeWidth = baseW, cap = StrokeCap.Round)
                }

                ImageBrushType.RECT -> {
                    val a = stroke.points.first()
                    val b = stroke.points.last()
                    val left = targetRect.left + min(a.x, b.x) * w
                    val top = targetRect.top + min(a.y, b.y) * h
                    val width = abs(b.x - a.x) * w
                    val height = abs(b.y - a.y) * h
                    drawRoundRect(
                        color = strokeColor.copy(alpha = stroke.alpha.coerceIn(0.1f, 1f)),
                        topLeft = Offset(left, top),
                        size = Size(width, height),
                        cornerRadius = CornerRadius(baseW * 1.4f, baseW * 1.4f),
                        style = Stroke(width = baseW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                ImageBrushType.CIRCLE -> {
                    val a = stroke.points.first()
                    val b = stroke.points.last()
                    val left = targetRect.left + min(a.x, b.x) * w
                    val top = targetRect.top + min(a.y, b.y) * h
                    val width = abs(b.x - a.x) * w
                    val height = abs(b.y - a.y) * h
                    drawOval(
                        color = strokeColor.copy(alpha = stroke.alpha.coerceIn(0.1f, 1f)),
                        topLeft = Offset(left, top),
                        size = Size(width, height),
                        style = Stroke(width = baseW)
                    )
                }
            }
        }
    } finally {
        drawContext.canvas.restore()
    }
}

private fun DrawScope.drawSmoothComposePath(
    points: List<NormalizedPoint>,
    rect: Rect,
    color: Color,
    strokeWidth: Float,
    blendMode: BlendMode = BlendMode.SrcOver
) {
    val w = rect.width
    val h = rect.height
    if (points.size == 1) {
        val pt = points.first()
        drawCircle(
            color = color,
            radius = strokeWidth / 2f,
            center = Offset(rect.left + pt.x * w, rect.top + pt.y * h),
            blendMode = blendMode
        )
        return
    }
    val path = Path()
    val first = points.first()
    path.moveTo(rect.left + first.x * w, rect.top + first.y * h)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val px = rect.left + prev.x * w
        val py = rect.top + prev.y * h
        val mx = rect.left + ((prev.x + curr.x) / 2f) * w
        val my = rect.top + ((prev.y + curr.y) / 2f) * h
        path.quadraticTo(px, py, mx, my)
    }
    val last = points.last()
    path.lineTo(rect.left + last.x * w, rect.top + last.y * h)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        blendMode = blendMode
    )
}

/**
 * Tactile horizontal protractor dial (-45° to +45°) with magnetic 0° snap & haptic ticks.
 * Tap the degree badge to instantly reset straightening to 0°.
 */
@Composable
fun RotationRulerDial(
    degrees: Float,
    accent: Color,
    onDegreesChangeLive: (Float) -> Unit,
    onDegreesCommit: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val currentDeg by rememberUpdatedState(degrees)
    val onLive by rememberUpdatedState(onDegreesChangeLive)
    val onCommit by rememberUpdatedState(onDegreesCommit)
    var lastHapticStep by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Fein drehen (Ziehen)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (abs(degrees) > 0.05f) accent.copy(alpha = 0.22f) else Color(0xFF171E30),
                border = BorderStroke(
                    1.dp,
                    if (abs(degrees) > 0.05f) accent else Color.White.copy(alpha = 0.12f)
                ),
                modifier = Modifier
                    .clickable {
                        if (abs(degrees) > 0.05f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDegreesCommit(0f)
                        }
                    }
                    .testTag("image_fine_rotation_reset")
            ) {
                val sign = if (degrees > 0.05f) "+" else ""
                Text(
                    text = String.format(Locale.US, "%s%.1f°", sign, degrees),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (abs(degrees) > 0.05f) accent else Color.White,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF101522))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    var working = currentDeg
                    detectHorizontalDragGestures(
                        onDragStart = {
                            working = currentDeg
                            lastHapticStep = (working / 5f).roundToInt().toFloat()
                        },
                        onDragEnd = {
                            val snapped = if (abs(working) < 0.8f) 0f else (working * 2f).roundToInt() / 2f
                            onCommit(snapped)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val pxPerDegree = 6.5f
                            working = (working - dragAmount / pxPerDegree).coerceIn(-45f, 45f)
                            val displayVal = if (abs(working) < 0.7f) 0f else working
                            val step = (displayVal / 5f).roundToInt().toFloat()
                            if (step != lastHapticStep || (displayVal == 0f && abs(currentDeg) >= 0.7f)) {
                                lastHapticStep = step
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onLive(displayVal)
                        }
                    )
                }
                .testTag("image_fine_rotation_dial")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val pxPerDeg = 6.5.dp.toPx()

                for (deg in -45..45) {
                    val x = cx + (deg - degrees) * pxPerDeg
                    if (x < 6.dp.toPx() || x > size.width - 6.dp.toPx()) continue
                    val distRatio = (1f - (abs(x - cx) / (size.width * 0.52f))).coerceIn(0.15f, 1f)
                    val isZero = deg == 0
                    val isMajor = deg % 15 == 0
                    val isMid = deg % 5 == 0
                    val tickH = when {
                        isZero -> 22.dp.toPx()
                        isMajor -> 17.dp.toPx()
                        isMid -> 12.dp.toPx()
                        else -> 7.dp.toPx()
                    }
                    val tickCol = when {
                        isZero -> accent.copy(alpha = 0.95f * distRatio)
                        isMajor -> Color.White.copy(alpha = 0.85f * distRatio)
                        isMid -> Color.White.copy(alpha = 0.50f * distRatio)
                        else -> Color.White.copy(alpha = 0.24f * distRatio)
                    }
                    drawLine(
                        color = tickCol,
                        start = Offset(x, cy - tickH / 2f),
                        end = Offset(x, cy + tickH / 2f),
                        strokeWidth = if (isZero || isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Fixed glowing center needle
                drawLine(
                    color = accent,
                    start = Offset(cx, 3.dp.toPx()),
                    end = Offset(cx, size.height - 3.dp.toPx()),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun fitRectInBounds(
    boundsW: Float,
    boundsH: Float,
    aspect: Float,
    marginPx: Float
): Rect {
    val availW = (boundsW - marginPx * 2f).coerceAtLeast(24f)
    val availH = (boundsH - marginPx * 2f).coerceAtLeast(24f)
    val safeAspect = aspect.coerceAtLeast(0.05f)
    val (w, h) = if (availW / availH > safeAspect) {
        (availH * safeAspect) to availH
    } else {
        availW to (availW / safeAspect)
    }
    val left = (boundsW - w) / 2f
    val top = (boundsH - h) / 2f
    return Rect(left, top, left + w, top + h)
}

private fun normalizedToPixelRect(norm: NormalizedCropRect, imgRect: Rect): Rect = Rect(
    left = imgRect.left + norm.left * imgRect.width,
    top = imgRect.top + norm.top * imgRect.height,
    right = imgRect.left + norm.right * imgRect.width,
    bottom = imgRect.top + norm.bottom * imgRect.height
)

private fun hitTestCropHandle(pos: Offset, cropPx: Rect, hitRadiusPx: Float): CropDragHandle {
    fun near(target: Offset): Boolean = hypot(pos.x - target.x, pos.y - target.y) <= hitRadiusPx
    return when {
        near(cropPx.topLeft) -> CropDragHandle.TOP_LEFT
        near(cropPx.topRight) -> CropDragHandle.TOP_RIGHT
        near(cropPx.bottomLeft) -> CropDragHandle.BOTTOM_LEFT
        near(cropPx.bottomRight) -> CropDragHandle.BOTTOM_RIGHT
        abs(pos.y - cropPx.top) <= hitRadiusPx * 0.72f && pos.x in cropPx.left..cropPx.right -> CropDragHandle.TOP
        abs(pos.y - cropPx.bottom) <= hitRadiusPx * 0.72f && pos.x in cropPx.left..cropPx.right -> CropDragHandle.BOTTOM
        abs(pos.x - cropPx.left) <= hitRadiusPx * 0.72f && pos.y in cropPx.top..cropPx.bottom -> CropDragHandle.LEFT
        abs(pos.x - cropPx.right) <= hitRadiusPx * 0.72f && pos.y in cropPx.top..cropPx.bottom -> CropDragHandle.RIGHT
        cropPx.contains(pos) -> CropDragHandle.MOVE_INSIDE
        else -> CropDragHandle.NONE
    }
}

private fun updateCropRectByHandle(
    current: NormalizedCropRect,
    handle: CropDragHandle,
    dxNorm: Float,
    dyNorm: Float,
    imageAspect: Float,
    lockedAspect: Float?
): NormalizedCropRect {
    val minSpan = 0.14f
    if (handle == CropDragHandle.MOVE_INSIDE) {
        val w = current.width
        val h = current.height
        val newL = (current.left + dxNorm).coerceIn(0f, 1f - w)
        val newT = (current.top + dyNorm).coerceIn(0f, 1f - h)
        return NormalizedCropRect(newL, newT, newL + w, newT + h)
    }

    var l = current.left
    var t = current.top
    var r = current.right
    var b = current.bottom

    when (handle) {
        CropDragHandle.TOP_LEFT -> { l += dxNorm; t += dyNorm }
        CropDragHandle.TOP_RIGHT -> { r += dxNorm; t += dyNorm }
        CropDragHandle.BOTTOM_LEFT -> { l += dxNorm; b += dyNorm }
        CropDragHandle.BOTTOM_RIGHT -> { r += dxNorm; b += dyNorm }
        CropDragHandle.TOP -> { t += dyNorm }
        CropDragHandle.BOTTOM -> { b += dyNorm }
        CropDragHandle.LEFT -> { l += dxNorm }
        CropDragHandle.RIGHT -> { r += dxNorm }
        else -> Unit
    }

    if (lockedAspect == null) {
        l = l.coerceIn(0f, r - minSpan)
        r = r.coerceIn(l + minSpan, 1f)
        t = t.coerceIn(0f, b - minSpan)
        b = b.coerceIn(t + minSpan, 1f)
        return NormalizedCropRect(l, t, r, b)
    }

    // Locked aspect ratio: (widthNorm * imageAspect) / heightNorm == lockedAspect
    // => heightNorm = widthNorm * (imageAspect / lockedAspect)
    val k = (imageAspect / lockedAspect).coerceAtLeast(0.05f)

    fun fitFromAnchor(anchorLeft: Boolean, anchorTop: Boolean, targetW: Float): NormalizedCropRect {
        val maxW = if (anchorLeft) (1f - current.left) else current.right
        val maxH = if (anchorTop) (1f - current.top) else current.bottom
        val maxWByH = maxH / k
        val safeW = targetW.coerceIn(minSpan, min(maxW, maxWByH).coerceAtLeast(minSpan))
        val safeH = (safeW * k).coerceIn(minSpan, maxH)
        val finalW = (safeH / k).coerceIn(minSpan, maxW)
        return NormalizedCropRect(
            left = if (anchorLeft) current.left else current.right - finalW,
            top = if (anchorTop) current.top else current.bottom - safeH,
            right = if (anchorLeft) current.left + finalW else current.right,
            bottom = if (anchorTop) current.top + safeH else current.bottom
        ).clamped(minSpan)
    }

    return when (handle) {
        CropDragHandle.BOTTOM_RIGHT -> fitFromAnchor(anchorLeft = true, anchorTop = true, targetW = r - current.left)
        CropDragHandle.BOTTOM_LEFT -> fitFromAnchor(anchorLeft = false, anchorTop = true, targetW = current.right - l)
        CropDragHandle.TOP_RIGHT -> fitFromAnchor(anchorLeft = true, anchorTop = false, targetW = r - current.left)
        CropDragHandle.TOP_LEFT -> fitFromAnchor(anchorLeft = false, anchorTop = false, targetW = current.right - l)
        CropDragHandle.RIGHT -> fitFromAnchor(anchorLeft = true, anchorTop = true, targetW = r - current.left)
        CropDragHandle.LEFT -> fitFromAnchor(anchorLeft = false, anchorTop = true, targetW = current.right - l)
        CropDragHandle.BOTTOM -> fitFromAnchor(anchorLeft = true, anchorTop = true, targetW = (b - current.top) / k)
        CropDragHandle.TOP -> fitFromAnchor(anchorLeft = true, anchorTop = false, targetW = (current.bottom - t) / k)
        else -> current
    }
}

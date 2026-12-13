package com.example.data

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class CadPhotoTraceResult(
    val shape: CadShapeItem,
    val pointCount: Int,
    val widthMm: Float,
    val heightMm: Float
)

/**
 * Ultra-Lightweight On-Demand Photo-to-3D Contour Tracer & DIN 3-View Technical PDF Blueprint Generator.
 * Strict RAM Discipline:
 * - Photo tracer downsamples every image to <= 256 px (~256 KB transient RAM) and calls bitmap.recycle() immediately.
 * - PDF Blueprint draws vector paths directly into Android's native PdfDocument and closes immediately in finally.
 */
object CadPhotoTraceAndBlueprintEngine {

    // =========================================================================
    // 1. PHOTO / SKETCH -> 3D CAD CONTOUR TRACER (LOW-RAM STREAMING)
    // =========================================================================

    fun tracePhotoUriToCadShape(
        context: Context,
        uri: Uri,
        targetWidthMm: Float = 60f,
        extrudeDepthMm: Float = 8f,
        invertBrightness: Boolean = false,
        thresholdBias: Float = 0f,
        label: String = "Foto-Scan 3D"
    ): CadPhotoTraceResult? {
        // Step 1: Read bounds only (0 pixel RAM)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 4 || srcH <= 4) return null

        // Step 2: Aggressive downsampling so working bitmap never exceeds ~256px edge (~256 KB!)
        var sample = 1
        while (max(srcW / sample, srcH / sample) > 256) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val w = bmp.width
        val h = bmp.height
        val luma = IntArray(w * h)
        var sumLuma = 0L
        try {
            val row = IntArray(w)
            for (y in 0 until h) {
                bmp.getPixels(row, 0, w, 0, y, w, 1)
                val rowOff = y * w
                for (x in 0 until w) {
                    val px = row[x]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    val yVal = (r * 77 + g * 150 + b * 29) shr 8
                    luma[rowOff + x] = yVal
                    sumLuma += yVal
                }
            }
        } finally {
            // Immediately release native bitmap memory!
            runCatching { if (!bmp.isRecycled) bmp.recycle() }
        }

        // Step 3: Adaptive threshold (mean + bias) -> compact binary foreground mask
        val meanLuma = (sumLuma / (w * h).coerceAtLeast(1)).toInt()
        val threshold = (meanLuma + (thresholdBias * 90f).toInt()).coerceIn(24, 232)
        val mask = BooleanArray(w * h)
        var fgCount = 0
        for (i in luma.indices) {
            val isFg = if (invertBrightness) luma[i] >= threshold else luma[i] < threshold
            mask[i] = isFg
            if (isFg) fgCount++
        }
        // Auto-flip if foreground accidentally covers > 88% (background selected)
        if (fgCount > (w * h * 0.88f).toInt()) {
            for (i in mask.indices) mask[i] = !mask[i]
        }

        // Step 4: Find start foreground pixel near center/top and run Moore-Neighbor contour walk
        var startX = -1
        var startY = -1
        outer@ for (y in 1 until h - 1) {
            val rowOff = y * w
            for (x in 1 until w - 1) {
                if (mask[rowOff + x] && !mask[rowOff + x - 1]) {
                    startX = x
                    startY = y
                    break@outer
                }
            }
        }
        if (startX < 0) return null

        val rawContour = traceMooreContour(mask, w, h, startX, startY)
        if (rawContour.size < 6) return null

        // Step 5: Ramer-Douglas-Peucker simplification -> crisp CAD polygon (max 44 vertices)
        val eps = (max(w, h) * 0.014f).coerceAtLeast(1.2f)
        var simplified = rdpSimplify(rawContour, eps)
        if (simplified.size > 44) {
            val step = (simplified.size / 40).coerceAtLeast(2)
            simplified = simplified.filterIndexed { idx, _ -> idx % step == 0 }
        }
        if (simplified.size < 3) return null

        // Step 6: Calibrate cleanly to exact targetWidthMm (0.01 mm precision)
        val minX = simplified.minOf { it.x }
        val maxX = simplified.maxOf { it.x }
        val minY = simplified.minOf { it.y }
        val maxY = simplified.maxOf { it.y }
        val rawW = (maxX - minX).coerceAtLeast(1f)
        val rawH = (maxY - minY).coerceAtLeast(1f)
        val mmPerPx = targetWidthMm.coerceIn(5f, 240f) / rawW
        val outW = CadShapeEngine.roundHundredth(rawW * mmPerPx)
        val outH = CadShapeEngine.roundHundredth((rawH * mmPerPx).coerceIn(2f, 240f))
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f

        val localPts = simplified.map { p ->
            CadPoint2D(
                CadShapeEngine.roundHundredth((p.x - cx) * mmPerPx),
                CadShapeEngine.roundHundredth((p.y - cy) * mmPerPx)
            )
        }
        val shape = CadShapeItem(
            type = CadShapeType.CUSTOM_SKETCH,
            label = label,
            xMm = 0f,
            yMm = 0f,
            zOffsetMm = 0f,
            widthMm = outW,
            heightMm = outH,
            depthMm = CadShapeEngine.roundHundredth(extrudeDepthMm.coerceIn(0.5f, 120f)),
            extruded = true,
            customPoints = localPts,
            colorHex = 0xFF38BDF8L
        )
        return CadPhotoTraceResult(shape = shape, pointCount = localPts.size, widthMm = outW, heightMm = outH)
    }

    private fun traceMooreContour(mask: BooleanArray, w: Int, h: Int, sx: Int, sy: Int): List<CadPoint2D> {
        val dx = intArrayOf(1, 1, 0, -1, -1, -1, 0, 1)
        val dy = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
        val pts = ArrayList<CadPoint2D>(256)
        var cx = sx
        var cy = sy
        var backDir = 4 // came from left
        val maxSteps = (w + h) * 6
        for (step in 0 until maxSteps) {
            pts.add(CadPoint2D(cx.toFloat(), cy.toFloat()))
            var found = false
            val startCheck = (backDir + 1) % 8
            for (k in 0 until 8) {
                val dir = (startCheck + k) % 8
                val nx = cx + dx[dir]
                val ny = cy + dy[dir]
                if (nx in 1 until (w - 1) && ny in 1 until (h - 1) && mask[ny * w + nx]) {
                    cx = nx
                    cy = ny
                    backDir = (dir + 4) % 8
                    found = true
                    break
                }
            }
            if (!found || (cx == sx && cy == sy && step > 4)) break
        }
        return pts
    }

    private fun rdpSimplify(pts: List<CadPoint2D>, epsilon: Float): List<CadPoint2D> {
        if (pts.size <= 3) return pts
        var maxDist = 0f
        var index = 0
        val first = pts.first()
        val last = pts.last()
        for (i in 1 until pts.lastIndex) {
            val d = pointToSegmentDist(pts[i], first, last)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdpSimplify(pts.subList(0, index + 1), epsilon)
            val right = rdpSimplify(pts.subList(index, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(first, last)
        }
    }

    private fun pointToSegmentDist(p: CadPoint2D, a: CadPoint2D, b: CadPoint2D): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val px = a.x + t * dx
        val py = a.y + t * dy
        return hypot((p.x - px).toDouble(), (p.y - py).toDouble()).toFloat()
    }

    // =========================================================================
    // 2. DIN 3-VIEW TECHNICAL WORKSHOP PDF BLUEPRINT GENERATOR
    // =========================================================================

    fun exportTechnicalBlueprintPdf(
        workspaceRoot: File,
        project: CadProject,
        shapes: List<CadShapeItem>,
        material: CadShapeEngine.CadMaterial,
        unitSymbol: String = "mm"
    ): File {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(842, 595, 1).create() // A4 Landscape
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        try {
            val metrics = CadShapeEngine.calculateMetrics(project.copy(shapes = shapes))
            val printEst = CadShapeEngine.estimatePrintTimeAndCost(
                volumeCm3 = metrics.volumeCm3.toFloat(),
                material = material,
                layerHeightMm = 0.20f,
                infillPercent = 20
            )

            // Crisp blueprint sheet background & DIN frame
            canvas.drawColor(AndroidColor.WHITE)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(15, 23, 42)
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
            }
            val thinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(148, 163, 184)
                style = Paint.Style.STROKE
                strokeWidth = 0.7f
            }
            val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(2, 132, 199)
                style = Paint.Style.STROKE
                strokeWidth = 1.0f
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(15, 23, 42)
                textSize = 10f
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(15, 23, 42)
                textSize = 14f
                isFakeBoldText = true
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(51, 65, 85)
                textSize = 9.5f
                isFakeBoldText = true
            }

            // Outer DIN frame & 4 quadrants
            canvas.drawRect(20f, 20f, 822f, 575f, borderPaint)
            val topBox = RectF(28f, 28f, 430f, 300f)
            val frontBox = RectF(28f, 308f, 280f, 565f)
            val sideBox = RectF(288f, 308f, 520f, 565f)
            val isoBox = RectF(438f, 28f, 814f, 350f)
            val bomBox = RectF(528f, 358f, 814f, 565f)

            listOf(topBox, frontBox, sideBox, isoBox, bomBox).forEach { canvas.drawRect(it, thinPaint) }
            canvas.drawText("DRAUFSICHT (XY)", topBox.left + 8f, topBox.top + 15f, labelPaint)
            canvas.drawText("FRONTANSICHT (XZ)", frontBox.left + 8f, frontBox.top + 15f, labelPaint)
            canvas.drawText("SEITENANSICHT (YZ)", sideBox.left + 8f, sideBox.top + 15f, labelPaint)
            canvas.drawText("3D-ISOMETRIE", isoBox.left + 8f, isoBox.top + 15f, labelPaint)

            // Collect 3D bounding box of all shapes
            val allPts3D = shapes.flatMap { sh ->
                if (CadShapeEngine.hasFreeform3DTransform(sh)) {
                    CadShapeEngine.buildWorldRings3D(sh, 18).flatMap { it.vertices }
                } else {
                    CadShapeEngine.buildExtrusionSlices(sh, 18).flatMap { sl ->
                        sl.worldPolygon.map { p -> CadPoint3D(p.x, p.y, sl.zMm) }
                    }
                }
            }
            val minX = allPts3D.minOfOrNull { it.x } ?: -30f
            val maxX = allPts3D.maxOfOrNull { it.x } ?: 30f
            val minY = allPts3D.minOfOrNull { it.y } ?: -30f
            val maxY = allPts3D.maxOfOrNull { it.y } ?: 30f
            val minZ = allPts3D.minOfOrNull { it.z } ?: 0f
            val maxZ = allPts3D.maxOfOrNull { it.z } ?: 20f
            val spanX = (maxX - minX).coerceAtLeast(10f)
            val spanY = (maxY - minY).coerceAtLeast(10f)
            val spanZ = (maxZ - minZ).coerceAtLeast(10f)
            val midX = (minX + maxX) * 0.5f
            val midY = (minY + maxY) * 0.5f
            val midZ = (minZ + maxZ) * 0.5f

            val geoStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(15, 23, 42)
                style = Paint.Style.STROKE
                strokeWidth = 1.25f
            }
            val geoFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(28, 14, 165, 233)
                style = Paint.Style.FILL
            }

            // 1) Top View (XY)
            val topScale = min((topBox.width() - 56f) / spanX, (topBox.height() - 62f) / spanY)
            drawProjectedShapesOnPdf(canvas, shapes, topBox.centerX(), topBox.centerY() + 6f, topScale, geoFill, geoStroke) { p ->
                (p.x - midX) to (p.y - midY)
            }
            // Width dimension line
            val topYDim = topBox.bottom - 14f
            canvas.drawLine(topBox.centerX() - spanX * 0.5f * topScale, topYDim, topBox.centerX() + spanX * 0.5f * topScale, topYDim, dimPaint)
            canvas.drawText("B = ${CadShapeEngine.formatMm(spanX)} $unitSymbol · T = ${CadShapeEngine.formatMm(spanY)} $unitSymbol", topBox.left + 10f, topYDim - 4f, textPaint)

            // 2) Front View (XZ)
            val frontScale = min((frontBox.width() - 48f) / spanX, (frontBox.height() - 60f) / spanZ)
            drawProjectedShapesOnPdf(canvas, shapes, frontBox.centerX(), frontBox.centerY() + 8f, frontScale, geoFill, geoStroke) { p ->
                (p.x - midX) to -(p.z - midZ)
            }
            canvas.drawText("H = ${CadShapeEngine.formatMm(spanZ)} $unitSymbol", frontBox.left + 10f, frontBox.bottom - 12f, textPaint)

            // 3) Side View (YZ)
            val sideScale = min((sideBox.width() - 48f) / spanY, (sideBox.height() - 60f) / spanZ)
            drawProjectedShapesOnPdf(canvas, shapes, sideBox.centerX(), sideBox.centerY() + 8f, sideScale, geoFill, geoStroke) { p ->
                (p.y - midY) to -(p.z - midZ)
            }

            // 4) Isometric 3D View
            val isoSpan = hypot(spanX.toDouble(), spanY.toDouble()).toFloat().coerceAtLeast(spanZ)
            val isoScale = min((isoBox.width() - 64f) / isoSpan, (isoBox.height() - 64f) / (isoSpan * 0.85f))
            val cyaw = cos(Math.toRadians(36.0)).toFloat()
            val syaw = sin(Math.toRadians(36.0)).toFloat()
            val cpitch = cos(Math.toRadians(30.0)).toFloat()
            val spitch = sin(Math.toRadians(30.0)).toFloat()
            drawProjectedShapesOnPdf(canvas, shapes, isoBox.centerX(), isoBox.centerY() + 14f, isoScale, geoFill, geoStroke) { p ->
                val dx = p.x - midX
                val dy = p.y - midY
                val dz = p.z - midZ
                val rx = dx * cyaw - dy * syaw
                val ry = dx * syaw + dy * cyaw
                rx to (ry * spitch - dz * cpitch)
            }

            // 5) Title Block & BOM Table (DIN Schriftfeld)
            var ty = bomBox.top + 18f
            canvas.drawText(project.name.take(26), bomBox.left + 10f, ty, titlePaint)
            ty += 15f
            val dateStr = SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date())
            canvas.drawText("Datum: $dateStr · Teile: ${shapes.size} · Material: ${material.label}", bomBox.left + 10f, ty, textPaint)
            ty += 14f
            canvas.drawText(
                String.format(
                    Locale.GERMANY,
                    "Maße: %.1f × %.1f × %.1f %s · Vol: %.1f cm³",
                    metrics.boundingWidthMm, metrics.boundingHeightMm, metrics.maxDepthMm, unitSymbol, metrics.volumeCm3
                ),
                bomBox.left + 10f, ty, textPaint
            )
            ty += 14f
            canvas.drawText(
                String.format(
                    Locale.GERMANY,
                    "Gewicht: %.1f g · Druckzeit: ~%d min · Kosten: %.2f €",
                    printEst.effectiveWeightGrams, printEst.printMinutes, printEst.estimatedCostEur
                ),
                bomBox.left + 10f, ty, textPaint
            )
            ty += 10f
            canvas.drawLine(bomBox.left + 6f, ty, bomBox.right - 6f, ty, borderPaint)
            ty += 14f
            canvas.drawText("STÜCKLISTE (BOM):", bomBox.left + 10f, ty, labelPaint)
            ty += 13f
            shapes.take(7).forEachIndexed { idx, sh ->
                val line = "${idx + 1}. ${sh.label.take(18)}  (${CadShapeEngine.formatMm(sh.widthMm)}×${CadShapeEngine.formatMm(sh.heightMm)}×${CadShapeEngine.formatMm(sh.depthMm)} $unitSymbol)"
                canvas.drawText(line, bomBox.left + 10f, ty, textPaint)
                ty += 12.5f
            }
            if (shapes.size > 7) {
                canvas.drawText("… +${shapes.size - 7} weitere Bauteile", bomBox.left + 10f, ty, textPaint)
            }

            pdf.finishPage(page)
            val safeName = project.name.trim().replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]+"), "_").ifBlank { "Bauplan" }
            val outFile = File(CadShapeEngine.cadDir(workspaceRoot), "${safeName}_Bauplan.pdf")
            FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
            return outFile
        } finally {
            pdf.close()
        }
    }

    private fun drawProjectedShapesOnPdf(
        canvas: Canvas,
        shapes: List<CadShapeItem>,
        cx: Float,
        cy: Float,
        scale: Float,
        fillPaint: Paint,
        strokePaint: Paint,
        project: (CadPoint3D) -> Pair<Float, Float>
    ) {
        val path = Path()
        shapes.forEach { sh ->
            if (sh.customMeshTriangles.isNotEmpty()) {
                val tris = CadShapeEngine.buildWorldTriangles3D(sh)
                tris.forEach { t ->
                    val a = project(CadPoint3D(t.ax, t.ay, t.az))
                    val b = project(CadPoint3D(t.bx, t.by, t.bz))
                    val c = project(CadPoint3D(t.cx, t.cy, t.cz))
                    path.reset()
                    path.moveTo(cx + a.first * scale, cy + a.second * scale)
                    path.lineTo(cx + b.first * scale, cy + b.second * scale)
                    path.lineTo(cx + c.first * scale, cy + c.second * scale)
                    path.close()
                    canvas.drawPath(path, fillPaint)
                    canvas.drawPath(path, strokePaint)
                }
                return@forEach
            }
            val rings = if (CadShapeEngine.hasFreeform3DTransform(sh)) {
                CadShapeEngine.buildWorldRings3D(sh, 16)
            } else {
                CadShapeEngine.buildExtrusionSlices(sh, 16).map { sl ->
                    CadRing3D(sl.worldPolygon.map { p -> CadPoint3D(p.x, p.y, sl.zMm) })
                }
            }
            if (rings.isEmpty()) return@forEach
            listOf(rings.first(), rings.last()).distinct().forEach { r ->
                if (r.vertices.size < 3) return@forEach
                path.reset()
                r.vertices.forEachIndexed { i, pt ->
                    val (px, py) = project(pt)
                    if (i == 0) path.moveTo(cx + px * scale, cy + py * scale)
                    else path.lineTo(cx + px * scale, cy + py * scale)
                }
                path.close()
                if (sh.type != CadShapeType.HOLE && !sh.isBooleanCut) canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
            }
            if (rings.size >= 2) {
                val r0 = rings.first().vertices
                val r1 = rings.last().vertices
                val n = min(r0.size, r1.size)
                val step = (n / 6).coerceAtLeast(1)
                for (i in 0 until n step step) {
                    val a = project(r0[i])
                    val b = project(r1[i])
                    canvas.drawLine(cx + a.first * scale, cy + a.second * scale, cx + b.first * scale, cy + b.second * scale, strokePaint)
                }
            }
        }
    }
}

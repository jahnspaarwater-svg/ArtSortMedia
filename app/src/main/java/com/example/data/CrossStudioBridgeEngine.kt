package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class QrReliefExportResult(
    val stlFile: File,
    val triangleCount: Int,
    val plateWidthMm: Float,
    val totalHeightMm: Float
)

data class CadBomPartRow(
    val index: Int,
    val label: String,
    val typeLabel: String,
    val widthMm: Float,
    val heightMm: Float,
    val depthMm: Float,
    val volumeCm3: Double,
    val weightGrams: Double,
    val thinWallWarning: Boolean
)

data class CadBomExportResult(
    val markdownFile: File,
    val pdfFile: File,
    val totalParts: Int,
    val totalVolumeCm3: Double,
    val totalWeightGrams: Double,
    val estimatedCostEur: Double,
    val thinWallCount: Int
)

/**
 * Cross-Studio Bridges connecting SwipeDeck's creative engines:
 * 1. Infinity Canvas freehand strokes -> smoothed 0.01 mm 3D-CAD extruded shapes
 * 2. QR-Code Studio matrix -> 3D-printable Binary STL Relief / Keychain Tag
 * 3. 3D-CAD Project -> Complete BOM (Stückliste) as Markdown + print-ready PDF datasheet with 3D preview
 */
object CrossStudioBridgeEngine {

    // =========================================================================
    // 1. INFINITY CANVAS -> 3D-CAD EXTRUSION BRIDGE
    // =========================================================================

    fun infinityNodeToCadShapes(
        node: InfinityCanvasNode,
        targetMaxSpanMm: Float = 80.0f,
        extrudeDepthMm: Float = 8.0f
    ): List<CadShapeItem> {
        val validStrokes = node.strokes.filter { it.points.size >= 2 }.takeLast(18)
        if (validStrokes.isEmpty()) return emptyList()

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        validStrokes.forEach { stroke ->
            stroke.points.forEach { p ->
                if (p.x < minX) minX = p.x
                if (p.x > maxX) maxX = p.x
                if (p.y < minY) minY = p.y
                if (p.y > maxY) maxY = p.y
            }
        }
        val spanUnits = max(maxX - minX, maxY - minY).coerceAtLeast(10f)
        val centerUnitX = (minX + maxX) * 0.5f
        val centerUnitY = (minY + maxY) * 0.5f
        val scaleMmPerUnit = targetMaxSpanMm / spanUnits

        val results = mutableListOf<CadShapeItem>()
        validStrokes.forEachIndexed { idx, stroke ->
            val simplified = douglasPeucker(stroke.points, epsilon = (spanUnits * 0.018f).coerceIn(6f, 28f))
            if (simplified.size < 2) return@forEachIndexed

            val mmPoints = simplified.map { p ->
                CadPoint2D(
                    x = CadShapeEngine.roundHundredth((p.x - centerUnitX) * scaleMmPerUnit),
                    y = CadShapeEngine.roundHundredth((p.y - centerUnitY) * scaleMmPerUnit)
                )
            }

            // Detect closed loop vs open curve ribbon
            val closedDist = hypot(
                (mmPoints.first().x - mmPoints.last().x).toDouble(),
                (mmPoints.first().y - mmPoints.last().y).toDouble()
            ).toFloat()
            val strokeRibbonMm = CadShapeEngine.roundHundredth((stroke.widthUnits * scaleMmPerUnit).coerceIn(1.6f, 8.0f))

            val polygonWorld: List<CadPoint2D> = if (mmPoints.size >= 3 && closedDist <= max(strokeRibbonMm * 3.0f, 10f)) {
                val base = if (closedDist < 0.5f && mmPoints.size > 3) mmPoints.dropLast(1) else mmPoints
                downsamplePoints(base, maxPoints = 28)
            } else {
                buildRibbonPolygon(downsamplePoints(mmPoints, maxPoints = 16), halfWidthMm = strokeRibbonMm * 0.5f)
            }

            if (polygonWorld.size < 3) return@forEachIndexed

            val pMinX = polygonWorld.minOf { it.x }
            val pMaxX = polygonWorld.maxOf { it.x }
            val pMinY = polygonWorld.minOf { it.y }
            val pMaxY = polygonWorld.maxOf { it.y }
            val cx = CadShapeEngine.roundHundredth((pMinX + pMaxX) * 0.5f)
            val cy = CadShapeEngine.roundHundredth((pMinY + pMaxY) * 0.5f)
            val w = CadShapeEngine.roundHundredth((pMaxX - pMinX).coerceAtLeast(2.0f))
            val h = CadShapeEngine.roundHundredth((pMaxY - pMinY).coerceAtLeast(2.0f))

            val localPts = polygonWorld.map { pt ->
                CadPoint2D(
                    x = CadShapeEngine.roundHundredth(pt.x - cx),
                    y = CadShapeEngine.roundHundredth(pt.y - cy)
                )
            }

            results += CadShapeItem(
                type = CadShapeType.CUSTOM_SKETCH,
                label = "Skizze ${idx + 1}",
                xMm = cx,
                yMm = cy,
                zOffsetMm = 0f,
                widthMm = w,
                heightMm = h,
                depthMm = CadShapeEngine.roundHundredth(extrudeDepthMm),
                extruded = true,
                customPoints = localPts,
                colorHex = stroke.colorHex
            )
        }
        return results
    }

    private fun douglasPeucker(points: List<InfinityPoint>, epsilon: Float): List<InfinityPoint> {
        if (points.size <= 2) return points
        var maxDist = 0f
        var maxIdx = 0
        val start = points.first()
        val end = points.last()
        for (i in 1 until points.lastIndex) {
            val d = pointToSegmentDistance(points[i], start, end)
            if (d > maxDist) {
                maxDist = d
                maxIdx = i
            }
        }
        return if (maxDist > epsilon) {
            val left = douglasPeucker(points.subList(0, maxIdx + 1), epsilon)
            val right = douglasPeucker(points.subList(maxIdx, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun pointToSegmentDistance(p: InfinityPoint, a: InfinityPoint, b: InfinityPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + t * dx
        val projY = a.y + t * dy
        return hypot((p.x - projX).toDouble(), (p.y - projY).toDouble()).toFloat()
    }

    private fun downsamplePoints(pts: List<CadPoint2D>, maxPoints: Int): List<CadPoint2D> {
        if (pts.size <= maxPoints) return pts
        val step = (pts.size - 1).toFloat() / (maxPoints - 1).coerceAtLeast(1)
        return List(maxPoints) { i -> pts[(i * step).toInt().coerceIn(0, pts.lastIndex)] }
    }

    private fun buildRibbonPolygon(spine: List<CadPoint2D>, halfWidthMm: Float): List<CadPoint2D> {
        if (spine.size < 2) return emptyList()
        val leftSide = ArrayList<CadPoint2D>(spine.size)
        val rightSide = ArrayList<CadPoint2D>(spine.size)
        for (i in spine.indices) {
            val prev = spine[(i - 1).coerceAtLeast(0)]
            val next = spine[(i + 1).coerceAtMost(spine.lastIndex)]
            val tx = next.x - prev.x
            val ty = next.y - prev.y
            val len = hypot(tx.toDouble(), ty.toDouble()).toFloat().coerceAtLeast(0.001f)
            val nx = -ty / len
            val ny = tx / len
            leftSide += CadPoint2D(
                CadShapeEngine.roundHundredth(spine[i].x + nx * halfWidthMm),
                CadShapeEngine.roundHundredth(spine[i].y + ny * halfWidthMm)
            )
            rightSide += CadPoint2D(
                CadShapeEngine.roundHundredth(spine[i].x - nx * halfWidthMm),
                CadShapeEngine.roundHundredth(spine[i].y - ny * halfWidthMm)
            )
        }
        return leftSide + rightSide.reversed()
    }

    // =========================================================================
    // 2. QR-CODE MATRIX -> 3D-PRINTABLE BINARY STL RELIEF / KEYCHAIN TAG
    // =========================================================================

    fun exportQrReliefStl(
        qrMatrix: QrMatrix,
        label: String,
        outDir: File,
        plateSizeMm: Float = 54.0f,
        baseThicknessMm: Float = 2.40f,
        reliefHeightMm: Float = 0.80f,
        addKeychainTab: Boolean = true
    ): QrReliefExportResult {
        if (!outDir.exists()) outDir.mkdirs()
        val safeBase = label.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "QR_Relief" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(outDir, "${safeBase}_3D_${stamp}.stl")

        val safePlate = CadShapeEngine.roundHundredth(plateSizeMm.coerceIn(24f, 180f))
        val safeBaseZ = CadShapeEngine.roundHundredth(baseThicknessMm.coerceIn(0.8f, 10f))
        val safeReliefZ = CadShapeEngine.roundHundredth(reliefHeightMm.coerceIn(0.4f, 4f))
        val totalZ = CadShapeEngine.roundHundredth(safeBaseZ + safeReliefZ)

        val marginMm = CadShapeEngine.roundHundredth(safePlate * 0.08f)
        val qrAreaMm = safePlate - marginMm * 2f
        val cellMm = qrAreaMm / qrMatrix.size.toFloat()
        val halfPlate = safePlate * 0.5f

        val boxes = ArrayList<FloatArray>(qrMatrix.size * 12)
        // Base plate box: [x0, y0, z0, x1, y1, z1]
        boxes += floatArrayOf(-halfPlate, -halfPlate, 0f, halfPlate, halfPlate, safeBaseZ)

        // Optional slim frame border around plate (0.8mm wide, half relief height)
        val borderW = CadShapeEngine.roundHundredth((marginMm * 0.35f).coerceIn(0.8f, 2.2f))
        val frameZ = CadShapeEngine.roundHundredth(safeBaseZ + safeReliefZ * 0.65f)
        boxes += floatArrayOf(-halfPlate, -halfPlate, safeBaseZ, halfPlate, -halfPlate + borderW, frameZ)
        boxes += floatArrayOf(-halfPlate, halfPlate - borderW, safeBaseZ, halfPlate, halfPlate, frameZ)
        boxes += floatArrayOf(-halfPlate, -halfPlate + borderW, safeBaseZ, -halfPlate + borderW, halfPlate - borderW, frameZ)
        boxes += floatArrayOf(halfPlate - borderW, -halfPlate + borderW, safeBaseZ, halfPlate, halfPlate - borderW, frameZ)

        // Optional keychain eyelet tab at top edge (4 rectangular bars forming a clean eyelet loop)
        if (addKeychainTab) {
            val tabW = 11.0f
            val tabH = 8.0f
            val wall = 2.4f
            val yStart = halfPlate
            val yEnd = halfPlate + tabH
            boxes += floatArrayOf(-tabW * 0.5f, yStart, 0f, -tabW * 0.5f + wall, yEnd, safeBaseZ)
            boxes += floatArrayOf(tabW * 0.5f - wall, yStart, 0f, tabW * 0.5f, yEnd, safeBaseZ)
            boxes += floatArrayOf(-tabW * 0.5f, yEnd - wall, 0f, tabW * 0.5f, yEnd, safeBaseZ)
        }

        // Greedy horizontal run-length merging for dark QR modules -> ultra-lean STL!
        for (r in 0 until qrMatrix.size) {
            var c = 0
            while (c < qrMatrix.size) {
                if (!qrMatrix.modules[r][c]) {
                    c++
                    continue
                }
                val startC = c
                while (c < qrMatrix.size && qrMatrix.modules[r][c]) c++
                val x0 = -halfPlate + marginMm + startC * cellMm
                val x1 = -halfPlate + marginMm + c * cellMm
                // Flip Y so QR reads right-side-up on the top face (looking from +Z)
                val y1 = halfPlate - marginMm - r * cellMm
                val y0 = halfPlate - marginMm - (r + 1) * cellMm
                boxes += floatArrayOf(x0, y0, safeBaseZ, x1, y1, totalZ)
            }
        }

        val triCount = boxes.size * 12
        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
            val header = ByteArray(80)
            val titleBytes = "SwipeDeck QR 3D Relief STL (0.01mm)".toByteArray(Charsets.US_ASCII)
            System.arraycopy(titleBytes, 0, header, 0, min(titleBytes.size, 80))
            bos.write(header)

            val countBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(triCount)
            bos.write(countBuf.array())

            val triBuf = ByteBuffer.allocate(50).order(ByteOrder.LITTLE_ENDIAN)
            fun writeTri(
                nx: Float, ny: Float, nz: Float,
                ax: Float, ay: Float, az: Float,
                bx: Float, by: Float, bz: Float,
                cx: Float, cy: Float, cz: Float
            ) {
                triBuf.clear()
                triBuf.putFloat(nx).putFloat(ny).putFloat(nz)
                triBuf.putFloat(ax).putFloat(ay).putFloat(az)
                triBuf.putFloat(bx).putFloat(by).putFloat(bz)
                triBuf.putFloat(cx).putFloat(cy).putFloat(cz)
                triBuf.putShort(0)
                bos.write(triBuf.array())
            }

            boxes.forEach { b ->
                val x0 = b[0]; val y0 = b[1]; val z0 = b[2]
                val x1 = b[3]; val y1 = b[4]; val z1 = b[5]
                // Top (+Z)
                writeTri(0f, 0f, 1f, x0, y0, z1, x1, y0, z1, x1, y1, z1)
                writeTri(0f, 0f, 1f, x0, y0, z1, x1, y1, z1, x0, y1, z1)
                // Bottom (-Z)
                writeTri(0f, 0f, -1f, x0, y0, z0, x1, y1, z0, x1, y0, z0)
                writeTri(0f, 0f, -1f, x0, y0, z0, x0, y1, z0, x1, y1, z0)
                // Front (-Y)
                writeTri(0f, -1f, 0f, x0, y0, z0, x1, y0, z0, x1, y0, z1)
                writeTri(0f, -1f, 0f, x0, y0, z0, x1, y0, z1, x0, y0, z1)
                // Back (+Y)
                writeTri(0f, 1f, 0f, x0, y1, z0, x1, y1, z1, x1, y1, z0)
                writeTri(0f, 1f, 0f, x0, y1, z0, x0, y1, z1, x1, y1, z1)
                // Left (-X)
                writeTri(-1f, 0f, 0f, x0, y0, z0, x0, y1, z1, x0, y1, z0)
                writeTri(-1f, 0f, 0f, x0, y0, z0, x0, y0, z1, x0, y1, z1)
                // Right (+X)
                writeTri(1f, 0f, 0f, x1, y0, z0, x1, y1, z0, x1, y1, z1)
                writeTri(1f, 0f, 0f, x1, y0, z0, x1, y1, z1, x1, y0, z1)
            }
        }

        return QrReliefExportResult(
            stlFile = outFile,
            triangleCount = triCount,
            plateWidthMm = safePlate,
            totalHeightMm = totalZ
        )
    }

    // =========================================================================
    // 3. CAD BILL OF MATERIALS (BOM / STÜCKLISTE) -> MARKDOWN + PDF + 3D PREVIEW
    // =========================================================================

    fun hasThinWallIssue(shape: CadShapeItem, minWallMm: Float = 0.80f): Boolean {
        if (shape.type == CadShapeType.HOLE) return false
        if (shape.hollow && shape.wallMm < minWallMm) return true
        val minDim = min(shape.widthMm, shape.heightMm)
        if (minDim < minWallMm) return true
        if (shape.extruded && shape.depthMm < minWallMm) return true
        return false
    }

    fun buildCadBomRows(
        shapes: List<CadShapeItem>,
        material: CadShapeEngine.CadMaterial
    ): List<CadBomPartRow> {
        return shapes.mapIndexed { idx, sh ->
            val depth = CadShapeEngine.effectiveExtrudeDepth(sh)
            val areaMm2 = when (sh.type) {
                CadShapeType.CIRCLE, CadShapeType.HOLE -> PI * (sh.widthMm * 0.5) * (sh.heightMm * 0.5)
                CadShapeType.TRIANGLE -> 0.5 * sh.widthMm * sh.heightMm
                CadShapeType.HEXAGON -> 0.6495 * sh.widthMm * sh.heightMm
                CadShapeType.L_BRACKET -> 0.56 * sh.widthMm * sh.heightMm
                else -> (sh.widthMm * sh.heightMm).toDouble()
            }
            val effectiveArea = if (sh.hollow && sh.type != CadShapeType.HOLE) {
                val iw = (sh.widthMm - sh.wallMm * 2f).coerceAtLeast(0f)
                val ih = (sh.heightMm - sh.wallMm * 2f).coerceAtLeast(0f)
                (areaMm2 - iw * ih).coerceAtLeast(areaMm2 * 0.12)
            } else areaMm2
            val signedVolCm3 = ((effectiveArea * depth) / 1000.0).let {
                if (sh.type == CadShapeType.HOLE) -it else it
            }
            val weightG = max(0.0, signedVolCm3) * material.densityGPerCm3
            CadBomPartRow(
                index = idx + 1,
                label = sh.label,
                typeLabel = sh.type.shortLabel,
                widthMm = CadShapeEngine.roundHundredth(sh.widthMm),
                heightMm = CadShapeEngine.roundHundredth(sh.heightMm),
                depthMm = CadShapeEngine.roundHundredth(depth),
                volumeCm3 = signedVolCm3,
                weightGrams = weightG,
                thinWallWarning = hasThinWallIssue(sh)
            )
        }
    }

    fun exportCadBomDocuments(
        project: CadProject,
        shapes: List<CadShapeItem>,
        material: CadShapeEngine.CadMaterial,
        outDir: File
    ): CadBomExportResult {
        if (!outDir.exists()) outDir.mkdirs()
        val safeBase = project.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "CAD_Bauteil" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val mdFile = File(outDir, "${safeBase}_Stueckliste_${stamp}.md")
        val pdfFile = File(outDir, "${safeBase}_Datenblatt_${stamp}.pdf")

        val rows = buildCadBomRows(shapes, material)
        val bbWidth = if (shapes.isEmpty()) 0f else CadShapeEngine.roundHundredth(
            shapes.maxOf { it.xMm + it.widthMm * 0.5f } - shapes.minOf { it.xMm - it.widthMm * 0.5f }
        )
        val bbHeight = if (shapes.isEmpty()) 0f else CadShapeEngine.roundHundredth(
            shapes.maxOf { it.yMm + it.heightMm * 0.5f } - shapes.minOf { it.yMm - it.heightMm * 0.5f }
        )
        val bbDepth = if (shapes.isEmpty()) 0f else CadShapeEngine.roundHundredth(
            shapes.maxOf { it.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(it) }
        )
        val totalVol = rows.sumOf { it.volumeCm3 }.coerceAtLeast(0.0)
        val totalWeight = totalVol * material.densityGPerCm3
        val costEur = CadShapeEngine.estimatePrintTimeAndCost(
            volumeCm3 = totalVol.toFloat(),
            material = material,
            layerHeightMm = 0.20f,
            infillPercent = 20
        ).estimatedCostEur.toDouble()
        val thinWalls = rows.count { it.thinWallWarning }
        val dateStr = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())

        // 1. Write Markdown BOM
        val md = buildString {
            appendLine("# CAD-Stückliste (BOM) — ${project.name}")
            appendLine()
            appendLine("- **Erstellt:** $dateStr")
            appendLine("- **Material:** ${material.label} (${String.format(Locale.GERMANY, "%.2f", material.densityGPerCm3)} g/cm³)")
            appendLine("- **Außenmaße (B × T × H):** ${CadShapeEngine.formatMm(bbWidth)} × ${CadShapeEngine.formatMm(bbHeight)} × ${CadShapeEngine.formatMm(bbDepth)} mm")
            appendLine("- **Netto-Volumen:** ${String.format(Locale.GERMANY, "%.2f", totalVol)} cm³")
            appendLine("- **Geschätztes Gewicht:** ${String.format(Locale.GERMANY, "%.1f", totalWeight)} g (~${String.format(Locale.GERMANY, "%.2f", costEur)} €)")
            appendLine("- **3D-Druck Wandstärken-Check (≥ 0,80 mm):** ${if (thinWalls == 0) "OK (alle Wände druckbar)" else "$thinWalls Warnung(en)"}")
            appendLine()
            appendLine("## Teileliste")
            appendLine()
            appendLine("| # | Bauteil | Typ | B (mm) | T (mm) | H (mm) | Vol (cm³) | Gewicht (g) | Druck-Check |")
            appendLine("|---:|---|---|---:|---:|---:|---:|---:|---|")
            rows.forEach { r ->
                val check = if (r.thinWallWarning) "Warnung (<0,80mm)" else "OK"
                appendLine(
                    "| ${r.index} | ${r.label} | ${r.typeLabel} | " +
                        "${CadShapeEngine.formatMm(r.widthMm)} | ${CadShapeEngine.formatMm(r.heightMm)} | " +
                        "${CadShapeEngine.formatMm(r.depthMm)} | ${String.format(Locale.GERMANY, "%.2f", r.volumeCm3)} | " +
                        "${String.format(Locale.GERMANY, "%.1f", r.weightGrams)} | $check |"
                )
            }
        }
        mdFile.writeText(md)

        // 2. Render 3D Isometric Preview & Write A4 PDF Datasheet
        val previewBmp = renderIsometricCadPreview(shapes, width = 720, height = 380)
        val pdf = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 10f
            }
            val headBg = Paint().apply { color = Color.parseColor("#0F172A") }
            val headText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 9f
            }
            val warnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#DC2626")
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 0.8f
            }

            canvas.drawText("CAD-Datenblatt & Stückliste: ${project.name}", 36f, 44f, titlePaint)
            canvas.drawText("Erstellt am $dateStr · Präzision 0,01 mm · Material: ${material.label}", 36f, 62f, subPaint)

            // Draw 3D Preview Banner
            val destRect = android.graphics.Rect(36, 76, 559, 316)
            canvas.drawBitmap(previewBmp, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))

            // KPI Summary Strip
            var y = 340f
            canvas.drawText(
                "Gesamtmaße: ${CadShapeEngine.formatMm(bbWidth)} × ${CadShapeEngine.formatMm(bbHeight)} × ${CadShapeEngine.formatMm(bbDepth)} mm   |   " +
                    "Volumen: ${String.format(Locale.GERMANY, "%.2f", totalVol)} cm³   |   " +
                    "Gewicht: ${String.format(Locale.GERMANY, "%.1f", totalWeight)} g (~${String.format(Locale.GERMANY, "%.2f", costEur)} €)",
                36f,
                y,
                cellPaint
            )
            y += 16f
            canvas.drawText(
                "3D-Druck Wandstärken-Check (≥ 0,80 mm): ${if (thinWalls == 0) "Alle Bauteile druckbereit" else "$thinWalls Bauteil(e) unter 0,80 mm!"}",
                36f,
                y,
                if (thinWalls == 0) subPaint else warnPaint
            )
            y += 18f

            // Table Header
            canvas.drawRect(36f, y, 559f, y + 20f, headBg)
            canvas.drawText("#", 42f, y + 14f, headText)
            canvas.drawText("Bauteil", 62f, y + 14f, headText)
            canvas.drawText("Typ", 190f, y + 14f, headText)
            canvas.drawText("B × T × H (mm)", 268f, y + 14f, headText)
            canvas.drawText("Vol (cm³)", 398f, y + 14f, headText)
            canvas.drawText("Gew. (g)", 458f, y + 14f, headText)
            canvas.drawText("Check", 512f, y + 14f, headText)
            y += 20f

            rows.take(22).forEach { r ->
                val rowTop = y
                y += 18f
                canvas.drawLine(36f, y, 559f, y, linePaint)
                canvas.drawText(r.index.toString(), 42f, rowTop + 13f, cellPaint)
                canvas.drawText(r.label.take(22), 62f, rowTop + 13f, cellPaint)
                canvas.drawText(r.typeLabel.take(12), 190f, rowTop + 13f, cellPaint)
                canvas.drawText(
                    "${CadShapeEngine.formatMm(r.widthMm)} × ${CadShapeEngine.formatMm(r.heightMm)} × ${CadShapeEngine.formatMm(r.depthMm)}",
                    268f,
                    rowTop + 13f,
                    cellPaint
                )
                canvas.drawText(String.format(Locale.GERMANY, "%.2f", r.volumeCm3), 398f, rowTop + 13f, cellPaint)
                canvas.drawText(String.format(Locale.GERMANY, "%.1f", r.weightGrams), 458f, rowTop + 13f, cellPaint)
                canvas.drawText(
                    if (r.thinWallWarning) "DÜNN" else "OK",
                    512f,
                    rowTop + 13f,
                    if (r.thinWallWarning) warnPaint else cellPaint
                )
            }

            pdf.finishPage(page)
            FileOutputStream(pdfFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
            previewBmp.recycle()
        }

        return CadBomExportResult(
            markdownFile = mdFile,
            pdfFile = pdfFile,
            totalParts = rows.size,
            totalVolumeCm3 = totalVol,
            totalWeightGrams = totalWeight,
            estimatedCostEur = costEur,
            thinWallCount = thinWalls
        )
    }

    private fun renderIsometricCadPreview(shapes: List<CadShapeItem>, width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#09111F"))

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 56, 189, 248)
            strokeWidth = 1f
        }
        val yaw = Math.toRadians(36.0)
        val pitch = Math.toRadians(32.0)
        val cosY = cos(yaw).toFloat()
        val sinY = sin(yaw).toFloat()
        val cosP = cos(pitch).toFloat()
        val sinP = sin(pitch).toFloat()

        // Compute bounds to auto-fit camera cleanly
        var maxExtent = 30f
        shapes.forEach { sh ->
            maxExtent = max(maxExtent, abs(sh.xMm) + sh.widthMm * 0.6f)
            maxExtent = max(maxExtent, abs(sh.yMm) + sh.heightMm * 0.6f)
            maxExtent = max(maxExtent, sh.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(sh))
        }
        val scale = (min(width, height) * 0.36f / maxExtent).coerceIn(0.8f, 6.5f)
        val cx = width * 0.5f
        val cy = height * 0.56f

        fun project(x: Float, y: Float, z: Float): Pair<Float, Float> {
            val rx = x * cosY - y * sinY
            val ry = x * sinY + y * cosY
            val sx = cx + rx * scale
            val sy = cy + (ry * sinP - z * cosP) * scale
            return sx to sy
        }

        // Subtle buildplate grid
        val gSpan = (maxExtent * 1.15f).coerceAtLeast(40f)
        val gStep = (gSpan / 6f).coerceAtLeast(10f)
        var g = -gSpan
        while (g <= gSpan + 0.1f) {
            val a = project(g, -gSpan, 0f)
            val b = project(g, gSpan, 0f)
            canvas.drawLine(a.first, a.second, b.first, b.second, gridPaint)
            val c = project(-gSpan, g, 0f)
            val d = project(gSpan, g, 0f)
            canvas.drawLine(c.first, c.second, d.first, d.second, gridPaint)
            g += gStep
        }

        val sorted = shapes.sortedBy { sh ->
            val rx = sh.xMm * sinY + sh.yMm * cosY
            rx - sh.zOffsetMm * 0.1f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val path = Path()

        sorted.forEach { sh ->
            val slices = CadShapeEngine.buildExtrusionSlices(sh, circleSegments = 16)
            if (slices.isEmpty()) return@forEach
            val baseColor = sh.colorHex.toInt()
            val r = Color.red(baseColor)
            val gr = Color.green(baseColor)
            val bl = Color.blue(baseColor)
            val isHole = sh.type == CadShapeType.HOLE

            if (slices.size >= 2) {
                val bot = slices.first()
                val top = slices.last()
                val n = min(bot.worldPolygon.size, top.worldPolygon.size)
                fillPaint.color = if (isHole) Color.argb(140, 239, 68, 68) else Color.argb(215, (r * 0.72f).toInt(), (gr * 0.72f).toInt(), (bl * 0.72f).toInt())
                for (i in 0 until n) {
                    val j = (i + 1) % n
                    val p0 = project(bot.worldPolygon[i].x, bot.worldPolygon[i].y, bot.zMm)
                    val p1 = project(bot.worldPolygon[j].x, bot.worldPolygon[j].y, bot.zMm)
                    val p2 = project(top.worldPolygon[j].x, top.worldPolygon[j].y, top.zMm)
                    val p3 = project(top.worldPolygon[i].x, top.worldPolygon[i].y, top.zMm)
                    path.reset()
                    path.moveTo(p0.first, p0.second)
                    path.lineTo(p1.first, p1.second)
                    path.lineTo(p2.first, p2.second)
                    path.lineTo(p3.first, p3.second)
                    path.close()
                    canvas.drawPath(path, fillPaint)
                }
            }
            val topSlice = slices.last()
            fillPaint.color = if (isHole) Color.argb(190, 127, 29, 29) else Color.argb(235, r, gr, bl)
            strokePaint.color = if (hasThinWallIssue(sh)) Color.parseColor("#F59E0B") else Color.argb(210, 255, 255, 255)
            path.reset()
            topSlice.worldPolygon.forEachIndexed { idx, pt ->
                val pr = project(pt.x, pt.y, topSlice.zMm)
                if (idx == 0) path.moveTo(pr.first, pr.second) else path.lineTo(pr.first, pr.second)
            }
            path.close()
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, strokePaint)
        }
        return bmp
    }
}

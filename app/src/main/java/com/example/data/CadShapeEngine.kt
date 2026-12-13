package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class CadShapeType(val label: String, val shortLabel: String, val defaultColorHex: Long) {
    RECTANGLE("Rechteck / Quader", "Quader", 0xFF38BDF8L),
    CIRCLE("Kreis / Zylinder", "Zylinder", 0xFF34D399L),
    TRIANGLE("Dreieck / Prisma", "Prisma", 0xFFFBBF24L),
    HEXAGON("Sechseck / Mutter", "Sechseck", 0xFFA78BFAL),
    L_BRACKET("L-Winkel / Halter", "L-Winkel", 0xFFF97316L),
    CUSTOM_SKETCH("2D-Skizze / Profil", "2D-Skizze", 0xFFEC4899L),
    HOLE("Bohrung / Loch", "Loch Ø", 0xFFEF4444L)
}

enum class CadCornerStyle(val label: String, val shortCode: String) {
    SHARP("Scharf", "0"),
    FILLET("Abrunden", "R"),
    CHAMFER("Abschrägen", "C")
}

enum class CadScaleUnit(val symbol: String, val label: String) {
    MILLIMETER("mm", "Millimeter (1 mm)"),
    MICROMETER("µm", "Mikrometer (10⁻³ mm)"),
    NANOMETER("nm", "Nanometer (10⁻⁶ mm)"),
    PICOMETER("pm", "Pikometer (10⁻⁹ mm)");

    fun nextFiner(): CadScaleUnit = entries[(ordinal + 1).coerceAtMost(entries.lastIndex)]
}

enum class CadTextureWrapMode(val label: String) {
    NONE("Kein Bild"),
    TOP_FACE_SNAP("Auto-Snap Deckfläche"),
    SIDE_FACE_SNAP("Auto-Snap Seitenfläche"),
    CYLINDER_WRAP("Um Mantel / Zylinder wickeln")
}

data class CadPoint2D(val x: Float, val y: Float)
data class CadPoint3D(val x: Float, val y: Float, val z: Float)

data class CadExtrusionSlice(
    val zMm: Float,
    val worldPolygon: List<CadPoint2D>
)

data class CadRing3D(
    val vertices: List<CadPoint3D>
)

/**
 * Compact 3D triangle for true CSG Boolean results (36 bytes/tri, zero object bloat).
 */
data class CadTri3D(
    val ax: Float, val ay: Float, val az: Float,
    val bx: Float, val by: Float, val bz: Float,
    val cx: Float, val cy: Float, val cz: Float
)

data class CadPlaneBasis(
    val origin: CadPoint3D,
    val uAxis: CadPoint3D,
    val vAxis: CadPoint3D,
    val normal: CadPoint3D
)

/**
 * Arbitrary 3D Construction / Sketch Plane positioned anywhere in space with full Euler tilt angles.
 */
data class CadSketchPlane(
    val id: String = "plane_${UUID.randomUUID().toString().take(6)}",
    val name: String = "Ebene XY (Boden)",
    val originX: Float = 0f,
    val originY: Float = 0f,
    val originZ: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val yawDeg: Float = 0f,
    val sizeMm: Float = 72f,
    val colorHex: Long = 0xFF38BDF8L
) {
    fun basis(): CadPlaneBasis {
        val u = CadShapeEngine.rotateVector3D(CadPoint3D(1f, 0f, 0f), pitchDeg, rollDeg, yawDeg)
        val v = CadShapeEngine.rotateVector3D(CadPoint3D(0f, 1f, 0f), pitchDeg, rollDeg, yawDeg)
        val n = CadShapeEngine.rotateVector3D(CadPoint3D(0f, 0f, 1f), pitchDeg, rollDeg, yawDeg)
        return CadPlaneBasis(CadPoint3D(originX, originY, originZ), u, v, n)
    }

    fun planeToWorld(u: Float, v: Float, w: Float = 0f): CadPoint3D {
        val b = basis()
        return CadPoint3D(
            x = b.origin.x + b.uAxis.x * u + b.vAxis.x * v + b.normal.x * w,
            y = b.origin.y + b.uAxis.y * u + b.vAxis.y * v + b.normal.y * w,
            z = b.origin.z + b.uAxis.z * u + b.vAxis.z * v + b.normal.z * w
        )
    }
}

fun defaultCadSketchPlanes(): List<CadSketchPlane> = listOf(
    CadSketchPlane(id = "plane_xy", name = "XY · Boden (Z=0)", originX = 0f, originY = 0f, originZ = 0f, pitchDeg = 0f, rollDeg = 0f, yawDeg = 0f, colorHex = 0xFF38BDF8L),
    CadSketchPlane(id = "plane_xz", name = "XZ · Front (90°)", originX = 0f, originY = 0f, originZ = 16f, pitchDeg = 90f, rollDeg = 0f, yawDeg = 0f, colorHex = 0xFF34D399L),
    CadSketchPlane(id = "plane_yz", name = "YZ · Seite (90°)", originX = 0f, originY = 0f, originZ = 16f, pitchDeg = 0f, rollDeg = 90f, yawDeg = 0f, colorHex = 0xFFF59E0BL)
)

data class CadShapeItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: CadShapeType,
    val label: String = type.shortLabel,
    val xMm: Float = 0f,
    val yMm: Float = 0f,
    val zOffsetMm: Float = 0f,
    val widthMm: Float = 40f,
    val heightMm: Float = 30f,
    val depthMm: Float = 10f,
    val extruded: Boolean = true,
    val rotationDeg: Float = 0f,
    val tiltXDeg: Float = 0f,
    val tiltYDeg: Float = 0f,
    val taperTopScale: Float = 1.0f,
    val twistDeg: Float = 0f,
    val bendDeg: Float = 0f,
    val isBooleanCut: Boolean = false,
    val closedRingLoop: Boolean = false,
    val sketchPlaneId: String? = null,
    val customMeshRings: List<List<CadPoint3D>> = emptyList(),
    val customMeshTriangles: List<CadTri3D> = emptyList(),
    val cornerStyle: CadCornerStyle = CadCornerStyle.SHARP,
    val cornerRadiusMm: Float = 0f,
    val topEdgeStyle: CadCornerStyle = CadCornerStyle.SHARP,
    val topEdgeSizeMm: Float = 0f,
    val hollow: Boolean = false,
    val wallMm: Float = 4f,
    val customPoints: List<CadPoint2D> = emptyList(),
    val textureUri: String? = null,
    val textureWrapMode: CadTextureWrapMode = CadTextureWrapMode.NONE,
    val textureRotationDeg: Float = 0f,
    val subWorldId: String? = null,
    val colorHex: Long = type.defaultColorHex
)

data class CadSubWorld(
    val id: String,
    val title: String,
    val scaleUnit: CadScaleUnit,
    val depthLevel: Int,
    val shapes: List<CadShapeItem>
)

data class CadProject(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "Bauteil_01",
    val gridSnapMm: Float = 1.0f,
    val snapEnabled: Boolean = true,
    val scaleUnit: CadScaleUnit = CadScaleUnit.MILLIMETER,
    val shapes: List<CadShapeItem> = listOf(
        CadShapeItem(
            type = CadShapeType.RECTANGLE,
            label = "Grundplatte",
            xMm = 0f,
            yMm = 0f,
            zOffsetMm = 0f,
            widthMm = 60.0f,
            heightMm = 40.0f,
            depthMm = 8.0f,
            extruded = true,
            cornerStyle = CadCornerStyle.FILLET,
            cornerRadiusMm = 4.0f,
            topEdgeStyle = CadCornerStyle.CHAMFER,
            topEdgeSizeMm = 1.2f
        ),
        CadShapeItem(
            type = CadShapeType.HOLE,
            label = "Bohrung M6",
            xMm = -18.0f,
            yMm = 0f,
            widthMm = 6.4f,
            heightMm = 6.4f,
            depthMm = 8.0f,
            extruded = true
        ),
        CadShapeItem(
            type = CadShapeType.HOLE,
            label = "Bohrung M6",
            xMm = 18.0f,
            yMm = 0f,
            widthMm = 6.4f,
            heightMm = 6.4f,
            depthMm = 8.0f,
            extruded = true
        )
    ),
    val subWorlds: Map<String, CadSubWorld> = emptyMap(),
    val sketchPlanes: List<CadSketchPlane> = defaultCadSketchPlanes(),
    val activePlaneId: String = "plane_xy",
    val updatedAt: Long = System.currentTimeMillis()
)

data class CadMetricsSummary(
    val areaMm2: Double,
    val volumeCm3: Double,
    val estimatedPlaGrams: Double,
    val boundingWidthMm: Float,
    val boundingHeightMm: Float,
    val maxDepthMm: Float
)

data class CadDistanceMeasure(
    val deltaXMm: Float,
    val deltaYMm: Float,
    val deltaZMm: Float,
    val centerDistanceMm: Float,
    val edgeGapMm: Float
)

/**
 * Pure Kotlin Precision CAD Geometry (0.01 mm), 2D-to-3D Extrusion, Fillet/Chamfer,
 * exact-mm 2D SVG, STEP/OBJ/STL Engine, 3D Measure & Smart Auto-Placement.
 */
object CadShapeEngine {

    fun cadDir(workspaceRoot: File): File =
        File(workspaceRoot, "CAD").apply { if (!exists()) mkdirs() }

    /** Exact 0.01 mm rounding (10 µm precision). */
    fun roundHundredth(value: Float): Float = (value * 100f).roundToInt() / 100f

    /** Kept for compatibility — now uses full 0.01 mm precision across the entire CAD stack. */
    fun roundTenth(value: Float): Float = roundHundredth(value)

    fun snapValue(value: Float, step: Float, enabled: Boolean): Float {
        val clean = roundHundredth(value)
        if (!enabled || step < 0.005f) return clean
        return roundHundredth((clean / step).roundToInt() * step)
    }

    fun formatMm(value: Float): String = String.format(Locale.GERMANY, "%.2f", roundHundredth(value))

    fun effectiveExtrudeDepth(shape: CadShapeItem): Float =
        if (!shape.extruded) 0f else roundHundredth(shape.depthMm).coerceAtLeast(0.01f)

    /**
     * Exact 0.01 mm 3D distance & gap measurement between two CAD bodies.
     */
    fun measureBetweenShapes(a: CadShapeItem, b: CadShapeItem): CadDistanceMeasure {
        val dx = roundHundredth(abs(b.xMm - a.xMm))
        val dy = roundHundredth(abs(b.yMm - a.yMm))
        val azCenter = a.zOffsetMm + effectiveExtrudeDepth(a) * 0.5f
        val bzCenter = b.zOffsetMm + effectiveExtrudeDepth(b) * 0.5f
        val dz = roundHundredth(abs(bzCenter - azCenter))
        val centerDist = roundHundredth(sqrt(dx * dx + dy * dy + dz * dz))

        val gapX = (dx - (a.widthMm + b.widthMm) * 0.5f).coerceAtLeast(0f)
        val gapY = (dy - (a.heightMm + b.heightMm) * 0.5f).coerceAtLeast(0f)
        val gapZ = (abs(bzCenter - azCenter) - (effectiveExtrudeDepth(a) + effectiveExtrudeDepth(b)) * 0.5f).coerceAtLeast(0f)
        val edgeGap = roundHundredth(sqrt(gapX * gapX + gapY * gapY + gapZ * gapZ))
        return CadDistanceMeasure(
            deltaXMm = dx,
            deltaYMm = dy,
            deltaZMm = dz,
            centerDistanceMm = centerDist,
            edgeGapMm = edgeGap
        )
    }

    /**
     * Boolean Union: merges two shapes into one watertight compound profile (convex hull of both footprints
     * with combined Z span) rounded to 0.01 mm.
     */
    fun booleanUnionShapes(a: CadShapeItem, b: CadShapeItem): CadShapeItem {
        val pts = worldOutlinePoints(a, 24) + worldOutlinePoints(b, 24)
        val hull = computeConvexHull2D(pts)
        val minX = hull.minOfOrNull { it.x } ?: minOf(a.xMm, b.xMm)
        val maxX = hull.maxOfOrNull { it.x } ?: maxOf(a.xMm, b.xMm)
        val minY = hull.minOfOrNull { it.y } ?: minOf(a.yMm, b.yMm)
        val maxY = hull.maxOfOrNull { it.y } ?: maxOf(a.yMm, b.yMm)
        val cx = roundHundredth((minX + maxX) * 0.5f)
        val cy = roundHundredth((minY + maxY) * 0.5f)
        val w = roundHundredth((maxX - minX).coerceAtLeast(0.05f))
        val h = roundHundredth((maxY - minY).coerceAtLeast(0.05f))
        val minZ = roundHundredth(minOf(a.zOffsetMm, b.zOffsetMm))
        val maxZ = roundHundredth(
            maxOf(
                a.zOffsetMm + effectiveExtrudeDepth(a),
                b.zOffsetMm + effectiveExtrudeDepth(b)
            )
        )
        val depth = roundHundredth((maxZ - minZ).coerceAtLeast(0.05f))
        val localHull = hull.map { CadPoint2D(roundHundredth(it.x - cx), roundHundredth(it.y - cy)) }
        return CadShapeItem(
            type = CadShapeType.CUSTOM_SKETCH,
            label = "${a.label} + ${b.label}",
            xMm = cx,
            yMm = cy,
            zOffsetMm = minZ,
            widthMm = w,
            heightMm = h,
            depthMm = depth,
            extruded = a.extruded || b.extruded,
            customPoints = localHull,
            colorHex = a.colorHex
        )
    }

    /**
     * Boolean Precision Cutout: converts a shape into an exact through-hole/cutout with configurable
     * 3D-print fit clearance (default +0.20 mm, exact to 0.01 mm).
     */
    fun convertShapeToPrecisionCutout(shape: CadShapeItem, clearanceMm: Float = 0.20f): CadShapeItem {
        val diameter = roundHundredth((maxOf(shape.widthMm, shape.heightMm) + clearanceMm).coerceAtLeast(0.05f))
        return shape.copy(
            type = CadShapeType.HOLE,
            label = "${shape.label} (Aussparung +${formatMm(clearanceMm)})",
            widthMm = diameter,
            heightMm = diameter,
            depthMm = roundHundredth((shape.depthMm + 0.40f).coerceAtLeast(0.10f)),
            extruded = true,
            colorHex = CadShapeType.HOLE.defaultColorHex
        )
    }

    /**
     * Smart Auto-Placement: automatically grounds imported/inserted 3D parts cleanly at Z=0
     * and offsets them next to existing scene geometry with a clean 6.00 mm gap so nothing overlaps invisibly.
     */
    fun smartPlaceInsertedShapes(
        existing: List<CadShapeItem>,
        inserted: List<CadShapeItem>,
        gapMm: Float = 6.0f
    ): List<CadShapeItem> {
        if (inserted.isEmpty()) return inserted
        val minInsertedZ = inserted.minOfOrNull { it.zOffsetMm } ?: 0f
        val grounded = inserted.map {
            it.copy(zOffsetMm = roundHundredth((it.zOffsetMm - minInsertedZ).coerceAtLeast(0f)))
        }
        if (existing.isEmpty()) return grounded

        val existingMaxX = existing.maxOfOrNull { it.xMm + it.widthMm * 0.5f } ?: 0f
        val insertedMinX = grounded.minOfOrNull { it.xMm - it.widthMm * 0.5f } ?: 0f
        val shiftX = roundHundredth((existingMaxX + gapMm) - insertedMinX)
        return grounded.map { sh ->
            sh.copy(xMm = roundHundredth(sh.xMm + shiftX))
        }
    }

    private fun computeConvexHull2D(points: List<CadPoint2D>): List<CadPoint2D> {
        val sorted = points.distinctBy { "${roundHundredth(it.x)}_${roundHundredth(it.y)}" }
            .sortedWith(compareBy<CadPoint2D> { it.x }.thenBy { it.y })
        if (sorted.size <= 3) return sorted
        fun cross(o: CadPoint2D, a: CadPoint2D, b: CadPoint2D): Float =
            (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
        val lower = mutableListOf<CadPoint2D>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) {
                lower.removeAt(lower.lastIndex)
            }
            lower.add(p)
        }
        val upper = mutableListOf<CadPoint2D>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) {
                upper.removeAt(upper.lastIndex)
            }
            upper.add(p)
        }
        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        return lower + upper
    }

    /**
     * Generates raw (sharp) local-space polygon before 2D corner rounding/chamfering.
     */
    private fun rawLocalVertices(shape: CadShapeItem, circleSegments: Int): List<CadPoint2D> {
        val hw = (shape.widthMm / 2f).coerceAtLeast(0.005f)
        val hh = (shape.heightMm / 2f).coerceAtLeast(0.005f)
        return when (shape.type) {
            CadShapeType.RECTANGLE -> listOf(
                CadPoint2D(-hw, -hh),
                CadPoint2D(hw, -hh),
                CadPoint2D(hw, hh),
                CadPoint2D(-hw, hh)
            )
            CadShapeType.CIRCLE, CadShapeType.HOLE -> {
                val rx = hw
                val ry = if (shape.type == CadShapeType.HOLE) hw else hh
                (0 until circleSegments).map { i ->
                    val ang = 2.0 * PI * i / circleSegments
                    CadPoint2D((cos(ang) * rx).toFloat(), (sin(ang) * ry).toFloat())
                }
            }
            CadShapeType.TRIANGLE -> listOf(
                CadPoint2D(0f, -hh),
                CadPoint2D(hw, hh),
                CadPoint2D(-hw, hh)
            )
            CadShapeType.HEXAGON -> {
                val radius = hw
                (0 until 6).map { i ->
                    val ang = Math.toRadians(i * 60.0 - 30.0)
                    CadPoint2D((cos(ang) * radius).toFloat(), (sin(ang) * radius).toFloat())
                }
            }
            CadShapeType.L_BRACKET -> {
                val w = shape.wallMm.coerceIn(0.2f, minOf(shape.widthMm, shape.heightMm) * 0.85f)
                listOf(
                    CadPoint2D(-hw, -hh),
                    CadPoint2D(-hw + w, -hh),
                    CadPoint2D(-hw + w, hh - w),
                    CadPoint2D(hw, hh - w),
                    CadPoint2D(hw, hh),
                    CadPoint2D(-hw, hh)
                )
            }
            CadShapeType.CUSTOM_SKETCH -> {
                val pts = shape.customPoints
                if (pts.size >= 3) {
                    // Scale normalized/local sketch points to match widthMm & heightMm bounds
                    val minX = pts.minOf { it.x }
                    val maxX = pts.maxOf { it.x }
                    val minY = pts.minOf { it.y }
                    val maxY = pts.maxOf { it.y }
                    val rawW = (maxX - minX).coerceAtLeast(0.1f)
                    val rawH = (maxY - minY).coerceAtLeast(0.1f)
                    val cx = (minX + maxX) * 0.5f
                    val cy = (minY + maxY) * 0.5f
                    val sx = shape.widthMm / rawW
                    val sy = shape.heightMm / rawH
                    pts.map { p -> CadPoint2D((p.x - cx) * sx, (p.y - cy) * sy) }
                } else {
                    // Fallback pentagon profile
                    (0 until 5).map { i ->
                        val ang = Math.toRadians(i * 72.0 - 90.0)
                        CadPoint2D((cos(ang) * hw).toFloat(), (sin(ang) * hh).toFloat())
                    }
                }
            }
        }
    }

    /**
     * Applies 2D Fillet (abrunden) or Chamfer (abschrägen) cleanly to every vertex of any closed polygon.
     */
    fun applyCornerTreatment(
        rawPts: List<CadPoint2D>,
        style: CadCornerStyle,
        sizeMm: Float,
        arcSegments: Int = 5
    ): List<CadPoint2D> {
        if (style == CadCornerStyle.SHARP || sizeMm < 0.05f || rawPts.size < 3) return rawPts
        val n = rawPts.size
        val out = ArrayList<CadPoint2D>(n * (if (style == CadCornerStyle.FILLET) arcSegments + 1 else 2))
        for (i in 0 until n) {
            val prev = rawPts[(i - 1 + n) % n]
            val curr = rawPts[i]
            val next = rawPts[(i + 1) % n]

            val dx1 = prev.x - curr.x
            val dy1 = prev.y - curr.y
            val len1 = hypot(dx1.toDouble(), dy1.toDouble()).toFloat()

            val dx2 = next.x - curr.x
            val dy2 = next.y - curr.y
            val len2 = hypot(dx2.toDouble(), dy2.toDouble()).toFloat()

            if (len1 < 0.05f || len2 < 0.05f) {
                out.add(curr)
                continue
            }

            val maxCorner = minOf(len1, len2) * 0.46f
            val d = sizeMm.coerceIn(0f, maxCorner)
            if (d < 0.05f) {
                out.add(curr)
                continue
            }

            val pIn = CadPoint2D(curr.x + (dx1 / len1) * d, curr.y + (dy1 / len1) * d)
            val pOut = CadPoint2D(curr.x + (dx2 / len2) * d, curr.y + (dy2 / len2) * d)

            when (style) {
                CadCornerStyle.CHAMFER -> {
                    out.add(pIn)
                    out.add(pOut)
                }
                CadCornerStyle.FILLET -> {
                    for (s in 0..arcSegments) {
                        val t = s.toFloat() / arcSegments.toFloat()
                        val inv = 1f - t
                        // Quadratic Bezier fillet arc tangent to both edges
                        val bx = inv * inv * pIn.x + 2f * inv * t * curr.x + t * t * pOut.x
                        val by = inv * inv * pIn.y + 2f * inv * t * curr.y + t * t * pOut.y
                        out.add(CadPoint2D(bx, by))
                    }
                }
                CadCornerStyle.SHARP -> out.add(curr)
            }
        }
        return out
    }

    /**
     * Generates the local-space 2D outline polygon (centered at 0,0) in millimeters for any shape,
     * including 2D corner rounding (Fillet) or chamfering (Abschrägen).
     */
    fun localOutlinePoints(shape: CadShapeItem, circleSegments: Int = 32): List<CadPoint2D> {
        val raw = rawLocalVertices(shape, circleSegments)
        if (shape.type == CadShapeType.CIRCLE || shape.type == CadShapeType.HOLE) {
            return raw
        }
        val effectiveStyle = if (shape.cornerRadiusMm >= 0.05f && shape.cornerStyle == CadCornerStyle.SHARP) {
            CadCornerStyle.SHARP
        } else {
            shape.cornerStyle
        }
        return applyCornerTreatment(raw, effectiveStyle, shape.cornerRadiusMm)
    }

    /**
     * Transforms local 2D points into world millimeters (rotation + translation).
     */
    fun worldOutlinePoints(shape: CadShapeItem, circleSegments: Int = 32): List<CadPoint2D> {
        return transformLocalToWorld(shape, localOutlinePoints(shape, circleSegments))
    }

    private fun transformLocalToWorld(shape: CadShapeItem, localPts: List<CadPoint2D>): List<CadPoint2D> {
        val rad = Math.toRadians(shape.rotationDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return localPts.map { p ->
            CadPoint2D(
                x = shape.xMm + (p.x * c - p.y * s),
                y = shape.yMm + (p.x * s + p.y * c)
            )
        }
    }

    /**
     * Uniformly insets a closed local polygon by [insetMm] (used for 3D top-edge chamfer / fillet).
     * Keeps exact vertex count so adjacent 3D slices stitch cleanly into a watertight STL mesh!
     */
    private fun insetLocalPolygon(localPts: List<CadPoint2D>, insetMm: Float): List<CadPoint2D> {
        if (insetMm <= 0.01f || localPts.size < 3) return localPts
        val minX = localPts.minOf { it.x }
        val maxX = localPts.maxOf { it.x }
        val minY = localPts.minOf { it.y }
        val maxY = localPts.maxOf { it.y }
        val halfW = ((maxX - minX) * 0.5f).coerceAtLeast(0.1f)
        val halfH = ((maxY - minY) * 0.5f).coerceAtLeast(0.1f)
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val sx = ((halfW - insetMm) / halfW).coerceIn(0.12f, 1f)
        val sy = ((halfH - insetMm) / halfH).coerceIn(0.12f, 1f)
        return localPts.map { p ->
            CadPoint2D(cx + (p.x - cx) * sx, cy + (p.y - cy) * sy)
        }
    }

    /**
     * Builds stacked 3D horizontal cross-section slices from zOffsetMm to zOffsetMm + depthMm.
     * Supports flat 2D sketches (1 slice), sharp 3D extrusions (2 slices),
     * 3D top chamfer (3 slices), and smooth 3D top fillet (5 slices).
     */
    fun buildExtrusionSlices(shape: CadShapeItem, circleSegments: Int = 28): List<CadExtrusionSlice> {
        val baseLocal = ensureCcw(localOutlinePoints(shape, circleSegments))
        val z0 = roundTenth(shape.zOffsetMm)
        if (!shape.extruded || shape.depthMm < 0.05f) {
            return listOf(CadExtrusionSlice(z0, transformLocalToWorld(shape, baseLocal)))
        }
        val depth = effectiveExtrudeDepth(shape)
        val z1 = roundTenth(z0 + depth)
        val maxTopBevel = minOf(depth * 0.48f, minOf(shape.widthMm, shape.heightMm) * 0.35f)
        val bevel = shape.topEdgeSizeMm.coerceIn(0f, maxTopBevel)

        if (shape.topEdgeStyle == CadCornerStyle.SHARP || bevel < 0.05f || shape.type == CadShapeType.HOLE) {
            val worldBase = transformLocalToWorld(shape, baseLocal)
            return listOf(
                CadExtrusionSlice(z0, worldBase),
                CadExtrusionSlice(z1, worldBase)
            )
        }

        val slices = mutableListOf<CadExtrusionSlice>()
        val worldBase = transformLocalToWorld(shape, baseLocal)
        slices.add(CadExtrusionSlice(z0, worldBase))

        when (shape.topEdgeStyle) {
            CadCornerStyle.CHAMFER -> {
                val zShoulder = roundTenth((z1 - bevel).coerceAtLeast(z0 + 0.05f))
                if (zShoulder > z0 + 0.05f) {
                    slices.add(CadExtrusionSlice(zShoulder, worldBase))
                }
                val topInset = insetLocalPolygon(baseLocal, bevel)
                slices.add(CadExtrusionSlice(z1, transformLocalToWorld(shape, topInset)))
            }
            CadCornerStyle.FILLET -> {
                val zShoulder = roundTenth((z1 - bevel).coerceAtLeast(z0 + 0.05f))
                if (zShoulder > z0 + 0.05f) {
                    slices.add(CadExtrusionSlice(zShoulder, worldBase))
                }
                val steps = 4
                for (s in 1..steps) {
                    val theta = (PI / 2.0) * (s.toDouble() / steps.toDouble())
                    val zStep = roundTenth(zShoulder + (sin(theta) * (z1 - zShoulder)).toFloat())
                    val inset = ((1.0 - cos(theta)) * bevel).toFloat()
                    val poly = insetLocalPolygon(baseLocal, inset)
                    slices.add(CadExtrusionSlice(zStep, transformLocalToWorld(shape, poly)))
                }
            }
            CadCornerStyle.SHARP -> slices.add(CadExtrusionSlice(z1, worldBase))
        }
        return slices
    }

    /**
     * Rotates a 3D vector by Euler angles: Pitch (around X) -> Roll (around Y) -> Yaw (around Z).
     */
    fun rotateVector3D(p: CadPoint3D, pitchDeg: Float, rollDeg: Float, yawDeg: Float): CadPoint3D {
        var x = p.x
        var y = p.y
        var z = p.z
        if (abs(pitchDeg) > 0.001f) {
            val r = Math.toRadians(pitchDeg.toDouble())
            val c = cos(r).toFloat(); val s = sin(r).toFloat()
            val ny = y * c - z * s
            val nz = y * s + z * c
            y = ny; z = nz
        }
        if (abs(rollDeg) > 0.001f) {
            val r = Math.toRadians(rollDeg.toDouble())
            val c = cos(r).toFloat(); val s = sin(r).toFloat()
            val nx = x * c + z * s
            val nz = -x * s + z * c
            x = nx; z = nz
        }
        if (abs(yawDeg) > 0.001f) {
            val r = Math.toRadians(yawDeg.toDouble())
            val c = cos(r).toFloat(); val s = sin(r).toFloat()
            val nx = x * c - y * s
            val ny = x * s + y * c
            x = nx; y = ny
        }
        return CadPoint3D(x, y, z)
    }

    fun hasFreeform3DTransform(shape: CadShapeItem): Boolean =
        shape.customMeshTriangles.isNotEmpty() ||
            shape.customMeshRings.isNotEmpty() ||
            abs(shape.tiltXDeg) > 0.05f ||
            abs(shape.tiltYDeg) > 0.05f ||
            abs(shape.taperTopScale - 1.0f) > 0.005f ||
            abs(shape.twistDeg) > 0.05f ||
            abs(shape.bendDeg) > 0.05f

    /**
     * Converts any CadShapeItem (standard extrusion, tilted, tapered/twisted, Sweep/Loft/Revolve,
     * OR an existing CSG triangle mesh) into world-space triangles on demand without caching bloat.
     */
    fun buildWorldTriangles3D(shape: CadShapeItem, circleSegments: Int = 14): List<CadTri3D> {
        if (shape.customMeshTriangles.isNotEmpty()) {
            return shape.customMeshTriangles.map { t ->
                val a = rotateVector3D(CadPoint3D(t.ax, t.ay, t.az), shape.tiltXDeg, shape.tiltYDeg, shape.rotationDeg)
                val b = rotateVector3D(CadPoint3D(t.bx, t.by, t.bz), shape.tiltXDeg, shape.tiltYDeg, shape.rotationDeg)
                val c = rotateVector3D(CadPoint3D(t.cx, t.cy, t.cz), shape.tiltXDeg, shape.tiltYDeg, shape.rotationDeg)
                CadTri3D(
                    shape.xMm + a.x, shape.yMm + a.y, shape.zOffsetMm + a.z,
                    shape.xMm + b.x, shape.yMm + b.y, shape.zOffsetMm + b.z,
                    shape.xMm + c.x, shape.yMm + c.y, shape.zOffsetMm + c.z
                )
            }
        }
        val rings = buildWorldRings3D(shape, circleSegments = circleSegments)
        if (rings.size < 2 || rings.first().vertices.size < 3) return emptyList()
        val out = ArrayList<CadTri3D>(rings.size * rings.first().vertices.size * 2)
        if (!shape.closedRingLoop) {
            emitRing3DFanCap(rings.first().vertices, flipWinding = true) { a, b, c ->
                out.add(CadTri3D(a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z))
            }
            emitRing3DFanCap(rings.last().vertices, flipWinding = false) { a, b, c ->
                out.add(CadTri3D(a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z))
            }
        }
        val segEnd = if (shape.closedRingLoop) rings.size else rings.lastIndex
        for (s in 0 until segEnd) {
            val lo = rings[s].vertices
            val hi = rings[(s + 1) % rings.size].vertices
            val n = minOf(lo.size, hi.size)
            for (i in 0 until n) {
                val nxt = (i + 1) % n
                val p0 = lo[i]; val p1 = lo[nxt]; val p2 = hi[nxt]; val p3 = hi[i]
                out.add(CadTri3D(p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z))
                out.add(CadTri3D(p0.x, p0.y, p0.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z))
            }
        }
        return out
    }

    /**
     * Full 3D ring-stack generator supporting arbitrary 3D sketch planes (pitch/roll/yaw),
     * Taper (Verjüngen), Helical Twist, Arc Bend, AND arbitrary Plasticity Sweeps / Lofts / Revolves!
     */
    fun buildWorldRings3D(shape: CadShapeItem, circleSegments: Int = 24): List<CadRing3D> {
        // 1. Native Plasticity 3D mesh rings (stored in shape-local 3D space so move/rotate/tilt always work!)
        if (shape.customMeshRings.isNotEmpty()) {
            return shape.customMeshRings.map { ring ->
                CadRing3D(
                    ring.map { localPt ->
                        val rot = rotateVector3D(localPt, shape.tiltXDeg, shape.tiltYDeg, shape.rotationDeg)
                        CadPoint3D(
                            x = shape.xMm + rot.x,
                            y = shape.yMm + rot.y,
                            z = shape.zOffsetMm + rot.z
                        )
                    }
                )
            }
        }

        // 2. Standard extruded/beveled shapes with optional Taper, Twist, Bend, and 3D Tilt!
        val baseLocal = ensureCcw(localOutlinePoints(shape, circleSegments))
        if (baseLocal.size < 3) return emptyList()
        if (!shape.extruded || shape.depthMm < 0.05f) {
            val flatRing = baseLocal.map { pt ->
                val rot = rotateVector3D(CadPoint3D(pt.x, pt.y, 0f), shape.tiltXDeg, shape.tiltYDeg, shape.rotationDeg)
                CadPoint3D(shape.xMm + rot.x, shape.yMm + rot.y, shape.zOffsetMm + rot.z)
            }
            return listOf(CadRing3D(flatRing))
        }

        val depth = effectiveExtrudeDepth(shape)
        val hasDeform = abs(shape.twistDeg) > 0.05f || abs(shape.bendDeg) > 0.05f || abs(shape.taperTopScale - 1.0f) > 0.005f
        val maxTopBevel = minOf(depth * 0.48f, minOf(shape.widthMm, shape.heightMm) * 0.35f)
        val bevel = shape.topEdgeSizeMm.coerceIn(0f, maxTopBevel)

        // Build local (zLocal, localPoly) pairs
        val localSlices = mutableListOf<Pair<Float, List<CadPoint2D>>>()
        if (hasDeform) {
            val steps = if (abs(shape.twistDeg) > 5f || abs(shape.bendDeg) > 5f) 14 else 6
            for (s in 0..steps) {
                val t = s.toFloat() / steps.toFloat()
                val zL = depth * t
                val scale = (1f + (shape.taperTopScale - 1f) * t).coerceIn(0.08f, 2.8f)
                val twRad = Math.toRadians((shape.twistDeg * t).toDouble())
                val tc = cos(twRad).toFloat(); val ts = sin(twRad).toFloat()
                val deformed2D = baseLocal.map { p ->
                    val sx = p.x * scale
                    val sy = p.y * scale
                    CadPoint2D(sx * tc - sy * ts, sx * ts + sy * tc)
                }
                val finalPoly = if (s == steps && shape.topEdgeStyle != CadCornerStyle.SHARP && bevel >= 0.05f) {
                    insetLocalPolygon(deformed2D, bevel * scale)
                } else deformed2D
                localSlices.add(zL to finalPoly)
            }
        } else {
            localSlices.add(0f to baseLocal)
            if (shape.topEdgeStyle == CadCornerStyle.SHARP || bevel < 0.05f || shape.type == CadShapeType.HOLE) {
                localSlices.add(depth to baseLocal)
            } else if (shape.topEdgeStyle == CadCornerStyle.CHAMFER) {
                val zSh = (depth - bevel).coerceAtLeast(0.05f)
                if (zSh > 0.05f) localSlices.add(zSh to baseLocal)
                localSlices.add(depth to insetLocalPolygon(baseLocal, bevel))
            } else {
                val zSh = (depth - bevel).coerceAtLeast(0.05f)
                if (zSh > 0.05f) localSlices.add(zSh to baseLocal)
                for (s in 1..4) {
                    val theta = (PI / 2.0) * (s.toDouble() / 4.0)
                    val zStep = zSh + (sin(theta) * (depth - zSh)).toFloat()
                    val inset = ((1.0 - cos(theta)) * bevel).toFloat()
                    localSlices.add(zStep to insetLocalPolygon(baseLocal, inset))
                }
            }
        }

        val bendRadTotal = Math.toRadians(shape.bendDeg.toDouble()).toFloat()
        return localSlices.map { (zL, poly) ->
            val t = (zL / depth.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val verts = poly.map { p ->
                var lx = p.x
                val ly = p.y
                var lz = zL
                if (abs(bendRadTotal) > 0.01f) {
                    val bendRadius = depth / bendRadTotal
                    val ang = bendRadTotal * t
                    val radial = bendRadius - lx
                    lx = bendRadius - radial * cos(ang.toDouble()).toFloat()
                    lz = radial * sin(ang.toDouble()).toFloat()
                }
                val rot = rotateVector3D(CadPoint3D(lx, ly, lz), shape.tiltXDeg, shape.tiltYDeg, shape.rotationDeg)
                CadPoint3D(
                    x = shape.xMm + rot.x,
                    y = shape.yMm + rot.y,
                    z = shape.zOffsetMm + rot.z
                )
            }
            CadRing3D(verts)
        }
    }

    private fun emitRing3DFanCap(ring: List<CadPoint3D>, flipWinding: Boolean, emitTri: (CadPoint3D, CadPoint3D, CadPoint3D) -> Unit) {
        if (ring.size < 3) return
        val cx = ring.map { it.x }.average().toFloat()
        val cy = ring.map { it.y }.average().toFloat()
        val cz = ring.map { it.z }.average().toFloat()
        val center = CadPoint3D(cx, cy, cz)
        for (i in ring.indices) {
            val nxt = (i + 1) % ring.size
            if (flipWinding) {
                emitTri(center, ring[nxt], ring[i])
            } else {
                emitTri(center, ring[i], ring[nxt])
            }
        }
    }

    fun shapeAreaMm2(shape: CadShapeItem): Double {
        val pts = localOutlinePoints(shape, circleSegments = 36)
        val outer = polygonArea(pts)
        if (!shape.hollow || shape.type == CadShapeType.HOLE || shape.type == CadShapeType.L_BRACKET || shape.type == CadShapeType.CUSTOM_SKETCH) {
            return outer
        }
        val innerW = (shape.widthMm - 2f * shape.wallMm).coerceAtLeast(0f)
        val innerH = (shape.heightMm - 2f * shape.wallMm).coerceAtLeast(0f)
        if (innerW <= 0.1f || innerH <= 0.1f) return outer
        val innerShape = shape.copy(widthMm = innerW, heightMm = innerH, hollow = false)
        val inner = polygonArea(localOutlinePoints(innerShape, circleSegments = 36))
        return (outer - inner).coerceAtLeast(0.0)
    }

    fun calculateMetrics(project: CadProject): CadMetricsSummary {
        if (project.shapes.isEmpty()) {
            return CadMetricsSummary(0.0, 0.0, 0.0, 0f, 0f, 0f)
        }
        var netAreaMm2 = 0.0
        var netVolumeMm3 = 0.0
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxTopZ = 0f

        project.shapes.forEach { sh ->
            val a = shapeAreaMm2(sh)
            val d = effectiveExtrudeDepth(sh)
            val vol = a * d
            if (sh.type == CadShapeType.HOLE) {
                netAreaMm2 -= a
                netVolumeMm3 -= vol
            } else {
                netAreaMm2 += a
                netVolumeMm3 += vol
                val topZ = sh.zOffsetMm + d
                if (topZ > maxTopZ) maxTopZ = topZ
            }
            worldOutlinePoints(sh, 20).forEach { p ->
                if (p.x < minX) minX = p.x
                if (p.x > maxX) maxX = p.x
                if (p.y < minY) minY = p.y
                if (p.y > maxY) maxY = p.y
            }
        }

        val safeVolCm3 = (netVolumeMm3.coerceAtLeast(0.0) / 1000.0)
        val plaGrams = safeVolCm3 * 1.24
        return CadMetricsSummary(
            areaMm2 = netAreaMm2.coerceAtLeast(0.0),
            volumeCm3 = safeVolCm3,
            estimatedPlaGrams = plaGrams,
            boundingWidthMm = roundTenth((maxX - minX).coerceAtLeast(0f)),
            boundingHeightMm = roundTenth((maxY - minY).coerceAtLeast(0f)),
            maxDepthMm = roundTenth(maxTopZ)
        )
    }

    private fun polygonArea(pts: List<CadPoint2D>): Double {
        if (pts.size < 3) return 0.0
        var sum = 0.0
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += (a.x.toDouble() * b.y.toDouble() - b.x.toDouble() * a.y.toDouble())
        }
        return abs(sum) * 0.5
    }

    // =========================================================================
    // TRUE 0.1 MM 2D SVG EXPORT (Lasercutter / Plotter / Web-Canvas ready!)
    // =========================================================================

    fun exportToSvg(workspaceRoot: File, project: CadProject): File {
        val metrics = calculateMetrics(project)
        val allPts = project.shapes.flatMap { worldOutlinePoints(it, 36) }
        val minX = (allPts.minOfOrNull { it.x } ?: -50f) - 10f
        val maxX = (allPts.maxOfOrNull { it.x } ?: 50f) + 10f
        val minY = (allPts.minOfOrNull { it.y } ?: -50f) - 10f
        val maxY = (allPts.maxOfOrNull { it.y } ?: 50f) + 10f
        val w = (maxX - minX).coerceAtLeast(20f)
        val h = (maxY - minY).coerceAtLeast(20f)

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine(
            String.format(
                Locale.US,
                """<svg xmlns="http://www.w3.org/2000/svg" width="%.2fmm" height="%.2fmm" viewBox="%.2f %.2f %.2f %.2f">""",
                w, h, minX, minY, w, h
            )
        )
        sb.appendLine("""  <title>${escapeXml(project.name)} (${String.format(Locale.US, "%.1f×%.1f×%.1f mm", metrics.boundingWidthMm, metrics.boundingHeightMm, metrics.maxDepthMm)})</title>""")
        project.shapes.forEach { sh ->
            val pts = worldOutlinePoints(sh, 40)
            val ptsStr = pts.joinToString(" ") { p -> String.format(Locale.US, "%.2f,%.2f", p.x, p.y) }
            val hex = String.format("#%06X", (sh.colorHex and 0xFFFFFFL))
            val dash = if (sh.type == CadShapeType.HOLE) """ stroke-dasharray="2,1.5"""" else ""
            val fill = if (sh.type == CadShapeType.HOLE) "none" else hex
            val fillOpacity = if (sh.type == CadShapeType.HOLE) "0" else "0.18"
            sb.appendLine("""  <polygon points="$ptsStr" fill="$fill" fill-opacity="$fillOpacity" stroke="$hex" stroke-width="0.4"$dash />""")
        }
        sb.appendLine("</svg>")

        val safeName = slugify(project.name)
        val out = File(cadDir(workspaceRoot), "${safeName}.svg")
        out.writeText(sb.toString(), Charsets.UTF_8)
        return out
    }

    fun exportShapesToSvg(workspaceRoot: File, exportName: String, shapes: List<CadShapeItem>, unitSymbol: String = "mm"): File {
        val temp = CadProject(name = exportName, shapes = shapes)
        val out = exportToSvg(workspaceRoot, temp)
        if (unitSymbol != "mm") {
            val txt = out.readText(Charsets.UTF_8).replace(" mm)", " $unitSymbol)")
            out.writeText(txt, Charsets.UTF_8)
        }
        return out
    }

    // =========================================================================
    // TRUE 3D-PRINTABLE ASCII STL EXPORT (Hollow Tubes + Real Through-Holes!)
    // =========================================================================

    private fun collectCutoutPolygonsForSolid(
        solid: CadShapeItem,
        outerPoly: List<CadPoint2D>,
        allShapes: List<CadShapeItem>,
        circleSegments: Int = 20
    ): List<List<CadPoint2D>> {
        val cutouts = mutableListOf<List<CadPoint2D>>()
        // 1. Hollow cavity cutout
        if (solid.hollow && solid.type in listOf(CadShapeType.RECTANGLE, CadShapeType.CIRCLE, CadShapeType.HEXAGON)) {
            val iw = (solid.widthMm - 2f * solid.wallMm).coerceAtLeast(0f)
            val ih = (solid.heightMm - 2f * solid.wallMm).coerceAtLeast(0f)
            if (iw >= 0.4f && ih >= 0.4f) {
                val innerShape = solid.copy(widthMm = iw, heightMm = ih, hollow = false, cornerRadiusMm = (solid.cornerRadiusMm - solid.wallMm).coerceAtLeast(0f))
                val innerPts = ensureCcw(worldOutlinePoints(innerShape, circleSegments))
                if (innerPts.size >= 3) cutouts.add(innerPts)
            }
        }
        // 2. Through-hole cutouts whose centers lie strictly inside this solid
        allShapes.filter { it.type == CadShapeType.HOLE }.forEach { hole ->
            if (pointInPolygon2D(CadPoint2D(hole.xMm, hole.yMm), outerPoly)) {
                val holePoly = ensureCcw(worldOutlinePoints(hole, circleSegments))
                val allInside = holePoly.all { pt -> pointInPolygon2D(pt, outerPoly) }
                if (holePoly.size >= 3 && allInside) {
                    cutouts.add(holePoly)
                }
            }
        }
        return cutouts
    }

    private fun pointInPolygon2D(p: CadPoint2D, poly: List<CadPoint2D>): Boolean {
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val xi = poly[i].x; val yi = poly[i].y
            val xj = poly[j].x; val yj = poly[j].y
            val intersect = ((yi > p.y) != (yj > p.y)) &&
                (p.x < (xj - xi) * (p.y - yi) / ((yj - yi).takeIf { abs(it) > 1e-6f } ?: 1e-6f) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Bridges CW hole loops into a CCW outer polygon so earClipTriangulate produces
     * real perforated caps with zero self-intersection!
     */
    private fun bridgeHolesIntoOuter(outerCcw: List<CadPoint2D>, ccwHoles: List<List<CadPoint2D>>): List<CadPoint2D> {
        if (ccwHoles.isEmpty()) return outerCcw
        var merged = outerCcw.toMutableList()
        // Process holes from rightmost X to leftmost X
        val sortedHoles = ccwHoles.sortedByDescending { h -> h.maxOf { it.x } }
        for (holeCcw in sortedHoles) {
            val holeCw = holeCcw.reversed()
            val rightIdx = holeCw.indices.maxByOrNull { holeCw[it].x } ?: continue
            val m = holeCw[rightIdx]
            // Find closest visible outer vertex to the right (or nearest overall fallback)
            var bestOuterIdx = -1
            var bestDist = Float.POSITIVE_INFINITY
            for (i in merged.indices) {
                val v = merged[i]
                if (v.x >= m.x - 1e-3f) {
                    val d = hypot((v.x - m.x).toDouble(), (v.y - m.y).toDouble()).toFloat()
                    if (d < bestDist) {
                        bestDist = d
                        bestOuterIdx = i
                    }
                }
            }
            if (bestOuterIdx < 0) {
                bestOuterIdx = merged.indices.minByOrNull { i ->
                    hypot((merged[i].x - m.x).toDouble(), (merged[i].y - m.y).toDouble())
                } ?: continue
            }
            val nextMerged = ArrayList<CadPoint2D>(merged.size + holeCw.size + 2)
            for (i in 0..bestOuterIdx) nextMerged.add(merged[i])
            for (k in holeCw.indices) nextMerged.add(holeCw[(rightIdx + k) % holeCw.size])
            nextMerged.add(holeCw[rightIdx])
            nextMerged.add(merged[bestOuterIdx])
            for (i in (bestOuterIdx + 1) until merged.size) nextMerged.add(merged[i])
            merged = nextMerged
        }
        return merged
    }

    fun exportToStl(workspaceRoot: File, project: CadProject, shapesOverride: List<CadShapeItem>? = null, nameSuffix: String = ""): File {
        val targetShapes = shapesOverride ?: project.shapes
        val sb = StringBuilder()
        val solidName = slugify(if (nameSuffix.isBlank()) project.name else "${project.name}_$nameSuffix")
        sb.appendLine("solid $solidName")

        targetShapes.filter { it.type != CadShapeType.HOLE && !it.isBooleanCut && it.extruded && (it.depthMm >= 0.1f || it.customMeshRings.isNotEmpty() || it.customMeshTriangles.isNotEmpty()) }.forEach { sh ->
            if (sh.customMeshTriangles.isNotEmpty()) {
                buildWorldTriangles3D(sh).forEach { t ->
                    appendFacet(sb, CadPoint3D(t.ax, t.ay, t.az), CadPoint3D(t.bx, t.by, t.bz), CadPoint3D(t.cx, t.cy, t.cz))
                }
                return@forEach
            }
            if (hasFreeform3DTransform(sh)) {
                val rings = buildWorldRings3D(sh, circleSegments = 24)
                if (rings.size < 2 || rings.first().vertices.size < 3) return@forEach
                val ringCount = rings.size
                val segEnd = if (sh.closedRingLoop) ringCount else ringCount - 1
                if (!sh.closedRingLoop) {
                    emitRing3DFanCap(rings.first().vertices, flipWinding = true) { a, b, c -> appendFacet(sb, a, b, c) }
                    emitRing3DFanCap(rings.last().vertices, flipWinding = false) { a, b, c -> appendFacet(sb, a, b, c) }
                }
                for (s in 0 until segEnd) {
                    val lo = rings[s].vertices
                    val hi = rings[(s + 1) % ringCount].vertices
                    val n = minOf(lo.size, hi.size)
                    for (i in 0 until n) {
                        val nxt = (i + 1) % n
                        appendFacet(sb, lo[i], lo[nxt], hi[nxt])
                        appendFacet(sb, lo[i], hi[nxt], hi[i])
                    }
                }
                return@forEach
            }
            val slices = buildExtrusionSlices(sh, circleSegments = 28)
            if (slices.size < 2) return@forEach
            val firstPoly = slices.first().worldPolygon
            val lastPoly = slices.last().worldPolygon
            if (firstPoly.size < 3 || lastPoly.size < 3) return@forEach

            val zBottom = slices.first().zMm
            val zTop = slices.last().zMm
            val bottomCutouts = collectCutoutPolygonsForSolid(sh, firstPoly, targetShapes, circleSegments = 18)
            val topCutouts = collectCutoutPolygonsForSolid(sh, lastPoly, targetShapes, circleSegments = 18)

            // Bottom cap with real hole/hollow cutouts (normal 0, 0, -1)
            val bottomMerged = bridgeHolesIntoOuter(firstPoly, bottomCutouts)
            earClipTriangulate(bottomMerged).forEach { (a, b, c) ->
                appendFacet(sb, CadPoint3D(a.x, a.y, zBottom), CadPoint3D(c.x, c.y, zBottom), CadPoint3D(b.x, b.y, zBottom))
            }

            // Top cap with real hole/hollow cutouts (normal 0, 0, +1)
            val topMerged = bridgeHolesIntoOuter(lastPoly, topCutouts)
            earClipTriangulate(topMerged).forEach { (a, b, c) ->
                appendFacet(sb, CadPoint3D(a.x, a.y, zTop), CadPoint3D(b.x, b.y, zTop), CadPoint3D(c.x, c.y, zTop))
            }

            // Outer extruded & beveled/filleted side walls
            for (s in 0 until slices.lastIndex) {
                val lower = slices[s]
                val upper = slices[s + 1]
                val count = minOf(lower.worldPolygon.size, upper.worldPolygon.size)
                for (i in 0 until count) {
                    val next = (i + 1) % count
                    val b1 = CadPoint3D(lower.worldPolygon[i].x, lower.worldPolygon[i].y, lower.zMm)
                    val b2 = CadPoint3D(lower.worldPolygon[next].x, lower.worldPolygon[next].y, lower.zMm)
                    val t2 = CadPoint3D(upper.worldPolygon[next].x, upper.worldPolygon[next].y, upper.zMm)
                    val t1 = CadPoint3D(upper.worldPolygon[i].x, upper.worldPolygon[i].y, upper.zMm)
                    appendFacet(sb, b1, b2, t2)
                    appendFacet(sb, b1, t2, t1)
                }
            }

            // Inner vertical hole & hollow cavity walls (inward-facing normals!)
            bottomCutouts.forEach { cutoutCcw ->
                val n = cutoutCcw.size
                for (i in 0 until n) {
                    val next = (i + 1) % n
                    val b1 = CadPoint3D(cutoutCcw[i].x, cutoutCcw[i].y, zBottom)
                    val b2 = CadPoint3D(cutoutCcw[next].x, cutoutCcw[next].y, zBottom)
                    val t2 = CadPoint3D(cutoutCcw[next].x, cutoutCcw[next].y, zTop)
                    val t1 = CadPoint3D(cutoutCcw[i].x, cutoutCcw[i].y, zTop)
                    // Reversed winding so wall normals point inward into the bore/cavity
                    appendFacet(sb, b1, t2, b2)
                    appendFacet(sb, b1, t1, t2)
                }
            }
        }

        sb.appendLine("endsolid $solidName")
        val out = File(cadDir(workspaceRoot), "${solidName}.stl")
        out.writeText(sb.toString(), Charsets.UTF_8)
        return out
    }

    // =========================================================================
    // REAL ISO-10303-21 STEP (AP214 B-Rep .step) CAD EXPORT
    // Compatible with FreeCAD, Fusion 360, SolidWorks, Onshape & Blender
    // =========================================================================

    fun exportToStep(workspaceRoot: File, project: CadProject, shapesOverride: List<CadShapeItem>? = null, nameSuffix: String = ""): File {
        val targetShapes = shapesOverride ?: project.shapes
        val safeName = slugify(if (nameSuffix.isBlank()) project.name else "${project.name}_$nameSuffix")
        val entities = StringBuilder()
        var nextId = 1

        fun emit(body: String): Int {
            val id = nextId++
            entities.append("#").append(id).append(" = ").append(body).append(";\n")
            return id
        }

        fun pt3(x: Float, y: Float, z: Float): Int =
            emit(String.format(Locale.US, "CARTESIAN_POINT('',(%.4f,%.4f,%.4f))", x, y, z))

        fun dir3(x: Float, y: Float, z: Float): Int =
            emit(String.format(Locale.US, "DIRECTION('',(%.5f,%.5f,%.5f))", x, y, z))

        fun planeFace(loopVerts: List<CadPoint3D>, innerLoops: List<List<CadPoint3D>> = emptyList()): Int {
            if (loopVerts.size < 3) return -1
            val v0 = loopVerts[0]; val v1 = loopVerts[1]; val v2 = loopVerts[2]
            val ux = v1.x - v0.x; val uy = v1.y - v0.y; val uz = v1.z - v0.z
            val vx = v2.x - v0.x; val vy = v2.y - v0.y; val vz = v2.z - v0.z
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val nLen = sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat().coerceAtLeast(1e-6f)
            nx /= nLen; ny /= nLen; nz /= nLen
            val uLen = sqrt((ux * ux + uy * uy + uz * uz).toDouble()).toFloat().coerceAtLeast(1e-6f)

            val originId = pt3(v0.x, v0.y, v0.z)
            val normDirId = dir3(nx, ny, nz)
            val refDirId = dir3(ux / uLen, uy / uLen, uz / uLen)
            val axisId = emit("AXIS2_PLACEMENT_3D('',#$originId,#$normDirId,#$refDirId)")
            val planeId = emit("PLANE('',#$axisId)")

            fun makeLoopBound(pts: List<CadPoint3D>, outer: Boolean): Int {
                val vertIds = pts.map { p -> emit("VERTEX_POINT('',#${pt3(p.x, p.y, p.z)})") }
                val orientedIds = pts.indices.map { i ->
                    val nxt = (i + 1) % pts.size
                    val a = pts[i]; val b = pts[nxt]
                    val dx = b.x - a.x; val dy = b.y - a.y; val dz = b.z - a.z
                    val len = sqrt((dx * dx + dy * dy + dz * dz).toDouble()).toFloat().coerceAtLeast(1e-6f)
                    val vecDir = dir3(dx / len, dy / len, dz / len)
                    val vec = emit(String.format(Locale.US, "VECTOR('',#%d,%.4f)", vecDir, len))
                    val line = emit("LINE('',#${pt3(a.x, a.y, a.z)},#$vec)")
                    val ec = emit("EDGE_CURVE('',#${vertIds[i]},#${vertIds[nxt]},#$line,.T.)")
                    emit("ORIENTED_EDGE('',*,*,#$ec,.T.)")
                }
                val edgeLoop = emit("EDGE_LOOP('',(${orientedIds.joinToString(",") { "#$it" }}))")
                return emit(if (outer) "FACE_OUTER_BOUND('',#$edgeLoop,.T.)" else "FACE_BOUND('',#$edgeLoop,.T.)")
            }

            val bounds = mutableListOf<Int>()
            bounds.add(makeLoopBound(loopVerts, outer = true))
            innerLoops.forEach { il -> if (il.size >= 3) bounds.add(makeLoopBound(il, outer = false)) }
            return emit("ADVANCED_FACE('',(${bounds.joinToString(",") { "#$it" }}),#$planeId,.T.)")
        }

        // Standard AP214 header boilerplate entities
        val appContext = emit("APPLICATION_CONTEXT('automotive design')")
        emit("APPLICATION_PROTOCOL_DEFINITION('international standard','automotive_design',2000,#$appContext)")
        val prodCtx = emit("PRODUCT_CONTEXT('',#$appContext,'mechanical')")
        val prod = emit("PRODUCT('$safeName','$safeName','',(#$prodCtx))")
        val prodDefForm = emit("PRODUCT_DEFINITION_FORMATION('',\$,#$prod)")
        val defCtx = emit("PRODUCT_DEFINITION_CONTEXT('part definition',#$appContext,'design')")
        val prodDef = emit("PRODUCT_DEFINITION('design','',#$prodDefForm,#$defCtx)")
        val prodDefShape = emit("PRODUCT_DEFINITION_SHAPE('',\$,#$prodDef)")

        val lenUnit = emit("(LENGTH_UNIT()NAMED_UNIT(*)SI_UNIT(.MILLI.,.METRE.))")
        val angUnit = emit("(NAMED_UNIT(*)PLANE_ANGLE_UNIT()SI_UNIT(\$,.RADIAN.))")
        val solidAngUnit = emit("(NAMED_UNIT(*)SI_UNIT(\$,.STERADIAN.)SOLID_ANGLE_UNIT())")
        val uncert = emit("UNCERTAINTY_MEASURE_WITH_UNIT(LENGTH_MEASURE(0.01),#$lenUnit,'distance_accuracy_value','confusion accuracy')")
        val geomCtx = emit("(GEOMETRIC_REPRESENTATION_CONTEXT(3)GLOBAL_UNCERTAINTY_ASSIGNED_CONTEXT((#$uncert))GLOBAL_UNIT_ASSIGNED_CONTEXT((#$lenUnit,#$angUnit,#$solidAngUnit))REPRESENTATION_CONTEXT('Context3D','3D Context'))")

        val worldOrigin = pt3(0f, 0f, 0f)
        val worldZ = dir3(0f, 0f, 1f)
        val worldX = dir3(1f, 0f, 0f)
        val worldAxis = emit("AXIS2_PLACEMENT_3D('',#$worldOrigin,#$worldZ,#$worldX)")

        val solidIds = mutableListOf<Int>()

        targetShapes.filter { it.type != CadShapeType.HOLE && !it.isBooleanCut && it.extruded && (it.depthMm >= 0.1f || it.customMeshRings.isNotEmpty() || it.customMeshTriangles.isNotEmpty()) }.forEach { sh ->
            if (sh.customMeshTriangles.isNotEmpty()) {
                val faceIds = mutableListOf<Int>()
                buildWorldTriangles3D(sh).forEach { t ->
                    planeFace(listOf(CadPoint3D(t.ax, t.ay, t.az), CadPoint3D(t.bx, t.by, t.bz), CadPoint3D(t.cx, t.cy, t.cz)))
                        .takeIf { it > 0 }?.let { faceIds.add(it) }
                }
                if (faceIds.isNotEmpty()) {
                    val shell = emit("CLOSED_SHELL('',(${faceIds.joinToString(",") { "#$it" }}))")
                    val brep = emit("MANIFOLD_SOLID_BREP('${slugify(sh.label)}',#$shell)")
                    solidIds.add(brep)
                }
                return@forEach
            }
            if (hasFreeform3DTransform(sh)) {
                val rings = buildWorldRings3D(sh, circleSegments = 18)
                if (rings.size < 2 || rings.first().vertices.size < 3) return@forEach
                val faceIds = mutableListOf<Int>()
                if (!sh.closedRingLoop) {
                    planeFace(rings.first().vertices.reversed()).takeIf { it > 0 }?.let { faceIds.add(it) }
                    planeFace(rings.last().vertices).takeIf { it > 0 }?.let { faceIds.add(it) }
                }
                val segEnd = if (sh.closedRingLoop) rings.size else rings.lastIndex
                for (s in 0 until segEnd) {
                    val lo = rings[s].vertices
                    val hi = rings[(s + 1) % rings.size].vertices
                    val n = minOf(lo.size, hi.size)
                    for (i in 0 until n) {
                        val nxt = (i + 1) % n
                        planeFace(listOf(lo[i], lo[nxt], hi[nxt], hi[i])).takeIf { it > 0 }?.let { faceIds.add(it) }
                    }
                }
                if (faceIds.isNotEmpty()) {
                    val shell = emit("CLOSED_SHELL('',(${faceIds.joinToString(",") { "#$it" }}))")
                    val brep = emit("MANIFOLD_SOLID_BREP('${slugify(sh.label)}',#$shell)")
                    solidIds.add(brep)
                }
                return@forEach
            }
            val slices = buildExtrusionSlices(sh, circleSegments = 20)
            if (slices.size < 2) return@forEach
            val firstPoly = slices.first().worldPolygon
            val lastPoly = slices.last().worldPolygon
            if (firstPoly.size < 3 || lastPoly.size < 3) return@forEach

            val zBottom = slices.first().zMm
            val zTop = slices.last().zMm
            val bottomCutouts = collectCutoutPolygonsForSolid(sh, firstPoly, targetShapes, circleSegments = 14)
            val topCutouts = collectCutoutPolygonsForSolid(sh, lastPoly, targetShapes, circleSegments = 14)

            val faceIds = mutableListOf<Int>()
            // Bottom face (CW when viewed from +Z -> normal -Z)
            val bottomOuter3D = firstPoly.reversed().map { CadPoint3D(it.x, it.y, zBottom) }
            val bottomInner3D = bottomCutouts.map { h -> h.map { CadPoint3D(it.x, it.y, zBottom) } }
            planeFace(bottomOuter3D, bottomInner3D).takeIf { it > 0 }?.let { faceIds.add(it) }

            // Top face (CCW -> normal +Z)
            val topOuter3D = lastPoly.map { CadPoint3D(it.x, it.y, zTop) }
            val topInner3D = topCutouts.map { h -> h.reversed().map { CadPoint3D(it.x, it.y, zTop) } }
            planeFace(topOuter3D, topInner3D).takeIf { it > 0 }?.let { faceIds.add(it) }

            // Side wall quads across all extrusion/bevel slices
            for (s in 0 until slices.lastIndex) {
                val lo = slices[s]; val hi = slices[s + 1]
                val n = minOf(lo.worldPolygon.size, hi.worldPolygon.size)
                for (i in 0 until n) {
                    val nxt = (i + 1) % n
                    val quad = listOf(
                        CadPoint3D(lo.worldPolygon[i].x, lo.worldPolygon[i].y, lo.zMm),
                        CadPoint3D(lo.worldPolygon[nxt].x, lo.worldPolygon[nxt].y, lo.zMm),
                        CadPoint3D(hi.worldPolygon[nxt].x, hi.worldPolygon[nxt].y, hi.zMm),
                        CadPoint3D(hi.worldPolygon[i].x, hi.worldPolygon[i].y, hi.zMm)
                    )
                    planeFace(quad).takeIf { it > 0 }?.let { faceIds.add(it) }
                }
            }

            // Inner bore / hollow vertical faces
            bottomCutouts.forEach { cutoutCcw ->
                val n = cutoutCcw.size
                for (i in 0 until n) {
                    val nxt = (i + 1) % n
                    val quad = listOf(
                        CadPoint3D(cutoutCcw[nxt].x, cutoutCcw[nxt].y, zBottom),
                        CadPoint3D(cutoutCcw[i].x, cutoutCcw[i].y, zBottom),
                        CadPoint3D(cutoutCcw[i].x, cutoutCcw[i].y, zTop),
                        CadPoint3D(cutoutCcw[nxt].x, cutoutCcw[nxt].y, zTop)
                    )
                    planeFace(quad).takeIf { it > 0 }?.let { faceIds.add(it) }
                }
            }

            if (faceIds.isNotEmpty()) {
                val shell = emit("CLOSED_SHELL('',(${faceIds.joinToString(",") { "#$it" }}))")
                val brep = emit("MANIFOLD_SOLID_BREP('${slugify(sh.label)}',#$shell)")
                solidIds.add(brep)
            }
        }

        val itemsList = (listOf(worldAxis) + solidIds).joinToString(",") { "#$it" }
        val shapeRep = emit("ADVANCED_BREP_SHAPE_REPRESENTATION('$safeName',($itemsList),#$geomCtx)")
        emit("SHAPE_DEFINITION_REPRESENTATION(#$prodDefShape,#$shapeRep)")

        val stepDoc = buildString {
            appendLine("ISO-10303-21;")
            appendLine("HEADER;")
            appendLine("FILE_DESCRIPTION(('SwipeDeck Infinity CAD B-Rep Export'),'2;1');")
            appendLine("FILE_NAME('${safeName}.step','2026-01-01T00:00:00',('SwipeDeck'),('SwipeDeck CAD'),'ISO-10303-21','SwipeDeck Infinity CAD','');")
            appendLine("FILE_SCHEMA(('AUTOMOTIVE_DESIGN { 1 0 10303 214 1 1 1 1 }'));")
            appendLine("ENDSEC;")
            appendLine("DATA;")
            append(entities)
            appendLine("ENDSEC;")
            appendLine("END-ISO-10303-21;")
        }

        val out = File(cadDir(workspaceRoot), "${safeName}.step")
        out.writeText(stepDoc, Charsets.UTF_8)
        return out
    }

    // =========================================================================
    // VOLUME & 3D-PRINT WEIGHT CALCULATOR + MIRROR / ARRAY PATTERNS
    // =========================================================================

    enum class CadMaterial(val label: String, val densityGPerCm3: Float) {
        PLA("PLA", 1.24f),
        PETG("PETG", 1.27f),
        ABS("ABS", 1.04f),
        RESIN("Harz", 1.15f),
        ALUMINUM("Alu", 2.70f),
        STEEL("Stahl", 7.85f)
    }

    data class CadVolumeEstimate(
        val volumeCm3: Float,
        val areaCm2: Float,
        val weightGrams: Float
    )

    private fun polygonAreaMm2(poly: List<CadPoint2D>): Float {
        if (poly.size < 3) return 0f
        var sum = 0.0
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            sum += (a.x.toDouble() * b.y.toDouble() - b.x.toDouble() * a.y.toDouble())
        }
        return (abs(sum) * 0.5).toFloat()
    }

    fun estimateVolumeAndWeight(
        shapes: List<CadShapeItem>,
        material: CadMaterial
    ): CadVolumeEstimate {
        var totalVolMm3 = 0f
        var totalAreaMm2 = 0f
        shapes.filter { it.type != CadShapeType.HOLE }.forEach { sh ->
            val outer = worldOutlinePoints(sh, circleSegments = 24)
            var netArea = polygonAreaMm2(outer)
            val cutouts = collectCutoutPolygonsForSolid(sh, outer, shapes, circleSegments = 16)
            cutouts.forEach { hole ->
                netArea = (netArea - polygonAreaMm2(hole)).coerceAtLeast(0f)
            }
            totalAreaMm2 += netArea
            val depth = if (sh.extruded) sh.depthMm.coerceAtLeast(0f) else 0f
            totalVolMm3 += netArea * depth
        }
        val volCm3 = totalVolMm3 / 1000f
        val areaCm2 = totalAreaMm2 / 100f
        return CadVolumeEstimate(
            volumeCm3 = volCm3,
            areaCm2 = areaCm2,
            weightGrams = volCm3 * material.densityGPerCm3
        )
    }

    fun mirrorShape(shape: CadShapeItem, horizontalX: Boolean): CadShapeItem {
        val mirroredCustom = if (shape.customPoints.isNotEmpty()) {
            shape.customPoints.map { pt ->
                if (horizontalX) CadPoint2D(-pt.x, pt.y) else CadPoint2D(pt.x, -pt.y)
            }.reversed()
        } else emptyList()
        return shape.copy(
            id = UUID.randomUUID().toString().take(8),
            label = "${shape.label} Sp.${if (horizontalX) "X" else "Y"}",
            xMm = if (horizontalX) roundTenth(-shape.xMm) else shape.xMm,
            yMm = if (!horizontalX) roundTenth(-shape.yMm) else shape.yMm,
            rotationDeg = ((if (horizontalX) -shape.rotationDeg else 180f - shape.rotationDeg) + 360f) % 360f,
            customPoints = mirroredCustom
        )
    }

    fun createCircularArray(shape: CadShapeItem, count: Int, radiusMm: Float): List<CadShapeItem> {
        val safeCount = count.coerceIn(2, 16)
        val r = radiusMm.coerceIn(4f, 120f)
        val baseAngle = kotlin.math.atan2(shape.yMm.toDouble(), shape.xMm.toDouble())
        return (1 until safeCount).map { i ->
            val a = baseAngle + (2.0 * PI * i / safeCount)
            shape.copy(
                id = UUID.randomUUID().toString().take(8),
                label = "${shape.label} #${i + 1}",
                xMm = roundTenth((cos(a) * r).toFloat()),
                yMm = roundTenth((sin(a) * r).toFloat()),
                rotationDeg = ((shape.rotationDeg + (360f * i / safeCount)) % 360f)
            )
        }
    }

    fun createGridArray(shape: CadShapeItem, cols: Int, rows: Int, spacingMm: Float): List<CadShapeItem> {
        val safeCols = cols.coerceIn(1, 5)
        val safeRows = rows.coerceIn(1, 5)
        val dx = (shape.widthMm + spacingMm).coerceAtLeast(4f)
        val dy = (shape.heightMm + spacingMm).coerceAtLeast(4f)
        val out = mutableListOf<CadShapeItem>()
        for (r in 0 until safeRows) {
            for (c in 0 until safeCols) {
                if (r == 0 && c == 0) continue
                out.add(
                    shape.copy(
                        id = UUID.randomUUID().toString().take(8),
                        label = "${shape.label} [${c + 1},${r + 1}]",
                        xMm = roundTenth((shape.xMm + c * dx).coerceIn(-160f, 160f)),
                        yMm = roundTenth((shape.yMm + r * dy).coerceIn(-160f, 160f))
                    )
                )
            }
        }
        return out
    }

    // =========================================================================
    // PARAMETRIC GEAR GENERATOR, 1-CLICK TEMPLATES, ALIGN & 3D-PRINT CALCULATOR
    // =========================================================================

    enum class CadTemplatePreset(val label: String) {
        GEAR("Zahnrad"),
        MOUNT_PLATE("Montage-Platte"),
        PHONE_STAND("Handy-Ständer"),
        CABLE_CLIP("Kabel-Clip")
    }

    enum class CadAlignMode(val label: String) {
        CENTER_ORIGIN("Zentrieren 0,0"),
        SNAP_FLOOR_Z0("Boden Z=0"),
        ALIGN_LEFT("Links"),
        ALIGN_RIGHT("Rechts")
    }

    data class CadPrintEstimate(
        val printMinutes: Int,
        val estimatedCostEur: Float,
        val effectiveWeightGrams: Float
    )

    fun generateGearPoints(
        teeth: Int = 16,
        outerDiameterMm: Float = 44f,
        toothDepthMm: Float = 4.2f
    ): List<CadPoint2D> {
        val safeTeeth = teeth.coerceIn(8, 36)
        val rOuter = (outerDiameterMm * 0.5f).coerceIn(8f, 95f)
        val rRoot = (rOuter - toothDepthMm.coerceIn(1.5f, rOuter * 0.35f)).coerceAtLeast(4f)
        val pts = mutableListOf<CadPoint2D>()
        val step = (2.0 * PI) / safeTeeth
        for (i in 0 until safeTeeth) {
            val base = i * step
            val a0 = base
            val a1 = base + step * 0.16
            val a2 = base + step * 0.44
            val a3 = base + step * 0.60
            pts.add(CadPoint2D((cos(a0) * rRoot).toFloat(), (sin(a0) * rRoot).toFloat()))
            pts.add(CadPoint2D((cos(a1) * rOuter).toFloat(), (sin(a1) * rOuter).toFloat()))
            pts.add(CadPoint2D((cos(a2) * rOuter).toFloat(), (sin(a2) * rOuter).toFloat()))
            pts.add(CadPoint2D((cos(a3) * rRoot).toFloat(), (sin(a3) * rRoot).toFloat()))
        }
        return pts
    }

    fun createParametricGear(
        teeth: Int = 16,
        diameterMm: Float = 46f,
        boreMm: Float = 8.0f,
        thicknessMm: Float = 8.0f
    ): List<CadShapeItem> {
        val safeTeeth = teeth.coerceIn(8, 36)
        val safeDiam = diameterMm.coerceIn(16f, 160f)
        val toothDepth = (safeDiam * 0.095f).coerceIn(2.0f, 7.5f)
        val gearPoly = generateGearPoints(safeTeeth, safeDiam, toothDepth)
        val gearBody = CadShapeItem(
            type = CadShapeType.CUSTOM_SKETCH,
            label = "Zahnrad Z$safeTeeth",
            xMm = 0f,
            yMm = 0f,
            widthMm = roundTenth(safeDiam),
            heightMm = roundTenth(safeDiam),
            depthMm = roundTenth(thicknessMm),
            extruded = true,
            colorHex = 0xFFF59E0BL,
            customPoints = gearPoly
        )
        val safeBore = boreMm.coerceIn(2.0f, safeDiam * 0.45f)
        val bore = CadShapeItem(
            type = CadShapeType.HOLE,
            label = "Wellenbohrung Ø${formatMm(safeBore)}",
            xMm = 0f,
            yMm = 0f,
            widthMm = roundTenth(safeBore),
            heightMm = roundTenth(safeBore),
            depthMm = roundTenth(thicknessMm),
            extruded = true,
            colorHex = 0xFFEF4444L
        )
        return listOf(gearBody, bore)
    }

    fun buildTemplateShapes(preset: CadTemplatePreset, gearTeeth: Int = 16): List<CadShapeItem> {
        return when (preset) {
            CadTemplatePreset.GEAR -> createParametricGear(teeth = gearTeeth, diameterMm = 48f, boreMm = 8f, thicknessMm = 8f)
            CadTemplatePreset.MOUNT_PLATE -> {
                val plate = CadShapeItem(
                    type = CadShapeType.RECTANGLE,
                    label = "Montage-Platte",
                    xMm = 0f, yMm = 0f,
                    widthMm = 72f, heightMm = 50f, depthMm = 6f,
                    extruded = true,
                    cornerStyle = CadCornerStyle.FILLET, cornerRadiusMm = 5f,
                    topEdgeStyle = CadCornerStyle.CHAMFER, topEdgeSizeMm = 0.8f,
                    colorHex = 0xFF38BDF8L
                )
                val holes = listOf(-28f to -17f, 28f to -17f, -28f to 17f, 28f to 17f).mapIndexed { idx, (hx, hy) ->
                    CadShapeItem(
                        type = CadShapeType.HOLE,
                        label = "M4 #${idx + 1}",
                        xMm = hx, yMm = hy,
                        widthMm = 4.4f, heightMm = 4.4f, depthMm = 6f,
                        extruded = true, colorHex = 0xFFEF4444L
                    )
                }
                listOf(plate) + holes
            }
            CadTemplatePreset.PHONE_STAND -> {
                val base = CadShapeItem(
                    type = CadShapeType.RECTANGLE,
                    label = "Stand-Fuß",
                    xMm = 0f, yMm = 0f,
                    widthMm = 64f, heightMm = 82f, depthMm = 5f,
                    extruded = true,
                    cornerStyle = CadCornerStyle.FILLET, cornerRadiusMm = 6f,
                    colorHex = 0xFF818CF8L
                )
                val lip = CadShapeItem(
                    type = CadShapeType.RECTANGLE,
                    label = "Halte-Kante",
                    xMm = 0f, yMm = 32f,
                    widthMm = 64f, heightMm = 10f, depthMm = 14f, zOffsetMm = 5f,
                    extruded = true,
                    cornerStyle = CadCornerStyle.FILLET, cornerRadiusMm = 3f,
                    colorHex = 0xFF34D399L
                )
                val backSupport = CadShapeItem(
                    type = CadShapeType.L_BRACKET,
                    label = "Rücken-Stütze",
                    xMm = 0f, yMm = -18f,
                    widthMm = 56f, heightMm = 36f, depthMm = 46f, zOffsetMm = 5f,
                    wallMm = 6f, extruded = true,
                    colorHex = 0xFFF59E0BL
                )
                listOf(base, lip, backSupport)
            }
            CadTemplatePreset.CABLE_CLIP -> {
                val body = CadShapeItem(
                    type = CadShapeType.RECTANGLE,
                    label = "Clip-Körper",
                    xMm = 0f, yMm = 0f,
                    widthMm = 44f, heightMm = 20f, depthMm = 12f,
                    extruded = true,
                    cornerStyle = CadCornerStyle.FILLET, cornerRadiusMm = 5f,
                    colorHex = 0xFF2DD4BFL
                )
                val slots = listOf(-12f, 0f, 12f).mapIndexed { i, sx ->
                    CadShapeItem(
                        type = CadShapeType.HOLE,
                        label = "Kabel-Kanal ${i + 1}",
                        xMm = sx, yMm = 2f,
                        widthMm = 6.2f, heightMm = 6.2f, depthMm = 12f,
                        extruded = true, colorHex = 0xFFEF4444L
                    )
                }
                listOf(body) + slots
            }
        }
    }

    fun alignShape(
        shape: CadShapeItem,
        allShapes: List<CadShapeItem>,
        mode: CadAlignMode
    ): CadShapeItem {
        val others = allShapes.filter { it.id != shape.id && it.type != CadShapeType.HOLE }
        return when (mode) {
            CadAlignMode.CENTER_ORIGIN -> shape.copy(xMm = 0f, yMm = 0f)
            CadAlignMode.SNAP_FLOOR_Z0 -> shape.copy(zOffsetMm = 0f)
            CadAlignMode.ALIGN_LEFT -> {
                val refLeft = others.minOfOrNull { it.xMm - it.widthMm * 0.5f } ?: -50f
                shape.copy(xMm = roundTenth(refLeft + shape.widthMm * 0.5f))
            }
            CadAlignMode.ALIGN_RIGHT -> {
                val refRight = others.maxOfOrNull { it.xMm + it.widthMm * 0.5f } ?: 50f
                shape.copy(xMm = roundTenth(refRight - shape.widthMm * 0.5f))
            }
        }
    }

    fun estimatePrintTimeAndCost(
        volumeCm3: Float,
        material: CadMaterial,
        layerHeightMm: Float,
        infillPercent: Int,
        pricePerKgEur: Float = 22f
    ): CadPrintEstimate {
        if (volumeCm3 <= 0.001f) return CadPrintEstimate(0, 0f, 0f)
        val infillFrac = infillPercent.coerceIn(10, 100) / 100f
        // Shell accounts for ~32% of solid volume, interior scales with infill
        val effectiveFactor = (0.32f + 0.68f * infillFrac).coerceIn(0.35f, 1.0f)
        val effectiveVolCm3 = volumeCm3 * effectiveFactor
        val effectiveWeightG = effectiveVolCm3 * material.densityGPerCm3
        // Typical FDM volumetric flow scales with layer height (~5.5 cm³/h at 0.20mm)
        val cm3PerHour = when {
            layerHeightMm <= 0.14f -> 3.4f
            layerHeightMm <= 0.22f -> 5.8f
            else -> 8.2f
        }
        val minutes = ((effectiveVolCm3 / cm3PerHour) * 60f).roundToInt().coerceAtLeast(1)
        val kgPrice = when (material) {
            CadMaterial.PLA -> pricePerKgEur
            CadMaterial.PETG -> 25f
            CadMaterial.ABS -> 24f
            CadMaterial.RESIN -> 34f
            CadMaterial.ALUMINUM -> 48f
            CadMaterial.STEEL -> 38f
        }
        val cost = (effectiveWeightG / 1000f) * kgPrice
        return CadPrintEstimate(
            printMinutes = minutes,
            estimatedCostEur = cost,
            effectiveWeightGrams = effectiveWeightG
        )
    }

    // =========================================================================
    // COLORED WAVEFRONT OBJ + MTL 3D EXPORT
    // =========================================================================

    fun exportToObj(
        workspaceRoot: File,
        project: CadProject,
        shapesOverride: List<CadShapeItem>? = null,
        nameSuffix: String = ""
    ): File {
        val targetShapes = shapesOverride ?: project.shapes
        val safeName = slugify(if (nameSuffix.isBlank()) project.name else "${project.name}_$nameSuffix")
        val mtlFile = File(cadDir(workspaceRoot), "${safeName}.mtl")
        val objFile = File(cadDir(workspaceRoot), "${safeName}.obj")

        val mtlSb = StringBuilder("# SwipeDeck Infinity CAD Materials\n")
        val objSb = StringBuilder("# SwipeDeck Infinity CAD OBJ Export\nmtllib ${mtlFile.name}\n")
        var vertexOffset = 1

        targetShapes.filter { it.type != CadShapeType.HOLE && !it.isBooleanCut && it.extruded && (it.depthMm >= 0.1f || it.customMeshRings.isNotEmpty() || it.customMeshTriangles.isNotEmpty()) }.forEachIndexed { idx, sh ->
            val matName = "mat_${idx}_${slugify(sh.label)}"
            val r = (((sh.colorHex shr 16) and 0xFFL) / 255.0)
            val g = (((sh.colorHex shr 8) and 0xFFL) / 255.0)
            val b = ((sh.colorHex and 0xFFL) / 255.0)
            mtlSb.appendLine("newmtl $matName")
            mtlSb.appendLine(String.format(Locale.US, "Kd %.4f %.4f %.4f", r, g, b))
            mtlSb.appendLine("Ka 0.15 0.15 0.15")
            mtlSb.appendLine("Ks 0.35 0.35 0.35")
            mtlSb.appendLine("Ns 42.0")

            objSb.appendLine("o ${slugify(sh.label)}_$idx")
            objSb.appendLine("usemtl $matName")

            fun emitTri(a: CadPoint3D, bPt: CadPoint3D, c: CadPoint3D) {
                objSb.appendLine(String.format(Locale.US, "v %.4f %.4f %.4f", a.x, a.y, a.z))
                objSb.appendLine(String.format(Locale.US, "v %.4f %.4f %.4f", bPt.x, bPt.y, bPt.z))
                objSb.appendLine(String.format(Locale.US, "v %.4f %.4f %.4f", c.x, c.y, c.z))
                objSb.appendLine("f $vertexOffset ${vertexOffset + 1} ${vertexOffset + 2}")
                vertexOffset += 3
            }

            if (sh.customMeshTriangles.isNotEmpty()) {
                buildWorldTriangles3D(sh).forEach { t ->
                    emitTri(CadPoint3D(t.ax, t.ay, t.az), CadPoint3D(t.bx, t.by, t.bz), CadPoint3D(t.cx, t.cy, t.cz))
                }
                return@forEachIndexed
            }

            if (hasFreeform3DTransform(sh)) {
                val rings = buildWorldRings3D(sh, circleSegments = 22)
                if (rings.size < 2 || rings.first().vertices.size < 3) return@forEachIndexed
                if (!sh.closedRingLoop) {
                    emitRing3DFanCap(rings.first().vertices, flipWinding = true, emitTri = ::emitTri)
                    emitRing3DFanCap(rings.last().vertices, flipWinding = false, emitTri = ::emitTri)
                }
                val segEnd = if (sh.closedRingLoop) rings.size else rings.lastIndex
                for (s in 0 until segEnd) {
                    val lo = rings[s].vertices
                    val hi = rings[(s + 1) % rings.size].vertices
                    val n = minOf(lo.size, hi.size)
                    for (i in 0 until n) {
                        val nxt = (i + 1) % n
                        emitTri(lo[i], lo[nxt], hi[nxt])
                        emitTri(lo[i], hi[nxt], hi[i])
                    }
                }
                return@forEachIndexed
            }

            val slices = buildExtrusionSlices(sh, circleSegments = 24)
            if (slices.size < 2) return@forEachIndexed

            val firstPoly = slices.first().worldPolygon
            val lastPoly = slices.last().worldPolygon
            val zBot = slices.first().zMm
            val zTop = slices.last().zMm
            val botHoles = collectCutoutPolygonsForSolid(sh, firstPoly, targetShapes, 16)
            val topHoles = collectCutoutPolygonsForSolid(sh, lastPoly, targetShapes, 16)

            val botMerged = bridgeHolesIntoOuter(firstPoly, botHoles)
            earClipTriangulate(botMerged).forEach { (a, bPt, c) ->
                emitTri(CadPoint3D(a.x, a.y, zBot), CadPoint3D(c.x, c.y, zBot), CadPoint3D(bPt.x, bPt.y, zBot))
            }
            val topMerged = bridgeHolesIntoOuter(lastPoly, topHoles)
            earClipTriangulate(topMerged).forEach { (a, bPt, c) ->
                emitTri(CadPoint3D(a.x, a.y, zTop), CadPoint3D(bPt.x, bPt.y, zTop), CadPoint3D(c.x, c.y, zTop))
            }
            for (s in 0 until slices.lastIndex) {
                val lo = slices[s]; val hi = slices[s + 1]
                val n = minOf(lo.worldPolygon.size, hi.worldPolygon.size)
                for (i in 0 until n) {
                    val nxt = (i + 1) % n
                    val p00 = CadPoint3D(lo.worldPolygon[i].x, lo.worldPolygon[i].y, lo.zMm)
                    val p10 = CadPoint3D(lo.worldPolygon[nxt].x, lo.worldPolygon[nxt].y, lo.zMm)
                    val p11 = CadPoint3D(hi.worldPolygon[nxt].x, hi.worldPolygon[nxt].y, hi.zMm)
                    val p01 = CadPoint3D(hi.worldPolygon[i].x, hi.worldPolygon[i].y, hi.zMm)
                    emitTri(p00, p10, p11)
                    emitTri(p00, p11, p01)
                }
            }
            botHoles.forEach { hole ->
                val n = hole.size
                for (i in 0 until n) {
                    val nxt = (i + 1) % n
                    val b0 = CadPoint3D(hole[i].x, hole[i].y, zBot)
                    val b1 = CadPoint3D(hole[nxt].x, hole[nxt].y, zBot)
                    val t1 = CadPoint3D(hole[nxt].x, hole[nxt].y, zTop)
                    val t0 = CadPoint3D(hole[i].x, hole[i].y, zTop)
                    emitTri(b1, b0, t0)
                    emitTri(b1, t0, t1)
                }
            }
        }

        mtlFile.writeText(mtlSb.toString(), Charsets.UTF_8)
        objFile.writeText(objSb.toString(), Charsets.UTF_8)
        return objFile
    }

    // =========================================================================
    // ASCII & BINARY STL IMPORTER (COMPUTES BOUNDING BOX & 2D CONVEX HULL FOOTPRINT)
    // =========================================================================

    fun importStlBytesToCadShape(bytes: ByteArray, fileName: String): CadShapeItem? {
        if (bytes.size < 40) return null
        val points3D = mutableListOf<CadPoint3D>()

        // Detect Binary vs ASCII STL
        val looksAscii = String(bytes, 0, minOf(bytes.size, 80), Charsets.US_ASCII)
            .trimStart().startsWith("solid", ignoreCase = true) &&
            String(bytes, 0, minOf(bytes.size, 512), Charsets.US_ASCII).contains("vertex", ignoreCase = true)

        if (looksAscii) {
            val text = String(bytes, Charsets.UTF_8)
            val rx = Regex("""vertex\s+([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)\s+([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)\s+([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)""")
            rx.findAll(text).take(12000).forEach { m ->
                val x = m.groupValues[1].toFloatOrNull() ?: return@forEach
                val y = m.groupValues[2].toFloatOrNull() ?: return@forEach
                val z = m.groupValues[3].toFloatOrNull() ?: return@forEach
                points3D.add(CadPoint3D(x, y, z))
            }
        } else if (bytes.size >= 84) {
            val bb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            bb.position(80)
            val triCount = bb.int.coerceIn(0, 6000)
            for (t in 0 until triCount) {
                if (bb.remaining() < 50) break
                bb.position(bb.position() + 12) // skip normal
                repeat(3) {
                    val x = bb.float
                    val y = bb.float
                    val z = bb.float
                    if (x.isFinite() && y.isFinite() && z.isFinite()) {
                        points3D.add(CadPoint3D(x, y, z))
                    }
                }
                bb.position(bb.position() + 2) // attribute byte count
            }
        }

        if (points3D.size < 3) return null
        val minX = points3D.minOf { it.x }; val maxX = points3D.maxOf { it.x }
        val minY = points3D.minOf { it.y }; val maxY = points3D.maxOf { it.y }
        val minZ = points3D.minOf { it.z }; val maxZ = points3D.maxOf { it.z }
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val rawW = (maxX - minX).coerceAtLeast(1f)
        val rawH = (maxY - minY).coerceAtLeast(1f)
        val rawD = (maxZ - minZ).coerceAtLeast(1f)
        val scaleToFit = if (maxOf(rawW, rawH) > 160f) 120f / maxOf(rawW, rawH) else 1f

        val hull2D = convexHull2D(
            points3D.map { CadPoint2D((it.x - cx) * scaleToFit, (it.y - cy) * scaleToFit) }
        )
        val label = fileName.substringBeforeLast('.').ifBlank { "STL-Import" }.take(22)
        return CadShapeItem(
            type = if (hull2D.size >= 3) CadShapeType.CUSTOM_SKETCH else CadShapeType.RECTANGLE,
            label = "STL · $label",
            xMm = 0f,
            yMm = 0f,
            widthMm = roundTenth((rawW * scaleToFit).coerceIn(1f, 200f)),
            heightMm = roundTenth((rawH * scaleToFit).coerceIn(1f, 200f)),
            depthMm = roundTenth((rawD * scaleToFit).coerceIn(0.5f, 120f)),
            extruded = true,
            colorHex = 0xFF34D399L,
            customPoints = hull2D
        )
    }

    private fun convexHull2D(pts: List<CadPoint2D>): List<CadPoint2D> {
        val sorted = pts.distinctBy { "${(it.x * 5).roundToInt()}_${(it.y * 5).roundToInt()}" }
            .sortedWith(compareBy<CadPoint2D> { it.x }.thenBy { it.y })
        if (sorted.size <= 3) return sorted
        val lower = mutableListOf<CadPoint2D>()
        for (p in sorted) {
            while (lower.size >= 2 && cross2D(lower[lower.size - 2], lower.last(), p) <= 0f) {
                lower.removeAt(lower.lastIndex)
            }
            lower.add(p)
        }
        val upper = mutableListOf<CadPoint2D>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross2D(upper[upper.size - 2], upper.last(), p) <= 0f) {
                upper.removeAt(upper.lastIndex)
            }
            upper.add(p)
        }
        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        val hull = lower + upper
        return if (hull.size > 36) hull.filterIndexed { i, _ -> i % (hull.size / 36 + 1) == 0 } else hull
    }

    private fun appendFacet(sb: StringBuilder, v1: CadPoint3D, v2: CadPoint3D, v3: CadPoint3D) {
        val ux = v2.x - v1.x
        val uy = v2.y - v1.y
        val uz = v2.z - v1.z
        val vx = v3.x - v1.x
        val vy = v3.y - v1.y
        val vz = v3.z - v1.z
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat()
        if (len > 1e-6f) {
            nx /= len; ny /= len; nz /= len
        }
        sb.appendLine(String.format(Locale.US, "  facet normal %.5f %.5f %.5f", nx, ny, nz))
        sb.appendLine("    outer loop")
        sb.appendLine(String.format(Locale.US, "      vertex %.4f %.4f %.4f", v1.x, v1.y, v1.z))
        sb.appendLine(String.format(Locale.US, "      vertex %.4f %.4f %.4f", v2.x, v2.y, v2.z))
        sb.appendLine(String.format(Locale.US, "      vertex %.4f %.4f %.4f", v3.x, v3.y, v3.z))
        sb.appendLine("    endloop")
        sb.appendLine("  endfacet")
    }

    private fun ensureCcw(pts: List<CadPoint2D>): List<CadPoint2D> {
        var signed = 0.0
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            signed += (a.x.toDouble() * b.y.toDouble() - b.x.toDouble() * a.y.toDouble())
        }
        return if (signed < 0.0) pts.reversed() else pts
    }

    private fun earClipTriangulate(ccwPoly: List<CadPoint2D>): List<Triple<CadPoint2D, CadPoint2D, CadPoint2D>> {
        val rem = ccwPoly.toMutableList()
        val out = mutableListOf<Triple<CadPoint2D, CadPoint2D, CadPoint2D>>()
        var guard = 0
        while (rem.size > 3 && guard < 800) {
            guard++
            var clipped = false
            for (i in rem.indices) {
                val prev = rem[(i - 1 + rem.size) % rem.size]
                val curr = rem[i]
                val next = rem[(i + 1) % rem.size]
                if (cross2D(prev, curr, next) > 1e-5f) {
                    val anyInside = rem.indices.any { j ->
                        j != i && j != (i - 1 + rem.size) % rem.size && j != (i + 1) % rem.size &&
                            pointInTriangle(rem[j], prev, curr, next)
                    }
                    if (!anyInside) {
                        out.add(Triple(prev, curr, next))
                        rem.removeAt(i)
                        clipped = true
                        break
                    }
                }
            }
            if (!clipped) break
        }
        if (rem.size == 3) {
            out.add(Triple(rem[0], rem[1], rem[2]))
        }
        return out
    }

    private fun cross2D(a: CadPoint2D, b: CadPoint2D, c: CadPoint2D): Float =
        (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    private fun pointInTriangle(p: CadPoint2D, a: CadPoint2D, b: CadPoint2D, c: CadPoint2D): Boolean {
        val c1 = cross2D(a, b, p)
        val c2 = cross2D(b, c, p)
        val c3 = cross2D(c, a, p)
        return c1 >= 0f && c2 >= 0f && c3 >= 0f
    }

    fun defaultAutoSnapMode(type: CadShapeType): CadTextureWrapMode = when (type) {
        CadShapeType.CIRCLE -> CadTextureWrapMode.CYLINDER_WRAP
        CadShapeType.HOLE -> CadTextureWrapMode.NONE
        else -> CadTextureWrapMode.TOP_FACE_SNAP
    }

    fun createStarterNanoSubWorld(parentShape: CadShapeItem, parentScaleUnit: CadScaleUnit, nextDepthLevel: Int): CadSubWorld {
        val nextUnit = parentScaleUnit.nextFiner()
        val id = "sub_${UUID.randomUUID().toString().take(6)}"
        val prefix = when (nextUnit) {
            CadScaleUnit.MICROMETER -> "Mikro"
            CadScaleUnit.NANOMETER -> "Nano"
            CadScaleUnit.PICOMETER -> "Piko"
            CadScaleUnit.MILLIMETER -> "Detail"
        }
        return CadSubWorld(
            id = id,
            title = "${parentShape.label} · $prefix (${nextUnit.symbol})",
            scaleUnit = nextUnit,
            depthLevel = nextDepthLevel,
            shapes = listOf(
                CadShapeItem(
                    type = if (parentShape.type == CadShapeType.CIRCLE) CadShapeType.CIRCLE else CadShapeType.HEXAGON,
                    label = "${prefix}-Kern",
                    xMm = 0f,
                    yMm = 0f,
                    widthMm = 48.0f,
                    heightMm = 48.0f,
                    depthMm = 14.0f,
                    extruded = true,
                    cornerStyle = CadCornerStyle.FILLET,
                    cornerRadiusMm = 3.0f,
                    topEdgeStyle = CadCornerStyle.CHAMFER,
                    topEdgeSizeMm = 1.8f,
                    colorHex = 0xFF22D3EEL
                ),
                CadShapeItem(
                    type = CadShapeType.CIRCLE,
                    label = "${prefix}-Säule",
                    xMm = 0f,
                    yMm = 0f,
                    zOffsetMm = 14.0f,
                    widthMm = 20.0f,
                    heightMm = 20.0f,
                    depthMm = 18.0f,
                    extruded = true,
                    topEdgeStyle = CadCornerStyle.FILLET,
                    topEdgeSizeMm = 2.0f,
                    colorHex = 0xFFA78BFAL
                )
            )
        )
    }

    // =========================================================================
    // JSON PROJECT PERSISTENCE (SwipeDeck/CAD/*.cad.json) — Backward Compatible
    // =========================================================================

    private fun shapeToJson(sh: CadShapeItem): JSONObject = JSONObject().apply {
        put("id", sh.id)
        put("type", sh.type.name)
        put("label", sh.label)
        put("xMm", sh.xMm.toDouble())
        put("yMm", sh.yMm.toDouble())
        put("zOffsetMm", sh.zOffsetMm.toDouble())
        put("widthMm", sh.widthMm.toDouble())
        put("heightMm", sh.heightMm.toDouble())
        put("depthMm", sh.depthMm.toDouble())
        put("extruded", sh.extruded)
        put("rotationDeg", sh.rotationDeg.toDouble())
        if (abs(sh.tiltXDeg) > 0.001f) put("tiltXDeg", sh.tiltXDeg.toDouble())
        if (abs(sh.tiltYDeg) > 0.001f) put("tiltYDeg", sh.tiltYDeg.toDouble())
        if (abs(sh.taperTopScale - 1.0f) > 0.001f) put("taperTopScale", sh.taperTopScale.toDouble())
        if (abs(sh.twistDeg) > 0.001f) put("twistDeg", sh.twistDeg.toDouble())
        if (abs(sh.bendDeg) > 0.001f) put("bendDeg", sh.bendDeg.toDouble())
        if (sh.isBooleanCut) put("isBooleanCut", true)
        if (sh.closedRingLoop) put("closedRingLoop", true)
        if (!sh.sketchPlaneId.isNullOrBlank()) put("sketchPlaneId", sh.sketchPlaneId)
        if (sh.customMeshRings.isNotEmpty()) {
            put("customMeshRings", JSONArray().apply {
                sh.customMeshRings.forEach { ring ->
                    put(JSONArray().apply {
                        ring.forEach { pt ->
                            put(JSONArray().put(pt.x.toDouble()).put(pt.y.toDouble()).put(pt.z.toDouble()))
                        }
                    })
                }
            })
        }
        if (sh.customMeshTriangles.isNotEmpty()) {
            put("customMeshTriangles", JSONArray().apply {
                sh.customMeshTriangles.forEach { t ->
                    put(
                        JSONArray()
                            .put(t.ax.toDouble()).put(t.ay.toDouble()).put(t.az.toDouble())
                            .put(t.bx.toDouble()).put(t.by.toDouble()).put(t.bz.toDouble())
                            .put(t.cx.toDouble()).put(t.cy.toDouble()).put(t.cz.toDouble())
                    )
                }
            })
        }
        put("cornerStyle", sh.cornerStyle.name)
        put("cornerRadiusMm", sh.cornerRadiusMm.toDouble())
        put("topEdgeStyle", sh.topEdgeStyle.name)
        put("topEdgeSizeMm", sh.topEdgeSizeMm.toDouble())
        put("hollow", sh.hollow)
        put("wallMm", sh.wallMm.toDouble())
        put("colorHex", sh.colorHex)
        if (!sh.textureUri.isNullOrBlank()) put("textureUri", sh.textureUri)
        put("textureWrapMode", sh.textureWrapMode.name)
        put("textureRotationDeg", sh.textureRotationDeg.toDouble())
        if (!sh.subWorldId.isNullOrBlank()) put("subWorldId", sh.subWorldId)
        if (sh.customPoints.isNotEmpty()) {
            put("customPoints", JSONArray().apply {
                sh.customPoints.forEach { pt ->
                    put(JSONObject().put("x", pt.x.toDouble()).put("y", pt.y.toDouble()))
                }
            })
        }
    }

    private fun jsonToShape(o: JSONObject): CadShapeItem {
        val type = CadShapeType.entries.firstOrNull { it.name == o.optString("type") }
            ?: CadShapeType.RECTANGLE
        val cornerRadius = o.optDouble("cornerRadiusMm", 0.0).toFloat()
        val cornerStyleStr = o.optString("cornerStyle", "")
        val cornerStyle = CadCornerStyle.entries.firstOrNull { it.name == cornerStyleStr }
            ?: if (cornerRadius > 0.05f) CadCornerStyle.FILLET else CadCornerStyle.SHARP
        val topEdgeStyle = CadCornerStyle.entries.firstOrNull { it.name == o.optString("topEdgeStyle") }
            ?: CadCornerStyle.SHARP
        val wrapMode = CadTextureWrapMode.entries.firstOrNull { it.name == o.optString("textureWrapMode") }
            ?: CadTextureWrapMode.NONE
        val customArr = o.optJSONArray("customPoints")
        val customPts = buildList {
            if (customArr != null) {
                for (j in 0 until customArr.length()) {
                    val po = customArr.optJSONObject(j) ?: continue
                    add(CadPoint2D(po.optDouble("x", 0.0).toFloat(), po.optDouble("y", 0.0).toFloat()))
                }
            }
        }
        val ringsArr = o.optJSONArray("customMeshRings")
        val customRings = buildList<List<CadPoint3D>> {
            if (ringsArr != null) {
                for (r in 0 until ringsArr.length()) {
                    val rArr = ringsArr.optJSONArray(r) ?: continue
                    val ring = buildList {
                        for (v in 0 until rArr.length()) {
                            val va = rArr.optJSONArray(v) ?: continue
                            if (va.length() >= 3) {
                                add(CadPoint3D(va.optDouble(0, 0.0).toFloat(), va.optDouble(1, 0.0).toFloat(), va.optDouble(2, 0.0).toFloat()))
                            }
                        }
                    }
                    if (ring.size >= 3) add(ring)
                }
            }
        }
        val trisArr = o.optJSONArray("customMeshTriangles")
        val customTris = buildList {
            if (trisArr != null) {
                for (i in 0 until trisArr.length()) {
                    val ta = trisArr.optJSONArray(i) ?: continue
                    if (ta.length() >= 9) {
                        add(
                            CadTri3D(
                                ta.optDouble(0, 0.0).toFloat(), ta.optDouble(1, 0.0).toFloat(), ta.optDouble(2, 0.0).toFloat(),
                                ta.optDouble(3, 0.0).toFloat(), ta.optDouble(4, 0.0).toFloat(), ta.optDouble(5, 0.0).toFloat(),
                                ta.optDouble(6, 0.0).toFloat(), ta.optDouble(7, 0.0).toFloat(), ta.optDouble(8, 0.0).toFloat()
                            )
                        )
                    }
                }
            }
        }
        return CadShapeItem(
            id = o.optString("id", UUID.randomUUID().toString().take(8)),
            type = type,
            label = o.optString("label", type.shortLabel),
            xMm = o.optDouble("xMm", 0.0).toFloat(),
            yMm = o.optDouble("yMm", 0.0).toFloat(),
            zOffsetMm = o.optDouble("zOffsetMm", 0.0).toFloat(),
            widthMm = o.optDouble("widthMm", 40.0).toFloat(),
            heightMm = o.optDouble("heightMm", 30.0).toFloat(),
            depthMm = o.optDouble("depthMm", 10.0).toFloat(),
            extruded = o.optBoolean("extruded", true),
            rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
            tiltXDeg = o.optDouble("tiltXDeg", 0.0).toFloat(),
            tiltYDeg = o.optDouble("tiltYDeg", 0.0).toFloat(),
            taperTopScale = o.optDouble("taperTopScale", 1.0).toFloat(),
            twistDeg = o.optDouble("twistDeg", 0.0).toFloat(),
            bendDeg = o.optDouble("bendDeg", 0.0).toFloat(),
            isBooleanCut = o.optBoolean("isBooleanCut", false),
            closedRingLoop = o.optBoolean("closedRingLoop", false),
            sketchPlaneId = o.optString("sketchPlaneId", "").ifBlank { null },
            customMeshRings = customRings,
            customMeshTriangles = customTris,
            cornerStyle = cornerStyle,
            cornerRadiusMm = cornerRadius,
            topEdgeStyle = topEdgeStyle,
            topEdgeSizeMm = o.optDouble("topEdgeSizeMm", 0.0).toFloat(),
            hollow = o.optBoolean("hollow", false),
            wallMm = o.optDouble("wallMm", 4.0).toFloat(),
            customPoints = customPts,
            textureUri = o.optString("textureUri", "").ifBlank { null },
            textureWrapMode = wrapMode,
            textureRotationDeg = o.optDouble("textureRotationDeg", 0.0).toFloat(),
            subWorldId = o.optString("subWorldId", "").ifBlank { null },
            colorHex = o.optLong("colorHex", type.defaultColorHex)
        )
    }

    fun saveProject(workspaceRoot: File, project: CadProject): File {
        val root = JSONObject().apply {
            put("id", project.id)
            put("name", project.name)
            put("gridSnapMm", project.gridSnapMm.toDouble())
            put("snapEnabled", project.snapEnabled)
            put("scaleUnit", project.scaleUnit.name)
            put("activePlaneId", project.activePlaneId)
            put("updatedAt", System.currentTimeMillis())
            put("shapes", JSONArray().apply {
                project.shapes.forEach { put(shapeToJson(it)) }
            })
            if (project.sketchPlanes.isNotEmpty()) {
                put("sketchPlanes", JSONArray().apply {
                    project.sketchPlanes.forEach { pl ->
                        put(JSONObject().apply {
                            put("id", pl.id)
                            put("name", pl.name)
                            put("originX", pl.originX.toDouble())
                            put("originY", pl.originY.toDouble())
                            put("originZ", pl.originZ.toDouble())
                            put("pitchDeg", pl.pitchDeg.toDouble())
                            put("rollDeg", pl.rollDeg.toDouble())
                            put("yawDeg", pl.yawDeg.toDouble())
                            put("sizeMm", pl.sizeMm.toDouble())
                            put("colorHex", pl.colorHex)
                        })
                    }
                })
            }
            if (project.subWorlds.isNotEmpty()) {
                put("subWorlds", JSONArray().apply {
                    project.subWorlds.values.forEach { sw ->
                        put(JSONObject().apply {
                            put("id", sw.id)
                            put("title", sw.title)
                            put("scaleUnit", sw.scaleUnit.name)
                            put("depthLevel", sw.depthLevel)
                            put("shapes", JSONArray().apply {
                                sw.shapes.forEach { put(shapeToJson(it)) }
                            })
                        })
                    }
                })
            }
        }
        val out = File(cadDir(workspaceRoot), "${slugify(project.name)}.cad.json")
        out.writeText(root.toString(2), Charsets.UTF_8)
        return out
    }

    fun loadAllProjects(workspaceRoot: File): List<CadProject> {
        return cadDir(workspaceRoot).listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".cad.json") }
            .sortedByDescending { it.lastModified() }
            .mapNotNull { loadProjectFile(it) }
    }

    fun loadProjectFile(file: File): CadProject? = runCatching {
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val arr = root.optJSONArray("shapes") ?: JSONArray()
        val shapes = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(jsonToShape(o))
            }
        }
        val subWorldsMap = linkedMapOf<String, CadSubWorld>()
        val subArr = root.optJSONArray("subWorlds")
        if (subArr != null) {
            for (i in 0 until subArr.length()) {
                val so = subArr.optJSONObject(i) ?: continue
                val swId = so.optString("id", "")
                if (swId.isBlank()) continue
                val swShapesArr = so.optJSONArray("shapes") ?: JSONArray()
                val swShapes = buildList {
                    for (j in 0 until swShapesArr.length()) {
                        val jo = swShapesArr.optJSONObject(j) ?: continue
                        add(jsonToShape(jo))
                    }
                }
                val unit = CadScaleUnit.entries.firstOrNull { it.name == so.optString("scaleUnit") }
                    ?: CadScaleUnit.MICROMETER
                subWorldsMap[swId] = CadSubWorld(
                    id = swId,
                    title = so.optString("title", "3D-Innenwelt"),
                    scaleUnit = unit,
                    depthLevel = so.optInt("depthLevel", 1),
                    shapes = swShapes
                )
            }
        }
        val planesArr = root.optJSONArray("sketchPlanes")
        val loadedPlanes = buildList {
            if (planesArr != null) {
                for (i in 0 until planesArr.length()) {
                    val po = planesArr.optJSONObject(i) ?: continue
                    add(
                        CadSketchPlane(
                            id = po.optString("id", "plane_$i"),
                            name = po.optString("name", "Ebene ${i + 1}"),
                            originX = po.optDouble("originX", 0.0).toFloat(),
                            originY = po.optDouble("originY", 0.0).toFloat(),
                            originZ = po.optDouble("originZ", 0.0).toFloat(),
                            pitchDeg = po.optDouble("pitchDeg", 0.0).toFloat(),
                            rollDeg = po.optDouble("rollDeg", 0.0).toFloat(),
                            yawDeg = po.optDouble("yawDeg", 0.0).toFloat(),
                            sizeMm = po.optDouble("sizeMm", 72.0).toFloat(),
                            colorHex = po.optLong("colorHex", 0xFF38BDF8L)
                        )
                    )
                }
            }
        }.ifEmpty { defaultCadSketchPlanes() }
        val rootUnit = CadScaleUnit.entries.firstOrNull { it.name == root.optString("scaleUnit") }
            ?: CadScaleUnit.MILLIMETER
        CadProject(
            id = root.optString("id", UUID.randomUUID().toString().take(8)),
            name = root.optString("name", file.name.removeSuffix(".cad.json")),
            gridSnapMm = root.optDouble("gridSnapMm", 1.0).toFloat(),
            snapEnabled = root.optBoolean("snapEnabled", true),
            scaleUnit = rootUnit,
            shapes = shapes,
            subWorlds = subWorldsMap,
            sketchPlanes = loadedPlanes,
            activePlaneId = root.optString("activePlaneId", loadedPlanes.first().id),
            updatedAt = root.optLong("updatedAt", file.lastModified())
        )
    }.getOrNull()

    private fun slugify(raw: String): String =
        raw.trim()
            .replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]+"), "_")
            .trim('_')
            .ifBlank { "Bauteil" }

    private fun escapeXml(raw: String): String =
        raw.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}

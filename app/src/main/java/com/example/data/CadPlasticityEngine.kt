package com.example.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

enum class CadObjectEdgeKind(val label: String, val isClosedDefault: Boolean) {
    TOP_PERIMETER("Oberkante ringsum", true),
    BOTTOM_PERIMETER("Unterkante ringsum", true),
    FRONT_EDGE("Vorderkante", false),
    BACK_EDGE("Hinterkante", false),
    LEFT_EDGE("Linke Kante", false),
    RIGHT_EDGE("Rechte Kante", false),
    VERTICAL_EDGE("Vertikale Kante", false),
    HELIX_SPIRAL("3D-Helix / Spirale", false),
    SPLINE_S_CURVE("3D S-Kurve (Spline)", false)
}

enum class CadSweepProfileKind(val label: String) {
    CIRCLE("Rohr / Rund"),
    RECT_GROOVE("Rechteck-Nut"),
    V_BEVEL("V-Nut / Fase"),
    HALF_ROUND("Hohlkehle"),
    T_SLOT("T-Nut / Profil"),
    HEXAGON("Sechskant")
}

enum class CadRevolvePreset(val label: String) {
    VASE("Vase / Kelch"),
    FUNNEL_NOZZLE("Düse / Trichter"),
    PULLEY_FLANGE("Flansch / Rolle"),
    TORUS_RING("Torus / Ring"),
    DOME_CAP("Kuppel / Haube"),
    SELECTED_SHAPE("Aktuelle Form")
}

enum class CadLoftPreset(val label: String) {
    SCENE_SHAPES("Aktive Teile (2+)"),
    CIRCLE_TO_SQUARE("Kreis → Quader"),
    HEX_TO_CIRCLE("Sechseck → Kreis"),
    ERGO_HANDLE("Ergonomischer Griff")
}

data class CadSweepCutResult(
    val updatedHostShape: CadShapeItem? = null,
    val createdShape: CadShapeItem? = null,
    val summary: String
)

/**
 * Plasticity-inspired 3D Direct Modeling Engine:
 * - Arbitrary 3D Construction / Sketch Planes (position + Euler tilt)
 * - Real 3D Object Edge Extraction & Parallel-Transport Sweep / Extrude-Cut along edges
 * - True Multi-Section 3D Loft (with seam alignment & organic waist/bulge)
 * - 3D Revolve / Lathe (90°–360°)
 * - Watertight 3D Shell (open-top hollow cup/housing with exact wall & floor thickness)
 * - Linear & Circular 3D Pattern Arrays
 */
object CadPlasticityEngine {

    // =========================================================================
    // 1. 3D CONSTRUCTION / SKETCH PLANES
    // =========================================================================

    fun createPlaneOnShapeTop(shape: CadShapeItem): CadSketchPlane {
        val topZ = CadShapeEngine.roundHundredth(shape.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(shape))
        return CadSketchPlane(
            name = "Oberseite · ${shape.label}",
            originX = shape.xMm,
            originY = shape.yMm,
            originZ = topZ,
            pitchDeg = shape.tiltXDeg,
            rollDeg = shape.tiltYDeg,
            yawDeg = shape.rotationDeg,
            sizeMm = maxOf(shape.widthMm, shape.heightMm, 48f) * 1.25f,
            colorHex = 0xFF22D3EEL
        )
    }

    fun createPlaneOnShapeSide(shape: CadShapeItem, frontSide: Boolean = true): CadSketchPlane {
        val midZ = CadShapeEngine.roundHundredth(shape.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(shape) * 0.5f)
        val offset = if (frontSide) shape.heightMm * 0.5f else shape.widthMm * 0.5f
        return if (frontSide) {
            CadSketchPlane(
                name = "Front · ${shape.label}",
                originX = shape.xMm,
                originY = CadShapeEngine.roundHundredth(shape.yMm + offset),
                originZ = midZ,
                pitchDeg = 90f,
                rollDeg = 0f,
                yawDeg = shape.rotationDeg,
                sizeMm = maxOf(shape.widthMm, shape.depthMm, 44f) * 1.25f,
                colorHex = 0xFF34D399L
            )
        } else {
            CadSketchPlane(
                name = "Seite · ${shape.label}",
                originX = CadShapeEngine.roundHundredth(shape.xMm + offset),
                originY = shape.yMm,
                originZ = midZ,
                pitchDeg = 0f,
                rollDeg = 90f,
                yawDeg = shape.rotationDeg,
                sizeMm = maxOf(shape.heightMm, shape.depthMm, 44f) * 1.25f,
                colorHex = 0xFFF59E0BL
            )
        }
    }

    fun createAngledPlaneOnShape(shape: CadShapeItem, tiltDeg: Float = 45f): CadSketchPlane {
        val topZ = CadShapeEngine.roundHundredth(shape.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(shape))
        return CadSketchPlane(
            name = "Schräg ${tiltDeg.toInt()}° · ${shape.label}",
            originX = shape.xMm,
            originY = shape.yMm,
            originZ = topZ,
            pitchDeg = tiltDeg,
            rollDeg = 0f,
            yawDeg = shape.rotationDeg,
            sizeMm = maxOf(shape.widthMm, shape.heightMm, 52f) * 1.2f,
            colorHex = 0xFFA78BFAL
        )
    }

    fun placeShapeOnPlane(
        plane: CadSketchPlane,
        type: CadShapeType,
        widthMm: Float = 24f,
        heightMm: Float = 24f,
        depthMm: Float = 14f,
        isCut: Boolean = false,
        customLabel: String? = null
    ): CadShapeItem {
        val label = customLabel ?: if (isCut) {
            "Cut (${plane.name.take(12)})"
        } else {
            "${type.shortLabel} @ ${plane.name.take(12)}"
        }
        return CadShapeItem(
            type = type,
            label = label,
            xMm = CadShapeEngine.roundHundredth(plane.originX),
            yMm = CadShapeEngine.roundHundredth(plane.originY),
            zOffsetMm = CadShapeEngine.roundHundredth(plane.originZ),
            widthMm = CadShapeEngine.roundHundredth(widthMm.coerceAtLeast(1f)),
            heightMm = CadShapeEngine.roundHundredth(heightMm.coerceAtLeast(1f)),
            depthMm = CadShapeEngine.roundHundredth(depthMm.coerceAtLeast(0.5f)),
            extruded = true,
            rotationDeg = plane.yawDeg,
            tiltXDeg = plane.pitchDeg,
            tiltYDeg = plane.rollDeg,
            isBooleanCut = isCut,
            sketchPlaneId = plane.id,
            colorHex = if (isCut) 0xFFEF4444L else plane.colorHex
        )
    }

    // =========================================================================
    // 2. OBJECT EDGE EXTRACTION + PARALLEL-TRANSPORT 3D SWEEP / EXTRUDE-CUT
    // =========================================================================

    fun extractObjectEdgePath(shape: CadShapeItem, edgeKind: CadObjectEdgeKind): Pair<List<CadPoint3D>, Boolean> {
        val rings = CadShapeEngine.buildWorldRings3D(shape, circleSegments = 24)
        val botRing = rings.firstOrNull()?.vertices.orEmpty()
        val topRing = rings.lastOrNull()?.vertices.orEmpty()
        val depth = CadShapeEngine.effectiveExtrudeDepth(shape).coerceAtLeast(10f)

        return when (edgeKind) {
            CadObjectEdgeKind.TOP_PERIMETER -> {
                if (topRing.size >= 3) resamplePath3D(topRing, 32, closed = true) to true
                else defaultPerimeter(shape, shape.zOffsetMm + depth) to true
            }
            CadObjectEdgeKind.BOTTOM_PERIMETER -> {
                if (botRing.size >= 3) resamplePath3D(botRing, 32, closed = true) to true
                else defaultPerimeter(shape, shape.zOffsetMm) to true
            }
            CadObjectEdgeKind.FRONT_EDGE -> {
                val p1 = localToWorld(shape, -shape.widthMm * 0.5f, shape.heightMm * 0.5f, depth)
                val p2 = localToWorld(shape, shape.widthMm * 0.5f, shape.heightMm * 0.5f, depth)
                subdivideSegment3D(p1, p2, 16) to false
            }
            CadObjectEdgeKind.BACK_EDGE -> {
                val p1 = localToWorld(shape, shape.widthMm * 0.5f, -shape.heightMm * 0.5f, depth)
                val p2 = localToWorld(shape, -shape.widthMm * 0.5f, -shape.heightMm * 0.5f, depth)
                subdivideSegment3D(p1, p2, 16) to false
            }
            CadObjectEdgeKind.LEFT_EDGE -> {
                val p1 = localToWorld(shape, -shape.widthMm * 0.5f, -shape.heightMm * 0.5f, depth)
                val p2 = localToWorld(shape, -shape.widthMm * 0.5f, shape.heightMm * 0.5f, depth)
                subdivideSegment3D(p1, p2, 16) to false
            }
            CadObjectEdgeKind.RIGHT_EDGE -> {
                val p1 = localToWorld(shape, shape.widthMm * 0.5f, shape.heightMm * 0.5f, depth)
                val p2 = localToWorld(shape, shape.widthMm * 0.5f, -shape.heightMm * 0.5f, depth)
                subdivideSegment3D(p1, p2, 16) to false
            }
            CadObjectEdgeKind.VERTICAL_EDGE -> {
                val p1 = localToWorld(shape, shape.widthMm * 0.5f, shape.heightMm * 0.5f, 0f)
                val p2 = localToWorld(shape, shape.widthMm * 0.5f, shape.heightMm * 0.5f, depth)
                subdivideSegment3D(p1, p2, 16) to false
            }
            CadObjectEdgeKind.HELIX_SPIRAL -> {
                val r = (maxOf(shape.widthMm, shape.heightMm) * 0.52f).coerceAtLeast(8f)
                val h = maxOf(depth, 24f)
                val turns = 2.0f
                val steps = 36
                val pts = (0..steps).map { i ->
                    val t = i.toFloat() / steps.toFloat()
                    val ang = 2.0 * PI * turns * t
                    localToWorld(shape, (cos(ang) * r).toFloat(), (sin(ang) * r).toFloat(), h * t)
                }
                pts to false
            }
            CadObjectEdgeKind.SPLINE_S_CURVE -> {
                val span = maxOf(shape.widthMm, 44f)
                val amp = maxOf(shape.heightMm * 0.35f, 10f)
                val ctrl = listOf(
                    localToWorld(shape, -span * 0.55f, -amp * 0.4f, depth),
                    localToWorld(shape, -span * 0.18f, amp, depth + 4f),
                    localToWorld(shape, span * 0.18f, -amp, depth + 4f),
                    localToWorld(shape, span * 0.55f, amp * 0.4f, depth)
                )
                evaluateCatmullRom3D(ctrl, stepsPerSegment = 8) to false
            }
        }
    }

    fun sweepProfileAlongEdge(
        hostShape: CadShapeItem,
        edgeKind: CadObjectEdgeKind,
        profileKind: CadSweepProfileKind,
        profileWidthMm: Float,
        profileDepthMm: Float,
        isCut: Boolean,
        carvePerimeterIntoHost: Boolean = true
    ): CadSweepCutResult {
        val w = profileWidthMm.coerceIn(0.6f, 24f)
        val d = profileDepthMm.coerceIn(0.6f, 24f)

        // Real physical geometry carve directly on the host object when cutting along Top/Bottom perimeter!
        if (isCut && carvePerimeterIntoHost &&
            (edgeKind == CadObjectEdgeKind.TOP_PERIMETER || edgeKind == CadObjectEdgeKind.BOTTOM_PERIMETER) &&
            hostShape.customMeshRings.isEmpty() && hostShape.extruded
        ) {
            val carved = carvePerimeterChannelIntoShape(hostShape, edgeKind == CadObjectEdgeKind.TOP_PERIMETER, profileKind, w, d)
            return CadSweepCutResult(
                updatedHostShape = carved,
                createdShape = null,
                summary = "Extrude-Cut (${profileKind.label} ${CadShapeEngine.formatMm(w)}×${CadShapeEngine.formatMm(d)} mm) direkt in ${hostShape.label} gefräst"
            )
        }

        val (pathPts, closedLoop) = extractObjectEdgePath(hostShape, edgeKind)
        if (pathPts.size < 2) {
            return CadSweepCutResult(summary = "Pfad zu kurz für Sweep")
        }

        val profile2D = buildSweepProfile2D(profileKind, w, d)
        val worldRings = buildParallelTransportSweepRings(pathPts, profile2D, closedLoop)
        val sweptShape = ringsToCadShapeItem(
            worldRings = worldRings,
            closedLoop = closedLoop,
            label = if (isCut) "Cut · ${edgeKind.label}" else "Sweep · ${profileKind.label}",
            isCut = isCut,
            colorHex = if (isCut) 0xFFEF4444L else 0xFF38BDF8L
        )
        return CadSweepCutResult(
            updatedHostShape = null,
            createdShape = sweptShape,
            summary = if (isCut) {
                "Extrude-Cut entlang ${edgeKind.label} erzeugt"
            } else {
                "3D-Sweep (${profileKind.label}) entlang ${edgeKind.label} erzeugt"
            }
        )
    }

    /**
     * Carves an actual recessed groove / bevel / cove step directly along the top or bottom perimeter
     * of a solid into watertight 3D mesh rings so it is visibly carved AND STL-printable!
     */
    private fun carvePerimeterChannelIntoShape(
        host: CadShapeItem,
        isTop: Boolean,
        profileKind: CadSweepProfileKind,
        cutW: Float,
        cutD: Float
    ): CadShapeItem {
        val base = CadShapeEngine.localOutlinePoints(host, circleSegments = 28)
        val depth = CadShapeEngine.effectiveExtrudeDepth(host).coerceAtLeast(2f)
        val safeW = cutW.coerceAtMost(minOf(host.widthMm, host.heightMm) * 0.35f)
        val safeD = cutD.coerceAtMost(depth * 0.45f)

        fun scalePoly(poly: List<CadPoint2D>, inset: Float): List<CadPoint2D> {
            val hw = (host.widthMm * 0.5f).coerceAtLeast(1f)
            val hh = (host.heightMm * 0.5f).coerceAtLeast(1f)
            val sx = ((hw - inset) / hw).coerceIn(0.15f, 1.2f)
            val sy = ((hh - inset) / hh).coerceIn(0.15f, 1.2f)
            return poly.map { CadPoint2D(it.x * sx, it.y * sy) }
        }

        val slicePairs = mutableListOf<Pair<Float, List<CadPoint2D>>>()
        if (isTop) {
            slicePairs.add(0f to base)
            val zStart = (depth - safeD).coerceAtLeast(0.2f)
            slicePairs.add(zStart to base)
            when (profileKind) {
                CadSweepProfileKind.RECT_GROOVE, CadSweepProfileKind.T_SLOT -> {
                    // Stepped rabbet / undercut channel
                    slicePairs.add(zStart + 0.05f to scalePoly(base, safeW))
                    if (profileKind == CadSweepProfileKind.T_SLOT) {
                        slicePairs.add(zStart + safeD * 0.55f to scalePoly(base, safeW * 0.55f))
                    }
                    slicePairs.add(depth to scalePoly(base, safeW))
                }
                CadSweepProfileKind.HALF_ROUND, CadSweepProfileKind.CIRCLE -> {
                    // Concave cove flute carved inward into the edge
                    val steps = 5
                    for (s in 1..steps) {
                        val theta = (PI / 2.0) * (s.toDouble() / steps.toDouble())
                        val z = zStart + (safeD * (1.0 - cos(theta))).toFloat()
                        val inset = (safeW * sin(theta)).toFloat()
                        slicePairs.add(z to scalePoly(base, inset))
                    }
                }
                else -> {
                    // Clean linear bevel / V-cut
                    slicePairs.add(depth to scalePoly(base, safeW))
                }
            }
        } else {
            // Bottom edge carve
            when (profileKind) {
                CadSweepProfileKind.RECT_GROOVE, CadSweepProfileKind.T_SLOT -> {
                    slicePairs.add(0f to scalePoly(base, safeW))
                    slicePairs.add(safeD to scalePoly(base, safeW))
                    slicePairs.add(safeD + 0.05f to base)
                }
                CadSweepProfileKind.HALF_ROUND, CadSweepProfileKind.CIRCLE -> {
                    val steps = 5
                    for (s in 0..steps) {
                        val theta = (PI / 2.0) * (s.toDouble() / steps.toDouble())
                        val z = (safeD * sin(theta)).toFloat()
                        val inset = (safeW * cos(theta)).toFloat()
                        slicePairs.add(z to scalePoly(base, inset))
                    }
                }
                else -> {
                    slicePairs.add(0f to scalePoly(base, safeW))
                    slicePairs.add(safeD to base)
                }
            }
            slicePairs.add(depth to base)
        }

        val localRings = slicePairs.map { (z, poly) ->
            poly.map { CadPoint3D(it.x, it.y, z) }
        }
        return host.copy(
            label = if (host.label.contains("Cut")) host.label else "${host.label} (Kanten-Cut)",
            customMeshRings = localRings,
            closedRingLoop = false
        )
    }

    private fun buildSweepProfile2D(kind: CadSweepProfileKind, w: Float, d: Float): List<CadPoint2D> {
        val hw = w * 0.5f
        val hd = d * 0.5f
        return when (kind) {
            CadSweepProfileKind.CIRCLE -> (0 until 12).map { i ->
                val a = 2.0 * PI * i / 12.0
                CadPoint2D((cos(a) * hw).toFloat(), (sin(a) * hd).toFloat())
            }
            CadSweepProfileKind.RECT_GROOVE -> listOf(
                CadPoint2D(-hw, -hd), CadPoint2D(hw, -hd),
                CadPoint2D(hw, hd), CadPoint2D(-hw, hd)
            )
            CadSweepProfileKind.V_BEVEL -> listOf(
                CadPoint2D(0f, -hd), CadPoint2D(hw, hd), CadPoint2D(-hw, hd)
            )
            CadSweepProfileKind.HALF_ROUND -> buildList {
                add(CadPoint2D(-hw, 0f))
                for (i in 0..8) {
                    val a = PI * (i.toDouble() / 8.0)
                    add(CadPoint2D((cos(a) * hw).toFloat(), (sin(a) * hd).toFloat()))
                }
            }
            CadSweepProfileKind.T_SLOT -> listOf(
                CadPoint2D(-hw * 0.42f, -hd),
                CadPoint2D(hw * 0.42f, -hd),
                CadPoint2D(hw * 0.42f, 0f),
                CadPoint2D(hw, 0f),
                CadPoint2D(hw, hd),
                CadPoint2D(-hw, hd),
                CadPoint2D(-hw, 0f),
                CadPoint2D(-hw * 0.42f, 0f)
            )
            CadSweepProfileKind.HEXAGON -> (0 until 6).map { i ->
                val a = 2.0 * PI * i / 6.0
                CadPoint2D((cos(a) * hw).toFloat(), (sin(a) * hd).toFloat())
            }
        }
    }

    /**
     * Parallel-Transport (Bishop) Frame Sweeper: smoothly sweeps a 2D cross-section along ANY 3D curve
     * without gimbal-lock flips.
     */
    private fun buildParallelTransportSweepRings(
        path: List<CadPoint3D>,
        profile: List<CadPoint2D>,
        closedLoop: Boolean
    ): List<List<CadPoint3D>> {
        val n = path.size
        if (n < 2 || profile.size < 3) return emptyList()

        fun tangentAt(idx: Int): CadPoint3D {
            val prev = if (closedLoop) path[(idx - 1 + n) % n] else path[(idx - 1).coerceAtLeast(0)]
            val next = if (closedLoop) path[(idx + 1) % n] else path[(idx + 1).coerceAtMost(n - 1)]
            return normalize3D(sub3D(next, prev))
        }

        var tPrev = tangentAt(0)
        // Pick an initial normal perpendicular to tPrev
        val upRef = if (abs(tPrev.z) < 0.9f) CadPoint3D(0f, 0f, 1f) else CadPoint3D(1f, 0f, 0f)
        var normal = normalize3D(cross3D(upRef, tPrev))
        var binormal = normalize3D(cross3D(tPrev, normal))

        val rings = ArrayList<List<CadPoint3D>>(n)
        for (i in 0 until n) {
            val tCurr = tangentAt(i)
            if (i > 0) {
                val axis = cross3D(tPrev, tCurr)
                val axisLen = length3D(axis)
                if (axisLen > 1e-4f) {
                    val unitAxis = scale3D(axis, 1f / axisLen)
                    val dot = dot3D(tPrev, tCurr).coerceIn(-1f, 1f)
                    val angle = kotlin.math.acos(dot.toDouble()).toFloat()
                    normal = normalize3D(rotateAroundAxis3D(normal, unitAxis, angle))
                    binormal = normalize3D(cross3D(tCurr, normal))
                }
                tPrev = tCurr
            }
            val center = path[i]
            val ring = profile.map { pt ->
                CadPoint3D(
                    x = center.x + normal.x * pt.x + binormal.x * pt.y,
                    y = center.y + normal.y * pt.x + binormal.y * pt.y,
                    z = center.z + normal.z * pt.x + binormal.z * pt.y
                )
            }
            rings.add(ring)
        }
        return rings
    }

    // =========================================================================
    // 3. MULTI-SECTION 3D LOFT
    // =========================================================================

    fun buildMultiSectionLoft(
        preset: CadLoftPreset,
        sceneShapes: List<CadShapeItem>,
        heightMm: Float = 36f,
        waistBulge: Float = 0f,
        intermediateSteps: Int = 10
    ): CadShapeItem {
        val sections: List<List<CadPoint3D>> = when (preset) {
            CadLoftPreset.SCENE_SHAPES -> {
                val solids = sceneShapes.filter { it.type != CadShapeType.HOLE && !it.isBooleanCut }
                    .sortedBy { it.zOffsetMm }
                if (solids.size >= 2) {
                    solids.map { sh ->
                        val ring = CadShapeEngine.buildWorldRings3D(sh, circleSegments = 24).firstOrNull()?.vertices
                            ?: defaultPerimeter(sh, sh.zOffsetMm)
                        resamplePath3D(ring, 28, closed = true)
                    }
                } else {
                    presetLoftSections(CadLoftPreset.CIRCLE_TO_SQUARE, heightMm)
                }
            }
            else -> presetLoftSections(preset, heightMm)
        }

        // Align seams between adjacent sections so loft walls never twist awkwardly
        val aligned = mutableListOf(sections.first())
        for (i in 1 until sections.size) {
            aligned.add(alignClosedRingSeam(aligned.last(), sections[i]))
        }

        // Smooth interpolation across all sections with optional waist/bulge curve
        val allRings = mutableListOf<List<CadPoint3D>>()
        val segCount = (aligned.size - 1).coerceAtLeast(1)
        val totalRings = segCount * intermediateSteps
        for (sec in 0 until segCount) {
            val r0 = aligned[sec]
            val r1 = aligned[sec + 1]
            val startStep = if (sec == 0) 0 else 1
            for (st in startStep..intermediateSteps) {
                val localT = st.toFloat() / intermediateSteps.toFloat()
                // Smoothstep blend for organic Plasticity look
                val smoothT = localT * localT * (3f - 2f * localT)
                val globalT = (sec * intermediateSteps + st).toFloat() / totalRings.toFloat()
                val bulgeScale = (1f + waistBulge * sin(PI * globalT).toFloat()).coerceIn(0.35f, 1.85f)

                val midCx = (r0.map { it.x }.average() * (1 - smoothT) + r1.map { it.x }.average() * smoothT).toFloat()
                val midCy = (r0.map { it.y }.average() * (1 - smoothT) + r1.map { it.y }.average() * smoothT).toFloat()
                val ring = r0.indices.map { vi ->
                    val a = r0[vi]; val b = r1[vi]
                    val lx = a.x + (b.x - a.x) * smoothT
                    val ly = a.y + (b.y - a.y) * smoothT
                    val lz = a.z + (b.z - a.z) * localT
                    CadPoint3D(
                        x = midCx + (lx - midCx) * bulgeScale,
                        y = midCy + (ly - midCy) * bulgeScale,
                        z = lz
                    )
                }
                allRings.add(ring)
            }
        }

        return ringsToCadShapeItem(
            worldRings = allRings,
            closedLoop = false,
            label = "Loft · ${preset.label}",
            isCut = false,
            colorHex = 0xFFA78BFAL
        )
    }

    private fun presetLoftSections(preset: CadLoftPreset, heightMm: Float): List<List<CadPoint3D>> {
        val h = heightMm.coerceIn(10f, 120f)
        fun circleRing(r: Float, z: Float, rxScale: Float = 1f) = (0 until 28).map { i ->
            val a = 2.0 * PI * i / 28.0
            CadPoint3D((cos(a) * r * rxScale).toFloat(), (sin(a) * r).toFloat(), z)
        }
        fun rectRing(hw: Float, hh: Float, z: Float): List<CadPoint3D> {
            val corners = listOf(
                CadPoint3D(-hw, -hh, z), CadPoint3D(hw, -hh, z),
                CadPoint3D(hw, hh, z), CadPoint3D(-hw, hh, z)
            )
            return resamplePath3D(corners, 28, closed = true)
        }
        fun hexRing(r: Float, z: Float): List<CadPoint3D> {
            val corners = (0 until 6).map { i ->
                val a = 2.0 * PI * i / 6.0
                CadPoint3D((cos(a) * r).toFloat(), (sin(a) * r).toFloat(), z)
            }
            return resamplePath3D(corners, 28, closed = true)
        }
        return when (preset) {
            CadLoftPreset.HEX_TO_CIRCLE -> listOf(hexRing(22f, 0f), circleRing(14f, h))
            CadLoftPreset.ERGO_HANDLE -> listOf(
                circleRing(13f, 0f, 1.35f),
                circleRing(9.5f, h * 0.42f, 1.15f),
                circleRing(14f, h * 0.8f, 1.45f),
                circleRing(11f, h, 1.25f)
            )
            else -> listOf(circleRing(18f, 0f), rectRing(16f, 16f, h))
        }
    }

    // =========================================================================
    // 4. 3D REVOLVE / LATHE (DREHKÖRPER)
    // =========================================================================

    fun buildRevolveSolid(
        preset: CadRevolvePreset,
        selectedShape: CadShapeItem?,
        sweepAngleDeg: Float = 360f,
        axisOffsetMm: Float = 0f,
        heightMm: Float = 38f
    ): CadShapeItem {
        val h = heightMm.coerceIn(10f, 120f)
        val profileRz: List<CadPoint2D> = when (preset) {
            CadRevolvePreset.VASE -> listOf(
                CadPoint2D(11f, 0f), CadPoint2D(15f, h * 0.22f), CadPoint2D(17f, h * 0.48f),
                CadPoint2D(10f, h * 0.76f), CadPoint2D(13.5f, h)
            )
            CadRevolvePreset.FUNNEL_NOZZLE -> listOf(
                CadPoint2D(20f, 0f), CadPoint2D(16f, h * 0.25f), CadPoint2D(7f, h * 0.65f),
                CadPoint2D(5.5f, h)
            )
            CadRevolvePreset.PULLEY_FLANGE -> listOf(
                CadPoint2D(18f, 0f), CadPoint2D(18f, h * 0.2f), CadPoint2D(11f, h * 0.3f),
                CadPoint2D(11f, h * 0.7f), CadPoint2D(18f, h * 0.8f), CadPoint2D(18f, h)
            )
            CadRevolvePreset.TORUS_RING -> {
                val majorR = (16f + axisOffsetMm).coerceAtLeast(8f)
                val minorR = (h * 0.18f).coerceIn(3f, 12f)
                (0 until 14).map { i ->
                    val a = 2.0 * PI * i / 14.0
                    CadPoint2D((majorR + cos(a) * minorR).toFloat(), (minorR + sin(a) * minorR).toFloat())
                }
            }
            CadRevolvePreset.DOME_CAP -> (0..8).map { i ->
                val a = (PI * 0.5) * (i.toDouble() / 8.0)
                CadPoint2D((cos(a) * 18.0).toFloat().coerceAtLeast(1.2f), (sin(a) * h * 0.75).toFloat())
            }
            CadRevolvePreset.SELECTED_SHAPE -> {
                if (selectedShape != null) {
                    val pts = CadShapeEngine.localOutlinePoints(selectedShape, 16)
                    pts.map { p -> CadPoint2D(abs(p.x) + 4f, p.y + selectedShape.heightMm * 0.5f) }
                        .sortedBy { it.y }
                        .take(16)
                } else {
                    listOf(CadPoint2D(12f, 0f), CadPoint2D(16f, h * 0.5f), CadPoint2D(10f, h))
                }
            }
        }

        val clampedAngle = sweepAngleDeg.coerceIn(45f, 360f)
        val isFullCircle = clampedAngle >= 359f
        val angularSteps = if (isFullCircle) 24 else ((clampedAngle / 15f).toInt().coerceIn(8, 24))

        val rings: List<List<CadPoint3D>> = if (preset == CadRevolvePreset.TORUS_RING) {
            // Rings are cross-sections swept around the Z-axis
            val ringCount = if (isFullCircle) angularSteps else angularSteps + 1
            (0 until ringCount).map { s ->
                val theta = Math.toRadians((clampedAngle * s.toFloat() / angularSteps.toFloat()).toDouble())
                val c = cos(theta).toFloat(); val sn = sin(theta).toFloat()
                profileRz.map { rz ->
                    val r = (rz.x + if (preset == CadRevolvePreset.TORUS_RING) 0f else axisOffsetMm).coerceAtLeast(0.5f)
                    CadPoint3D(r * c, r * sn, rz.y)
                }
            }
        } else {
            // Horizontal latitude rings stacked along Z (works seamlessly for partial & full 360°!)
            profileRz.map { rz ->
                val r = (rz.x + axisOffsetMm).coerceAtLeast(0.8f)
                if (isFullCircle) {
                    (0 until angularSteps).map { s ->
                        val theta = 2.0 * PI * s.toDouble() / angularSteps.toDouble()
                        CadPoint3D((r * cos(theta)).toFloat(), (r * sin(theta)).toFloat(), rz.y)
                    }
                } else {
                    buildList {
                        add(CadPoint3D(0f, 0f, rz.y))
                        for (s in 0..angularSteps) {
                            val theta = Math.toRadians((clampedAngle * s.toFloat() / angularSteps.toFloat()).toDouble())
                            add(CadPoint3D((r * cos(theta)).toFloat(), (r * sin(theta)).toFloat(), rz.y))
                        }
                    }
                }
            }
        }

        return ringsToCadShapeItem(
            worldRings = rings,
            closedLoop = preset == CadRevolvePreset.TORUS_RING && isFullCircle,
            label = "Revolve · ${preset.label}",
            isCut = false,
            colorHex = 0xFF34D399L
        )
    }

    // =========================================================================
    // 5. 3D SHELL (AUSHÖHLEN MIT EXAKTER WAND- & BODENSTÄRKE)
    // =========================================================================

    fun buildOpenHollowShell(
        host: CadShapeItem,
        wallMm: Float = 2.0f,
        floorMm: Float = 2.0f
    ): CadShapeItem {
        val base = CadShapeEngine.localOutlinePoints(host, circleSegments = 28)
        val depth = CadShapeEngine.effectiveExtrudeDepth(host).coerceAtLeast(4f)
        val safeWall = wallMm.coerceIn(0.6f, minOf(host.widthMm, host.heightMm) * 0.38f)
        val safeFloor = floorMm.coerceIn(0.6f, depth * 0.7f)

        val hw = (host.widthMm * 0.5f).coerceAtLeast(1f)
        val hh = (host.heightMm * 0.5f).coerceAtLeast(1f)
        val sx = ((hw - safeWall) / hw).coerceIn(0.15f, 0.96f)
        val sy = ((hh - safeWall) / hh).coerceIn(0.15f, 0.96f)
        val innerPoly = base.map { CadPoint2D(it.x * sx, it.y * sy) }

        // Watertight folded cup shell rings: outer bottom -> outer top -> inner top rim -> inner floor!
        val localRings = listOf(
            base.map { CadPoint3D(it.x, it.y, 0f) },
            base.map { CadPoint3D(it.x, it.y, depth) },
            innerPoly.map { CadPoint3D(it.x, it.y, depth) },
            innerPoly.map { CadPoint3D(it.x, it.y, safeFloor) }
        )
        return host.copy(
            label = if (host.label.contains("Shell")) host.label else "${host.label} (Shell ${CadShapeEngine.formatMm(safeWall)} mm)",
            hollow = true,
            wallMm = safeWall,
            customMeshRings = localRings,
            closedRingLoop = false
        )
    }

    // =========================================================================
    // 6. LINEAR & RADIAL 3D PATTERN ARRAYS
    // =========================================================================

    fun buildRadialArray(source: CadShapeItem, count: Int, radiusMm: Float): List<CadShapeItem> {
        val n = count.coerceIn(2, 16)
        val r = radiusMm.coerceIn(4f, 95f)
        return (1 until n).map { i ->
            val deg = (360f * i / n)
            val rad = Math.toRadians(deg.toDouble())
            source.copy(
                id = java.util.UUID.randomUUID().toString().take(8),
                label = "${source.label} #${i + 1}",
                xMm = CadShapeEngine.roundHundredth(source.xMm + (cos(rad) * r).toFloat() - r),
                yMm = CadShapeEngine.roundHundredth(source.yMm + (sin(rad) * r).toFloat()),
                rotationDeg = ((source.rotationDeg + deg) % 360f + 360f) % 360f
            )
        }
    }

    fun buildLinearArray(source: CadShapeItem, count: Int, spacingXMm: Float, spacingZMm: Float = 0f): List<CadShapeItem> {
        val n = count.coerceIn(2, 10)
        return (1 until n).map { i ->
            source.copy(
                id = java.util.UUID.randomUUID().toString().take(8),
                label = "${source.label} #${i + 1}",
                xMm = CadShapeEngine.roundHundredth(source.xMm + spacingXMm * i),
                zOffsetMm = CadShapeEngine.roundHundredth((source.zOffsetMm + spacingZMm * i).coerceAtLeast(0f))
            )
        }
    }

    // =========================================================================
    // GEOMETRY UTILITIES (3D VECTOR MATH, RESAMPLING, CATMULL-ROM SPLINES)
    // =========================================================================

    private fun ringsToCadShapeItem(
        worldRings: List<List<CadPoint3D>>,
        closedLoop: Boolean,
        label: String,
        isCut: Boolean,
        colorHex: Long
    ): CadShapeItem {
        val all = worldRings.flatten()
        val minX = all.minOfOrNull { it.x } ?: 0f
        val maxX = all.maxOfOrNull { it.x } ?: 10f
        val minY = all.minOfOrNull { it.y } ?: 0f
        val maxY = all.maxOfOrNull { it.y } ?: 10f
        val minZ = all.minOfOrNull { it.z } ?: 0f
        val maxZ = all.maxOfOrNull { it.z } ?: 10f
        val cx = CadShapeEngine.roundHundredth((minX + maxX) * 0.5f)
        val cy = CadShapeEngine.roundHundredth((minY + maxY) * 0.5f)
        val cz = CadShapeEngine.roundHundredth(minZ)
        val localRings = worldRings.map { ring ->
            ring.map { pt -> CadPoint3D(pt.x - cx, pt.y - cy, pt.z - cz) }
        }
        return CadShapeItem(
            type = CadShapeType.CUSTOM_SKETCH,
            label = label,
            xMm = cx,
            yMm = cy,
            zOffsetMm = cz,
            widthMm = CadShapeEngine.roundHundredth((maxX - minX).coerceAtLeast(2f)),
            heightMm = CadShapeEngine.roundHundredth((maxY - minY).coerceAtLeast(2f)),
            depthMm = CadShapeEngine.roundHundredth((maxZ - minZ).coerceAtLeast(2f)),
            extruded = true,
            isBooleanCut = isCut,
            closedRingLoop = closedLoop,
            customMeshRings = localRings,
            colorHex = colorHex
        )
    }

    private fun localToWorld(shape: CadShapeItem, lx: Float, ly: Float, lz: Float): CadPoint3D {
        val rot = CadShapeEngine.rotateVector3D(CadPoint3D(lx, ly, lz), shape.tiltXDeg, shape.tiltYDeg, shape.rotationDeg)
        return CadPoint3D(shape.xMm + rot.x, shape.yMm + rot.y, shape.zOffsetMm + rot.z)
    }

    private fun defaultPerimeter(shape: CadShapeItem, z: Float): List<CadPoint3D> =
        CadShapeEngine.worldOutlinePoints(shape, 24).map { CadPoint3D(it.x, it.y, z) }

    private fun subdivideSegment3D(a: CadPoint3D, b: CadPoint3D, steps: Int): List<CadPoint3D> =
        (0..steps).map { i ->
            val t = i.toFloat() / steps.toFloat()
            CadPoint3D(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t)
        }

    private fun evaluateCatmullRom3D(ctrl: List<CadPoint3D>, stepsPerSegment: Int): List<CadPoint3D> {
        if (ctrl.size < 2) return ctrl
        val padded = listOf(ctrl.first()) + ctrl + listOf(ctrl.last())
        val out = mutableListOf<CadPoint3D>()
        for (i in 1 until padded.size - 2) {
            val p0 = padded[i - 1]; val p1 = padded[i]; val p2 = padded[i + 1]; val p3 = padded[i + 2]
            val start = if (i == 1) 0 else 1
            for (s in start..stepsPerSegment) {
                val t = s.toFloat() / stepsPerSegment.toFloat()
                val t2 = t * t; val t3 = t2 * t
                fun cr(a: Float, b: Float, c: Float, d: Float): Float =
                    0.5f * ((2f * b) + (-a + c) * t + (2f * a - 5f * b + 4f * c - d) * t2 + (-a + 3f * b - 3f * c + d) * t3)
                out.add(CadPoint3D(cr(p0.x, p1.x, p2.x, p3.x), cr(p0.y, p1.y, p2.y, p3.y), cr(p0.z, p1.z, p2.z, p3.z)))
            }
        }
        return out
    }

    private fun resamplePath3D(pts: List<CadPoint3D>, targetCount: Int, closed: Boolean): List<CadPoint3D> {
        if (pts.size < 2) return pts
        val loop = if (closed) pts + pts.first() else pts
        val cumLen = FloatArray(loop.size)
        var total = 0f
        for (i in 1 until loop.size) {
            total += length3D(sub3D(loop[i], loop[i - 1]))
            cumLen[i] = total
        }
        if (total < 1e-4f) return List(targetCount) { pts.first() }
        val denom = if (closed) targetCount.toFloat() else (targetCount - 1).coerceAtLeast(1).toFloat()
        return (0 until targetCount).map { k ->
            val targetD = (k.toFloat() / denom) * total
            var seg = 0
            while (seg < cumLen.lastIndex - 1 && cumLen[seg + 1] < targetD) seg++
            val segLen = (cumLen[seg + 1] - cumLen[seg]).coerceAtLeast(1e-5f)
            val f = ((targetD - cumLen[seg]) / segLen).coerceIn(0f, 1f)
            val a = loop[seg]; val b = loop[seg + 1]
            CadPoint3D(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f, a.z + (b.z - a.z) * f)
        }
    }

    private fun alignClosedRingSeam(refRing: List<CadPoint3D>, candRing: List<CadPoint3D>): List<CadPoint3D> {
        val n = minOf(refRing.size, candRing.size)
        if (n < 3) return candRing
        var bestShift = 0
        var bestCost = Float.POSITIVE_INFINITY
        for (shift in 0 until n) {
            var cost = 0f
            for (i in 0 until n) {
                val a = refRing[i]
                val b = candRing[(i + shift) % n]
                val dx = a.x - b.x; val dy = a.y - b.y
                cost += dx * dx + dy * dy
            }
            if (cost < bestCost) {
                bestCost = cost
                bestShift = shift
            }
        }
        return (0 until n).map { i -> candRing[(i + bestShift) % n] }
    }

    private fun sub3D(a: CadPoint3D, b: CadPoint3D) = CadPoint3D(a.x - b.x, a.y - b.y, a.z - b.z)
    private fun scale3D(a: CadPoint3D, s: Float) = CadPoint3D(a.x * s, a.y * s, a.z * s)
    private fun dot3D(a: CadPoint3D, b: CadPoint3D) = a.x * b.x + a.y * b.y + a.z * b.z
    private fun length3D(a: CadPoint3D) = sqrt((a.x * a.x + a.y * a.y + a.z * a.z).toDouble()).toFloat()
    private fun normalize3D(a: CadPoint3D): CadPoint3D {
        val l = length3D(a)
        return if (l > 1e-6f) CadPoint3D(a.x / l, a.y / l, a.z / l) else CadPoint3D(0f, 0f, 1f)
    }
    private fun cross3D(a: CadPoint3D, b: CadPoint3D) = CadPoint3D(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    )
    private fun rotateAroundAxis3D(v: CadPoint3D, k: CadPoint3D, angleRad: Float): CadPoint3D {
        val c = cos(angleRad.toDouble()).toFloat()
        val s = sin(angleRad.toDouble()).toFloat()
        val kxv = cross3D(k, v)
        val kdv = dot3D(k, v)
        return CadPoint3D(
            x = v.x * c + kxv.x * s + k.x * kdv * (1f - c),
            y = v.y * c + kxv.y * s + k.y * kdv * (1f - c),
            z = v.z * c + kxv.z * s + k.z * kdv * (1f - c)
        )
    }
}

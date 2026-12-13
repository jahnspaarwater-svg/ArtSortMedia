package com.example.data

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CadTolerancePreset(val label: String, val clearanceMm: Float, val hint: String) {
    PRESS("Press +0,10", 0.10f, "Fester Klemmsitz (Schrauben/Lager)"),
    SNUG("Satt +0,20", 0.20f, "Standard 3D-Druck Steckverbindung"),
    SLIDING("Gleit +0,35", 0.35f, "Leichtgängige Führung / Schieber"),
    LOOSE("Spiel +0,50", 0.50f, "Großes Spiel / grobe Düse 0,6mm")
}

data class CadLayerPreviewInfo(
    val active: Boolean,
    val currentLayer: Int,
    val totalLayers: Int,
    val currentZMm: Float,
    val maxZMm: Float
)

/**
 * Zero-Overhead 3D Manufacturing & Fabrication Engine:
 * 1. Pure-vector 3D Text Embossing & Engraving directly on object faces or tilted Sketch Planes
 *    (100% real 3D geometry exported to STL / OBJ / STEP / PDF, zero bitmap RAM).
 * 2. ISO / 3D-Print Tolerance & Fit Clearance Assistant (0.01 mm precision).
 * 3. Non-destructive Layer-by-Layer Slicing Preview (slices from Z=0 up to MaxZ live).
 */
object CadManufacturingToolsEngine {

    // Minimalist crisp 5x7 normalized vector stroke glyphs (each segment = x0,y0,x1,y1 in 0..1)
    private val GLYPHS: Map<Char, List<FloatArray>> = mapOf(
        'A' to listOf(floatArrayOf(0f, 0f, 0.5f, 1f), floatArrayOf(0.5f, 1f, 1f, 0f), floatArrayOf(0.2f, 0.38f, 0.8f, 0.38f)),
        'B' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.8f, 1f), floatArrayOf(0.8f, 1f, 0.8f, 0.52f), floatArrayOf(0f, 0.52f, 0.85f, 0.52f), floatArrayOf(0.85f, 0.52f, 0.85f, 0f), floatArrayOf(0f, 0f, 0.85f, 0f)),
        'C' to listOf(floatArrayOf(1f, 0.85f, 0.2f, 1f), floatArrayOf(0.2f, 1f, 0f, 0.5f), floatArrayOf(0f, 0.5f, 0.2f, 0f), floatArrayOf(0.2f, 0f, 1f, 0.15f)),
        'D' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.7f, 0.9f), floatArrayOf(0.7f, 0.9f, 1f, 0.5f), floatArrayOf(1f, 0.5f, 0.7f, 0.1f), floatArrayOf(0.7f, 0.1f, 0f, 0f)),
        'E' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.95f, 1f), floatArrayOf(0f, 0.5f, 0.75f, 0.5f), floatArrayOf(0f, 0f, 0.95f, 0f)),
        'F' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.95f, 1f), floatArrayOf(0f, 0.52f, 0.75f, 0.52f)),
        'G' to listOf(floatArrayOf(0.95f, 0.85f, 0.2f, 1f), floatArrayOf(0.2f, 1f, 0f, 0.5f), floatArrayOf(0f, 0.5f, 0.2f, 0f), floatArrayOf(0.2f, 0f, 0.95f, 0.1f), floatArrayOf(0.95f, 0.1f, 0.95f, 0.45f), floatArrayOf(0.5f, 0.45f, 0.95f, 0.45f)),
        'H' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(1f, 0f, 1f, 1f), floatArrayOf(0f, 0.5f, 1f, 0.5f)),
        'I' to listOf(floatArrayOf(0.5f, 0f, 0.5f, 1f), floatArrayOf(0.2f, 1f, 0.8f, 1f), floatArrayOf(0.2f, 0f, 0.8f, 0f)),
        'J' to listOf(floatArrayOf(0.8f, 1f, 0.8f, 0.2f), floatArrayOf(0.8f, 0.2f, 0.4f, 0f), floatArrayOf(0.4f, 0f, 0f, 0.25f)),
        'K' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0.95f, 1f, 0f, 0.45f), floatArrayOf(0.25f, 0.58f, 0.95f, 0f)),
        'L' to listOf(floatArrayOf(0f, 1f, 0f, 0f), floatArrayOf(0f, 0f, 0.95f, 0f)),
        'M' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.5f, 0.45f), floatArrayOf(0.5f, 0.45f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0f)),
        'N' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 0f), floatArrayOf(1f, 0f, 1f, 1f)),
        'O' to listOf(floatArrayOf(0f, 0.15f, 0f, 0.85f), floatArrayOf(0f, 0.85f, 0.5f, 1f), floatArrayOf(0.5f, 1f, 1f, 0.85f), floatArrayOf(1f, 0.85f, 1f, 0.15f), floatArrayOf(1f, 0.15f, 0.5f, 0f), floatArrayOf(0.5f, 0f, 0f, 0.15f)),
        'P' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.85f, 1f), floatArrayOf(0.85f, 1f, 0.85f, 0.52f), floatArrayOf(0.85f, 0.52f, 0f, 0.52f)),
        'Q' to listOf(floatArrayOf(0f, 0.15f, 0f, 0.85f), floatArrayOf(0f, 0.85f, 0.5f, 1f), floatArrayOf(0.5f, 1f, 1f, 0.85f), floatArrayOf(1f, 0.85f, 1f, 0.15f), floatArrayOf(1f, 0.15f, 0.5f, 0f), floatArrayOf(0.5f, 0f, 0f, 0.15f), floatArrayOf(0.6f, 0.3f, 1f, 0f)),
        'R' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.85f, 1f), floatArrayOf(0.85f, 1f, 0.85f, 0.52f), floatArrayOf(0.85f, 0.52f, 0f, 0.52f), floatArrayOf(0.45f, 0.52f, 0.95f, 0f)),
        'S' to listOf(floatArrayOf(0.95f, 0.9f, 0.15f, 1f), floatArrayOf(0.15f, 1f, 0f, 0.65f), floatArrayOf(0f, 0.65f, 1f, 0.35f), floatArrayOf(1f, 0.35f, 0.85f, 0f), floatArrayOf(0.85f, 0f, 0f, 0.1f)),
        'T' to listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(0.5f, 1f, 0.5f, 0f)),
        'U' to listOf(floatArrayOf(0f, 1f, 0f, 0.2f), floatArrayOf(0f, 0.2f, 0.5f, 0f), floatArrayOf(0.5f, 0f, 1f, 0.2f), floatArrayOf(1f, 0.2f, 1f, 1f)),
        'V' to listOf(floatArrayOf(0f, 1f, 0.5f, 0f), floatArrayOf(0.5f, 0f, 1f, 1f)),
        'W' to listOf(floatArrayOf(0f, 1f, 0.2f, 0f), floatArrayOf(0.2f, 0f, 0.5f, 0.55f), floatArrayOf(0.5f, 0.55f, 0.8f, 0f), floatArrayOf(0.8f, 0f, 1f, 1f)),
        'X' to listOf(floatArrayOf(0f, 1f, 1f, 0f), floatArrayOf(0f, 0f, 1f, 1f)),
        'Y' to listOf(floatArrayOf(0f, 1f, 0.5f, 0.5f), floatArrayOf(1f, 1f, 0.5f, 0.5f), floatArrayOf(0.5f, 0.5f, 0.5f, 0f)),
        'Z' to listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f)),
        '0' to listOf(floatArrayOf(0.1f, 0f, 0.9f, 0f), floatArrayOf(0.9f, 0f, 0.9f, 1f), floatArrayOf(0.9f, 1f, 0.1f, 1f), floatArrayOf(0.1f, 1f, 0.1f, 0f), floatArrayOf(0.1f, 0.15f, 0.9f, 0.85f)),
        '1' to listOf(floatArrayOf(0.25f, 0.78f, 0.55f, 1f), floatArrayOf(0.55f, 1f, 0.55f, 0f), floatArrayOf(0.2f, 0f, 0.9f, 0f)),
        '2' to listOf(floatArrayOf(0f, 0.85f, 0.5f, 1f), floatArrayOf(0.5f, 1f, 1f, 0.75f), floatArrayOf(1f, 0.75f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f)),
        '3' to listOf(floatArrayOf(0f, 1f, 0.95f, 1f), floatArrayOf(0.95f, 1f, 0.4f, 0.52f), floatArrayOf(0.4f, 0.52f, 0.95f, 0.35f), floatArrayOf(0.95f, 0.35f, 0.75f, 0f), floatArrayOf(0.75f, 0f, 0f, 0.1f)),
        '4' to listOf(floatArrayOf(0.75f, 0f, 0.75f, 1f), floatArrayOf(0.75f, 1f, 0f, 0.35f), floatArrayOf(0f, 0.35f, 1f, 0.35f)),
        '5' to listOf(floatArrayOf(0.95f, 1f, 0.05f, 1f), floatArrayOf(0.05f, 1f, 0.05f, 0.55f), floatArrayOf(0.05f, 0.55f, 0.95f, 0.45f), floatArrayOf(0.95f, 0.45f, 0.85f, 0f), floatArrayOf(0.85f, 0f, 0f, 0.05f)),
        '6' to listOf(floatArrayOf(0.85f, 1f, 0.1f, 0.65f), floatArrayOf(0.1f, 0.65f, 0.1f, 0f), floatArrayOf(0.1f, 0f, 0.9f, 0f), floatArrayOf(0.9f, 0f, 0.9f, 0.48f), floatArrayOf(0.9f, 0.48f, 0.1f, 0.48f)),
        '7' to listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 0.3f, 0f)),
        '8' to listOf(floatArrayOf(0.1f, 0f, 0.9f, 0f), floatArrayOf(0.9f, 0f, 0.9f, 1f), floatArrayOf(0.9f, 1f, 0.1f, 1f), floatArrayOf(0.1f, 1f, 0.1f, 0f), floatArrayOf(0.1f, 0.5f, 0.9f, 0.5f)),
        '9' to listOf(floatArrayOf(0.15f, 0f, 0.9f, 0.35f), floatArrayOf(0.9f, 0.35f, 0.9f, 1f), floatArrayOf(0.9f, 1f, 0.1f, 1f), floatArrayOf(0.1f, 1f, 0.1f, 0.52f), floatArrayOf(0.1f, 0.52f, 0.9f, 0.52f)),
        '-' to listOf(floatArrayOf(0.15f, 0.5f, 0.85f, 0.5f)),
        '+' to listOf(floatArrayOf(0.15f, 0.5f, 0.85f, 0.5f), floatArrayOf(0.5f, 0.2f, 0.5f, 0.8f)),
        '.' to listOf(floatArrayOf(0.42f, 0.05f, 0.58f, 0.05f)),
        '/' to listOf(floatArrayOf(0.1f, 0f, 0.9f, 1f)),
        '_' to listOf(floatArrayOf(0f, 0f, 1f, 0f)),
        'Ø' to listOf(floatArrayOf(0.1f, 0.15f, 0.1f, 0.85f), floatArrayOf(0.1f, 0.85f, 0.9f, 0.85f), floatArrayOf(0.9f, 0.85f, 0.9f, 0.15f), floatArrayOf(0.9f, 0.15f, 0.1f, 0.15f), floatArrayOf(0f, 0f, 1f, 1f))
    )

    /**
     * Generates crisp 3D Embossed (raised) or Engraved (recessed cut) text directly on top of
     * [hostShape] or on [activePlane]. Caps text length to 12 chars so triangle count stays tiny!
     */
    fun create3DEmbossedTextShapes(
        rawText: String,
        hostShape: CadShapeItem?,
        activePlane: CadSketchPlane,
        letterHeightMm: Float = 8.0f,
        reliefDepthMm: Float = 1.6f,
        isEngraveCut: Boolean = false
    ): List<CadShapeItem> {
        val text = rawText.trim().uppercase().take(12)
        if (text.isEmpty()) return emptyList()

        val h = letterHeightMm.coerceIn(3f, 36f)
        val charW = h * 0.62f
        val gap = h * 0.24f
        val strokeW = (h * 0.16f).coerceIn(0.6f, 3.2f)
        val totalW = text.length * charW + (text.length - 1).coerceAtLeast(0) * gap

        val baseX = hostShape?.xMm ?: activePlane.originX
        val baseY = hostShape?.yMm ?: activePlane.originY
        val baseZ = if (hostShape != null) {
            val topZ = hostShape.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(hostShape)
            if (isEngraveCut) (topZ - reliefDepthMm).coerceAtLeast(hostShape.zOffsetMm) else topZ
        } else {
            activePlane.originZ
        }
        val baseYaw = hostShape?.rotationDeg ?: activePlane.yawDeg
        val baseTiltX = hostShape?.tiltXDeg ?: activePlane.pitchDeg
        val baseTiltY = hostShape?.tiltYDeg ?: activePlane.rollDeg
        val yawRad = Math.toRadians(baseYaw.toDouble())
        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()

        val out = mutableListOf<CadShapeItem>()
        text.forEachIndexed { idx, ch ->
            val segs = GLYPHS[ch] ?: return@forEachIndexed
            val charOriginX = -totalW * 0.5f + idx * (charW + gap)
            segs.forEachIndexed { sIdx, seg ->
                val lx0 = charOriginX + seg[0] * charW
                val ly0 = (seg[1] - 0.5f) * h
                val lx1 = charOriginX + seg[2] * charW
                val ly1 = (seg[3] - 0.5f) * h

                val midLx = (lx0 + lx1) * 0.5f
                val midLy = (ly0 + ly1) * 0.5f
                val segLen = hypot((lx1 - lx0).toDouble(), (ly1 - ly0).toDouble()).toFloat() + strokeW * 0.5f
                val segDeg = Math.toDegrees(atan2((ly1 - ly0).toDouble(), (lx1 - lx0).toDouble())).toFloat()

                val wx = baseX + (midLx * cosY - midLy * sinY)
                val wy = baseY + (midLx * sinY + midLy * cosY)

                out.add(
                    CadShapeItem(
                        type = CadShapeType.RECTANGLE,
                        label = "${if (isEngraveCut) "Gravur" else "3D-Text"} '$ch'#$sIdx",
                        xMm = CadShapeEngine.roundHundredth(wx),
                        yMm = CadShapeEngine.roundHundredth(wy),
                        zOffsetMm = CadShapeEngine.roundHundredth(baseZ),
                        widthMm = CadShapeEngine.roundHundredth(segLen.coerceAtLeast(strokeW)),
                        heightMm = CadShapeEngine.roundHundredth(strokeW),
                        depthMm = CadShapeEngine.roundHundredth(reliefDepthMm.coerceIn(0.4f, 12f)),
                        extruded = true,
                        rotationDeg = CadShapeEngine.roundHundredth((baseYaw + segDeg + 360f) % 360f),
                        tiltXDeg = baseTiltX,
                        tiltYDeg = baseTiltY,
                        isBooleanCut = isEngraveCut,
                        colorHex = if (isEngraveCut) 0xFFEF4444L else 0xFFFBBF24L
                    )
                )
            }
        }
        return out
    }

    /**
     * Applies 3D-print / ISO fit clearance to [shape]:
     * - Holes & Boolean Cuts expand outward by +2 * clearance so mating pins slide cleanly.
     * - Solid parts shrink symmetrically by -2 * clearance so they fit into nominal holes.
     */
    fun applyFitTolerance(shape: CadShapeItem, preset: CadTolerancePreset): CadShapeItem {
        val delta = preset.clearanceMm * 2f
        val isCutout = shape.type == CadShapeType.HOLE || shape.isBooleanCut
        val nextW = CadShapeEngine.roundHundredth(
            (if (isCutout) shape.widthMm + delta else shape.widthMm - delta).coerceAtLeast(0.40f)
        )
        val nextH = CadShapeEngine.roundHundredth(
            (if (isCutout) shape.heightMm + delta else shape.heightMm - delta).coerceAtLeast(0.40f)
        )
        return shape.copy(
            widthMm = nextW,
            heightMm = nextH,
            label = if (shape.label.contains("±")) shape.label else "${shape.label} (${preset.label})"
        )
    }

    /**
     * Computes Layer-by-Layer Slicing Preview without duplicating heavy meshes or mutating project state.
     */
    fun applyLayerSlicePreview(
        shapes: List<CadShapeItem>,
        sliceFraction: Float,
        layerHeightMm: Float = 0.20f
    ): Pair<List<CadShapeItem>, CadLayerPreviewInfo> {
        val safeLh = layerHeightMm.coerceIn(0.08f, 0.60f)
        val maxZ = shapes.maxOfOrNull { it.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(it) }?.coerceAtLeast(1f) ?: 10f
        val totalLayers = max(1, (maxZ / safeLh).roundToInt())

        if (sliceFraction >= 0.995f) {
            return shapes to CadLayerPreviewInfo(
                active = false,
                currentLayer = totalLayers,
                totalLayers = totalLayers,
                currentZMm = maxZ,
                maxZMm = maxZ
            )
        }

        val frac = sliceFraction.coerceIn(0.02f, 1f)
        val currentZ = CadShapeEngine.roundHundredth((maxZ * frac).coerceAtLeast(safeLh))
        val currentLayer = (currentZ / safeLh).roundToInt().coerceIn(1, totalLayers)

        val sliced = shapes.mapNotNull { sh ->
            if (sh.zOffsetMm >= currentZ) return@mapNotNull null
            val fullD = CadShapeEngine.effectiveExtrudeDepth(sh)
            val clippedD = (currentZ - sh.zOffsetMm).coerceIn(0.10f, fullD)
            if (sh.customMeshTriangles.isNotEmpty()) {
                val kept = sh.customMeshTriangles.filter { t ->
                    val minTriZ = minOf(t.az, t.bz, t.cz) + sh.zOffsetMm
                    minTriZ <= currentZ
                }
                if (kept.isEmpty()) null else sh.copy(customMeshTriangles = kept, depthMm = clippedD)
            } else {
                sh.copy(depthMm = clippedD, extruded = true)
            }
        }
        return sliced to CadLayerPreviewInfo(
            active = true,
            currentLayer = currentLayer,
            totalLayers = totalLayers,
            currentZMm = currentZ,
            maxZMm = maxZ
        )
    }
}

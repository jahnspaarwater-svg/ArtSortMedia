package com.example.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class CadAssemblyMotionMode(val label: String) {
    OFF("Aus"),
    GEAR_MESH("Zahnrad-Kopplung"),
    TURNTABLE("Drehteller 360°"),
    LINEAR_PISTON("Linear-Schiene")
}

data class CadCollisionPair(
    val shapeAId: String,
    val shapeALabel: String,
    val shapeBId: String,
    val shapeBLabel: String,
    val overlapVolumeMm3: Float
)

data class CadCollisionReport(
    val collidingShapeIds: Set<String>,
    val pairs: List<CadCollisionPair>
)

/**
 * Zero-Copy Lightweight Assembly, Collision Check, Joint Motion & Exploded View Engine.
 * Holds zero persistent mesh buffers — computes exact transforms & collisions on demand in microseconds.
 */
object CadAssemblyAndMotionEngine {

    private data class Bounds3D(
        val minX: Float, val maxX: Float,
        val minY: Float, val maxY: Float,
        val minZ: Float, val maxZ: Float
    )

    private fun computeBounds(sh: CadShapeItem): Bounds3D {
        val halfW = sh.widthMm * 0.5f
        val halfH = sh.heightMm * 0.5f
        val d = CadShapeEngine.effectiveExtrudeDepth(sh).coerceAtLeast(0.5f)
        return Bounds3D(
            minX = sh.xMm - halfW,
            maxX = sh.xMm + halfW,
            minY = sh.yMm - halfH,
            maxY = sh.yMm + halfH,
            minZ = sh.zOffsetMm,
            maxZ = sh.zOffsetMm + d
        )
    }

    /**
     * Fast 3D collision check across all active solid bodies (ignores holes & boolean cuts).
     * Reports every overlapping pair with estimated overlap volume in mm³.
     */
    fun detectCollisions(shapes: List<CadShapeItem>, toleranceMm: Float = 0.08f): CadCollisionReport {
        val solids = shapes.filter { it.type != CadShapeType.HOLE && !it.isBooleanCut && it.extruded }
        if (solids.size < 2) return CadCollisionReport(emptySet(), emptyList())

        val bounds = solids.map { computeBounds(it) }
        val hitIds = mutableSetOf<String>()
        val pairs = mutableListOf<CadCollisionPair>()

        for (i in 0 until solids.size) {
            val a = bounds[i]
            for (j in i + 1 until solids.size) {
                val b = bounds[j]
                val ox = min(a.maxX, b.maxX) - max(a.minX, b.minX) - toleranceMm
                val oy = min(a.maxY, b.maxY) - max(a.minY, b.minY) - toleranceMm
                val oz = min(a.maxZ, b.maxZ) - max(a.minZ, b.minZ) - toleranceMm
                if (ox > 0f && oy > 0f && oz > 0f) {
                    hitIds.add(solids[i].id)
                    hitIds.add(solids[j].id)
                    pairs.add(
                        CadCollisionPair(
                            shapeAId = solids[i].id,
                            shapeALabel = solids[i].label,
                            shapeBId = solids[j].id,
                            shapeBLabel = solids[j].label,
                            overlapVolumeMm3 = CadShapeEngine.roundHundredth(ox * oy * oz)
                        )
                    )
                }
            }
        }
        return CadCollisionReport(hitIds, pairs)
    }

    /**
     * Applies live non-destructive Exploded-View offset and Joint-Motion transforms for display
     * without mutating the saved project or duplicating heavy geometry buffers.
     */
    fun applyRuntimeDisplayTransforms(
        shapes: List<CadShapeItem>,
        explodeFactor: Float,
        motionMode: CadAssemblyMotionMode,
        motionPhaseDeg: Float
    ): List<CadShapeItem> {
        val doExplode = explodeFactor > 0.005f
        val doMotion = motionMode != CadAssemblyMotionMode.OFF && abs(motionPhaseDeg) > 0.01f
        if (!doExplode && !doMotion) return shapes

        val cx = shapes.map { it.xMm }.average().toFloat()
        val cy = shapes.map { it.yMm }.average().toFloat()
        val cz = shapes.map { it.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(it) * 0.5f }.average().toFloat()

        return shapes.mapIndexed { idx, sh ->
            var nx = sh.xMm
            var ny = sh.yMm
            var nz = sh.zOffsetMm
            var nRot = sh.rotationDeg

            if (doExplode) {
                val dx = sh.xMm - cx
                val dy = sh.yMm - cy
                val dz = (sh.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(sh) * 0.5f) - cz
                val spread = explodeFactor.coerceIn(0f, 1.5f)
                nx += dx * spread * 0.95f
                ny += dy * spread * 0.95f
                // Also lift stacked parts vertically so every layer becomes clearly visible
                nz = (nz + dz * spread * 0.85f + idx * 7.5f * spread).coerceAtLeast(0f)
            }

            if (doMotion) {
                when (motionMode) {
                    CadAssemblyMotionMode.GEAR_MESH -> {
                        // Alternating clockwise / counter-clockwise coupled rotation!
                        val dir = if (idx % 2 == 0) 1f else -1f
                        nRot = ((nRot + motionPhaseDeg * dir) % 360f + 360f) % 360f
                    }
                    CadAssemblyMotionMode.TURNTABLE -> {
                        nRot = ((nRot + motionPhaseDeg) % 360f + 360f) % 360f
                    }
                    CadAssemblyMotionMode.LINEAR_PISTON -> {
                        if (idx % 2 == 1) {
                            val stroke = sin(Math.toRadians(motionPhaseDeg.toDouble())).toFloat() * 14f
                            nz = (nz + stroke).coerceAtLeast(0f)
                        }
                    }
                    CadAssemblyMotionMode.OFF -> Unit
                }
            }

            sh.copy(
                xMm = nx,
                yMm = ny,
                zOffsetMm = nz,
                rotationDeg = nRot
            )
        }
    }
}

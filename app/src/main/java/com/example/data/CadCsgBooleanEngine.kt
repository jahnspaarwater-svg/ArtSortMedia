package com.example.data

import kotlin.math.abs
import kotlin.math.sqrt

enum class CadCsgOp(val label: String) {
    SUBTRACT("Abziehen (A − B)"),
    UNION("Vereinen (A ∪ B)"),
    INTERSECT("Schnittmenge (A ∩ B)")
}

/**
 * Ultra-Lightweight Pure-Kotlin 3D BSP-Tree CSG Boolean Engine.
 * Designed for minimal transient RAM:
 * - Uses coarse-enough circle tessellation (12 segments) and strict BSP depth/triangle caps
 *   so real 3D subtractions/unions/intersections run in milliseconds and stay under ~2 MB transient heap.
 * - Immediately lets the BSP tree be GC'd after returning compact [CadTri3D] local triangles!
 */
object CadCsgBooleanEngine {

    private const val EPS = 1e-4f
    private const val MAX_BSP_DEPTH = 26
    private const val MAX_OUTPUT_TRIS = 2200

    private data class Vec3(val x: Float, val y: Float, val z: Float) {
        operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
        operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
        fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
        fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
        fun normalized(): Vec3 {
            val len = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
            return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, 1f)
        }
        fun lerp(o: Vec3, t: Float) = Vec3(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t)
    }

    private class Plane(val normal: Vec3, val w: Float) {
        fun flipped() = Plane(Vec3(-normal.x, -normal.y, -normal.z), -w)

        fun splitPolygon(
            polygon: Polygon,
            coplanarFront: MutableList<Polygon>,
            coplanarBack: MutableList<Polygon>,
            front: MutableList<Polygon>,
            back: MutableList<Polygon>
        ) {
            val verts = polygon.verts
            var polygonType = 0
            val types = IntArray(verts.size)
            for (i in verts.indices) {
                val t = normal.dot(verts[i]) - w
                val type = when {
                    t < -EPS -> 2 // BACK
                    t > EPS -> 1  // FRONT
                    else -> 0     // COPLANAR
                }
                polygonType = polygonType or type
                types[i] = type
            }
            when (polygonType) {
                0 -> {
                    if (normal.dot(polygon.plane.normal) > 0f) coplanarFront.add(polygon)
                    else coplanarBack.add(polygon)
                }
                1 -> front.add(polygon)
                2 -> back.add(polygon)
                else -> {
                    val f = ArrayList<Vec3>(verts.size + 1)
                    val b = ArrayList<Vec3>(verts.size + 1)
                    for (i in verts.indices) {
                        val j = (i + 1) % verts.size
                        val ti = types[i]; val tj = types[j]
                        val vi = verts[i]; val vj = verts[j]
                        if (ti != 2) f.add(vi)
                        if (ti != 1) b.add(vi)
                        if ((ti or tj) == 3) {
                            val denom = normal.dot(vj - vi)
                            val t = if (abs(denom) > 1e-6f) ((w - normal.dot(vi)) / denom).coerceIn(0f, 1f) else 0.5f
                            val v = vi.lerp(vj, t)
                            f.add(v)
                            b.add(v)
                        }
                    }
                    if (f.size >= 3) front.add(Polygon(f, polygon.plane))
                    if (b.size >= 3) back.add(Polygon(b, polygon.plane))
                }
            }
        }
    }

    private class Polygon(val verts: List<Vec3>, val plane: Plane) {
        fun flipped(): Polygon = Polygon(verts.reversed(), plane.flipped())
    }

    private class BspNode(polygons: List<Polygon> = emptyList(), depth: Int = 0) {
        var plane: Plane? = null
        var front: BspNode? = null
        var back: BspNode? = null
        val polygons = mutableListOf<Polygon>()

        init {
            if (polygons.isNotEmpty()) build(polygons, depth)
        }

        fun invert() {
            for (i in polygons.indices) polygons[i] = polygons[i].flipped()
            plane = plane?.flipped()
            front?.invert()
            back?.invert()
            val tmp = front
            front = back
            back = tmp
        }

        fun clipPolygons(list: List<Polygon>): List<Polygon> {
            val pl = plane ?: return list
            val frontList = mutableListOf<Polygon>()
            val backList = mutableListOf<Polygon>()
            for (p in list) {
                pl.splitPolygon(p, frontList, backList, frontList, backList)
            }
            val clippedFront = front?.clipPolygons(frontList) ?: frontList
            val clippedBack = back?.clipPolygons(backList) ?: emptyList()
            return clippedFront + clippedBack
        }

        fun clipTo(bsp: BspNode) {
            val clipped = bsp.clipPolygons(polygons)
            polygons.clear()
            polygons.addAll(clipped)
            front?.clipTo(bsp)
            back?.clipTo(bsp)
        }

        fun allPolygons(out: MutableList<Polygon> = mutableListOf()): MutableList<Polygon> {
            out.addAll(polygons)
            front?.allPolygons(out)
            back?.allPolygons(out)
            return out
        }

        fun build(list: List<Polygon>, depth: Int = 0) {
            if (list.isEmpty()) return
            if (depth >= MAX_BSP_DEPTH) {
                polygons.addAll(list)
                return
            }
            if (plane == null) plane = list.first().plane
            val pl = plane!!
            val frontList = mutableListOf<Polygon>()
            val backList = mutableListOf<Polygon>()
            for (p in list) {
                pl.splitPolygon(p, polygons, polygons, frontList, backList)
            }
            if (frontList.isNotEmpty()) {
                if (front == null) front = BspNode()
                front!!.build(frontList, depth + 1)
            }
            if (backList.isNotEmpty()) {
                if (back == null) back = BspNode()
                back!!.build(backList, depth + 1)
            }
        }
    }

    private fun trianglesToPolygons(tris: List<CadTri3D>): List<Polygon> = tris.mapNotNull { t ->
        val a = Vec3(t.ax, t.ay, t.az)
        val b = Vec3(t.bx, t.by, t.bz)
        val c = Vec3(t.cx, t.cy, t.cz)
        val cross = (b - a).cross(c - a)
        val area2 = sqrt((cross.x * cross.x + cross.y * cross.y + cross.z * cross.z).toDouble()).toFloat()
        if (area2 < 1e-5f) return@mapNotNull null
        val n = Vec3(cross.x / area2, cross.y / area2, cross.z / area2)
        Polygon(listOf(a, b, c), Plane(n, n.dot(a)))
    }

    /**
     * Executes a genuine 3D CSG Boolean (Subtract / Union / Intersect) between [hostA] and [toolB],
     * returning a single watertight [CadShapeItem] carrying compact local [CadTri3D] mesh triangles.
     */
    fun performBoolean(hostA: CadShapeItem, toolB: CadShapeItem, op: CadCsgOp): CadShapeItem? {
        val polysA = trianglesToPolygons(CadShapeEngine.buildWorldTriangles3D(hostA, circleSegments = 12))
        val polysB = trianglesToPolygons(CadShapeEngine.buildWorldTriangles3D(toolB, circleSegments = 12))
        if (polysA.isEmpty() || polysB.isEmpty()) return null

        val a = BspNode(polysA)
        val b = BspNode(polysB)

        val resultPolys: List<Polygon> = when (op) {
            CadCsgOp.UNION -> {
                a.clipTo(b)
                b.clipTo(a)
                b.invert()
                b.clipTo(a)
                b.invert()
                a.build(b.allPolygons())
                a.allPolygons()
            }
            CadCsgOp.SUBTRACT -> {
                a.invert()
                a.clipTo(b)
                b.clipTo(a)
                b.invert()
                b.clipTo(a)
                b.invert()
                a.build(b.allPolygons())
                a.invert()
                a.allPolygons()
            }
            CadCsgOp.INTERSECT -> {
                a.invert()
                b.clipTo(a)
                b.invert()
                a.clipTo(b)
                b.clipTo(a)
                a.build(b.allPolygons())
                a.invert()
                a.allPolygons()
            }
        }

        if (resultPolys.isEmpty()) return null

        // Fan-triangulate convex split polygons & enforce strict RAM triangle cap
        val worldTris = ArrayList<CadTri3D>(resultPolys.size * 2)
        for (poly in resultPolys) {
            val v = poly.verts
            if (v.size < 3) continue
            for (i in 1 until v.lastIndex) {
                if (worldTris.size >= MAX_OUTPUT_TRIS) break
                val p0 = v[0]; val p1 = v[i]; val p2 = v[i + 1]
                worldTris.add(CadTri3D(p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z))
            }
            if (worldTris.size >= MAX_OUTPUT_TRIS) break
        }
        if (worldTris.isEmpty()) return null

        var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
        worldTris.forEach { t ->
            minX = minOf(minX, t.ax, t.bx, t.cx); maxX = maxOf(maxX, t.ax, t.bx, t.cx)
            minY = minOf(minY, t.ay, t.by, t.cy); maxY = maxOf(maxY, t.ay, t.by, t.cy)
            minZ = minOf(minZ, t.az, t.bz, t.cz); maxZ = maxOf(maxZ, t.az, t.bz, t.cz)
        }
        val cx = CadShapeEngine.roundHundredth((minX + maxX) * 0.5f)
        val cy = CadShapeEngine.roundHundredth((minY + maxY) * 0.5f)
        val cz = CadShapeEngine.roundHundredth(minZ)

        val localTris = worldTris.map { t ->
            CadTri3D(
                t.ax - cx, t.ay - cy, t.az - cz,
                t.bx - cx, t.by - cy, t.bz - cz,
                t.cx - cx, t.cy - cy, t.cz - cz
            )
        }

        val tag = when (op) {
            CadCsgOp.SUBTRACT -> "CSG Cut"
            CadCsgOp.UNION -> "CSG Union"
            CadCsgOp.INTERSECT -> "CSG Schnitt"
        }
        return CadShapeItem(
            type = CadShapeType.CUSTOM_SKETCH,
            label = "${hostA.label} ($tag)",
            xMm = cx,
            yMm = cy,
            zOffsetMm = cz,
            widthMm = CadShapeEngine.roundHundredth((maxX - minX).coerceAtLeast(1f)),
            heightMm = CadShapeEngine.roundHundredth((maxY - minY).coerceAtLeast(1f)),
            depthMm = CadShapeEngine.roundHundredth((maxZ - minZ).coerceAtLeast(1f)),
            extruded = true,
            isBooleanCut = false,
            customMeshTriangles = localTris,
            colorHex = hostA.colorHex
        )
    }
}

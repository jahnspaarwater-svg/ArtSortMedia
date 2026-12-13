package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Unified 3D Model Preview, Multi-Format Importer (STL / OBJ / STEP / CAD-JSON),
 * Workspace 3D Library Scanner, and Pure-Kotlin Animated GIF89a 360° Turntable Encoder.
 */

data class Model3DTriangle(
    val a: CadPoint3D,
    val b: CadPoint3D,
    val c: CadPoint3D,
    val colorArgb: Int = 0xFF2DD4BF.toInt()
)

data class Model3DMesh(
    val title: String,
    val formatTag: String,
    val triangles: List<Model3DTriangle>,
    val widthMm: Float,
    val heightMm: Float,
    val depthMm: Float,
    val totalTriangleCount: Int,
    val sourceFile: File? = null
)

data class Library3DItem(
    val file: File,
    val displayName: String,
    val formatTag: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val folderLabel: String,
    val previewGifFile: File? = null
)

object Model3DPreviewAndGifEngine {

    private val SUPPORTED_3D_EXTS = setOf("stl", "obj", "step", "stp")

    fun is3DModelFile(file: File): Boolean {
        if (!file.isFile) return false
        val lower = file.name.lowercase()
        return lower.endsWith(".cad.json") || file.extension.lowercase() in SUPPORTED_3D_EXTS
    }

    fun formatTagFor(file: File): String {
        val lower = file.name.lowercase()
        return when {
            lower.endsWith(".cad.json") -> "CAD"
            lower.endsWith(".stl") -> "STL"
            lower.endsWith(".obj") -> "OBJ"
            lower.endsWith(".step") || lower.endsWith(".stp") -> "STEP"
            lower.endsWith(".gif") -> "GIF"
            else -> file.extension.uppercase().ifBlank { "3D" }
        }
    }

    fun previewGifFileFor(modelFile: File): File {
        val base = modelFile.name
            .removeSuffix(".cad.json")
            .substringBeforeLast('.')
            .ifBlank { "modell" }
        return File(modelFile.parentFile ?: modelFile, "${base}_preview.gif")
    }

    fun findExistingPreviewGif(modelFile: File): File? {
        val primary = previewGifFileFor(modelFile)
        if (primary.isFile && primary.length() > 100L) return primary
        val base = modelFile.name
            .removeSuffix(".cad.json")
            .substringBeforeLast('.')
        val alt = File(modelFile.parentFile ?: modelFile, "${base}.gif")
        return if (alt.isFile && alt.length() > 100L) alt else null
    }

    /**
     * Scans CAD/ and the workspace (up to depth 4) for all 3D models (.cad.json, .stl, .obj, .step/.stp)
     * and pairs each with its optional animated 360° preview GIF.
     */
    fun scanWorkspace3DLibrary(workspaceRoot: File): List<Library3DItem> {
        val found = mutableListOf<File>()
        fun walk(dir: File, depth: Int) {
            if (depth > 4 || !dir.isDirectory) return
            if (dir.name.startsWith(".") || dir.name.equals("Backups", true)) return
            dir.listFiles().orEmpty().forEach { child ->
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (is3DModelFile(child)) {
                    found.add(child)
                }
            }
        }
        walk(workspaceRoot, 0)
        return found
            .distinctBy { it.absolutePath }
            .sortedByDescending { it.lastModified() }
            .take(120)
            .map { file ->
                val relFolder = runCatching {
                    file.parentFile?.relativeTo(workspaceRoot)?.path?.ifBlank { "Workspace" } ?: "Workspace"
                }.getOrDefault(file.parentFile?.name ?: "CAD")
                val cleanName = file.name
                    .removeSuffix(".cad.json")
                    .substringBeforeLast('.')
                    .ifBlank { file.name }
                Library3DItem(
                    file = file,
                    displayName = cleanName,
                    formatTag = formatTagFor(file),
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    folderLabel = relFolder,
                    previewGifFile = findExistingPreviewGif(file)
                )
            }
    }

    /**
     * Builds a normalized, preview-ready [Model3DMesh] from any supported 3D file (.stl, .obj, .step, .cad.json).
     */
    fun loadMeshFromFile(file: File, maxPreviewTriangles: Int = 1600): Model3DMesh? {
        if (!file.isFile || !file.canRead()) return null
        val lower = file.name.lowercase()
        val rawTris = when {
            lower.endsWith(".cad.json") -> loadCadJsonTriangles(file)
            lower.endsWith(".stl") -> loadStlTriangles(file)
            lower.endsWith(".obj") -> loadObjTriangles(file)
            lower.endsWith(".step") || lower.endsWith(".stp") -> loadStepTriangles(file)
            else -> emptyList()
        }
        if (rawTris.isEmpty()) return null
        return normalizeMesh(
            title = file.name.removeSuffix(".cad.json").substringBeforeLast('.').ifBlank { file.name },
            formatTag = formatTagFor(file),
            rawTris = rawTris,
            maxPreviewTriangles = maxPreviewTriangles,
            sourceFile = file
        )
    }

    /**
     * Builds a [Model3DMesh] directly from in-memory CAD shapes (for live 360° GIF export from the CAD editor).
     */
    fun buildMeshFromCadShapes(title: String, shapes: List<CadShapeItem>, maxPreviewTriangles: Int = 1600): Model3DMesh? {
        val rawTris = triangulateCadShapes(shapes)
        if (rawTris.isEmpty()) return null
        return normalizeMesh(
            title = title.ifBlank { "CAD-Modell" },
            formatTag = "CAD",
            rawTris = rawTris,
            maxPreviewTriangles = maxPreviewTriangles,
            sourceFile = null
        )
    }

    /**
     * Imports ANY 3D file (.cad.json, .stl, .obj, .step/.stp) into editable [CadShapeItem]s
     * so it can be inserted straight into the 3D CAD editor!
     */
    fun importAny3DFileToCadShapes(file: File): List<CadShapeItem> {
        if (!file.isFile || !file.canRead()) return emptyList()
        val lower = file.name.lowercase()
        if (lower.endsWith(".cad.json")) {
            val proj = CadShapeEngine.loadProjectFile(file) ?: return emptyList()
            return proj.shapes.map { sh ->
                sh.copy(id = java.util.UUID.randomUUID().toString().take(8))
            }
        }
        if (lower.endsWith(".stl")) {
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return emptyList()
            return listOfNotNull(CadShapeEngine.importStlBytesToCadShape(bytes, file.name))
        }
        // OBJ or STEP -> extract all 3D points, compute bounding box & 2D convex hull footprint
        val rawTris = when {
            lower.endsWith(".obj") -> loadObjTriangles(file)
            lower.endsWith(".step") || lower.endsWith(".stp") -> loadStepTriangles(file)
            else -> emptyList()
        }
        if (rawTris.isEmpty()) return emptyList()
        val pts = ArrayList<CadPoint3D>(rawTris.size * 3)
        rawTris.forEach {
            pts.add(it.a); pts.add(it.b); pts.add(it.c)
        }
        val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
        val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
        val minZ = pts.minOf { it.z }; val maxZ = pts.maxOf { it.z }
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val rawW = (maxX - minX).coerceAtLeast(1f)
        val rawH = (maxY - minY).coerceAtLeast(1f)
        val rawD = (maxZ - minZ).coerceAtLeast(1f)
        val scale = if (maxOf(rawW, rawH) > 160f) 110f / maxOf(rawW, rawH) else 1f
        val hull2D = convexHull2D(pts.map { CadPoint2D((it.x - cx) * scale, (it.y - cy) * scale) })
        val tag = formatTagFor(file)
        val cleanName = file.name.substringBeforeLast('.').ifBlank { "Import" }.take(20)
        return listOf(
            CadShapeItem(
                type = if (hull2D.size >= 3) CadShapeType.CUSTOM_SKETCH else CadShapeType.RECTANGLE,
                label = "$tag · $cleanName",
                xMm = 0f,
                yMm = 0f,
                zOffsetMm = 0f,
                widthMm = CadShapeEngine.roundTenth((rawW * scale).coerceIn(1f, 200f)),
                heightMm = CadShapeEngine.roundTenth((rawH * scale).coerceIn(1f, 200f)),
                depthMm = CadShapeEngine.roundTenth((rawD * scale).coerceIn(0.5f, 120f)),
                extruded = true,
                colorHex = if (tag == "OBJ") 0xFFF472B6L else 0xFF38BDF8L,
                customPoints = hull2D
            )
        )
    }

    // -------------------------------------------------------------------------
    // FORMAT PARSERS
    // -------------------------------------------------------------------------

    private fun loadCadJsonTriangles(file: File): List<Model3DTriangle> {
        val proj = CadShapeEngine.loadProjectFile(file) ?: return emptyList()
        return triangulateCadShapes(proj.shapes)
    }

    private fun triangulateCadShapes(shapes: List<CadShapeItem>): List<Model3DTriangle> {
        val out = mutableListOf<Model3DTriangle>()
        shapes.filter { it.type != CadShapeType.HOLE }.forEach { sh ->
            val slices = CadShapeEngine.buildExtrusionSlices(sh, circleSegments = 20)
            if (slices.isEmpty()) return@forEach
            val argb = sh.colorHex.toInt()
            // Side quads between adjacent slices
            for (s in 0 until slices.lastIndex) {
                val lower = slices[s]
                val upper = slices[s + 1]
                val n = min(lower.worldPolygon.size, upper.worldPolygon.size)
                if (n < 3) continue
                for (i in 0 until n) {
                    val j = (i + 1) % n
                    val l0 = CadPoint3D(lower.worldPolygon[i].x, lower.worldPolygon[i].y, lower.zMm)
                    val l1 = CadPoint3D(lower.worldPolygon[j].x, lower.worldPolygon[j].y, lower.zMm)
                    val u0 = CadPoint3D(upper.worldPolygon[i].x, upper.worldPolygon[i].y, upper.zMm)
                    val u1 = CadPoint3D(upper.worldPolygon[j].x, upper.worldPolygon[j].y, upper.zMm)
                    out.add(Model3DTriangle(l0, l1, u1, argb))
                    out.add(Model3DTriangle(l0, u1, u0, argb))
                }
            }
            // Top & bottom cap fans
            val bottom = slices.first()
            val top = slices.last()
            appendCapFan(out, bottom.worldPolygon, bottom.zMm, argb, flip = true)
            appendCapFan(out, top.worldPolygon, top.zMm, argb, flip = false)
        }
        return out
    }

    private fun appendCapFan(
        out: MutableList<Model3DTriangle>,
        poly: List<CadPoint2D>,
        z: Float,
        argb: Int,
        flip: Boolean
    ) {
        if (poly.size < 3) return
        val cx = poly.map { it.x }.average().toFloat()
        val cy = poly.map { it.y }.average().toFloat()
        val center = CadPoint3D(cx, cy, z)
        for (i in poly.indices) {
            val j = (i + 1) % poly.size
            val p1 = CadPoint3D(poly[i].x, poly[i].y, z)
            val p2 = CadPoint3D(poly[j].x, poly[j].y, z)
            if (flip) out.add(Model3DTriangle(center, p2, p1, argb))
            else out.add(Model3DTriangle(center, p1, p2, argb))
        }
    }

    private fun loadStlTriangles(file: File): List<Model3DTriangle> {
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return emptyList()
        if (bytes.size < 40) return emptyList()
        val out = mutableListOf<Model3DTriangle>()
        val color = 0xFF34D399.toInt()
        val header = String(bytes, 0, min(bytes.size, 256), Charsets.US_ASCII)
        val looksAscii = header.trimStart().startsWith("solid", ignoreCase = true) &&
            String(bytes, 0, min(bytes.size, 1024), Charsets.US_ASCII).contains("vertex", ignoreCase = true)

        if (looksAscii) {
            val text = String(bytes, Charsets.UTF_8)
            val rx = Regex("""vertex\s+([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)\s+([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)\s+([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)""")
            val verts = ArrayList<CadPoint3D>(3000)
            rx.findAll(text).take(18000).forEach { m ->
                val x = m.groupValues[1].toFloatOrNull() ?: return@forEach
                val y = m.groupValues[2].toFloatOrNull() ?: return@forEach
                val z = m.groupValues[3].toFloatOrNull() ?: return@forEach
                verts.add(CadPoint3D(x, y, z))
            }
            var i = 0
            while (i + 2 < verts.size) {
                out.add(Model3DTriangle(verts[i], verts[i + 1], verts[i + 2], color))
                i += 3
            }
        } else if (bytes.size >= 84) {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bb.position(80)
            val count = bb.int.coerceIn(0, 12000)
            for (t in 0 until count) {
                if (bb.remaining() < 50) break
                bb.position(bb.position() + 12) // skip normal
                val p1 = CadPoint3D(bb.float, bb.float, bb.float)
                val p2 = CadPoint3D(bb.float, bb.float, bb.float)
                val p3 = CadPoint3D(bb.float, bb.float, bb.float)
                bb.position(bb.position() + 2)
                if (p1.x.isFinite() && p2.x.isFinite() && p3.x.isFinite()) {
                    out.add(Model3DTriangle(p1, p2, p3, color))
                }
            }
        }
        return out
    }

    private fun loadObjTriangles(file: File): List<Model3DTriangle> {
        val lines = runCatching { file.readLines(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        val verts = ArrayList<CadPoint3D>(1024)
        val out = mutableListOf<Model3DTriangle>()
        val palette = intArrayOf(
            0xFFF472B6.toInt(),
            0xFF38BDF8.toInt(),
            0xFF34D399.toInt(),
            0xFFFBBF24.toInt(),
            0xFFA78BFA.toInt()
        )
        var colorIdx = 0
        lines.forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("o ") || line.startsWith("usemtl ")) {
                colorIdx = (colorIdx + 1) % palette.size
            } else if (line.startsWith("v ")) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 4) {
                    val x = parts[1].toFloatOrNull() ?: return@forEach
                    val y = parts[2].toFloatOrNull() ?: return@forEach
                    val z = parts[3].toFloatOrNull() ?: return@forEach
                    verts.add(CadPoint3D(x, y, z))
                }
            } else if (line.startsWith("f ") && verts.isNotEmpty() && out.size < 12000) {
                val parts = line.split(Regex("\\s+")).drop(1)
                val idxs = parts.mapNotNull { token ->
                    val rawIdx = token.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                    val resolved = if (rawIdx < 0) verts.size + rawIdx else rawIdx - 1
                    resolved.takeIf { it in verts.indices }
                }
                if (idxs.size >= 3) {
                    val c = palette[colorIdx]
                    val v0 = verts[idxs[0]]
                    for (k in 1 until idxs.lastIndex) {
                        out.add(Model3DTriangle(v0, verts[idxs[k]], verts[idxs[k + 1]], c))
                    }
                }
            }
        }
        return out
    }

    private fun loadStepTriangles(file: File): List<Model3DTriangle> {
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        val rx = Regex("""CARTESIAN_POINT\s*\(\s*'[^']*'\s*,\s*\(\s*([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)\s*,\s*([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)\s*,\s*([-+]?\d*\.?\d+(?:[eE][-+]?\d+)?)\s*\)\s*\)""")
        val pts = mutableListOf<CadPoint3D>()
        rx.findAll(text).take(6000).forEach { m ->
            val x = m.groupValues[1].toFloatOrNull() ?: return@forEach
            val y = m.groupValues[2].toFloatOrNull() ?: return@forEach
            val z = m.groupValues[3].toFloatOrNull() ?: return@forEach
            pts.add(CadPoint3D(x, y, z))
        }
        if (pts.size < 3) return emptyList()
        val minZ = pts.minOf { it.z }
        val maxZ = pts.maxOf { it.z }.let { if (abs(it - minZ) < 0.05f) minZ + 4f else it }
        val hull = convexHull2D(pts.map { CadPoint2D(it.x, it.y) })
        if (hull.size < 3) return emptyList()
        val out = mutableListOf<Model3DTriangle>()
        val color = 0xFF38BDF8.toInt()
        for (i in hull.indices) {
            val j = (i + 1) % hull.size
            val l0 = CadPoint3D(hull[i].x, hull[i].y, minZ)
            val l1 = CadPoint3D(hull[j].x, hull[j].y, minZ)
            val u0 = CadPoint3D(hull[i].x, hull[i].y, maxZ)
            val u1 = CadPoint3D(hull[j].x, hull[j].y, maxZ)
            out.add(Model3DTriangle(l0, l1, u1, color))
            out.add(Model3DTriangle(l0, u1, u0, color))
        }
        appendCapFan(out, hull, minZ, color, flip = true)
        appendCapFan(out, hull, maxZ, color, flip = false)
        return out
    }

    private fun normalizeMesh(
        title: String,
        formatTag: String,
        rawTris: List<Model3DTriangle>,
        maxPreviewTriangles: Int,
        sourceFile: File?
    ): Model3DMesh {
        var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
        rawTris.forEach { t ->
            listOf(t.a, t.b, t.c).forEach { p ->
                if (p.x < minX) minX = p.x; if (p.x > maxX) maxX = p.x
                if (p.y < minY) minY = p.y; if (p.y > maxY) maxY = p.y
                if (p.z < minZ) minZ = p.z; if (p.z > maxZ) maxZ = p.z
            }
        }
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val w = (maxX - minX).coerceAtLeast(0.1f)
        val h = (maxY - minY).coerceAtLeast(0.1f)
        val d = (maxZ - minZ).coerceAtLeast(0.1f)
        val maxExtent = maxOf(w, h, d).coerceAtLeast(0.1f)
        val invScale = 1.65f / maxExtent

        val stride = max(1, rawTris.size / maxPreviewTriangles)
        val sampled = ArrayList<Model3DTriangle>(min(rawTris.size, maxPreviewTriangles))
        var i = 0
        while (i < rawTris.size) {
            val t = rawTris[i]
            sampled.add(
                Model3DTriangle(
                    a = CadPoint3D((t.a.x - cx) * invScale, (t.a.y - cy) * invScale, (t.a.z - cz) * invScale),
                    b = CadPoint3D((t.b.x - cx) * invScale, (t.b.y - cy) * invScale, (t.b.z - cz) * invScale),
                    c = CadPoint3D((t.c.x - cx) * invScale, (t.c.y - cy) * invScale, (t.c.z - cz) * invScale),
                    colorArgb = t.colorArgb
                )
            )
            i += stride
        }
        return Model3DMesh(
            title = title,
            formatTag = formatTag,
            triangles = sampled,
            widthMm = CadShapeEngine.roundTenth(w),
            heightMm = CadShapeEngine.roundTenth(h),
            depthMm = CadShapeEngine.roundTenth(d),
            totalTriangleCount = rawTris.size,
            sourceFile = sourceFile
        )
    }

    private fun convexHull2D(pts: List<CadPoint2D>): List<CadPoint2D> {
        val sorted = pts.distinctBy { "${(it.x * 5).roundToInt()}_${(it.y * 5).roundToInt()}" }
            .sortedWith(compareBy<CadPoint2D> { it.x }.thenBy { it.y })
        if (sorted.size <= 3) return sorted
        fun cross(o: CadPoint2D, a: CadPoint2D, b: CadPoint2D) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
        val lower = mutableListOf<CadPoint2D>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), p) <= 0f) lower.removeAt(lower.lastIndex)
            lower.add(p)
        }
        val upper = mutableListOf<CadPoint2D>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), p) <= 0f) upper.removeAt(upper.lastIndex)
            upper.add(p)
        }
        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        val hull = lower + upper
        return if (hull.size > 36) hull.filterIndexed { idx, _ -> idx % (hull.size / 36 + 1) == 0 } else hull
    }

    // -------------------------------------------------------------------------
    // PURE-KOTLIN 360° ANIMATED GIF89a TURNTABLE RENDERER & ENCODER
    // -------------------------------------------------------------------------

    /**
     * Renders a smooth looping 360° rotating 3D preview GIF89a (no external libs needed!).
     */
    fun export3DPreviewGif(
        mesh: Model3DMesh,
        outFile: File,
        frameCount: Int = 24,
        sizePx: Int = 260,
        delayCs: Int = 7
    ): File? {
        return runCatching {
            outFile.parentFile?.mkdirs()
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val pixels = IntArray(sizePx * sizePx)

            // Build fixed 256-color RGB 3-3-2 global color table (indices 0..255)
            val palette = ByteArray(256 * 3)
            for (idx in 0 until 256) {
                val r = ((idx shr 5) and 0x07) * 255 / 7
                val g = ((idx shr 2) and 0x07) * 255 / 7
                val b = (idx and 0x03) * 255 / 3
                palette[idx * 3] = r.toByte()
                palette[idx * 3 + 1] = g.toByte()
                palette[idx * 3 + 2] = b.toByte()
            }

            BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                // GIF89a Header
                bos.write("GIF89a".toByteArray(Charsets.US_ASCII))
                // Logical Screen Descriptor
                writeShortLE(bos, sizePx)
                writeShortLE(bos, sizePx)
                bos.write(0xF7) // Global Color Table flag (1), color res (7), sort (0), size (7 -> 256 colors)
                bos.write(0x00) // Background color index
                bos.write(0x00) // Pixel aspect ratio
                // Global Color Table
                bos.write(palette)
                // NETSCAPE2.0 Looping Application Extension (infinite loop)
                bos.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
                bos.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
                bos.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))

                val indexed = ByteArray(sizePx * sizePx)
                for (f in 0 until frameCount) {
                    val yawDeg = (f.toFloat() / frameCount.toFloat()) * 360f
                    renderMeshFrameToCanvas(canvas, mesh, yawDeg = yawDeg, pitchDeg = 28f, sizePx = sizePx)
                    bmp.getPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
                    for (p in pixels.indices) {
                        val c = pixels[p]
                        val r = ((c shr 16) and 0xFF) shr 5
                        val g = ((c shr 8) and 0xFF) shr 5
                        val b = (c and 0xFF) shr 6
                        indexed[p] = ((r shl 5) or (g shl 2) or b).toByte()
                    }
                    // Graphic Control Extension
                    bos.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x04))
                    writeShortLE(bos, delayCs)
                    bos.write(0x00) // transparent index (unused)
                    bos.write(0x00) // block terminator
                    // Image Descriptor
                    bos.write(0x2C)
                    writeShortLE(bos, 0)
                    writeShortLE(bos, 0)
                    writeShortLE(bos, sizePx)
                    writeShortLE(bos, sizePx)
                    bos.write(0x00) // no local color table
                    // LZW Image Data (minCodeSize = 8)
                    encodeLzwGifData(bos, indexed, minCodeSize = 8)
                }
                // GIF Trailer
                bos.write(0x3B)
                bos.flush()
            }
            bmp.recycle()
            outFile
        }.getOrNull()
    }

    /**
     * Renders a crisp isometric shaded 2D PNG snapshot of any [Model3DMesh].
     */
    fun renderMeshPreviewPng(
        mesh: Model3DMesh,
        outFile: File,
        sizePx: Int = 640
    ): File? = runCatching {
        outFile.parentFile?.mkdirs()
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            renderMeshFrameToCanvas(canvas, mesh, yawDeg = 38f, pitchDeg = 28f, sizePx = sizePx)
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
            outFile
        } finally {
            bmp.recycle()
        }
    }.getOrNull()

    /**
     * Encodes any list of arbitrary [Bitmap] frames (e.g. from Video frames or slides)
     * into a looping GIF89a animated file using the pure-Kotlin LZW encoder.
     */
    fun encodeBitmapsToAnimatedGif(
        frames: List<Bitmap>,
        outFile: File,
        delayCs: Int = 12
    ): File? = runCatching {
        if (frames.isEmpty()) return null
        val w = frames.first().width.coerceAtLeast(16)
        val h = frames.first().height.coerceAtLeast(16)
        outFile.parentFile?.mkdirs()

        val palette = ByteArray(256 * 3)
        for (idx in 0 until 256) {
            palette[idx * 3] = (((idx shr 5) and 0x07) * 255 / 7).toByte()
            palette[idx * 3 + 1] = (((idx shr 2) and 0x07) * 255 / 7).toByte()
            palette[idx * 3 + 2] = ((idx and 0x03) * 255 / 3).toByte()
        }

        val pixels = IntArray(w * h)
        val indexed = ByteArray(w * h)

        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
            bos.write("GIF89a".toByteArray(Charsets.US_ASCII))
            writeShortLE(bos, w)
            writeShortLE(bos, h)
            bos.write(0xF7)
            bos.write(0x00)
            bos.write(0x00)
            bos.write(palette)
            bos.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
            bos.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            bos.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))

            for (rawFrame in frames) {
                val frame = if (rawFrame.width == w && rawFrame.height == h) rawFrame
                else Bitmap.createScaledBitmap(rawFrame, w, h, true)
                try {
                    frame.getPixels(pixels, 0, w, 0, 0, w, h)
                    for (p in pixels.indices) {
                        val c = pixels[p]
                        val r = ((c shr 16) and 0xFF) shr 5
                        val g = ((c shr 8) and 0xFF) shr 5
                        val b = (c and 0xFF) shr 6
                        indexed[p] = ((r shl 5) or (g shl 2) or b).toByte()
                    }
                    bos.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x04))
                    writeShortLE(bos, delayCs.coerceIn(4, 100))
                    bos.write(0x00)
                    bos.write(0x00)
                    bos.write(0x2C)
                    writeShortLE(bos, 0)
                    writeShortLE(bos, 0)
                    writeShortLE(bos, w)
                    writeShortLE(bos, h)
                    bos.write(0x00)
                    encodeLzwGifData(bos, indexed, minCodeSize = 8)
                } finally {
                    if (frame !== rawFrame) frame.recycle()
                }
            }
            bos.write(0x3B)
            bos.flush()
        }
        outFile
    }.getOrNull()

    private fun renderMeshFrameToCanvas(
        canvas: Canvas,
        mesh: Model3DMesh,
        yawDeg: Float,
        pitchDeg: Float,
        sizePx: Int
    ) {
        canvas.drawColor(Color.rgb(10, 15, 28))

        val cx = sizePx * 0.5f
        val cy = sizePx * 0.52f
        val scale = sizePx * 0.36f
        val yaw = yawDeg * (PI / 180.0)
        val pitch = pitchDeg * (PI / 180.0)
        val cosY = cos(yaw).toFloat(); val sinY = sin(yaw).toFloat()
        val cosP = cos(pitch).toFloat(); val sinP = sin(pitch).toFloat()

        // Subtle turntable floor ring
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 56, 189, 248)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        canvas.drawOval(
            cx - scale * 0.92f,
            cy + scale * 0.42f,
            cx + scale * 0.92f,
            cy + scale * 0.86f,
            ringPaint
        )

        fun rot(p: CadPoint3D): CadPoint3D {
            val rx = p.x * cosY - p.y * sinY
            val ry = p.x * sinY + p.y * cosY
            val rz = p.z
            val y2 = ry * cosP - rz * sinP
            val z2 = ry * sinP + rz * cosP
            return CadPoint3D(rx, y2, z2)
        }

        data class ProjectedTri(
            val x1: Float, val y1: Float,
            val x2: Float, val y2: Float,
            val x3: Float, val y3: Float,
            val depth: Float,
            val fillColor: Int
        )

        val projected = ArrayList<ProjectedTri>(mesh.triangles.size)
        mesh.triangles.forEach { t ->
            val a = rot(t.a)
            val b = rot(t.b)
            val c = rot(t.c)
            val ux = b.x - a.x; val uy = b.y - a.y; val uz = b.z - a.z
            val vx = c.x - a.x; val vy = c.y - a.y; val vz = c.z - a.z
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            // Directional light from top-front-right
            val dot = abs((nx * 0.35f + ny * -0.45f + nz * 0.82f) / len).coerceIn(0.24f, 1.0f)
            val shade = 0.34f + dot * 0.66f
            val r = (((t.colorArgb shr 16) and 0xFF) * shade).roundToInt().coerceIn(0, 255)
            val g = (((t.colorArgb shr 8) and 0xFF) * shade).roundToInt().coerceIn(0, 255)
            val bl = ((t.colorArgb and 0xFF) * shade).roundToInt().coerceIn(0, 255)

            fun proj(p: CadPoint3D): Pair<Float, Float> {
                val persp = 4.4f / (4.4f - p.y * 0.42f).coerceAtLeast(1.2f)
                return (cx + p.x * scale * persp) to (cy - p.z * scale * persp)
            }
            val (x1, y1) = proj(a)
            val (x2, y2) = proj(b)
            val (x3, y3) = proj(c)
            val depth = (a.y + b.y + c.y) / 3f
            projected.add(ProjectedTri(x1, y1, x2, y2, x3, y3, depth, Color.rgb(r, g, bl)))
        }
        projected.sortBy { it.depth }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
            color = Color.argb(60, 255, 255, 255)
        }
        val path = Path()
        projected.forEach { tri ->
            path.reset()
            path.moveTo(tri.x1, tri.y1)
            path.lineTo(tri.x2, tri.y2)
            path.lineTo(tri.x3, tri.y3)
            path.close()
            fillPaint.color = tri.fillColor
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, strokePaint)
        }

        // Format badge top-left
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(45, 212, 191)
            textSize = sizePx * 0.068f
            isFakeBoldText = true
        }
        canvas.drawText("3D · ${mesh.formatTag}", 10f, sizePx * 0.095f, badgePaint)
    }

    private fun writeShortLE(out: BufferedOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }

    /**
     * Compact, standards-compliant GIF LZW encoder (variable code width 9..12 bits + sub-block framing).
     */
    private fun encodeLzwGifData(out: BufferedOutputStream, data: ByteArray, minCodeSize: Int) {
        out.write(minCodeSize)
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var nextCode = eoiCode + 1
        var codeSize = minCodeSize + 1

        val dict = HashMap<Int, Int>(4096)
        val subBlock = ByteArrayOutputStream(256)
        var bitBuf = 0
        var bitCount = 0

        fun flushSubBlock() {
            if (subBlock.size() > 0) {
                val arr = subBlock.toByteArray()
                out.write(arr.size)
                out.write(arr)
                subBlock.reset()
            }
        }

        fun emit(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                subBlock.write(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
                if (subBlock.size() == 255) flushSubBlock()
            }
        }

        emit(clearCode)
        if (data.isNotEmpty()) {
            var prefix = data[0].toInt() and 0xFF
            for (i in 1 until data.size) {
                val k = data[i].toInt() and 0xFF
                val key = (prefix shl 8) or k
                val existing = dict[key]
                if (existing != null) {
                    prefix = existing
                } else {
                    emit(prefix)
                    if (nextCode < 4096) {
                        dict[key] = nextCode++
                        if (nextCode > (1 shl codeSize) && codeSize < 12) {
                            codeSize++
                        }
                    } else {
                        emit(clearCode)
                        dict.clear()
                        nextCode = eoiCode + 1
                        codeSize = minCodeSize + 1
                    }
                    prefix = k
                }
            }
            emit(prefix)
        }
        emit(eoiCode)
        if (bitCount > 0) {
            subBlock.write(bitBuf and 0xFF)
        }
        flushSubBlock()
        out.write(0x00) // sub-block terminator
    }
}

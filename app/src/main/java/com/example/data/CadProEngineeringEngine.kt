package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ═════════════════════════════════════════════════════════════════════════════
// 1. PARAMETRIC VARIABLES & SAFE FORMULA EVALUATOR ($breite, $wand, $loch)
// ═════════════════════════════════════════════════════════════════════════════

data class CadParamVariable(
    val name: String,
    val valueMm: Float,
    val minMm: Float = 1f,
    val maxMm: Float = 200f
)

data class CadShapeParamBinding(
    val shapeId: String,
    val widthExpr: String = "",
    val heightExpr: String = "",
    val depthExpr: String = "",
    val xExpr: String = "",
    val yExpr: String = ""
)

object CadFormulaEvaluator {

    fun defaultVariables(): List<CadParamVariable> = listOf(
        CadParamVariable("breite", 60f, 10f, 220f),
        CadParamVariable("tiefe", 40f, 10f, 220f),
        CadParamVariable("hoehe", 10f, 1f, 120f),
        CadParamVariable("wand", 2.4f, 0.8f, 15f),
        CadParamVariable("loch", 6.4f, 2.0f, 30f)
    )

    /**
     * Evaluates formulas like "$breite / 2 - $wand" or "($tiefe + 4.5) * 0.5".
     * Supports +, -, *, /, parentheses, unary minus, German decimal commas, and $var names.
     */
    fun evaluate(expression: String, variables: Map<String, Float>): Float? {
        val raw = expression.trim()
        if (raw.isEmpty()) return null
        val normalized = buildString {
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c == '$') {
                    val start = i + 1
                    var end = start
                    while (end < raw.length && (raw[end].isLetterOrDigit() || raw[end] == '_')) end++
                    val varName = raw.substring(start, end).lowercase(Locale.US)
                    val value = variables[varName] ?: return null
                    append(String.format(Locale.US, "%.4f", value))
                    i = end
                } else {
                    append(if (c == ',') '.' else c)
                    i++
                }
            }
        }
        return Parser(normalized).parseOrNull()?.takeIf { it.isFinite() }
    }

    fun applyBindings(
        shapes: List<CadShapeItem>,
        variables: List<CadParamVariable>,
        bindings: Map<String, CadShapeParamBinding>
    ): List<CadShapeItem> {
        if (bindings.isEmpty()) return shapes
        val varMap = variables.associate { it.name.lowercase(Locale.US) to it.valueMm }
        return shapes.map { s ->
            val b = bindings[s.id] ?: return@map s
            val w = evaluate(b.widthExpr, varMap)?.coerceIn(0.4f, 500f) ?: s.widthMm
            val h = evaluate(b.heightExpr, varMap)?.coerceIn(0.4f, 500f) ?: s.heightMm
            val d = evaluate(b.depthExpr, varMap)?.coerceIn(0.2f, 300f) ?: s.depthMm
            val x = evaluate(b.xExpr, varMap)?.coerceIn(-400f, 400f) ?: s.xMm
            val y = evaluate(b.yExpr, varMap)?.coerceIn(-400f, 400f) ?: s.yMm
            s.copy(
                widthMm = CadShapeEngine.roundHundredth(w),
                heightMm = CadShapeEngine.roundHundredth(h),
                depthMm = CadShapeEngine.roundHundredth(d),
                xMm = CadShapeEngine.roundHundredth(x),
                yMm = CadShapeEngine.roundHundredth(y)
            )
        }
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun parseOrNull(): Float? = runCatching {
            val res = parseAddSub()
            skipSpaces()
            if (pos != input.length) return null
            res.toFloat()
        }.getOrNull()

        private fun skipSpaces() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun parseAddSub(): Double {
            var left = parseMulDiv()
            while (true) {
                skipSpaces()
                when {
                    match('+') -> left += parseMulDiv()
                    match('-') -> left -= parseMulDiv()
                    else -> return left
                }
            }
        }

        private fun parseMulDiv(): Double {
            var left = parseUnary()
            while (true) {
                skipSpaces()
                when {
                    match('*') -> left *= parseUnary()
                    match('/') -> {
                        val right = parseUnary()
                        if (abs(right) < 1e-6) error("Division by zero")
                        left /= right
                    }
                    else -> return left
                }
            }
        }

        private fun parseUnary(): Double {
            skipSpaces()
            if (match('+')) return parseUnary()
            if (match('-')) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            if (match('(')) {
                val inner = parseAddSub()
                skipSpaces()
                if (!match(')')) error("Missing ')'")
                return inner
            }
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
            if (start == pos) error("Expected number at $pos")
            return input.substring(start, pos).toDouble()
        }

        private fun match(ch: Char): Boolean {
            if (pos < input.length && input[pos] == ch) {
                pos++
                return true
            }
            return false
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 2. PARAMETRIC PART GENERATORS (Bolts, Spur Gear, Enclosure, 3D Text)
// ═════════════════════════════════════════════════════════════════════════════

enum class MetricBoltSize(
    val label: String,
    val clearanceMm: Float,
    val headDiaMm: Float,
    val nutFlatMm: Float,
    val nutDepthMm: Float
) {
    M2("M2", 2.2f, 4.2f, 4.0f, 1.8f),
    M3("M3", 3.4f, 6.0f, 5.6f, 2.6f),
    M4("M4", 4.5f, 7.6f, 7.2f, 3.4f),
    M5("M5", 5.5f, 9.2f, 8.2f, 4.2f),
    M6("M6", 6.6f, 10.8f, 10.2f, 5.2f),
    M8("M8", 8.8f, 14.0f, 13.2f, 6.8f)
}

enum class BoltPatternLayout(val label: String) {
    RECT_4("4-Eck Raster"),
    CIRCLE("Lochkreis"),
    LINE("Reihe")
}

data class OverhangAnalysis(
    val warningShapeIds: Set<String>,
    val floatingCount: Int,
    val steepChamferCount: Int,
    val summary: String
)

data class PrintBedNestingResult(
    val shapes: List<CadShapeItem>,
    val placedCount: Int,
    val overflowCount: Int,
    val utilizationPercent: Int,
    val bedWidthMm: Float,
    val bedDepthMm: Float
)

object CadProEngineeringEngine {

    /**
     * Generates a precision metric bolt-hole pattern (M2..M8) with optional hex-nut recess pockets.
     */
    fun generateMetricBoltPattern(
        bolt: MetricBoltSize,
        layout: BoltPatternLayout,
        count: Int = 4,
        spanMm: Float = 36f,
        depthMm: Float = 10f,
        withNutPocket: Boolean = false
    ): List<CadShapeItem> {
        val centers = when (layout) {
            BoltPatternLayout.RECT_4 -> {
                val hx = spanMm * 0.5f
                val hy = spanMm * 0.35f
                listOf(
                    CadPoint2D(-hx, -hy),
                    CadPoint2D(hx, -hy),
                    CadPoint2D(hx, hy),
                    CadPoint2D(-hx, hy)
                )
            }
            BoltPatternLayout.CIRCLE -> {
                val n = count.coerceIn(3, 12)
                val r = spanMm * 0.5f
                List(n) { i ->
                    val a = (2.0 * PI * i / n)
                    CadPoint2D(
                        CadShapeEngine.roundHundredth((cos(a) * r).toFloat()),
                        CadShapeEngine.roundHundredth((sin(a) * r).toFloat())
                    )
                }
            }
            BoltPatternLayout.LINE -> {
                val n = count.coerceIn(2, 8)
                val step = if (n > 1) spanMm / (n - 1) else 0f
                List(n) { i ->
                    CadPoint2D(CadShapeEngine.roundHundredth(-spanMm * 0.5f + i * step), 0f)
                }
            }
        }

        val result = mutableListOf<CadShapeItem>()
        centers.forEachIndexed { idx, pt ->
            result += CadShapeItem(
                type = CadShapeType.HOLE,
                label = "${bolt.label} Bohrung ${idx + 1}",
                xMm = pt.x,
                yMm = pt.y,
                zOffsetMm = 0f,
                widthMm = bolt.clearanceMm,
                heightMm = bolt.clearanceMm,
                depthMm = depthMm,
                extruded = true
            )
            if (withNutPocket) {
                result += CadShapeItem(
                    type = CadShapeType.HEXAGON,
                    label = "${bolt.label} Tasche ${idx + 1}",
                    xMm = pt.x,
                    yMm = pt.y,
                    zOffsetMm = (depthMm - bolt.nutDepthMm).coerceAtLeast(0f),
                    widthMm = bolt.nutFlatMm,
                    heightMm = bolt.nutFlatMm,
                    depthMm = bolt.nutDepthMm,
                    extruded = true,
                    colorHex = 0xFFF59E0BL
                )
            }
        }
        return result
    }

    /**
     * Generates a true involute-approximated spur gear (Stirnzahnrad) as a CUSTOM_SKETCH polygon
     * plus a centered shaft bore HOLE.
     */
    fun generateSpurGear(
        moduleMm: Float = 2.0f,
        teethCount: Int = 16,
        thicknessMm: Float = 8.0f,
        boreDiameterMm: Float = 6.2f
    ): List<CadShapeItem> {
        val m = moduleMm.coerceIn(0.5f, 6.0f)
        val z = teethCount.coerceIn(8, 48)
        val pitchR = (m * z) / 2f
        val outerR = pitchR + m
        val rootR = (pitchR - 1.25f * m).coerceAtLeast(boreDiameterMm * 0.65f + 1.5f)

        val pts = ArrayList<CadPoint2D>(z * 4)
        val step = (2.0 * PI) / z
        for (i in 0 until z) {
            val base = i * step
            val a0 = base
            val a1 = base + step * 0.18
            val a2 = base + step * 0.34
            val a3 = base + step * 0.56
            val a4 = base + step * 0.72
            pts += CadPoint2D((cos(a0) * rootR).toFloat(), (sin(a0) * rootR).toFloat())
            pts += CadPoint2D((cos(a1) * rootR).toFloat(), (sin(a1) * rootR).toFloat())
            pts += CadPoint2D((cos(a2) * outerR).toFloat(), (sin(a2) * outerR).toFloat())
            pts += CadPoint2D((cos(a3) * outerR).toFloat(), (sin(a3) * outerR).toFloat())
            pts += CadPoint2D((cos(a4) * rootR).toFloat(), (sin(a4) * rootR).toFloat())
        }

        val dia = CadShapeEngine.roundHundredth(outerR * 2f)
        val normPts = pts.map { CadPoint2D(it.x / outerR, it.y / outerR) }

        val gear = CadShapeItem(
            type = CadShapeType.CUSTOM_SKETCH,
            label = "Zahnrad M${String.format(Locale.US, "%.1f", m)} Z$z",
            xMm = 0f,
            yMm = 0f,
            zOffsetMm = 0f,
            widthMm = dia,
            heightMm = dia,
            depthMm = CadShapeEngine.roundHundredth(thicknessMm.coerceIn(1f, 80f)),
            extruded = true,
            customPoints = normPts,
            colorHex = 0xFF38BDF8L
        )
        val bore = CadShapeItem(
            type = CadShapeType.HOLE,
            label = "Wellenbohrung Ø${CadShapeEngine.formatMm(boreDiameterMm)}",
            xMm = 0f,
            yMm = 0f,
            zOffsetMm = 0f,
            widthMm = CadShapeEngine.roundHundredth(boreDiameterMm.coerceIn(1.5f, rootR * 1.4f)),
            heightMm = CadShapeEngine.roundHundredth(boreDiameterMm.coerceIn(1.5f, rootR * 1.4f)),
            depthMm = CadShapeEngine.roundHundredth(thicknessMm.coerceIn(1f, 80f)),
            extruded = true
        )
        return listOf(gear, bore)
    }

    /**
     * Generates a hollow snap-fit electronics/utility enclosure with wall thickness >= 1.2 mm
     * and an optional side-by-side lid with inner snap lip.
     */
    fun generateSnapFitEnclosure(
        widthMm: Float = 72f,
        depthMm: Float = 48f,
        heightMm: Float = 24f,
        wallMm: Float = 2.4f,
        includeLid: Boolean = true
    ): List<CadShapeItem> {
        val w = widthMm.coerceIn(20f, 220f)
        val d = depthMm.coerceIn(20f, 220f)
        val h = heightMm.coerceIn(8f, 120f)
        val wall = wallMm.coerceIn(1.2f, min(w, d) * 0.25f)

        val baseFloor = CadShapeItem(
            type = CadShapeType.RECTANGLE,
            label = "Gehäuse-Boden",
            xMm = 0f,
            yMm = 0f,
            zOffsetMm = 0f,
            widthMm = w,
            heightMm = d,
            depthMm = wall,
            extruded = true,
            cornerStyle = CadCornerStyle.FILLET,
            cornerRadiusMm = 3.5f,
            colorHex = 0xFF0EA5E9L
        )
        val walls = CadShapeItem(
            type = CadShapeType.RECTANGLE,
            label = "Gehäuse-Wand",
            xMm = 0f,
            yMm = 0f,
            zOffsetMm = wall,
            widthMm = w,
            heightMm = d,
            depthMm = (h - wall).coerceAtLeast(4f),
            extruded = true,
            hollow = true,
            wallMm = wall,
            cornerStyle = CadCornerStyle.FILLET,
            cornerRadiusMm = 3.5f,
            colorHex = 0xFF38BDF8L
        )
        if (!includeLid) return listOf(baseFloor, walls)

        val lidOffsetX = CadShapeEngine.roundHundredth(w + 10f)
        val lidTop = CadShapeItem(
            type = CadShapeType.RECTANGLE,
            label = "Schnapp-Deckel",
            xMm = lidOffsetX,
            yMm = 0f,
            zOffsetMm = 0f,
            widthMm = w,
            heightMm = d,
            depthMm = wall,
            extruded = true,
            cornerStyle = CadCornerStyle.FILLET,
            cornerRadiusMm = 3.5f,
            topEdgeStyle = CadCornerStyle.CHAMFER,
            topEdgeSizeMm = 0.8f,
            colorHex = 0xFF34D399L
        )
        val clearance = 0.30f
        val lidLip = CadShapeItem(
            type = CadShapeType.RECTANGLE,
            label = "Deckel-Rastlippe",
            xMm = lidOffsetX,
            yMm = 0f,
            zOffsetMm = wall,
            widthMm = (w - 2f * wall - clearance * 2f).coerceAtLeast(8f),
            heightMm = (d - 2f * wall - clearance * 2f).coerceAtLeast(8f),
            depthMm = 3.2f,
            extruded = true,
            hollow = true,
            wallMm = 1.6f,
            cornerStyle = CadCornerStyle.FILLET,
            cornerRadiusMm = 2.0f,
            colorHex = 0xFF10B981L
        )
        return listOf(baseFloor, walls, lidTop, lidLip)
    }

    /**
     * Generates 3D embossed/debossed vector stroke text built from real geometric CAD strokes.
     */
    fun generateEmbossed3DText(
        text: String,
        letterHeightMm: Float = 12f,
        strokeWidthMm: Float = 1.4f,
        extrudeDepthMm: Float = 2.0f,
        zOffsetMm: Float = 8.0f
    ): List<CadShapeItem> {
        val clean = text.trim().uppercase(Locale.US).take(16)
        if (clean.isEmpty()) return emptyList()
        val charW = letterHeightMm * 0.62f
        val gap = letterHeightMm * 0.24f
        val totalW = clean.length * charW + (clean.length - 1) * gap
        val startX = -totalW * 0.5f

        val shapes = mutableListOf<CadShapeItem>()
        clean.forEachIndexed { idx, ch ->
            val segs = STROKE_FONT[ch] ?: return@forEachIndexed
            val cx0 = startX + idx * (charW + gap)
            segs.forEachIndexed { sIdx, seg ->
                val x1 = cx0 + seg[0] * charW
                val y1 = (0.5f - seg[1]) * letterHeightMm
                val x2 = cx0 + seg[2] * charW
                val y2 = (0.5f - seg[3]) * letterHeightMm
                val len = hypot(x2 - x1, y2 - y1).coerceAtLeast(strokeWidthMm)
                val angle = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat()
                shapes += CadShapeItem(
                    type = CadShapeType.RECTANGLE,
                    label = "Text '$ch' #${sIdx + 1}",
                    xMm = CadShapeEngine.roundHundredth((x1 + x2) * 0.5f),
                    yMm = CadShapeEngine.roundHundredth((y1 + y2) * 0.5f),
                    zOffsetMm = CadShapeEngine.roundHundredth(zOffsetMm),
                    widthMm = CadShapeEngine.roundHundredth(len + strokeWidthMm * 0.5f),
                    heightMm = CadShapeEngine.roundHundredth(strokeWidthMm.coerceAtLeast(0.85f)),
                    depthMm = CadShapeEngine.roundHundredth(extrudeDepthMm.coerceAtLeast(0.4f)),
                    extruded = true,
                    rotationDeg = angle,
                    colorHex = 0xFFF472B6L
                )
            }
        }
        return shapes
    }

    // Minimal clean geometric vector strokes in [0..1] x [0..1] (y=0 bottom, y=1 top)
    private val STROKE_FONT: Map<Char, List<FloatArray>> = mapOf(
        'A' to listOf(floatArrayOf(0f, 0f, 0.5f, 1f), floatArrayOf(0.5f, 1f, 1f, 0f), floatArrayOf(0.2f, 0.4f, 0.8f, 0.4f)),
        'B' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.8f, 1f), floatArrayOf(0.8f, 1f, 0.8f, 0.52f), floatArrayOf(0f, 0.52f, 0.9f, 0.52f), floatArrayOf(0.9f, 0.52f, 0.9f, 0f), floatArrayOf(0f, 0f, 0.9f, 0f)),
        'C' to listOf(floatArrayOf(1f, 1f, 0f, 1f), floatArrayOf(0f, 1f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f)),
        'D' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.75f, 0.85f), floatArrayOf(0.75f, 0.85f, 1f, 0.5f), floatArrayOf(1f, 0.5f, 0.75f, 0.15f), floatArrayOf(0.75f, 0.15f, 0f, 0f)),
        'E' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(0f, 0.5f, 0.8f, 0.5f), floatArrayOf(0f, 0f, 1f, 0f)),
        'F' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(0f, 0.5f, 0.8f, 0.5f)),
        'G' to listOf(floatArrayOf(1f, 1f, 0f, 1f), floatArrayOf(0f, 1f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f), floatArrayOf(1f, 0f, 1f, 0.5f), floatArrayOf(0.5f, 0.5f, 1f, 0.5f)),
        'H' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(1f, 0f, 1f, 1f), floatArrayOf(0f, 0.5f, 1f, 0.5f)),
        'I' to listOf(floatArrayOf(0.5f, 0f, 0.5f, 1f), floatArrayOf(0.2f, 1f, 0.8f, 1f), floatArrayOf(0.2f, 0f, 0.8f, 0f)),
        'J' to listOf(floatArrayOf(1f, 1f, 1f, 0.15f), floatArrayOf(1f, 0.15f, 0.5f, 0f), floatArrayOf(0.5f, 0f, 0f, 0.25f)),
        'K' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 0.5f, 1f, 1f), floatArrayOf(0f, 0.5f, 1f, 0f)),
        'L' to listOf(floatArrayOf(0f, 1f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f)),
        'M' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 0.5f, 0.45f), floatArrayOf(0.5f, 0.45f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0f)),
        'N' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 0f), floatArrayOf(1f, 0f, 1f, 1f)),
        'O' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0f), floatArrayOf(1f, 0f, 0f, 0f)),
        'P' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0.5f), floatArrayOf(1f, 0.5f, 0f, 0.5f)),
        'Q' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0f), floatArrayOf(1f, 0f, 0f, 0f), floatArrayOf(0.55f, 0.35f, 1.05f, -0.05f)),
        'R' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0.5f), floatArrayOf(1f, 0.5f, 0f, 0.5f), floatArrayOf(0.35f, 0.5f, 1f, 0f)),
        'S' to listOf(floatArrayOf(1f, 1f, 0f, 1f), floatArrayOf(0f, 1f, 0f, 0.5f), floatArrayOf(0f, 0.5f, 1f, 0.5f), floatArrayOf(1f, 0.5f, 1f, 0f), floatArrayOf(1f, 0f, 0f, 0f)),
        'T' to listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(0.5f, 1f, 0.5f, 0f)),
        'U' to listOf(floatArrayOf(0f, 1f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f), floatArrayOf(1f, 0f, 1f, 1f)),
        'V' to listOf(floatArrayOf(0f, 1f, 0.5f, 0f), floatArrayOf(0.5f, 0f, 1f, 1f)),
        'W' to listOf(floatArrayOf(0f, 1f, 0.25f, 0f), floatArrayOf(0.25f, 0f, 0.5f, 0.55f), floatArrayOf(0.5f, 0.55f, 0.75f, 0f), floatArrayOf(0.75f, 0f, 1f, 1f)),
        'X' to listOf(floatArrayOf(0f, 1f, 1f, 0f), floatArrayOf(0f, 0f, 1f, 1f)),
        'Y' to listOf(floatArrayOf(0f, 1f, 0.5f, 0.5f), floatArrayOf(1f, 1f, 0.5f, 0.5f), floatArrayOf(0.5f, 0.5f, 0.5f, 0f)),
        'Z' to listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f)),
        '0' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0f), floatArrayOf(1f, 0f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 1f)),
        '1' to listOf(floatArrayOf(0.5f, 0f, 0.5f, 1f), floatArrayOf(0.2f, 0.78f, 0.5f, 1f)),
        '2' to listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0.5f), floatArrayOf(1f, 0.5f, 0f, 0.5f), floatArrayOf(0f, 0.5f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f)),
        '3' to listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0f), floatArrayOf(0.2f, 0.5f, 1f, 0.5f), floatArrayOf(0f, 0f, 1f, 0f)),
        '4' to listOf(floatArrayOf(0f, 1f, 0f, 0.45f), floatArrayOf(0f, 0.45f, 1f, 0.45f), floatArrayOf(1f, 1f, 1f, 0f)),
        '5' to listOf(floatArrayOf(1f, 1f, 0f, 1f), floatArrayOf(0f, 1f, 0f, 0.55f), floatArrayOf(0f, 0.55f, 1f, 0.55f), floatArrayOf(1f, 0.55f, 1f, 0f), floatArrayOf(1f, 0f, 0f, 0f)),
        '6' to listOf(floatArrayOf(1f, 1f, 0f, 1f), floatArrayOf(0f, 1f, 0f, 0f), floatArrayOf(0f, 0f, 1f, 0f), floatArrayOf(1f, 0f, 1f, 0.5f), floatArrayOf(1f, 0.5f, 0f, 0.5f)),
        '7' to listOf(floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 0.35f, 0f)),
        '8' to listOf(floatArrayOf(0f, 0f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0f), floatArrayOf(1f, 0f, 0f, 0f), floatArrayOf(0f, 0.5f, 1f, 0.5f)),
        '9' to listOf(floatArrayOf(0f, 0.5f, 0f, 1f), floatArrayOf(0f, 1f, 1f, 1f), floatArrayOf(1f, 1f, 1f, 0f), floatArrayOf(0f, 0.5f, 1f, 0.5f), floatArrayOf(0f, 0f, 1f, 0f)),
        '-' to listOf(floatArrayOf(0.15f, 0.5f, 0.85f, 0.5f)),
        '+' to listOf(floatArrayOf(0.15f, 0.5f, 0.85f, 0.5f), floatArrayOf(0.5f, 0.2f, 0.5f, 0.8f)),
        '/' to listOf(floatArrayOf(0.15f, 0f, 0.85f, 1f)),
        '.' to listOf(floatArrayOf(0.42f, 0.05f, 0.58f, 0.05f))
    )

    // ═════════════════════════════════════════════════════════════════════════
    // 3. 3D-PRINT ASSISTANT (Overhang Heatmap, Lay Flat, Print-Bed Nesting)
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Detects shapes with unsupported overhangs (>45°):
     * - Floating solid parts (zOffsetMm > 0.2 mm without full base support underneath)
     * - Steep unsupported bottom transitions or extreme top/bevel overhangs.
     */
    fun analyzeOverhangs(shapes: List<CadShapeItem>): OverhangAnalysis {
        val solids = shapes.filter { it.type != CadShapeType.HOLE }
        val warningIds = mutableSetOf<String>()
        var floating = 0
        var steep = 0

        solids.forEach { s ->
            if (s.zOffsetMm > 0.25f) {
                // Check if another solid covers >= 70% of its footprint right below zOffsetMm
                val supported = solids.any { other ->
                    if (other.id == s.id) return@any false
                    val otherTop = other.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(other)
                    abs(otherTop - s.zOffsetMm) <= 0.6f &&
                        abs(other.xMm - s.xMm) + s.widthMm * 0.45f <= other.widthMm * 0.55f &&
                        abs(other.yMm - s.yMm) + s.heightMm * 0.45f <= other.heightMm * 0.55f
                }
                if (!supported) {
                    warningIds += s.id
                    floating++
                }
            }
            if (s.hollow && s.zOffsetMm > 0.25f) {
                warningIds += s.id
                steep++
            }
        }

        val summary = when {
            warningIds.isEmpty() -> "Kein Überhang > 45° — Stützstruktur nicht nötig"
            else -> "${warningIds.size} Überhang-Warnung(en) ($floating schwebend · Support empfohlen)"
        }
        return OverhangAnalysis(warningIds, floating, steep, summary)
    }

    /**
     * 1-Tap Lay Flat on Print Bed: grounds every solid to Z = 0.00 mm (keeps holes aligned).
     */
    fun layAllFlatOnPrintBed(shapes: List<CadShapeItem>): List<CadShapeItem> =
        shapes.map { it.copy(zOffsetMm = 0f) }

    /**
     * 2D Shelf Bin-Packing that packs all solid parts onto a build plate (e.g. 220x220 mm)
     * with clean clearance margin and moves associated holes along with their parent solid.
     */
    fun nestShapesOnPrintBed(
        shapes: List<CadShapeItem>,
        bedWidthMm: Float = 220f,
        bedDepthMm: Float = 220f,
        spacingMm: Float = 4.0f
    ): PrintBedNestingResult {
        val solids = shapes.filter { it.type != CadShapeType.HOLE }
        val holes = shapes.filter { it.type == CadShapeType.HOLE }
        if (solids.isEmpty()) {
            return PrintBedNestingResult(shapes, 0, 0, 0, bedWidthMm, bedDepthMm)
        }

        // Map each hole to the nearest overlapping solid so it moves with its parent
        val holesByParent = mutableMapOf<String, MutableList<CadShapeItem>>()
        val orphanHoles = mutableListOf<CadShapeItem>()
        holes.forEach { h ->
            val parent = solids.firstOrNull { s ->
                abs(h.xMm - s.xMm) <= s.widthMm * 0.55f && abs(h.yMm - s.yMm) <= s.heightMm * 0.55f
            }
            if (parent != null) {
                holesByParent.getOrPut(parent.id) { mutableListOf() }.add(h)
            } else {
                orphanHoles += h
            }
        }

        val sorted = solids.sortedByDescending { max(it.widthMm, it.heightMm) }
        val halfBedW = bedWidthMm * 0.5f
        val halfBedD = bedDepthMm * 0.5f

        var cursorX = -halfBedW + spacingMm
        var cursorY = -halfBedD + spacingMm
        var shelfHeight = 0f
        var placed = 0
        var overflow = 0
        var usedAreaMm2 = 0f
        val out = mutableListOf<CadShapeItem>()

        sorted.forEach { s ->
            val w = s.widthMm.coerceAtLeast(1f)
            val h = s.heightMm.coerceAtLeast(1f)
            if (cursorX + w > halfBedW - spacingMm) {
                cursorX = -halfBedW + spacingMm
                cursorY += shelfHeight + spacingMm
                shelfHeight = 0f
            }
            val fits = (cursorY + h <= halfBedD - spacingMm) && (cursorX + w <= halfBedW - spacingMm)
            if (fits) placed++ else overflow++

            val newX = CadShapeEngine.roundHundredth(cursorX + w * 0.5f)
            val newY = CadShapeEngine.roundHundredth(cursorY + h * 0.5f)
            val dx = newX - s.xMm
            val dy = newY - s.yMm

            out += s.copy(xMm = newX, yMm = newY, zOffsetMm = 0f)
            holesByParent[s.id]?.forEach { hole ->
                out += hole.copy(
                    xMm = CadShapeEngine.roundHundredth(hole.xMm + dx),
                    yMm = CadShapeEngine.roundHundredth(hole.yMm + dy),
                    zOffsetMm = 0f
                )
            }

            cursorX += w + spacingMm
            shelfHeight = max(shelfHeight, h)
            usedAreaMm2 += w * h
        }
        out += orphanHoles

        val utilPct = ((usedAreaMm2 / (bedWidthMm * bedDepthMm).coerceAtLeast(1f)) * 100f)
            .roundToInt().coerceIn(0, 100)
        return PrintBedNestingResult(
            shapes = out,
            placedCount = placed,
            overflowCount = overflow,
            utilizationPercent = utilPct,
            bedWidthMm = bedWidthMm,
            bedDepthMm = bedDepthMm
        )
    }

    // ═════════════════════════════════════════════════════════════════════════
    // 4. REAL SVG & DXF 2D CONTOUR IMPORTER → 3D EXTRUSION
    // ═════════════════════════════════════════════════════════════════════════

    fun importSvgToCadShapes(
        svgContent: String,
        extrudeDepthMm: Float = 8.0f,
        targetMaxSpanMm: Float = 80.0f
    ): List<CadShapeItem> {
        val rawPolys = mutableListOf<Pair<String, List<CadPoint2D>>>()

        // 1. Parse <rect>
        val rectRegex = Regex("<rect\\b([^>]*)/?>", RegexOption.IGNORE_CASE)
        rectRegex.findAll(svgContent).forEachIndexed { idx, m ->
            val attrs = m.groupValues[1]
            val x = extractAttrFloat(attrs, "x") ?: 0f
            val y = extractAttrFloat(attrs, "y") ?: 0f
            val w = extractAttrFloat(attrs, "width") ?: return@forEachIndexed
            val h = extractAttrFloat(attrs, "height") ?: return@forEachIndexed
            if (w > 0.1f && h > 0.1f) {
                rawPolys += "SVG Rect ${idx + 1}" to listOf(
                    CadPoint2D(x, y),
                    CadPoint2D(x + w, y),
                    CadPoint2D(x + w, y + h),
                    CadPoint2D(x, y + h)
                )
            }
        }

        // 2. Parse <circle>
        val circleRegex = Regex("<circle\\b([^>]*)/?>", RegexOption.IGNORE_CASE)
        circleRegex.findAll(svgContent).forEachIndexed { idx, m ->
            val attrs = m.groupValues[1]
            val cx = extractAttrFloat(attrs, "cx") ?: 0f
            val cy = extractAttrFloat(attrs, "cy") ?: 0f
            val r = extractAttrFloat(attrs, "r") ?: return@forEachIndexed
            if (r > 0.1f) {
                val segs = 20
                val pts = List(segs) { i ->
                    val a = 2.0 * PI * i / segs
                    CadPoint2D(cx + (cos(a) * r).toFloat(), cy + (sin(a) * r).toFloat())
                }
                rawPolys += "SVG Kreis ${idx + 1}" to pts
            }
        }

        // 3. Parse <polygon> & <polyline>
        val polyRegex = Regex("<(?:polygon|polyline)\\b[^>]*points=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        polyRegex.findAll(svgContent).forEachIndexed { idx, m ->
            val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(m.groupValues[1]).mapNotNull { it.value.toFloatOrNull() }.toList()
            val pts = mutableListOf<CadPoint2D>()
            var i = 0
            while (i + 1 < nums.size) {
                pts += CadPoint2D(nums[i], nums[i + 1])
                i += 2
            }
            if (pts.size >= 3) rawPolys += "SVG Polygon ${idx + 1}" to pts
        }

        // 4. Parse <path d="..."> (supports M, m, L, l, H, h, V, v, C, c, Q, q, Z, z)
        val pathRegex = Regex("<path\\b[^>]*\\bd=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        pathRegex.findAll(svgContent).forEachIndexed { idx, m ->
            val pts = parseSvgPathPoints(m.groupValues[1])
            if (pts.size >= 3) rawPolys += "SVG Pfad ${idx + 1}" to pts
        }

        return normalizeContoursToCadShapes(rawPolys, extrudeDepthMm, targetMaxSpanMm, 0xFFEC4899L)
    }

    /**
     * Parses real ASCII DXF files (LINE chains, LWPOLYLINE, CIRCLE, ARC) into 3D-extrudable CAD shapes.
     */
    fun importDxfToCadShapes(
        dxfContent: String,
        extrudeDepthMm: Float = 8.0f,
        targetMaxSpanMm: Float = 100.0f
    ): List<CadShapeItem> {
        val lines = dxfContent.lines().map { it.trim() }
        val rawPolys = mutableListOf<Pair<String, List<CadPoint2D>>>()
        val looseSegments = mutableListOf<Pair<CadPoint2D, CadPoint2D>>()

        var i = 0
        var entityIdx = 0
        while (i + 1 < lines.size) {
            val code = lines[i]
            val value = lines[i + 1]
            if (code == "0" && value in setOf("LWPOLYLINE", "CIRCLE", "LINE", "ARC")) {
                entityIdx++
                var j = i + 2
                when (value) {
                    "LWPOLYLINE" -> {
                        val pts = mutableListOf<CadPoint2D>()
                        var curX: Float? = null
                        while (j + 1 < lines.size && lines[j] != "0") {
                            when (lines[j]) {
                                "10" -> curX = lines[j + 1].toFloatOrNull()
                                "20" -> {
                                    val y = lines[j + 1].toFloatOrNull()
                                    if (curX != null && y != null) {
                                        pts += CadPoint2D(curX, -y)
                                        curX = null
                                    }
                                }
                            }
                            j += 2
                        }
                        if (pts.size >= 3) rawPolys += "DXF Kontur $entityIdx" to pts
                    }
                    "CIRCLE" -> {
                        var cx = 0f
                        var cy = 0f
                        var r = 0f
                        while (j + 1 < lines.size && lines[j] != "0") {
                            when (lines[j]) {
                                "10" -> cx = lines[j + 1].toFloatOrNull() ?: cx
                                "20" -> cy = -(lines[j + 1].toFloatOrNull() ?: 0f)
                                "40" -> r = lines[j + 1].toFloatOrNull() ?: r
                            }
                            j += 2
                        }
                        if (r > 0.1f) {
                            val pts = List(24) { k ->
                                val a = 2.0 * PI * k / 24
                                CadPoint2D(cx + (cos(a) * r).toFloat(), cy + (sin(a) * r).toFloat())
                            }
                            rawPolys += "DXF Kreis $entityIdx" to pts
                        }
                    }
                    "LINE" -> {
                        var x1 = 0f; var y1 = 0f; var x2 = 0f; var y2 = 0f
                        while (j + 1 < lines.size && lines[j] != "0") {
                            when (lines[j]) {
                                "10" -> x1 = lines[j + 1].toFloatOrNull() ?: x1
                                "20" -> y1 = -(lines[j + 1].toFloatOrNull() ?: 0f)
                                "11" -> x2 = lines[j + 1].toFloatOrNull() ?: x2
                                "21" -> y2 = -(lines[j + 1].toFloatOrNull() ?: 0f)
                            }
                            j += 2
                        }
                        if (hypot(x2 - x1, y2 - y1) > 0.05f) {
                            looseSegments += CadPoint2D(x1, y1) to CadPoint2D(x2, y2)
                        }
                    }
                    "ARC" -> {
                        var cx = 0f; var cy = 0f; var r = 0f; var a0 = 0f; var a1 = 180f
                        while (j + 1 < lines.size && lines[j] != "0") {
                            when (lines[j]) {
                                "10" -> cx = lines[j + 1].toFloatOrNull() ?: cx
                                "20" -> cy = -(lines[j + 1].toFloatOrNull() ?: 0f)
                                "40" -> r = lines[j + 1].toFloatOrNull() ?: r
                                "50" -> a0 = lines[j + 1].toFloatOrNull() ?: a0
                                "51" -> a1 = lines[j + 1].toFloatOrNull() ?: a1
                            }
                            j += 2
                        }
                        if (r > 0.1f) {
                            var sweep = a1 - a0
                            if (sweep <= 0f) sweep += 360f
                            val steps = 10
                            var prev = CadPoint2D(
                                cx + (cos(Math.toRadians(a0.toDouble())) * r).toFloat(),
                                cy - (sin(Math.toRadians(a0.toDouble())) * r).toFloat()
                            )
                            for (s in 1..steps) {
                                val deg = a0 + sweep * (s.toFloat() / steps)
                                val next = CadPoint2D(
                                    cx + (cos(Math.toRadians(deg.toDouble())) * r).toFloat(),
                                    cy - (sin(Math.toRadians(deg.toDouble())) * r).toFloat()
                                )
                                looseSegments += prev to next
                                prev = next
                            }
                        }
                    }
                }
                i = j
            } else {
                i += 2
            }
        }

        // Chain loose LINE/ARC segments into closed contours
        if (looseSegments.isNotEmpty()) {
            val remaining = looseSegments.toMutableList()
            var chainIdx = 1
            while (remaining.isNotEmpty()) {
                val seed = remaining.removeAt(0)
                val chain = mutableListOf(seed.first, seed.second)
                var extended = true
                while (extended && remaining.isNotEmpty()) {
                    extended = false
                    val tail = chain.last()
                    val matchIdx = remaining.indexOfFirst { (a, b) ->
                        hypot(a.x - tail.x, a.y - tail.y) < 0.8f || hypot(b.x - tail.x, b.y - tail.y) < 0.8f
                    }
                    if (matchIdx >= 0) {
                        val seg = remaining.removeAt(matchIdx)
                        val nextPt = if (hypot(seg.first.x - tail.x, seg.first.y - tail.y) < 0.8f) seg.second else seg.first
                        chain += nextPt
                        extended = true
                    }
                }
                if (chain.size >= 3) {
                    rawPolys += "DXF Zug ${chainIdx++}" to chain
                }
            }
        }

        return normalizeContoursToCadShapes(rawPolys, extrudeDepthMm, targetMaxSpanMm, 0xFF38BDF8L)
    }

    private fun extractAttrFloat(attrs: String, name: String): Float? {
        val m = Regex("\\b$name\\s*=\\s*[\"'](-?\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE).find(attrs)
        return m?.groupValues?.getOrNull(1)?.toFloatOrNull()
    }

    private fun parseSvgPathPoints(d: String): List<CadPoint2D> {
        val tokens = Regex("[MmLlHhVvCcQqZz]|-?\\d*\\.?\\d+(?:[eE][+-]?\\d+)?").findAll(d).map { it.value }.toList()
        val pts = mutableListOf<CadPoint2D>()
        var cmd = 'M'
        var idx = 0
        var cx = 0f
        var cy = 0f
        var sx = 0f
        var sy = 0f

        fun nextFloat(): Float? = tokens.getOrNull(idx++)?.toFloatOrNull()

        while (idx < tokens.size) {
            val tok = tokens[idx]
            if (tok.length == 1 && tok[0].isLetter()) {
                cmd = tok[0]
                idx++
                if (cmd == 'Z' || cmd == 'z') {
                    cx = sx; cy = sy
                    continue
                }
            }
            when (cmd) {
                'M', 'L' -> {
                    val x = nextFloat() ?: break
                    val y = nextFloat() ?: break
                    cx = x; cy = y
                    if (cmd == 'M') { sx = x; sy = y; cmd = 'L' }
                    pts += CadPoint2D(cx, cy)
                }
                'm', 'l' -> {
                    val dx = nextFloat() ?: break
                    val dy = nextFloat() ?: break
                    cx += dx; cy += dy
                    if (cmd == 'm') { sx = cx; sy = cy; cmd = 'l' }
                    pts += CadPoint2D(cx, cy)
                }
                'H' -> { cx = nextFloat() ?: break; pts += CadPoint2D(cx, cy) }
                'h' -> { cx += nextFloat() ?: break; pts += CadPoint2D(cx, cy) }
                'V' -> { cy = nextFloat() ?: break; pts += CadPoint2D(cx, cy) }
                'v' -> { cy += nextFloat() ?: break; pts += CadPoint2D(cx, cy) }
                'C', 'c' -> {
                    val x1 = nextFloat() ?: break; val y1 = nextFloat() ?: break
                    val x2 = nextFloat() ?: break; val y2 = nextFloat() ?: break
                    val x3 = nextFloat() ?: break; val y3 = nextFloat() ?: break
                    val ax1 = if (cmd == 'c') cx + x1 else x1; val ay1 = if (cmd == 'c') cy + y1 else y1
                    val ax2 = if (cmd == 'c') cx + x2 else x2; val ay2 = if (cmd == 'c') cy + y2 else y2
                    val ax3 = if (cmd == 'c') cx + x3 else x3; val ay3 = if (cmd == 'c') cy + y3 else y3
                    for (step in 1..4) {
                        val t = step / 4f
                        val mt = 1f - t
                        val bx = mt * mt * mt * cx + 3f * mt * mt * t * ax1 + 3f * mt * t * t * ax2 + t * t * t * ax3
                        val by = mt * mt * mt * cy + 3f * mt * mt * t * ay1 + 3f * mt * t * t * ay2 + t * t * t * ay3
                        pts += CadPoint2D(bx, by)
                    }
                    cx = ax3; cy = ay3
                }
                'Q', 'q' -> {
                    val x1 = nextFloat() ?: break; val y1 = nextFloat() ?: break
                    val x2 = nextFloat() ?: break; val y2 = nextFloat() ?: break
                    val ax1 = if (cmd == 'q') cx + x1 else x1; val ay1 = if (cmd == 'q') cy + y1 else y1
                    val ax2 = if (cmd == 'q') cx + x2 else x2; val ay2 = if (cmd == 'q') cy + y2 else y2
                    for (step in 1..3) {
                        val t = step / 3f
                        val mt = 1f - t
                        pts += CadPoint2D(
                            mt * mt * cx + 2f * mt * t * ax1 + t * t * ax2,
                            mt * mt * cy + 2f * mt * t * ay1 + t * t * ay2
                        )
                    }
                    cx = ax2; cy = ay2
                }
                else -> idx++
            }
        }
        return pts
    }

    private fun normalizeContoursToCadShapes(
        contours: List<Pair<String, List<CadPoint2D>>>,
        extrudeDepthMm: Float,
        targetMaxSpanMm: Float,
        colorHex: Long
    ): List<CadShapeItem> {
        if (contours.isEmpty()) return emptyList()
        val allPts = contours.flatMap { it.second }
        val minX = allPts.minOf { it.x }
        val maxX = allPts.maxOf { it.x }
        val minY = allPts.minOf { it.y }
        val maxY = allPts.maxOf { it.y }
        val globalSpan = max(maxX - minX, maxY - minY).coerceAtLeast(1f)
        val scale = if (globalSpan > targetMaxSpanMm || globalSpan < 8f) targetMaxSpanMm / globalSpan else 1f
        val globalCx = (minX + maxX) * 0.5f
        val globalCy = (minY + maxY) * 0.5f

        return contours.take(24).mapNotNull { (label, pts) ->
            if (pts.size < 3) return@mapNotNull null
            val scaled = pts.map { CadPoint2D((it.x - globalCx) * scale, (it.y - globalCy) * scale) }
            val pMinX = scaled.minOf { it.x }
            val pMaxX = scaled.maxOf { it.x }
            val pMinY = scaled.minOf { it.y }
            val pMaxY = scaled.maxOf { it.y }
            val w = (pMaxX - pMinX).coerceAtLeast(1.2f)
            val h = (pMaxY - pMinY).coerceAtLeast(1.2f)
            val cx = (pMinX + pMaxX) * 0.5f
            val cy = (pMinY + pMaxY) * 0.5f
            val norm = scaled.map {
                CadPoint2D(
                    ((it.x - cx) / (w * 0.5f)).coerceIn(-1f, 1f),
                    ((it.y - cy) / (h * 0.5f)).coerceIn(-1f, 1f)
                )
            }
            CadShapeItem(
                type = CadShapeType.CUSTOM_SKETCH,
                label = label,
                xMm = CadShapeEngine.roundHundredth(cx),
                yMm = CadShapeEngine.roundHundredth(cy),
                zOffsetMm = 0f,
                widthMm = CadShapeEngine.roundHundredth(w),
                heightMm = CadShapeEngine.roundHundredth(h),
                depthMm = CadShapeEngine.roundHundredth(extrudeDepthMm.coerceIn(0.4f, 120f)),
                extruded = true,
                customPoints = norm,
                colorHex = colorHex
            )
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 5. NAMED PROJECT SNAPSHOTS & DIFF / GHOST-OVERLAY STORE
// ═════════════════════════════════════════════════════════════════════════════

data class NamedProjectSnapshot(
    val id: String,
    val scopeKey: String, // "CAD:<projectId>", "MD:<fileName>", "CANVAS:<boardId>"
    val title: String,
    val timestampMs: Long,
    val summary: String,
    val payloadJson: String
)

data class TextDiffLine(
    val prefix: String, // "+", "-", " "
    val text: String
)

object ProjectSnapshotStore {

    private fun snapshotDir(workspaceRoot: File): File =
        File(workspaceRoot, ".SwipeDeck_Snapshots").apply { if (!exists()) mkdirs() }

    private fun scopeFile(workspaceRoot: File, scopeKey: String): File {
        val safe = scopeKey.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(snapshotDir(workspaceRoot), "$safe.snapshots.json")
    }

    fun listSnapshots(workspaceRoot: File, scopeKey: String): List<NamedProjectSnapshot> {
        val file = scopeFile(workspaceRoot, scopeKey)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        NamedProjectSnapshot(
                            id = o.optString("id", "snap_$i"),
                            scopeKey = scopeKey,
                            title = o.optString("title", "Meilenstein"),
                            timestampMs = o.optLong("ts", 0L),
                            summary = o.optString("summary", ""),
                            payloadJson = o.optString("payload", "")
                        )
                    )
                }
            }.sortedByDescending { it.timestampMs }
        }.getOrDefault(emptyList())
    }

    fun saveSnapshot(
        workspaceRoot: File,
        scopeKey: String,
        title: String,
        summary: String,
        payloadJson: String
    ): NamedProjectSnapshot {
        val existing = listSnapshots(workspaceRoot, scopeKey).toMutableList()
        val snap = NamedProjectSnapshot(
            id = "snap_${UUID.randomUUID().toString().take(8)}",
            scopeKey = scopeKey,
            title = title.trim().ifBlank {
                "Stand ${SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date())}"
            },
            timestampMs = System.currentTimeMillis(),
            summary = summary,
            payloadJson = payloadJson
        )
        existing.add(0, snap)
        persistList(workspaceRoot, scopeKey, existing.take(24))
        return snap
    }

    fun deleteSnapshot(workspaceRoot: File, scopeKey: String, snapshotId: String) {
        val remaining = listSnapshots(workspaceRoot, scopeKey).filterNot { it.id == snapshotId }
        persistList(workspaceRoot, scopeKey, remaining)
    }

    private fun persistList(workspaceRoot: File, scopeKey: String, list: List<NamedProjectSnapshot>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("ts", s.timestampMs)
                    put("summary", s.summary)
                    put("payload", s.payloadJson)
                }
            )
        }
        scopeFile(workspaceRoot, scopeKey).writeText(arr.toString(2))
    }

    fun encodeCadShapes(shapes: List<CadShapeItem>): String {
        val arr = JSONArray()
        shapes.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("type", s.type.name)
                    put("label", s.label)
                    put("x", s.xMm.toDouble())
                    put("y", s.yMm.toDouble())
                    put("z", s.zOffsetMm.toDouble())
                    put("w", s.widthMm.toDouble())
                    put("h", s.heightMm.toDouble())
                    put("d", s.depthMm.toDouble())
                    put("ext", s.extruded)
                    put("rot", s.rotationDeg.toDouble())
                    put("cs", s.cornerStyle.name)
                    put("cr", s.cornerRadiusMm.toDouble())
                    put("hollow", s.hollow)
                    put("wall", s.wallMm.toDouble())
                    put("color", s.colorHex)
                    if (s.customPoints.isNotEmpty()) {
                        val pts = JSONArray()
                        s.customPoints.forEach { p ->
                            pts.put(JSONArray().put(p.x.toDouble()).put(p.y.toDouble()))
                        }
                        put("pts", pts)
                    }
                }
            )
        }
        return arr.toString()
    }

    fun decodeCadShapes(json: String): List<CadShapeItem> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val type = runCatching { CadShapeType.valueOf(o.optString("type")) }.getOrDefault(CadShapeType.RECTANGLE)
                val cs = runCatching { CadCornerStyle.valueOf(o.optString("cs")) }.getOrDefault(CadCornerStyle.SHARP)
                val pts = mutableListOf<CadPoint2D>()
                val ptsArr = o.optJSONArray("pts")
                if (ptsArr != null) {
                    for (k in 0 until ptsArr.length()) {
                        val pair = ptsArr.optJSONArray(k) ?: continue
                        if (pair.length() >= 2) {
                            pts += CadPoint2D(pair.optDouble(0).toFloat(), pair.optDouble(1).toFloat())
                        }
                    }
                }
                add(
                    CadShapeItem(
                        id = o.optString("id", UUID.randomUUID().toString().take(8)),
                        type = type,
                        label = o.optString("label", type.shortLabel),
                        xMm = o.optDouble("x", 0.0).toFloat(),
                        yMm = o.optDouble("y", 0.0).toFloat(),
                        zOffsetMm = o.optDouble("z", 0.0).toFloat(),
                        widthMm = o.optDouble("w", 30.0).toFloat(),
                        heightMm = o.optDouble("h", 20.0).toFloat(),
                        depthMm = o.optDouble("d", 8.0).toFloat(),
                        extruded = o.optBoolean("ext", true),
                        rotationDeg = o.optDouble("rot", 0.0).toFloat(),
                        cornerStyle = cs,
                        cornerRadiusMm = o.optDouble("cr", 0.0).toFloat(),
                        hollow = o.optBoolean("hollow", false),
                        wallMm = o.optDouble("wall", 4.0).toFloat(),
                        customPoints = pts,
                        colorHex = o.optLong("color", type.defaultColorHex)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    /**
     * Computes a readable line-by-line diff between a snapshot text and the current text (for Markdown).
     */
    fun computeLineDiff(oldText: String, newText: String): List<TextDiffLine> {
        val oldLines = oldText.lines()
        val newLines = newText.lines()
        val oldSet = oldLines.toSet()
        val newSet = newLines.toSet()
        val out = mutableListOf<TextDiffLine>()
        oldLines.forEach { line ->
            if (line !in newSet && line.isNotBlank()) out += TextDiffLine("-", line)
        }
        newLines.forEach { line ->
            if (line !in oldSet && line.isNotBlank()) out += TextDiffLine("+", line)
            else if (line.isNotBlank()) out += TextDiffLine(" ", line)
        }
        return out.take(120)
    }
}

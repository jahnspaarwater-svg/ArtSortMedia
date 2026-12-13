package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class QrMatrix(
    val version: Int,
    val size: Int,
    val modules: Array<BooleanArray>
)

data class QrHistoryEntry(
    val id: String = UUID.randomUUID().toString().take(8),
    val label: String,
    val payload: String,
    val fgArgb: Int,
    val bgArgb: Int,
    val createdAt: Long = System.currentTimeMillis()
)

data class PaletteColorInfo(
    val argb: Int,
    val hex: String,
    val rgbLabel: String,
    val hslLabel: String
)

/**
 * Pure-Kotlin Offline Engine for:
 * 1. Real Scannable ISO/IEC 18004 QR-Code Generation (Byte Mode, Error Correction Level L,
 *    Versions 1–6 up to 134 bytes, GF(256) Reed-Solomon, Finder/Alignment/Timing, 8-Mask Penalty Eval)
 * 2. Gallery Photo Dominant 6-Color Palette Extractor + WCAG 2.1 AA/AAA Contrast Calculator
 */
object QrColorEngine {

    fun qrOutDir(workspaceRoot: File): File =
        File(workspaceRoot, "QR_Studio").apply { if (!exists()) mkdirs() }

    // =========================================================================
    // 1. ISO/IEC 18004 QR-CODE GENERATOR (LEVEL L, VERSIONS 1..6)
    // =========================================================================

    private data class QrVersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val blocks: Int,
        val alignmentCenters: IntArray
    ) {
        val dataCodewords: Int get() = totalCodewords - ecCodewordsPerBlock * blocks
        val size: Int get() = 17 + version * 4
    }

    // Standard ISO/IEC 18004 Level-L specs for Versions 1..6 (up to 134 bytes payload)
    private val VERSION_SPECS = listOf(
        QrVersionSpec(1, 26, 7, 1, intArrayOf()),
        QrVersionSpec(2, 44, 10, 1, intArrayOf(6, 18)),
        QrVersionSpec(3, 70, 15, 1, intArrayOf(6, 22)),
        QrVersionSpec(4, 100, 20, 1, intArrayOf(6, 26)),
        QrVersionSpec(5, 134, 26, 1, intArrayOf(6, 30)),
        QrVersionSpec(6, 172, 18, 2, intArrayOf(6, 34))
    )

    // Precomputed ISO/IEC 18004 Format Info bits for EC Level L (01) and masks 0..7
    // (15-bit BCH(15,5) XOR 0x5412)
    private val FORMAT_INFO_L = intArrayOf(
        0x77C4, 0x72F3, 0x7DAA, 0x789D,
        0x662F, 0x6318, 0x6C41, 0x6976
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: ByteArray, ecCount: Int): ByteArray {
        val gen = rsGeneratorPoly(ecCount)
        val rem = IntArray(ecCount)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            for (j in 0 until ecCount - 1) rem[j] = rem[j + 1]
            rem[ecCount - 1] = 0
            for (j in 0 until ecCount) {
                rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return ByteArray(ecCount) { rem[it].toByte() }
    }

    fun generateQrMatrix(content: String): QrMatrix {
        val rawBytes = content.ifBlank { "SwipeDeck" }.toByteArray(Charsets.UTF_8)
        // Byte mode overhead: 4 bits mode + 8 bits length + 4 bits terminator = 2 bytes
        val cappedBytes = if (rawBytes.size > 134) rawBytes.copyOf(134) else rawBytes
        val spec = VERSION_SPECS.firstOrNull { cappedBytes.size + 2 <= it.dataCodewords }
            ?: VERSION_SPECS.last()

        // 1. Build Bit Buffer (Mode 0100 = Byte Mode)
        val bits = ArrayList<Int>(spec.dataCodewords * 8)
        fun pushBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        pushBits(0b0100, 4)
        pushBits(cappedBytes.size, 8)
        for (b in cappedBytes) pushBits(b.toInt() and 0xFF, 8)

        val maxDataBits = spec.dataCodewords * 8
        val termLen = min(4, maxDataBits - bits.size)
        repeat(termLen) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < maxDataBits) {
            pushBits(padBytes[padIdx % 2], 8)
            padIdx++
        }

        val dataCodewords = ByteArray(spec.dataCodewords) { i ->
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[i * 8 + b]
            v.toByte()
        }

        // 2. Reed-Solomon Error Correction + Block Interleaving
        val blockSize = spec.dataCodewords / spec.blocks
        val dataBlocks = List(spec.blocks) { blk ->
            dataCodewords.copyOfRange(blk * blockSize, (blk + 1) * blockSize)
        }
        val ecBlocks = dataBlocks.map { rsComputeRemainder(it, spec.ecCodewordsPerBlock) }

        val finalStream = ArrayList<Byte>(spec.totalCodewords)
        for (i in 0 until blockSize) {
            for (blk in dataBlocks) finalStream.add(blk[i])
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (ec in ecBlocks) finalStream.add(ec[i])
        }

        // 3. Place Function Patterns
        val size = spec.size
        val baseModules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setFn(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                baseModules[r][c] = dark
                isFunction[r][c] = true
            }
        }

        fun drawFinder(top: Int, left: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = top + dr
                    val c = left + dc
                    if (r !in 0 until size || c !in 0 until size) continue
                    val dark = dr in 0..6 && dc in 0..6 && (
                        dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4)
                    )
                    setFn(r, c, dark)
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Timing patterns
        for (i in 8 until size - 8) {
            setFn(6, i, i % 2 == 0)
            setFn(i, 6, i % 2 == 0)
        }

        // Alignment patterns (Versions 2..6)
        val centers = spec.alignmentCenters
        for (cr in centers) {
            for (cc in centers) {
                val overlapsFinder =
                    (cr <= 8 && cc <= 8) || (cr <= 8 && cc >= size - 9) || (cr >= size - 9 && cc <= 8)
                if (!overlapsFinder) {
                    for (dr in -2..2) {
                        for (dc in -2..2) {
                            val dist = max(abs(dr), abs(dc))
                            setFn(cr + dr, cc + dc, dist != 1)
                        }
                    }
                }
            }
        }

        // Reserve Format Info strips & Dark Module
        for (i in 0..8) {
            if (i != 6) {
                setFn(8, i, false)
                setFn(i, 8, false)
            }
        }
        for (i in 0..7) {
            setFn(8, size - 1 - i, false)
            setFn(size - 1 - i, 8, false)
        }
        setFn(size - 8, 8, true) // Dark module

        // 4. Zig-Zag Data Placement
        var bitIdx = 0
        val totalBits = finalStream.size * 8
        var col = size - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col-- // Skip vertical timing column
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!isFunction[r][c]) {
                        val bit = if (bitIdx < totalBits) {
                            val byteVal = finalStream[bitIdx / 8].toInt() and 0xFF
                            ((byteVal ushr (7 - (bitIdx % 8))) and 1) == 1
                        } else false
                        baseModules[r][c] = bit
                        bitIdx++
                    }
                }
            }
            col -= 2
            upward = !upward
        }

        // 5. Evaluate All 8 Standard Masks & Pick Lowest Penalty
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestModules = baseModules

        for (mask in 0..7) {
            val candidate = Array(size) { r ->
                BooleanArray(size) { c ->
                    val raw = baseModules[r][c]
                    if (isFunction[r][c]) raw else raw xor maskBit(mask, r, c)
                }
            }
            applyFormatBits(candidate, size, FORMAT_INFO_L[mask])
            val p = evaluatePenalty(candidate, size)
            if (p < bestPenalty) {
                bestPenalty = p
                bestMask = mask
                bestModules = candidate
            }
        }

        // Ensure format bits match bestMask
        applyFormatBits(bestModules, size, FORMAT_INFO_L[bestMask])
        return QrMatrix(spec.version, size, bestModules)
    }

    private fun maskBit(mask: Int, r: Int, c: Int): Boolean = when (mask) {
        0 -> (r + c) % 2 == 0
        1 -> r % 2 == 0
        2 -> c % 3 == 0
        3 -> (r + c) % 3 == 0
        4 -> ((r / 2) + (c / 3)) % 2 == 0
        5 -> ((r * c) % 2) + ((r * c) % 3) == 0
        6 -> (((r * c) % 2) + ((r * c) % 3)) % 2 == 0
        else -> (((r + c) % 2) + ((r * c) % 3)) % 2 == 0
    }

    private fun applyFormatBits(modules: Array<BooleanArray>, size: Int, formatBits: Int) {
        fun bit(pos: Int) = ((formatBits ushr pos) and 1) == 1
        // Around top-left finder
        for (i in 0..5) modules[8][i] = bit(14 - i)
        modules[8][7] = bit(8)
        modules[8][8] = bit(7)
        modules[7][8] = bit(6)
        for (i in 0..5) modules[5 - i][8] = bit(5 - i)
        // Top-right & bottom-left copies
        for (i in 0..7) modules[8][size - 1 - i] = bit(i)
        for (i in 0..6) modules[size - 1 - i][8] = bit(14 - i)
        modules[size - 8][8] = true
    }

    private fun evaluatePenalty(m: Array<BooleanArray>, size: Int): Int {
        var score = 0
        // Adjacent modules in row/col
        for (r in 0 until size) {
            var run = 1
            for (c in 1 until size) {
                if (m[r][c] == m[r][c - 1]) {
                    run++
                    if (run == 5) score += 3 else if (run > 5) score += 1
                } else run = 1
            }
        }
        for (c in 0 until size) {
            var run = 1
            for (r in 1 until size) {
                if (m[r][c] == m[r - 1][c]) {
                    run++
                    if (run == 5) score += 3 else if (run > 5) score += 1
                } else run = 1
            }
        }
        // 2x2 blocks
        for (r in 0 until size - 1) {
            for (c in 0 until size - 1) {
                val v = m[r][c]
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) score += 3
            }
        }
        return score
    }

    fun renderQrBitmap(
        matrix: QrMatrix,
        sizePx: Int = 960,
        fgArgb: Int = AndroidColor.BLACK,
        bgArgb: Int = AndroidColor.WHITE
    ): Bitmap {
        val quietZone = 4
        val totalModules = matrix.size + quietZone * 2
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(bgArgb)
        val paint = Paint().apply {
            color = fgArgb
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        val cell = sizePx.toFloat() / totalModules.toFloat()
        for (r in 0 until matrix.size) {
            for (c in 0 until matrix.size) {
                if (matrix.modules[r][c]) {
                    val left = (c + quietZone) * cell
                    val top = (r + quietZone) * cell
                    canvas.drawRect(left, top, left + cell + 0.4f, top + cell + 0.4f, paint)
                }
            }
        }
        return bmp
    }

    fun exportQrPng(
        workspaceRoot: File,
        label: String,
        content: String,
        fgArgb: Int,
        bgArgb: Int
    ): File {
        val matrix = generateQrMatrix(content)
        val bmp = renderQrBitmap(matrix, 960, fgArgb, bgArgb)
        val safe = label.trim().replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]+"), "_").trim('_').ifBlank { "QR_Code" }
        val out = File(qrOutDir(workspaceRoot), "${safe}.png")
        FileOutputStream(out).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
        }
        bmp.recycle()
        return out
    }

    /**
     * Renders a crisp 1080×1340 printable QR Title-Card PNG (ideal for Guest Wi-Fi signs,
     * contact cards, or product labels) with framed QR code, headline, and subtitle.
     */
    fun exportQrCardPng(
        workspaceRoot: File,
        title: String,
        subtitle: String,
        content: String,
        fgArgb: Int,
        bgArgb: Int
    ): File {
        val cardW = 1080
        val cardH = 1340
        val matrix = generateQrMatrix(content)
        val qrBmp = renderQrBitmap(matrix, 860, fgArgb, bgArgb)

        val bmp = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(bgArgb)

        // Outer accent frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgArgb
            style = Paint.Style.STROKE
            strokeWidth = 10f
            alpha = 180
        }
        canvas.drawRoundRect(RectF(42f, 42f, cardW - 42f, cardH - 42f), 44f, 44f, framePaint)

        // Draw QR Bitmap centered at top
        canvas.drawBitmap(qrBmp, (cardW - 860) / 2f, 95f, null)
        qrBmp.recycle()

        // Divider line
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgArgb
            alpha = 55
            strokeWidth = 3f
        }
        canvas.drawLine(140f, 1000f, cardW - 140f, 1000f, divPaint)

        // Headline
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgArgb
            textSize = 58f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val cleanTitle = title.trim().ifBlank { "QR-Karte" }.take(32)
        canvas.drawText(cleanTitle, cardW / 2f, 1105f, titlePaint)

        // Subtitle
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgArgb
            alpha = 190
            textSize = 36f
            textAlign = Paint.Align.CENTER
        }
        val cleanSub = subtitle.trim().ifBlank { content.take(42) }.take(46)
        canvas.drawText(cleanSub, cardW / 2f, 1185f, subPaint)

        val safe = cleanTitle.replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]+"), "_").trim('_').ifBlank { "QR_Karte" }
        val out = File(qrOutDir(workspaceRoot), "${safe}_Karte.png")
        FileOutputStream(out).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
        }
        bmp.recycle()
        return out
    }

    fun loadQrHistory(workspaceRoot: File): List<QrHistoryEntry> {
        val file = File(qrOutDir(workspaceRoot), "history.json")
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val payload = o.optString("payload", "")
                    if (payload.isNotBlank()) {
                        add(
                            QrHistoryEntry(
                                id = o.optString("id", UUID.randomUUID().toString().take(8)),
                                label = o.optString("label", "QR"),
                                payload = payload,
                                fgArgb = o.optInt("fg", AndroidColor.BLACK),
                                bgArgb = o.optInt("bg", AndroidColor.WHITE),
                                createdAt = o.optLong("ts", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }.sortedByDescending { it.createdAt }.take(20)
        }.getOrDefault(emptyList())
    }

    fun saveQrHistoryEntry(workspaceRoot: File, entry: QrHistoryEntry): List<QrHistoryEntry> {
        val current = loadQrHistory(workspaceRoot)
            .filterNot { it.payload == entry.payload && it.label == entry.label }
        val next = (listOf(entry) + current).take(20)
        val arr = JSONArray()
        next.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("label", e.label)
                put("payload", e.payload)
                put("fg", e.fgArgb)
                put("bg", e.bgArgb)
                put("ts", e.createdAt)
            })
        }
        File(qrOutDir(workspaceRoot), "history.json").writeText(arr.toString(), Charsets.UTF_8)
        return next
    }

    /**
     * 1-Tap Offline Workspace ZIP Backup packing CAD, InfinityCanvas, QR_Studio,
     * Recipes, Notes, WebCanvas, and AudioSpatial files into SwipeDeck/Backups/.
     */
    fun exportWorkspaceBackupZip(workspaceRoot: File): Pair<File, Int> {
        val backupDir = File(workspaceRoot, "Backups").apply { if (!exists()) mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val zipFile = File(backupDir, "SwipeDeck_Backup_${stamp}.zip")

        val includeFolders = listOf(
            "CAD", "InfinityCanvas", "QR_Studio", "Recipes", "Notes", "WebCanvas", "AudioSpatial"
        )
        val maxSingleFileBytes = 18L * 1024L * 1024L
        var fileCount = 0
        val buffer = ByteArray(16384)

        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            includeFolders.forEach { folderName ->
                val dir = File(workspaceRoot, folderName)
                if (!dir.exists() || !dir.isDirectory) return@forEach
                dir.walkTopDown()
                    .filter { it.isFile && it.length() in 1L..maxSingleFileBytes }
                    .forEach { file ->
                        val relPath = file.relativeTo(workspaceRoot).path.replace('\\', '/')
                        runCatching {
                            zos.putNextEntry(ZipEntry(relPath))
                            FileInputStream(file).use { fis ->
                                while (true) {
                                    val read = fis.read(buffer)
                                    if (read <= 0) break
                                    zos.write(buffer, 0, read)
                                }
                            }
                            zos.closeEntry()
                            fileCount++
                        }
                    }
            }
            if (fileCount == 0) {
                zos.putNextEntry(ZipEntry("README_SwipeDeck_Backup.txt"))
                zos.write("SwipeDeck Workspace Backup ($stamp)\nNoch keine Projektdateien vorhanden.\n".toByteArray())
                zos.closeEntry()
            }
        }
        return zipFile to fileCount
    }

    /**
     * Restores a SwipeDeck Workspace ZIP Backup safely with strict Zip-Slip canonical path
     * validation and size/entry limits. Returns the count of restored files.
     */
    fun restoreWorkspaceBackupZip(context: Context, uri: Uri, workspaceRoot: File): Int {
        if (!workspaceRoot.exists()) workspaceRoot.mkdirs()
        val rootCanonical = workspaceRoot.canonicalPath
        val allowedRoots = setOf(
            "CAD", "InfinityCanvas", "QR_Studio", "Recipes", "Notes", "WebCanvas", "AudioSpatial"
        )
        var restoredCount = 0
        var totalBytes = 0L
        val maxTotalBytes = 120L * 1024L * 1024L
        val buffer = ByteArray(16384)

        context.contentResolver.openInputStream(uri)?.use { rawIn ->
            ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && restoredCount < 1000 && totalBytes < maxTotalBytes) {
                    val entryName = entry.name.replace('\\', '/').trimStart('/')
                    val topFolder = entryName.substringBefore('/')
                    if (!entry.isDirectory && entryName.isNotBlank() && !entryName.contains("..") && topFolder in allowedRoots) {
                        val destFile = File(workspaceRoot, entryName)
                        val destCanonical = destFile.canonicalPath
                        if (destCanonical.startsWith(rootCanonical + File.separator)) {
                            destFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
                            FileOutputStream(destFile).use { fos ->
                                while (true) {
                                    val read = zis.read(buffer)
                                    if (read <= 0) break
                                    totalBytes += read
                                    if (totalBytes > maxTotalBytes) break
                                    fos.write(buffer, 0, read)
                                }
                            }
                            restoredCount++
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        return restoredCount
    }

    // =========================================================================
    // OFFLINE ZXING QR & BARCODE DECODER (CAMERAX YUV + GALLERY BITMAP)
    // =========================================================================

    private fun buildQrReader(): MultiFormatReader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.QR_CODE,
                    BarcodeFormat.EAN_13,
                    BarcodeFormat.EAN_8,
                    BarcodeFormat.CODE_128,
                    BarcodeFormat.DATA_MATRIX
                ),
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    fun decodeQrFromLuminance(yBytes: ByteArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || yBytes.size < width * height) return null
        return runCatching {
            val source = PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            buildQrReader().decodeWithState(bitmap)?.text?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val binBmp = BinaryBitmap(HybridBinarizer(source))
            buildQrReader().decodeWithState(binBmp)?.text?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    // =========================================================================
    // 2. COLOR PALETTE EXTRACTOR + WCAG 2.1 CONTRAST CHECKER
    // =========================================================================

    fun extractPaletteFromBitmap(bitmap: Bitmap, count: Int = 6): List<PaletteColorInfo> {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return emptyList()

        // 4-bit quantized 3D RGB color histogram (16x16x16 = 4096 buckets)
        val bucketCounts = IntArray(4096)
        val bucketR = LongArray(4096)
        val bucketG = LongArray(4096)
        val bucketB = LongArray(4096)

        val stepX = max(1, w / 64)
        val stepY = max(1, h / 64)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                val a = AndroidColor.alpha(px)
                if (a >= 128) {
                    val r = AndroidColor.red(px)
                    val g = AndroidColor.green(px)
                    val b = AndroidColor.blue(px)
                    val idx = ((r ushr 4) shl 8) or ((g ushr 4) shl 4) or (b ushr 4)
                    bucketCounts[idx]++
                    bucketR[idx] += r
                    bucketG[idx] += g
                    bucketB[idx] += b
                }
                x += stepX
            }
            y += stepY
        }

        val ranked = (0 until 4096)
            .filter { bucketCounts[it] > 0 }
            .sortedByDescending { idx ->
                val c = bucketCounts[idx]
                val r = (bucketR[idx] / c).toInt()
                val g = (bucketG[idx] / c).toInt()
                val b = (bucketB[idx] / c).toInt()
                val sat = max(r, max(g, b)) - min(r, min(g, b))
                // Slightly boost vibrant colors so extracted palettes look rich and useful
                c * (1.0 + sat / 180.0)
            }

        val chosen = mutableListOf<Int>()
        for (idx in ranked) {
            if (chosen.size >= count) break
            val c = bucketCounts[idx]
            val argb = AndroidColor.rgb(
                (bucketR[idx] / c).toInt(),
                (bucketG[idx] / c).toInt(),
                (bucketB[idx] / c).toInt()
            )
            val distinct = chosen.all { prev -> colorDistance(prev, argb) > 46 }
            if (distinct) chosen.add(argb)
        }
        return chosen.map { toColorInfo(it) }
    }

    private fun colorDistance(c1: Int, c2: Int): Int {
        val dr = AndroidColor.red(c1) - AndroidColor.red(c2)
        val dg = AndroidColor.green(c1) - AndroidColor.green(c2)
        val db = AndroidColor.blue(c1) - AndroidColor.blue(c2)
        return kotlin.math.sqrt((dr * dr + dg * dg + db * db).toDouble()).roundToInt()
    }

    fun toColorInfo(argb: Int): PaletteColorInfo {
        val r = AndroidColor.red(argb)
        val g = AndroidColor.green(argb)
        val b = AndroidColor.blue(argb)
        val hex = String.format("#%02X%02X%02X", r, g, b)
        val hsl = rgbToHsl(r, g, b)
        return PaletteColorInfo(
            argb = argb,
            hex = hex,
            rgbLabel = "RGB($r, $g, $b)",
            hslLabel = "HSL(${hsl[0].roundToInt()}°, ${(hsl[1] * 100).roundToInt()}%, ${(hsl[2] * 100).roundToInt()}%)"
        )
    }

    fun rgbToHsl(r: Int, g: Int, b: Int): FloatArray {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxV = max(rf, max(gf, bf))
        val minV = min(rf, min(gf, bf))
        val d = maxV - minV
        val l = (maxV + minV) / 2f
        val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
        val h = when {
            d == 0f -> 0f
            maxV == rf -> 60f * (((gf - bf) / d) % 6f)
            maxV == gf -> 60f * (((bf - rf) / d) + 2f)
            else -> 60f * (((rf - gf) / d) + 4f)
        }
        return floatArrayOf((h + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun hslToArgb(hDeg: Float, s: Float, l: Float): Int {
        val h = ((hDeg % 360f) + 360f) % 360f
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return AndroidColor.rgb(
            ((r1 + m) * 255f).roundToInt().coerceIn(0, 255),
            ((g1 + m) * 255f).roundToInt().coerceIn(0, 255),
            ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        )
    }

    fun relativeLuminance(argb: Int): Double {
        fun lin(ch: Int): Double {
            val s = ch / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(AndroidColor.red(argb)) +
            0.7152 * lin(AndroidColor.green(argb)) +
            0.0722 * lin(AndroidColor.blue(argb))
    }

    fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }
}

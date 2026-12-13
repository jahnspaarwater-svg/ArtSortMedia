package com.example.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class EverydayHubTab(val label: String) {
    SHOPPING_TODO("Einkauf & To-Do"),
    BUDGET("Budget"),
    CALCULATOR("Rechner"),
    READER("Reader"),
    SENSORS("Sensoren")
}

enum class ShoppingCategory(val label: String, val colorHex: Long) {
    PRODUCE("Obst & Gemüse", 0xFF34D399L),
    DAIRY("Kühlregal", 0xFF38BDF8L),
    PANTRY("Vorrat", 0xFFFBBF24L),
    HOUSEHOLD("Haushalt", 0xFFA78BFAL),
    OTHER("Sonstiges", 0xFF94A3B8L)
}

data class ShoppingItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val quantity: String = "1",
    val category: ShoppingCategory = ShoppingCategory.OTHER,
    val estimatedEuro: Double = 0.0,
    val checked: Boolean = false
)

enum class TodoPriority(val label: String, val colorHex: Long) {
    HIGH("Hoch", 0xFFEF4444L),
    NORMAL("Normal", 0xFF38BDF8L),
    LOW("Niedrig", 0xFF94A3B8L)
}

data class TodoTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val dueLabel: String = "Heute",
    val priority: TodoPriority = TodoPriority.NORMAL,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

enum class BudgetCategory(val label: String, val colorHex: Long) {
    GROCERIES("Lebensmittel", 0xFF34D399L),
    HOUSING("Wohnen", 0xFF60A5FAL),
    MOBILITY("Mobilität", 0xFFFBBF24L),
    LEISURE("Freizeit", 0xFFA78BFAL),
    TECH("Technik", 0xFF38BDF8L),
    INCOME("Einnahme", 0xFF10B981L),
    OTHER("Sonstiges", 0xFF94A3B8L)
}

data class BudgetEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val amountEuro: Double,
    val isIncome: Boolean = false,
    val category: BudgetCategory = BudgetCategory.GROCERIES,
    val dateLabel: String = SimpleDateFormat("dd.MM.", Locale.GERMANY).format(Date()),
    val timestamp: Long = System.currentTimeMillis()
)

data class EverydayToolsState(
    val shoppingItems: List<ShoppingItem> = emptyList(),
    val tasks: List<TodoTask> = emptyList(),
    val monthlyBudgetLimitEuro: Double = 600.0,
    val budgetEntries: List<BudgetEntry> = emptyList()
)

data class ParsedEpubBook(
    val title: String,
    val chapters: List<Pair<String, String>>
)

object EverydayToolsEngine {

    fun alltagDir(workspaceRoot: File): File =
        File(workspaceRoot, "Alltag").apply { if (!exists()) mkdirs() }

    private fun stateFile(workspaceRoot: File): File =
        File(alltagDir(workspaceRoot), "alltag_state.json")

    fun loadState(workspaceRoot: File): EverydayToolsState {
        val file = stateFile(workspaceRoot)
        if (!file.exists()) return EverydayToolsState()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val shopArr = root.optJSONArray("shopping") ?: JSONArray()
            val shopping = buildList {
                for (i in 0 until shopArr.length()) {
                    val o = shopArr.optJSONObject(i) ?: continue
                    add(
                        ShoppingItem(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            name = o.optString("name", ""),
                            quantity = o.optString("quantity", "1"),
                            category = ShoppingCategory.entries.firstOrNull { it.name == o.optString("category") }
                                ?: ShoppingCategory.OTHER,
                            estimatedEuro = o.optDouble("estimatedEuro", 0.0),
                            checked = o.optBoolean("checked", false)
                        )
                    )
                }
            }.filter { it.name.isNotBlank() }

            val taskArr = root.optJSONArray("tasks") ?: JSONArray()
            val tasks = buildList {
                for (i in 0 until taskArr.length()) {
                    val o = taskArr.optJSONObject(i) ?: continue
                    add(
                        TodoTask(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            title = o.optString("title", ""),
                            dueLabel = o.optString("dueLabel", "Heute"),
                            priority = TodoPriority.entries.firstOrNull { it.name == o.optString("priority") }
                                ?: TodoPriority.NORMAL,
                            done = o.optBoolean("done", false),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }.filter { it.title.isNotBlank() }

            val budgetArr = root.optJSONArray("budget") ?: JSONArray()
            val budget = buildList {
                for (i in 0 until budgetArr.length()) {
                    val o = budgetArr.optJSONObject(i) ?: continue
                    add(
                        BudgetEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            title = o.optString("title", ""),
                            amountEuro = o.optDouble("amountEuro", 0.0),
                            isIncome = o.optBoolean("isIncome", false),
                            category = BudgetCategory.entries.firstOrNull { it.name == o.optString("category") }
                                ?: BudgetCategory.OTHER,
                            dateLabel = o.optString("dateLabel", ""),
                            timestamp = o.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }.filter { it.title.isNotBlank() && it.amountEuro > 0.0 }

            EverydayToolsState(
                shoppingItems = shopping,
                tasks = tasks,
                monthlyBudgetLimitEuro = root.optDouble("monthlyBudgetLimitEuro", 600.0).coerceAtLeast(50.0),
                budgetEntries = budget
            )
        }.getOrDefault(EverydayToolsState())
    }

    fun saveState(workspaceRoot: File, state: EverydayToolsState) {
        runCatching {
            val root = JSONObject().apply {
                put("monthlyBudgetLimitEuro", state.monthlyBudgetLimitEuro)
                put("shopping", JSONArray().apply {
                    state.shoppingItems.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("name", s.name)
                            put("quantity", s.quantity)
                            put("category", s.category.name)
                            put("estimatedEuro", s.estimatedEuro)
                            put("checked", s.checked)
                        })
                    }
                })
                put("tasks", JSONArray().apply {
                    state.tasks.forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            put("title", t.title)
                            put("dueLabel", t.dueLabel)
                            put("priority", t.priority.name)
                            put("done", t.done)
                            put("createdAt", t.createdAt)
                        })
                    }
                })
                put("budget", JSONArray().apply {
                    state.budgetEntries.forEach { b ->
                        put(JSONObject().apply {
                            put("id", b.id)
                            put("title", b.title)
                            put("amountEuro", b.amountEuro)
                            put("isIncome", b.isIncome)
                            put("category", b.category.name)
                            put("dateLabel", b.dateLabel)
                            put("timestamp", b.timestamp)
                        })
                    }
                })
            }
            stateFile(workspaceRoot).writeText(root.toString(2), Charsets.UTF_8)
        }
    }

    fun guessShoppingCategory(name: String): ShoppingCategory {
        val n = name.lowercase(Locale.GERMANY)
        return when {
            listOf("apfel", "banan", "tomat", "gurk", "salat", "brokkoli", "zwiebel", "knoblauch", "karott", "paprika", "kartoffel", "spinat", "beere", "avocado", "zitron", "obst", "gemüse")
                .any { it in n } -> ShoppingCategory.PRODUCE
            listOf("milch", "käse", "quark", "joghurt", "butter", "sahne", "eier", "ei ", "hähnchen", "lachs", "fisch", "fleisch", "tofu", "skyr", "mozzarella", "schinken")
                .any { it in n } -> ShoppingCategory.DAIRY
            listOf("reis", "nudel", "pasta", "mehl", "hafer", "brot", "öl", "olivenöl", "salz", "pfeffer", "linsen", "bohnen", "kicher", "zucker", "honig", "nuss", "mandel", "soße", "dose")
                .any { it in n } -> ShoppingCategory.PANTRY
            listOf("spülmittel", "seife", "papier", "wasch", "beutel", "folie", "reiniger", "schwamm", "shampoo", "zahnpasta")
                .any { it in n } -> ShoppingCategory.HOUSEHOLD
            else -> ShoppingCategory.OTHER
        }
    }

    fun exportBudgetMarkdown(workspaceRoot: File, state: EverydayToolsState): File {
        val monthLabel = SimpleDateFormat("yyyy-MM", Locale.GERMANY).format(Date())
        val totalIncome = state.budgetEntries.filter { it.isIncome }.sumOf { it.amountEuro }
        val totalExpenses = state.budgetEntries.filter { !it.isIncome }.sumOf { it.amountEuro }
        val balance = totalIncome - totalExpenses
        val remainingLimit = state.monthlyBudgetLimitEuro - totalExpenses

        val sb = StringBuilder()
        sb.appendLine("# Haushaltsbuch $monthLabel")
        sb.appendLine()
        sb.appendLine("- **Monatsbudget:** ${formatEuro(state.monthlyBudgetLimitEuro)}")
        sb.appendLine("- **Ausgaben gesamt:** ${formatEuro(totalExpenses)}")
        sb.appendLine("- **Einnahmen gesamt:** ${formatEuro(totalIncome)}")
        sb.appendLine("- **Verbleibendes Budget:** ${formatEuro(remainingLimit)}")
        sb.appendLine("- **Netto-Saldo:** ${formatEuro(balance)}")
        sb.appendLine()
        sb.appendLine("## Buchungen")
        state.budgetEntries.forEach { e ->
            val sign = if (e.isIncome) "+" else "-"
            sb.appendLine("- [${e.dateLabel}] **${e.title}** (${e.category.label}): ${sign}${formatEuro(e.amountEuro)}")
        }
        val out = File(alltagDir(workspaceRoot), "Haushaltsbuch_$monthLabel.md")
        out.writeText(sb.toString(), Charsets.UTF_8)
        return out
    }

    fun formatEuro(value: Double): String =
        String.format(Locale.GERMANY, "%.2f €", value)

    // =========================================================================
    // SCIENTIFIC EXPRESSION EVALUATOR (Recursive Descent — Zero External Libs)
    // =========================================================================

    fun evaluateMathExpression(raw: String): Result<Double> = runCatching {
        val expr = raw
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace(",", ".")
            .replace("π", PI.toString())
            .replace(" ", "")
        require(expr.isNotEmpty()) { "Leer" }

        var pos = 0

        fun peek(): Char? = if (pos < expr.length) expr[pos] else null

        lateinit var parseExpr: () -> Double
        lateinit var parseTerm: () -> Double
        lateinit var parsePower: () -> Double
        lateinit var parseUnary: () -> Double
        lateinit var parsePrimary: () -> Double

        parseExpr = {
            var v = parseTerm()
            while (peek() == '+' || peek() == '-') {
                val op = expr[pos++]
                val rhs = parseTerm()
                v = if (op == '+') v + rhs else v - rhs
            }
            v
        }

        parseTerm = {
            var v = parsePower()
            while (peek() == '*' || peek() == '/') {
                val op = expr[pos++]
                val rhs = parsePower()
                v = if (op == '*') v * rhs else {
                    require(abs(rhs) > 1e-12) { "Division durch 0" }
                    v / rhs
                }
            }
            v
        }

        parsePower = {
            var base = parseUnary()
            if (peek() == '^') {
                pos++
                val exp = parsePower()
                base = base.pow(exp)
            }
            base
        }

        parseUnary = {
            when (peek()) {
                '+' -> { pos++; parseUnary() }
                '-' -> { pos++; -parseUnary() }
                '√' -> {
                    pos++
                    val arg = parseUnary()
                    require(arg >= 0.0) { "Wurzel negativ" }
                    sqrt(arg)
                }
                else -> {
                    var v = parsePrimary()
                    if (peek() == '%') {
                        pos++
                        v /= 100.0
                    }
                    v
                }
            }
        }

        parsePrimary = {
            val ch = peek() ?: error("Unerwartetes Ende")
            when {
                ch == '(' -> {
                    pos++
                    val v = parseExpr()
                    if (peek() == ')') pos++
                    v
                }
                ch.isDigit() || ch == '.' -> {
                    val start = pos
                    while (peek()?.let { it.isDigit() || it == '.' } == true) pos++
                    expr.substring(start, pos).toDouble()
                }
                ch.isLetter() -> {
                    val start = pos
                    while (peek()?.isLetter() == true) pos++
                    val fn = expr.substring(start, pos).lowercase(Locale.ROOT)
                    val arg = parseUnary()
                    when (fn) {
                        "sin" -> sin(Math.toRadians(arg))
                        "cos" -> cos(Math.toRadians(arg))
                        "tan" -> tan(Math.toRadians(arg))
                        "sqrt" -> {
                            require(arg >= 0.0) { "Wurzel negativ" }
                            sqrt(arg)
                        }
                        "ln" -> {
                            require(arg > 0.0) { "ln <= 0" }
                            ln(arg)
                        }
                        "log" -> {
                            require(arg > 0.0) { "log <= 0" }
                            log10(arg)
                        }
                        else -> error("Unbekannte Funktion: $fn")
                    }
                }
                else -> error("Ungültiges Zeichen: $ch")
            }
        }

        val result = parseExpr()
        require(!result.isNaN() && !result.isInfinite()) { "Ungültiges Ergebnis" }
        result
    }

    fun formatCalcNumber(value: Double): String {
        if (abs(value - value.roundToInt()) < 1e-9 && abs(value) < 1e12) {
            return value.roundToInt().toString()
        }
        return String.format(Locale.GERMANY, "%.6f", value)
            .trimEnd('0')
            .trimEnd(',')
    }

    // =========================================================================
    // UNIT & KITCHEN CONVERTER
    // =========================================================================

    enum class UnitCategory(val label: String) {
        KITCHEN("Küche & Gewicht"),
        LENGTH("Länge"),
        TEMPERATURE("Temperatur"),
        DATA("Daten")
    }

    data class UnitDef(val id: String, val label: String, val toBase: Double)

    fun unitsFor(cat: UnitCategory): List<UnitDef> = when (cat) {
        UnitCategory.KITCHEN -> listOf(
            UnitDef("g", "Gramm (g)", 1.0),
            UnitDef("kg", "Kilogramm (kg)", 1000.0),
            UnitDef("ml", "Milliliter (ml ≈ g)", 1.0),
            UnitDef("l", "Liter (L)", 1000.0),
            UnitDef("el", "Esslöffel (EL ≈ 15 ml)", 15.0),
            UnitDef("tl", "Teelöffel (TL ≈ 5 ml)", 5.0),
            UnitDef("cup", "Tasse / Cup (240 ml)", 240.0),
            UnitDef("oz", "Unze (oz)", 28.3495),
            UnitDef("lb", "Pfund (lb)", 453.592)
        )
        UnitCategory.LENGTH -> listOf(
            UnitDef("mm", "Millimeter (mm)", 0.001),
            UnitDef("cm", "Zentimeter (cm)", 0.01),
            UnitDef("m", "Meter (m)", 1.0),
            UnitDef("km", "Kilometer (km)", 1000.0),
            UnitDef("in", "Zoll (in)", 0.0254),
            UnitDef("ft", "Fuß (ft)", 0.3048),
            UnitDef("mi", "Meile (mi)", 1609.344)
        )
        UnitCategory.TEMPERATURE -> listOf(
            UnitDef("c", "Celsius (°C)", 1.0),
            UnitDef("f", "Fahrenheit (°F)", 1.0),
            UnitDef("k", "Kelvin (K)", 1.0)
        )
        UnitCategory.DATA -> listOf(
            UnitDef("kb", "Kilobyte (KB)", 1.0),
            UnitDef("mb", "Megabyte (MB)", 1024.0),
            UnitDef("gb", "Gigabyte (GB)", 1024.0 * 1024.0),
            UnitDef("tb", "Terabyte (TB)", 1024.0 * 1024.0 * 1024.0)
        )
    }

    fun convertUnit(cat: UnitCategory, value: Double, from: UnitDef, to: UnitDef): Double {
        if (cat == UnitCategory.TEMPERATURE) {
            val celsius = when (from.id) {
                "f" -> (value - 32.0) * 5.0 / 9.0
                "k" -> value - 273.15
                else -> value
            }
            return when (to.id) {
                "f" -> celsius * 9.0 / 5.0 + 32.0
                "k" -> celsius + 273.15
                else -> celsius
            }
        }
        val base = value * from.toBase
        return base / to.toBase
    }

    // =========================================================================
    // LIGHTWEIGHT OFFLINE EPUB & DOCUMENT READER
    // =========================================================================

    fun listReadableWorkspaceDocs(workspaceRoot: File): List<File> {
        val allowed = setOf("pdf", "epub", "md", "txt", "html", "htm")
        return workspaceRoot.walkTopDown()
            .maxDepth(4)
            .filter { f ->
                f.isFile &&
                    !f.name.startsWith(".") &&
                    !f.absolutePath.contains("/.Trash/") &&
                    f.extension.lowercase(Locale.ROOT) in allowed
            }
            .sortedByDescending { it.lastModified() }
            .take(80)
            .toList()
    }

    fun parseEpubFile(file: File): ParsedEpubBook {
        val entries = linkedMapOf<String, String>()
        ZipFile(file).use { zip ->
            val en = zip.entries()
            while (en.hasMoreElements()) {
                val entry = en.nextElement()
                val lower = entry.name.lowercase(Locale.ROOT)
                if (!entry.isDirectory && (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))) {
                    val raw = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val clean = stripHtmlToReadableText(raw)
                    if (clean.length > 20) {
                        val title = extractHtmlTitle(raw) ?: entry.name.substringAfterLast('/').substringBeforeLast('.')
                        entries[title] = clean
                    }
                }
            }
        }
        val chapters = entries.entries.map { it.key to it.value }
            .ifEmpty { listOf("Inhalt" to "Keine lesbaren Textkapitel in dieser EPUB-Datei gefunden.") }
        return ParsedEpubBook(title = file.nameWithoutExtension, chapters = chapters)
    }

    fun parseEpubUri(context: Context, uri: Uri, fallbackTitle: String): ParsedEpubBook {
        val entries = linkedMapOf<String, String>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val lower = entry.name.lowercase(Locale.ROOT)
                    if (!entry.isDirectory && (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))) {
                        val raw = zis.readBytes().toString(Charsets.UTF_8)
                        val clean = stripHtmlToReadableText(raw)
                        if (clean.length > 20) {
                            val title = extractHtmlTitle(raw) ?: entry.name.substringAfterLast('/').substringBeforeLast('.')
                            entries[title] = clean
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        val chapters = entries.entries.map { it.key to it.value }
            .ifEmpty { listOf("Inhalt" to "Keine lesbaren Textkapitel in dieser EPUB-Datei gefunden.") }
        return ParsedEpubBook(title = fallbackTitle, chapters = chapters)
    }

    private fun extractHtmlTitle(html: String): String? {
        val m = Regex("<(?:h1|h2|title)[^>]*>(.*?)</(?:h1|h2|title)>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        return m?.groupValues?.getOrNull(1)?.replace(Regex("<[^>]+>"), "")?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun stripHtmlToReadableText(html: String): String {
        return html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("</?(p|div|br|h1|h2|h3|h4|li|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.EverydayToolsEngine
import com.example.data.ParsedEpubBook
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// =============================================================================
// TAB 3: SCIENTIFIC CALCULATOR & KITCHEN / UNIT CONVERTER
// =============================================================================

@Composable
fun EverydayCalculatorAndConverterTab(modifier: Modifier = Modifier) {
    var showConverter by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showConverter,
                onClick = { showConverter = false },
                label = { Text("Taschenrechner") },
                leadingIcon = { Icon(Icons.Filled.Calculate, null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f).testTag("tools_calc_mode_btn")
            )
            FilterChip(
                selected = showConverter,
                onClick = { showConverter = true },
                label = { Text("Einheiten & Küche") },
                leadingIcon = { Icon(Icons.Filled.SwapHoriz, null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f).testTag("tools_converter_mode_btn")
            )
        }

        if (!showConverter) {
            ScientificCalculatorCard()
        } else {
            UnitAndKitchenConverterCard()
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ScientificCalculatorCard() {
    var expression by remember { mutableStateOf("") }
    var history by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val liveResult = remember(expression) {
        if (expression.isBlank()) null
        else EverydayToolsEngine.evaluateMathExpression(expression)
            .getOrNull()
            ?.let { EverydayToolsEngine.formatCalcNumber(it) }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF101726),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = expression.ifBlank { "0" },
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_expression_display")
            )
            Text(
                text = errorMsg ?: (liveResult?.let { "= $it" } ?: ""),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFamily,
                color = if (errorMsg != null) Color(0xFFF87171) else Color(0xFF38BDF8),
                textAlign = TextAlign.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_result_display")
            )
        }
    }

    val sciRow = listOf("sin(", "cos(", "tan(", "√(", "ln(", "π", "^")
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        sciRow.forEach { token ->
            Surface(
                onClick = {
                    errorMsg = null
                    expression += token
                },
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF182236),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.25f))
            ) {
                Text(
                    text = token.removeSuffix("("),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = JetBrainsMonoFamily,
                    color = Color(0xFF38BDF8),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }

    val rows = listOf(
        listOf("C", "(", ")", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"),
        listOf("%", "0", ",", "=")
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    val isOp = key in listOf("÷", "×", "−", "+", "=")
                    val isClear = key == "C"
                    val bg = when {
                        key == "=" -> Color(0xFF38BDF8)
                        isClear -> Color(0xFF3F1D2B)
                        isOp -> Color(0xFF1B2740)
                        else -> Color(0xFF121A2A)
                    }
                    val fg = when {
                        key == "=" -> Color(0xFF06101B)
                        isClear -> Color(0xFFFCA5A5)
                        isOp -> Color(0xFF38BDF8)
                        else -> Color.White
                    }
                    Surface(
                        onClick = {
                            errorMsg = null
                            when (key) {
                                "C" -> expression = ""
                                "=" -> {
                                    val res = EverydayToolsEngine.evaluateMathExpression(expression)
                                    res.onSuccess { v ->
                                        val formatted = EverydayToolsEngine.formatCalcNumber(v)
                                        history = (listOf(expression to formatted) + history).take(8)
                                        expression = formatted
                                    }.onFailure { err ->
                                        errorMsg = err.message ?: "Fehler"
                                    }
                                }
                                else -> expression += key
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = bg,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("calc_key_$key")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = key,
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = fg
                            )
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                errorMsg = null
                if (expression.isNotEmpty()) expression = expression.dropLast(1)
            },
            modifier = Modifier.fillMaxWidth().testTag("calc_backspace_btn")
        ) {
            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Löschen", modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Letztes Zeichen löschen")
        }
    }

    if (history.isNotEmpty()) {
        Text(
            text = "Verlauf (Tippen zum Übernehmen)",
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFF94A3B8)
        )
        history.forEach { (expr, res) ->
            Surface(
                onClick = { expression = res },
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF101726),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(expr, color = Color(0xFF94A3B8), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("= $res", color = Color(0xFF34D399), fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun UnitAndKitchenConverterCard() {
    var category by remember { mutableStateOf(EverydayToolsEngine.UnitCategory.KITCHEN) }
    val units = remember(category) { EverydayToolsEngine.unitsFor(category) }
    var fromIdx by remember(category) { mutableIntStateOf(0) }
    var toIdx by remember(category) { mutableIntStateOf(1.coerceAtMost(units.lastIndex)) }
    var inputText by remember { mutableStateOf("100") }

    val parsedInput = inputText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val converted = remember(category, fromIdx, toIdx, parsedInput) {
        EverydayToolsEngine.convertUnit(
            cat = category,
            value = parsedInput,
            from = units[fromIdx.coerceIn(0, units.lastIndex)],
            to = units[toIdx.coerceIn(0, units.lastIndex)]
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        EverydayToolsEngine.UnitCategory.entries.forEach { cat ->
            FilterChip(
                selected = category == cat,
                onClick = { category = cat },
                label = { Text(cat.label) }
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF101726),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("Eingabewert") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("converter_input")
            )

            Text("Von:", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                units.forEachIndexed { idx, u ->
                    FilterChip(
                        selected = fromIdx == idx,
                        onClick = { fromIdx = idx },
                        label = { Text(u.label) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nach:", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8), modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = {
                        val tmp = fromIdx
                        fromIdx = toIdx
                        toIdx = tmp
                    }
                ) {
                    Icon(Icons.Filled.SwapHoriz, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tauschen")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                units.forEachIndexed { idx, u ->
                    FilterChip(
                        selected = toIdx == idx,
                        onClick = { toIdx = idx },
                        label = { Text(u.label) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0E2233),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${EverydayToolsEngine.formatCalcNumber(converted)} ${units[toIdx.coerceIn(0, units.lastIndex)].label}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("converter_result")
                    )
                }
            }
        }
    }
}

// =============================================================================
// TAB 4: OFFLINE PDF & E-BOOK (EPUB / MD / TXT) READER
// =============================================================================

@Composable
fun EverydayDocumentReaderTab(
    workspaceRoot: File,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var docs by remember { mutableStateOf<List<File>>(emptyList()) }
    var activeLocalFile by remember { mutableStateOf<File?>(null) }
    var activeExternalUri by remember { mutableStateOf<Pair<Uri, String>?>(null) }

    LaunchedEffect(workspaceRoot) {
        docs = withContext(Dispatchers.IO) {
            EverydayToolsEngine.listReadableWorkspaceDocs(workspaceRoot)
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val label = uri.lastPathSegment?.substringAfterLast('/') ?: "Dokument"
            activeLocalFile = null
            activeExternalUri = uri to label
        }
    }

    val currentExt = remember(activeLocalFile, activeExternalUri) {
        val name = activeLocalFile?.name ?: activeExternalUri?.second.orEmpty()
        name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    if (activeLocalFile != null || activeExternalUri != null) {
        val title = activeLocalFile?.name ?: activeExternalUri?.second ?: "Dokument"
        Column(modifier = modifier.fillMaxSize()) {
            Surface(color = Color(0xFF101726), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            activeLocalFile = null
                            activeExternalUri = null
                        },
                        modifier = Modifier.testTag("reader_close_doc_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Dokument schließen", tint = Color.White)
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when {
                currentExt == "pdf" -> {
                    NativePdfReaderPane(
                        file = activeLocalFile,
                        uri = activeExternalUri?.first,
                        modifier = Modifier.weight(1f)
                    )
                }
                currentExt == "epub" -> {
                    EpubReaderPane(
                        file = activeLocalFile,
                        uri = activeExternalUri?.first,
                        title = title,
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    PlainTextReaderPane(
                        file = activeLocalFile,
                        uri = activeExternalUri?.first,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = {
                openDocLauncher.launch(
                    arrayOf("application/pdf", "application/epub+zip", "text/plain", "text/markdown", "*/*")
                )
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("reader_open_device_doc_btn")
        ) {
            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("PDF, EPUB oder Text vom Gerät öffnen")
        }

        Text(
            text = "Dokumente im Workspace (${docs.size})",
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFFCBD5E1)
        )

        if (docs.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF101726),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.MenuBook, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(40.dp))
                    Text("Noch keine PDF-, EPUB- oder Textdateien im Workspace", color = Color.White, textAlign = TextAlign.Center)
                    Text("Tippe oben auf „Vom Gerät öffnen“ oder lege Dokumente im Dateiexplorer ab.", color = Color(0xFF94A3B8), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(docs, key = { it.absolutePath }) { f ->
                    val ext = f.extension.lowercase(Locale.ROOT)
                    val icon = when (ext) {
                        "pdf" -> Icons.Filled.PictureAsPdf
                        "epub" -> Icons.Filled.MenuBook
                        else -> Icons.Filled.Description
                    }
                    val tint = when (ext) {
                        "pdf" -> Color(0xFFF87171)
                        "epub" -> Color(0xFF34D399)
                        else -> Color(0xFF38BDF8)
                    }
                    Surface(
                        onClick = {
                            activeExternalUri = null
                            activeLocalFile = f
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF101726),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(f.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${ext.uppercase()} · ${(f.length() / 1024).coerceAtLeast(1)} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NativePdfReaderPane(
    file: File?,
    uri: Uri?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pageIndex by remember(file, uri) { mutableIntStateOf(0) }
    var pageCount by remember(file, uri) { mutableIntStateOf(0) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(file, uri, pageIndex) {
        errorText = null
        val prev = renderedBitmap
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val pfd: ParcelFileDescriptor? = when {
                    file != null -> ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    uri != null -> context.contentResolver.openFileDescriptor(uri, "r")
                    else -> null
                }
                requireNotNull(pfd) { "PDF konnte nicht geöffnet werden" }
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val count = renderer.pageCount
                        require(count > 0) { "Leeres PDF" }
                        val safeIdx = pageIndex.coerceIn(0, count - 1)
                        renderer.openPage(safeIdx).use { page ->
                            val scale = (1080f / page.width.coerceAtLeast(1)).coerceIn(1.0f, 2.2f)
                            val bmpW = (page.width * scale).roundToInt().coerceAtMost(1600)
                            val bmpH = (page.height * scale).roundToInt().coerceAtMost(2400)
                            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            count to bmp
                        }
                    }
                }
            }
        }
        result.onSuccess { (count, bmp) ->
            pageCount = count
            renderedBitmap = bmp
            if (prev != null && prev != bmp && !prev.isRecycled) prev.recycle()
        }.onFailure { err ->
            errorText = err.message ?: "PDF-Lesefehler"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            renderedBitmap?.let { if (!it.isRecycled) it.recycle() }
            renderedBitmap = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF0A0E17))
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                errorText != null -> Text(errorText!!, color = Color(0xFFF87171), modifier = Modifier.padding(24.dp))
                renderedBitmap != null -> {
                    val bmp = renderedBitmap!!
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF Seite ${pageIndex + 1}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                else -> Text("PDF wird gerendert…", color = Color(0xFF94A3B8), modifier = Modifier.padding(24.dp))
            }
        }

        if (pageCount > 0) {
            Surface(color = Color(0xFF101726), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = { if (pageIndex > 0) pageIndex-- },
                        enabled = pageIndex > 0,
                        modifier = Modifier.testTag("pdf_prev_page")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Zurück")
                    }
                    Text(
                        text = "Seite ${pageIndex + 1} / $pageCount",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    OutlinedButton(
                        onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                        enabled = pageIndex < pageCount - 1,
                        modifier = Modifier.testTag("pdf_next_page")
                    ) {
                        Text("Weiter")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EpubReaderPane(
    file: File?,
    uri: Uri?,
    title: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var book by remember(file, uri) { mutableStateOf<ParsedEpubBook?>(null) }
    var chapterIdx by remember(file, uri) { mutableIntStateOf(0) }
    var fontSizeSp by remember { mutableIntStateOf(16) }
    var sepiaTheme by remember { mutableStateOf(false) }

    LaunchedEffect(file, uri) {
        book = withContext(Dispatchers.IO) {
            runCatching {
                when {
                    file != null -> EverydayToolsEngine.parseEpubFile(file)
                    uri != null -> EverydayToolsEngine.parseEpubUri(context, uri, title)
                    else -> null
                }
            }.getOrNull()
        }
    }

    val chapters = book?.chapters.orEmpty()
    val current = chapters.getOrNull(chapterIdx)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (sepiaTheme) Color(0xFFF4ECD8) else Color(0xFF0A0F1A))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = sepiaTheme,
                onClick = { sepiaTheme = !sepiaTheme },
                label = { Text(if (sepiaTheme) "Sepia" else "Dunkel") }
            )
            IconButton(onClick = { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(12) }) {
                Icon(Icons.Filled.Remove, "Kleiner", tint = if (sepiaTheme) Color(0xFF2B2118) else Color.White)
            }
            Text("${fontSizeSp}sp", color = if (sepiaTheme) Color(0xFF2B2118) else Color.White, fontFamily = JetBrainsMonoFamily)
            IconButton(onClick = { fontSizeSp = (fontSizeSp + 2).coerceAtMost(28) }) {
                Icon(Icons.Filled.Add, "Größer", tint = if (sepiaTheme) Color(0xFF2B2118) else Color.White)
            }
            Spacer(Modifier.weight(1f))
            if (chapters.size > 1) {
                Text(
                    text = "Kap. ${chapterIdx + 1}/${chapters.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (sepiaTheme) Color(0xFF5C4B37) else Color(0xFF94A3B8)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            if (current == null) {
                Text("E-Book wird geladen…", color = Color(0xFF94A3B8))
            } else {
                Text(
                    text = current.first,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (sepiaTheme) Color(0xFF1F160E) else Color(0xFF38BDF8),
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                Text(
                    text = current.second,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.55f).sp,
                    color = if (sepiaTheme) Color(0xFF2A2118) else Color(0xFFE2E8F0)
                )
            }
        }

        if (chapters.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(onClick = { if (chapterIdx > 0) chapterIdx-- }, enabled = chapterIdx > 0) {
                    Text("← Vorheriges Kapitel")
                }
                OutlinedButton(onClick = { if (chapterIdx < chapters.lastIndex) chapterIdx++ }, enabled = chapterIdx < chapters.lastIndex) {
                    Text("Nächstes Kapitel →")
                }
            }
        }
    }
}

@Composable
private fun PlainTextReaderPane(
    file: File?,
    uri: Uri?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var text by remember(file, uri) { mutableStateOf("Wird geladen…") }
    var fontSizeSp by remember { mutableIntStateOf(15) }

    LaunchedEffect(file, uri) {
        text = withContext(Dispatchers.IO) {
            runCatching {
                when {
                    file != null -> file.readText(Charsets.UTF_8)
                    uri != null -> context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: "Datei nicht lesbar"
                    else -> ""
                }
            }.getOrElse { "Fehler beim Lesen: ${it.message}" }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Schriftgröße:", color = Color(0xFF94A3B8), style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(11) }) {
                Icon(Icons.Filled.Remove, "Kleiner", tint = Color.White)
            }
            Text("${fontSizeSp}sp", color = Color.White, fontFamily = JetBrainsMonoFamily)
            IconButton(onClick = { fontSizeSp = (fontSizeSp + 2).coerceAtMost(26) }) {
                Icon(Icons.Filled.Add, "Größer", tint = Color.White)
            }
        }
        Text(
            text = text,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.5f).sp,
            color = Color(0xFFE2E8F0),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        )
    }
}

// =============================================================================
// TAB 5: REAL HARDWARE SENSORS (BUBBLE LEVEL, COMPASS, LUX METER, DECIBEL)
// Registered ONLY while this tab is active -> zero battery/RAM overhead!
// =============================================================================

@Composable
fun EverydaySensorsTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sensorManager = remember { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }

    var pitchDeg by remember { mutableFloatStateOf(0f) }
    var rollDeg by remember { mutableFloatStateOf(0f) }
    var hasAccel by remember { mutableStateOf(false) }

    var azimuthDeg by remember { mutableFloatStateOf(0f) }
    var hasCompass by remember { mutableStateOf(false) }

    var luxValue by remember { mutableFloatStateOf(-1f) }
    var hasLight by remember { mutableStateOf(false) }

    var dbActive by remember { mutableStateOf(false) }
    var currentDb by remember { mutableDoubleStateOf(0.0) }
    var peakDb by remember { mutableDoubleStateOf(0.0) }
    var micPermissionDenied by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            dbActive = true
        } else {
            micPermissionDenied = true
            dbActive = false
        }
    }

    // Real Android SensorManager registration (auto-unregistered on leaving this tab!)
    DisposableEffect(sensorManager) {
        val sm = sensorManager
        if (sm == null) return@DisposableEffect onDispose {}

        val accelSensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val rotSensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val magSensor = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val lightSensor = sm.getDefaultSensor(Sensor.TYPE_LIGHT)

        hasAccel = accelSensor != null
        hasCompass = rotSensor != null || (accelSensor != null && magSensor != null)
        hasLight = lightSensor != null

        val lastAccel = FloatArray(3)
        val lastMag = FloatArray(3)
        var hasAccelSample = false
        var hasMagSample = false
        val rotMatrix = FloatArray(9)
        val orient = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                        val ax = event.values[0]
                        val ay = event.values[1]
                        val az = event.values[2]
                        System.arraycopy(event.values, 0, lastAccel, 0, 3)
                        hasAccelSample = true

                        val gNorm = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(0.001f)
                        val nx = (ax / gNorm).coerceIn(-1f, 1f)
                        val ny = (ay / gNorm).coerceIn(-1f, 1f)
                        val nz = (az / gNorm).coerceIn(-1f, 1f)
                        rollDeg = Math.toDegrees(atan2(nx.toDouble(), nz.toDouble())).toFloat()
                        pitchDeg = Math.toDegrees(atan2(ny.toDouble(), nz.toDouble())).toFloat()

                        if (rotSensor == null && hasMagSample) {
                            if (SensorManager.getRotationMatrix(rotMatrix, null, lastAccel, lastMag)) {
                                SensorManager.getOrientation(rotMatrix, orient)
                                val deg = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
                                azimuthDeg = deg
                            }
                        }
                    }
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        SensorManager.getOrientation(rotMatrix, orient)
                        azimuthDeg = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, lastMag, 0, 3)
                        hasMagSample = true
                        if (rotSensor == null && hasAccelSample) {
                            if (SensorManager.getRotationMatrix(rotMatrix, null, lastAccel, lastMag)) {
                                SensorManager.getOrientation(rotMatrix, orient)
                                azimuthDeg = ((Math.toDegrees(orient[0].toDouble()) + 360.0) % 360.0).toFloat()
                            }
                        }
                    }
                    Sensor.TYPE_LIGHT -> {
                        luxValue = event.values[0]
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        accelSensor?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        rotSensor?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        if (rotSensor == null) {
            magSensor?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        }
        lightSensor?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }

        onDispose {
            sm.unregisterListener(listener)
        }
    }

    // Opt-in real AudioRecord RMS Decibel measurement (only while dbActive == true)
    LaunchedEffect(dbActive) {
        if (!dbActive) return@LaunchedEffect
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            dbActive = false
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            }.getOrNull() ?: return@withContext

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder.release() }
                return@withContext
            }

            val buffer = ShortArray(minBuf / 2)
            try {
                recorder.startRecording()
                while (isActive && dbActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val v = buffer[i].toDouble()
                            sumSq += v * v
                        }
                        val rms = sqrt(sumSq / read).coerceAtLeast(1.0)
                        val db = (20.0 * log10(rms / 32768.0) + 96.0).coerceIn(15.0, 115.0)
                        withContext(Dispatchers.Main) {
                            currentDb = db
                            if (db > peakDb) peakDb = db
                        }
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 2-Axis Bubble Level
        val isLevel = hasAccel && abs(pitchDeg) < 1.2f && abs(rollDeg) < 1.2f
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF101726),
            border = BorderStroke(1.dp, if (isLevel) Color(0xFF34D399) else Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Straighten, null, tint = if (isLevel) Color(0xFF34D399) else Color(0xFF38BDF8))
                    Text("2-Achsen-Wasserwaage", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.weight(1f))
                    if (isLevel) {
                        Text("EXAKT WAAGERECHT", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399), fontWeight = FontWeight.Bold)
                    }
                }
                if (!hasAccel) {
                    Text("Kein Beschleunigungs-/Lagesensor auf diesem Gerät erkannt.", color = Color(0xFF94A3B8), style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .size(132.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0A0F1A))
                        ) {
                            val r = size.minDimension / 2f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(Color.White.copy(alpha = 0.14f), r - 4f, center, style = Stroke(2f))
                            drawCircle(Color.White.copy(alpha = 0.16f), r * 0.45f, center, style = Stroke(1.5f))
                            drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, center.y), Offset(size.width, center.y), 1.5f)
                            drawLine(Color.White.copy(alpha = 0.12f), Offset(center.x, 0f), Offset(center.x, size.height), 1.5f)

                            val maxOffset = r * 0.68f
                            val bx = (center.x - (rollDeg / 45f).coerceIn(-1f, 1f) * maxOffset)
                            val by = (center.y + (pitchDeg / 45f).coerceIn(-1f, 1f) * maxOffset)
                            val bubbleColor = if (isLevel) Color(0xFF34D399) else Color(0xFF38BDF8)
                            drawCircle(bubbleColor.copy(alpha = 0.35f), 20f, Offset(bx, by))
                            drawCircle(bubbleColor, 13f, Offset(bx, by))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "X (Roll): ${String.format(Locale.GERMANY, "%+.1f°", rollDeg)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Y (Neigung): ${String.format(Locale.GERMANY, "%+.1f°", pitchDeg)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFCBD5E1)
                            )
                            Text(
                                text = "Gerät flach ablegen oder an eine Kante halten.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }
        }

        // 2. Real Compass
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF101726),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Explore, null, tint = Color(0xFFFBBF24))
                    Text("Kompass", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                }
                if (!hasCompass) {
                    Text("Kein Magnet-/Orientierungssensor auf diesem Gerät verfügbar.", color = Color(0xFF94A3B8), style = MaterialTheme.typography.bodySmall)
                } else {
                    val dirLabel = cardinalDirectionGerman(azimuthDeg)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .size(120.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0A0F1A))
                        ) {
                            val r = size.minDimension / 2f
                            val c = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(Color.White.copy(alpha = 0.14f), r - 4f, c, style = Stroke(2f))
                            for (deg in 0 until 360 step 30) {
                                val rad = (deg - azimuthDeg) * PI / 180.0
                                val inner = if (deg % 90 == 0) r * 0.72f else r * 0.84f
                                drawLine(
                                    color = if (deg == 0) Color(0xFFEF4444) else Color.White.copy(alpha = 0.35f),
                                    start = Offset(c.x + (sin(rad) * inner).toFloat(), c.y - (cos(rad) * inner).toFloat()),
                                    end = Offset(c.x + (sin(rad) * (r - 6f)).toFloat(), c.y - (cos(rad) * (r - 6f)).toFloat()),
                                    strokeWidth = if (deg % 90 == 0) 3f else 1.5f
                                )
                            }
                            rotate(degrees = -azimuthDeg, pivot = c) {
                                val north = Path().apply {
                                    moveTo(c.x, c.y - r * 0.62f)
                                    lineTo(c.x - 9f, c.y)
                                    lineTo(c.x + 9f, c.y)
                                    close()
                                }
                                val south = Path().apply {
                                    moveTo(c.x, c.y + r * 0.62f)
                                    lineTo(c.x - 9f, c.y)
                                    lineTo(c.x + 9f, c.y)
                                    close()
                                }
                                drawPath(north, Color(0xFFEF4444))
                                drawPath(south, Color(0xFF64748B))
                            }
                            drawCircle(Color.White, 5f, c)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${azimuthDeg.roundToInt()}° $dirLabel",
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFBBF24)
                            )
                            Text(
                                text = "Rote Nadel zeigt nach Norden (Echtzeit-Magnetsensor).",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }
        }

        // 3. Ambient Light (Lux) Meter
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF101726),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.WbSunny, null, tint = Color(0xFFFDE047))
                    Text("Lichtmesser (Lux)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                }
                if (!hasLight) {
                    Text("Kein Helligkeitssensor vorhanden.", color = Color(0xFF94A3B8), style = MaterialTheme.typography.bodySmall)
                } else {
                    val luxDisplay = if (luxValue < 0f) "Warte auf Messwert…" else "${luxValue.roundToInt()} lx"
                    val hint = when {
                        luxValue < 0f -> ""
                        luxValue < 30f -> "Sehr dunkel / Nachtlicht"
                        luxValue < 150f -> "Gemütliches Raumlicht"
                        luxValue < 500f -> "Gutes Arbeits- & Leselicht"
                        luxValue < 2000f -> "Helles Studio- / Fensterlicht"
                        else -> "Direktes Tages- / Sonnenlicht"
                    }
                    Text(luxDisplay, style = MaterialTheme.typography.headlineSmall, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = Color(0xFFFDE047))
                    if (hint.isNotEmpty()) {
                        Text(hint, style = MaterialTheme.typography.bodySmall, color = Color(0xFFCBD5E1))
                    }
                }
            }
        }

        // 4. Opt-in Decibel Meter
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF101726),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.GraphicEq, null, tint = Color(0xFFA78BFA))
                    Text("Schallpegel-Messer (dB)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            if (dbActive) {
                                dbActive = false
                            } else {
                                peakDb = 0.0
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) dbActive = true
                                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (dbActive) Color(0xFFEF4444) else Color(0xFFA78BFA),
                            contentColor = Color(0xFF0A0D14)
                        ),
                        modifier = Modifier.testTag("sensors_db_toggle_btn")
                    ) {
                        Text(if (dbActive) "Stopp" else "Messen", fontWeight = FontWeight.Bold)
                    }
                }
                if (micPermissionDenied) {
                    Text("Mikrofon-Berechtigung benötigt, um den Lautstärkepegel zu messen.", color = Color(0xFFF87171), style = MaterialTheme.typography.bodySmall)
                } else if (dbActive) {
                    Text(
                        text = "${currentDb.roundToInt()} dB  ·  Spitze: ${peakDb.roundToInt()} dB",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFA78BFA)
                    )
                    LinearProgressIndicator(
                        progress = { ((currentDb - 20.0) / 85.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                        color = when {
                            currentDb >= 85.0 -> Color(0xFFEF4444)
                            currentDb >= 65.0 -> Color(0xFFFBBF24)
                            else -> Color(0xFF34D399)
                        },
                        trackColor = Color(0xFF1E293B)
                    )
                } else {
                    Text(
                        text = "Misst erst nach Tippen auf „Messen“ und stoppt automatisch beim Verlassen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun cardinalDirectionGerman(deg: Float): String {
    val norm = ((deg % 360f) + 360f) % 360f
    return when {
        norm < 22.5f || norm >= 337.5f -> "N"
        norm < 67.5f -> "NO"
        norm < 112.5f -> "O"
        norm < 157.5f -> "SO"
        norm < 202.5f -> "S"
        norm < 247.5f -> "SW"
        norm < 292.5f -> "W"
        else -> "NW"
    }
}

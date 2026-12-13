package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CompressionSourceItem
import com.example.data.ExifAndPdfToolsEngine
import com.example.data.ExifMetadataSummary
import com.example.data.PdfPageThumbnail
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * EXIF & GPS Privacy Inspector and Stripper Dialog for 1 or multiple images.
 */
@Composable
fun ExifAndGpsDialog(
    images: List<CompressionSourceItem>,
    onStripExif: (overwriteLocalJpg: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var isLoading by remember(images) { mutableStateOf(true) }
    var summaries by remember(images) { mutableStateOf<List<ExifMetadataSummary>>(emptyList()) }
    var overwriteLocalJpg by remember(images) { mutableStateOf(false) }

    val allWritableLocalJpg = remember(images) {
        images.isNotEmpty() && images.all { item ->
            val f = item.localFile
            f != null && f.exists() && f.canWrite() && f.extension.lowercase() in setOf("jpg", "jpeg")
        }
    }

    LaunchedEffect(images) {
        isLoading = true
        summaries = images.map { ExifAndPdfToolsEngine.inspectExif(context, it) }
        isLoading = false
    }

    val gpsCount = summaries.count { it.hasGps }
    val withMetaCount = summaries.count { it.sensitiveTagCount > 0 || it.hasGps }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101522),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (gpsCount > 0) Icons.Default.LocationOn else Icons.Default.Shield,
                    contentDescription = null,
                    tint = if (gpsCount > 0) Color(0xFFF59E0B) else Color(0xFF34D399)
                )
                Spacer(Modifier.width(8.dp))
                Text("EXIF & GPS Privatsphäre", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = accent)
                        Spacer(Modifier.width(10.dp))
                        Text("Lese EXIF- & GPS-Daten…", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    }
                } else {
                    // Privacy Status Banner
                    val hasRisk = gpsCount > 0 || withMetaCount > 0
                    val bannerColor = when {
                        gpsCount > 0 -> Color(0xFF2B1B12)
                        withMetaCount > 0 -> Color(0xFF1A2236)
                        else -> Color(0xFF0E241E)
                    }
                    val borderColor = when {
                        gpsCount > 0 -> Color(0xFFF59E0B).copy(alpha = 0.6f)
                        withMetaCount > 0 -> Color(0xFF38BDF8).copy(alpha = 0.45f)
                        else -> Color(0xFF34D399).copy(alpha = 0.55f)
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bannerColor,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (hasRisk) Icons.Default.LocationOff else Icons.Default.GppGood,
                                contentDescription = null,
                                tint = if (gpsCount > 0) Color(0xFFFBBF24) else Color(0xFF34D399)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        gpsCount > 0 -> "GPS-Standortdaten erkannt ($gpsCount ${if (gpsCount == 1) "Bild" else "Bilder"})"
                                        withMetaCount > 0 -> "Kamera-/Zeit-Metadaten gefunden ($withMetaCount)"
                                        else -> "Keine sensiblen EXIF- oder GPS-Daten gefunden"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (images.size == 1) images.first().name else "${images.size} Bilder geprüft",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Detailed single-photo EXIF breakdown OR compact batch list
                    if (summaries.size == 1) {
                        val s = summaries.first()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0A0F1A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExifDetailRow("GPS-Koordinaten", s.gpsFormatted.ifBlank { "Keine vorhanden" }, highlight = s.hasGps)
                                if (s.gpsAltitude.isNotBlank()) ExifDetailRow("Höhe", s.gpsAltitude)
                                ExifDetailRow("Kamera / Gerät", s.cameraMakeModel.ifBlank { "—" })
                                ExifDetailRow("Aufnahmedatum", s.dateTaken.ifBlank { "—" })
                                if (s.exposureSummary.isNotBlank()) ExifDetailRow("Belichtung", s.exposureSummary)
                                if (s.resolution.isNotBlank()) ExifDetailRow("Auflösung", s.resolution)
                                if (s.software.isNotBlank()) ExifDetailRow("Software", s.software)
                                ExifDetailRow("Sensible EXIF-Tags", "${s.sensitiveTagCount}")
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            summaries.take(8).forEach { s ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF171E30),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = s.source.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = when {
                                                s.hasGps -> "GPS + ${s.sensitiveTagCount} Tags"
                                                s.sensitiveTagCount > 0 -> "${s.sensitiveTagCount} EXIF-Tags"
                                                else -> "Sauber"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            color = when {
                                                s.hasGps -> Color(0xFFFBBF24)
                                                s.sensitiveTagCount > 0 -> Color(0xFF38BDF8)
                                                else -> Color(0xFF34D399)
                                            }
                                        )
                                    }
                                }
                            }
                            if (summaries.size > 8) {
                                Text(
                                    text = "… und ${summaries.size - 8} weitere Bilder",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (allWritableLocalJpg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Original-JPG direkt bereinigen", style = MaterialTheme.typography.bodySmall, color = Color.White)
                                Text(
                                    text = if (overwriteLocalJpg) "Entfernt EXIF/GPS direkt ohne Kopie" else "Erstellt sichere _clean-Kopie",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = overwriteLocalJpg, onCheckedChange = { overwriteLocalJpg = it })
                        }
                    } else {
                        Text(
                            text = "Erstellt garantiert metadatenfreie Kopien (_clean) — Originale bleiben unberührt.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onStripExif(overwriteLocalJpg)
                    onDismiss()
                },
                enabled = !isLoading && images.isNotEmpty(),
                modifier = Modifier.testTag("exif_strip_confirm_btn")
            ) {
                Icon(Icons.Default.LocationOff, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(if (images.size == 1) "EXIF & GPS entfernen" else "Alle bereinigen (${images.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Schließen") }
        }
    )
}

@Composable
private fun ExifDetailRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            color = if (highlight) Color(0xFFFBBF24) else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Unified Native PDF Toolkit Studio Dialog:
 * - Tab 0: PDFs zusammenführen (Merge 2+ PDFs with ↑/↓ ordering)
 * - Tab 1: PDF aufteilen / Seiten extrahieren (visual thumbnail page selector)
 * - Tab 2: PDF → Bilder exportieren (JPG / PNG from chosen pages)
 */
@Composable
fun PdfToolkitDialog(
    initialPdfs: List<CompressionSourceItem>,
    workspacePdfs: List<CompressionSourceItem>,
    onMergePdfs: (orderedPdfs: List<CompressionSourceItem>, outputName: String, highQuality: Boolean) -> Unit,
    onExtractPages: (sourcePdf: CompressionSourceItem, pageIndices: List<Int>, outputName: String, highQuality: Boolean) -> Unit,
    onExportPagesAsImages: (sourcePdf: CompressionSourceItem, pageIndices: List<Int>, asPng: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary

    // Start on Merge if 2+ PDFs pre-selected, otherwise Split/Pages if 1 PDF selected, else Merge
    var activeTab by remember(initialPdfs) {
        mutableIntStateOf(if (initialPdfs.size == 1) 1 else 0)
    }

    // Merge state
    val mergeList = remember(initialPdfs) {
        mutableStateListOf<CompressionSourceItem>().apply { addAll(initialPdfs) }
    }
    var mergeOutputName by remember { mutableStateOf("Zusammengefuehrt") }
    var highQuality by remember { mutableStateOf(true) }

    // Split / Export active PDF state
    var activePdf by remember(initialPdfs, workspacePdfs) {
        mutableStateOf(initialPdfs.firstOrNull() ?: workspacePdfs.firstOrNull())
    }
    var thumbnails by remember { mutableStateOf<List<PdfPageThumbnail>>(emptyList()) }
    var loadingThumbs by remember { mutableStateOf(false) }
    var selectedPages by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var splitOutputName by remember(activePdf) {
        mutableStateOf("${activePdf?.name?.substringBeforeLast('.') ?: "Dokument"}_Auszug")
    }
    var exportAsPng by remember { mutableStateOf(false) }

    // Load thumbnails whenever activePdf changes on Tab 1 or Tab 2
    LaunchedEffect(activePdf, activeTab) {
        val pdf = activePdf
        if (pdf != null && (activeTab == 1 || activeTab == 2)) {
            loadingThumbs = true
            val res = ExifAndPdfToolsEngine.renderPdfThumbnails(context, pdf)
            val list = res.getOrDefault(emptyList())
            thumbnails = list
            selectedPages = list.map { it.pageIndex }.toSet()
            loadingThumbs = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            thumbnails.forEach { runCatching { it.bitmap.recycle() } }
        }
    }

    val remainingMergePdfs = remember(workspacePdfs, mergeList.size, mergeList.map { it.id }) {
        val ids = mergeList.map { it.id }.toSet()
        workspacePdfs.filter { it.id !in ids }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101522),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFFFB7185))
                Spacer(Modifier.width(8.dp))
                Text("PDF-Werkzeuge", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 3-Tab Mode Switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        leadingIcon = { Icon(Icons.Default.CallMerge, null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Zusammenführen", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("pdf_tool_tab_merge")
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        leadingIcon = { Icon(Icons.Default.ContentCut, null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Aufteilen", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("pdf_tool_tab_split")
                    )
                    FilterChip(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        leadingIcon = { Icon(Icons.Default.Image, null, modifier = Modifier.size(15.dp)) },
                        label = { Text("PDF → Bilder", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("pdf_tool_tab_images")
                    )
                }

                when (activeTab) {
                    // TAB 0: MERGE PDFs
                    0 -> {
                        OutlinedTextField(
                            value = mergeOutputName,
                            onValueChange = { mergeOutputName = it },
                            label = { Text("Ziel-Dateiname (.pdf)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("pdf_merge_filename")
                        )

                        Text(
                            text = "Reihenfolge (${mergeList.size} PDFs):",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )

                        if (mergeList.isEmpty()) {
                            Text(
                                text = "Wähle unten mindestens 2 PDF-Dateien aus deinem Workspace.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                mergeList.forEachIndexed { idx, pdf ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF171E30),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${idx + 1}.",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                color = accent,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFFFB7185), modifier = Modifier.size(18.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = pdf.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (pdf.sizeBytes > 0L) {
                                                    Text(
                                                        text = formatFileSize(pdf.sizeBytes),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = JetBrainsMonoFamily,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (idx > 0) {
                                                        val m = mergeList.removeAt(idx)
                                                        mergeList.add(idx - 1, m)
                                                    }
                                                },
                                                enabled = idx > 0,
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.ArrowUpward, "Hoch", tint = if (idx > 0) Color.White else Color.White.copy(alpha = 0.25f), modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (idx < mergeList.lastIndex) {
                                                        val m = mergeList.removeAt(idx)
                                                        mergeList.add(idx + 1, m)
                                                    }
                                                },
                                                enabled = idx < mergeList.lastIndex,
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.ArrowDownward, "Runter", tint = if (idx < mergeList.lastIndex) Color.White else Color.White.copy(alpha = 0.25f), modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { mergeList.removeAt(idx) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Close, "Entfernen", tint = Color(0xFFFB7185), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (remainingMergePdfs.isNotEmpty()) {
                            Text(
                                text = "PDF hinzufügen:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                remainingMergePdfs.forEach { candidate ->
                                    Surface(
                                        onClick = { mergeList.add(candidate) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF1A2236),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Add, null, tint = accent, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = candidate.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Hohe Auflösung (HD)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Switch(checked = highQuality, onCheckedChange = { highQuality = it })
                        }
                    }

                    // TAB 1 & TAB 2: SPLIT/EXTRACT PAGES OR EXPORT PAGES AS IMAGES
                    else -> {
                        if (workspacePdfs.size > 1) {
                            Text("PDF wählen:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                workspacePdfs.forEach { pdf ->
                                    FilterChip(
                                        selected = activePdf?.id == pdf.id,
                                        onClick = { activePdf = pdf },
                                        label = { Text(pdf.name, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                                    )
                                }
                            }
                        }

                        if (activePdf == null) {
                            Text(
                                text = "Noch keine PDF-Datei im Workspace gefunden. Erstelle zuerst ein PDF aus Bildern oder importiere ein PDF.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            if (activeTab == 1) {
                                OutlinedTextField(
                                    value = splitOutputName,
                                    onValueChange = { splitOutputName = it },
                                    label = { Text("Neuer PDF-Name (.pdf)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("pdf_split_filename")
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Bildformat:", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = !exportAsPng,
                                            onClick = { exportAsPng = false },
                                            label = { Text("JPG", style = MaterialTheme.typography.labelSmall) }
                                        )
                                        FilterChip(
                                            selected = exportAsPng,
                                            onClick = { exportAsPng = true },
                                            label = { Text("PNG", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }

                            if (loadingThumbs) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = accent)
                                    Spacer(Modifier.width(10.dp))
                                    Text("Lade PDF-Seiten…", style = MaterialTheme.typography.bodySmall, color = Color.White)
                                }
                            } else if (thumbnails.isNotEmpty()) {
                                // Quick page selection pills
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val total = thumbnails.size
                                    val mid = (total + 1) / 2
                                    listOf(
                                        "Alle ($total)" to thumbnails.map { it.pageIndex }.toSet(),
                                        "Keine" to emptySet(),
                                        "1. Hälfte" to (0 until mid).toSet(),
                                        "2. Hälfte" to (mid until total).toSet()
                                    ).forEach { (lbl, targetSet) ->
                                        Surface(
                                            onClick = { selectedPages = targetSet },
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF171E30),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                                        ) {
                                            Text(
                                                text = lbl,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                // 3-column visual page thumbnail selector
                                val rows = thumbnails.chunked(3)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { thumb ->
                                                val isSel = thumb.pageIndex in selectedPages
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(0.72f)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.White)
                                                        .border(
                                                            width = if (isSel) 2.5.dp else 1.dp,
                                                            color = if (isSel) accent else Color.White.copy(alpha = 0.18f),
                                                            shape = RoundedCornerShape(10.dp)
                                                        )
                                                        .clickable {
                                                            selectedPages = if (isSel) selectedPages - thumb.pageIndex else selectedPages + thumb.pageIndex
                                                        }
                                                ) {
                                                    Image(
                                                        bitmap = thumb.bitmap.asImageBitmap(),
                                                        contentDescription = "Seite ${thumb.pageIndex + 1}",
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier.matchParentSize()
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = Color.Black.copy(alpha = 0.72f),
                                                        modifier = Modifier
                                                            .align(Alignment.BottomStart)
                                                            .padding(4.dp)
                                                    ) {
                                                        Text(
                                                            text = "S. ${thumb.pageIndex + 1}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontFamily = JetBrainsMonoFamily,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    if (isSel) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(4.dp)
                                                                .size(20.dp)
                                                                .clip(CircleShape)
                                                                .background(accent),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(Icons.Default.Check, null, tint = Color.Black, modifier = Modifier.size(13.dp))
                                                        }
                                                    }
                                                }
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (activeTab) {
                0 -> Button(
                    onClick = {
                        onMergePdfs(mergeList.toList(), mergeOutputName, highQuality)
                        onDismiss()
                    },
                    enabled = mergeList.size >= 2,
                    modifier = Modifier.testTag("pdf_merge_confirm_btn")
                ) {
                    Text("Zusammenführen (${mergeList.size})")
                }

                1 -> Button(
                    onClick = {
                        activePdf?.let { pdf ->
                            onExtractPages(pdf, selectedPages.sorted(), splitOutputName, highQuality)
                        }
                        onDismiss()
                    },
                    enabled = activePdf != null && selectedPages.isNotEmpty(),
                    modifier = Modifier.testTag("pdf_split_confirm_btn")
                ) {
                    Text("Extrahieren (${selectedPages.size} S.)")
                }

                else -> Button(
                    onClick = {
                        activePdf?.let { pdf ->
                            onExportPagesAsImages(pdf, selectedPages.sorted(), exportAsPng)
                        }
                        onDismiss()
                    },
                    enabled = activePdf != null && selectedPages.isNotEmpty(),
                    modifier = Modifier.testTag("pdf_to_images_confirm_btn")
                ) {
                    Text("Als Bilder (${selectedPages.size})")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

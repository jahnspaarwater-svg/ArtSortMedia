package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.CompressImageFormat
import com.example.data.CompressionSourceItem
import com.example.data.ImageCompressOptions
import com.example.data.PdfExportOptions
import com.example.data.PdfPageSize
import com.example.data.ZipCompressionLevel
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

/**
 * Batch / Single Image Compression Studio Dialog:
 * Presets + Quality Slider + Max Resolution + JPG/WebP + Estimated output size.
 */
@Composable
fun ImageCompressDialog(
    images: List<CompressionSourceItem>,
    onConfirm: (ImageCompressOptions) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var quality by remember { mutableIntStateOf(72) }
    var maxEdgePx by remember { mutableIntStateOf(1920) }
    var format by remember { mutableStateOf(CompressImageFormat.JPEG) }

    val totalBytes = remember(images) { images.sumOf { it.sizeBytes } }
    val estimatedBytes = remember(totalBytes, quality, maxEdgePx, format) {
        if (totalBytes <= 0L) 0L
        else {
            val qFactor = (0.14f + (quality / 100f) * 0.68f).coerceIn(0.15f, 0.92f)
            val resFactor = when (maxEdgePx) {
                800 -> 0.35f
                1280 -> 0.55f
                1920 -> 0.78f
                else -> 1.0f
            }
            val fmtFactor = if (format == CompressImageFormat.WEBP) 0.76f else 1.0f
            (totalBytes * qFactor * resFactor * fmtFactor).toLong().coerceAtLeast(8_192L)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101522),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Compress, null, tint = Color(0xFF34D399))
                Spacer(Modifier.width(8.dp))
                Text("Bilder komprimieren", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0F1A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (images.size == 1) images.first().name else "${images.size} Bilder ausgewählt",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (totalBytes > 0L) {
                                Text(
                                    text = "Aktuell: ${formatFileSize(totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (estimatedBytes > 0L) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF34D399).copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "≈ ${formatFileSize(estimatedBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF34D399),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Quick Presets
                Text("Vorlagen", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("Hoch", 85, 0),
                        Triple("Ausgewogen", 72, 1920),
                        Triple("Klein", 52, 1280),
                        Triple("Chat/Web", 38, 800)
                    ).forEach { (lbl, q, edge) ->
                        val active = quality == q && maxEdgePx == edge
                        FilterChip(
                            selected = active,
                            onClick = {
                                quality = q
                                maxEdgePx = edge
                            },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Quality Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Qualität", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Text(
                        text = "$quality%",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Slider(
                    value = quality.toFloat(),
                    onValueChange = { quality = it.roundToInt() },
                    valueRange = 20f..95f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("img_compress_quality_slider")
                )

                // Max Edge Resolution
                Text("Maximale Seitenlänge", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to "Original",
                        1920 to "1920 px",
                        1280 to "1280 px",
                        800 to "800 px"
                    ).forEach { (px, lbl) ->
                        FilterChip(
                            selected = maxEdgePx == px,
                            onClick = { maxEdgePx = px },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Output Format
                Text("Zielformat", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompressImageFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = {
                                Text(
                                    if (fmt == CompressImageFormat.WEBP) "WebP (kleiner)" else "JPG (kompatibel)",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                Text(
                    text = "Originale bleiben unverändert — es werden neue _komp-Dateien gespeichert.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        ImageCompressOptions(
                            quality = quality,
                            maxEdgePx = maxEdgePx,
                            format = format
                        )
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("img_compress_confirm_btn")
            ) {
                Text("Komprimieren")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * Upgraded File & Folder ZIP Compression Dialog with selectable compression level (Fast / Standard / Max)
 * and total source size display.
 */
@Composable
fun FileCompressZipDialog(
    items: List<CompressionSourceItem>,
    defaultName: String,
    onConfirm: (archiveName: String, level: ZipCompressionLevel) -> Unit,
    onDismiss: () -> Unit
) {
    var archiveName by remember(defaultName) { mutableStateOf(defaultName) }
    var level by remember { mutableStateOf(ZipCompressionLevel.BALANCED) }
    val totalBytes = remember(items) { items.sumOf { it.sizeBytes } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101522),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderZip, null, tint = Color(0xFFFBBF24))
                Spacer(Modifier.width(8.dp))
                Text("Dateien komprimieren (ZIP)", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = buildString {
                        append("${items.size} ${if (items.size == 1) "Element" else "Elemente"}")
                        if (totalBytes > 0L) append(" · Gesamt: ${formatFileSize(totalBytes)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = archiveName,
                    onValueChange = { archiveName = it },
                    label = { Text("Archivname (.zip)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zip_compress_name_input")
                )
                Text("Komprimierungsstufe", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ZipCompressionLevel.entries.forEach { lv ->
                        FilterChip(
                            selected = level == lv,
                            onClick = { level = lv },
                            label = { Text(lv.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("zip_level_${lv.name.lowercase()}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(archiveName.trim().ifBlank { defaultName }, level)
                    onDismiss()
                },
                enabled = items.isNotEmpty(),
                modifier = Modifier.testTag("zip_compress_confirm_btn")
            ) {
                Text("ZIP erstellen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * Multi-Image PDF Creator Studio Dialog:
 * - Reorderable page list with thumbnails (↑ / ↓ / ×)
 * - Optional quick picker strip to add more images from the library
 * - Page size (A4 Hoch, A4 Quer, Bildgröße), Margin, Quality, and Page Numbers toggle
 */
@Composable
fun ImagesToPdfDialog(
    initialImages: List<CompressionSourceItem>,
    availableLibraryImages: List<CompressionSourceItem>,
    defaultFileName: String = "Bilder_Dokument",
    onConfirm: (orderedImages: List<CompressionSourceItem>, options: PdfExportOptions) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val pages = remember(initialImages) {
        mutableStateListOf<CompressionSourceItem>().apply { addAll(initialImages) }
    }
    var fileName by remember(defaultFileName) { mutableStateOf(defaultFileName) }
    var pageSize by remember { mutableStateOf(PdfPageSize.A4_PORTRAIT) }
    var marginPt by remember { mutableIntStateOf(28) }
    var highQuality by remember { mutableStateOf(true) }
    var addPageNumbers by remember { mutableStateOf(true) }

    val remainingLibrary = remember(availableLibraryImages, pages.size, pages.map { it.id }) {
        val existingIds = pages.map { it.id }.toSet()
        availableLibraryImages.filter { it.id !in existingIds }.take(30)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF101522),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFFFB7185))
                Spacer(Modifier.width(8.dp))
                Text("PDF aus Bildern erstellen", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("PDF-Dateiname (.pdf)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_filename_input")
                )

                // Selected pages order list
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Seitenreihenfolge (${pages.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    if (pages.isNotEmpty()) {
                        Text(
                            text = "↑ / ↓ zum Sortieren",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (pages.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0A0F1A),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Tippe unten auf Bilder aus deiner Bibliothek, um Seiten hinzuzufügen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        pages.forEachIndexed { idx, img ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF171E30),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.width(20.dp)
                                    )
                                    AsyncImage(
                                        model = img.uriString,
                                        contentDescription = img.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black)
                                    )
                                    Text(
                                        text = img.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                val moved = pages.removeAt(idx)
                                                pages.add(idx - 1, moved)
                                            }
                                        },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ArrowUpward,
                                            contentDescription = "Nach oben",
                                            tint = if (idx > 0) Color.White else Color.White.copy(alpha = 0.25f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx < pages.lastIndex) {
                                                val moved = pages.removeAt(idx)
                                                pages.add(idx + 1, moved)
                                            }
                                        },
                                        enabled = idx < pages.lastIndex,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ArrowDownward,
                                            contentDescription = "Nach unten",
                                            tint = if (idx < pages.lastIndex) Color.White else Color.White.copy(alpha = 0.25f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { pages.removeAt(idx) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Entfernen",
                                            tint = Color(0xFFFB7185),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick add more images from library
                if (remainingLibrary.isNotEmpty()) {
                    Text(
                        text = "Bilder hinzufügen (Antippen):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        remainingLibrary.forEach { candidate ->
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                    .clickable { pages.add(candidate) }
                            ) {
                                AsyncImage(
                                    model = candidate.uriString,
                                    contentDescription = candidate.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(3.dp)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = "Hinzufügen",
                                        tint = Color.Black,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Page Size
                Text("Seitenformat", style = MaterialTheme.typography.labelMedium, color = Color.White)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PdfPageSize.entries.forEach { ps ->
                        FilterChip(
                            selected = pageSize == ps,
                            onClick = { pageSize = ps },
                            label = { Text(ps.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Margin & Quality
                if (pageSize != PdfPageSize.FIT_IMAGE) {
                    Text("Seitenrand", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Randlos", 18 to "Schmal", 28 to "Standard").forEach { (pt, lbl) ->
                            FilterChip(
                                selected = marginPt == pt,
                                onClick = { marginPt = pt },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Seitenzahlen anzeigen (1 / N)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Switch(checked = addPageNumbers, onCheckedChange = { addPageNumbers = it })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hohe Druckqualität (HD)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Switch(checked = highQuality, onCheckedChange = { highQuality = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        pages.toList(),
                        PdfExportOptions(
                            fileName = fileName.trim().ifBlank { defaultFileName },
                            pageSize = pageSize,
                            marginPt = marginPt,
                            highQuality = highQuality,
                            addPageNumbers = addPageNumbers
                        )
                    )
                    onDismiss()
                },
                enabled = pages.isNotEmpty(),
                modifier = Modifier.testTag("pdf_create_confirm_btn")
            ) {
                Text("PDF erstellen (${pages.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

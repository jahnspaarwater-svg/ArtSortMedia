package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.CropAspect
import com.example.data.EditFilter
import com.example.data.ImageColorMath
import com.example.data.ImageEditOptions
import com.example.data.ImageExportFormat
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.JetBrainsMonoFamily

private val IMAGE_TEXT_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFFFFD166L,
    0xFFFF8A3DL,
    0xFF38BDF8L,
    0xFF34D399L,
    0xFFF472B6L
)

/**
 * Non-destructive Bild-Editor Pro (Bild Level 2 / 2s center hold):
 * - Format: Rotate ±90°, Flip H/V, Aspect Crop (Frei, 1:1, 4:3, 16:9, 9:16)
 * - 9 Studio Color Filters + live Color Tuning (Brightness, Contrast, Saturation, Warmth)
 * - Radial Vignette + Watermark/Caption Overlay + JPG/PNG export format
 * - Undo/Redo stack + Hold-to-Compare Before/After button
 * Always saves as a new copy (`_editN.jpg/.png`) — never overwrites the original!
 */
@Composable
fun ImageEditPanel(
    image: MediaFileEntity,
    isSaving: Boolean,
    onSaveCopy: (ImageEditOptions) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    var opts by remember(image.id) { mutableStateOf(ImageEditOptions()) }
    val undoStack = remember(image.id) { mutableStateListOf<ImageEditOptions>() }
    val redoStack = remember(image.id) { mutableStateListOf<ImageEditOptions>() }
    var activeToolTab by remember(image.id) { mutableIntStateOf(0) } // 0=Format, 1=Filter, 2=Farbe, 3=Effekte, 4=Text
    var compareOriginal by remember(image.id) { mutableStateOf(false) }

    fun commitEdit(next: ImageEditOptions) {
        if (next == opts) return
        undoStack.add(opts)
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
        opts = next
    }

    val liveColorFilter = remember(opts.filter, opts.brightness, opts.contrast, opts.saturation, opts.warmth, compareOriginal) {
        if (compareOriginal) null
        else ColorFilter.colorMatrix(
            ColorMatrix(
                ImageColorMath.buildColorMatrixArray(
                    filter = opts.filter,
                    brightness = opts.brightness,
                    contrast = opts.contrast,
                    saturation = opts.saturation,
                    warmth = opts.warmth
                )
            )
        )
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("image_editor_pro"),
        color = Color(0xFF090B10)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 1. TOP BAR (Close, Title, Undo, Redo, Reset, Save Copy)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("image_editor_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Schließen", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bild-Editor Pro",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${image.name} · ${opts.exportFormat.label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        if (undoStack.isNotEmpty()) {
                            redoStack.add(opts)
                            opts = undoStack.removeAt(undoStack.lastIndex)
                        }
                    },
                    enabled = undoStack.isNotEmpty(),
                    modifier = Modifier.testTag("image_editor_undo")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Rückgängig",
                        tint = if (undoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.28f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            undoStack.add(opts)
                            opts = redoStack.removeAt(redoStack.lastIndex)
                        }
                    },
                    enabled = redoStack.isNotEmpty(),
                    modifier = Modifier.testTag("image_editor_redo")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Wiederholen",
                        tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.28f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { commitEdit(ImageEditOptions()) },
                    modifier = Modifier.testTag("image_editor_reset")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Zurücksetzen", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Button(
                    onClick = { onSaveCopy(opts) },
                    enabled = !isSaving,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("image_editor_save")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (isSaving) "…" else "Kopie")
                }
            }

            // 2. LIVE PREVIEW CANVAS WITH CROP FRAME, VIGNETTE, CAPTION & HOLD-TO-COMPARE
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF05070B))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                val aspectRatio = if (compareOriginal) null else opts.cropAspect.ratio
                val frameModifier = if (aspectRatio != null) {
                    Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .aspectRatio(aspectRatio, matchHeightConstraintsFirst = false)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.5.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                } else {
                    Modifier.fillMaxSize()
                }

                Box(modifier = frameModifier, contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = image.uriString,
                        contentDescription = image.name,
                        contentScale = if (aspectRatio != null) ContentScale.Crop else ContentScale.Fit,
                        colorFilter = liveColorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (!compareOriginal) {
                                    rotationZ = opts.rotation
                                    scaleX = if (opts.flipH) -1f else 1f
                                    scaleY = if (opts.flipV) -1f else 1f
                                }
                            }
                    )

                    // Live Radial Vignette Preview
                    if (!compareOriginal && opts.vignette > 0.02f) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val radius = (maxOf(size.width, size.height) * 0.72f).coerceAtLeast(1f)
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Transparent,
                                        Color.Black.copy(alpha = (opts.vignette * 0.85f).coerceIn(0f, 0.85f))
                                    ),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = radius
                                )
                            )
                        }
                    }

                    // Live Watermark / Caption Text Preview
                    if (!compareOriginal && opts.overlayText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.62f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = opts.overlayText,
                                color = Color(opts.overlayTextColorHex),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Active Status Badge (top-left)
                if (compareOriginal) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "ORIGINAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                } else if (opts.cropAspect != CropAspect.FREE || opts.filter != EditFilter.NONE) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        val badge = buildList {
                            if (opts.cropAspect != CropAspect.FREE) add(opts.cropAspect.label)
                            if (opts.filter != EditFilter.NONE) add(opts.filter.label)
                            if (opts.rotation != 0f) add("${opts.rotation.toInt()}°")
                        }.joinToString(" · ")
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                // Hold-to-Compare Before/After pill (top-right)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (compareOriginal) accent else Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, if (compareOriginal) accent else Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                compareOriginal = true
                                waitForUpOrCancellation()
                                compareOriginal = false
                            }
                        }
                        .testTag("image_editor_compare_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Compare,
                            contentDescription = "Vorher/Nachher vergleichen",
                            tint = if (compareOriginal) MaterialTheme.colorScheme.onPrimary else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Original",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (compareOriginal) MaterialTheme.colorScheme.onPrimary else Color.White
                        )
                    }
                }
            }

            // 3. SWIPEABLE PRO TOOL DOCK (5 TABS)
            var dragAccum by remember { mutableFloatStateOf(0f) }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragAccum < -65f) activeToolTab = (activeToolTab + 1) % 5
                                else if (dragAccum > 65f) activeToolTab = (activeToolTab + 4) % 5
                                dragAccum = 0f
                            },
                            onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount }
                        )
                    },
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            Triple(0, "Format", Icons.Default.Crop),
                            Triple(1, "Filter", Icons.Default.FilterBAndW),
                            Triple(2, "Farbe", Icons.Default.Brightness6),
                            Triple(3, "Effekte", Icons.Default.AutoAwesome),
                            Triple(4, "Text", Icons.Default.TextFields)
                        ).forEach { (idx, label, icon) ->
                            FilterChip(
                                selected = activeToolTab == idx,
                                onClick = { activeToolTab = idx },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = { Icon(icon, null, modifier = Modifier.size(15.dp)) },
                                modifier = Modifier.testTag("image_tab_$idx")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    when (activeToolTab) {
                        // TAB 0: FORMAT (Rotate ±90°, Flip H/V, Aspect Crop)
                        0 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { commitEdit(opts.copy(rotation = (opts.rotation - 90f + 360f) % 360f)) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).testTag("image_rotate_left")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateLeft, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("-90°", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { commitEdit(opts.copy(rotation = (opts.rotation + 90f) % 360f)) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).testTag("image_rotate_right")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateRight, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("+90°", style = MaterialTheme.typography.labelSmall)
                                    }
                                    FilterChip(
                                        selected = opts.flipH,
                                        onClick = { commitEdit(opts.copy(flipH = !opts.flipH)) },
                                        leadingIcon = { Icon(Icons.Default.Flip, null, modifier = Modifier.size(15.dp)) },
                                        label = { Text("Spiegeln H", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("image_flip_h")
                                    )
                                    FilterChip(
                                        selected = opts.flipV,
                                        onClick = { commitEdit(opts.copy(flipV = !opts.flipV)) },
                                        label = { Text("V", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("image_flip_v")
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Zuschnitt:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CropAspect.entries.forEach { aspect ->
                                        val sel = opts.cropAspect == aspect
                                        Surface(
                                            onClick = { commitEdit(opts.copy(cropAspect = aspect)) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (sel) accent.copy(alpha = 0.24f) else Color(0xFF171E30),
                                            border = BorderStroke(
                                                width = if (sel) 1.5.dp else 1.dp,
                                                color = if (sel) accent else Color.White.copy(alpha = 0.10f)
                                            ),
                                            modifier = Modifier.testTag("image_crop_${aspect.name.lowercase()}")
                                        ) {
                                            Text(
                                                text = aspect.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (sel) accent else Color.White,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // TAB 1: 9 STUDIO FILTERS
                        1 -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EditFilter.entries.forEach { f ->
                                    val selected = opts.filter == f
                                    Surface(
                                        onClick = { commitEdit(opts.copy(filter = f)) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) accent.copy(alpha = 0.24f) else Color(0xFF141B2B),
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) accent else Color.White.copy(alpha = 0.12f)
                                        ),
                                        modifier = Modifier.testTag("image_filter_${f.name.lowercase()}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(filterBadgeColor(f))
                                            )
                                            Spacer(Modifier.height(5.dp))
                                            Text(
                                                text = f.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selected) accent else Color.White,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // TAB 2: COLOR GRADING (Helligkeit, Kontrast, Sättigung, Wärme)
                        2 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                ImageTuneSlider(
                                    label = "Helligkeit",
                                    valueText = "${(opts.brightness * 100).toInt()}%",
                                    value = opts.brightness,
                                    range = 0.4f..1.6f,
                                    accent = accent,
                                    onValueChange = { opts = opts.copy(brightness = it) },
                                    onValueChangeFinished = { undoStack.add(opts) }
                                )
                                ImageTuneSlider(
                                    label = "Kontrast",
                                    valueText = "${(opts.contrast * 100).toInt()}%",
                                    value = opts.contrast,
                                    range = 0.5f..1.6f,
                                    accent = accent,
                                    onValueChange = { opts = opts.copy(contrast = it) },
                                    onValueChangeFinished = { undoStack.add(opts) }
                                )
                                ImageTuneSlider(
                                    label = "Sättigung",
                                    valueText = "${(opts.saturation * 100).toInt()}%",
                                    value = opts.saturation,
                                    range = 0.0f..2.0f,
                                    accent = accent,
                                    onValueChange = { opts = opts.copy(saturation = it) },
                                    onValueChangeFinished = { undoStack.add(opts) }
                                )
                                ImageTuneSlider(
                                    label = "Wärme",
                                    valueText = "${(opts.warmth * 100).toInt()}",
                                    value = opts.warmth,
                                    range = -0.4f..0.4f,
                                    accent = accent,
                                    onValueChange = { opts = opts.copy(warmth = it) },
                                    onValueChangeFinished = { undoStack.add(opts) }
                                )
                            }
                        }

                        // TAB 3: EFFECTS (Vignette & Export Format JPG/PNG)
                        3 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                ImageTuneSlider(
                                    label = "Vignette",
                                    valueText = "${(opts.vignette * 100).toInt()}%",
                                    value = opts.vignette,
                                    range = 0f..1.0f,
                                    accent = accent,
                                    onValueChange = { opts = opts.copy(vignette = it) },
                                    onValueChangeFinished = { undoStack.add(opts) }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Export-Format:",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ImageExportFormat.entries.forEach { fmt ->
                                            FilterChip(
                                                selected = opts.exportFormat == fmt,
                                                onClick = { commitEdit(opts.copy(exportFormat = fmt)) },
                                                label = {
                                                    Text(
                                                        if (fmt == ImageExportFormat.JPG) "JPG (kompakt)" else "PNG (verlustfrei)",
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                },
                                                modifier = Modifier.testTag("image_fmt_${fmt.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // TAB 4: WATERMARK / CAPTION TEXT OVERLAY
                        4 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = opts.overlayText,
                                    onValueChange = { opts = opts.copy(overlayText = it) },
                                    placeholder = { Text("Titel / Wasserzeichen einfügen…", style = MaterialTheme.typography.bodySmall) },
                                    singleLine = true,
                                    trailingIcon = {
                                        if (opts.overlayText.isNotEmpty()) {
                                            IconButton(onClick = { commitEdit(opts.copy(overlayText = "")) }) {
                                                Icon(Icons.Default.Close, "Text leeren", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("image_overlay_text_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Textfarbe:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    IMAGE_TEXT_COLOR_SWATCHES.forEach { hex ->
                                        val sel = opts.overlayTextColorHex == hex
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                                .border(
                                                    width = if (sel) 2.5.dp else 1.dp,
                                                    color = if (sel) accent else Color.White.copy(alpha = 0.25f),
                                                    shape = CircleShape
                                                )
                                                .clickable { commitEdit(opts.copy(overlayTextColorHex = hex)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageTuneSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.width(68.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFamily,
            color = accent,
            textAlign = TextAlign.End,
            modifier = Modifier.width(42.dp)
        )
    }
}

private fun filterBadgeColor(filter: EditFilter): Color = when (filter) {
    EditFilter.NONE -> Color(0xFF94A3B8)
    EditFilter.VIVID -> Color(0xFFFF6B35)
    EditFilter.WARM -> Color(0xFFF59E0B)
    EditFilter.COOL -> Color(0xFF38BDF8)
    EditFilter.VINTAGE -> Color(0xFFD97706)
    EditFilter.GRAYSCALE -> Color(0xFFCBD5E1)
    EditFilter.NOIR -> Color(0xFF334155)
    EditFilter.SEPIA -> Color(0xFFA16207)
    EditFilter.INVERT -> Color(0xFFA855F7)
}

/**
 * Non-destructive Audio & Video Trim Editor.
 * Saves `_trimN.wav` (real PCM slice) or `_trimN.mp4/.clip` without touching the original.
 */
@Composable
fun TrimEditorPanel(
    media: MediaFileEntity,
    isSaving: Boolean,
    onPreviewSeek: (Long) -> Unit,
    onSaveTrimCopy: (startMs: Long, endMs: Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalMs = media.durationMs.coerceAtLeast(4_000L)
    var range by remember(media.id) { mutableStateOf(0f..totalMs.toFloat()) }
    val isAudio = media.mediaType == MediaType.AUDIO

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0A0D14)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("trim_editor_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Schließen")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAudio) "Audio-Trim-Editor" else "Video-Trim-Editor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = media.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = { onSaveTrimCopy(range.start.toLong(), range.endInclusive.toLong()) },
                    enabled = !isSaving && (range.endInclusive - range.start) >= 500f,
                    modifier = Modifier.testTag("trim_editor_save")
                ) {
                    Icon(Icons.Default.ContentCut, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSaving) "Schneidet…" else "Kopie speichern")
                }
            }

            Spacer(Modifier.height(20.dp))

            // Visual preview card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                val thumbUri = media.previewUriString
                if (thumbUri != null) {
                    AsyncImage(
                        model = thumbUri,
                        contentDescription = media.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        alpha = 0.55f
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isAudio) Icons.Default.MusicNote else Icons.Default.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "${formatDurationMs(range.start.toLong())}  →  ${formatDurationMs(range.endInclusive.toLong())}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ausschnitt: ${formatDurationMs((range.endInclusive - range.start).toLong())} von ${formatDurationMs(totalMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { onPreviewSeek(range.start.toLong()) },
                        modifier = Modifier.testTag("trim_preview_start")
                    ) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Ab Startpunkt anhören")
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // RangeSlider dock
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Start: ${formatDurationMs(range.start.toLong())}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Ende: ${formatDurationMs(range.endInclusive.toLong())}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    RangeSlider(
                        value = range,
                        onValueChange = { next ->
                            if (next.endInclusive - next.start >= 500f) {
                                range = next
                            }
                        },
                        valueRange = 0f..totalMs.toFloat(),
                        modifier = Modifier.testTag("trim_range_slider")
                    )
                    Text(
                        text = "Originaldatei bleibt unverändert — Ergebnis wird als neue _trim-Kopie abgelegt.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Fullscreen in-place Text/Markdown Editor (blocks all background swipe/edge gestures while open).
 */
@Composable
fun TextFullscreenEditor(
    file: MediaFileEntity,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var content by remember(file.id) { mutableStateOf(file.textPreview) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0B0E16)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("text_editor_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Abbrechen")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Direktbearbeitung · Gesten pausiert",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = { onSave(content) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("text_editor_save")
                ) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Speichern")
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("text_editor_field"),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color(0xFFF1F5F9)),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = Color(0xFF111624),
                    unfocusedContainerColor = Color(0xFF111624)
                ),
                shape = RoundedCornerShape(18.dp)
            )
        }
    }
}

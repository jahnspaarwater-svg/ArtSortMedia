package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.CropAspect
import com.example.data.EditFilter
import com.example.data.ImageBrushType
import com.example.data.ImageColorMath
import com.example.data.ImageEditOptions
import com.example.data.ImageExportFormat
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.ui.components.RadialPieNode
import com.example.ui.components.RadialPieRing
import com.example.ui.components.RadialPieTriggerPill
import com.example.ui.components.UniversalRadialPieMenuOverlay
import com.example.ui.components.twoFingerContextMenu
import com.example.data.NormalizedCropRect
import com.example.ui.components.ImageEditorStageMode
import com.example.ui.components.InteractiveImageEditorStage
import com.example.ui.components.RotationRulerDial
import com.example.ui.components.applyCoarseTransformBitmap
import com.example.ui.components.decodeOrientedBitmap
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

private val IMAGE_TEXT_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL,
    0xFFFFD166L,
    0xFFFF8A3DL,
    0xFF38BDF8L,
    0xFF34D399L,
    0xFFF472B6L
)

private val PAINT_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL, // Weiß
    0xFF111827L, // Schwarz
    0xFFEF4444L, // Rot
    0xFFFF7A2FL, // Orange
    0xFFFACC15L, // Gelb
    0xFF84CC16L, // Limette
    0xFF10B981L, // Smaragd
    0xFF06B6D4L, // Cyan
    0xFF3B82F6L, // Blau
    0xFFA855F7L, // Lila
    0xFFEC4899L, // Pink
    0xFF92400EL  // Braun
)

/**
 * Non-destructive Bild-Editor Pro (Bild Level 2 / 2s center hold or Explorer "Bearbeiten"):
 * - Intuitive Crop & Rotate: interactive corner/edge/interior crop handles, Rule-of-Thirds grid,
 *   2-finger twist + tactile fine-rotation dial (-45°..+45°) with auto-fit, ±90° rotate, Flip H/V, Aspect Presets
 * - Multi-Brush Painting: Pen, Marker, Neon Glow, Arrow, Rect, Circle, real layer Eraser, 12 swatches, size slider
 * - 9 Studio Color Filters + live Color Tuning (Brightness, Contrast, Saturation, Warmth)
 * - Radial Vignette + Watermark/Caption Overlay + JPG/PNG export format
 * - Full Undo/Redo stack + Hold-to-Compare Before/After button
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
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var opts by remember(image.id) { mutableStateOf(ImageEditOptions()) }
    val undoStack = remember(image.id) { mutableStateListOf<ImageEditOptions>() }
    val redoStack = remember(image.id) { mutableStateListOf<ImageEditOptions>() }
    // 0=Zuschnitt & Drehen, 1=Bemalen, 2=Filter, 3=Farbe, 4=Effekte, 5=Text
    var activeToolTab by remember(image.id) { mutableIntStateOf(0) }
    var compareOriginal by remember(image.id) { mutableStateOf(false) }
    var pieMenuAnchor by remember(image.id) { mutableStateOf<Offset?>(null) }

    // Paint tool state
    var activeBrush by remember(image.id) { mutableStateOf(ImageBrushType.PEN) }
    var brushColorHex by remember(image.id) { mutableLongStateOf(0xFFEF4444L) }
    var brushSizeNorm by remember(image.id) { mutableFloatStateOf(0.014f) }
    var brushAlpha by remember(image.id) { mutableFloatStateOf(1.0f) }

    // Snapshot saved at start of a continuous drag (crop/dial/slider) for clean single-step undo
    var pendingDragSnapshot by remember(image.id) { mutableStateOf<ImageEditOptions?>(null) }

    // Decode EXIF-oriented preview bitmap off the main thread
    var originalBitmap by remember(image.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(image.uriString) {
        originalBitmap = withContext(Dispatchers.IO) {
            decodeOrientedBitmap(context, image.uriString, maxEdgePx = 1600)
        }
    }

    val coarseBitmap = remember(originalBitmap, opts.rotation, opts.flipH, opts.flipV) {
        originalBitmap?.let { applyCoarseTransformBitmap(it, opts.rotation, opts.flipH, opts.flipV) }
    }
    val coarseAspect = remember(coarseBitmap) {
        coarseBitmap?.let { it.width.toFloat() / it.height.toFloat().coerceAtLeast(1f) } ?: 1f
    }

    fun pushUndo(snapshot: ImageEditOptions) {
        if (undoStack.lastOrNull() == snapshot) return
        undoStack.add(snapshot)
        if (undoStack.size > 40) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun commitEdit(next: ImageEditOptions) {
        if (next == opts) return
        pushUndo(opts)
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

    val stageMode = when (activeToolTab) {
        0 -> ImageEditorStageMode.CROP_ROTATE
        1 -> ImageEditorStageMode.PAINT
        else -> ImageEditorStageMode.VIEW
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("image_editor_pro"),
        color = Color(0xFF090B10)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val pieViewportW = constraints.maxWidth.toFloat()
            val pieViewportH = constraints.maxHeight.toFloat()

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
                    .padding(horizontal = 8.dp, vertical = 6.dp),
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

            // 2. INTERACTIVE WYSIWYG STAGE (CROP HANDLES + TWIST ROTATE + PAINT LAYER + COMPARE)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .twoFingerContextMenu(enabled = pieMenuAnchor == null) { anchor ->
                        pieMenuAnchor = anchor
                    }
            ) {
                InteractiveImageEditorStage(
                    originalBitmap = originalBitmap,
                    coarseBitmap = coarseBitmap,
                    opts = opts,
                    liveColorFilter = liveColorFilter,
                    stageMode = stageMode,
                    compareOriginal = compareOriginal,
                    activeBrush = activeBrush,
                    brushColorHex = brushColorHex,
                    brushSizeNorm = brushSizeNorm,
                    brushAlpha = brushAlpha,
                    onUpdateCropRectLive = { liveRect ->
                        if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                        opts = opts.copy(cropRect = liveRect)
                    },
                    onCommitCropRect = { finalRect ->
                        val base = pendingDragSnapshot ?: opts
                        pendingDragSnapshot = null
                        if (base.cropRect != finalRect) {
                            pushUndo(base)
                            opts = opts.copy(cropRect = finalRect)
                        }
                    },
                    onUpdateFineRotationLive = { liveDeg ->
                        if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                        opts = opts.copy(fineRotation = liveDeg)
                    },
                    onCommitFineRotation = { finalDeg ->
                        val base = pendingDragSnapshot ?: opts
                        pendingDragSnapshot = null
                        if (abs(base.fineRotation - finalDeg) > 0.05f) {
                            pushUndo(base)
                            opts = opts.copy(fineRotation = finalDeg)
                        }
                    },
                    onAddStroke = { stroke ->
                        commitEdit(opts.copy(strokes = opts.strokes + stroke))
                    },
                    modifier = Modifier.fillMaxSize()
                )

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
                } else {
                    val statusItems = buildList {
                        if (stageMode == ImageEditorStageMode.PAINT) add(activeBrush.label)
                        if (opts.cropAspect != CropAspect.FREE) add(opts.cropAspect.label)
                        else if (!opts.cropRect.isFull) add("Zuschnitt")
                        val totalDeg = opts.rotation + opts.fineRotation
                        if (abs(totalDeg) > 0.05f) {
                            add(
                                if (abs(opts.fineRotation) > 0.05f)
                                    String.format(Locale.US, "%.1f°", totalDeg)
                                else "${opts.rotation.toInt()}°"
                            )
                        }
                        if (opts.strokes.isNotEmpty()) add("${opts.strokes.size} Striche")
                        if (opts.filter != EditFilter.NONE) add(opts.filter.label)
                    }
                    if (statusItems.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.72f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = statusItems.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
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

                // Compact Radial Pie Menu Trigger Pill (bottom-end of stage; 2-Finger-Tap also opens it)
                RadialPieTriggerPill(
                    label = "Pi-Menü",
                    accent = Color(0xFF38BDF8),
                    testTagName = "image_editor_pie_btn",
                    onClick = { pieMenuAnchor = Offset.Zero },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                )
            }

            // 3. STUDIO PRO TOOL DOCK (6 TABS)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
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
                            Triple(0, "Drehen & Schnitt", Icons.Default.Crop),
                            Triple(1, "Bemalen", Icons.Default.Brush),
                            Triple(2, "Filter", Icons.Default.FilterBAndW),
                            Triple(3, "Farbe", Icons.Default.Brightness6),
                            Triple(4, "Effekte", Icons.Default.AutoAwesome),
                            Triple(5, "Text", Icons.Default.TextFields)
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
                        // TAB 0: INTUITIVE ROTATE & CROP (Fine Ruler Dial, ±90°, Flip H/V, Aspect Presets)
                        0 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                RotationRulerDial(
                                    degrees = opts.fineRotation,
                                    accent = accent,
                                    onDegreesChangeLive = { liveDeg ->
                                        if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                                        opts = opts.copy(fineRotation = liveDeg)
                                    },
                                    onDegreesCommit = { finalDeg ->
                                        val base = pendingDragSnapshot ?: opts
                                        pendingDragSnapshot = null
                                        if (abs(base.fineRotation - finalDeg) > 0.01f) {
                                            pushUndo(base)
                                            opts = opts.copy(fineRotation = finalDeg)
                                        } else {
                                            opts = opts.copy(fineRotation = finalDeg)
                                        }
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val nextRot = (opts.rotation - 90f + 360f) % 360f
                                            val nextAspect = 1f / coarseAspect.coerceAtLeast(0.05f)
                                            val nextCrop = opts.cropAspect.ratio?.let {
                                                NormalizedCropRect.centeredForAspect(nextAspect, it)
                                            } ?: NormalizedCropRect.FULL
                                            commitEdit(opts.copy(rotation = nextRot, cropRect = nextCrop))
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).testTag("image_rotate_left")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateLeft, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("-90°", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val nextRot = (opts.rotation + 90f) % 360f
                                            val nextAspect = 1f / coarseAspect.coerceAtLeast(0.05f)
                                            val nextCrop = opts.cropAspect.ratio?.let {
                                                NormalizedCropRect.centeredForAspect(nextAspect, it)
                                            } ?: NormalizedCropRect.FULL
                                            commitEdit(opts.copy(rotation = nextRot, cropRect = nextCrop))
                                        },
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
                                        label = { Text("H", style = MaterialTheme.typography.labelSmall) },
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
                                    CropAspect.entries.forEach { aspect ->
                                        val sel = opts.cropAspect == aspect
                                        Surface(
                                            onClick = {
                                                val nextCrop = if (aspect.ratio != null) {
                                                    NormalizedCropRect.centeredForAspect(coarseAspect, aspect.ratio)
                                                } else {
                                                    opts.cropRect
                                                }
                                                commitEdit(opts.copy(cropAspect = aspect, cropRect = nextCrop))
                                            },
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
                                    if (!opts.cropRect.isFull) {
                                        Surface(
                                            onClick = {
                                                commitEdit(
                                                    opts.copy(
                                                        cropAspect = CropAspect.FREE,
                                                        cropRect = NormalizedCropRect.FULL
                                                    )
                                                )
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFF2B1822),
                                            border = BorderStroke(1.dp, Color(0xFFF43F5E).copy(alpha = 0.55f)),
                                            modifier = Modifier.testTag("image_crop_reset_rect")
                                        ) {
                                            Text(
                                                text = "Vollbild",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFFDA4AF),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // TAB 1: BEMALEN (Pen, Marker, Neon, Arrow, Rect, Circle, Eraser + 12 Colors + Size)
                        1 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Brush mode chips
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ImageBrushType.entries.forEach { brush ->
                                        val sel = activeBrush == brush
                                        val icon = when (brush) {
                                            ImageBrushType.PEN -> Icons.Default.Edit
                                            ImageBrushType.MARKER -> Icons.Default.Draw
                                            ImageBrushType.NEON -> Icons.Default.Flare
                                            ImageBrushType.ARROW -> Icons.Default.ArrowOutward
                                            ImageBrushType.RECT -> Icons.Default.CheckBoxOutlineBlank
                                            ImageBrushType.CIRCLE -> Icons.Default.RadioButtonUnchecked
                                            ImageBrushType.ERASER -> Icons.Default.CleaningServices
                                        }
                                        Surface(
                                            onClick = { activeBrush = brush },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (sel) accent.copy(alpha = 0.24f) else Color(0xFF171E30),
                                            border = BorderStroke(
                                                width = if (sel) 1.5.dp else 1.dp,
                                                color = if (sel) accent else Color.White.copy(alpha = 0.10f)
                                            ),
                                            modifier = Modifier.testTag("image_brush_${brush.name.lowercase()}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    icon,
                                                    contentDescription = brush.label,
                                                    tint = if (sel) accent else Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = brush.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (sel) accent else Color.White
                                                )
                                            }
                                        }
                                    }

                                    if (opts.strokes.isNotEmpty()) {
                                        Surface(
                                            onClick = { commitEdit(opts.copy(strokes = emptyList())) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFF2B1822),
                                            border = BorderStroke(1.dp, Color(0xFFF43F5E).copy(alpha = 0.5f)),
                                            modifier = Modifier.testTag("image_paint_clear_all")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.DeleteSweep,
                                                    contentDescription = "Alle Zeichnungen löschen",
                                                    tint = Color(0xFFFDA4AF),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "Leeren",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFFFDA4AF)
                                                )
                                            }
                                        }
                                    }
                                }

                                // 12 Studio Color Swatches
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PAINT_COLOR_SWATCHES.forEachIndexed { idx, hex ->
                                        val sel = brushColorHex == hex && activeBrush != ImageBrushType.ERASER
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                                .border(
                                                    width = if (sel) 2.5.dp else 1.dp,
                                                    color = if (sel) accent else Color.White.copy(alpha = 0.28f),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    brushColorHex = hex
                                                    if (activeBrush == ImageBrushType.ERASER) {
                                                        activeBrush = ImageBrushType.PEN
                                                    }
                                                }
                                                .testTag("image_paint_color_$idx")
                                        )
                                    }
                                }

                                // Brush thickness slider with live preview dot
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(28.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val dotDp = (6f + ((brushSizeNorm - 0.005f) / 0.050f) * 18f).coerceIn(6f, 24f).dp
                                        Box(
                                            modifier = Modifier
                                                .size(dotDp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (activeBrush == ImageBrushType.ERASER) Color.White.copy(alpha = 0.85f)
                                                    else Color(brushColorHex).copy(alpha = brushAlpha)
                                                )
                                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                        )
                                    }
                                    Slider(
                                        value = brushSizeNorm,
                                        onValueChange = { brushSizeNorm = it },
                                        valueRange = 0.005f..0.055f,
                                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(28.dp)
                                            .testTag("image_brush_size_slider")
                                    )
                                    Text(
                                        text = "${(brushSizeNorm * 1000f).toInt()}px",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = accent,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.width(40.dp)
                                    )
                                }
                            }
                        }

                        // TAB 2: 9 STUDIO FILTERS
                        2 -> {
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

                        // TAB 3: COLOR GRADING (Helligkeit, Kontrast, Sättigung, Wärme)
                        3 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                ImageTuneSlider(
                                    label = "Helligkeit",
                                    valueText = "${(opts.brightness * 100).toInt()}%",
                                    value = opts.brightness,
                                    range = 0.4f..1.6f,
                                    accent = accent,
                                    onValueChange = {
                                        if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                                        opts = opts.copy(brightness = it)
                                    },
                                    onValueChangeFinished = {
                                        pendingDragSnapshot?.let { pushUndo(it) }
                                        pendingDragSnapshot = null
                                    }
                                )
                                ImageTuneSlider(
                                    label = "Kontrast",
                                    valueText = "${(opts.contrast * 100).toInt()}%",
                                    value = opts.contrast,
                                    range = 0.5f..1.6f,
                                    accent = accent,
                                    onValueChange = {
                                        if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                                        opts = opts.copy(contrast = it)
                                    },
                                    onValueChangeFinished = {
                                        pendingDragSnapshot?.let { pushUndo(it) }
                                        pendingDragSnapshot = null
                                    }
                                )
                                ImageTuneSlider(
                                    label = "Sättigung",
                                    valueText = "${(opts.saturation * 100).toInt()}%",
                                    value = opts.saturation,
                                    range = 0.0f..2.0f,
                                    accent = accent,
                                    onValueChange = {
                                        if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                                        opts = opts.copy(saturation = it)
                                    },
                                    onValueChangeFinished = {
                                        pendingDragSnapshot?.let { pushUndo(it) }
                                        pendingDragSnapshot = null
                                    }
                                )
                                ImageTuneSlider(
                                    label = "Wärme",
                                    valueText = "${(opts.warmth * 100).toInt()}",
                                    value = opts.warmth,
                                    range = -0.4f..0.4f,
                                    accent = accent,
                                    onValueChange = {
                                        if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                                        opts = opts.copy(warmth = it)
                                    },
                                    onValueChangeFinished = {
                                        pendingDragSnapshot?.let { pushUndo(it) }
                                        pendingDragSnapshot = null
                                    }
                                )
                            }
                        }

                        // TAB 4: EFFECTS (Vignette & Export Format JPG/PNG)
                        4 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                ImageTuneSlider(
                                    label = "Vignette",
                                    valueText = "${(opts.vignette * 100).toInt()}%",
                                    value = opts.vignette,
                                    range = 0f..1.0f,
                                    accent = accent,
                                    onValueChange = {
                                        if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                                        opts = opts.copy(vignette = it)
                                    },
                                    onValueChangeFinished = {
                                        pendingDragSnapshot?.let { pushUndo(it) }
                                        pendingDragSnapshot = null
                                    }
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
                                if (opts.exportFormat == ImageExportFormat.JPG) {
                                    ImageTuneSlider(
                                        label = "JPG-Qualität",
                                        valueText = "${opts.exportQuality}%",
                                        value = opts.exportQuality.toFloat(),
                                        range = 30f..100f,
                                        accent = accent,
                                        onValueChange = {
                                            if (pendingDragSnapshot == null) pendingDragSnapshot = opts
                                            opts = opts.copy(exportQuality = it.toInt())
                                        },
                                        onValueChangeFinished = {
                                            pendingDragSnapshot?.let { pushUndo(it) }
                                            pendingDragSnapshot = null
                                        }
                                    )
                                }
                            }
                        }

                        // TAB 5: WATERMARK / CAPTION TEXT OVERLAY
                        5 -> {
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

            pieMenuAnchor?.let { anchor ->
                val rings = remember(activeToolTab, activeBrush, compareOriginal, undoStack.size, isSaving) {
                    listOf(
                        RadialPieRing(
                            label = "Werkzeuge",
                            accentHex = 0xFF38BDF8L,
                            nodes = listOf(
                                RadialPieNode("crop", "Zuschnitt", Icons.Default.Crop, 0xFF38BDF8L, active = activeToolTab == 0),
                                RadialPieNode("pen", "Pinsel", Icons.Default.Draw, 0xFF34D399L, active = activeToolTab == 1 && activeBrush == ImageBrushType.PEN),
                                RadialPieNode("marker", "Marker", Icons.Default.Brush, 0xFFFBBF24L, active = activeToolTab == 1 && activeBrush == ImageBrushType.MARKER),
                                RadialPieNode("neon", "Neon", Icons.Default.Flare, 0xFFC084FCL, active = activeToolTab == 1 && activeBrush == ImageBrushType.NEON),
                                RadialPieNode("arrow", "Pfeil", Icons.Default.ArrowOutward, 0xFFF97316L, active = activeToolTab == 1 && activeBrush == ImageBrushType.ARROW),
                                RadialPieNode("eraser", "Radierer", Icons.Default.CleaningServices, 0xFFF87171L, active = activeToolTab == 1 && activeBrush == ImageBrushType.ERASER),
                                RadialPieNode("filter", "Filter", Icons.Default.FilterBAndW, 0xFFA78BFAL, active = activeToolTab == 2),
                                RadialPieNode("tune", "Farbe", Icons.Default.Brightness6, 0xFF2DD4BFL, active = activeToolTab == 3)
                            )
                        ),
                        RadialPieRing(
                            label = "Aktionen",
                            accentHex = 0xFF34D399L,
                            nodes = listOf(
                                RadialPieNode("rot90", "+90°", Icons.AutoMirrored.Filled.RotateRight, 0xFF38BDF8L),
                                RadialPieNode("flip_h", "Spiegeln H", Icons.Default.Flip, 0xFF2DD4BFL, active = opts.flipH),
                                RadialPieNode("flip_v", "Spiegeln V", Icons.AutoMirrored.Filled.RotateLeft, 0xFF60A5FAL, active = opts.flipV),
                                RadialPieNode("compare", "Original", Icons.Default.Compare, 0xFF10B981L, active = compareOriginal),
                                RadialPieNode("effects", "Effekte", Icons.Default.AutoAwesome, 0xFFC084FCL, active = activeToolTab == 4),
                                RadialPieNode("text", "Text", Icons.Default.TextFields, 0xFFFBBF24L, active = activeToolTab == 5),
                                RadialPieNode("undo", "Undo", Icons.AutoMirrored.Filled.Undo, 0xFF94A3B8L, enabled = undoStack.isNotEmpty()),
                                RadialPieNode("save", "Kopie", Icons.Default.Save, 0xFF34D399L, enabled = !isSaving)
                            )
                        )
                    )
                }
                UniversalRadialPieMenuOverlay(
                    anchorPx = anchor,
                    viewportWidthPx = pieViewportW,
                    viewportHeightPx = pieViewportH,
                    rings = rings,
                    initialRingIndex = 0,
                    titleHint = "2-Finger-Tipp • Bild-Editor Pi-Menü",
                    onSelectNode = { id ->
                        when (id) {
                            "crop" -> activeToolTab = 0
                            "pen" -> { activeToolTab = 1; activeBrush = ImageBrushType.PEN }
                            "marker" -> { activeToolTab = 1; activeBrush = ImageBrushType.MARKER }
                            "neon" -> { activeToolTab = 1; activeBrush = ImageBrushType.NEON }
                            "arrow" -> { activeToolTab = 1; activeBrush = ImageBrushType.ARROW }
                            "eraser" -> { activeToolTab = 1; activeBrush = ImageBrushType.ERASER }
                            "filter" -> activeToolTab = 2
                            "tune" -> activeToolTab = 3
                            "effects" -> activeToolTab = 4
                            "text" -> activeToolTab = 5
                            "rot90" -> commitEdit(opts.copy(rotation = (opts.rotation + 90f) % 360f))
                            "flip_h" -> commitEdit(opts.copy(flipH = !opts.flipH))
                            "flip_v" -> commitEdit(opts.copy(flipV = !opts.flipV))
                            "compare" -> compareOriginal = !compareOriginal
                            "undo" -> if (undoStack.isNotEmpty()) {
                                redoStack.add(opts)
                                opts = undoStack.removeAt(undoStack.lastIndex)
                            }
                            "save" -> if (!isSaving) onSaveCopy(opts)
                        }
                    },
                    onDismiss = { pieMenuAnchor = null }
                )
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

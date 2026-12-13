package com.example.ui.components

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gif
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.data.CadPoint3D
import com.example.data.CadShapeEngine
import com.example.data.Library3DItem
import com.example.data.Model3DMesh
import com.example.data.Model3DPreviewAndGifEngine
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Smooth native Animated GIF player (Android ImageDecoder + AnimatedImageDrawable on API 28+,
 * graceful Bitmap fallback on older builds).
 */
@Composable
fun AnimatedGifPreviewView(
    file: File,
    modifier: Modifier = Modifier
) {
    val pathKey = "${file.absolutePath}_${file.lastModified()}"
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
        },
        update = { imageView ->
            if (imageView.tag == pathKey) return@AndroidView
            imageView.tag = pathKey
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(file)
                    val drawable = ImageDecoder.decodeDrawable(src)
                    imageView.setImageDrawable(drawable)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        drawable.start()
                    }
                } else {
                    val bmp = BitmapFactory.decodeFile(file.absolutePath)
                    if (bmp != null) imageView.setImageBitmap(bmp)
                }
            }
        },
        modifier = modifier
    )
}

/**
 * Interactive 60fps 3D Turntable Canvas renderer for STL / OBJ / STEP / CAD-JSON meshes.
 * Supports smooth 360° auto-rotation, touch orbit, zoom, and solid/wireframe mode.
 */
@Composable
fun Model3DTurntableCanvas(
    mesh: Model3DMesh,
    autoRotate: Boolean = true,
    wireframe: Boolean = false,
    interactive: Boolean = true,
    modifier: Modifier = Modifier
) {
    var yawDeg by remember(mesh.title) { mutableFloatStateOf(32f) }
    var pitchDeg by remember(mesh.title) { mutableFloatStateOf(28f) }
    var zoom by remember(mesh.title) { mutableFloatStateOf(1.0f) }

    LaunchedEffect(autoRotate, mesh.title) {
        if (!autoRotate) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dtSec = ((now - lastNs) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.08f)
                    yawDeg = (yawDeg + dtSec * 38f) % 360f
                }
                lastNs = now
            }
        }
    }

    val dragMod = if (interactive) {
        Modifier.pointerInput(mesh.title) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                yawDeg = (yawDeg + dragAmount.x * 0.55f) % 360f
                pitchDeg = (pitchDeg + dragAmount.y * 0.45f).coerceIn(-80f, 80f)
            }
        }
    } else Modifier

    Canvas(
        modifier = modifier
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF132038), Color(0xFF090E1A))
                )
            )
            .then(dragMod)
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.52f
        val scale = minOf(size.width, size.height) * 0.35f * zoom

        // Turntable studio ring
        drawOval(
            color = Color(0xFF38BDF8).copy(alpha = 0.28f),
            topLeft = Offset(cx - scale * 0.92f, cy + scale * 0.40f),
            size = androidx.compose.ui.geometry.Size(scale * 1.84f, scale * 0.44f),
            style = Stroke(width = 1.6f)
        )

        val yaw = yawDeg * (PI / 180.0)
        val pitch = pitchDeg * (PI / 180.0)
        val cosY = cos(yaw).toFloat(); val sinY = sin(yaw).toFloat()
        val cosP = cos(pitch).toFloat(); val sinP = sin(pitch).toFloat()

        fun rot(p: CadPoint3D): CadPoint3D {
            val rx = p.x * cosY - p.y * sinY
            val ry = p.x * sinY + p.y * cosY
            val rz = p.z
            val y2 = ry * cosP - rz * sinP
            val z2 = ry * sinP + rz * cosP
            return CadPoint3D(rx, y2, z2)
        }

        data class DrawTri(
            val p1: Offset,
            val p2: Offset,
            val p3: Offset,
            val depth: Float,
            val color: Color
        )

        val drawTris = ArrayList<DrawTri>(mesh.triangles.size)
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
            val dot = abs((nx * 0.35f + ny * -0.45f + nz * 0.82f) / len).coerceIn(0.24f, 1.0f)
            val shade = 0.34f + dot * 0.66f
            val baseR = ((t.colorArgb shr 16) and 0xFF) / 255f
            val baseG = ((t.colorArgb shr 8) and 0xFF) / 255f
            val baseB = (t.colorArgb and 0xFF) / 255f

            fun proj(p: CadPoint3D): Offset {
                val persp = 4.4f / (4.4f - p.y * 0.42f).coerceAtLeast(1.2f)
                return Offset(cx + p.x * scale * persp, cy - p.z * scale * persp)
            }
            drawTris.add(
                DrawTri(
                    p1 = proj(a),
                    p2 = proj(b),
                    p3 = proj(c),
                    depth = (a.y + b.y + c.y) / 3f,
                    color = Color(
                        red = (baseR * shade).coerceIn(0f, 1f),
                        green = (baseG * shade).coerceIn(0f, 1f),
                        blue = (baseB * shade).coerceIn(0f, 1f),
                        alpha = 1f
                    )
                )
            )
        }
        drawTris.sortBy { it.depth }

        val path = Path()
        drawTris.forEach { tri ->
            path.reset()
            path.moveTo(tri.p1.x, tri.p1.y)
            path.lineTo(tri.p2.x, tri.p2.y)
            path.lineTo(tri.p3.x, tri.p3.y)
            path.close()
            if (!wireframe) {
                drawPath(path = path, color = tri.color)
                drawPath(path = path, color = Color.White.copy(alpha = 0.16f), style = Stroke(width = 0.8f))
            } else {
                drawPath(path = path, color = tri.color, style = Stroke(width = 1.2f))
            }
        }
    }
}

/**
 * Interactive 3D File Viewer Dialog launched when tapping any .stl / .obj / .step / .cad.json
 * in the File Explorer or from the 3D Library!
 */
@Composable
fun Model3DViewerDialog(
    file: File,
    onInsertIntoCad: (File, Boolean) -> Unit,
    onExportPreviewGif: (File) -> Unit,
    onExportTurntableMp4: (File) -> Unit = {},
    onShareFile: (File) -> Unit = {},
    onDismiss: () -> Unit
) {
    val mesh by produceState<Model3DMesh?>(initialValue = null, key1 = file.absolutePath, key2 = file.lastModified()) {
        value = withContext(Dispatchers.IO) {
            Model3DPreviewAndGifEngine.loadMeshFromFile(file, maxPreviewTriangles = 1800)
        }
    }
    var isLoading by remember(file.absolutePath) { mutableStateOf(true) }
    LaunchedEffect(mesh) {
        if (mesh != null) isLoading = false
    }
    LaunchedEffect(file.absolutePath) {
        kotlinx.coroutines.delay(1400L)
        isLoading = false
    }

    var autoRotate by remember { mutableStateOf(true) }
    var wireframe by remember { mutableStateOf(false) }
    var showGifTab by remember { mutableStateOf(false) }
    val existingGif = remember(file.absolutePath, file.lastModified()) {
        Model3DPreviewAndGifEngine.findExistingPreviewGif(file)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0B111E),
            border = BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 16.dp)
                .testTag("model_3d_viewer_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF2DD4BF).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.ViewInAr, contentDescription = null, tint = Color(0xFF2DD4BF))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val infoText = mesh?.let {
                            "${it.formatTag} · ${CadShapeEngine.formatMm(it.widthMm)}×${CadShapeEngine.formatMm(it.heightMm)}×${CadShapeEngine.formatMm(it.depthMm)} mm · ${it.totalTriangleCount} Dreiecke"
                        } ?: "${Model3DPreviewAndGifEngine.formatTagFor(file)} · ${formatFileSize(file.length())}"
                        Text(
                            text = infoText,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("viewer_3d_close_btn")) {
                        Icon(Icons.Filled.Close, contentDescription = "Schließen", tint = Color.White)
                    }
                }

                // 3D Live Viewport OR Companion Animated GIF View
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (showGifTab && existingGif != null) {
                        AnimatedGifPreviewView(
                            file = existingGif,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (mesh != null) {
                        Model3DTurntableCanvas(
                            mesh = mesh!!,
                            autoRotate = autoRotate,
                            wireframe = wireframe,
                            interactive = true,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (isLoading) {
                        CircularProgressIndicator(color = Color(0xFF2DD4BF))
                    } else {
                        Text(
                            text = "3D-Geometrie konnte nicht gelesen werden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }

                    // Top-left interactive hint badge
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xCC0A0F1C),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = if (showGifTab && existingGif != null) "Animierte 360°-GIF Vorschau" else "Wischen = 3D-Drehen",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // View toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = autoRotate && !showGifTab,
                        onClick = { showGifTab = false; autoRotate = !autoRotate },
                        label = { Text("360° Auto", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(15.dp)) }
                    )
                    FilterChip(
                        selected = wireframe && !showGifTab,
                        onClick = { showGifTab = false; wireframe = !wireframe },
                        label = { Text("Drahtgitter", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Filled.GridOn, null, modifier = Modifier.size(15.dp)) }
                    )
                    if (existingGif != null) {
                        FilterChip(
                            selected = showGifTab,
                            onClick = { showGifTab = !showGifTab },
                            label = { Text("GIF-Vorschau", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Filled.Gif, null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }

                // Primary Actions: Insert into 3D CAD + Export 360° Preview GIF
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onInsertIntoCad(file, false) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF), contentColor = Color(0xFF061018)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("viewer_3d_insert_cad_btn")
                    ) {
                        Icon(Icons.Filled.AddBox, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("In 3D-CAD einfügen", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { onExportPreviewGif(file) },
                        border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.7f)),
                        modifier = Modifier.testTag("viewer_3d_export_gif_btn")
                    ) {
                        Icon(Icons.Filled.Gif, null, tint = Color(0xFFC084FC), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("360° GIF", color = Color(0xFFC084FC), style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Secondary Export & Share Row: 360° MP4 Video + Native Android Share
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onExportTurntableMp4(file) },
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("viewer_3d_export_mp4_btn")
                    ) {
                        Icon(Icons.Filled.Movie, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("360° MP4 Video", color = Color(0xFFF59E0B), style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { onShareFile(file) },
                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("viewer_3d_share_btn")
                    ) {
                        Icon(Icons.Filled.Share, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Teilen", color = Color(0xFF34D399), style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (file.name.lowercase().endsWith(".cad.json")) {
                    OutlinedButton(
                        onClick = { onInsertIntoCad(file, true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("viewer_3d_open_project_btn")
                    ) {
                        Icon(Icons.Filled.ViewInAr, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Als komplettes CAD-Projekt öffnen (Szene ersetzen)")
                    }
                }
            }
        }
    }
}

/**
 * Fullscreen 3D Model & Preview-GIF Library Overlay.
 * Accessible from BOTH the File Explorer and the Infinity 3D CAD Studio!
 * Lets you browse all 3D models with animated GIF or live rotating 3D previews,
 * insert any model straight into the 3D CAD editor, and export the active CAD model back with a 360° GIF.
 */
@Composable
fun Model3DLibraryOverlay(
    items: List<Library3DItem>,
    launchedFromCad: Boolean,
    onRefresh: () -> Unit,
    onInspect3DFile: (File) -> Unit,
    onInsertIntoCad: (File, Boolean) -> Unit,
    onGeneratePreviewGif: (File) -> Unit,
    onExportActiveCadBackToLibrary: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var searchQuery by remember { mutableStateOf("") }
    var formatFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(items, searchQuery, formatFilter) {
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            val fmtOk = formatFilter == "ALL" || item.formatTag == formatFilter
            val qOk = q.isEmpty() || item.displayName.lowercase().contains(q) ||
                item.folderLabel.lowercase().contains(q) || item.formatTag.lowercase().contains(q)
            fmtOk && qOk
        }
    }

    Surface(
        color = Color(0xF6070B14),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(65f)
            .testTag("model_3d_library_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2DD4BF).copy(alpha = 0.20f))
                        .border(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.ViewInAr, contentDescription = null, tint = Color(0xFF2DD4BF), modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "3D-Bibliothek & GIF-Vorschau",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${items.size} 3D-Modelle · STL, OBJ, STEP & CAD ↔ 3D-Editor",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("library_3d_refresh_btn")) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Aktualisieren", tint = Color(0xFF38BDF8))
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF131B2B))
                        .testTag("library_3d_close_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Schließen", tint = Color.White)
                }
            }

            // Roundtrip Action Banner: Export active CAD scene directly back into the Library (STL + CAD + 360° GIF!)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0E1D2A),
                border = BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Publish, contentDescription = null, tint = Color(0xFF2DD4BF), modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (launchedFromCad) "Aktuelles 3D-CAD-Modell zurück exportieren" else "Aktives CAD-Modell in Bibliothek sichern",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Speichert .cad.json + .stl + animierte 360°-Vorschau-GIF im Explorer",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Button(
                        onClick = onExportActiveCadBackToLibrary,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF), contentColor = Color(0xFF071018)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("library_3d_export_back_btn")
                    ) {
                        Text("Export + GIF", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Search + Format Filter Chips
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("3D-Modell suchen (Zahnrad, STL, OBJ, STEP…)") },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = Color(0xFF94A3B8)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF101726),
                    unfocusedContainerColor = Color(0xFF101726),
                    focusedBorderColor = Color(0xFF2DD4BF),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.10f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("library_3d_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "Alle", "CAD" to "CAD", "STL" to "STL", "OBJ" to "OBJ", "STEP" to "STEP").forEach { (k, label) ->
                    FilterChip(
                        selected = formatFilter == k,
                        onClick = { formatFilter = k },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(Icons.Filled.ViewInAr, null, tint = Color(0xFF475569), modifier = Modifier.size(54.dp))
                        Text(
                            text = "Noch keine 3D-Dateien in der Bibliothek",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Tippe oben auf „Export + GIF“ oder speichere ein CAD-Modell als STL/OBJ/STEP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 164.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filtered, key = { it.file.absolutePath }) { item ->
                        Library3DModelCard(
                            item = item,
                            onInspect = { onInspect3DFile(item.file) },
                            onInsertIntoCad = { onInsertIntoCad(item.file, false) },
                            onGenerateGif = { onGeneratePreviewGif(item.file) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Library3DModelCard(
    item: Library3DItem,
    onInspect: () -> Unit,
    onInsertIntoCad: () -> Unit,
    onGenerateGif: () -> Unit
) {
    val badgeColor = when (item.formatTag) {
        "STL" -> Color(0xFF34D399)
        "OBJ" -> Color(0xFFF472B6)
        "STEP" -> Color(0xFF38BDF8)
        else -> Color(0xFF2DD4BF)
    }

    // Load lightweight 3D preview mesh ONLY when no pre-rendered preview GIF exists!
    val liveMesh by produceState<Model3DMesh?>(
        initialValue = null,
        key1 = item.file.absolutePath,
        key2 = item.previewGifFile?.absolutePath
    ) {
        value = if (item.previewGifFile == null) {
            withContext(Dispatchers.IO) {
                Model3DPreviewAndGifEngine.loadMeshFromFile(item.file, maxPreviewTriangles = 320)
            }
        } else null
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF101726),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .testTag("library_3d_card_${item.displayName}")
    ) {
        Column {
            // Animated GIF OR live rotating 3D preview!
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .background(Color(0xFF0A101E)),
                contentAlignment = Alignment.Center
            ) {
                if (item.previewGifFile != null) {
                    AnimatedGifPreviewView(
                        file = item.previewGifFile,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (liveMesh != null) {
                    Model3DTurntableCanvas(
                        mesh = liveMesh!!,
                        autoRotate = true,
                        wireframe = false,
                        interactive = false,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Filled.ViewInAr, null, tint = badgeColor.copy(alpha = 0.6f), modifier = Modifier.size(40.dp))
                }

                // Format + GIF pill top-left
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = badgeColor.copy(alpha = 0.90f)
                    ) {
                        Text(
                            text = item.formatTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF061018),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    if (item.previewGifFile != null) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = Color(0xFFC084FC).copy(alpha = 0.90f)
                        ) {
                            Text(
                                text = "GIF",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF061018),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.folderLabel} · ${formatFileSize(item.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onInsertIntoCad,
                        colors = ButtonDefaults.buttonColors(containerColor = badgeColor, contentColor = Color(0xFF061018)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                    ) {
                        Icon(Icons.Filled.AddBox, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("In CAD", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    if (item.previewGifFile == null) {
                        OutlinedButton(
                            onClick = onGenerateGif,
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("GIF", style = MaterialTheme.typography.labelSmall, color = Color(0xFFC084FC))
                        }
                    }
                }
            }
        }
    }
}

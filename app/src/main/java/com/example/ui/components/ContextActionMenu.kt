package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AppSettings
import com.example.data.CollectionWithCount
import com.example.data.FileMetadataEngine
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Data holder for the currently open Two-Finger-Touch ("Rechtsklick") Context Menu.
 * Supports operating on a single file OR a batch of multiple selected files at once.
 */
data class ActiveContextMenuRequest(
    val files: List<MediaFileEntity>,
    val anchorOffset: Offset = Offset.Zero
) {
    val file: MediaFileEntity get() = files.first()
    val selectionCount: Int get() = files.size
}

/**
 * Recognizes a crisp Two-Finger Tap ("Rechtsklick auf Touchscreen") AND hardware right-click
 * without interfering with single-finger taps, swipes, or two-finger pinch-to-zoom drags.
 *
 * How pinch-safety works:
 * - Observes pointer events in [PointerEventPass.Initial] without consuming single-finger drags.
 * - Triggers ONLY when exactly 2 pointers go down and lift within 420ms with < 28dp drift each.
 * - If fingers spread/pinch beyond 28dp, the gesture silently aborts so pinch-zoom works seamlessly!
 */
fun Modifier.twoFingerContextMenu(
    enabled: Boolean,
    onTrigger: (Offset) -> Unit
): Modifier = composed {
    val runtimeCfg = LocalStudioRuntimeConfig.current
    val curEnabled by rememberUpdatedState(enabled)
    val curTrigger by rememberUpdatedState(onTrigger)
    val curTapWindowMs by rememberUpdatedState(runtimeCfg.twoFingerTapWindowMs.toLong())
    val curHapticEnabled by rememberUpdatedState(runtimeCfg.hapticFeedbackEnabled)
    val haptic = LocalHapticFeedback.current
    val maxDriftPx = with(LocalDensity.current) { 28.dp.toPx() }

    pointerInput(Unit) {
        awaitPointerEventScope {
            val downPositions = mutableMapOf<PointerId, Offset>()
            var twoFingerActive = false
            var twoFingerStartMs = 0L
            var twoFingerMidpoint = Offset.Zero
            var aborted = false
            var secondaryDown = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (!curEnabled) {
                    downPositions.clear()
                    twoFingerActive = false
                    aborted = false
                    secondaryDown = false
                    continue
                }

                // 1. Hardware Mouse / Trackpad Right-Click (Secondary Button)
                if (event.buttons.isSecondaryPressed && !secondaryDown) {
                    secondaryDown = true
                    val pos = event.changes.firstOrNull()?.position ?: Offset.Zero
                    if (curHapticEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    curTrigger(pos)
                    event.changes.forEach { it.consume() }
                    continue
                } else if (!event.buttons.isSecondaryPressed) {
                    secondaryDown = false
                }

                val pressed = event.changes.filter { it.pressed }

                if (pressed.isEmpty()) {
                    // All fingers lifted — fire if it was a clean 2-finger tap!
                    if (twoFingerActive && !aborted) {
                        val elapsed = System.currentTimeMillis() - twoFingerStartMs
                        if (elapsed <= curTapWindowMs) {
                            if (curHapticEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            curTrigger(twoFingerMidpoint)
                        }
                    }
                    downPositions.clear()
                    twoFingerActive = false
                    aborted = false
                    continue
                }

                // Record initial positions of newly pressed pointers
                pressed.forEach { change ->
                    if (change.id !in downPositions) {
                        downPositions[change.id] = change.position
                    }
                }

                if (pressed.size == 2 && !twoFingerActive && !aborted) {
                    twoFingerActive = true
                    twoFingerStartMs = System.currentTimeMillis()
                    val p0 = pressed[0].position
                    val p1 = pressed[1].position
                    twoFingerMidpoint = Offset((p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)
                } else if (pressed.size > 2) {
                    aborted = true
                }

                if (twoFingerActive && !aborted) {
                    // Check drift of any tracked finger — if user is pinching/panning, abort cleanly
                    for (change in pressed) {
                        val origin = downPositions[change.id] ?: continue
                        val dist = hypot(change.position.x - origin.x, change.position.y - origin.y)
                        if (dist > maxDriftPx) {
                            aborted = true
                            break
                        }
                    }
                }
            }
        }
    }
}

/**
 * Anchored Obsidian Glass Two-Finger / Right-Click Drop-Down Context Menu.
 * Displays directly near the touch coordinates (clamped inside the viewport) with instant
 * Floating-Button assignment chips and rich file/folder/editor actions.
 */
@Composable
fun FileContextDropdownOverlay(
    request: ActiveContextMenuRequest?,
    settings: AppSettings,
    collections: List<CollectionWithCount>,
    assignedCollectionIds: Set<Long>,
    onDismiss: () -> Unit,
    onRenameFiles: (List<MediaFileEntity>) -> Unit,
    onEditMetadataTags: (List<MediaFileEntity>) -> Unit,
    onConfigureContextMenu: () -> Unit,
    onAssignCollection: (List<MediaFileEntity>, MediaCollectionEntity) -> Unit,
    onJumpToFolder: (MediaFileEntity) -> Unit,
    onOpenInEditor: (MediaFileEntity) -> Unit,
    onOpenLinkedNote: (MediaFileEntity) -> Unit,
    onInsertIntoStudio: (MediaFileEntity) -> Unit,
    onDuplicateFile: (MediaFileEntity) -> Unit,
    onToggleStar: (MediaFileEntity) -> Unit,
    onCopyNameOrPath: (MediaFileEntity, Boolean) -> Unit,
    onShareFile: (MediaFileEntity) -> Unit,
    onShowProperties: (MediaFileEntity) -> Unit,
    onDeleteOrTrash: (List<MediaFileEntity>) -> Unit,
    onConvertFiles: ((List<MediaFileEntity>) -> Unit)? = null
) {
    AnimatedVisibility(
        visible = request != null && request.files.isNotEmpty(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        val req = request ?: return@AnimatedVisibility
        if (req.files.isEmpty()) return@AnimatedVisibility
        val files = req.files
        val file = req.file
        val isMulti = files.size > 1
        val accent = MaterialTheme.colorScheme.primary
        val density = LocalDensity.current

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .testTag("two_finger_context_scrim")
        ) {
            val menuWidthDp = 296.dp
            val menuWidthPx = with(density) { menuWidthDp.toPx() }
            val activeRows = listOf(
                settings.ctxShowRename,
                settings.ctxShowMetadataTags,
                settings.ctxShowJumpToFolder,
                settings.ctxShowOpenInEditor,
                settings.ctxShowLinkedNote,
                settings.ctxShowInsertStudio,
                settings.ctxShowDuplicate,
                settings.ctxShowCopyInfo,
                settings.ctxShowShare,
                settings.ctxShowProperties,
                settings.ctxShowDelete
            ).count { it }
            val estHeightDp = (92 + activeRows * 52 + if (settings.ctxShowQuickAssignStrip) 68 else 0).coerceIn(170, 480).dp
            val estHeightPx = with(density) { estHeightDp.toPx() }
            val padPx = with(density) { 12.dp.toPx() }
            val topSafePx = with(density) { 44.dp.toPx() }
            val bottomSafePx = with(density) { 48.dp.toPx() }

            val maxX = (constraints.maxWidth - menuWidthPx - padPx).coerceAtLeast(padPx)
            val maxY = (constraints.maxHeight - estHeightPx - bottomSafePx).coerceAtLeast(topSafePx)

            val useCenter = req.anchorOffset == Offset.Zero
            val targetX = if (useCenter) {
                ((constraints.maxWidth - menuWidthPx) / 2f).coerceIn(padPx, maxX)
            } else {
                (req.anchorOffset.x - menuWidthPx / 2f).coerceIn(padPx, maxX)
            }
            val targetY = if (useCenter) {
                ((constraints.maxHeight - estHeightPx) / 2f).coerceIn(topSafePx, maxY)
            } else {
                (req.anchorOffset.y - 36f).coerceIn(topSafePx, maxY)
            }

            AnimatedVisibility(
                visible = true,
                enter = scaleIn(
                    initialScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, 0.1f)
                ) + fadeIn(),
                exit = scaleOut(targetScale = 0.92f) + fadeOut(),
                modifier = Modifier.offset { IntOffset(targetX.roundToInt(), targetY.roundToInt()) }
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF101624).copy(alpha = 0.97f),
                    border = BorderStroke(1.2.dp, accent.copy(alpha = 0.42f)),
                    modifier = Modifier
                        .width(menuWidthDp)
                        .heightIn(max = (maxHeight - 84.dp).coerceAtLeast(320.dp))
                        .shadow(22.dp, RoundedCornerShape(20.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("two_finger_context_menu")
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        // =====================================================
                        // HEADER: Preview + Filename + Folder + Star Toggle
                        // =====================================================
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF151E32))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val thumb = file.previewUriString ?: if (file.mediaType == MediaType.IMAGE) file.uriString else null
                            if (thumb != null) {
                                AsyncImage(
                                    model = Uri.parse(thumb),
                                    contentDescription = file.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(contextTypeTint(file.mediaType).copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = contextTypeIcon(file.mediaType),
                                        contentDescription = null,
                                        tint = contextTypeTint(file.mediaType),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isMulti) "${files.size} Dateien ausgewählt" else file.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val folderShort = File(file.folderPath).name.ifBlank { "Workspace" }
                                val metaLine = if (isMulti) {
                                    files.take(2).joinToString(", ") { it.name } +
                                        if (files.size > 2) " +${files.size - 2}" else ""
                                } else {
                                    buildList {
                                        add(file.mediaType.label)
                                        if (file.sizeBytes > 0L) add(formatCompactBytes(file.sizeBytes))
                                        if (file.metadataRating > 0) add("★${file.metadataRating}")
                                        add("📁 $folderShort")
                                    }.joinToString(" · ")
                                }
                                Text(
                                    text = metaLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!isMulti) {
                                IconButton(
                                    onClick = { onToggleStar(file) },
                                    modifier = Modifier.size(34.dp).testTag("ctx_menu_star_btn")
                                ) {
                                    Icon(
                                        imageVector = if (file.isStarred) Icons.Filled.Star else Icons.Filled.StarBorder,
                                        contentDescription = "Favorit",
                                        tint = if (file.isStarred) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    onConfigureContextMenu()
                                },
                                modifier = Modifier.size(34.dp).testTag("ctx_menu_customize_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Rechtsklickmenü anpassen",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Compact existing #tags preview strip (if file already has tags)
                        val existingTags = remember(file.tagsCsv, isMulti) {
                            if (isMulti) emptyList() else FileMetadataEngine.parseTagsCsv(file.tagsCsv)
                        }
                        if (existingTags.isNotEmpty() || (!isMulti && file.metadataNote.isNotBlank())) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF12192A))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (existingTags.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        existingTags.forEach { tag ->
                                            Surface(
                                                shape = RoundedCornerShape(99.dp),
                                                color = accent.copy(alpha = 0.16f),
                                                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f))
                                            ) {
                                                Text(
                                                    text = tag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (!isMulti && file.metadataNote.isNotBlank()) {
                                    Text(
                                        text = file.metadataNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFCBD5E1),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }

                        // =====================================================
                        // OPTIONAL: QUICK FLOATING-BUTTON ASSIGN STRIP
                        // =====================================================
                        if (settings.ctxShowQuickAssignStrip && collections.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.TouchApp,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (isMulti) {
                                            "Schnell zuordnen (${files.size} markiert)"
                                        } else {
                                            "Direkt zuordnen (Floating-Buttons)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF94A3B8),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    collections.forEach { item ->
                                        val col = item.collection
                                        val isAssigned = !isMulti && (col.id in assignedCollectionIds)
                                        val tint = Color(col.colorHex)
                                        Surface(
                                            onClick = {
                                                onAssignCollection(files, col)
                                                onDismiss()
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isAssigned) tint.copy(alpha = 0.28f) else Color(0xFF171F33),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isAssigned) tint else tint.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier.testTag("ctx_assign_${col.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (isAssigned) {
                                                    Icon(Icons.Filled.Check, null, tint = tint, modifier = Modifier.size(13.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                }
                                                Text(
                                                    text = col.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isAssigned) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isAssigned) Color.White else Color.White.copy(alpha = 0.88f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }

                        // =====================================================
                        // CORE MINIMAL ACTIONS (DEFAULT ON)
                        // =====================================================
                        if (settings.ctxShowRename) {
                            ContextMenuRow(
                                icon = Icons.Filled.DriveFileRenameOutline,
                                label = if (isMulti) "Mehrfach umbenennen (${files.size})…" else "Umbenennen…",
                                subtitle = if (isMulti) "Präfix, Suffix, Suchen/Ersetzen, Nummerierung" else "Schnell umbenennen & optional zuordnen",
                                tint = accent,
                                tag = "ctx_action_rename",
                                onClick = {
                                    onDismiss()
                                    onRenameFiles(files)
                                }
                            )
                        }

                        if (settings.ctxShowMetadataTags) {
                            ContextMenuRow(
                                icon = Icons.Filled.Tag,
                                label = if (isMulti) "Hashtags & Metadaten (${files.size})…" else "Hashtags & Metadaten…",
                                subtitle = if (isMulti) "#Tags, Notiz & Bewertung für alle speichern" else "#Tags, Infos & Bewertung in Datei speichern",
                                tint = Color(0xFF38BDF8),
                                tag = "ctx_action_metadata_tags",
                                onClick = {
                                    onDismiss()
                                    onEditMetadataTags(files)
                                }
                            )
                        }

                        if (settings.ctxShowConvert && onConvertFiles != null) {
                            ContextMenuRow(
                                icon = Icons.Filled.SwapHoriz,
                                label = if (isMulti) "Umwandeln (${files.size} Dateien)…" else "Umwandeln (Datei → Datei)…",
                                subtitle = "WebP, PDF, GIF, Audio, SVG, STL/OBJ & Smart-Pipelines",
                                tint = Color(0xFF38BDF8),
                                tag = "ctx_action_convert",
                                onClick = {
                                    onDismiss()
                                    onConvertFiles(files)
                                }
                            )
                        }

                        // =====================================================
                        // OPTIONAL POWER ACTIONS (OPT-IN IN SETTINGS)
                        // =====================================================
                        val hasMiddleGroup = settings.ctxShowJumpToFolder || settings.ctxShowOpenInEditor ||
                            (settings.ctxShowLinkedNote && !isMulti && file.mediaType != MediaType.TEXT) ||
                            settings.ctxShowInsertStudio
                        if (hasMiddleGroup && (settings.ctxShowRename || settings.ctxShowMetadataTags)) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }

                        if (settings.ctxShowJumpToFolder) {
                            ContextMenuRow(
                                icon = Icons.Filled.FolderOpen,
                                label = "Im Ordner anzeigen",
                                subtitle = "Direkt in „${File(file.folderPath).name.ifBlank { "Workspace" }}“ springen",
                                tint = Color(0xFF38BDF8),
                                tag = "ctx_action_open_folder",
                                onClick = {
                                    onDismiss()
                                    onJumpToFolder(file)
                                }
                            )
                        }
                        if (settings.ctxShowOpenInEditor && !isMulti) {
                            ContextMenuRow(
                                icon = Icons.Filled.Edit,
                                label = when (file.mediaType) {
                                    MediaType.IMAGE -> "Im Bild-Editor Pro öffnen"
                                    MediaType.VIDEO -> "Im Video-Schnitt-Studio öffnen"
                                    MediaType.AUDIO -> "Im Audio-Schnitt-Studio öffnen"
                                    MediaType.TEXT -> "Im Markdown-Workspace öffnen"
                                },
                                tint = Color(0xFF34D399),
                                tag = "ctx_action_open_editor",
                                onClick = {
                                    onDismiss()
                                    onOpenInEditor(file)
                                }
                            )
                        }
                        if (settings.ctxShowLinkedNote && !isMulti && file.mediaType != MediaType.TEXT) {
                            ContextMenuRow(
                                icon = Icons.Filled.NoteAdd,
                                label = "Gedanken-Notiz verknüpfen (.md)",
                                subtitle = "Notiz zu dieser Datei erstellen/öffnen",
                                tint = Color(0xFFFBBF24),
                                tag = "ctx_action_linked_note",
                                onClick = {
                                    onDismiss()
                                    onOpenLinkedNote(file)
                                }
                            )
                        }
                        if (settings.ctxShowInsertStudio && !isMulti) {
                            ContextMenuRow(
                                icon = Icons.Filled.Layers,
                                label = "In Multi-Spur-Studio einfügen",
                                subtitle = "Automatisch auf passende Spur legen",
                                tint = Color(0xFFA78BFA),
                                tag = "ctx_action_insert_studio",
                                onClick = {
                                    onDismiss()
                                    onInsertIntoStudio(file)
                                }
                            )
                        }

                        val hasUtilityGroup = settings.ctxShowDuplicate || settings.ctxShowCopyInfo ||
                            settings.ctxShowShare || settings.ctxShowProperties
                        if (hasUtilityGroup) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }

                        if (settings.ctxShowDuplicate && !isMulti) {
                            ContextMenuRow(
                                icon = Icons.Filled.FileCopy,
                                label = "Duplizieren (Kopie erstellen)",
                                tint = Color.White.copy(alpha = 0.85f),
                                tag = "ctx_action_duplicate",
                                onClick = {
                                    onDismiss()
                                    onDuplicateFile(file)
                                }
                            )
                        }
                        if (settings.ctxShowCopyInfo) {
                            ContextMenuRow(
                                icon = Icons.Filled.ContentCopy,
                                label = "Dateiname & Pfad kopieren",
                                tint = Color.White.copy(alpha = 0.85f),
                                tag = "ctx_action_copy_path",
                                onClick = {
                                    onDismiss()
                                    onCopyNameOrPath(file, true)
                                }
                            )
                        }
                        if (settings.ctxShowShare && !isMulti) {
                            ContextMenuRow(
                                icon = Icons.Filled.Share,
                                label = "Teilen…",
                                tint = Color.White.copy(alpha = 0.85f),
                                tag = "ctx_action_share",
                                onClick = {
                                    onDismiss()
                                    onShareFile(file)
                                }
                            )
                        }
                        if (settings.ctxShowProperties && !isMulti) {
                            ContextMenuRow(
                                icon = Icons.Filled.Info,
                                label = "Eigenschaften & Prüfsummen",
                                tint = Color.White.copy(alpha = 0.85f),
                                tag = "ctx_action_properties",
                                onClick = {
                                    onDismiss()
                                    onShowProperties(file)
                                }
                            )
                        }

                        if (settings.ctxShowDelete) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            ContextMenuRow(
                                icon = Icons.Filled.Delete,
                                label = if (isMulti) "${files.size} Dateien in Papierkorb / Entfernen" else "In Papierkorb / Entfernen",
                                tint = Color(0xFFF87171),
                                tag = "ctx_action_delete",
                                onClick = {
                                    onDismiss()
                                    onDeleteOrTrash(files)
                                }
                            )
                        }

                        // Fallback if user toggled EVERY single option off
                        if (activeRows == 0 && !settings.ctxShowQuickAssignStrip) {
                            ContextMenuRow(
                                icon = Icons.Filled.Settings,
                                label = "Menü-Einträge in Einstellungen aktivieren…",
                                tint = accent,
                                tag = "ctx_action_empty_configure",
                                onClick = {
                                    onDismiss()
                                    onConfigureContextMenu()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (tint == Color(0xFFF87171)) tint else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Ultra-fast "Schnell umbenennen & zuordnen" dialog designed for pre-sort workflows:
 * - Preserves file extension automatically (.jpg, .mp4, .wav, .md)
 * - Pre-selects the full stem so typing immediately replaces cryptic camera names (e.g. IMG_8492)
 * - 1-tap smart token chips (+ Datum, + Uhrzeit, + Ordner, + Zuletzt genutzt)
 * - 1-tap "Umbenennen & sofort zuordnen" Floating-Button chips right below!
 */
@Composable
fun QuickRenameAndAssignDialog(
    file: MediaFileEntity,
    collections: List<CollectionWithCount>,
    recentPrefixes: List<String>,
    onConfirmRenameOnly: (newFullName: String) -> Unit,
    onConfirmRenameAndAssign: (newFullName: String, target: MediaCollectionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val hasExt = file.name.contains('.') && !file.name.startsWith('.')
    val ext = remember(file.name) { if (hasExt) "." + file.name.substringAfterLast('.') else "" }
    val initialStem = remember(file.name) { if (hasExt) file.name.substringBeforeLast('.') else file.name }

    var stemField by remember(file.id, file.name) {
        mutableStateOf(
            TextFieldValue(
                text = initialStem,
                selection = TextRange(0, initialStem.length)
            )
        )
    }

    val cleanStem = stemField.text.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val finalName = if (cleanStem.isNotEmpty()) "$cleanStem$ext" else file.name

    fun prependToken(token: String) {
        val current = stemField.text.trim()
        val updated = if (current.isEmpty()) token else "${token}_$current"
        stemField = TextFieldValue(updated, TextRange(updated.length))
    }

    fun appendToken(token: String) {
        val current = stemField.text.trim()
        val updated = if (current.isEmpty()) token else "${current}_$token"
        stemField = TextFieldValue(updated, TextRange(updated.length))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.DriveFileRenameOutline, null, tint = accent)
                Text("Schnell umbenennen", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = stemField,
                    onValueChange = { stemField = it },
                    label = { Text("Neuer Dateiname") },
                    suffix = if (ext.isNotEmpty()) {
                        { Text(ext, fontFamily = JetBrainsMonoFamily, color = accent) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_rename_input")
                )

                // 1-Tap Quick Building Blocks
                val dateStamp = remember { SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(Date()) }
                val timeStamp = remember { SimpleDateFormat("HH-mm", Locale.GERMANY).format(Date()) }
                val folderToken = remember(file.folderPath) {
                    File(file.folderPath).name.take(16).ifBlank { "Idee" }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickTokenChip("+ Datum") { prependToken(dateStamp) }
                    QuickTokenChip("+ Uhrzeit") { appendToken(timeStamp) }
                    QuickTokenChip("+ $folderToken") { prependToken(folderToken) }
                    QuickTokenChip("Leeren") { stemField = TextFieldValue("", TextRange.Zero) }
                    recentPrefixes.take(4).forEach { prev ->
                        QuickTokenChip("↺ $prev") { prependToken(prev) }
                    }
                }

                if (collections.isNotEmpty()) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Text(
                        text = "In 1 Tipp umbenennen & direkt zuordnen:",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        collections.forEach { item ->
                            val col = item.collection
                            val tint = Color(col.colorHex)
                            Surface(
                                onClick = {
                                    if (cleanStem.isNotEmpty()) {
                                        onConfirmRenameAndAssign(finalName, col)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = tint.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, tint.copy(alpha = 0.7f)),
                                modifier = Modifier.testTag("quick_rename_assign_${col.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(tint)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = col.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmRenameOnly(finalName) },
                enabled = cleanStem.isNotEmpty(),
                modifier = Modifier.testTag("quick_rename_confirm_btn")
            ) {
                Text("Umbenennen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@Composable
private fun QuickTokenChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF171F33),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.88f),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

private fun contextTypeIcon(type: MediaType): ImageVector = when (type) {
    MediaType.IMAGE -> Icons.Filled.Image
    MediaType.VIDEO -> Icons.Filled.Videocam
    MediaType.AUDIO -> Icons.Filled.AudioFile
    MediaType.TEXT -> Icons.Filled.Description
}

private fun contextTypeTint(type: MediaType): Color = when (type) {
    MediaType.IMAGE -> Color(0xFF38BDF8)
    MediaType.VIDEO -> Color(0xFFA78BFA)
    MediaType.AUDIO -> Color(0xFF34D399)
    MediaType.TEXT -> Color(0xFFFBBF24)
}

private fun formatCompactBytes(bytes: Long): String = when {
    bytes >= 1_000_000L -> String.format("%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> String.format("%.0f KB", bytes / 1_000.0)
    else -> "$bytes B"
}

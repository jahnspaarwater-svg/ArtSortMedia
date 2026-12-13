package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.data.AssignmentAction
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.MediaType
import com.example.media.SwipeDeckPreDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Visual transfer behavior during 0.5s touch-drag onto Floating Playlist / Folder buttons:
 * - COPY_OVERLAY: Original media stays in place on stage; a semi-transparent floating preview card
 *   follows the finger and drops smoothly into the chosen Floating Button.
 * - MOVE_DIRECT: No separate overlay copy; the actual fullscreen photo/video shrinks and moves
 *   directly into the target Floating Button, exposing the dark stage background until the move
 *   completes and the viewer switches to the next photo/video.
 */
enum class MediaDragTransferMode {
    COPY_OVERLAY,
    MOVE_DIRECT
}

enum class MediaDragPhase {
    IDLE,
    ARMED,          // 0.5s hold reached -> ready to drag immediately when finger moves
    DRAGGING,       // Finger actively dragging medium toward Floating Buttons
    FALLING_INTO,   // Dropped onto a Floating Button -> flying & shrinking into button center
    SPRINGING_BACK, // Released outside targets -> snapping back cleanly
    COMMITTING_MOVE // Move finished falling -> dark stage holds briefly while advancing to next item
}

/**
 * Ultra-lightweight, zero-bitmap-allocation coordinator for dragging images & videos
 * from the fullscreen stage onto Floating Playlist / Folder Buttons.
 */
@Stable
class MediaDragToFloatingController {
    var phase by mutableStateOf(MediaDragPhase.IDLE)
        private set

    var draggedMedium by mutableStateOf<MediaFileEntity?>(null)
        private set

    /** Global user preference toggle: false = Kopieren (Overlay), true = Verschieben (Direkt). */
    var defaultMoveMode by mutableStateOf(false)

    /** Active effective transfer mode (auto-adapts if hovering a MOVE-configured button!). */
    var activeTransferMode by mutableStateOf(MediaDragTransferMode.COPY_OVERLAY)
        private set

    /** True when the active drag was started from the transparent Song-Info strip above the player. */
    var dragSourceIsPlayerStrip by mutableStateOf(false)
        private set

    /** Root-window pointer coordinates while dragging or animating. */
    var pointerRootPos by mutableStateOf(Offset.Zero)
        private set

    /** Root-window anchor where the drag started (used for direct-move translation deltas). */
    var dragStartRootPos by mutableStateOf(Offset.Zero)
        private set

    /** Root-window center of the media stage (used for smooth direct-move flying into target). */
    var stageCenterRootPos by mutableStateOf(Offset.Zero)
        private set

    /** Currently hovered Floating Button collection ID (null if none in magnetic range). */
    var hoveredCollectionId by mutableStateOf<Long?>(null)
        private set

    /** Recently landed Floating Button ID + nonce so the target button plays a celebratory bounce. */
    var lastDroppedCollectionId by mutableStateOf<Long?>(null)
        private set
    var dropSuccessNonce by mutableLongStateOf(0L)
        private set

    /** Animated normalized drop/spring values (driven by a single lightweight coroutine). */
    var animCurrentPos by mutableStateOf(Offset.Zero)
        private set
    var animScale by mutableFloatStateOf(1f)
        private set
    var animAlpha by mutableFloatStateOf(1f)
        private set
    var animCornerFraction by mutableFloatStateOf(0f)
        private set

    /** Registered screen-space bounding boxes of all visible Floating Playlist/Folder Buttons. */
    private val targetBounds = mutableStateMapOf<Long, Rect>()
    private val targetCollections = mutableMapOf<Long, MediaCollectionEntity>()
    private var activeAnimJob: Job? = null

    val isDragInteractionVisible: Boolean
        get() = phase == MediaDragPhase.DRAGGING ||
            phase == MediaDragPhase.FALLING_INTO ||
            phase == MediaDragPhase.SPRINGING_BACK

    val isStageDropHighlightActive: Boolean
        get() = phase == MediaDragPhase.ARMED ||
            phase == MediaDragPhase.DRAGGING ||
            phase == MediaDragPhase.FALLING_INTO

    /** True while the fullscreen stage itself should be hidden behind dark background for a Move drop. */
    fun isStageHiddenForMove(mediumId: Long?): Boolean {
        if (mediumId == null || draggedMedium?.id != mediumId) return false
        return activeTransferMode == MediaDragTransferMode.MOVE_DIRECT &&
            phase == MediaDragPhase.COMMITTING_MOVE
    }

    /** True when the actual stage media (not an overlay) is directly being moved/shrunk/fallen. */
    fun isDirectMoveControllingStage(mediumId: Long?): Boolean {
        if (mediumId == null || draggedMedium?.id != mediumId) return false
        return activeTransferMode == MediaDragTransferMode.MOVE_DIRECT &&
            (phase == MediaDragPhase.DRAGGING ||
                phase == MediaDragPhase.FALLING_INTO ||
                phase == MediaDragPhase.SPRINGING_BACK)
    }

    fun registerTarget(collection: MediaCollectionEntity, boundsInRoot: Rect) {
        targetBounds[collection.id] = boundsInRoot
        targetCollections[collection.id] = collection
    }

    fun unregisterTarget(collectionId: Long) {
        targetBounds.remove(collectionId)
        targetCollections.remove(collectionId)
    }

    fun hoveredCollection(): MediaCollectionEntity? =
        hoveredCollectionId?.let { targetCollections[it] }

    /** Called at exactly 0.5s (500ms) still hold on a medium or the above-player song strip. */
    fun armDrag(
        medium: MediaFileEntity,
        rootPos: Offset,
        stageCenter: Offset,
        fromPlayerStrip: Boolean = false
    ) {
        activeAnimJob?.cancel()
        draggedMedium = medium
        dragSourceIsPlayerStrip = fromPlayerStrip
        dragStartRootPos = rootPos
        pointerRootPos = rootPos
        stageCenterRootPos = stageCenter
        hoveredCollectionId = null
        activeTransferMode = if (defaultMoveMode) {
            MediaDragTransferMode.MOVE_DIRECT
        } else {
            MediaDragTransferMode.COPY_OVERLAY
        }
        animCurrentPos = if (fromPlayerStrip) rootPos else stageCenter
        animScale = 1f
        animAlpha = 1f
        animCornerFraction = 0f
        phase = MediaDragPhase.ARMED
    }

    /** Cancels armed state cleanly (e.g. user held all the way to 2.0s for Editor or lifted without moving). */
    fun cancelArmed() {
        if (phase == MediaDragPhase.ARMED) {
            phase = MediaDragPhase.IDLE
            draggedMedium = null
            dragSourceIsPlayerStrip = false
            hoveredCollectionId = null
        }
    }

    /** Transitions from ARMED into live DRAGGING as soon as the finger moves after 0.5s. */
    fun beginDragging(
        medium: MediaFileEntity,
        currentRootPos: Offset,
        stageCenter: Offset,
        magneticSlopPx: Float,
        fromPlayerStrip: Boolean = false
    ) {
        activeAnimJob?.cancel()
        draggedMedium = medium
        dragSourceIsPlayerStrip = dragSourceIsPlayerStrip || fromPlayerStrip
        stageCenterRootPos = stageCenter
        if (phase != MediaDragPhase.ARMED) {
            dragStartRootPos = currentRootPos
        }
        phase = MediaDragPhase.DRAGGING
        updateDrag(currentRootPos, magneticSlopPx)
    }

    /** Streams finger coordinates, updates magnetic hit-testing and smooth Move scale/offset. */
    fun updateDrag(rootPos: Offset, magneticSlopPx: Float) {
        if (phase != MediaDragPhase.DRAGGING) return
        pointerRootPos = rootPos

        val hitId = hitTestTarget(rootPos, magneticSlopPx)
        hoveredCollectionId = hitId

        // Smart Transfer Mode:
        // - If user enabled Move toggle -> MOVE_DIRECT
        // - If hovering a Floating Button explicitly configured as MOVE -> MOVE_DIRECT
        // - Otherwise -> COPY_OVERLAY (transparent overlay copy!)
        val hitCol = hitId?.let { targetCollections[it] }
        activeTransferMode = when {
            defaultMoveMode -> MediaDragTransferMode.MOVE_DIRECT
            hitCol?.assignmentAction == AssignmentAction.MOVE -> MediaDragTransferMode.MOVE_DIRECT
            else -> MediaDragTransferMode.COPY_OVERLAY
        }

        if (activeTransferMode == MediaDragTransferMode.MOVE_DIRECT) {
            if (dragSourceIsPlayerStrip) {
                // Direct move from the above-player song strip: the song card itself leaves the strip under the finger
                animCurrentPos = rootPos
                animScale = if (hitId != null) 0.74f else 0.94f
                animAlpha = 0.96f
                animCornerFraction = 1f
            } else {
                val delta = rootPos - dragStartRootPos
                val dist = hypot(delta.x, delta.y)
                // Shrinks smoothly from 1.0 down to 0.30 as finger moves toward floating buttons,
                // and down to 0.24 when magnetically hovering a target button!
                val targetScale = if (hitId != null) {
                    0.24f
                } else {
                    (1f - (dist / 520f) * 0.68f).coerceIn(0.30f, 0.94f)
                }
                animScale = targetScale
                animCornerFraction = ((1f - targetScale) / 0.7f).coerceIn(0f, 1f)
                // Blend visual center smoothly toward pointer so the shrunken image/video rides right under the finger
                val followT = ((dist / 260f).coerceIn(0f, 1f))
                animCurrentPos = Offset(
                    x = stageCenterRootPos.x + (rootPos.x - stageCenterRootPos.x) * followT,
                    y = stageCenterRootPos.y + (rootPos.y - stageCenterRootPos.y) * followT
                )
                animAlpha = 1f
            }
        } else {
            // In COPY_OVERLAY mode, the stage stays full-size and the overlay card tracks pointerRootPos
            animCurrentPos = rootPos
            animScale = if (hitId != null) 0.78f else 1f
            animAlpha = if (hitId != null) 0.84f else 0.72f
            animCornerFraction = 1f
        }
    }

    /**
     * Completes drag on finger-up:
     * - Over target button: animates into button center (overlay copy OR direct shrinking medium),
     *   keeps dark background on Move until completed, then triggers commit callback!
     * - Outside targets: springs cleanly back to IDLE with zero side-effects.
     */
    fun finishDrag(
        scope: CoroutineScope,
        onCommitDrop: (medium: MediaFileEntity, target: MediaCollectionEntity, isMove: Boolean) -> Unit
    ) {
        if (phase != MediaDragPhase.DRAGGING) {
            cancelArmed()
            return
        }
        val medium = draggedMedium ?: run {
            resetImmediate()
            return
        }
        val targetId = hoveredCollectionId
        val targetCol = targetId?.let { targetCollections[it] }
        val targetRect = targetId?.let { targetBounds[it] }
        val mode = activeTransferMode

        activeAnimJob?.cancel()
        if (targetCol != null && targetRect != null) {
            val startPos = if (mode == MediaDragTransferMode.MOVE_DIRECT) animCurrentPos else pointerRootPos
            val startScale = animScale
            val startAlpha = animAlpha
            val endPos = targetRect.center
            phase = MediaDragPhase.FALLING_INTO

            activeAnimJob = scope.launch {
                val progress = Animatable(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
                ) {
                    val t = value
                    animCurrentPos = Offset(
                        x = startPos.x + (endPos.x - startPos.x) * t,
                        y = startPos.y + (endPos.y - startPos.y) * t
                    )
                    animScale = startScale + (0.08f - startScale) * t
                    animAlpha = startAlpha * (1f - t * 0.92f)
                    animCornerFraction = 1f
                }

                // Trigger bouncy pulse on the receiving Floating Button
                lastDroppedCollectionId = targetCol.id
                dropSuccessNonce = System.nanoTime()

                if (mode == MediaDragTransferMode.MOVE_DIRECT) {
                    // Keep the dark stage background visible while committing move & switching to next item!
                    phase = MediaDragPhase.COMMITTING_MOVE
                    animAlpha = 0f
                    onCommitDrop(medium, targetCol, true)
                    delay(110L)
                    resetImmediate()
                } else {
                    onCommitDrop(medium, targetCol, false)
                    resetImmediate()
                }
            }
        } else {
            // Released outside any Floating Button -> smooth spring-back
            val startPos = animCurrentPos
            val startScale = animScale
            val startAlpha = animAlpha
            val startCorner = animCornerFraction
            phase = MediaDragPhase.SPRINGING_BACK
            activeAnimJob = scope.launch {
                val progress = Animatable(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                ) {
                    val t = value
                    if (mode == MediaDragTransferMode.MOVE_DIRECT) {
                        animCurrentPos = Offset(
                            x = startPos.x + (stageCenterRootPos.x - startPos.x) * t,
                            y = startPos.y + (stageCenterRootPos.y - startPos.y) * t
                        )
                        animScale = startScale + (1f - startScale) * t
                        animCornerFraction = startCorner * (1f - t)
                        animAlpha = 1f
                    } else {
                        animScale = startScale * (1f - t * 0.35f)
                        animAlpha = startAlpha * (1f - t)
                    }
                }
                resetImmediate()
            }
        }
    }

    fun resetImmediate() {
        activeAnimJob?.cancel()
        phase = MediaDragPhase.IDLE
        draggedMedium = null
        dragSourceIsPlayerStrip = false
        hoveredCollectionId = null
        animScale = 1f
        animAlpha = 1f
        animCornerFraction = 0f
    }

    private fun hitTestTarget(rootPos: Offset, magneticSlopPx: Float): Long? {
        var bestId: Long? = null
        var bestDist = Float.MAX_VALUE
        targetBounds.forEach { (id, rect) ->
            val inflated = rect.inflate(magneticSlopPx)
            if (inflated.contains(rootPos)) {
                val d = hypot(rootPos.x - rect.center.x, rootPos.y - rect.center.y)
                if (d < bestDist) {
                    bestDist = d
                    bestId = id
                }
            }
        }
        return bestId
    }
}

@Composable
fun rememberMediaDragToFloatingController(): MediaDragToFloatingController =
    remember { MediaDragToFloatingController() }

/**
 * Fullscreen root overlay that renders:
 * 1. In COPY_OVERLAY mode: the semi-transparent floating preview card following the finger and
 *    falling cleanly into the selected Floating Button.
 * 2. A crisp, minimal top status pill showing whether the user is armed (0.5s), copying (Overlay),
 *    or moving (Direct), and which Floating Folder/Playlist is currently targeted.
 *
 * NOTE: In MOVE_DIRECT mode, NO separate overlay card is rendered here — the actual photo/video
 * inside ImageStageViewer / VideoStageViewer shrinks and flies directly into the button!
 */
@Composable
fun MediaDragToFloatingOverlay(
    controller: MediaDragToFloatingController,
    modifier: Modifier = Modifier
) {
    val phase = controller.phase
    val medium = controller.draggedMedium
    val hoveredCol = controller.hoveredCollection()
    val density = LocalDensity.current
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Floating drag card (in COPY_OVERLAY mode OR when moving the current song from the above-player strip)
        val isDirectMoveFromStrip = controller.dragSourceIsPlayerStrip &&
            controller.activeTransferMode == MediaDragTransferMode.MOVE_DIRECT
        val showCopyOverlayCard = medium != null &&
            (controller.activeTransferMode == MediaDragTransferMode.COPY_OVERLAY || controller.dragSourceIsPlayerStrip) &&
            (phase == MediaDragPhase.DRAGGING ||
                phase == MediaDragPhase.FALLING_INTO ||
                phase == MediaDragPhase.SPRINGING_BACK)

        if (showCopyOverlayCard && medium != null) {
            val cardWidthDp = 124.dp
            val cardHeightDp = 152.dp
            val cardWidthPx = with(density) { cardWidthDp.toPx() }
            val cardHeightPx = with(density) { cardHeightDp.toPx() }
            val pos = controller.animCurrentPos
            val borderColor = hoveredCol?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.primary
            val predecoded = remember(medium.uriString) {
                if (medium.mediaType == MediaType.IMAGE) {
                    SwipeDeckPreDecoder.getPredecoded(medium.uriString)
                } else null
            }

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = pos.x - cardWidthPx / 2f
                        translationY = pos.y - cardHeightPx / 2f
                        scaleX = controller.animScale
                        scaleY = controller.animScale
                        alpha = controller.animAlpha.coerceIn(0f, 1f)
                        shadowElevation = 20f
                        shape = RoundedCornerShape(18.dp)
                        clip = true
                    }
                    .size(cardWidthDp, cardHeightDp)
                    .background(Color(0xFF0C1220))
                    .border(2.dp, borderColor.copy(alpha = 0.92f), RoundedCornerShape(18.dp))
                    .testTag("media_drag_copy_overlay_card")
            ) {
                if (medium.mediaType == MediaType.TEXT) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0E1525))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = medium.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = borderColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = medium.textPreview.ifBlank { "Textnotiz" },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 13.sp),
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (medium.mediaType == MediaType.AUDIO) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        borderColor.copy(alpha = 0.34f),
                                        Color(0xFF0C1222),
                                        Color(0xFF070A12)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (medium.previewUriString != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(Uri.parse(medium.previewUriString))
                                    .size(Size(300, 360))
                                    .crossfade(false)
                                    .build(),
                                contentDescription = medium.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(borderColor.copy(alpha = 0.22f))
                                        .border(1.4.dp, borderColor.copy(alpha = 0.85f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        tint = borderColor,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Text(
                                    text = medium.name.substringBeforeLast('.'),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else if (predecoded != null) {
                    Image(
                        bitmap = predecoded,
                        contentDescription = medium.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val thumbUri = medium.previewUriString ?: medium.uriString
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(Uri.parse(thumbUri))
                            .size(Size(300, 360))
                            .crossfade(false)
                            .build(),
                        contentDescription = medium.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Subtle translucent glass tint so it reads immediately as an overlay copy
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    borderColor.copy(alpha = 0.16f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.62f)
                                )
                            )
                        )
                )

                // Video play emblem for video copies
                if (medium.mediaType == MediaType.VIDEO) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(1.2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Small copy/move badge at bottom of floating card
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isDirectMoveFromStrip) Icons.Filled.DriveFileMove else Icons.Filled.ContentCopy,
                        contentDescription = null,
                        tint = borderColor,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = hoveredCol?.name ?: if (isDirectMoveFromStrip) "Verschieben" else "Kopie",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2. Crisp top drag status banner (Armed at 0.5s or Active Drag)
        AnimatedVisibility(
            visible = phase == MediaDragPhase.ARMED || phase == MediaDragPhase.DRAGGING,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp)
        ) {
            val isMove = controller.activeTransferMode == MediaDragTransferMode.MOVE_DIRECT
            val accent = hoveredCol?.let { Color(it.colorHex) }
                ?: if (isMove) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary
            val labelText = when {
                phase == MediaDragPhase.ARMED ->
                    if (isMove) "Drag bereit (Verschieben) · Auf Ordner ziehen"
                    else "Drag bereit (Kopie) · Auf Floating-Button ziehen"
                hoveredCol != null && isMove -> "Loslassen → In „${hoveredCol.name}“ verschieben"
                hoveredCol != null -> "Loslassen → Kopie in „${hoveredCol.name}“"
                isMove -> "Verschieben · Auf Floating-Button ziehen"
                else -> "Kopie-Overlay · Auf Floating-Button ziehen"
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF0A0F1D).copy(alpha = 0.90f),
                border = BorderStroke(1.3.dp, accent.copy(alpha = 0.85f)),
                shadowElevation = 10.dp,
                modifier = Modifier.testTag("media_drag_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when {
                            phase == MediaDragPhase.ARMED -> Icons.Filled.TouchApp
                            isMove -> Icons.Filled.DriveFileMove
                            hoveredCol != null -> Icons.Filled.FolderOpen
                            else -> Icons.Filled.ContentCopy
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

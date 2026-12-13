package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.AssignmentAction
import com.example.data.CollectionKind
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity

data class StudioIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

val StudioIconCatalog: List<StudioIconOption> = listOf(
    StudioIconOption("heart", "Favoriten", Icons.Filled.Favorite),
    StudioIconOption("star", "Stern", Icons.Filled.Star),
    StudioIconOption("playlist", "Playlist", Icons.AutoMirrored.Filled.QueueMusic),
    StudioIconOption("folder", "Ordner", Icons.Filled.Folder),
    StudioIconOption("music", "Musik", Icons.Filled.MusicNote),
    StudioIconOption("headphones", "Audio", Icons.Filled.Headphones),
    StudioIconOption("movie", "Video", Icons.Filled.Movie),
    StudioIconOption("photo", "Foto", Icons.Filled.Image),
    StudioIconOption("camera", "Kamera", Icons.Filled.CameraAlt),
    StudioIconOption("notes", "Notiz", Icons.Filled.Description),
    StudioIconOption("flame", "Hot", Icons.Filled.LocalFireDepartment),
    StudioIconOption("bolt", "Schnell", Icons.Filled.Bolt),
    StudioIconOption("sparkle", "Highlight", Icons.Filled.AutoAwesome),
    StudioIconOption("trophy", "Top", Icons.Filled.EmojiEvents),
    StudioIconOption("diamond", "Edel", Icons.Filled.Diamond),
    StudioIconOption("rocket", "Projekt", Icons.Filled.RocketLaunch),
    StudioIconOption("bookmark", "Merken", Icons.Filled.Bookmark),
    StudioIconOption("palette", "Design", Icons.Filled.Palette),
    StudioIconOption("mic", "Stimme", Icons.Filled.Mic),
    StudioIconOption("work", "Arbeit", Icons.Filled.Work),
    StudioIconOption("party", "Event", Icons.Filled.Celebration),
    StudioIconOption("night", "Nacht", Icons.Filled.Nightlight),
    StudioIconOption("globe", "Reise", Icons.Filled.Public),
    StudioIconOption("archive", "Archiv", Icons.Filled.Archive),
    StudioIconOption("tag", "Tag", Icons.Filled.Tag)
)

private val QuickEmojiBadges = listOf(
    "🔥", "⭐", "🎵", "🎬", "📸", "📝", "💎", "🚀",
    "❤️", "🎧", "🎨", "⚡", "🌙", "🏆", "📂", "✨"
)

private val QuickStudioColors = listOf(
    0xFFFF4D6DL, 0xFFFF8A3DL, 0xFFFBBF24L, 0xFF34D399L, 0xFF22D3EEL,
    0xFF60A5FAL, 0xFFA78BFAL, 0xFFF472B6L, 0xFFFB7185L, 0xFF2DD4BFL
)

const val ICON_PREFIX_IMAGE = "img:"
const val ICON_PREFIX_EMOJI = "emoji:"

fun isCustomImageIconKey(iconKey: String): Boolean = iconKey.startsWith(ICON_PREFIX_IMAGE)
fun customImageUriFromIconKey(iconKey: String): String? =
    if (isCustomImageIconKey(iconKey)) iconKey.removePrefix(ICON_PREFIX_IMAGE) else null

fun isEmojiIconKey(iconKey: String): Boolean = iconKey.startsWith(ICON_PREFIX_EMOJI)
fun emojiTextFromIconKey(iconKey: String): String = iconKey.removePrefix(ICON_PREFIX_EMOJI)

fun resolveStudioIcon(iconKey: String, kind: CollectionKind): ImageVector {
    return StudioIconCatalog.firstOrNull { it.key == iconKey }?.icon
        ?: if (kind == CollectionKind.PLAYLIST) Icons.AutoMirrored.Filled.QueueMusic else Icons.Filled.Folder
}

/**
 * Unified circular avatar for any Floating Button / Playlist / Ordner across the entire app:
 * renders custom cropped image/thumbnail (`img:...`), emoji/monogram (`emoji:...`), or vector icon!
 */
@Composable
fun CollectionBadgeAvatar(
    iconKey: String,
    kind: CollectionKind,
    accentColor: Color,
    isActive: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val imgUri = customImageUriFromIconKey(iconKey)
    val emoji = if (isEmojiIconKey(iconKey)) emojiTextFromIconKey(iconKey) else null

    val isMini = size <= 24.dp
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (isActive && imgUri == null) accentColor.copy(alpha = 0.92f)
                else Color(0xFF141A29).copy(alpha = 0.92f)
            )
            .border(
                width = when {
                    isMini -> 1.1.dp
                    isActive -> 2.4.dp
                    else -> 1.5.dp
                },
                color = if (isActive && !isMini) Color.White.copy(alpha = 0.90f) else accentColor.copy(alpha = 0.90f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            imgUri != null -> {
                AsyncImage(
                    model = Uri.parse(imgUri),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isActive && !isMini) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(accentColor.copy(alpha = 0.22f))
                    )
                }
            }
            emoji != null -> {
                Text(
                    text = emoji.take(2),
                    fontSize = (size.value * if (isMini) 0.50f else 0.44f).sp,
                    textAlign = TextAlign.Center,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            else -> {
                Icon(
                    imageVector = resolveStudioIcon(iconKey, kind),
                    contentDescription = contentDescription,
                    tint = if (isActive && !isMini) Color.White else accentColor,
                    modifier = Modifier.size((size.value * if (isMini) 0.60f else 0.48f).dp)
                )
            }
        }
    }
}

data class CustomIconCropSpec(
    val sourceUriString: String,
    val scale: Float = 1f,
    val panXFraction: Float = 0f,
    val panYFraction: Float = 0f
)

data class FloatingButtonDraft(
    val existingId: Long? = null,
    val name: String,
    val kind: CollectionKind,
    val colorHex: Long,
    val iconKey: String,
    val customImageCrop: CustomIconCropSpec? = null,
    val assignmentAction: AssignmentAction,
    val isPinnedFloating: Boolean
)

/**
 * Full Floating Button & Icon Creator Studio Dialog (Create OR Edit):
 * - Live interactive circular Floating Button preview with Aura & label
 * - 3 Icon Modes: 25 Vector Icons, Custom Image/Thumbnail with interactive Zoom+Pan circular cropper
 *   (from zero-permission Photo Picker OR directly from app's existing Photos/Video-Thumbnails), or Emoji/Kürzel
 * - Color Swatches + free Hue slider
 * - Kind (Playlist / Ordner) & Per-Button Ablage-Art
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingButtonDesignerDialog(
    initialCollection: MediaCollectionEntity? = null,
    mediaThumbnails: List<MediaFileEntity>,
    onDismiss: () -> Unit,
    onConfirm: (FloatingButtonDraft) -> Unit
) {
    val isEditing = initialCollection != null
    var name by remember(initialCollection?.id) { mutableStateOf(initialCollection?.name ?: "") }
    var kind by remember(initialCollection?.id) { mutableStateOf(initialCollection?.kind ?: CollectionKind.PLAYLIST) }
    var action by remember(initialCollection?.id) { mutableStateOf(initialCollection?.assignmentAction ?: AssignmentAction.UNSET) }
    var isPinned by remember(initialCollection?.id) { mutableStateOf(initialCollection?.isPinnedFloating ?: true) }
    var colorHex by remember(initialCollection?.id) { mutableLongStateOf(initialCollection?.colorHex ?: 0xFF22D3EEL) }

    val initialTab = remember(initialCollection?.id) {
        when {
            initialCollection == null -> 0
            isCustomImageIconKey(initialCollection.iconKey) -> 1
            isEmojiIconKey(initialCollection.iconKey) -> 2
            else -> 0
        }
    }
    var iconTab by remember(initialCollection?.id) { mutableIntStateOf(initialTab) }
    var selectedVectorKey by remember(initialCollection?.id) {
        mutableStateOf(
            if (initialCollection != null && !isCustomImageIconKey(initialCollection.iconKey) && !isEmojiIconKey(initialCollection.iconKey)) {
                initialCollection.iconKey
            } else "star"
        )
    }
    var selectedImageUri by remember(initialCollection?.id) {
        mutableStateOf(initialCollection?.iconKey?.let { customImageUriFromIconKey(it) })
    }
    var cropScale by remember(initialCollection?.id) { mutableFloatStateOf(1f) }
    var cropPanX by remember(initialCollection?.id) { mutableFloatStateOf(0f) }
    var cropPanY by remember(initialCollection?.id) { mutableFloatStateOf(0f) }
    var cropChanged by remember(initialCollection?.id) { mutableStateOf(false) }

    var emojiInput by remember(initialCollection?.id) {
        mutableStateOf(
            if (initialCollection != null && isEmojiIconKey(initialCollection.iconKey)) {
                emojiTextFromIconKey(initialCollection.iconKey)
            } else "🔥"
        )
    }

    val initialHue = remember(colorHex) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(Color(colorHex).toArgb(), hsv)
        hsv[0]
    }
    var hue by remember(initialCollection?.id) { mutableFloatStateOf(initialHue) }

    // Zero-permission Android Photo Picker for custom icon image!
    val pickIconPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri.toString()
            cropScale = 1f
            cropPanX = 0f
            cropPanY = 0f
            cropChanged = true
            iconTab = 1
        }
    }

    // Collect selectable visual media & thumbnails from the app's library
    val libraryThumbs = remember(mediaThumbnails) {
        mediaThumbnails.mapNotNull { m ->
            val u = when {
                !m.previewUriString.isNullOrBlank() -> m.previewUriString
                m.uriString.isNotBlank() && !m.uriString.endsWith(".clip") -> m.uriString
                else -> null
            }
            if (u != null) m to u else null
        }.take(24)
    }

    val accent = Color(colorHex)
    val previewIconKey = when (iconTab) {
        1 -> selectedImageUri?.let { "$ICON_PREFIX_IMAGE$it" } ?: selectedVectorKey
        2 -> "$ICON_PREFIX_EMOJI${emojiInput.ifBlank { "★" }.take(2)}"
        else -> selectedVectorKey
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .testTag("floating_button_designer_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF0E1320),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEditing) "Floating-Button bearbeiten" else "Neuer Floating-Button",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Symbol, Foto/Thumbnail oder Emoji + Farbe & Ablage-Art",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, "Schließen", tint = Color.White)
                    }
                }

                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Live Floating Button Preview Banner with Aura
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF080B13),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Live Circular Button + Aura + Badge
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                listOf(
                                                    accent.copy(alpha = 0.65f),
                                                    accent.copy(alpha = 0.22f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (iconTab == 1 && selectedImageUri != null) Color(0xFF141A29)
                                            else accent.copy(alpha = 0.90f)
                                        )
                                        .border(2.2.dp, Color.White.copy(alpha = 0.88f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (iconTab == 1 && selectedImageUri != null) {
                                        AsyncImage(
                                            model = Uri.parse(selectedImageUri),
                                            contentDescription = "Icon Vorschau",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    scaleX = cropScale
                                                    scaleY = cropScale
                                                    translationX = cropPanX * 58f
                                                    translationY = cropPanY * 58f
                                                }
                                        )
                                    } else if (iconTab == 2) {
                                        Text(
                                            text = emojiInput.ifBlank { "★" }.take(2),
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            imageVector = resolveStudioIcon(selectedVectorKey, kind),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF0B0E16),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 6.dp)
                                        .border(1.dp, accent, CircleShape)
                                ) {
                                    Text(
                                        text = "12",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Live-Vorschau",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = name.ifBlank { "Mein Button" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${kind.label} · ${action.shortLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Name input + Kind toggle
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Button- / Playlist-Name") },
                        placeholder = { Text("z. B. Beste Clips, Urlaub, Fokus…") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("designer_name_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CollectionKind.entries.forEach { k ->
                            FilterChip(
                                selected = kind == k,
                                onClick = { kind = k },
                                label = { Text(k.label) }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text("Floating", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Switch(checked = isPinned, onCheckedChange = { isPinned = it })
                    }

                    // 3-Tab Icon Source Selector
                    Text(
                        text = "Icon-Studio",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            0 to "Symbole",
                            1 to "Foto / Thumb",
                            2 to "Emoji / Text"
                        ).forEach { (idx, lbl) ->
                            FilterChip(
                                selected = iconTab == idx,
                                onClick = { iconTab = idx },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("designer_icon_tab_$idx")
                            )
                        }
                    }

                    when (iconTab) {
                        // TAB 0: 25 Vector Icons Grid
                        0 -> {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StudioIconCatalog.forEach { opt ->
                                    val selected = selectedVectorKey == opt.key
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) accent.copy(alpha = 0.28f) else Color(0xFF151B2B))
                                            .border(
                                                width = if (selected) 2.dp else 1.dp,
                                                color = if (selected) accent else Color.White.copy(alpha = 0.12f),
                                                shape = CircleShape
                                            )
                                            .clickable { selectedVectorKey = opt.key }
                                            .testTag("designer_icon_${opt.key}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = opt.icon,
                                            contentDescription = opt.label,
                                            tint = if (selected) accent else Color.White.copy(alpha = 0.80f),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // TAB 1: Photo Picker + App Thumbnails + Interactive Circular Cropper
                        1 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        pickIconPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("designer_pick_gallery_btn")
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Eigenes Bild aus Galerie wählen")
                                }

                                if (libraryThumbs.isNotEmpty()) {
                                    Text(
                                        text = "Oder direkt aus deinen Bildern & Video-Thumbnails:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp)
                                    ) {
                                        items(libraryThumbs, key = { it.first.id }) { (media, uriStr) ->
                                            val isCur = selectedImageUri == uriStr
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .border(
                                                        width = if (isCur) 2.5.dp else 1.dp,
                                                        color = if (isCur) accent else Color.White.copy(alpha = 0.18f),
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                                    .clickable {
                                                        selectedImageUri = uriStr
                                                        cropScale = 1f
                                                        cropPanX = 0f
                                                        cropPanY = 0f
                                                        cropChanged = true
                                                    }
                                                    .testTag("designer_thumb_${media.id}")
                                            ) {
                                                AsyncImage(
                                                    model = Uri.parse(uriStr),
                                                    contentDescription = media.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (isCur) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(accent.copy(alpha = 0.35f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Interactive Circular Crop & Zoom Studio when an image is picked
                                if (selectedImageUri != null) {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = Color(0xFF090D16),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Filled.Crop, null, tint = accent, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "Ausschnitt verschieben & zoomen",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        cropScale = 1f
                                                        cropPanX = 0f
                                                        cropPanY = 0f
                                                        cropChanged = true
                                                    },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Filled.Refresh, "Zurücksetzen", tint = Color.White, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(136.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black)
                                                    .border(2.5.dp, accent, CircleShape)
                                                    .pointerInput(selectedImageUri) {
                                                        detectDragGestures { change, dragAmount ->
                                                            change.consume()
                                                            cropChanged = true
                                                            val limit = (0.5f * cropScale).coerceAtLeast(0.35f)
                                                            cropPanX = (cropPanX + dragAmount.x / 136f).coerceIn(-limit, limit)
                                                            cropPanY = (cropPanY + dragAmount.y / 136f).coerceIn(-limit, limit)
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AsyncImage(
                                                    model = Uri.parse(selectedImageUri),
                                                    contentDescription = "Ausschnitt",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .graphicsLayer {
                                                            scaleX = cropScale
                                                            scaleY = cropScale
                                                            translationX = cropPanX * 136f
                                                            translationY = cropPanY * 136f
                                                        }
                                                )
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Zoom", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Slider(
                                                    value = cropScale,
                                                    onValueChange = {
                                                        cropScale = it
                                                        cropChanged = true
                                                    },
                                                    valueRange = 1f..3f,
                                                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(horizontal = 8.dp)
                                                )
                                                Text(
                                                    text = String.format("%.1f×", cropScale),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // TAB 2: Emoji / Monogram Badge
                        2 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = emojiInput,
                                    onValueChange = { if (it.length <= 4) emojiInput = it },
                                    label = { Text("Eigenes Emoji oder 1–2 Buchstaben") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    QuickEmojiBadges.forEach { em ->
                                        val sel = emojiInput == em
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(if (sel) accent.copy(alpha = 0.28f) else Color(0xFF151B2B))
                                                .border(
                                                    width = if (sel) 2.dp else 1.dp,
                                                    color = if (sel) accent else Color.White.copy(alpha = 0.12f),
                                                    shape = CircleShape
                                                )
                                                .clickable { emojiInput = em },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(em, fontSize = 18.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Color Studio (Swatches + Hue Slider)
                    Text(
                        text = "Button- & Aura-Farbe",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickStudioColors.forEach { c ->
                            val isCur = (c and 0xFFFFFFL) == (colorHex and 0xFFFFFFL)
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(
                                        width = if (isCur) 2.5.dp else 1.dp,
                                        color = if (isCur) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        colorHex = c
                                        val hsv = FloatArray(3)
                                        AndroidColor.colorToHSV(Color(c).toArgb(), hsv)
                                        hue = hsv[0]
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isCur) Icon(Icons.Filled.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFCC00),
                                        Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF007AFF),
                                        Color(0xFFAF52DE), Color(0xFFFF2D55), Color(0xFFFF3B30)
                                    )
                                )
                            )
                    )
                    Slider(
                        value = hue,
                        onValueChange = {
                            hue = it
                            val argb = AndroidColor.HSVToColor(floatArrayOf(hue, 0.80f, 0.96f))
                            colorHex = argb.toLong() and 0xFFFFFFFFL
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                        modifier = Modifier.height(26.dp)
                    )

                    // Ablage-Art
                    Text(
                        text = "Ablage-Art beim Zuordnen",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssignmentAction.entries.forEach { a ->
                            FilterChip(
                                selected = action == a,
                                onClick = { action = a },
                                label = { Text(a.shortLabel, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Abbrechen") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val cleanName = name.trim()
                            if (cleanName.isNotEmpty()) {
                                val cropSpec = if (iconTab == 1 && selectedImageUri != null && (cropChanged || !isEditing)) {
                                    CustomIconCropSpec(
                                        sourceUriString = selectedImageUri!!,
                                        scale = cropScale,
                                        panXFraction = cropPanX,
                                        panYFraction = cropPanY
                                    )
                                } else null
                                onConfirm(
                                    FloatingButtonDraft(
                                        existingId = initialCollection?.id,
                                        name = cleanName,
                                        kind = kind,
                                        colorHex = colorHex,
                                        iconKey = previewIconKey,
                                        customImageCrop = cropSpec,
                                        assignmentAction = action,
                                        isPinnedFloating = isPinned
                                    )
                                )
                            }
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.testTag("designer_save_btn")
                    ) {
                        Icon(Icons.Filled.Check, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isEditing) "Änderungen speichern" else "Button anlegen")
                    }
                }
            }
        }
    }
}

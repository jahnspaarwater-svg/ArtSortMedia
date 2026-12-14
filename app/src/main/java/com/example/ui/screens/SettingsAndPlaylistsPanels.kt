package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MenuOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppSettings
import com.example.data.AssignmentAction
import com.example.data.CaptureButtonPreset
import com.example.data.CapturePresetAction
import com.example.data.CapturePresetCodec
import com.example.data.CollectionKind
import com.example.data.CollectionWithCount
import com.example.data.DuplicatePolicy
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.SettingsAnchor
import com.example.data.WorkspaceSettingsPreset
import com.example.ui.components.CapturePresetDesignerDialog
import com.example.ui.components.CollectionBadgeAvatar
import com.example.ui.components.ExpandableSettingsCard
import com.example.ui.components.FloatingButtonDesignerDialog
import com.example.ui.components.FloatingButtonDraft
import com.example.ui.components.PlaylistToCopiesDialog
import com.example.ui.components.PlaylistToCopiesOptions
import com.example.ui.components.SettingsCategoryChipBar
import com.example.ui.components.SettingsCategoryTab
import com.example.ui.components.SettingsSubGroupLabel
import com.example.ui.components.StudioAtmosphereBackdrop
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.StudioToggleRow
import com.example.ui.components.captureActionIcon
import com.example.ui.components.capturePresetDetailLine
import com.example.ui.components.collectionIcon
import com.example.ui.components.studioSwipeDownToClose
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Searchable Categorized Settings Screen with Free Accent Color Picker (NO Light Theme per user decision!),
 * SettingsAnchor deep-linking (from 2s contextual holds), and JSON Profile Export/Import.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    anchor: SettingsAnchor,
    linkedDeviceFolderCount: Int = 0,
    permissionRefreshKey: Int = 0,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onOpenPlaylistManager: () -> Unit,
    onResetFloatingPositions: () -> Unit,
    onRunGlobalAutoRepair: () -> Unit,
    onExportProfileJson: () -> Unit,
    onImportProfileJson: () -> Unit,
    onLinkDeviceFolder: () -> Unit = {},
    onRequestMicPermission: () -> Unit = {},
    onRequestCameraPermission: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onRequestAllPermissions: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var proMode by remember(anchor) {
        mutableStateOf(
            anchor in setOf(
                SettingsAnchor.CAPTURE_HUB,
                SettingsAnchor.CONTEXT_MENU,
                SettingsAnchor.CONVERTER_CAD,
                SettingsAnchor.PERFORMANCE,
                SettingsAnchor.FILE_MANAGER
            )
        )
    }
    var proMode by remember(anchor) {
        mutableStateOf(
            anchor in setOf(
                SettingsAnchor.CAPTURE_HUB,
                SettingsAnchor.CONTEXT_MENU,
                SettingsAnchor.CONVERTER_CAD,
                SettingsAnchor.PERFORMANCE,
                SettingsAnchor.FILE_MANAGER
            )
        )
    }
    val allSectionKeys = remember {
        listOf(
            "sec_appearance",
            "sec_bars",
            "sec_playlists",
            "sec_capture_hub",
            "sec_audio",
            "sec_gestures",
            "sec_context_menu",
            "sec_converter_cad",
            "sec_performance",
            "sec_viewers",
            "sec_text",
            "sec_fm_profile",
            "permissions_center"
        )
    }
    var expandedSections by remember {
        mutableStateOf(
            when (anchor) {
                SettingsAnchor.TOP -> emptySet()
                SettingsAnchor.APPEARANCE -> setOf("sec_appearance")
                SettingsAnchor.PLAYER_BARS -> setOf("sec_bars")
                SettingsAnchor.PLAYLISTS -> setOf("sec_playlists")
                SettingsAnchor.CAPTURE_HUB -> setOf("sec_capture_hub")
                SettingsAnchor.GESTURES -> setOf("sec_gestures")
                SettingsAnchor.CONTEXT_MENU -> setOf("sec_context_menu")
                SettingsAnchor.CONVERTER_CAD -> setOf("sec_converter_cad")
                SettingsAnchor.PERFORMANCE -> setOf("sec_performance")
                SettingsAnchor.VIEWERS -> setOf("sec_viewers")
                SettingsAnchor.TEXT_OVERLAY -> setOf("sec_text")
                SettingsAnchor.FILE_MANAGER -> setOf("sec_fm_profile")
                SettingsAnchor.PERMISSIONS -> setOf("permissions_center")
            }
        )
    }
    val listState = rememberLazyListState()
    val q = search.trim().lowercase()

    fun matches(vararg keywords: String): Boolean =
        q.isEmpty() || keywords.any { it.lowercase().contains(q) }

    fun inCategory(vararg cats: String): Boolean =
        q.isNotEmpty() || selectedCategory == "ALL" || selectedCategory in cats

    fun isSectionExpanded(key: String): Boolean =
        q.isNotEmpty() || selectedCategory != "ALL" || key in expandedSections

    fun toggleSection(key: String) {
        expandedSections = if (key in expandedSections) expandedSections - key else expandedSections + key
    }

    val micGranted = remember(permissionRefreshKey) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val cameraGranted = remember(permissionRefreshKey) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val notifGranted = remember(permissionRefreshKey) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val grantedRuntimeCount = listOf(micGranted, cameraGranted, notifGranted).count { it }

    val ctxActiveCount = listOf(
        settings.ctxShowRename,
        settings.ctxShowMetadataTags,
        settings.ctxShowQuickAssignStrip,
        settings.ctxShowJumpToFolder,
        settings.ctxShowOpenInEditor,
        settings.ctxShowConvert,
        settings.ctxShowLinkedNote,
        settings.ctxShowInsertStudio,
        settings.ctxShowDuplicate,
        settings.ctxShowCopyInfo,
        settings.ctxShowShare,
        settings.ctxShowProperties,
        settings.ctxShowDelete
    ).count { it }

    val categoryTabs = remember(accent) {
        listOf(
            SettingsCategoryTab("ALL", "Übersicht", Icons.Default.GridView, accent),
            SettingsCategoryTab("DESIGN", "Design", Icons.Default.Palette, Color(0xFFFF8A3D)),
            SettingsCategoryTab("CONVERTER", "Konverter & 3D", Icons.Default.ViewInAr, Color(0xFF38BDF8)),
            SettingsCategoryTab("PERF", "Leistung", Icons.Default.Bolt, Color(0xFF34D399)),
            SettingsCategoryTab("BARS", "Leisten", Icons.Default.Tune, Color(0xFF60A5FA)),
            SettingsCategoryTab("BUTTONS", "Buttons", Icons.Default.Layers, Color(0xFFA78BFA)),
            SettingsCategoryTab("CAPTURE", "Aufnahme", Icons.Default.Videocam, Color(0xFFF43F5E)),
            SettingsCategoryTab("CONTEXT", "Rechtsklick", Icons.Default.MenuOpen, Color(0xFFF472B6)),
            SettingsCategoryTab("MEDIA", "Medien", Icons.Default.PhotoLibrary, Color(0xFF22D3EE)),
            SettingsCategoryTab("EXPLORER", "Explorer", Icons.Default.FolderOpen, Color(0xFFFBBF24)),
            SettingsCategoryTab("ACCESS", "Zugriff", Icons.Default.Security, Color(0xFF34D399))
        )
    }

    LaunchedEffect(anchor) {
        val anchorKey = when (anchor) {
            SettingsAnchor.TOP -> null
            SettingsAnchor.APPEARANCE -> "sec_appearance"
            SettingsAnchor.PLAYER_BARS -> "sec_bars"
            SettingsAnchor.PLAYLISTS -> "sec_playlists"
            SettingsAnchor.CAPTURE_HUB -> "sec_capture_hub"
            SettingsAnchor.GESTURES -> "sec_gestures"
            SettingsAnchor.CONTEXT_MENU -> "sec_context_menu"
            SettingsAnchor.CONVERTER_CAD -> "sec_converter_cad"
            SettingsAnchor.PERFORMANCE -> "sec_performance"
            SettingsAnchor.VIEWERS -> "sec_viewers"
            SettingsAnchor.TEXT_OVERLAY -> "sec_text"
            SettingsAnchor.FILE_MANAGER -> "sec_fm_profile"
            SettingsAnchor.PERMISSIONS -> "permissions_center"
        }
        if (anchorKey != null) {
            selectedCategory = "ALL"
            expandedSections = setOf(anchorKey)
        }
        val targetIndex = when (anchor) {
            SettingsAnchor.TOP -> 0
            SettingsAnchor.APPEARANCE -> 1
            SettingsAnchor.PLAYER_BARS -> 2
            SettingsAnchor.PLAYLISTS -> 3
            SettingsAnchor.CAPTURE_HUB -> 4
            SettingsAnchor.GESTURES -> 6
            SettingsAnchor.CONTEXT_MENU -> 7
            SettingsAnchor.CONVERTER_CAD -> 8
            SettingsAnchor.PERFORMANCE -> 9
            SettingsAnchor.VIEWERS -> 10
            SettingsAnchor.TEXT_OVERLAY -> 11
            SettingsAnchor.FILE_MANAGER -> 12
            SettingsAnchor.PERMISSIONS -> 13
        }
        if (q.isEmpty()) {
            runCatching { listState.animateScrollToItem(targetIndex) }
        }
    }

    val allExpanded = expandedSections.size >= allSectionKeys.size

    StudioAtmosphereBackdrop(
        accentColor = accent,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Studio Top Header Bar (with swipe-down-to-close + Einfach/Profi toggle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .studioSwipeDownToClose(onClose = onBack)
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = Color(0xFF131C30),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.size(40.dp).testTag("settings_back_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Einstellungen",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (proMode) {
                            "Profi-Ansicht · Alle Experten-Regler aktiv"
                        } else {
                            "Einfach-Ansicht · Wichtigste Optionen"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFA2B2C9)
                    )
                }

                // Einfach / Profi Toggle Pill
                Surface(
                    onClick = { proMode = !proMode },
                    shape = RoundedCornerShape(12.dp),
                    color = if (proMode) accent.copy(alpha = 0.22f) else Color(0xFF131B2E),
                    border = BorderStroke(1.dp, if (proMode) accent.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.testTag("settings_pro_mode_toggle")
                ) {
                    Text(
                        text = if (proMode) "Profi ✓" else "Einfach",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (proMode) Color.White else Color(0xFFCBD5E1),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

                if (selectedCategory == "ALL" && q.isEmpty()) {
                    Surface(
                        onClick = {
                            expandedSections = if (allExpanded) emptySet() else allSectionKeys.toSet()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF131929),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
                        modifier = Modifier.testTag("settings_expand_all_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (allExpanded) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (allExpanded) "Zu" else "Auf",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Sleek Search Field
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = {
                    Text(
                        "Einstellung suchen (z.B. Aura, Grid, Kamera, Rechtsklick)…",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF94A3B8)) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, "Leeren", tint = Color(0xFF94A3B8))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF101625),
                    unfocusedContainerColor = Color(0xFF0E1320),
                    focusedBorderColor = accent.copy(alpha = 0.65f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.09f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .testTag("settings_search_input")
            )

            // Studio Category Filter Pills
            SettingsCategoryChipBar(
                tabs = categoryTabs,
                selectedTabId = if (q.isNotEmpty()) "ALL" else selectedCategory,
                onSelectTab = { tabId ->
                    search = ""
                    selectedCategory = tabId
                }
            )

            val showProSections = proMode || q.isNotEmpty() || selectedCategory != "ALL"
            val showAppearance = inCategory("DESIGN") && matches("darstellung", "farbe", "akzent", "farbwähler", "oled", "schwarz", "ecken", "schrift", "rand", "bildschirm")
            val showBars = inCategory("BARS") && matches("player", "leiste", "auto-hide", "ausblenden", "transparenz", "deckkraft", "titelstreifen", "ziehpunkt", "button", "ruhezustand")
            val showPlaylists = inCategory("BUTTONS") && matches("playlist", "ordner", "floating", "icon", "aura", "duplikat", "m3u", "kopie", "verschieben", "sperren", "raster", "name", "position")
            val showCaptureHub = showProSections && inCategory("CAPTURE", "BUTTONS") && matches("aufnahme", "capture", "bildschirm", "screenshot", "intern", "audio", "mikrofon", "kamera", "preset", "button", "transparenz", "deckkraft", "systemweit", "ausblenden", "ignorieren")
            val showAudio = inCategory("MEDIA") && matches("audio", "musik", "loop", "schleife", "tempo", "geschwindigkeit", "thumbnail", "shuffle")
            val showGestures = inCategory("BARS", "BUTTONS") && matches("geste", "wisch", "schwellwert", "medienleiste", "switcher", "finger", "rand", "zurück", "haptik", "vibration", "beenden", "pi", "pie", "menü", "pille", "zeitfenster")
            val showContextMenu = showProSections && inCategory("CONTEXT") && matches("rechtsklick", "kontext", "menü", "finger", "hashtag", "metadaten", "tag", "umbenennen", "ordner", "editor", "teilen", "umwandeln", "konvertieren")
            val showConverterCad = showProSections && inCategory("CONVERTER") && matches("konverter", "umwandeln", "export", "qualität", "webp", "jpg", "gif", "exif", "gps", "kantenlänge", "cad", "3d", "winkel", "snap", "45", "22,5", "0,5", "raster", "pla", "petg", "abs", "resin", "ground")
            val showPerformance = showProSections && inCategory("PERF") && matches("leistung", "performance", "eco", "akku", "batterie", "render", "lod", "cache", "ram", "speicher", "effizienz", "frustum", "optimierung")
            val showViewers = inCategory("MEDIA") && matches("bild", "hintergrund", "zoom", "diashow", "video", "stumm", "pause")
            val showText = inCategory("MEDIA") && matches("text", "overlay", "transparenz", "hintergrund", "sepia")
            val showExplorer = showProSections && inCategory("EXPLORER") && matches("dateimanager", "explorer", "galerie", "grid", "split", "dual", "raster", "spalten", "papierkorb", "trash", "löschen", "versteckt", "quelle", "reparieren", "export", "import", "profil", "json")
            val showPermissions = inCategory("ACCESS") && matches("berechtigung", "zugriff", "mikrofon", "kamera", "benachrichtigung", "teilen", "ordner", "saf", "sperrbildschirm")

            val anyMatch = showAppearance || showBars || showPlaylists || showCaptureHub || showAudio ||
                showGestures || showContextMenu || showConverterCad || showPerformance ||
                showViewers || showText || showExplorer || showPermissions

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1-TAP WORKSPACE PROFILES & INSTANT JSON BACKUP CARD
                if (q.isEmpty() && selectedCategory == "ALL") {
                    item(key = "sec_workspace_profiles") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF0E1627),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth().testTag("settings_workspace_profiles_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(18.dp))
                                        Column {
                                            Text("1-Tipp Arbeits-Profile", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
                                            Text("Stellt Pi-Menü, Konverter, CAD & Rendering sofort um", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    WorkspaceSettingsPreset.entries.forEach { preset ->
                                        val tint = Color(preset.accentHex)
                                        Surface(
                                            onClick = { onUpdateSettings { preset.applyTo(it) } },
                                            shape = RoundedCornerShape(13.dp),
                                            color = tint.copy(alpha = 0.14f),
                                            border = BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
                                            modifier = Modifier.testTag("settings_profile_${preset.name.lowercase()}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(preset.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = tint)
                                                Text(preset.subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onExportProfileJson,
                                        shape = RoundedCornerShape(11.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).testTag("settings_top_export_json")
                                    ) {
                                        Icon(Icons.Default.Upload, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Backup JSON", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = onImportProfileJson,
                                        shape = RoundedCornerShape(11.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).testTag("settings_top_import_json")
                                    ) {
                                        Icon(Icons.Default.Download, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Wiederherstellen", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                if (!anyMatch) {
                    item(key = "settings_empty_search") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF0E1320),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Search, null, tint = Color(0xFF64748B), modifier = Modifier.size(34.dp))
                                Text("Keine passenden Einstellungen", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(
                                    "Versuche z.B. „Pi-Menü“, „Winkel“, „Konverter“, „Eco“ oder „Grid“.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }

                // 0. DARSTELLUNG & AKZENTFARBE
                if (showAppearance) {
                    item(key = "sec_appearance") {
                        val hexSummary = String.format("#%06X", (settings.accentColorHex and 0xFFFFFFL))
                        ExpandableSettingsCard(
                            title = "Darstellung & Akzentfarbe",
                            summary = "$hexSummary · ${if (settings.themeOledBlack) "OLED-Schwarz" else "Obsidian"} · Ecken ${settings.cornerRadiusDp} dp · ${(settings.fontScale * 100).toInt()}%",
                            icon = Icons.Default.Palette,
                            iconTint = Color(settings.accentColorHex),
                            expanded = isSectionExpanded("sec_appearance"),
                            onToggleExpanded = { toggleSection("sec_appearance") },
                            testTag = "settings_sec_appearance"
                        ) {
                            FreeAccentColorPicker(
                                currentColorHex = settings.accentColorHex,
                                onColorSelected = { hex -> onUpdateSettings { it.copy(accentColorHex = hex) } }
                            )
                            SettingsSubGroupLabel("Oberfläche & Layout")
                            StudioToggleRow(
                                title = "Reines OLED-Schwarz",
                                subtitle = "Echtes #000000 für maximalen Kontrast auf OLED-Displays",
                                checked = settings.themeOledBlack,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(themeOledBlack = c) } }
                            )
                            StudioSliderRow(
                                title = "Listen-Seitenrand",
                                valueLabel = String.format("%.1f cm", settings.trackListMarginCm),
                                value = settings.trackListMarginCm,
                                range = 0.0f..1.5f,
                                onValueChange = { v -> onUpdateSettings { it.copy(trackListMarginCm = v) } }
                            )
                            StudioSliderRow(
                                title = "Eckenradius",
                                valueLabel = "${settings.cornerRadiusDp} dp",
                                value = settings.cornerRadiusDp.toFloat(),
                                range = 8f..36f,
                                onValueChange = { v -> onUpdateSettings { it.copy(cornerRadiusDp = v.toInt()) } }
                            )
                            StudioSliderRow(
                                title = "Textgröße",
                                valueLabel = "${(settings.fontScale * 100).toInt()}%",
                                value = settings.fontScale,
                                range = 0.8f..1.4f,
                                onValueChange = { v -> onUpdateSettings { it.copy(fontScale = v) } }
                            )
                            StudioToggleRow(
                                title = "Bildschirm aktiv halten",
                                subtitle = "Verhindert automatisches Ausschalten beim Sichten",
                                checked = settings.keepScreenOn,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(keepScreenOn = c) } },
                                showDivider = false
                            )
                        }
                    }
                }

                // 1. PLAYER-LEISTEN & GRANULARES AUTO-HIDE
                if (showBars) {
                    item(key = "sec_bars") {
                        ExpandableSettingsCard(
                            title = "Player-Leisten & Auto-Hide",
                            summary = if (settings.autoHideEnabled) {
                                "Ausblenden nach ${settings.autoHideSeconds}s · Deckkraft ${(settings.barAlpha * 100).toInt()}%"
                            } else {
                                "Immer sichtbar · Deckkraft ${(settings.barAlpha * 100).toInt()}%"
                            },
                            icon = Icons.Default.Tune,
                            iconTint = Color(0xFF38BDF8),
                            badgeText = if (settings.autoHideEnabled) "${settings.autoHideSeconds}s" else "AUS",
                            expanded = isSectionExpanded("sec_bars"),
                            onToggleExpanded = { toggleSection("sec_bars") },
                            testTag = "settings_sec_bars"
                        ) {
                            SettingsSubGroupLabel("Automatisches Ausblenden")
                            StudioToggleRow(
                                title = "Automatisches Ausblenden aktiv",
                                subtitle = "Blendet ausgewählte Bedienelemente nach Inaktivität aus oder dunkelt sie ab",
                                checked = settings.autoHideEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(autoHideEnabled = c) } }
                            )
                            if (settings.autoHideEnabled) {
                                StudioSliderRow(
                                    title = "Ausblenden nach Inaktivität",
                                    valueLabel = "${settings.autoHideSeconds} Sek.",
                                    value = settings.autoHideSeconds.toFloat(),
                                    range = 2f..30f,
                                    onValueChange = { v -> onUpdateSettings { it.copy(autoHideSeconds = v.toInt()) } }
                                )
                                StudioSliderRow(
                                    title = "Sichtbarkeit im Ruhezustand",
                                    valueLabel = if (settings.autoHideIdleOpacity <= 0.02f) "Komplett weg" else "${(settings.autoHideIdleOpacity * 100).toInt()}%",
                                    value = settings.autoHideIdleOpacity,
                                    range = 0.0f..0.55f,
                                    onValueChange = { v ->
                                        val snapped = if (v < 0.05f) 0.0f else v
                                        onUpdateSettings { it.copy(autoHideIdleOpacity = snapped) }
                                    }
                                )
                                StudioToggleRow(
                                    title = "Player-Leisten (Oben & Unten) ausblenden",
                                    subtitle = "Betrifft Titel-Leiste & Musikplayer-Leiste auf Stufe 0",
                                    checked = settings.autoHidePlayerBars,
                                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoHidePlayerBars = c) } }
                                )
                                StudioToggleRow(
                                    title = "Floating-Playlist-Buttons ausblenden",
                                    subtitle = "Schwebende Sortier-Buttons am rechten Rand automatisch ausblenden",
                                    checked = settings.autoHideFloatingButtons,
                                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoHideFloatingButtons = c) } }
                                )
                                StudioToggleRow(
                                    title = "Schwebende Medienleiste ausblenden",
                                    subtitle = "Schnellwahl-Leiste am linken Rand automatisch ausblenden",
                                    checked = settings.autoHideModeSwitcher,
                                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoHideModeSwitcher = c) } }
                                )
                            }
                            SettingsSubGroupLabel("Leisten-Optik")
                            StudioSliderRow(
                                title = "Leisten-Deckkraft",
                                valueLabel = "${(settings.barAlpha * 100).toInt()}%",
                                value = settings.barAlpha,
                                range = 0.35f..1.0f,
                                onValueChange = { v -> onUpdateSettings { it.copy(barAlpha = v) } }
                            )
                            StudioToggleRow(
                                title = "Titelstreifen anzeigen",
                                subtitle = "Halbtransparenter Titel direkt an der Leiste",
                                checked = settings.showTitleStrip,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showTitleStrip = c) } }
                            )
                            if (settings.showTitleStrip) {
                                StudioSliderRow(
                                    title = "Titelstreifen-Deckkraft",
                                    valueLabel = "${(settings.titleStripAlpha * 100).toInt()}%",
                                    value = settings.titleStripAlpha,
                                    range = 0.25f..1.0f,
                                    onValueChange = { v -> onUpdateSettings { it.copy(titleStripAlpha = v) } }
                                )
                            }
                            StudioToggleRow(
                                title = "Ziehpunkt (Drag-Handle)",
                                subtitle = "Dezenter Balken für Wischgesten",
                                checked = settings.showDragHandle,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showDragHandle = c) } },
                                showDivider = false
                            )
                        }
                    }
                }

                // 2. PLAYLISTS & FLOATING-ICONS
                if (showPlaylists) {
                    item(key = "sec_playlists") {
                        ExpandableSettingsCard(
                            title = "Playlists & Floating-Buttons",
                            summary = "${settings.iconSizeDp} dp · Aura ${if (settings.auraEnabled) "An" else "Aus"} · ${if (settings.floatingButtonsLocked) "Gesperrt" else "Frei bewegbar"}",
                            icon = Icons.Default.Layers,
                            iconTint = Color(0xFFA78BFA),
                            expanded = isSectionExpanded("sec_playlists"),
                            onToggleExpanded = { toggleSection("sec_playlists") },
                            testTag = "settings_sec_playlists"
                        ) {
                            Button(
                                onClick = onOpenPlaylistManager,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("settings_open_playlists")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Playlists & Ordner verwalten")
                            }
                            SettingsSubGroupLabel("Größe & Positionierung")
                            StudioSliderRow(
                                title = "Floating-Icon-Größe",
                                valueLabel = "${settings.iconSizeDp} dp",
                                value = settings.iconSizeDp.toFloat(),
                                range = 42f..72f,
                                onValueChange = { v -> onUpdateSettings { it.copy(iconSizeDp = v.toInt()) } }
                            )
                            StudioToggleRow(
                                title = "Namen dauerhaft unter Icons anzeigen",
                                subtitle = "Zeigt den Playlist-Namen immer unter dem runden Button",
                                checked = settings.iconShowLabel,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(iconShowLabel = c) } }
                            )
                            StudioToggleRow(
                                title = "Button-Namen beim Verschieben einblenden",
                                subtitle = "Zeigt beim Ziehen ein deutliches Namens-Schild über dem Button",
                                checked = settings.showDragNameBadge,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showDragNameBadge = c) } }
                            )
                            StudioToggleRow(
                                title = "Button-Positionen sperren",
                                subtitle = "Verhindert versehentliches Verschieben von Floating-Buttons & Medienleiste",
                                checked = settings.floatingButtonsLocked,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(floatingButtonsLocked = c) } }
                            )
                            StudioToggleRow(
                                title = "Magnetisches Raster (Snap-to-Grid)",
                                subtitle = "Richtet verschobene Floating-Buttons sauber am 24-px-Raster aus",
                                checked = settings.floatingSnapToGrid,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(floatingSnapToGrid = c) } }
                            )
                            StudioToggleRow(
                                title = "Aura-Leuchten aktiv",
                                subtitle = "Pulsierender Schein wenn das aktuelle Medium zugeordnet ist",
                                checked = settings.auraEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(auraEnabled = c) } }
                            )
                            if (settings.auraEnabled) {
                                StudioSliderRow(
                                    title = "Aura-Intensität",
                                    valueLabel = "${(settings.auraIntensity * 100).toInt()}%",
                                    value = settings.auraIntensity,
                                    range = 0.15f..1.0f,
                                    onValueChange = { v -> onUpdateSettings { it.copy(auraIntensity = v) } }
                                )
                            }
                            OutlinedButton(
                                onClick = onResetFloatingPositions,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .testTag("settings_reset_floating_pos_btn")
                            ) {
                                Icon(Icons.Default.RestartAlt, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Alle Button-Positionen zurücksetzen")
                            }
                            SettingsSubGroupLabel("Kopien & .m3u-Regeln")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DuplicatePolicy.entries.forEach { pol ->
                                    FilterChip(
                                        selected = settings.duplicatePolicy == pol,
                                        onClick = { onUpdateSettings { it.copy(duplicatePolicy = pol) } },
                                        label = { Text(pol.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            StudioToggleRow(
                                title = "Relative .m3u-Pfade",
                                subtitle = "Schreibt portable Pfade in <Playlistname>.m3u",
                                checked = settings.m3uRelative,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(m3uRelative = c) } },
                                showDivider = false
                            )
                        }
                    }
                }

                // 2b. AUFNAHME-HUB & PRESETS (dedicated collapsible section opened by holding any Capture Button!)
                if (showCaptureHub) {
                    item(key = "sec_capture_hub") {
                        var editingCapturePreset by remember { mutableStateOf<CaptureButtonPreset?>(null) }
                        var showNewCapturePresetDialog by remember { mutableStateOf(false) }
                        val capturePresets = remember(settings.capturePresetsJson) {
                            CapturePresetCodec.decode(settings.capturePresetsJson)
                        }
                        val activePresetCount = capturePresets.count { it.enabledAsFloatingButton }

                        ExpandableSettingsCard(
                            title = "Aufnahme-Hub & Presets",
                            summary = "${settings.mainCaptureButtonAction.shortLabel} · ${(settings.captureButtonAlpha * 100).toInt()}% · $activePresetCount Einzel-Buttons",
                            icon = Icons.Default.Videocam,
                            iconTint = Color(0xFFF43F5E),
                            expanded = isSectionExpanded("sec_capture_hub"),
                            onToggleExpanded = { toggleSection("sec_capture_hub") },
                            testTag = "settings_sec_capture_hub"
                        ) {
                            SettingsSubGroupLabel("Sofort-Aufnahme (1 Tipp · Halten öffnet diesen Bereich)")
                            StudioToggleRow(
                                title = "Haupt-Aufnahme-Button anzeigen",
                                subtitle = "1 Tipp startet sofort ohne Rückfrage · Gedrückt halten öffnet diese Einstellungen",
                                checked = settings.showCaptureFloatingButton,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showCaptureFloatingButton = c) } }
                            )
                            if (settings.showCaptureFloatingButton) {
                                Text(
                                    text = "Sofort-Aktion beim Antippen",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CapturePresetAction.entries.forEach { act ->
                                        FilterChip(
                                            selected = settings.mainCaptureButtonAction == act,
                                            onClick = { onUpdateSettings { it.copy(mainCaptureButtonAction = act) } },
                                            leadingIcon = {
                                                Icon(
                                                    captureActionIcon(act),
                                                    contentDescription = null,
                                                    tint = Color(act.defaultColorHex),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text(act.shortLabel, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("settings_main_capture_mode_${act.name}")
                                        )
                                    }
                                }
                            }

                            SettingsSubGroupLabel("Transparenz, Aufnahme-Schutz & Alle Apps")
                            StudioSliderRow(
                                title = "Button-Deckkraft (Transparenz)",
                                valueLabel = "${(settings.captureButtonAlpha * 100).toInt()}%",
                                value = settings.captureButtonAlpha,
                                range = 0.15f..1.0f,
                                onValueChange = { v -> onUpdateSettings { it.copy(captureButtonAlpha = v.coerceIn(0.15f, 1.0f)) } }
                            )
                            StudioToggleRow(
                                title = "In Aufnahme & Screenshot ignorieren",
                                subtitle = "Blendet alle Aufnahme-Buttons bei Screenshots & Bildschirmvideos komplett aus (Stoppen über Benachrichtigung)",
                                checked = settings.hideCaptureButtonInRecording,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(hideCaptureButtonInRecording = c) } }
                            )
                            StudioToggleRow(
                                title = "Systemweite Aufnahme-Leiste (für alle Apps)",
                                subtitle = "Ein/Aus für Steuerung über alle anderen Apps in der Statusleiste (plus Schnelleinstellungen-Kachel „SwipeDeck Rec“)",
                                checked = settings.showSystemWideCaptureBar,
                                onCheckedChange = { c ->
                                    onUpdateSettings { it.copy(showSystemWideCaptureBar = c) }
                                    if (c && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        onRequestNotificationPermission()
                                    }
                                }
                            )

                            SettingsSubGroupLabel("Aufnahme-Presets & Einzel-Buttons ($activePresetCount aktiv)")
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                capturePresets.forEach { preset ->
                                    val tint = Color(preset.colorHex)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF151C2C),
                                        border = BorderStroke(
                                            1.dp,
                                            if (preset.enabledAsFloatingButton) tint.copy(alpha = 0.55f)
                                            else Color.White.copy(alpha = 0.08f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(tint.copy(alpha = 0.20f))
                                                    .border(1.dp, tint.copy(alpha = 0.7f), CircleShape)
                                                    .clickable { editingCapturePreset = preset },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    captureActionIcon(preset.action),
                                                    contentDescription = preset.name,
                                                    tint = tint,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { editingCapturePreset = preset }
                                            ) {
                                                Text(
                                                    text = preset.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = capturePresetDetailLine(preset),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.60f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = { editingCapturePreset = preset },
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .testTag("settings_edit_capture_preset_${preset.id}")
                                            ) {
                                                Icon(
                                                    Icons.Default.Edit,
                                                    contentDescription = "Preset bearbeiten",
                                                    tint = Color.White.copy(alpha = 0.72f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Switch(
                                                checked = preset.enabledAsFloatingButton,
                                                onCheckedChange = { enabled ->
                                                    onUpdateSettings { cur ->
                                                        val updated = CapturePresetCodec.decode(cur.capturePresetsJson).map { item ->
                                                            if (item.id == preset.id) item.copy(enabledAsFloatingButton = enabled) else item
                                                        }
                                                        cur.copy(capturePresetsJson = CapturePresetCodec.encode(updated))
                                                    }
                                                },
                                                modifier = Modifier.testTag("settings_toggle_capture_preset_${preset.id}")
                                            )
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { showNewCapturePresetDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                        .testTag("settings_add_capture_preset_btn")
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Neues Aufnahme-Preset / Button erstellen")
                                }
                            }

                            if (showNewCapturePresetDialog || editingCapturePreset != null) {
                                CapturePresetDesignerDialog(
                                    initialPreset = editingCapturePreset,
                                    onSave = { saved ->
                                        onUpdateSettings { cur ->
                                            val list = CapturePresetCodec.decode(cur.capturePresetsJson).toMutableList()
                                            val idx = list.indexOfFirst { it.id == saved.id }
                                            if (idx >= 0) list[idx] = saved else list.add(saved)
                                            cur.copy(capturePresetsJson = CapturePresetCodec.encode(list))
                                        }
                                        showNewCapturePresetDialog = false
                                        editingCapturePreset = null
                                    },
                                    onDelete = if (editingCapturePreset != null) { id ->
                                        onUpdateSettings { cur ->
                                            val list = CapturePresetCodec.decode(cur.capturePresetsJson)
                                                .filterNot { it.id == id }
                                            cur.copy(capturePresetsJson = CapturePresetCodec.encode(list))
                                        }
                                        editingCapturePreset = null
                                    } else null,
                                    onDismiss = {
                                        showNewCapturePresetDialog = false
                                        editingCapturePreset = null
                                    }
                                )
                            }
                        }
                    }
                }

                // 3. AUDIO & WIEDERGABE
                if (showAudio) {
                    item(key = "sec_audio") {
                        ExpandableSettingsCard(
                            title = "Audio & Wiedergabe",
                            summary = "Tempo ${String.format("%.2f", settings.playbackSpeed)}× · Endlos-Schleife ${if (settings.mediaLoop) "An" else "Aus"}",
                            icon = Icons.Default.MusicNote,
                            iconTint = Color(0xFF34D399),
                            expanded = isSectionExpanded("sec_audio"),
                            onToggleExpanded = { toggleSection("sec_audio") },
                            testTag = "settings_sec_audio"
                        ) {
                            StudioToggleRow(
                                title = "Endlos-Schleife (alle Medien)",
                                subtitle = "Nach dem letzten Element springt es wieder zum ersten",
                                checked = settings.mediaLoop,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(mediaLoop = c) } }
                            )
                            StudioSliderRow(
                                title = "Audio-Abspieltempo",
                                valueLabel = "${String.format("%.2f", settings.playbackSpeed)}×",
                                value = settings.playbackSpeed,
                                range = 0.5f..2.0f,
                                onValueChange = { v -> onUpdateSettings { it.copy(playbackSpeed = v) } }
                            )
                            StudioToggleRow(
                                title = "Audio-Thumbnail in NowPlaying",
                                subtitle = "Zeigt austauschbares Cover-Bild im Vollbild-Player",
                                checked = settings.showAudioThumbnail,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showAudioThumbnail = c) } },
                                showDivider = false
                            )
                        }
                    }
                }

                // 4. GESTEN, PI-MENÜ, HAPTIK & NAVIGATION
                if (showGestures) {
                    item(key = "sec_gestures") {
                        val pieSizeLbl = when (settings.pieMenuSizeMode) {
                            0 -> "Kompakt"
                            2 -> "Groß"
                            else -> "Standard"
                        }
                        ExpandableSettingsCard(
                            title = "Gesten, Pi-Menü & Navigation",
                            summary = "Pi-Menü ${if (settings.pieMenuEnabled) pieSizeLbl else "Aus"} · 2F ${settings.twoFingerTapWindowMs}ms · Haptik ${if (settings.hapticFeedbackEnabled) "An" else "Aus"}",
                            icon = Icons.Default.TouchApp,
                            iconTint = Color(0xFF60A5FA),
                            expanded = isSectionExpanded("sec_gestures"),
                            onToggleExpanded = { toggleSection("sec_gestures") },
                            testTag = "settings_sec_gestures"
                        ) {
                            SettingsSubGroupLabel("Pi-Menü & 2-Finger-Steuerung (alle 7 Editoren)")
                            StudioToggleRow(
                                title = "Radiales Pi-Menü global aktiv",
                                subtitle = "2-Finger-Tipp öffnet das Schnell-Rad in CAD, Bild, Video, Canvas, Markdown, Web & Audio",
                                checked = settings.pieMenuEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(pieMenuEnabled = c) } }
                            )
                            StudioToggleRow(
                                title = "Schwebende Pi-Menü-Pille anzeigen",
                                subtitle = "Zusätzlicher 1-Tipp-Button in allen Kreativ-Editoren (neben 2-Finger-Tipp)",
                                checked = settings.pieMenuShowTriggerPill,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(pieMenuShowTriggerPill = c) } }
                            )
                            Text(
                                text = "Pi-Menü-Größe",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0 to "Kompakt", 1 to "Standard", 2 to "Groß").forEach { (mode, lbl) ->
                                    FilterChip(
                                        selected = settings.pieMenuSizeMode == mode,
                                        onClick = { onUpdateSettings { it.copy(pieMenuSizeMode = mode) } },
                                        label = { Text(lbl) },
                                        modifier = Modifier.testTag("settings_pie_size_$mode")
                                    )
                                }
                            }
                            StudioSliderRow(
                                title = "2-Finger-Tipp Zeitfenster",
                                valueLabel = "${settings.twoFingerTapWindowMs} ms",
                                value = settings.twoFingerTapWindowMs.toFloat(),
                                range = 260f..650f,
                                onValueChange = { v -> onUpdateSettings { it.copy(twoFingerTapWindowMs = v.toInt()) } }
                            )

                            SettingsSubGroupLabel("Allgemeine Gesten & Navigation")
                            StudioSliderRow(
                                title = "Wisch-Schwellwert",
                                valueLabel = "${settings.swipeThresholdPx} px",
                                value = settings.swipeThresholdPx.toFloat(),
                                range = 60f..220f,
                                onValueChange = { v -> onUpdateSettings { it.copy(swipeThresholdPx = v.toInt()) } }
                            )
                            StudioToggleRow(
                                title = "Haptisches Feedback (Vibration)",
                                subtitle = "Taktile Rückmeldung beim Antippen, Halten & Ziehen von Buttons",
                                checked = settings.hapticFeedbackEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(hapticFeedbackEnabled = c) } }
                            )
                            StudioToggleRow(
                                title = "Doppel-Zurück zum Beenden",
                                subtitle = "Verhindert versehentliches Schließen der App auf der Startebene",
                                checked = settings.confirmBeforeExit,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(confirmBeforeExit = c) } }
                            )
                            StudioToggleRow(
                                title = "Schwebende Medienleiste",
                                subtitle = "Frei verschiebbare Schnellwahl (Bild/Video/Audio/Text/MD/Studio)",
                                checked = settings.showMediaSwitcherBar,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showMediaSwitcherBar = c) } }
                            )
                            StudioToggleRow(
                                title = "2-Finger-Textlisten-Geste am Rand",
                                subtitle = "Vertikales Spreizen am Seitenrand öffnet direkt die Textliste",
                                checked = settings.textTwoFingerListGesture,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(textTwoFingerListGesture = c) } }
                            )
                            StudioToggleRow(
                                title = "System-Zurück am Rand unterdrücken",
                                subtitle = "Aktiviert 2-Schritt Rand-Einwärtswisch (Textliste → Editor)",
                                checked = settings.blockSystemBackEdge,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(blockSystemBackEdge = c) } }
                            )
                            StudioToggleRow(
                                title = "Globale Command-Palette (3-Finger-Tipp)",
                                subtitle = "Kurzer 3-Finger-Tipp öffnet überall die Schnellsuche für Studios, Profile, Befehle & Dateien",
                                checked = settings.threeFingerCommandPaletteEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(threeFingerCommandPaletteEnabled = c) } }
                            )
                            SettingsSubGroupLabel("Anpassbare Pi-Menü Makro-Favoriten (max. 4)")
                            val activeMacroIds = remember(settings.pieMenuCustomMacrosCsv) {
                                com.example.ui.components.PieMenuMacro.parseCsv(settings.pieMenuCustomMacrosCsv).map { it.id }.toSet()
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.example.ui.components.PieMenuMacro.entries.forEach { macro ->
                                    val selected = macro.id in activeMacroIds
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            val next = activeMacroIds.toMutableList()
                                            if (selected) {
                                                next.remove(macro.id)
                                            } else {
                                                if (next.size >= 4) next.removeAt(0)
                                                next.add(macro.id)
                                            }
                                            onUpdateSettings { it.copy(pieMenuCustomMacrosCsv = next.joinToString(",")) }
                                        },
                                        label = { Text("★ ${macro.shortLabel}", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("settings_pie_macro_${macro.id.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. RECHTSKLICK-MENÜ (2-FINGER-TOUCH) ANPASSEN
                if (showContextMenu) {
                    item(key = "sec_context_menu") {
                        ExpandableSettingsCard(
                            title = "Rechtsklick-Menü (2-Finger)",
                            summary = if (settings.twoFingerContextMenuEnabled) {
                                "$ctxActiveCount von 13 Aktionen aktiv · Frei konfigurierbar"
                            } else {
                                "Deaktiviert"
                            },
                            icon = Icons.Default.MenuOpen,
                            iconTint = Color(0xFFF472B6),
                            badgeText = "$ctxActiveCount/13",
                            expanded = isSectionExpanded("sec_context_menu"),
                            onToggleExpanded = { toggleSection("sec_context_menu") },
                            testTag = "settings_sec_context_menu"
                        ) {
                            StudioToggleRow(
                                title = "Zwei-Finger-Touch (Rechtsklick-Menü)",
                                subtitle = "Kurzes Tippen mit 2 Fingern (oder Maus-Rechtsklick) öffnet das schlanke Datei-Menü",
                                checked = settings.twoFingerContextMenuEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(twoFingerContextMenuEnabled = c) } }
                            )

                            SettingsSubGroupLabel("Schnell-Vorlagen")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = settings.ctxShowRename && settings.ctxShowMetadataTags &&
                                        !settings.ctxShowQuickAssignStrip && !settings.ctxShowJumpToFolder &&
                                        !settings.ctxShowOpenInEditor && !settings.ctxShowDuplicate && !settings.ctxShowDelete,
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(
                                                ctxShowRename = true,
                                                ctxShowMetadataTags = true,
                                                ctxShowQuickAssignStrip = false,
                                                ctxShowJumpToFolder = false,
                                                ctxShowOpenInEditor = false,
                                                ctxShowLinkedNote = false,
                                                ctxShowInsertStudio = false,
                                                ctxShowDuplicate = false,
                                                ctxShowCopyInfo = false,
                                                ctxShowShare = false,
                                                ctxShowProperties = false,
                                                ctxShowDelete = false
                                            )
                                        }
                                    },
                                    label = { Text("Minimal (Standard)") },
                                    modifier = Modifier.testTag("ctx_preset_minimal")
                                )
                                FilterChip(
                                    selected = settings.ctxShowRename && settings.ctxShowMetadataTags &&
                                        settings.ctxShowQuickAssignStrip && settings.ctxShowJumpToFolder &&
                                        !settings.ctxShowInsertStudio && !settings.ctxShowDuplicate,
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(
                                                ctxShowRename = true,
                                                ctxShowMetadataTags = true,
                                                ctxShowQuickAssignStrip = true,
                                                ctxShowJumpToFolder = true,
                                                ctxShowOpenInEditor = false,
                                                ctxShowLinkedNote = true,
                                                ctxShowInsertStudio = false,
                                                ctxShowDuplicate = false,
                                                ctxShowCopyInfo = false,
                                                ctxShowShare = false,
                                                ctxShowProperties = false,
                                                ctxShowDelete = false
                                            )
                                        }
                                    },
                                    label = { Text("Sortieren & Ideen") },
                                    modifier = Modifier.testTag("ctx_preset_sort")
                                )
                                FilterChip(
                                    selected = ctxActiveCount == 13,
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(
                                                ctxShowRename = true,
                                                ctxShowMetadataTags = true,
                                                ctxShowQuickAssignStrip = true,
                                                ctxShowJumpToFolder = true,
                                                ctxShowOpenInEditor = true,
                                                ctxShowConvert = true,
                                                ctxShowLinkedNote = true,
                                                ctxShowInsertStudio = true,
                                                ctxShowDuplicate = true,
                                                ctxShowCopyInfo = true,
                                                ctxShowShare = true,
                                                ctxShowProperties = true,
                                                ctxShowDelete = true
                                            )
                                        }
                                    },
                                    label = { Text("Alle anzeigen") },
                                    modifier = Modifier.testTag("ctx_preset_all")
                                )
                            }

                            SettingsSubGroupLabel("Einzelne Menü-Einträge")
                            StudioToggleRow(
                                title = "Umbenennen (Einzel & Mehrfach)",
                                subtitle = "Standard AN · Datei direkt oder mehrere markierte Dateien im Stapel umbenennen",
                                checked = settings.ctxShowRename,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowRename = c) } }
                            )
                            StudioToggleRow(
                                title = "Hashtags & Metadaten (#Tags, Notiz, Sterne)",
                                subtitle = "Standard AN · Speichert #Hashtags & Infos in 1 oder mehreren Dateien gleichzeitig",
                                checked = settings.ctxShowMetadataTags,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowMetadataTags = c) } }
                            )
                            StudioToggleRow(
                                title = "Umwandeln (Datei → Datei Konverter)",
                                subtitle = "Standard AN · Wandelt Bilder, PDFs, Videos, Texte & 3D-Modelle per 1 Tipp um",
                                checked = settings.ctxShowConvert,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowConvert = c) } }
                            )
                            StudioToggleRow(
                                title = "Floating-Button Schnell-Zuordnung",
                                subtitle = "Zeigt oben im Menü Chips zum direkten Einsortieren",
                                checked = settings.ctxShowQuickAssignStrip,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowQuickAssignStrip = c) } }
                            )
                            StudioToggleRow(
                                title = "Im Ordner anzeigen",
                                subtitle = "Springt im Dateiexplorer direkt in den Speicherordner der Datei",
                                checked = settings.ctxShowJumpToFolder,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowJumpToFolder = c) } }
                            )
                            StudioToggleRow(
                                title = "Im passenden Editor öffnen",
                                subtitle = "Öffnet Bild-, Video-, Audio- oder Markdown-Editor",
                                checked = settings.ctxShowOpenInEditor,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowOpenInEditor = c) } }
                            )
                            StudioToggleRow(
                                title = "Gedanken-Notiz (.md) verknüpfen",
                                subtitle = "Erstellt oder öffnet eine passende Markdown-Notiz zur Datei",
                                checked = settings.ctxShowLinkedNote,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowLinkedNote = c) } }
                            )
                            StudioToggleRow(
                                title = "In Multi-Spur-Studio einfügen",
                                subtitle = "Legt die Datei direkt auf eine Spur im Multi-Spur-Studio",
                                checked = settings.ctxShowInsertStudio,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowInsertStudio = c) } }
                            )
                            StudioToggleRow(
                                title = "Duplizieren (Kopie erstellen)",
                                subtitle = "Erstellt eine nummerierte Kopie im selben Ordner",
                                checked = settings.ctxShowDuplicate,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowDuplicate = c) } }
                            )
                            StudioToggleRow(
                                title = "Dateiname & Pfad kopieren",
                                subtitle = "Kopiert den Pfad der Datei in die Zwischenablage",
                                checked = settings.ctxShowCopyInfo,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowCopyInfo = c) } }
                            )
                            StudioToggleRow(
                                title = "Teilen…",
                                subtitle = "Öffnet das Android-Teilen-Menü für lokale Dateien",
                                checked = settings.ctxShowShare,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowShare = c) } }
                            )
                            StudioToggleRow(
                                title = "Eigenschaften & Prüfsummen",
                                subtitle = "Zeigt Dateigröße, Pfad, Zeitstempel & MD5/SHA-256",
                                checked = settings.ctxShowProperties,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowProperties = c) } }
                            )
                            StudioToggleRow(
                                title = "In Papierkorb / Entfernen",
                                subtitle = "Verschiebt gewählte Datei(en) in den Papierkorb",
                                checked = settings.ctxShowDelete,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowDelete = c) } },
                                showDivider = false
                            )
                        }
                    }
                }

                // 5B. KONVERTER, EXPORT & 3D-CAD PRÄZISION
                if (showConverterCad) {
                    item(key = "sec_converter_cad") {
                        val angleLabel = when {
                            settings.cadAngleSnapDeg <= 1f -> "0,5°"
                            settings.cadAngleSnapDeg <= 25f -> "22,5°"
                            else -> "45°"
                        }
                        ExpandableSettingsCard(
                            title = "Konverter, Export & 3D-CAD",
                            summary = "Qualität ${settings.converterImageQuality}% · GIF ${settings.converterGifFrames}F · CAD ${String.format(java.util.Locale.GERMANY, "%.2f", settings.cadDefaultGridStepMm)}mm · Winkel $angleLabel",
                            icon = Icons.Default.ViewInAr,
                            iconTint = Color(0xFF38BDF8),
                            badgeText = angleLabel,
                            expanded = isSectionExpanded("sec_converter_cad"),
                            onToggleExpanded = { toggleSection("sec_converter_cad") },
                            testTag = "settings_sec_converter_cad"
                        ) {
                            SettingsSubGroupLabel("Datei → Datei Konverter (Smart-Defaults)")
                            StudioSliderRow(
                                title = "Bild-Qualität (JPG / WebP)",
                                valueLabel = "${settings.converterImageQuality}%",
                                value = settings.converterImageQuality.toFloat(),
                                range = 60f..100f,
                                onValueChange = { v -> onUpdateSettings { it.copy(converterImageQuality = v.toInt()) } }
                            )
                            Text(
                                text = "Max. Kantenlänge bei Bild-Umwandlung",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0 to "Original", 1280 to "1280px", 1920 to "1920px", 2048 to "2048px", 3840 to "4K").forEach { (px, lbl) ->
                                    FilterChip(
                                        selected = settings.converterMaxEdgePx == px,
                                        onClick = { onUpdateSettings { it.copy(converterMaxEdgePx = px) } },
                                        label = { Text(lbl) },
                                        modifier = Modifier.testTag("settings_conv_edge_$px")
                                    )
                                }
                            }
                            Text(
                                text = "GIF-Export (Video & 360°-3D Vorschau)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(12, 18, 24, 32).forEach { frames ->
                                    FilterChip(
                                        selected = settings.converterGifFrames == frames,
                                        onClick = { onUpdateSettings { it.copy(converterGifFrames = frames) } },
                                        label = { Text("$frames Frames") }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(320 to "320px Kompakt", 420 to "420px Standard", 560 to "560px HD").forEach { (sz, lbl) ->
                                    FilterChip(
                                        selected = settings.converterGifSizePx == sz,
                                        onClick = { onUpdateSettings { it.copy(converterGifSizePx = sz) } },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                            StudioToggleRow(
                                title = "EXIF & GPS automatisch entfernen",
                                subtitle = "Entfernt Standort- und Kameradaten beim Bild-Umwandeln automatisch",
                                checked = settings.converterAutoStripExif,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(converterAutoStripExif = c) } }
                            )
                            StudioToggleRow(
                                title = "In Unterordner „Exports/“ speichern",
                                subtitle = "Hält deinen Arbeitsordner sauber, indem alle umgewandelten Dateien in Exports/ landen",
                                checked = settings.converterUseExportsSubfolder,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(converterUseExportsSubfolder = c) } }
                            )

                            SettingsSubGroupLabel("3D-CAD Präzision & Winkel-Snap")
                            Text(
                                text = "Winkel-Snap (2-Finger Drehen & Schnell-Drehung)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(45.0f to "45° Grob", 22.5f to "22,5° Standard", 0.5f to "0,5° Fein").forEach { (deg, lbl) ->
                                    FilterChip(
                                        selected = kotlin.math.abs(settings.cadAngleSnapDeg - deg) < 0.1f,
                                        onClick = { onUpdateSettings { it.copy(cadAngleSnapDeg = deg) } },
                                        label = { Text(lbl) },
                                        modifier = Modifier.testTag("settings_cad_angle_${deg.toString().replace('.', '_')}")
                                    )
                                }
                            }
                            Text(
                                text = "Standard-Raster (mm-Genauigkeit)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0.01f to "0,01 mm", 0.10f to "0,10 mm", 0.50f to "0,50 mm", 1.00f to "1,00 mm").forEach { (mm, lbl) ->
                                    FilterChip(
                                        selected = kotlin.math.abs(settings.cadDefaultGridStepMm - mm) < 0.005f,
                                        onClick = { onUpdateSettings { it.copy(cadDefaultGridStepMm = mm) } },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                            Text(
                                text = "Standard-Druckmaterial (Gewicht- & Kostenrechner)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("PLA", "PETG", "ABS", "RESIN").forEach { mat ->
                                    FilterChip(
                                        selected = settings.cadDefaultMaterial.equals(mat, ignoreCase = true),
                                        onClick = { onUpdateSettings { it.copy(cadDefaultMaterial = mat) } },
                                        label = { Text(mat) }
                                    )
                                }
                            }
                            StudioToggleRow(
                                title = "Auto-Ground (Z = 0 mm) bei 3D-Import",
                                subtitle = "Stellt importierte STL/OBJ/STEP-Modelle automatisch bündig auf die Bauplatte",
                                checked = settings.cadAutoGroundOnImport,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(cadAutoGroundOnImport = c) } },
                                showDivider = false
                            )
                            val quickJumpExec = com.example.ui.components.LocalPieMacroExecutor.current
                            if (quickJumpExec != null) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onBack()
                                            quickJumpExec(com.example.ui.components.PieMenuMacro.OPEN_CAD_STUDIO)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("settings_jump_cad_btn")
                                    ) {
                                        Text("→ 3D-CAD Studio", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onBack()
                                            quickJumpExec(com.example.ui.components.PieMenuMacro.OPEN_CONVERTER)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("settings_jump_conv_btn")
                                    ) {
                                        Text("→ Konverter", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onBack()
                                            quickJumpExec(com.example.ui.components.PieMenuMacro.OPEN_VIDEO_STUDIO)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("settings_jump_video_btn")
                                    ) {
                                        Text("→ Multi-Track Studio", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onBack()
                                            quickJumpExec(com.example.ui.components.PieMenuMacro.OPEN_MARKDOWN)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("settings_jump_md_btn")
                                    ) {
                                        Text("→ Markdown & Skripte", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onBack()
                                            quickJumpExec(com.example.ui.components.PieMenuMacro.OPEN_EXPLORER)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("settings_jump_explorer_btn")
                                    ) {
                                        Text("→ Explorer & Pipelines", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onBack()
                                            quickJumpExec(com.example.ui.components.PieMenuMacro.OPEN_COMMAND_PALETTE)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("settings_jump_cmd_btn")
                                    ) {
                                        Text("→ Befehle", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // 5C. LEISTUNG & RENDERING-OPTIMIERUNG
                if (showPerformance) {
                    item(key = "sec_performance") {
                        val activeWorkers = if (settings.perfEcoRenderMode || settings.perfSmartImageCacheMb <= 64) 2 else 3
                        ExpandableSettingsCard(
                            title = "Leistung & Rendering-Optimierung",
                            summary = "Eco ${if (settings.perfEcoRenderMode) "An" else "Aus"} · 3D-LOD ${if (settings.perfLodDuringDrag) "An" else "Aus"} · ${activeWorkers} Worker · Cache ${settings.perfSmartImageCacheMb} MB",
                            icon = Icons.Default.Bolt,
                            iconTint = Color(0xFF34D399),
                            badgeText = if (settings.perfEcoRenderMode) "ECO" else "PRO",
                            expanded = isSectionExpanded("sec_performance"),
                            onToggleExpanded = { toggleSection("sec_performance") },
                            testTag = "settings_sec_performance"
                        ) {
                            StudioToggleRow(
                                title = "Eco-Render-Modus (Akku & GPU sparen)",
                                subtitle = "Reduziert Schatten, doppelte Neon-Glow-Pässe & tiefe Portal-Ebenen für kühle 60fps",
                                checked = settings.perfEcoRenderMode,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(perfEcoRenderMode = c) } }
                            )
                            StudioToggleRow(
                                title = "Interaktives 3D-LOD & Backface-Culling beim Drehen",
                                subtitle = "Verwirft Rückseiten-Dreiecke (~50 % weniger Draw-Calls) & halbiert Segmente beim Ziehen — beim Loslassen sofort volle Präzision",
                                checked = settings.perfLodDuringDrag,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(perfLodDuringDrag = c) } }
                            )
                            StudioToggleRow(
                                title = "Live Performance-HUD einblenden (FPS / ms / Cache)",
                                subtitle = "Kompaktes Echtzeit-Overlay für Bildrate, Frame-Zeit, RAM, Disk-Cache & Datei-Index",
                                checked = settings.perfShowHud,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(perfShowHud = c) } }
                            )
                            Text(
                                text = "Bild- & Textur-Cache-Limit",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(64 to "64 MB (Sparsam)", 96 to "96 MB (Standard)", 128 to "128 MB", 192 to "192 MB (Pro)").forEach { (mb, lbl) ->
                                    FilterChip(
                                        selected = settings.perfSmartImageCacheMb == mb,
                                        onClick = { onUpdateSettings { it.copy(perfSmartImageCacheMb = mb) } },
                                        label = { Text(lbl) },
                                        modifier = Modifier.testTag("settings_cache_mb_$mb")
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0A1F1B),
                                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Aktiv: 3D-CAD Backface-Culling & Depth-Sort, Offscreen-Layer-Caching (Canvas), Persistenter Disk-Cache (Thumbnails + Audio-Waveforms + Video-Filmstrips), Instant-Datei-Index (<10 ms), Speicher-Wächter (${com.example.media.MemoryPressureGuard.lastTrimEventLabel}) & ${activeWorkers} Parallel-Worker.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFA7F3D0),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            var thumbStatsRefresh by remember { mutableStateOf(0) }
                            val thumbStats = remember(thumbStatsRefresh) {
                                com.example.media.PersistentThumbnailDiskCache.getDiskCacheStats(context)
                            }
                            val mediaDiskBytes = remember(thumbStatsRefresh) {
                                com.example.media.MediaTimelineDiskCache.getDiskCacheBytes(context)
                            }
                            val totalMb = String.format(java.util.Locale.GERMANY, "%.2f", (thumbStats.second + mediaDiskBytes) / (1024.0 * 1024.0))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        com.example.media.PersistentThumbnailDiskCache.clearAll(context)
                                        com.example.media.MediaTimelineDiskCache.clearAll(context)
                                        com.example.media.SwipeDeckPreDecoder.clear()
                                        com.example.media.InstantSearchIndexEngine.invalidate()
                                        thumbStatsRefresh++
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("settings_clear_thumb_cache_btn")
                                ) {
                                    Text("Alle Disk-Caches leeren (${thumbStats.first} · $totalMb MB)", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(
                                            perfEcoRenderMode = false,
                                            perfLodDuringDrag = true,
                                            perfSmartImageCacheMb = 96,
                                            cadAngleSnapDeg = 22.5f,
                                            cadDefaultGridStepMm = 0.01f,
                                            pieMenuEnabled = true,
                                            pieMenuShowTriggerPill = true,
                                            pieMenuSizeMode = 1,
                                            threeFingerCommandPaletteEnabled = true,
                                            pieMenuCustomMacrosCsv = com.example.ui.components.PieMenuMacro.DEFAULT_CSV
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("settings_perf_reset_defaults")
                            ) {
                                Icon(Icons.Default.RestartAlt, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Performance & CAD-Defaults zurücksetzen")
                            }
                        }
                    }
                }

                // 6. BILD, DIASHOW & VIDEO
                if (showViewers) {
                    item(key = "sec_viewers") {
                        ExpandableSettingsCard(
                            title = "Bild, Diashow & Video",
                            summary = "Max-Zoom ${settings.imageMaxZoom.toInt()}× · Diashow ${settings.slideshowIntervalSeconds}s · Video ${if (settings.muteVideosDefault) "Stumm" else "Ton"}",
                            icon = Icons.Default.PhotoLibrary,
                            iconTint = Color(0xFF22D3EE),
                            expanded = isSectionExpanded("sec_viewers"),
                            onToggleExpanded = { toggleSection("sec_viewers") },
                            testTag = "settings_sec_viewers"
                        ) {
                            SettingsSubGroupLabel("Bildhintergrund & Zoom")
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0 to "Schwarz", 1 to "Dunkel", 2 to "Weiß").forEach { (idx, lbl) ->
                                    FilterChip(
                                        selected = settings.imageBgIndex == idx,
                                        onClick = { onUpdateSettings { it.copy(imageBgIndex = idx) } },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                            StudioSliderRow(
                                title = "Max. Bild- & Video-Zoom",
                                valueLabel = "${settings.imageMaxZoom.toInt()}×",
                                value = settings.imageMaxZoom,
                                range = 2f..10f,
                                onValueChange = { v -> onUpdateSettings { it.copy(imageMaxZoom = v) } }
                            )
                            StudioSliderRow(
                                title = "Diashow-Intervall",
                                valueLabel = "${settings.slideshowIntervalSeconds} Sek.",
                                value = settings.slideshowIntervalSeconds.toFloat(),
                                range = 2f..20f,
                                onValueChange = { v -> onUpdateSettings { it.copy(slideshowIntervalSeconds = v.toInt()) } }
                            )
                            SettingsSubGroupLabel("Video-Verhalten")
                            StudioToggleRow(
                                title = "Videos standardmäßig stumm",
                                subtitle = "Lässt Hintergrundmusik beim Video-Sichten ungestört",
                                checked = settings.muteVideosDefault,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(muteVideosDefault = c) } }
                            )
                            StudioToggleRow(
                                title = "Videos in Endlosschleife",
                                subtitle = "Wiederholt den aktuellen Clip automatisch",
                                checked = settings.videoLoopDefault,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(videoLoopDefault = c) } }
                            )
                            StudioToggleRow(
                                title = "Musik im Video-Modus pausieren",
                                subtitle = "Standard AUS: Musik läuft parallel zum Video weiter",
                                checked = settings.pauseMusicInVideo,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(pauseMusicInVideo = c) } }
                            )
                            StudioToggleRow(
                                title = "Video bei Text-Overlay pausieren",
                                subtitle = "Standard AUS: Video läuft transparent hinter dem Text weiter",
                                checked = settings.pauseVideoOnTextOverlay,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(pauseVideoOnTextOverlay = c) } },
                                showDivider = false
                            )
                        }
                    }
                }

                // 7. TEXT-OVERLAY
                if (showText) {
                    item(key = "sec_text") {
                        val toneLabel = listOf("Obsidian", "Warm", "Sepia", "Mitternacht").getOrElse(settings.textBgColorIndex) { "Obsidian" }
                        ExpandableSettingsCard(
                            title = "Text-Overlay (Einheit B)",
                            summary = "Deckkraft ${(settings.textFieldAlpha * 100).toInt()}% · Ton $toneLabel · Hintergrund ${if (settings.textKeepBackground) "An" else "Aus"}",
                            icon = Icons.Default.TextFields,
                            iconTint = Color(0xFFFB923C),
                            expanded = isSectionExpanded("sec_text"),
                            onToggleExpanded = { toggleSection("sec_text") },
                            testTag = "settings_sec_text"
                        ) {
                            StudioSliderRow(
                                title = "Textfeld-Deckkraft",
                                valueLabel = "${(settings.textFieldAlpha * 100).toInt()}%",
                                value = settings.textFieldAlpha,
                                range = 0.15f..0.95f,
                                onValueChange = { v -> onUpdateSettings { it.copy(textFieldAlpha = v) } }
                            )
                            StudioToggleRow(
                                title = "Bild/Video hinter Text behalten",
                                subtitle = "Standard AN: Aktives Medium bleibt transparent sichtbar",
                                checked = settings.textKeepBackground,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(textKeepBackground = c) } }
                            )
                            SettingsSubGroupLabel("Textfeld-Hintergrundton")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0 to "Obsidian", 1 to "Warm", 2 to "Sepia", 3 to "Mitternacht").forEach { (idx, lbl) ->
                                    FilterChip(
                                        selected = settings.textBgColorIndex == idx,
                                        onClick = { onUpdateSettings { it.copy(textBgColorIndex = idx) } },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 8. DATEIMANAGER, GALERIE & BACKUP
                if (showExplorer) {
                    item(key = "sec_fm_profile") {
                        val aspectLbl = when (settings.fmGridAspectMode) {
                            3 -> "Original"
                            1 -> "4:5"
                            2 -> "16:9"
                            else -> "1:1"
                        }
                        ExpandableSettingsCard(
                            title = "Dateimanager, Galerie & Backup",
                            summary = "${settings.fmGridColumns}× Grid ($aspectLbl) · Split ${if (settings.fmSplitScreen) "An" else "Aus"} · Papierkorb ${if (settings.fmUseTrash) "An" else "Aus"}",
                            icon = Icons.Default.FolderOpen,
                            iconTint = Color(0xFFFBBF24),
                            badgeText = "${settings.fmGridColumns}×",
                            expanded = isSectionExpanded("sec_fm_profile"),
                            onToggleExpanded = { toggleSection("sec_fm_profile") },
                            testTag = "settings_sec_fm_profile"
                        ) {
                            SettingsSubGroupLabel("Galerie & Ansicht")
                            StudioToggleRow(
                                title = "Split-Screen (2 Ordner gleichzeitig)",
                                subtitle = "Öffnet zwei unabhängige Explorer-Fenster zum direkten Kopieren & Verschieben",
                                checked = settings.fmSplitScreen,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmSplitScreen = c) } }
                            )
                            StudioToggleRow(
                                title = "Rasteransicht (Grid)",
                                subtitle = "Zeigt Dateien im Dateimanager als Kacheln",
                                checked = settings.fmGridView,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmGridView = c) } }
                            )
                            Text(
                                text = "Galerie-Spaltenzahl (1 = Groß … 6 = Übersicht)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                (1..6).forEach { cols ->
                                    FilterChip(
                                        selected = settings.fmGridColumns == cols,
                                        onClick = { onUpdateSettings { it.copy(fmGridColumns = cols) } },
                                        label = { Text("${cols}×") }
                                    )
                                }
                            }
                            Text(
                                text = "Galerie-Kachelformat (Original-Profil zeigt Hochkant & Quer echt)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    3 to "Original-Profil",
                                    0 to "1:1 Quadrat",
                                    1 to "4:5 Hoch",
                                    2 to "16:9 Breit"
                                ).forEach { (mode, lbl) ->
                                    FilterChip(
                                        selected = settings.fmGridAspectMode == mode,
                                        onClick = { onUpdateSettings { it.copy(fmGridAspectMode = mode) } },
                                        label = { Text(lbl) }
                                    )
                                }
                            }

                            SettingsSubGroupLabel("Auto-Floating-Presets im Dateiexplorer")
                            StudioToggleRow(
                                title = "Dateiexplorer automatisch erkennen",
                                subtitle = "Zeigt im Explorer automatisch voreingestellte Floating-Buttons (1-Tap Wechsel zu Playlists möglich)",
                                checked = settings.explorerAutoFloatingPresets,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(explorerAutoFloatingPresets = c) } }
                            )
                            if (settings.explorerAutoFloatingPresets) {
                                val activePresets = remember(settings.explorerFloatingPresetsCsv) {
                                    com.example.data.ExplorerFloatingPreset.parseCsv(settings.explorerFloatingPresetsCsv)
                                }
                                Text(
                                    text = "Aktive Explorer-Floating-Buttons (${activePresets.size} aktiv)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFCBD5E1),
                                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    com.example.data.ExplorerFloatingPreset.entries.forEach { preset ->
                                        val isActive = preset in activePresets
                                        FilterChip(
                                            selected = isActive,
                                            onClick = {
                                                val updated = if (isActive) {
                                                    if (activePresets.size > 1) activePresets - preset else activePresets
                                                } else {
                                                    activePresets + preset
                                                }
                                                onUpdateSettings {
                                                    it.copy(
                                                        explorerFloatingPresetsCsv = com.example.data.ExplorerFloatingPreset.toCsv(updated)
                                                    )
                                                }
                                            },
                                            label = { Text(preset.shortLabel) },
                                            modifier = Modifier.testTag("settings_exp_preset_${preset.key.lowercase()}")
                                        )
                                    }
                                }
                                if (settings.explorerFloatingOffsetX != 0f || settings.explorerFloatingOffsetY != 0f) {
                                    TextButton(
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(explorerFloatingOffsetX = 0f, explorerFloatingOffsetY = 0f)
                                            }
                                        },
                                        modifier = Modifier.testTag("settings_exp_preset_reset_pos")
                                    ) {
                                        Text("Explorer-Preset-Position zurücksetzen")
                                    }
                                }
                            }

                            SettingsSubGroupLabel("Details & Sortierung")
                            StudioToggleRow(
                                title = "Ordner immer oben anzeigen",
                                subtitle = "Sortiert Unterordner vor einzelnen Dateien",
                                checked = settings.fmFoldersFirst,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmFoldersFirst = c) } }
                            )
                            StudioToggleRow(
                                title = "Dateigröße anzeigen",
                                subtitle = "Zeigt KB / MB unter jedem Eintrag",
                                checked = settings.fmShowFileSize,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmShowFileSize = c) } }
                            )
                            StudioToggleRow(
                                title = "Änderungsdatum anzeigen",
                                subtitle = "Zeigt Datum & Uhrzeit in der Dateiliste",
                                checked = settings.fmShowFileDate,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmShowFileDate = c) } }
                            )
                            StudioToggleRow(
                                title = "Dateiendungen anzeigen",
                                subtitle = "Zeigt .mp3, .mp4, .jpg, .m3u am Dateinamen",
                                checked = settings.fmShowExtensions,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmShowExtensions = c) } }
                            )
                            StudioToggleRow(
                                title = "Versteckte Dateien anzeigen",
                                subtitle = "Dateien die mit einem Punkt beginnen",
                                checked = settings.fmShowHidden,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmShowHidden = c) } }
                            )

                            SettingsSubGroupLabel("Sicherheit, Reparatur & Profil-Backup")
                            StudioToggleRow(
                                title = "Papierkorb (.Trash) verwenden",
                                subtitle = "Gelöschte Dateien sicher zwischenlagern & wiederherstellen",
                                checked = settings.fmUseTrash,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmUseTrash = c) } }
                            )
                            StudioToggleRow(
                                title = "Vor dem Löschen bestätigen",
                                subtitle = "Sicherheitsabfrage im Dateimanager",
                                checked = settings.fmConfirmDelete,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmConfirmDelete = c) } }
                            )
                            StudioToggleRow(
                                title = "Fehlende Quellen automatisch finden",
                                subtitle = "Sucht verschobene/umbenannte Dateien bei Playlist-Kopien automatisch",
                                checked = settings.fmAutoRepairSources,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmAutoRepairSources = c) } },
                                showDivider = false
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = onRunGlobalAutoRepair,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("settings_auto_repair_all")
                            ) {
                                Icon(Icons.Default.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Alle Quellen & Playlists automatisch prüfen")
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onExportProfileJson,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("settings_export_json")
                                ) {
                                    Icon(Icons.Default.Upload, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export JSON")
                                }
                                OutlinedButton(
                                    onClick = onImportProfileJson,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("settings_import_json")
                                ) {
                                    Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import JSON")
                                }
                            }
                        }
                    }
                }

                // 9. BERECHTIGUNGEN & GERÄTEZUGRIFF
                if (showPermissions) {
                    item(key = "permissions_center") {
                        ExpandableSettingsCard(
                            title = "Berechtigungen & Gerätezugriff",
                            summary = "$grantedRuntimeCount/3 Geräte-Rechte aktiv · $linkedDeviceFolderCount verknüpfte Ordner",
                            icon = Icons.Default.Security,
                            iconTint = Color(0xFF34D399),
                            badgeText = "$grantedRuntimeCount/3",
                            expanded = isSectionExpanded("permissions_center"),
                            onToggleExpanded = { toggleSection("permissions_center") },
                            testTag = "settings_sec_permissions"
                        ) {
                            PermissionStatusRow(
                                icon = Icons.Default.Folder,
                                title = "Geräte-Ordner (DCIM, Downloads…)",
                                subtitle = if (linkedDeviceFolderCount > 0) {
                                    "$linkedDeviceFolderCount dauerhaft verknüpfte Ordner · Automatischer Abgleich"
                                } else {
                                    "Dauerhafter sicherer Ordner-Zugriff per Android-Auswahl (SAF)"
                                },
                                isGranted = linkedDeviceFolderCount > 0,
                                grantedLabel = "$linkedDeviceFolderCount aktiv",
                                actionLabel = "+ Ordner",
                                testTag = "perm_link_folder_btn",
                                onAction = onLinkDeviceFolder
                            )
                            PermissionStatusRow(
                                icon = Icons.Default.Mic,
                                title = "Mikrofon (Sprachmemos)",
                                subtitle = "Für direkte Sprachnotizen in Bibliothek & Audio-Editor",
                                isGranted = micGranted,
                                grantedLabel = "Aktiv",
                                actionLabel = "Freigeben",
                                testTag = "perm_mic_btn",
                                onAction = onRequestMicPermission
                            )
                            PermissionStatusRow(
                                icon = Icons.Default.CameraAlt,
                                title = "Kamera (Schnell-Foto & Video)",
                                subtitle = "Für Sofort-Aufnahmen direkt in deine Galerie & Ideensammlung",
                                isGranted = cameraGranted,
                                grantedLabel = "Aktiv",
                                actionLabel = "Freigeben",
                                testTag = "perm_camera_btn",
                                onAction = onRequestCameraPermission
                            )
                            PermissionStatusRow(
                                icon = Icons.Default.Notifications,
                                title = "Benachrichtigungen (Sperrbildschirm)",
                                subtitle = "Audio-Steuerung (Play/Pause/Weiter) auf dem Sperrbildschirm",
                                isGranted = notifGranted,
                                grantedLabel = "Aktiv",
                                actionLabel = "Freigeben",
                                testTag = "perm_notif_btn",
                                onAction = onRequestNotificationPermission
                            )
                            PermissionStatusRow(
                                icon = Icons.Default.Share,
                                title = "Teilen an SwipeDeck",
                                subtitle = "Fotos, Videos, Sprachnachrichten & Texte aus anderen Apps empfangen",
                                isGranted = true,
                                grantedLabel = "Immer bereit",
                                actionLabel = "",
                                testTag = "perm_share_info",
                                onAction = {}
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onRequestAllPermissions,
                                    enabled = !micGranted || !cameraGranted || !notifGranted,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("perm_request_all_btn")
                                ) {
                                    Icon(Icons.Default.Security, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (micGranted && cameraGranted && notifGranted) "Alle aktiv" else "Alle freigeben",
                                        maxLines = 1
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                        runCatching { context.startActivity(intent) }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("perm_open_system_settings_btn")
                                ) {
                                    Text("System", maxLines = 1)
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
private fun PermissionStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    isGranted: Boolean,
    grantedLabel: String,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (isGranted) Color(0xFF34D399).copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isGranted) Color(0xFF34D399) else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isGranted && actionLabel != "+ Ordner") {
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF34D399).copy(alpha = 0.18f),
                modifier = Modifier.testTag(testTag)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Check, null, tint = Color(0xFF34D399), modifier = Modifier.size(13.dp))
                    Text(
                        text = grantedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF34D399)
                    )
                }
            }
        } else if (actionLabel.isNotBlank()) {
            OutlinedButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

/**
 * Free HSV Accent Color Picker + curated quick studio swatches (per user Roadmap decision #3).
 */
@Composable
private fun FreeAccentColorPicker(
    currentColorHex: Long,
    onColorSelected: (Long) -> Unit
) {
    val initialHsv = remember(currentColorHex) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(Color(currentColorHex).toArgb(), hsv)
        hsv
    }
    var hue by remember(currentColorHex) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(currentColorHex) { mutableFloatStateOf(initialHsv[1].coerceIn(0.25f, 1f)) }
    var value by remember(currentColorHex) { mutableFloatStateOf(initialHsv[2].coerceIn(0.45f, 1f)) }

    fun emitColor(h: Float, s: Float, v: Float) {
        val argb = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        onColorSelected(argb.toLong() and 0xFFFFFFFFL)
    }

    val previewColor = Color(currentColorHex)
    val hexText = remember(currentColorHex) {
        String.format("#%06X", (currentColorHex and 0xFFFFFFL))
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(previewColor)
                    .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Freier Akzentfarb-Wähler", style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(
                    text = hexText,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = previewColor
                )
            }
        }

        // Rainbow Hue bar + slider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFF3B30),
                            Color(0xFFFF9500),
                            Color(0xFFFFCC00),
                            Color(0xFF34C759),
                            Color(0xFF00C7BE),
                            Color(0xFF007AFF),
                            Color(0xFFAF52DE),
                            Color(0xFFFF2D55),
                            Color(0xFFFF3B30)
                        )
                    )
                )
        )
        Slider(
            value = hue,
            onValueChange = {
                hue = it
                emitColor(hue, sat, value)
            },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(thumbColor = previewColor, activeTrackColor = previewColor),
            modifier = Modifier.height(28.dp).testTag("accent_hue_slider")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Sättigung ${(sat * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = sat,
                    onValueChange = {
                        sat = it
                        emitColor(hue, sat, value)
                    },
                    valueRange = 0.25f..1f,
                    modifier = Modifier.height(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Leuchtkraft ${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = value,
                    onValueChange = {
                        value = it
                        emitColor(hue, sat, value)
                    },
                    valueRange = 0.45f..1f,
                    modifier = Modifier.height(26.dp)
                )
            }
        }

        // Quick studio swatches
        val swatches = listOf(
            0xFFFF8A3DL, 0xFF22D3EEL, 0xFF34D399L, 0xFFA78BFAL,
            0xFFFF4D6DL, 0xFFFBBF24L, 0xFF60A5FAL, 0xFFF472B6L
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            swatches.forEach { sw ->
                val isCurrent = (sw and 0xFFFFFFL) == (currentColorHex and 0xFFFFFFL)
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(sw))
                        .border(
                            width = if (isCurrent) 2.5.dp else 1.dp,
                            color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.2f),
                            shape = CircleShape
                        )
                        .clickable { onColorSelected(sw) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isCurrent) Icon(Icons.Default.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/**
 * Dedicated Playlist & Folder Manager (creating, enabling/disabling with never-zero invariant,
 * choosing per-playlist AssignmentAction, and deleting non-Favoriten playlists).
 */
@Composable
fun PlaylistManagerPanel(
    playlists: List<CollectionWithCount>,
    mediaThumbnails: List<MediaFileEntity>,
    settings: AppSettings,
    onSaveButtonDraft: (FloatingButtonDraft) -> Unit,
    onToggleFloating: (Long, Boolean) -> Unit,
    onChangeAction: (Long, AssignmentAction) -> Unit,
    onUpdateFolder: (Long, String) -> Unit,
    onUpdateColor: (Long, Long) -> Unit,
    onConvertPlaylistToCopies: (MediaCollectionEntity, PlaylistToCopiesOptions) -> Unit,
    onRunGlobalAutoRepair: () -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCollection by remember { mutableStateOf<MediaCollectionEntity?>(null) }
    var editingFolderFor by remember { mutableStateOf<MediaCollectionEntity?>(null) }
    var convertingPlaylist by remember { mutableStateOf<MediaCollectionEntity?>(null) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("playlist_mgr_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Playlists & Ziel-Ordner",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Jede Playlist hat eine eigene Ablage-Art & Floating-Icon",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRunGlobalAutoRepair,
                    modifier = Modifier.testTag("playlist_mgr_auto_repair")
                ) {
                    Icon(Icons.Default.AutoFixHigh, "Quellen prüfen & reparieren", tint = MaterialTheme.colorScheme.primary)
                }
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("playlist_mgr_create")
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Neu")
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(playlists, key = { it.collection.id }) { item ->
                    val col = item.collection
                    val tint = Color(col.colorHex)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF111624),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CollectionBadgeAvatar(
                                    iconKey = col.iconKey,
                                    kind = col.kind,
                                    accentColor = tint,
                                    isActive = col.isPinnedFloating,
                                    size = 46.dp,
                                    contentDescription = col.name,
                                    modifier = Modifier.clickable { editingCollection = col }
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = col.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (col.isFavorites) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(Icons.Default.Favorite, null, tint = tint, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    Text(
                                        text = "${item.itemCount} Elemente · ${col.kind.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { editingCollection = col },
                                    modifier = Modifier.testTag("playlist_edit_${col.id}")
                                ) {
                                    Icon(Icons.Default.Edit, "Icon & Button bearbeiten", tint = tint)
                                }
                                Switch(
                                    checked = col.isPinnedFloating,
                                    onCheckedChange = { onToggleFloating(col.id, it) }
                                )
                                if (!col.isFavorites) {
                                    IconButton(onClick = { onDeletePlaylist(col.id) }) {
                                        Icon(Icons.Default.Delete, "Löschen", tint = Color(0xFFFB7185))
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            // Per-playlist AssignmentAction selector
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AssignmentAction.entries.forEach { act ->
                                    FilterChip(
                                        selected = col.assignmentAction == act,
                                        onClick = { onChangeAction(col.id, act) },
                                        label = { Text(act.shortLabel, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            // Inline color dots + clickable target folder path
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val quickColors = listOf(
                                    0xFFFF4D6DL, 0xFFFF8A3DL, 0xFFFBBF24L,
                                    0xFF34D399L, 0xFF22D3EEL, 0xFFA78BFAL
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    quickColors.forEach { c ->
                                        val isCur = (c and 0xFFFFFFL) == (col.colorHex and 0xFFFFFFL)
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Color(c))
                                                .border(
                                                    width = if (isCur) 2.dp else 1.dp,
                                                    color = if (isCur) Color.White else Color.White.copy(alpha = 0.25f),
                                                    shape = CircleShape
                                                )
                                                .clickable { onUpdateColor(col.id, c) }
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    onClick = { editingFolderFor = col },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.06f),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Folder, null, tint = tint, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = col.folderPath.substringAfterLast('/').ifBlank { col.name },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (item.itemCount > 0) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { convertingPlaylist = col },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("playlist_to_copies_${col.id}")
                                ) {
                                    Icon(Icons.Default.ContentCopy, null, tint = tint, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("In Kopien umwandeln (inkl. Auto-Quellsuche)", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingFolderFor?.let { col ->
        var folderInput by remember(col.id) { mutableStateOf(col.folderPath) }
        AlertDialog(
            onDismissRequest = { editingFolderFor = null },
            title = { Text("Zielordner für „${col.name}“") },
            text = {
                OutlinedTextField(
                    value = folderInput,
                    onValueChange = { folderInput = it },
                    label = { Text("Ordnerpfad") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (folderInput.isNotBlank()) {
                            onUpdateFolder(col.id, folderInput)
                            editingFolderFor = null
                        }
                    }
                ) { Text("Speichern") }
            },
            dismissButton = {
                TextButton(onClick = { editingFolderFor = null }) { Text("Abbrechen") }
            }
        )
    }

    if (showCreateDialog) {
        FloatingButtonDesignerDialog(
            initialCollection = null,
            mediaThumbnails = mediaThumbnails,
            onDismiss = { showCreateDialog = false },
            onConfirm = { draft ->
                onSaveButtonDraft(draft)
                showCreateDialog = false
            }
        )
    }

    editingCollection?.let { target ->
        FloatingButtonDesignerDialog(
            initialCollection = target,
            mediaThumbnails = mediaThumbnails,
            onDismiss = { editingCollection = null },
            onConfirm = { draft ->
                onSaveButtonDraft(draft)
                editingCollection = null
            }
        )
    }

    convertingPlaylist?.let { col ->
        PlaylistToCopiesDialog(
            sourceTitle = col.name,
            defaultFolderName = "${col.name}_Kopien",
            defaultDuplicatePolicy = settings.duplicatePolicy,
            defaultAutoRepair = settings.fmAutoRepairSources,
            showSwitchToCopyToggle = true,
            onConfirm = { opts ->
                onConvertPlaylistToCopies(col, opts)
                convertingPlaylist = null
            },
            onDismiss = { convertingPlaylist = null }
        )
    }
}

/**
 * Z1 / Decision #9 Popup: Shown on first assignment to a playlist with AssignmentAction.UNSET.
 */
@Composable
fun FirstAssignActionDialog(
    playlist: MediaCollectionEntity,
    itemCount: Int,
    onSelectAction: (AssignmentAction) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ablage-Art für „${playlist.name}“") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Wie sollen $itemCount Medium/Medien künftig in „${playlist.name}“ gespeichert werden?",
                    style = MaterialTheme.typography.bodyMedium
                )
                ActionChoiceCard(
                    title = "Kopie in Ordner",
                    subtitle = "Kopiert echte Dateien in Playlists/${playlist.name}/ (Overlay-Kopie beim Ziehen)",
                    onClick = { onSelectAction(AssignmentAction.COPY) }
                )
                ActionChoiceCard(
                    title = "In Ordner verschieben",
                    subtitle = "Verschiebt Original direkt in den Ordner (Medium schrumpft beim Ziehen hinein)",
                    onClick = { onSelectAction(AssignmentAction.MOVE) }
                )
                ActionChoiceCard(
                    title = "Merkliste (${playlist.name}.m3u)",
                    subtitle = "Schreibt schlanke .m3u-Einträge ohne doppelten Speicher",
                    onClick = { onSelectAction(AssignmentAction.M3U) }
                )
                ActionChoiceCard(
                    title = "Nur App-Verknüpfung",
                    subtitle = "Rein in der App-Datenbank ohne Dateisystem-Änderung",
                    onClick = { onSelectAction(AssignmentAction.REFERENCE) }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * Z4 Popup: Shown when unassigning a file from a COPY playlist if the real copy exists on disk.
 */
@Composable
fun ConfirmDeleteCopyDialog(
    fileName: String,
    playlistName: String,
    onKeepCopy: () -> Unit,
    onDeleteCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kopie auch löschen?") },
        text = {
            Text("„$fileName“ liegt als echte Kopie im Ordner „$playlistName“. Soll die Kopie auf dem Speicher ebenfalls gelöscht werden?")
        },
        confirmButton = {
            Button(
                onClick = onDeleteCopy,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))
            ) { Text("Ja, Kopie löschen") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
                OutlinedButton(onClick = onKeepCopy) { Text("Nur entfernen") }
            }
        }
    )
}

@Composable
private fun ActionChoiceCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF171E30),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF111624),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderSettingRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(30.dp)
        )
    }
}

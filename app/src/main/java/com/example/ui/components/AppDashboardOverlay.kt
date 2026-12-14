package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.RamTelemetryState
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Single sleek, draggable Floating Hub Button.
 * - Short Tap: Opens the full App-Functions Dashboard to pick any module/tool.
 * - Hold (650ms): Opens Settings directly.
 * - Drag: Freely repositionable with saved coordinates across sessions.
 */
@Composable
fun FloatingDashboardTriggerButton(
    activeMode: String,
    runningTimerCount: Int,
    savedOffsetX: Float,
    savedOffsetY: Float,
    iconSizeDp: Int = 54,
    showLabel: Boolean = false,
    locked: Boolean = false,
    snapToGrid: Boolean = false,
    showDragNameBadge: Boolean = true,
    hapticEnabled: Boolean = true,
    onOpenDashboard: () -> Unit,
    onHoldSettings: () -> Unit,
    onOffsetSaved: (Float, Float) -> Unit,
    onUserInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    var dx by remember(savedOffsetX) { mutableFloatStateOf(savedOffsetX) }
    var dy by remember(savedOffsetY) { mutableFloatStateOf(savedOffsetY) }
    var isDragging by remember { mutableStateOf(false) }
    val sizeDp = iconSizeDp.coerceIn(48, 68).dp

    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier
            .zIndex(if (isDragging) 25f else 0f)
            .offset { IntOffset(dx.roundToInt(), dy.roundToInt()) }
    ) {
        UniversalFloatingDragBadge(
            visible = isDragging && showDragNameBadge,
            label = "Dashboard-Hub",
            accentColor = accent
        )

        UniversalFloatingOrb(
            icon = Icons.Filled.Apps,
            contentDescription = "Alle Funktionen & Dashboard öffnen",
            accentColor = accent,
            sizeDp = sizeDp,
            isHighlighted = true,
            isDragging = isDragging,
            badgeText = if (runningTimerCount > 0) runningTimerCount.toString() else null,
            badgeBgColor = Color(0xFF34D399),
            badgeTextColor = Color(0xFF071018),
            showLabel = showLabel,
            labelText = dashboardModeShortLabel(activeMode),
            modifier = Modifier
                .universalFloatingGestures(
                    gestureKey = "dashboard_hub_trigger",
                    locked = locked,
                    hapticEnabled = hapticEnabled,
                    holdDurationMs = 650L,
                    onInteraction = onUserInteraction,
                    onDragStart = { isDragging = true },
                    onDragDelta = { deltaX, deltaY ->
                        dx = (dx + deltaX).coerceIn(-60f, 680f)
                        dy = (dy + deltaY).coerceIn(-520f, 520f)
                    },
                    onDragEnd = {
                        isDragging = false
                        val fx = if (snapToGrid) snapFloatingOffset(dx) else dx
                        val fy = if (snapToGrid) snapFloatingOffset(dy) else dy
                        dx = fx
                        dy = fy
                        onOffsetSaved(fx, fy)
                    },
                    onTap = onOpenDashboard,
                    onHold = onHoldSettings
                )
                .testTag("floating_dashboard_trigger_btn")
        )
    }
}

private fun dashboardModeShortLabel(activeMode: String): String = when (activeMode) {
    "IMAGE" -> "Bilder"
    "VIDEO" -> "Videos"
    "AUDIO" -> "Audio"
    "TEXT" -> "Text"
    "MD" -> "Markdown"
    "DECK" -> "4× Deck"
    "STUDIO" -> "Studio"
    "WEB" -> "Web"
    "KITCHEN" -> "Küche"
    "TOOLS" -> "Alltag"
    "CAD" -> "CAD"
    "AUDIO_TOOLBOX" -> "3D/8D"
    "INFINITY_CANVAS" -> "∞ Malen"
    "QR_COLOR" -> "QR & Farbe"
    "FILES" -> "Explorer"
    "SETTINGS" -> "Setup"
    else -> "Hub"
}

data class DashboardRecentItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val routeKey: String,
    val filePath: String = ""
)

private data class DashboardTileItem(
    val routeKey: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val badge: String? = null
)

private data class DashboardCategoryGroup(
    val title: String,
    val items: List<DashboardTileItem>
)

/**
 * Fullscreen Obsidian Dashboard launched from the single Floating Hub Button.
 * Features Pinned Favorites, Recent Items quick-resume, 1-Tap ZIP Backup, instant search, and live RAM indicator.
 */
@Composable
fun AppFunctionsDashboardOverlay(
    activeMode: String,
    runningTimerCount: Int,
    ramTelemetry: RamTelemetryState,
    pinnedRoutes: Set<String> = setOf("FILES", "CAD", "INFINITY_CANVAS", "AUDIO_TOOLBOX", "QR_COLOR"),
    floatingRoutes: Set<String> = emptySet(),
    radialGroupEnabled: Boolean = true,
    recentItems: List<DashboardRecentItem> = emptyList(),
    allSearchableItems: List<DashboardRecentItem> = emptyList(),
    onTogglePinRoute: (String) -> Unit = {},
    onToggleFloatingRoute: (String) -> Unit = {},
    onToggleRadialGroup: () -> Unit = {},
    onApplyFloatingProfile: (String) -> Unit = {},
    onSelectRecentItem: (DashboardRecentItem) -> Unit = {},
    onExportWorkspaceZip: () -> Unit = {},
    onRestoreWorkspaceZip: (Uri) -> Unit = {},
    onSelectRoute: (String) -> Unit,
    onOptimizeRamNow: () -> Unit,
    onOpenMiniAppSwitcher: () -> Unit = {},
    onOpenDropBridge: () -> Unit = {},
    onOpenCrossLinks: () -> Unit = {},
    onOpenResourceAndVault: () -> Unit = {},
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val restoreZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onRestoreWorkspaceZip(uri)
    }

    var searchQuery by remember { mutableStateOf("") }
    var dashboardMode by remember { mutableStateOf("ALL") } // ALL | MEDIA | SLIM
    var showGestureGuide by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary

    val groups = remember(runningTimerCount) {
        listOf(
            DashboardCategoryGroup(
                title = "Medien, Galerie & Dateiexplorer",
                items = listOf(
                    DashboardTileItem("FILES", "Dateiexplorer", "Original-Profil Galerie & Ordner", Icons.Filled.FolderOpen, Color(0xFFFBBF24)),
                    DashboardTileItem("IMAGE", "Bilder", "Vollbild-Viewer & Diashow", Icons.Filled.Image, Color(0xFF38BDF8)),
                    DashboardTileItem("VIDEO", "Videos", "Video-Player & Steuerung", Icons.Filled.Videocam, Color(0xFFA855F7)),
                    DashboardTileItem("AUDIO", "Audio-Player", "Musik-Liste & Wiedergabe", Icons.Filled.AudioFile, Color(0xFF34D399)),
                    DashboardTileItem("DECK", "4× Sortier-Deck", "4-Wege Swipe-Sortierer", Icons.Filled.Dashboard, Color(0xFFF97316)),
                    DashboardTileItem("TEXT", "Text-Overlay", "Transparentes Lese-Overlay", Icons.Filled.Description, Color(0xFF60A5FA))
                )
            ),
            DashboardCategoryGroup(
                title = "Kreativ-Studio, 3D/8D, CAD & Unendlichkeit",
                items = listOf(
                    DashboardTileItem("STUDIO", "Multi-Spur-Studio", "Video-, Bild- & Audio-Schnitt", Icons.Filled.Layers, Color(0xFFEC4899)),
                    DashboardTileItem("CAD", "Infinity CAD (0,1 mm)", "Zahnrad, Ausrichten, Druck-Calc", Icons.Filled.ViewInAr, Color(0xFF2DD4BF)),
                    DashboardTileItem("LIBRARY_3D", "3D-Bibliothek & GIF", "STL/OBJ/STEP Viewer ↔ 3D-CAD", Icons.Filled.ViewInAr, Color(0xFF38BDF8)),
                    DashboardTileItem("CONVERTER", "Datei-Konverter & Pipelines", "Bild/PDF/Video/Audio/MD/3D → Datei", Icons.Filled.SwapHoriz, Color(0xFF38BDF8)),
                    DashboardTileItem("INFINITY_CANVAS", "Infinity Canvas ∞", "Formen, Text, Pipette, Zeitraffer", Icons.Filled.AllInclusive, Color(0xFFC084FC)),
                    DashboardTileItem("AUDIO_TOOLBOX", "3D/8D Audio & Tools", "Slowed/Nightcore, 4-Spur Looper", Icons.Filled.SurroundSound, Color(0xFF8B5CF6)),
                    DashboardTileItem("QR_COLOR", "QR & Farb-Studio", "Live-Scanner, Druck-Karten, Farbe", Icons.Filled.QrCode2, Color(0xFF34D399)),
                    DashboardTileItem("WEB", "Web-Canvas", "Drag-&-Drop HTML-Baukasten", Icons.Filled.Language, Color(0xFF06B6D4)),
                    DashboardTileItem("WEB_BROWSER", "Offline-Browser", "Lokale HTML / ZIM ansehen", Icons.Filled.Public, Color(0xFF22D3EE)),
                    DashboardTileItem("MD", "Markdown-Editor", "Notizen & Mehr-Tab-Workspace", Icons.Filled.EditNote, Color(0xFF818CF8))
                )
            ),
            DashboardCategoryGroup(
                title = "Küche, Food-Prep & Zeit",
                items = listOf(
                    DashboardTileItem("KITCHEN_RECIPE", "Rezepte & Nährwerte", "Kalorien, Makros & Personen", Icons.Filled.RestaurantMenu, Color(0xFF10B981)),
                    DashboardTileItem("KITCHEN_PREP", "Wochen-Food-Prep", "Wochenplan & Haltbarkeit", Icons.Filled.CalendarMonth, Color(0xFF34D399)),
                    DashboardTileItem(
                        "KITCHEN_TIMERS",
                        "Multi-Timer & Wecker",
                        "Parallele Timer & Wecker",
                        Icons.Filled.Timer,
                        Color(0xFFF59E0B),
                        badge = if (runningTimerCount > 0) "$runningTimerCount aktiv" else null
                    )
                )
            ),
            DashboardCategoryGroup(
                title = "Alltags-Hub (Offline & RAM-sparend)",
                items = listOf(
                    DashboardTileItem("TOOLS_SHOPPING", "Einkauf & To-Do", "Einkaufsliste & Tagesaufgaben", Icons.Filled.ShoppingCart, Color(0xFF34D399)),
                    DashboardTileItem("TOOLS_BUDGET", "Haushaltsbuch", "Budget, Ausgaben & .md-Bericht", Icons.Filled.AccountBalanceWallet, Color(0xFF38BDF8)),
                    DashboardTileItem("TOOLS_CALC", "Rechner & Umrechner", "Wissenschaftlich & Küche", Icons.Filled.Calculate, Color(0xFFA78BFA)),
                    DashboardTileItem("TOOLS_READER", "PDF & E-Book-Reader", "PDF, EPUB, MD & TXT lesen", Icons.Filled.MenuBook, Color(0xFFF87171)),
                    DashboardTileItem("TOOLS_SENSORS", "Hardware-Sensoren", "Wasserwaage, Kompass, Lux, dB", Icons.Filled.Explore, Color(0xFFFBBF24))
                )
            ),
            DashboardCategoryGroup(
                title = "Steuerung, Aufnahme & System",
                items = listOf(
                    DashboardTileItem("PLAYLISTS", "Playlists & Buttons", "Floating-Buttons verwalten", Icons.Filled.QueueMusic, Color(0xFFF472B6)),
                    DashboardTileItem("CAPTURE_SETTINGS", "Aufnahme-Hub", "Screen, Audio & Preset-Buttons", Icons.Filled.RadioButtonChecked, Color(0xFFEF4444)),
                    DashboardTileItem("SETTINGS", "Einstellungen", "Design, Gesten, Explorer & RAM", Icons.Filled.Settings, Color(0xFF94A3B8))
                )
            )
        )
    }

    val allTilesByKey = remember(groups) {
        groups.flatMap { it.items }.associateBy { it.routeKey }
    }
    val pinnedTiles = remember(allTilesByKey, pinnedRoutes) {
        pinnedRoutes.mapNotNull { allTilesByKey[it] }
    }

    val filteredGroups = remember(groups, searchQuery, dashboardMode) {
        val q = searchQuery.trim().lowercase()
        val modeFiltered = when {
            q.isNotEmpty() || dashboardMode == "ALL" -> groups
            dashboardMode == "MEDIA" -> groups.filterIndexed { idx, _ -> idx == 0 || idx == 4 }
            else -> listOfNotNull(groups.firstOrNull(), groups.lastOrNull())
        }
        if (q.isEmpty()) modeFiltered
        else modeFiltered.mapNotNull { g ->
            val hits = g.items.filter {
                it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
            }
            if (hits.isEmpty()) null else g.copy(items = hits)
        }
    }

    val matchedProjects = remember(allSearchableItems, recentItems, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else {
            val source = if (allSearchableItems.isNotEmpty()) allSearchableItems else recentItems
            source.filter {
                it.title.lowercase().contains(q) ||
                    it.subtitle.lowercase().contains(q) ||
                    it.filePath.lowercase().contains(q)
            }.take(15)
        }
    }

    StudioAtmosphereBackdrop(
        accentColor = accent,
        modifier = Modifier
            .zIndex(60f)
            .testTag("app_functions_dashboard_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Luxury Obsidian Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.10f))
                            )
                        )
                        .border(1.1.dp, accent.copy(alpha = 0.62f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Apps, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SwipeDeck Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Alle Apps & Werkzeuge · ${ramTelemetry.usedHeapMb} MB aktiv",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFA2B2C9)
                    )
                }

                Surface(
                    onClick = onExportWorkspaceZip,
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0E1B31),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.42f)),
                    modifier = Modifier.testTag("dashboard_backup_zip_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Filled.Archive, contentDescription = "Workspace ZIP-Backup", tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                        Text("ZIP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                    }
                }

                Surface(
                    onClick = { restoreZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF1A1430),
                    border = BorderStroke(1.dp, Color(0xFFA78BFA).copy(alpha = 0.42f)),
                    modifier = Modifier.testTag("dashboard_restore_zip_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Filled.Unarchive, contentDescription = "ZIP-Backup wiederherstellen", tint = Color(0xFFA78BFA), modifier = Modifier.size(15.dp))
                        Text("Restore", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFFA78BFA))
                    }
                }

                Surface(
                    onClick = onOptimizeRamNow,
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0E211B),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.42f)),
                    modifier = Modifier.testTag("dashboard_ram_clean_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Filled.Memory, contentDescription = "RAM freigeben", tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                        Text("RAM", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                    }
                }

                Surface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = Color(0xFF141D30),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("dashboard_close_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, contentDescription = "Dashboard schließen", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Quick Search Field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("App, Werkzeug oder Projekt suchen…", color = Color(0xFF7D8FA8)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Color(0xFF94A3B8)) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Suche leeren", tint = Color(0xFF94A3B8))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF101726),
                    unfocusedContainerColor = Color(0xFF101726),
                    focusedBorderColor = accent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.10f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("dashboard_search_input")
            )

            // Dashboard Mode Switcher (Alle / Medien / Schlank) + Interactive Gesture Quick-Guide Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A101E),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf(
                            "ALL" to "Alle",
                            "MEDIA" to "Medien",
                            "SLIM" to "Schlank"
                        ).forEach { (modeKey, label) ->
                            val selected = dashboardMode == modeKey
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (selected) accent.copy(alpha = 0.72f) else Color.Transparent,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable { dashboardMode = modeKey }
                                    .padding(vertical = 6.dp)
                                    .testTag("dashboard_mode_${modeKey.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }

                Surface(
                    onClick = { showGestureGuide = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF141D32),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("dashboard_gesture_guide_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Filled.TouchApp,
                            contentDescription = "Gesten-Kurzhilfe",
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Gesten",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            if (showGestureGuide) {
                AlertDialog(
                    onDismissRequest = { showGestureGuide = false },
                    containerColor = Color(0xFF0C1322),
                    titleContentColor = Color.White,
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.TouchApp, null, tint = accent, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Gesten-Kurzhilfe",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "Bildschirmrand berühren" to "Blendet die Floating-Buttons sanft ein.",
                                "Unterer Rand berühren" to "Zeigt nur den Musikplayer (Buttons bleiben verborgen).",
                                "Über dem Player tippen / 2× tippen" to "Zeigt die Song-Info · Doppeltipp öffnet den Thumbnail-Modus.",
                                "0,5 s halten (Medium oder Song-Info)" to "Startet Drag & Drop direkt auf deine Floating-Buttons.",
                                "2,0 s halten (Bild, Video, Text, Cover)" to "Öffnet den passenden Editor nach dem Countdown-Ring.",
                                "Listen (Musik, Video, Bild)" to "Wisch zurück zur Bühne · Oben nach unten = Editor · Halten = Markieren.",
                                "Zusatz-Studios schließen" to "Kopfzeile kurz nach unten wischen oder Zurück tippen.",
                                "2-Finger-Tipp · 3-Finger-Tipp" to "Kontext-/Pi-Menü · Globale Schnellsuche."
                            ).forEach { (gesture, desc) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF121B2E),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                        Text(
                                            text = gesture,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFCBD5E1)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showGestureGuide = false }) {
                            Text("Verstanden", color = accent, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            // Dashboard Mode Switcher (Alle / Medien / Schlank) + Interactive Gesture Quick-Guide Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A101E),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf(
                            "ALL" to "Alle",
                            "MEDIA" to "Medien",
                            "SLIM" to "Schlank"
                        ).forEach { (modeKey, label) ->
                            val selected = dashboardMode == modeKey
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (selected) accent.copy(alpha = 0.72f) else Color.Transparent,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable { dashboardMode = modeKey }
                                    .padding(vertical = 6.dp)
                                    .testTag("dashboard_mode_${modeKey.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }

                Surface(
                    onClick = { showGestureGuide = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF141D32),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("dashboard_gesture_guide_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Filled.TouchApp,
                            contentDescription = "Gesten-Kurzhilfe",
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Gesten",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            if (showGestureGuide) {
                AlertDialog(
                    onDismissRequest = { showGestureGuide = false },
                    containerColor = Color(0xFF0C1322),
                    titleContentColor = Color.White,
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.TouchApp, null, tint = accent, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Gesten-Kurzhilfe",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "Bildschirmrand berühren" to "Blendet die Floating-Buttons sanft ein.",
                                "Unterer Rand berühren" to "Zeigt nur den Musikplayer (Buttons bleiben verborgen).",
                                "Über dem Player tippen / 2× tippen" to "Zeigt die Song-Info · Doppeltipp öffnet den Thumbnail-Modus.",
                                "0,5 s halten (Medium oder Song-Info)" to "Startet Drag & Drop direkt auf deine Floating-Buttons.",
                                "2,0 s halten (Bild, Video, Text, Cover)" to "Öffnet den passenden Editor nach dem Countdown-Ring.",
                                "Listen (Musik, Video, Bild)" to "Wisch zurück zur Bühne · Oben nach unten = Editor · Halten = Markieren.",
                                "Zusatz-Studios schließen" to "Kopfzeile kurz nach unten wischen oder Zurück tippen.",
                                "2-Finger-Tipp · 3-Finger-Tipp" to "Kontext-/Pi-Menü · Globale Schnellsuche."
                            ).forEach { (gesture, desc) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF121B2E),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                        Text(
                                            text = gesture,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFCBD5E1)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showGestureGuide = false }) {
                            Text("Verstanden", color = accent, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            if (dashboardMode == "ALL") {
            // Mini-App Host & Multi-Window Strip (1 shared lightweight engine, multiple independent open apps/windows)
            val miniAppHostState by com.example.data.MiniAppHostRegistry.state.collectAsStateWithLifecycle()
            Surface(
                onClick = onOpenMiniAppSwitcher,
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0E1A2E),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.40f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("dashboard_miniapp_host_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mini-App Manager & Eigene Fenster (${miniAppHostState.openApps.size} offen)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8)
                        )
                        Text(
                            text = "Mehrere Apps getrennt offen halten oder als eigenes Android-Fenster öffnen",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Verwalten →",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF34D399)
                    )
                }
            }

            // 3 Quick Multitool Host Super-Tools (Drop-Ablage, Projekt-Verlinkung, RAM/Delta/Tresor)
            val dropItemsForBadge by com.example.data.UniversalDropAndCrossLinkEngine.dropItems.collectAsStateWithLifecycle()
            val crossLinksForBadge by com.example.data.UniversalDropAndCrossLinkEngine.crossLinks.collectAsStateWithLifecycle()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = onOpenDropBridge,
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1A142D),
                    border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f).testTag("dashboard_drop_bridge_btn")
                ) {
                    Text(
                        text = if (dropItemsForBadge.isNotEmpty()) "Ablage (${dropItemsForBadge.size})" else "Drop-Ablage",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFC084FC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
                Surface(
                    onClick = onOpenCrossLinks,
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF102033),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f).testTag("dashboard_cross_links_btn")
                ) {
                    Text(
                        text = if (crossLinksForBadge.isNotEmpty()) "Links (${crossLinksForBadge.size})" else "Verlinkung",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
                Surface(
                    onClick = onOpenResourceAndVault,
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF10231C),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f).testTag("dashboard_resource_vault_btn")
                ) {
                    Text(
                        text = "Delta & Tresor",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF34D399),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
            }
            }

            // Categorized 2-Column Dashboard Grid
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Global Search Hits across saved projects & files
                if (searchQuery.isNotBlank() && matchedProjects.isNotEmpty()) {
                    item(key = "global_search_projects_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.FolderOpen, null, tint = Color(0xFF34D399), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "GEFUNDENE PROJEKTE & DATEIEN (${matchedProjects.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                    color = Color(0xFF34D399)
                                )
                            }
                            matchedProjects.forEach { hit ->
                                val tile = allTilesByKey[hit.routeKey]
                                val tint = tile?.color ?: accent
                                Surface(
                                    onClick = { onSelectRecentItem(hit) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF101829),
                                    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dashboard_search_hit_${hit.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(tint.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = tile?.icon ?: Icons.Filled.FolderOpen,
                                                contentDescription = hit.title,
                                                tint = tint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = hit.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = hit.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF94A3B8),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "Öffnen →",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = tint
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Smart Floating-Button Profiles & Auto Radial-Orb Toggle
                if (searchQuery.isBlank()) {
                    item(key = "smart_floating_profiles_strip") {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Filled.PushPin, null, tint = Color(0xFF2DD4BF), modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "SMART FLOATING-PROFILE (${floatingRoutes.size} AKTIV)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        color = Color(0xFF2DD4BF)
                                    )
                                }
                                Surface(
                                    onClick = onToggleRadialGroup,
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (radialGroupEnabled) Color(0xFF2DD4BF).copy(alpha = 0.18f) else Color(0xFF151C2C),
                                    border = BorderStroke(
                                        1.dp,
                                        if (radialGroupEnabled) Color(0xFF2DD4BF) else Color.White.copy(alpha = 0.15f)
                                    ),
                                    modifier = Modifier.testTag("dashboard_toggle_radial_orb")
                                ) {
                                    Text(
                                        text = if (radialGroupEnabled) "Radial-Orb: Auto (3+)" else "Radial-Orb: Aus",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (radialGroupEnabled) Color(0xFF2DD4BF) else Color(0xFF94A3B8),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                listOf(
                                    Triple("CAD_3D", "3D & CAD", Color(0xFF2DD4BF)),
                                    Triple("CREATIVE", "Kreativ ∞", Color(0xFFC084FC)),
                                    Triple("EVERYDAY", "Küche & Alltag", Color(0xFFF59E0B)),
                                    Triple("MINIMAL", "Minimal (Aus)", Color(0xFF94A3B8))
                                ).forEach { (profileId, title, tint) ->
                                    Surface(
                                        onClick = { onApplyFloatingProfile(profileId) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = tint.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, tint.copy(alpha = 0.50f)),
                                        modifier = Modifier.testTag("dashboard_profile_${profileId.lowercase()}")
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Pinned Favorites Quick-Launch Strip
                if (searchQuery.isBlank() && pinnedTiles.isNotEmpty()) {
                    item(key = "pinned_favorites_strip") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Filled.Star, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "ANGEPINNTE FAVORITEN (STERN TIPPEN ZUM ANPINNEN)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                    color = Color(0xFFFBBF24)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pinnedTiles.forEach { tile ->
                                    Surface(
                                        onClick = { onSelectRoute(tile.routeKey) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = tile.color.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, tile.color.copy(alpha = 0.65f)),
                                        modifier = Modifier.testTag("dashboard_pin_${tile.routeKey.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(tile.icon, contentDescription = tile.title, tint = tile.color, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = tile.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Recently Worked On Quick-Resume Strip
                if (searchQuery.isBlank() && recentItems.isNotEmpty()) {
                    item(key = "recent_workspace_strip") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Filled.History, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "ZULETZT BEARBEITET (SCHNELLFORTSETZUNG)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                    color = Color(0xFF38BDF8)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentItems.forEach { rec ->
                                    val tile = allTilesByKey[rec.routeKey]
                                    val tint = tile?.color ?: accent
                                    Surface(
                                        onClick = { onSelectRecentItem(rec) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF101829),
                                        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("dashboard_recent_${rec.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = tile?.icon ?: Icons.Filled.FolderOpen,
                                                contentDescription = rec.title,
                                                tint = tint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = rec.title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = rec.subtitle,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = Color(0xFF94A3B8),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Universal Floating Buttons quick-manage strip
                if (searchQuery.isBlank() && floatingRoutes.isNotEmpty()) {
                    item(key = "active_universal_floating_strip") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Filled.PushPin, null, tint = Color(0xFF2DD4BF), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "AKTIVE FLOATING-BUTTONS (${floatingRoutes.size}) · TIPPEN ZUM ENTFERNEN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                    color = Color(0xFF2DD4BF)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                floatingRoutes.mapNotNull { allTilesByKey[it] }.forEach { tile ->
                                    Surface(
                                        onClick = { onToggleFloatingRoute(tile.routeKey) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF0E1D2A),
                                        border = BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.65f)),
                                        modifier = Modifier.testTag("dashboard_active_float_${tile.routeKey.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(tile.icon, contentDescription = tile.title, tint = tile.color, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = tile.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                            Icon(Icons.Filled.Close, contentDescription = "Floating-Button entfernen", tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                filteredGroups.forEach { group ->
                    item(key = "hdr_${group.title}") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = group.title.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = Color(0xFF94A3B8)
                            )
                            val chunked = group.items.chunked(2)
                            chunked.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEach { tile ->
                                        val isCurrent = activeMode == tile.routeKey ||
                                            (activeMode == "KITCHEN" && tile.routeKey.startsWith("KITCHEN")) ||
                                            (activeMode == "TOOLS" && tile.routeKey.startsWith("TOOLS"))
                                        DashboardTileCard(
                                            tile = tile,
                                            isCurrent = isCurrent,
                                            isPinned = pinnedRoutes.contains(tile.routeKey),
                                            isFloating = floatingRoutes.contains(tile.routeKey),
                                            onTogglePin = { onTogglePinRoute(tile.routeKey) },
                                            onToggleFloating = { onToggleFloatingRoute(tile.routeKey) },
                                            onClick = { onSelectRoute(tile.routeKey) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun DashboardTileCard(
    tile: DashboardTileItem,
    isCurrent: Boolean,
    isPinned: Boolean,
    isFloating: Boolean = false,
    onTogglePin: () -> Unit,
    onToggleFloating: () -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (isCurrent) Color(0xFF141E33) else Color(0xFF0E1525),
        border = BorderStroke(
            width = if (isCurrent) 1.5.dp else 1.dp,
            color = if (isCurrent) tile.color.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f)
        ),
        shadowElevation = if (isCurrent) 10.dp else 3.dp,
        modifier = modifier
            .height(102.dp)
            .testTag("dashboard_tile_${tile.routeKey.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            tile.color.copy(alpha = if (isCurrent) 0.18f else 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    tile.color.copy(alpha = 0.28f),
                                    tile.color.copy(alpha = 0.10f)
                                )
                            )
                        )
                        .border(1.dp, tile.color.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tile.icon,
                        contentDescription = tile.title,
                        tint = tile.color,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (!tile.badge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tile.color.copy(alpha = 0.22f),
                            border = BorderStroke(0.8.dp, tile.color.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = tile.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Bold,
                                color = tile.color,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isFloating) Color(0xFF2DD4BF).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f))
                            .clickable(onClick = onToggleFloating)
                            .testTag("dashboard_float_${tile.routeKey.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = if (isFloating) "Als Floating-Button entfernen" else "Als Floating-Button anheften",
                            tint = if (isFloating) Color(0xFF2DD4BF) else Color(0xFF64748B),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isPinned) Color(0xFFFBBF24).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
                            .clickable(onClick = onTogglePin)
                            .testTag("dashboard_star_${tile.routeKey.lowercase()}")
                    ) {
                        Icon(
                            imageVector = if (isPinned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (isPinned) "Aus Favoriten entfernen" else "Als Favorit anpinnen",
                            tint = if (isPinned) Color(0xFFFBBF24) else Color(0xFF64748B),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tile.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tile.subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color(0xFF9FB0C9),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

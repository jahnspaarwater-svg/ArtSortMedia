package com.example.ui.screens

import android.graphics.Color as AndroidColor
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.data.CollectionKind
import com.example.data.CollectionWithCount
import com.example.data.DuplicatePolicy
import com.example.data.MediaCollectionEntity
import com.example.data.MediaFileEntity
import com.example.data.SettingsAnchor
import com.example.ui.components.CollectionBadgeAvatar
import com.example.ui.components.FloatingButtonDesignerDialog
import com.example.ui.components.FloatingButtonDraft
import com.example.ui.components.PlaylistToCopiesDialog
import com.example.ui.components.PlaylistToCopiesOptions
import com.example.ui.components.collectionIcon
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Searchable Categorized Settings Screen with Free Accent Color Picker (NO Light Theme per user decision!),
 * SettingsAnchor deep-linking (from 2s contextual holds), and JSON Profile Export/Import.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    anchor: SettingsAnchor,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onOpenPlaylistManager: () -> Unit,
    onResetFloatingPositions: () -> Unit,
    onRunGlobalAutoRepair: () -> Unit,
    onExportProfileJson: () -> Unit,
    onImportProfileJson: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var search by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val q = search.trim().lowercase()

    fun matches(vararg keywords: String): Boolean =
        q.isEmpty() || keywords.any { it.lowercase().contains(q) }

    LaunchedEffect(anchor) {
        val targetIndex = when (anchor) {
            SettingsAnchor.TOP -> 0
            SettingsAnchor.APPEARANCE -> 0
            SettingsAnchor.PLAYER_BARS -> 1
            SettingsAnchor.PLAYLISTS -> 2
            SettingsAnchor.GESTURES -> 4
            SettingsAnchor.CONTEXT_MENU -> 5
            SettingsAnchor.VIEWERS -> 6
            SettingsAnchor.TEXT_OVERLAY -> 7
            SettingsAnchor.FILE_MANAGER -> 8
        }
        if (q.isEmpty()) {
            runCatching { listState.animateScrollToItem(targetIndex) }
        }
    }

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
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = Color.White)
                }
                Text(
                    text = "Einstellungen",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Einstellung suchen (z.B. Aura, Farbe, Text, Loop)…") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, "Leeren")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .testTag("settings_search_input")
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 0. DARSTELLUNG & FREIER FARBWÄHLER (Dark-only + OLED Black)
                if (matches("darstellung", "farbe", "akzent", "farbwähler", "oled", "schwarz", "ecken", "schrift", "rand", "bildschirm")) {
                    item(key = "sec_appearance") {
                        SettingsCard(title = "Darstellung & Akzentfarbe (Dunkel-Studio)") {
                            FreeAccentColorPicker(
                                currentColorHex = settings.accentColorHex,
                                onColorSelected = { hex -> onUpdateSettings { it.copy(accentColorHex = hex) } }
                            )
                            Spacer(Modifier.height(10.dp))
                            ToggleSettingRow(
                                title = "Reines OLED-Schwarz",
                                subtitle = "Echtes #000000 für maximalen Kontrast auf OLED-Displays",
                                checked = settings.themeOledBlack,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(themeOledBlack = c) } }
                            )
                            SliderSettingRow(
                                title = "Listen-Seitenrand",
                                valueLabel = String.format("%.1f cm", settings.trackListMarginCm),
                                value = settings.trackListMarginCm,
                                range = 0.0f..1.5f,
                                onValueChange = { v -> onUpdateSettings { it.copy(trackListMarginCm = v) } }
                            )
                            SliderSettingRow(
                                title = "Eckenradius",
                                valueLabel = "${settings.cornerRadiusDp} dp",
                                value = settings.cornerRadiusDp.toFloat(),
                                range = 8f..36f,
                                onValueChange = { v -> onUpdateSettings { it.copy(cornerRadiusDp = v.toInt()) } }
                            )
                            SliderSettingRow(
                                title = "Textgröße",
                                valueLabel = "${(settings.fontScale * 100).toInt()}%",
                                value = settings.fontScale,
                                range = 0.8f..1.4f,
                                onValueChange = { v -> onUpdateSettings { it.copy(fontScale = v) } }
                            )
                            ToggleSettingRow(
                                title = "Bildschirm aktiv halten",
                                subtitle = "Verhindert automatisches Ausschalten beim Sichten",
                                checked = settings.keepScreenOn,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(keepScreenOn = c) } }
                            )
                        }
                    }
                }

                // 1. PLAYER-LEISTEN & GRANULARES AUTO-HIDE
                if (matches("player", "leiste", "auto-hide", "ausblenden", "transparenz", "deckkraft", "titelstreifen", "ziehpunkt", "button", "ruhezustand")) {
                    item(key = "sec_bars") {
                        SettingsCard(title = "Player-Leisten & Automatisches Ausblenden") {
                            ToggleSettingRow(
                                title = "Automatisches Ausblenden aktiv",
                                subtitle = "Blendet ausgewählte Bedienelemente nach Inaktivität aus oder dunkelt sie ab",
                                checked = settings.autoHideEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(autoHideEnabled = c) } }
                            )
                            if (settings.autoHideEnabled) {
                                SliderSettingRow(
                                    title = "Ausblenden nach Inaktivität",
                                    valueLabel = "${settings.autoHideSeconds} Sek.",
                                    value = settings.autoHideSeconds.toFloat(),
                                    range = 2f..30f,
                                    onValueChange = { v -> onUpdateSettings { it.copy(autoHideSeconds = v.toInt()) } }
                                )
                                SliderSettingRow(
                                    title = "Sichtbarkeit im Ruhezustand",
                                    valueLabel = if (settings.autoHideIdleOpacity <= 0.02f) "Komplett weg" else "${(settings.autoHideIdleOpacity * 100).toInt()}%",
                                    value = settings.autoHideIdleOpacity,
                                    range = 0.0f..0.55f,
                                    onValueChange = { v ->
                                        val snapped = if (v < 0.05f) 0.0f else v
                                        onUpdateSettings { it.copy(autoHideIdleOpacity = snapped) }
                                    }
                                )
                                ToggleSettingRow(
                                    title = "Player-Leisten (Oben & Unten) ausblenden",
                                    subtitle = "Betrifft Titel-Leiste & Musikplayer-Leiste auf Stufe 0",
                                    checked = settings.autoHidePlayerBars,
                                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoHidePlayerBars = c) } }
                                )
                                ToggleSettingRow(
                                    title = "Floating-Playlist-Buttons ausblenden",
                                    subtitle = "Schwebende Sortier-Buttons am rechten Rand automatisch ausblenden",
                                    checked = settings.autoHideFloatingButtons,
                                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoHideFloatingButtons = c) } }
                                )
                                ToggleSettingRow(
                                    title = "Schwebende Medienleiste ausblenden",
                                    subtitle = "Schnellwahl-Leiste am linken Rand automatisch ausblenden",
                                    checked = settings.autoHideModeSwitcher,
                                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoHideModeSwitcher = c) } }
                                )
                            }
                            SliderSettingRow(
                                title = "Leisten-Deckkraft",
                                valueLabel = "${(settings.barAlpha * 100).toInt()}%",
                                value = settings.barAlpha,
                                range = 0.35f..1.0f,
                                onValueChange = { v -> onUpdateSettings { it.copy(barAlpha = v) } }
                            )
                            ToggleSettingRow(
                                title = "Titelstreifen anzeigen",
                                subtitle = "Halbtransparenter Titel direkt an der Leiste",
                                checked = settings.showTitleStrip,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showTitleStrip = c) } }
                            )
                            if (settings.showTitleStrip) {
                                SliderSettingRow(
                                    title = "Titelstreifen-Deckkraft",
                                    valueLabel = "${(settings.titleStripAlpha * 100).toInt()}%",
                                    value = settings.titleStripAlpha,
                                    range = 0.25f..1.0f,
                                    onValueChange = { v -> onUpdateSettings { it.copy(titleStripAlpha = v) } }
                                )
                            }
                            ToggleSettingRow(
                                title = "Ziehpunkt (Drag-Handle)",
                                subtitle = "Dezenter Balken für Wischgesten",
                                checked = settings.showDragHandle,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showDragHandle = c) } }
                            )
                        }
                    }
                }

                // 2. PLAYLISTS & FLOATING-ICONS
                if (matches("playlist", "ordner", "floating", "icon", "aura", "duplikat", "m3u", "kopie", "verschieben", "sperren", "raster", "name", "position")) {
                    item(key = "sec_playlists") {
                        SettingsCard(title = "Playlists, Ordner & Floating-Icons") {
                            Button(
                                onClick = onOpenPlaylistManager,
                                modifier = Modifier.fillMaxWidth().testTag("settings_open_playlists")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Playlists & Ordner verwalten")
                            }
                            Spacer(Modifier.height(10.dp))
                            SliderSettingRow(
                                title = "Floating-Icon-Größe",
                                valueLabel = "${settings.iconSizeDp} dp",
                                value = settings.iconSizeDp.toFloat(),
                                range = 42f..72f,
                                onValueChange = { v -> onUpdateSettings { it.copy(iconSizeDp = v.toInt()) } }
                            )
                            ToggleSettingRow(
                                title = "Namen dauerhaft unter Icons anzeigen",
                                subtitle = "Zeigt den Playlist-Namen immer unter dem runden Button",
                                checked = settings.iconShowLabel,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(iconShowLabel = c) } }
                            )
                            ToggleSettingRow(
                                title = "Button-Namen beim Verschieben einblenden",
                                subtitle = "Zeigt beim Ziehen ein deutliches Namens-Schild über dem Button",
                                checked = settings.showDragNameBadge,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showDragNameBadge = c) } }
                            )
                            ToggleSettingRow(
                                title = "Button-Positionen sperren",
                                subtitle = "Verhindert versehentliches Verschieben von Floating-Buttons & Medienleiste",
                                checked = settings.floatingButtonsLocked,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(floatingButtonsLocked = c) } }
                            )
                            ToggleSettingRow(
                                title = "Magnetisches Raster (Snap-to-Grid)",
                                subtitle = "Richtet verschobene Floating-Buttons sauber am 24-px-Raster aus",
                                checked = settings.floatingSnapToGrid,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(floatingSnapToGrid = c) } }
                            )
                            ToggleSettingRow(
                                title = "Aura-Leuchten aktiv",
                                subtitle = "Pulsierender Schein wenn das aktuelle Medium zugeordnet ist",
                                checked = settings.auraEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(auraEnabled = c) } }
                            )
                            if (settings.auraEnabled) {
                                SliderSettingRow(
                                    title = "Aura-Intensität",
                                    valueLabel = "${(settings.auraIntensity * 100).toInt()}%",
                                    value = settings.auraIntensity,
                                    range = 0.15f..1.0f,
                                    onValueChange = { v -> onUpdateSettings { it.copy(auraIntensity = v) } }
                                )
                            }
                            OutlinedButton(
                                onClick = onResetFloatingPositions,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_reset_floating_pos_btn")
                            ) {
                                Icon(Icons.Default.RestartAlt, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Alle Button-Positionen zurücksetzen")
                            }
                            Text(
                                text = "Duplikat-Regel bei Kopien",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DuplicatePolicy.entries.forEach { pol ->
                                    FilterChip(
                                        selected = settings.duplicatePolicy == pol,
                                        onClick = { onUpdateSettings { it.copy(duplicatePolicy = pol) } },
                                        label = { Text(pol.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            ToggleSettingRow(
                                title = "Relative .m3u-Pfade",
                                subtitle = "Schreibt portable Pfade in <Playlistname>.m3u",
                                checked = settings.m3uRelative,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(m3uRelative = c) } }
                            )
                        }
                    }
                }

                // 3. AUDIO & WIEDERGABE
                if (matches("audio", "musik", "loop", "schleife", "tempo", "geschwindigkeit", "thumbnail", "shuffle")) {
                    item(key = "sec_audio") {
                        SettingsCard(title = "Audio & Wiedergabe") {
                            ToggleSettingRow(
                                title = "Endlos-Schleife (alle Medien)",
                                subtitle = "Nach dem letzten Element springt es wieder zum ersten",
                                checked = settings.mediaLoop,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(mediaLoop = c) } }
                            )
                            SliderSettingRow(
                                title = "Audio-Abspieltempo",
                                valueLabel = "${String.format("%.2f", settings.playbackSpeed)}×",
                                value = settings.playbackSpeed,
                                range = 0.5f..2.0f,
                                onValueChange = { v -> onUpdateSettings { it.copy(playbackSpeed = v) } }
                            )
                            ToggleSettingRow(
                                title = "Audio-Thumbnail in NowPlaying",
                                subtitle = "Zeigt austauschbares Cover-Bild im Vollbild-Player",
                                checked = settings.showAudioThumbnail,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showAudioThumbnail = c) } }
                            )
                        }
                    }
                }

                // 4. GESTEN, HAPTIK & NAVIGATION
                if (matches("geste", "wisch", "schwellwert", "medienleiste", "switcher", "finger", "rand", "zurück", "haptik", "vibration", "beenden")) {
                    item(key = "sec_gestures") {
                        SettingsCard(title = "Gesten, Haptik & Navigation") {
                            SliderSettingRow(
                                title = "Wisch-Schwellwert",
                                valueLabel = "${settings.swipeThresholdPx} px",
                                value = settings.swipeThresholdPx.toFloat(),
                                range = 60f..220f,
                                onValueChange = { v -> onUpdateSettings { it.copy(swipeThresholdPx = v.toInt()) } }
                            )
                            ToggleSettingRow(
                                title = "Haptisches Feedback (Vibration)",
                                subtitle = "Taktile Rückmeldung beim Antippen, Halten & Ziehen von Buttons",
                                checked = settings.hapticFeedbackEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(hapticFeedbackEnabled = c) } }
                            )
                            ToggleSettingRow(
                                title = "Doppel-Zurück zum Beenden",
                                subtitle = "Verhindert versehentliches Schließen der App auf der Startebene",
                                checked = settings.confirmBeforeExit,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(confirmBeforeExit = c) } }
                            )
                            ToggleSettingRow(
                                title = "Schwebende Medienleiste",
                                subtitle = "Frei verschiebbare Schnellwahl (Bild/Video/Audio/Text/MD/Studio)",
                                checked = settings.showMediaSwitcherBar,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(showMediaSwitcherBar = c) } }
                            )
                            ToggleSettingRow(
                                title = "2-Finger-Textlisten-Geste am Rand",
                                subtitle = "Vertikales Spreizen am Seitenrand öffnet direkt die Textliste",
                                checked = settings.textTwoFingerListGesture,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(textTwoFingerListGesture = c) } }
                            )
                            ToggleSettingRow(
                                title = "System-Zurück am Rand unterdrücken",
                                subtitle = "Aktiviert 2-Schritt Rand-Einwärtswisch (Textliste → Editor)",
                                checked = settings.blockSystemBackEdge,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(blockSystemBackEdge = c) } }
                            )
                        }
                    }
                }

                // 4b. RECHTSKLICK-MENÜ (2-FINGER-TOUCH) ANPASSEN
                if (matches("rechtsklick", "kontext", "menü", "finger", "hashtag", "metadaten", "tag", "umbenennen", "ordner", "editor", "teilen")) {
                    item(key = "sec_context_menu") {
                        SettingsCard(title = "Rechtsklick-Menü (2-Finger) anpassen") {
                            ToggleSettingRow(
                                title = "Zwei-Finger-Touch (Rechtsklick-Menü)",
                                subtitle = "Kurzes Tippen mit 2 Fingern (oder Maus-Rechtsklick) öffnet das schlanke Datei-Menü",
                                checked = settings.twoFingerContextMenuEnabled,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(twoFingerContextMenuEnabled = c) } }
                            )

                            Text(
                                text = "Schnell-Vorlagen für Menü-Einträge",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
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
                                    selected = settings.ctxShowRename && settings.ctxShowMetadataTags &&
                                        settings.ctxShowQuickAssignStrip && settings.ctxShowJumpToFolder &&
                                        settings.ctxShowOpenInEditor && settings.ctxShowLinkedNote &&
                                        settings.ctxShowInsertStudio && settings.ctxShowDuplicate &&
                                        settings.ctxShowCopyInfo && settings.ctxShowShare &&
                                        settings.ctxShowProperties && settings.ctxShowDelete,
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(
                                                ctxShowRename = true,
                                                ctxShowMetadataTags = true,
                                                ctxShowQuickAssignStrip = true,
                                                ctxShowJumpToFolder = true,
                                                ctxShowOpenInEditor = true,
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

                            Spacer(Modifier.height(6.dp))
                            ToggleSettingRow(
                                title = "Umbenennen (Einzel & Mehrfach)",
                                subtitle = "Standard AN · Datei direkt oder mehrere markierte Dateien im Stapel umbenennen",
                                checked = settings.ctxShowRename,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowRename = c) } }
                            )
                            ToggleSettingRow(
                                title = "Hashtags & Metadaten (#Tags, Notiz, Sterne)",
                                subtitle = "Standard AN · Speichert #Hashtags & Infos in 1 oder mehreren Dateien gleichzeitig",
                                checked = settings.ctxShowMetadataTags,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowMetadataTags = c) } }
                            )
                            ToggleSettingRow(
                                title = "Floating-Button Schnell-Zuordnung",
                                subtitle = "Zeigt oben im Menü Chips zum direkten Einsortieren",
                                checked = settings.ctxShowQuickAssignStrip,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowQuickAssignStrip = c) } }
                            )
                            ToggleSettingRow(
                                title = "Im Ordner anzeigen",
                                subtitle = "Springt im Dateiexplorer direkt in den Speicherordner der Datei",
                                checked = settings.ctxShowJumpToFolder,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowJumpToFolder = c) } }
                            )
                            ToggleSettingRow(
                                title = "Im passenden Editor öffnen",
                                subtitle = "Öffnet Bild-, Video-, Audio- oder Markdown-Editor",
                                checked = settings.ctxShowOpenInEditor,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowOpenInEditor = c) } }
                            )
                            ToggleSettingRow(
                                title = "Gedanken-Notiz (.md) verknüpfen",
                                subtitle = "Erstellt oder öffnet eine passende Markdown-Notiz zur Datei",
                                checked = settings.ctxShowLinkedNote,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowLinkedNote = c) } }
                            )
                            ToggleSettingRow(
                                title = "In Multi-Spur-Studio einfügen",
                                subtitle = "Legt die Datei direkt auf eine Spur im Multi-Spur-Studio",
                                checked = settings.ctxShowInsertStudio,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowInsertStudio = c) } }
                            )
                            ToggleSettingRow(
                                title = "Duplizieren (Kopie erstellen)",
                                subtitle = "Erstellt eine nummerierte Kopie im selben Ordner",
                                checked = settings.ctxShowDuplicate,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowDuplicate = c) } }
                            )
                            ToggleSettingRow(
                                title = "Dateiname & Pfad kopieren",
                                subtitle = "Kopiert den Pfad der Datei in die Zwischenablage",
                                checked = settings.ctxShowCopyInfo,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowCopyInfo = c) } }
                            )
                            ToggleSettingRow(
                                title = "Teilen…",
                                subtitle = "Öffnet das Android-Teilen-Menü für lokale Dateien",
                                checked = settings.ctxShowShare,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowShare = c) } }
                            )
                            ToggleSettingRow(
                                title = "Eigenschaften & Prüfsummen",
                                subtitle = "Zeigt Dateigröße, Pfad, Zeitstempel & MD5/SHA-256",
                                checked = settings.ctxShowProperties,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowProperties = c) } }
                            )
                            ToggleSettingRow(
                                title = "In Papierkorb / Entfernen",
                                subtitle = "Verschiebt gewählte Datei(en) in den Papierkorb",
                                checked = settings.ctxShowDelete,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(ctxShowDelete = c) } }
                            )
                        }
                    }
                }

                // 5. BILD, DIASHOW & VIDEO
                if (matches("bild", "hintergrund", "zoom", "diashow", "video", "stumm", "pause")) {
                    item(key = "sec_viewers") {
                        SettingsCard(title = "Bild, Diashow & Video") {
                            Text(
                                text = "Bildhintergrund",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0 to "Schwarz", 1 to "Dunkel", 2 to "Weiß").forEach { (idx, lbl) ->
                                    FilterChip(
                                        selected = settings.imageBgIndex == idx,
                                        onClick = { onUpdateSettings { it.copy(imageBgIndex = idx) } },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            SliderSettingRow(
                                title = "Max. Bild- & Video-Zoom",
                                valueLabel = "${settings.imageMaxZoom.toInt()}×",
                                value = settings.imageMaxZoom,
                                range = 2f..10f,
                                onValueChange = { v -> onUpdateSettings { it.copy(imageMaxZoom = v) } }
                            )
                            SliderSettingRow(
                                title = "Diashow-Intervall",
                                valueLabel = "${settings.slideshowIntervalSeconds} Sek.",
                                value = settings.slideshowIntervalSeconds.toFloat(),
                                range = 2f..20f,
                                onValueChange = { v -> onUpdateSettings { it.copy(slideshowIntervalSeconds = v.toInt()) } }
                            )
                            ToggleSettingRow(
                                title = "Videos standardmäßig stumm",
                                subtitle = "Lässt Hintergrundmusik beim Video-Sichten ungestört",
                                checked = settings.muteVideosDefault,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(muteVideosDefault = c) } }
                            )
                            ToggleSettingRow(
                                title = "Videos in Endlosschleife",
                                subtitle = "Wiederholt den aktuellen Clip automatisch",
                                checked = settings.videoLoopDefault,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(videoLoopDefault = c) } }
                            )
                            ToggleSettingRow(
                                title = "Musik im Video-Modus pausieren",
                                subtitle = "Standard AUS: Musik läuft parallel zum Video weiter",
                                checked = settings.pauseMusicInVideo,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(pauseMusicInVideo = c) } }
                            )
                            ToggleSettingRow(
                                title = "Video bei Text-Overlay pausieren",
                                subtitle = "Standard AUS: Video läuft transparent hinter dem Text weiter",
                                checked = settings.pauseVideoOnTextOverlay,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(pauseVideoOnTextOverlay = c) } }
                            )
                        }
                    }
                }

                // 6. TEXT-OVERLAY
                if (matches("text", "overlay", "transparenz", "hintergrund", "sepia")) {
                    item(key = "sec_text") {
                        SettingsCard(title = "Text-Overlay (Einheit B)") {
                            SliderSettingRow(
                                title = "Textfeld-Deckkraft",
                                valueLabel = "${(settings.textFieldAlpha * 100).toInt()}%",
                                value = settings.textFieldAlpha,
                                range = 0.15f..0.95f,
                                onValueChange = { v -> onUpdateSettings { it.copy(textFieldAlpha = v) } }
                            )
                            ToggleSettingRow(
                                title = "Bild/Video hinter Text behalten",
                                subtitle = "Standard AN: Aktives Medium bleibt transparent sichtbar",
                                checked = settings.textKeepBackground,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(textKeepBackground = c) } }
                            )
                            Text(
                                text = "Textfeld-Hintergrundton",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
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

                // 7. DATEIMANAGER & PROFIL-EXPORT
                if (matches("dateimanager", "explorer", "split", "dual", "raster", "spalten", "papierkorb", "trash", "löschen", "versteckt", "quelle", "reparieren", "export", "import", "profil", "json")) {
                    item(key = "sec_fm_profile") {
                        SettingsCard(title = "Dateimanager, Split-Screen & Backup") {
                            ToggleSettingRow(
                                title = "Split-Screen (2 Ordner gleichzeitig)",
                                subtitle = "Öffnet zwei unabhängige Explorer-Fenster zum direkten Kopieren & Verschieben",
                                checked = settings.fmSplitScreen,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmSplitScreen = c) } }
                            )
                            ToggleSettingRow(
                                title = "Rasteransicht (Grid)",
                                subtitle = "Zeigt Dateien im Dateimanager als Kacheln",
                                checked = settings.fmGridView,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmGridView = c) } }
                            )
                            Text(
                                text = "Raster-Spaltenzahl",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(2, 3, 4).forEach { cols ->
                                    FilterChip(
                                        selected = settings.fmGridColumns == cols,
                                        onClick = { onUpdateSettings { it.copy(fmGridColumns = cols) } },
                                        label = { Text("$cols Spalten") }
                                    )
                                }
                            }
                            ToggleSettingRow(
                                title = "Ordner immer oben anzeigen",
                                subtitle = "Sortiert Unterordner vor einzelnen Dateien",
                                checked = settings.fmFoldersFirst,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmFoldersFirst = c) } }
                            )
                            ToggleSettingRow(
                                title = "Dateigröße anzeigen",
                                subtitle = "Zeigt KB / MB unter jedem Eintrag",
                                checked = settings.fmShowFileSize,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmShowFileSize = c) } }
                            )
                            ToggleSettingRow(
                                title = "Änderungsdatum anzeigen",
                                subtitle = "Zeigt Datum & Uhrzeit in der Dateiliste",
                                checked = settings.fmShowFileDate,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmShowFileDate = c) } }
                            )
                            ToggleSettingRow(
                                title = "Dateiendungen anzeigen",
                                subtitle = "Zeigt .mp3, .mp4, .jpg, .m3u am Dateinamen",
                                checked = settings.fmShowExtensions,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmShowExtensions = c) } }
                            )
                            ToggleSettingRow(
                                title = "Papierkorb (.Trash) verwenden",
                                subtitle = "Gelöschte Dateien sicher zwischenlagern & wiederherstellen",
                                checked = settings.fmUseTrash,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmUseTrash = c) } }
                            )
                            ToggleSettingRow(
                                title = "Vor dem Löschen bestätigen",
                                subtitle = "Sicherheitsabfrage im Dateimanager",
                                checked = settings.fmConfirmDelete,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmConfirmDelete = c) } }
                            )
                            ToggleSettingRow(
                                title = "Versteckte Dateien anzeigen",
                                subtitle = "Dateien die mit einem Punkt beginnen",
                                checked = settings.fmShowHidden,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmShowHidden = c) } }
                            )
                            ToggleSettingRow(
                                title = "Fehlende Quellen automatisch finden",
                                subtitle = "Sucht verschobene/umbenannte Dateien bei Playlist-Kopien automatisch",
                                checked = settings.fmAutoRepairSources,
                                onCheckedChange = { c -> onUpdateSettings { it.copy(fmAutoRepairSources = c) } }
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = onRunGlobalAutoRepair,
                                modifier = Modifier.fillMaxWidth().testTag("settings_auto_repair_all")
                            ) {
                                Icon(Icons.Default.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Alle Quellen & Playlists automatisch prüfen")
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onExportProfileJson,
                                    modifier = Modifier.weight(1f).testTag("settings_export_json")
                                ) {
                                    Icon(Icons.Default.Upload, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export JSON")
                                }
                                OutlinedButton(
                                    onClick = onImportProfileJson,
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
                    subtitle = "Kopiert echte Dateien in Playlists/${playlist.name}/",
                    onClick = { onSelectAction(AssignmentAction.COPY) }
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

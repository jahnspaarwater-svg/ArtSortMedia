package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Customizable Global Pie Menu Macro / Favorite Slots.
 * Users can pick up to 4 favorite macros in Settings; they appear as 1-tap quick pills
 * inside the Radial Pie Menu across studios and inside the Global Command Palette.
 */
enum class PieMenuMacro(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val accentHex: Long
) {
    OPEN_COMMAND_PALETTE(
        id = "CMD_PALETTE",
        label = "Command-Palette",
        shortLabel = "Befehle",
        description = "Öffnet die globale Schnellsuche & Befehlszeile",
        accentHex = 0xFF38BDF8L
    ),
    TOGGLE_ECO_MODE(
        id = "ECO_TOGGLE",
        label = "Eco-Modus an/aus",
        shortLabel = "Eco ±",
        description = "Schaltet den GPU-/Akku-Sparmodus sofort um",
        accentHex = 0xFF34D399L
    ),
    OPEN_CONVERTER(
        id = "CONVERTER",
        label = "Universal-Konverter",
        shortLabel = "Konverter",
        description = "Startet Datei-Umwandlungen & Smart-Pipelines",
        accentHex = 0xFFF59E0BL
    ),
    OPEN_CAD_STUDIO(
        id = "CAD_STUDIO",
        label = "3D-CAD Studio",
        shortLabel = "3D-CAD",
        description = "Springt direkt ins 0,01mm 3D-CAD Studio",
        accentHex = 0xFF2DD4BFL
    ),
    OPEN_INFINITY_CANVAS(
        id = "INFINITY",
        label = "Infinity Canvas",
        shortLabel = "Infinity",
        description = "Springt direkt in die unendliche Zeichenfläche",
        accentHex = 0xFFC084FCL
    ),
    RUN_RAM_OPTIMIZE(
        id = "RAM_OPT",
        label = "RAM & Cache frei",
        shortLabel = "RAM +",
        description = "Leert temporäre Bild-Caches & gibt Speicher frei",
        accentHex = 0xFFEC4899L
    ),
    TOGGLE_PERF_HUD(
        id = "PERF_HUD",
        label = "Performance-HUD",
        shortLabel = "FPS HUD",
        description = "Blendet das Live FPS/ms/Cache-Overlay ein oder aus",
        accentHex = 0xFF22D3EEL
    ),
    OPEN_EXPLORER(
        id = "EXPLORER",
        label = "Datei-Explorer",
        shortLabel = "Ordner",
        description = "Springt direkt in den Datei-Explorer & Pipelines",
        accentHex = 0xFF60A5FAL
    ),
    OPEN_VIDEO_STUDIO(
        id = "VIDEO_STUDIO",
        label = "Multi-Track Video",
        shortLabel = "Video",
        description = "Springt direkt ins Multi-Spur Video- & Beat-Studio",
        accentHex = 0xFFF97316L
    ),
    OPEN_MARKDOWN(
        id = "MARKDOWN",
        label = "Markdown & Notizen",
        shortLabel = "Notizen",
        description = "Springt direkt in den Markdown- & Wiki-Workspace",
        accentHex = 0xFFA78BFAL
    );

    companion object {
        const val DEFAULT_CSV = "CMD_PALETTE,ECO_TOGGLE,CONVERTER"
        fun parseCsv(csv: String): List<PieMenuMacro> =
            csv.split(",").mapNotNull { token -> entries.firstOrNull { it.id == token.trim() } }
                .ifEmpty { listOf(OPEN_COMMAND_PALETTE, TOGGLE_ECO_MODE, OPEN_CONVERTER) }
    }
}

enum class CommandItemCategory(val label: String) {
    ALL("Alle"),
    MEDIA("Medien"),
    STUDIO("Studios"),
    ACTION("Aktionen"),
    PROFILE("Profile"),
    FILE("Dateien")
}

data class CommandPaletteEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: CommandItemCategory,
    val keywords: String = "",
    val badge: String = "",
    val accentHex: Long = 0xFF38BDF8L,
    val icon: ImageVector = Icons.Filled.Bolt,
    val onExecute: () -> Unit
)

/**
 * Non-intrusive 3-Finger-Tap detector mounted on the root screen container.
 * Uses [PointerEventPass.Initial] purely to observe pointer counts without stealing 1- or 2-finger gestures.
 */
fun Modifier.threeFingerCommandPalette(
    enabled: Boolean,
    onTrigger: () -> Unit
): Modifier = if (!enabled) this else this.pointerInput(enabled) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var maxPointers = 1
        val startMs = System.currentTimeMillis()
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = ev.changes.count { it.pressed }
            if (pressed > maxPointers) maxPointers = pressed
            if (pressed == 0) break
        }
        val duration = System.currentTimeMillis() - startMs
        if (maxPointers >= 3 && duration in 20L..520L) {
            onTrigger()
        }
    }
}

@Composable
fun GlobalCommandPaletteOverlay(
    entries: List<CommandPaletteEntry>,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CommandItemCategory.ALL) }

    val filtered = remember(entries, query, selectedCategory) {
        val q = query.trim().lowercase()
        entries.filter { item ->
            val catOk = selectedCategory == CommandItemCategory.ALL || item.category == selectedCategory
            val qOk = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.subtitle.lowercase().contains(q) ||
                item.keywords.lowercase().contains(q) ||
                item.badge.lowercase().contains(q)
            catOk && qOk
        }.take(40)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(98f)
            .background(Color(0xFF04070F).copy(alpha = 0.78f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 20.dp)
            .testTag("global_command_palette_overlay"),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0C1425),
            border = BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        Column {
                            Text(
                                text = "Schnellsuche & Befehle",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "3-Finger-Tipp überall · Songs, Medien, Studios & Dateien",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("cmd_palette_close_btn")) {
                        Icon(Icons.Filled.Close, "Schließen", tint = Color(0xFFCBD5E1))
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Suche: Song, Bild, Video, Notiz, Studio, CAD…") },
                    leadingIcon = { Icon(Icons.Filled.Search, null, tint = Color(0xFF38BDF8)) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, "Leeren", tint = Color(0xFF94A3B8))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("cmd_palette_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CommandItemCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("cmd_palette_cat_${cat.name.lowercase()}")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = "Kein passender Befehl gefunden.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { item ->
                            val accent = Color(item.accentHex)
                            Surface(
                                onClick = {
                                    onDismiss()
                                    item.onExecute()
                                },
                                shape = RoundedCornerShape(13.dp),
                                color = Color(0xFF131D33),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
                                modifier = Modifier.fillMaxWidth().testTag("cmd_item_${item.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = accent.copy(alpha = 0.16f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(item.icon, null, tint = accent, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF94A3B8),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (item.badge.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(7.dp),
                                            color = accent.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = item.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = accent,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
}

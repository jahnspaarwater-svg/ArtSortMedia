package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CrossLinkNode
import com.example.data.DropItemKind
import com.example.data.MiniAppId
import com.example.data.UniversalDropAndCrossLinkEngine
import com.example.data.UniversalDropItem
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Shared Universal Drop Bridge Dialog — lets any open Mini-App / Split-Screen window drop
 * files, text snippets, HEX colors, CAD references, or recipes and inject them directly into
 * another Mini-App with 1 tap!
 */
@Composable
fun UniversalDropBridgeDialog(
    activeMiniApp: MiniAppId,
    activeContextLabel: String,
    activeContextPayload: String,
    activeContextKind: DropItemKind,
    onUseItemInTarget: (UniversalDropItem, MiniAppId) -> Unit,
    onApplyColorHex: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val items by UniversalDropAndCrossLinkEngine.dropItems.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var quickNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0C1322),
        titleContentColor = Color.White,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.ContentPaste, null, tint = Color(0xFFC084FC), modifier = Modifier.size(20.dp))
                Column {
                    Text("Multitool Drop-Ablage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Geteilte Zwischenablage für alle offenen Mini-Apps & Split-Screen-Fenster",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 450.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1-tap capture from current active Mini-App
                if (activeContextPayload.isNotBlank()) {
                    Button(
                        onClick = {
                            UniversalDropAndCrossLinkEngine.pushDropItem(
                                kind = activeContextKind,
                                title = activeContextLabel,
                                payload = activeContextPayload,
                                source = activeMiniApp
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("drop_capture_active_btn")
                    ) {
                        Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Aus ${activeMiniApp.shortLabel} ablegen: ${activeContextLabel.take(22)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                // Quick Text / HEX Color drop input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quickNote,
                        onValueChange = { quickNote = it },
                        placeholder = { Text("Text, Link oder #RRGGBB ablegen…", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("drop_quick_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val clean = quickNote.trim()
                            if (clean.isNotEmpty()) {
                                val isColor = clean.startsWith("#") && (clean.length == 7 || clean.length == 9)
                                UniversalDropAndCrossLinkEngine.pushDropItem(
                                    kind = if (isColor) DropItemKind.COLOR else DropItemKind.TEXT,
                                    title = if (isColor) "Farbe $clean" else clean.take(28),
                                    payload = clean,
                                    source = activeMiniApp
                                )
                                quickNote = ""
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("drop_quick_add_btn")
                    ) { Text("+ Ablage", style = MaterialTheme.typography.labelSmall) }
                }

                if (items.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF111B2E),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Noch nichts in der Ablage. Lege Dateien, Notizen, Farben oder CAD-Teile hier ab und ziehe sie in jede andere Mini-App.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    items.forEach { item ->
                        val accent = Color(item.kind.accentHex)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF121C30),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(9.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val swatchColor = if (item.kind == DropItemKind.COLOR) {
                                        parseHexColorOrNull(item.payload) ?: accent
                                    } else accent
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.kind.label} · von ${item.sourceMiniApp.shortLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                    IconButton(
                                        onClick = { clipboard.setText(AnnotatedString(item.payload)) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Kopieren", tint = Color(0xFFCBD5E1), modifier = Modifier.size(15.dp))
                                    }
                                    IconButton(
                                        onClick = { UniversalDropAndCrossLinkEngine.removeDropItem(item.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Entfernen", tint = Color(0xFFF87171), modifier = Modifier.size(15.dp))
                                    }
                                }

                                // 1-tap Inject into Target Mini-Apps!
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (item.kind == DropItemKind.COLOR) {
                                        parseHexLongOrNull(item.payload)?.let { hex ->
                                            DropTargetChip("Als App-Farbe", Color(0xFF34D399)) {
                                                onApplyColorHex(hex)
                                                onDismiss()
                                            }
                                        }
                                    }
                                    DropTargetChip("→ Notizen", Color(0xFF818CF8)) {
                                        onUseItemInTarget(item, MiniAppId.MD)
                                        onDismiss()
                                    }
                                    DropTargetChip("→ 3D-CAD", Color(0xFF2DD4BF)) {
                                        onUseItemInTarget(item, MiniAppId.CAD)
                                        onDismiss()
                                    }
                                    DropTargetChip("→ Studio", Color(0xFFEC4899)) {
                                        onUseItemInTarget(item, MiniAppId.STUDIO)
                                        onDismiss()
                                    }
                                    DropTargetChip("→ Explorer", Color(0xFFFBBF24)) {
                                        onUseItemInTarget(item, MiniAppId.FILES)
                                        onDismiss()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Schließen", color = Color(0xFF38BDF8)) }
        },
        dismissButton = {
            if (items.isNotEmpty()) {
                TextButton(onClick = { UniversalDropAndCrossLinkEngine.clearDropItems() }) {
                    Text("Alle leeren", color = Color(0xFFF87171))
                }
            }
        }
    )
}

@Composable
private fun DropTargetChip(label: String, accent: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Cross-App Project & File Knowledge Graph Dialog.
 * Lets users link any CAD project, Markdown note, Explorer folder, Recipe, or Studio timeline
 * together and jump between linked modules with 1 tap!
 */
@Composable
fun CrossLinkGraphDialog(
    activeMiniApp: MiniAppId,
    activeItemTitle: String,
    availableNodes: List<CrossLinkNode>,
    onJumpToNode: (CrossLinkNode) -> Unit,
    onDismiss: () -> Unit
) {
    val allLinks by UniversalDropAndCrossLinkEngine.crossLinks.collectAsStateWithLifecycle()
    val relevantLinks = remember(allLinks, activeMiniApp) {
        UniversalDropAndCrossLinkEngine.linksTouchingRoute(activeMiniApp.routeKey)
    }

    var selectedTargetIdx by remember(availableNodes.size) { mutableStateOf(0) }
    var linkNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0C1322),
        titleContentColor = Color.White,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Link, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                Column {
                    Text("Projekt- & Datei-Verlinkung", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Aktiv: ${activeMiniApp.shortLabel} · $activeItemTitle",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 450.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Create a new cross-link from current active item to any other project/module
                Text("Neue Querverlinkung erstellen:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                val selectableTargets = remember(availableNodes, activeMiniApp, activeItemTitle) {
                    availableNodes.filterNot { it.routeKey == activeMiniApp.routeKey && it.title == activeItemTitle }
                }
                if (selectableTargets.isNotEmpty()) {
                    val safeIdx = selectedTargetIdx.coerceIn(0, selectableTargets.lastIndex)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        selectableTargets.take(12).forEachIndexed { idx, node ->
                            val targetApp = MiniAppId.fromRouteKey(node.routeKey)
                            FilterChip(
                                selected = safeIdx == idx,
                                onClick = { selectedTargetIdx = idx },
                                label = {
                                    Text("${targetApp.shortLabel}: ${node.title.take(14)}", style = MaterialTheme.typography.labelSmall)
                                }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = linkNote,
                            onValueChange = { linkNote = it },
                            placeholder = { Text("Beziehung (z. B. Bauplan, Einkauf)…", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val target = selectableTargets[safeIdx]
                                UniversalDropAndCrossLinkEngine.addCrossLink(
                                    from = CrossLinkNode(activeMiniApp.routeKey, activeItemTitle, activeItemTitle),
                                    to = target,
                                    note = linkNote
                                )
                                linkNote = ""
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("crosslink_add_btn")
                        ) { Text("Verlinken", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                    }
                }

                // Active module links ("Verknüpft mit...")
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Verknüpft mit ${activeMiniApp.shortLabel} (${relevantLinks.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF34D399)
                )
                if (relevantLinks.isEmpty()) {
                    Text(
                        text = "Noch keine Verknüpfungen für ${activeMiniApp.shortLabel}. Verbinde z. B. ein CAD-Teil mit seiner Notiz oder einem Rezept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                } else {
                    relevantLinks.forEach { edge ->
                        val isFromHere = MiniAppId.fromRouteKey(edge.from.routeKey) == activeMiniApp
                        val other = if (isFromHere) edge.to else edge.from
                        val otherApp = MiniAppId.fromRouteKey(other.routeKey)
                        val accent = Color(otherApp.accentHex)
                        Surface(
                            onClick = {
                                onJumpToNode(other)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(11.dp),
                            color = Color(0xFF131D31),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(accent))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${otherApp.shortLabel} · ${other.title}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (edge.note.isNotBlank()) {
                                        Text(edge.note, style = MaterialTheme.typography.labelSmall, color = accent)
                                    }
                                }
                                Icon(Icons.Filled.OpenInNew, null, tint = accent, modifier = Modifier.size(16.dp))
                                IconButton(
                                    onClick = { UniversalDropAndCrossLinkEngine.removeCrossLink(edge.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Verlinkung lösen", tint = Color(0xFFF87171), modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }

                if (allLinks.size > relevantLinks.size) {
                    Text(
                        text = "Alle Projekt-Verlinkungen (${allLinks.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                    allLinks.filterNot { it in relevantLinks }.take(6).forEach { edge ->
                        val aApp = MiniAppId.fromRouteKey(edge.from.routeKey)
                        val bApp = MiniAppId.fromRouteKey(edge.to.routeKey)
                        Surface(
                            onClick = {
                                onJumpToNode(edge.to)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0xFF0F1727),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${aApp.shortLabel} (${edge.from.title.take(12)}) ↔ ${bApp.shortLabel} (${edge.to.title.take(12)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Schließen", color = Color(0xFF38BDF8)) }
        }
    )
}

private fun parseHexLongOrNull(raw: String): Long? {
    val clean = raw.trim().removePrefix("#")
    return when (clean.length) {
        6 -> runCatching { ("FF$clean").toLong(16) }.getOrNull()
        8 -> runCatching { clean.toLong(16) }.getOrNull()
        else -> null
    }
}

private fun parseHexColorOrNull(raw: String): Color? = parseHexLongOrNull(raw)?.let { Color(it) }

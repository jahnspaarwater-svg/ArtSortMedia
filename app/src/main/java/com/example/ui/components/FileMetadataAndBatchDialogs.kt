package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BatchNoteMode
import com.example.data.BatchTagMode
import com.example.data.FileMetadataEngine
import com.example.data.MediaFileEntity
import com.example.ui.theme.JetBrainsMonoFamily

private val STARTER_HASHTAGS = listOf(
    "#Idee", "#Wichtig", "#Projekt", "#Favorit", "#Später", "#Inspiration", "#Musik", "#Video", "#Foto", "#Notiz"
)

/**
 * Single-file AND multi-file Hashtags & Metadata editor dialog.
 * Saves into Room DB AND optionally writes directly into JPEG EXIF + folder `.swipedeck_meta.json`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileMetadataTagsDialog(
    files: List<MediaFileEntity>,
    librarySuggestions: List<String>,
    onConfirm: (
        tags: List<String>,
        tagMode: BatchTagMode,
        noteText: String,
        noteMode: BatchNoteMode,
        ratingOverride: Int?,
        writeIntoDiskFiles: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    if (files.isEmpty()) return
    val isBatch = files.size > 1
    val primary = files.first()
    val accent = MaterialTheme.colorScheme.primary

    // Initial tags: for 1 file -> its tags; for batch -> empty (ready to ADD/REMOVE) while displaying common tags info
    val existingCommonTags = remember(files) {
        if (files.isEmpty()) emptyList()
        else {
            val perFile = files.map { FileMetadataEngine.parseTagsCsv(it.tagsCsv) }
            if (isBatch) {
                val firstLower = perFile.first().map { it.lowercase() }.toSet()
                perFile.first().filter { tag ->
                    val low = tag.lowercase()
                    perFile.all { list -> list.any { it.equals(low, ignoreCase = true) } }
                }.filter { it.lowercase() in firstLower }
            } else {
                perFile.first()
            }
        }
    }

    val activeTags = remember(files) {
        mutableStateListOf<String>().apply {
            if (!isBatch) addAll(existingCommonTags)
        }
    }
    var tagInput by remember { mutableStateOf("") }
    var tagMode by remember(isBatch) {
        mutableStateOf(if (isBatch) BatchTagMode.ADD else BatchTagMode.REPLACE)
    }
    var noteText by remember(files) {
        mutableStateOf(if (isBatch) "" else primary.metadataNote)
    }
    var noteMode by remember(isBatch) {
        mutableStateOf(if (isBatch) BatchNoteMode.KEEP else BatchNoteMode.OVERWRITE)
    }
    var ratingKeepUnchanged by remember(isBatch) { mutableStateOf(isBatch) }
    var ratingValue by remember(files) { mutableIntStateOf(if (isBatch) 0 else primary.metadataRating) }
    var writeIntoDiskFiles by remember { mutableStateOf(true) }

    fun addTagsFromInput(raw: String) {
        val parsed = FileMetadataEngine.parseTagsCsv(raw)
        parsed.forEach { t ->
            if (activeTags.none { it.equals(t, ignoreCase = true) }) {
                activeTags.add(t)
            }
        }
    }

    val allSuggestions = remember(librarySuggestions, activeTags.toList()) {
        (librarySuggestions + STARTER_HASHTAGS)
            .map { FileMetadataEngine.normalizeTag(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .filter { cand -> activeTags.none { it.equals(cand, ignoreCase = true) } }
            .take(16)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Tag, contentDescription = null, tint = accent)
                Column {
                    Text(
                        text = if (isBatch) "Hashtags & Metadaten (${files.size} Dateien)" else "Hashtags & Metadaten",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (isBatch) {
                            files.take(2).joinToString(", ") { it.name } + if (files.size > 2) " +${files.size - 2}" else ""
                        } else {
                            primary.name
                        },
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
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Batch Tag Mode selector
                if (isBatch) {
                    Text(
                        text = "Tag-Aktion für alle ${files.size} Dateien",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BatchTagMode.entries.forEach { mode ->
                            FilterChip(
                                selected = tagMode == mode,
                                onClick = { tagMode = mode },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("meta_tag_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    if (existingCommonTags.isNotEmpty()) {
                        Text(
                            text = "Bereits gemeinsam: ${existingCommonTags.joinToString(" ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent.copy(alpha = 0.9f),
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                }

                // Tag input row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = tagInput,
                        onValueChange = { value ->
                            if (value.endsWith(",") || value.endsWith(" ") || value.endsWith("\n")) {
                                addTagsFromInput(value)
                                tagInput = ""
                            } else {
                                tagInput = value
                            }
                        },
                        singleLine = true,
                        label = { Text("#Hashtag hinzufügen") },
                        placeholder = { Text("z.B. #Idee #Projekt") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("meta_hashtag_input")
                    )
                    Surface(
                        onClick = {
                            if (tagInput.isNotBlank()) {
                                addTagsFromInput(tagInput)
                                tagInput = ""
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("meta_hashtag_add_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Add, contentDescription = "Tag hinzufügen", tint = accent)
                        }
                    }
                }

                // Active tags chips
                if (activeTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeTags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = accent.copy(alpha = 0.20f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    IconButton(
                                        onClick = { activeTags.remove(tag) },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Tag entfernen",
                                            tint = Color.White.copy(alpha = 0.75f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = if (isBatch) "Tippe auf Vorschläge oder gib #Hashtags ein" else "Noch keine #Hashtags gespeichert",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B)
                    )
                }

                // 1-Tap Suggestion Chips
                if (allSuggestions.isNotEmpty()) {
                    Text(
                        text = "Schnell-Vorschläge (1-Tap)",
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
                        allSuggestions.forEach { suggestion ->
                            Surface(
                                onClick = {
                                    if (activeTags.none { it.equals(suggestion, ignoreCase = true) }) {
                                        activeTags.add(suggestion)
                                    }
                                },
                                shape = RoundedCornerShape(99.dp),
                                color = Color(0xFF171F33),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier.testTag("meta_suggest_${suggestion.removePrefix("#")}")
                            ) {
                                Text(
                                    text = "+ $suggestion",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCBD5E1),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Note / Info section
                if (isBatch) {
                    Text(
                        text = "Notiz / Info für alle ${files.size} Dateien",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BatchNoteMode.entries.forEach { m ->
                            FilterChip(
                                selected = noteMode == m,
                                onClick = { noteMode = m },
                                label = { Text(m.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                if (!isBatch || noteMode != BatchNoteMode.KEEP) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        minLines = 2,
                        maxLines = 4,
                        label = { Text("Metadaten-Notiz / Info") },
                        placeholder = { Text("Gedanken, Quelle, Ort, Stimmung, Infos…") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("meta_note_input")
                    )
                }

                // Rating selector (0–5 Stars)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Bewertung",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                            fontWeight = FontWeight.SemiBold
                        )
                        if (isBatch) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { ratingKeepUnchanged = !ratingKeepUnchanged }
                            ) {
                                Checkbox(
                                    checked = ratingKeepUnchanged,
                                    onCheckedChange = { ratingKeepUnchanged = it }
                                )
                                Text(
                                    text = "Unverändert",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                        }
                    }
                    if (!ratingKeepUnchanged) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            for (star in 1..5) {
                                IconButton(
                                    onClick = { ratingValue = if (ratingValue == star) 0 else star },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("meta_star_$star")
                                ) {
                                    Icon(
                                        imageVector = if (star <= ratingValue) Icons.Filled.Star else Icons.Filled.StarBorder,
                                        contentDescription = "$star Sterne",
                                        tint = if (star <= ratingValue) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.4f)
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (ratingValue > 0) "$ratingValue / 5" else "Keine",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }

                // Write into file toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141B2D), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Direkt in Datei / Metadaten speichern",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Schreibt in JPEG-EXIF & Ordner-.swipedeck_meta.json",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Switch(
                        checked = writeIntoDiskFiles,
                        onCheckedChange = { writeIntoDiskFiles = it },
                        modifier = Modifier.testTag("meta_write_disk_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (tagInput.isNotBlank()) addTagsFromInput(tagInput)
                    onConfirm(
                        activeTags.toList(),
                        tagMode,
                        noteText,
                        noteMode,
                        if (ratingKeepUnchanged) null else ratingValue,
                        writeIntoDiskFiles
                    )
                },
                modifier = Modifier.testTag("meta_save_confirm_btn")
            ) {
                Text(if (isBatch) "In ${files.size} Dateien speichern" else "Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * Multi-file Batch Rename dialog triggered from the Right-Click Context Menu when 2+ files are selected.
 */
@Composable
fun BatchRenameFilesDialog(
    files: List<MediaFileEntity>,
    onConfirm: (prefix: String, suffix: String, findText: String, replaceText: String, addCounter: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    if (files.isEmpty()) return
    val accent = MaterialTheme.colorScheme.primary
    var prefix by remember { mutableStateOf("") }
    var suffix by remember { mutableStateOf("") }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var addCounter by remember { mutableStateOf(false) }

    fun previewName(file: MediaFileEntity, index: Int): String {
        val hasExt = file.name.contains('.') && !file.name.startsWith('.')
        val ext = if (hasExt) "." + file.name.substringAfterLast('.') else ""
        var stem = if (hasExt) file.name.substringBeforeLast('.') else file.name
        if (findText.isNotEmpty()) {
            stem = stem.replace(findText, replaceText, ignoreCase = false)
        }
        val counterStr = if (addCounter) "_%02d".format(index + 1) else ""
        val combined = "$prefix$stem$suffix$counterStr"
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { stem }
        return "$combined$ext"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.DriveFileRenameOutline, null, tint = accent)
                Text("Mehrfach umbenennen (${files.size})", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it },
                    singleLine = true,
                    label = { Text("Präfix (davor)") },
                    placeholder = { Text("z.B. Projekt_") },
                    modifier = Modifier.fillMaxWidth().testTag("batch_rename_prefix")
                )
                OutlinedTextField(
                    value = suffix,
                    onValueChange = { suffix = it },
                    singleLine = true,
                    label = { Text("Suffix (danach)") },
                    placeholder = { Text("z.B. _final") },
                    modifier = Modifier.fillMaxWidth().testTag("batch_rename_suffix")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = findText,
                        onValueChange = { findText = it },
                        singleLine = true,
                        label = { Text("Suchen") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = replaceText,
                        onValueChange = { replaceText = it },
                        singleLine = true,
                        label = { Text("Ersetzen") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { addCounter = !addCounter },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = addCounter, onCheckedChange = { addCounter = it })
                    Text("Fortlaufend nummerieren (_01, _02…)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Vorschau:",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E1422), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    files.take(4).forEachIndexed { idx, f ->
                        Text(
                            text = "${f.name}  →  ${previewName(f, idx)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFFCBD5E1),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (files.size > 4) {
                        Text(
                            text = "… und ${files.size - 4} weitere Dateien",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(prefix, suffix, findText, replaceText, addCounter) },
                modifier = Modifier.testTag("batch_rename_confirm_btn")
            ) {
                Text("${files.size} umbenennen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

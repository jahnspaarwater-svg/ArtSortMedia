package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import com.example.ui.components.RadialPieNode
import com.example.ui.components.RadialPieRing
import com.example.ui.components.RadialPieTriggerPill
import com.example.ui.components.UniversalRadialPieMenuOverlay
import com.example.ui.components.studioSwipeDownToClose
import com.example.ui.components.twoFingerContextMenu
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MediaFileEntity
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.delay
import kotlin.math.ceil

enum class MdViewMode(val label: String) {
    EDIT("Edit"),
    SPLIT("Split"),
    PREVIEW("Vorschau")
}

private data class MdHeading(
    val level: Int,
    val title: String,
    val charOffset: Int
)

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class TaskItem(val lineIndex: Int, val checked: Boolean, val text: String) : MdBlock
    data class BulletItem(val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Callout(val kind: String, val text: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data class CodeBlock(val code: String) : MdBlock
    data object Divider : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

private data class GlobalNoteHit(
    val file: MediaFileEntity,
    val lineNumber: Int,
    val snippet: String
)

/**
 * Lightweight Obsidian-style Markdown & Text Workspace:
 * - Multi-Tab management with unsaved indicator, tab switcher, and quick new .md note creation
 * - Responsive Edit / Split / Preview modes + 2-Tab Compare Split
 * - Find & Replace bar with match counter, prev/next selection jump, case sensitivity, Replace & Replace All
 * - Markdown formatting toolbar with per-tab Undo/Redo
 * - Live interactive Markdown Preview (tappable `- [ ]` checkboxes + clickable `[[Wiki-Links]]`)
 * - Outline (Headings) & Backlinks sheet + 1-tap File Explorer integration
 */
@Composable
fun MarkdownWorkspaceScreen(
    openTabs: List<MediaFileEntity>,
    activeTabId: Long?,
    allTextFiles: List<MediaFileEntity>,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onOpenExistingFile: (MediaFileEntity) -> Unit,
    onCreateNewNote: (title: String) -> Unit,
    onSaveTab: (fileId: Long, content: String) -> Unit,
    onOpenOrCreateWikiLink: (title: String) -> Unit,
    onOpenExplorer: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val accent = MaterialTheme.colorScheme.primary
    val activeFile = remember(openTabs, activeTabId) {
        openTabs.firstOrNull { it.id == activeTabId } ?: openTabs.firstOrNull()
    }

    // Per-tab draft TextFieldValue, saved baseline, and Undo/Redo stacks
    val drafts = remember { mutableStateMapOf<Long, TextFieldValue>() }
    val savedSnapshots = remember { mutableStateMapOf<Long, String>() }
    val undoStacks = remember { mutableStateMapOf<Long, MutableList<String>>() }
    val redoStacks = remember { mutableStateMapOf<Long, MutableList<String>>() }

    // Synchronize incoming openTabs into draft map (loads full text from disk when file:// URI exists)
    LaunchedEffect(openTabs) {
        openTabs.forEach { tab ->
            val diskText = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(tab.uriString)
                    if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                        val f = File(uri.path!!)
                        if (f.exists() && f.isFile && f.length() <= 2_000_000L) f.readText()
                        else tab.textPreview
                    } else {
                        tab.textPreview
                    }
                }.getOrDefault(tab.textPreview)
            }
            val prevSaved = savedSnapshots[tab.id]
            if (prevSaved == null) {
                savedSnapshots[tab.id] = diskText
                drafts[tab.id] = TextFieldValue(diskText)
            } else if (prevSaved != diskText && drafts[tab.id]?.text == prevSaved) {
                savedSnapshots[tab.id] = diskText
                drafts[tab.id] = TextFieldValue(diskText)
            }
        }
    }

    var viewMode by remember { mutableStateOf(MdViewMode.SPLIT) }
    var compareSplit by remember { mutableStateOf(false) }
    var secondaryTabId by remember { mutableStateOf<Long?>(null) }

    // Keep secondaryTabId valid when tabs change
    LaunchedEffect(openTabs, activeFile?.id) {
        val otherTabs = openTabs.filter { it.id != activeFile?.id }
        if (otherTabs.isEmpty()) {
            compareSplit = false
            secondaryTabId = null
        } else if (secondaryTabId == null || otherTabs.none { it.id == secondaryTabId }) {
            secondaryTabId = otherTabs.first().id
        }
    }

    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var useRegex by remember { mutableStateOf(false) }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    var showTabPickerDialog by remember { mutableStateOf(false) }
    var showOutlineDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showGlobalSearchDialog by remember { mutableStateOf(false) }
    var showCopyExportDialog by remember { mutableStateOf(false) }
    var editorFontSizeSp by remember { mutableIntStateOf(14) }
    var copyFeedback by remember { mutableStateOf<String?>(null) }
    var pieMenuAnchor by remember { mutableStateOf<Offset?>(null) }

    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(copyFeedback) {
        if (copyFeedback != null) {
            delay(1800)
            copyFeedback = null
        }
    }

    val activeId = activeFile?.id
    val currentValue = activeId?.let { drafts[it] } ?: TextFieldValue(activeFile?.textPreview.orEmpty())
    val currentText = currentValue.text
    val isActiveDirty = activeId != null && currentText != (savedSnapshots[activeId] ?: activeFile.textPreview)

    fun updateTabDraft(fileId: Long, nextValue: TextFieldValue, pushUndo: Boolean = true) {
        val prev = drafts[fileId]?.text.orEmpty()
        if (pushUndo && prev != nextValue.text) {
            val stack = undoStacks.getOrPut(fileId) { mutableListOf() }
            if (stack.lastOrNull() != prev) {
                stack.add(prev)
                if (stack.size > 40) stack.removeAt(0)
            }
            redoStacks[fileId]?.clear()
        }
        drafts[fileId] = nextValue
    }

    fun performUndo(fileId: Long) {
        val uStack = undoStacks[fileId] ?: return
        if (uStack.isEmpty()) return
        val prev = uStack.removeAt(uStack.lastIndex)
        val cur = drafts[fileId]?.text.orEmpty()
        redoStacks.getOrPut(fileId) { mutableListOf() }.add(cur)
        drafts[fileId] = TextFieldValue(prev, TextRange(prev.length))
    }

    fun performRedo(fileId: Long) {
        val rStack = redoStacks[fileId] ?: return
        if (rStack.isEmpty()) return
        val next = rStack.removeAt(rStack.lastIndex)
        val cur = drafts[fileId]?.text.orEmpty()
        undoStacks.getOrPut(fileId) { mutableListOf() }.add(cur)
        drafts[fileId] = TextFieldValue(next, TextRange(next.length))
    }

    fun saveActiveTab() {
        val id = activeId ?: return
        val txt = drafts[id]?.text ?: return
        savedSnapshots[id] = txt
        onSaveTab(id, txt)
    }

    fun saveSpecificTab(id: Long) {
        val txt = drafts[id]?.text ?: return
        savedSnapshots[id] = txt
        onSaveTab(id, txt)
    }

    // Compute Find & Replace matches on active tab (supports Regex + Case-Sensitive)
    val regexValid = remember(findQuery, useRegex, caseSensitive) {
        if (!useRegex || findQuery.isEmpty()) true
        else runCatching {
            val opts = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            Regex(findQuery, opts)
            true
        }.getOrDefault(false)
    }
    val matchRanges = remember(currentText, findQuery, caseSensitive, useRegex) {
        findAllMatches(currentText, findQuery, caseSensitive, useRegex)
    }
    LaunchedEffect(matchRanges.size) {
        if (matchRanges.isEmpty()) activeMatchIdx = 0
        else if (activeMatchIdx >= matchRanges.size) activeMatchIdx = 0
    }

    fun jumpToMatch(index: Int) {
        val id = activeId ?: return
        if (matchRanges.isEmpty()) return
        val wrapped = ((index % matchRanges.size) + matchRanges.size) % matchRanges.size
        activeMatchIdx = wrapped
        val range = matchRanges[wrapped]
        drafts[id] = currentValue.copy(selection = TextRange(range.first, range.last + 1))
    }

    fun replaceCurrentMatch() {
        val id = activeId ?: return
        if (matchRanges.isEmpty()) return
        val idx = activeMatchIdx.coerceIn(0, matchRanges.lastIndex)
        val range = matchRanges[idx]
        val nextText = currentText.replaceRange(range, replaceQuery)
        val cursor = range.first + replaceQuery.length
        updateTabDraft(id, TextFieldValue(nextText, TextRange(cursor)))
    }

    fun replaceAllMatches() {
        val id = activeId ?: return
        if (findQuery.isEmpty() || matchRanges.isEmpty()) return
        val nextText = if (useRegex) {
            runCatching {
                val opts = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
                Regex(findQuery, opts).replace(currentText, replaceQuery)
            }.getOrDefault(currentText)
        } else {
            currentText.replace(findQuery, replaceQuery, ignoreCase = !caseSensitive)
        }
        updateTabDraft(id, TextFieldValue(nextText, TextRange(nextText.length)))
    }

    fun applyFormatting(prefix: String, suffix: String = "", placeholder: String = "") {
        val id = activeId ?: return
        val v = drafts[id] ?: TextFieldValue("")
        val selStart = v.selection.min.coerceIn(0, v.text.length)
        val selEnd = v.selection.max.coerceIn(0, v.text.length)
        val selected = v.text.substring(selStart, selEnd)
        val inner = selected.ifEmpty { placeholder }
        val replacement = "$prefix$inner$suffix"
        val nextText = v.text.replaceRange(selStart, selEnd, replacement)
        val nextCursor = if (selected.isEmpty() && placeholder.isNotEmpty()) {
            TextRange(selStart + prefix.length, selStart + prefix.length + placeholder.length)
        } else {
            TextRange(selStart + replacement.length)
        }
        updateTabDraft(id, TextFieldValue(nextText, nextCursor))
    }

    fun toggleCheckboxLine(fileId: Long, lineIndex: Int) {
        val v = drafts[fileId] ?: return
        val lines = v.text.split("\n").toMutableList()
        if (lineIndex !in lines.indices) return
        val line = lines[lineIndex]
        val updated = when {
            line.contains("- [ ]") -> line.replaceFirst("- [ ]", "- [x]")
            line.contains("- [x]") -> line.replaceFirst("- [x]", "- [ ]")
            line.contains("- [X]") -> line.replaceFirst("- [X]", "- [ ]")
            else -> line
        }
        lines[lineIndex] = updated
        val next = lines.joinToString("\n")
        updateTabDraft(fileId, TextFieldValue(next, v.selection))
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A0D14)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .twoFingerContextMenu(enabled = pieMenuAnchor == null) { anchor ->
                    pieMenuAnchor = anchor
                }
        ) {
            val pieViewportW = constraints.maxWidth.toFloat()
            val pieViewportH = constraints.maxHeight.toFloat()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
            // =================================================================
            // 1. TOP TOOLBAR (Back, View Mode Pills, Split Compare, Find, Outline, Explorer, Save)
            // =================================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1120).copy(alpha = 0.96f))
                    .studioSwipeDownToClose(onClose = onClose)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = onClose,
                    shape = CircleShape,
                    color = Color(0xFF131C30),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.size(38.dp).testTag("md_close_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }

                // Edit / Split / Preview Segmented Pills
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MdViewMode.entries.forEach { mode ->
                        val selected = viewMode == mode
                        Surface(
                            onClick = { viewMode = mode },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent.copy(alpha = 0.24f) else Color(0xFF161D2F),
                            border = BorderStroke(
                                1.dp,
                                if (selected) accent else Color.White.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier.testTag("md_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (viewMode == MdViewMode.SPLIT && openTabs.size >= 2) {
                        Surface(
                            onClick = { compareSplit = !compareSplit },
                            shape = RoundedCornerShape(10.dp),
                            color = if (compareSplit) Color(0xFF34D399).copy(alpha = 0.2f) else Color(0xFF161D2F),
                            border = BorderStroke(
                                1.dp,
                                if (compareSplit) Color(0xFF34D399) else Color.White.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier.testTag("md_compare_split_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.ViewColumn,
                                    contentDescription = "2-Tab Split",
                                    tint = if (compareSplit) Color(0xFF34D399) else Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "2-Tab",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (compareSplit) Color(0xFF34D399) else Color.White.copy(alpha = 0.75f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = { showGlobalSearchDialog = true },
                    modifier = Modifier.size(38.dp).testTag("md_global_search_btn")
                ) {
                    Icon(
                        Icons.Filled.ManageSearch,
                        contentDescription = "In allen Notizen suchen",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { showFindBar = !showFindBar },
                    modifier = Modifier.size(38.dp).testTag("md_find_toggle_btn")
                ) {
                    Icon(
                        Icons.Filled.FindReplace,
                        contentDescription = "Suchen & Ersetzen",
                        tint = if (showFindBar) accent else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { showOutlineDialog = true },
                    modifier = Modifier.size(38.dp).testTag("md_outline_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = "Gliederung & Backlinks",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { showCopyExportDialog = true },
                    enabled = activeId != null,
                    modifier = Modifier.size(38.dp).testTag("md_copy_export_btn")
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "Kopieren als HTML / Text",
                        tint = if (copyFeedback != null) Color(0xFF34D399) else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onOpenExplorer,
                    modifier = Modifier.size(38.dp).testTag("md_open_explorer_btn")
                ) {
                    Icon(
                        Icons.Filled.FolderOpen,
                        contentDescription = "Dateiexplorer öffnen",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { saveActiveTab() },
                    enabled = activeId != null,
                    modifier = Modifier.size(38.dp).testTag("md_save_btn")
                ) {
                    Icon(
                        Icons.Filled.Save,
                        contentDescription = "Speichern",
                        tint = if (isActiveDirty) accent else Color(0xFF34D399),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // =================================================================
            // 2. OBSIDIAN-STYLE MULTI-TAB BAR
            // =================================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0C101B))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                openTabs.forEach { tab ->
                    val isSelected = tab.id == activeFile?.id
                    val tabDirty = (drafts[tab.id]?.text ?: tab.textPreview) !=
                        (savedSnapshots[tab.id] ?: tab.textPreview)
                    Surface(
                        onClick = { onSelectTab(tab.id) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) Color(0xFF1A2236) else Color(0xFF111624),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accent else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier.testTag("md_tab_${tab.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Description,
                                contentDescription = null,
                                tint = if (isSelected) accent else Color(0xFF94A3B8),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = tab.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (tabDirty) {
                                Spacer(Modifier.width(5.dp))
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (tabDirty) saveSpecificTab(tab.id)
                                        onCloseTab(tab.id)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Tab schließen",
                                    tint = Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                // "+" Add Tab / New Note Button
                Surface(
                    onClick = { showTabPickerDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("md_add_tab_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Add, "Tab hinzufügen", tint = accent, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Tab", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // =================================================================
            // 3. COLLAPSIBLE FIND & REPLACE BAR
            // =================================================================
            if (showFindBar && activeId != null) {
                Surface(
                    color = Color(0xFF121828),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = findQuery,
                                onValueChange = {
                                    findQuery = it
                                    activeMatchIdx = 0
                                },
                                placeholder = { Text("Suchen…", style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Filled.Search, null, modifier = Modifier.size(16.dp)) },
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("md_find_input")
                            )

                            Text(
                                text = if (findQuery.isEmpty()) "0/0"
                                else if (matchRanges.isEmpty()) "0/0"
                                else "${activeMatchIdx + 1}/${matchRanges.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = if (matchRanges.isNotEmpty()) accent else Color(0xFF94A3B8)
                            )

                            IconButton(
                                onClick = { jumpToMatch(activeMatchIdx - 1) },
                                enabled = matchRanges.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Filled.KeyboardArrowUp, "Vorheriger Treffer", tint = Color.White)
                            }
                            IconButton(
                                onClick = { jumpToMatch(activeMatchIdx + 1) },
                                enabled = matchRanges.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, "Nächster Treffer", tint = Color.White)
                            }
                            Surface(
                                onClick = { caseSensitive = !caseSensitive },
                                shape = RoundedCornerShape(8.dp),
                                color = if (caseSensitive) accent.copy(alpha = 0.25f) else Color(0xFF1C2438),
                                border = BorderStroke(1.dp, if (caseSensitive) accent else Color.White.copy(alpha = 0.1f))
                            ) {
                                Text(
                                    text = "Aa",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = if (caseSensitive) accent else Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                onClick = { useRegex = !useRegex },
                                shape = RoundedCornerShape(8.dp),
                                color = if (useRegex) accent.copy(alpha = 0.25f) else Color(0xFF1C2438),
                                border = BorderStroke(
                                    1.dp,
                                    if (!regexValid) Color(0xFFF87171) else if (useRegex) accent else Color.White.copy(alpha = 0.1f)
                                ),
                                modifier = Modifier.testTag("md_regex_toggle_btn")
                            ) {
                                Text(
                                    text = ".*",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = if (!regexValid) Color(0xFFF87171) else if (useRegex) accent else Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                                )
                            }
                        }

                        if (useRegex && !regexValid) {
                            Text(
                                text = "Ungültiger Regex-Ausdruck",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFF87171)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = { replaceQuery = it },
                                placeholder = { Text("Ersetzen mit…", style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("md_replace_input")
                            )
                            OutlinedButton(
                                onClick = { replaceCurrentMatch() },
                                enabled = matchRanges.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("md_replace_one_btn")
                            ) {
                                Text("Ersetzen", style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { replaceAllMatches() },
                                enabled = matchRanges.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("md_replace_all_btn")
                            ) {
                                Text("Alle", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            }

            // =================================================================
            // 4. MARKDOWN FORMATTING & UNDO/REDO TOOLBAR
            // =================================================================
            if (activeId != null && viewMode != MdViewMode.PREVIEW) {
                val canUndo = undoStacks[activeId]?.isNotEmpty() == true
                val canRedo = redoStacks[activeId]?.isNotEmpty() == true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E1320))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { performUndo(activeId) },
                        enabled = canUndo,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            "Rückgängig",
                            tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { performRedo(activeId) },
                        enabled = canRedo,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            "Wiederholen",
                            tint = if (canRedo) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    MdFormatChip("Vorlage") { showTemplatesDialog = true }
                    MdFormatChip("H1") { applyFormatting("# ", "", "Überschrift") }
                    MdFormatChip("H2") { applyFormatting("## ", "", "Abschnitt") }
                    MdFormatChip("H3") { applyFormatting("### ", "", "Unterpunkt") }
                    MdFormatChip("B") { applyFormatting("**", "**", "fett") }
                    MdFormatChip("I") { applyFormatting("*", "*", "kursiv") }
                    MdFormatChip("~~S~~") { applyFormatting("~~", "~~", "gestrichen") }
                    MdFormatChip("☑") { applyFormatting("\n- [ ] ", "", "Aufgabe") }
                    MdFormatChip("•") { applyFormatting("\n- ", "", "Punkt") }
                    MdFormatChip("Tabelle") {
                        applyFormatting(
                            "\n| Spalte A | Spalte B | Status |\n| --- | --- | --- |\n| Eintrag 1 | Details | Offen |\n| Eintrag 2 | Details | Fertig |\n",
                            "",
                            ""
                        )
                    }
                    MdFormatChip("Code") { applyFormatting("`", "`", "code") }
                    MdFormatChip("Block") { applyFormatting("\n```\n", "\n```\n", "Code-Block") }
                    MdFormatChip("Callout") { applyFormatting("\n> [!TIP] ", "", "Wichtiger Hinweis") }
                    MdFormatChip(">") { applyFormatting("\n> ", "", "Zitat") }
                    MdFormatChip("Datum") {
                        val stamp = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())
                        applyFormatting(stamp, "", "")
                    }
                    MdFormatChip("[[Link]]") { applyFormatting("[[", "]]", "Notiz") }
                    MdFormatChip("---") { applyFormatting("\n---\n", "", "") }
                    MdFormatChip("A-") { editorFontSizeSp = (editorFontSizeSp - 1).coerceAtLeast(11) }
                    MdFormatChip("A+") { editorFontSizeSp = (editorFontSizeSp + 1).coerceAtMost(22) }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
            }

            // =================================================================
            // 5. MAIN WORKSPACE CANVAS (EDIT / SPLIT / PREVIEW / 2-TAB COMPARE)
            // =================================================================
            if (activeFile == null || activeId == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Filled.Description,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(52.dp)
                        )
                        Text("Markdown-Workspace", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "Öffne eine bestehende Notiz oder erstelle eine neue .md-Datei mit Tabs, Split-Ansicht & Wiki-Links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { showTabPickerDialog = true }) {
                                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Notiz öffnen / neu")
                            }
                            OutlinedButton(onClick = onOpenExplorer) {
                                Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Explorer")
                            }
                        }
                    }
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val isWide = maxWidth >= 600.dp

                    when (viewMode) {
                        MdViewMode.EDIT -> {
                            MarkdownEditorPane(
                                value = currentValue,
                                onValueChange = { updateTabDraft(activeId, it) },
                                accent = accent,
                                fontSizeSp = editorFontSizeSp,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        MdViewMode.PREVIEW -> {
                            MarkdownPreviewPane(
                                markdown = currentText,
                                accent = accent,
                                fontSizeSp = editorFontSizeSp,
                                onToggleCheckbox = { lineIdx -> toggleCheckboxLine(activeId, lineIdx) },
                                onOpenWikiLink = onOpenOrCreateWikiLink,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        MdViewMode.SPLIT -> {
                            val secFile = if (compareSplit) openTabs.firstOrNull { it.id == secondaryTabId } else null

                            val primaryPane: @Composable (Modifier) -> Unit = { mod ->
                                MarkdownEditorPane(
                                    value = currentValue,
                                    onValueChange = { updateTabDraft(activeId, it) },
                                    accent = accent,
                                    fontSizeSp = editorFontSizeSp,
                                    headerLabel = if (compareSplit) activeFile.name else "Editor",
                                    modifier = mod
                                )
                            }

                            val secondaryPane: @Composable (Modifier) -> Unit = { mod ->
                                if (compareSplit && secFile != null) {
                                    val secVal = drafts[secFile.id] ?: TextFieldValue(secFile.textPreview)
                                    Column(modifier = mod) {
                                        // Secondary Tab Selector Strip
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFF101626))
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "Split-Tab:",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF34D399),
                                                fontWeight = FontWeight.Bold
                                            )
                                            openTabs.filter { it.id != activeId }.forEach { candidate ->
                                                val isSec = candidate.id == secFile.id
                                                FilterChip(
                                                    selected = isSec,
                                                    onClick = { secondaryTabId = candidate.id },
                                                    label = { Text(candidate.name, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        MarkdownEditorPane(
                                            value = secVal,
                                            onValueChange = { updateTabDraft(secFile.id, it) },
                                            accent = Color(0xFF34D399),
                                            fontSizeSp = editorFontSizeSp,
                                            modifier = Modifier.weight(1f).fillMaxWidth()
                                        )
                                    }
                                } else {
                                    MarkdownPreviewPane(
                                        markdown = currentText,
                                        accent = accent,
                                        fontSizeSp = editorFontSizeSp,
                                        headerLabel = "Live-Vorschau",
                                        onToggleCheckbox = { lineIdx -> toggleCheckboxLine(activeId, lineIdx) },
                                        onOpenWikiLink = onOpenOrCreateWikiLink,
                                        modifier = mod
                                    )
                                }
                            }

                            if (isWide) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    primaryPane(Modifier.weight(1f).fillMaxHeight())
                                    VerticalDivider(color = Color.White.copy(alpha = 0.12f))
                                    secondaryPane(Modifier.weight(1f).fillMaxHeight())
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    primaryPane(Modifier.weight(1f).fillMaxWidth())
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.14f), thickness = 1.5.dp)
                                    secondaryPane(Modifier.weight(1f).fillMaxWidth())
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // 6. BOTTOM STATUS BAR (Words · Read Time · Task Progress · Save Status)
                // =============================================================
                val wordCount = remember(currentText) {
                    currentText.trim().takeIf { it.isNotEmpty() }?.split(Regex("\\s+"))?.size ?: 0
                }
                val readMins = remember(wordCount) {
                    if (wordCount == 0) 0 else ceil(wordCount / 200.0).toInt().coerceAtLeast(1)
                }
                val taskStats = remember(currentText) {
                    val lines = currentText.split("\n")
                    val done = lines.count { val t = it.trimStart(); t.startsWith("- [x] ") || t.startsWith("- [X] ") }
                    val open = lines.count { it.trimStart().startsWith("- [ ] ") }
                    done to (done + open)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E1320))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "$wordCount W · ~${readMins}m · ${editorFontSizeSp}sp",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (taskStats.second > 0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (taskStats.first == taskStats.second) Color(0xFF34D399).copy(alpha = 0.2f) else accent.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "☑ ${taskStats.first}/${taskStats.second}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (taskStats.first == taskStats.second) Color(0xFF34D399) else accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (copyFeedback != null) {
                            Text(
                                text = copyFeedback!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF34D399),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = if (isActiveDirty) "● Ungespeichert" else "✓ Gespeichert",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isActiveDirty) accent else Color(0xFF34D399)
                    )
                }
            }
            }

            RadialPieTriggerPill(
                label = "Pi-Menü",
                accent = Color(0xFF818CF8),
                testTagName = "md_pie_btn",
                onClick = { pieMenuAnchor = Offset.Zero },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = 42.dp)
            )

            pieMenuAnchor?.let { anchor ->
                val canUndoMd = activeId != null && undoStacks[activeId].orEmpty().isNotEmpty()
                val rings = remember(viewMode, showFindBar, isActiveDirty, canUndoMd) {
                    listOf(
                        RadialPieRing(
                            label = "Format",
                            accentHex = 0xFF818CF8L,
                            nodes = listOf(
                                RadialPieNode("h1", "Titel #", Icons.Filled.Description, 0xFF38BDF8L),
                                RadialPieNode("bold", "Fett", Icons.Filled.AutoAwesome, 0xFFFBBF24L),
                                RadialPieNode("italic", "Kursiv", Icons.Filled.Lightbulb, 0xFFC084FCL),
                                RadialPieNode("code", "Code", Icons.Filled.ContentCopy, 0xFF2DD4BFL),
                                RadialPieNode("list", "Liste", Icons.AutoMirrored.Filled.FormatListBulleted, 0xFF34D399L),
                                RadialPieNode("todo", "Aufgabe", Icons.Filled.CheckBox, 0xFF60A5FAL),
                                RadialPieNode("link", "Wiki-Link", Icons.Filled.Link, 0xFFF472B6L),
                                RadialPieNode("undo", "Undo", Icons.AutoMirrored.Filled.Undo, 0xFF94A3B8L, enabled = canUndoMd)
                            )
                        ),
                        RadialPieRing(
                            label = "Dokument",
                            accentHex = 0xFF34D399L,
                            nodes = listOf(
                                RadialPieNode("mode", "Ansicht", Icons.Filled.ViewColumn, 0xFF38BDF8L),
                                RadialPieNode("find", "Suchen", Icons.Filled.FindReplace, 0xFFFBBF24L, active = showFindBar),
                                RadialPieNode("outline", "Gliederung", Icons.Filled.ManageSearch, 0xFFA78BFAL),
                                RadialPieNode("templates", "Vorlagen", Icons.Filled.Add, 0xFF2DD4BFL),
                                RadialPieNode("export", "Kopie/Exp", Icons.Filled.ContentCopy, 0xFF60A5FAL),
                                RadialPieNode("font_up", "Text +", Icons.Filled.KeyboardArrowUp, 0xFFC084FCL),
                                RadialPieNode("explorer", "Explorer", Icons.Filled.FolderOpen, 0xFFF59E0BL),
                                RadialPieNode("save", "Speichern", Icons.Filled.Save, 0xFF34D399L, enabled = activeId != null)
                            )
                        )
                    )
                }
                UniversalRadialPieMenuOverlay(
                    anchorPx = anchor,
                    viewportWidthPx = pieViewportW,
                    viewportHeightPx = pieViewportH,
                    rings = rings,
                    initialRingIndex = 0,
                    titleHint = "2-Finger-Tipp • Markdown Pi-Menü",
                    onSelectNode = { id ->
                        when (id) {
                            "h1" -> applyFormatting("# ", "", "Überschrift")
                            "bold" -> applyFormatting("**", "**", "Text")
                            "italic" -> applyFormatting("*", "*", "Text")
                            "code" -> applyFormatting("`", "`", "code")
                            "list" -> applyFormatting("- ", "", "Punkt")
                            "todo" -> applyFormatting("- [ ] ", "", "Aufgabe")
                            "link" -> applyFormatting("[[", "]]", "Notiz")
                            "undo" -> activeId?.let { tabId ->
                                val stack = undoStacks[tabId]
                                if (!stack.isNullOrEmpty()) {
                                    val prev = stack.removeAt(stack.lastIndex)
                                    redoStacks.getOrPut(tabId) { mutableListOf() }.add(currentText)
                                    drafts[tabId] = TextFieldValue(prev, TextRange(prev.length))
                                }
                            }
                            "mode" -> {
                                val modes = MdViewMode.entries
                                viewMode = modes[(modes.indexOf(viewMode) + 1) % modes.size]
                            }
                            "find" -> showFindBar = !showFindBar
                            "outline" -> showOutlineDialog = true
                            "templates" -> showTemplatesDialog = true
                            "export" -> showCopyExportDialog = true
                            "font_up" -> editorFontSizeSp = if (editorFontSizeSp >= 22) 12 else editorFontSizeSp + 2
                            "explorer" -> onOpenExplorer()
                            "save" -> activeId?.let { tabId ->
                                savedSnapshots[tabId] = currentText
                                onSaveTab(tabId, currentText)
                            }
                        }
                    },
                    onDismiss = { pieMenuAnchor = null }
                )
            }
        }
    }

    // =========================================================================
    // DIALOG: TAB PICKER / CREATE NEW .MD NOTE
    // =========================================================================
    if (showTabPickerDialog) {
        var newNoteName by remember { mutableStateOf("") }
        var filterQuery by remember { mutableStateOf("") }
        val filteredFiles = remember(allTextFiles, filterQuery) {
            if (filterQuery.isBlank()) allTextFiles
            else allTextFiles.filter { it.name.contains(filterQuery, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showTabPickerDialog = false },
            title = { Text("Tab öffnen oder neue Notiz", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newNoteName,
                            onValueChange = { newNoteName = it },
                            label = { Text("Neue .md Notiz") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("md_new_note_input")
                        )
                        Button(
                            onClick = {
                                if (newNoteName.isNotBlank()) {
                                    onCreateNewNote(newNoteName.trim())
                                    showTabPickerDialog = false
                                }
                            },
                            enabled = newNoteName.isNotBlank(),
                            modifier = Modifier.testTag("md_new_note_confirm_btn")
                        ) { Text("+ Neu") }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Bestehende Dateien filtern…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        itemsIndexed(filteredFiles) { _, item ->
                            val alreadyOpen = openTabs.any { it.id == item.id }
                            Surface(
                                onClick = {
                                    onOpenExistingFile(item)
                                    showTabPickerDialog = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (alreadyOpen) accent.copy(alpha = 0.16f) else Color(0xFF141B2D),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Description, null, tint = accent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (alreadyOpen) {
                                        Text("Offen", style = MaterialTheme.typography.labelSmall, color = accent)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTabPickerDialog = false }) { Text("Schließen") }
            }
        )
    }

    // =========================================================================
    // DIALOG: GLIEDERUNG (OUTLINE) & BACKLINKS
    // =========================================================================
    if (showOutlineDialog && activeFile != null && activeId != null) {
        val headings = remember(currentText) { extractHeadings(currentText) }
        val activeStem = activeFile.name.substringBeforeLast('.')
        val backlinks = remember(allTextFiles, activeFile.id, activeStem) {
            val pattern = "[[$activeStem]]"
            allTextFiles.filter { other ->
                val body = drafts[other.id]?.text ?: other.textPreview
                other.id != activeFile.id &&
                    body.contains(pattern, ignoreCase = true)
            }
        }

        AlertDialog(
            onDismissRequest = { showOutlineDialog = false },
            title = { Text("Gliederung & Backlinks", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Überschriften (${headings.size})", style = MaterialTheme.typography.labelLarge, color = accent, fontWeight = FontWeight.Bold)
                    if (headings.isEmpty()) {
                        Text("Keine Markdown-Überschriften (# …) gefunden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        headings.forEach { h ->
                            Surface(
                                onClick = {
                                    drafts[activeId] = currentValue.copy(selection = TextRange(h.charOffset))
                                    if (viewMode == MdViewMode.PREVIEW) viewMode = MdViewMode.SPLIT
                                    showOutlineDialog = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF141B2D),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${"  ".repeat((h.level - 1).coerceAtLeast(0))}H${h.level} · ${h.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    Text("Backlinks auf [[$activeStem]] (${backlinks.size})", style = MaterialTheme.typography.labelLarge, color = Color(0xFF34D399), fontWeight = FontWeight.Bold)
                    if (backlinks.isEmpty()) {
                        Text("Noch keine andere Notiz verlinkt auf [[$activeStem]].", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        backlinks.forEach { ref ->
                            Surface(
                                onClick = {
                                    onOpenExistingFile(ref)
                                    showOutlineDialog = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF122320),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Link, null, tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(ref.name, style = MaterialTheme.typography.bodySmall, color = Color.White)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showOutlineDialog = false }) { Text("Fertig") }
            }
        )
    }

    // =========================================================================
    // DIALOG: VORLAGEN (TEMPLATES)
    // =========================================================================
    if (showTemplatesDialog && activeId != null) {
        val today = remember { SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date()) }
        val templates = remember(today) {
            listOf(
                "Tagesnotiz ($today)" to "# Tagesnotiz · $today\n\n## Fokus heute\n- [ ] Wichtigste Aufgabe\n- [ ] Zweite Priorität\n\n## Notizen & Ideen\n- \n\n> [!TIP] Rückblick am Abend festhalten\n",
                "Checkliste" to "## Checkliste\n- [ ] Schritt 1 vorbereiten\n- [ ] Materialien prüfen\n- [ ] Review abschließen\n- [ ] Final exportieren\n",
                "Meeting-Notiz" to "# Meeting · $today\n\n**Teilnehmer:** \n**Ziel:** \n\n## Besprochene Punkte\n- \n\n## Offene Aufgaben\n- [ ] Verantwortlich: \n",
                "Video-Skript (Studio)" to "# Video-Skript\n\n| Zeit | Szene (V1/V2) | Text / Sprecher |\n| --- | --- | --- |\n| 00:00 | Intro-Clip | Hook-Satz |\n| 00:05 | Hauptszene | Kernbotschaft |\n| 00:25 | Outro + CTA | Abschluss |\n\n> [!INFO] Audio-Track A2 für Hintergrundmusik nutzen\n",
                "Projektplan" to "# Projektplan\n\n> [!INFO] Verknüpfe Detailnotizen mit [[Projekt-Ideen]]\n\n## Meilensteine\n- [ ] Konzept & Recherche\n- [ ] Umsetzung\n- [ ] Feinschliff & Release\n\n## Risiken & Hinweise\n> [!WARN] Pufferzeit einplanen\n"
            )
        }
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.AutoAwesome, null, tint = accent)
                    Text("Vorlage einfügen", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    templates.forEach { (title, body) ->
                        Surface(
                            onClick = {
                                applyFormatting(body, "", "")
                                showTemplatesDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF141B2D),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Description, null, tint = accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplatesDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    // =========================================================================
    // DIALOG: GLOBALE VOLLTEXTSUCHE ÜBER ALLE NOTIZEN
    // =========================================================================
    if (showGlobalSearchDialog) {
        var globalQuery by remember { mutableStateOf("") }
        var searchHits by remember { mutableStateOf<List<GlobalNoteHit>>(emptyList()) }
        var isSearching by remember { mutableStateOf(false) }

        LaunchedEffect(globalQuery, allTextFiles) {
            val q = globalQuery.trim()
            if (q.length < 2) {
                searchHits = emptyList()
                isSearching = false
                return@LaunchedEffect
            }
            isSearching = true
            val hits = withContext(Dispatchers.IO) {
                val collected = mutableListOf<GlobalNoteHit>()
                allTextFiles.forEach { file ->
                    val content = drafts[file.id]?.text ?: runCatching {
                        val uri = Uri.parse(file.uriString)
                        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                            val f = File(uri.path!!)
                            if (f.exists() && f.isFile && f.length() <= 1_500_000L) f.readText()
                            else file.textPreview
                        } else file.textPreview
                    }.getOrDefault(file.textPreview)

                    content.split("\n").forEachIndexed { idx, line ->
                        if (line.contains(q, ignoreCase = true) && collected.size < 60) {
                            collected += GlobalNoteHit(file, idx + 1, line.trim())
                        }
                    }
                }
                collected
            }
            searchHits = hits
            isSearching = false
        }

        AlertDialog(
            onDismissRequest = { showGlobalSearchDialog = false },
            title = { Text("Alle Notizen durchsuchen", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = globalQuery,
                        onValueChange = { globalQuery = it },
                        placeholder = { Text("Begriff in allen .md/.txt suchen…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.fillMaxWidth().testTag("md_global_search_input")
                    )
                    if (isSearching) {
                        Text("Suche läuft…", style = MaterialTheme.typography.labelSmall, color = accent)
                    } else if (globalQuery.trim().length < 2) {
                        Text(
                            "Mindestens 2 Zeichen eingeben (${allTextFiles.size} Notizen im Index).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (searchHits.isEmpty()) {
                        Text("Keine Treffer gefunden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("${searchHits.size} Treffer", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(searchHits) { _, hit ->
                                Surface(
                                    onClick = {
                                        onOpenExistingFile(hit.file)
                                        showGlobalSearchDialog = false
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF141B2D),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            text = "${hit.file.name} · Zeile ${hit.lineNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = hit.snippet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGlobalSearchDialog = false }) { Text("Schließen") }
            }
        )
    }

    // =========================================================================
    // DIALOG: KOPIEREN (MARKDOWN / KLARTEXT / HTML)
    // =========================================================================
    if (showCopyExportDialog && activeFile != null) {
        AlertDialog(
            onDismissRequest = { showCopyExportDialog = false },
            title = { Text("Notiz kopieren", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(currentText))
                            copyFeedback = "Markdown kopiert ✓"
                            showCopyExportDialog = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF141B2D),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Als Markdown kopieren", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Originaltext inkl. Formatierung & Aufgaben", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Surface(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(markdownToPlainText(currentText)))
                            copyFeedback = "Klartext kopiert ✓"
                            showCopyExportDialog = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF141B2D),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Als Klartext kopieren", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Ohne Markdown-Syntax — ideal für Chats & E-Mails", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Surface(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(markdownToHtml(currentText)))
                            copyFeedback = "HTML kopiert ✓"
                            showCopyExportDialog = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF141B2D),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Als HTML kopieren", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Sauberes HTML inkl. Überschriften, Listen & Tabellen", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCopyExportDialog = false }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun MdFormatChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF171F33),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun MarkdownEditorPane(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    accent: Color,
    fontSizeSp: Int = 14,
    headerLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val lineHeightSp = (fontSizeSp * 1.5f).toInt().sp
    Column(
        modifier = modifier.background(Color(0xFF0A0D14))
    ) {
        if (headerLabel != null) {
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F1422))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = TextStyle(
                    color = Color(0xFFE6ECF8),
                    fontSize = fontSizeSp.sp,
                    lineHeight = lineHeightSp,
                    fontFamily = JetBrainsMonoFamily
                ),
                cursorBrush = SolidColor(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 360.dp)
                    .testTag("md_editor_textfield"),
                decorationBox = { innerTextField ->
                    if (value.text.isEmpty()) {
                        Text(
                            text = "# Notiz schreiben…\nNutze **fett**, ~~gestrichen~~, Tabellen, - [ ] Aufgaben oder [[Wiki-Links]]",
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.32f),
                                fontSize = fontSizeSp.sp,
                                lineHeight = lineHeightSp,
                                fontFamily = JetBrainsMonoFamily
                            )
                        )
                    }
                    innerTextField()
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarkdownPreviewPane(
    markdown: String,
    accent: Color,
    fontSizeSp: Int = 14,
    headerLabel: String? = null,
    onToggleCheckbox: (lineIndex: Int) -> Unit,
    onOpenWikiLink: (title: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val wikiLinks = remember(markdown) { extractWikiLinks(markdown) }

    Column(
        modifier = modifier.background(Color(0xFF0D111C))
    ) {
        if (headerLabel != null) {
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111727))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val size = when (block.level) {
                            1 -> 22.sp
                            2 -> 18.sp
                            else -> 15.sp
                        }
                        Text(
                            text = formatInlineMarkdown(block.text, accent),
                            fontSize = size,
                            fontWeight = FontWeight.Bold,
                            color = if (block.level == 1) accent else Color.White,
                            modifier = Modifier.padding(top = if (block.level == 1) 4.dp else 2.dp)
                        )
                        if (block.level == 1) {
                            HorizontalDivider(color = accent.copy(alpha = 0.25f))
                        }
                    }

                    is MdBlock.TaskItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleCheckbox(block.lineIndex) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (block.checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                contentDescription = if (block.checked) "Erledigt" else "Offen",
                                tint = if (block.checked) Color(0xFF34D399) else accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatInlineMarkdown(block.text, accent),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (block.checked) Color.White.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.92f)
                            )
                        }
                    }

                    is MdBlock.BulletItem -> {
                        Row(verticalAlignment = Alignment.Top) {
                            Text("• ", color = accent, fontWeight = FontWeight.Bold)
                            Text(
                                text = formatInlineMarkdown(block.text, accent),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }

                    is MdBlock.Callout -> {
                        val (calloutColor, calloutIcon, calloutLabel) = when (block.kind.uppercase()) {
                            "WARN", "WARNING" -> Triple(Color(0xFFF59E0B), Icons.Filled.Warning, "HINWEIS")
                            "INFO" -> Triple(Color(0xFF38BDF8), Icons.Filled.Info, "INFO")
                            else -> Triple(Color(0xFF34D399), Icons.Filled.Lightbulb, "TIPP")
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = calloutColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, calloutColor.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(calloutIcon, null, tint = calloutColor, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = calloutLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = calloutColor,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = formatInlineMarkdown(block.text, accent),
                                        fontSize = fontSizeSp.sp,
                                        color = Color.White.copy(alpha = 0.92f)
                                    )
                                }
                            }
                        }
                    }

                    is MdBlock.Table -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF111726),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                Row(
                                    modifier = Modifier
                                        .background(Color(0xFF182238))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    block.headers.forEach { header ->
                                        Text(
                                            text = header,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = accent,
                                            modifier = Modifier.width(108.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                                block.rows.forEachIndexed { rIdx, rowCells ->
                                    Row(
                                        modifier = Modifier
                                            .background(if (rIdx % 2 == 0) Color.Transparent else Color.White.copy(alpha = 0.03f))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        block.headers.indices.forEach { cIdx ->
                                            val cell = rowCells.getOrElse(cIdx) { "" }
                                            Text(
                                                text = formatInlineMarkdown(cell, accent),
                                                fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                                color = Color.White.copy(alpha = 0.88f),
                                                modifier = Modifier.width(108.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is MdBlock.Quote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF141B2D), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(20.dp)
                                    .background(accent, RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = formatInlineMarkdown(block.text, accent),
                                fontSize = fontSizeSp.sp,
                                fontStyle = FontStyle.Italic,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                    }

                    is MdBlock.CodeBlock -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF070A10),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = block.code,
                                fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color(0xFF7DD3FC),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    MdBlock.Divider -> {
                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    is MdBlock.Paragraph -> {
                        Text(
                            text = formatInlineMarkdown(block.text, accent),
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.55f).toInt().sp,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }

            // Clickable [[Wiki-Links]] chips footer when links exist in the note
            if (wikiLinks.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text(
                    text = "Verlinkte Notizen (antippen zum Öffnen/Erstellen):",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wikiLinks.forEach { linkTitle ->
                        Surface(
                            onClick = { onOpenWikiLink(linkTitle) },
                            shape = RoundedCornerShape(9.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Link, null, tint = accent, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(linkTitle, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun findAllMatches(
    text: String,
    query: String,
    caseSensitive: Boolean,
    useRegex: Boolean = false
): List<IntRange> {
    if (query.isEmpty() || text.isEmpty()) return emptyList()
    if (useRegex) {
        return runCatching {
            val opts = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            Regex(query, opts).findAll(text)
                .map { it.range }
                .filter { !it.isEmpty() }
                .take(500)
                .toList()
        }.getOrDefault(emptyList())
    }
    val result = mutableListOf<IntRange>()
    var start = 0
    while (start <= text.length - query.length) {
        val idx = text.indexOf(query, startIndex = start, ignoreCase = !caseSensitive)
        if (idx < 0) break
        result += idx until (idx + query.length)
        start = idx + query.length.coerceAtLeast(1)
    }
    return result
}

private fun extractHeadings(markdown: String): List<MdHeading> {
    val result = mutableListOf<MdHeading>()
    var offset = 0
    markdown.split("\n").forEach { line ->
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("### ") -> result += MdHeading(3, trimmed.removePrefix("### ").trim(), offset)
            trimmed.startsWith("## ") -> result += MdHeading(2, trimmed.removePrefix("## ").trim(), offset)
            trimmed.startsWith("# ") -> result += MdHeading(1, trimmed.removePrefix("# ").trim(), offset)
        }
        offset += line.length + 1
    }
    return result
}

private val WIKI_LINK_REGEX = Regex("\\[\\[([^\\]]+)\\]\\]")

private fun extractWikiLinks(markdown: String): List<String> =
    WIKI_LINK_REGEX.findAll(markdown)
        .map { it.groupValues[1].trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .toList()

private val TABLE_SEP_REGEX = Regex("^\\|?(\\s*:?-+:?\\s*\\|)+\\s*:?-+:?\\s*\\|?$")
private val CALLOUT_REGEX = Regex("^>\\s*\\[!(TIP|INFO|WARN|WARNING)]\\s*(.*)$", RegexOption.IGNORE_CASE)

private fun parseTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

private fun parseMarkdownBlocks(markdown: String): List<MdBlock> {
    val lines = markdown.split("\n")
    val blocks = mutableListOf<MdBlock>()
    var inCode = false
    val codeBuf = StringBuilder()

    var i = 0
    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                blocks += MdBlock.CodeBlock(codeBuf.toString().trimEnd())
                codeBuf.clear()
                inCode = false
            } else {
                inCode = true
            }
            i++
            continue
        }
        if (inCode) {
            codeBuf.appendLine(rawLine)
            i++
            continue
        }
        // Detect Markdown table (header row + separator row)
        if (trimmed.contains('|') && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
            val headers = parseTableRow(trimmed)
            val rows = mutableListOf<List<String>>()
            i += 2
            while (i < lines.size && lines[i].trim().contains('|') && lines[i].trim().isNotEmpty()) {
                rows += parseTableRow(lines[i])
                i++
            }
            blocks += MdBlock.Table(headers, rows)
            continue
        }
        val calloutMatch = CALLOUT_REGEX.matchEntire(trimmed)
        when {
            trimmed.isEmpty() -> Unit
            calloutMatch != null -> blocks += MdBlock.Callout(
                kind = calloutMatch.groupValues[1],
                text = calloutMatch.groupValues[2].ifBlank { calloutMatch.groupValues[1] }
            )
            trimmed == "---" || trimmed == "***" -> blocks += MdBlock.Divider
            trimmed.startsWith("### ") -> blocks += MdBlock.Heading(3, trimmed.removePrefix("### "))
            trimmed.startsWith("## ") -> blocks += MdBlock.Heading(2, trimmed.removePrefix("## "))
            trimmed.startsWith("# ") -> blocks += MdBlock.Heading(1, trimmed.removePrefix("# "))
            trimmed.startsWith("- [ ] ") -> blocks += MdBlock.TaskItem(i, false, trimmed.removePrefix("- [ ] "))
            trimmed.startsWith("- [x] ") || trimmed.startsWith("- [X] ") -> blocks += MdBlock.TaskItem(i, true, trimmed.drop(6))
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> blocks += MdBlock.BulletItem(trimmed.drop(2))
            trimmed.startsWith("> ") -> blocks += MdBlock.Quote(trimmed.removePrefix("> "))
            else -> blocks += MdBlock.Paragraph(rawLine)
        }
        i++
    }
    if (inCode && codeBuf.isNotEmpty()) {
        blocks += MdBlock.CodeBlock(codeBuf.toString().trimEnd())
    }
    return blocks
}

private val INLINE_TOKEN_REGEX = Regex("(\\*\\*[^*]+\\*\\*|~~[^~]+~~|\\*[^*]+\\*|`[^`]+`|\\[\\[[^\\]]+\\]\\])")

private fun formatInlineMarkdown(text: String, accent: Color): AnnotatedString = buildAnnotatedString {
    var lastIdx = 0
    INLINE_TOKEN_REGEX.findAll(text).forEach { match ->
        if (match.range.first > lastIdx) {
            append(text.substring(lastIdx, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) {
                    append(token.drop(2).dropLast(2))
                }
            }
            token.startsWith("~~") && token.endsWith("~~") -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = Color(0xFF94A3B8))) {
                    append(token.drop(2).dropLast(2))
                }
            }
            token.startsWith("*") && token.endsWith("*") -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = Color(0xFFE2E8F0))) {
                    append(token.drop(1).dropLast(1))
                }
            }
            token.startsWith("`") && token.endsWith("`") -> {
                withStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFamily,
                        color = Color(0xFF7DD3FC),
                        background = Color(0xFF172238)
                    )
                ) {
                    append(" ${token.drop(1).dropLast(1)} ")
                }
            }
            token.startsWith("[[") && token.endsWith("]]") -> {
                withStyle(
                    SpanStyle(
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append(token.drop(2).dropLast(2))
                }
            }
            else -> append(token)
        }
        lastIdx = match.range.last + 1
    }
    if (lastIdx < text.length) {
        append(text.substring(lastIdx))
    }
}

private fun markdownToPlainText(markdown: String): String =
    markdown.lineSequence().map { line ->
        line.trimStart()
            .replace(Regex("^#{1,6}\\s+"), "")
            .replace(Regex("^- \\[[ xX]]\\s+"), "• ")
            .replace(Regex("^>\\s*(\\[![A-Za-z]+]\\s*)?"), "")
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("~~([^~]+)~~"), "$1")
            .replace(Regex("\\*([^*]+)\\*"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\[\\[([^\\]]+)]]"), "$1")
    }.joinToString("\n")

private fun escapeHtml(raw: String): String = raw
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

private fun markdownToHtml(markdown: String): String {
    val sb = StringBuilder()
    parseMarkdownBlocks(markdown).forEach { block ->
        when (block) {
            is MdBlock.Heading -> sb.appendLine("<h${block.level}>${escapeHtml(block.text)}</h${block.level}>")
            is MdBlock.TaskItem -> {
                val mark = if (block.checked) "☑" else "☐"
                sb.appendLine("<p>$mark ${escapeHtml(block.text)}</p>")
            }
            is MdBlock.BulletItem -> sb.appendLine("<li>${escapeHtml(block.text)}</li>")
            is MdBlock.Quote -> sb.appendLine("<blockquote>${escapeHtml(block.text)}</blockquote>")
            is MdBlock.Callout -> sb.appendLine("<blockquote><strong>${escapeHtml(block.kind.uppercase())}:</strong> ${escapeHtml(block.text)}</blockquote>")
            is MdBlock.CodeBlock -> sb.appendLine("<pre><code>${escapeHtml(block.code)}</code></pre>")
            MdBlock.Divider -> sb.appendLine("<hr/>")
            is MdBlock.Table -> {
                sb.appendLine("<table><thead><tr>${block.headers.joinToString("") { "<th>${escapeHtml(it)}</th>" }}</tr></thead><tbody>")
                block.rows.forEach { row ->
                    sb.appendLine("<tr>${row.joinToString("") { "<td>${escapeHtml(it)}</td>" }}</tr>")
                }
                sb.appendLine("</tbody></table>")
            }
            is MdBlock.Paragraph -> sb.appendLine("<p>${escapeHtml(block.text)}</p>")
        }
    }
    return sb.toString().trim()
}

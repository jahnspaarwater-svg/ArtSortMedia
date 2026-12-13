package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BoltPatternLayout
import com.example.data.CadFormulaEvaluator
import com.example.data.CadParamVariable
import com.example.data.CadProEngineeringEngine
import com.example.data.CadShapeEngine
import com.example.data.CadShapeItem
import com.example.data.CadShapeParamBinding
import com.example.data.MetricBoltSize
import com.example.data.NamedProjectSnapshot
import com.example.data.ProjectSnapshotStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CadProTab(val label: String) {
    PARAMETRIC("Parametrik"),
    GENERATORS("Fertigteile"),
    PRINT_IMPORT("Druck & SVG/DXF"),
    SNAPSHOTS("Snapshots")
}

@Composable
fun CadProEngineeringDialog(
    workspaceRoot: File,
    projectId: String,
    shapes: List<CadShapeItem>,
    selectedShape: CadShapeItem?,
    variables: List<CadParamVariable>,
    bindings: Map<String, CadShapeParamBinding>,
    showOverhangHeatmap: Boolean,
    showPrintBedMm: Pair<Float, Float>?,
    activeGhostSnapshotId: String?,
    onUpdateVariablesAndBindings: (List<CadParamVariable>, Map<String, CadShapeParamBinding>) -> Unit,
    onInsertGeneratedShapes: (List<CadShapeItem>, String) -> Unit,
    onReplaceShapes: (List<CadShapeItem>, String) -> Unit,
    onToggleOverhangHeatmap: (Boolean) -> Unit,
    onSetPrintBedMm: (Pair<Float, Float>?) -> Unit,
    onSetGhostSnapshot: (String?, List<CadShapeItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(CadProTab.GENERATORS) }
    val scopeKey = "CAD:$projectId"
    var snapshots by remember(scopeKey) { mutableStateOf(ProjectSnapshotStore.listSnapshots(workspaceRoot, scopeKey)) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    // SVG / DXF File Picker
    var importExtrudeMm by remember { mutableFloatStateOf(8f) }
    val vectorPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val lowerPath = uri.toString().lowercase(Locale.US)
            val isDxf = lowerPath.endsWith(".dxf") || content.contains("ENTITIES") && content.contains("EOF")
            val imported = if (isDxf) {
                CadProEngineeringEngine.importDxfToCadShapes(content, extrudeDepthMm = importExtrudeMm)
            } else {
                CadProEngineeringEngine.importSvgToCadShapes(content, extrudeDepthMm = importExtrudeMm)
            }
            if (imported.isEmpty()) {
                statusMsg = "Keine gültigen SVG/DXF-Konturen erkannt."
            } else {
                onInsertGeneratedShapes(imported, "${if (isDxf) "DXF" else "SVG"} importiert (${imported.size} Konturen)")
                statusMsg = "${imported.size} Konturen auf ${CadShapeEngine.formatMm(importExtrudeMm)} mm extrudiert!"
            }
        }.onFailure {
            statusMsg = "Import fehlgeschlagen: ${it.message}"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("cad_pro_engineering_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                "3D-CAD Profi-Werkzeugkasten",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Parametrik · Fertigteile · 3D-Druck · SVG/DXF · Snapshots",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("cad_pro_close_btn")) {
                        Icon(Icons.Default.Close, contentDescription = "Schließen")
                    }
                }

                // Tab bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CadProTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("cad_pro_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                if (statusMsg != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = statusMsg!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeTab) {
                        CadProTab.PARAMETRIC -> {
                            Text(
                                "Globale Variablen (Präzisions-Scrub: Finger beim Ziehen nach unten ziehen = 0,25× / 0,05×)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            variables.forEach { v ->
                                PrecisionScrubSlider(
                                    label = "\$${v.name}",
                                    value = v.valueMm,
                                    valueRange = v.minMm..v.maxMm,
                                    onValueChange = { nv ->
                                        val nextVars = variables.map {
                                            if (it.name == v.name) it.copy(valueMm = CadShapeEngine.roundHundredth(nv)) else it
                                        }
                                        onUpdateVariablesAndBindings(nextVars, bindings)
                                    },
                                    testTagName = "cad_param_slider_${v.name}"
                                )
                            }

                            HorizontalDivider()
                            if (selectedShape != null) {
                                val existing = bindings[selectedShape.id] ?: CadShapeParamBinding(selectedShape.id)
                                var wExpr by remember(selectedShape.id) { mutableStateOf(existing.widthExpr) }
                                var hExpr by remember(selectedShape.id) { mutableStateOf(existing.heightExpr) }
                                var dExpr by remember(selectedShape.id) { mutableStateOf(existing.depthExpr) }
                                var xExpr by remember(selectedShape.id) { mutableStateOf(existing.xExpr) }

                                Text(
                                    "Formeln für „${selectedShape.label}“ (z. B. \$breite - 2 * \$wand)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = wExpr,
                                        onValueChange = { wExpr = it },
                                        label = { Text("Breite X") },
                                        placeholder = { Text("\$breite") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = hExpr,
                                        onValueChange = { hExpr = it },
                                        label = { Text("Tiefe Y") },
                                        placeholder = { Text("\$tiefe") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = dExpr,
                                        onValueChange = { dExpr = it },
                                        label = { Text("Höhe Z") },
                                        placeholder = { Text("\$hoehe") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = xExpr,
                                        onValueChange = { xExpr = it },
                                        label = { Text("Pos X") },
                                        placeholder = { Text("\$breite / 2 - \$wand") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Button(
                                    onClick = {
                                        val nextBinding = CadShapeParamBinding(
                                            shapeId = selectedShape.id,
                                            widthExpr = wExpr.trim(),
                                            heightExpr = hExpr.trim(),
                                            depthExpr = dExpr.trim(),
                                            xExpr = xExpr.trim(),
                                            yExpr = existing.yExpr
                                        )
                                        onUpdateVariablesAndBindings(variables, bindings + (selectedShape.id to nextBinding))
                                        statusMsg = "Formel-Bindung für ${selectedShape.label} aktiv!"
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("cad_apply_formula_btn")
                                ) {
                                    Icon(Icons.Default.Functions, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Formeln live anwenden")
                                }
                            } else {
                                Text(
                                    "Wähle im Viewport ein Bauteil aus, um ihm Live-Formeln (\$breite, \$wand, \$loch) zuzuweisen.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        CadProTab.GENERATORS -> {
                            // 1. Metric Bolt Pattern
                            var boltSize by remember { mutableStateOf(MetricBoltSize.M4) }
                            var boltLayout by remember { mutableStateOf(BoltPatternLayout.RECT_4) }
                            var boltSpan by remember { mutableFloatStateOf(36f) }
                            var withNut by remember { mutableStateOf(true) }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Metrische Bohrbilder (M2–M8)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        MetricBoltSize.entries.forEach { m ->
                                            FilterChip(
                                                selected = boltSize == m,
                                                onClick = { boltSize = m },
                                                label = { Text(m.label) }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        BoltPatternLayout.entries.forEach { l ->
                                            FilterChip(
                                                selected = boltLayout == l,
                                                onClick = { boltLayout = l },
                                                label = { Text(l.label) }
                                            )
                                        }
                                    }
                                    PrecisionScrubSlider(
                                        label = "Lochabstand / Kreis-Ø",
                                        value = boltSpan,
                                        valueRange = 10f..140f,
                                        onValueChange = { boltSpan = it },
                                        decimals = 1
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Mit Sechskant-Muttern-Tasche", style = MaterialTheme.typography.bodySmall)
                                        Switch(checked = withNut, onCheckedChange = { withNut = it })
                                    }
                                    Button(
                                        onClick = {
                                            val generated = CadProEngineeringEngine.generateMetricBoltPattern(
                                                bolt = boltSize,
                                                layout = boltLayout,
                                                spanMm = boltSpan,
                                                withNutPocket = withNut
                                            )
                                            onInsertGeneratedShapes(generated, "Bohrbild ${boltSize.label} erzeugt")
                                            statusMsg = "${generated.size} Elemente für ${boltSize.label} eingefügt."
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("cad_gen_bolts_btn")
                                    ) {
                                        Text("Bohrbild ${boltSize.label} einfügen")
                                    }
                                }
                            }

                            // 2. Spur Gear Generator
                            var gearModule by remember { mutableFloatStateOf(2.0f) }
                            var gearTeeth by remember { mutableIntStateOf(16) }
                            var gearThick by remember { mutableFloatStateOf(8.0f) }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Stirnzahnrad-Generator (Involute)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                    PrecisionScrubSlider(
                                        label = "Modul (mm)",
                                        value = gearModule,
                                        valueRange = 0.8f..4.0f,
                                        onValueChange = { gearModule = it },
                                        decimals = 2
                                    )
                                    PrecisionScrubSlider(
                                        label = "Zähnezahl",
                                        value = gearTeeth.toFloat(),
                                        valueRange = 8f..40f,
                                        onValueChange = { gearTeeth = it.toInt() },
                                        unitSuffix = " Z",
                                        decimals = 0
                                    )
                                    PrecisionScrubSlider(
                                        label = "Dicke Z",
                                        value = gearThick,
                                        valueRange = 2f..30f,
                                        onValueChange = { gearThick = it },
                                        decimals = 1
                                    )
                                    Button(
                                        onClick = {
                                            val gear = CadProEngineeringEngine.generateSpurGear(
                                                moduleMm = gearModule,
                                                teethCount = gearTeeth,
                                                thicknessMm = gearThick
                                            )
                                            onInsertGeneratedShapes(gear, "Zahnrad Z$gearTeeth eingefügt")
                                            statusMsg = "Stirnzahnrad (Ø ${CadShapeEngine.formatMm((gearModule * gearTeeth) + 2f * gearModule)} mm) erzeugt."
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("cad_gen_gear_btn")
                                    ) {
                                        Text("Stirnzahnrad Z$gearTeeth erzeugen")
                                    }
                                }
                            }

                            // 3. Snap-Fit Enclosure & 3D Text Embossing
                            var encW by remember { mutableFloatStateOf(72f) }
                            var encD by remember { mutableFloatStateOf(48f) }
                            var encH by remember { mutableFloatStateOf(24f) }
                            var text3D by remember { mutableStateOf("SWIPEDECK") }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Schnappdeckel-Gehäuse & 3D-Text-Prägung", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                    PrecisionScrubSlider("Breite", encW, 24f..180f, { encW = it }, decimals = 1)
                                    PrecisionScrubSlider("Tiefe", encD, 24f..160f, { encD = it }, decimals = 1)
                                    PrecisionScrubSlider("Höhe", encH, 10f..80f, { encH = it }, decimals = 1)
                                    Button(
                                        onClick = {
                                            val enc = CadProEngineeringEngine.generateSnapFitEnclosure(encW, encD, encH, wallMm = 2.4f, includeLid = true)
                                            onInsertGeneratedShapes(enc, "Gehäuse + Schnappdeckel erzeugt")
                                            statusMsg = "Gehäuse + passender Rastdeckel (0,30 mm Toleranz) eingefügt."
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("cad_gen_enclosure_btn")
                                    ) {
                                        Text("Gehäuse + Schnappdeckel erzeugen")
                                    }

                                    HorizontalDivider()
                                    OutlinedTextField(
                                        value = text3D,
                                        onValueChange = { text3D = it.take(16) },
                                        label = { Text("3D-Prägetext (A–Z, 0–9)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val zTop = shapes.maxOfOrNull { it.zOffsetMm + CadShapeEngine.effectiveExtrudeDepth(it) } ?: 0f
                                            val letters = CadProEngineeringEngine.generateEmbossed3DText(
                                                text = text3D,
                                                letterHeightMm = 10f,
                                                strokeWidthMm = 1.4f,
                                                extrudeDepthMm = 1.8f,
                                                zOffsetMm = zTop
                                            )
                                            if (letters.isNotEmpty()) {
                                                onInsertGeneratedShapes(letters, "3D-Text „$text3D“ geprägt")
                                                statusMsg = "3D-Text auf Z = ${CadShapeEngine.formatMm(zTop)} mm erzeugt."
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("cad_gen_text3d_btn")
                                    ) {
                                        Text("Als 3D-Prägung einfügen")
                                    }
                                }
                            }
                        }

                        CadProTab.PRINT_IMPORT -> {
                            val overhang = remember(shapes) { CadProEngineeringEngine.analyzeOverhangs(shapes) }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(
                                            Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = if (overhang.warningShapeIds.isEmpty()) Color(0xFF34D399) else Color(0xFFEF4444)
                                        )
                                        Text("3D-Druck-Assistent", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                    }
                                    Text(overhang.summary, style = MaterialTheme.typography.bodySmall)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Überhang-Heatmap (> 45° rot)", style = MaterialTheme.typography.bodySmall)
                                        Switch(
                                            checked = showOverhangHeatmap,
                                            onCheckedChange = onToggleOverhangHeatmap,
                                            modifier = Modifier.testTag("cad_overhang_heatmap_switch")
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val grounded = CadProEngineeringEngine.layAllFlatOnPrintBed(shapes)
                                                onReplaceShapes(grounded, "Alle Teile flach auf Z=0 gelegt")
                                                statusMsg = "Alle Bauteile auf Druckbett Z = 0,00 mm ausgerichtet."
                                            },
                                            modifier = Modifier.weight(1f).testTag("cad_lay_flat_btn")
                                        ) {
                                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Flach legen")
                                        }
                                        Button(
                                            onClick = {
                                                val bed = showPrintBedMm ?: (220f to 220f)
                                                val nested = CadProEngineeringEngine.nestShapesOnPrintBed(shapes, bed.first, bed.second, 4.0f)
                                                onSetPrintBedMm(bed)
                                                onReplaceShapes(nested.shapes, "Druckbett-Nesting (${nested.utilizationPercent}% Auslastung)")
                                                statusMsg = "${nested.placedCount} Teile auf ${bed.first.toInt()}×${bed.second.toInt()} mm platziert (${nested.utilizationPercent}% Fläche)."
                                            },
                                            modifier = Modifier.weight(1f).testTag("cad_auto_nest_btn")
                                        ) {
                                            Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Auto-Nesting")
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(
                                            "Aus" to null,
                                            "180×180" to (180f to 180f),
                                            "220×220" to (220f to 220f),
                                            "256×256" to (256f to 256f)
                                        ).forEach { (lbl, dims) ->
                                            FilterChip(
                                                selected = showPrintBedMm == dims,
                                                onClick = { onSetPrintBedMm(dims) },
                                                label = { Text(lbl) }
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("SVG & DXF 2D-Import → 3D-Extrusion", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                    PrecisionScrubSlider(
                                        label = "Extrusions-Höhe Z",
                                        value = importExtrudeMm,
                                        valueRange = 1f..60f,
                                        onValueChange = { importExtrudeMm = it },
                                        decimals = 1
                                    )
                                    Button(
                                        onClick = { vectorPicker.launch(arrayOf("image/svg+xml", "application/dxf", "text/plain", "*/*")) },
                                        modifier = Modifier.fillMaxWidth().testTag("cad_import_svg_dxf_btn")
                                    ) {
                                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("SVG- oder DXF-Datei laden & extrudieren")
                                    }
                                }
                            }
                        }

                        CadProTab.SNAPSHOTS -> {
                            var snapTitle by remember { mutableStateOf("") }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = snapTitle,
                                    onValueChange = { snapTitle = it },
                                    label = { Text("Meilenstein-Name") },
                                    placeholder = { Text("z. B. V2 mit Verstärkung") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val payload = ProjectSnapshotStore.encodeCadShapes(shapes)
                                        val saved = ProjectSnapshotStore.saveSnapshot(
                                            workspaceRoot = workspaceRoot,
                                            scopeKey = scopeKey,
                                            title = snapTitle,
                                            summary = "${shapes.size} Teile",
                                            payloadJson = payload
                                        )
                                        snapshots = ProjectSnapshotStore.listSnapshots(workspaceRoot, scopeKey)
                                        snapTitle = ""
                                        statusMsg = "Snapshot „${saved.title}“ gesichert."
                                    },
                                    modifier = Modifier.testTag("cad_save_snapshot_btn")
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Sichern")
                                }
                            }

                            if (activeGhostSnapshotId != null) {
                                OutlinedButton(
                                    onClick = { onSetGhostSnapshot(null, emptyList()) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Geisterbild-Überlagerung ausblenden")
                                }
                            }

                            if (snapshots.isEmpty()) {
                                Text(
                                    "Noch keine benannten Snapshots vorhanden. Speichere deinen ersten Meilenstein für Geisterbild-Vergleiche.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                snapshots.forEach { snap ->
                                    val isGhost = snap.id == activeGhostSnapshotId
                                    val timeLabel = SimpleDateFormat("dd.MM HH:mm", Locale.GERMANY).format(Date(snap.timestampMs))
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isGhost) Color(0xFF0E3A4A) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(1.dp, if (isGhost) Color(0xFF22D3EE) else MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(snap.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    "$timeLabel · ${snap.summary}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                IconButton(
                                                    onClick = {
                                                        if (isGhost) {
                                                            onSetGhostSnapshot(null, emptyList())
                                                        } else {
                                                            val decoded = ProjectSnapshotStore.decodeCadShapes(snap.payloadJson)
                                                            onSetGhostSnapshot(snap.id, decoded)
                                                            statusMsg = "Geisterbild „${snap.title}“ im Viewport aktiv (Cyan)."
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("cad_snap_ghost_${snap.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Compare,
                                                        contentDescription = "Geisterbild vergleichen",
                                                        tint = if (isGhost) Color(0xFF22D3EE) else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        val decoded = ProjectSnapshotStore.decodeCadShapes(snap.payloadJson)
                                                        if (decoded.isNotEmpty()) {
                                                            onReplaceShapes(decoded, "Snapshot „${snap.title}“ geladen")
                                                            statusMsg = "Stand „${snap.title}“ wiederhergestellt."
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("cad_snap_restore_${snap.id}")
                                                ) {
                                                    Icon(Icons.Default.Restore, contentDescription = "Wiederherstellen")
                                                }
                                                IconButton(
                                                    onClick = {
                                                        ProjectSnapshotStore.deleteSnapshot(workspaceRoot, scopeKey, snap.id)
                                                        if (isGhost) onSetGhostSnapshot(null, emptyList())
                                                        snapshots = ProjectSnapshotStore.listSnapshots(workspaceRoot, scopeKey)
                                                    }
                                                ) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Löschen")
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
    }
}

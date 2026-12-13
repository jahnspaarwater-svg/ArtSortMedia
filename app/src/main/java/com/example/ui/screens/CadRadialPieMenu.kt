package com.example.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllOut
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.JoinFull
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.components.RadialPieExtraAction
import com.example.ui.components.RadialPieNode
import com.example.ui.components.RadialPieRing
import com.example.ui.components.UniversalRadialPieMenuOverlay

/**
 * Active interactive tool mode inside the CAD Viewport.
 */
enum class CadActiveTool(val label: String, val shortHint: String) {
    SELECT("Auswahl", "Teil antippen & ziehen"),
    POINT("Punkt", "Im Plan tippen = exakter Punkt (0,01)"),
    LINE("Linie", "2 Punkte tippen = exakte Strebe/Wand"),
    SKETCH("Skizze", "3+ Punkte tippen → Fertig"),
    CALIPER("Messen", "2 Punkte tippen = Abstand messen")
}

enum class CadPieCategory(val label: String) {
    DRAW("Zeichnen"),
    FEATURES("3D-Tools"),
    PLASTICITY("Freiform")
}

enum class CadPieAction(
    val id: String,
    val label: String,
    val accentHex: Long,
    val icon: ImageVector,
    val category: CadPieCategory
) {
    // Ring 1: Sketch & Primitive Tools (Zeichnen)
    TOOL_SELECT("select", "Auswahl", 0xFF94A3B8L, Icons.Filled.TouchApp, CadPieCategory.DRAW),
    TOOL_POINT("point", "Punkt", 0xFF22D3EEL, Icons.Filled.FiberManualRecord, CadPieCategory.DRAW),
    TOOL_LINE("line", "Linie", 0xFF38BDF8L, Icons.Filled.ShowChart, CadPieCategory.DRAW),
    ADD_RECT("rect", "Quader", 0xFF60A5FAL, Icons.Filled.CropSquare, CadPieCategory.DRAW),
    ADD_CIRCLE("circle", "Kreis", 0xFF34D399L, Icons.Filled.RadioButtonUnchecked, CadPieCategory.DRAW),
    ADD_HOLE("hole", "Bohrung", 0xFFF87171L, Icons.Filled.RemoveCircleOutline, CadPieCategory.DRAW),
    TOOL_SKETCH("sketch", "Polygon", 0xFFEC4899L, Icons.Filled.Draw, CadPieCategory.DRAW),
    TOOL_CALIPER("caliper", "Messen", 0xFFFBBF24L, Icons.Filled.Straighten, CadPieCategory.DRAW),

    // Ring 2: 3D Modeling & Boolean Features (3D-Tools)
    FEAT_EXTRUDE("extrude", "Extrude", 0xFFF59E0BL, Icons.Filled.Layers, CadPieCategory.FEATURES),
    FEAT_BOOL_UNION("bool_union", "Boolean +", 0xFF38BDF8L, Icons.Filled.JoinFull, CadPieCategory.FEATURES),
    FEAT_BOOL_CUT("bool_cut", "Boolean −", 0xFFF87171L, Icons.Filled.RemoveCircleOutline, CadPieCategory.FEATURES),
    FEAT_FILLET("fillet", "Abrunden", 0xFFA78BFAL, Icons.Filled.RoundedCorner, CadPieCategory.FEATURES),
    FEAT_CHAMFER("chamfer", "Fase", 0xFFC084FCL, Icons.Filled.ChangeHistory, CadPieCategory.FEATURES),
    FEAT_HOLLOW("hollow", "Hohl/Wand", 0xFF2DD4BFL, Icons.Filled.AllOut, CadPieCategory.FEATURES),
    FEAT_MIRROR("mirror", "Spiegeln", 0xFF34D399L, Icons.Filled.Flip, CadPieCategory.FEATURES),
    FEAT_DUPLICATE("duplicate", "Kopie", 0xFF60A5FAL, Icons.Filled.ContentCopy, CadPieCategory.FEATURES),

    // Ring 3: Plasticity Direct Modeling (Ebenen, Sweep/Cut, Loft, Revolve, Shell, Freiform)
    PLAST_PLANES("plast_planes", "Ebene 3D", 0xFF38BDF8L, Icons.Filled.Layers, CadPieCategory.PLASTICITY),
    PLAST_SWEEP_CUT("plast_sweep", "Kanten-Cut", 0xFFEF4444L, Icons.Filled.ShowChart, CadPieCategory.PLASTICITY),
    PLAST_LOFT("plast_loft", "Loft", 0xFFA78BFAL, Icons.Filled.JoinFull, CadPieCategory.PLASTICITY),
    PLAST_REVOLVE("plast_revolve", "Revolve", 0xFF34D399L, Icons.Filled.RadioButtonUnchecked, CadPieCategory.PLASTICITY),
    PLAST_SHELL("plast_shell", "3D-Shell", 0xFF22D3EEL, Icons.Filled.AllOut, CadPieCategory.PLASTICITY),
    PLAST_DEFORM("plast_deform", "Freiform", 0xFFF59E0BL, Icons.Filled.RoundedCorner, CadPieCategory.PLASTICITY)
}

/**
 * CAD Radial Pie Menu adapter built directly on top of the shared [UniversalRadialPieMenuOverlay].
 * Shares 100% of sizing, haptics, eco-render mode, clamping, and animation with all other creative editors.
 */
@Composable
fun CadRadialPieMenuOverlay(
    anchorPx: Offset,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    activeTool: CadActiveTool,
    initialCategory: CadPieCategory,
    hasSelection: Boolean,
    canBooleanUnion: Boolean,
    onSelectAction: (CadPieAction) -> Unit,
    onDeleteSelected: () -> Unit,
    onDismiss: () -> Unit
) {
    val actionById = remember { CadPieAction.entries.associateBy { it.id } }

    val rings = remember(activeTool, hasSelection, canBooleanUnion) {
        val drawNodes = CadPieAction.entries
            .filter { it.category == CadPieCategory.DRAW }
            .map { action ->
                val isActive = when (action) {
                    CadPieAction.TOOL_SELECT -> activeTool == CadActiveTool.SELECT
                    CadPieAction.TOOL_POINT -> activeTool == CadActiveTool.POINT
                    CadPieAction.TOOL_LINE -> activeTool == CadActiveTool.LINE
                    CadPieAction.TOOL_SKETCH -> activeTool == CadActiveTool.SKETCH
                    CadPieAction.TOOL_CALIPER -> activeTool == CadActiveTool.CALIPER
                    else -> false
                }
                RadialPieNode(
                    id = action.id,
                    label = action.label,
                    icon = action.icon,
                    accentHex = action.accentHex,
                    active = isActive,
                    enabled = true
                )
            }
        val featureNodes = CadPieAction.entries
            .filter { it.category == CadPieCategory.FEATURES }
            .map { action ->
                val enabled = when (action) {
                    CadPieAction.FEAT_BOOL_UNION -> canBooleanUnion
                    else -> hasSelection
                }
                RadialPieNode(
                    id = action.id,
                    label = action.label,
                    icon = action.icon,
                    accentHex = action.accentHex,
                    active = false,
                    enabled = enabled
                )
            }
        val plasticityNodes = CadPieAction.entries
            .filter { it.category == CadPieCategory.PLASTICITY }
            .map { action ->
                val enabled = when (action) {
                    CadPieAction.PLAST_SWEEP_CUT, CadPieAction.PLAST_SHELL, CadPieAction.PLAST_DEFORM -> hasSelection
                    else -> true
                }
                RadialPieNode(
                    id = action.id,
                    label = action.label,
                    icon = action.icon,
                    accentHex = action.accentHex,
                    active = false,
                    enabled = enabled
                )
            }
        listOf(
            RadialPieRing(label = CadPieCategory.DRAW.label, accentHex = 0xFF38BDF8L, nodes = drawNodes),
            RadialPieRing(label = CadPieCategory.FEATURES.label, accentHex = 0xFFF59E0BL, nodes = featureNodes),
            RadialPieRing(label = CadPieCategory.PLASTICITY.label, accentHex = 0xFFA78BFAL, nodes = plasticityNodes)
        )
    }

    val deleteAction = remember(hasSelection) {
        if (!hasSelection) null
        else RadialPieExtraAction(
            label = "Löschen",
            icon = Icons.Filled.DeleteOutline,
            accentHex = 0xFFF87171L,
            testTagName = "cad_pie_delete_btn",
            onClick = onDeleteSelected
        )
    }

    UniversalRadialPieMenuOverlay(
        anchorPx = anchorPx,
        viewportWidthPx = viewportWidthPx,
        viewportHeightPx = viewportHeightPx,
        rings = rings,
        initialRingIndex = if (initialCategory == CadPieCategory.FEATURES) 1 else 0,
        titleHint = "2-Finger-Tipp • CAD Pi-Menü",
        extraBottomAction = deleteAction,
        onSelectNode = { id ->
            actionById[id]?.let(onSelectAction)
        },
        onDismiss = onDismiss
    )
}
